// Analytics — category split, daily heatmap, 12-month trend and month stats.
import { app } from "../ctx.js";
import { $, $$, esc, refs, odometer, scramble } from "../ui.js";
import { icon } from "../icons.js";
import { monthStats, catById, num, money, sym, ym, today, addMonths, fmtMonth, monName, parse, methodName, pctStr, change } from "../data.js";
import { t, L } from "../i18n.js";

export function mount(el) {
  let month = ym(today());
  let hoverCat = null;

  el.innerHTML = `
    <header class="page-head reveal" style="--i:0">
      <h1 class="page-title" data-x="title">${t("nav.insights")}</h1>
      <div class="month-nav"><button type="button" class="icon-btn" data-m="-1" aria-label="${t("l.prev")}">${icon("chevL")}</button><span data-x="mlabel"></span><button type="button" class="icon-btn" data-m="1" aria-label="${t("l.next")}">${icon("chevR")}</button></div>
    </header>
    <section class="an-grid">
      <article class="card stat reveal" style="--i:1"><p class="k">${t("a.spent")}</p><div class="bigrow"><span class="cur" data-x="c1"></span><span class="big odo" data-o="out"></span></div><p class="cap" data-x="outCh"></p></article>
      <article class="card stat reveal" style="--i:2"><p class="k">${t("a.avg")}</p><div class="bigrow"><span class="cur" data-x="c2"></span><span class="big odo" data-o="avg"></span></div><p class="cap" data-x="avgCap"></p></article>
      <article class="card stat reveal" style="--i:3"><p class="k">${t("a.zero")}</p><div class="bigrow"><span class="big odo" data-o="zero"></span><span class="of" data-x="zeroOf"></span></div><p class="cap">${t("a.zero_cap")}</p></article>
      <article class="card stat accent reveal" style="--i:4"><p class="k">${t("a.saved")}</p><div class="bigrow"><span class="big odo" data-o="rate"></span><span class="of">%</span></div><p class="cap" data-x="rateCap"></p></article>

      <article class="card an-cat reveal" style="--i:5">
        <p class="k"><span>${t("a.bycat")}</span><span class="k-dim" data-x="catN"></span></p>
        <div class="stack" data-x="stack"></div>
        <ul class="legend" data-x="legend"></ul>
      </article>
      <article class="card an-heat reveal" style="--i:6">
        <p class="k"><span>${t("a.heat")}</span><span class="k-dim" data-x="heatMax"></span></p>
        <div class="heat-dow">${[1, 2, 3, 4, 5, 6, 0].map((d) => `<span>${L().dow1[d]}</span>`).join("")}</div>
        <div class="heat" data-x="heat"></div>
        <div class="heat-scale"><span>${t("a.less")}</span><i></i><i></i><i></i><i></i><i></i><span>${t("a.more")}</span></div>
      </article>
      <article class="card an-trend reveal" style="--i:7">
        <p class="k"><span>${t("a.trend")}</span><span class="k-dim"><i class="sw sw-in"></i>${t("a.in")} <i class="sw sw-out"></i>${t("a.out")}</span></p>
        <div class="trend" data-x="trend"></div>
        <div class="trend-tip" data-x="ttip"></div>
      </article>
    </section>`;

  const { o, x } = refs(el);
  scramble(x.title, t("nav.insights"));

  el.addEventListener("click", (e) => {
    const m = e.target.closest("[data-m]");
    if (m) { month = addMonths(month, +m.dataset.m); update(true); return; }
    const cell = e.target.closest("[data-day]");
    if (cell) app.go("ledger?d=" + cell.dataset.day);
    const tm = e.target.closest("[data-tm]");
    if (tm) { month = tm.dataset.tm; update(true); }
  });
  const hl = (id) => {
    hoverCat = id;
    $$("[data-cat]", el).forEach((n) => n.classList.toggle("dim", !!id && n.dataset.cat !== id));
  };
  el.addEventListener("pointerover", (e) => { const c = e.target.closest("[data-cat]"); hl(c ? c.dataset.cat : null); });
  x.stack.addEventListener("pointerleave", () => hl(null));
  x.legend.addEventListener("pointerleave", () => hl(null));

  function update(rebuild) {
    const S = app.state.settings, c = S.currency, txns = app.state.txns;
    const M = monthStats(txns, month), P = monthStats(txns, addMonths(month, -1));
    x.mlabel.textContent = fmtMonth(month);
    x.c1.textContent = x.c2.textContent = sym(c);

    odometer(o.out, num(M.out, c, { compact: true }));
    const ch = change(M.out, P.out);
    x.outCh.textContent = P.out ? t("a.vs", { p: pctStr(ch), m: fmtMonth(P.m) }) : t("a.no_last");
    odometer(o.avg, num(M.avg, c, { compact: true, dec: 0 }));
    x.avgCap.textContent = M.maxIdx >= 0 ? t("a.peak", { v: money(M.maxDay, c, { compact: true }), d: `${String(M.maxIdx + 1).padStart(2, "0")} ${monName(month)}` }) : "—";
    odometer(o.zero, String(M.zero)); x.zeroOf.textContent = `/ ${M.elapsed}`;
    const rate = M.inc > 0 ? Math.round(((M.inc - M.out) / M.inc) * 100) : 0;
    odometer(o.rate, M.inc > 0 ? String(rate).replace("-", "−") : "—");
    x.rateCap.textContent = M.inc > 0 ? t("a.of_inc", { v: money(M.inc, c, { compact: true }) }) : t("a.log_inc");

    // category stack + legend
    const total = M.out || 1;
    x.catN.textContent = M.cats.length ? t("a.ncats", { n: M.cats.length }) : "";
    if (rebuild || x.stack.dataset.sig !== M.cats.map((c) => c.id).join()) {
      x.stack.dataset.sig = M.cats.map((c) => c.id).join();
      x.stack.innerHTML = M.cats.length ? M.cats.map((k, i) => `<i data-cat="${k.id}" style="--c:${catById(S, k.id).color};--d:${i * 50}ms" title="${esc(catById(S, k.id).name)}"></i>`).join("") : `<i class="stack-empty"></i>`;
      void x.stack.offsetWidth;
    }
    $$("i[data-cat]", x.stack).forEach((n, i) => (n.style.flexGrow = (M.cats[i]?.v || 0) / total));
    x.legend.innerHTML = M.cats.length ? M.cats.map((k, i) => {
      const m = catById(S, k.id), p = k.v / total, b = +(S.catBudgets || {})[k.id] || 0;
      return `<li data-cat="${k.id}" style="--c:${m.color};--i:${i}"><span class="ci sm">${icon(m.icon)}</span><span class="lg-name">${esc(m.name)}${b ? `<small>${esc(t("a.pct_b", { p: Math.round((k.v / b) * 100) }))}</small>` : ""}</span><span class="lg-pct">${(p * 100).toFixed(1)}%</span><span class="lg-amt">${money(k.v, c)}</span><span class="lg-bar"><i style="--p:${p}"></i></span></li>`;
    }).join("") : `<li class="ml-empty">${esc(t("a.no_spend", { m: fmtMonth(month) }))}</li>`;

    // heatmap (Monday-first)
    const first = (parse(month + "-01").getDay() + 6) % 7, td = today();
    const max = Math.max(...M.perDay, 0);
    x.heatMax.textContent = max ? t("a.max", { v: money(max, c, { compact: true }) }) : "";
    let cells = "";
    for (let i = 0; i < first; i++) cells += `<span class="hc blank"></span>`;
    M.perDay.forEach((v, i) => {
      const d = `${month}-${String(i + 1).padStart(2, "0")}`, col = (first + i) % 7, row = Math.floor((first + i) / 7);
      const lvl = v <= 0 ? 0 : Math.max(0.12, Math.sqrt(v / max));
      cells += `<button type="button" class="hc${d === td ? " today" : ""}${d > td ? " future" : ""}" data-day="${d}" style="--v:${lvl.toFixed(3)};--w:${(row + col) * 28}ms" title="${esc(`${String(i + 1).padStart(2, "0")} ${monName(month)} · ${money(v, c)}`)}"><span>${i + 1}</span></button>`;
    });
    x.heat.innerHTML = cells;

    // 12-month trend ending at selected month
    const months = Array.from({ length: 12 }, (_, i) => addMonths(month, i - 11));
    const data = months.map((m) => { const s = monthStats(txns, m); return { m, inc: s.inc, out: s.out }; });
    const tmax = Math.max(...data.map((d) => Math.max(d.inc, d.out)), 0) || 1;
    if (rebuild || !x.trend.children.length) {
      x.trend.innerHTML = data.map((d, i) => `<button type="button" class="tm${d.m === month ? " on" : ""}" data-tm="${d.m}" style="--d:${i * 40}ms"><span class="tm-bars"><i class="tin"></i><i class="tout"></i></span><span class="tm-l">${L().mon1[+d.m.slice(5) - 1]}</span></button>`).join("");
      void x.trend.offsetWidth;
    }
    [...x.trend.children].forEach((b, i) => {
      b.querySelector(".tin").style.height = (data[i].inc / tmax) * 100 + "%";
      b.querySelector(".tout").style.height = (data[i].out / tmax) * 100 + "%";
      b.dataset.tip = `${fmtMonth(data[i].m)}  ·  ${t("a.in")} ${money(data[i].inc, c, { compact: true })}  ·  ${t("a.out")} ${money(data[i].out, c, { compact: true })}`;
    });
    const sel = data[11];
    x.ttip.textContent = `${fmtMonth(sel.m)}  ·  ${t("a.in")} ${money(sel.inc, c, { compact: true })}  ·  ${t("a.out")} ${money(sel.out, c, { compact: true })}`;
    hl(hoverCat);
  }
  x.trend.addEventListener("pointerover", (e) => { const b = e.target.closest(".tm"); if (b) x.ttip.textContent = b.dataset.tip; });

  return { update: () => update(false) };
}
