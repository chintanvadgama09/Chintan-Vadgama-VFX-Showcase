// UI primitives: DOM helpers, odometer, change chips, tooltips, segmented control, sheets, toasts.
import { icon } from "./icons.js";

export const $ = (s, r = document) => r.querySelector(s);
export const $$ = (s, r = document) => [...r.querySelectorAll(s)];
export const h = (html) => { const t = document.createElement("template"); t.innerHTML = html.trim(); return t.content.firstElementChild; };
export const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
export const reduced = () => matchMedia("(prefers-reduced-motion: reduce)").matches;
export const isPhone = () => matchMedia("(max-width: 760px)").matches;
export const haptic = (ms = 8) => { try { if (navigator.vibrate && isPhone() && navigator.userActivation?.hasBeenActive !== false) navigator.vibrate(ms); } catch {} };
/** Collect [data-o] (odometers) and [data-x] (other refs) inside a root. */
export function refs(root) {
  const o = {}, x = {};
  $$("[data-o]", root).forEach((e) => (o[e.dataset.o] = e));
  $$("[data-x]", root).forEach((e) => (x[e.dataset.x] = e));
  return { o, x };
}

// ── odometer: digits roll like a mechanical counter ───────────
const STRIP = Array.from({ length: 10 }, (_, i) => `<span>${i}</span>`).join("");
export function odometer(el, text, { delay = 0 } = {}) {
  if (!el) return;
  text = String(text);
  if (el._odo === text) return;
  const shape = (s) => s.replace(/\d/g, "0");
  const rebuild = shape(el._odo || "") !== shape(text);
  if (rebuild) {
    el.innerHTML = `<span class="sr"></span>` + [...text].map((c) => (/\d/.test(c) ? `<span class="odo-d" aria-hidden="true"><span class="odo-s">${STRIP}</span></span>` : `<span class="odo-c" aria-hidden="true">${esc(c)}</span>`)).join("");
    void el.offsetWidth; // commit start position (0) so the roll animates
  }
  el.firstChild.textContent = text;
  const digits = text.match(/\d/g) || [];
  const strips = el.querySelectorAll(".odo-s");
  const n = strips.length;
  strips.forEach((s, i) => {
    s.style.transitionDelay = `${delay + (n - 1 - i) * 38}ms`;
    s.style.transform = `translateY(${-digits[i] * 10}%)`;
  });
  el._odo = text;
}

// ── change chip: arrow + percent, coloured by whether it's good news ──
export function delta(ch, { goodUp = false, label } = {}) {
  if (ch == null || !isFinite(ch)) return "";
  const p = Math.round(ch * 1000) / 10;
  const dir = p > 0 ? "up" : p < 0 ? "down" : "flat";
  const good = p === 0 ? "" : (p > 0) === goodUp ? "good" : "bad";
  return `<span class="delta ${good}">${icon(dir)}${label ?? (Math.abs(p) >= 1000 ? "999+" : Math.abs(p).toFixed(1)) + "%"}</span>`;
}

// ── hover / focus tooltip for anything with data-tip ──────────
export function initTips() {
  const tip = h(`<div id="tip" role="tooltip"></div>`);
  document.body.append(tip);
  let cur = null;
  const hide = () => { cur = null; tip.classList.remove("in"); };
  const show = (n) => {
    if (!n || !n.dataset.tip) return hide();
    if (n === cur) return;
    cur = n;
    tip.textContent = n.dataset.tip;
    const r = n.getBoundingClientRect(), side = n.dataset.side === "right";
    const w = tip.offsetWidth, ht = tip.offsetHeight;
    const x = side ? r.right + 10 : Math.max(8, Math.min(innerWidth - w - 8, r.left + r.width / 2 - w / 2));
    const y = side ? r.top + r.height / 2 - ht / 2 : r.top - ht - 8 < 4 ? r.bottom + 8 : r.top - ht - 8;
    tip.style.left = x + "px"; tip.style.top = y + "px";
    tip.classList.add("in");
  };
  document.addEventListener("pointerover", (e) => { if (e.pointerType === "mouse") show(e.target.closest?.("[data-tip]")); });
  document.addEventListener("focusin", (e) => { if (e.target.matches?.(":focus-visible")) show(e.target.closest("[data-tip]")); });
  document.addEventListener("focusout", hide);
  document.addEventListener("pointerdown", hide);
  addEventListener("scroll", hide, { passive: true, capture: true });
  addEventListener("hashchange", hide);
}

// ── segmented control with sliding indicator ─────────────────
export function seg(el, options, value, onChange) {
  el.classList.add("seg");
  el.setAttribute("role", "group");
  el.innerHTML = `<span class="seg-ind"></span>` + options.map(([v, l]) => `<button type="button" data-v="${v}">${l}</button>`).join("");
  const ind = el.firstChild;
  const place = (instant) => {
    const b = $(`[data-v="${value}"]`, el);
    $$("button", el).forEach((x) => x.setAttribute("aria-pressed", x === b));
    if (!b) return;
    if (instant) ind.style.transition = "none";
    ind.style.width = b.offsetWidth + "px";
    ind.style.transform = `translateX(${b.offsetLeft}px)`;
    if (instant) { void ind.offsetWidth; ind.style.transition = ""; }
  };
  el.addEventListener("click", (e) => {
    const b = e.target.closest("button");
    if (!b || b.dataset.v === value) return;
    value = b.dataset.v; place(); haptic(); onChange && onChange(value);
  });
  requestAnimationFrame(() => place(true));
  new ResizeObserver(() => place(true)).observe(el);
  return { set(v) { value = v; place(); }, get: () => value };
}

