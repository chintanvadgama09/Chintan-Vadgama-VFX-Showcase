import { BTN, SCAN, PKT } from "./common.js";

const clamp = (v, lo, hi) => Math.max(lo, Math.min(hi, v));
const axis = (v) => clamp(Math.round(v * 32767), -32767, 32767);
const TAP_MS = 230;
const TAP_PX = 10;
const MIN_HOLD = 50;   // games read keys once a frame, so a quick tap still has to last a moment

/**
 * A full-screen layer of touch controls. Every finger is tracked on its own. A finger that
 * starts on a button can slide to the next one; anything else goes to the subclass (`grab`).
 */
class Surface {
  constructor(root, { onChange, onPress }) {
    this.root = root;
    this.onChange = onChange;
    this.onPress = onPress;
    this.fingers = new Map();
    this.rects = [];
    const opts = { passive: false };
    const move = (e) => this.move(e);
    root.addEventListener("pointerdown", (e) => this.down(e), opts);
    root.addEventListener("pointermove", move, opts);
    // Arrives as soon as the finger moves instead of waiting for the next screen refresh.
    if ("onpointerrawupdate" in window) root.addEventListener("pointerrawupdate", move, opts);
    root.addEventListener("pointerup", (e) => this.up(e), opts);
    root.addEventListener("pointercancel", (e) => this.up(e), opts);
    root.addEventListener("contextmenu", (e) => e.preventDefault());
    new ResizeObserver(() => this.layout()).observe(document.documentElement);
    addEventListener("orientationchange", () => setTimeout(() => this.layout(), 300));
  }

  layout() {
    if (this.root.hidden) return;
    this.rects = [...this.root.querySelectorAll("[data-b]")].filter((el) => el.offsetParent !== null || el.getClientRects().length)
      .map((el) => ({ el, r: el.getBoundingClientRect() }));
  }

  hit(x, y) {
    let best = null, bestD = 9;   // a little larger than drawn, nearest one wins
    for (const { el, r } of this.rects) {
      const d = Math.hypot(Math.max(r.left - x, 0, x - r.right), Math.max(r.top - y, 0, y - r.bottom));
      if (d < bestD) { best = { el, r }; bestD = d; }
    }
    return best;
  }

  down(e) {
    e.preventDefault();
    if (!this.rects.length) this.layout();
    const hit = this.hit(e.clientX, e.clientY);
    const f = { x: e.clientX, y: e.clientY, x0: e.clientX, y0: e.clientY, t0: performance.now(), type: e.pointerType };
    this.fingers.set(e.pointerId, f);
    if (hit) { f.hit = hit; this.press(hit.el, f); this.onPress?.(); }
    else f.grab = this.grab(f, e);
    this.update();
  }

  move(e) {
    const f = this.fingers.get(e.pointerId);
    if (!f || (f.x === e.clientX && f.y === e.clientY)) return;
    e.preventDefault();
    const dx = e.clientX - f.x, dy = e.clientY - f.y;
    f.x = e.clientX; f.y = e.clientY;
    if (f.grab) f.grab.move?.(f, dx, dy);
    else if ((f.hit || f.slid) && !this.stays(f.hit?.el)) {
      const hit = this.hit(f.x, f.y);
      if (hit?.el !== f.hit?.el) {
        f.slid = true;
        if (f.hit) this.unpress(f.hit.el, f);
        f.hit = hit;
        f.y0 = f.y;
        if (hit) { f.t0 = performance.now(); this.press(hit.el, f); this.onPress?.(); }
      }
    }
    this.update();
  }

  up(e) {
    const f = this.fingers.get(e.pointerId);
    if (!f) return;
    this.fingers.delete(e.pointerId);
    if (f.grab) f.grab.up?.(f);
    else if (f.hit) this.unpress(f.hit.el, f);
    this.update();
  }

  reset() {
    for (const id of [...this.fingers.keys()]) this.up({ pointerId: id });
  }

