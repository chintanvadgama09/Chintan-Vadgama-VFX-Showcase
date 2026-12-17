// Moving and resizing the on-screen controls.
//
// Every control (a stick, the D-pad, a key...) can be dragged somewhere else and made bigger or
// smaller. What changed is kept per control mode as an offset, in shares of the screen's width
// and height, and a size. So it fits any screen, and survives the phone being turned around.
// It's drawn with the CSS translate and scale properties. The controls find what a finger
// touches from where each one is on screen, so nothing else needs to know.

const MIN = 0.5, MAX = 1.8;
const PICK_PX = 14;               // a finger this close to a control picks it

/** The controls of one mode that can be moved: every part directly in it, but the extra-keys panel. */
const parts = (root) => [...root.children].filter((el) => !el.classList.contains("more"));

/** A name for each control that stays the same, from its classes as written in the page. */
export function nameControls(root) {
  for (const el of parts(root)) el.dataset.lay ||= el.className.trim().replace(/\s+/g, ".");
}

/** Puts the controls of one mode where `saved` ({name: {x, y, s}}) says. */
export function applyLayout(root, saved) {
  for (const el of parts(root)) {
    const v = saved?.[el.dataset.lay];
    el.style.translate = v && (v.x || v.y) ? `${(v.x * 100).toFixed(3)}vw ${(v.y * 100).toFixed(3)}vh` : "";
    el.style.scale = v && v.s !== 1 ? String(v.s) : "";
  }
}

/**
 * Edits the layouts of every mode on screen, one mode at a time. `roots` is {mode: element},
 * `saved` is {mode: layout}, `first` the mode to start with. `ui` has the page's parts: shield
 * (catches every touch, so nothing reaches the PC meanwhile), bar, modes (buttons with
 * data-value = a mode), hint, size (a range input, in percent), reset, cancel, done, paint
 * (redraws a range input) and show(mode) (puts that mode's controls on screen).
 * Calls onEnd({mode: layout}) with the new layouts, or onEnd(null) when cancelled.
 */
