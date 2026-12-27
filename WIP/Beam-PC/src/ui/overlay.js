/* Beam · overlay. Only you see this: Windows leaves it out of every capture. */
'use strict';
(function () {
  const SOC = window.BeamSocial, PARTY = window.BeamParty, app = window.beamApp;
  const $ = s => document.querySelector(s);
  const h = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
  const calm = matchMedia('(prefers-reduced-motion: reduce)');
  const first = s => (Array.from(s || '?')[0] || '?').toUpperCase();
  const pretty = k => k.replace(/\+/g, ' + ');

  let cfg = { rx: { side: 'right', size: 's', opacity: 100, calm: false, names: true }, chat: { side: 'left', toasts: true }, hud: 'auto', slots: null, chatKey: 'Alt+C' };
  let seen = 0, quietT = null;
  const live = { live: false, paused: false, viewers: 0, mic: false };

  // ---------------------------------------------------------------- reactions
  const look = { side: 'right', scale: 0.62, calm: false, size: 's' };
  const fxLayer = $('#fx'), fx = SOC.FX(() => fxLayer, look);

  // ---------------------------------------------------------------- drawings
  let box = { x: 0, y: 0, w: innerWidth, h: innerHeight };
  const stage = $('#stage');
  const ink = PARTY.Ink({
    stage, box: () => box, send: d => app.act('ink', d),
    onToggle: on => { stage.classList.toggle('drawing', on); if (!on) app.act('draw', false); touch(); }
  });

  // ---------------------------------------------------------------- messages
  const box2 = $('#toasts2');
  function push(node, ms) {
    while (box2.children.length > 3) box2.firstChild.remove();
    box2.appendChild(node);
    node.animate(calm.matches ? [{ opacity: 0 }, { opacity: 1 }] : [{ opacity: 0, transform: `translateX(${cfg.chat.side === 'left' ? -26 : 26}px) scale(.96)` }, { opacity: 1, transform: 'none' }], { duration: 260, easing: 'cubic-bezier(.2,.9,.3,1.1)' });
    setTimeout(() => {
      const a = node.animate([{ opacity: 1 }, { opacity: 0, transform: 'translateY(8px)' }], { duration: 260, easing: 'ease-in', fill: 'forwards' });
      a.onfinish = () => { node.remove(); touch(); };
      setTimeout(() => node.remove(), 500);
    }, ms);
  }
  function message(m) {
    const text = SOC.cleanText(m.text), n = h('div', 'omsg'), name = SOC.cleanName(m.name) || 'Guest';
    if (!text) return;
    n.style.setProperty('--c', SOC.nameColor(name));
    const t = h('div'), re = m.re && SOC.cleanText(m.re.t).slice(0, 90); t.append(h('b', '', name)); if (re) t.append(h('i', 're', '↩ ' + re)); t.append(h('span', '', text));
    n.append(h('i', '', first(name)), t);
    if (/^\p{Extended_Pictographic}[\p{Extended_Pictographic}\p{Emoji_Component}\u200d\ufe0f\s]{0,12}$/u.test(text)) n.classList.add('big');
    push(n, Math.min(11000, 4800 + text.length * 45));
    if (m.id) setTimeout(() => { if (n.isConnected) app.act('seen', [m.id]); }, 1200); // long enough to read it: the tick turns green for whoever wrote it
  }
  const notices = PARTY.Notices(document.body);
  function note(text, key, cls, ms) {
    const n = h('div', 'omsg note ' + (cls || '')), s = h('span', '', text);
    if (key) s.appendChild(h('kbd', '', key));
    n.appendChild(s);
    push(n, ms || (cls ? 9000 : 3200));
    return s;
  }

  // ---------------------------------------------------------------- who's here
  const hud = $('#hud'), pill = h('div', 'hud-pill'), talkBox = h('div', 'talkers');
  hud.append(pill, talkBox);
  const MIC = '<path d="M12 3a3 3 0 0 0-3 3v5a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3zM5 11a7 7 0 0 0 14 0M12 18v3"/>', EYE = '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>';
  let hudUntil = 0, hudT = null, names = new Map(), lastPill = '';
  const talkers = new Map();
  function paintPill() {
    const key = [live.live, live.paused, live.viewers, live.mic].join();
    if (key === lastPill) return false;
    lastPill = key;
    pill.innerHTML = `<span class="lv${live.paused ? ' paused' : ''}">${live.live ? (live.paused ? 'PAUSED' : 'LIVE') : 'READY'}</span><span class="n">${SOC.svg(EYE)}${live.viewers | 0}</span><span class="m${live.mic ? ' on' : ''}">${SOC.svg(MIC)}</span>`;
    return true;
  }
  function showHud(ms) {
    if (cfg.hud === 'off') return;
    hudUntil = Math.max(hudUntil, performance.now() + ms);
    if (hud.hidden) { hud.hidden = false; hud.classList.add('off'); void hud.offsetWidth; }
    hud.classList.remove('off');
    clearTimeout(hudT);
    hudT = setTimeout(hideHud, hudUntil - performance.now() + 20);
  }
  function hideHud() {
    if (cfg.hud === 'always' && (live.live || live.viewers)) return;
    if (performance.now() < hudUntil) { showHud(0); return; }
    if (talkers.size) { showHud(400); return; }
    hud.classList.add('off');
    hudT = setTimeout(() => { hud.hidden = true; touch(); }, 240);
  }
  function levels(l) {
    const now = performance.now();
    Object.keys(l).forEach(id => {
      if (id === 'host' || !names.has(id)) return; // you know when you're talking
      let t = talkers.get(id);
      if (!t) {
        const el = h('div', 'tk off'), name = names.get(id);
        el.style.setProperty('--c', SOC.nameColor(name));
        el.append(h('i', '', first(name)), h('span', '', name));
        talkBox.appendChild(el); void el.offsetWidth; el.classList.remove('off');
        talkers.set(id, t = { el });
      }
      t.at = now;
      t.el.style.setProperty('--lv', Math.min(1, l[id] / 9).toFixed(2));
    });
    if (talkers.size) showHud(900);
  }
  setInterval(() => {
    const now = performance.now();
    talkers.forEach((t, id) => {
      if (now - t.at < 180) return;
      t.el.style.setProperty('--lv', 0);
      if (now - t.at > 1300) { talkers.delete(id); t.el.classList.add('off'); setTimeout(() => t.el.remove(), 220); }
    });
  }, 200);

  // ---------------------------------------------------------------- reaction wheel
  const wheel = $('#wheel'), items = wheel.querySelector('.wh-items'), mid = wheel.querySelector('.wh-mid'), wedge = wheel.querySelector('.wh-wedge'), dots = wheel.querySelector('.wh-dots');
  const R = 92, DEAD = 26;
  let pages = [], page = 0, hot = -1, open = false, vec = { x: 0, y: 0 }, base = { x: 0, y: 0 }, fired = 0;
  function slots() {
    const all = SOC.Reactions.builtins.concat(SOC.Reactions.customs()), pick = Array.isArray(cfg.slots) ? cfg.slots.map(id => SOC.Reactions.get(id)).filter(Boolean) : [];
    // Always in the same places, so your hand learns where they are
    const top = pick.concat(all.filter(d => !pick.includes(d))).slice(0, 8);
    const rest = all.filter(d => !top.includes(d)), out = [top];
    for (let i = 0; i < rest.length; i += 8) out.push(rest.slice(i, i + 8));
    return out;
  }
  function drawPage(dir) {
    items.textContent = '';
    pages[page].forEach((d, i) => {
      const e = h('div', 'wh-i'), a = i / 8 * Math.PI * 2 - Math.PI / 2;
      e.style.setProperty('--x', Math.cos(a) * R + 'px'); e.style.setProperty('--y', Math.sin(a) * R + 'px');
      e.appendChild(SOC.glyph(d));
      items.appendChild(e);
      if (!calm.matches) e.animate([{ opacity: 0, transform: `translate(calc(var(--x) * .35), calc(var(--y) * .35)) rotate(${dir * 40}deg) scale(.4)` }, { opacity: 1, transform: 'translate(var(--x), var(--y))' }], { duration: 170, delay: i * 9, easing: 'cubic-bezier(.2,.9,.3,1.25)', fill: 'backwards' });
    });
    dots.innerHTML = pages.length > 1 ? pages.map((_, i) => `<u class="${i === page ? 'on' : ''}"></u>`).join('') : '';
    hot = -2; aim();
  }
  function aim() {
    const x = vec.x - base.x, y = vec.y - base.y, n = pages[page].length;
    let i = -1;
    if (Math.hypot(x, y) > DEAD) { i = Math.round((Math.atan2(y, x) + Math.PI / 2) / (Math.PI / 4) + 8) % 8; if (i >= n) i = -1; }
    if (i === hot) return;
    hot = i;
    [...items.children].forEach((e, k) => e.classList.toggle('hot', k === i));
    wheel.classList.toggle('hot', i >= 0);
    if (i >= 0) wedge.style.setProperty('--a', i * 45 + 'deg');
    mid.textContent = '';
    if (i >= 0) mid.appendChild(SOC.glyph(pages[page][i])); else mid.textContent = pages.length > 1 ? 'Flick, or scroll for more' : 'Flick to pick';
  }
  const chosen = () => (hot >= 0 ? pages[page][hot] : null);
  function onWheel(m) {
    if (m.s === 'open') {
      pages = slots(); page = 0; open = true; fired = 0; vec = { x: 0, y: 0 }; base = { x: 0, y: 0 };
      wheel.style.left = Math.max(150, Math.min(innerWidth - 150, m.x)) + 'px';
      wheel.style.top = Math.max(150, Math.min(innerHeight - 170, m.y)) + 'px';
      wheel.getAnimations().forEach(a => a.cancel());
      wheel.hidden = false;
      wheel.animate([{ opacity: 0, transform: 'scale(.72)' }, { opacity: 1, transform: 'none' }], { duration: calm.matches ? 1 : 130, easing: 'cubic-bezier(.2,.9,.3,1.1)' });
      drawPage(1);
    } else if (!open) return;
    else if (m.s === 'move') {
      vec = { x: m.x, y: m.y };
      // Keep the pointer within reach, so changing your mind is a small flick and not a long way back
      const dx = vec.x - base.x, dy = vec.y - base.y, d = Math.hypot(dx, dy), max = 110;
      if (d > max) { base.x = vec.x - dx / d * max; base.y = vec.y - dy / d * max; }
      aim();
    } else if (m.s === 'page') { page = (page + m.d + pages.length) % pages.length; drawPage(m.d); }
    else if (m.s === 'fire') { const d = chosen(); if (d) { fired++; app.act('react', d.id); pop(); } }
    else { // let go
      const d = chosen();
      open = false;
      if (m.s === 'close' && d && !fired) { app.act('react', d.id); pop(); }
      const a = wheel.animate([{ opacity: 1, transform: 'none' }, { opacity: 0, transform: 'scale(.86)' }], { duration: calm.matches ? 1 : 120, delay: d ? 60 : 0, easing: 'ease-in', fill: 'forwards' });
      a.onfinish = () => { if (!open) { wheel.hidden = true; a.cancel(); touch(); } };
    }
  }
  function pop() {
    const e = items.children[hot];
    if (e && !calm.matches) e.animate([{ transform: 'translate(calc(var(--x) * 1.05), calc(var(--y) * 1.05)) scale(1.5)' }, { transform: 'translate(calc(var(--x) * 1.16), calc(var(--y) * 1.16)) scale(1.95)' }, { transform: 'translate(calc(var(--x) * 1.05), calc(var(--y) * 1.05)) scale(1.5)' }], { duration: 170, easing: 'ease-out' });
  }

  // ---------------------------------------------------------------- idle: nothing to show, so ask to be hidden
  function busy() {
    return open || notices.box.children.length > 0 || !wheel.hidden || ink.busy || !hud.hidden || box2.children.length > 0 || fxLayer.querySelector('.rx, .rx-confetti, .rx-ring, .rx-spark, .rx-glow, .rx-combo.on') !== null;
  }
  function touch() {
    clearTimeout(quietT);
    quietT = setTimeout(() => { if (busy()) touch(); else app.act('idle', seen); }, 500);
  }

  // ---------------------------------------------------------------- events
  let counting = null;
  const on = {
    config(c) {
      cfg = Object.assign(cfg, c);
      look.side = cfg.rx.side; look.size = cfg.rx.size; look.calm = !!cfg.rx.calm;
      look.scale = { s: 0.62, m: 0.85, l: 1.2 }[cfg.rx.size] || 0.62;
      fxLayer.style.setProperty('--op', Math.max(0.2, cfg.rx.opacity / 100));
      document.body.classList.toggle('no-names', !cfg.rx.names);
      document.body.classList.toggle('at-left', cfg.chat.side === 'left');
      document.body.classList.toggle('at-right', cfg.chat.side !== 'left');
      if (cfg.hud === 'off') { hud.hidden = true; } else if (cfg.hud === 'always' && (live.live || live.viewers)) { paintPill(); showHud(1e6); } else hudUntil = 0, hideHud();
    },
    state(s) {
      const was = { ...live };
      Object.assign(live, s);
      const changed = paintPill();
      if (!live.live && !live.viewers) { hudUntil = 0; hud.hidden = true; return; }
      if (cfg.hud === 'always') showHud(1e6); else if (changed && (was.live !== live.live || was.paused !== live.paused || was.mic !== live.mic)) showHud(2200);
    },
    defs(l) { l.forEach(d => SOC.Reactions.add(d, false)); },
    people(l) { names = new Map(l.map(p => [p.id, p.n])); },
    levels,
    react(d) { if (d && d.def) fx.play(d.def, { name: cfg.rx.names ? d.name : '', self: false }); },
    chat(m) { if (m && !m.sys && m.from !== 'host' && cfg.chat.toasts) message(m); },
    mrx: d => { const def = SOC.Reactions.get(d.by && d.by.e), t = SOC.cleanText(d.text); note(`${SOC.cleanName(d.by.n) || 'Someone'} reacted ${def && def.e ? def.e + ' ' : ''}to “${t.length > 44 ? t.slice(0, 42) + '…' : t}”`); },
    join: d => (d.big === false ? note(`👋 ${SOC.cleanName(d.name)} joined`) : notices.join(d.name, d.n > 1 ? `${d.n} watching` : d.device)),
    knock: d => notices.show({ kind: 'ask', name: SOC.cleanName(d.name) || 'Someone', title: `${SOC.cleanName(d.name) || 'Someone'} wants to join`, sub: 'Open Beam to let them in', ms: 9000 }),
    leave: d => note(`${SOC.cleanName(d.name)} left`),
    ask: d => note(`✋ ${SOC.cleanName(d.name)} asked to pause`, null, 'ask'),
    count(n) {
      clearInterval(counting);
      let k = n;
      const el = note(`Starting in ${k}…`, null, '', 1000 * n + 900);
      counting = setInterval(() => { k--; el.textContent = k > 0 ? `Starting in ${k}…` : 'Go!'; if (k <= 0) clearInterval(counting); }, 1000);
    },
    poll(p) {
      if (p && !p.open && p.id === on.pollId) { // the answer, for whoever is in a game
        on.pollId = null;
        const top = Math.max(...p.c), win = p.o.filter((_, i) => p.c[i] === top).map(s => String(s).slice(0, 40));
        note(top ? `📊 ${win.join(' and ')}${win.length > 1 ? ': a tie' : ''} · ${top} of ${p.n}` : '📊 Nobody voted', null, '', 6000);
      }
      if (p && p.open && p.id !== on.pollId) { on.pollId = p.id; note(`📊 ${String(p.q || 'New poll').slice(0, 80)}`, pretty(cfg.chatKey || '') || null); }
    },
    ready(r) { if (r && r.id !== on.readyId && r.open !== false) { on.readyId = r.id; note('✅ Ready check started'); } },
    box(b) { box = b; },
    ink(d) { const c = PARTY.cleanInk(d); if (c) { c.from = String(d.from || '').slice(0, 20); ink.remote(c, SOC.cleanName(d.n)); } },
    draw(v) { ink.set(!!v); if (v) note('Drawing on your screen. Viewers see it.', 'Esc'); },
    note(t) { note(String(t)); },
    wheel: onWheel,
    hush(v) { document.body.classList.toggle('hush', !!v); },
    clear() { box2.textContent = ''; if (cfg.hud !== 'always') { hudUntil = 0; hud.hidden = true; } }
  };
  app.onEvent((name, d, s) => { if (s) seen = s; if (on[name]) on[name](d); touch(); });
  app.act('ready');
})();
