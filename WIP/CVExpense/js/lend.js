// Lending: money between you and other people. It never touches the spending totals.
// One record per person: { id, kind, name, phone, due, createdAt, entries: { id: { dir, amount, date, note, createdAt } } }
// dir "gave" = from you to them, "got" = from them to you. The Android app reads and writes the same records.
import { app } from "./ctx.js";
import { $, $$, h, esc, openSheet, seg, toast, haptic, armed, isPhone } from "./ui.js";
import { icon } from "./icons.js";
import { catById, money, today, addDays, addMonths, daysIn, ym, fmtDay, relDay } from "./data.js";
import { amtHtml, padHtml, amountPad } from "./pad.js";
import { t } from "./i18n.js";

const r2 = (v) => Math.round(v * 100) / 100;
const isDate = (s) => /^\d{4}-\d{2}-\d{2}$/.test(s || "");
const cur = () => app.state.settings.currency;

/** A stored or imported record made safe to use, or null. */
export function cleanPerson(p) {
  const name = String(p?.name || "").trim().slice(0, 60);
  if (!p?.id || !name) return null;
  const entries = {};
  for (const [id, e] of Object.entries(p.entries || {})) {
    if (e && (e.dir === "gave" || e.dir === "got") && +e.amount > 0 && isDate(e.date)) entries[id] = { dir: e.dir, amount: +e.amount, date: e.date, note: String(e.note || "").slice(0, 80), createdAt: +e.createdAt || 0 };
  }
  return { id: String(p.id), kind: "person", name, phone: String(p.phone || ""), due: isDate(p.due) ? p.due : "", createdAt: +p.createdAt || 0, entries };
}
export const loansOf = (p) => Object.entries(p.entries).map(([id, e]) => ({ id, ...e })).sort((a, b) => b.date.localeCompare(a.date) || b.createdAt - a.createdAt);
export const balance = (p) => r2(Object.values(p.entries).reduce((s, e) => s + (e.dir === "gave" ? e.amount : -e.amount), 0));
export const isLate = (p) => !!p.due && p.due < today() && balance(p) !== 0;

export function lendTotals(people) {
  const last = (p) => { const l = loansOf(p)[0]; return l ? l.date + String(l.createdAt).padStart(15, "0") : ""; };
  const list = people.map((p) => ({ p, b: balance(p), late: isLate(p), last: last(p) })).sort((a, b) => b.late - a.late || b.last.localeCompare(a.last));
  const open = list.filter((x) => x.b !== 0);
  return { list, open, done: list.filter((x) => x.b === 0), get: r2(open.reduce((s, x) => s + Math.max(0, x.b), 0)), owe: r2(open.reduce((s, x) => s + Math.max(0, -x.b), 0)) };
}

/** Moves people from one place to another without losing or doubling anything. */
export function mergePeople(incoming, have) {
  const by = new Map(have.map((p) => [p.id, p]));
  let n = 0;
  for (const raw of incoming || []) {
    const p = cleanPerson(raw);
    if (!p) continue;
    const old = by.get(p.id);
    if (!old) { app.store.putPerson(p); n++; continue; }
    const fresh = Object.entries(p.entries).filter(([id]) => !old.entries[id]);
    fresh.forEach(([id, e]) => app.store.putLoan(p.id, id, e));
    if (fresh.length) n++;
  }
  return n;
}

const find = (id) => app.state.people.find((p) => p.id === id);
const named = (n) => app.state.people.find((p) => p.name.toLowerCase() === n.trim().toLowerCase());

/** Saves an entry; `who` is a stored person or { name, phone } for a new one. Returns its undo. */
function addLoan(who, loan, { due, id = app.store.newId(), quiet = false } = {}) {
  const old = who.id ? find(who.id) : named(who.name);
  const p = old || { id: app.store.newId(), kind: "person", name: who.name.trim().slice(0, 60), phone: who.phone || "", due: "", createdAt: Date.now(), entries: {} };
  const after = { ...p, due: due ?? p.due, entries: { ...p.entries, [id]: loan } };
  const cleared = old && balance(after) === 0 && balance(p) !== 0;
  if (balance(after) === 0) after.due = "";
  if (!old) app.store.putPerson(after);
  else { app.store.putLoan(p.id, id, loan); if (after.due !== p.due) app.store.patchPerson(p.id, { due: after.due }); }
  const undo = () => {
    if (!old) app.store.dropPerson(p.id);
    else if (p.entries[id]) app.store.putPerson(p);
    else { app.store.dropLoan(p.id, id); if (after.due !== p.due) app.store.patchPerson(p.id, { due: p.due }); }
  };
  if (!quiet) toast(cleared ? t("ln.all_clear", { n: p.name }) : `${t(loan.dir === "gave" ? "ln.gave" : "ln.got")} · ${p.name} · ${money(loan.amount, cur())}`, { action: t("c.undo"), onAction: undo });
  if (cleared) confetti();
  return undo;
}

