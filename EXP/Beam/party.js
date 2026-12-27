/* ==========================================================================
   Beam · party layer
   Ink        glowing drawing + laser pointer over the picture
   Ambient    light around the picture that follows its colours
   reveal     iris-in when the stream starts
   countdown  3 · 2 · 1
   Cards      polls and ready checks
   Notices    "Maya joined", big enough to see from the sofa
   Segs       sliding highlight behind every segmented control
   ========================================================================== */
'use strict';
window.BeamParty = (function () {
  const { rid, svg, cleanName, nameColor, haptic } = window.BeamSocial;
  const h = (tag, cls, text) => {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  };
  const calm = () => !!(window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches);
  const HEX = /^#[0-9a-f]{6}$/i;
  function animate(node, kf, opt) { try { return node.animate(kf, opt); } catch (e) { return null; } }

  // Where the picture really is inside its element (letterbox, crop and zoom aware)
  function videoBox(video) {
    const W = video.clientWidth, H = video.clientHeight, vw = video.videoWidth || 16, vh = video.videoHeight || 9;
    const cover = getComputedStyle(video).objectFit === 'cover';
    const k = cover ? Math.max(W / vw, H / vh) : Math.min(W / vw, H / vh);
    const zm = video.beamZoom || { z: 1, x: 0, y: 0 }, w = vw * k * zm.z, ht = vh * k * zm.z; // zoom.js
    return { x: (W - w) / 2 + zm.x, y: (H - ht) / 2 + zm.y, w, h: ht };
  }

  // ------------------------------------------------------------- ink
  const COLORS = ['#ff4d6d', '#ffd23f', '#3ddc97', '#5ab0ff', '#b06cff', '#ffffff'];
  const PEN_LIFE = 5200, PEN_FADE = 900, LASER_LIFE = 420, MAX_PTS = 1500;

  function cleanInk(d) {
    if (!d || typeof d !== 'object' || !Array.isArray(d.p) || d.p.length > 400 || d.p.length % 2) return null;
    if (!d.p.every(n => Number.isInteger(n) && n >= -2000 && n <= 12000)) return null;
    // s: whose screen it was drawn on. Without one it's the host's
    return { type: 'ink', k: d.k === 'l' ? 'l' : 'p', id: String(d.id || '').slice(0, 12), c: HEX.test(d.c) ? d.c : '#ffffff', p: d.p, e: d.e ? 1 : 0, s: /^[\w-]{1,40}$/.test(d.s || '') ? d.s : 'host' };
  }

  /* o: stage (element that holds the video), video, send(msg), onToggle(on),
        box() → where the picture is, instead of measuring the video */
  function Ink(o) {
    const area = o.box || (() => videoBox(o.video));
    const cv = h('canvas', 'ink');
    o.stage.appendChild(cv);
    const g = cv.getContext('2d');
    const strokes = new Map();
    let raf = 0, tool = 'p', color = COLORS[0], on = false, bar = null, cur = null, dpr = 1;

    function fit() {
      dpr = Math.min(2, window.devicePixelRatio || 1);
      const w = Math.round(cv.clientWidth * dpr), ht = Math.round(cv.clientHeight * dpr);
      if (cv.width !== w || cv.height !== ht) { cv.width = w; cv.height = ht; }
    }
    function put(d, name) {
      const key = (d.from || 'me') + ':' + d.id;
      let s = strokes.get(key);
      if (!s) {
        if (strokes.size > 60) strokes.delete(strokes.keys().next().value);
        s = { k: d.k, c: d.c, pts: [], name, done: false, last: 0 };
        strokes.set(key, s);
      }
      const now = performance.now();
      for (let i = 0; i < d.p.length; i += 2) s.pts.push({ x: d.p[i] / 1e4, y: d.p[i + 1] / 1e4, t: now });
      if (s.pts.length > MAX_PTS) s.pts.splice(0, s.pts.length - MAX_PTS);
      s.last = now;
      if (d.e) s.done = true;
      if (!raf) raf = requestAnimationFrame(draw);
    }

    function trace(pts, box) {
      const X = p => (box.x + p.x * box.w) * dpr, Y = p => (box.y + p.y * box.h) * dpr;
      g.beginPath();
      g.moveTo(X(pts[0]), Y(pts[0]));
      if (pts.length === 1) { g.lineTo(X(pts[0]) + 0.1, Y(pts[0])); return; }
      for (let i = 1; i < pts.length - 1; i++) {
        const a = pts[i], b = pts[i + 1];
        g.quadraticCurveTo(X(a), Y(a), (X(a) + X(b)) / 2, (Y(a) + Y(b)) / 2);
      }
      const z = pts[pts.length - 1];
      g.lineTo(X(z), Y(z));
    }
    function tag(s, x, y, alpha) {
      if (!s.name) return;
      g.globalAlpha = alpha;
      g.font = `700 ${11 * dpr}px Inter, system-ui, sans-serif`;
      const w = g.measureText(s.name).width + 14 * dpr, bx = x + 12 * dpr, by = y + 12 * dpr, bh = 20 * dpr;
      g.fillStyle = s.c;
      g.beginPath();
      if (g.roundRect) g.roundRect(bx, by, w, bh, 10 * dpr); else g.rect(bx, by, w, bh);
      g.fill();
      g.fillStyle = '#09090b';
      g.textBaseline = 'middle';
      g.fillText(s.name, bx + 7 * dpr, by + bh / 2 + dpr * 0.5);
    }
    function draw() {
      raf = 0;
      fit();
      g.clearRect(0, 0, cv.width, cv.height);
      const now = performance.now(), box = area();
      const unit = Math.max(3, Math.min(box.w, box.h) * 0.007) * dpr;
      g.lineCap = g.lineJoin = 'round';
      strokes.forEach((s, key) => {
        const life = s.k === 'l' ? LASER_LIFE : PEN_LIFE;
        // The line dissolves from where it began, like a comet's tail
        let i = 0;
        while (i < s.pts.length && now - s.pts[i].t > life + (s.k === 'l' ? 0 : PEN_FADE)) i++;
        if (i) s.pts.splice(0, i);
        if (!s.pts.length) { if (s.done || now - s.last > 8000) strokes.delete(key); return; }
        const z = s.pts[s.pts.length - 1];
        const zx = (box.x + z.x * box.w) * dpr, zy = (box.y + z.y * box.h) * dpr;
        g.strokeStyle = s.c;
        if (s.k === 'l') {
          for (let j = 1; j < s.pts.length; j++) {
            const f = 1 - (now - s.pts[j].t) / life;
            if (f <= 0) continue;
            g.globalAlpha = f * 0.8;
            g.lineWidth = unit * 1.6 * f;
            trace([s.pts[j - 1], s.pts[j]], box);
            g.stroke();
          }
          const f = Math.max(0, 1 - Math.max(0, now - z.t - 120) / life), beat = 1 + 0.12 * Math.sin(now / 90);
          [[3.4, 0.16], [2, 0.35], [1.1, 1]].forEach(([r, a]) => { g.globalAlpha = a * f; g.fillStyle = s.c; g.beginPath(); g.arc(zx, zy, unit * r * beat, 0, 7); g.fill(); });
          g.globalAlpha = f; g.fillStyle = '#fff';
          g.beginPath(); g.arc(zx, zy, unit * 0.5, 0, 7); g.fill();
          tag(s, zx, zy, f);
        } else {
          const f = Math.max(0, Math.min(1, 1 - (now - z.t - PEN_LIFE) / PEN_FADE));
          trace(s.pts, box);
          [[4.6, 0.14], [2.5, 0.28], [1.15, 0.95]].forEach(([w, a]) => { g.globalAlpha = a * f; g.lineWidth = unit * w; g.stroke(); });
          g.globalAlpha = 0.85 * f; g.strokeStyle = '#fff'; g.lineWidth = unit * 0.36; g.stroke();
          if (!s.done || now - s.last < 900) tag(s, zx, zy, f * (s.done ? Math.max(0, 1 - (now - s.last) / 900) : 1));
        }
      });
      g.globalAlpha = 1;
      if (strokes.size) raf = requestAnimationFrame(draw);
    }

    // --- drawing
    const at = e => {
      const r = cv.getBoundingClientRect(), b = area();
      return [Math.round(Math.max(-0.1, Math.min(1.1, (e.clientX - r.left - b.x) / b.w)) * 1e4), Math.round(Math.max(-0.1, Math.min(1.1, (e.clientY - r.top - b.y) / b.h)) * 1e4)];
    };
    function flush(end) {
      if (!cur) return;
      clearTimeout(cur.t); cur.t = 0;
      if (cur.p.length || end) {
        const d = { type: 'ink', k: cur.k, id: cur.id, c: color, p: cur.p, e: end ? 1 : 0 };
        cur.p = [];
        o.send(d);
      }
      if (end) cur = null;
    }
    function push(e) {
      const evs = e.getCoalescedEvents ? e.getCoalescedEvents() : [], p = [];
      (evs.length ? evs : [e]).forEach(x => {
        const [a, b] = at(x);
        if (Math.abs(a - cur.x) + Math.abs(b - cur.y) < 14) return;
        cur.x = a; cur.y = b;
        p.push(a, b);
      });
      if (!p.length) return;
      cur.p.push(...p);
      put({ id: cur.id, k: cur.k, c: color, p }, '');
      if (cur.p.length > 300) flush();
      else if (!cur.t) cur.t = setTimeout(flush, 33);
    }
    cv.addEventListener('pointerdown', e => {
      if (!on || e.button > 0) return;
      e.preventDefault(); e.stopPropagation();
      if (cur) flush(true);
      try { cv.setPointerCapture(e.pointerId); } catch (err) { /* noop */ }
      cur = { id: rid(8), k: tool, p: [], x: -9999, y: -9999, ptr: e.pointerId, t: 0 };
      push(e);
    });
    cv.addEventListener('pointermove', e => {
      if (!on) return;
      if (!cur && tool === 'l' && e.pointerType === 'mouse') cur = { id: rid(8), k: 'l', p: [], x: -9999, y: -9999, ptr: e.pointerId, t: 0, hover: true };
      if (cur && cur.ptr === e.pointerId) push(e);
    });
    const end = e => { if (cur && cur.ptr === e.pointerId) flush(true); };
    ['pointerup', 'pointercancel', 'pointerleave'].forEach(ev => cv.addEventListener(ev, end));
    cv.addEventListener('click', e => { if (on) e.stopPropagation(); });

    // --- toolbar
    function build() {
      bar = h('div', 'ink-bar');
      const tools = h('div', 'ink-tools');
      [['p', 'Draw', '<path d="M4 20l1-4L16.5 4.5a2.1 2.1 0 0 1 3 3L8 19z"/>'], ['l', 'Laser', '<circle cx="12" cy="12" r="2.6"/><path d="M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2 2M16.4 16.4l2 2M18.4 5.6l-2 2M7.6 16.4l-2 2"/>']].forEach(([id, name, icon]) => {
        const b = h('button', 'ink-t' + (id === tool ? ' on' : ''));
        b.type = 'button';
        b.innerHTML = svg(icon);
        b.appendChild(h('span', '', name));
        b.addEventListener('click', () => { flushAll(); tool = id; tools.querySelectorAll('button').forEach(x => x.classList.toggle('on', x === b)); cv.classList.toggle('laser', id === 'l'); });
        tools.appendChild(b);
      });
      const cols = h('div', 'ink-cols');
      COLORS.forEach(c => {
        const b = h('button', 'ink-c' + (c === color ? ' on' : ''));
        b.type = 'button';
        b.style.setProperty('--c', c);
        b.setAttribute('aria-label', 'Colour ' + c);
        b.addEventListener('click', () => { flushAll(); color = c; cols.querySelectorAll('button').forEach(x => x.classList.toggle('on', x === b)); });
        cols.appendChild(b);
      });
      const x = h('button', 'btn btn-primary btn-sm', 'Done');
      x.type = 'button';
      x.addEventListener('click', () => set(false));
      bar.append(tools, cols, x);
      bar.addEventListener('click', e => e.stopPropagation());
      o.stage.appendChild(bar);
    }
    const flushAll = () => { if (cur) flush(true); };
    const key = e => { if (e.key === 'Escape') set(false); };
    function set(v) {
      if (v === on) return;
      on = v;
      if (!bar) build();
      void bar.offsetWidth;
      cv.classList.toggle('on', on);
      bar.classList.toggle('on', on);
      if (on) document.addEventListener('keydown', key);
      else { flushAll(); document.removeEventListener('keydown', key); }
      if (o.onToggle) o.onToggle(on);
    }
    return {
      get on() { return on; },
      get busy() { return on || strokes.size > 0; },
      set, toggle: () => set(!on),
      /** Another picture is in front now: these lines weren't about it */
      clear() { flushAll(); strokes.clear(); },
      /** A checked stroke from someone else */
      remote(d, name) { put(d, name); },
      /** Paint what's on screen onto a snapshot of the video */
      stamp(ctx, w, ht) {
        if (!strokes.size) return;
        const b = area();
        ctx.drawImage(cv, b.x * dpr, b.y * dpr, b.w * dpr, b.h * dpr, 0, 0, w, ht);
      }
    };
  }

  // ------------------------------------------------------------- ambient light
  function Ambient(video, canvas) {
    canvas.width = 32; canvas.height = 18;
    const g = canvas.getContext('2d', { alpha: false });
    let on = false, timer = null, warm = 0;
    g.fillStyle = '#000'; g.fillRect(0, 0, 32, 18);
    function tick() {
      timer = setTimeout(tick, 90);
      if (document.hidden) return;
      const live = !video.paused && video.readyState >= 2 && video.videoWidth;
      if (live) { g.globalAlpha = warm < 6 ? 0.5 : 0.16; warm++; try { g.drawImage(video, 0, 0, 32, 18); } catch (e) { /* not ready */ } }
      else if (warm) { g.globalAlpha = 0.12; g.fillRect(0, 0, 32, 18); if (++warm > 60) warm = 0; }
      canvas.classList.toggle('lit', !!live);
    }
    return {
      get on() { return on; },
      set(v) {
        on = !!v;
        clearTimeout(timer);
        canvas.hidden = !on;
        if (on) tick();
      },
      /** Take the colours from another picture */
      from(v) { if (v !== video) { video = v; warm = 0; } }
    };
  }

  // The picture opens up from the middle when the stream starts
  function reveal(node) {
    if (calm()) { animate(node, [{ opacity: 0 }, { opacity: 1 }], { duration: 400 }); return; }
    animate(node, [
      { clipPath: 'circle(0% at 50% 50%)', filter: 'blur(26px) brightness(1.7)', transform: 'scale(1.12)' },
      { clipPath: 'circle(42% at 50% 50%)', filter: 'blur(9px) brightness(1.25)', transform: 'scale(1.05)', offset: 0.45 },
      { clipPath: 'circle(76% at 50% 50%)', filter: 'blur(0) brightness(1)', transform: 'none' }
    ], { duration: 1250, easing: 'cubic-bezier(.3,.7,.2,1)' });
  }
  // A quick breath when the source changes or the stream resumes
  function pulse(node) {
    animate(node, [{ filter: 'blur(14px) brightness(.6)', transform: 'scale(1.03)' }, { filter: 'blur(0) brightness(1)', transform: 'none' }], { duration: calm() ? 200 : 620, easing: 'cubic-bezier(.2,.8,.2,1)' });
  }

  // ------------------------------------------------------------- countdown
  let counting = null;
  function countdown(stage, n, end) {
    if (counting) counting();
    n = Math.max(1, Math.min(10, n | 0));
    const box = h('div', 'cd');
    box.innerHTML = '<div class="cd-in"><svg viewBox="0 0 120 120"><circle class="cd-bg" cx="60" cy="60" r="54"/><circle class="cd-fg" cx="60" cy="60" r="54"/></svg><b></b></div>';
    stage.appendChild(box);
    animate(box, [{ opacity: 0 }, { opacity: 1 }], { duration: 220 });
    const num = box.querySelector('b'), ring = box.querySelector('.cd-fg'), L = 2 * Math.PI * 54;
    ring.style.strokeDasharray = L;
    let t = null;
    return new Promise(res => {
      const finish = ok => { clearTimeout(t); counting = null; setTimeout(() => box.remove(), ok ? 420 : 0); res(ok); };
      counting = () => finish(false);
      const wave = big => {
        const w = h('i', 'cd-wave');
        box.appendChild(w);
        const a = animate(w, [{ transform: 'translate(-50%,-50%) scale(.6)', opacity: 0.7 }, { transform: `translate(-50%,-50%) scale(${big ? 9 : 3})`, opacity: 0 }], { duration: big ? 900 : 950, easing: 'cubic-bezier(.1,.6,.3,1)' });
        if (a) a.onfinish = () => w.remove(); else w.remove();
      };
      const step = () => {
        if (n > 0) {
          num.textContent = n;
          haptic(18);
          if (!calm()) wave(false);
          animate(num, calm() ? [{ opacity: 0 }, { opacity: 1 }] : [
            { transform: 'scale(2.6)', opacity: 0, filter: 'blur(14px)' },
            { transform: 'scale(.94)', opacity: 1, filter: 'blur(0)', offset: 0.28 },
            { transform: 'scale(1)', opacity: 1, filter: 'blur(0)', offset: 0.75 },
            { transform: 'scale(.6)', opacity: 0, filter: 'blur(6px)' }
          ], { duration: 990, easing: 'cubic-bezier(.2,.8,.2,1)', fill: 'forwards' });
          animate(ring, [{ strokeDashoffset: 0 }, { strokeDashoffset: L }], { duration: 990, easing: 'linear', fill: 'forwards' });
          n--;
          t = setTimeout(step, 1000);
        } else {
          num.innerHTML = '<svg viewBox="0 0 24 24"><path d="M8 5.5v13l11-6.5z"/></svg>';
          haptic([20, 40, 60]);
          if (!calm()) wave(true);
          animate(num, [{ transform: 'scale(.3)', opacity: 0 }, { transform: 'scale(1.25)', opacity: 1, offset: 0.5 }, { transform: 'scale(1.7)', opacity: 0 }], { duration: 640, easing: 'cubic-bezier(.2,.8,.2,1)', fill: 'forwards' });
          animate(box, [{ opacity: 1 }, { opacity: 0 }], { duration: 380, delay: 320, fill: 'forwards' });
          if (end) end();
          finish(true);
        }
      };
      step();
    });
  }

  // ------------------------------------------------------------- polls and ready checks
  // The host keeps the votes; everyone else only ever sees totals.
  function Poll(q, opts, seconds) {
    const votes = new Map();
    const p = {
      id: rid(6), q: String(q).slice(0, 90), o: opts.map(s => String(s).slice(0, 40)).slice(0, 4), open: true,
      ends: seconds ? Date.now() + seconds * 1000 : 0, secs: seconds || 0,
      vote(who, i) { i |= 0; if (!p.open || i < 0 || i >= p.o.length || votes.get(who) === i) return false; votes.set(who, i); return true; },
      view() {
        const c = p.o.map(() => 0);
        votes.forEach(i => c[i]++);
        return { id: p.id, q: p.q, o: p.o, c, n: votes.size, open: p.open, all: !!p.all, left: p.ends ? Math.max(0, p.ends - Date.now()) : 0, secs: p.secs };
      },
      voted: who => votes.has(who),
      result() {
        const v = p.view(), top = Math.max(...v.c);
        if (!top) return `Poll closed: “${p.q}” got no votes`;
        const win = v.o.filter((_, i) => v.c[i] === top);
        return win.length > 1 ? `Poll: “${p.q}” is a tie between ${win.join(' and ')}` : `Poll: “${p.q}” → ${win[0]} (${top} of ${v.n})`;
      }
    };
    return p;
  }
  function Ready() {
    const ok = new Set(['host']);
    const r = {
      id: rid(6), open: true,
      mark(id) { if (!r.open || ok.has(id)) return false; ok.add(id); return true; },
      view: people => ({ id: r.id, open: r.open, list: people.map(p => ({ id: p.id, n: p.n, ok: ok.has(p.id) })) }),
      all: people => people.length > 1 && people.every(p => ok.has(p.id))
    };
    return r;
  }

  // Whatever arrives over the wire, shape it before showing it
  function cleanPoll(p) {
    if (!p || typeof p !== 'object' || !Array.isArray(p.o) || p.o.length < 2 || p.o.length > 4) return null;
    return {
      id: String(p.id || '').slice(0, 12), q: String(p.q || '').slice(0, 90), o: p.o.map(s => String(s).slice(0, 40)),
      c: p.o.map((_, i) => Math.max(0, (p.c && p.c[i]) | 0)), n: Math.max(0, p.n | 0), open: !!p.open, all: !!p.all, left: Math.max(0, p.left | 0), secs: Math.max(0, p.secs | 0)
    };
  }
  function cleanReady(r) {
    if (!r || typeof r !== 'object' || !Array.isArray(r.list)) return null;
    return { id: String(r.id || '').slice(0, 12), open: !!r.open, list: r.list.slice(0, 40).map(x => ({ id: String((x && x.id) || '').slice(0, 40), n: cleanName(x && x.n), ok: !!(x && x.ok) })) };
  }

  /* One slot per kind. o: me() → id, onVote(id, i), onReady(id), onEnd(id) (host only), fx(def) */
  function Cards(root, o) {
    root.classList.add('lcs');
    const slot = {};
    function card(kind, id, build) {
      let c = slot[kind];
      if (c && c.id !== id) { c.el.remove(); clearTimeout(c.t); c = null; }
      if (!c) {
        c = slot[kind] = { id, el: h('div', 'lc lc-' + kind), t: null };
        c.el.addEventListener('click', e => e.stopPropagation());
        build(c);
        root.appendChild(c.el);
        animate(c.el, [{ opacity: 0, transform: 'translateY(-18px) scale(.9)' }, { opacity: 1, transform: 'translateY(3px) scale(1.02)', offset: 0.6 }, { opacity: 1, transform: 'none' }], { duration: 480, easing: 'cubic-bezier(.2,.9,.3,1)' });
      }
      return c;
    }
    function away(kind, ms) {
      const c = slot[kind];
      if (!c) return;
      clearTimeout(c.t);
      c.t = setTimeout(() => {
        const a = animate(c.el, [{ opacity: 1 }, { opacity: 0, transform: 'translateY(-14px) scale(.94)' }], { duration: 260, easing: 'ease-in', fill: 'forwards' });
        setTimeout(() => c.el.remove(), a ? 260 : 0);
        if (slot[kind] === c) delete slot[kind];
      }, ms);
    }
    function head(c, label) {
      const top = h('div', 'lc-head');
      top.appendChild(h('span', 'lc-k', label));
      if (o.onEnd) {
        const b = h('button', 'link-btn', 'End');
        b.type = 'button';
        b.addEventListener('click', () => o.onEnd(c.id));
        top.appendChild(b);
      }
      const x = h('button', 'lc-x');
      x.type = 'button';
      x.setAttribute('aria-label', 'Hide');
      x.innerHTML = svg('<path d="M6 6l12 12M18 6L6 18"/>');
      x.addEventListener('click', () => { c.hidden = true; c.el.hidden = true; });
      top.appendChild(x);
      c.el.appendChild(top);
    }
    return {
      poll(raw) {
        const p = cleanPoll(raw);
        if (!p) return;
        const c = card('poll', p.id, k => {
          head(k, 'Poll');
          k.el.appendChild(h('h4', '', p.q));
          k.opts = p.o.map((t, i) => {
            const b = h('button', 'po');
            b.type = 'button';
            b.innerHTML = '<i></i><span></span><b></b>';
            b.querySelector('span').textContent = t;
            b.addEventListener('click', () => {
              if (!k.open) return;
              haptic(12);
              k.mine = i;
              k.opts.forEach((y, j) => y.classList.toggle('mine', j === i));
              animate(b, [{ transform: 'scale(.95)' }, { transform: 'scale(1.02)' }, { transform: 'scale(1)' }], { duration: 260 });
              o.onVote(p.id, i);
            });
            k.el.appendChild(b);
            return b;
          });
          if (p.secs) { const l = h('div', 'lc-time'); l.appendChild(k.bar = h('i')); k.el.appendChild(l); animate(k.bar, [{ transform: `scaleX(${p.left / (p.secs * 1000)})` }, { transform: 'scaleX(0)' }], { duration: Math.max(1, p.left), fill: 'forwards' }); }
          k.el.appendChild(k.foot = h('div', 'lc-foot'));
        });
        const was = c.open;
        c.open = p.open;
        const top = Math.max(...p.c);
        c.opts.forEach((b, i) => {
          const pct = p.n ? Math.round(p.c[i] / p.n * 100) : 0;
          b.querySelector('i').style.transform = `scaleX(${pct / 100})`;
          b.querySelector('b').textContent = p.n ? pct + '%' : '';
          b.classList.toggle('win', !p.open && top > 0 && p.c[i] === top);
          b.classList.toggle('lose', !p.open && p.c[i] !== top);
        });
        c.el.classList.toggle('closed', !p.open);
        clearInterval(c.tick);
        const till = performance.now() + p.left, foot = () => {
          const s = Math.ceil((till - performance.now()) / 1000), votes = `${p.n} vote${p.n === 1 ? '' : 's'}`;
          c.foot.textContent = p.open ? votes + (c.mine == null ? ' · tap to vote' : ' · tap to change') + (p.secs && s > 0 ? ` · ${s}s` : '') : (p.all ? 'Everyone voted' : votes + ' · closed');
        };
        foot();
        if (p.open && p.secs) c.tick = setInterval(() => { if (c.el.isConnected) foot(); else clearInterval(c.tick); }, 250);
        if (!p.open) {
          if (was && c.hidden) { c.hidden = false; c.el.hidden = false; }
          if (was && top > 0 && o.party) o.party();
          away('poll', 7000);
        }
      },
      ready(raw) {
        const r = cleanReady(raw);
        if (!r) return;
        const me = o.me(), mine = r.list.find(x => x.id === me), n = r.list.filter(x => x.ok).length, all = n === r.list.length && n > 1;
        const c = card('ready', r.id, k => {
          head(k, 'Ready check');
          k.el.appendChild(k.title = h('h4', '', 'Everyone ready?'));
          k.el.appendChild(k.list = h('div', 'rc-list'));
          if (me !== 'host') {
            k.btn = h('button', 'btn btn-primary btn-block', 'I\'m ready');
            k.btn.type = 'button';
            k.btn.addEventListener('click', () => { haptic(18); o.onReady(r.id); k.btn.disabled = true; k.btn.textContent = 'Ready ✓'; });
            k.el.appendChild(k.btn);
          }
          k.dots = new Map();
        });
        if (!r.open && !all) { away('ready', 0); return; }
        const ids = new Set(r.list.map(x => x.id));
        c.dots.forEach((d, id) => { if (!ids.has(id)) { d.remove(); c.dots.delete(id); } });
        r.list.forEach(x => {
          let d = c.dots.get(x.id);
          if (!d) {
            d = h('div', 'rc');
            d.style.setProperty('--c', nameColor(x.n || 'Guest'));
            d.innerHTML = `<span><b></b>${svg('<path d="M5 12.5l4.5 4.5L19 7.5"/>')}</span><em></em>`;
            c.list.appendChild(d);
            c.dots.set(x.id, d);
          }
          d.querySelector('b').textContent = (Array.from(x.n || '?')[0] || '?').toUpperCase();
          d.querySelector('em').textContent = x.id === me ? 'You' : x.n || 'Guest';
          if (x.ok && !d.classList.contains('ok')) { d.classList.add('ok'); animate(d.firstElementChild, [{ transform: 'scale(.7)' }, { transform: 'scale(1.18)' }, { transform: 'scale(1)' }], { duration: 380, easing: 'cubic-bezier(.3,1.6,.5,1)' }); }
        });
        c.title.textContent = all ? 'Everyone\'s ready!' : `${n} of ${r.list.length} ready`;
        c.el.classList.toggle('all', all);
        if (c.btn && mine && mine.ok) { c.btn.disabled = true; c.btn.textContent = 'Ready ✓'; }
        if (all) { if (!c.fired) { c.fired = true; c.el.hidden = false; if (o.party) o.party(); } away('ready', 1600); }
      },
      clear() { Object.keys(slot).forEach(k => away(k, 0)); }
    };
  }

  // ------------------------------------------------------------- big notices
  /* Someone is here! Shown over everything for a few seconds, or until you answer */
  function Notices(root) {
    const box = h('div', 'ntcs');
    root.appendChild(box);
    let arrivals = null;
    function show(o) {
      const el = h('div', 'ntc' + (o.kind ? ' ' + o.kind : '')), av = h('span', 'ntc-av'), t = h('div', 'ntc-t'), n = { el, gone: false, o };
      el.setAttribute('role', 'status');
      const fill = () => {
        el.style.setProperty('--c', nameColor(o.name));
        av.innerHTML = '<i></i><i></i><b></b>';
        av.querySelector('b').textContent = o.count > 1 ? o.count : (Array.from(o.name)[0] || '?').toUpperCase();
        t.textContent = ''; t.append(h('b', '', o.title), h('span', '', o.sub || ''));
      };
      fill();
      el.append(av, t);
      if (o.buttons) {
        const r = h('div', 'ntc-r');
        o.buttons.forEach(([label, main, fn]) => { const b = h('button', 'btn btn-sm ' + (main ? 'btn-primary' : 'btn-ghost'), label); b.type = 'button'; b.addEventListener('click', e => { e.stopPropagation(); n.close(); fn(); }); r.appendChild(b); });
        el.appendChild(r);
      } else el.addEventListener('click', e => { e.stopPropagation(); n.close(); });
      n.close = () => { if (n.gone) return; n.gone = true; clearTimeout(n.t); const a = animate(el, [{ opacity: 1 }, { opacity: 0, transform: 'translateY(-26px) scale(.94)' }], { duration: 240, easing: 'ease-in', fill: 'forwards' }); setTimeout(() => el.remove(), a ? 240 : 0); };
      n.stay = ms => { clearTimeout(n.t); if (ms) n.t = setTimeout(n.close, ms); };
      n.fill = p => { Object.assign(o, p); fill(); animate(el, [{ transform: 'scale(1)' }, { transform: 'scale(1.04)' }, { transform: 'scale(1)' }], { duration: 300 }); };
      while (box.children.length > 2) box.firstChild.remove();
      box.appendChild(el);
      animate(el, [{ opacity: 0, transform: 'translateY(-46px) scale(.8)' }, { opacity: 1, transform: 'translateY(6px) scale(1.03)', offset: 0.6 }, { opacity: 1, transform: 'none' }], { duration: 560, easing: 'cubic-bezier(.2,.9,.3,1)' });
      n.stay(o.ms);
      return n;
    }
    return {
      box, show,
      /** Several at once share one notice */
      join(name, sub) {
        name = cleanName(name) || 'Someone';
        if (arrivals && !arrivals.gone && arrivals.el.isConnected) {
          const l = arrivals.names; l.push(name);
          arrivals.fill({ name, count: l.length, title: l.length === 2 ? `${l[0]} and ${l[1]} joined` : `${l[l.length - 1]} and ${l.length - 1} others joined`, sub });
          arrivals.stay(5200);
          return;
        }
        arrivals = show({ kind: 'join', name, title: `${name} joined`, sub, ms: 5200 });
        arrivals.names = [name];
      }
    };
  }

  // Poll editor (host)
  const PRESETS = [['Next episode?', 'Yes!', 'Sleep first'], ['Snack break?', 'Yes please', 'Keep going'], ['How is it so far?', 'Loving it', 'It\'s okay', 'Not for me'], ['Too loud?', 'Turn it down', 'Perfect', 'Louder!']];
  function pollEditor(onStart) {
    const m = h('div', 'modal');
    m.innerHTML = `<form class="modal-card" role="dialog" aria-label="New poll">
      <div class="modal-head"><h3>New poll</h3><button type="button" class="icon-btn" data-x aria-label="Close">${svg('<path d="M6 6l12 12M18 6L6 18"/>')}</button></div>
      <div class="pe-pre"></div>
      <div class="field"><label for="peQ">Question</label><input id="peQ" maxlength="90" placeholder="What should we watch next?" autocomplete="off"></div>
      <div class="field"><span class="lbl">Answers (2 to 4)</span><div class="pe-opts"></div></div>
      <div class="field"><span class="lbl">Closes after</span><div class="seg pe-time"><button type="button" data-v="10" class="on">10 s</button><button type="button" data-v="30">30 s</button><button type="button" data-v="60">1 min</button><button type="button" data-v="0">I'll end it</button></div><p class="hint pe-hint">Or as soon as everyone has voted</p></div>
      <button class="btn btn-primary btn-block btn-lg">Start poll</button></form>`;
    const q = s => m.querySelector(s), form = q('form'), go = form.querySelector('.btn-lg');
    const ins = [0, 1, 2, 3].map(i => { const n = h('input'); n.maxLength = 40; n.placeholder = i < 2 ? `Answer ${i + 1}` : `Answer ${i + 1} (optional)`; n.autocomplete = 'off'; n.setAttribute('aria-label', `Answer ${i + 1}`); q('.pe-opts').appendChild(n); return n; });
    let secs = 10;
    const answers = () => ins.map(i => i.value.trim()).filter(Boolean);
    const check = () => { go.disabled = !q('#peQ').value.trim() || answers().length < 2; };
    PRESETS.forEach(p => {
      const b = h('button', 'pe-chip', p[0]);
      b.type = 'button';
      b.addEventListener('click', () => { q('#peQ').value = p[0]; ins.forEach((n, i) => { n.value = p[i + 1] || ''; }); check(); });
      q('.pe-pre').appendChild(b);
    });
    m.querySelectorAll('.pe-time button').forEach(b => b.addEventListener('click', () => { secs = Number(b.dataset.v); m.querySelectorAll('.pe-time button').forEach(x => x.classList.toggle('on', x === b)); }));
    form.addEventListener('input', check);
    const close = () => { m.classList.remove('show'); document.removeEventListener('keydown', key); setTimeout(() => m.remove(), 200); };
    const key = e => { if (e.key === 'Escape') close(); };
    document.addEventListener('keydown', key);
    q('[data-x]').addEventListener('click', close);
    m.addEventListener('pointerdown', e => { if (e.target === m) close(); });
    form.addEventListener('submit', e => { e.preventDefault(); if (go.disabled) return; onStart(q('#peQ').value.trim(), answers(), secs); close(); });
    check();
    document.body.appendChild(m);
    Segs(m);
    void m.offsetWidth;
    m.classList.add('show');
    setTimeout(() => q('#peQ').focus(), 120);
  }

  // ------------------------------------------------------------- sliding highlight for .seg
  function Segs(root) {
    root.querySelectorAll('.seg').forEach(seg => {
      if (seg._thumb) return;
      const t = seg._thumb = h('i', 'seg-thumb');
      seg.prepend(t);
      let first = true;
      const move = () => {
        const on = seg.querySelector('button.on');
        if (!on || !on.offsetWidth) { t.style.opacity = 0; first = true; return; }
        if (first) { t.style.transition = 'none'; }
        t.style.opacity = 1;
        t.style.width = on.offsetWidth + 'px';
        t.style.transform = `translateX(${on.offsetLeft}px)`;
        if (first) { void t.offsetWidth; t.style.transition = ''; first = false; }
      };
      new MutationObserver(move).observe(seg, { subtree: true, attributes: true, attributeFilter: ['class'], childList: true });
      if (window.ResizeObserver) new ResizeObserver(() => { first = true; move(); }).observe(seg);
      seg.classList.add('has-thumb');
      move();
    });
  }

  return { Ink, cleanInk, Ambient, reveal, pulse, countdown, Poll, Ready, Cards, Notices, pollEditor, Segs, videoBox, COLORS };
})();