  grab() { return null; }
  stays() { return false; }   // true: this control keeps the finger until it lifts
  press(el) { el.classList.add("on"); }
  unpress(el) { el.classList.remove("on"); }
  update() {}
}

// ---------------------------------------------------------------------------
// Driving: steering wheel, pedals, handbrake lever
// ---------------------------------------------------------------------------

/**
 * Sends the same Xbox controller state as the normal pad, laid out for vehicles.
 *  - The wheel turns with the finger around its centre, and springs back when released.
 *  - Pedals are full when pressed; slide the finger down to ease off.
 *  - Dragging anywhere else looks around.
 */
export class DrivePad extends Surface {
  constructor(root, opts) {
    super(root, opts);
    this.lock = 90;          // degrees of wheel turn for full steering
    this.tilt = null;        // steering from tilting the phone, -1..1
    this.angle = 0;
    this.steering = false;
    this.look = { x: 0, y: 0 };
    this.wheel = root.querySelector("#wheel");
    this.spin = root.querySelector("#wheelSpin");
    this.state = { buttons: 0, lt: 0, rt: 0, lx: 0, ly: 0, rx: 0, ry: 0 };
  }

  grab(f) {
    const r = this.wheel.getBoundingClientRect();
    const cx = r.left + r.width / 2, cy = r.top + r.height / 2, R = r.width / 2;
    if (!this.steering && Math.hypot(f.x - cx, f.y - cy) < R * 1.15) {
      this.steering = true;
      this.wheel.classList.add("on");
      clearInterval(this.spring);
      let last = Math.atan2(f.y - cy, f.x - cx);
      return {
        move: (g, dx) => {
          if (Math.hypot(g.x - cx, g.y - cy) < R * 0.22) { this.turn(dx / R * 57); return; }  // too close to the hub for an angle
          const a = Math.atan2(g.y - cy, g.x - cx);
          let d = a - last;
          if (d > Math.PI) d -= 2 * Math.PI;
          if (d < -Math.PI) d += 2 * Math.PI;
          last = a;
          this.turn(d * 180 / Math.PI);
        },
        up: () => {
          this.steering = false;
          this.wheel.classList.remove("on");
          this.springBack();
        },
      };
    }
    // Look around: a stick that appears under the finger.
    return {
      move: (g) => {
        const reach = 70;
        let x = (g.x - g.x0) / reach, y = (g.y - g.y0) / reach;
        const m = Math.hypot(x, y);
        if (m > 1) { x /= m; y /= m; }
        this.look = { x, y };
      },
      up: () => { this.look = { x: 0, y: 0 }; },
    };
  }

  turn(deg) {
    this.angle = clamp(this.angle + deg, -this.lock, this.lock);
    this.paintWheel();
  }

  springBack() {
    // A timer, not animation frames: those can pause, and the car would keep turning.
    clearInterval(this.spring);
    this.spring = setInterval(() => {
      this.angle *= 0.62;
      if (Math.abs(this.angle) < 1.5) { this.angle = 0; clearInterval(this.spring); }
      this.paintWheel();
      this.update();
    }, 16);
  }
  setTilt(v) {
    this.tilt = v;
    if (v != null && !this.steering) { this.angle = v * this.lock; this.paintWheel(); this.update(); }
    if (v == null && !this.steering) { this.angle = 0; this.paintWheel(); this.update(); }
  }

  paintWheel() { this.spin.style.transform = `rotate(${this.angle}deg)`; }

  /** Games ignore the first part of the stick's travel. Skip it, so a small turn steers a little. */
  steer() {
    const a = this.angle / this.lock, m = Math.abs(a);
    if (m < 0.02) return 0;
    return Math.sign(a) * (0.2 + 0.8 * m ** 1.25);
  }

