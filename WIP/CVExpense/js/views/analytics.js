// Analytics — month stats, 12-month trend, category split, daily heatmap, category shifts, weekday rhythm, methods.
import { app } from "../ctx.js";
import { $$, esc, refs, odometer, delta } from "../ui.js";
import { barChart, axis } from "../charts.js";
import { icon } from "../icons.js";
import { monthStats, catById, num, money, sym, ym, today, addMonths, fmtMonth, longMonth, monName, parse, methodName, change } from "../data.js";
import { t, L } from "../i18n.js";

export function mount(el) {
  let month = ym(today());

  const stat = (i, title, key, unit = "") => `<article class="card kpi c3 reveal" style="--i:${i}">
      <header class="ch"><h2 class="ct">${title}</h2><span data-x="${key}D"></span></header>
      <p class="fig">${unit}<span class="odo" data-o="${key}"></span><span class="unit" data-x="${key}U"></span></p>
      <footer class="kpi-f"><span class="note" data-x="${key}N"></span></footer>
    </article>`;
  const cu = `<span class="cur" data-x="cur"></span>`;

  el.innerHTML = `
    <header class="page-head reveal" style="--i:0">
      <button type="button" class="icon-btn edge" data-m="-1" aria-label="${t("l.prev")}">${icon("chevL")}</button>
      <button type="button" class="icon-btn edge" data-m="1" aria-label="${t("l.next")}">${icon("chevR")}</button>
      <h1 data-x="mlabel"></h1>
      <a class="btn to-bud" href="#/budgets">${icon("budgets")}${t("nav.budgets")}</a>
    </header>
    <section class="grid">
      ${stat(1, t("a.spent"), "out", cu)}
      ${stat(2, t("a.avg"), "avg", cu)}
      ${stat(3, t("a.saved_l"), "rate")}
      ${stat(4, t("a.zero"), "zero")}

      <article class="card c8 reveal" style="--i:5">
        <header class="ch"><div><h2 class="ct">${t("a.trend")}</h2><p class="cs" data-x="ttip"></p></div><ul class="keys"><li><i class="k-ref sq"></i>${t("tx.income")}</li><li><i class="k-main sq"></i>${t("a.spent")}</li></ul></header>
        <div class="trend" data-x="trend"><div class="bc-grid" data-x="tgrid" aria-hidden="true"></div><div class="tms" data-x="tms"></div></div>
      </article>
      <article class="card c4 reveal" style="--i:6">
        <header class="ch"><h2 class="ct">${t("a.methods")}</h2></header>
        <div class="stack" data-x="mstack"></div>
        <ul class="mlist" data-x="methods"></ul>
      </article>

      <article class="card c5 reveal" style="--i:7">
        <header class="ch"><h2 class="ct">${t("a.bycat")}</h2><span class="note" data-x="catN"></span></header>
        <ul class="ranks" data-x="cats"></ul>
      </article>
      <article class="card c7 reveal" style="--i:8">
        <header class="ch"><h2 class="ct">${t("a.heat")}</h2><span class="heat-scale">${t("a.less")}<i class="l0"></i><i class="l1"></i><i class="l2"></i><i class="l3"></i><i class="l4"></i>${t("a.more")}</span></header>
        <div class="heat-dow" aria-hidden="true">${[1, 2, 3, 4, 5, 6, 0].map((d) => `<span>${L().dow[d]}</span>`).join("")}</div>
        <div class="heat" data-x="heat"></div>
      </article>

      <article class="card c7 reveal" style="--i:9">
        <header class="ch"><div><h2 class="ct">${t("a.shift")}</h2><p class="cs" data-x="shiftL"></p></div></header>
        <ul class="shifts" data-x="shifts"></ul>
      </article>
      <article class="card c5 reveal" style="--i:10">
        <header class="ch"><h2 class="ct">${t("a.dow")}</h2></header>
        <div class="chart-sm" data-x="dow"></div>
      </article>
    </section>`;

  const { o, x } = refs(el);
  const cur = () => app.state.settings.currency;
  const short = (v) => money(v, cur(), { compact: true, dec: 0 });
  const dow = barChart(x.dow, { label: t("a.dow"), fmt: (v) => money(v, cur(), { dec: 0 }), fmtAxis: short, ticks: 3 });

  el.addEventListener("click", (e) => {
    const m = e.target.closest("[data-m]");
    if (m) { month = addMonths(month, +m.dataset.m); update(true); return; }
    const cell = e.target.closest("[data-day]");
    if (cell) return app.go("ledger?d=" + cell.dataset.day);
    const tm = e.target.closest("[data-tm]");
    if (tm) { month = tm.dataset.tm; update(true); }
  });

  function update(rebuild) {
    const S = app.state.settings, c = S.currency, txns = app.state.txns;
    const now = month === ym(today()), upTo = now ? +today().slice(8) : 31;
    const M = monthStats(txns, month), P = monthStats(txns, addMonths(month, -1), upTo);
    x.mlabel.textContent = longMonth(month);
    $$('[data-x="cur"]', el).forEach((n) => (n.textContent = sym(c)));
    const fig = (v) => num(v, c, { compact: Math.abs(v) >= 1e7, dec: Math.abs(v) >= 1000 ? 0 : undefined });

    odometer(o.out, fig(M.out));
    x.outD.innerHTML = P.out ? delta(change(M.out, P.out)) : "";
    x.outN.textContent = P.out ? t("a.shift_sub", { m: `${money(P.out, c, { dec: 0 })} · ${monName(P.m)}` }) : t("a.no_last");
    odometer(o.avg, fig(Math.round(M.avg)));
    x.avgN.textContent = M.maxIdx >= 0 ? t("a.peak", { v: money(M.maxDay, c, { dec: 0 }), d: `${M.maxIdx + 1} ${monName(month)}` }) : "—";
    const rate = M.inc > 0 ? Math.round(((M.inc - M.out) / M.inc) * 100) : 0;
    odometer(o.rate, M.inc > 0 ? String(rate).replace("-", "−") : "—");
    x.rateU.textContent = M.inc > 0 ? "%" : "";
    x.rateN.textContent = M.inc > 0 ? t("a.of_inc", { v: money(M.inc, c, { dec: 0 }) }) : t("a.log_inc");
    odometer(o.zero, String(M.zero));
    x.zeroN.textContent = t("a.of_days", { n: M.elapsed });

    // 12-month trend ending at the selected month
    const data = Array.from({ length: 12 }, (_, i) => monthStats(txns, addMonths(month, i - 11)));
    const ax = axis(Math.max(...data.map((d) => Math.max(d.inc, d.out)), 0), 4);
    x.tgrid.innerHTML = ax.ticks.map((v) => `<span style="bottom:${(v / ax.max) * 100}%"><em>${esc(short(v))}</em></span>`).join("");
    if (rebuild || !x.tms.children.length) {
      x.tms.innerHTML = data.map((d, i) => `<button type="button" class="tm${d.m === month ? " on" : ""}" data-tm="${d.m}" style="--d:${i * 30}ms"><span><i class="tin"></i><i class="tout"></i></span><small>${esc(L().mon[+d.m.slice(5) - 1])}</small></button>`).join("");
      void x.tms.offsetWidth;
    }
    const line = (d) => `${fmtMonth(d.m)} · ${t("a.in")} ${money(d.inc, c, { dec: 0 })} · ${t("a.out")} ${money(d.out, c, { dec: 0 })}`;
    [...x.tms.children].forEach((b, i) => {
      b.querySelector(".tin").style.height = (data[i].inc / ax.max) * 100 + "%";
      b.querySelector(".tout").style.height = (data[i].out / ax.max) * 100 + "%";
      b.dataset.line = line(data[i]); b.setAttribute("aria-label", b.dataset.line);
    });
    x.ttip.textContent = x.ttip.dataset.def = line(data[11]);

    // payment methods
    const total = M.out || 1;
    const ms = M.methods;
    x.mstack.innerHTML = ms.length ? ms.map((m, i) => `<i class="s${i}" style="flex-grow:${m.v / total}"></i>`).join("") : `<i class="s3" style="flex-grow:1"></i>`;
    x.methods.innerHTML = ms.length ? ms.map((m, i) => `<li><i class="s${i}"></i><span>${esc(methodName(m.id) || t("a.other_m"))}</span><small>${Math.round((m.v / total) * 100)}%</small><b>${money(m.v, c, { dec: 0 })}</b></li>`).join("") : `<li class="none">${esc(t("a.no_spend", { m: fmtMonth(month) }))}</li>`;

    // categories, ranked
    const top = M.cats[0]?.v || 1;
    x.catN.textContent = M.cats.length ? t("a.ncats", { n: M.cats.length }) : "";
    x.cats.innerHTML = M.cats.length ? M.cats.slice(0, 10).map((k, i) => {
      const m = catById(S, k.id), b = +(S.catBudgets || {})[k.id] || 0;
      return `<li><a href="#/ledger?c=${encodeURIComponent(k.id)}&m=${month}" style="--i:${i}"><span class="ci sm" style="--c:${m.color}">${icon(m.icon)}</span><span class="rk-n">${esc(m.name)}${b ? `<small>${esc(t("a.pct_b", { p: Math.round((k.v / b) * 100) }))}</small>` : ""}</span><small>${Math.round((k.v / total) * 100)}%</small><b>${money(k.v, c, { dec: 0 })}</b><span class="track ${i ? "" : "hi"}"><i style="transform:scaleX(${k.v / top})"></i></span></a></li>`;
    }).join("") : `<li class="none">${esc(t("a.no_spend", { m: fmtMonth(month) }))}</li>`;

    // heatmap (Monday-first); low days are hatched, high days solid
    const first = (parse(month + "-01").getDay() + 6) % 7, td = today(), max = Math.max(...M.perDay, 0);
    x.heat.innerHTML = `<span></span>`.repeat(first) + M.perDay.map((v, i) => {
      const d = `${month}-${String(i + 1).padStart(2, "0")}`, r = Math.sqrt(v / (max || 1));
      const lv = v <= 0 ? 0 : r < 0.3 ? 1 : r < 0.5 ? 2 : r < 0.78 ? 3 : 4;
      const lab = `${i + 1} ${monName(month)} · ${money(v, c)}`;
      return `<button type="button" class="hc l${lv}${d === td ? " today" : ""}${d > td ? " future" : ""}" data-day="${d}" data-tip="${esc(lab)}" aria-label="${esc(lab)}" style="--w:${(Math.floor((first + i) / 7) + ((first + i) % 7)) * 22}ms">${i + 1}</button>`;
    }).join("");

    // what moved against last month (same days when the month is still running)
    x.shiftL.textContent = now ? t("a.shift_td", { m: fmtMonth(P.m), n: upTo }) : t("a.shift_sub", { m: fmtMonth(P.m) });
    const was = Object.fromEntries(P.cats.map((k) => [k.id, k.v])), is = Object.fromEntries(M.cats.map((k) => [k.id, k.v]));
    const moves = P.out ? [...new Set([...Object.keys(was), ...Object.keys(is)])].map((id) => ({ id, d: (is[id] || 0) - (was[id] || 0) })).filter((k) => Math.abs(k.d) >= 0.5).sort((a, b) => Math.abs(b.d) - Math.abs(a.d)).slice(0, 7) : [];
    const span = Math.max(...moves.map((k) => Math.abs(k.d)), 1);
    x.shifts.innerHTML = moves.length ? `<li class="sh-h" aria-hidden="true"><span></span><span>${icon("down")}${esc(t("a.shift_less"))}</span><span>${esc(t("a.shift_more"))}${icon("up")}</span><span></span></li>` + moves.map((k, i) => {
      const m = catById(S, k.id);
      return `<li class="${k.d < 0 ? "neg" : "pos"}" style="--i:${i}"><span>${esc(m.name)}</span><span class="sh-b"><i style="--p:${Math.abs(k.d) / span}"></i></span><b>${k.d > 0 ? "+" : ""}${money(k.d, c, { dec: 0 })}</b></li>`;
    }).join("") : `<li class="none">${esc(t("a.no_last"))}</li>`;

    dow.set([1, 2, 3, 4, 5, 6, 0].map((d) => ({ key: month + d, v: M.dow[d], label: L().dow[d], title: L().dowPl[d] })));
  }
  x.tms.addEventListener("pointerover", (e) => { const b = e.target.closest(".tm"); if (b) x.ttip.textContent = b.dataset.line; });
  x.tms.addEventListener("pointerleave", () => (x.ttip.textContent = x.ttip.dataset.def));

  return { update: () => update(false) };
}
