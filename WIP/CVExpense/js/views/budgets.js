// Budgets — monthly budget + optional max limit, spend rating, and per-category limits.
import { app } from "../ctx.js";
import { $$, esc, refs, odometer } from "../ui.js";
import { dial } from "../charts.js";
import { icon } from "../icons.js";
import { catList, num, money, sym, longMonth } from "../data.js";
import { t } from "../i18n.js";

const CELLS = 48;

export function mount(el) {
  el.innerHTML = `
    <header class="page-head reveal" style="--i:0"><h1 data-x="title"></h1><span class="note" data-x="note"></span></header>
    <section class="grid">
      <article class="card c8 bud reveal" style="--i:1" data-x="hero">
        <header class="ch"><h2 class="ct" data-x="leftOf"></h2><span class="note" data-x="pct"></span></header>
        <p class="fig xl"><span class="cur" data-x="cur"></span><span class="odo" data-o="left"></span></p>
        <div class="meter-w"><div class="meter" data-x="meter" aria-hidden="true">${Array.from({ length: CELLS }, (_, i) => `<i style="--d:${i * 12}ms"></i>`).join("")}</div><span class="meter-now" data-x="now"><em></em></span></div>
        <div class="stats">
          <div><small>${t("a.spent")}</small><b class="odo" data-o="spent"></b></div>
          <div><small>${t("b.safe")}</small><b class="odo" data-o="safe"></b></div>
          <div><small>${t("b.proj")}</small><b class="odo" data-o="proj"></b></div>
          <div><small>${t("b.days")}</small><b class="odo" data-o="days"></b></div>
        </div>
        <div class="limits">
          <label><span>${t("b.monthly")}</span><span class="money-field"><span data-x="sym"></span><input class="field" inputmode="decimal" data-x="budget" placeholder="${esc(t("b.set_amt"))}"></span></label>
          <label><span>${t("r.max")}<small>${t("b.optional")}</small></span><span class="money-field"><span data-x="sym2"></span><input class="field" inputmode="decimal" data-x="max" placeholder="${esc(t("b.set_amt"))}"></span></label>
          <p class="max-hint" data-x="hint" hidden>${t("b.max_hint")}</p>
        </div>
      </article>
      <article class="card c4 rate reveal" style="--i:2" data-x="rcard">
        <header class="ch"><div><h2 class="ct">${t("r.title")}</h2><p class="cs">${t("r.sub")}</p></div></header>
        <div data-x="dial"><div class="dl-c"><span class="odo" data-o="score"></span><span data-x="rlabel"></span></div></div>
        <p class="none" data-x="rempty">${t("r.empty")}</p>
        <dl class="kvs" data-x="rstats">
          <div><dt>${t("r.proj")}</dt><dd class="odo" data-o="rproj"></dd></div>
          <div><dt data-x="rbudL">${t("r.budget")}</dt><dd class="odo" data-o="rbud"></dd></div>
          <div><dt data-x="rmaxL">${t("r.max")}</dt><dd class="odo" data-o="rmax"></dd></div>
          <div><dt>${t("r.pace")}</dt><dd class="odo" data-o="rpace"></dd></div>
        </dl>
        <details class="how"><summary>${t("r.how")}${icon("chevD")}</summary>
          <ul>${["r.e1", "r.e2", "r.e3", "r.e4"].map((k) => `<li>${t(k)}</li>`).join("")}</ul>
        </details>
      </article>
      <header class="sec c12 reveal" style="--i:3"><h2>${t("b.cats_t")}</h2><span class="note" data-x="alloc"></span></header>
      <ul class="limits-grid c12" data-x="list"></ul>
    </section>`;

  const { o, x } = refs(el);
  const dl = dial(x.dial);
  const parseAmt = (s) => Math.max(0, Math.round((parseFloat(String(s).replace(/[^\d.]/g, "")) || 0) * 100) / 100);
  const plain = (v, c) => (v ? num(v, c, { dec: 0 }).replace(/[^\d.]/g, "") : "");

  const commit = (input, key) => () => {
    const v = parseAmt(input.value);
    if (v !== (+app.state.settings[key] || 0)) app.store.saveSettings({ [key]: v });
  };
  for (const [input, key] of [[x.budget, "monthlyBudget"], [x.max, "maxLimit"]]) {
    input.addEventListener("change", commit(input, key));
    input.addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); input.blur(); } });
  }

  x.list.addEventListener("change", (e) => {
    const inp = e.target.closest("[data-cb]");
    if (!inp) return;
    const v = parseAmt(inp.value);
    app.store.saveSettings({ catBudgets: { ...(app.state.settings.catBudgets || {}), [inp.dataset.cb]: v } });
  });
  x.list.addEventListener("keydown", (e) => { if (e.key === "Enter" && e.target.matches("[data-cb]")) { e.preventDefault(); e.target.blur(); } });

  let built = false;
  function update() {
    const S = app.state.settings, A = app.A, c = S.currency, B = +S.monthlyBudget || 0, MX = +S.maxLimit || 0;
    x.sym.textContent = x.sym2.textContent = sym(c);
    $$('[data-x="cur"]', el).forEach((n) => (n.textContent = sym(c)));
    if (document.activeElement !== x.budget) x.budget.value = plain(B, c);
    if (document.activeElement !== x.max) x.max.value = plain(MX, c);
    x.hint.hidden = !(B && MX && MX <= B);
    x.title.textContent = longMonth(A.m);
    x.note.textContent = A.daysLeft === 1 ? t("b.day_left") : t("b.days_left", { n: A.daysLeft });

    const left = B - A.monthOut, p = B ? A.monthOut / B : 0;
    odometer(o.left, B ? num(Math.abs(left), c, { compact: Math.abs(left) >= 1e7, dec: 0 }) : "—");
    x.leftOf.textContent = B ? t(left >= 0 ? "d.remaining" : "app.bud_over") : t("b.none");
    x.pct.textContent = B ? t("a.pct_b", { p: Math.round(p * 100) }) : "";
    x.hero.classList.toggle("is-over", p > 1);
    // where an even pace would put you today
    const at = A.dayN / A.dim;
    x.now.hidden = !B;
    x.now.style.left = at * 100 + "%";
    x.now.classList.toggle("flip", at > 0.5);
    x.now.firstChild.textContent = t("b.today_mark", { n: A.dayN, d: A.dim });
    const on = Math.round(Math.min(1, p) * CELLS);
    x.meter.classList.toggle("over", p > 1);
    x.meter.classList.toggle("warn", p > 0.85 && p <= 1);
    $$("i", x.meter).forEach((n, i) => n.classList.toggle("on", i < on));
    odometer(o.spent, money(A.monthOut, c, { dec: 0 }));
    odometer(o.safe, B ? money(A.allowance, c, { dec: 0 }) : "—");
    // same smoothed projection the rating uses (one-off big days don't inflate it)
    odometer(o.proj, A.rating ? money(A.rating.proj, c, { dec: 0 }) : A.dayN >= 2 ? money((A.monthOut / A.dayN) * A.dim, c, { dec: 0 }) : "—");
    odometer(o.days, String(A.daysLeft));

    // spend rating
    const R = A.rating;
    x.rcard.dataset.lv = R ? R.level : "";
    x.rstats.hidden = !R;
    odometer(o.score, R ? R.score.toFixed(1) : "—");
    x.rlabel.textContent = R ? R.label : "";
    dl.set(R ? R.score / 5 : 0);
    x.rempty.hidden = !!R;
    if (R) {
      odometer(o.rproj, money(R.proj, c, { dec: 0 }));
      odometer(o.rbud, money(R.B, c, { dec: 0 }));
      odometer(o.rmax, money(R.M, c, { dec: 0 }));
      odometer(o.rpace, money(R.rate, c, { dec: 0 }));
      x.rmaxL.textContent = R.M0 > R.B ? t("r.max") : `${t("r.max")} · ${t("r.auto")}`;
      x.rbudL.textContent = R.B0 ? t("r.budget") : `${t("r.budget")} · ${t("r.auto")}`;
    }

    const spentBy = Object.fromEntries(A.cats.map((k) => [k.id, k.v]));
    const cats = catList(S, "expense").sort((a, b) => (spentBy[b.id] || 0) - (spentBy[a.id] || 0));
    const cb = S.catBudgets || {};
    const alloc = Object.entries(cb).reduce((s, [, v]) => s + (+v || 0), 0);
    x.alloc.textContent = alloc ? (B ? t("b.alloc_of", { a: money(alloc, c, { compact: true }), b: money(B, c, { compact: true }) }) : t("b.alloc", { a: money(alloc, c, { compact: true }) })) : t("b.set_limits");

    const focused = document.activeElement?.dataset?.cb;
    if (!built || !focused) {
      x.list.innerHTML = cats.map((k, i) => {
        const s = spentBy[k.id] || 0, b = +cb[k.id] || 0, pc = b ? s / b : 0;
        const note = !b ? t("b.no_limit") : s > b ? t("b.over_v", { v: money(s - b, c, { dec: 0 }) }) : t("b.left_v", { v: money(b - s, c, { dec: 0 }) });
        return `<li class="card lim reveal ${b && pc > 1 ? "over" : b && pc > 0.85 ? "warn" : ""}" style="--i:${Math.min(i, 8) + 4}">
          <div class="lim-h"><span class="ci" style="--c:${k.color}">${icon(k.icon)}</span><span><b>${esc(k.name)}</b><small>${esc(note)}</small></span></div>
          <span class="track"><i style="transform:scaleX(${b ? Math.min(1, pc) : 0});transition-delay:${200 + i * 25}ms"></i></span>
          <div class="lim-f"><b>${money(s, c, { dec: 0 })}</b><label class="money-field sm"><span>${esc(sym(c))}</span><input class="field" inputmode="decimal" data-cb="${k.id}" value="${plain(b, c)}" placeholder="—" aria-label="${esc(t("b.cat_b", { c: k.name }))}"></label></div>
        </li>`;
      }).join("");
      if (!built) { // start meters at 0 so they sweep in
        const bars = $$(".track i", x.list), vals = bars.map((b) => b.style.transform);
        bars.forEach((b) => (b.style.transform = "scaleX(0)"));
        void x.list.offsetWidth;
        bars.forEach((b, i) => (b.style.transform = vals[i]));
      }
      else $$(".reveal", x.list).forEach((n) => n.classList.remove("reveal"));
      built = true;
    }
  }
  return { update };
}
