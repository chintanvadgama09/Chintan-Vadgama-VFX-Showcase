import { BTN } from "./common.js";

const ZONE_BITS = {
  A: BTN.A, B: BTN.B, X: BTN.X, Y: BTN.Y,
  LB: BTN.LB, RB: BTN.RB,
  VIEW: BTN.VIEW, MENU: BTN.MENU, GUIDE: BTN.GUIDE,
};
const DIR_BITS = { UP: BTN.UP, DOWN: BTN.DOWN, LEFT: BTN.LEFT, RIGHT: BTN.RIGHT };
const DOUBLE_TAP_MS = 280;

/**
 * Multitouch on-screen Xbox controller.
 * - Every finger is tracked on its own, so you can hold a stick and press buttons at once.
 * - Fingers that start off a stick can slide between buttons (A to B rolls, D-pad sweeps).
 * - Hit areas are a bit larger than what's drawn, so thumbs don't need to be precise.
 */
export class TouchPad {
  constructor(root, { onChange, onPress }) {
    this.root = root;
    this.onChange = onChange;
    this.onPress = onPress;
    this.state = { buttons: 0, lt: 0, rt: 0, lx: 0, ly: 0, rx: 0, ry: 0 };
    this.pointers = new Map();
    this.sticks = {
      L: { el: root.querySelector('[data-stick="L"]'), lastUp: 0, x: 0, y: 0, click: false },
      R: { el: root.querySelector('[data-stick="R"]'), lastUp: 0, x: 0, y: 0, click: false },
    };
    this.zones = [];
    this.zoneEls = new Map([...root.querySelectorAll("[data-zone]")].map((el) => [el.dataset.zone, el]));
    this.armEls = new Map([...root.querySelectorAll("[data-dir]")].map((el) => [el.dataset.dir, el]));

    const opts = { passive: false };
    root.addEventListener("pointerdown", (e) => this.down(e), opts);
    root.addEventListener("pointermove", (e) => this.move(e), opts);
    root.addEventListener("pointerup", (e) => this.up(e), opts);
    root.addEventListener("pointercancel", (e) => this.up(e), opts);
    root.addEventListener("contextmenu", (e) => e.preventDefault());

    new ResizeObserver(() => this.layout()).observe(document.documentElement);
    addEventListener("orientationchange", () => setTimeout(() => this.layout(), 300));
  }

  layout() {
    if (this.root.hidden) return;
    const circle = (el) => {
      const r = el.getBoundingClientRect();
      return { cx: r.left + r.width / 2, cy: r.top + r.height / 2, r: r.width / 2 };
    };
    this.zones = [];
    for (const [name, el] of this.zoneEls) {
      if (name === "DPAD") this.zones.push({ name, type: "dpad", ...circle(el) });
      else if (el.classList.contains("sh")) {
        const r = el.getBoundingClientRect();
        this.zones.push({ name, type: "rect", l: r.left - 10, t: r.top - 10, r: r.right + 10, b: r.bottom + 14 });
      } else this.zones.push({ name, type: "circle", ...circle(el) });
    }
    for (const s of Object.values(this.sticks)) Object.assign(s, circle(s.el));
  }

  // -- hit testing --------------------------------------------------------
  hitStick(x, y) {
    for (const [id, s] of Object.entries(this.sticks)) {
      if (Math.hypot(x - s.cx, y - s.cy) < s.r * 1.3) return id;
    }
    return null;
  }

  hitButtons(x, y) {
    let best = null;
    let bestScore = Infinity;
    for (const z of this.zones) {
      if (z.type === "rect") {
        if (x >= z.l && x <= z.r && y >= z.t && y <= z.b) return { name: z.name, bits: 0 };
      } else if (z.type === "dpad") {
        const dx = x - z.cx, dy = y - z.cy, d = Math.hypot(dx, dy);
        if (d < z.r * 1.2 && d > z.r * 0.12) {
          let bits = 0;
          if (Math.abs(dx) > d * 0.4) bits |= dx < 0 ? BTN.LEFT : BTN.RIGHT;
          if (Math.abs(dy) > d * 0.4) bits |= dy < 0 ? BTN.UP : BTN.DOWN;
          return { name: "DPAD", bits };
        }
      } else {
        const score = Math.hypot(x - z.cx, y - z.cy) / z.r;
        if (score < 1.3 && score < bestScore) { best = z; bestScore = score; }
      }
    }
    return best ? { name: best.name, bits: ZONE_BITS[best.name] || 0 } : null;
  }

  // -- events -------------------------------------------------------------
  down(e) {
    e.preventDefault();
    if (!this.zones.length) this.layout();
    const stick = this.hitStick(e.clientX, e.clientY);
    if (stick) {
      const s = this.sticks[stick];
      s.click = performance.now() - s.lastUp < DOUBLE_TAP_MS;
      s.el.classList.toggle("click", s.click);
      s.el.classList.add("active");
      this.pointers.set(e.pointerId, { kind: "stick", stick });
      this.moveStick(stick, e.clientX, e.clientY);
    } else {
      this.pointers.set(e.pointerId, { kind: "btn", hit: this.hitButtons(e.clientX, e.clientY) });
    }
    this.commit();
  }

