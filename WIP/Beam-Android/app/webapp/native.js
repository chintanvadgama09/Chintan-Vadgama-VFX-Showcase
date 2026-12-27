/* Beam for Android · what the app adds to Beam's own page.
   Loads before app.js, which finds it as window.BeamNative.
   The screen is captured and sent by the app itself (Kotlin). NativePC stands in for the browser's
   RTCPeerConnection, so link.js drives it the same way it drives any other link. */
'use strict';
(function () {
  const { call, cast, on, recent, info } = window.BeamPhone, SOC = window.BeamSocial, { svg } = SOC;
  const $ = (s, r = document) => r.querySelector(s), $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const h = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
  const store = { get(k, d) { try { const v = localStorage.getItem(k); return v ? JSON.parse(v) : d; } catch (e) { return d; } }, set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) { /* noop */ } } };
  const viewer = /[?&](w|lab)=/.test(location.search);
  document.documentElement.classList.add('app-phone', viewer ? 'app-viewer' : 'app-host');
  let api = null;

  // ---------------------------------------------------------------- the screen's own connection
  const pcs = new Map();
  let n = 0;
  class NativePC extends EventTarget {
    constructor(cfg) {
      super();
      this.id = 'p' + (++n) + SOC.rid(4);
      this.connectionState = 'new'; this.iceConnectionState = 'new'; this.signalingState = 'stable';
      this.onicecandidate = null; this.tx = [];
      pcs.set(this.id, this);
      this.ask('new', { cfg }).catch(e => console.warn('[beam] screen link', e.message));
    }
    ask(op, o) { return call('pc', Object.assign({ id: this.id, op }, o)); }
    addTransceiver(what, init = {}) {
      const pc = this, i = this.tx.length, kind = typeof what === 'string' ? what : what.kind, enc = Object.assign({}, (init.sendEncodings || [])[0]);
      let p = { encodings: [enc] };
      const t = {
        mid: null,
        sender: {
          getParameters: () => structuredClone(p),
          setParameters(v) { p = structuredClone(v); return pc.ask('params', { n: i, enc: p.encodings[0], deg: kind === 'video' ? p.degradationPreference : undefined }).then(() => {}); },
          replaceTrack: track => pc.ask('track', { n: i, track: track ? track.nid : '' }).then(() => {})
        }
      };
      this.tx.push(t);
      this.ask('add', { kind, track: typeof what === 'string' ? '' : what.nid, enc }).catch(e => console.warn('[beam] screen link', e.message));
      return t;
    }
    async createOffer(o) { return { type: 'offer', sdp: await this.ask('offer', { restart: !!(o && o.iceRestart) }) }; }
    async setLocalDescription(d) { const mids = await this.ask('local', { sdp: d.sdp }); this.tx.forEach((t, i) => { t.mid = mids[i]; }); this.signalingState = 'have-local-offer'; }
    async setRemoteDescription(d) { await this.ask('remote', { sdp: d.sdp }); this.signalingState = 'stable'; }
    addIceCandidate(c) { return this.ask('ice', { c }); }
    async getStats() { return new Map((await this.ask('stats')).map(s => [s.id, s])); }
    close() { if (this.signalingState === 'closed') return; this.signalingState = this.connectionState = this.iceConnectionState = 'closed'; pcs.delete(this.id); this.ask('close').catch(() => {}); }
  }
  on.pc = m => {
    const pc = pcs.get(m.id);
    if (!pc) return;
    if (m.ev === 'ice') { if (pc.onicecandidate) pc.onicecandidate({ candidate: { toJSON: () => m.c } }); } else if (m.ev === 'state') { pc.connectionState = m.s; pc.dispatchEvent(new Event('connectionstatechange')); }
  };

  // ---------------------------------------------------------------- the screen and the phone's sound, as tracks
  const LONG = { '2160': [3840, 2160], '1440': [2560, 1440], '1080': [1920, 1080], '720': [1280, 720], '540': [960, 540], '360': [640, 360] };
  const tracks = new Map();
  class NativeTrack extends EventTarget {
    constructor(kind, r) { super(); this.kind = kind; this.native = kind; this.cap = r.id; this.nid = (kind === 'video' ? 'v' : 'a') + r.id; this.size = { width: r.w, height: r.h, frameRate: r.fps }; this.contentHint = ''; this.readyState = 'live'; this._on = true; }
    get enabled() { return this._on; }
    set enabled(v) { this._on = !!v; if (this.kind === 'video') cast('track', { id: this.cap, op: 'enable', on: this._on }); }
    getSettings() { return Object.assign({}, this.size); }
    async applyConstraints(c) {
      const fps = (c.frameRate && (c.frameRate.max || c.frameRate.ideal)) || 60;
      const r = await call('track', { id: this.cap, op: 'size', long: c.width ? c.width.max : 0, short: c.height ? c.height.max : 0, fps });
      if (r) this.size = { width: r.w, height: r.h, frameRate: fps };
    }
    setGain(v) { cast('track', { id: this.cap, op: 'gain', v }); }
    stop() { if (this.readyState === 'ended') return; this.readyState = 'ended'; if (this.kind === 'video') { tracks.delete(this.cap); cast('track', { id: this.cap, op: 'stop' }); } }
  }
  on.track = m => {
    const t = tracks.get(m.id);
    if (!t) return;
    if (m.ev === 'size') { t.size = Object.assign({}, t.size, { width: m.w, height: m.h }); if (api) api.resized(); } else if (m.ev === 'ended') { t.readyState = 'ended'; t.dispatchEvent(new Event('ended')); }
  };

  let choice = null;
  async function capture(S) {
    const lim = LONG[S.resolution] || [0, 0], c = choice || { kind: 'app' };
    const r = await call('capture', { kind: c.kind, audio: !!S.audio, long: lim[0], short: lim[1], fps: S.fps, motion: S.contentHint === 'motion' });
    if (!r) return null;
    const v = new NativeTrack('video', Object.assign(r, { fps: S.fps })), a = r.audio ? new NativeTrack('audio', r) : null;
    tracks.set(r.id, v);
    if (S.audio && !a && api) api.toast(info.sdk < 29 ? 'Phone sound needs Android 10 or newer' : 'Sharing without sound: the permission was off', 'warn', 5000);
    return { getVideoTracks: () => [v], getAudioTracks: () => (a ? [a] : []), getTracks: () => (a ? [v, a] : [v]) };
  }

  // ---------------------------------------------------------------- one app or everything?
  function pick(S) {
    return new Promise(res => {
      const one = info.sdk >= 34, m = h('div', 'modal sheet-up'), c = h('div', 'modal-card ps');
      c.setAttribute('role', 'dialog');
      c.innerHTML = `<div class="modal-head"><h3>What do you want to share?</h3><button type="button" class="icon-btn" data-x aria-label="Close">${svg('<path d="M6 6l12 12M18 6L6 18"/>')}</button></div>
        <div class="ps-two">
          <button type="button" class="ps-i" data-k="app"><span class="ps-pic one"><i></i><u></u></span><b>One app</b><small>Private. Viewers never see your bubble, messages or notifications.</small></button>
          <button type="button" class="ps-i" data-k="screen"><span class="ps-pic all"><i></i><u></u></span><b>Whole screen</b><small>Viewers see everything, also the bubble and notifications.</small></button>
        </div>
        <label class="toggle-row"><div><div class="t-title">Phone sound</div><div class="t-sub">Videos, games and music. Chrome and a few other apps block it.</div></div><span class="switch"><input type="checkbox" data-s><span></span></span></label>
        <button type="button" class="btn btn-primary btn-lg btn-block" data-go></button><p class="hint ps-hint"></p>`;
      let kind = one ? store.get('beam.kind', 'app') : 'screen';
      if (!one) $('.ps-i[data-k=app]', c).remove();
      if (!one) $('.ps-two', c).classList.add('single');
      const paint = () => {
        $$('.ps-i', c).forEach(b => b.classList.toggle('on', b.dataset.k === kind));
        $('[data-go]', c).textContent = 'Continue';
        $('.ps-hint', c).textContent = kind === 'app' ? 'Android asks next. Choose one app there, then pick it.' : one ? 'Android asks you to confirm.' : 'Android asks you to confirm. Everything on your screen is shared.';
      };
      const done = v => { m.classList.remove('show'); setTimeout(() => m.remove(), 220); closing = null; res(v); };
      closing = () => done(null);
      $('[data-s]', c).checked = S.audio !== false;
      $$('.ps-i', c).forEach(b => b.addEventListener('click', () => { kind = b.dataset.k; paint(); }));
      $('[data-x]', c).addEventListener('click', () => done(null));
      m.addEventListener('pointerdown', e => { if (e.target === m) done(null); });
      $('[data-go]', c).addEventListener('click', () => { S.audio = $('[data-s]', c).checked; if (api) { api.setting('audio', S.audio); api.sync(); } store.set('beam.kind', kind); choice = { kind }; dropped = false; config(); paint(); done({ kind, name: kind === 'app' ? 'One app' : 'Your screen', sound: S.audio ? 'pc' : 'none' }); });
      paint();
      m.appendChild(c); document.body.appendChild(m); void m.offsetWidth; m.classList.add('show');
    });
  }
  let closing = null;

  // ---------------------------------------------------------------- the bubble
  const B = Object.assign({ bubble: true, rx: true, chat: true, names: true, calm: false }, store.get('beam.bubble', {}));
  let dropped = false; // thrown on the cross: gone until the next time you share
  const small = d => ({ id: d.id, e: d.e || '', img: d.img || '', c: d.c || '', fx: d.fx || '' });
  function config() {
    store.set('beam.bubble', B);
    const first = SOC.Recent.list(8).map(id => SOC.Reactions.get(id)).filter(Boolean), all = first.concat(SOC.Reactions.builtins.filter(d => !first.includes(d)));
    cast('config', Object.assign({ side: SOC.Look.side, size: SOC.Look.size, quick: all.slice(0, 14).map(small) }, B, { bubble: B.bubble && !dropped }));
  }
  const painters = [];
  const paint = () => painters.forEach(f => f());
  function toggle(title, sub, key) {
    const r = h('label', 'toggle-row'), a = h('div'), l = h('span', 'switch'), i = h('input');
    a.append(h('div', 't-title', title), h('div', 't-sub', sub));
    i.type = 'checkbox';
    i.addEventListener('change', () => { B[key] = i.checked; if (key === 'bubble') dropped = false; config(); paint(); });
    l.append(i, h('span')); r.append(a, l);
    painters.push(() => { i.checked = !!B[key] && !(key === 'bubble' && dropped); });
    return r;
  }
  const askBubble = (allow, then) => () => call('perms').then(p => { if (then) then(p); if (!p.overlay && B.bubble) api.toast('Allow Beam over other apps to get the bubble', 'warn', 8000, { label: 'Allow', fn: allow }); }).catch(() => {});
  function bubbleCard() {
    const c = h('section', 'card bb'), need = h('div', 'toggle-row need'), nb = h('button', 'btn btn-primary btn-sm', 'Allow'), nt = h('div');
    nt.append(h('div', 't-title', 'Allow Beam over other apps'), h('div', 't-sub', 'Pick Beam in the list Android opens'));
    nb.type = 'button'; need.append(nt, nb); need.hidden = true;
    const allow = async () => { need.hidden = !!(await call('ask', { what: 'overlay' })); };
    nb.addEventListener('click', allow);
    // Android allows the bubble by itself while you share. Only if this phone doesn't, ask.
    needed = askBubble(allow, p => { need.hidden = !!p.overlay; });
    const how = h('div', 'bb-how');
    how.innerHTML = '<div class="bb-pic"><i></i><b>❤️</b><b>😂</b><b>🔥</b></div><div><b>Tap</b> for chat, mic and pause.<br><b>Hold</b>, slide to a reaction and let go.<br><b>Drag</b> it anywhere, or down to the cross to hide it.</div>';
    c.append(how, need, toggle('Show the bubble', 'While you share, over any app', 'bubble'), toggle('Show new messages', 'Next to the bubble', 'chat'), toggle('Show reactions', 'They float up the edge you choose', 'rx'), toggle('Show names', 'Who sent each reaction', 'names'), toggle('Calm reactions', 'Just the emoji, no confetti', 'calm'));
    c.append($('#hostLook'));
    paint();
    return c;
  }
  // Reactions, chat and voices while you're looking at another app
  // One of each kind, with how many and whether one is yours: that's all the bubble needs to draw them
  const groups = rx => {
    const m = new Map();
    (rx || []).forEach(r => { const d = SOC.Reactions.get(r.e); if (!d) return; if (!m.has(r.e)) m.set(r.e, Object.assign(small(d), { n: 0, own: false })); const g = m.get(r.e); g.n++; if (r.f === 'host') g.own = true; });
    return [...m.values()];
  };
  const GO = ['state', 'people', 'chat', 'mrx', 'mseen', 'react', 'levels', 'ink', 'join', 'leave', 'ask', 'knock', 'closing', 'poll'];
  let quietLevels = true, needed = null, sharing = false;
  function tell(name, d) {
    if (name === 'awake') { cast('awake', { on: !!d }); return; }
    if (viewer && name === 'state') { // while you watch, the bubble only cares about your own screen
      const m = d && d.mine;
      watch(d);
      if (!m || (!m.live && !sharing)) return;
      if (m.live && !sharing && needed) needed();
      sharing = m.live; d = m;
    }
    if (!GO.includes(name)) return;
    if (name === 'levels') { const none = !Object.keys(d || {}).length; if (none && quietLevels) return; quietLevels = none; }
    if (name === 'mrx') { const e = SOC.Reactions.get(d.by.e); cast('ev', { name, data: { id: d.id, rx: groups(d.rx), mine: !!d.mine, n: d.by.n, e: (e && e.e) || '', text: d.text } }); return; }
    cast('ev', { name, data: name === 'react' ? { name: d.name, self: !!d.self, def: small(d.def) } : d });
  }

  // ---------------------------------------------------------------- watching
  const V = Object.assign({ pip: true, listen: true }, store.get('beam.watch', {}));
  let last = null;
  function watch(d) {
    if (d) last = d;
    if (!last) return;
    const all = !!(last.mine && last.mine.live && choice && choice.kind === 'screen'); // the small window would be in your own picture
    cast('watch', Object.assign({}, last, V, { mine: null, pip: V.pip && !all }));
    if (last.joined) { const q = new URLSearchParams(location.search); if (q.get('w')) recent.add({ w: q.get('w'), n: last.host || q.get('n') || '', srv: q.get('srv') || '' }); }
  }
  on.pip = m => { document.documentElement.classList.toggle('in-pip', m.on); if (api && api.mini) api.mini(m.on); };

  // ---------------------------------------------------------------- saving and sharing
  async function save(blob, name) {
    const id = SOC.rid(8), mime = (blob.type || 'image/jpeg').split(';')[0], step = 393216; // a multiple of 3, so the pieces fit together
    const b64 = b => new Promise((res, rej) => { const f = new FileReader(); f.onload = () => res(String(f.result).split(',')[1] || ''); f.onerror = () => rej(f.error); f.readAsDataURL(b); });
    try {
      await call('save', { op: 'begin', id, name, mime });
      for (let i = 0; i < blob.size; i += step) await call('save', { op: 'part', id, d: await b64(blob.slice(i, i + step)) });
      const uri = await call('save', { op: 'end', id });
      if (api) api.toast('Saved to your gallery', 'ok', 5000, uri ? { label: 'Share', fn: () => call('share', { uri, mime }).catch(() => {}) } : undefined);
    } catch (e) { if (api) api.toast("Couldn't save that", 'bad'); }
  }
  // The browser's share sheet doesn't exist inside an app: use Android's
  navigator.share = o => call('share', { t: [o.text, o.url].filter(Boolean).join(' ') });
  try { Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText: t => call('copy', { t }), readText: () => call('paste') } }); } catch (e) { /* noop */ }

  window.beamBack = () => {
    if (closing) { closing(); return true; }
    const m = $('.modal.show [data-x], .modal.show .icon-btn');
    if (m) { m.click(); return true; }
    return !!(api && api.back && api.back());
  };
  const home = () => cast('home');

  window.BeamNative = {
    kind: 'android', device: info.model, link: 'https://chintanart.in/EXP/Beam/',
    PC: NativePC, capture, pick, save, on: tell,
    buzz: p => cast('vibrate', { p }), quit: () => cast('quit'),
    speaker: () => call('output').then(ok => { if (!ok && api) api.toast('Use the volume buttons to choose where sound comes out', '', 4000); }).catch(() => {}),
    /** This phone's screen, only while Beam shows someone's picture. null: back to what the phone does */
    light: Object.assign(v => cast('light', { v: v == null ? -1 : v }), { get: () => call('lightNow') }),
    fullscreen: (v, w, ht) => cast('fs', { on: !!v, w: w || 16, h: ht || 9 }),
    host(a) {
      api = a;
      const right = $('.topbar-right'), b = h('button', 'icon-btn'), pic = $('#previewEmpty p');
      b.type = 'button'; b.setAttribute('aria-label', 'Home'); b.innerHTML = svg('<path d="M4 11l8-7 8 7v8a1.5 1.5 0 0 1-1.5 1.5H15v-6H9v6H5.5A1.5 1.5 0 0 1 4 19z"/>');
      b.addEventListener('click', () => { if (last && last.live) a.toast('Stop sharing first', 'warn'); else home(); });
      right.append(b);
      if (pic) pic.textContent = 'Share one app or the whole screen, with sound. A small bubble keeps reactions, chat and your mic at hand.';
      const t = $('input[data-key="audio"]'), sub = t && t.closest('.toggle-row').querySelector('.t-sub');
      if (sub) sub.textContent = 'Videos, games and music on this phone';
      a.section('bubble', 'Bubble', '<circle cx="9.5" cy="14" r="5.5"/><circle cx="18" cy="6.5" r="2.2"/><path d="M19.5 13.5h.01M14 4h.01"/>', 'voice').append(bubbleCard());
      // A relay setup link can be pasted here instead of typing the login
      const rel = $('#relayState'), rp = h('button', 'btn btn-ghost btn-sm relay-paste', 'Paste setup link');
      rp.type = 'button';
      rp.addEventListener('click', async () => { const x = /[#&]turn=([A-Za-z0-9_-]{8,4000})/.exec(await call('paste')); if (x) location.hash = 'turn=' + x[1]; else a.toast('Copy the setup link first, then tap this again', 'warn', 3600); });
      if (rel) rel.after(rp);
      SOC.Reactions.on(config); config();
      a.people(); a.state();
    },
    viewer(a) {
      api = a;
      SOC.Reactions.on(config); config();
      needed = askBubble(() => call('ask', { what: 'overlay' }));
      const sheet = $('#toolsSheet');
      [['pip', 'Small window', 'Keeps playing in a corner when you leave Beam'], ['listen', 'Keep listening', 'Sound goes on with the screen off']].forEach(([k, title, text]) => {
        const r = h('label', 'toggle-row'), d = h('div'), l = h('span', 'switch'), i = h('input');
        d.append(h('div', 't-title', title), h('div', 't-sub', text));
        i.type = 'checkbox'; i.checked = V[k];
        i.addEventListener('change', () => { V[k] = i.checked; store.set('beam.watch', V); watch(); });
        l.append(i, h('span')); r.append(d, l);
        sheet.appendChild(r);
      });
    }
  };
  const baseTell = window.BeamNative.on;
  window.BeamNative.on = (name, d) => { if (!viewer && name === 'state') { const now = d.live && !(last && last.live); last = d; if (now && needed) needed(); } baseTell(name, d); };

  // From the bubble and the notification
  on.do = l => {
    const [name, ...a] = l;
    if (name === 'bubble') { dropped = !a[0]; config(); paint(); return; }
    if (name === 'leave') { home(); return; }
    if (api && ['react', 'say', 'mrx', 'seen', 'typing', 'mic', 'stop', 'pause'].includes(name)) api[name](...a);
  };
})();
