// Budgets — monthly budget with a segmented meter, plus per-category limits.
import { app } from "../ctx.js";
import { $, $$, esc, refs, odometer, scramble } from "../ui.js";
import { icon } from "../icons.js";
import { catList, num, money, sym, fmtMonth } from "../data.js";

const CELLS = 40;

export function mount(el) {
  el.innerHTML = `
    <header class="page-head reveal" style="--i:0">
      <h1 class="page-title" data-x="title">Budgets</h1>
      <span class="k-dim head-note" data-x="note"></span>
    </header>
    <section class="bud-grid">
      <article class="card bud-hero reveal" style="--i:1">
        <div class="k"><span>Monthly budget</span>
          <label class="money-field"><span data-x="sym"></span><input class="field" inputmode="decimal" data-x="budget" placeholder="Set amount" aria-label="Monthly budget"></label>
        </div>
        <div class="bigrow"><span class="cur" data-x="cur"></span><span class="big odo" data-o="left"></span><span class="of" data-x="leftOf"></span></div>
        <div class="meter" data-x="meter" aria-hidden="true">${Array.from({ length: CELLS }, (_, i) => `<i style="--d:${i * 18}ms"></i>`).join("")}</div>
        <div class="bud-stats">
          <div><small>Spent</small><b class="odo" data-o="spent"></b></div>
          <div><small>Safe / day</small><b class="odo" data-o="safe"></b></div>
          <div><small>Projected</small><b class="odo" data-o="proj"></b></div>
          <div><small>Days left</small><b class="odo" data-o="days"></b></div>
        </div>
      </article>
      <article class="card bud-cats reveal" style="--i:2">
        <div class="k"><span>By category</span><span class="k-dim" data-x="alloc"></span></div>
        <ul class="bud-list" data-x="list"></ul>
      </article>
    </section>`;

  const { o, x } = refs(el);
  scramble(x.title, "Budgets");
  const parseAmt = (s) => Math.max(0, Math.round((parseFloat(String(s).replace(/[^\d.]/g, "")) || 0) * 100) / 100);

  const commitBudget = () => {
    const v = parseAmt(x.budget.value);
    if (v !== (+app.state.settings.monthlyBudget || 0)) app.store.saveSettings({ monthlyBudget: v });
  };
  x.budget.addEventListener("change", commitBudget);
  x.budget.addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); x.budget.blur(); } });

  x.list.addEventListener("change", (e) => {
    const inp = e.target.closest("[data-cb]");
    if (!inp) return;
    const v = parseAmt(inp.value);
    app.store.saveSettings({ catBudgets: { ...(app.state.settings.catBudgets || {}), [inp.dataset.cb]: v } });
  });
  x.list.addEventListener("keydown", (e) => { if (e.key === "Enter" && e.target.matches("[data-cb]")) { e.preventDefault(); e.target.blur(); } });

  let built = false;
  function update() {
    const S = app.state.settings, A = app.A, c = S.currency, B = +S.monthlyBudget || 0;
    x.sym.textContent = sym(c);
    $$('[data-x="cur"]', el).forEach((n) => (n.textContent = sym(c)));
    if (document.activeElement !== x.budget) x.budget.value = B ? num(B, c, { dec: 0 }).replace(/[^\d.]/g, "") : "";
    x.note.textContent = `${fmtMonth(A.m)} · ${A.daysLeft} day${A.daysLeft === 1 ? "" : "s"} left`;

    const left = B - A.monthOut, p = B ? A.monthOut / B : 0;
    odometer(o.left, B ? num(left, c, { compact: true, dec: 0 }) : "—");
    x.leftOf.textContent = B ? (left >= 0 ? "left to spend" : "over budget") : "no budget set";
    const on = Math.round(Math.min(1, p) * CELLS);
    x.meter.classList.toggle("over", p > 1);
    x.meter.classList.toggle("warn", p > 0.85 && p <= 1);
    $$("i", x.meter).forEach((n, i) => n.classList.toggle("on", i < on));
    odometer(o.spent, money(A.monthOut, c, { compact: true }));
    odometer(o.safe, B ? money(A.allowance, c, { compact: true, dec: 0 }) : "—");
    odometer(o.proj, A.dayN >= 2 ? money((A.monthOut / A.dayN) * A.dim, c, { compact: true, dec: 0 }) : "—");
    odometer(o.days, String(A.daysLeft));

    const spentBy = Object.fromEntries(A.cats.map((k) => [k.id, k.v]));
    const cats = catList(S, "expense").sort((a, b) => (spentBy[b.id] || 0) - (spentBy[a.id] || 0));
    const cb = S.catBudgets || {};
    const alloc = Object.entries(cb).reduce((s, [, v]) => s + (+v || 0), 0);
    x.alloc.textContent = alloc ? `allocated ${money(alloc, c, { compact: true })}${B ? ` of ${money(B, c, { compact: true })}` : ""}` : "set limits per category";

    const focused = document.activeElement?.dataset?.cb;
    if (!built || !focused) {
      x.list.innerHTML = cats.map((k, i) => {
        const s = spentBy[k.id] || 0, b = +cb[k.id] || 0, pp = b ? s / b : 0;
        return `<li style="--c:${k.color};--i:${i}" class="${b && pp > 1 ? "over" : b && pp > 0.85 ? "warn" : ""}">
          <span class="ci sm">${icon(k.icon)}</span>
          <span class="bl-name">${esc(k.name)}<small>${money(s, c)}${b ? ` · ${Math.round(pp * 100)}%` : ""}</small></span>
          <label class="money-field sm"><span>${esc(sym(c))}</span><input class="field" inputmode="decimal" data-cb="${k.id}" value="${b ? num(b, c, { dec: 0 }).replace(/[^\d.]/g, "") : ""}" placeholder="—" aria-label="${esc(k.name)} budget"></label>
          <span class="meter-line ${b && pp > 1 ? "over" : ""}"><i style="transform:scaleX(${b ? Math.min(1, pp) : 0});transition-delay:${200 + i * 30}ms"></i></span>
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