  move(e) {
    const p = this.pointers.get(e.pointerId);
    if (!p) return;
    e.preventDefault();
    // Coalesced events give every touch sample between frames on Chrome.
    if (p.kind === "stick") this.moveStick(p.stick, e.clientX, e.clientY);
    else {
      const hit = this.hitButtons(e.clientX, e.clientY);
      if (hit?.name === p.hit?.name && hit?.bits === p.hit?.bits) return;
      p.hit = hit;
    }
    this.commit();
  }

  up(e) {
    const p = this.pointers.get(e.pointerId);
    if (!p) return;
    this.pointers.delete(e.pointerId);
    if (p.kind === "stick") {
      const s = this.sticks[p.stick];
      s.lastUp = s.click ? 0 : performance.now();
      s.click = false;
      s.x = s.y = 0;
      s.el.classList.remove("click", "active");
      s.el.firstElementChild.style.transform = "";
    }
    this.commit();
  }

  moveStick(id, x, y) {
    const s = this.sticks[id];
    const travel = s.r * 0.62;
    let dx = (x - s.cx) / travel;
    let dy = (y - s.cy) / travel;
    const m = Math.hypot(dx, dy);
    if (m > 1) { dx /= m; dy /= m; }
    s.x = dx;
    s.y = dy;
    s.el.firstElementChild.style.transform = `translate(${dx * travel}px, ${dy * travel}px)`;
  }

  /** Releases everything (e.g., when the page is hidden). */
  reset() {
    for (const id of [...this.pointers.keys()]) this.up({ pointerId: id });
  }

  commit() {
    let buttons = 0, lt = 0, rt = 0;
    for (const p of this.pointers.values()) {
      if (p.kind !== "btn" || !p.hit) continue;
      buttons |= p.hit.bits;
      if (p.hit.name === "LT") lt = 255;
      if (p.hit.name === "RT") rt = 255;
    }
    const L = this.sticks.L, R = this.sticks.R;
    if (L.click) buttons |= BTN.LS;
    if (R.click) buttons |= BTN.RS;
    const axis = (v) => Math.max(-32767, Math.min(32767, Math.round(v * 32767)));
    const next = { buttons, lt, rt, lx: axis(L.x), ly: axis(-L.y), rx: axis(R.x), ry: axis(-R.y) };

    const pressed = next.buttons & ~this.state.buttons;
    if (pressed || (next.lt && !this.state.lt) || (next.rt && !this.state.rt)) this.onPress?.();

    const changed = Object.keys(next).some((k) => next[k] !== this.state[k]);
    this.state = next;
    if (!changed) return;
    this.paint();
    this.onChange?.(next);
  }

  paint() {
    const { buttons, lt, rt } = this.state;
    for (const [name, el] of this.zoneEls) {
      if (name === "DPAD") continue;
      const on = name === "LT" ? lt > 0 : name === "RT" ? rt > 0 : (buttons & ZONE_BITS[name]) !== 0;
      el.classList.toggle("on", on);
    }
    for (const [dir, el] of this.armEls) el.classList.toggle("on", (buttons & DIR_BITS[dir]) !== 0);
  }
}

/** Reads a physical controller (Bluetooth / USB) through the Gamepad API. */
export function readGamepad() {
  const pads = navigator.getGamepads?.() || [];
  for (const gp of pads) {
    if (!gp || !gp.connected || gp.mapping !== "standard") continue;
    const b = (i) => gp.buttons[i]?.pressed;
    const order = [
      [0, BTN.A], [1, BTN.B], [2, BTN.X], [3, BTN.Y], [4, BTN.LB], [5, BTN.RB],
      [8, BTN.VIEW], [9, BTN.MENU], [10, BTN.LS], [11, BTN.RS],
      [12, BTN.UP], [13, BTN.DOWN], [14, BTN.LEFT], [15, BTN.RIGHT], [16, BTN.GUIDE],
    ];
    let buttons = 0;
    for (const [i, bit] of order) if (b(i)) buttons |= bit;
    const axis = (v) => Math.max(-32767, Math.min(32767, Math.round((v || 0) * 32767)));
    return {
      pad: gp,
      state: {
        buttons,
        lt: Math.round((gp.buttons[6]?.value || 0) * 255),
        rt: Math.round((gp.buttons[7]?.value || 0) * 255),
        lx: axis(gp.axes[0]), ly: axis(-gp.axes[1]),
        rx: axis(gp.axes[2]), ry: axis(-gp.axes[3]),
      },
    };
  }
  return null;
}
