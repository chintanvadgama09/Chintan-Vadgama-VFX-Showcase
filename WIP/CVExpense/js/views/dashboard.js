// Overview — greeting, month KPIs, spending chart, rating dial, month pace, insights, recent entries, categories.
import { app } from "../ctx.js";
import { $, $$, esc, refs, odometer, seg, delta } from "../ui.js";
import { barChart, lineChart, dial, spark } from "../charts.js";
import { icon } from "../icons.js";
import { series, prevTotal, pace, insights, money, num, sym, catById, relDay, sortTx, change, methodName, monthOnly, monthStats, addMonths, fmtMonth } from "../data.js";
import { standing, scene, live, tripOf } from "../trip.js";
import { t } from "../i18n.js";

const RANGES = [["7D", "7D"], ["30D", "30D"], ["6M", "6M"], ["12M", "12M"]];
const short = (v, c) => money(v, c, { compact: true, dec: 0 });

export function mount(el) {
  let range = localStorage.getItem("cvx:range") || "30D";
  let insIdx = 0, insTimer = 0, insSig = "", recentSig = "";

  const kpi = (i, title, key, foot) => `<article class="card kpi c3 reveal" style="--i:${i}">
      <header class="ch"><h2 class="ct">${title}</h2><span data-x="${key}D"></span></header>
      <p class="fig"><span class="cur" data-x="cur"></span><span class="odo" data-o="${key}"></span></p>
      ${foot}
    </article>`;
  const foot = (key) => `<footer class="kpi-f"><span class="note" data-x="${key}N"></span><span data-x="${key}S"></span></footer>`;

  el.innerHTML = `
    <header class="hello reveal" style="--i:0">
      <div><h1 data-x="hi"></h1><p data-x="sub"></p></div>
      <div class="btn-row">
        <button type="button" class="btn" data-action="add" data-type="income">${icon("down")}${t("pal.add_inc")}</button>
        <button type="button" class="btn" data-action="add" data-type="expense">${icon("up")}${t("pal.add_exp")}</button>
      </div>
    </header>
    <section class="grid">
      <article class="card fresh c12" data-x="fresh" hidden>
        <div><h2>${t("d.fresh_t")}</h2><p>${t("l.fresh")}</p></div>
        <div class="btn-row"><button type="button" class="btn solid" data-action="add">${icon("plus")}${t("app.add_entry")}</button><button type="button" class="btn" data-x="sample">${t("l.sample")}</button></div>
      </article>

      <div class="c12 trip-l reveal" style="--i:1" data-x="trip" hidden></div>
      ${kpi(1, t("d.k_spent"), "spent", foot("spent"))}
      ${kpi(2, t("d.k_in"), "in", foot("in"))}
      ${kpi(3, t("d.net"), "net", foot("net"))}
      ${kpi(4, t("d.k_today"), "today", `<footer class="kpi-f col"><span class="note" data-x="todayN"></span><span class="track" data-x="todayT"><i></i></span></footer>`)}

      <article class="card c8 reveal" style="--i:5">
        <header class="ch"><h2 class="ct">${t("d.spending")}</h2><div data-x="range"></div></header>
        <div class="fig-row">
          <p class="fig lg"><span class="cur" data-x="cur"></span><span class="odo" data-o="total"></span></p>
          <span class="note" data-x="totalN"></span>
        </div>
        <div class="chart-lg" data-x="chart"></div>
      </article>

      <article class="card c4 rate reveal" style="--i:6" data-x="rate">
        <header class="ch"><h2 class="ct">${t("r.title")}</h2><a class="icon-btn sm" href="#/budgets" aria-label="${esc(t("nav.budgets"))}">${icon("arrow")}</a></header>
        <div data-x="dial"><div class="dl-c"><span class="odo" data-o="rate"></span><span data-x="rateL"></span></div></div>
        <dl class="kvs">
          <div><dt>${t("r.proj")}</dt><dd class="odo" data-o="proj"></dd></div>
          <div><dt>${t("b.monthly")}</dt><dd class="odo" data-o="bud"></dd></div>
          <div><dt data-x="leftL"></dt><dd class="odo" data-o="left"></dd></div>
        </dl>
      </article>

      <article class="card c8 reveal" style="--i:7">
        <header class="ch"><div><h2 class="ct">${t("d.pace")}</h2><p class="cs">${t("d.pace_sub")}</p></div>
          <ul class="keys"><li><i class="k-main"></i>${t("d.this_m")}</li><li><i class="k-ref"></i>${t("d.last_m")}</li><li data-x="kProj"><i class="k-proj"></i>${t("b.proj")}</li></ul></header>
        <div class="chart-md" data-x="pace"></div>
      </article>

      <article class="card ins c4 reveal" style="--i:8" aria-roledescription="carousel">
        <div class="ins-stage" data-x="ins" aria-live="polite"></div>
        <div class="ins-foot"><div class="ins-dots" data-x="dots" role="tablist"></div><span><button type="button" class="icon-btn sm" data-step="-1" aria-label="${esc(t("l.prev_i"))}">${icon("chevL")}</button><button type="button" class="icon-btn sm" data-step="1" aria-label="${esc(t("l.next_i"))}">${icon("chevR")}</button></span></div>
      </article>

      <article class="card flush c8 reveal" style="--i:9">
        <header class="ch"><h2 class="ct">${t("d.recent_t")}</h2><a class="link" href="#/ledger">${t("d.view_all")}</a></header>
        <div class="th cells"><span>${t("th.entry")}</span><span>${t("tx.category")}</span><span>${t("th.method")}</span><span>${t("th.date")}</span><span>${t("th.amount")}</span></div>
        <div data-x="recent"></div>
      </article>

      <article class="card c4 reveal" style="--i:10">
        <header class="ch"><h2 class="ct">${t("d.where")}</h2><a class="link" href="#/insights">${t("d.view_all")}</a></header>
        <div class="tiles" data-x="tiles"></div>
      </article>
    </section>`;

  const { o, x } = refs(el);
  const cur = () => app.state.settings.currency;
  const chart = barChart(x.chart, {
    label: t("d.spending"), fmt: (v) => money(v, cur()), fmtAxis: (v) => short(v, cur()),
    onPick: (d) => app.go(d.key.length === 10 ? "ledger?d=" + d.key : "ledger?m=" + d.key),
  });
  const line = lineChart(x.pace, { label: t("d.pace"), fmt: (v) => money(v, cur(), { dec: 0 }), fmtAxis: (v) => short(v, cur()) });
  const dl = dial(x.dial);
  seg(x.range, RANGES, range, (v) => { range = v; localStorage.setItem("cvx:range", v); renderSpending(); });

  x.sample.addEventListener("click", () => app.loadSample());
  x.recent.addEventListener("click", (e) => { const r = e.target.closest("[data-id]"); const tx = r && app.state.txns.find((k) => k.id === r.dataset.id); if (tx) app.openTxn(tx); });

  // insights: auto-advance, pause on hover or focus, swipe on touch
  const card = $(".ins", el);
  x.dots.addEventListener("click", (e) => { const b = e.target.closest("[data-n]"); if (b) showIns(+b.dataset.n); });
  card.addEventListener("click", (e) => { const b = e.target.closest("[data-step]"); if (b) showIns(insIdx + +b.dataset.step); });
  for (const [on, off] of [["pointerenter", "pointerleave"], ["focusin", "focusout"]]) {
    card.addEventListener(on, () => card.classList.add("paused"));
    card.addEventListener(off, () => card.classList.remove("paused"));
  }
  let sx = null;
  card.addEventListener("pointerdown", (e) => (sx = e.clientX));
  card.addEventListener("pointerup", (e) => { if (sx == null) return; const dx = e.clientX - sx; sx = null; if (Math.abs(dx) > 40) showIns(insIdx + (dx < 0 ? 1 : -1)); });

  function renderSpending() {
    const c = cur(), d = series(app.state.txns, range), total = d.reduce((s, v) => s + v.v, 0), prev = prevTotal(app.state.txns, range);
    chart.set(d);
    odometer(o.total, num(total, c, { compact: total >= 1e7, dec: 0 }));
    const days = range === "7D" ? 7 : range === "30D" ? 30 : 0;
    const avg = days ? t("d.avg_d", { v: money(total / days, c, { dec: 0 }) }) : t("d.avg_m", { v: money(total / d.length, c, { dec: 0 }) });
    x.totalN.innerHTML = `${prev && days ? `${delta(change(total, prev))}<span>${esc(t("d.vs_prev"))}</span><i class="dot"></i>` : ""}<span>${esc(avg)}</span>`;
  }

  function renderPace() {
    const A = app.A, c = cur(), p = pace(app.state.txns, A), n = Math.max(A.dim, p.prev.length);
    const hasPrev = p.prev.at(-1) > 0, R = A.rating;
    x.kProj.hidden = !R || A.daysLeft <= 1;
    line.set({
      n, main: { label: t("d.this_m"), vals: p.cur },
      ref: hasPrev ? { label: t("d.last_m"), vals: p.prev } : null,
      proj: R && A.daysLeft > 1 ? { v: R.proj } : null,
      target: A.budget ? { label: `${t("r.budget")} ${short(A.budget, c)}`, v: A.budget } : null,
      title: (i) => t("d.day", { n: i + 1 }),
      tick: (i) => ((i + 1) % 5 === 0 || i === 0 ? String(i + 1) : ""),
    });
  }

  function showIns(n) {
    const slides = $$(".ins-slide", x.ins);
    if (!slides.length) return;
    insIdx = ((n % slides.length) + slides.length) % slides.length;
    slides.forEach((s, i) => { s.classList.toggle("on", i === insIdx); s.setAttribute("aria-hidden", i !== insIdx); });
    $$("button", x.dots).forEach((b, i) => { b.classList.toggle("on", i === insIdx); b.setAttribute("aria-selected", i === insIdx); });
    clearInterval(insTimer);
    insTimer = setInterval(() => { if (!card.classList.contains("paused") && !document.hidden) showIns(insIdx + 1); }, 6500);
  }

  function renderHello() {
    const A = app.A, c = cur(), hr = new Date().getHours(), u = app.state.user;
    const name = u?.displayName?.split(" ")[0];
    x.hi.textContent = t(hr >= 4 && hr < 12 ? "g.morning" : hr >= 12 && hr < 17 ? "g.afternoon" : "g.evening") + (name ? ", " + name : "");
    const m = monthOnly(A.m), v = money(A.monthOut, c, { dec: 0 });
    const p = A.prevOutToDate ? Math.round(change(A.monthOut, A.prevOutToDate) * 100) : 0;
    x.sub.textContent = !A.monthOut ? t("g.none", { m }) : p ? t(p < 0 ? "g.less" : "g.more", { v, m, p: Math.abs(p) }) : t("g.spent", { v, m });
  }

  function update() {
    const st = app.state, S = st.settings, A = app.A, c = cur(), txns = st.txns;
    $$('[data-x="cur"]', el).forEach((e) => (e.textContent = sym(c)));
    const fig = (v) => num(v, c, { compact: Math.abs(v) >= 1e7, dec: Math.abs(v) >= 1000 ? 0 : undefined });
    renderHello();
    x.fresh.hidden = txns.length > 0;

    // KPIs
    odometer(o.spent, fig(A.monthOut));
    x.spentD.innerHTML = A.prevOutToDate ? delta(change(A.monthOut, A.prevOutToDate)) : "";
    x.spentN.textContent = A.prevOutToDate ? t("d.vs_last", { v: money(A.prevOutToDate, c, { dec: 0 }) }) : t("d.no_prev");
    const months = Array.from({ length: 8 }, (_, i) => monthStats(txns, addMonths(A.m, i - 7)));
    spark(x.spentS, months.map((m) => m.out));

    odometer(o.in, fig(A.monthIn), { delay: 60 });
    x.inD.innerHTML = A.prevInToDate ? delta(change(A.monthIn, A.prevInToDate), { goodUp: true }) : "";
    x.inN.textContent = A.prevInToDate ? t("d.vs_last", { v: money(A.prevInToDate, c, { dec: 0 }) }) : t("d.no_prev");
    spark(x.inS, months.map((m) => m.inc));

    odometer(o.net, fig(A.net), { delay: 120 });
    x.netN.textContent = A.monthIn ? (A.net >= 0 ? t("d.saved_p", { p: Math.round((A.net / A.monthIn) * 100) }) : t("d.over_in")) : t("a.log_inc");
    spark(x.netS, months.map((m) => Math.max(0, m.inc - m.out)));

    odometer(o.today, fig(A.todayOut), { delay: 180 });
    const over = A.todayOut > A.allowance && A.todayOut > 0 && A.allowance > 0;
    x.todayN.textContent = t(A.budget ? "d.of_safe" : "d.of_avg", { v: money(A.allowance, c, { dec: 0 }) });
    x.todayT.classList.toggle("over", !!A.budget && over);
    x.todayT.firstElementChild.style.transform = `scaleX(${A.allowance ? Math.min(1, A.todayOut / A.allowance) : 0})`;

    renderSpending();

    // rating
    const R = A.rating;
    x.rate.dataset.lv = R ? R.level : "";
    dl.set(R ? R.score / 5 : 0);
    odometer(o.rate, R ? R.score.toFixed(1) : "—");
    x.rateL.textContent = R ? R.label : t("d.set_budget");
    odometer(o.proj, R ? money(R.proj, c, { dec: 0 }) : "—");
    odometer(o.bud, A.budget ? money(A.budget, c, { dec: 0 }) : "—");
    x.leftL.textContent = t(A.budget && A.monthOut > A.budget ? "app.bud_over" : "d.remaining");
    odometer(o.left, A.budget ? money(Math.abs(A.budget - A.monthOut), c, { dec: 0 }) : "—");

    renderPace();

    // the trip that is going on right now
    const T = app.state.trips.find((k) => live(k) || k.unclaimed), ts = T ? [T.id, T.name, T.look, T.my, T.items.length, T.unclaimed].join() : "";
    x.trip.hidden = !T;
    if (T && x.trip.dataset.k !== ts) { const [say, cls] = standing(T); x.trip.dataset.k = ts; x.trip.innerHTML = `<a class="card" href="#/trip?id=${encodeURIComponent(T.id)}"><span class="trip-sc">${scene(T.look)}</span><span><b>${esc(T.name)}</b><small class="${cls}">${esc(say)}</small></span>${icon("arrow")}</a>`; }

    // recent
    const recent = [...txns].sort(sortTx).slice(0, 6);
    const rs = JSON.stringify(recent.map((k) => [k.id, k.amount, k.category, k.note, k.date, k.method])) + c;
    if (rs !== recentSig) {
      recentSig = rs;
      x.recent.innerHTML = recent.length ? recent.map((k) => {
        const m = catById(S, k.category), inc = k.type === "income";
        return `<button type="button" class="tr cells" data-id="${k.id}"><span class="cell-n"><span class="ci" style="--c:${m.color}">${icon(m.icon)}</span><span><b>${esc(k.note || m.name)}</b><small>${k.trip ? icon("people") : ""}${esc(relDay(k.date))} · ${esc(m.name)}</small></span></span><span>${esc(m.name)}</span><span>${esc(k.trip ? tripOf(k.trip)?.name || "" : methodName(k.method))}</span><span>${esc(relDay(k.date))}</span><span class="amt ${inc ? "in" : ""}">${inc ? "+" : "−"}${money(k.amount, c)}</span></button>`;
      }).join("") : `<p class="none">${t("d.empty")}</p>`;
    }

    // categories
    x.tiles.innerHTML = A.cats.length ? A.cats.slice(0, 6).map((k) => {
      const m = catById(S, k.id), p = k.v / A.monthOut;
      return `<a class="tile" href="#/ledger?c=${encodeURIComponent(k.id)}"><span class="tile-h"><span class="ci sm" style="--c:${m.color}">${icon(m.icon)}</span><small>${Math.round(p * 100)}%</small></span><span class="tile-n">${esc(m.name)}</span><b>${money(k.v, c, { compact: k.v >= 1e5, dec: 0 })}</b></a>`;
    }).join("") : `<p class="none">${t("a.no_spend", { m: fmtMonth(A.m) })}</p>`;

    // insights
    const ins = insights(A, txns, S), sig = JSON.stringify(ins);
    if (sig !== insSig) {
      insSig = sig;
      x.ins.innerHTML = ins.map((s) => `<div class="ins-slide" role="tabpanel"><p class="ins-k">${icon("spark")}${esc(s.k)}</p><h3>${esc(s.t)}</h3><p class="ins-b">${esc(s.b)}</p></div>`).join("");
      x.dots.innerHTML = ins.map((_, i) => `<button type="button" role="tab" data-n="${i}" aria-label="${esc(t("d.insight", { n: i + 1 }))}"></button>`).join("");
      showIns(Math.min(insIdx, ins.length - 1));
    }
  }

  return { update, destroy: () => clearInterval(insTimer) };
}
