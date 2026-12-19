// Ledger — searchable, filterable list of every entry, grouped by day. Swipe left to delete on touch.
import { app } from "../ctx.js";
import { esc, refs, odometer, seg, toast, haptic } from "../ui.js";
import { icon } from "../icons.js";
import { catById, catList, money, ym, today, addDays, addMonths, fmtMonth, longMonth, fmtDay, relDay, sortTx, methodName } from "../data.js";
import { t } from "../i18n.js";

export function mount(el, params) {
  let day = params.get("d") || "";
  let month = day ? ym(day) : params.get("m") || ym(today());
  let q = "", type = "all", cat = params.get("c") || "";
  let known = new Set(app.state.txns.map((k) => k.id));
  let suppressClick = false;

  el.innerHTML = `
    <header class="page-head reveal" style="--i:0">
      <button type="button" class="icon-btn edge" data-m="-1" aria-label="${t("l.prev")}">${icon("chevL")}</button>
      <button type="button" class="icon-btn edge" data-m="1" aria-label="${t("l.next")}">${icon("chevR")}</button>
      <h1 data-x="mlabel"></h1>
    </header>
    <section class="sums reveal" style="--i:1">
      <div><span class="ct">${t("a.spent")}</span><b class="odo" data-o="out"></b></div>
      <div><span class="ct">${t("tx.income")}</span><b class="odo" data-o="in"></b></div>
      <div><span class="ct">${t("l.net")}</span><b class="odo" data-o="net"></b></div>
      <div><span class="ct">${t("l.entries")}</span><b class="odo" data-o="n"></b></div>
    </section>
    <div class="toolbar reveal" style="--i:2">
      <label class="search">${icon("search")}<input type="search" data-x="q" placeholder="${esc(t("l.search_ph"))}" aria-label="${esc(t("l.search"))}"><kbd>/</kbd></label>
      <div data-x="type"></div>
      <select class="select" data-x="cat" aria-label="${esc(t("l.cat_filter"))}"></select>
    </div>
    <div class="filter-pill" data-x="pill" hidden></div>
    <div class="ledger" data-x="list"></div>`;

  const { o, x } = refs(el);
  seg(x.type, [["all", t("l.all")], ["expense", t("tx.expense")], ["income", t("tx.income")]], type, (v) => { type = v; render(true); });

  function fillCats() {
    const S = app.state.settings;
    const opts = [...catList(S, "expense"), ...catList(S, "income")];
    x.cat.innerHTML = `<option value="">${esc(t("l.all_cats"))}</option>` + opts.map((c) => `<option value="${c.id}"${c.id === cat ? " selected" : ""}>${esc(c.name)}${c.type === "income" ? " " + esc(t("l.in_sfx")) : ""}</option>`).join("");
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
    if (row && !suppressClick) { const tx = app.state.txns.find((k) => k.id === row.dataset.id); tx && app.openTxn(tx); }
  });
  x.q.addEventListener("input", () => { q = x.q.value; render(false); });
  x.cat.addEventListener("change", () => { cat = x.cat.value; render(true); });

  function removeRow(row) {
    if (!row) return;
    const tx = app.state.txns.find((k) => k.id === row.dataset.id);
    if (!tx) return;
    row.classList.add("gone");
    haptic(15);
    setTimeout(() => app.store.remove(tx.id), 280);
    toast(t("l.deleted", { v: money(tx.amount, app.state.settings.currency) }), { action: t("c.undo"), onAction: () => app.store.add(tx) });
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
    x.mlabel.textContent = searching ? t("l.all_time") : longMonth(month);
    let list = searching ? all : all.filter((k) => ym(k.date) === month);
    if (day && !searching) list = list.filter((k) => k.date === day);
    if (type !== "all") list = list.filter((k) => k.type === type);
    if (cat) list = list.filter((k) => k.category === cat);
    if (searching) {
      const ql = q.trim().toLowerCase();
      list = list.filter((k) => (k.note || "").toLowerCase().includes(ql) || catById(S, k.category).name.toLowerCase().includes(ql) || String(k.amount).includes(ql) || methodName(k.method).toLowerCase() === ql);
    }
    list = [...list].sort(sortTx);

    let out = 0, inc = 0;
    for (const k of list) k.type === "income" ? (inc += +k.amount) : (out += +k.amount);
    odometer(o.out, money(out, c)); odometer(o.in, money(inc, c)); odometer(o.net, money(inc - out, c)); odometer(o.n, String(list.length));

    x.pill.hidden = !day || searching;
    if (day) x.pill.innerHTML = `${esc(t("l.showing", { d: relDay(day) }))} <button type="button" class="icon-btn sm" data-clear-day aria-label="${esc(t("l.clear"))}">${icon("x")}</button>`;

    if (!list.length) {
      const fresh = !all.length;
      x.list.innerHTML = `<div class="empty card ${animate ? "reveal" : ""}">
        <span class="empty-ic">${icon(searching ? "search" : "receipt")}</span>
        <p>${searching ? esc(t("l.no_match", { q })) : fresh ? esc(t("l.fresh")) : esc(t("l.empty_m", { m: fmtMonth(month) }))}</p>
        ${searching ? "" : `<div class="btn-row"><button type="button" class="btn solid" data-act="add">${icon("plus")}${esc(t("app.add_entry"))}</button>${fresh ? `<button type="button" class="btn" data-act="sample">${esc(t("l.sample"))}</button>` : ""}</div>`}
      </div>`;
      known = new Set(all.map((k) => k.id));
      return;
    }

    const groups = new Map();
    for (const k of list) { if (!groups.has(k.date)) groups.set(k.date, []); groups.get(k.date).push(k); }
    const td = today(), yd = addDays(td, -1);
    x.list.innerHTML = `<div class="card flush ${animate ? "reveal" : ""}" style="--i:3"><div class="th cells"><span>${t("th.entry")}</span><span>${t("tx.category")}</span><span>${t("th.method")}</span><span>${t("th.amount")}</span><span></span></div>` + [...groups].map(([d, rows]) => {
      const net = rows.reduce((s, k) => s + (k.type === "income" ? +k.amount : -k.amount), 0);
      return `<section class="day">
        <header class="day-h"><span>${esc(relDay(d))}${d === td || d === yd ? `<em>${esc(fmtDay(d))}</em>` : ""}</span><span>${net > 0 ? "+" : ""}${money(net, c)}</span></header>
        <ul class="rows">${rows.map((k) => {
          const m = catById(S, k.category), isNew = !known.has(k.id), inc = k.type === "income";
          return `<li class="row${isNew ? " row-new" : ""}" data-id="${k.id}"><div class="row-in"><div class="row-del">${icon("trash")}<span>${esc(t("c.delete"))}</span></div>
            <div class="row-main cells" tabindex="0" role="button">
              <span class="cell-n"><span class="ci" style="--c:${m.color}">${icon(m.icon)}</span><span><b>${esc(k.note || m.name)}</b><small>${[k.note && m.name, methodName(k.method)].filter(Boolean).map(esc).join(" · ")}</small></span></span>
              <span>${esc(m.name)}</span><span>${esc(methodName(k.method))}</span>
              <span class="amt ${inc ? "in" : ""}">${inc ? "+" : "−"}${money(k.amount, c)}</span>
              <button type="button" class="row-x icon-btn sm" aria-label="${esc(t("l.del_entry"))}">${icon("trash")}</button>
            </div></div></li>`;
        }).join("")}</ul></section>`;
    }).join("") + `</div>`;
    known = new Set(all.map((k) => k.id));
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
