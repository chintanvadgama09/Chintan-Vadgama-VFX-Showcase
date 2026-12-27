/* ==========================================================================
   Beam · peer-to-peer screen sharing (host on PC, viewer on phone)
   Signaling: PeerJS (free public server by default). Media: WebRTC P2P,
   one link per viewer (link.js). Voice: voice.js. Drawing, polls, countdown and
   ambient light: party.js. Snapshots: snap.js. Zoom: zoom.js. Guests who share
   their screen too: screens.js.
   ========================================================================== */
'use strict';
(function () {
  // ---------------------------------------------------------------- utils
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));
  const params = new URLSearchParams(location.search);
  const ROOM_PREFIX = 'beam-';
  const room = (params.get('w') || '').trim().toLowerCase().replace(/[^a-z0-9]/g, '').slice(0, 32);
  // ?lab → solo test player (hidden test mode, nothing is sent anywhere)
  const LAB = params.has('lab');
  const MODE = room || LAB ? 'viewer' : 'host';
  const SOC = window.BeamSocial, LINK = window.BeamLink, VOICE = window.BeamVoice, PARTY = window.BeamParty, SNAP = window.BeamSnap, SOUND = window.BeamSound, ZOOM = window.BeamZoom, SCREENS = window.BeamScreens, TIMER = window.BeamTimer, MSGS = window.BeamMsgs, LEVELS = window.BeamLevels;
  const HOST = 'host'; // whose screen: this, or a guest's id
  const VERSION = 2; // both sides must speak the same link protocol
  // Set by the Beam apps for Windows and Android before this file loads. Null on the website.
  const NATIVE = window.BeamNative || null;
  const tell = (ev, d) => { if (NATIVE && NATIVE.on) { try { NATIVE.on(ev, d); } catch (e) { console.warn('[beam] app', e); } } };
  const NET_ERRORS = ['network', 'server-error', 'socket-error', 'socket-closed'];

  const DEFAULT_ICE = [
    { urls: ['stun:stun.l.google.com:19302', 'stun:stun1.l.google.com:19302'] },
    { urls: 'stun:stun.cloudflare.com:3478' }
  ];

  // 5 quick profiles, quality → speed
  const PROFILES = [
    { id: 'ultra',    icon: '💎', name: 'Ultra',    tag: 'Max quality',  q: 5, resolution: '1440', fps: 60, videoBitrate: 16000, codec: 'VP9',  degradation: 'maintain-resolution', audioBitrate: 256 },
    { id: 'high',     icon: '✨', name: 'High',     tag: 'Movies',       q: 4, resolution: '1080', fps: 60, videoBitrate: 8000,  codec: 'H264', degradation: 'balanced',            audioBitrate: 192 },
    { id: 'balanced', icon: '⚖️', name: 'Balanced', tag: 'Everyday',     q: 3, resolution: '1080', fps: 30, videoBitrate: 4500,  codec: 'H264', degradation: 'balanced',            audioBitrate: 160 },
    { id: 'smooth',   icon: '🌊', name: 'Smooth',   tag: 'Weak Wi-Fi',   q: 2, resolution: '720',  fps: 30, videoBitrate: 2200,  codec: 'H264', degradation: 'maintain-framerate',  audioBitrate: 128 },
    { id: 'speed',    icon: '⚡', name: 'Speed',    tag: 'Mobile data',  q: 1, resolution: '540',  fps: 30, videoBitrate: 900,   codec: 'VP8',  degradation: 'maintain-framerate',  audioBitrate: 96 }
  ];
  const PROFILE_KEYS = ['resolution', 'fps', 'videoBitrate', 'codec', 'degradation', 'audioBitrate'];

  const DEFAULTS = Object.assign({
    profile: 'high', contentHint: 'motion', audio: true, stereo: true, duck: true, countIn: true, ambient: true, guests: true, lock: false,
    hostName: '', turnApi: '', turnUrl: '', turnUser: '', turnPass: '', forceRelay: false, signal: ''
  }, pick(PROFILES[1], PROFILE_KEYS));

  function pick(o, keys) { const r = {}; keys.forEach(k => { r[k] = o[k]; }); return r; }

  const store = {
    get(k, d) { try { const v = localStorage.getItem(k); return v ? JSON.parse(v) : d; } catch (e) { return d; } },
    set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) { /* private mode */ } }
  };

  function randId(n = 10) {
    const a = 'abcdefghjkmnpqrstuvwxyz23456789';
    const b = new Uint8Array(n);
    crypto.getRandomValues(b);
    return Array.from(b, x => a[x % a.length]).join('');
  }

  function toast(msg, kind = '', ms = 3200, action) {
    const box = $('#toasts');
    const t = document.createElement('div');
    t.className = 'toast ' + kind;
    t.textContent = msg;
    if (action) {
      const b = document.createElement('button');
      b.className = 'btn btn-primary btn-sm';
      b.textContent = action.label;
      b.addEventListener('click', () => { t.remove(); action.fn(); });
      t.appendChild(b);
    }
    box.appendChild(t);
    while (box.children.length > 3) box.firstChild.remove();
    setTimeout(() => { t.classList.add('out'); setTimeout(() => t.remove(), 260); }, ms);
    return t;
  }
  /** An offer that no longer makes sense */
  const drop = t => { if (t) t.remove(); return null; };

  function fmtRate(kbps) {
    if (kbps == null || isNaN(kbps)) return '–';
    if (kbps >= 1000) return (kbps / 1000).toFixed(kbps >= 10000 ? 0 : 1) + ' Mbps';
    return Math.round(kbps) + ' kbps';
  }
  function resLabel(r) { return r === 'source' ? 'Source' : r + 'p'; }
  function shortRes(w, h) { return (w && h) ? Math.min(w, h) + 'p' : '–'; }

  function setPill(elm, kind, text) {
    elm.className = 'pill ' + (kind || 'pill-muted');
    elm.querySelector('span').textContent = text;
  }

  // Per-sender rate limit for relayed reactions / chat (protects everyone from spam)
  function rateOk(bucket, max, windowMs) {
    const now = Date.now();
    while (bucket.length && now - bucket[0] > windowMs) bucket.shift();
    if (bucket.length >= max) return false;
    bucket.push(now);
    return true;
  }



  // ----------------------------------------------------------- signaling cfg
  function parseSignal(str) {
    if (!str || !str.trim()) return null;
    try {
      const raw = str.trim();
      const u = new URL(raw.includes('://') ? raw : 'https://' + raw);
      return {
        host: u.hostname,
        port: Number(u.port) || (u.protocol === 'https:' ? 443 : 80),
        secure: u.protocol === 'https:',
        path: u.pathname || '/'
      };
    } catch (e) { return null; }
  }

  function peerOpts(signalStr, iceServers, relayOnly) {
    const o = {
      debug: 0,
      config: { iceServers, iceCandidatePoolSize: 2, bundlePolicy: 'max-bundle' }
    };
    if (relayOnly) o.config.iceTransportPolicy = 'relay';
    const s = parseSignal(signalStr);
    if (s) Object.assign(o, s);
    return o;
  }

  // ------------------------------------------------------------- SDP tuning
  function sdpSection(L, kind, nth = 0) {
    const s = L.findIndex(l => l.startsWith('m=' + kind) && nth-- === 0);
    if (s < 0) return null;
    let e = L.findIndex((l, i) => i > s && l.startsWith('m='));
    if (e < 0) e = L.length;
    return [s, e];
  }

  function scanCodecs(L, s, e) {
    const map = {}, fmtp = {}, apt = {};
    for (let i = s + 1; i < e; i++) {
      let m = /^a=rtpmap:(\d+) ([^/]+)\//.exec(L[i]);
      if (m) map[m[1]] = m[2].toUpperCase();
      m = /^a=fmtp:(\d+) (.*)$/.exec(L[i]);
      if (m) {
        fmtp[m[1]] = m[2];
        const a = /(?:^|;)\s*apt=(\d+)/.exec(m[2]);
        if (a) apt[m[1]] = a[1];
      }
    }
    return { map, fmtp, apt };
  }

  // Move the chosen codec (and its RTX) to the front. Nothing is removed,
  // so if the other side can't do it, negotiation falls back gracefully.
  function preferCodec(sdp, codec) {
    if (!codec || codec === 'auto') return sdp;
    const L = sdp.split('\r\n');
    const sec = sdpSection(L, 'video');
    if (!sec) return sdp;
    const [s, e] = sec;
    const { map, fmtp, apt } = scanCodecs(L, s, e);
    const parts = L[s].split(' ');
    const head = parts.slice(0, 3), pts = parts.slice(3);
    const want = codec.toUpperCase();
    const pref = pts.filter(pt => map[pt] === want);
    if (!pref.length) return sdp;
    if (want === 'H264') {
      // constrained-baseline + packetization-mode=1 decodes in hardware everywhere
      const score = pt => { const f = fmtp[pt] || ''; return (/packetization-mode=1/.test(f) ? 2 : 0) + (/profile-level-id=42e0/i.test(f) ? 1 : 0); };
      pref.sort((a, b) => score(b) - score(a));
    } else if (want === 'VP9') {
      const score = pt => (/profile-id=([13])/.test(fmtp[pt] || '') ? 0 : 1);
      pref.sort((a, b) => score(b) - score(a));
    }
    const front = [];
    pref.forEach(pt => { front.push(pt); pts.forEach(r => { if (apt[r] === pt) front.push(r); }); });
    const rest = pts.filter(pt => !front.includes(pt));
    L[s] = head.concat(front, rest).join(' ');
    return L.join('\r\n');
  }

  // The link always carries audio in this order
  const MOVIE = 0, TALK = 1;
  function tuneOpus(sdp, nth, edit, ptime) {
    const L = sdp.split('\r\n');
    const sec = sdpSection(L, 'audio', nth);
    if (!sec) return sdp;
    const [s, e] = sec;
    let pt = null, rtpIdx = -1;
    for (let i = s + 1; i < e; i++) {
      const m = /^a=rtpmap:(\d+) opus\/48000/i.exec(L[i]);
      if (m) { pt = m[1]; rtpIdx = i; break; }
    }
    if (!pt) return sdp;
    const prefix = 'a=fmtp:' + pt + ' ';
    let fIdx = -1;
    for (let i = s + 1; i < e; i++) if (L[i].startsWith(prefix)) { fIdx = i; break; }
    const kv = new Map();
    if (fIdx >= 0) L[fIdx].slice(prefix.length).split(';').forEach(p => { const [k, v] = p.split('='); if (k && k.trim()) kv.set(k.trim(), v === undefined ? null : v.trim()); });
    edit(kv);
    const line = prefix + Array.from(kv, ([k, v]) => (v === null ? k : k + '=' + v)).join(';');
    if (fIdx >= 0) L[fIdx] = line; else L.splice(rtpIdx + 1, 0, line);
    if (ptime) {
      const at = L.findIndex((l, i) => i > s && i < e && l.startsWith('a=ptime:'));
      if (at >= 0) L[at] = 'a=ptime:' + ptime; else L.splice(rtpIdx + 1, 0, 'a=ptime:' + ptime);
    }
    return L.join('\r\n');
  }
  // Movie sound: full-band, high ceiling (the real cap is set via setParameters), stereo, error correction
  const movieOpus = stereo => kv => {
    kv.set('useinbandfec', '1'); kv.set('maxaveragebitrate', '510000');
    if (stereo) { kv.set('stereo', '1'); kv.set('sprop-stereo', '1'); } else { kv.delete('stereo'); kv.delete('sprop-stereo'); }
  };
  // Voices: mono, near-silent on the wire when nobody talks, and half-size packets for less delay
  const voiceOpus = kv => {
    kv.set('useinbandfec', '1'); kv.set('usedtx', '1'); kv.set('minptime', '10'); kv.set('maxaveragebitrate', '64000');
    kv.delete('stereo'); kv.delete('sprop-stereo');
  };

  // Start the encoder near the target instead of ramping up from ~300 kbps.
  function startBitrate(sdp, kbps) {
    if (!kbps) return sdp;
    const L = sdp.split('\r\n');
    const sec = sdpSection(L, 'video');
    if (!sec) return sdp;
    const [s, e] = sec;
    const { map, fmtp } = scanCodecs(L, s, e);
    const media = ['VP8', 'VP9', 'H264', 'AV1', 'H265'];
    const out = [];
    L.forEach((line, i) => {
      if (i > s && i < e) {
        let m = /^a=fmtp:(\d+) (.*)$/.exec(line);
        if (m && media.includes(map[m[1]]) && !/x-google-start-bitrate/.test(line)) {
          out.push(line + ';x-google-start-bitrate=' + kbps);
          return;
        }
        out.push(line);
        m = /^a=rtpmap:(\d+) /.exec(line);
        if (m && media.includes(map[m[1]]) && fmtp[m[1]] === undefined) out.push('a=fmtp:' + m[1] + ' x-google-start-bitrate=' + kbps);
        return;
      }
      out.push(line);
    });
    return out.join('\r\n');
  }

  function mungeSdp(sdp, o) {
    try {
      let s = preferCodec(sdp, o.codec);
      s = tuneOpus(s, MOVIE, movieOpus(o.stereo !== false));
      s = tuneOpus(s, TALK, voiceOpus, 10);
      s = startBitrate(s, o.sb);
      return s;
    } catch (err) {
      console.warn('[beam] SDP tune skipped:', err);
      return sdp;
    }
  }

  // ------------------------------------------------------------------ stats
  // Average of a running total over the last interval, in ms per item
  function perItem(o, prev, key, total, count) {
    o[key + 'T'] = total; o[key + 'N'] = count;
    if (total == null || count == null || !prev || prev[key + 'N'] == null) return null;
    const n = count - prev[key + 'N'];
    return n > 0 ? Math.max(0, (total - prev[key + 'T']) / n * 1000) : null;
  }
  async function readStats(pc, dir, prev, mids) {
    const r = await pc.getStats();
    const rtpType = dir === 'out' ? 'outbound-rtp' : 'inbound-rtp';
    let v = null, a = null, pair = null, transport = null;
    r.forEach(s => {
      if (s.type === rtpType) {
        const kind = s.kind || s.mediaType;
        if (kind === 'video') { if (!v || (s.bytesSent || s.bytesReceived || 0) > (v.bytesSent || v.bytesReceived || 0)) v = s; }
        else if (kind === 'audio' && (!mids || s.mid == null || s.mid === mids.audio)) a = s;
      } else if (s.type === 'transport' && s.selectedCandidatePairId) transport = s;
      else if (s.type === 'candidate-pair' && (s.selected || (s.nominated && s.state === 'succeeded'))) {
        if (!pair || (s.bytesReceived + s.bytesSent) > (pair.bytesReceived + pair.bytesSent)) pair = s;
      }
    });
    if (transport) pair = r.get(transport.selectedCandidatePairId) || pair;
    const now = performance.now();
    const o = { ts: now };
    const dt = prev ? now - prev.ts : 0;
    if (v) {
      const bytes = dir === 'out' ? v.bytesSent : v.bytesReceived;
      o.vBytes = bytes;
      o.kbps = prev && prev.vBytes != null && dt > 0 ? Math.max(0, (bytes - prev.vBytes) * 8 / dt) : null;
      o.w = v.frameWidth; o.h = v.frameHeight;
      o.fps = v.framesPerSecond != null ? Math.round(v.framesPerSecond) : null;
      const c = v.codecId && r.get(v.codecId);
      o.codec = c && c.mimeType ? c.mimeType.split('/')[1] : null;
      o.qlr = v.qualityLimitationReason;
      if (dir === 'out') {
        const enc = perItem(o, prev, 'enc', v.totalEncodeTime, v.framesEncoded), pace = perItem(o, prev, 'pace', v.totalPacketSendDelay, v.packetsSent);
        o.sendMs = enc == null ? (prev ? prev.sendMs : null) : enc + (pace || 0);
      }
      if (dir === 'in') {
        o.lost = v.packetsLost || 0; o.recv = v.packetsReceived || 0;
        const dl = prev && prev.lost != null ? o.lost - prev.lost : 0;
        const dr = prev && prev.recv != null ? o.recv - prev.recv : 0;
        o.loss = dl + dr > 0 ? Math.max(0, dl) / (dl + dr) * 100 : 0;
        o.jitter = v.jitter != null ? Math.round(v.jitter * 1000) : null;
        o.nackN = v.nackCount || 0;
        o.nacks = prev && prev.nackN != null ? Math.max(0, o.nackN - prev.nackN) : 0;
        o.freezeN = v.freezeCount || 0;
        o.freezes = prev && prev.freezeN != null ? Math.max(0, o.freezeN - prev.freezeN) : 0;
        // From the first packet of a frame to a decoded picture: waiting, repairs and decoding
        const all = perItem(o, prev, 'proc', v.totalProcessingDelay, v.framesDecoded);
        const jb = perItem(o, prev, 'jb', v.jitterBufferDelay, v.jitterBufferEmittedCount), dec = perItem(o, prev, 'dec', v.totalDecodeTime, v.framesDecoded);
        o.playMs = all != null ? all : jb != null ? jb + (dec || 0) : null;
      }
    }
    if (a) {
      const bytes = dir === 'out' ? a.bytesSent : a.bytesReceived;
      o.aBytes = bytes;
      o.akbps = prev && prev.aBytes != null && dt > 0 ? Math.max(0, (bytes - prev.aBytes) * 8 / dt) : null;
      if (dir === 'in') o.soundMs = perItem(o, prev, 'ajb', a.jitterBufferDelay, a.jitterBufferEmittedCount);
    }
    if (pair) {
      o.rtt = pair.currentRoundTripTime != null ? Math.round(pair.currentRoundTripTime * 1000) : null;
      const lc = r.get(pair.localCandidateId), rc = r.get(pair.remoteCandidateId);
      o.relay = !!((lc && lc.candidateType === 'relay') || (rc && rc.candidateType === 'relay'));
      o.path = o.relay ? 'Relay' : 'Direct';
    }
    return o;
  }

  function pcState(pc) {
    if (!pc) return 'closed';
    if (pc.connectionState) return pc.connectionState;
    const i = pc.iceConnectionState;
    return i === 'completed' ? 'connected' : i === 'checking' ? 'connecting' : i;
  }

  // ---------------------------------------------------- snapshots
  async function snap(video, ink, shelf, stage) {
    const blob = await SNAP.take(video, ink && ink.stamp);
    if (!blob) { toast('Nothing on screen yet', '', 1600); return; }
    SNAP.flash(stage);
    shelf.show(blob);
  }
  // ==========================================================================
  //  HOST (PC)
  // ==========================================================================
  function Host() {
    $('#host').hidden = false;
    document.body.classList.add('mode-host');

    const S = Object.assign({}, DEFAULTS, store.get('beam.settings', {}));
    if (params.get('srv')) S.signal = params.get('srv');
    const save = () => store.set('beam.settings', S);

    let roomId = store.get('beam.room', null);
    if (!roomId || !/^[a-z0-9]{6,32}$/.test(roomId)) { roomId = randId(); store.set('beam.room', roomId); }

    const st = {
      peer: null, retryTimer: null, retryN: 0, idRetries: 0, everOpen: false,
      viewers: new Map(), seq: 0,
      display: null, video: null, sysAudio: null,
      ctx: null, dest: null, mixTrack: null, sysGain: null, sysSrc: null, talking: false,
      paused: false, previewOn: true, lastScale: 1, turnIce: [], statsTimer: null, recallTimer: null, titleTimer: null,
      chat: [], pip: null, leaving: new Map(), limbo: new Map(), still: '', poll: null, ready: null
    };
    const wire = SOC.Wire();

    const el = {
      pill: $('#signalPill'), preview: $('#preview'), empty: $('#previewEmpty'), paused: $('#previewPaused'),
      hiddenNote: $('#previewHiddenNote'), live: $('#liveBadge'), chip: $('#sendStats'), bar: $('#stageBar'),
      start: $('#startBtn'), change: $('#changeSrcBtn'), pause: $('#pauseBtn'), stop: $('#stopBtn'),
      togglePrev: $('#togglePreviewBtn'), link: $('#shareLink'), copy: $('#copyBtn'), wa: $('#waBtn'),
      share: $('#nativeShareBtn'), qrBtn: $('#qrBtn'), qr: $('#qrBox'), newLink: $('#newLinkBtn'),
      profiles: $('#profiles'), customTag: $('#customTag'), list: $('#viewerList'), empty2: $('#viewerEmpty'),
      count: $('#viewerCount'), reactLayer: $('#hostReactions'), stage: $('#previewWrap'), mic: $('#hostMic'),
      draw: $('#hostDraw'), snap: $('#hostSnap'), go: $('#goBtn'), side: $('#side')
    };

    // ---------- tabs, the chat at the side
    const root = $('#host'), narrow = matchMedia('(max-width: 859px)');
    let tab = 'share', sec = 'stream', unread = 0;
    /** Is the chat in front of you right now? */
    const chatShown = () => !!st.pip || (narrow.matches ? tab === 'room' : tab !== 'settings' && !root.classList.contains('side-off'));
    function renderUnread() {
      if (chatShown()) unread = 0;
      const t = unread > 9 ? '9+' : String(unread);
      [$('#chatBadgeH'), $('#roomBadge')].forEach(b => { b.hidden = !unread; b.textContent = t; });
      const open = chatShown() && !st.pip;
      $('#hostChatBtn').classList.toggle('on', open);
      if (open && unread === 0) floats.clear();
    }
    function go(to, part) {
      if (part) {
        sec = part;
        $$('.set-tab').forEach(b => b.classList.toggle('on', b.dataset.sec === part));
        $$('.set-sec').forEach(b => b.classList.toggle('on', b.dataset.sec === part));
        $('#setBody').scrollTop = 0;
        const on = $('.set-tab.on');
        if (on && on.parentNode.scrollWidth > on.parentNode.clientWidth) on.parentNode.scrollTo({ left: on.offsetLeft - 60, behavior: 'smooth' });
      }
      if (to !== tab) {
        tab = to;
        root.dataset.tab = to;
        $$('.tab').forEach(b => { const on = b.dataset.go === to; b.classList.toggle('on', on); b.setAttribute('aria-selected', String(on)); });
        if (to !== 'share' && ink.on) ink.set(false);
        picker.close();
        if (chatShown()) setTimeout(() => chat.toEnd(), 40);
      }
      renderUnread();
    }
    function fold(off) {
      root.classList.toggle('side-off', off);
      store.set('beam.sideOff', off);
      if (!off) setTimeout(() => chat.toEnd(), 40);
      renderUnread();
    }
    /** Bring the chat (or a poll) into view, wherever you are */
    function showSide(type) {
      if (st.pip) return;
      if (narrow.matches || tab === 'settings') go('room');
      if (root.classList.contains('side-off')) fold(false);
      if (type) chat.input.focus();
    }
    function toggleChat() { if (chatShown() && !narrow.matches) fold(true); else showSide(true); }
    root.classList.toggle('side-off', store.get('beam.sideOff', false) === true);
    $$('.tab').forEach(b => b.addEventListener('click', () => go(b.dataset.go)));
    $('#setNav').addEventListener('click', e => { const b = e.target.closest('.set-tab'); if (b) go('settings', b.dataset.sec); });
    $('#qualityBtn').addEventListener('click', () => go('settings', 'stream'));
    $('#sideFold').addEventListener('click', () => fold(true));
    $('#hostChatBtn').addEventListener('click', toggleChat);
    $('#roomMore').addEventListener('click', e => { const on = root.classList.toggle('more-open'); e.currentTarget.classList.toggle('active', on); });
    if (narrow.addEventListener) narrow.addEventListener('change', () => renderUnread());
    /** A group of its own in Settings (the apps add theirs here). after: the group it follows */
    function section(id, title, icon, after) {
      const b = document.createElement('button'), box = document.createElement('div'), at = q => $(`${q}[data-sec="${after || 'connection'}"]`);
      b.type = 'button'; b.className = 'set-tab'; b.dataset.sec = box.dataset.sec = id;
      b.innerHTML = SOC.svg(icon) + '<span></span>';
      b.querySelector('span').textContent = title;
      box.className = 'set-sec';
      at('.set-tab').after(b); at('.set-sec').after(box);
      return box;
    }
    // 1 2 3 for the tabs, C for the chat, D to draw
    window.addEventListener('keydown', e => {
      if (e.repeat || e.ctrlKey || e.metaKey || e.altKey || document.querySelector('.modal.show')) return;
      if (e.target.closest && e.target.closest('input:not([type=checkbox]):not([type=range]), textarea, select')) { if (e.key === 'Escape') e.target.blur(); return; }
      const to = { Digit1: 'share', Digit2: 'room', Digit3: 'settings' }[e.code];
      if (to) go(to);
      else if (e.code === 'KeyC') { e.preventDefault(); toggleChat(); }
      else if (e.code === 'KeyD' && (st.video || sel !== HOST)) toggleDraw();
    });

    // ---------- capability checks
    const canShare = SCREENS.canShare();
    if (!canShare) {
      el.empty.querySelector('h2').textContent = 'Open Beam on your computer';
      el.empty.querySelector('p').textContent = 'Screen sharing needs a desktop browser (Chrome, Edge or Firefox). To watch, open the invite link instead.';
      el.start.disabled = el.go.disabled = true;
    }
    if (!window.isSecureContext) toast('Beam needs HTTPS (GitHub Pages is fine) to share your screen.', 'bad', 8000);

    // Codec availability on this browser
    try {
      const caps = RTCRtpSender.getCapabilities && RTCRtpSender.getCapabilities('video');
      if (caps) {
        const have = new Set(caps.codecs.map(c => c.mimeType.split('/')[1].toUpperCase()));
        $$('#setCodec option').forEach(o => { if (o.value !== 'auto' && !have.has(o.value)) { o.disabled = true; o.textContent += ' (n/a)'; } });
        PROFILES.forEach(p => { if (!have.has(p.codec)) p.codec = have.has('H264') ? 'H264' : 'auto'; });
        if (S.codec !== 'auto' && !have.has(S.codec)) S.codec = 'auto';
      }
    } catch (e) { /* ignore */ }

    // ---------- profiles UI
    PROFILES.forEach(p => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'profile';
      b.dataset.id = p.id;
      const bars = [1, 2, 3, 4, 5].map(i => `<i class="${i <= p.q ? 'q' : ''}"></i>`).join('');
      b.innerHTML = `<span class="p-ico">${p.icon}</span>
        <span><div class="p-name">${p.name}</div>
        <div class="p-desc">${resLabel(p.resolution)} · ${p.fps}fps · ${fmtRate(p.videoBitrate)} · ${p.codec === 'H264' ? 'H.264' : p.codec}</div>
        <div class="meter">${bars}</div></span>
        <span class="p-tag">${p.tag}</span>`;
      b.addEventListener('click', () => applyProfile(p));
      el.profiles.appendChild(b);
    });

    function matchProfile() {
      const p = PROFILES.find(p => PROFILE_KEYS.every(k => String(p[k]) === String(S[k])));
      return p ? p.id : 'custom';
    }
    function renderProfiles() {
      S.profile = matchProfile();
      $$('.profile', el.profiles).forEach(b => b.classList.toggle('on', b.dataset.id === S.profile));
      el.customTag.hidden = S.profile !== 'custom';
      const p = PROFILES.find(x => x.id === S.profile);
      $('#qualityBtn span').textContent = `${p ? p.name : 'Custom'} · ${resLabel(S.resolution)} · ${S.fps} fps`;
    }

    function applyProfile(p) {
      const codecChanged = p.codec !== S.codec;
      Object.assign(S, pick(p, PROFILE_KEYS));
      save(); syncControls(); renderProfiles();
      applyCapture(); applyAllEncodings();
      if (codecChanged) scheduleRecall();
      toast(`${p.icon} ${p.name} profile`, 'ok', 1800);
    }

    // ---------- settings controls
    function syncControls() {
      $$('[data-key]').forEach(c => {
        const k = c.dataset.key, v = S[k];
        if (c.classList.contains('seg')) {
          $$('button', c).forEach(b => b.classList.toggle('on', String(b.dataset.v) === String(v)));
        } else if (c.type === 'checkbox') c.checked = !!v;
        else c.value = v == null ? '' : v;
      });
      const r = $('#setVbr');
      $('#vbrVal').textContent = fmtRate(S.videoBitrate);
      r.style.setProperty('--p', ((S.videoBitrate - r.min) / (r.max - r.min) * 100) + '%');
    }

    const NET_KEYS = ['turnApi', 'turnUrl', 'turnUser', 'turnPass', 'forceRelay', 'signal'];
    function onSetting(k, v) {
      const old = S[k];
      S[k] = v;
      save();
      if (PROFILE_KEYS.includes(k)) renderProfiles();
      switch (k) {
        case 'resolution': case 'fps': applyCapture(); applyAllEncodings(); break;
        case 'contentHint': applyCapture(); break;
        case 'videoBitrate': case 'degradation': case 'audioBitrate': applyAllEncodings(); break;
        case 'codec': case 'stereo': if (old !== v) scheduleRecall(); break;
        case 'audio':
          updateGains();
          if (v && st.display && !st.sysAudio) toast('This source has no audio. Click “Change source” and tick “Share audio”.', 'warn', 6000);
          break;
        case 'duck': updateGains(); break;
        case 'ambient': ambient.set(v); break;
        case 'lock': if (!v) [...knocks.keys()].forEach(admit); break;
        case 'guests': broadcast(hello()); if (!v) allGuests().forEach(g => { send(g, { type: 'share', on: false }); endShare(g); }); break;
        case 'hostName': renderLink(); broadcast(hello()); sendPeople(); break;
      }
      if (k === 'signal') renderLink();
      if (NET_KEYS.includes(k)) $('#applyNetBtn').classList.add('btn-primary');
    }

    $$('[data-key]').forEach(c => {
      const k = c.dataset.key, num = c.dataset.type === 'num';
      if (c.classList.contains('seg')) {
        $$('button', c).forEach(b => b.addEventListener('click', () => {
          const v = num ? Number(b.dataset.v) : b.dataset.v;
          $$('button', c).forEach(x => x.classList.toggle('on', x === b));
          onSetting(k, v);
        }));
      } else if (c.type === 'checkbox') {
        c.addEventListener('change', () => onSetting(k, c.checked));
      } else if (c.type === 'range') {
        c.addEventListener('input', () => {
          $('#vbrVal').textContent = fmtRate(Number(c.value));
          c.style.setProperty('--p', ((c.value - c.min) / (c.max - c.min) * 100) + '%');
        });
        c.addEventListener('change', () => onSetting(k, Number(c.value)));
      } else {
        const ev = c.tagName === 'SELECT' ? 'change' : 'change';
        c.addEventListener(ev, () => onSetting(k, num ? Number(c.value) : c.value.trim()));
      }
    });

    syncControls();
    renderProfiles();

    // ---------- ICE / TURN
    function validIce(urls) { return urls.filter(u => /^(stun|turns?):/i.test(u)); }
    function iceServers(quiet) {
      const list = DEFAULT_ICE.slice();
      const urls = validIce((S.turnUrl || '').split(',').map(s => s.trim()).filter(Boolean));
      if (urls.length) {
        const needsCreds = urls.some(u => /^turns?:/i.test(u));
        if (needsCreds && !(S.turnUser && S.turnPass)) { if (!quiet) toast('TURN needs a username and password, so it was skipped.', 'warn', 5000); }
        else list.push(needsCreds ? { urls, username: S.turnUser, credential: S.turnPass } : { urls });
      }
      return list.concat(st.turnIce);
    }
    async function fetchTurn() {
      st.turnIce = [];
      if (!S.turnApi) return;
      try {
        const res = await fetch(S.turnApi, { cache: 'no-store' });
        const j = await res.json();
        const arr = Array.isArray(j) ? j : (j.iceServers || j.ice_servers || []);
        st.turnIce = arr.filter(x => x && x.urls).map(x => {
          const urls = validIce([].concat(x.urls));
          return urls.length ? Object.assign({}, x, { urls }) : null;
        }).filter(Boolean);
        toast(st.turnIce.length ? 'TURN relay loaded ✓' : 'TURN API returned no servers', st.turnIce.length ? 'ok' : 'warn');
      } catch (e) {
        toast('Could not load TURN credentials from that URL', 'warn', 5000);
      }
    }

    const isTurn = s => [].concat(s.urls).some(u => /^turns?:/i.test(u));
    const hasRelay = () => iceServers(true).some(isTurn);
    const relayEl = $('#relayState');
    function relayState(kind, text) { relayEl.className = 'relay-state ' + kind; relayEl.querySelector('span').textContent = text; $('#relayTest').hidden = !hasRelay(); }
    // Really reserves an address on the relay, so "working" means it works
    function testRelay() {
      const servers = iceServers(true).filter(isTurn);
      if (!servers.length) { relayState('', 'No relay set up'); return Promise.resolve(false); }
      relayState('warn', 'Testing the relay…');
      const t0 = performance.now();
      return new Promise(res => {
        const pc = new RTCPeerConnection({ iceServers: servers, iceTransportPolicy: 'relay' });
        const done = ok => {
          clearTimeout(t); pc.onicecandidate = null; pc.close();
          relayState(ok ? 'ok' : 'bad', ok ? `Relay working · answered in ${Math.round(performance.now() - t0)} ms` : 'Relay didn\'t answer. Check the details, and turn off any VPN.');
          res(ok);
        };
        const t = setTimeout(() => done(false), 9000);
        pc.onicecandidate = e => { if (e.candidate && / typ relay /.test(e.candidate.candidate)) done(true); };
        pc.createDataChannel('t');
        pc.createOffer().then(o => pc.setLocalDescription(o)).catch(() => done(false));
      });
    }
    // Private setup link: …/#turn=<base64>. Everything after # stays in the browser, and it's
    // wiped from the address bar straight away. The login is kept in this browser only.
    function importTurn() {
      const m = /[#&]turn=([A-Za-z0-9_-]{8,4000})/.exec(location.hash);
      if (!m) return false;
      history.replaceState(null, '', location.pathname + location.search);
      let d = null;
      try { d = JSON.parse(atob(m[1].replace(/-/g, '+').replace(/_/g, '/'))); } catch (e) { /* handled below */ }
      const urls = d && typeof d.u === 'string' ? validIce(d.u.split(',').map(x => x.trim())) : [];
      if (!urls.length || !d.n || !d.p) { toast('That relay setup link is incomplete. Create it again.', 'bad', 6000); return false; }
      const next = { turnUrl: urls.join(', '), turnUser: String(d.n), turnPass: String(d.p) };
      if (S.turnUrl && S.turnUser && (S.turnUrl !== next.turnUrl || S.turnUser !== next.turnUser) &&
        !confirm('Replace the relay saved in this browser?\n\nOnly continue if you made this link yourself.')) return false;
      Object.assign(S, next);
      save(); syncControls();
      go('settings', 'connection');
      return true;
    }
    function relaySaved() {
      testRelay().then(ok => toast(ok ? '🛰️ Relay saved and working' : 'Relay saved, but it didn\'t answer the test', ok ? 'ok' : 'warn', 5000));
    }
    $('#relayTest').addEventListener('click', testRelay);
    window.addEventListener('hashchange', () => { if (importTurn()) { relaySaved(); restartNet(); } });

    // ---------- signaling peer
    function setSignal(kind, text) { setPill(el.pill, kind, text); }

    function createPeer() {
      clearTimeout(st.retryTimer);
      if (st.peer && !st.peer.destroyed) { try { st.peer.destroy(); } catch (e) { /* noop */ } }
      setSignal('warn', 'Connecting…');
      let p;
      try {
        p = new Peer(ROOM_PREFIX + roomId, peerOpts(S.signal, iceServers(true), S.forceRelay));
      } catch (e) {
        setSignal('bad', 'Setup error');
        toast('Could not start: ' + e.message, 'bad', 6000);
        return;
      }
      st.peer = p;
      p.on('open', () => {
        if (st.peer !== p) return;
        st.retryN = 0; st.idRetries = 0; st.everOpen = true;
        setSignal('ok', 'Online');
      });
      p.on('connection', conn => onConn(conn));
      p.on('call', call => { try { call.close(); } catch (e) { /* noop */ } });
      p.on('disconnected', () => {
        if (st.peer !== p || p.destroyed) return;
        setSignal('warn', navigator.onLine ? 'Reconnecting…' : 'Offline');
        scheduleRetry(p);
      });
      p.on('error', err => onPeerError(p, err));
    }

    function scheduleRetry(p, delay) {
      clearTimeout(st.retryTimer);
      const d = delay != null ? delay : Math.min(1000 * Math.pow(1.6, st.retryN++), 15000);
      st.retryTimer = setTimeout(() => {
        if (st.peer !== p) return;
        if (p.destroyed) createPeer();
        else if (p.disconnected) { try { p.reconnect(); } catch (e) { createPeer(); } }
      }, d);
    }

    function onPeerError(p, err) {
      if (st.peer !== p) return;
      const t = err && err.type;
      if (t === 'unavailable-id') {
        st.idRetries++;
        setSignal('warn', 'Reclaiming link…');
        if (!st.everOpen && st.idRetries > 8) {
          setSignal('bad', 'Link in use');
          toast('This link is open in another Beam tab. Close it, or click “New link”.', 'bad', 9000);
          return;
        }
        scheduleRetry(p, 2500);
        return;
      }
      if (NET_ERRORS.includes(t)) {
        setSignal('warn', navigator.onLine ? 'Reconnecting…' : 'Offline');
        scheduleRetry(p);
        return;
      }
      if (t === 'browser-incompatible') { setSignal('bad', 'Unsupported'); toast('This browser does not support WebRTC. Use Chrome or Edge.', 'bad', 8000); return; }
      if (t === 'ssl-unavailable' || t === 'invalid-key' || t === 'invalid-id') { setSignal('bad', 'Server error'); toast('Signaling server rejected the connection (' + t + ').', 'bad', 6000); return; }
      // peer-unavailable / webrtc / disconnected: connection-level, handled elsewhere
    }

    window.addEventListener('online', () => {
      const p = st.peer;
      if (p && (p.destroyed || p.disconnected)) scheduleRetry(p, 200);
    });

    // ---------- viewers
    function vname(v) { return v.name || `Viewer ${v.n}`; }
    function label(v) { return vname(v) + (v.device ? ` · ${v.device}` : ''); }
    function send(v, msg) { if (v.conn && v.conn.open) wire.send(v.conn, msg); }
    function broadcast(msg, except) { st.viewers.forEach(v => { if (v !== except) send(v, msg); }); }
    function hostName() { return S.hostName || 'Host'; }
    const media = v => v.screen || v.link; // the link that carries the picture
    function hello() { return { type: 'hello', v: VERSION, name: S.hostName || '', live: !!st.video, paused: st.paused, ms: 1, mx: 1, guests: S.guests }; }

    // A viewer reached us through signaling but the P2P link never opened:
    // almost always NAT / CGNAT / firewall, fixable only with a TURN relay.
    function warnStalled() {
      const now = Date.now();
      if (now - (st.lastStallWarn || 0) < 60000) return;
      st.lastStallWarn = now;
      const hasTurn = hasRelay();
      toast(hasTurn
        ? '⚠ A viewer found your link but could not connect, even with your TURN relay. Double-check the TURN details.'
        : '⚠ A viewer found your link, but your networks block a direct connection. A free TURN relay fixes that.', 'bad', 12000, { label: 'Open', fn: () => go('settings', 'connection') });
      flashTitle('⚠️');
    }

    const tries = new Map(), notices = PARTY.Notices(document.body);
    function onConn(conn) {
      // Only someone's latest attempt counts: an abandoned one never opens, even when they got in a moment later
      const from = (conn.metadata && conn.metadata.cid) || conn.peer;
      tries.set(from, conn);
      const stall = setTimeout(() => {
        const late = tries.get(from) !== conn;
        if (!late) tries.delete(from);
        if (!conn.open && !late && ![...st.viewers.values()].some(x => x.cid === from && x.conn.open)) warnStalled();
      }, 12000);
      conn.on('close', () => clearTimeout(stall));
      conn.on('open', () => {
        clearTimeout(stall);
        if (S.lock && !known.has(cidOf(conn)) && !st.viewers.has(conn.peer)) knock(conn); else letIn(conn);
      });
      conn.on('data', d => {
        const w = knocks.get(cidOf(conn));
        if (w && w.conn === conn) { const m = wire.recv(conn, d); if (m && w.said.length < 60) w.said.push(m); return; }
        const v = st.viewers.get(conn.peer);
        if (!v || v.conn !== conn) return;
        const m = wire.recv(conn, d);
        if (m) onViewerMsg(v, m);
      });
      conn.on('close', () => {
        const v = st.viewers.get(conn.peer), w = knocks.get(cidOf(conn));
        if (w && w.conn === conn) setTimeout(() => { if (knocks.get(w.cid) === w && w.conn === conn) { knocks.delete(w.cid); w.note.close(); } }, 6000); // they may be right back
        if (v && v.conn === conn) dropViewer(v, true);
      });
      conn.on('error', () => { /* close follows */ });
    }
    function cidOf(conn) { const c = (conn.metadata && conn.metadata.cid) || ''; return /^[a-z0-9]{6,16}$/.test(c) ? c : conn.peer; }

    // ---------- "Ask me before anyone joins": new people wait at the door
    const known = new Set(), knocks = new Map(); // who was let in before, and who is waiting now
    function knock(conn) {
      const cid = cidOf(conn), md = conn.metadata || {}, was = knocks.get(cid), name = SOC.cleanName(md.name) || 'Someone';
      wire.send(conn, { type: 'wait' });
      if (was) { const c = was.conn; was.conn = conn; was.said = []; try { c.close(); } catch (e) { /* noop */ } return; }
      if (knocks.size >= 8) { try { conn.close(); } catch (e) { /* noop */ } return; }
      const w = { cid, conn, said: [] };
      knocks.set(cid, w);
      w.note = notices.show({ kind: 'ask', name, title: `${name} wants to join`, sub: String(md.device || '').slice(0, 16), buttons: [['Let in', true, () => admit(cid)], ['Not now', false, () => refuse(cid)]] });
      SOUND.join();
      flashTitle('🔔');
      tell('knock', { name });
    }
    function admit(cid) {
      const w = knocks.get(cid);
      if (!w) return;
      knocks.delete(cid); known.add(cid); w.note.close();
      if (!w.conn.open) return; // they're reconnecting, and will get in by themselves
      letIn(w.conn);
      w.said.forEach(m => { const v = st.viewers.get(w.conn.peer); if (v) onViewerMsg(v, m); });
    }
    function refuse(cid) {
      const w = knocks.get(cid);
      if (!w) return;
      knocks.delete(cid);
      wire.send(w.conn, { type: 'kick', why: 'no' });
      setTimeout(() => { try { w.conn.close(); } catch (e) { /* noop */ } }, 300);
    }

    function letIn(conn) {
      known.add(cidOf(conn));
      let v = st.viewers.get(conn.peer);
      if (v && v.conn !== conn) { const oc = v.conn; v.conn = conn; try { oc.close(); } catch (e) { /* noop */ } }
      let fresh = false;
      if (!v) {
        const md = conn.metadata || {};
        const cid = cidOf(conn);
        // Same phone reconnecting (reload / network blip): retire the stale entry quietly
        const stale = [...st.viewers.values()].find(x => x.cid === cid), back = takeBack(cid, stale);
        if (stale) dropViewer(stale, false);
        v = {
          id: conn.peer, cid, n: stale ? stale.n : ++st.seq, device: String(md.device || '').slice(0, 16), name: SOC.cleanName(md.name),
          conn, v2: (md.v | 0) >= VERSION, link: null, screen: null, out: null, theirs: null, mic: false, blocked: false, fixes: 0, rxBucket: [], chatBucket: [], inkBucket: [], rtcBucket: [], thumbBucket: [],
          multi: !!md.ms, share: null, still: '', sees: HOST, via: false
        };
        Object.assign(v, back);
        st.viewers.set(conn.peer, v);
        setTimeout(readySounds, 400);
        const pendingLeave = st.leaving.get(cid);
        if (pendingLeave) { clearTimeout(pendingLeave); st.leaving.delete(cid); }
        fresh = !stale && !pendingLeave;
      }
      send(v, hello());
      const defs = SOC.Reactions.customs();
      defs.forEach(d => send(v, { type: 'rdefs', list: [d] })); // one by one: pictures and GIFs together would be too long
      if (st.chat.length) send(v, { type: 'history', list: log.since(60, v.cid) });
      if (fresh) {
        const n = st.viewers.size, big = SOUND.settings.big;
        SOUND.join();
        if (big) notices.join(vname(v), [v.device, n > 1 ? `${n} watching` : ''].filter(Boolean).join(' · ')); else toast(`👋 ${label(v)} joined`, 'ok');
        flashTitle('👋');
        sysMsg(`${vname(v)} joined`);
        tell('join', { name: vname(v), device: v.device, n, big });
        broadcast({ type: 'joined', n: vname(v) }, v);
      }
      sendRoom();
      renderViewers();
      ensureStatsLoop();
    }

    function onViewerMsg(v, d) {
      switch (d.type) {
        case 'join':
          // Repeat the live state: after a quick reload the first hello can get lost
          send(v, { type: 'state', live: !!st.video, paused: st.paused });
          if (v.share && !d.share) endShare(v); // their page started over
          if (v.multi) allStills().forEach(m => send(v, m));
          if (!d.has || !linkAlive(v)) openLink(v);
          if (st.poll) send(v, { type: 'poll', p: st.poll.view() });
          if (st.ready) sendReady();
          break;
        case 'rejoin': openLink(v); break;
        case 'rtc': if (typeof d.p === 'string') passRtc(v, d); else { const l = d.x ? v.screen : v.link; if (l) l.onMsg(d); } break;
        case 'share': onShare(v, d); break;
        case 'see': onSee(v, d); break;
        case 'thumb': onThumb(v, d); break;
        case 'mic': if (v.mic !== !!d.on) { v.mic = !!d.on; sendPeople(); } break;
        case 'ink': inkFrom(v, d); break;
        case 'vote': if (st.poll && d.id === st.poll.id && st.poll.vote(v.cid, d.i)) { sendPoll(); allVoted(); } break;
        case 'ready': if (st.ready && d.id === st.ready.id && st.ready.mark(v.cid)) sendReady(); break;
        case 'ask':
          if (!rateOk(v.askBucket || (v.askBucket = []), 1, 8000)) break;
          sysMsg(`✋ ${vname(v)} asked to pause`);
          if (d.id && d.id !== HOST) { const g = byCid(d.id); if (g && g.share) send(g, { type: 'asked', n: vname(v) }); break; } // a guest's screen, so it's their call
          tell('ask', { name: vname(v) });
          flashTitle('✋');
          toast(`✋ ${vname(v)} asked to pause`, 'warn', 9000, st.video && !st.paused ? { label: 'Pause', fn: () => { if (!st.paused) togglePause(); } } : null);
          break;
        case 'react': {
          const def = SOC.Reactions.get(d.e);
          if (!def || !rateOk(v.rxBucket, 10, 1000)) break;
          showRx(def, { name: vname(v) });
          tell('react', { def, name: vname(v) });
          flashTitle(def.e || '✨');
          broadcast({ type: 'react', e: def.id, name: vname(v), from: v.cid }, v);
          break;
        }
        case 'chat': {
          const text = SOC.cleanText(d.text);
          if (!text || !rateOk(v.chatBucket, 6, 4000)) break;
          const m = { id: String(d.id || '').slice(0, 16) || SOC.rid(), name: vname(v), from: v.cid, text, ts: Date.now() };
          const re = log.quote(d.re);
          if (re) m.re = re;
          pushChat(m);
          broadcast({ type: 'chat', m });
          chat.add(m, false);
          flashTitle('💬');
          break;
        }
        case 'mrx': if (rateOk(v.rxBucket, 10, 1000)) reactTo(v.cid, vname(v), d.id, d.e); break;
        case 'seen': if (rateOk(v.seenBucket || (v.seenBucket = []), 30, 1000)) markSeen(v.cid, vname(v), d.ids); break;
        case 'typing':
          chat.setTyping(vname(v));
          tell('typing', { name: vname(v) });
          broadcast({ type: 'typing', name: vname(v), from: v.cid }, v);
          break;
        case 'name': {
          const n = SOC.cleanName(d.name);
          if (!n || n === v.name) break;
          const old = vname(v);
          v.name = n;
          if (v.el) v.el.querySelector('.viewer-name').textContent = label(v);
          sendPeople();
          sysMsg(`${old} is now ${n}`);
          break;
        }
        case 'rdefs': {
          if (!Array.isArray(d.list)) break;
          const fresh = [];
          d.list.slice(0, 20).forEach(def => { const r = SOC.Reactions.add(def, false); if (r && r.isNew) fresh.push(r.def); });
          fresh.forEach(d => broadcast({ type: 'rdefs', list: [d] }, v));
          break;
        }
        case 'stats': v.theirs = d.s && typeof d.s === 'object' ? d.s : null; break;
        case 'bye': settle(v); dropViewer(v, true); break;
      }
    }

    function dropViewer(v, announce) {
      if (!st.viewers.has(v.id)) return;
      st.viewers.delete(v.id);
      if (announce && (v.share || v.sees !== HOST)) { // give them a moment to come back before anyone loses a picture
        st.limbo.set(v.cid, { v, t: setTimeout(() => { st.limbo.delete(v.cid); settle(v); }, 8000) });
      } else settle(v);
      closeLink(v);
      hub.remove(v.id);
      if (v.conn) { try { v.conn.close(); } catch (e) { /* noop */ } }
      if (v.el) v.el.remove();
      if (announce) {
        // Wait a moment: a reload or network blip brings the same phone straight back
        const who = label(v), nm = vname(v);
        clearTimeout(st.leaving.get(v.cid));
        st.leaving.set(v.cid, setTimeout(() => { st.leaving.delete(v.cid); toast(`${who} left`); sysMsg(`${nm} left`); tell('leave', { name: nm }); }, 8000));
      }
      sendRoom();
      renderViewers();
      allVoted();
    }

    // ---------- chat + reactions (host is the hub: it relays to every viewer)
    const fx = SOC.FX(() => (st.pip ? $('#socialFx') : tab === 'share' ? el.reactLayer : $('#pageFx')));
    function showRx(def, opt) {
      fx.play(def, opt);
      SOUND.reaction(def, opt && opt.self);
    }
    // Everyone's ticks, reactions and replies come together here
    const log = MSGS.Log(120);
    st.chat = log.list;
    function reactTo(f, n, id, e) {
      const r = log.react(f, n, id, e);
      if (!r) return;
      const m = r.m, by = { f, n, e: r.def.id, on: r.on }, mine = r.on && m.from === 'host' && f !== 'host';
      broadcast({ type: 'mrx', id: m.id, rx: m.rx, by });
      chat.rx(m.id, m.rx);
      tell('mrx', { id: m.id, rx: m.rx, by, mine, text: m.text });
      if (!mine) return;
      SOUND.reaction(r.def);
      if (!chatShown()) toast(MSGS.said(n, r.def, m.text), '', 2800);
    }
    function markSeen(f, n, ids) {
      log.see(f, n, ids).forEach((l, author) => { // only whoever wrote it gets to know
        if (author === 'host') { chat.seen(l, n, f); tell('mseen', { ids: l, n, f }); return; }
        const v = byCid(author);
        if (v) send(v, { type: 'mseen', ids: l, n, f });
      });
    }
    // In the apps this page also runs behind your game. Then the overlay says what you saw
    const looking = () => document.visibilityState === 'visible' && (!NATIVE || document.hasFocus());
    function pushChat(m) {
      tell('chat', m);
      log.push(m);
      if (m.sys || m.host) return;
      SOUND.message(chatShown() && document.hasFocus());
      if (chatShown()) return;
      unread++;
      renderUnread();
      floats.push(m);
      setTimeout(() => { if (looking() && tab === 'share') markSeen('host', hostName(), [m.id]); }, 1200); // you saw it pop up
    }
    function sysMsg(text) {
      const m = { id: SOC.rid(), sys: true, text, ts: Date.now() };
      pushChat(m);
      chat.add(m, false);
      broadcast({ type: 'chat', m });
    }
    function sendRoom() {
      const n = st.viewers.size;
      broadcast({ type: 'room', n });
      $('#chatSub').textContent = n ? `· ${n} watching` : '';
      renderBar();
      sendPeople();
    }
    const chat = MSGS.View($('#hostChat'), {
      placeholder: 'Message everyone…',
      me: () => 'host', onSend: say, looking,
      react: (id, e) => reactTo('host', hostName(), id, e),
      seen: ids => markSeen('host', hostName(), ids),
      onTyping() { broadcast({ type: 'typing', name: hostName(), from: 'host' }); }
    });
    /** re: the message this answers, or its id */
    function say(text, re) {
      const m = { id: SOC.rid(), name: hostName(), host: true, from: 'host', text, ts: Date.now() }, q = log.quote(re && (re.id || re));
      if (q) m.re = q;
      pushChat(m);
      chat.add(m, true);
      broadcast({ type: 'chat', m });
    }
    function react(def, btn) {
      showRx(def, { from: btn, self: true });
      tell('react', { def, name: '', self: true });
      broadcast({ type: 'react', e: def.id, name: hostName(), from: 'host' });
    }
    const creator = SOC.Creator({
      getName: hostName,
      onSave(def) {
        const r = SOC.Reactions.add(def, true);
        if (!r) throw new Error('Add an emoji, some text or a picture');
        SOC.Recent.bump(r.def.id);
        broadcast({ type: 'rdefs', list: [r.def] });
        toast('Reaction added ✓', 'ok', 1800);
      }
    });
    const picker = SOC.Picker({ onPick: react, onCreate: a => creator.open(a) });
    // Messages, then reactions, then the box you type in
    $('#hostChat .chat-form').before($('#hostStrip'));
    SOC.Strip($('#hostStrip'), { count: 8, onPick: react, onMore: b => picker.toggle(b) });
    const floats = SOC.Floats($('#hostFloats'), () => showSide(true));
    // Room: all of them at once, always in the same place
    function drawPad() {
      const pad = $('#rxPad');
      pad.textContent = '';
      SOC.Reactions.builtins.concat(SOC.Reactions.customs()).forEach(d => {
        const b = document.createElement('button');
        b.type = 'button'; b.className = 'rx-tile';
        b.setAttribute('aria-label', 'React ' + (d.e || 'custom'));
        b.appendChild(SOC.glyph(d));
        b.addEventListener('click', () => { SOC.haptic(); SOC.Recent.bump(d.id); react(d, b); });
        pad.appendChild(b);
      });
      const add = document.createElement('button');
      add.type = 'button'; add.className = 'rx-tile rx-add'; add.title = 'Make your own';
      add.innerHTML = SOC.svg('<path d="M12 5v14M5 12h14"/>');
      add.addEventListener('click', () => creator.open(add));
      pad.appendChild(add);
    }
    SOC.Reactions.on(drawPad);
    drawPad();
    const moreBtn = document.createElement('button');
    moreBtn.type = 'button';
    moreBtn.className = 'chat-emoji';
    moreBtn.setAttribute('aria-label', 'Reactions');
    moreBtn.innerHTML = SOC.svg('<circle cx="12" cy="12" r="9"/><path d="M8.5 14.5s1.3 1.8 3.5 1.8 3.5-1.8 3.5-1.8M9 9.5h.01M15 9.5h.01"/>');
    moreBtn.addEventListener('click', e => { e.stopPropagation(); picker.toggle(moreBtn); });
    chat.slot.appendChild(moreBtn);

    // ---------- voice chat
    const hub = VOICE.Hub({
      onLevels: l => { faces.levels(l); tell('levels', l); st.viewers.forEach(v => { if (v.link) v.link.fast({ t: 'lv', l }); }); },
      onTalking: b => { st.talking = b; updateGains(); },
      onMic: () => { syncMic(); sendPeople(); },
      onMicLevel: (clean, raw) => { voicePanel.level(clean, raw); micMenu.level(raw); el.mic.style.setProperty('--lv', Math.min(1, Math.sqrt(raw) * 2.4).toFixed(2)); },
      say: toast, choose: () => { if (!micMenu.isOpen) micMenu.toggle($('#micMenu')); }
    });
    const speaker = NATIVE && NATIVE.speaker;
    const micMenu = VOICE.Menu({ mic: hub.mic, speaker, more: () => go('settings', 'voice') });
    $('#micMenu').addEventListener('click', e => micMenu.toggle(e.currentTarget));
    // You can silence anyone for the whole room: tap their face
    const faces = VOICE.Faces($('#hostFaces'), {
      me: 'host',
      onTap(p) {
        const v = [...st.viewers.values()].find(x => x.cid === p.id);
        if (!v) return;
        v.blocked = !v.blocked;
        hub.block(v.id, v.blocked);
        send(v, { type: 'vforce', on: v.blocked });
        toast(v.blocked ? `${vname(v)} is muted for everyone` : `${vname(v)} can talk again`, '', 2200);
        sendPeople();
      }
    });
    const voicePanel = VOICE.Panel($('#hostVoice'), {
      mic: hub.mic, keys: !(NATIVE && NATIVE.kind === 'android'), say: toast, full: true, speaker,
      rows: [{ title: 'Lower the movie when people talk', sub: 'Brings the sound back a moment later', get: () => S.duck, set: v => onSetting('duck', v) }],
      sliders: [{ title: 'Voices volume (only for you)', get: () => hub.volume, set: v => { hub.volume = v; } }]
    });
    VOICE.talkButton(el.mic, hub.mic);
    VOICE.talkKeys(hub.mic, () => true);
    function syncMic() {
      const m = hub.mic, b = el.mic;
      b.classList.toggle('live', m.on);
      b.classList.toggle('dead', m.on && m.silent);
      b.classList.toggle('starting', m.starting);
      b.querySelector('svg').innerHTML = m.on ? VOICE.MIC_ON : VOICE.MIC_OFF;
      b.querySelector('span').textContent = m.starting ? 'Starting…' : !m.on ? 'Mic off' : m.silent ? 'No sound' : 'Mic on';
      b.setAttribute('aria-pressed', String(m.on));
      if (!m.on) b.style.setProperty('--lv', 0);
      if (micMenu.isOpen) micMenu.render();
      voicePanel.sync();
      tellState();
    }
    function tellState() {
      tell('state', { live: !!st.video, paused: st.paused, viewers: st.viewers.size, mic: hub.mic.on, starting: hub.mic.starting, name: hostName(), shared: st.shared || null });
    }
    function people() {
      // scr: sharing a screen (2: paused)
      const l = [{ id: 'host', n: hostName(), host: true, mic: hub.mic.on, blk: false, scr: st.video ? (st.paused ? 2 : 1) : 0 }];
      const add = (v, here) => l.push({ id: v.cid, n: vname(v), host: false, mic: here && v.mic, blk: v.blocked, scr: v.share ? (v.share.paused ? 2 : 1) : 0 });
      st.viewers.forEach(v => add(v, true));
      st.limbo.forEach(x => { if (x.v.share) add(x.v, false); });
      return l;
    }
    function sendPeople() {
      const list = people();
      faces.render(list);
      tell('people', list);
      tellState();
      broadcast({ type: 'people', list });
      if (st.ready) sendReady();
      renderScreens();
    }

    // ---------- drawing on the picture
    const ink = PARTY.Ink({
      stage: el.stage, box: () => PARTY.videoBox(front()),
      send: d => shareInk(Object.assign(d, { from: 'host', n: hostName(), s: sel })),
      onToggle: on => { el.draw.classList.toggle('active', on); if (on && !st.previewOn && sel === HOST) el.togglePrev.click(); }
    });
    // Lines go to everyone who has that screen in front of them, and to the one it belongs to.
    // Laser dots may get lost on the way, drawn lines may not
    function shareInk(d, except) {
      st.viewers.forEach(v => { if (v !== except && (v.sees === d.s || v.cid === d.s) && !(d.k === 'l' && !d.e && v.link && v.link.fast(Object.assign({ t: 'ink' }, d)))) send(v, d); });
    }
    function inkFrom(v, raw) {
      const d = PARTY.cleanInk(raw);
      if (!d || !rateOk(v.inkBucket, 60, 1000)) return;
      if (d.s === HOST ? !st.video : !(byCid(d.s) || {}).share) return;
      d.from = v.cid; d.n = vname(v);
      if (d.s === sel) ink.remote(d, d.n);
      if (d.s === HOST) tell('ink', d);
      shareInk(d, v);
    }

    // ---------- auto close
    const closer = TIMER.Timer({
      key: 'host', title: 'Beam closes in a moment',
      sub: NATIVE && NATIVE.quit ? 'Stops sharing, disconnects everyone and closes the app' : 'Stops sharing and disconnects everyone',
      root: () => (document.fullscreenElement ? el.stage : document.body),
      onWarn(s) { broadcast({ type: 'closing', s }); tell('closing', { s }); if (!s) toast('Beam stays open', 'ok', 2200); },
      onEnd: shutDown
    });
    closer.panel($('#hostTimer'));
    closer.sign($('#closeChip'), true);
    $('#closeChip').addEventListener('click', () => { go('settings', 'room'); $$('.view-set, #setBody').forEach(x => { x.scrollTop = 0; }); });
    closer.resume();
    /** late: the computer or phone slept through it, and someone is looking again. Then the app stays */
    function shutDown(late) {
      const quit = NATIVE && NATIVE.quit && !late;
      broadcast({ type: 'kick', why: 'timer' });
      [...knocks.keys()].forEach(refuse);
      if (st.video) stopShare(false);
      if (!quit) { try { sessionStorage.setItem('beam.closed', '1'); } catch (e) { /* noop */ } }
      setTimeout(() => { if (quit) NATIVE.quit(); else location.reload(); }, 450); // the goodbye has to reach everyone first
    }

    // ---------- countdown, polls, ready checks
    function party() { const d = SOC.Reactions.get('🎉'); if (d) fx.play(d, { self: true }); }
    const cards = PARTY.Cards($('#hostCards'), {
      me: () => 'host', party,
      onVote: (id, i) => { if (st.poll && st.poll.id === id && st.poll.vote('host', i)) { sendPoll(); allVoted(); } },
      onReady() {},
      onEnd: id => { if (st.poll && st.poll.id === id) endPoll(); else if (st.ready && st.ready.id === id) endReady(); }
    });
    function countIn() {
      broadcast({ type: 'count', n: 3 });
      tell('count', 3);
      PARTY.countdown(el.stage, 3);
    }
    let pollT = null;
    function sendPoll() { // votes can arrive in a rush: at most ~7 updates a second
      if (pollT) return;
      pollT = setTimeout(() => { pollT = null; if (st.poll) { const p = st.poll.view(); cards.poll(p); tell('poll', p); broadcast({ type: 'poll', p }); } }, 140);
    }
    /** Everyone here has chosen: no reason to wait for the clock */
    function allVoted() {
      const p = st.poll;
      if (!p || p.all || !p.voted('host') || ![...st.viewers.values()].every(v => !v.v2 || p.voted(v.cid))) return;
      p.all = true;
      clearTimeout(p.timer);
      setTimeout(() => { if (st.poll === p) endPoll(); }, 450);
    }
    function endPoll() {
      const p = st.poll;
      if (!p) return;
      clearTimeout(p.timer);
      p.open = false; st.poll = null;
      const view = p.view();
      cards.poll(view); tell('poll', view); broadcast({ type: 'poll', p: view });
      sysMsg('📊 ' + p.result());
    }
    function startPoll(q, answers, secs) {
      if (st.poll) endPoll();
      const p = st.poll = PARTY.Poll(q, answers, secs);
      if (secs) p.timer = setTimeout(() => { if (st.poll === p) endPoll(); }, secs * 1000);
      sendPoll();
    }
    function sendReady() {
      const list = people(), r = st.ready;
      const view = r.view(list);
      cards.ready(view); tell('ready', view); broadcast({ type: 'ready', r: view });
      if (!r.all(list)) return;
      st.ready = null;
      sysMsg('✅ Everyone is ready');
      setTimeout(countIn, 1500);
    }
    function endReady() {
      const r = st.ready;
      if (!r) return;
      st.ready = null; r.open = false;
      const view = r.view(people());
      cards.ready(view); tell('ready', view); broadcast({ type: 'ready', r: view });
    }
    const needViewers = () => { if (st.viewers.size) return true; toast('Nobody is here yet. Send the link first 💌', '', 2400); return false; };
    $('#pollBtn').addEventListener('click', () => PARTY.pollEditor((...a) => { startPoll(...a); showSide(); }));
    $('#readyBtn').addEventListener('click', () => { if (st.ready) { endReady(); return; } if (!needViewers()) return; st.ready = PARTY.Ready(); sendReady(); showSide(); });
    $('#countBtn').addEventListener('click', countIn);

    // ---------- snapshots, light
    const shelf = SNAP.Shelf($('#hostShelf'));
    el.snap.addEventListener('click', () => snap(front(), ink, shelf, el.stage));
    function toggleDraw(on) {
      if (sel === HOST && !st.video) { toast('Start sharing first, then you can draw on the picture', 'warn', 2600); return; }
      if (sel === HOST && st.video.native) return;
      if (on == null) on = !ink.on;
      if (on) go('share');
      ink.set(on);
    }
    el.draw.addEventListener('click', () => toggleDraw());
    const ambient = PARTY.Ambient(el.preview, $('#hostAmbient'));
    SOC.Look.panel($('#hostLook'));
    SOUND.panel($('#hostSounds'), () => notices.join('Maya', 'Phone · 2 watching'));
    PARTY.Segs($('#host'));
    // Sharing a screen's sound can pick up what this page plays too. The apps and newer browsers leave
    // it out by themselves. In the others, stay quiet: viewers have their own tones.
    SOUND.quietWhen(() => {
      const t = st.sysAudio, s = t && !t.native && st.video && st.video.getSettings ? st.video.getSettings() : null;
      if (!s || window.BeamNative || !s.displaySurface || s.displaySurface === 'browser') return '';
      try { if (navigator.mediaDevices.getSupportedConstraints().restrictOwnAudio) return ''; } catch (e) { /* noop */ }
      return 'Quiet while you share this computer\'s sound, because viewers would hear them too. Share a tab, or use the Beam app, to keep them on.';
    });
    const readySounds = () => SOUND.prepare(SOC.Recent.list(8).map(SOC.Reactions.get));

    // Pop the chat out into an always-on-top window (Chrome / Edge), so the
    // host sees chat + reactions while watching in another tab or app.
    const popBtn = $('#popoutBtn');
    if ('documentPictureInPicture' in window) {
      popBtn.hidden = false;
      popBtn.addEventListener('click', togglePip);
    }
    async function togglePip() {
      if (st.pip) { st.pip.close(); return; }
      const card = $('#socialCard');
      let w;
      try { w = await window.documentPictureInPicture.requestWindow({ width: 380, height: 600 }); }
      catch (e) { toast('Could not pop out: ' + (e.message || e.name), 'bad'); return; }
      Array.from(document.styleSheets).forEach(ss => {
        try {
          const s = w.document.createElement('style');
          s.textContent = Array.from(ss.cssRules, r => r.cssText).join('\n');
          w.document.head.appendChild(s);
        } catch (e) {
          if (ss.href) { const l = w.document.createElement('link'); l.rel = 'stylesheet'; l.href = ss.href; w.document.head.appendChild(l); }
        }
      });
      w.document.title = 'Beam chat';
      w.document.body.className = 'pip-body';
      const ph = document.createElement('section');
      ph.className = 'pip-placeholder';
      ph.innerHTML = '<span>💬 Chat is in a floating window</span>';
      const back = document.createElement('button');
      back.className = 'btn btn-ghost btn-sm'; back.textContent = 'Bring it back';
      back.addEventListener('click', () => w.close());
      ph.appendChild(back);
      card.replaceWith(ph);
      w.document.body.appendChild(card);
      st.pip = w;
      popBtn.classList.add('active');
      renderUnread();
      chat.toEnd();
      w.addEventListener('pagehide', () => {
        ph.replaceWith(card);
        st.pip = null;
        popBtn.classList.remove('active');
        renderUnread();
        chat.toEnd();
      });
    }

    // ---------- one media link per viewer (link.js)
    const isUp = l => !['failed', 'closed'].includes(pcState(l.pc));
    function linkAlive(v) { return !!v.link && isUp(v.link) && (!v.screen || isUp(v.screen)); }
    const linkMeta = () => LINK.meta(S);
    function closeLink(v) {
      clearTimeout(v.fixT);
      [v.link, v.screen].forEach(l => { if (l) l.close(); });
      v.link = v.screen = null;
      v.out = null;
    }
    function openLink(v) {
      closeLink(v);
      if (!v.v2 || !st.viewers.has(v.id)) return;
      const bus = hub.add(v.id), mine = v.sees === HOST;
      hub.name(v.id, v.cid);
      const link = v.link = LINK.Host({
        ice: iceServers(true), relayOnly: S.forceRelay,
        video: mine && !(NATIVE && NATIVE.PC) ? st.video : null, audio: mine && !(NATIVE && NATIVE.PC) ? st.mixTrack : null, voice: bus,
        encoding: LINK.encoding(S, targetScale()),
        meta: linkMeta, tune: mungeSdp,
        send: m => send(v, m),
        onState: () => onLink(v, link),
        onVoice: track => hub.voice(v.id, track),
        onFast: m => { if (m.t === 'ink') inkFrom(v, m); }
      });
      // A phone's screen is captured and encoded outside this page, so it travels on a link of its own
      if (NATIVE && NATIVE.PC) {
        const screen = v.screen = LINK.Host({
          PC: NATIVE.PC, bare: true, ice: iceServers(true), relayOnly: S.forceRelay,
          video: mine ? st.video : null, audio: mine ? st.sysAudio : null, encoding: LINK.encoding(S, targetScale()), meta: linkMeta, tune: mungeSdp,
          send: m => send(v, Object.assign(m, { x: 1 })), onState: () => onLink(v, screen)
        });
      }
      renderViewers();
    }
    /** Our own screen, only for the people who are looking at it */
    function giveMine(v) {
      const l = media(v), on = v.sees === HOST;
      if (!l) return;
      l.setAudio(on ? (v.screen ? st.sysAudio : st.mixTrack) : null);
      l.setVideo(on ? st.video : null).then(() => applyEncoding(v));
    }
    function onLink(v, link) {
      if (v.link !== link && v.screen !== link) return;
      const s = pcState(link.pc);
      clearTimeout(v.fixT);
      if (s === 'connected') { v.fixes = 0; applyEncoding(v); }
      else if (s === 'disconnected') v.fixT = setTimeout(() => mend(v, link), 2500);
      else if (s === 'failed') mend(v, link);
      renderViewers();
    }
    // Wi-Fi to mobile data, router hiccups: find the same link a new path before starting over
    function mend(v, link) {
      if ((v.link !== link && v.screen !== link) || pcState(link.pc) === 'connected' || !(v.conn && v.conn.open)) return;
      if (++v.fixes <= 2) link.restart();
      else { v.fixes = 0; openLink(v); }
    }

    // ---------- several screens: guests can share too, and everyone picks whose they see (screens.js)
    // The hub's part: who shares, who watches whom, and carrying the handshakes between them.
    // v.share: what this guest is sharing. v.sees: whose screen they look at. v.via: it comes through us
    let sel = HOST; // whose screen is on the stage here
    const gv = $('#guestVideo'), guestBox = $('#guest');
    const front = () => (sel === HOST ? el.preview : gv);
    const byCid = cid => [...st.viewers.values()].find(x => x.cid === cid);
    /** Everyone who's sharing besides us, also someone whose connection just blinked */
    const allGuests = () => [...st.viewers.values()].concat([...st.limbo.values()].map(x => x.v)).filter(v => v.share);
    const seer = (cid, id, on) => { const v = byCid(cid); if (v) send(v, { type: 'seer', id, on }); };

    // Guests' screens that come to this computer: the one you look at, and the ones we pass on
    const pulls = new Map();
    function pull(cid, user) {
      let p = pulls.get(cid);
      if (!p) {
        p = { users: new Set(), tracks: null, pass: null, t: null, nag: null };
        pulls.set(cid, p);
        p.watch = SCREENS.Watcher({
          ice: () => iceServers(true), relayOnly: () => S.forceRelay, tune: mungeSdp,
          send: m => { const v = byCid(cid); if (v) send(v, Object.assign(m, { p: HOST })); },
          again: () => seer(cid, HOST, true),
          onTracks(t) { p.tracks = t; if (p.pass) p.pass.set(t.video, t.audio); if (sel === cid) showGuest(); },
          onState() {
            const s = pcState(p.watch.pc);
            clearTimeout(p.t);
            if (s === 'failed' || s === 'disconnected') p.t = setTimeout(() => { if (pulls.get(cid) === p) seer(cid, HOST, true); }, s === 'failed' ? 3000 : 9000);
            if (sel === cid) guestState();
          }
        });
        seer(cid, HOST, true);
        p.nag = setInterval(() => { if (!['connected', 'connecting'].includes(pcState(p.watch.pc))) seer(cid, HOST, true); }, 9000);
      }
      p.users.add(user);
      return p;
    }
    function endPull(cid) {
      const p = pulls.get(cid);
      if (!p) return;
      pulls.delete(cid);
      clearTimeout(p.t); clearInterval(p.nag);
      if (p.pass) p.pass.clear();
      p.watch.close();
    }
    function release(cid, user) {
      const p = pulls.get(cid);
      if (!p || !p.users.delete(user)) return;
      if (p.pass) p.pass.drop(user);
      if (!p.users.size) { endPull(cid); seer(cid, HOST, false); }
    }
    // Two guests whose networks refuse a direct link: their picture goes through here
    const PASS = Object.assign({ contentHint: 'motion', stereo: true }, pick(PROFILES[1], PROFILE_KEYS));
    function passOn(cid, v) {
      const p = pull(cid, v.cid);
      if (!p.pass) {
        p.pass = SCREENS.Caster({
          ice: () => iceServers(true), relayOnly: () => S.forceRelay, tune: mungeSdp, quality: () => PASS,
          send: (id, m) => { const w = byCid(id); if (w) send(w, Object.assign(m, { p: cid })); }
        });
        if (p.tracks) p.pass.set(p.tracks.video, p.tracks.audio);
      }
      p.pass.add(v.cid);
    }

    function onShare(v, d) {
      if (!d.on) { endShare(v); return; }
      if (!S.guests || !v.multi) { send(v, { type: 'share', on: false }); return; }
      const fresh = !v.share, paused = !!d.paused;
      if (!fresh && v.share.paused === paused && !d.sync) return;
      v.share = { paused };
      // Who's watching, as we know it: after a dropped connection both sides agree again
      send(v, { type: 'seers', list: [...st.viewers.values()].filter(w => w.sees === v.cid && !w.via).map(w => w.cid).concat(pulls.has(v.cid) ? [HOST] : []) });
      sendPeople();
      if (fresh) {
        sysMsg(`🖥️ ${vname(v)} is sharing their screen`);
        tell('screen', { name: vname(v) });
        flashTitle('🖥️');
        if (sel === HOST && !st.video) look(v.cid);
        else v.offer = toast(`🖥️ ${vname(v)} is sharing their screen`, 'ok', 8000, { label: 'Watch', fn: () => { go('share'); look(v.cid); } });
      }
      thumbs.poke();
    }
    function endShare(v) {
      if (!v.share) return;
      v.share = null; v.still = ''; v.offer = drop(v.offer);
      endPull(v.cid);
      st.viewers.forEach(w => { if (w.sees === v.cid) { w.sees = HOST; w.via = false; giveMine(w); } });
      sysMsg(`${vname(v)} stopped sharing`);
      if (sel === v.cid) { const g = allGuests()[0]; look(st.video || !g ? HOST : g.cid); }
      sendPeople();
      renderViewers();
    }
    /** What this person was watching doesn't need to be sent to them any more */
    function unsee(v) {
      if (v.sees === HOST) return;
      if (v.via) release(v.sees, v.cid); else seer(v.sees, v.cid, false);
      v.sees = HOST; v.via = false;
    }
    /** They're really gone */
    function settle(v) { const x = st.limbo.get(v.cid); if (x && x.v === v) { clearTimeout(x.t); st.limbo.delete(v.cid); } unsee(v); endShare(v); }
    /** The same person is back: carry on where they were */
    function takeBack(cid, stale) {
      const x = st.limbo.get(cid), v = stale || (x && x.v);
      if (x) { clearTimeout(x.t); st.limbo.delete(cid); }
      if (!v) return null;
      const keep = { share: v.share, still: v.still, sees: v.sees, via: v.via };
      v.share = null; v.sees = HOST; v.via = false;
      return keep;
    }
    function onSee(v, d) {
      const id = d.id === HOST ? HOST : String(d.id || ''), g = id === HOST ? null : byCid(id), via = !!(g && d.via);
      if (id !== HOST && (!g || g === v || !g.share)) { send(v, { type: 'people', list: people() }); return; }
      if (v.sees === id && v.via === via && (d.has || id === HOST)) return;
      unsee(v);
      v.sees = id; v.via = via;
      if (via) passOn(id, v); else if (g) seer(id, v.cid, true);
      giveMine(v);
      renderViewers();
    }
    // Handshakes between two guests, or between a guest and us. Only for pairs that really watch each other.
    function passRtc(v, d) {
      if (!rateOk(v.rtcBucket, 300, 10000) || !['offer', 'answer', 'ice'].includes(d.k)) return;
      const m = { type: 'rtc', s: String(d.s || '').slice(0, 24), k: d.k };
      if (d.k === 'ice') { if (!d.c || typeof d.c !== 'object') return; m.c = d.c; } else {
        if (typeof d.sdp !== 'string' || d.sdp.length > 60000) return;
        m.sdp = d.sdp;
        if (d.k === 'offer') { m.m = d.m; m.t = d.t; }
      }
      if (d.o) { // from the one who shares
        m.o = 1;
        if (d.p === HOST) { const p = pulls.get(v.cid); if (p) p.watch.onMsg(m); return; }
        const w = byCid(d.p);
        if (w && w.sees === v.cid && !w.via) send(w, Object.assign(m, { p: v.cid }));
      } else if (v.sees === d.p) { // from the one who watches
        if (v.via) { const p = pulls.get(d.p); if (p && p.pass) p.pass.onMsg(v.cid, m); return; }
        const g = byCid(d.p);
        if (g && g.share) send(g, Object.assign(m, { p: v.cid }));
      }
    }

    // ---------- the picker, and a guest's screen on our own stage
    const tiles = SCREENS.Tiles($('#hostTiles'), { onPick: id => look(id) });
    function renderScreens() {
      const g = allGuests();
      tiles.render(g.length ? [{ id: HOST, name: 'You', on: sel === HOST, off: !st.video, paused: st.paused, still: st.still }]
        .concat(g.map(v => ({ id: v.cid, name: vname(v), on: sel === v.cid, paused: v.share.paused, still: v.still }))) : []);
      root.classList.toggle('many', g.length > 0);
      if (sel !== HOST) guestState();
    }
    const allStills = () => [{ type: 'thumb', id: HOST, d: st.video ? st.still : '' }].concat(allGuests().map(v => ({ type: 'thumb', id: v.cid, d: v.still }))).filter(m => m.d);
    const showStill = m => { st.viewers.forEach(v => { if (v.multi && v.cid !== m.id) send(v, m); }); renderScreens(); };
    function onThumb(v, d) {
      if (!v.share || !rateOk(v.thumbBucket, 2, 3000)) return;
      v.still = SCREENS.cleanStill(d.d);
      showStill({ type: 'thumb', id: v.cid, d: v.still });
    }
    const thumbs = SCREENS.Thumbs({
      track: () => st.video, need: () => allGuests().length > 0,
      send: d => { st.still = d; showStill({ type: 'thumb', id: HOST, d }); }
    });

    const zoom = ZOOM.Zoom({ stage: guestBox, video: gv, button: $('#guestZoom') });
    VOICE.Speaker.add(gv);
    /** Whose screen to look at */
    function look(id) {
      if (id === sel) return;
      if (id !== HOST && !(byCid(id) || {}).share) return;
      const was = sel;
      sel = id;
      if (was !== HOST) release(was, HOST);
      ink.set(false); ink.clear();
      zoom.fit(0);
      gv.srcObject = null; gv._t = null;
      if (id !== HOST) { pull(id, HOST); const v = byCid(id); v.offer = drop(v.offer); } else guestFull(false);
      showGuest();
      renderScreens();
      tell('awake', id !== HOST);
    }
    function showGuest() {
      const on = sel !== HOST, p = on ? pulls.get(sel) : null, t = p && p.tracks;
      guestBox.hidden = !on;
      root.classList.toggle('sees-guest', on);
      ambient.from(front());
      stageButtons();
      if (!on) { gv.srcObject = null; return; }
      if (t && gv._t !== t) {
        gv._t = t; gv._ok = false;
        gv.srcObject = new MediaStream([t.video, t.audio].filter(Boolean));
        gv.play().catch(e => { if (e && e.name === 'NotAllowedError') { gv.muted = true; gv.play().catch(() => {}); guestSound(); } });
      }
      guestState();
    }
    function guestState() {
      const v = allGuests().find(x => x.cid === sel), p = pulls.get(sel);
      if (!v || !p) return;
      const up = !!p.tracks && gv.videoWidth > 0 && gv.readyState >= 2 && pcState(p.watch.pc) === 'connected';
      $('#guestName').textContent = vname(v);
      const wait = $('#guestWait'), text = v.share.paused ? `${vname(v)} paused` : up ? '' : `Opening ${vname(v)}'s screen…`;
      wait.hidden = !text;
      wait.classList.toggle('still', v.share.paused);
      wait.querySelector('b').textContent = text;
      if (up && !gv._ok) { gv._ok = true; PARTY.reveal(gv); }
    }
    ['loadeddata', 'playing', 'resize'].forEach(n => gv.addEventListener(n, guestState));
    function guestSound() {
      const b = $('#guestMute');
      b.classList.toggle('muted', gv.muted);
      b.setAttribute('aria-label', gv.muted ? 'Sound on' : 'Sound off');
    }
    $('#guestMute').addEventListener('click', () => { gv.muted = !gv.muted; if (!gv.muted) gv.play().catch(() => {}); guestSound(); });
    // Fullscreen for a guest's screen. The phone app has its own way of doing it
    let full = false;
    function guestFull(on) {
      if (on === full) return;
      if (NATIVE && NATIVE.fullscreen) { full = on; NATIVE.fullscreen(on, gv.videoWidth, gv.videoHeight); root.classList.toggle('stage-full', on); } else if (on) {
        const go = el.stage.requestFullscreen || el.stage.webkitRequestFullscreen;
        if (go) Promise.resolve(go.call(el.stage)).catch(() => {});
      } else if (document.fullscreenElement || document.webkitFullscreenElement) Promise.resolve((document.exitFullscreen || document.webkitExitFullscreen).call(document)).catch(() => {});
      $('#guestFs').classList.toggle('on', full);
    }
    ['fullscreenchange', 'webkitfullscreenchange'].forEach(n => document.addEventListener(n, () => {
      if (NATIVE && NATIVE.fullscreen) return;
      full = !!(document.fullscreenElement || document.webkitFullscreenElement);
      root.classList.toggle('stage-full', full);
      (full ? el.stage : document.body).appendChild(notices.box);
      $('#guestFs').classList.toggle('on', full);
    }));
    $('#guestFs').addEventListener('click', () => guestFull(!full));
    gv.addEventListener('dblclick', () => guestFull(!full));
    // The buttons on the picture leave it alone after a while, and come back when you move or tap.
    // For as long as you chose while watching: 5 or 10 seconds, or until you tap
    let calmT = null, wasThere = false;
    const calmGuest = () => { if (!zoom.isOpen || full) { zoom.open(false); guestBox.classList.add('idle'); } };
    function stirGuest(e) {
      const v = store.get('beam.hold', ''), mouse = e && e.pointerType ? e.pointerType === 'mouse' : matchMedia('(hover: hover)').matches;
      if (e && e.type === 'pointerdown') wasThere = !guestBox.classList.contains('idle');
      guestBox.classList.remove('idle');
      clearTimeout(calmT);
      if (v !== 'tap') calmT = setTimeout(calmGuest, v === '5' || (v !== '10' && mouse) ? 5000 : 10000);
    }
    ['pointerdown', 'pointermove'].forEach(n => guestBox.addEventListener(n, stirGuest));
    gv.addEventListener('click', () => { if (wasThere && store.get('beam.hold', '') === 'tap') calmGuest(); });

    // ---------- encoder parameters (live, no reconnect)
    function applyEncoding(v) {
      [v.link, v.screen].forEach(link => { if (link) LINK.encode(link, S, () => (st.lastScale = targetScale())); });
    }
    const targetScale = () => LINK.scale(st.video, S.resolution);
    function applyAllEncodings() {
      st.viewers.forEach(v => { const l = media(v); if (l && pcState(l.pc) === 'connected') applyEncoding(v); });
    }

    // Codec and stereo are renegotiated in place: the stream keeps running
    function scheduleRecall() {
      clearTimeout(st.recallTimer);
      st.recallTimer = setTimeout(() => { st.viewers.forEach(v => { if (linkAlive(v)) media(v).retune(); }); }, 400);
    }

    // ---------- capture
    function applyCapture() {
      if (!st.video) return;
      try { st.video.contentHint = S.contentHint; } catch (e) { /* noop */ }
      const t = st.video;
      t.applyConstraints(SCREENS.limits(S))
        .catch(e => console.warn('[beam] applyConstraints', e.name))
        .then(() => setTimeout(() => { if (st.video === t) applyAllEncodings(); }, 400));
    }

    function ensureMixer() {
      if (st.ctx) { if (st.ctx.state === 'suspended') st.ctx.resume().catch(() => {}); return; }
      const AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) return;
      try { st.ctx = new AC({ latencyHint: 'interactive', sampleRate: 48000 }); }
      catch (e) { st.ctx = new AC(); }
      st.dest = st.ctx.createMediaStreamDestination();
      try { st.dest.channelCount = 2; } catch (e) { /* noop */ }
      st.sysGain = st.ctx.createGain();
      st.sysGain.gain.value = 0;
      st.sysGain.connect(st.dest);
      st.mixTrack = st.dest.stream.getAudioTracks()[0] || null;
      try { if (st.mixTrack) st.mixTrack.contentHint = 'music'; } catch (e) { /* noop */ }
      updateGains();
      st.ctx.resume().catch(() => {});
    }

    // Voices go out on their own track, so all this does is lower the movie while someone talks
    function updateGains() {
      if (!st.sysGain) return;
      const live = S.audio && !st.paused, duck = S.duck && st.talking;
      if (st.sysAudio && st.sysAudio.native) st.sysAudio.setGain(live ? (duck ? 0.38 : 1) : 0);
      st.sysGain.gain.setTargetAtTime(live ? (duck ? 0.38 : 1) : 0, st.ctx.currentTime, !live ? 0.01 : duck ? 0.07 : 0.3);
    }

    function connectSysAudio(track) {
      if (st.sysSrc) { try { st.sysSrc.disconnect(); } catch (e) { /* noop */ } st.sysSrc = null; }
      st.sysAudio = track || null;
      setTimeout(SOUND.refresh);
      if (track && st.ctx && !track.native) {
        st.sysSrc = st.ctx.createMediaStreamSource(new MediaStream([track]));
        st.sysSrc.connect(st.sysGain);
      }
    }

    function stopDisplay() {
      const d = st.display, labSrc = st.labSrc;
      st.display = null; st.video = null; st.labSrc = null;
      connectSysAudio(null);
      if (d) d.getTracks().forEach(t => { try { t.stop(); } catch (e) { /* noop */ } });
      if (labSrc) { try { labSrc.stop(); } catch (e) { /* noop */ } }
    }

    // src (test mode only): { stream, stop(), title } shared instead of a screen
    async function startShare(src) {
      const labSrc = src && src.stream ? src : null;
      if (!labSrc && !canShare) return;
      ensureMixer(); // inside the click, so audio is allowed to start
      const got = labSrc ? { stream: labSrc.stream, video: labSrc.stream.getVideoTracks()[0], audio: labSrc.stream.getAudioTracks()[0] || null } : await SCREENS.capture(S, toast);
      if (!got) return;
      const stream = got.stream, vt = got.video, at = got.audio;
      if (!vt) { labSrc.stop(); toast('No video in the selected source', 'bad'); return; }

      const wasLive = !!st.video;
      stopDisplay();
      st.display = stream; st.video = vt; st.paused = false; st.labSrc = labSrc; st.shared = got.shared || null;
      try { vt.contentHint = S.contentHint; } catch (e) { /* noop */ }
      vt.addEventListener('ended', () => { if (st.video === vt) stopShare(true); });
      connectSysAudio(at);
      updateGains();
      if (S.audio && !at && !labSrc && !NATIVE) toast('No audio is being shared. Use “Change source” and tick “Share tab audio” or “Share system audio”.', 'warn', 7000);

      setPreview();
      setLiveUi(true);

      if (wasLive) broadcast({ type: 'cut' });
      else if (S.countIn && st.viewers.size) countIn();
      st.viewers.forEach(v => {
        if (!(v.conn && v.conn.open)) return;
        // The link is already up: just hand it the picture
        if (linkAlive(v)) giveMine(v); else openLink(v);
      });
      if (!wasLive && !(S.countIn && st.viewers.size)) PARTY.reveal(el.preview); else if (wasLive) PARTY.pulse(el.preview);
      if (!NATIVE) warnEcho();
      tellState();
      broadcast({ type: 'state', live: true, paused: false });
      sendPeople();
      thumbs.poke(true);
      ensureStatsLoop();
    }

    // Sharing a whole screen's sound also picks up the voices playing on this PC.
    // Newer browsers leave this tab's sound out by themselves.
    function warnEcho() {
      const s = st.video && st.video.getSettings ? st.video.getSettings() : {};
      let ok = false;
      try { ok = !!navigator.mediaDevices.getSupportedConstraints().restrictOwnAudio; } catch (e) { /* noop */ }
      if (s.displaySurface === 'monitor' && st.sysAudio && !ok && !st.echoWarned && st.viewers.size) {
        st.echoWarned = true;
        toast('Tip: share a tab instead of the whole screen if viewers hear themselves echo in voice chat.', 'warn', 8000);
      }
    }

    function stopShare(fromBrowser) {
      const had = !!st.video;
      stopDisplay();
      st.paused = false;
      updateGains();
      el.preview.srcObject = null;
      st.shared = null; st.still = '';
      st.viewers.forEach(v => { const l = media(v); if (l) l.setVideo(null); });
      tellState();
      broadcast({ type: 'state', live: false });
      setLiveUi(false);
      const next = sel === HOST && allGuests()[0];
      if (next) look(next.cid);
      sendPeople();
      if (had) toast(fromBrowser ? 'Sharing stopped' : 'Stopped sharing');
    }

    function togglePause() {
      if (!st.video) return;
      st.paused = !st.paused;
      st.video.enabled = !st.paused;
      updateGains();
      el.paused.hidden = !st.paused;
      el.pause.querySelector('span').textContent = st.paused ? 'Resume' : 'Pause';
      el.pause.classList.toggle('on', st.paused);
      renderBar();
      broadcast({ type: 'state', live: true, paused: st.paused });
      sendPeople();
      if (!st.paused) PARTY.pulse(el.preview);
    }

    function setPreview() {
      const own = !!(st.video && st.video.native);
      $('#host').classList.toggle('own-screen', own);
      if (st.video && st.previewOn && !st.asleep && !own) {
        el.preview.srcObject = new MediaStream([st.video]);
        el.preview.play().catch(() => {});
      } else el.preview.srcObject = null;
      el.hiddenNote.hidden = !(st.video && !own && !st.previewOn);
      el.togglePrev.classList.toggle('active', !st.previewOn);
    }

    function setLiveUi(live) {
      el.empty.hidden = live;
      el.live.hidden = !live;
      if (live !== root.classList.contains('is-live')) st.liveAt = live ? Date.now() : 0;
      root.classList.toggle('is-live', live);
      [el.change, el.pause, el.stop, el.togglePrev].forEach(b => { b.hidden = !live; });
      stageButtons();
      el.go.hidden = live;
      if (!live && sel === HOST) ink.set(false);
      el.chip.hidden = !live;
      el.paused.hidden = true;
      el.pause.querySelector('span').textContent = 'Pause';
      el.pause.classList.remove('on');
      if (!live) { el.hiddenNote.hidden = true; el.chip.textContent = ''; }
      renderBar();
      renderViewers();
    }
    /** Drawing and snapshots need a picture: yours or a guest's */
    function stageButtons() { [el.snap, el.draw].forEach(b => { b.hidden = !st.video && sel === HOST; }); }
    // The left end of the bar: are you live, for how long, and who's there
    function renderBar() {
      const n = st.viewers.size, t = st.liveAt ? Math.floor((Date.now() - st.liveAt) / 1000) : 0, two = x => String(x).padStart(2, '0');
      const clock = (t >= 3600 ? Math.floor(t / 3600) + ':' + two(Math.floor(t / 60) % 60) : Math.floor(t / 60)) + ':' + two(t % 60);
      root.classList.toggle('is-paused', st.paused);
      $('#liveTitle').textContent = !st.video ? 'Not sharing' : st.paused ? 'Paused' : 'Live · ' + clock;
      $('#liveSub').textContent = n ? `${n} watching` : 'Nobody here yet';
    }
    setInterval(() => { if (st.video) renderBar(); }, 1000);

    el.start.addEventListener('click', () => startShare());
    el.go.addEventListener('click', () => { go('share'); startShare(); });
    el.change.addEventListener('click', () => startShare());
    el.stop.addEventListener('click', () => stopShare(false));
    el.pause.addEventListener('click', togglePause);
    el.togglePrev.addEventListener('click', () => { st.previewOn = !st.previewOn; setPreview(); });

    // ---------- link + sharing
    function linkUrl() {
      const u = new URL((NATIVE && NATIVE.link) || location.href);
      u.search = ''; u.hash = '';
      u.searchParams.set('w', roomId);
      if (S.hostName) u.searchParams.set('n', S.hostName);
      if (S.signal) u.searchParams.set('srv', S.signal);
      return u.toString();
    }
    function renderLink() {
      const url = linkUrl();
      el.link.value = url;
      el.wa.href = 'https://wa.me/?text=' + encodeURIComponent('Come watch with me 🍿 ' + url);
      if (!qrBox.hidden) renderQr();
    }
    const qrBox = $('#qrModal');
    function renderQr() {
      if (typeof qrcode !== 'function') { el.qr.textContent = 'QR unavailable'; return; }
      try {
        const q = qrcode(0, 'M');
        q.addData(linkUrl());
        q.make();
        el.qr.innerHTML = q.createSvgTag({ cellSize: 4, margin: 2, scalable: true });
      } catch (e) { el.qr.textContent = 'QR unavailable'; }
    }
    el.copy.addEventListener('click', async () => {
      const url = linkUrl();
      let ok = false;
      try { await navigator.clipboard.writeText(url); ok = true; }
      catch (e) { el.link.select(); try { ok = document.execCommand('copy'); } catch (e2) { ok = false; } }
      if (ok) {
        toast('Link copied ✓', 'ok', 1800);
        el.copy.querySelector('span').textContent = 'Copied';
        setTimeout(() => { el.copy.querySelector('span').textContent = 'Copy'; }, 1600);
      } else toast('Select the link and copy it manually', 'warn');
    });
    el.link.addEventListener('focus', () => el.link.select());
    if (navigator.share) {
      el.share.hidden = false;
      el.share.addEventListener('click', () => {
        navigator.share({ title: 'Watch with me', text: 'Come watch with me 🍿', url: linkUrl() }).catch(() => {});
      });
    }
    const qrShow = on => { if (on) { renderQr(); qrBox.hidden = false; void qrBox.offsetWidth; } qrBox.classList.toggle('show', on); if (!on) setTimeout(() => { qrBox.hidden = !qrBox.classList.contains('show'); }, 200); };
    el.qrBtn.addEventListener('click', () => qrShow(true));
    $('#qrClose').addEventListener('click', () => qrShow(false));
    qrBox.addEventListener('pointerdown', e => { if (e.target === qrBox) qrShow(false); });
    window.addEventListener('keydown', e => { if (e.key === 'Escape' && qrBox.classList.contains('show')) qrShow(false); });
    $('#emptyCopy').addEventListener('click', () => el.copy.click());
    el.newLink.addEventListener('click', () => {
      if (!confirm('Create a new invite link?\n\nThe old link will stop working and current viewers will be disconnected.')) return;
      roomId = randId();
      store.set('beam.room', roomId);
      broadcast({ type: 'kick' });
      [...st.viewers.values()].forEach(v => dropViewer(v, false));
      st.everOpen = false; st.idRetries = 0; st.retryN = 0;
      renderLink();
      createPeer();
      toast('New link created. Send it again 💌', 'ok');
    });
    async function restartNet() {
      $('#applyNetBtn').classList.remove('btn-primary');
      await fetchTurn();
      st.everOpen = false; st.idRetries = 0; st.retryN = 0;
      [...st.viewers.values()].forEach(v => dropViewer(v, false));
      renderLink();
      createPeer();
    }
    $('#applyNetBtn').addEventListener('click', async () => {
      if (st.viewers.size && !confirm('Reconnect with the new connection settings?\n\nViewers will reconnect automatically.')) return;
      await restartNet();
      testRelay();
    });

    // ---------- viewer list + stats
    function viewerEl(v) {
      if (v.el) return v.el;
      const d = document.createElement('div');
      d.className = 'viewer';
      d.innerHTML = `<div class="viewer-top">
          <div class="avatar">${v.n}</div>
          <div class="viewer-who"><div class="viewer-name"></div><div class="viewer-state"><i class="dot"></i><span></span></div></div>
          <button class="icon-btn" data-mute></button>
          <button class="icon-btn" data-kick title="Disconnect this viewer" aria-label="Disconnect"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6L6 18"/></svg></button>
        </div>
        <div class="vstats"></div><div class="vwarn" hidden></div>`;
      d.querySelector('.viewer-name').textContent = label(v);
      d.querySelector('[data-mute]').addEventListener('click', () => faces.tap(v.cid));
      d.querySelector('[data-kick]').addEventListener('click', () => { send(v, { type: 'kick' }); setTimeout(() => dropViewer(v, false), 150); toast(`${label(v)} disconnected`); });
      v.el = d;
      return d;
    }

    function viewerStatus(v) {
      if (!v.v2) return ['warn', 'Has an old page open. Ask them to refresh'];
      const s = media(v) ? pcState(media(v).pc) : 'none';
      const path = v.out && v.out.path ? ' · ' + v.out.path : '';
      const g = v.sees === HOST ? null : allGuests().find(x => x.cid === v.sees);
      if (g && s === 'connected') return ['ok', `Watching ${vname(g)}'s screen` + (v.via ? ' · through you' : '') + (v.share ? ' · sharing' : '')];
      if (v.share && s === 'connected') return ['ok', 'Sharing their screen' + (st.video ? ' · watching yours' : '')];
      if (s === 'connected') return ['ok', (!st.video ? 'Ready and waiting' : st.paused ? 'Paused' : 'Watching') + path];
      if (s === 'disconnected') return ['warn', 'Unstable · recovering…'];
      if (s === 'failed') return ['bad', 'Connection failed · retrying'];
      return ['warn', 'Connecting…'];
    }

    function renderViewers() {
      const n = st.viewers.size;
      el.count.textContent = n;
      el.count.classList.toggle('on', n > 0);
      el.empty2.hidden = n > 0;
      st.viewers.forEach(v => {
        const d = viewerEl(v);
        if (!d.parentNode) el.list.appendChild(d);
        const [k, text] = viewerStatus(v);
        const stEl = d.querySelector('.viewer-state');
        stEl.className = 'viewer-state ' + k;
        stEl.querySelector('span').textContent = text;
        const mb = d.querySelector('[data-mute]'), ms = v.blocked ? 'off' : v.mic ? 'on' : '';
        if (mb.dataset.mute !== ms || !mb.firstChild) {
          mb.dataset.mute = ms;
          mb.innerHTML = SOC.svg(v.mic && !v.blocked ? VOICE.MIC_ON : VOICE.MIC_OFF);
          mb.title = v.blocked ? 'Let them talk again' : 'Mute them for everyone';
          mb.setAttribute('aria-label', mb.title);
        }
        const o = v.out, t = v.theirs;
        const live = !!(st.video && v.sees === HOST && o && media(v) && pcState(media(v).pc) === 'connected');
        const box = d.querySelector('.vstats');
        box.hidden = !live;
        if (live) {
          const cells = [
            ['Delay', t && t.delay ? '~' + t.delay + ' ms' : '–'],
            ['Ping', o.rtt != null ? o.rtt + ' ms' : '–'],
            ['Loss', t && t.loss != null ? t.loss.toFixed(1) + '%' : '–'],
            ['Sending', fmtRate(o.kbps)],
            ['Picture out', o.w ? `${shortRes(o.w, o.h)}${o.fps != null ? ' @' + o.fps : ''}` : '–'],
            ['On their screen', t && t.w ? `${shortRes(t.w, t.h)}${t.fps != null ? ' @' + t.fps : ''}` : '–']
          ];
          box.innerHTML = cells.map(([a, b]) => `<div class="vstat"><b>${b}</b><span>${a}</span></div>`).join('');
        }
        const w = d.querySelector('.vwarn');
        let warn = '';
        if (live && o.qlr === 'cpu') warn = '⚠ Your PC can\'t keep up encoding. Try a lower profile or H.264.';
        else if (live && o.qlr === 'bandwidth') warn = '⚠ Network is limiting quality. Try Smooth or Speed.';
        else if (live && t && t.loss > 5) warn = '⚠ Their connection is dropping packets. Try a lower profile.';
        w.hidden = !warn; w.textContent = warn;
      });
    }

    function updateChip() {
      if (!st.video) return;
      let o = null;
      st.viewers.forEach(v => { if (!o && v.out && v.out.w) o = v.out; });
      if (o) el.chip.textContent = `${o.w}×${o.h} · ${o.fps != null ? o.fps : '–'}fps · ${fmtRate(o.kbps)}`;
      else {
        const s = st.video.getSettings ? st.video.getSettings() : {};
        el.chip.textContent = s.width ? `${s.width}×${s.height} · ${Math.round(s.frameRate || S.fps)}fps · ready` : 'ready';
      }
    }

    function ensureStatsLoop() {
      if (st.statsTimer) return;
      st.statsTimer = setInterval(statsTick, 1000);
    }
    let ticking = false;
    async function statsTick() {
      if (ticking) return;
      ticking = true;
      try {
        for (const v of st.viewers.values()) {
          const link = v.link, cam = media(v);
          if (!cam || pcState(cam.pc) === 'closed') { v.out = null; continue; }
          try { const o = await readStats(cam.pc, 'out', v.out, cam.mids); if (media(v) === cam) v.out = o; } catch (e) { /* closed mid-read */ }
          // The viewer adds this to its own numbers to work out the total delay
          if (st.video && v.out && v.out.sendMs != null) link.fast({ t: 'ms', v: Math.round(v.out.sendMs) });
        }
        if (st.video && Math.abs(targetScale() - st.lastScale) > 0.01) applyAllEncodings();
        renderViewers();
        updateChip();
        if (NATIVE) { const v = [...st.viewers.values()].find(x => x.out && x.out.w); tell('stats', v ? { out: v.out, theirs: v.theirs } : null); }
        if (!st.viewers.size && !st.video) { clearInterval(st.statsTimer); st.statsTimer = null; }
      } finally { ticking = false; }
    }

    function flashTitle(e) {
      document.title = `${e} Beam`;
      clearTimeout(st.titleTimer);
      st.titleTimer = setTimeout(() => { document.title = 'Beam · Watch together'; }, 4000);
    }

    window.addEventListener('beforeunload', e => {
      if (st.video && st.viewers.size) { e.preventDefault(); e.returnValue = ''; }
    });
    window.addEventListener('pagehide', () => broadcast({ type: 'state', live: false }));

    // ---------- hidden test mode (tap the Beam logo 7×)
    // Streams a test pattern / sample film / video file to real viewers, no
    // screen picker needed, and can fill the room with pretend viewers.
    let labCard = null, labSec = null, bots = null;
    const labBtn = document.createElement('button');
    labBtn.className = 'btn btn-ghost btn-sm lab-top';
    labBtn.innerHTML = '🧪 <span>Test</span>';
    labBtn.hidden = !store.get('beam.lab', false);
    labBtn.addEventListener('click', () => toggleLab());
    $('.topbar-right').prepend(labBtn);
    SOC.Test.secretTaps($('.brand'), 7, n => toast(`${n} more tap${n > 1 ? 's' : ''} for test mode`, '', 700), () => {
      store.set('beam.lab', true);
      labBtn.hidden = false;
      toggleLab(true);
      toast('🧪 Test mode unlocked', 'ok', 2000);
    });

    function botsOn() {
      if (bots) return bots;
      bots = SOC.Test.Bots({
        onChat(m) { pushChat(m); chat.add(m, false); broadcast({ type: 'chat', m }); },
        onReact(def, name) { showRx(def, { name }); broadcast({ type: 'react', e: def.id, name, from: 'bot' }); }
      });
      return bots;
    }
    async function labMovie(file) {
      const v = document.createElement('video');
      v.playsInline = true; v.loop = true; v.preload = 'auto';
      let url, title;
      if (file) { url = URL.createObjectURL(file); title = file.name; }
      else { const s = SOC.Test.randomSample(); url = s.url; title = s.title; v.crossOrigin = 'anonymous'; }
      v.src = url;
      toast('Loading “' + title + '”…', '', 2200);
      const stop = () => { v.pause(); v.removeAttribute('src'); try { v.load(); } catch (e) { /* noop */ } if (file) URL.revokeObjectURL(url); };
      try {
        await new Promise((res, rej) => {
          v.addEventListener('loadeddata', res, { once: true });
          v.addEventListener('error', () => rej(new Error('load')), { once: true });
          setTimeout(() => rej(new Error('timeout')), 20000);
        });
        await v.play();
        const cap = v.captureStream ? v.captureStream() : v.mozCaptureStream();
        if (!cap.getVideoTracks().length) await new Promise(r => setTimeout(r, 400));
        return { stream: cap, stop, title };
      } catch (e) {
        stop();
        toast(file ? 'Couldn\'t play that file.' : 'Couldn\'t load a sample film (offline or blocked). Try a video file.', 'bad', 5000);
        return null;
      }
    }
    async function labShare(kind, file) {
      let src = null;
      if (kind === 'pattern') src = Object.assign(SOC.Test.pattern(1280, 720, 30), { title: 'Test pattern' });
      else if (kind === 'portrait') src = Object.assign(SOC.Test.pattern(720, 1280, 30), { title: 'Portrait pattern' });
      else src = await labMovie(file);
      if (!src) return;
      await startShare(src);
      toast('🧪 Sharing ' + src.title, 'ok', 2000);
    }
    function toggleLab(open) {
      if (labCard && open === false) { $('.set-tab[data-sec="lab"]').remove(); labSec.remove(); labCard = null; go(tab === 'settings' ? 'share' : tab, 'stream'); return; }
      if (labCard) { go('settings', 'lab'); return; }
      labCard = document.createElement('section');
      labCard.className = 'card lab-card';
      labCard.innerHTML = `
        <div class="card-head"><h3>🧪 Test mode</h3></div>
        <p class="hint lab-note">Stream test videos to your real viewers without picking a screen, and fake a busy room.</p>
        <div class="sub-head">Share a test source</div>
        <div class="lab-grid">
          <button class="lab-opt" data-src="pattern"><b>Test pattern</b><span>16:9 · moving clock</span></button>
          <button class="lab-opt" data-src="movie"><b>Random film</b><span>free sample, with sound</span></button>
          <button class="lab-opt" data-src="file"><b>Video file</b><span>from this computer</span></button>
          <button class="lab-opt" data-src="portrait"><b>Portrait</b><span>9:16 · tests rotation</span></button>
        </div>
        <input type="file" accept="video/*" hidden data-file>
        <div class="sub-head">Pretend viewers (everyone sees them)</div>
        <div class="toggle-row"><div><div class="t-title">Chat</div><div class="t-sub">A message every few seconds</div></div><label class="switch"><input type="checkbox" data-bot="chat"><span></span></label></div>
        <div class="toggle-row"><div><div class="t-title">Reactions</div><div class="t-sub">Little bursts from others</div></div><label class="switch"><input type="checkbox" data-bot="rx"><span></span></label></div>
        <div class="lab-grid">
          <button class="btn btn-ghost btn-sm" data-act="msg">Send a message</button>
          <button class="btn btn-ghost btn-sm" data-act="storm">Reaction storm</button>
        </div>
        <div class="sub-head">Open a viewer</div>
        <div class="lab-grid">
          <button class="btn btn-ghost btn-sm" data-act="viewer">Viewer in a new tab</button>
          <button class="btn btn-ghost btn-sm" data-act="solo">Solo test player</button>
        </div>
        <button class="link-btn lab-off" data-act="off">Hide the Test button</button>`;
      labSec = section('lab', 'Test mode', '<path d="M9 3h6M10 3v6l-5 9a2 2 0 0 0 1.8 3h10.4A2 2 0 0 0 19 18l-5-9V3"/>');
      labSec.append(labCard);
      const q = s => labCard.querySelector(s);
      const fileIn = q('[data-file]');
      labCard.querySelectorAll('[data-src]').forEach(b => b.addEventListener('click', () => {
        if (b.dataset.src === 'file') fileIn.click(); else labShare(b.dataset.src);
      }));
      fileIn.addEventListener('change', () => { const f = fileIn.files && fileIn.files[0]; fileIn.value = ''; if (f) labShare('file', f); });
      const chatT = q('[data-bot="chat"]'), rxT = q('[data-bot="rx"]');
      chatT.checked = !!(bots && bots.chatOn); rxT.checked = !!(bots && bots.rxOn);
      chatT.addEventListener('change', () => botsOn().setChat(chatT.checked));
      rxT.addEventListener('change', () => botsOn().setReactions(rxT.checked));
      q('[data-act="msg"]').addEventListener('click', () => botsOn().say());
      q('[data-act="storm"]').addEventListener('click', () => botsOn().storm());
      q('[data-act="viewer"]').addEventListener('click', () => window.open(linkUrl(), '_blank'));
      q('[data-act="solo"]').addEventListener('click', () => window.open(location.pathname + '?lab=1', '_blank'));
      q('[data-act="off"]').addEventListener('click', () => {
        if (bots) bots.stop();
        store.set('beam.lab', false);
        labBtn.hidden = true;
        toggleLab(false);
        toast('Test mode hidden. Tap the logo 7× to bring it back.', '', 3000);
      });
      go('settings', 'lab');
    }

    // ---------- go
    const imported = importTurn();
    renderLink();
    sendPeople();
    syncMic();
    ambient.set(S.ambient);
    setLiveUi(false);
    renderUnread();
    relayState('', hasRelay() ? 'Relay saved in this browser' : 'No relay set up');
    fetchTurn().finally(createPeer);
    if (imported) relaySaved();

    // What the Windows and Android apps may do from their overlays
    if (NATIVE && NATIVE.host) {
      const defOf = id => SOC.Reactions.get(id);
      NATIVE.host({
        react: id => { const d = defOf(id); if (d) { SOC.Recent.bump(d.id); react(d); } },
        say: (t, re) => { t = SOC.cleanText(t); if (t) say(t, re); },
        mrx: (id, e) => reactTo('host', hostName(), id, e), seen: ids => markSeen('host', hostName(), ids),
        typing: () => broadcast({ type: 'typing', name: hostName(), from: 'host' }),
        mic: on => (on == null ? hub.mic.toggle() : hub.mic.set(!!on)),
        ink: raw => { const d = PARTY.cleanInk(raw); if (d && st.video) shareInk(Object.assign(d, { from: 'host', n: hostName() })); },
        vote: i => { if (st.poll && st.poll.vote('host', i)) { sendPoll(); allVoted(); } },
        start: () => startShare(), stop: () => stopShare(false), pause: on => { if (st.video && (on == null || !!on !== st.paused)) togglePause(); },
        draw: toggleDraw, chat: toggleChat, section, go, menu: () => micMenu.close(),
        back() { // Android's back gesture, one layer at a time
          if (chat.close()) return true;
          if (micMenu.isOpen) micMenu.close(); else if (picker.isOpen) picker.close(); else if (full) guestFull(false); else if (ink.on) ink.set(false); else if ($('#host').dataset.tab !== 'share') go('share'); else return false;
          return true;
        },
        mute: cid => { const p = [...st.viewers.values()].find(x => x.cid === cid); if (p) faces.tap(cid); },
        /** Nobody is looking at the window: stop drawing the preview */
        sleep: on => { if (st.asleep !== !!on) { st.asleep = !!on; setPreview(); ambient.set(!on && S.ambient); } },
        history: () => st.chat.slice(-60), setting: onSetting, settings: S, sync: () => { syncControls(); renderProfiles(); }, toast, link: linkUrl, state: tellState, resized: applyAllEncodings, people: () => tell('people', people()),
        get relayReady() { return hasRelay(); }
      });
    }
  }

  // ==========================================================================
  //  VIEWER (phone)
  // ==========================================================================
  function Viewer() {
    $('#viewer').hidden = false;
    document.body.classList.add('mode-viewer');
    const hostName = (params.get('n') || '').trim().slice(0, 24);
    const signal = params.get('srv') || '';

    const el = {
      player: $('#player'), video: $('#remote'), state: $('#stateScreen'), stateTitle: $('#stateTitle'),
      stateText: $('#stateText'), stateIcon: $('#stateIcon'), spinner: $('#stateSpinner'), join: $('#joinBtn'),
      retry: $('#retryBtn'), unmute: $('#unmuteCta'), status: $('#vStatus'), chip: $('#vChip'),
      mute: $('#muteBtn'), fit: $('#fitBtn'), info: $('#infoBtn'), fs: $('#fsBtn'), sheet: $('#infoSheet'),
      statsGrid: $('#vStatsGrid'), reactLayer: $('#viewReactions'), stage: $('#stageV'),
      chatBtn: $('#chatBtn'), badge: $('#chatBadge'), dock: $('#chatDock'), dockClose: $('#dockClose'),
      dockSub: $('#dockSub'), me: $('#meBtn'), floats: $('#chatFloats'), nameInput: $('#nameInput'),
      joinName: $('#joinName'), stateChat: $('#stateChatBtn'),
      mic: $('#micBtn'), stateMic: $('#stateMicBtn'), tools: $('#toolsBtn'), toolSheet: $('#toolsSheet'),
      share: $('#vShare'), stateShare: $('#stateShareBtn'), mineSheet: $('#mineSheet')
    };
    VOICE.Speaker.add(el.video);

    const st = {
      peer: null, conn: null, joined: false, kicked: false,
      retryTimer: null, peerRetryTimer: null, peerRetryN: 0,
      hostLive: null, hostPaused: false, hostName, mediaOk: false, wantMuted: false,
      stats: null, statsTimer: null, statsN: 0, wake: null, discTimer: null, noStreamTimer: null,
      buffer: store.get('beam.buffer', 'auto'), extra: 0, calm: 0, lip: 0, calmUntil: 0, sendMs: null, delay: null, revealed: false, counting: false, idleTimer: null, mode: 'join',
      myName: SOC.cleanName(store.get('beam.name', '')), chatOpen: false, unread: 0, watching: 0
    };
    const wire = SOC.Wire();
    // Stable per-phone id, so 'my messages' survive reloads and reconnects
    let CID = store.get('beam.cid', '');
    if (!/^[a-z0-9]{6,16}$/.test(CID)) { CID = SOC.rid(12); store.set('beam.cid', CID); }
    const tx = msg => !!(st.conn && st.conn.open && wire.send(st.conn, msg));
    // Toasts must live inside the player, or they vanish in fullscreen
    el.player.appendChild($('#toasts'));
    el.nameInput.value = st.myName;

    const who = () => st.hostName || hostName;
    el.stateTitle.textContent = who() ? `${who()} invited you to watch` : 'You\'re invited to watch';
    document.title = who() ? `Watch ${who()} · Beam` : 'Watch · Beam';

    function tellState() {
      tell('state', {
        joined: st.joined && !st.kicked, mode: st.mode, live: st.mode === 'hidden', connected: !!(st.conn && st.conn.open), mic: talk.mic.on, host: who(), w: el.video.videoWidth, h: el.video.videoHeight,
        mine: { live: !!my.got, paused: my.paused, viewers: cast.count, mic: talk.mic.on, starting: talk.mic.starting, name: st.myName, shared: my.got ? my.got.shared : null }
      });
    }
    function setState(mode, title, text) {
      st.mode = mode;
      if (NATIVE) setTimeout(tellState);
      el.player.classList.toggle('covered', mode !== 'hidden');
      el.player.classList.toggle('blocking', !(mode === 'hidden' || mode === 'paused' || (mode === 'waitingShare' && st.mediaOk)));
      el.player.classList.toggle('in-room', !!(st.lab || (st.conn && st.conn.open)));
      if (mode === 'hidden') { el.state.classList.add('gone'); scheduleIdle(); return; }
      el.state.classList.remove('gone');
      el.state.classList.toggle('soft', mode === 'paused' || (mode === 'waitingShare' && st.mediaOk));
      el.stateTitle.textContent = title;
      el.stateText.textContent = text || '';
      el.join.hidden = mode !== 'join';
      el.joinName.hidden = mode !== 'join';
      const lounge = ['waitingShare', 'paused'].includes(mode) && !!(st.conn && st.conn.open);
      el.stateChat.hidden = !lounge || st.chatOpen;
      el.stateMic.hidden = !lounge;
      st.lounge = lounge; renderMine();
      el.retry.hidden = !['waitingHost', 'blocked', 'ended', 'error'].includes(mode);
      el.retry.textContent = mode === 'ended' ? 'Rejoin' : 'Try again now';
      const spin = ['connecting', 'waitingHost', 'waitingShare', 'blocked'].includes(mode);
      el.spinner.hidden = !spin;
      el.stateIcon.hidden = spin;
      showControls();
    }

    function setStatus(kind, text) { setPill(el.status, kind, text); }

    // Decide what to show from the current connection facts.
    function refresh() {
      if (st.kicked || !st.joined) return;
      const on = cur();
      if (on.live === false || !st.mediaOk) st.revealed = false;
      if (st.lab) {
        setStatus('live', 'TEST');
        if (st.mediaOk) { setState('hidden'); if (!st.revealed) { st.revealed = true; PARTY.reveal(el.video); } } else setState('connecting', 'Loading test video…', '');
        return;
      }
      const connOpen = !!(st.conn && st.conn.open);
      if (st.wait) {
        setStatus('warn', 'Waiting');
        setState('waitingHost', 'Almost in', `Waiting for ${who() || 'the host'} to let you in…`);
      } else if (on.live && on.paused) {
        setStatus('warn', 'Paused');
        setState('paused', 'Paused', `${on.name} paused the stream. It'll resume right here.`);
      } else if (on.live && st.mediaOk) {
        liveStatus();
        const resumed = st.mode === 'paused';
        setState('hidden');
        if (!st.revealed) { st.revealed = true; if (!st.counting) PARTY.reveal(el.video); }
        else if (resumed) PARTY.pulse(el.video);
      } else if (on.live) {
        setStatus('warn', 'Starting…');
        if (sel === HOST) setState('connecting', 'Starting stream…', 'Almost there.');
        else setState('connecting', `Opening ${on.name}'s screen…`, seeN > 1 ? 'Taking another way there. One moment.' : 'Almost there.');
      } else if (connOpen && on.live === false) {
        setStatus('ok', 'Connected');
        setState('waitingShare', 'Connected 🎉', my.got ? 'Everyone here can see your screen.' : `Waiting for ${who() || 'the host'} to start sharing…`);
      } else if (connOpen) {
        setStatus('ok', 'Connected');
        setState('connecting', 'Connected', 'Getting ready…');
      }
    }

    // ---------- peer + connection
    function createPeer() {
      clearTimeout(st.peerRetryTimer);
      if (st.peer && !st.peer.destroyed) { try { st.peer.destroy(); } catch (e) { /* noop */ } }
      let p;
      try { p = new Peer(peerOpts(signal, DEFAULT_ICE, false)); }
      catch (e) { setState('error', 'Something went wrong', e.message); return; }
      st.peer = p;
      p.on('open', () => { if (st.peer !== p) return; st.peerRetryN = 0; connectHost(); });
      p.on('call', call => { try { call.close(); } catch (e) { /* noop */ } });
      p.on('connection', c => { try { c.close(); } catch (e) { /* noop */ } });
      p.on('disconnected', () => { if (st.peer !== p || p.destroyed) return; schedulePeerRetry(p); });
      p.on('error', err => onPeerError(p, err));
    }

    function schedulePeerRetry(p, delay) {
      clearTimeout(st.peerRetryTimer);
      const d = delay != null ? delay : Math.min(800 * Math.pow(1.6, st.peerRetryN++), 10000);
      st.peerRetryTimer = setTimeout(() => {
        if (st.peer !== p || st.kicked) return;
        if (p.destroyed) createPeer();
        else if (p.disconnected) { try { p.reconnect(); } catch (e) { createPeer(); } }
      }, d);
    }

    function onPeerError(p, err) {
      if (st.peer !== p) return;
      const t = err && err.type;
      if (t === 'peer-unavailable') {
        const c = st.conn; st.conn = null;
        if (c) { try { c.close(); } catch (e) { /* noop */ } }
        if (!st.mediaOk && !st.kicked) {
          setStatus('warn', 'Waiting');
          setState('waitingHost', `Waiting for ${who() || 'the host'}…`, 'They\'re not online yet. This page connects automatically as soon as they open Beam.');
        }
        scheduleConnect(3000);
        return;
      }
      if (t === 'unavailable-id') { schedulePeerRetry(p, 300); return; }
      if (t === 'browser-incompatible') { setState('error', 'Browser not supported', 'Please open this link in Chrome or Safari.'); return; }
      if (NET_ERRORS.includes(t)) {
        if (!st.mediaOk) {
          setStatus('warn', 'Reconnecting');
          setState('connecting', 'Reconnecting…', navigator.onLine ? 'Hang tight, getting you back in.' : 'You seem to be offline. Check your internet.');
        }
        schedulePeerRetry(p);
      }
    }

    function scheduleConnect(ms) {
      clearTimeout(st.retryTimer);
      st.retryTimer = setTimeout(connectHost, ms);
    }

    function deviceLabel() {
      if (NATIVE && NATIVE.device) return NATIVE.device;
      const ua = navigator.userAgent;
      if (/iPad/.test(ua) || (/Macintosh/.test(ua) && navigator.maxTouchPoints > 1)) return 'iPad';
      if (/iPhone|iPod/.test(ua)) return 'iPhone';
      if (/Android/.test(ua)) return 'Android';
      return 'Browser';
    }

    function connectHost() {
      clearTimeout(st.retryTimer);
      if (st.kicked || !st.joined) return;
      const p = st.peer;
      if (!p || p.destroyed) { createPeer(); return; }
      if (p.disconnected || !p.open) { schedulePeerRetry(p, 500); return; }
      if (st.conn && st.conn.open) return;
      if (st.conn) { const c = st.conn; st.conn = null; try { c.close(); } catch (e) { /* noop */ } }
      let conn;
      try { conn = p.connect(ROOM_PREFIX + room, { reliable: true, serialization: 'json', metadata: { v: VERSION, device: deviceLabel(), name: st.myName, cid: CID, ms: 1 } }); }
      catch (e) { conn = null; }
      if (!conn) { scheduleConnect(2000); return; }
      st.conn = conn;
      let opened = false;
      if (!st.mediaOk && st.mode === 'connecting' && !st.failN) {
        setState('connecting', 'Connecting…', `Opening a link to ${who() || 'the host'}…`);
      }
      // Signaling reached the host (no peer-unavailable) but the P2P link
      // never opened: NAT / firewall. Say so instead of spinning forever.
      const failed = () => {
        st.failN = (st.failN || 0) + 1;
        if (!st.mediaOk && !st.kicked) {
          setStatus('bad', 'Can\'t connect');
          setState('blocked', `Can't reach ${who() || 'the host'} directly`,
            'Your networks are blocking a direct connection. Still retrying… Try switching your phone between Wi-Fi and mobile data, or ask them to add a TURN relay in Beam → Connection & advanced.');
        }
      };
      const timeout = setTimeout(() => {
        if (st.conn === conn && !conn.open) {
          st.conn = null; try { conn.close(); } catch (e) { /* noop */ }
          failed();
          scheduleConnect(300);
        }
      }, 15000);
      conn.on('open', () => {
        clearTimeout(timeout);
        if (st.conn !== conn) return;
        opened = true; st.failN = 0; st.wait = false;
        const up = l => ['new', 'connecting', 'connected'].includes(pcState(l.pc));
        tx({ type: 'join', has: up(link) && (!screenLink.pc || up(screenLink)), share: !!my.got });
        tx({ type: 'see', id: sel, has: sel === HOST || up(peerLink) });
        if (my.got) tx({ type: 'share', on: true, paused: my.paused, sync: 1 });
        if (talk.mic.on) tx({ type: 'mic', on: true });
        const mine = SOC.Reactions.mine();
        mine.forEach(d => tx({ type: 'rdefs', list: [d] }));
        refresh();
        armNoStream();
      });
      conn.on('data', d => {
        if (st.conn !== conn) return;
        st.heardAt = performance.now();
        const m = wire.recv(conn, d);
        if (m) onMsg(m);
      });
      conn.on('close', () => {
        clearTimeout(timeout);
        if (st.conn !== conn) return;
        st.conn = null;
        if (st.kicked) return;
        if (!opened) failed();
        else if (!st.mediaOk) { setStatus('warn', 'Reconnecting'); setState('connecting', 'Reconnecting…', 'Hang tight, getting you back in.'); }
        scheduleConnect(1200);
      });
      conn.on('error', () => { /* close follows */ });
    }

    function onMsg(d) {
      switch (d.type) {
        case 'hello':
          if (d.name) st.hostName = String(d.name).slice(0, 24);
          st.wait = false;
          st.mx = !!d.mx;
          if (!((d.v | 0) >= VERSION)) {
            st.kicked = true;
            teardown();
            setStatus('warn', 'Update needed');
            setState('error', 'Beam was updated', `Ask ${who() || 'the host'} to refresh Beam on their computer, then tap below.`);
            break;
          }
          st.multi = !!d.ms; st.guestsOk = d.guests !== false;
          st.hostLive = !!d.live; st.hostPaused = !!d.paused;
          renderMine();
          settle();
          break;
        case 'state': {
          if (sel === HOST) expectGap();
          const began = d.live && st.hostLive === false;
          st.hostLive = !!d.live; st.hostPaused = !!d.paused;
          if (st.hostLive && sel === HOST) armNoStream();
          if (began && sel !== HOST) offers.set(HOST, toast(`🖥️ ${who() || 'The host'} is sharing now`, 'ok', 8000, { label: 'Watch', fn: () => see(HOST) }));
          settle();
          break;
        }
        case 'react': {
          const def = SOC.Reactions.get(d.e);
          if (def) { showRx(def, { name: SOC.cleanName(d.name) }); tellRoom('react', { def, name: SOC.cleanName(d.name) }); }
          break;
        }
        case 'chat': if (d.m && typeof d.m === 'object') onChat(d.m, false); break;
        case 'history': if (Array.isArray(d.list)) d.list.slice(-80).forEach(m => onChat(m, true)); break;
        case 'mrx': {
          const rx = MSGS.cleanRx(d.rx), id = String(d.id || '').slice(0, 16), m = vlog.get(id), by = d.by || {}, def = SOC.Reactions.get(by.e), n = SOC.cleanName(by.n) || 'Someone';
          chat.rx(id, rx);
          if (!m) break;
          m.rx = rx;
          const mine = !!by.on && m.from === CID && by.f !== CID;
          tellRoom('mrx', { id, rx, by: { f: String(by.f || ''), n, e: String(by.e || ''), on: !!by.on }, mine, text: m.text });
          if (mine) { SOUND.reaction(def); if (!st.chatOpen) toast(MSGS.said(n, def, m.text), '', 2800); }
          break;
        }
        case 'mseen': {
          const ids = MSGS.cleanIds(d.ids), n = SOC.cleanName(d.n) || 'Guest', f = String(d.f || '').slice(0, 40);
          ids.forEach(id => { const m = vlog.get(id); if (m) { m.seen = m.seen || []; if (!m.seen.some(x => x[0] === f)) m.seen.push([f, n]); } });
          chat.seen(ids, n, f);
          tellRoom('mseen', { ids, n, f });
          break;
        }
        case 'typing': if (d.from !== myId()) { chat.setTyping(SOC.cleanName(d.name) || 'Someone'); tellRoom('typing', { name: SOC.cleanName(d.name) || 'Someone' }); } break;
        case 'rdefs': if (Array.isArray(d.list)) d.list.slice(0, 60).forEach(def => SOC.Reactions.add(def, false)); break;
        case 'room': st.watching = Math.max(0, d.n | 0); renderDockSub(); break;
        case 'rtc':
          if (typeof d.p === 'string') { // a guest's screen: theirs to us, or ours to them
            if (!d.o) cast.onMsg(d.p, d); else if (d.p === sel) { if (d.k === 'offer') expectGap(); peerLink.onMsg(d); }
            break;
          }
          if (d.k === 'offer' && sel === HOST) expectGap();
          (d.x ? screenLink : link).onMsg(d);
          break;
        case 'cut': if (sel === HOST) { expectGap(); PARTY.pulse(el.video); } break;
        case 'seer': if (my.got) { if (d.on) cast.add(String(d.id)); else cast.drop(String(d.id)); } break;
        case 'seers': if (my.got && Array.isArray(d.list)) { const l = d.list.slice(0, 40).map(String); l.forEach(id => { if (!cast.has(id)) cast.add(id); }); cast.ids().forEach(id => { if (!l.includes(id)) cast.drop(id); }); } break;
        case 'share': if (!d.on && my.got) { stopMine(); toast(`${who() || 'The host'} switched off sharing for guests`, 'warn', 5000); } break;
        case 'thumb': stills.set(String(d.id), SCREENS.cleanStill(d.d)); renderScreens(); break;
        case 'asked': tellRoom('ask', { name: SOC.cleanName(d.n) || 'Someone' }); toast(`✋ ${SOC.cleanName(d.n) || 'Someone'} asked you to pause`, 'warn', 9000, my.got && !my.paused ? { label: 'Pause', fn: () => { if (!my.paused) pauseMine(); } } : null); break;
        case 'people': if (Array.isArray(d.list)) onPeople(d.list); break;
        case 'vforce':
          talk.mic.block(!!d.on);
          toast(d.on ? `${who() || 'The host'} muted your mic` : 'You can talk again', d.on ? 'warn' : 'ok', 2600);
          break;
        case 'ink': {
          const i = PARTY.cleanInk(d);
          if (!i) break;
          i.from = String(d.from || '').slice(0, 20); i.n = SOC.cleanName(d.n);
          if (i.s === CID) tellRoom('ink', i); else if (i.s === sel) ink.remote(i, i.n);
          break;
        }
        case 'count':
          st.counting = true;
          picker.close();
          PARTY.countdown(el.stage, d.n, () => { st.counting = false; if (cur().live && st.mediaOk) PARTY.reveal(el.video); }).then(() => { st.counting = false; });
          break;
        case 'poll': cards.poll(d.p); st.pollId = d.p && d.p.id; tellRoom('poll', d.p); break;
        case 'ready': cards.ready(d.r); tellRoom('ready', d.r); break;
        case 'wait': st.wait = true; refresh(); break;
        case 'joined': {
          const n = SOC.cleanName(d.n) || 'Someone';
          SOUND.join();
          if (SOUND.settings.big) notices.join(n, st.watching ? `${st.watching + 1} watching` : ''); else toast(`👋 ${n} joined`, 'ok');
          break;
        }
        case 'closing': toast(d.s > 0 ? `⏳ ${who() || 'The host'} closes the room in ${d.s > 50 ? 'a minute' : (d.s | 0) + ' seconds'}` : 'The room stays open', d.s > 0 ? 'warn' : 'ok', d.s > 0 ? 8000 : 2400); break;
        case 'kick':
          st.kicked = true; st.wait = false;
          stopMine();
          teardown();
          if (st.wake) st.wake.release().catch(() => {});
          setStatus('bad', 'Disconnected');
          if (d.why === 'timer') setState('ended', 'That\'s it for today 🌙', `${who() || 'The host'} set a timer, and it just ran out.`);
          else if (d.why === 'no') setState('ended', 'Not right now', `${who() || 'The host'} didn't let you in this time.`);
          else setState('ended', 'Session ended', `${who() || 'The host'} ended the session.`);
          break;
      }
    }

    // ---------- the media link (link.js): the host offers, we answer
    const link = LINK.Viewer({
      ice: DEFAULT_ICE, tune: mungeSdp, send: tx,
      mic: () => talk.mic.track,
      onTracks(t) {
        talk.hear(t.voice);
        if (!screenLink.pc) onHostPicture(t);
      },
      onState: onLinkState,
      onFast(m) {
        if (m.t === 'lv' && m.l && typeof m.l === 'object') { faces.levels(m.l); tellRoom('levels', m.l); } else if (m.t === 'ms') st.sendMs = Math.max(0, Math.min(2000, m.v | 0));
        else if (m.t === 'ink') onMsg(Object.assign(m, { type: 'ink' }));
      }
    });
    // When a phone shares its screen, the picture and its sound come on a second link
    const screenLink = LINK.Viewer({
      ice: DEFAULT_ICE, tune: mungeSdp, send: m => tx(Object.assign(m, { x: 1 })), mic: () => null,
      onTracks: onHostPicture, onState: onLinkState, onFast() {}
    });
    // A guest's screen comes straight from them (screens.js)
    const peerLink = SCREENS.Watcher({ ice: DEFAULT_ICE, tune: mungeSdp, send: m => tx(Object.assign(m, { p: sel })), again: () => askPeer(), onTracks: onPicture, onState: onLinkState });
    const cam = () => (sel !== HOST ? peerLink : screenLink.pc ? screenLink : link); // the link that carries the picture
    let hostTracks = null;
    function onHostPicture(t) { hostTracks = t; if (sel === HOST) onPicture(t); }

    // ---------- several screens: who's sharing, and whose you're looking at
    let sel = HOST, guests = [], known = false, seeN = 0;
    const stills = new Map(), offers = new Map();
    /** The screen in front of you, whoever it belongs to */
    function cur() {
      if (sel === HOST) return { live: st.hostLive, paused: st.hostPaused, name: who() || 'The host' };
      const g = guests.find(x => x.id === sel);
      return { live: !!g, paused: !!(g && g.paused), name: g ? g.n : st.lastName || 'They' };
    }
    function see(id) {
      if (id === sel || st.lab || (id !== HOST && !guests.some(g => g.id === id))) return;
      sel = id; seeN = id === HOST ? 0 : 1;
      drop(offers.get(id)); offers.delete(id);
      peerLink.close();
      st.mediaOk = false; st.stats = null; st.sendMs = null; st.delay = null; st.revealed = false; st.extra = 0; st.lip = 0;
      ink.set(false); ink.clear();
      if (zoom.mode === 'free') zoom.fit(0);
      el.video.srcObject = null;
      el.chip.hidden = true;
      tx({ type: 'see', id });
      if (id === HOST && hostTracks) onPicture(hostTracks);
      st.lastName = cur().name;
      renderScreens();
      refresh();
      armNoStream();
    }
    // A fresh link to the guest's screen. If the straight way didn't work the first time, the host passes it on
    function askPeer() { tx({ type: 'see', id: sel, via: seeN > 0 ? 1 : 0 }); seeN++; }
    /** What you were watching is over: on to another screen, if there is one */
    function settle() {
      if (cur().live === false) {
        const next = st.hostLive ? HOST : guests.length ? guests[0].id : HOST;
        if (next !== sel) {
          const was = st.joined && known && sel !== HOST ? st.lastName : '';
          see(next);
          if (was) toast(cur().live ? `${was} stopped sharing. This is ${cur().name}` : `${was} stopped sharing`, '', 3200);
          return;
        }
      }
      renderScreens();
      refresh();
    }
    function onSharers(list) {
      const before = guests;
      guests = SCREENS.sharing(list).filter(g => g.id !== HOST && g.id !== CID).slice(0, 12);
      stills.forEach((_, id) => { if (id !== HOST && !guests.some(g => g.id === id)) stills.delete(id); });
      const g = known && guests.find(x => !before.some(b => b.id === x.id));
      if (g && cur().live && g.id !== sel) offers.set(g.id, toast(`🖥️ ${g.n} is sharing too`, 'ok', 8000, { label: 'Watch', fn: () => see(g.id) }));
      offers.forEach((t, id) => { if (id !== HOST && !guests.some(x => x.id === id)) { drop(t); offers.delete(id); } });
      known = true;
      settle();
      if (my.got) thumbs.poke();
    }
    const tiles = SCREENS.Tiles($('#vScreens'), { onPick: id => { see(id); showControls(); } });
    function renderScreens() {
      const l = (st.hostLive ? [{ id: HOST, n: who() || 'Host', paused: st.hostPaused }] : []).concat(guests);
      tiles.render(l.length > 1 ? l.map(g => ({ id: g.id, name: g.n, on: g.id === sel, paused: g.paused, still: stills.get(g.id) })) : []);
      [el.player, document.body].forEach(x => x.classList.toggle('many', l.length > 1));
    }
    function liveStatus() { setStatus('live', guests.length || sel !== HOST ? cur().name : 'LIVE'); }

    // ---------- your own screen, for the others in the room
    const my = { got: null, paused: false, q: store.get('beam.myQ', 'high'), sound: store.get('beam.mySound', true) !== false };
    const MYQ = { smooth: 'smooth', high: 'high', ultra: 'ultra' };
    const quality = () => Object.assign({ contentHint: 'motion', stereo: true, audio: my.sound }, pick(PROFILES.find(p => p.id === (MYQ[my.q] || 'high')), PROFILE_KEYS));
    const cast = SCREENS.Caster({
      ice: () => DEFAULT_ICE, PC: NATIVE && NATIVE.PC, tune: mungeSdp, quality, onChange: () => { renderMine(); tellState(); },
      send: (to, m) => tx(Object.assign(m, { p: to }))
    });
    const thumbs = SCREENS.Thumbs({ track: () => (my.got ? my.got.video : null), need: () => !!st.hostLive || guests.length > 0, send: d => tx({ type: 'thumb', d }) });
    async function shareMine() {
      if (!(st.conn && st.conn.open)) { toast('Not connected yet', 'warn', 1800); return; }
      const q = quality(), got = await SCREENS.capture(q, toast);
      if (!got) return;
      if (!NATIVE && got.audio && !SCREENS.keepsOwnSoundOut() && got.video.getSettings().displaySurface !== 'browser') {
        // It would send the film you're hearing straight back to everyone
        got.stream.removeTrack(got.audio); got.audio.stop(); got.audio = null;
        toast('Sharing without sound: this browser would send back what you\'re hearing. The Beam app can do it.', 'warn', 7000);
      }
      const old = my.got;
      my.got = got; my.paused = false; my.sound = !!q.audio;
      store.set('beam.mySound', my.sound);
      if (old) old.stream.getTracks().forEach(t => { try { t.stop(); } catch (e) { /* noop */ } });
      try { if (got.audio) got.audio.contentHint = 'music'; } catch (e) { /* noop */ }
      if (got.audio && got.audio.setGain) got.audio.setGain(1);
      got.video.addEventListener('ended', () => { if (my.got === got) { stopMine(); toast('Sharing stopped'); } });
      cast.set(got.video, got.audio);
      tx({ type: 'share', on: true });
      if (!old) toast('Everyone here can pick your screen now', 'ok', 2600);
      showMine(false);
      renderMine(); refresh(); tellState();
      tellRoom('people', st.people || []);
      thumbs.poke(true);
    }
    function stopMine() {
      const got = my.got;
      if (!got) return;
      my.got = null; my.paused = false;
      cast.clear();
      cast.set(null, null);
      got.stream.getTracks().forEach(t => { try { t.stop(); } catch (e) { /* noop */ } });
      tx({ type: 'share', on: false });
      showMine(false);
      renderMine(); refresh(); tellState();
    }
    function pauseMine() {
      const got = my.got;
      if (!got) return;
      my.paused = !my.paused;
      got.video.enabled = !my.paused;
      if (got.audio) { if (got.audio.setGain) got.audio.setGain(my.paused ? 0 : 1); else got.audio.enabled = !my.paused; }
      tx({ type: 'share', on: true, paused: my.paused });
      renderMine(); tellState();
      if (!my.paused) thumbs.poke(true);
    }
    function showMine(on) {
      el.mineSheet.hidden = !on;
      if (on) { el.sheet.hidden = true; el.info.classList.remove('active'); showTools(false); renderMine(); }
      showControls();
    }
    function renderMine() {
      const can = !!(st.multi && SCREENS.canShare() && st.joined && !st.kicked && (my.got || (st.guestsOk && st.conn && st.conn.open))), n = cast.count;
      el.share.hidden = !can || (st.lounge && !my.got); // the waiting screen has its own button
      el.share.classList.toggle('on', !!my.got);
      el.share.classList.toggle('paused', my.paused);
      el.share.querySelector('span').textContent = !my.got ? 'Share my screen' : my.paused ? 'Paused' : n ? `Sharing · ${n}` : 'Sharing';
      el.share.title = my.got ? 'Your screen: pause, change or stop' : 'Show your own screen to everyone here';
      el.stateShare.hidden = !(can && st.lounge) || !!my.got;
      if (el.mineSheet.hidden) return;
      $('#mineSub').textContent = my.paused ? 'Paused. Nobody sees your screen.' : n ? `${n} ${n > 1 ? 'people are' : 'person is'} watching it now` : 'Nobody has opened it yet';
      $('#minePause b').textContent = my.paused ? 'Resume' : 'Pause';
      $$('#mineQ button').forEach(b => b.classList.toggle('on', b.dataset.v === my.q));
    }
    el.share.addEventListener('click', e => { e.stopPropagation(); if (my.got) showMine(el.mineSheet.hidden); else shareMine(); });
    el.stateShare.addEventListener('click', e => { e.stopPropagation(); shareMine(); });
    el.mineSheet.addEventListener('click', e => e.stopPropagation());
    $('#mineClose').addEventListener('click', () => showMine(false));
    $('#mineStop').addEventListener('click', () => { stopMine(); toast('Stopped sharing', '', 1800); });
    $('#mineChange').addEventListener('click', shareMine);
    $('#minePause').addEventListener('click', pauseMine);
    $$('#mineQ button').forEach(b => b.addEventListener('click', () => {
      my.q = b.dataset.v; store.set('beam.myQ', my.q); renderMine();
      const got = my.got;
      if (!got) return;
      Promise.resolve(got.video.applyConstraints(SCREENS.limits(quality()))).catch(() => {}).then(() => { cast.apply(); cast.retune(); });
    }));
    // While you share, the Beam apps show the room over your other apps. To them you're always "host", whoever you are here
    const seat = id => (id === CID ? 'host' : id === 'host' ? 'owner' : id);
    const forApp = m => {
      const o = Object.assign({}, m, { from: m.sys ? '' : seat(m.from || 'x') });
      if (m.re) o.re = Object.assign({}, m.re, { f: seat(m.re.f) });
      if (m.rx) o.rx = m.rx.map(r => Object.assign({}, r, { f: seat(r.f) }));
      if (m.seen) o.seen = m.seen.map(x => [seat(x[0]), x[1]]);
      return o;
    };
    function tellRoom(name, d) {
      if (!my.got || !NATIVE || !d) return;
      if (name === 'levels') { const l = {}; Object.keys(d).forEach(k => { l[seat(k)] = d[k]; }); d = l; }
      else if (name === 'people') d = d.map(p => ({ id: seat(p.id), n: p.n, host: p.id === CID, mic: p.mic, blk: p.blk }));
      else if (name === 'chat') d = forApp(d);
      else if (name === 'mrx') d = Object.assign({}, d, { rx: d.rx.map(r => Object.assign({}, r, { f: seat(r.f) })), by: Object.assign({}, d.by, { f: seat(d.by.f) }) });
      else if (name === 'mseen') d = Object.assign({}, d, { f: seat(d.f) });
      else if (name === 'ink') d = Object.assign({}, d, { from: seat(d.from) });
      tell(name, d);
    }

    function onPicture(t) {
      st.mediaOk = false; st.stats = null; st.extra = 0; st.lip = 0;
      expectGap();
      attach(new MediaStream([t.video, t.audio].filter(Boolean)));
      applyBuffer();
      ensureStats();
      refresh();
    }
    function onLinkState() {
      const s = pcState(cam().pc);
      clearTimeout(st.discTimer);
      if (s === 'connected') { applyBuffer(); checkPicture(); if (cur().live && !cur().paused && st.mediaOk) liveStatus(); return; }
      if (s !== 'disconnected' && s !== 'failed') return;
      if (cur().live) setStatus('warn', 'Unstable');
      // The host first looks for a new path on the same link. Start over only if that didn't help.
      st.discTimer = setTimeout(() => { if (pcState(cam().pc) !== 'connected') requestRejoin(); }, 9000);
    }
    // Media is flowing once a real frame has arrived (sound alone doesn't count)
    function checkPicture() {
      if (st.mediaOk || !el.video.videoWidth || el.video.readyState < 2) return;
      if (!st.lab && pcState(cam().pc) !== 'connected') return;
      st.mediaOk = true;
      if (sel !== HOST) seeN = 0;
      refresh();
    }

    // Ask for a fresh link. A host that's there answers at once. Silence means they're gone without a goodbye
    // (app closed, battery empty) and this line is dead, even though it still calls itself open.
    function askAgain() {
      const c = st.conn, heard = st.heardAt;
      if (!c || !c.open) { connectHost(); return; }
      if (sel !== HOST) { askPeer(); return; }
      tx({ type: 'rejoin' });
      clearTimeout(st.deadTimer);
      st.deadTimer = setTimeout(() => {
        if (st.conn !== c || st.heardAt !== heard || st.kicked) return;
        st.conn = null;
        try { c.close(); } catch (e) { /* noop */ }
        setStatus('warn', 'Reconnecting');
        setState('connecting', 'Reconnecting…', 'Hang tight, getting you back in.');
        connectHost();
      }, 4000);
    }

    function requestRejoin() {
      st.mediaOk = false;
      askAgain();
      refresh();
      armNoStream();
    }

    // If the host is live but no media arrives, ask again.
    function armNoStream() {
      clearTimeout(st.noStreamTimer);
      st.noStreamTimer = setTimeout(() => {
        if (st.kicked || !st.joined) return;
        if (cur().live && !st.mediaOk && st.conn && st.conn.open) {
          if (!cur().paused) askAgain();
          armNoStream();
          refresh();
        }
      }, sel === HOST ? 9000 : 6500);
    }

    function teardown() {
      clearTimeout(st.retryTimer); clearTimeout(st.discTimer); clearTimeout(st.noStreamTimer); clearTimeout(st.deadTimer);
      link.close();
      screenLink.close();
      peerLink.close();
      hostTracks = null; sel = HOST; guests = []; known = false; seeN = 0;
      renderScreens();
      talk.hear(null);
      faces.render([]);
      cards.clear();
      if (st.conn) { const c = st.conn; st.conn = null; try { c.close(); } catch (e) { /* noop */ } }
      st.mediaOk = false;
      el.video.srcObject = null;
      el.chip.hidden = true;
    }

    // ---------- playback
    function attach(stream) {
      if (el.video.srcObject !== stream) el.video.srcObject = stream;
      play();
    }

    function play() {
      const v = el.video;
      if (!v.srcObject && !v.src) return;
      v.muted = st.wantMuted;
      const p = v.play();
      if (p && p.catch) {
        p.then(updateMuteUi).catch(err => {
          if (err && err.name === 'NotAllowedError') {
            v.muted = true;
            v.play().catch(() => {});
            el.unmute.hidden = false;
          }
          updateMuteUi();
        });
      }
    }

    ['playing', 'loadeddata', 'resize', 'timeupdate'].forEach(ev => el.video.addEventListener(ev, checkPicture));
    el.video.addEventListener('webkitendfullscreen', () => setTimeout(play, 50));
    el.video.addEventListener('pause', () => { if (st.mediaOk && document.visibilityState === 'visible') setTimeout(play, 300); });

    function updateMuteUi() {
      const muted = el.video.muted;
      el.mute.classList.toggle('muted', muted);
      el.mute.setAttribute('aria-label', muted ? 'Unmute' : 'Mute');
      if (!muted) el.unmute.hidden = true;
      SOUND.refresh();
    }

    el.unmute.addEventListener('click', e => {
      e.stopPropagation();
      st.wantMuted = false;
      el.video.muted = false;
      el.video.play().catch(() => {});
      el.unmute.hidden = true;
      updateMuteUi();
    });
    el.mute.addEventListener('click', e => {
      e.stopPropagation();
      // A mouse gets the slider by going there, so its click mutes. A finger opens the slider
      const finger = talk.volumeWorks && (e.pointerType ? e.pointerType !== 'mouse' : e.detail > 0 && !byMouse), was = el.video.muted;
      if (!finger || was) levels.vol.toggle();
      if (finger) levels.show('vol', was || undefined);
      showControls();
    });
    function setMute(on) {
      st.wantMuted = on;
      el.video.muted = on;
      if (!on) { el.unmute.hidden = true; el.video.play().catch(() => {}); }
      updateMuteUi();
    }

    // ---------- zoom (pinch, wheel, drag or the slider: zoom.js)
    const zoom = ZOOM.Zoom({ stage: el.stage, video: el.video, button: el.fit, onTouch: () => showControls() });
    document.addEventListener('keydown', e => {
      if (!st.mediaOk || e.ctrlKey || e.metaKey || e.altKey || /^(input|textarea|select)$/i.test((e.target || {}).tagName || '')) return;
      const up = { ArrowUp: 1, ArrowDown: -1 }[e.key];
      if (up && el.sheet.hidden && el.toolSheet.hidden && el.mineSheet.hidden) levels.step(e.shiftKey ? 'sun' : 'vol', up * 5);
      else if (e.key === '+' || e.key === '=') zoom.step(1); else if (e.key === '-') zoom.step(-1); else if (e.key === '0') zoom.fit(); else return;
      e.preventDefault();
    });

    // ---------- fullscreen
    // Android, desktop and iPad: the whole player (video + chat + reactions)
    // goes fullscreen, and the screen locks to the video's orientation.
    // iPhone has no element fullscreen, so it falls back to the native player.
    const appFs = NATIVE && NATIVE.fullscreen; // the phone app does its own fullscreen
    let appFsOn = false;
    const fsElement = () => (appFs ? appFsOn : null) || document.fullscreenElement || document.webkitFullscreenElement || null;
    const canFs = !!((el.player.requestFullscreen || el.player.webkitRequestFullscreen) &&
      (document.fullscreenEnabled || document.webkitFullscreenEnabled));
    function lockOrientation() {
      const o = screen.orientation;
      if (!o || !o.lock || !fsElement()) return;
      const w = el.video.videoWidth, ht = el.video.videoHeight;
      o.lock(w && ht && ht > w * 1.1 ? 'portrait' : 'landscape').catch(() => { /* desktop / not allowed */ });
    }
    async function enterFs() {
      if (appFs) { appFsOn = true; NATIVE.fullscreen(true, el.video.videoWidth, el.video.videoHeight); onFsChange(); return; }
      if (canFs) {
        try {
          if (el.player.requestFullscreen) await el.player.requestFullscreen({ navigationUI: 'hide' });
          else await el.player.webkitRequestFullscreen();
          lockOrientation();
          return;
        } catch (e) { /* fall through */ }
      }
      if (el.video.webkitEnterFullscreen && el.video.readyState > 0) {
        try { el.video.webkitEnterFullscreen(); return; } catch (e) { /* noop */ }
      }
      toast('Turn your phone sideways for a bigger view', '', 2200);
    }
    function unlockOrientation() {
      try { if (screen.orientation && screen.orientation.unlock) screen.orientation.unlock(); } catch (e) { /* noop */ }
    }
    function exitFs() {
      if (appFs) { appFsOn = false; NATIVE.fullscreen(false); onFsChange(); return; }
      unlockOrientation();
      const exit = document.exitFullscreen || document.webkitExitFullscreen;
      if (exit && fsElement()) Promise.resolve(exit.call(document)).catch(() => {});
    }
    function onFsChange() {
      const on = !!fsElement();
      el.player.classList.toggle('is-fs', on);
      el.fs.classList.toggle('on', on);
      el.fs.setAttribute('aria-label', on ? 'Exit fullscreen' : 'Fullscreen');
      if (!on) unlockOrientation();
      showControls();
    }
    document.addEventListener('fullscreenchange', onFsChange);
    document.addEventListener('webkitfullscreenchange', onFsChange);
    el.video.addEventListener('resize', () => { if (appFs && appFsOn) NATIVE.fullscreen(true, el.video.videoWidth, el.video.videoHeight); else lockOrientation(); tellState(); });
    el.fs.addEventListener('click', e => { e.stopPropagation(); if (fsElement()) exitFs(); else enterFs(); });

    // First time the phone is turned sideways without fullscreen, point at the button
    if (window.matchMedia) {
      const mq = matchMedia('(orientation: landscape) and (max-height: 560px)');
      const hint = () => {
        if (!mq.matches || fsElement() || !st.mediaOk || store.get('beam.fsHint', false)) return;
        store.set('beam.fsHint', true);
        showControls();
        toast('Tip: tap ⛶ for true fullscreen', '', 2600);
      };
      if (mq.addEventListener) mq.addEventListener('change', hint); else if (mq.addListener) mq.addListener(hint);
    }

    // Info sheet
    el.info.addEventListener('click', e => { e.stopPropagation(); el.sheet.hidden = !el.sheet.hidden; el.info.classList.toggle('active', !el.sheet.hidden); if (!el.sheet.hidden) { showTools(false); el.mineSheet.hidden = true; } showControls(); renderStats(); });
    $('#closeSheet').addEventListener('click', e => { e.stopPropagation(); el.sheet.hidden = true; el.info.classList.remove('active'); scheduleIdle(); });
    el.sheet.addEventListener('click', e => e.stopPropagation());
    $('#reconnectBtn').addEventListener('click', () => {
      el.sheet.hidden = true; el.info.classList.remove('active');
      fullReconnect();
      toast('Reconnecting…', '', 1500);
    });

    // Buffer
    const canBuffer = typeof RTCRtpReceiver !== 'undefined' && ('jitterBufferTarget' in RTCRtpReceiver.prototype || 'playoutDelayHint' in RTCRtpReceiver.prototype);
    const bufSeg = $('#bufferSeg');
    if (!canBuffer) bufSeg.closest('.field').hidden = true;
    function syncBuffer() { $$('button', bufSeg).forEach(b => b.classList.toggle('on', b.dataset.v === st.buffer)); }
    // Auto: no extra buffer to begin with. Adds some when the network makes the picture stutter, and hands it
    // back once things are calm. A gap without network trouble (a paused film, a new source) doesn't count.
    function tuneBuffer(o) {
      if (st.buffer !== 'auto' || !st.mediaOk || o.kbps == null) return;
      const rough = o.loss > 0 || o.nacks > 0 || o.jitter > 15, was = st.extra;
      const add = performance.now() < st.calmUntil ? 0 : (o.freezes && rough ? 70 : 0) + (o.loss > 2 ? 30 : 0) + (o.jitter > 35 ? 20 : 0);
      if (add) { st.extra = Math.min(320, st.extra + add); st.calm = 0; }
      else if (++st.calm > 4 && st.extra) { st.extra = Math.max(0, st.extra - 15); st.calm = 3; }
      if (st.extra !== was) applyBuffer();
    }
    const expectGap = () => { st.calmUntil = performance.now() + 5000; };
    // Lip sync: the picture never waits for the sound. If it runs late, the sound is held back to match.
    // Sound reaches us about 25 ms after it's made, plus its own buffer.
    function syncLips(o) {
      if (!st.mediaOk || o.playMs == null || !o.kbps) return;
      const late = (st.sendMs == null ? 12 : st.sendMs) + o.playMs - 25;
      const want = late < 60 ? 0 : Math.min(600, late), step = want - st.lip;
      if (Math.abs(step) < 25 && want) return;
      const was = st.lip;
      st.lip = Math.round(Math.max(0, st.lip + Math.max(-60, Math.min(90, step))));
      if (st.lip !== was) applyBuffer();
    }
    function applyBuffer() {
      const pc = cam().pc, mids = cam().mids;
      if (!canBuffer || !pc) return;
      // Movie only: voices always play as soon as they can
      const ms = st.buffer === 'smooth' ? 400 : st.buffer === 'auto' ? st.extra : 0;
      pc.getTransceivers().forEach(t => {
        if (t.mid == null || t.mid === mids.voice) return;
        const r = t.receiver, hold = t.mid === mids.audio ? Math.max(ms, st.lip) : ms;
        try {
          if ('jitterBufferTarget' in r) r.jitterBufferTarget = hold;
          else if ('playoutDelayHint' in r) r.playoutDelayHint = hold / 1000;
        } catch (e) { /* noop */ }
      });
    }
    $$('button', bufSeg).forEach(b => b.addEventListener('click', () => {
      st.buffer = b.dataset.v; st.extra = 0; store.set('beam.buffer', st.buffer); syncBuffer();
      applyBuffer();
    }));
    syncBuffer();

    // ---------- voice chat
    const talk = VOICE.Talk({
      setTrack: t => link.setMic(t),
      onMic: syncMic,
      onLevel: (live, raw, clean) => { voicePanel.level(clean || 0, raw || 0); micMenu.level(raw || 0); el.mic.style.setProperty('--lv', Math.min(1, Math.sqrt(raw || 0) * 2.4).toFixed(2)); },
      say: toast, choose: () => { if (!micMenu.isOpen) micMenu.toggle(el.mic); }
    });
    const speaker = NATIVE && NATIVE.speaker;
    const micMenu = VOICE.Menu({ mic: talk.mic, root: el.player, speaker });
    const faces = VOICE.Faces($('#vFaces'), { me: CID, quiet: true });
    if (talk.volumeWorks) el.video.volume = Math.max(0, Math.min(1, Number(store.get('beam.movieVol', 1))));
    let volumeRow = null;
    const voicePanel = VOICE.Panel($('#vVoice'), {
      mic: talk.mic, say: toast, speaker,
      sliders: talk.volumeWorks ? [
        { title: 'Stream volume', get: () => el.video.volume, set: v => levels.vol.set(v * 100), bind: f => { volumeRow = f; } },
        { title: 'Voices volume', get: () => talk.volume, set: v => { talk.volume = v; } }
      ] : []
    });
    const levels = LEVELS.Levels({
      stage: el.stage, video: el.video, volBtn: el.mute, sunBtn: $('#sunBtn'), canVol: talk.volumeWorks, native: NATIVE && NATIVE.light,
      mute: setMute, isMuted: () => el.video.muted, busy: showControls, tell: t => toast(t, '', 2800),
      ok: () => st.mediaOk && st.mode === 'hidden' && zoom.z < 1.01 && !ink.on && !el.player.classList.contains('mini'),
      onVolume: v => { if (volumeRow) volumeRow(el.video.muted ? 0 : v); }
    });
    [el.mic, el.stateMic].forEach(b => VOICE.talkButton(b, talk.mic));
    VOICE.talkKeys(talk.mic, () => st.joined && !st.kicked);
    let micSent = false;
    el.stateMic.querySelector('svg').innerHTML = VOICE.MIC_OFF;
    function syncMic() {
      const m = talk.mic;
      [el.mic, el.stateMic].forEach(b => {
        b.classList.toggle('live', m.on);
        b.classList.toggle('dead', m.on && m.silent);
        b.classList.toggle('starting', m.starting);
        b.classList.toggle('blocked', m.blocked);
        b.querySelector('svg').innerHTML = m.on ? VOICE.MIC_ON : VOICE.MIC_OFF;
        b.setAttribute('aria-pressed', String(m.on));
      });
      el.stateMic.querySelector('span').textContent = m.blocked ? 'Muted by host' : m.starting ? 'Starting…' : m.on ? (m.silent ? 'No sound' : 'Mic on') : 'Mic off';
      if (micMenu.isOpen) micMenu.render();
      tellState();
      if (m.on !== micSent) { micSent = m.on; tx({ type: 'mic', on: m.on }); showControls(); }
      voicePanel.sync();
    }
    function onPeople(list) {
      list = list.slice(0, 40).filter(p => p && typeof p === 'object').map(p => ({ id: String(p.id || '').slice(0, 40), n: SOC.cleanName(p.n), mic: !!p.mic, blk: !!p.blk, scr: p.scr | 0 }));
      faces.render(list);
      st.people = list;
      tellRoom('people', list);
      onSharers(list);
      const me = list.find(p => p.id === CID);
      if (me) talk.mic.block(me.blk);
    }

    // ---------- drawing, polls, light, snapshots
    const ink = PARTY.Ink({
      stage: el.stage, video: el.video,
      send: d => { d.s = sel; if (!(d.k === 'l' && !d.e && link.fast(Object.assign({ t: 'ink' }, d)))) tx(d); },
      onToggle: on => { el.player.classList.toggle('drawing', on); showControls(); }
    });
    const cards = PARTY.Cards($('#vCards'), {
      me: () => CID,
      party() { const d = SOC.Reactions.get('🎉'); if (d) fx.play(d, { self: true }); },
      onVote: (id, i) => { if (st.lab) demo.vote(i); else tx({ type: 'vote', id, i }); },
      onReady: id => { if (st.lab) demo.ready(); else tx({ type: 'ready', id }); }
    });
    const ambient = PARTY.Ambient(el.video, $('#vAmbient'));
    const shelf = SNAP.Shelf($('#vShelf'));
    function showTools(open) {
      el.toolSheet.hidden = !open;
      el.tools.classList.toggle('active', open);
      if (open) { el.sheet.hidden = true; el.info.classList.remove('active'); el.mineSheet.hidden = true; }
      showControls();
    }
    el.tools.addEventListener('click', e => { e.stopPropagation(); showTools(el.toolSheet.hidden); });
    el.toolSheet.addEventListener('click', e => e.stopPropagation());
    const tool = (id, fn) => $(id).addEventListener('click', () => { showTools(false); fn(); });
    tool('#vDraw', () => { if (!st.mediaOk) { toast('Wait for the picture first', '', 1600); return; } if (st.chatOpen && !fsElement()) setChat(false); ink.set(true); });
    tool('#vSnap', () => snap(el.video, ink, shelf, el.stage));
    tool('#vAsk', () => { if (st.lab || tx({ type: 'ask', id: sel })) toast(`✋ Asked ${cur().name} to pause`, 'ok', 2200); });
    const ambT = $('#vAmbientT');
    ambT.checked = store.get('beam.ambient', true);
    ambT.addEventListener('change', () => { store.set('beam.ambient', ambT.checked); ambient.set(ambT.checked); });
    ambient.set(ambT.checked);
    SOC.Look.panel($('#vLook'));
    const notices = PARTY.Notices(el.player);
    SOUND.panel($('#vSounds'), () => { el.sheet.hidden = true; el.info.classList.remove('active'); notices.join('Maya', '3 watching'); });
    // ---------- auto close: leave the room, and close the app
    const closer = TIMER.Timer({
      key: 'viewer', title: 'Leaving in a moment', sub: NATIVE && NATIVE.quit ? 'You leave the room and the app closes' : 'You leave the room and the sound stops',
      root: () => el.player,
      onWarn(s) { if (!s) toast('You stay in the room', 'ok', 2200); },
      onEnd(late) {
        tx({ type: 'bye' });
        st.kicked = true; st.wait = false;
        stopMine(); talk.mic.set(false); exitFs();
        setTimeout(() => {
          teardown();
          if (st.peer && !st.peer.destroyed) { try { st.peer.destroy(); } catch (e) { /* noop */ } }
          if (st.wake) st.wake.release().catch(() => {});
          setStatus('', 'Not connected');
          setState('ended', 'Good night 🌙', 'Your timer ran out, so you left the room.');
          if (late) return;
          if (NATIVE && NATIVE.quit) setTimeout(NATIVE.quit, 300); else window.close(); // browsers only allow that for some tabs
        }, 200);
      }
    });
    closer.panel($('#vTimer'));
    closer.sign($('#vCloseSign'));
    closer.resume();
    SOUND.quietWhen(() => (st.wantMuted ? 'Quiet because you muted Beam. Turn its sound back on to hear them.' : ''));
    PARTY.Segs($('#viewer'));

    // ---------- reactions
    const fx = SOC.FX(() => el.reactLayer);
    const myId = () => CID;
    function showRx(def, opt) { fx.play(def, opt); SOUND.reaction(def, opt && opt.self); }
    function react(def, btn) {
      showRx(def, { from: btn, self: true });
      tx({ type: 'react', e: def.id });
      tellRoom('react', { def, name: '', self: true });
      showControls();
    }
    const creator = SOC.Creator({
      getName: () => st.myName,
      onSave(def) {
        const r = SOC.Reactions.add(def, true);
        if (!r) throw new Error('Add an emoji, some text or a picture');
        SOC.Recent.bump(r.def.id);
        tx({ type: 'rdefs', list: [r.def] });
        toast('Reaction added ✓', 'ok', 1800);
      }
    });
    const picker = SOC.Picker({ onPick: react, onCreate: a => creator.open(a) });
    // The rail / capsule over the video: tap, hold to keep sending, or slide to pick
    const rail = SOC.Strip($('#viewStrip'), { count: 6, scrub: true, onPick: react, onMore: b => { picker.toggle(b); showControls(); } });
    SOC.Strip($('#dockStrip'), { count: 9, onPick: react, onMore: b => picker.toggle(b) });

    // Double-tap anywhere on the video → your favourite reaction, right where
    // your finger is. Keep tapping to keep them coming.
    function quickReact(e) {
      const def = SOC.Reactions.get(SOC.Recent.list(1)[0]) || SOC.Reactions.get('❤️');
      if (!def) return;
      SOC.haptic(10);
      showRx(def, { at: { x: e.clientX, y: e.clientY }, self: true });
      tx({ type: 'react', e: def.id });
    }

    // While the controls are hidden, a small handle stays in the thumb corner.
    // Tap it to bring the controls back, or press and slide straight onto a reaction.
    const handle = $('#rxHandle');
    handle.addEventListener('pointerdown', e => {
      if (e.button > 0) return;
      e.stopPropagation();
      showControls();
      rail.track(e, handle);
    });
    handle.addEventListener('click', e => e.stopPropagation());
    handle.addEventListener('contextmenu', e => e.preventDefault());

    // ---------- chat
    const vlog = MSGS.Log(80), chatLog = vlog.list;
    /** What you wrote, or false. re: the message it answers, or its id */
    function say(text, re) {
      if (!st.lab && !(st.conn && st.conn.open)) { toast('Not connected yet', 'warn', 1600); return false; }
      const m = { id: SOC.rid(), name: st.myName || 'You', from: CID, text, ts: Date.now() }, q = vlog.quote(re && (re.id || re));
      if (q) m.re = q;
      chat.add(m, true);
      vlog.push(m);
      tellRoom('chat', m);
      tx({ type: 'chat', id: m.id, text, re: q ? q.id : undefined });
      if (lab.bots) { lab.bots.reply(); setTimeout(() => chat.seen([m.id], 'Maya', 'bot'), 1300); }
      return true;
    }
    /** Shown at once. The host's answer is what counts */
    function reactTo(id, e) {
      if (!st.lab && !(st.conn && st.conn.open)) return;
      const r = vlog.react(CID, st.myName || 'You', id, e);
      if (r) chat.rx(id, r.m.rx);
      if (!st.lab) tx({ type: 'mrx', id, e });
    }
    const markSeen = ids => (st.lab ? true : !!(st.mx && st.conn && st.conn.open && tx({ type: 'seen', ids }) !== false));
    const looking = () => document.visibilityState === 'visible' && (!NATIVE || document.hasFocus());
    const chat = MSGS.View($('#viewChat'), {
      placeholder: 'Say something…',
      me: () => CID, can: () => !!(st.lab || st.mx), react: reactTo, seen: markSeen, looking: () => st.chatOpen && looking(),
      onSend: say,
      onTyping() { tx({ type: 'typing' }); }
    });
    const emojiBtn = document.createElement('button');
    emojiBtn.type = 'button';
    emojiBtn.className = 'chat-emoji';
    emojiBtn.setAttribute('aria-label', 'Reactions');
    emojiBtn.innerHTML = SOC.svg('<circle cx="12" cy="12" r="9"/><path d="M8.5 14.5s1.3 1.8 3.5 1.8 3.5-1.8 3.5-1.8M9 9.5h.01M15 9.5h.01"/>');
    emojiBtn.addEventListener('click', e => { e.stopPropagation(); picker.toggle(emojiBtn); });
    chat.slot.appendChild(emojiBtn);
    const floats = SOC.Floats(el.floats, () => setChat(true));

    function onChat(m, history) {
      if (!m || typeof m.text !== 'string') return;
      const text = SOC.cleanText(m.text);
      if (!text) return;
      const mine = !!(m.from && m.from === myId());
      const msg = { id: String(m.id || '').slice(0, 16), name: SOC.cleanName(m.name), from: m.from, host: !!m.host, sys: !!m.sys, text, ts: Number(m.ts) || Date.now() }, re = MSGS.cleanRe(m.re), rx = MSGS.cleanRx(m.rx);
      if (re) msg.re = re;
      if (rx.length || history) msg.rx = rx;
      if (mine && m.seen) msg.seen = MSGS.cleanSeen(m.seen);
      if (!chat.add(msg, mine)) { const old = vlog.get(msg.id); if (old) { if (msg.rx) old.rx = msg.rx; if (msg.seen) old.seen = msg.seen; } return; }
      vlog.push(msg);
      if (mine || history || msg.sys) return;
      SOUND.message(st.chatOpen && document.hasFocus());
      tellRoom('chat', msg);
      if (!st.chatOpen) {
        st.unread++;
        renderBadge();
        floats.push(msg);
        setTimeout(() => { if (looking() && st.mode === 'hidden' && !ink.on && !el.player.classList.contains('mini')) markSeen([msg.id]); }, 1200); // it popped up over the picture
      }
    }
    function renderBadge() { el.badge.hidden = !st.unread; el.badge.textContent = st.unread > 9 ? '9+' : String(st.unread); }
    function renderDockSub() { el.dockSub.textContent = st.watching > 1 ? `${st.watching} watching` : ''; }
    function renderMe() {
      el.me.textContent = st.myName || 'Set your name';
      el.me.insertAdjacentHTML('beforeend', SOC.svg('<path d="M4 20h4L19 9l-4-4L4 16v4z"/>'));
    }
    function setChat(open) {
      st.chatOpen = open;
      levels.close();
      el.player.classList.toggle('chat-open', open);
      el.dock.setAttribute('aria-hidden', String(!open));
      el.chatBtn.classList.toggle('active', open);
      if (open) {
        st.unread = 0; renderBadge(); floats.clear();
        el.stateChat.hidden = true;
        setTimeout(() => chat.toEnd(), 60);
      } else {
        chat.input.blur();
        chat.close();
        picker.close();
      }
      showControls();
    }
    el.chatBtn.addEventListener('click', e => { e.stopPropagation(); setChat(!st.chatOpen); });
    el.dockClose.addEventListener('click', () => setChat(false));
    el.stateChat.addEventListener('click', e => { e.stopPropagation(); setChat(true); });

    function setName(n) {
      n = SOC.cleanName(n);
      if (n === st.myName) return;
      st.myName = n;
      store.set('beam.name', n);
      renderMe();
      if (n) tx({ type: 'name', name: n });
    }
    el.me.addEventListener('click', () => {
      const inp = document.createElement('input');
      inp.className = 'me-input';
      inp.maxLength = 24;
      inp.value = st.myName;
      inp.placeholder = 'Your name';
      inp.setAttribute('enterkeyhint', 'done');
      el.me.hidden = true;
      el.me.after(inp);
      inp.focus();
      inp.select();
      inp.addEventListener('keydown', e => {
        if (e.key === 'Enter') { e.preventDefault(); inp.blur(); }
        if (e.key === 'Escape') { inp.value = st.myName; inp.blur(); }
      });
      inp.addEventListener('blur', () => { setName(inp.value); inp.remove(); el.me.hidden = false; }, { once: true });
    });
    renderMe();

    // On-screen keyboard: keep the composer above it (iOS ignores interactive-widget)
    if (window.visualViewport) {
      const vv = window.visualViewport;
      const upd = () => {
        const kb = Math.max(0, window.innerHeight - vv.height - vv.offsetTop);
        el.player.style.setProperty('--kb', (kb > 80 ? kb : 0) + 'px');
      };
      vv.addEventListener('resize', upd);
      vv.addEventListener('scroll', upd);
    }
    chat.input.addEventListener('focus', () => { levels.close(); el.player.classList.add('typing'); showControls(); });
    chat.input.addEventListener('blur', () => { el.player.classList.remove('typing'); setTimeout(() => window.scrollTo(0, 0), 50); });

    // ---------- controls auto-hide + gestures
    // How long they stay after your last touch. A mouse that has stopped moving is a clear sign, so there it's shorter
    const HOLD = { '5': 5000, '10': 10000, tap: 0 };
    let byMouse = !!(window.matchMedia && matchMedia('(hover: hover) and (pointer: fine)').matches);
    const hold = () => { const v = store.get('beam.hold', ''); return v in HOLD ? v : byMouse ? '5' : '10'; };
    function showControls() {
      el.player.classList.remove('idle');
      scheduleIdle();
    }
    function hideControls() {
      clearTimeout(st.idleTimer);
      zoom.open(false);
      levels.close();
      el.player.classList.add('idle');
    }
    function scheduleIdle() {
      clearTimeout(st.idleTimer);
      if (!HOLD[hold()]) return;
      st.idleTimer = setTimeout(() => {
        const sheetsClosed = el.sheet.hidden && el.toolSheet.hidden && el.mineSheet.hidden && !ink.on && (!labSheet || labSheet.hidden);
        if (st.mode === 'hidden' && sheetsClosed && st.mediaOk && !picker.isOpen && !micMenu.isOpen && !rail.busy && !zoom.busy &&
            !el.player.classList.contains('typing')) hideControls();
        else if (st.mode === 'hidden') scheduleIdle();
      }, HOLD[hold()]);
    }
    const holdSeg = $('#holdSeg');
    const syncHold = () => $$('button', holdSeg).forEach(b => b.classList.toggle('on', b.dataset.v === hold()));
    $$('button', holdSeg).forEach(b => b.addEventListener('click', () => { store.set('beam.hold', b.dataset.v); syncHold(); scheduleIdle(); }));
    syncHold();
    // After a tap the browser also sends a made-up "mouse moved". Pointer events say what it really was
    el.player.addEventListener('pointermove', e => { if (e.pointerType === 'mouse') { byMouse = true; showControls(); } });
    el.player.addEventListener('pointerdown', e => { byMouse = e.pointerType === 'mouse'; if (!el.player.classList.contains('idle')) scheduleIdle(); }, true);

    // Single tap: show / hide controls. Double tap: react. Keep tapping: more reactions.
    let lastTap = 0, tapTimer = null, streakUntil = 0;
    el.stage.addEventListener('click', e => {
      if (e.target.closest('button, input, .sheet, .v-controls, .rx-picker')) return;
      if (!el.toolSheet.hidden) { showTools(false); return; }
      if (!el.mineSheet.hidden) { showMine(false); return; }
      if (!el.state.classList.contains('gone') || zoom.busy) return;
      const now = Date.now();
      if (now < streakUntil || now - lastTap < 280) {
        clearTimeout(tapTimer); lastTap = 0; streakUntil = now + 600;
        quickReact(e);
        return;
      }
      lastTap = now;
      if (el.player.classList.contains('idle')) { showControls(); return; }
      tapTimer = setTimeout(() => { if (st.mediaOk && el.sheet.hidden) hideControls(); }, 280); // it could still become a double tap
    });
    // One-time tips, the first time the video plays
    el.video.addEventListener('playing', () => {
      if (store.get('beam.tips2', false)) return;
      store.set('beam.tips2', true);
      setTimeout(() => toast('Tip: double-tap the video to react ❤️ · hold a reaction to keep sending', '', 4200), 1500);
    }, { once: true });

    el.video.addEventListener('playing', () => {
      if (store.get('beam.tips3', false) || !(window.matchMedia && matchMedia('(pointer: coarse)').matches)) return;
      store.set('beam.tips3', true);
      setTimeout(() => toast('Tip: swipe up or down on the picture · left side: brightness' + (talk.volumeWorks ? ' · right side: volume' : ''), '', 5200), 7000);
    }, { once: true });

    // ---------- stats
    function ensureStats() {
      if (st.statsTimer) return;
      st.statsTimer = setInterval(async () => {
        const pc = cam().pc;
        if (!pc || pcState(pc) === 'closed') { el.chip.hidden = true; return; }
        try { st.stats = await readStats(pc, 'in', st.stats, cam().mids); } catch (e) { return; }
        const o = st.stats;
        tuneBuffer(o);
        syncLips(o);
        // Encoding on the PC + the trip here + waiting and decoding + one screen refresh
        st.delay = o.playMs == null || !o.kbps ? null : Math.round((st.sendMs == null ? 12 : st.sendMs) + (o.rtt || 0) / 2 + o.playMs + 16);
        if (st.mediaOk && o.w) {
          el.chip.hidden = false;
          el.chip.textContent = `${shortRes(o.w, o.h)}${o.fps != null ? o.fps : ''} · ${fmtRate(o.kbps)}${st.delay != null ? ' · ' + st.delay + ' ms' : ''}`;
        } else el.chip.hidden = true;
        if (!el.sheet.hidden) renderStats();
        if (++st.statsN % 2 === 0 && st.conn && st.conn.open) {
          try {
            st.conn.send({ type: 'stats', s: { w: o.w || 0, h: o.h || 0, fps: o.fps, kbps: o.kbps != null ? Math.round(o.kbps) : null, loss: o.loss != null ? Math.round(o.loss * 10) / 10 : null, delay: st.delay, path: o.path || null } });
          } catch (e) { /* noop */ }
        }
      }, 1000);
    }
    function renderStats() {
      const o = st.stats || {};
      const rows = [
        ['Total delay', st.delay != null ? `~${st.delay} ms` : '–'],
        ['Picture buffer', o.playMs != null ? `${Math.round(o.playMs)} ms` : '–'],
        ['Resolution', o.w ? `${o.w}×${o.h}` : '–'],
        ['Frame rate', o.fps != null ? o.fps + ' fps' : '–'],
        ['Video', fmtRate(o.kbps)],
        ['Audio', fmtRate(o.akbps)],
        ['Codec', o.codec || '–'],
        ['Packet loss', o.loss != null ? o.loss.toFixed(1) + '%' : '–'],
        ['Ping', o.rtt != null ? o.rtt + ' ms' : '–'],
        ['Connection', o.path || '–']
      ];
      el.statsGrid.innerHTML = rows.map(([a, b]) => `<div class="stat"><span>${a}</span><b>${b}</b></div>`).join('');
    }

    // ---------- lifecycle
    async function requestWake() {
      try {
        if ('wakeLock' in navigator && document.visibilityState === 'visible' && !st.wake) {
          st.wake = await navigator.wakeLock.request('screen');
          st.wake.addEventListener('release', () => { st.wake = null; });
        }
      } catch (e) { /* not supported / denied */ }
    }

    function fullReconnect() {
      st.kicked = false; st.failN = 0;
      teardown();
      setStatus('warn', 'Connecting');
      setState('connecting', 'Connecting…', 'Reaching the stream…');
      if (st.peer && !st.peer.destroyed && st.peer.open) connectHost();
      else createPeer();
    }

    function nudge() {
      if (!st.joined || st.kicked) return;
      const p = st.peer;
      if (!p || p.destroyed) { createPeer(); return; }
      if (p.disconnected) { schedulePeerRetry(p, 0); return; }
      if (!(st.conn && st.conn.open)) { connectHost(); return; }
      if (['failed', 'closed'].includes(pcState(cam().pc))) requestRejoin();
      talk.nudge();
      if (el.video.srcObject && el.video.paused) play();
    }

    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') { expectGap(); requestWake(); nudge(); }
    });
    window.addEventListener('online', nudge);
    window.addEventListener('pagehide', () => { if (st.conn && st.conn.open) { try { st.conn.send({ type: 'bye' }); } catch (e) { /* noop */ } } });

    el.nameInput.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); el.join.click(); } });
    el.join.addEventListener('click', () => {
      SOUND.prepare(SOC.Recent.list(8).map(SOC.Reactions.get));
      st.myName = SOC.cleanName(el.nameInput.value);
      store.set('beam.name', st.myName);
      renderMe();
      el.nameInput.blur();
      st.joined = true;
      try { el.video.load(); } catch (e) { /* noop: unlocks playback on iOS */ }
      talk.unlock();
      requestWake();
      setStatus('warn', 'Connecting');
      setState('connecting', 'Connecting…', 'Reaching the stream…');
      createPeer();
    });
    el.retry.addEventListener('click', fullReconnect);

    // ---------- hidden test mode (tap the logo / "Settings" title in ⚙ 7×)
    const lab = { src: null, bots: null, title: '' };
    let labSheet = null;
    function openLab() {
      store.set('beam.lab', true);
      if (st.lab) { toggleLabSheet(true); return; }
      try { sessionStorage.setItem('beam.labReturn', location.href); } catch (e) { /* noop */ }
      location.href = location.pathname + '?lab=1';
    }
    const labProgress = n => toast(`${n} more tap${n > 1 ? 's' : ''} for test mode`, '', 700);
    SOC.Test.secretTaps(el.stateIcon, 7, labProgress, openLab);
    SOC.Test.secretTaps($('#infoSheet .sheet-head h3'), 7, labProgress, openLab);

    // The new features, played by pretend friends
    const demo = {
      p: null, r: null,
      poll() {
        const p = demo.p = PARTY.Poll('Next episode?', ['Yes!', 'Sleep first', 'Snacks, then yes'], 12);
        const show = () => cards.poll(p.view());
        show();
        [900, 1700, 2600, 3300, 4600, 6000].forEach((t, i) => setTimeout(() => { p.vote('bot' + i, [0, 2, 0, 1, 0, 2][i]); show(); }, t));
        setTimeout(() => { p.open = false; show(); }, 12000);
      },
      vote(i) { if (demo.p && demo.p.vote(CID, i)) cards.poll(demo.p.view()); },
      people: () => [{ id: 'host', n: 'Maya' }, { id: 'b1', n: 'Kabir' }, { id: 'b2', n: 'Zoe' }, { id: CID, n: st.myName }],
      check() {
        const r = demo.r = PARTY.Ready();
        demo.show();
        [900, 2200].forEach((t, i) => setTimeout(() => { r.mark('b' + (i + 1)); demo.show(); }, t));
      },
      show() { const r = demo.r; cards.ready(r.view(demo.people())); if (r.all(demo.people())) setTimeout(() => PARTY.countdown(el.stage, 3, () => PARTY.reveal(el.video)), 1300); },
      ready() { if (demo.r && demo.r.mark(CID)) demo.show(); },
      draw() {
        const id = SOC.rid(8), n = 90;
        for (let i = 0; i <= n; i++) setTimeout(() => { const a = i / n * Math.PI * 2; ink.remote({ id, from: 'bot', k: 'p', c: '#ff4d6d', e: i === n, p: [Math.round(5000 + 1050 * Math.pow(Math.sin(a), 3) * 1.6), Math.round(4700 - (13 * Math.cos(a) - 5 * Math.cos(2 * a) - 2 * Math.cos(3 * a) - Math.cos(4 * a)) * 190)] }, 'Zoe'); }, i * 14);
      },
      voices() {
        const list = demo.people().map(p => Object.assign(p, { mic: p.id !== CID }));
        faces.render(list);
        const ids = ['host', 'b1', 'b2'];
        let k = 0;
        const t = setInterval(() => { const l = {}; if (k % 40 < 34) l[ids[Math.floor(k / 40) % 3]] = 3 + Math.round(Math.random() * 6); faces.levels(l); if (++k > 200) { clearInterval(t); faces.levels({}); faces.render([]); } }, 85);
      }
    };

    function labStart() {
      st.lab = true; st.joined = true; st.hostLive = true; st.hostPaused = false;
      document.title = 'Test mode · Beam';
      if (!st.myName) st.myName = 'You';
      renderMe();
      lab.bots = SOC.Test.Bots({
        onChat: m => onChat(m, false),
        onReact: (def, name) => showRx(def, { name })
      });
      buildLabSheet();
      setStatus('live', 'TEST');
      labSource('pattern');
      lab.bots.setChat(true);
      lab.bots.setReactions(true);
      setTimeout(() => lab.bots.say('hey! welcome to test mode 👋', 'Maya'), 1400);
      toast('🧪 Test mode · nothing here is sent anywhere', '', 2800);
    }
    function labSource(kind, file) {
      if (lab.src) { lab.src.stop(); lab.src = null; }
      const v = el.video;
      v.pause();
      v.srcObject = null;
      v.removeAttribute('src');
      st.mediaOk = false;
      refresh();
      if (kind === 'pattern' || kind === 'portrait') {
        const p = kind === 'portrait' ? SOC.Test.pattern(720, 1280, 30) : SOC.Test.pattern(1280, 720, 30);
        lab.src = p; lab.title = kind === 'portrait' ? 'Portrait pattern' : 'Test pattern';
        v.loop = false;
        v.srcObject = p.stream;
      } else {
        let url;
        if (kind === 'file') { url = URL.createObjectURL(file); lab.title = file.name; lab.src = { stop() { URL.revokeObjectURL(url); } }; }
        else { const s = SOC.Test.randomSample(); url = s.url; lab.title = s.title; lab.src = { stop() {} }; toast('Loading “' + s.title + '”…', '', 2200); }
        v.loop = true;
        v.src = url;
      }
      play();
    }
    el.video.addEventListener('error', () => {
      if (!st.lab || !el.video.getAttribute('src')) return;
      toast('Couldn\'t load that video. Check your internet, or pick a file.', 'bad', 4000);
      labSource('pattern');
    });
    el.video.addEventListener('loadedmetadata', () => {
      if (!st.lab) return;
      el.chip.hidden = false;
      el.chip.textContent = `${shortRes(el.video.videoWidth, el.video.videoHeight)} · ${lab.title}`;
      lockOrientation();
    });
    function toggleLabSheet(open) {
      if (!labSheet) return;
      labSheet.hidden = open != null ? !open : !labSheet.hidden;
      if (!labSheet.hidden) { el.sheet.hidden = true; el.info.classList.remove('active'); }
      showControls();
    }
    function buildLabSheet() {
      const btn = document.createElement('button');
      btn.className = 'lab-btn';
      btn.id = 'labBtn';
      btn.innerHTML = '🧪 <span>Test</span>';
      btn.addEventListener('click', e => { e.stopPropagation(); toggleLabSheet(); });
      $('#vTop').appendChild(btn);

      labSheet = document.createElement('div');
      labSheet.className = 'sheet lab-sheet';
      labSheet.hidden = true;
      labSheet.innerHTML = `
        <div class="sheet-head"><h3>🧪 Test mode</h3><button class="icon-btn" data-x aria-label="Close">${SOC.svg('<path d="M6 6l12 12M18 6L6 18"/>')}</button></div>
        <p class="lab-note">Everything stays on this device. Try fullscreen, both orientations, chat and reactions.</p>
        <div class="sub-head">Video</div>
        <div class="lab-grid">
          <button class="lab-opt" data-src="pattern"><b>Test pattern</b><span>16:9 · smooth motion</span></button>
          <button class="lab-opt" data-src="portrait"><b>Portrait</b><span>9:16 · tall video</span></button>
          <button class="lab-opt" data-src="movie"><b>Random film</b><span>streams from the web</span></button>
          <button class="lab-opt" data-src="file"><b>Your video</b><span>pick from this device</span></button>
        </div>
        <input type="file" accept="video/*" hidden data-file>
        <div class="sub-head">Pretend friends</div>
        <div class="toggle-row"><div><div class="t-title">Chat</div><div class="t-sub">Messages pop up every few seconds</div></div><label class="switch"><input type="checkbox" data-bot="chat" checked><span></span></label></div>
        <div class="toggle-row"><div><div class="t-title">Reactions</div><div class="t-sub">Little bursts from others</div></div><label class="switch"><input type="checkbox" data-bot="rx" checked><span></span></label></div>
        <div class="lab-grid">
          <button class="btn btn-ghost btn-sm" data-act="msg">Send a message</button>
          <button class="btn btn-ghost btn-sm" data-act="storm">Reaction storm</button>
          <button class="btn btn-ghost btn-sm" data-demo="voices">Voices</button>
          <button class="btn btn-ghost btn-sm" data-demo="draw">Drawing</button>
          <button class="btn btn-ghost btn-sm" data-demo="poll">Poll</button>
          <button class="btn btn-ghost btn-sm" data-demo="check">Ready check</button>
        </div>
        <button class="btn btn-ghost btn-block" data-act="exit">Exit test mode</button>`;
      el.stage.appendChild(labSheet);
      labSheet.addEventListener('click', e => e.stopPropagation());
      const q = s => labSheet.querySelector(s);
      q('[data-x]').addEventListener('click', () => toggleLabSheet(false));
      const fileIn = q('[data-file]');
      fileIn.addEventListener('change', () => { const f = fileIn.files && fileIn.files[0]; fileIn.value = ''; if (f) labSource('file', f); });
      labSheet.querySelectorAll('[data-src]').forEach(b => b.addEventListener('click', () => {
        if (b.dataset.src === 'file') { fileIn.click(); return; }
        labSource(b.dataset.src);
        toggleLabSheet(false);
      }));
      q('[data-bot="chat"]').addEventListener('change', e => lab.bots.setChat(e.target.checked));
      q('[data-bot="rx"]').addEventListener('change', e => lab.bots.setReactions(e.target.checked));
      q('[data-act="msg"]').addEventListener('click', () => { lab.bots.say(); toggleLabSheet(false); });
      labSheet.querySelectorAll('[data-demo]').forEach(b => b.addEventListener('click', () => { toggleLabSheet(false); demo[b.dataset.demo](); }));
      q('[data-act="storm"]').addEventListener('click', () => { lab.bots.storm(); toggleLabSheet(false); });
      q('[data-act="exit"]').addEventListener('click', () => {
        let back = '';
        try { back = sessionStorage.getItem('beam.labReturn') || ''; } catch (e) { /* noop */ }
        location.href = back && !/[?&]lab\b/.test(back) ? back : location.pathname;
      });
    }

    if (LAB && !room) {
      labStart();
    } else {
      setState('join', el.stateTitle.textContent, 'Tap below to join. Turn your phone sideways for the best view.');
      setStatus('', 'Not connected');
    }
    if (NATIVE && NATIVE.viewer) {
      NATIVE.viewer({
        mic: on => (on == null ? talk.mic.toggle() : talk.mic.set(!!on)),
        mute: on => { if (on == null) levels.vol.toggle(); else setMute(!!on); },
        react: id => { const d = SOC.Reactions.get(id); if (d) react(d); },
        /** Shrunk into a floating window: only the picture */
        mini: on => { el.player.classList.toggle('mini', !!on); if (on) { el.sheet.hidden = true; showTools(false); showMine(false); picker.close(); levels.close(); chat.close(); } zoom.rest(!!on); levels.rest(!!on); },
        exitFs, get fs() { return !!fsElement(); }, setChat, get chatOpen() { return st.chatOpen; },
        back() { // Android's back gesture, one layer at a time
          if (chat.close() || levels.close()) return true;
          if (micMenu.isOpen) micMenu.close(); else if (picker.isOpen) picker.close(); else if (ink.on) ink.set(false); else if (!el.toolSheet.hidden) showTools(false);
          else if (!el.mineSheet.hidden) showMine(false); else if (zoom.isOpen) zoom.open(false);
          else if (!el.sheet.hidden) { el.sheet.hidden = true; el.info.classList.remove('active'); } else if (st.chatOpen) setChat(false); else if (fsElement()) exitFs(); else return false;
          return true;
        },
        nudge, state: tellState, toast,
        // While this side shares its own screen (see tellRoom)
        say(t, re) { t = SOC.cleanText(t); if (t) say(t, re); },
        mrx: reactTo, seen: markSeen,
        typing: () => tx({ type: 'typing' }),
        ink: raw => { const d = PARTY.cleanInk(raw); if (d && my.got) { d.s = CID; if (!(d.k === 'l' && !d.e && link.fast(Object.assign({ t: 'ink' }, d)))) tx(d); } },
        vote: i => { if (st.pollId) tx({ type: 'vote', id: st.pollId, i }); },
        start: () => shareMine(), stop: () => stopMine(), pause: on => { if (my.got && (on == null || !!on !== my.paused)) pauseMine(); },
        draw: () => { if (st.mediaOk) ink.set(!ink.on); }, chat: () => setChat(!st.chatOpen),
        history: () => (my.got ? chatLog.slice(-60).map(forApp) : []),
        get sharing() { return !!my.got; }, people: () => tellRoom('people', st.people || []), resized: () => cast.apply(),
        setting: (k, v) => { if (k === 'audio') my.sound = !!v; }, sync() {}
      });
    }
  }

  /** Beam closed itself, and nothing runs any more */
  function closedScreen() {
    const d = document.createElement('div');
    d.className = 'shut';
    d.innerHTML = `<div class="shut-in"><span class="brand-mark big">${SOC.svg(TIMER.CLOCK)}</span><h1>Beam closed itself</h1><p>Your timer ran out. Sharing stopped, and everyone was disconnected.</p><button type="button" class="btn btn-primary btn-lg">Open Beam again</button></div>`;
    d.querySelector('button').addEventListener('click', () => location.reload());
    document.body.appendChild(d);
    document.title = 'Beam · closed';
  }

  // ------------------------------------------------------------------ boot
  function boot() {
    document.body.classList.remove('booting');
    if (typeof Peer !== 'function' || !(SOC && LINK && VOICE && PARTY && SNAP && ZOOM && SCREENS && TIMER)) {
      document.body.innerHTML = '<div class="noscript">Could not load Beam. Check your connection and refresh.</div>';
      return;
    }
    let shut = false;
    try { shut = MODE !== 'viewer' && sessionStorage.getItem('beam.closed') === '1'; sessionStorage.removeItem('beam.closed'); } catch (e) { /* noop */ }
    if (shut) { closedScreen(); return; }
    if (typeof RTCPeerConnection === 'undefined') {
      toast('This browser does not support WebRTC. Please use Chrome or Safari.', 'bad', 10000);
    }
    if (MODE === 'viewer') Viewer(); else Host();
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
  else boot();
})();