  update() {
    let buttons = 0, lt = 0, rt = 0, lean = 0;
    for (const f of this.fingers.values()) {
      if (!f.hit) continue;
      const d = f.hit.el.dataset;
      if (d.pedal) {
        const ease = clamp((f.y - f.y0) / (f.hit.r.height * 0.7), 0, 1);
        const v = Math.round(255 * (1 - 0.75 * ease));
        f.hit.el.style.setProperty("--push", v / 255);
        if (d.pedal === "gas") rt = Math.max(rt, v); else lt = Math.max(lt, v);
      } else if (d.lean) lean = +d.lean;
      else for (const name of d.b.split(" ")) buttons |= BTN[name] || 0;
    }
    const next = { buttons, lt, rt, lx: axis(this.steer()), ly: axis(lean), rx: axis(this.look.x), ry: axis(-this.look.y) };
    if (Object.keys(next).every((k) => next[k] === this.state[k])) return;
    this.state = next;
    this.onChange?.(next);
  }

  reset() {
    super.reset();
    clearInterval(this.spring);
    this.angle = 0;
    this.look = { x: 0, y: 0 };
    this.paintWheel();
    this.update();
  }
}

/** Turns the phone itself into the wheel. Works out "level" from gravity, whichever way up it's held. */
export class TiltSteering {
  constructor(onSteer) {
    this.onSteer = onSteer;
    this.full = 35;   // degrees of tilt for full steering
    this.listener = (e) => {
      const g = e.accelerationIncludingGravity;
      if (!g || g.x == null || Math.hypot(g.x, g.y) < 3) return;   // lying flat: no way to tell
      const a = Math.atan2(g.y, g.x) * 180 / Math.PI;
      const tilt = a - Math.round(a / 90) * 90;                   // from the nearest level position
      this.value = (this.value ?? 0) * 0.5 + clamp(tilt / this.full, -1, 1) * 0.5;
      this.onSteer(this.value);
    };
  }
  async start() {
    // iPhones ask the player first, and only right after a tap.
    if (typeof DeviceMotionEvent === "undefined") return false;
    if (DeviceMotionEvent.requestPermission) {
      const ok = await DeviceMotionEvent.requestPermission().catch(() => "denied");
      if (ok !== "granted") return false;
    }
    this.stop();
    addEventListener("devicemotion", this.listener);
    return true;
  }
  stop() {
    removeEventListener("devicemotion", this.listener);
    this.value = 0;
    this.onSteer(null);
  }
}

// ---------------------------------------------------------------------------
// Touch: the phone's screen is the PC's touchscreen
// ---------------------------------------------------------------------------

export class TouchScreen {
  constructor(root, { video, isFill, onChange }) {
    this.root = root;
    this.video = video;
    this.isFill = isFill;
    this.onChange = onChange;
    this.points = new Map();   // pointerId -> { id, x, y, t0 }
    this.seq = 0;
    const opts = { passive: false };
    root.addEventListener("pointerdown", (e) => this.down(e), opts);
    root.addEventListener("pointermove", (e) => this.move(e), opts);
    if ("onpointerrawupdate" in window) root.addEventListener("pointerrawupdate", (e) => this.move(e), opts);
    root.addEventListener("pointerup", (e) => this.up(e), opts);
    root.addEventListener("pointercancel", (e) => this.up(e), opts);
    root.addEventListener("contextmenu", (e) => e.preventDefault());
  }

  /** Where this finger is on the PC's screen, 0..1. The picture may have black bars or be cropped. */
  locate(e) {
    const { videoWidth: vw, videoHeight: vh } = this.video;
    if (!vw || !vh) return null;
    const box = this.video.getBoundingClientRect();
    const scale = (this.isFill() ? Math.max : Math.min)(box.width / vw, box.height / vh);
    const w = vw * scale, h = vh * scale;
    return {
      x: (e.clientX - box.left - (box.width - w) / 2) / w,
      y: (e.clientY - box.top - (box.height - h) / 2) / h,
    };
  }