export const face = (name, big = "") => `<span class="face ${big}">${esc(([...name.trim()][0] || "?").toUpperCase())}</span>`;
export function dueLabel(p) {
  if (!p.due || balance(p) === 0) return "";
  return p.due < today() ? t("ln.late", { d: fmtDay(p.due) }) : p.due === today() ? t("ln.due_today") : t("ln.due", { d: fmtDay(p.due) });
}
export const lendIcon = (dir) => `<span class="ci sm ${dir === "gave" ? "" : "ok"}">${icon(dir === "gave" ? "up" : "down")}</span>`;

const dueChips = (due) => {
  const td = today(), end = `${ym(td)}-${daysIn(ym(td))}`, nm = addMonths(ym(td), 1);
  const list = [["ln.in_week", addDays(td, 7)], ["ln.month_end", end > td ? end : `${nm}-${daysIn(nm)}`], ["ln.in_month", `${nm}-${String(Math.min(+td.slice(8), daysIn(nm))).padStart(2, "0")}`]];
  return list.map(([k, d]) => `<button type="button" class="chip" data-due="${d}" aria-pressed="${d === due}">${t(k)}</button>`).join("")
    + `<label class="chip chip-date" aria-pressed="${!!due && !list.some(([, d]) => d === due)}">${icon("calendar")}<span>${due ? fmtDay(due) : t("tx.pick")}</span><input type="date" data-duein value="${due}" min="${td}" aria-label="${t("ln.due_t")}"></label>`;
};
/** Chips for a due date; a second tap on the chosen one clears it. */
function dueField(el, start, onSet) {
  let due = start;
  const set = (d) => { due = d; el.innerHTML = dueChips(due); onSet(due); haptic(); };
  el.innerHTML = dueChips(due);
  el.addEventListener("click", (e) => {
    const b = e.target.closest("[data-due]");
    if (b) return set(b.dataset.due === due ? "" : b.dataset.due);
    const i = e.target.closest(".chip-date")?.querySelector("input");
    if (i) try { i.showPicker(); } catch {}
  });
  el.addEventListener("change", (e) => { if (e.target.matches("[data-duein]")) set(e.target.value); });
}

const canPick = () => !!navigator.contacts?.select && isPhone();
async function pickContacts(multiple) {
  try { return (await navigator.contacts.select(["name", "tel"], { multiple })).map((c) => ({ name: c.name?.[0] || c.tel?.[0] || "", phone: c.tel?.[0] || "" })).filter((c) => c.name); }
  catch { toast(t("ln.no_contact"), { kind: "err" }); return []; }
}

