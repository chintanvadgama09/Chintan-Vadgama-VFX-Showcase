/* ==========================================================================
   Beam · messages
   The chat: ticks (grey: sent, green: seen), reactions on a message, replies.

   Log   what was said, who reacted and who has seen it. The host's copy counts:
         everyone sends their wishes there, and it tells the others.
   View  the chat on screen. Hold a message (or right-click it, or use the two
         small buttons next to it), swipe it to reply, double-tap it for a heart.
   ========================================================================== */
'use strict';
window.BeamMsgs = (function () {
  const SOC = window.BeamSocial, { svg, haptic, cleanName, cleanText, nameColor, glyph, isEmojiOnly, Reactions } = SOC;
  const h = (tag, cls, text) => {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  };
  const btn = (cls, label, html) => { const b = h('button', cls); b.type = 'button'; b.setAttribute('aria-label', label); b.title = label; b.innerHTML = html; return b; };
  const ROW = ['❤️', '😂', '😮', '😭', '👍', '🔥'];
  const REPLY = '<path d="M9 14L4 9l5-5"/><path d="M4 9h10a6 6 0 0 1 6 6v4"/>', SMILE = '<circle cx="12" cy="12" r="9"/><path d="M8.5 14.5s1.3 1.8 3.5 1.8 3.5-1.8 3.5-1.8M9 9.5h.01M15 9.5h.01"/>';
  const COPY = '<rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15H4V4h11v1"/>', X = '<path d="M6 6l12 12M18 6L6 18"/>';
  const calm = () => !!(window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches);
  const str = (v, n) => String(v == null ? '' : v).slice(0, n);

  // ---------- what came over the network, made safe
  const cleanRe = r => (r && typeof r === 'object' && r.id ? { id: str(r.id, 16), n: cleanName(r.n) || 'Guest', t: cleanText(r.t).slice(0, 120), f: str(r.f, 40) } : null);
  const cleanRx = l => (Array.isArray(l) ? l.slice(0, 60).filter(x => x && x.e && x.f).map(x => ({ f: str(x.f, 40), n: cleanName(x.n) || 'Guest', e: str(x.e, 40) })) : []);
  const cleanSeen = l => (Array.isArray(l) ? l.slice(0, 40).filter(Array.isArray).map(x => [str(x[0], 40), cleanName(x[1]) || 'Guest']) : []);
  const cleanIds = l => (Array.isArray(l) ? l.slice(0, 80).map(x => str(x, 16)).filter(Boolean) : []);

  // ---------------------------------------------------------------- what was said
  function Log(max) {
    const list = [];
    const get = id => { for (let i = list.length - 1; i >= 0; i--) if (list[i].id === id) return list[i]; return null; };
    return {
      list, get,
      push(m) { list.push(m); if (list.length > max) list.splice(0, list.length - max); return m; },
      /** The few words above a reply */
      quote(id) { const m = id && get(str(id, 16)); return m && !m.sys ? { id: m.id, n: m.name || 'Guest', t: m.text.replace(/\s+/g, ' ').slice(0, 120), f: m.from || '' } : null; },
      /** One reaction each. The same one again takes it back. Returns the message, and whether it's there now */
      react(f, n, id, e) {
        const m = get(str(id, 16)), def = Reactions.get(e);
        if (!m || m.sys || !def) return null;
        const rx = m.rx || [], i = rx.findIndex(x => x.f === f), on = !(i >= 0 && rx[i].e === def.id);
        if (on && i < 0 && rx.length >= 60) return null;
        if (i >= 0) rx.splice(i, 1);
        if (on) rx.push({ f, n, e: def.id });
        m.rx = rx;
        return { m, on, def };
      },
      /** Someone has seen these. Returns, for each author, which of theirs are new */
      see(f, n, ids) {
        const by = new Map();
        cleanIds(ids).forEach(id => {
          const m = get(id);
          if (!m || m.sys || !m.from || m.from === f) return;
          const s = m.seen || (m.seen = []);
          if (s.length >= 40 || s.some(x => x[0] === f)) return;
          s.push([f, n]);
          if (!by.has(m.from)) by.set(m.from, []);
          by.get(m.from).push(id);
        });
        return by;
      },
      /** For someone who comes in. Who has seen a message is only for the one who wrote it */
      since(n, cid) { return list.slice(-n).map(m => (m.seen && m.from !== cid ? Object.assign({}, m, { seen: undefined }) : m)); }
    };
  }

  // ---------------------------------------------------------------- the chat on screen
  /* o: placeholder, empty, onSend(text, re) → false: not sent, onTyping()
        me(): your id in m.from, react(id, e), seen(ids) → false: not sent, looking(): is someone looking at this chat, can(): the other side knows all this */
  function View(root, o) {
    root.classList.add('chat');
    const list = h('div', 'chat-list');
    list.setAttribute('role', 'log'); list.setAttribute('aria-live', 'polite');
    const empty = h('div', 'chat-empty');
    empty.innerHTML = '<span class="chat-empty-i">💬</span>';
    empty.appendChild(h('span', null, o.empty || 'No messages yet. Say hi 👋'));
    list.appendChild(empty);
    const jump = h('button', 'chat-jump', 'New messages ↓');
    jump.type = 'button'; jump.hidden = true;
    const typing = h('div', 'chat-typing');
    const re = h('div', 'chat-re');
    re.hidden = true;
    const form = h('form', 'chat-form'), slot = h('div', 'chat-slot'), input = h('input', 'chat-input');
    input.type = 'text'; input.maxLength = 500; input.placeholder = o.placeholder || 'Message…';
    input.setAttribute('enterkeyhint', 'send'); input.autocomplete = 'off'; input.setAttribute('aria-label', 'Message');
    const send = btn('chat-send', 'Send', svg('<path d="M4.5 12.5L20 4l-5.5 16-3-6.5z"/><path d="M11.5 13.5L20 4"/>'));
    send.type = 'submit';
    form.append(slot, input, send);
    root.append(list, jump, typing, re, form);

    const me = () => (o.me ? o.me() : ''), can = () => !!o.react && (!o.can || o.can());
    let last = null, typingTimer = null, lastTyping = 0, reply = null;
    const all = new Map(); // id → { m, mine, row, b, chips, tick }
    const nearBottom = () => list.scrollHeight - list.scrollTop - list.clientHeight < 80;
    const toEnd = smooth => list.scrollTo({ top: list.scrollHeight, behavior: smooth && !calm() ? 'smooth' : 'auto' });
    jump.addEventListener('click', () => { toEnd(true); jump.hidden = true; });
    form.addEventListener('submit', e => {
      e.preventDefault();
      const t = cleanText(input.value);
      if (!t) return;
      if (o.onSend(t, reply) !== false) { input.value = ''; setReply(null); upd(); }
      input.focus();
    });
    const upd = () => send.classList.toggle('ready', !!input.value.trim());
    input.addEventListener('input', () => {
      upd();
      const now = Date.now();
      if (input.value && now - lastTyping > 2500 && o.onTyping) { lastTyping = now; o.onTyping(); }
    });

    // ---------- replying
    const who = (id, n) => (id && id === me() ? 'You' : n);
    function setReply(m) {
      reply = m ? { id: m.id, n: m.name || 'Guest', t: m.text.replace(/\s+/g, ' ').slice(0, 120), f: m.from || (all.get(m.id) && all.get(m.id).mine ? me() : '') } : null;
      re.hidden = !reply;
      re.textContent = '';
      if (!reply) return;
      const t = h('div', 'chat-re-t'), b = h('b', null, reply.f && reply.f === me() ? 'Replying to yourself' : 'Replying to ' + reply.n);
      b.style.color = nameColor(reply.n);
      t.append(b, h('span', null, reply.t));
      const x = btn('chat-re-x', "Don't reply", svg(X));
      x.addEventListener('click', () => { setReply(null); input.focus(); });
      re.append(t, x);
      re.style.setProperty('--c', nameColor(reply.n));
      if (!calm()) re.animate([{ opacity: 0, transform: 'translateY(10px)' }, { opacity: 1, transform: 'none' }], { duration: 180, easing: 'cubic-bezier(.2,.9,.3,1)' });
      input.focus();
    }
    input.addEventListener('keydown', e => { if (e.key === 'Escape' && reply) { e.preventDefault(); e.stopPropagation(); setReply(null); } });
    function find(id) {
      const x = all.get(id);
      if (!x || !x.row.isConnected) return;
      x.row.scrollIntoView({ block: 'center', behavior: calm() ? 'auto' : 'smooth' });
      x.row.classList.remove('flash'); void x.row.offsetWidth; x.row.classList.add('flash');
      setTimeout(() => x.row.classList.remove('flash'), 1500);
    }

    // ---------- one message
    function add(m, mine) {
      if (!m || typeof m.text !== 'string') return false;
      const known = m.id && all.get(m.id);
      if (known) { // the same one again, after a dropped connection: maybe with news
        if (m.rx) setRx(m.id, m.rx);
        if (m.seen && m.seen.length) m.seen.forEach(s => seen([m.id], s[1], s[0]));
        return false;
      }
      if (empty.parentNode) empty.remove();
      const stick = nearBottom() || mine;
      if (m.sys) {
        const row = h('div', 'chat-sys', m.text);
        list.appendChild(row);
        if (m.id) all.set(m.id, { m, row });
        last = null;
      } else {
        const key = mine ? '@me' : (m.from || m.name), ts = Number(m.ts) || Date.now();
        const grouped = !!(last && last.key === key && ts - last.ts < 120000 && !m.re);
        const row = h('div', 'msg' + (mine ? ' mine' : '') + (grouped ? ' grouped' : ''));
        if (!mine && !grouped) {
          const nm = h('div', 'msg-name', m.name || 'Guest');
          nm.style.color = nameColor(m.name);
          if (m.host) nm.appendChild(h('span', 'msg-host', 'HOST'));
          row.appendChild(nm);
        }
        const w = h('div', 'msg-w'), b = h('div', 'msg-b'), chips = h('div', 'msg-rx');
        if (m.re) {
          const q = h('button', 'msg-q'), n = h('b', null, who(m.re.f, m.re.n));
          q.type = 'button';
          q.style.setProperty('--c', nameColor(m.re.n));
          q.append(n, h('span', null, m.re.t));
          q.addEventListener('click', e => { e.stopPropagation(); find(m.re.id); });
          b.appendChild(q);
        }
        b.appendChild(h('span', 'msg-t', m.text));
        if (isEmojiOnly(m.text) && !m.re) b.classList.add('big');
        const x = { m: Object.assign({ from: mine ? me() : '' }, m, { rx: [], seen: [] }), mine: !!mine, row, b, chips, tick: null };
        if (mine && can()) {
          x.tick = h('span', 'tick');
          x.tick.setAttribute('role', 'img');
          x.tick.innerHTML = '<svg viewBox="0 0 20 12"><path d="M1.5 6.5L5 10l7.5-8.5"/><path class="two" d="M8.6 9.6L9 10l7.5-8.5"/></svg>';
          b.appendChild(x.tick);
          paintTick(x);
        }
        b.title = new Date(ts).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
        w.appendChild(b); row.append(w, chips);
        list.appendChild(row);
        row._x = x;
        if (m.id) all.set(m.id, x);
        if (m.rx && m.rx.length) setRx(m.id, m.rx, true);
        if (m.seen && m.seen.length) m.seen.forEach(s => seen([m.id], s[1], s[0]));
        last = { key, ts };
        if (typing.dataset.who === (m.name || '')) typing.classList.remove('on');
      }
      while (list.children.length > 250) { const f = list.firstChild; if (f._x) all.delete(f._x.m.id); f.remove(); }
      if (all.size > 700) all.delete(all.keys().next().value);
      if (stick && !menu) requestAnimationFrame(() => toEnd(true));
      else jump.hidden = false;
      look();
      return true;
    }

    // ---------- ticks
    const names = l => (l.length < 3 ? l.join(' and ') : `${l.slice(0, 2).join(', ')} and ${l.length - 2} more`);
    function paintTick(x) {
      const s = x.m.seen, on = s.length > 0;
      x.tick.classList.toggle('on', on);
      x.tick.setAttribute('aria-label', on ? 'Seen' : 'Sent');
      x.tick.title = on ? 'Seen by ' + names(s.map(v => v[1])) : 'Sent. Not seen yet';
    }
    function seen(ids, name, f) {
      ids.forEach(id => {
        const x = all.get(id);
        if (!x || !x.tick || x.m.seen.some(v => v[0] === f)) return;
        const first = !x.m.seen.length;
        x.m.seen.push([f, name]);
        paintTick(x);
        if (first && !calm() && x.row.isConnected) x.tick.animate([{ transform: 'scale(1)' }, { transform: 'scale(1.35)' }, { transform: 'scale(1)' }], { duration: 320, easing: 'ease-out' });
      });
    }
    // Which messages were on screen while someone was looking
    const told = new Set();
    let lookT = null;
    function look() { if (o.seen && !lookT) lookT = setTimeout(() => { lookT = null; check(); }, 260); }
    function check() {
      if (document.visibilityState !== 'visible' || !root.offsetHeight || (o.looking && !o.looking()) || !can()) return;
      const r = list.getBoundingClientRect(), ids = [];
      for (let e = list.lastElementChild; e; e = e.previousElementSibling) {
        const x = e._x, q = e.getBoundingClientRect();
        if (q.bottom < r.top) break;
        if (!x || x.mine || !x.m.id || told.has(x.m.id) || q.bottom > r.bottom + 14) continue;
        ids.push(x.m.id);
        if (ids.length >= 60) break;
      }
      if (ids.length && o.seen(ids) !== false) ids.forEach(id => told.add(id));
    }
    list.addEventListener('scroll', () => { if (nearBottom()) jump.hidden = true; if (menu) close(); look(); }, { passive: true });
    document.addEventListener('visibilitychange', look);
    window.addEventListener('focus', look);

    // ---------- reactions
    function setRx(id, rx, quiet) {
      const x = all.get(id);
      if (!x || !x.chips) return;
      const was = new Map([...x.chips.children].map(c => [c._e, c])), groups = new Map(), stick = nearBottom();
      x.m.rx = rx;
      rx.forEach(r => { if (!Reactions.get(r.e)) return; if (!groups.has(r.e)) groups.set(r.e, []); groups.get(r.e).push(r); });
      groups.forEach((l, e) => {
        let c = was.get(e);
        const own = l.some(r => r.f === me()), fresh = !c;
        if (fresh) {
          c = btn('mrc', '', '');
          c._e = e;
          c.append(glyph(Reactions.get(e)), h('i'));
          c.addEventListener('click', ev => { ev.stopPropagation(); if (can()) { haptic(); o.react(id, e); } });
          x.chips.appendChild(c);
          if (!quiet && !calm()) c.animate([{ transform: 'scale(.2)', opacity: 0 }, { transform: 'scale(1.25)', opacity: 1, offset: 0.6 }, { transform: 'scale(1)' }], { duration: 340, easing: 'cubic-bezier(.2,.9,.3,1)' });
        }
        was.delete(e);
        c.lastChild.textContent = l.length > 1 ? String(l.length) : '';
        c.classList.toggle('own', own);
        const t = names(l.map(r => who(r.f, r.n)));
        c.title = t; c.setAttribute('aria-label', `${Reactions.get(e).e || 'Reaction'} from ${t}`); c.setAttribute('aria-pressed', String(own));
      });
      was.forEach(c => c.remove());
      x.row.classList.toggle('has-rx', groups.size > 0);
      if (stick && !menu) requestAnimationFrame(() => toEnd(!quiet));
    }

    // ---------- the menu on a message
    let menu = null;
    function close() {
      if (!menu) return false;
      const m = menu; menu = null;
      m.x.row.classList.remove('held');
      m.back.remove();
      if (calm()) m.el.remove(); else { m.el.style.pointerEvents = 'none'; m.el.animate([{ opacity: 1 }, { opacity: 0, transform: 'scale(.94)' }], { duration: 110, fill: 'forwards' }).onfinish = () => m.el.remove(); setTimeout(() => m.el.remove(), 200); }
      return true;
    }
    function open(x, wide) {
      close();
      const el = h('div', 'mm'), back = h('div', 'mm-back');
      el.setAttribute('role', 'menu');
      const pick = def => { close(); haptic(); o.react(x.m.id, def.id); };
      const face = def => {
        const b = btn('mm-e', 'React ' + (def.e || 'with this'), '');
        b.appendChild(glyph(def));
        b.classList.toggle('own', x.m.rx.some(r => r.f === me() && r.e === def.id));
        b.addEventListener('click', e => { e.stopPropagation(); pick(def); });
        return b;
      };
      if (can() && x.m.id) {
        const row = h('div', 'mm-row');
        ROW.forEach(e => { const d = Reactions.get(e); if (d) row.appendChild(face(d)); });
        const more = btn('mm-e mm-more', 'All reactions', svg('<path d="M12 6v12M6 12h12"/>'));
        more.addEventListener('click', e => {
          e.stopPropagation();
          const g = h('div', 'mm-all');
          Reactions.builtins.concat(Reactions.customs()).forEach(d => g.appendChild(face(d)));
          row.replaceWith(g);
          place();
        });
        row.appendChild(more);
        el.appendChild(row);
      }
      if (!wide) {
        const act = (label, icon, fn) => { const b = h('button', 'mm-a'); b.type = 'button'; b.innerHTML = svg(icon); b.append(label); b.addEventListener('click', e => { e.stopPropagation(); close(); fn(); }); el.appendChild(b); };
        if (x.m.id) act('Reply', REPLY, () => setReply(x.m));
        const sel = String(window.getSelection && getSelection()) || x.m.text;
        act('Copy', COPY, () => { try { navigator.clipboard.writeText(sel).catch(() => {}); } catch (e) { /* noop */ } });
        if (x.mine && x.tick) el.appendChild(h('div', 'mm-seen', x.m.seen.length ? 'Seen by ' + x.m.seen.map(s => s[1]).join(', ') : 'Not seen yet'));
      }
      back.addEventListener('pointerdown', e => { e.preventDefault(); e.stopPropagation(); close(); });
      ['click', 'contextmenu'].forEach(n => back.addEventListener(n, e => { e.preventDefault(); e.stopPropagation(); }));
      el.addEventListener('pointerdown', e => e.stopPropagation());
      root.append(back, el);
      menu = { el, back, x };
      x.row.classList.add('held');
      place();
      function place() {
        const R = root.getBoundingClientRect(), r = x.b.getBoundingClientRect(), w = el.offsetWidth, ht = el.offsetHeight;
        const above = r.top - R.top - ht - 8, below = r.bottom - R.top + 8;
        const y = above >= 6 ? above : below + ht <= R.height - 6 ? below : Math.max(6, R.height - ht - 6);
        el.style.top = Math.round(y) + 'px';
        el.style.left = Math.round(Math.max(8, Math.min(R.width - w - 8, x.mine ? r.right - R.left - w : r.left - R.left))) + 'px';
        el.style.transformOrigin = `${x.mine ? '100%' : '0'} ${above >= 6 ? '100%' : '0'}`;
      }
      if (!calm()) {
        el.animate([{ opacity: 0, transform: 'scale(.82)' }, { opacity: 1, transform: 'scale(1)' }], { duration: 190, easing: 'cubic-bezier(.2,.9,.3,1.2)' });
        el.querySelectorAll('.mm-e').forEach((b, i) => b.animate([{ transform: 'scale(.3)', opacity: 0 }, { transform: 'scale(1)', opacity: 1 }], { duration: 240, delay: i * 22, easing: 'cubic-bezier(.2,.9,.3,1.4)', fill: 'backwards' }));
      }
    }
    document.addEventListener('keydown', e => { if (e.key === 'Escape' && menu) { e.preventDefault(); e.stopPropagation(); close(); } }, true);

    // ---------- mouse: two small buttons next to the message, or the right button
    const tools = h('div', 'msg-tools'), tr = btn('', 'React', svg(SMILE)), tp = btn('', 'Reply', svg(REPLY));
    tools.append(tr, tp);
    let near = null;
    tr.addEventListener('click', e => { e.stopPropagation(); if (near) open(near, true); });
    tp.addEventListener('click', e => { e.stopPropagation(); if (near) setReply(near.m); });
    const rowOf = t => { const r = t.closest && t.closest('.msg'); return r && r._x; };
    list.addEventListener('pointerover', e => {
      if (e.pointerType !== 'mouse') return;
      const x = rowOf(e.target);
      if (!x || x === near || !x.m.id || !can()) return;
      near = x;
      x.b.parentNode.appendChild(tools);
    });
    list.addEventListener('pointerleave', () => { near = null; tools.remove(); });
    list.addEventListener('contextmenu', e => {
      const x = rowOf(e.target);
      if (!x) return;
      e.preventDefault();
      if (!menu) { haptic(12); open(x); }
    });

    // ---------- fingers: hold for the menu, swipe to reply, two taps for a heart
    let g = null, tapAt = 0, tapOn = null;
    list.addEventListener('pointerdown', e => {
      if (e.pointerType === 'mouse' || g || e.target.closest('.mrc, .msg-q')) return;
      const x = rowOf(e.target);
      if (!x) return;
      g = { x, id: e.pointerId, sx: e.clientX, sy: e.clientY, dx: 0, on: false, held: false };
      g.t = setTimeout(() => { if (g && !g.on) { g.held = true; haptic(14); open(x); } }, 390);
    });
    list.addEventListener('pointermove', e => {
      if (!g || e.pointerId !== g.id || g.held) return;
      const dx = e.clientX - g.sx, dy = e.clientY - g.sy;
      if (!g.on) {
        if (Math.hypot(dx, dy) > 9) clearTimeout(g.t);
        if (!can() || !g.x.m.id || Math.abs(dx) < 12 || Math.abs(dx) < Math.abs(dy) * 1.6) return;
        g.on = true;
        try { list.setPointerCapture(e.pointerId); } catch (err) { /* noop */ }
        g.x.row.classList.add('swiping');
        g.i = h('span', 'msg-go'); g.i.innerHTML = svg(REPLY);
        g.x.b.parentNode.appendChild(g.i);
      }
      const d = Math.min(1, Math.abs(dx) / 64);
      g.dx = Math.sign(dx) * 64 * (1 - Math.pow(1 - d, 1.6)) + (Math.abs(dx) > 64 ? Math.sign(dx) * (Math.abs(dx) - 64) * 0.08 : 0);
      g.x.b.style.transform = `translateX(${g.dx.toFixed(1)}px)`;
      const ready = Math.abs(dx) > 50;
      if (ready !== g.ready) { g.ready = ready; if (ready) haptic(10); g.i.classList.toggle('on', ready); }
      g.i.classList.toggle('r', dx < 0);
      g.i.style.opacity = d;
    });
    const end = e => {
      if (!g || e.pointerId !== g.id) return;
      const was = g; g = null;
      clearTimeout(was.t);
      if (was.on) {
        const b = was.x.b;
        b.style.transform = '';
        if (!calm()) b.animate([{ transform: `translateX(${was.dx.toFixed(1)}px)` }, { transform: 'none' }], { duration: 220, easing: 'cubic-bezier(.2,.9,.3,1.1)' });
        was.x.row.classList.remove('swiping');
        was.i.remove();
        if (was.ready && e.type === 'pointerup') setReply(was.x.m);
        return;
      }
      if (e.type !== 'pointerup' || was.held || Math.hypot(e.clientX - was.sx, e.clientY - was.sy) > 9) return;
      const now = Date.now();
      if (tapOn === was.x && now - tapAt < 320) { tapOn = null; if (can() && was.x.m.id && !was.x.m.rx.some(r => r.f === me() && r.e === '❤️')) { haptic(10); o.react(was.x.m.id, '❤️'); } } else { tapOn = was.x; tapAt = now; }
    };
    ['pointerup', 'pointercancel'].forEach(n => list.addEventListener(n, end));

    function setTyping(name) {
      typing.dataset.who = name;
      typing.textContent = '';
      typing.append(h('span', 'dots', ''), document.createTextNode(`${name} is typing…`));
      typing.classList.add('on');
      clearTimeout(typingTimer);
      typingTimer = setTimeout(() => typing.classList.remove('on'), 3500);
    }
    return {
      add, setTyping, input, slot, form, list, seen, look, close,
      rx: (id, l) => setRx(id, cleanRx(l)),
      reply: id => { const x = all.get(id); if (x && !x.m.sys) setReply(x.m); },
      get replying() { return reply; },
      toEnd: () => { toEnd(false); look(); }
    };
  }

  /** "❤️ Asha · “the message”", for whoever wrote it */
  const said = (n, def, text) => `${n} reacted ${def && def.e ? def.e + ' ' : ''}to “${text.length > 44 ? text.slice(0, 42) + '…' : text}”`;

  return { Log, View, cleanRe, cleanRx, cleanSeen, cleanIds, said };
})();
