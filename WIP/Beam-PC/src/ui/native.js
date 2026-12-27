/* Beam for Windows · what the app adds to Beam's own page.
   Loads before app.js, which finds it as window.BeamNative. */
'use strict';
(function () {
  const app = window.beamApp, SOC = window.BeamSocial;
  const $ = (s, r = document) => r.querySelector(s), $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const h = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
  const { svg } = SOC;
  const X = '<path d="M6 6l12 12M18 6L6 18"/>';
  let api = null, S = null, keyState = {}, displays = [], version = '';
  const viewer = /[?&](w|lab)=/.test(location.search);
  document.documentElement.classList.add('app-pc', viewer ? 'app-viewer' : 'app-host');

  // ---------------------------------------------------------------- choosing what to share
  let sound = 'pc';
  try { sound = localStorage.getItem('beam.sound') || 'pc'; } catch (e) { /* noop */ }
  function pick(set) {
    return new Promise(res => {
      const m = h('div', 'modal'), c = h('div', 'modal-card pk');
      c.setAttribute('role', 'dialog'); c.setAttribute('aria-label', 'Choose what to share');
      c.innerHTML = `<div class="modal-head"><h3>What do you want to share?</h3><button type="button" class="icon-btn" data-x aria-label="Close">${svg(X)}</button></div>
        <div class="pk-list" tabindex="-1"><div class="pk-wait">Looking for windows…</div></div>
        <div class="pk-foot"><div class="pk-sound"><span class="lbl">Sound</span><div class="seg"><button type="button" data-v="pc">PC sound</button><button type="button" data-v="app">Only this window</button><button type="button" data-v="none">Off</button></div></div>
        <button type="button" class="btn btn-primary btn-lg" data-go disabled>${svg('<path d="M8 5.5v13l11-6.5z"/>')}Share</button></div>
        <p class="hint pk-hint"></p>`;
      m.appendChild(c);
      const list = $('.pk-list', c), go = $('[data-go]', c), hint = $('.pk-hint', c);
      let sel = null, all = [], timer = null, closed = false, want = set.audio === false ? 'none' : sound === 'none' ? 'pc' : sound;
      function paint() {
        go.disabled = !sel;
        const win = !!sel && sel.kind === 'window', real = want === 'app' && !win ? 'pc' : want;
        $$('.pk-sound button', c).forEach(b => { b.classList.toggle('on', b.dataset.v === real); if (b.dataset.v === 'app') b.disabled = !win; });
        hint.textContent = real === 'none' ? 'Viewers only see the picture.' : real === 'app' ? 'Viewers hear this app and nothing else. Messages, calls and music from other apps stay private.' : 'Viewers hear everything your PC plays, except voices from Beam.';
        $$('.pk-i', list).forEach(b => b.classList.toggle('on', !!sel && b.dataset.id === sel.id));
      }
      function done(v) {
        if (closed) return;
        closed = true;
        clearTimeout(timer);
        document.removeEventListener('keydown', key, true);
        m.classList.remove('show');
        setTimeout(() => m.remove(), 200);
        res(v);
      }
      async function share() {
        if (!sel) return;
        const s = want === 'app' && sel.kind !== 'window' ? 'pc' : want;
        set.audio = s !== 'none';
        if (s !== 'none') { sound = want; try { localStorage.setItem('beam.sound', want); } catch (e) { /* noop */ } }
        if (api) api.sync();
        const v = { id: sel.id, name: sel.name, kind: sel.kind, hwnd: sel.hwnd, display: sel.display, sound: s };
        await app.call('choose', v);
        done(v);
      }
      function render() {
        const top = list.scrollTop;
        list.textContent = '';
        [['screen', 'Screens'], ['window', 'Windows']].forEach(([kind, title]) => {
          const l = all.filter(s => s.kind === kind);
          if (!l.length) return;
          const g = h('div', 'pk-grid');
          list.append(h('div', 'sub-head', title), g);
          l.forEach(s => {
            const b = h('button', 'pk-i');
            b.type = 'button'; b.dataset.id = s.id; b.title = s.name;
            const t = h('span', 'pk-t'), n = h('span', 'pk-n');
            if (s.thumb) { const i = new Image(); i.src = s.thumb; i.alt = ''; i.draggable = false; t.appendChild(i); } else t.appendChild(h('em', '', 'Minimised'));
            if (s.icon) { const i = new Image(); i.src = s.icon; i.alt = ''; n.appendChild(i); }
            n.append(h('b', '', s.name)); if (s.size) n.append(h('small', '', s.size));
            b.append(t, n);
            b.addEventListener('click', () => { sel = s; paint(); });
            b.addEventListener('dblclick', () => { sel = s; share(); });
            g.appendChild(b);
          });
        });
        list.scrollTop = top;
        paint();
      }
      async function load() {
        try { all = await app.call('sources'); } catch (e) { all = []; }
        if (closed) return;
        if (sel) sel = all.find(s => s.id === sel.id) || null;
        if (!sel) sel = all.find(s => s.kind === 'screen') || null;
        render();
        timer = setTimeout(load, 2500); // keep the little pictures current
      }
      const key = e => {
        if (e.key === 'Escape') { e.stopPropagation(); done(null); } else if (e.key === 'Enter' && !e.target.closest('button:not(.pk-i)')) { e.preventDefault(); share(); }
      };
      document.addEventListener('keydown', key, true);
      $$('.pk-sound button', c).forEach(b => b.addEventListener('click', () => { want = b.dataset.v; paint(); }));
      $('[data-x]', c).addEventListener('click', () => done(null));
      m.addEventListener('pointerdown', e => { if (e.target === m) done(null); });
      go.addEventListener('click', share);
      document.body.appendChild(m);
      void m.offsetWidth;
      m.classList.add('show');
      paint(); load();
    });
  }

  // ---------------------------------------------------------------- small building blocks
  const set = p => app.call('set', p).then(v => { S = v; paintAll(); });
  const painters = [];
  const paintAll = () => painters.forEach(f => f());
  function seg(label, opts, get, put) {
    const f = h('div', 'field'), s = h('div', 'seg');
    f.append(h('span', 'lbl', label), s);
    opts.forEach(([v, t]) => { const b = h('button', '', t); b.type = 'button'; b.dataset.v = v; b.addEventListener('click', () => put(v)); s.appendChild(b); });
    painters.push(() => $$('button', s).forEach(b => b.classList.toggle('on', b.dataset.v === String(get()))));
    return f;
  }
  function toggle(title, sub, get, put) {
    const r = h('div', 'toggle-row'), a = h('div'), l = h('label', 'switch'), i = h('input');
    a.append(h('div', 't-title', title), h('div', 't-sub', sub));
    i.type = 'checkbox'; i.setAttribute('aria-label', title);
    i.addEventListener('change', () => put(i.checked));
    l.append(i, h('span')); r.append(a, l);
    painters.push(() => { i.checked = !!get(); });
    return r;
  }
  const NAMES = { right: 'Right mouse button', middle: 'Scroll wheel button', back: 'Back side button', forward: 'Forward side button' };
  const combo = s => s.split('+').map(p => ({ alt: 'Alt', ctrl: 'Ctrl', shift: 'Shift' }[p] || NAMES[p] || p)).join(' + ');

  // Press a shortcut to set it
  function keyRow(id, title, sub) {
    const r = h('div', 'toggle-row key-row'), a = h('div'), b = h('button', 'btn btn-ghost btn-sm key'), warn = h('div', 't-sub key-warn');
    b.type = 'button';
    a.append(h('div', 't-title', title), h('div', 't-sub', sub), warn);
    r.append(a, b);
    let rec = false;
    const paint = () => {
      b.classList.toggle('rec', rec);
      b.textContent = rec ? 'Press keys…' : S.keys[id] ? S.keys[id].replace(/\+/g, ' + ') : 'Not set';
      warn.textContent = keyState[id] === 'taken' ? 'Another app already uses this one' : '';
    };
    const stop = () => { rec = false; window.removeEventListener('keydown', key, true); window.removeEventListener('blur', stop); paint(); };
    const key = e => {
      e.preventDefault(); e.stopPropagation();
      if (e.key === 'Escape') { stop(); return; }
      if (e.key === 'Backspace' || (e.key === 'Delete' && !e.altKey && !e.ctrlKey)) { stop(); set({ keys: { [id]: '' } }); return; }
      const k = /^Key([A-Z])$/.exec(e.code) || /^Digit(\d)$/.exec(e.code) || /^(F\d{1,2})$/.exec(e.code);
      const named = { Space: 'Space', Insert: 'Insert', Delete: 'Delete', Home: 'Home', End: 'End', PageUp: 'PageUp', PageDown: 'PageDown', ArrowUp: 'Up', ArrowDown: 'Down', ArrowLeft: 'Left', ArrowRight: 'Right', Backquote: '`' }[e.code];
      const main = k ? k[1] : named;
      if (!main) return;
      const mods = [e.ctrlKey && 'Ctrl', e.altKey && 'Alt', e.shiftKey && 'Shift'].filter(Boolean);
      if (!mods.length && !/^F\d+$/.test(main)) { b.textContent = 'Add Ctrl, Alt or Shift'; return; } // a bare letter would stop you typing it anywhere
      if (mods.length === 1 && mods[0] === 'Shift' && !/^F\d+$/.test(main)) { b.textContent = 'Add Ctrl or Alt'; return; }
      stop();
      set({ keys: { [id]: mods.concat(main).join('+') } });
    };
    b.addEventListener('click', () => { if (rec) { stop(); return; } rec = true; paint(); window.addEventListener('keydown', key, true); window.addEventListener('blur', stop); });
    painters.push(paint);
    return r;
  }

  // The eight reactions on the wheel, laid out the way they'll appear
  function wheelEditor() {
    const root = h('div', 'we'), ring = h('div', 'we-ring'), pop = h('div', 'we-pop');
    pop.hidden = true;
    let at = -1;
    function paint() {
      ring.textContent = '';
      S.slots.forEach((id, i) => {
        const b = h('button', 'we-i'), a = i / 8 * Math.PI * 2 - Math.PI / 2, d = SOC.Reactions.get(id);
        b.type = 'button'; b.title = 'Change this one';
        b.style.left = 50 + Math.cos(a) * 37 + '%'; b.style.top = 50 + Math.sin(a) * 37 + '%';
        b.classList.toggle('on', i === at);
        b.appendChild(d ? SOC.glyph(d) : h('span', '', '+'));
        b.addEventListener('click', () => { at = at === i ? -1 : i; paint(); });
        ring.appendChild(b);
      });
      ring.appendChild(h('span', 'we-mid', at < 0 ? 'Tap one to change it' : 'Pick a new one'));
      pop.hidden = at < 0;
      if (at < 0) return;
      pop.textContent = '';
      SOC.Reactions.builtins.concat(SOC.Reactions.customs()).forEach(d => {
        const b = h('button', 'rx-tile'); b.type = 'button';
        b.appendChild(SOC.glyph(d));
        b.classList.toggle('dim', S.slots.includes(d.id));
        b.addEventListener('click', () => {
          const s = S.slots.slice(), had = s.indexOf(d.id);
          if (had >= 0) s[had] = s[at]; // already on the wheel: swap places
          s[at] = d.id; at = -1;
          set({ slots: s });
        });
        pop.appendChild(b);
      });
    }
    SOC.Reactions.on(() => { if (S) paint(); });
    painters.push(paint);
    root.append(ring, pop);
    return root;
  }

  // ---------------------------------------------------------------- the app's own groups in Settings
  const card = (...x) => { const c = h('section', 'card'), b = h('div', 'set-rows'); b.append(...x); c.append(b); return c; };
  const selField = (label, opts, get, put) => {
    const f = h('div', 'field'), s = h('select');
    f.append(h('label', '', label), s);
    painters.push(() => { s.textContent = ''; opts().forEach(([v, t]) => { const o = h('option', '', t); o.value = v; s.appendChild(o); }); s.value = get(); });
    s.addEventListener('change', () => put(s.value));
    return f;
  };
  function overlayCard() {
    const demo = h('div', 'ov-demo');
    demo.innerHTML = '<div class="ov-scr"><span class="ov-chat"><i></i><u></u></span><span class="ov-rx"><b>❤️</b><b>😂</b><b>🔥</b></span><span class="ov-tag">Your screen</span></div>';
    painters.push(() => { demo.dataset.rx = S.rx.side; demo.dataset.chat = S.chat.toasts ? S.chat.side : 'off'; demo.dataset.size = S.rx.size; demo.classList.toggle('dead', !S.overlay); });
    const grid = h('div', 'ov-grid');
    grid.append(
      seg('Reactions', [['left', 'Left'], ['mix', 'Middle'], ['right', 'Right']], () => S.rx.side, v => set({ rx: { side: v } })),
      seg('Reaction size', [['s', 'Small'], ['m', 'Medium'], ['l', 'Large']], () => S.rx.size, v => set({ rx: { size: v } })),
      seg('New messages', [['left', 'Left'], ['right', 'Right'], ['off', 'Off']], () => (S.chat.toasts ? S.chat.side : 'off'), v => set({ chat: v === 'off' ? { toasts: false } : { toasts: true, side: v } })),
      seg("Who's talking", [['auto', 'Auto'], ['always', 'Always'], ['off', 'Off']], () => S.hud, v => set({ hud: v }))
    );
    const tryRow = h('div', 'ov-try'), b1 = h('button', 'btn btn-ghost', 'Try a reaction'), b2 = h('button', 'btn btn-ghost', 'Try a message');
    b1.type = b2.type = 'button';
    b1.addEventListener('click', () => app.call('demo', 'react')); b2.addEventListener('click', () => { app.call('demo', 'chat'); if (window.BeamSound) window.BeamSound.message(); });
    tryRow.append(b1, b2);
    const c = card(demo, toggle('Show the overlay', 'Reactions, chat and voices over any app. Only you see it.', () => S.overlay, v => set({ overlay: v })), grid, tryRow);
    painters.push(() => { grid.classList.toggle('dead', !S.overlay); tryRow.classList.toggle('dead', !S.overlay); });
    return c;
  }
  const overlayMore = () => card(
    toggle('Show names', 'Who sent each reaction', () => S.rx.names, v => set({ rx: { names: v } })),
    toggle('Calm reactions', 'Just the emoji, no confetti or sparks', () => S.rx.calm, v => set({ rx: { calm: v } })),
    toggle('Hide Beam from viewers', "While you share, this window doesn't show up in the picture", () => S.hideSelf, v => set({ hideSelf: v })),
    selField('Show the overlay on', () => [['auto', 'The screen you share']].concat(displays.map(d => [d.id, d.name])), () => S.display, v => set({ display: v }))
  );
  const keysCard = () => card(
    h('p', 'hint keys-hint', 'These work in any app while you share. Click one, then press the new keys.'),
    keyRow('chat', 'Chat box', 'Opens over your movie or game'),
    keyRow('draw', 'Draw', 'Draw on your screen. Viewers see it too.'),
    keyRow('mic', 'Mic', 'Switches it on or off'),
    keyRow('talk', 'Hold to talk', 'Mic is on only while you hold it'),
    keyRow('pause', 'Pause', 'Hides your screen from viewers at once')
  );
  const wheelCard = () => {
    const c = card(
      wheelEditor(),
      selField('Open the wheel with', () => [['alt+right', 'Hold Alt + right mouse button'], ['ctrl+right', 'Hold Ctrl + right mouse button'], ['back', 'Hold the Back side button'], ['forward', 'Hold the Forward side button'], ['middle', 'Hold the scroll wheel button'], ['', 'Nothing']], () => S.wheel, v => set({ wheel: v })),
      selField('Open the chat with the mouse', () => [['', 'Keyboard only'], ['forward', 'Forward side button'], ['back', 'Back side button'], ['ctrl+middle', 'Ctrl + scroll wheel button'], ['alt+middle', 'Alt + scroll wheel button']], () => S.chatMouse, v => set({ chatMouse: v }))
    ), head = h('div', 'card-head');
    head.append(h('h3', '', 'Reaction wheel'), h('span', 'muted small', 'Hold, flick toward one, let go'));
    c.prepend(head);
    return c;
  };

  // ---------------------------------------------------------------- watching someone else
  async function watchBox() {
    const m = h('div', 'modal'), c = h('div', 'modal-card wb');
    c.innerHTML = `<div class="modal-head"><h3>Watch someone</h3><button type="button" class="icon-btn" data-x aria-label="Close">${svg(X)}</button></div>
      <p class="hint">Paste the invite link they sent you.</p><input class="cr-input" placeholder="https://chintanart.in/EXP/Beam/?w=…" spellcheck="false" autocomplete="off"><div class="cr-note bad" hidden></div>
      <button type="button" class="btn btn-primary btn-block btn-lg">Open</button>`;
    m.appendChild(c);
    const input = $('input', c), note = $('.cr-note', c);
    const close = () => { m.classList.remove('show'); setTimeout(() => m.remove(), 200); document.removeEventListener('keydown', key); };
    const key = e => { if (e.key === 'Escape') close(); };
    const go = async () => { const r = await app.call('link', input.value); if (r) close(); else { note.hidden = false; note.textContent = "That doesn't look like a Beam link."; input.select(); } };
    document.addEventListener('keydown', key);
    $('[data-x]', c).addEventListener('click', close);
    m.addEventListener('pointerdown', e => { if (e.target === m) close(); });
    $('.btn-primary', c).addEventListener('click', go);
    input.addEventListener('keydown', e => { if (e.key === 'Enter') go(); });
    document.body.appendChild(m); void m.offsetWidth; m.classList.add('show');
    const t = await app.call('paste');
    if (t && /[?&]w=/.test(t) && !t.includes(api ? api.link() : '\u0000')) input.value = t.trim();
    input.focus(); input.select();
  }

  function hostUi() {
    const right = $('.topbar-right'), b = h('button', 'btn btn-ghost btn-sm watch-btn');
    b.innerHTML = svg('<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>') + '<span>Watch someone</span>';
    b.type = 'button'; b.title = 'Open an invite link someone sent you'; b.addEventListener('click', watchBox);
    right.append(b);
    api.section('overlay', 'Overlay', '<rect x="3" y="4.5" width="18" height="13" rx="2"/><path d="M15 9h3M15 12.5h3M7 21h10"/>', 'room').append(overlayCard(), overlayMore());
    api.section('keys', 'Shortcuts', '<rect x="2.5" y="6" width="19" height="12" rx="2.5"/><path d="M6.5 10h.01M10 10h.01M13.5 10h.01M17 10h.01M8 14h8"/>', 'overlay').append(keysCard(), wheelCard());
    const about = h('p', 'hint about', 'Beam ' + version);
    api.section('app', 'App', '<rect x="4" y="4" width="16" height="16" rx="4"/><path d="M4 9h16"/>', 'connection').append(card(toggle('Start with Windows', 'Waits quietly in the tray, so your link always works', () => S.autostart, v => set({ autostart: v })), about));
    // The same shortcuts inside Beam's own window, also before you share
    window.addEventListener('keydown', e => {
      if (e.repeat || !S || document.querySelector('.key.rec')) return;
      const k = /^(?:Key([A-Z])|Digit(\d)|(F\d+))$/.exec(e.code), main = k && (k[1] || k[2] || k[3]);
      if (!main) return;
      const acc = [e.ctrlKey && 'Ctrl', e.altKey && 'Alt', e.shiftKey && 'Shift'].filter(Boolean).concat(main).join('+'), id = Object.keys(S.keys).find(x => S.keys[x] === acc);
      if (['chat', 'mic', 'draw'].includes(id)) { e.preventDefault(); api[id](); }
    });
    $('#previewEmpty p').textContent = 'Share your whole screen or just one window. Reactions and chat float on top, and only you see them.';
    const t = $('input[data-key="audio"]').closest('.toggle-row').querySelector('.t-sub');
    t.textContent = 'Everything your PC plays, or only the window you share';
    // A relay setup link can be pasted here instead of typing the login
    const rel = $('#relayState'), paste = h('button', 'btn btn-ghost btn-sm relay-paste', 'Paste setup link');
    paste.type = 'button';
    paste.addEventListener('click', async () => { const x = /[#&]turn=([A-Za-z0-9_-]{8,4000})/.exec(await app.call('paste')); if (x) location.hash = 'turn=' + x[1]; else api.toast('Copy the setup link first, then press this again', 'warn', 3600); });
    rel.after(paste);
    $('#popoutBtn').remove(); // the overlay does this better
    SOC.Reactions.on(() => app.tell('defs', SOC.Reactions.customs()));
    app.tell('defs', SOC.Reactions.customs());
  }

  let sharing = false; // this "Watch someone" window shares its own screen
  window.BeamNative = {
    kind: 'pc', device: 'PC app', link: 'https://chintanart.in/EXP/Beam/',
    on(name, d) {
      if (viewer && name === 'state') { // the overlay only cares while you share from here
        d = d && d.mine;
        if (!d || (!d.live && !sharing)) return;
        sharing = d.live;
      }
      app.tell(name, d === undefined ? null : name === 'react' ? { name: d.name, self: !!d.self, def: { id: d.def.id, e: d.def.e, img: d.def.img, c: d.def.c, fx: d.def.fx } } : d);
    },
    pick,
    quit: () => app.tell('quit', null),
    host(a) {
      api = a;
      app.call('settings').then(r => {
        S = r.S; keyState = r.keyState; displays = r.displays; version = r.version;
        hostUi(); paintAll(); syncLook();
        a.people(); a.state();
      });
      if (window.BeamParty) setTimeout(() => window.BeamParty.Segs($('#host')), 400);
    },
    viewer(a) {
      const row = h('div', 'toggle-row'), left = h('div'), l = h('label', 'switch'), i = h('input');
      left.append(h('div', 't-title', 'Keep on top'), h('div', 't-sub', 'Watch in a corner while you do other things'));
      i.type = 'checkbox'; i.setAttribute('aria-label', 'Keep on top');
      i.addEventListener('change', () => app.call('pin', i.checked));
      l.append(i, h('span')); row.append(left, l);
      $('#toolsSheet').appendChild(row);
      api = a;
    }
  };
  // One choice for the page and the overlay
  function syncLook() { if (SOC.Look.side !== S.rx.side || SOC.Look.size !== S.rx.size) SOC.Look.set({ side: S.rx.side, size: S.rx.size }); }

  const run = {
    app(v, k) { S = v; keyState = k || {}; paintAll(); syncLook(); },
    keys(k) { keyState = k || {}; if (S) paintAll(); },
    relay(t) { location.hash = 'turn=' + t; },
    saved(file) { if (!api) return; if (file) api.toast('Saved', 'ok', 5000, { label: 'Show', fn: () => app.call('show', file) }); else api.toast("Couldn't save that", 'bad'); },
    sample(e) { const d = SOC.Reactions.get(e); if (!d) return; app.send('sample', { id: d.id, e: d.e, img: '', c: d.c, fx: d.fx }); if (window.BeamSound) window.BeamSound.reaction(d); },
    history() { if (api) app.send('history', api.history()); }
  };
  app.onDo((name, ...a) => {
    if (run[name]) run[name](...a);
    else if (api && typeof api[name] === 'function' && ['react', 'say', 'mrx', 'seen', 'typing', 'mic', 'draw', 'chat', 'ink', 'vote', 'start', 'stop', 'pause', 'sleep', 'people', 'state'].includes(name)) api[name](...a);
  });
})();