// ── add or edit one entry ─────────────────────────────────────
export function openLoan({ person = null, loan = null, dir = "gave", settle = 0 } = {}) {
  dir = loan?.dir || dir;
  let date = loan?.date || today(), due, phone = ""; // due stays undefined until it is touched, so the stored one is kept
  const people = lendTotals(app.state.people).list.map((x) => x.p);
  const el = h(`<form class="tx" autocomplete="off" novalidate>
    <header class="tx-head sheet-drag"><h2>${esc(settle ? t("ln.settle") : person ? person.name : t("ln.add"))}</h2><div data-x="dir"></div>
      <button type="button" class="icon-btn" data-close aria-label="${t("c.close")}">${icon("x")}</button></header>
    ${amtHtml(cur())}
    <div class="tx-side">
      ${person ? "" : `<p class="lab">${t("ln.who")}</p>
      <div class="who-f"><input class="field" data-who maxlength="60" placeholder="${esc(t("ln.name_ph"))}" aria-label="${esc(t("ln.name_ph"))}" enterkeyhint="done">${canPick() ? `<button type="button" class="btn" data-pick>${icon("contact")}${t("ln.contacts")}</button>` : ""}</div>
      <div class="chips" data-people></div>`}
      <p class="lab">${t("tx.when")}</p>
      <div class="chips" data-dates></div>
      ${settle ? "" : `<p class="lab">${t("ln.due_t")}</p><div class="chips" data-dues></div>`}
      <p class="lab">${t("tx.note")}</p>
      <input class="field" data-note maxlength="80" placeholder="${esc(t("tx.note_ph"))}" aria-label="${esc(t("tx.note"))}" value="${esc(loan?.note || "")}" enterkeyhint="done">
      <p class="none">${t("ln.apart")}</p>
    </div>
    ${padHtml()}
    <footer class="tx-foot">
      ${loan ? `<button type="button" class="btn danger" data-del>${icon("trash")}<span>${t("c.delete")}</span></button>` : ""}
      <button type="submit" class="btn solid btn-save"><span>${t(loan ? "tx.save_ch" : "tx.save")}</span><kbd>Enter</kbd></button>
    </footer></form>`);
  const q = (s) => $(s, el);
  const pad = amountPad(el, cur(), loan?.amount || settle);
  const who = q("[data-who]"), note = q("[data-note]");
  pad.tint(dir === "got");
  seg(q('[data-x="dir"]'), [["gave", t("ln.gave")], ["got", t("ln.got")]], dir, (v) => { dir = v; pad.tint(v === "got"); });
  q('[data-x="dir"]').classList.add("seg-type");

  const dates = q("[data-dates]");
  const drawDates = () => {
    const y = addDays(today(), -1), quick = date === today() || date === y;
    dates.innerHTML = `<button type="button" class="chip" data-d="${today()}" aria-pressed="${date === today()}">${t("tx.today")}</button><button type="button" class="chip" data-d="${y}" aria-pressed="${date === y}">${t("tx.yesterday")}</button>
      <label class="chip chip-date" aria-pressed="${!quick}">${icon("calendar")}<span>${quick ? t("tx.pick") : fmtDay(date)}</span><input type="date" value="${date}" aria-label="${t("tx.pick")}"></label>`;
  };
  drawDates();
  dates.addEventListener("click", (e) => { const b = e.target.closest("[data-d]"); if (b) { date = b.dataset.d; drawDates(); haptic(); } else { const i = e.target.closest(".chip-date")?.querySelector("input"); if (i) try { i.showPicker(); } catch {} } });
  dates.addEventListener("change", (e) => { if (e.target.value) { date = e.target.value; drawDates(); } });
  if (!settle) dueField(q("[data-dues]"), person?.due || "", (d) => (due = d));

  if (who) {
    const chips = q("[data-people]");
    const draw = () => {
      const s = who.value.trim().toLowerCase();
      chips.innerHTML = people.filter((p) => !s || p.name.toLowerCase().includes(s)).slice(0, 8).map((p) => `<button type="button" class="chip" data-p="${esc(p.id)}" aria-pressed="${p.name.toLowerCase() === s}">${esc(p.name)}</button>`).join("");
    };
    draw();
    who.addEventListener("input", () => { phone = ""; draw(); });
    chips.addEventListener("click", (e) => { const p = find(e.target.closest("[data-p]")?.dataset.p); if (p) { who.value = p.name; draw(); haptic(); } });
    q("[data-pick]")?.addEventListener("click", async () => { const [c] = await pickContacts(false); if (c) { who.value = c.name; phone = c.phone; draw(); } });
  }
  q("[data-close]").addEventListener("click", () => sheet.close());
  el.addEventListener("submit", (e) => { e.preventDefault(); save(); });
  // the form has no focusable submit when it holds the focus itself, so Enter is handled here
  el.addEventListener("keydown", (e) => { if (e.key === "Enter" && !e.target.closest("button")) { e.preventDefault(); save(); } });
  function save() {
    if (!(pad.value > 0)) return pad.nudge();
    if (who && !who.value.trim()) { who.focus(); who.classList.remove("shake"); void who.offsetWidth; who.classList.add("shake"); return; }
    const rec = { dir, amount: pad.value, date, note: note.value.trim(), createdAt: loan?.createdAt || Date.now() };
    addLoan(person || { name: who.value, phone }, rec, { due, id: loan?.id });
    haptic(18); sheet.close();
  }
  const del = q("[data-del]");
  if (del) armed(del, t("tx.confirm"), () => {
    const { id, ...rec } = loan;
    app.store.dropLoan(person.id, id);
    toast(t("l.deleted", { v: money(loan.amount, cur()) }), { action: t("c.undo"), onAction: () => app.store.putLoan(person.id, id, rec) });
    sheet.close();
  });
  const sheet = openSheet(el, { label: t("ln.add"), width: 840 });
  el.tabIndex = -1;
  setTimeout(() => { if (!isPhone()) (who || el).focus({ preventScroll: true }); }, 80);
}