// ── sheet: bottom sheet on phones, centred dialog on desktop ──
export function openSheet(content, { label = "Dialog", width, top = false, onClose } = {}) {
  const root = $("#sheet-root");
  const prevFocus = document.activeElement;
  const wrap = h(`<div class="sheet-wrap${top ? " top" : ""}"><div class="scrim"></div><div class="sheet" role="dialog" aria-modal="true" aria-label="${esc(label)}"><div class="grab"></div></div></div>`);
  const sheet = $(".sheet", wrap);
  if (width) sheet.style.setProperty("--sw", width + "px");
  sheet.append(content);
  root.append(wrap);
  document.documentElement.classList.add("locked");
  requestAnimationFrame(() => requestAnimationFrame(() => wrap.classList.add("open")));
  let closed = false;
  function close() {
    if (closed) return; closed = true;
    wrap.classList.remove("open");
    sheet.style.transform = "";
    const done = () => { wrap.remove(); if (!$(".sheet-wrap", root)) document.documentElement.classList.remove("locked"); prevFocus && prevFocus.focus && prevFocus.focus({ preventScroll: true }); };
    setTimeout(done, reduced() ? 0 : 420);
    document.removeEventListener("keydown", onKey, true);
    onClose && onClose();
  }
  function onKey(e) {
    if (e.key === "Escape" && wrap === root.lastElementChild) { e.stopPropagation(); close(); }
    if (e.key === "Tab") { // trap focus
      const f = $$("button,input,select,textarea,[tabindex]:not([tabindex='-1'])", sheet).filter((x) => !x.disabled && x.offsetParent);
      if (!f.length) return;
      if (e.shiftKey && document.activeElement === f[0]) { e.preventDefault(); f.at(-1).focus(); }
      else if (!e.shiftKey && document.activeElement === f.at(-1)) { e.preventDefault(); f[0].focus(); }
    }
  }
  document.addEventListener("keydown", onKey, true);
  $(".scrim", wrap).addEventListener("click", close);

  // drag-to-dismiss (phones)
  let sy = 0, dy = 0, t0 = 0, dragging = false;
  sheet.addEventListener("pointerdown", (e) => {
    if (!isPhone() || e.pointerType === "mouse") return;
    const onGrab = e.target.closest(".grab,.sheet-drag");
    if (!onGrab && (sheet.scrollTop > 0 || e.target.closest("input,button,.keypad,.chips,textarea,select"))) return;
    sy = e.clientY; dy = 0; t0 = performance.now(); dragging = true;
  });
  sheet.addEventListener("pointermove", (e) => {
    if (!dragging) return;
    dy = Math.max(0, e.clientY - sy);
    if (dy > 4) { sheet.classList.add("dragging"); sheet.style.transform = `translateY(${dy}px)`; }
  });
  const end = () => {
    if (!dragging) return; dragging = false;
    sheet.classList.remove("dragging");
    const v = dy / (performance.now() - t0);
    if (dy > 140 || (dy > 30 && v > 0.6)) close(); else sheet.style.transform = "";
  };
  sheet.addEventListener("pointerup", end);
  sheet.addEventListener("pointercancel", end);

  setTimeout(() => { const f = $("[autofocus]", sheet); if (f && !isPhone()) f.focus(); }, 60);
  return { close, el: sheet };
}

// ── toasts ────────────────────────────────────────────────────
export function toast(msg, { action, onAction, duration = 4200, kind = "" } = {}) {
  const root = $("#toasts");
  while (root.children.length >= 3) root.firstElementChild.remove();
  const el = h(`<div class="toast ${kind}" role="status"><span class="toast-msg">${esc(msg)}</span>${action ? `<button class="toast-act" type="button">${esc(action)}</button>` : ""}<i class="toast-bar" style="--d:${duration}ms"></i></div>`);
  root.append(el);
  requestAnimationFrame(() => requestAnimationFrame(() => el.classList.add("in")));
  let left = duration, started = Date.now(), timer = setTimeout(close, left);
  el.addEventListener("pointerenter", () => { clearTimeout(timer); left -= Date.now() - started; });
  el.addEventListener("pointerleave", () => { started = Date.now(); timer = setTimeout(close, Math.max(600, left)); });
  $(".toast-act", el)?.addEventListener("click", () => { onAction && onAction(); close(); });
  function close() { clearTimeout(timer); el.classList.remove("in"); el.classList.add("out"); setTimeout(() => el.remove(), 400); }
  return close;
}

/** Two-step destructive button: first tap arms, second confirms. */
export function armed(btn, label, run) {
  const orig = btn.innerHTML;
  let t;
  btn.addEventListener("click", () => {
    if (btn.classList.contains("armed")) { clearTimeout(t); btn.classList.remove("armed"); btn.innerHTML = orig; run(); return; }
    btn.classList.add("armed"); btn.innerHTML = `${icon("trash")}<span>${esc(label)}</span>`; haptic(15);
    t = setTimeout(() => { btn.classList.remove("armed"); btn.innerHTML = orig; }, 3200);
  });
}

// ── pointer-proximity glow on card borders ────────────────────
export function initSpotlight() {
  let raf = 0, ev = null;
  document.addEventListener("pointermove", (e) => {
    if (e.pointerType !== "mouse") return;
    ev = e;
    if (raf) return;
    raf = requestAnimationFrame(() => {
      raf = 0;
      for (const c of document.querySelectorAll("#view .card")) {
        const r = c.getBoundingClientRect();
        c.style.setProperty("--mx", ev.clientX - r.left + "px");
        c.style.setProperty("--my", ev.clientY - r.top + "px");
      }
    });
  }, { passive: true });
}

export function download(name, text, type = "text/plain") {
  const url = URL.createObjectURL(new Blob([text], { type }));
  const a = h(`<a download="${esc(name)}" href="${url}"></a>`);
  document.body.append(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