  down(e) {
    e.preventDefault();
    const p = this.locate(e);
    if (!p || p.x < -0.03 || p.x > 1.03 || p.y < -0.03 || p.y > 1.03) return;
    const used = new Set([...this.points.values()].map((q) => q.id));
    let id = 0;
    while (used.has(id)) id++;
    if (id > 9) return;
    // A finished tap that is still being held down briefly must not be picked up again.
    this.points.set(e.pointerId, { id, ...p, t0: performance.now() });
    this.onChange();
  }

  move(e) {
    const q = this.points.get(e.pointerId);
    const p = q && !q.done && this.locate(e);
    if (!p) return;
    e.preventDefault();
    Object.assign(q, p);
    this.onChange();
  }

  up(e) {
    const q = this.points.get(e.pointerId);
    if (!q || q.done) return;
    q.done = true;
    const end = () => {
      for (const [k, v] of this.points) if (v === q) this.points.delete(k);
      this.onChange();
    };
    const left = MIN_HOLD - (performance.now() - q.t0);
    if (left > 0) {
      this.points.delete(e.pointerId);
      this.points.set(Symbol("ending"), q);
      setTimeout(end, left);
    } else end();
  }

  reset() { this.points.clear(); }

  packet() {
    const list = [...this.points.values()].slice(0, 10);
    const v = new DataView(new ArrayBuffer(4 + list.length * 5));
    v.setUint8(0, PKT.TOUCH);
    v.setUint16(1, this.seq = (this.seq + 1) & 0xffff, true);
    v.setUint8(3, list.length);
    list.forEach((p, i) => {
      v.setUint8(4 + i * 5, p.id);
      v.setUint16(5 + i * 5, Math.round(clamp(p.x, 0, 1) * 65535), true);
      v.setUint16(7 + i * 5, Math.round(clamp(p.y, 0, 1) * 65535), true);
    });
    return v.buffer;
  }
}

// ---------------------------------------------------------------------------
// Keyboard and mouse
// ---------------------------------------------------------------------------

const MOUSE = { left: 1, right: 2, middle: 4 };

/**
 * On-screen keys around a trackpad that fills the rest of the screen.
 *  - Drag: move the mouse. Tap: left click. Two-finger tap: right click. Two-finger drag: scroll.
 *  - Tap, then press and drag: hold the left button (to drag windows).
 *  - Double-tap Shift, Ctrl or Alt to keep it held.
 *  - A real keyboard and mouse connected to this device work too.
 */
export class KeyMouse extends Surface {
  constructor(root, opts) {
    super(root, opts);
    this.speed = 1.6;
    this.seq = 0;
    this.total = { x: 0, y: 0, wheel: 0 };
    this.frac = { x: 0, y: 0, wheel: 0 };
    this.held = new Map();      // "k:KeyW" or "m:left" -> how many things hold it
    this.locked = new Map();    // element -> token, for sticky Shift/Ctrl/Alt
    this.lastTap = 0;
    this.active = false;
    this.wasd = root.querySelector("#wasd");
    this.wasdKeys = [];

    addEventListener("keydown", (e) => this.realKey(e, true));
    addEventListener("keyup", (e) => this.realKey(e, false));
    addEventListener("blur", () => this.releaseReal());
    this.real = new Set();
    const locked = () => document.pointerLockElement === root;
    document.addEventListener("mousemove", (e) => { if (locked()) this.moveMouse(e.movementX, e.movementY, 1); });
    const btn = ["left", "middle", "right"];
    document.addEventListener("mousedown", (e) => { if (locked() && btn[e.button]) this.realHold(`m:${btn[e.button]}`, true); });
    document.addEventListener("mouseup", (e) => { if (btn[e.button]) this.realHold(`m:${btn[e.button]}`, false); });
    document.addEventListener("pointerlockchange", () => { if (!locked()) this.releaseReal(); });
    addEventListener("wheel", (e) => {
      if (!this.active) return;
      e.preventDefault();
      this.scroll(-Math.sign(e.deltaY) * 120);
    }, { passive: false });
  }

