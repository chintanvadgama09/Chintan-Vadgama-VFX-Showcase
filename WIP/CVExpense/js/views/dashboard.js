// Overview — the tile dashboard.
import { app } from "../ctx.js";
import { $, $$, esc, refs, odometer, scramble, bars, ring, seg, pips } from "../ui.js";
import { icon } from "../icons.js";
import { series, insights, money, num, sym, catById, relDay, sortTx, pctStr, change, methodName } from "../data.js";
import { t } from "../i18n.js";

const ART = `<svg class="ins-art" viewBox="0 0 200 200" aria-hidden="true"><g class="ins-rot">
  <circle cx="150" cy="40" r="96" pathLength="1"/>
  <circle cx="150" cy="40" r="44" pathLength="1"/>
  ${[200, 218, 236, 254, 272].map((a, i) => { const r = (a * Math.PI) / 180; return `<path d="M150 40L${(150 + 96 * Math.cos(r)).toFixed(1)} ${(40 - 96 * Math.sin(r)).toFixed(1)}" pathLength="1" style="--k:${i}"/>`; }).join("")}
</g></svg>`;

export function mount(el) {
  let range = localStorage.getItem("cvx:range") || "30D";
  let catIdx = 0, insIdx = 0, insTimer = 0, insSig = "", recentSig = "";

  el.innerHTML = `<section class="dash">
    <article class="card accent t-today reveal" style="--i:0">
      <p class="k"><span>${t("d.today")}</span><span class="k-dim" data-x="safeL"></span></p>
      <div class="bigrow"><span class="cur" data-x="cur"></span><span class="big odo" data-o="today"></span><span class="of" data-x="allow"></span></div>
    </article>
    <article class="card t-count t-rate reveal" style="--i:1" role="button" tabindex="0" data-x="rate">
      <p class="k"><span>${t("r.title")}</span><span class="k-dim" data-x="rateL"></span></p>
      <div class="bigrow"><span class="big odo" data-o="rate"></span><span class="of">/ 5</span></div>
      <div data-x="pips"></div>
    </article>
    <article class="card t-flow reveal" style="--i:2">
      <p class="k"><span>${t("d.net")}</span></p>
      <div class="bigrow"><span class="cur" data-x="cur"></span><span class="big odo" data-o="net"></span></div>
      <div class="split" aria-hidden="true"><i data-x="sIn"></i><i data-x="sOut"></i></div>
      <div class="kv"><span><i class="sw sw-in"></i>${t("d.in")}</span><b class="odo" data-o="in"></b></div>
      <div class="kv"><span><i class="sw sw-out"></i>${t("d.out")}</span><b class="odo" data-o="out"></b></div>
    </article>
    <article class="card t-spent reveal" style="--i:3">
      <div class="k"><span>${t("d.total")}</span><div data-x="range" class="seg mini"></div></div>
      <div class="spent-body">
        <div class="spent-num">
          <p class="cap" data-x="avg"></p>
          <div class="bigrow"><span class="cur" data-x="cur"></span><span class="big odo" data-o="spent"></span></div>
        </div>
        <div class="spent-chart" data-x="chart"></div>
      </div>
    </article>
    <article class="card t-recent reveal" style="--i:4">
      <div class="k"><span>${t("d.last7")}</span><a href="#/ledger" class="arrow-btn" aria-label="${t("d.open_ledger")}">${icon("arrow")}</a></div>
      <div class="bigrow"><span class="cur" data-x="cur"></span><span class="big odo" data-o="week"></span><span class="of" data-x="weekCh"></span></div>
      <hr class="hr">
      <p class="k k-sub">${t("d.recent")}</p>
      <ul class="mini-list" data-x="recent"></ul>
    </article>
    <article class="card accent t-ins reveal" style="--i:5" aria-roledescription="carousel">
      ${ART}
      <div class="ins-stage" data-x="ins" aria-live="polite"></div>
      <div class="ins-dots" data-x="dots" role="tablist"></div>
    </article>
    <article class="card t-cat reveal" style="--i:6" role="button" tabindex="0" title="${t("d.cycle")}">
      <div class="k"><span class="cat-name" data-x="catName">${t("d.top")}</span><span class="k-dim" data-x="catIdx"></span></div>
      <div class="bigrow"><span class="cur" data-x="cur"></span><span class="big odo" data-o="cat"></span><span class="of" data-x="catOf"></span></div>
      <div class="meter-line"><i data-x="catBar"></i></div>
    </article>
    <article class="card t-ring reveal" style="--i:7" role="button" tabindex="0">
      <div class="ring-box"><div class="ring-svg" data-x="ring"></div>
        <div class="ring-c"><span class="big odo" data-o="ring"></span><span class="ring-l" data-x="ringL"></span></div>
      </div>
    </article>
    <article class="card sand t-cta reveal" style="--i:8" role="button" tabindex="0" data-x="cta">
      <span class="arrow-btn dark">${icon("plus")}</span>
      <div class="cta-row"><h3 class="cta-h">${t("d.cta1")}<br>${t("d.cta2")}</h3><span class="cta-meta" data-x="logged"></span></div>
    </article>
  </section>`;

  const { o, x } = refs(el);
  const cur = () => app.state.settings.currency;
  const chart = bars(x.chart, { fmt: (v) => money(v, cur()), onPick: (d) => d.key.length === 10 && app.go("ledger?d=" + d.key) });
  const rg = ring(x.ring);
  seg(x.range, [["7D", "7D"], ["30D", "30D"], ["6M", "6M"], ["12M", "12M"]], range, (v) => {
    range = v; localStorage.setItem("cvx:range", v); renderSpent();
  });

  const add = () => app.openTxn(null, { type: "expense" });
  const onKey = (fn) => (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); fn(); } };
  x.cta.addEventListener("click", add); x.cta.addEventListener("keydown", onKey(add));
  const tr = $(".t-ring", el), goBud = () => app.go("budgets");
  tr.addEventListener("click", goBud); tr.addEventListener("keydown", onKey(goBud));
  x.rate.addEventListener("click", goBud); x.rate.addEventListener("keydown", onKey(goBud));
  const pp = pips(x.pips);
  const tc = $(".t-cat", el), next = () => { catIdx++; renderCat(true); };
  tc.addEventListener("click", next); tc.addEventListener("keydown", onKey(next));
  x.recent.addEventListener("click", (e) => { const li = e.target.closest("[data-id]"); if (li) { const tx = app.state.txns.find((k) => k.id === li.dataset.id); tx && app.openTxn(tx); } });
  x.dots.addEventListener("click", (e) => { const b = e.target.closest("[data-n]"); if (b) showIns(+b.dataset.n); });
  const insCard = $(".t-ins", el);
  insCard.addEventListener("pointerenter", () => insCard.classList.add("paused"));
  insCard.addEventListener("pointerleave", () => insCard.classList.remove("paused"));
  // swipe insights on touch
  let sx = null;
  insCard.addEventListener("pointerdown", (e) => (sx = e.clientX));
  insCard.addEventListener("pointerup", (e) => { if (sx == null) return; const dx = e.clientX - sx; sx = null; if (Math.abs(dx) > 40) showIns(insIdx + (dx < 0 ? 1 : -1)); });

  function renderSpent() {
    const d = series(app.state.txns, range);
    chart.set(d);
    const total = d.reduce((s, v) => s + v.v, 0);
    odometer(o.spent, num(total, cur(), { compact: true }));
    const days = range === "7D" ? 7 : range === "30D" ? 30 : 0;
    x.avg.textContent = days ? t("d.avg_d", { v: money(total / days, cur()) }) : t("d.avg_m", { v: money(total / d.length, cur(), { compact: true }) });
  }

  function renderCat(animate) {
    const S = app.state.settings, A = app.A, list = A.cats.slice(0, 6);
    if (!list.length) {
      x.catName.textContent = t("d.top"); x.catIdx.textContent = "";
      odometer(o.cat, "0"); x.catOf.textContent = ""; x.catBar.style.transform = "scaleX(0)"; return;
    }
    const i = catIdx % list.length, c = list[i], meta = catById(S, c.id);
    const b = +(S.catBudgets || {})[c.id] || 0;
    animate ? scramble(x.catName, meta.name) : (x.catName.textContent = meta.name);
    x.catIdx.textContent = `${String(i + 1).padStart(2, "0")}/${String(list.length).padStart(2, "0")}`;
    odometer(o.cat, num(c.v, cur(), { compact: true }));
    x.catOf.textContent = b ? `/ ${num(b, cur(), { compact: true })}` : t("d.pct", { p: Math.round((c.v / A.monthOut) * 100) });
    const p = b ? c.v / b : c.v / A.monthOut;
    x.catBar.style.transform = `scaleX(${Math.min(1, p)})`;
    x.catBar.parentElement.classList.toggle("over", b > 0 && p > 1);
  }

  function showIns(n) {
    const slides = $$(".ins-slide", x.ins);
    if (!slides.length) return;
    insIdx = ((n % slides.length) + slides.length) % slides.length;
    slides.forEach((s, i) => s.classList.toggle("on", i === insIdx));
    $$("button", x.dots).forEach((b, i) => { b.classList.toggle("on", i === insIdx); b.setAttribute("aria-selected", i === insIdx); });
    const title = $(".ins-title", slides[insIdx]);
    scramble(title, title.dataset.t, 650);
    const art = $(".ins-rot", el);
    art.style.setProperty("--r", insIdx * -18 + "deg");
    art.classList.remove("draw"); void art.getBoundingClientRect(); art.classList.add("draw");
    clearInterval(insTimer);
    insTimer = setInterval(() => { if (!insCard.classList.contains("paused") && !document.hidden) showIns(insIdx + 1); }, 6500);
  }

  function update() {
    const st = app.state, S = st.settings, A = app.A, c = cur();
    $$('[data-x="cur"]', el).forEach((e) => (e.textContent = sym(c)));


    odometer(o.today, num(A.todayOut, c, { compact: true }));
    x.safeL.textContent = t(A.budget ? "d.safe" : "d.avgday");
    x.allow.textContent = "/ " + num(A.allowance, c, { compact: true, dec: 0 });
    $(".t-today", el).classList.toggle("over", A.todayOut > A.allowance && A.allowance > 0);

    const R = A.rating;
    odometer(o.rate, R ? R.score.toFixed(1) : "—");
    x.rateL.textContent = R ? R.label : t("d.set_budget");
    x.rate.dataset.lv = R ? R.level : "";
    pp.set(R ? R.score : 0);

    odometer(o.net, num(A.net, c, { compact: true }));
    odometer(o.in, money(A.monthIn, c), { delay: 120 });
    odometer(o.out, money(A.monthOut, c), { delay: 200 });
    const tot = A.monthIn + A.monthOut || 1;
    x.sIn.style.flexGrow = A.monthIn / tot; x.sOut.style.flexGrow = A.monthOut / tot;

    renderSpent();

    odometer(o.week, num(A.last7, c, { compact: true }));
    const wc = change(A.last7, A.prev7);
    x.weekCh.textContent = wc == null ? t("tk.new") : pctStr(wc);
    x.weekCh.className = "of " + (wc > 0 ? "up" : wc < 0 ? "down" : "");

    const recent = [...st.txns].sort(sortTx).slice(0, 3);
    const lang = document.documentElement.lang;
    const rs = JSON.stringify(recent.map((k) => [k.id, k.amount, k.category, k.note, k.date, k.method])) + c + lang;
    if (rs !== recentSig) {
      recentSig = rs;
      x.recent.innerHTML = recent.length ? recent.map((k, i) => {
        const m = catById(S, k.category);
        return `<li data-id="${k.id}" style="--i:${i}"><span class="ci sm" style="--c:${m.color}">${icon(m.icon)}</span><span class="ml-t"><b>${esc(k.note || m.name)}</b><small>${esc(relDay(k.date))}${k.method ? " · " + methodName(k.method) : ""}</small></span><span class="amt sm ${k.type === "income" ? "in" : ""}">${k.type === "income" ? "+" : "−"}${num(k.amount, c)}</span></li>`;
      }).join("") : `<li class="ml-empty">${t("d.empty")}</li>`;
    }

    renderCat(false);

    if (A.budget) {
      rg.set(A.monthOut / A.budget);
      const left = A.budget - A.monthOut;
      odometer(o.ring, num(left, c, { compact: true, dec: 0 }));
      x.ringL.textContent = t(left >= 0 ? "d.left" : "d.over");
    } else {
      rg.set(0); odometer(o.ring, "—"); x.ringL.textContent = t("d.set_budget");
    }

    x.logged.innerHTML = `<b>${A.daysLogged}</b>/ ${A.dayN} ${esc(t("d.logged"))}`;

    const ins = insights(A, st.txns, S), sig = JSON.stringify(ins);
    if (sig !== insSig) {
      insSig = sig;
      x.ins.innerHTML = ins.map((s, i) => `<div class="ins-slide" role="tabpanel"><p class="k ins-k">${esc(s.k)}</p><h3 class="ins-title" data-t="${esc(s.t)}">${esc(s.t)}</h3><p class="ins-body">${esc(s.b)}</p></div>`).join("");
      x.dots.innerHTML = ins.map((_, i) => `<button type="button" role="tab" data-n="${i}" aria-label="${esc(t("d.insight", { n: i + 1 }))}"></button>`).join("");
      showIns(Math.min(insIdx, ins.length - 1));
    }
  }

  return { update, destroy: () => clearInterval(insTimer) };
}