// ── split a bill ──────────────────────────────────────────────
export function openSplit() {
  const c = cur(), S = app.state.settings;
  const known = lendTotals(app.state.people).list.map((x) => x.p).slice(0, 12);
  let who = []; // { name, phone }
  let mine = true;
  const cat = "food", ways = () => who.length + 1;
  const unit = c === "JPY" ? 1 : 100;
  const each = () => Math.floor((pad.value / ways()) * unit + 1e-6) / unit;
  const has = (n) => who.findIndex((w) => w.name.toLowerCase() === n.toLowerCase());
  const el = h(`<form class="tx" autocomplete="off" novalidate>
    <header class="tx-head sheet-drag"><h2>${t("ln.split")}</h2><button type="button" class="icon-btn" data-close aria-label="${t("c.close")}">${icon("x")}</button></header>
    ${amtHtml(c)}
    <div class="tx-side">
      <p class="lab">${t("ln.pick_ppl")}</p>
      <div class="chips" data-people></div>
      <div class="who-f"><input class="field" data-who maxlength="60" placeholder="${esc(t("ln.name_ph"))}" aria-label="${esc(t("ln.name_ph"))}" enterkeyhint="done"><button type="button" class="btn" data-add aria-label="${esc(t("c.add"))}">${icon("plus")}</button>${canPick() ? `<button type="button" class="btn" data-pick>${icon("contact")}${t("ln.contacts")}</button>` : ""}</div>
      <p class="split-e" data-each></p>
      <p class="lab">${t("tx.note")}</p>
      <input class="field" data-note maxlength="80" placeholder="${esc(t("tx.note_ph"))}" aria-label="${esc(t("tx.note"))}" enterkeyhint="done">
      <label class="check"><input type="checkbox" data-mine checked><span data-minel></span></label>
    </div>
    ${padHtml()}
    <footer class="tx-foot"><button type="submit" class="btn solid btn-save"><span>${t("ln.split_go")}</span><kbd>Enter</kbd></button></footer></form>`);
  const q = (s) => $(s, el), chips = q("[data-people]"), inp = q("[data-who]");
  const draw = () => {
    const extra = who.filter((w) => !known.some((p) => p.name.toLowerCase() === w.name.toLowerCase()));
    chips.innerHTML = `<span class="chip" aria-pressed="true">${t("ln.me")}</span>` + [...known, ...extra].map((p) => `<button type="button" class="chip" data-n="${esc(p.name)}" data-ph="${esc(p.phone)}" aria-pressed="${has(p.name) >= 0}">${esc(p.name)}</button>`).join("");
    sums();
  };
  const sums = () => {
    const e = each(), my = r2(pad.value - e * who.length);
    q("[data-each]").innerHTML = pad.value > 0 && who.length ? `${icon("split")}<b>${esc(t("ln.each", { v: money(e, c) }))}</b>` : "";
    q("[data-minel]").textContent = t("ln.log_mine", { v: money(who.length ? my : 0, c), c: catById(S, cat).name });
  };
  const toggle = (name, phone = "") => { name = name.trim(); if (!name) return; const i = has(name); if (i >= 0) who.splice(i, 1); else who.push({ name, phone }); draw(); haptic(); };
  const typed = () => { const n = inp.value.trim(); if (n && has(n) < 0) toggle(n); inp.value = ""; };
  const pad = amountPad(el, c, 0, { onChange: () => queueMicrotask(sums) });
  draw();
  chips.addEventListener("click", (e) => { const b = e.target.closest("[data-n]"); if (b) toggle(b.dataset.n, b.dataset.ph); });
  q("[data-add]").addEventListener("click", typed);
  q("[data-pick]")?.addEventListener("click", async () => (await pickContacts(true)).forEach((p) => has(p.name) < 0 && toggle(p.name, p.phone)));
  q("[data-mine]").addEventListener("change", (e) => (mine = e.target.checked));
  q("[data-close]").addEventListener("click", () => sheet.close());
  el.addEventListener("submit", (e) => { e.preventDefault(); save(); });
  el.addEventListener("keydown", (e) => { if (e.key !== "Enter" || e.target.closest("button")) return; e.preventDefault(); e.target === inp && inp.value.trim() ? typed() : save(); });
  function save() {
    typed();
    if (!(pad.value > 0) || !(each() > 0)) return pad.nudge();
    if (!who.length) { inp.focus(); inp.classList.remove("shake"); void inp.offsetWidth; inp.classList.add("shake"); return; }
    const e = each(), total = pad.value, note = q("[data-note]").value.trim(), now = Date.now(), my = r2(total - e * who.length);
    const undo = who.map((w) => addLoan(w, { dir: "gave", amount: e, date: today(), note, createdAt: now }, { quiet: true }));
    const id = mine && my > 0 ? app.store.newId() : null;
    if (id) app.store.add({ id, type: "expense", amount: my, category: cat, date: today(), method: localStorage.getItem("cvx:method") || "upi", note, createdAt: now });
    toast(t("ln.split_done", { v: money(total, c), e: money(e, c) }), { action: t("c.undo"), duration: 7000, onAction: () => { undo.forEach((f) => f()); if (id) app.store.remove(id); } });
    haptic(18); sheet.close();
  }
  const sheet = openSheet(el, { label: t("ln.split"), width: 840 });
  el.tabIndex = -1;
  setTimeout(() => { if (!isPhone()) el.focus({ preventScroll: true }); }, 80);
}

