// Add / edit entry sheet with a calculator keypad.
import { app } from "./ctx.js";
import { $, $$, h, esc, openSheet, seg, toast, haptic, armed, isPhone } from "./ui.js";
import { icon } from "./icons.js";
import { catList, catById, METHODS, methodName, money, sym, today, addDays, fmtDay, relDay } from "./data.js";
import { t } from "./i18n.js";

const KEYS = ["1", "2", "3", "back", "4", "5", "6", "+", "7", "8", "9", "-", ".", "0", "00", "="];
const mem = { get: (k, d) => { try { return localStorage.getItem("cvx:" + k) || d; } catch { return d; } }, set: (k, v) => { try { localStorage.setItem("cvx:" + k, v); } catch {} } };

export function evaluate(expr) {
  const parts = String(expr).match(/[+-]?[\d.]+/g);
  if (!parts) return 0;
  return Math.round(parts.reduce((s, p) => s + (parseFloat(p) || 0), 0) * 100) / 100;
}
const trimNum = (v) => String(Math.round(v * 100) / 100);

export function openTxn(existing = null, preset = {}) {
  const S = app.state.settings, cur = S.currency;
  let type = existing?.type || preset.type || "expense";
  let expr = existing ? trimNum(existing.amount) : "";
  let category = existing?.category || preset.category || null;
  let date = existing?.date || preset.date || today();
  let method = existing?.method || mem.get("method", "upi");
  let prevShown = "";

  const grp = new Intl.NumberFormat(cur === "INR" ? "en-IN" : "en-US");
  const fmtSeg = (s) => { if (!s) return ""; const [i, f] = s.split("."); return (i ? grp.format(+i) : "0") + (s.includes(".") ? "." + f : ""); };
  const pretty = (e) => e.split(/([+-])/).map((p) => (p === "+" || p === "-" ? (p === "-" ? " − " : " + ") : fmtSeg(p))).join("");

  const el = h(`<form class="tx" autocomplete="off" novalidate>
    <header class="tx-head sheet-drag">
      <div data-x="type"></div>
      <span class="tx-title">${t(existing ? "tx.edit" : "tx.new")}</span>
      <button type="button" class="icon-btn" data-close aria-label="${t("c.close")}">${icon("x")}</button>
    </header>
    <div class="tx-amt-wrap">
      <div class="tx-amt" data-amt><span class="tx-cur">${esc(sym(cur))}</span><span class="tx-expr" data-expr></span><span class="caret"></span></div>
      <div class="tx-eval" data-eval></div>
    </div>
    <div class="tx-side">
      <p class="k k-sub">${t("tx.category")}</p>
      <div class="chips cats" data-cats role="radiogroup" aria-label="${t("tx.category")}"></div>
      <p class="k k-sub">${t("tx.when")}</p>
      <div class="chips" data-dates>
        <button type="button" class="chip" data-d="${today()}">${t("tx.today")}</button>
        <button type="button" class="chip" data-d="${addDays(today(), -1)}">${t("tx.yesterday")}</button>
        <label class="chip chip-date" data-dpick>${icon("calendar")}<span data-dlabel>${t("tx.pick")}</span><input type="date" data-dinput aria-label="${t("tx.pick")}"></label>
      </div>
      <p class="k k-sub">${t("tx.paid")}</p>
      <div class="chips" data-methods>${METHODS.map((id) => `<button type="button" class="chip" data-m="${id}">${methodName(id)}</button>`).join("")}</div>
      <p class="k k-sub">${t("tx.note")}</p>
      <input class="field" data-note maxlength="80" placeholder="${esc(t("tx.note_ph"))}" value="${esc(existing?.note || "")}" enterkeyhint="done">
    </div>
    <div class="keypad" data-pad>${KEYS.map((k) => `<button type="button" class="key${/[+\-=]|back/.test(k) ? " op" : ""}" data-k="${k}" aria-label="${k === "back" ? "Backspace" : k}">${k === "back" ? icon("back") : k === "-" ? "−" : k}</button>`).join("")}</div>
    <footer class="tx-foot">
      ${existing ? `<button type="button" class="btn danger" data-del>${icon("trash")}<span>${t("c.delete")}</span></button>` : ""}
      <button type="submit" class="btn-save" data-save><span>${t(existing ? "tx.save_ch" : "tx.save")}</span>${icon("arrow")}</button>
    </footer>
  </form>`);

  const q = (s) => $(s, el);
  const amtEl = q("[data-amt]"), exprEl = q("[data-expr]"), evalEl = q("[data-eval]"), catsEl = q("[data-cats]"), noteEl = q("[data-note]"), dinput = q("[data-dinput]");

  function renderAmt() {
    const shown = pretty(expr);
    const keep = shown.startsWith(prevShown) ? prevShown.length : 0;
    exprEl.innerHTML = [...shown].map((c, i) => `<span class="ch${i >= keep ? " new" : ""}">${c === " " ? "&nbsp;" : esc(c)}</span>`).join("");
    prevShown = shown;
    amtEl.classList.toggle("empty", !expr);
    amtEl.dataset.len = shown.length > 12 ? "xl" : shown.length > 8 ? "l" : "";
    amtEl.classList.toggle("inc", type === "income");
    const hasOp = /\d[+-]/.test(expr);
    evalEl.textContent = hasOp ? "= " + money(evaluate(expr), cur, { dec: 2 }) : "";
  }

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

  function press(k) {
    const last = expr.split(/[+-]/).pop();
    if (k === "back") expr = expr.slice(0, -1);
    else if (k === "=") { const v = evaluate(expr); expr = v > 0 ? trimNum(v) : ""; prevShown = ""; }
    else if (k === "+" || k === "-") { if (!expr) return nudge(); expr = /[+-]$/.test(expr) ? expr.slice(0, -1) + k : expr + k; }
    else if (k === ".") { if (last.includes(".")) return nudge(); expr += last === "" ? "0." : "."; }
    else {
      if (last.includes(".") && last.split(".")[1].length >= 2) return nudge();
      if (last.replace(".", "").length >= 9) return nudge();
      if (last === "0") expr = expr.slice(0, -1);
      if (k === "00" && (last === "" || last === "0")) k = "0";
      expr += k;
    }
    haptic(6);
    renderAmt();
  }
  function nudge() { amtEl.classList.remove("shake"); void amtEl.offsetWidth; amtEl.classList.add("shake"); haptic(20); }
  function flashKey(k) { const b = q(`[data-k="${k}"]`); if (!b) return; b.classList.add("hit"); setTimeout(() => b.classList.remove("hit"), 120); }

  // ── events
  const typeSeg = seg(q('[data-x="type"]'), [["expense", t("tx.expense")], ["income", t("tx.income")]], type, (v) => { type = v; renderCats(true); renderAmt(); });
  q('[data-x="type"]').classList.add("seg-type");
  q("[data-pad]").addEventListener("click", (e) => { const b = e.target.closest("[data-k]"); if (b) press(b.dataset.k); });
  catsEl.addEventListener("click", (e) => { const b = e.target.closest("[data-c]"); if (!b) return; category = b.dataset.c; $$("[data-c]", catsEl).forEach((x) => { x.setAttribute("aria-pressed", x === b); x.setAttribute("aria-checked", x === b); }); haptic(); });
  q("[data-dates]").addEventListener("click", (e) => { const b = e.target.closest("[data-d]"); if (b) { date = b.dataset.d; renderDate(); haptic(); } });
  q("[data-dpick]").addEventListener("click", () => { try { dinput.showPicker(); } catch {} });
  dinput.addEventListener("change", () => { if (dinput.value) { date = dinput.value; renderDate(); } });
  q("[data-methods]").addEventListener("click", (e) => { const b = e.target.closest("[data-m]"); if (b) { method = b.dataset.m; pressMark(q("[data-methods]"), "data-m", method); haptic(); } });
  q("[data-close]").addEventListener("click", () => sheet.close());
  el.addEventListener("submit", (e) => { e.preventDefault(); save(); });
  el.addEventListener("keydown", (e) => {
    if (e.target === noteEl || e.target === dinput) { if (e.key === "Enter") { e.preventDefault(); save(); } return; }
    if (e.metaKey || e.ctrlKey || e.altKey) return;
    let k = e.key;
    if (k === "Backspace") k = "back";
    if (k === "Enter") { e.preventDefault(); return save(); }
    if (k === "*" || k === "x") return;
    if (KEYS.includes(k) && k !== "back" || k === "back") { e.preventDefault(); press(k); flashKey(k); }
  });

  function save() {
    const amount = evaluate(expr);
    if (!(amount > 0)) return nudge();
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

  renderCats(false); renderDate(); pressMark(q("[data-methods]"), "data-m", method); renderAmt();
  el.dataset.type = type;
  const sheet = openSheet(el, { label: t(existing ? "tx.edit_l" : "app.new_entry"), width: 820 });
  // focus the form so physical keyboards type straight into the amount
  el.tabIndex = -1;
  setTimeout(() => { if (!isPhone()) el.focus({ preventScroll: true }); }, 80);
  return sheet;
}
