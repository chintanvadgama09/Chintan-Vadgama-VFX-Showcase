// Command palette (Ctrl/⌘ K): actions, navigation and entry search.
import { app } from "./ctx.js";
import { $, $$, h, esc, openSheet } from "./ui.js";
import { icon } from "./icons.js";
import { catById, money, relDay, sortTx } from "./data.js";
import { exportCSV, exportJSON } from "./views/settings.js";

export function openPalette() {
  if (document.querySelector(".sheet-wrap")) return;
  const cmds = [
    { t: "Add expense", k: "N", i: "plus", run: () => app.openTxn(null, { type: "expense" }) },
    { t: "Add income", k: "I", i: "plus", run: () => app.openTxn(null, { type: "income" }) },
    { t: "Go to overview", k: "1", i: "overview", run: () => app.go("") },
    { t: "Go to ledger", k: "2", i: "ledger", run: () => app.go("ledger") },
    { t: "Go to analytics", k: "3", i: "insights", run: () => app.go("insights") },
    { t: "Go to budgets", k: "4", i: "budgets", run: () => app.go("budgets") },
    { t: "Go to settings", k: "5", i: "settings", run: () => app.go("settings") },
    { t: "Toggle light / dark", i: "sun", run: () => app.setTheme(document.documentElement.dataset.theme === "light" ? "dark" : "light") },
    { t: "Export CSV", i: "download", run: exportCSV },
    { t: "Download backup", i: "download", run: exportJSON },
  ];
  const el = h(`<div class="pal">
    <label class="pal-in">${icon("search")}<input placeholder="Type a command or search entries…" aria-label="Command" autofocus><kbd>esc</kbd></label>
    <ul class="pal-list" role="listbox"></ul>
  </div>`);
  const input = $("input", el), list = $("ul", el);
  let items = [], sel = 0;

  function render() {
    const q = input.value.trim().toLowerCase(), S = app.state.settings;
    items = cmds.filter((c) => !q || c.t.toLowerCase().includes(q));
    if (q.length >= 2) {
      const hits = app.state.txns.filter((t) => (t.note || "").toLowerCase().includes(q) || catById(S, t.category).name.toLowerCase().includes(q)).sort(sortTx).slice(0, 6);
      items = items.concat(hits.map((t) => ({ t: `${t.note || catById(S, t.category).name}`, sub: `${relDay(t.date)} · ${money(t.amount, S.currency)}`, i: catById(S, t.category).icon, run: () => app.openTxn(t) })));
    }
    sel = Math.min(sel, Math.max(0, items.length - 1));
    list.innerHTML = items.length ? items.map((c, i) => `<li role="option" data-i="${i}" class="${i === sel ? "on" : ""}" style="--i:${i}">${icon(c.i)}<span>${esc(c.t)}${c.sub ? `<small>${esc(c.sub)}</small>` : ""}</span>${c.k ? `<kbd>${c.k}</kbd>` : ""}</li>`).join("") : `<li class="ml-empty">No results</li>`;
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
  const sheet = openSheet(el, { label: "Command palette", width: 560, top: true });
  setTimeout(() => input.focus(), 30);
}
