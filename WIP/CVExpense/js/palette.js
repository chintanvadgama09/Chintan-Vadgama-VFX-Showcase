// Command palette (Ctrl/⌘ K): actions, navigation and entry search.
import { app } from "./ctx.js";
import { $, $$, h, esc, openSheet } from "./ui.js";
import { icon } from "./icons.js";
import { catById, money, relDay, sortTx } from "./data.js";
import { balance, openPerson, openSplit } from "./lend.js";
import { openTripEdit, openJoin, standing } from "./trip.js";
import { exportCSV, exportJSON } from "./views/settings.js";
import { t, LANGS, getLang } from "./i18n.js";

export function openPalette() {
  if (document.querySelector(".sheet-wrap")) return;
  const go = (k, i, r) => ({ t: t("pal.go", { p: t("nav." + k) }), i, run: () => app.go(r) });
  const cmds = [
    { t: t("pal.add_exp"), k: "N", i: "plus", run: () => app.openTxn(null, { type: "expense" }) },
    { t: t("pal.add_inc"), k: "I", i: "plus", run: () => app.openTxn(null, { type: "income" }) },
    { t: t("ln.add"), k: "L", i: "lend", run: () => app.openLoan() },
    { t: t("ln.split"), i: "split", run: openSplit },
    { t: t("tr.new"), i: "people", run: () => openTripEdit() },
    { t: t("tr.join"), i: "link", run: () => openJoin() },
    { ...go("overview", "overview", ""), k: "1" },
    { ...go("ledger", "ledger", "ledger"), k: "2" },
    { ...go("friends", "people", "lending"), k: "3" },
    { ...go("insights", "insights", "insights"), k: "4" },
    { ...go("budgets", "budgets", "budgets"), k: "5" },
    { ...go("settings", "settings", "settings"), k: "6" },
    { t: t("pal.theme"), i: "sun", run: () => app.setTheme(document.documentElement.dataset.theme === "light" ? "dark" : "light") },
    ...LANGS.filter(([c]) => c !== getLang()).map(([c, n]) => ({ t: t("pal.lang", { l: n }), i: "settings", run: () => app.setLang(c) })),
    { t: t("pal.csv"), i: "download", run: exportCSV },
    { t: t("pal.backup"), i: "download", run: exportJSON },
  ];
  const el = h(`<div class="pal">
    <label class="pal-in">${icon("search")}<input placeholder="${t("pal.ph")}" aria-label="${t("app.palette")}" autofocus><kbd>esc</kbd></label>
    <ul class="pal-list" role="listbox"></ul>
  </div>`);
  const input = $("input", el), list = $("ul", el);
  let items = [], sel = 0;

  function render() {
    const q = input.value.trim().toLowerCase(), S = app.state.settings;
    items = cmds.filter((c) => !q || c.t.toLowerCase().includes(q));
    if (q.length >= 2) {
      items = items.concat(app.state.trips.filter((T) => T.name.toLowerCase().includes(q)).slice(0, 4).map((T) => ({ t: T.name, sub: standing(T)[0], i: "people", run: () => app.go("trip?id=" + T.id) })));
      items = items.concat(app.state.people.filter((p) => p.name.toLowerCase().includes(q)).slice(0, 4).map((p) => { const b = balance(p); return { t: p.name, sub: b === 0 ? t("ln.settled") : `${t(b > 0 ? "ln.get" : "ln.owe")} ${money(Math.abs(b), S.currency)}`, i: "lend", run: () => openPerson(p.id) }; }));
      const hits = app.state.txns.filter((x) => (x.note || "").toLowerCase().includes(q) || catById(S, x.category).name.toLowerCase().includes(q)).sort(sortTx).slice(0, 6);
      items = items.concat(hits.map((x) => ({ t: `${x.note || catById(S, x.category).name}`, sub: `${relDay(x.date)} · ${money(x.amount, S.currency)}`, i: catById(S, x.category).icon, run: () => app.openTxn(x) })));
    }
    sel = Math.min(sel, Math.max(0, items.length - 1));
    list.innerHTML = items.length ? items.map((c, i) => `<li role="option" data-i="${i}" class="${i === sel ? "on" : ""}" style="--i:${i}">${icon(c.i)}<span>${esc(c.t)}${c.sub ? `<small>${esc(c.sub)}</small>` : ""}</span>${c.k ? `<kbd>${c.k}</kbd>` : ""}</li>`).join("") : `<li class="none">${t("pal.none")}</li>`;
  }
  const run = (i) => { const c = items[i]; if (!c) return; sheet.close(); setTimeout(c.run, 60); };
  input.addEventListener("input", () => { sel = 0; render(); });
  input.addEventListener("keydown", (e) => {
    if (e.key === "ArrowDown" || e.key === "ArrowUp") {
      e.preventDefault();
      sel = (sel + (e.key === "ArrowDown" ? 1 : -1) + items.length) % Math.max(1, items.length);
      $$("li", list).forEach((li, i) => li.classList.toggle("on", i === sel));
      $$("li", list)[sel]?.scrollIntoView({ block: "nearest" });
    } else if (e.key === "Enter") { e.preventDefault(); run(sel); }
  });
  list.addEventListener("click", (e) => { const li = e.target.closest("[data-i]"); if (li) run(+li.dataset.i); });
  list.addEventListener("pointermove", (e) => { const li = e.target.closest("[data-i]"); if (li && +li.dataset.i !== sel) { sel = +li.dataset.i; $$("li", list).forEach((n, i) => n.classList.toggle("on", i === sel)); } });
  render();
  const sheet = openSheet(el, { label: t("app.palette"), width: 560, top: true });
  setTimeout(() => input.focus(), 30);
}
