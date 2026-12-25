/* ==========================================================================
   Beam · zoom
   Works like a photo: spread two fingers to zoom in on that spot, drag to look
   around, pinch to come back. With a mouse: the wheel zooms at the pointer and
   dragging moves the picture. There's a slider too, with Fit and Fill.

   The video itself keeps its size. Only `scale` and `translate` change, which
   the graphics chip does for free, and they don't get in the way of animations
   that use `transform`.
   ========================================================================== */
'use strict';
window.BeamZoom = (function () {
  const { svg, haptic } = window.BeamSocial;
  const h = (tag, cls, text) => {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  };
  const SPLIT = !!(window.CSS && CSS.supports && CSS.supports('scale', '2'));
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const calm = () => !!(window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches);

  /* o: stage (what the picture fills), video, button (opens the slider), onChange(mode), onTouch(): someone is using it */
  function Zoom(o) {
    const v = o.video, stage = o.stage;
    const t = v.beamZoom = { z: 1, x: 0, y: 0 }; // z: 1 is the whole picture. x, y: how far its middle moved
    let mode = 'fit', raf = 0, dragged = false, told = '', pillT = null, held = null;

    // ---------- sizes
    function base() {
      const W = v.clientWidth || 1, H = v.clientHeight || 1, vw = v.videoWidth || W, vh = v.videoHeight || H, k = Math.min(W / vw, H / vh);
      const w = vw * k, ht = vh * k, fill = Math.max(W / w, H / ht);
      return { W, H, w, h: ht, fill, max: Math.max(5, fill * 2.5) };
    }
    const room = (b, z) => [Math.max(0, (b.w * z - b.W) / 2), Math.max(0, (b.h * z - b.H) / 2)];
    function fence(b, z, x, y) { const [mx, my] = room(b, z); return { z, x: clamp(x, -mx, mx), y: clamp(y, -my, my) }; }

    function put(z, x, y) {
      t.z = z; t.x = x; t.y = y;
      const still = Math.abs(z - 1) < 0.0005 && Math.abs(x) < 0.05 && Math.abs(y) < 0.05;
      if (SPLIT) { v.style.scale = still ? '' : z.toFixed(4); v.style.translate = still ? '' : `${x.toFixed(2)}px ${y.toFixed(2)}px`; }
      else v.style.transform = still ? '' : `translate(${x.toFixed(2)}px, ${y.toFixed(2)}px) scale(${z.toFixed(4)})`;
      paint();
    }
    function stop() { cancelAnimationFrame(raf); raf = 0; }
    /** Glides there. In steps of our own, so drawings on the picture can follow it exactly */
    function glide(to, ms = 280) {
      stop();
      if (calm() || !ms) { put(to.z, to.x, to.y); return; }
      const a = { z: t.z, x: t.x, y: t.y }, t0 = performance.now();
      const step = now => {
        const p = Math.min(1, (now - t0) / ms), e = 1 - Math.pow(1 - p, 3);
        put(a.z + (to.z - a.z) * e, a.x + (to.x - a.x) * e, a.y + (to.y - a.y) * e);
        raf = p < 1 ? requestAnimationFrame(step) : 0;
      };
      raf = requestAnimationFrame(step);
    }
    function setMode(m) {
      if (m === mode) return;
      mode = m;
      paint();
      if (o.onChange) o.onChange(m);
    }
    /** To this size, keeping the spot (px from the middle of the stage) where it is */
    function around(b, z, px, py, from = t) {
      const k = z / from.z;
      return { z, x: px - (px - from.x) * k, y: py - (py - from.y) * k };
    }
    function to(z, px = 0, py = 0, ms) {
      const b = base(), c = around(b, clamp(z, 1, b.max), px, py), f = fence(b, c.z, c.x, c.y);
      setMode(f.z < 1.01 ? 'fit' : b.fill > 1.03 && Math.abs(f.z / b.fill - 1) < 0.004 ? 'fill' : 'free');
      glide(f, ms);
    }
    const fit = ms => { setMode('fit'); glide({ z: 1, x: 0, y: 0 }, ms); };
    const fill = ms => { const b = base(); setMode(b.fill > 1.005 ? 'fill' : 'fit'); glide({ z: b.fill, x: 0, y: 0 }, ms); };
    /** The stage or the picture got another shape */
    function layout() {
      if (g.n) return;
      const b = base();
      stop();
      if (mode === 'fit') put(1, 0, 0);
      else if (mode === 'fill') { const f = fence(b, b.fill, t.x, t.y); put(f.z, f.x, f.y); } else { const f = fence(b, clamp(t.z, 1, b.max), t.x, t.y); put(f.z, f.x, f.y); }
    }

    // ---------- fingers and mouse
    const pts = new Map();
    const g = { n: 0, a: null, vx: 0, vy: 0, at: 0, snap: '' };
    const spot = p => { const r = stage.getBoundingClientRect(); return { x: p.x - r.left - v.clientWidth / 2, y: p.y - r.top - v.clientHeight / 2 }; };
    // Past the edge it follows more and more slowly, like a rubber band
    const band = (d, size) => (d ? Math.sign(d) * size * 0.55 * (1 - 1 / (Math.abs(d) / size + 1)) : 0);
    const loose = (val, m, size) => (val > m ? m + band(val - m, size) : val < -m ? -m + band(val + m, size) : val);

    function anchor() { // where the fingers are now is the new starting point
      const l = [...pts.values()].map(spot);
      g.n = l.length;
      g.vx = g.vy = 0; g.at = performance.now();
      if (!l.length) { g.a = null; return; }
      const m = l.length > 1 ? { x: (l[0].x + l[1].x) / 2, y: (l[0].y + l[1].y) / 2 } : l[0];
      g.a = { m, d: l.length > 1 ? Math.max(20, Math.hypot(l[0].x - l[1].x, l[0].y - l[1].y)) : 0, z: t.z, x: t.x, y: t.y };
      g.last = m;
    }
    function down(e) {
      if (e.button > 0) return;
      if (!pts.size) { dragged = false; g.sx = e.clientX; g.sy = e.clientY; }
      if (pts.size >= 2) return;
      pts.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (e.pointerType === 'mouse') { try { v.setPointerCapture(e.pointerId); } catch (err) { /* noop */ } }
      if (raf && mode === 'free') stop(); // catch a picture that's still gliding
      if (pts.size === 2) dragged = true;
      anchor();
    }
    function move(e) {
      const p = pts.get(e.pointerId);
      if (!p) return;
      p.x = e.clientX; p.y = e.clientY;
      if (!dragged) {
        if (Math.hypot(p.x - g.sx, p.y - g.sy) < 7) return;
        if (t.z < 1.01) return; // one finger on the whole picture does nothing
        dragged = true;
        anchor();
        stage.classList.add('panning');
        return;
      }
      if (!g.a || (g.n === 1 && t.z < 1.01)) return;
      const l = [...pts.values()].map(spot), b = base(), a = g.a;
      const m = l.length > 1 ? { x: (l[0].x + l[1].x) / 2, y: (l[0].y + l[1].y) / 2 } : l[0];
      let z = a.z;
      if (l.length > 1) {
        z = a.z * Math.max(20, Math.hypot(l[0].x - l[1].x, l[0].y - l[1].y)) / a.d;
        z = z < 1 ? 1 - (1 - 1 / (1 + (1 - z))) * 0.5 : z > b.max ? b.max * (1 + (1 - 1 / (1 + (z / b.max - 1))) * 0.4) : z;
        // A small tick under the fingers where Fit and Fill are
        const near = Math.abs(z - 1) < 0.03 ? 'fit' : b.fill > 1.03 && Math.abs(z / b.fill - 1) < 0.05 ? 'fill' : '';
        if (near !== g.snap) { g.snap = near; if (near) haptic(8); }
        if (near === 'fill') z = b.fill;
        setMode('free');
      }
      const k = z / a.z, [mx, my] = room(b, z);
      const x = loose(m.x - (a.m.x - a.x) * k, mx, b.W), y = loose(m.y - (a.m.y - a.y) * k, my, b.H);
      const now = performance.now(), dt = Math.max(1, now - g.at);
      if (g.last) { const s = Math.min(1, dt / 40); g.vx += ((m.x - g.last.x) / dt - g.vx) * s; g.vy += ((m.y - g.last.y) / dt - g.vy) * s; }
      g.last = m; g.at = now;
      stop();
      put(z, x, y);
      if (o.onTouch) o.onTouch();
    }
    function up(e) {
      if (!pts.delete(e.pointerId)) return;
      if (pts.size) { anchor(); return; } // one finger left: go on dragging with it
      stage.classList.remove('panning');
      const was = g.n, b = base();
      g.n = 0; g.a = null;
      if (!dragged) return;
      if (t.z < 1.04) { fit(); return; }
      const calmNow = performance.now() - g.at > 90; // held still before letting go
      const vx = calmNow || was > 1 ? 0 : g.vx, vy = calmNow || was > 1 ? 0 : g.vy;
      const z = Math.min(t.z, b.max), f = fence(b, z, t.x * (z / t.z) + vx * 190, t.y * (z / t.z) + vy * 190);
      setMode(b.fill > 1.03 && Math.abs(z / b.fill - 1) < 0.004 ? 'fill' : 'free');
      glide(f, vx || vy ? 480 : 260);
    }
    v.addEventListener('pointerdown', down);
    v.addEventListener('pointermove', move);
    ['pointerup', 'pointercancel'].forEach(n => v.addEventListener(n, up));
    // The end of a drag is not a tap
    v.addEventListener('click', e => { if (dragged) { dragged = false; e.stopPropagation(); e.preventDefault(); } }, true);
    v.addEventListener('dragstart', e => e.preventDefault());

    let aim = null, aimT = null;
    v.addEventListener('wheel', e => {
      if (e.altKey || e.metaKey) return;
      e.preventDefault();
      const d = e.deltaY * (e.deltaMode === 1 ? 18 : e.deltaMode === 2 ? 300 : 1);
      if (!d) return;
      const b = base(), p = spot({ x: e.clientX, y: e.clientY });
      const from = aim || { z: t.z, x: t.x, y: t.y }; // several clicks of the wheel add up while it's still moving
      let z = clamp(from.z * Math.exp(-d * (e.ctrlKey ? 0.01 : 0.0018)), 1, b.max);
      if (z < 1.02) z = 1;
      const c = around(b, z, p.x, p.y, from), f = fence(b, c.z, c.x, c.y);
      aim = f;
      clearTimeout(aimT); aimT = setTimeout(() => { aim = null; }, 170);
      setMode(z === 1 ? 'fit' : 'free');
      glide(f, Math.abs(d) < 30 ? 0 : 150);
      if (o.onTouch) o.onTouch();
    }, { passive: false });

    // ---------- the slider and the little "2.4×"
    const pill = h('button', 'zoom-pill'), bar = h('div', 'zoom-bar');
    pill.type = 'button'; pill.title = 'Back to the whole picture';
    pill.innerHTML = '<b></b>' + svg('<path d="M7 7l10 10M17 7L7 17"/>');
    pill.addEventListener('click', e => { e.stopPropagation(); fit(); if (o.onTouch) o.onTouch(); });
    bar.setAttribute('role', 'group'); bar.setAttribute('aria-label', 'Zoom');
    bar.innerHTML = `<div class="zoom-two"><button type="button" data-m="fit">Fit</button><button type="button" data-m="fill">Fill</button></div>
      <button type="button" class="zoom-s" data-s="-1" aria-label="Zoom out">${svg('<path d="M6 12h12"/>')}</button>
      <input type="range" min="0" max="100" step="0.5" aria-label="Zoom">
      <button type="button" class="zoom-s" data-s="1" aria-label="Zoom in">${svg('<path d="M12 6v12M6 12h12"/>')}</button><b class="zoom-n"></b>`;
    const range = bar.querySelector('input'), num = bar.querySelector('.zoom-n');
    const name = z => (z < 1.005 ? '1×' : (z < 9.95 ? z.toFixed(1) : Math.round(z)) + '×');
    function paint() {
      const text = name(t.z), key = text + mode;
      if (bar.classList.contains('on')) {
        const m = Math.log(base().max);
        if (document.activeElement !== range || !range.matches(':active')) range.value = String(clamp(Math.log(Math.max(1, t.z)) / m * 100, 0, 100));
        range.style.setProperty('--p', range.value + '%');
      }
      if (key === told) return;
      const first = !told;
      told = key;
      num.textContent = pill.firstChild.textContent = text;
      bar.querySelectorAll('[data-m]').forEach(b => b.classList.toggle('on', b.dataset.m === mode));
      stage.classList.toggle('zoomed', mode !== 'fit' && t.z > 1.01);
      stage.classList.toggle('zoom-free', mode === 'free');
      if (first) return;
      pill.classList.add('on');
      clearTimeout(pillT);
      pillT = setTimeout(() => pill.classList.remove('on'), 1100);
    }
    range.addEventListener('input', () => { const b = base(); to(Math.exp(range.value / 100 * Math.log(b.max)), 0, 0, 0); if (o.onTouch) o.onTouch(); });
    bar.addEventListener('click', e => {
      e.stopPropagation();
      const b = e.target.closest('button');
      if (!b) return;
      if (b.dataset.m === 'fit') fit(); else if (b.dataset.m === 'fill') fill(); else to(t.z * (b.dataset.s > 0 ? 1.35 : 1 / 1.35));
      if (o.onTouch) o.onTouch();
    });
    ['pointerdown', 'dblclick'].forEach(n => bar.addEventListener(n, e => e.stopPropagation()));
    stage.append(pill, bar);
    function open(on) {
      if (on == null) on = !bar.classList.contains('on');
      bar.classList.toggle('on', on);
      if (o.button) o.button.classList.toggle('active', on);
      if (on) paint();
    }
    if (o.button) o.button.addEventListener('click', e => { e.stopPropagation(); open(); if (o.onTouch) o.onTouch(); });

    if (typeof ResizeObserver === 'function') new ResizeObserver(layout).observe(v); else window.addEventListener('resize', layout);
    ['resize', 'loadedmetadata'].forEach(n => v.addEventListener(n, layout));
    paint();
    return {
      get z() { return t.z; }, get mode() { return mode; }, get max() { return base().max; }, get isOpen() { return bar.classList.contains('on'); },
      /** A finger is on the picture and doing something */
      get busy() { return g.n > 0 && dragged; },
      fit, fill, to, step: n => to(t.z * (n > 0 ? 1.35 : 1 / 1.35)), open, layout,
      /** The whole picture for a while (a floating window), then back to how it was */
      rest(on) {
        if (on && !held) { held = { mode, z: t.z }; fit(0); } else if (!on && held) { const w = held; held = null; if (w.mode === 'fill') fill(0); else if (w.mode === 'free') to(w.z, 0, 0, 0); }
      }
    };
  }

  return { Zoom };
})();
