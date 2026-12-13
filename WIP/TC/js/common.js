export const $ = (sel, root = document) => root.querySelector(sel);
export const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];

let toastTimer;
export function toast(text, ms = 2200) {
  let el = $(".toast");
  if (!el) {
    el = document.createElement("div");
    el.className = "toast";
    el.setAttribute("role", "status");
    document.body.appendChild(el);
  }
  el.textContent = text;
  el.classList.add("show");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove("show"), ms);
}

export function wsUrl(path) {
  const proto = location.protocol === "https:" ? "wss:" : "ws:";
  return `${proto}//${location.host}${path}`;
}

/** Keep a range input's filled track in sync with its value. */
export function paintRange(input) {
  const min = +input.min || 0, max = +input.max || 100;
  input.style.setProperty("--fill", `${((+input.value - min) / (max - min)) * 100}%`);
}

/** Segmented control helper: returns a setter. */
export function segmented(root, onChange) {
  const buttons = [...root.querySelectorAll("button")];
  const set = (value, emit = false) => {
    buttons.forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.value === String(value))));
    if (emit) onChange?.(value);
  };
  buttons.forEach((b) => b.addEventListener("click", () => set(b.dataset.value, true)));
  return set;
}

// Input packet layout, shared with server.py (INPUT_FMT "<BHHBBhhhh").
export const PKT = { STATE: 1, PING: 2, PONG: 3 };
export const INPUT_LEN = 15;

// XUSB button bits (Xbox 360 report layout).
export const BTN = {
  UP: 0x0001, DOWN: 0x0002, LEFT: 0x0004, RIGHT: 0x0008,
  MENU: 0x0010, VIEW: 0x0020, LS: 0x0040, RS: 0x0080,
  LB: 0x0100, RB: 0x0200, GUIDE: 0x0400,
  A: 0x1000, B: 0x2000, X: 0x4000, Y: 0x8000,
};

/** Short code shown on both the PC and the phone, so you can see whether they use the same
 *  link. It's a one-way checksum: the link can't be worked out from it. */
export function linkCode(secret) {
  let h = 0x811c9dc5;
  for (const c of String(secret)) h = Math.imul(h ^ c.charCodeAt(0), 0x01000193) >>> 0;
  return (h % 1679616).toString(36).toUpperCase().padStart(4, "0");
}

export const hasTurn = (servers) => (servers || []).some((s) => [s.urls].flat().some((x) => /^turns?:/.test(x)));