  // -- holding things -----------------------------------------------------
  hold(token) { this.held.set(token, (this.held.get(token) || 0) + 1); this.onChange(); }
  drop(token) {
    const n = (this.held.get(token) || 0) - 1;
    if (n > 0) this.held.set(token, n); else this.held.delete(token);
    this.onChange();
  }
  /** Let go, but never sooner than a game can notice. */
  dropSoon(token, since) {
    const left = MIN_HOLD - (performance.now() - since);
    if (left > 0) setTimeout(() => this.drop(token), left); else this.drop(token);
  }
  click(which) { this.hold(`m:${which}`); setTimeout(() => this.drop(`m:${which}`), MIN_HOLD); }

  moveMouse(dx, dy, speed = this.speed) {
    this.add("x", dx * speed);
    this.add("y", dy * speed);
    this.onChange();
  }
  scroll(amount) { this.add("wheel", amount); this.onChange(); }
  add(k, v) {
    this.frac[k] += v;
    const whole = Math.trunc(this.frac[k]);
    this.frac[k] -= whole;
    this.total[k] = (this.total[k] + whole) | 0;
  }

  /** Keys covered by the open "More" panel don't react. */
  layout() {
    super.layout();
    const panel = this.root.querySelector("#morePanel");
    if (panel.hidden) return;
    const p = panel.getBoundingClientRect();
    this.rects = this.rects.filter(({ el, r }) => panel.contains(el)
      || r.right <= p.left || r.left >= p.right || r.bottom <= p.top || r.top >= p.bottom);
  }

  // -- on-screen keys -----------------------------------------------------
  stays(el) { return el === this.wasd; }
  token(el) { return el.dataset.m ? `m:${el.dataset.m}` : `k:${el.dataset.k}`; }

  press(el, f) {
    if (el === this.wasd) return;
    super.press(el);
    f.since = performance.now();
    if (el.dataset.k || el.dataset.m) this.hold(this.token(el));
    if ("sticky" in el.dataset) {
      if (this.locked.has(el)) { this.unlock(el); f.unlocked = true; }
      else if (f.since - (el.lastTap || 0) < 320) { this.locked.set(el, this.token(el)); this.hold(this.token(el)); el.classList.add("lock"); }
      el.lastTap = f.unlocked ? 0 : f.since;
    }
  }
  unpress(el, f) {
    if (el === this.wasd) return;
    super.unpress(el);
    if (el.dataset.k || el.dataset.m) this.dropSoon(this.token(el), f.since);
    if (el.dataset.act && !f.slid) el.dispatchEvent(new CustomEvent("act", { bubbles: true, detail: el.dataset.act }));
  }
  unlock(el) {
    this.drop(this.locked.get(el));
    this.locked.delete(el);
    el.classList.remove("lock");
  }

  update() {
    // WASD works like a stick: sliding gives diagonals.
    let want = [];
    for (const f of this.fingers.values()) {
      if (f.hit?.el !== this.wasd) continue;
      const r = f.hit.r, dx = f.x - (r.left + r.width / 2), dy = f.y - (r.top + r.height / 2), d = Math.hypot(dx, dy);
      if (d < r.width * 0.07) continue;
      if (dy < -d * 0.4) want.push("KeyW");
      if (dy > d * 0.4) want.push("KeyS");
      if (dx < -d * 0.4) want.push("KeyA");
      if (dx > d * 0.4) want.push("KeyD");
    }
    const before = this.wasdKeys;
    if (want.join() === before.join()) return;
    this.wasdKeys = want;
    for (const k of want) if (!before.includes(k)) this.hold(`k:${k}`);
    for (const k of before) if (!want.includes(k)) this.drop(`k:${k}`);
    for (const el of this.wasd.children) el.classList.toggle("on", want.includes(el.dataset.arm));
  }

