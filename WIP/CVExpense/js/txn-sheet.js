// Add / edit entry sheet with a calculator keypad.
import { app } from "./ctx.js";
import { $, $$, h, esc, openSheet, seg, toast, haptic, armed, isPhone } from "./ui.js";
import { icon } from "./icons.js";
import { catList, catById, METHODS, methodName, money, today, addDays, fmtDay, relDay } from "./data.js";
import { amtHtml, padHtml, amountPad } from "./pad.js";
import { t } from "./i18n.js";

const mem = { get: (k, d) => { try { return localStorage.getItem("cvx:" + k) || d; } catch { return d; } }, set: (k, v) => { try { localStorage.setItem("cvx:" + k, v); } catch {} } };

export function openTxn(existing = null, preset = {}) {
  const S = app.state.settings, cur = S.currency;
  let type = existing?.type || preset.type || "expense";
  let category = existing?.category || preset.category || null;
  let date = existing?.date || preset.date || today();
  let method = existing?.method || mem.get("method", "upi");

  const el = h(`<form class="tx" autocomplete="off" novalidate>
    <header class="tx-head sheet-drag">
      <h2>${t(existing ? "tx.edit" : "tx.new")}</h2>
      <div data-x="type"></div>
      <button type="button" class="icon-btn" data-close aria-label="${t("c.close")}">${icon("x")}</button>
    </header>
    ${amtHtml(cur)}
    <div class="tx-side">
      <p class="lab">${t("tx.category")}</p>
      <div class="chips cats" data-cats role="radiogroup" aria-label="${t("tx.category")}"></div>
      <p class="lab">${t("tx.when")}</p>
      <div class="chips" data-dates>
        <button type="button" class="chip" data-d="${today()}">${t("tx.today")}</button>
        <button type="button" class="chip" data-d="${addDays(today(), -1)}">${t("tx.yesterday")}</button>
        <label class="chip chip-date" data-dpick>${icon("calendar")}<span data-dlabel>${t("tx.pick")}</span><input type="date" data-dinput aria-label="${t("tx.pick")}"></label>
      </div>
      <p class="lab">${t("tx.paid")}</p>
      <div class="chips" data-methods>${METHODS.map((id) => `<button type="button" class="chip" data-m="${id}">${methodName(id)}</button>`).join("")}</div>
      <p class="lab">${t("tx.note")}</p>
      <input class="field" data-note maxlength="80" placeholder="${esc(t("tx.note_ph"))}" value="${esc(existing?.note || "")}" enterkeyhint="done">
    </div>
    ${padHtml()}
    <footer class="tx-foot">
      ${existing ? `<button type="button" class="btn danger" data-del>${icon("trash")}<span>${t("c.delete")}</span></button>` : ""}
      <button type="submit" class="btn solid btn-save" data-save><span>${t(existing ? "tx.save_ch" : "tx.save")}</span><kbd>Enter</kbd></button>
    </footer>
  </form>`);

  const q = (s) => $(s, el);
  const catsEl = q("[data-cats]"), noteEl = q("[data-note]"), dinput = q("[data-dinput]");

  const pad = amountPad(el, cur, existing?.amount || 0);
  pad.tint(type === "income");

  function renderCats(animate) {
    const list = catList(S, type);
    if (!list.some((c) => c.id === category)) category = mem.get("cat:" + type, list[0].id);
    if (!list.some((c) => c.id === category)) category = list[0].id;
    catsEl.innerHTML = list.map((c, i) => `<button type="button" class="chip cat${animate ? " pop" : ""}" role="radio" style="--c:${c.color};--i:${i}" data-c="${c.id}" aria-pressed="${c.id === category}" aria-checked="${c.id === category}">${icon(c.icon)}<span>${esc(c.name)}</span></button>`).join("");
  }
  const pressMark = (root, attr, val) => $$(`[${attr}]`, root).forEach((b) => b.setAttribute("aria-pressed", b.getAttribute(attr) === val));
  function renderDate() {
    const isQuick = date === today() || date === addDays(today(), -1);
    pressMark(q("[data-dates]"), "data-d", isQuick ? date : "");
    q("[data-dpick]").setAttribute("aria-pressed", !isQuick);
    q("[data-dlabel]").textContent = isQuick ? t("tx.pick") : fmtDay(date);
    dinput.value = date;
  }

  // ── events
  const typeSeg = seg(q('[data-x="type"]'), [["expense", t("tx.expense")], ["income", t("tx.income")]], type, (v) => { type = v; renderCats(true); pad.tint(v === "income"); });
  q('[data-x="type"]').classList.add("seg-type");
  catsEl.addEventListener("click", (e) => { const b = e.target.closest("[data-c]"); if (!b) return; category = b.dataset.c; $$("[data-c]", catsEl).forEach((x) => { x.setAttribute("aria-pressed", x === b); x.setAttribute("aria-checked", x === b); }); haptic(); });
  q("[data-dates]").addEventListener("click", (e) => { const b = e.target.closest("[data-d]"); if (b) { date = b.dataset.d; renderDate(); haptic(); } });
  q("[data-dpick]").addEventListener("click", () => { try { dinput.showPicker(); } catch {} });
  dinput.addEventListener("change", () => { if (dinput.value) { date = dinput.value; renderDate(); } });
  q("[data-methods]").addEventListener("click", (e) => { const b = e.target.closest("[data-m]"); if (b) { method = b.dataset.m; pressMark(q("[data-methods]"), "data-m", method); haptic(); } });
  q("[data-close]").addEventListener("click", () => sheet.close());
  el.addEventListener("submit", (e) => { e.preventDefault(); save(); });
  el.addEventListener("keydown", (e) => {
    if (e.target === noteEl || e.target === dinput) { if (e.key === "Enter") { e.preventDefault(); save(); } return; }
    if (e.key === "Enter") { e.preventDefault(); save(); }
  });

  function save() {
    const amount = pad.value;
    if (!(amount > 0)) return pad.nudge();
    const fields = { type, amount, category, date, method, note: noteEl.value.trim() };
    const c = catById(S, category);
    mem.set("cat:" + type, category); mem.set("method", method);
    if (existing) {
      app.store.update(existing.id, { ...fields, updatedAt: Date.now() });
      toast(`${t("tx.updated")} · ${c.name} · ${money(amount, cur)}`);
    } else {
      const rec = { id: app.store.newId(), ...fields, createdAt: Date.now() };
      app.store.add(rec);
      toast(`${t(type === "income" ? "tx.income" : "tx.saved")} · ${c.name} · ${money(amount, cur)}${date !== today() ? " · " + relDay(date) : ""}`, { action: t("c.undo"), onAction: () => app.store.remove(rec.id) });
    }
    haptic(18);
    sheet.close();
  }

  const del = q("[data-del]");
  if (del) armed(del, t("tx.confirm"), () => {
    const snap = { ...existing };
    app.store.remove(existing.id);
    toast(t("tx.deleted"), { action: t("c.undo"), onAction: () => app.store.add(snap) });
    sheet.close();
  });

  renderCats(false); renderDate(); pressMark(q("[data-methods]"), "data-m", method);
  el.dataset.type = type;
  const sheet = openSheet(el, { label: t(existing ? "tx.edit_l" : "app.new_entry"), width: 840 });
  // focus the form so physical keyboards type straight into the amount
  el.tabIndex = -1;
  setTimeout(() => { if (!isPhone()) el.focus({ preventScroll: true }); }, 80);
  return sheet;
}
