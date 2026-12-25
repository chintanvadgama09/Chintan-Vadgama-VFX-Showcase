// The big amount with its calculator keypad, shared by the entry, lending and split sheets.
import { $, esc, haptic } from "./ui.js";
import { icon } from "./icons.js";
import { money, sym } from "./data.js";

const KEYS = ["1", "2", "3", "back", "4", "5", "6", "+", "7", "8", "9", "-", ".", "0", "00", "="];

export function evaluate(expr) {
  const parts = String(expr).match(/[+-]?[\d.]+/g);
  if (!parts) return 0;
  return Math.round(parts.reduce((s, p) => s + (parseFloat(p) || 0), 0) * 100) / 100;
}
export const trimNum = (v) => String(Math.round(v * 100) / 100);

export const amtHtml = (cur) => `<div class="tx-amt-wrap">
      <div class="tx-amt" data-amt><span class="tx-cur">${esc(sym(cur))}</span><span class="tx-expr" data-expr></span><span class="caret"></span></div>
      <div class="tx-eval" data-eval></div>
    </div>`;
export const padHtml = () => `<div class="keypad" data-pad>${KEYS.map((k) => `<button type="button" class="key${/[+\-=]|back/.test(k) ? " op" : ""}" data-k="${k}" aria-label="${k === "back" ? "Backspace" : k}">${k === "back" ? icon("back") : k === "-" ? "−" : k}</button>`).join("")}</div>`;

/** Wires up amtHtml + padHtml inside `el`. */
export function amountPad(el, cur, start = 0, { onChange } = {}) {
  let expr = start > 0 ? trimNum(start) : "", prevShown = "";
  const amtEl = $("[data-amt]", el), exprEl = $("[data-expr]", el), evalEl = $("[data-eval]", el);
  const grp = new Intl.NumberFormat(cur === "INR" ? "en-IN" : "en-US");
  const fmtSeg = (s) => { if (!s) return ""; const [i, f] = s.split("."); return (i ? grp.format(+i) : "0") + (s.includes(".") ? "." + f : ""); };
  const pretty = (e) => e.split(/([+-])/).map((p) => (p === "+" || p === "-" ? (p === "-" ? " − " : " + ") : fmtSeg(p))).join("");

  function render() {
    const shown = pretty(expr);
    const keep = shown.startsWith(prevShown) ? prevShown.length : 0;
    exprEl.innerHTML = [...shown].map((c, i) => `<span class="ch${i >= keep ? " new" : ""}">${c === " " ? "&nbsp;" : esc(c)}</span>`).join("");
    prevShown = shown;
    amtEl.classList.toggle("empty", !expr);
    amtEl.dataset.len = shown.length > 12 ? "xl" : shown.length > 8 ? "l" : "";
    evalEl.textContent = /\d[+-]/.test(expr) ? "= " + money(evaluate(expr), cur, { dec: 2 }) : "";
    onChange?.(evaluate(expr));
  }
  function nudge() { amtEl.classList.remove("shake"); void amtEl.offsetWidth; amtEl.classList.add("shake"); haptic(20); }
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
    render();
  }
  $("[data-pad]", el).addEventListener("click", (e) => { const b = e.target.closest("[data-k]"); if (b) press(b.dataset.k); });
  // a physical keyboard types straight into the amount, unless a field has the focus
  el.addEventListener("keydown", (e) => {
    if (e.target.closest("input") || e.metaKey || e.ctrlKey || e.altKey) return;
    const k = e.key === "Backspace" ? "back" : e.key;
    if (!KEYS.includes(k)) return;
    e.preventDefault(); press(k);
    const b = $(`[data-k="${k}"]`, el); b.classList.add("hit"); setTimeout(() => b.classList.remove("hit"), 120);
  });
  render();
  return { get value() { return evaluate(expr); }, nudge, render, tint: (on) => amtEl.classList.toggle("inc", on) };
}
