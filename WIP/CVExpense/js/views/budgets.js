// Budgets — monthly budget + optional max limit, spend rating, and per-category limits.
import { app } from "../ctx.js";
import { $, $$, esc, refs, odometer, scramble, pips } from "../ui.js";
import { icon } from "../icons.js";
import { catList, num, money, sym, fmtMonth } from "../data.js";
import { t } from "../i18n.js";

const CELLS = 40;

export function mount(el) {
  el.innerHTML = `
    <header class="page-head reveal" style="--i:0">
      <h1 class="page-title" data-x="title">${t("nav.budgets")}</h1>
      <span class="k-dim head-note" data-x="note"></span>
    </header>
    <section class="bud-grid">
      <div class="bud-col">
        <article class="card bud-hero reveal" style="--i:1">
          <div class="k"><span>${t("b.monthly")}</span>
            <label class="money-field"><span data-x="sym"></span><input class="field" inputmode="decimal" data-x="budget" placeholder="${esc(t("b.set_amt"))}" aria-label="${esc(t("b.monthly"))}"></label>
          </div>
          <div class="k k-max"><span>${t("r.max")} <em>· ${t("b.optional")}</em></span>
            <label class="money-field"><span data-x="sym2"></span><input class="field" inputmode="decimal" data-x="max" placeholder="—" aria-label="${esc(t("r.max"))}"></label>
          </div>
          <p class="max-hint" data-x="hint" hidden>${t("b.max_hint")}</p>
          <div class="bigrow"><span class="cur" data-x="cur"></span><span class="big odo" data-o="left"></span><span class="of" data-x="leftOf"></span></div>
          <div class="meter" data-x="meter" aria-hidden="true">${Array.from({ length: CELLS }, (_, i) => `<i style="--d:${i * 18}ms"></i>`).join("")}</div>
          <div class="bud-stats">
            <div><small>${t("a.spent")}</small><b class="odo" data-o="spent"></b></div>
            <div><small>${t("b.safe")}</small><b class="odo" data-o="safe"></b></div>
            <div><small>${t("b.proj")}</small><b class="odo" data-o="proj"></b></div>
            <div><small>${t("b.days")}</small><b class="odo" data-o="days"></b></div>
          </div>
        </article>
        <article class="card bud-rate reveal" style="--i:2" data-x="rcard">
          <div class="k"><span>${t("r.title")}</span><span class="k-dim">${t("r.sub")}</span></div>
          <div class="rate-main">
            <div class="bigrow"><span class="big odo" data-o="score"></span><span class="of">/ 5</span></div>
            <span class="rate-l" data-x="rlabel"></span>
          </div>
          <div class="pips lg" data-x="rpips"></div>
          <p class="rate-empty" data-x="rempty">${t("r.empty")}</p>
          <div class="bud-stats" data-x="rstats">
            <div><small>${t("r.proj")}</small><b class="odo" data-o="rproj"></b></div>
            <div><small data-x="rbudL">${t("r.budget")}</small><b class="odo" data-o="rbud"></b></div>
            <div><small data-x="rmaxL">${t("r.max")}</small><b class="odo" data-o="rmax"></b></div>
            <div><small>${t("r.pace")}</small><b class="odo" data-o="rpace"></b></div>
          </div>
          <details class="rate-how"><summary>${t("r.how")}${icon("chevR")}</summary>
            <ul>${["r.e1", "r.e2", "r.e3", "r.e4"].map((k) => `<li>${t(k)}</li>`).join("")}</ul>
          </details>
        </article>
      </div>
      <article class="card bud-cats reveal" style="--i:3">
        <div class="k"><span>${t("a.bycat")}</span><span class="k-dim" data-x="alloc"></span></div>
        <ul class="bud-list" data-x="list"></ul>
      </article>
    </section>`;

  const { o, x } = refs(el);
  scramble(x.title, t("nav.budgets"));
  const pp = pips(x.rpips);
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
    x.note.textContent = `${fmtMonth(A.m)} · ${A.daysLeft === 1 ? t("b.day_left") : t("b.days_left", { n: A.daysLeft })}`;

    const left = B - A.monthOut, p = B ? A.monthOut / B : 0;
    odometer(o.left, B ? num(left, c, { compact: true, dec: 0 }) : "—");
    x.leftOf.textContent = B ? t(left >= 0 ? "b.left" : "d.over") : t("b.none");
    const on = Math.round(Math.min(1, p) * CELLS);
    x.meter.classList.toggle("over", p > 1);
    x.meter.classList.toggle("warn", p > 0.85 && p <= 1);
    $$("i", x.meter).forEach((n, i) => n.classList.toggle("on", i < on));
    odometer(o.spent, money(A.monthOut, c, { compact: true }));
    odometer(o.safe, B ? money(A.allowance, c, { compact: true, dec: 0 }) : "—");
    // same smoothed projection the rating uses (one-off big days don't inflate it)
    odometer(o.proj, A.rating ? money(A.rating.proj, c, { compact: true, dec: 0 }) : A.dayN >= 2 ? money((A.monthOut / A.dayN) * A.dim, c, { compact: true, dec: 0 }) : "—");
    odometer(o.days, String(A.daysLeft));

    // spend rating
    const R = A.rating;
    x.rcard.dataset.lv = R ? R.level : "";
    x.rcard.classList.toggle("none", !R);
    odometer(o.score, R ? R.score.toFixed(1) : "—");
    x.rlabel.textContent = R ? R.label : "";
    pp.set(R ? R.score : 0);
    x.rempty.hidden = !!R;
    x.rstats.hidden = !R;
    if (R) {
      odometer(o.rproj, money(R.proj, c, { compact: true, dec: 0 }));
      odometer(o.rbud, money(R.B, c, { compact: true, dec: 0 }));
      odometer(o.rmax, money(R.M, c, { compact: true, dec: 0 }));
      odometer(o.rpace, money(R.rate, c, { compact: true, dec: 0 }));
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
        return `<li style="--c:${k.color};--i:${i}" class="${b && pc > 1 ? "over" : b && pc > 0.85 ? "warn" : ""}">
          <span class="ci sm">${icon(k.icon)}</span>
          <span class="bl-name">${esc(k.name)}<small>${money(s, c)}${b ? ` · ${Math.round(pc * 100)}%` : ""}</small></span>
          <label class="money-field sm"><span>${esc(sym(c))}</span><input class="field" inputmode="decimal" data-cb="${k.id}" value="${plain(b, c)}" placeholder="—" aria-label="${esc(t("b.cat_b", { c: k.name }))}"></label>
          <span class="meter-line ${b && pc > 1 ? "over" : ""}"><i style="transform:scaleX(${b ? Math.min(1, pc) : 0});transition-delay:${200 + i * 30}ms"></i></span>
        </li>`;
      }).join("");
      if (!built) { // start meters at 0 so they sweep in
        const bars = $$(".meter-line i", x.list), vals = bars.map((b) => b.style.transform);
        bars.forEach((b) => (b.style.transform = "scaleX(0)"));
        void x.list.offsetWidth;
        bars.forEach((b, i) => (b.style.transform = vals[i]));
      }
      built = true;
    }
  }
  return { update };
}