  // -- trackpad -----------------------------------------------------------
  grab(f, e) {
    if (e.pointerType === "mouse") {
      // A real mouse: capture it, so it can turn forever like in a PC game.
      const r = this.root.requestPointerLock?.();
      r?.catch?.(() => {});
      return { move: (g, dx, dy) => { if (document.pointerLockElement !== this.root) this.moveMouse(dx, dy); } };
    }
    const others = [...this.fingers.values()].filter((g) => g !== f && g.grab?.pad);
    const first = others[0];
    if (first) first.grab.two = f.two = true;
    const drag = !first && f.t0 - this.lastTap < 260;
    if (drag) this.hold("m:left");
    const self = {
      pad: true,
      two: !!first,
      moved: 0,
      move: (g, dx, dy) => {
        self.moved += Math.hypot(dx, dy);
        if (self.moved < TAP_PX && !drag) return;   // ignore the wobble of a tap
        if (self.two) this.scroll(dy * 1.5);
        else this.moveMouse(dx, dy);
      },
      up: (g) => {
        const tap = performance.now() - g.t0 < TAP_MS && self.moved < TAP_PX;
        if (drag) { this.dropSoon("m:left", g.t0); this.lastTap = 0; return; }
        if (!tap) return;
        if (!self.two) { this.click("left"); this.lastTap = performance.now(); }
        else if (first && first.grab.moved < TAP_PX) this.click("right");   // only the second finger counts
      },
    };
    return self;
  }

  // -- real keyboard and mouse -------------------------------------------
  realHold(token, down) {
    if (down === this.real.has(token)) return;
    if (down) { this.real.add(token); this.hold(token); }
    else { this.real.delete(token); this.drop(token); }
  }
  realKey(e, down) {
    if (!this.active || !SCAN[e.code] || e.target.matches?.("input")) return;
    e.preventDefault();
    if (!e.repeat) this.realHold(`k:${e.code}`, down);
  }
  releaseReal() { for (const t of [...this.real]) this.realHold(t, false); }

  reset() {
    super.reset();
    for (const el of [...this.locked.keys()]) this.unlock(el);
    this.releaseReal();
    if (document.pointerLockElement === this.root) document.exitPointerLock();
  }

  packet() {
    let buttons = 0;
    const codes = [];
    for (const t of this.held.keys()) {
      const name = t.slice(2);
      if (t[0] === "m") buttons |= MOUSE[name];
      else if (SCAN[name] && codes.length < 12) codes.push(SCAN[name]);
    }
    const v = new DataView(new ArrayBuffer(17 + codes.length * 2));
    v.setUint8(0, PKT.KEYS);
    v.setUint16(1, this.seq = (this.seq + 1) & 0xffff, true);
    v.setUint8(3, buttons);
    v.setInt32(4, this.total.x, true);
    v.setInt32(8, this.total.y, true);
    v.setInt32(12, this.total.wheel, true);
    v.setUint8(16, codes.length);
    codes.forEach((c, i) => v.setUint16(17 + i * 2, c, true));
    return v.buffer;
  }
}

/** Sends what's typed in a text box as edits, which also copes with autocorrect replacing words. */
export function bindTyping(input, send) {
  let before = "";
  input.addEventListener("input", () => {
    const now = input.value;
    let same = 0;
    while (same < now.length && same < before.length && now[same] === before[same]) same++;
    const out = "\b".repeat([...before.slice(same)].length) + now.slice(same);
    before = now;
    if (out) send(out);
  });
  input.addEventListener("keydown", (e) => {
    if (e.key === "Enter") { e.preventDefault(); send("\n"); input.value = before = ""; }
    else if (e.key === "Backspace" && !input.value) send("\b");
  });
  return () => { input.value = before = ""; };
}