export function editLayout(roots, saved, first, ui, onEnd) {
  const layouts = structuredClone(saved || {});
  const fingers = new Map();
  let root = null, layout = null;
  let picked = null;
  let grab = null;                // what one finger, or two for resizing, started from

  const valueOf = (el) => (layout[el.dataset.lay] ||= { x: 0, y: 0, s: 1 });
  const show = () => applyLayout(root, layout);

  function use(mode) {
    if (!roots[mode]) return;
    pick(null);
    fingers.clear();
    grab = null;
    root?.classList.remove("editing");
    root = roots[mode];
    layout = layouts[mode] ||= {};
    ui.show(mode);
    root.classList.add("editing");
    for (const b of ui.modes.querySelectorAll("button")) b.setAttribute("aria-pressed", String(b.dataset.value === mode));
  }

  function pick(el) {
    picked?.classList.remove("lay-pick");
    picked = el;
    el?.classList.add("lay-pick");
    ui.size.disabled = !el;
    ui.size.value = el ? Math.round(valueOf(el).s * 100) : 100;
    ui.paint(ui.size);
    ui.hint.textContent = el ? "Drag to move it. Pinch with two fingers, or use the slider, to resize."
      : "Touch a control to pick it.";
  }

  function hit(x, y) {
    let best = null, bestD = PICK_PX, bestArea = Infinity;
    for (const el of parts(root)) {
      if (el.hidden || !el.getClientRects().length) continue;
      const r = el.getBoundingClientRect();
      const d = Math.hypot(Math.max(r.left - x, 0, x - r.right), Math.max(r.top - y, 0, y - r.bottom));
      const area = r.width * r.height;
      // Inside several (a button over a bigger one): the smallest is the one meant.
      if (d < bestD || (d === 0 && bestD === 0 && area < bestArea)) { best = el; bestD = d; bestArea = area; }
    }
    return best;
  }

  function start() {
    const v = picked && valueOf(picked);
    if (!v) { grab = null; return; }
    const pts = [...fingers.values()];
    const r = picked.getBoundingClientRect();
    grab = {
      x: v.x, y: v.y, s: v.s, cx: (r.left + r.right) / 2, cy: (r.top + r.bottom) / 2,
      at: { ...pts[0] }, apart: pts.length > 1 ? Math.hypot(pts[1].x - pts[0].x, pts[1].y - pts[0].y) : 0,
    };
  }

  function down(e) {
    e.preventDefault();
    fingers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (fingers.size === 1) pick(hit(e.clientX, e.clientY));
    start();
  }

  function move(e) {
    const f = fingers.get(e.pointerId);
    if (!f) return;
    e.preventDefault();
    f.x = e.clientX; f.y = e.clientY;
    if (!grab) return;
    const v = valueOf(picked);
    const pts = [...fingers.values()];
    if (pts.length > 1 && grab.apart > 20) {
      // Two fingers: pinch to resize.
      const apart = Math.hypot(pts[1].x - pts[0].x, pts[1].y - pts[0].y);
      v.s = Math.round(Math.min(MAX, Math.max(MIN, grab.s * apart / grab.apart)) * 100) / 100;
      ui.size.value = Math.round(v.s * 100);
      ui.paint(ui.size);
    } else {
      // One finger: drag. The middle of the control stays on the screen.
      const W = innerWidth, H = innerHeight;
      const dx = Math.min(W - 8, Math.max(8, grab.cx + pts[0].x - grab.at.x)) - grab.cx;
      const dy = Math.min(H - 8, Math.max(8, grab.cy + pts[0].y - grab.at.y)) - grab.cy;
      v.x = grab.x + dx / W;
      v.y = grab.y + dy / H;
    }
    show();
  }

  function up(e) {
    if (!fingers.delete(e.pointerId)) return;
    start();                      // carry on with the finger that's left
  }

  const shield = ui.shield;
  shield.onpointerdown = down;
  shield.onpointermove = move;
  shield.onpointerup = shield.onpointercancel = up;
  ui.size.oninput = () => {
    ui.paint(ui.size);
    if (!picked) return;
    valueOf(picked).s = Math.min(MAX, Math.max(MIN, ui.size.value / 100));
    show();
  };
  ui.reset.onclick = () => {      // the mode on screen back to how it comes
    for (const k of Object.keys(layout)) delete layout[k];
    show();
    pick(picked);
  };
  const modeButtons = [...ui.modes.querySelectorAll("button")];
  for (const b of modeButtons) b.onclick = () => use(b.dataset.value);
  const end = (result) => {
    shield.onpointerdown = shield.onpointermove = shield.onpointerup = shield.onpointercancel = null;
    ui.size.oninput = ui.reset.onclick = ui.cancel.onclick = ui.done.onclick = null;
    for (const b of modeButtons) b.onclick = null;
    picked?.classList.remove("lay-pick");
    root.classList.remove("editing");
    shield.hidden = ui.bar.hidden = true;
    document.body.classList.remove("laying");
    if (result) {
      // Leave out what's back where it started, so the saved layout stays small.
      for (const [mode, l] of Object.entries(result)) {
        for (const [k, v] of Object.entries(l)) {
          if (Math.abs(v.x) < 0.002 && Math.abs(v.y) < 0.002 && v.s === 1) delete l[k];
        }
        if (!Object.keys(l).length) delete result[mode];
      }
    }
    onEnd(result);
  };
  ui.cancel.onclick = () => {
    for (const [mode, el] of Object.entries(roots)) applyLayout(el, saved?.[mode]);
    end(null);
  };
  ui.done.onclick = () => end(layouts);

  document.body.classList.add("laying");
  shield.hidden = ui.bar.hidden = false;
  use(roots[first] ? first : Object.keys(roots)[0]);
}
