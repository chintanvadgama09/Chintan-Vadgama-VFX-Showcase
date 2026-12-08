// Ledger — searchable, filterable list of every entry, grouped by day. Swipe left to delete on touch.
import { app } from "../ctx.js";
import { $, esc, refs, odometer, scramble, seg, toast, haptic } from "../ui.js";
import { icon } from "../icons.js";
import { catById, catList, num, money, ym, today, addMonths, fmtMonth, relDay, sortTx, methodName } from "../data.js";

export function mount(el, params) {
  let day = params.get("d") || "";
  let month = day ? ym(day) : params.get("m") || ym(today());
  let q = "", type = "all", cat = "";
  let known = new Set(app.state.txns.map((t) => t.id));
  let suppressClick = false;

  el.innerHTML = `
    <header class="page-head reveal" style="--i:0">
      <h1 class="page-title" data-x="title">Ledger</h1>
      <div class="month-nav"><button type="button" class="icon-btn" data-m="-1" aria-label="Previous month">${icon("chevL")}</button><span data-x="mlabel"></span><button type="button" class="icon-btn" data-m="1" aria-label="Next month">${icon("chevR")}</button></div>
      <div class="head-stats"><span><small>Out</small><b class="odo" data-o="out"></b></span><span><small>In</small><b class="odo" data-o="in"></b></span><span><small>Entries</small><b class="odo" data-o="n"></b></span></div>
    </header>
    <div class="toolbar reveal" style="--i:1">
      <label class="search">${icon("search")}<input type="search" data-x="q" placeholder="Search notes, categories, amounts" aria-label="Search"><kbd>/</kbd></label>
      <div data-x="type"></div>
      <select class="select" data-x="cat" aria-label="Category filter"></select>
    </div>
    <div class="filter-pill" data-x="pill" hidden></div>
    <div class="ledger" data-x="list"></div>`;

  const { o, x } = refs(el);
  scramble(x.title, "Ledger");
  seg(x.type, [["all", "All"], ["expense", "Out"], ["income", "In"]], type, (v) => { type = v; render(true); });

  function fillCats() {
    const S = app.state.settings;
    const opts = [...catList(S, "expense"), ...catList(S, "income")];
    x.cat.innerHTML = `<option value="">All categories</option>` + opts.map((c) => `<option value="${c.id}"${c.id === cat ? " selected" : ""}>${esc(c.name)}${c.type === "income" ? " (in)" : ""}</option>`).join("");
  }

  el.addEventListener("click", (e) => {
    const m = e.target.closest("[data-m]");
    if (m) { month = addMonths(month, +m.dataset.m); day = ""; render(true); return; }
    if (e.target.closest("[data-clear-day]")) { day = ""; history.replaceState(null, "", "#/ledger"); render(true); return; }
    const act = e.target.closest("[data-act]");
    if (act) { act.dataset.act === "add" ? app.openTxn() : app.loadSample(); return; }
    const del = e.target.closest(".row-x");
    if (del) { e.stopPropagation(); removeRow(del.closest(".row")); return; }
    const row = e.target.closest(".row");
    if (row && !suppressClick) { const t = app.state.txns.find((t) => t.id === row.dataset.id); t && app.openTxn(t); }
  });
  x.q.addEventListener("input", () => { q = x.q.value; render(false); });
  x.cat.addEventListener("change", () => { cat = x.cat.value; render(true); });

  function removeRow(row) {
    if (!row) return;
    const t = app.state.txns.find((t) => t.id === row.dataset.id);
    if (!t) return;
    row.classList.add("gone");
    haptic(15);
    setTimeout(() => app.store.remove(t.id), 280);
    toast(`Deleted · ${money(t.amount, app.state.settings.currency)}`, { action: "Undo", onAction: () => app.store.add(t) });
  }

  // swipe-to-delete (touch / pen)
  x.list.addEventListener("pointerdown", (e) => {
    const main = e.target.closest(".row-main");
    if (!main || e.pointerType === "mouse") return;
    const row = main.parentElement.parentElement;
    const sx = e.clientX, sy = e.clientY;
    let dx = 0, active = false, dead = false;
    const move = (ev) => {
      const mx = ev.clientX - sx, my = ev.clientY - sy;
      if (!active && !dead) {
        if (Math.abs(mx) > 10 && Math.abs(mx) > Math.abs(my) * 1.3) { active = true; main.setPointerCapture(ev.pointerId); main.classList.add("dragging"); }
        else if (Math.abs(my) > 10) dead = true;
      }
      if (active) {
        dx = Math.min(0, mx);
        main.style.transform = `translateX(${dx < -110 ? -110 + (dx + 110) * 0.35 : dx}px)`;
        const arm = dx < -90;
        if (arm !== row.classList.contains("armed")) { row.classList.toggle("armed", arm); haptic(10); }
      }
    };
    const up = () => {
      main.removeEventListener("pointermove", move);
      main.classList.remove("dragging");
      if (active) {
        suppressClick = true; setTimeout(() => (suppressClick = false), 50);
        if (dx < -90) { main.style.transform = "translateX(-100%)"; removeRow(row); }
        else { main.style.transform = ""; row.classList.remove("armed"); }
      }
    };
    main.addEventListener("pointermove", move);
    main.addEventListener("pointerup", up, { once: true });
    main.addEventListener("pointercancel", up, { once: true });
  });

  function render(animate) {
    const S = app.state.settings, c = S.currency;
    const all = app.state.txns;
    const searching = q.trim().length > 0;
    x.mlabel.textContent = searching ? "All time" : fmtMonth(month);
    let list = searching ? all : all.filter((t) => ym(t.date) === month);
    if (day && !searching) list = list.filter((t) => t.date === day);
    if (type !== "all") list = list.filter((t) => t.type === type);
    if (cat) list = list.filter((t) => t.category === cat);
    if (searching) {
      const ql = q.trim().toLowerCase();
      list = list.filter((t) => (t.note || "").toLowerCase().includes(ql) || catById(S, t.category).name.toLowerCase().includes(ql) || String(t.amount).includes(ql) || methodName(t.method).toLowerCase() === ql);
    }
    list = [...list].sort(sortTx);

    let out = 0, inc = 0;
    for (const t of list) t.type === "income" ? (inc += +t.amount) : (out += +t.amount);
    odometer(o.out, money(out, c)); odometer(o.in, money(inc, c)); odometer(o.n, String(list.length));

    x.pill.hidden = !day || searching;
    if (day) x.pill.innerHTML = `Showing ${esc(relDay(day))} <button type="button" class="icon-btn sm" data-clear-day aria-label="Clear day filter">${icon("x")}</button>`;

    if (!list.length) {
      const fresh = !all.length;
      x.list.innerHTML = `<div class="empty card ${animate ? "reveal" : ""}">
        <pre class="empty-art" aria-hidden="true">┌──────────────┐
│  ${searching ? "NO MATCHES" : "  0 ENTRIES"}  │
└──────────────┘</pre>
        <p>${searching ? `Nothing matches “${esc(q)}”.` : fresh ? "Your ledger is empty. Add your first entry, or explore with sample data." : `Nothing logged in ${fmtMonth(month)}.`}</p>
        ${searching ? "" : `<div class="btn-row"><button type="button" class="btn solid" data-act="add">${icon("plus")}Add entry</button>${fresh ? `<button type="button" class="btn" data-act="sample">Load sample data</button>` : ""}</div>`}
      </div>`;
      known = new Set(all.map((t) => t.id));
      return;
    }

    const groups = new Map();
    for (const t of list) { if (!groups.has(t.date)) groups.set(t.date, []); groups.get(t.date).push(t); }
    let gi = 0;
    x.list.innerHTML = [...groups].map(([d, rows]) => {
      const net = rows.reduce((s, t) => s + (t.type === "income" ? +t.amount : -t.amount), 0);
      const i = gi++;
      return `<section class="day ${animate ? "reveal" : ""}" style="--i:${Math.min(i, 10) + 2}">
        <header class="day-h"><span>${esc(relDay(d))}${relDay(d) === "TODAY" || relDay(d) === "YESTERDAY" ? `<em>${d.slice(8)}.${d.slice(5, 7)}</em>` : ""}</span><span>${net >= 0 ? "+" : ""}${money(net, c)}</span></header>
        <ul class="rows">${rows.map((t) => {
          const m = catById(S, t.category), isNew = !known.has(t.id);
          return `<li class="row${isNew ? " row-new" : ""}" data-id="${t.id}"><div class="row-in"><div class="row-del">${icon("trash")}<span>Delete</span></div>
            <div class="row-main" tabindex="0">
              <span class="ci" style="--c:${m.color}">${icon(m.icon)}</span>
              <span class="row-txt"><b>${esc(t.note || m.name)}</b><small>${esc(t.note ? m.name : "")}${t.note && t.method ? " · " : ""}${t.method ? methodName(t.method) : ""}</small></span>
              <span class="amt ${t.type === "income" ? "in" : ""}">${t.type === "income" ? "+" : "−"}${num(t.amount, c)}</span>
              <button type="button" class="row-x icon-btn sm" aria-label="Delete entry">${icon("trash")}</button>
            </div></div></li>`;
        }).join("")}</ul></section>`;
    }).join("");
    known = new Set(all.map((t) => t.id));
  }

  x.list.addEventListener("keydown", (e) => { if (e.key === "Enter" && e.target.classList.contains("row-main")) e.target.click(); });
  const onSlash = (e) => { if (e.key === "/" && !e.target.closest("input,textarea,select") && !document.querySelector(".sheet-wrap")) { e.preventDefault(); x.q.focus(); } };
  document.addEventListener("keydown", onSlash);

  let first = true;
  return {
    update() { fillCats(); render(first); first = false; },
    destroy() { document.removeEventListener("keydown", onSlash); },
  };
}