// ── one person ────────────────────────────────────────────────
export function openPerson(id) {
  const el = h(`<div class="who" data-who-page></div>`);
  let editing = false;
  const then = (f) => { sheet.close(); setTimeout(f, 120); };
  function draw() {
    const p = find(id);
    if (!p) return sheet?.close();
    const b = balance(p), c = cur(), list = loansOf(p), late = isLate(p), due = dueLabel(p);
    if (editing) return;
    el.innerHTML = `
      <header class="who-h sheet-drag">${face(p.name, "lg")}<div><h2>${esc(p.name)}</h2>${p.phone ? `<a class="none" href="tel:${esc(p.phone)}">${esc(p.phone)}</a>` : ""}</div>
        ${list.length ? `<button type="button" class="icon-btn" data-act="share" aria-label="${esc(t("ln.share"))}" data-tip="${esc(t("ln.share"))}">${icon("share")}</button>` : ""}
        <button type="button" class="icon-btn" data-act="edit" aria-label="${esc(t("ln.edit"))}" data-tip="${esc(t("ln.edit"))}">${icon("edit")}</button>
        <button type="button" class="icon-btn" data-act="close" aria-label="${t("c.close")}">${icon("x")}</button></header>
      <div class="who-b"><span class="ct">${t(b === 0 ? "ln.settled" : b > 0 ? "ln.get" : "ln.owe")}</span><b class="${b > 0 ? "ok" : b < 0 ? "bad" : ""}">${money(Math.abs(b), c)}</b>
        ${b !== 0 ? `<button type="button" class="chip ${late ? "late" : ""}" data-act="due">${icon("bell")}${esc(due || t("ln.add_due"))}</button>` : ""}</div>
      <div class="chips" data-dues hidden></div>
      <div class="btn-row who-a">
        ${b !== 0 ? `<button type="button" class="btn solid" data-act="settle">${icon("check")}${t("ln.settle")}</button>` : ""}
        <button type="button" class="btn" data-act="gave">${icon("up")}${t("ln.gave")}</button><button type="button" class="btn" data-act="got">${icon("down")}${t("ln.got")}</button>
        ${b > 0 ? `<button type="button" class="btn" data-act="remind">${icon("chat")}${t("ln.remind")}</button>` : ""}</div>
      <ul class="who-l">${list.map((l) => `<li><button type="button" data-loan="${esc(l.id)}">${lendIcon(l.dir)}<span>${esc(l.note || t(l.dir === "gave" ? "ln.gave" : "ln.got"))}<small>${relDay(l.date)}</small></span><b class="${l.dir === "got" ? "ok" : ""}">${l.dir === "gave" ? "" : "+"}${money(l.amount, c)}</b></button></li>`).join("") || `<li class="none">${t("ln.no_entries")}</li>`}</ul>`;
    dueField($("[data-dues]", el), p.due, (d) => app.store.patchPerson(id, { due: d }));
  }
  function edit() {
    const p = find(id);
    editing = true;
    el.innerHTML = `<form class="who-e" autocomplete="off"><h2>${t("ln.edit")}</h2>
      <input class="field" name="name" maxlength="60" required value="${esc(p.name)}" placeholder="${esc(t("ln.name_ph"))}" aria-label="${esc(t("ln.name_ph"))}">
      <input class="field" name="phone" type="tel" maxlength="24" value="${esc(p.phone)}" placeholder="${esc(t("ln.phone"))}" aria-label="${esc(t("ln.phone"))}">
      <div class="btn-row"><button type="button" class="btn danger" data-rm>${icon("trash")}<span>${t("c.delete")}</span></button><button class="btn solid" type="submit">${t("tx.save_ch")}</button></div></form>`;
    const f = $("form", el);
    f.addEventListener("submit", (e) => {
      e.preventDefault();
      const name = f.elements.name.value.trim();
      if (!name) return;
      app.store.patchPerson(id, { name, phone: f.elements.phone.value.trim() });
      editing = false; draw();
    });
    armed($("[data-rm]", el), t("tx.confirm"), () => {
      const old = find(id);
      app.store.dropPerson(id);
      toast(t("s.removed", { n: old.name }), { action: t("c.undo"), duration: 8000, onAction: () => app.store.putPerson(old) });
      sheet.close();
    });
    if (!isPhone()) f.elements.name.focus();
  }
  el.addEventListener("click", (e) => {
    const l = e.target.closest("[data-loan]"), act = e.target.closest("[data-act]")?.dataset.act, p = find(id);
    if (!p) return;
    if (l) return then(() => openLoan({ person: p, loan: loansOf(p).find((x) => x.id === l.dataset.loan) }));
    const b = balance(p);
    if (act === "close") sheet.close();
    if (act === "edit") edit();
    if (act === "due") { const d = $("[data-dues]", el); d.hidden = !d.hidden; }
    if (act === "gave" || act === "got") then(() => openLoan({ person: p, dir: act }));
    if (act === "settle") then(() => openLoan({ person: p, dir: b > 0 ? "got" : "gave", settle: Math.abs(b) }));
    if (act === "remind") send(t("ln.msg", { n: p.name.split(" ")[0], v: money(b, cur()) }));
    if (act === "share") send([p.name, ...loansOf(p).reverse().map((x) => `${fmtDay(x.date)} · ${t(x.dir === "gave" ? "ln.s_gave" : "ln.s_got", { v: money(x.amount, cur()) })}${x.note ? " · " + x.note : ""}`), b === 0 ? t("ln.settled") : t(b > 0 ? "ln.s_get" : "ln.s_owe", { v: money(Math.abs(b), cur()) })].join("\n"));
  });
  let sheet = null;
  draw();
  addEventListener("cvx:people", draw);
  sheet = openSheet(el, { label: find(id)?.name || "", width: 520, onClose: () => removeEventListener("cvx:people", draw) });
}

