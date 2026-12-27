/* ==========================================================================
   Beam · volume and brightness while you watch
   A button for each opens a slider. On a phone you can also swipe up or down on
   the picture: brightness on the left half, volume on the right half.

   Volume is the stream's own, so voices and your other apps keep theirs.
   Brightness: the Android app changes the screen itself, only while you watch.
   Anywhere else the picture gets darker or brighter.
   ========================================================================== */
'use strict';
window.BeamLevels = (function () {
  const { svg, haptic, store } = window.BeamSocial;
  const h = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const SUN = '<circle cx="12" cy="12" r="4"/><path d="M12 2.5v2.5M12 19v2.5M2.5 12H5M19 12h2.5M5.3 5.3L7 7M17 17l1.7 1.7M5.3 18.7L7 17M17 7l1.7-1.7"/>';
  const VOL = '<path d="M4 9v6h4l5 4V5L8 9H4z"/><path class="w1" d="M16 9a4 4 0 0 1 0 6"/><path class="w2" d="M19 6a8 8 0 0 1 0 12"/><path class="off" d="M17 9.5l5 5M22 9.5l-5 5"/>';

  /** One tall slider, like the ones on a phone. from..to in percent */
  function Tall(o) {
    const el = h('div', 'lv ' + o.cls), fill = h('i', 'lv-f'), n = h('b', 'lv-n'), ic = h('span', 'lv-i');
    ic.innerHTML = svg(o.icon);
    el.append(fill, n, ic);
    el.tabIndex = 0;
    ['role', 'aria-label', 'aria-orientation', 'aria-valuemin', 'aria-valuemax'].forEach((k, i) => el.setAttribute(k, ['slider', o.label, 'vertical', o.min, o.max][i]));
    let drag = null;
    const put = v => o.set(clamp(v, o.min, o.max));
    el.addEventListener('pointerdown', e => {
      if (e.button > 0) return;
      e.preventDefault(); e.stopPropagation();
      try { el.setPointerCapture(e.pointerId); } catch (err) { /* noop */ }
      const r = el.getBoundingClientRect();
      drag = { r };
      el.classList.add('hot');
      put(o.min + (o.max - o.min) * clamp((r.bottom - e.clientY) / r.height, 0, 1));
    });
    el.addEventListener('pointermove', e => { if (drag) { put(o.min + (o.max - o.min) * clamp((drag.r.bottom - e.clientY) / drag.r.height, 0, 1)); o.busy(); } });
    ['pointerup', 'pointercancel'].forEach(k => el.addEventListener(k, () => { drag = null; el.classList.remove('hot'); }));
    el.addEventListener('click', e => e.stopPropagation());
    el.addEventListener('wheel', e => { e.preventDefault(); e.stopPropagation(); put(o.get() - Math.sign(e.deltaY) * 5); o.busy(); }, { passive: false });
    el.addEventListener('keydown', e => {
      const d = { ArrowUp: 5, ArrowRight: 5, ArrowDown: -5, ArrowLeft: -5, PageUp: 20, PageDown: -20 }[e.key];
      if (!d) return;
      e.preventDefault(); e.stopPropagation();
      put(o.get() + d); o.busy();
    });
    return { el, paint() { const v = Math.round(o.get()); fill.style.transform = `scaleY(${((v - o.min) / (o.max - o.min)).toFixed(3)})`; n.textContent = v; el.setAttribute('aria-valuenow', v); el.dataset.lv = v <= 0 ? 'off' : v < 50 ? 'low' : 'high'; } };
  }

  /* o: stage, video, player, volBtn, sunBtn, canVol, native(v|null) sets the phone's own brightness 0..1 (null: back to normal), native.get() → 0..1
        mute(on), isMuted(), busy(): keep the buttons on screen, ok(): swiping makes sense right now, tell(text) */
  function Levels(o) {
    const v = o.video, own = o.native; // the phone's screen
    const dim = h('div', 'lv-dim');
    v.after(dim);
    // ---------- brightness
    const B = own ? { min: 1, max: 100, mid: null } : { min: 20, max: 180, mid: 100 };
    let sun = own ? null : clamp(Number(store.get('beam.bright', 100)) || 100, B.min, B.max), first = 50, resting = false;
    if (own) own.get().then(x => { if (x > 0) first = clamp(Math.round(Math.sqrt(x) * 100), 1, 100); paint(); }).catch(() => {});
    const bright = {
      get: () => (sun == null ? first : sun),
      set(x) {
        x = Math.round(x);
        if (B.mid && Math.abs(x - B.mid) < 4) x = B.mid; // easy to find "normal" again
        if (x === sun) return;
        if ((x === B.min || x === B.max || x === B.mid) && sun != null) haptic(8);
        sun = x;
        apply(); paint();
      },
      normal() { sun = own ? null : 100; apply(); paint(); },
      get changed() { return own ? sun != null : sun !== 100; }
    };
    let saveT = null;
    function apply() {
      if (own) { own(sun == null || resting ? null : Math.max(0.004, Math.pow(sun / 100, 2))); return; } // eyes don't work in a straight line
      dim.style.opacity = sun < 100 ? ((100 - sun) / 100).toFixed(3) : '0';
      v.style.filter = sun > 100 ? `brightness(${(sun / 100).toFixed(2)})` : '';
      clearTimeout(saveT); saveT = setTimeout(() => store.set('beam.bright', sun), 400);
    }
    // ---------- volume
    const vol = {
      get: () => (o.isMuted() ? 0 : Math.round(v.volume * 100)),
      set(x) {
        if (!o.canVol) return;
        x = Math.round(x);
        const was = vol.get();
        if (x === was) return;
        if (x > 0) { v.volume = x / 100; store.set('beam.movieVol', x / 100); }
        if ((x > 0) === o.isMuted()) o.mute(x === 0); // all the way down is mute, and up again brings it back
        if (x === 0 || x === 100) haptic(8);
        paint();
      },
      /** Mute, or sound again. After sliding all the way down that's not 1% */
      toggle() { const on = !(o.isMuted() || v.volume === 0); if (!on && o.canVol && v.volume < 0.05) { v.volume = 0.5; store.set('beam.movieVol', 0.5); } o.mute(on); paint(); }
    };

    // ---------- the sliders above their buttons
    const S = {};
    function pop(key, btn, tall, foot) {
      const p = h('div', 'lv-pop');
      p.append(tall.el, foot);
      p.hidden = true;
      ['click', 'pointerdown', 'dblclick'].forEach(n => p.addEventListener(n, e => e.stopPropagation()));
      o.stage.appendChild(p);
      const me = S[key] = { p, btn, tall, t: null };
      // A mouse only has to go there. Then a click is still "mute"
      const over = e => { if (e.pointerType === 'mouse') { clearTimeout(me.t); show(key, true); } }, away = e => { if (e.pointerType === 'mouse') { clearTimeout(me.t); me.t = setTimeout(() => { if (!tall.el.classList.contains('hot')) show(key, false); }, 420); } };
      [btn, p].forEach(x => { x.addEventListener('pointerenter', over); x.addEventListener('pointerleave', away); });
      return me;
    }
    function show(key, on) {
      const me = S[key];
      if (!me) return;
      if (on == null) on = me.p.hidden;
      if (on === !me.p.hidden) return;
      if (on) Object.keys(S).forEach(k => { if (k !== key) show(k, false); });
      me.p.hidden = !on;
      me.btn.classList.toggle('open', on);
      if (!on) return;
      paint();
      const R = o.stage.getBoundingClientRect(), r = me.btn.getBoundingClientRect(), w = me.p.offsetWidth;
      me.p.style.left = Math.round(clamp(r.left + r.width / 2 - R.left - w / 2, 8, R.width - w - 8)) + 'px';
      me.p.style.bottom = Math.round(R.bottom - r.top + 10) + 'px';
      me.p.style.setProperty('--room', Math.round(r.top - R.top - 24) + 'px');
      o.busy();
    }
    const small = (label, html, fn) => { const b = h('button', 'lv-b'); b.type = 'button'; b.innerHTML = html; b.title = label; b.setAttribute('aria-label', label); b.addEventListener('click', () => { fn(); o.busy(); }); return b; };
    const muteB = small('Mute', svg(VOL), () => vol.toggle());
    const normB = small('Normal brightness', own ? 'Auto' : 'Normal', () => { haptic(); bright.normal(); });
    if (o.canVol) pop('vol', o.volBtn, Tall({ cls: 'vol', icon: VOL, label: 'Stream volume', min: 0, max: 100, get: vol.get, set: vol.set, busy: o.busy }), muteB);
    pop('sun', o.sunBtn, Tall({ cls: 'sun', icon: SUN, label: 'Brightness', min: B.min, max: B.max, get: bright.get, set: bright.set, busy: o.busy }), normB);
    o.sunBtn.addEventListener('click', e => { e.stopPropagation(); if (!hover(e) || S.sun.p.hidden) show('sun'); o.busy(); });
    const hover = e => e.pointerType === 'mouse';

    // ---------- swiping on the picture
    const hud = {};
    [['sun', SUN, 'l'], ['vol', VOL, 'r']].forEach(([k, icon, side]) => {
      const t = Tall({ cls: k + ' lv-hud ' + side, icon, label: '', min: k === 'sun' ? B.min : 0, max: k === 'sun' ? B.max : 100, get: k === 'sun' ? bright.get : vol.get, set() {}, busy() {} });
      t.el.removeAttribute('role'); t.el.setAttribute('aria-hidden', 'true'); t.el.tabIndex = -1;
      o.stage.appendChild(t.el);
      hud[k] = t;
    });
    let hudT = null;
    function flash(k, ms) {
      clearTimeout(hudT);
      Object.keys(hud).forEach(x => hud[x].el.classList.toggle('on', x === k));
      if (ms) hudT = setTimeout(() => hud[k].el.classList.remove('on'), ms);
    }
    let g = null, swiped = 0, warned = false;
    const fingers = new Set();
    o.stage.addEventListener('pointerdown', e => {
      if (e.pointerType === 'mouse') return;
      fingers.add(e.pointerId);
      if (fingers.size > 1) { if (g && g.on) flash(g.k, 200); g = null; return; } // two fingers: that's a zoom
      const r = o.stage.getBoundingClientRect(), x = (e.clientX - r.left) / r.width, y = e.clientY - r.top;
      // Not from the very edges: those belong to the phone
      if (e.target !== v || !o.ok() || y < 34 || r.height - y < 30 || (x > 0.45 && x < 0.55)) return;
      g = { id: e.pointerId, k: x < 0.5 ? 'sun' : 'vol', x: e.clientX, y: e.clientY, on: false, len: clamp(r.height * 0.72, 170, 460) };
    }, true);
    o.stage.addEventListener('pointermove', e => {
      if (!g || e.pointerId !== g.id) return;
      const dx = e.clientX - g.x, dy = e.clientY - g.y, side = g.k === 'sun' ? bright : vol;
      if (!g.on) {
        if (Math.abs(dx) > 14 && Math.abs(dx) > Math.abs(dy)) { g = null; return; }
        if (Math.abs(dy) < 14 || Math.abs(dy) < Math.abs(dx) * 1.5) return;
        if (g.k === 'vol' && !o.canVol) { g = null; if (!warned) { warned = true; o.tell('Use the buttons on the side of your phone for volume'); } return; }
        g.on = true; g.y += Math.sign(dy) * 14; g.from = side.get(); // what you already moved counts, also on a phone that's busy
        Object.keys(S).forEach(k => show(k, false));
        paint();
      }
      const span = g.k === 'sun' ? B.max - B.min : 100;
      const want = g.from + (g.y - e.clientY) / g.len * span, lo = g.k === 'sun' ? B.min : 0, hi = g.k === 'sun' ? B.max : 100;
      if (want > hi || want < lo) { g.y = e.clientY; g.from = clamp(want, lo, hi); } // turning back answers at once
      side.set(clamp(want, lo, hi));
      flash(g.k);
    }, true);
    const end = e => {
      fingers.delete(e.pointerId);
      if (!g || e.pointerId !== g.id) return;
      if (g.on) { swiped = Date.now(); flash(g.k, 650); }
      g = null;
    };
    ['pointerup', 'pointercancel'].forEach(n => window.addEventListener(n, end, true));
    // The end of a swipe is not a tap
    o.stage.addEventListener('click', e => { if (Date.now() - swiped < 350 && e.target === v) { swiped = 0; e.stopPropagation(); e.preventDefault(); } }, true);

    function paint() {
      const m = o.isMuted() || v.volume === 0;
      Object.keys(S).forEach(k => S[k].tall.paint());
      hud.sun.paint(); hud.vol.paint();
      muteB.dataset.lv = m ? 'off' : 'high'; muteB.classList.toggle('on', m); muteB.setAttribute('aria-pressed', String(m)); muteB.title = m ? 'Unmute' : 'Mute';
      normB.classList.toggle('on', !bright.changed);
      o.sunBtn.classList.toggle('set', bright.changed);
      if (o.onVolume) o.onVolume(v.volume);
    }
    v.addEventListener('volumechange', paint);
    apply(); paint();
    return {
      show, paint, bright, vol,
      close() { let any = false; Object.keys(S).forEach(k => { if (!S[k].p.hidden) { any = true; show(k, false); } }); return any; },
      get isOpen() { return Object.keys(S).some(k => !S[k].p.hidden); },
      /** A small step with the keyboard */
      step(k, d) { const s = k === 'sun' ? bright : vol; s.set(clamp(s.get() + d, k === 'sun' ? B.min : 0, k === 'sun' ? B.max : 100)); flash(k, 900); },
      /** In a small floating window, or not watching any more: the phone's own brightness */
      rest(on) { if (resting !== !!on) { resting = !!on; if (own) apply(); } }
    };
  }
  return { Levels };
})();
