/* ==========================================================================
   Beam · social layer
   Reactions (animated, silent), custom reactions (emoji / text / picture),
   chat UI, and a chunked JSON "wire" so messages larger than one data-channel
   frame (custom pictures, chat history) still get through.
   ========================================================================== */
'use strict';
window.BeamSocial = (function () {
  // ------------------------------------------------------------- helpers
  const store = {
    get(k, d) { try { const v = localStorage.getItem(k); return v ? JSON.parse(v) : d; } catch (e) { return d; } },
    set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); return true; } catch (e) { return false; } }
  };
  function rid(n = 10) {
    const a = 'abcdefghijkmnopqrstuvwxyz0123456789';
    const b = new Uint8Array(n);
    crypto.getRandomValues(b);
    return Array.from(b, x => a[x % a.length]).join('');
  }
  function hash(str) {
    let x = 0x811c9dc5;
    for (let i = 0; i < str.length; i++) { x ^= str.charCodeAt(i); x = Math.imul(x, 0x01000193); }
    return (x >>> 0).toString(36);
  }
  function h(tag, cls, text) {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  }
  const reduceMotion = () => !!(window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches);
  function haptic(ms = 8) {
    try {
      if (!navigator.vibrate || !matchMedia('(pointer: coarse)').matches) return;
      if (navigator.userActivation && !navigator.userActivation.hasBeenActive) return;
      navigator.vibrate(ms);
    } catch (e) { /* noop */ }
  }
  function graphemes(s) {
    try { if (window.Intl && Intl.Segmenter) return Array.from(new Intl.Segmenter(undefined, { granularity: 'grapheme' }).segment(s), x => x.segment); } catch (e) { /* noop */ }
    return Array.from(s);
  }
  function cleanName(s) { return String(s || '').replace(/[\u0000-\u001f\u007f]/g, '').replace(/\s+/g, ' ').trim().slice(0, 24); }
  function cleanText(s) { return String(s || '').replace(/[\u0000-\u0008\u000b-\u001f\u007f]/g, '').trim().slice(0, 500); }
  function nameColor(name) { const hue = parseInt(hash(String(name || '?')), 36) % 360; return `hsl(${hue}, 55%, 74%)`; }
  const PICTO = (() => { try { return new RegExp('\\p{Extended_Pictographic}', 'u'); } catch (e) { return null; } })();
  const EMOJI_ONLY = (() => { try { return new RegExp('^[\\p{Extended_Pictographic}\\p{Emoji_Component}\\u200d\\ufe0f\\s]+$', 'u'); } catch (e) { return null; } })();
  function isEmojiOnly(t) {
    if (!PICTO || !EMOJI_ONLY || !PICTO.test(t) || !EMOJI_ONLY.test(t)) return false;
    return graphemes(t.replace(/\s/g, '')).length <= 3;
  }
  function svg(path) { return `<svg viewBox="0 0 24 24">${path}</svg>`; }

  // ------------------------------------------------------------- wire
  // PeerJS's JSON channel refuses frames over ~16 KB, so big messages are
  // split into parts and stitched back together on the other side.
  function Wire() {
    const LIMIT = 3000; // chars: ≤ 3 bytes each in UTF-8, well under the frame cap
    const parts = new Map();
    return {
      send(conn, msg) {
        if (!conn || !conn.open) return false;
        try {
          const s = JSON.stringify(msg);
          if (s.length <= LIMIT) { conn.send(msg); return true; }
          const id = rid(8), n = Math.ceil(s.length / LIMIT);
          if (n > 400) return false;
          for (let i = 0; i < n; i++) conn.send({ type: '_p', id, i, n, d: s.slice(i * LIMIT, (i + 1) * LIMIT) });
          return true;
        } catch (e) { console.warn('[beam] send', e); return false; }
      },
      recv(conn, d) {
        if (!d || typeof d !== 'object') return null;
        if (d.type !== '_p') return d;
        const n = d.n | 0, i = d.i | 0;
        if (n < 2 || n > 400 || i < 0 || i >= n || typeof d.d !== 'string' || typeof d.id !== 'string') return null;
        const key = ((conn && conn.peer) || '') + ':' + d.id;
        let p = parts.get(key);
        if (!p) {
          if (parts.size > 24) parts.delete(parts.keys().next().value);
          p = { n, got: 0, a: new Array(n) };
          parts.set(key, p);
        }
        if (p.n !== n || p.a[i] != null) return null;
        p.a[i] = d.d; p.got++;
        if (p.got < n) return null;
        parts.delete(key);
        try { const m = JSON.parse(p.a.join('')); return m && typeof m === 'object' ? m : null; } catch (e) { return null; }
      }
    };
  }

  // ------------------------------------------------------------- reactions
  const BUILTIN = [
    { e: '❤️', fx: 'burst',    c: '#ff4d6d' },
    { e: '😂', fx: 'shake',    c: '#ffc83d' },
    { e: '😮', fx: 'ring',     c: '#ffd166' },
    { e: '😭', fx: 'rain',     c: '#5ab0ff' },
    { e: '👏', fx: 'burst',    c: '#ffcf70' },
    { e: '🔥', fx: 'glow',     c: '#ff7a1a' },
    { e: '🎉', fx: 'confetti', c: '#b06cff' },
    { e: '😍', fx: 'burst',    c: '#ff5fa2' },
    { e: '🤯', fx: 'ring',     c: '#ff8a3d' },
    { e: '👀', fx: '',         c: '#e8ecf5' },
    { e: '💀', fx: 'shake',    c: '#cfd6e6' },
    { e: '🙌', fx: 'confetti', c: '#ffd23f' },
    { e: '🥺', fx: 'burst',    c: '#ffb3c7' },
    { e: '😡', fx: 'glow',     c: '#ff3b3b' },
    { e: '💯', fx: 'ring',     c: '#ff4757' },
    { e: '🍿', fx: 'rain',     c: '#ffe08a' },
    { e: '👍', fx: '',         c: '#7cc4ff' },
    { e: '😴', fx: '',         c: '#9aa6ff' }
  ].map(d => Object.assign({ id: d.e, builtin: true }, d));
  const BMAP = new Map(BUILTIN.map(d => [d.id, d]));
  const IMG_RE = /^data:image\/(png|webp|jpeg|gif);base64,[A-Za-z0-9+/=]+$/;

  function sanitize(d) {
    if (!d || typeof d !== 'object') return null;
    const out = { id: '', e: '', img: '', by: '' };
    if (typeof d.e === 'string') out.e = graphemes(d.e.replace(/[\u0000-\u001f\u007f]/g, '').trim()).slice(0, 6).join('');
    if (typeof d.img === 'string' && d.img.length < 140000 && IMG_RE.test(d.img)) out.img = d.img;
    if (!out.e && !out.img) return null;
    if (typeof d.by === 'string') out.by = cleanName(d.by);
    out.id = 'c' + hash(out.e + '\u0001' + out.img);
    out.c = '#9a8dff';
    out.fx = 'burst';
    return out;
  }

  const Reactions = (function () {
    const room = new Map();
    (store.get('beam.custom', []) || []).map(sanitize).filter(Boolean).forEach(d => { if (!room.has(d.id)) room.set(d.id, d); });
    let own = Array.from(room.values());
    store.set('beam.custom', own); // re-save without any old sound data
    const subs = new Set();
    const emit = () => subs.forEach(f => { try { f(); } catch (e) { console.warn(e); } });
    return {
      builtins: BUILTIN,
      get: id => (typeof id === 'string' ? (BMAP.get(id) || room.get(id) || null) : null),
      customs: () => Array.from(room.values()),
      mine: () => own.slice(),
      isMine: id => own.some(d => d.id === id),
      /** returns { def, isNew } or null */
      add(def, mine) {
        const d = sanitize(def);
        if (!d) return null;
        const isNew = !room.has(d.id);
        if (isNew && room.size >= 60) return null;
        if (isNew) room.set(d.id, d);
        let changed = isNew;
        if (mine && !own.some(x => x.id === d.id)) {
          own.unshift(d);
          own = own.slice(0, 16);
          if (!store.set('beam.custom', own)) { own.shift(); throw new Error('Not enough browser storage. Delete a custom reaction first.'); }
          changed = true;
        }
        if (changed) emit();
        return { def: room.get(d.id), isNew };
      },
      remove(id) {
        own = own.filter(d => d.id !== id);
        store.set('beam.custom', own);
        room.delete(id);
        Recent.drop(id);
        emit();
      },
      on(fn) { subs.add(fn); return () => subs.delete(fn); }
    };
  })();

  const Recent = (function () {
    const DEF = ['❤️', '😂', '😮', '😭', '👏', '🔥', '🎉', '😍'];
    let list = store.get('beam.recent', null);
    if (!Array.isArray(list)) list = DEF.slice();
    const subs = new Set();
    const emit = () => subs.forEach(f => f());
    return {
      list(n) {
        const out = list.filter(id => Reactions.get(id));
        for (const d of BUILTIN) { if (out.length >= n) break; if (!out.includes(d.id)) out.push(d.id); }
        return out.slice(0, n);
      },
      bump(id) { list = [id].concat(list.filter(x => x !== id)).slice(0, 16); store.set('beam.recent', list); emit(); },
      drop(id) { list = list.filter(x => x !== id); store.set('beam.recent', list); emit(); },
      on(fn) { subs.add(fn); return () => subs.delete(fn); }
    };
  })();

  function glyph(def, cls) {
    const g = h('span', 'rx-g' + (cls ? ' ' + cls : ''));
    if (def.img) {
      const i = new Image();
      i.src = def.img; i.alt = def.e || 'reaction'; i.draggable = false; i.decoding = 'async';
      g.appendChild(i);
      g.classList.add('is-img');
    } else {
      g.textContent = def.e;
      if (graphemes(def.e).length > 2 || !PICTO || !PICTO.test(def.e)) g.classList.add('is-text');
    }
    return g;
  }

  // ------------------------------------------------------------- visuals
  const CONFETTI = ['#ff4d6d', '#ffd23f', '#3ddc97', '#5ab0ff', '#b06cff', '#ff8a3d', '#ffffff'];
  function FX(getLayer) {
    let live = 0;
    const combo = new Map();
    const lastFx = new Map();
    let badge = null, badgeTimer = null;

    function anim(node, kf, opt, cleanup) {
      let a = null;
      try { a = node.animate(kf, opt); } catch (e) { /* noop */ }
      const done = () => { if (node.parentNode) node.remove(); if (cleanup) { cleanup(); cleanup = null; } };
      if (a) a.onfinish = done;
      setTimeout(done, (opt.duration || 1000) + (opt.delay || 0) + 400);
    }

    function sparks(layer, x, y, color, n) {
      for (let i = 0; i < n; i++) {
        const s = h('i', 'rx-spark');
        s.style.left = x + 'px'; s.style.top = y + 'px'; s.style.background = color;
        const ang = (i / n) * Math.PI * 2 + Math.random() * 0.5, r = 34 + Math.random() * 34;
        layer.appendChild(s);
        anim(s, [
          { transform: 'translate(-50%,-50%) scale(1)', opacity: 1 },
          { transform: `translate(calc(-50% + ${Math.cos(ang) * r}px), calc(-50% + ${Math.sin(ang) * r}px)) scale(0)`, opacity: 0 }
        ], { duration: 520 + Math.random() * 200, easing: 'cubic-bezier(.15,.7,.3,1)' });
      }
    }

    function mini(layer, def, x, y, n) {
      for (let i = 0; i < n; i++) {
        const m = h('div', 'rx rx-mini');
        m.style.left = x + 'px'; m.style.top = y + 'px';
        m.appendChild(glyph(def));
        layer.appendChild(m);
        const ang = -Math.PI / 2 + (Math.random() - 0.5) * 2.2, r = 60 + Math.random() * 80;
        anim(m, [
          { transform: 'translate(-50%,-50%) scale(.2)', opacity: 0 },
          { transform: `translate(calc(-50% + ${Math.cos(ang) * r * 0.5}px), calc(-50% + ${Math.sin(ang) * r * 0.5}px)) scale(.9)`, opacity: 1, offset: 0.3 },
          { transform: `translate(calc(-50% + ${Math.cos(ang) * r}px), calc(-50% + ${Math.sin(ang) * r - 40}px)) scale(.5)`, opacity: 0 }
        ], { duration: 900 + Math.random() * 300, easing: 'cubic-bezier(.2,.7,.3,1)', delay: i * 40 });
      }
    }

    function confetti(layer, W, H) {
      const n = reduceMotion() ? 0 : 42;
      for (let i = 0; i < n; i++) {
        const c = h('i', 'rx-confetti');
        c.style.background = CONFETTI[i % CONFETTI.length];
        c.style.left = (W * (0.2 + Math.random() * 0.6)) + 'px';
        c.style.top = (H + 10) + 'px';
        if (i % 3 === 0) c.style.borderRadius = '50%';
        layer.appendChild(c);
        const vx = (Math.random() - 0.5) * W * 0.9, vy = -(H * (0.7 + Math.random() * 0.5)), g = H * 1.3;
        const kf = [];
        for (let s = 0; s <= 10; s++) {
          const t = s / 10;
          kf.push({ transform: `translate(${(vx * t).toFixed(1)}px, ${(vy * t + g * t * t).toFixed(1)}px) rotate(${(t * 720 * (i % 2 ? 1 : -1)).toFixed(0)}deg) rotateX(${(t * 540).toFixed(0)}deg)`, opacity: t > 0.85 ? (1 - t) / 0.15 : 1 });
        }
        anim(c, kf, { duration: 1700 + Math.random() * 700, easing: 'cubic-bezier(.25,.5,.5,1)' });
      }
    }

    function ring(layer, x, y, color) {
      const r = h('i', 'rx-ring');
      r.style.left = x + 'px'; r.style.top = y + 'px'; r.style.borderColor = color;
      layer.appendChild(r);
      anim(r, [
        { transform: 'translate(-50%,-50%) scale(.2)', opacity: 0.9 },
        { transform: 'translate(-50%,-50%) scale(5)', opacity: 0 }
      ], { duration: 800, easing: 'cubic-bezier(.1,.6,.3,1)' });
    }

    function glow(layer, color) {
      const g = h('i', 'rx-glow');
      g.style.boxShadow = `inset 0 0 120px 10px ${color}`;
      layer.appendChild(g);
      anim(g, [{ opacity: 0 }, { opacity: 0.75, offset: 0.25 }, { opacity: 0 }], { duration: 1100, easing: 'ease-out' });
    }

    function rain(layer, def, W) {
      const n = reduceMotion() ? 0 : 10;
      for (let i = 0; i < n; i++) {
        const m = h('div', 'rx rx-mini');
        m.style.left = (W * (0.05 + Math.random() * 0.9)) + 'px';
        m.style.top = '-30px';
        m.appendChild(glyph(def));
        layer.appendChild(m);
        const fall = layer.clientHeight + 60;
        anim(m, [
          { transform: 'translate(-50%,0) rotate(-10deg)', opacity: 0 },
          { opacity: 1, offset: 0.1 },
          { transform: `translate(-50%, ${fall}px) rotate(${(Math.random() - 0.5) * 60}deg)`, opacity: 0.9 }
        ], { duration: 1500 + Math.random() * 900, delay: Math.random() * 500, easing: 'cubic-bezier(.4,0,.8,.6)' });
      }
    }

    function shake(node) {
      try {
        node.animate([
          { transform: 'translate(0,0)' }, { transform: 'translate(-3px,1px)' }, { transform: 'translate(3px,-1px)' },
          { transform: 'translate(-2px,0)' }, { transform: 'translate(0,0)' }
        ], { duration: 260, composite: 'add' });
      } catch (e) { /* noop */ }
    }

    function showCombo(layer, def, n) {
      if (!badge || badge.parentNode !== layer) {
        if (badge) badge.remove();
        badge = h('div', 'rx-combo');
        layer.appendChild(badge);
      }
      badge.textContent = '';
      badge.appendChild(glyph(def));
      badge.appendChild(h('b', null, '×' + n));
      badge.classList.add('on');
      try { badge.animate([{ transform: 'translate(-50%,0) scale(1.3)' }, { transform: 'translate(-50%,0) scale(1)' }], { duration: 300, easing: 'cubic-bezier(.3,1.6,.5,1)' }); } catch (e) { /* noop */ }
      clearTimeout(badgeTimer);
      badgeTimer = setTimeout(() => badge && badge.classList.remove('on'), 1500);
    }

    function play(def, opt) {
      opt = opt || {};
      const layer = getLayer();
      if (!layer || !layer.isConnected || !def) return;
      const doc = layer.ownerDocument;
      if (doc.visibilityState === 'hidden') return;
      const W = layer.clientWidth, H = layer.clientHeight;
      if (!W || !H || live > 40) return;
      const lr = layer.getBoundingClientRect();
      let x = null, y = null;
      if (opt.from && opt.from.isConnected && opt.from.ownerDocument === doc) {
        const r = opt.from.getBoundingClientRect();
        x = r.left + r.width / 2 - lr.left; y = r.top + r.height / 2 - lr.top;
        if (x < 0 || x > W || y < 0 || y > H) x = null;
      }
      if (x == null) { x = W * (opt.self ? 0.5 : 0.62) + (Math.random() - 0.3) * W * 0.32; y = H * 0.86; }
      const size = Math.round(Math.max(36, Math.min(60, Math.min(W, H) * 0.1)) * (opt.self ? 1.1 : 1));
      const n = h('div', 'rx');
      n.style.left = x + 'px'; n.style.top = y + 'px';
      n.style.setProperty('--s', size + 'px');
      n.appendChild(glyph(def));
      if (opt.name) n.appendChild(h('span', 'rx-name', opt.name));
      layer.appendChild(n);
      live++;

      const rm = reduceMotion();
      let rise = H * (0.48 + Math.random() * 0.3);
      const amp = rm ? 0 : 12 + Math.random() * 24, ph = Math.random() * 6.28, fr = 1 + Math.random() * 0.9;
      let drift = (Math.random() - 0.5) * 70;
      const rot = rm ? 0 : 10 + Math.random() * 14;
      // Launched from the side rail (phone held sideways): there's little room
      // above, so float out towards the picture instead of straight up.
      if (y < H * 0.62) {
        rise = Math.max(70, y * (0.6 + Math.random() * 0.3));
        const dir = x > W / 2 ? -1 : 1;
        drift = dir * (W * 0.14 + Math.random() * W * 0.16);
      }
      const kf = [];
      const steps = 16;
      for (let i = 0; i <= steps; i++) {
        const p = i / steps;
        const ey = 1 - Math.pow(1 - p, 1.7);
        const sw = Math.sin(p * fr * 6.283 + ph);
        const dx = sw * amp * Math.min(1, p * 3) + drift * p;
        const sc = p < 0.08 ? 0.25 + (p / 0.08) * 1.1 : (p < 0.18 ? 1.35 - ((p - 0.08) / 0.1) * 0.35 : 1 - (p - 0.18) * 0.3);
        const op = p < 0.05 ? p / 0.05 : (p > 0.7 ? Math.max(0, 1 - (p - 0.7) / 0.3) : 1);
        kf.push({ transform: `translate(-50%,-50%) translate(${dx.toFixed(1)}px,${(-ey * rise).toFixed(1)}px) rotate(${(sw * rot * 0.5).toFixed(1)}deg) scale(${sc.toFixed(3)})`, opacity: +op.toFixed(3) });
      }
      anim(n, kf, { duration: 2500 + Math.random() * 900, easing: 'linear', fill: 'forwards' }, () => { live--; });

      const color = def.c || '#9a8dff';
      if (!rm) sparks(layer, x, y, color, opt.self ? 10 : 7);

      const now = Date.now();
      const cb = combo.get(def.id);
      const count = cb && now - cb.t < 1400 ? cb.n + 1 : 1;
      combo.set(def.id, { n: count, t: now });
      if (combo.size > 50) combo.delete(combo.keys().next().value);
      if (count >= 3) showCombo(layer, def, count);

      const lf = lastFx.get(def.id) || 0;
      if (def.fx && now - lf > 900) {
        lastFx.set(def.id, now);
        switch (def.fx) {
          case 'burst': if (!rm) mini(layer, def, x, y, count >= 5 ? 6 : 3); break;
          case 'confetti': confetti(layer, W, H); break;
          case 'ring': ring(layer, x, y, color); break;
          case 'glow': glow(layer, color); break;
          case 'rain': rain(layer, def, W); break;
          case 'shake': if (!rm) shake(n); break;
        }
      }
    }
    return { play };
  }

  // ------------------------------------------------------------- strip
  function Strip(container, opts) {
    container.classList.add('rx-strip');
    function render() {
      container.textContent = '';
      Recent.list(opts.count || 6).forEach(id => {
        const def = Reactions.get(id);
        if (!def) return;
        const b = h('button', 'react-btn');
        b.type = 'button';
        b.setAttribute('aria-label', 'React ' + (def.e || 'custom'));
        b.appendChild(glyph(def));
        let last = 0;
        b.addEventListener('click', ev => {
          ev.stopPropagation();
          const now = Date.now();
          if (now - last < 120) return;
          last = now;
          haptic();
          press(b);
          opts.onPick(def, b);
        });
        container.appendChild(b);
      });
      if (opts.onMore) {
        const m = h('button', 'react-btn react-more');
        m.type = 'button';
        m.setAttribute('aria-label', 'More reactions');
        m.title = 'More reactions';
        m.innerHTML = svg('<circle cx="12" cy="12" r="9"/><path d="M8.5 14.5s1.3 1.8 3.5 1.8 3.5-1.8 3.5-1.8M9 9.5h.01M15 9.5h.01"/><path d="M19 2v4M17 4h4" />');
        m.addEventListener('click', ev => { ev.stopPropagation(); opts.onMore(m); });
        container.appendChild(m);
      }
    }
    render();
    Recent.on(render);
    Reactions.on(render);
    return { render };
  }
  function press(b) {
    try { b.animate([{ transform: 'scale(.78)' }, { transform: 'scale(1.18)' }, { transform: 'scale(1)' }], { duration: 300, easing: 'cubic-bezier(.3,1.6,.5,1)' }); } catch (e) { /* noop */ }
  }

  // ------------------------------------------------------------- picker
  function Picker(opts) {
    const p = h('div', 'rx-picker');
    p.hidden = true;
    p.setAttribute('role', 'dialog');
    p.setAttribute('aria-label', 'Reactions');
    let anchor = null, editing = false, hideTimer = null, unbind = null;

    function tile(def, own) {
      const b = h('button', 'rx-tile');
      b.type = 'button';
      b.title = def.by ? `${def.e || 'Custom'} · by ${def.by}` : (def.e || 'Custom');
      b.appendChild(glyph(def));
      if (editing && own) { b.classList.add('del'); b.appendChild(h('i', 'rx-x', '×')); }
      b.addEventListener('click', e => {
        e.stopPropagation();
        if (editing && own) { Reactions.remove(def.id); return; }
        haptic(); press(b);
        Recent.bump(def.id);
        opts.onPick(def, b);
      });
      return b;
    }
    function render() {
      p.textContent = '';
      const top = h('div', 'rx-ph');
      top.appendChild(h('span', 'rx-pt', 'Reactions'));
      const grid = h('div', 'rx-grid');
      BUILTIN.forEach(d => grid.appendChild(tile(d, false)));
      const ch = h('div', 'rx-ph');
      ch.appendChild(h('span', 'rx-pt', 'Custom'));
      if (Reactions.mine().length) {
        const eb = h('button', 'link-btn', editing ? 'Done' : 'Edit');
        eb.type = 'button';
        eb.addEventListener('click', e => { e.stopPropagation(); editing = !editing; render(); });
        ch.appendChild(eb);
      }
      const cg = h('div', 'rx-grid');
      Reactions.customs().forEach(d => cg.appendChild(tile(d, Reactions.isMine(d.id))));
      const add = h('button', 'rx-tile rx-add');
      add.type = 'button';
      add.title = 'Create your own reaction';
      add.innerHTML = svg('<path d="M12 5v14M5 12h14"/>');
      add.addEventListener('click', e => { e.stopPropagation(); const a = anchor; close(); opts.onCreate(a); });
      cg.appendChild(add);
      p.append(top, grid, ch, cg);
      if (!Reactions.customs().length) p.appendChild(h('div', 'rx-hint', 'Make your own with any emoji, short text or picture.'));
    }
    function place() {
      if (!anchor) return;
      const win = anchor.ownerDocument.defaultView;
      const W = win.innerWidth, H = win.innerHeight;
      const ar = anchor.getBoundingClientRect();
      const sheet = W < 560;
      // Phone held sideways: not much height, so open beside the button instead
      const side = !sheet && H < 520;
      p.classList.toggle('as-sheet', sheet);
      p.classList.toggle('as-side', side);
      p.style.left = p.style.top = p.style.bottom = '';
      if (sheet) return;
      const w = p.offsetWidth || 340, ph = p.offsetHeight || 300;
      if (side) {
        const toLeft = ar.left + ar.width / 2 > W / 2;
        const left = toLeft ? ar.left - w - 10 : ar.right + 10;
        p.style.left = Math.max(8, Math.min(W - w - 8, left)) + 'px';
        p.style.top = Math.max(8, Math.min(H - ph - 8, ar.top + ar.height / 2 - ph / 2)) + 'px';
        p.style.transformOrigin = toLeft ? 'right center' : 'left center';
        return;
      }
      p.style.transformOrigin = '';
      const left = Math.max(8, Math.min(W - w - 8, ar.left + ar.width / 2 - w / 2));
      p.style.left = left + 'px';
      if (ar.top > H * 0.45) p.style.bottom = (H - ar.top + 10) + 'px';
      else p.style.top = (ar.bottom + 10) + 'px';
    }
    function open(a) {
      anchor = a;
      const root = a.closest('[data-rx-root]') || a.ownerDocument.body;
      if (p.parentNode !== root) root.appendChild(p);
      editing = false;
      render();
      clearTimeout(hideTimer);
      p.hidden = false;
      place();
      void p.offsetWidth;
      p.classList.add('show');
      a.classList.add('active');
      const doc = a.ownerDocument;
      const outside = e => { if (!p.contains(e.target) && !a.contains(e.target)) close(); };
      const key = e => { if (e.key === 'Escape') close(); };
      const win = doc.defaultView;
      doc.addEventListener('pointerdown', outside, true);
      doc.addEventListener('keydown', key);
      win.addEventListener('resize', place);
      if (unbind) unbind();
      unbind = () => { doc.removeEventListener('pointerdown', outside, true); doc.removeEventListener('keydown', key); win.removeEventListener('resize', place); };
    }
    function close() {
      if (unbind) { unbind(); unbind = null; }
      if (anchor) anchor.classList.remove('active');
      p.classList.remove('show');
      clearTimeout(hideTimer);
      hideTimer = setTimeout(() => { p.hidden = true; }, 180);
      anchor = null;
    }
    Reactions.on(() => { if (!p.hidden && anchor) render(); });
    return { open, close, toggle(a) { if (!p.hidden && anchor === a) close(); else open(a); }, get isOpen() { return !p.hidden && !!anchor; } };
  }

  // ------------------------------------------------------------- creator
  const SUGGEST = ['🦄', '🥳', '🫠', '🤌', '🙈', '✨', '🐐', '🫶', '🍕', '🤡', '😤', '🌚'];
  function Creator(opts) {
    // opts: onSave(def) → may throw; getName() → string
    function open(anchorOrRoot) {
      const root = (anchorOrRoot && anchorOrRoot.closest && anchorOrRoot.closest('[data-rx-root]')) ||
        (anchorOrRoot && anchorOrRoot.ownerDocument ? anchorOrRoot.ownerDocument.body : document.body);
      const doc = root.ownerDocument;
      const st = { e: '', img: '' };
      const m = h('div', 'modal');
      m.innerHTML = `
        <div class="modal-card cr-card" role="dialog" aria-label="Create a reaction">
          <div class="modal-head"><h3>New reaction</h3><button type="button" class="icon-btn" data-x aria-label="Close">${svg('<path d="M6 6l12 12M18 6L6 18"/>')}</button></div>
          <div class="cr-body">
            <button type="button" class="cr-preview" data-test title="Preview"><span class="cr-glyph"></span><span class="cr-cap">Preview</span></button>
            <div class="cr-fields">
              <label class="cr-lbl" for="crE">Emoji or short text</label>
              <input id="crE" class="cr-input" maxlength="16" placeholder="🦄  or  LOL" autocomplete="off" spellcheck="false">
              <div class="cr-quick"></div>
              <div class="cr-or"><span>or</span></div>
              <button type="button" class="btn btn-ghost btn-sm" data-img>${svg('<rect x="3" y="4" width="18" height="16" rx="2"/><circle cx="9" cy="10" r="2"/><path d="M21 16l-5-5-9 9"/>')}<span>Use a picture</span></button>
              <input type="file" accept="image/*" hidden data-imgf>
            </div>
          </div>
          <div class="cr-note" data-note hidden></div>
          <button type="button" class="btn btn-primary btn-block btn-lg" data-save>Add reaction</button>
        </div>`;
      const q = s => m.querySelector(s);
      const card = q('.modal-card'), glyphBox = q('.cr-glyph'), input = q('#crE'), note = q('[data-note]'), save = q('[data-save]');
      const quick = q('.cr-quick');

      function preview() {
        glyphBox.textContent = '';
        if (st.e || st.img) glyphBox.appendChild(glyph({ e: st.e, img: st.img }));
        else glyphBox.appendChild(h('span', 'cr-ph', '?'));
        save.disabled = !(st.e || st.img);
        quick.querySelectorAll('button').forEach(b => b.classList.toggle('on', b.textContent === st.e));
        const g = glyphBox.firstChild;
        if (g && (st.e || st.img)) press(g);
      }
      function setNote(t, kind) { note.hidden = !t; note.textContent = t || ''; note.className = 'cr-note' + (kind ? ' ' + kind : ''); }

      SUGGEST.forEach(e => {
        const b = h('button', 'cr-sug', e);
        b.type = 'button';
        b.addEventListener('click', () => { st.e = e; st.img = ''; input.value = e; preview(); });
        quick.appendChild(b);
      });
      input.addEventListener('input', () => { st.e = input.value.trim(); if (st.e) st.img = ''; preview(); });
      input.addEventListener('keydown', e => { if (e.key === 'Enter' && !save.disabled) { e.preventDefault(); save.click(); } });
      q('[data-img]').addEventListener('click', () => q('[data-imgf]').click());
      q('[data-imgf]').addEventListener('change', async ev => {
        const f = ev.target.files && ev.target.files[0];
        ev.target.value = '';
        if (!f) return;
        try {
          st.img = await shrinkImage(f, doc);
          st.e = ''; input.value = '';
          preview(); setNote('');
        } catch (e) { setNote(e.message || 'Could not use that picture', 'bad'); }
      });
      q('[data-test]').addEventListener('click', () => { const g = glyphBox.firstChild; if (g) press(g); });

      function close() {
        m.classList.remove('show');
        setTimeout(() => m.remove(), 200);
        doc.removeEventListener('keydown', onKey);
      }
      const onKey = e => { if (e.key === 'Escape') close(); };
      doc.addEventListener('keydown', onKey);
      q('[data-x]').addEventListener('click', close);
      m.addEventListener('pointerdown', e => { if (e.target === m) close(); });
      card.addEventListener('click', e => e.stopPropagation());
      save.addEventListener('click', () => {
        try {
          const ok = opts.onSave({ e: st.e, img: st.img, by: opts.getName ? opts.getName() : '' });
          if (ok !== false) close();
        } catch (e) { setNote(e.message || 'Could not save', 'bad'); }
      });

      preview();
      root.appendChild(m);
      void m.offsetWidth;
      m.classList.add('show');
      if (!('ontouchstart' in window)) setTimeout(() => input.focus(), 120);
    }
    return { open };
  }

  function shrinkImage(file, doc) {
    return new Promise((res, rej) => {
      if (!/^image\//.test(file.type)) { rej(new Error('That is not a picture')); return; }
      const url = URL.createObjectURL(file);
      const img = new Image();
      img.onload = () => {
        URL.revokeObjectURL(url);
        const S = 128;
        const c = (doc || document).createElement('canvas');
        c.width = c.height = S;
        const g = c.getContext('2d');
        const k = Math.min(S / img.naturalWidth, S / img.naturalHeight);
        const w = img.naturalWidth * k, hh = img.naturalHeight * k;
        g.drawImage(img, (S - w) / 2, (S - hh) / 2, w, hh);
        let out = c.toDataURL('image/webp', 0.85);
        if (!out.startsWith('data:image/webp')) out = c.toDataURL('image/png');
        if (out.length > 140000) out = c.toDataURL('image/jpeg', 0.8);
        if (out.length > 140000) { rej(new Error('That picture is too detailed')); return; }
        res(out);
      };
      img.onerror = () => { URL.revokeObjectURL(url); rej(new Error('Could not open that picture')); };
      img.src = url;
    });
  }

  // ------------------------------------------------------------- chat
  function ChatView(root, opts) {
    root.classList.add('chat');
    const list = h('div', 'chat-list');
    list.setAttribute('role', 'log');
    list.setAttribute('aria-live', 'polite');
    const empty = h('div', 'chat-empty');
    empty.innerHTML = '<span class="chat-empty-i">💬</span>';
    empty.appendChild(h('span', null, opts.empty || 'No messages yet. Say hi 👋'));
    list.appendChild(empty);
    const jump = h('button', 'chat-jump', 'New messages ↓');
    jump.type = 'button';
    jump.hidden = true;
    const typing = h('div', 'chat-typing');
    const form = h('form', 'chat-form');
    const slot = h('div', 'chat-slot');
    const input = h('input', 'chat-input');
    input.type = 'text'; input.maxLength = 500; input.placeholder = opts.placeholder || 'Message…';
    input.setAttribute('enterkeyhint', 'send'); input.autocomplete = 'off'; input.setAttribute('aria-label', 'Message');
    const send = h('button', 'chat-send');
    send.type = 'submit';
    send.setAttribute('aria-label', 'Send');
    send.innerHTML = svg('<path d="M4.5 12.5L20 4l-5.5 16-3-6.5z"/><path d="M11.5 13.5L20 4"/>');
    form.append(slot, input, send);
    root.append(list, jump, typing, form);

    let last = null, typingTimer = null, lastTyping = 0;
    const seen = new Set();
    const nearBottom = () => list.scrollHeight - list.scrollTop - list.clientHeight < 80;
    const toEnd = smooth => list.scrollTo({ top: list.scrollHeight, behavior: smooth ? 'smooth' : 'auto' });
    list.addEventListener('scroll', () => { if (nearBottom()) jump.hidden = true; }, { passive: true });
    jump.addEventListener('click', () => { toEnd(true); jump.hidden = true; });
    form.addEventListener('submit', e => {
      e.preventDefault();
      const t = cleanText(input.value);
      if (!t) return;
      if (opts.onSend(t) !== false) { input.value = ''; upd(); }
      input.focus();
    });
    const upd = () => send.classList.toggle('ready', !!input.value.trim());
    input.addEventListener('input', () => {
      upd();
      const now = Date.now();
      if (input.value && now - lastTyping > 2500 && opts.onTyping) { lastTyping = now; opts.onTyping(); }
    });

    function add(m, mine) {
      if (!m || typeof m.text !== 'string') return false;
      if (m.id) { if (seen.has(m.id)) return false; seen.add(m.id); if (seen.size > 600) seen.delete(seen.values().next().value); }
      if (empty.parentNode) empty.remove();
      const stick = nearBottom() || mine;
      if (m.sys) {
        list.appendChild(h('div', 'chat-sys', m.text));
        last = null;
      } else {
        const key = mine ? '@me' : (m.from || m.name);
        const ts = Number(m.ts) || Date.now();
        const grouped = !!(last && last.key === key && ts - last.ts < 120000);
        const row = h('div', 'msg' + (mine ? ' mine' : '') + (grouped ? ' grouped' : ''));
        if (!mine && !grouped) {
          const nm = h('div', 'msg-name', m.name || 'Guest');
          nm.style.color = nameColor(m.name);
          if (m.host) nm.appendChild(h('span', 'msg-host', 'HOST'));
          row.appendChild(nm);
        }
        const b = h('div', 'msg-b', m.text);
        if (isEmojiOnly(m.text)) b.classList.add('big');
        b.title = new Date(ts).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
        row.appendChild(b);
        list.appendChild(row);
        last = { key, ts };
        if (typing.dataset.who === (m.name || '')) typing.classList.remove('on');
      }
      while (list.children.length > 250) list.firstChild.remove();
      if (stick) requestAnimationFrame(() => toEnd(true));
      else jump.hidden = false;
      return true;
    }
    function setTyping(name) {
      typing.dataset.who = name;
      typing.textContent = '';
      typing.append(h('span', 'dots', ''), document.createTextNode(`${name} is typing…`));
      typing.classList.add('on');
      clearTimeout(typingTimer);
      typingTimer = setTimeout(() => typing.classList.remove('on'), 3500);
    }
    return { add, setTyping, input, slot, form, list, toEnd: () => toEnd(false) };
  }

  function Floats(container, onOpen) {
    return {
      push(m) {
        if (!m || m.sys) return;
        const b = h('button', 'cf');
        b.type = 'button';
        const n = h('b', null, m.name || 'Guest');
        n.style.color = nameColor(m.name);
        b.append(n, h('span', null, m.text));
        b.addEventListener('click', e => { e.stopPropagation(); onOpen(); });
        container.appendChild(b);
        while (container.children.length > 3) container.firstChild.remove();
        setTimeout(() => { b.classList.add('out'); setTimeout(() => b.remove(), 400); }, 6500);
      },
      clear() { container.textContent = ''; }
    };
  }

  return {
    store, rid, cleanName, cleanText, nameColor, haptic, svg,
    Wire, Reactions, Recent, FX, Strip, Picker, Creator, ChatView, Floats, glyph
  };
})();