/** The phone's share menu where there is one, otherwise the clipboard. */
export async function send(text) {
  if (navigator.share && isPhone()) { try { await navigator.share({ text }); } catch {} return; }
  try { await navigator.clipboard.writeText(text); toast(t("ln.copied")); } catch { toast(text, { duration: 9000 }); }
}

/** A short burst when someone is fully paid off. */
export function confetti() {
  if (matchMedia("(prefers-reduced-motion: reduce)").matches) return;
  const box = h(`<div class="party" aria-hidden="true"></div>`), cols = ["var(--accent)", "var(--ok)", "var(--text)", "var(--warn-f)"];
  document.body.append(box);
  for (let i = 0; i < 46; i++) {
    const s = i % 2 ? 1 : -1, b = document.createElement("i");
    b.style.cssText = `left:${s < 0 ? 12 : 88}%;background:${cols[i % 4]};width:${5 + Math.random() * 6}px;height:${4 + Math.random() * 6}px`;
    box.append(b);
    const x = -s * (60 + Math.random() * innerWidth * .42), up = -(innerHeight * (.35 + Math.random() * .4)), rot = (Math.random() - .5) * 1400;
    b.animate([{ transform: "none", opacity: 1, easing: "cubic-bezier(.15,.7,.4,1)" }, { transform: `translate(${x * .7}px,${up}px) rotate(${rot * .5}deg)`, opacity: 1, offset: .42, easing: "cubic-bezier(.5,0,.9,.6)" }, { transform: `translate(${x}px,${innerHeight * .35}px) rotate(${rot}deg)`, opacity: 0 }], { duration: 1500 + Math.random() * 800, delay: Math.random() * 140, fill: "both" });
  }
  setTimeout(() => box.remove(), 2600);
}
