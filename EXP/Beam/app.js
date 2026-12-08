/* ==========================================================================
   Beam · peer-to-peer screen sharing (host on PC, viewer on phone)
   Signaling: PeerJS (free public server by default). Media: WebRTC P2P.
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
  const SOC = window.BeamSocial;
  const NET_ERRORS = ['network', 'server-error', 'socket-error', 'socket-closed'];

  const DEFAULT_ICE = [
    { urls: ['stun:stun.l.google.com:19302', 'stun:stun1.l.google.com:19302'] },
    { urls: 'stun:stun.cloudflare.com:3478' }
  ];

  const RES = {
    '2160': [3840, 2160], '1440': [2560, 1440], '1080': [1920, 1080],
    '720': [1280, 720], '540': [960, 540], '360': [640, 360]
  };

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
    profile: 'high', contentHint: 'motion', audio: true, stereo: true, mic: false,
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

  function toast(msg, kind = '', ms = 3200) {
    const box = $('#toasts');
    const t = document.createElement('div');
    t.className = 'toast ' + kind;
    t.textContent = msg;
    box.appendChild(t);
    while (box.children.length > 3) box.firstChild.remove();
    setTimeout(() => { t.classList.add('out'); setTimeout(() => t.remove(), 260); }, ms);
  }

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
  function sdpSection(L, kind) {
    const s = L.findIndex(l => l.startsWith('m=' + kind));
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

  // Full-band Opus: high bitrate ceiling (real cap set via setParameters), stereo, FEC.
  function tuneOpus(sdp, stereo) {
    const L = sdp.split('\r\n');
    const sec = sdpSection(L, 'audio');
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
    const kv = [];
    if (fIdx >= 0) {
      L[fIdx].slice(prefix.length).split(';').forEach(p => {
        const [k, v] = p.split('=');
        if (k && k.trim()) kv.push([k.trim(), v === undefined ? null : v.trim()]);
      });
    }
    const set = (k, v) => { const i = kv.findIndex(x => x[0] === k); if (i >= 0) kv[i][1] = v; else kv.push([k, v]); };
    const del = k => { const i = kv.findIndex(x => x[0] === k); if (i >= 0) kv.splice(i, 1); };
    set('useinbandfec', '1');
    set('maxaveragebitrate', '510000');
    if (stereo) { set('stereo', '1'); set('sprop-stereo', '1'); } else { del('stereo'); del('sprop-stereo'); }
    const line = prefix + kv.map(([k, v]) => (v === null ? k : k + '=' + v)).join(';');
    if (fIdx >= 0) L[fIdx] = line; else L.splice(rtpIdx + 1, 0, line);
    return L.join('\r\n');
  }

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
      s = tuneOpus(s, o.stereo !== false);
      s = startBitrate(s, o.sb);
      return s;
    } catch (err) {
      console.warn('[beam] SDP tune skipped:', err);
      return sdp;
    }
  }

  // ------------------------------------------------------------------ stats
  async function readStats(pc, dir, prev) {
    const r = await pc.getStats();
    const rtpType = dir === 'out' ? 'outbound-rtp' : 'inbound-rtp';
    let v = null, a = null, pair = null, transport = null;
    r.forEach(s => {
      if (s.type === rtpType) {
        const kind = s.kind || s.mediaType;
        if (kind === 'video') { if (!v || (s.bytesSent || s.bytesReceived || 0) > (v.bytesSent || v.bytesReceived || 0)) v = s; }
        else if (kind === 'audio') a = s;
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
      if (dir === 'in') {
        o.lost = v.packetsLost || 0; o.recv = v.packetsReceived || 0;
        const dl = prev && prev.lost != null ? o.lost - prev.lost : 0;
        const dr = prev && prev.recv != null ? o.recv - prev.recv : 0;
        o.loss = dl + dr > 0 ? Math.max(0, dl) / (dl + dr) * 100 : 0;
        o.jitter = v.jitter != null ? Math.round(v.jitter * 1000) : null;
        o.dropped = v.framesDropped || 0;
      }
    }
    if (a) {
      const bytes = dir === 'out' ? a.bytesSent : a.bytesReceived;
      o.aBytes = bytes;
      o.akbps = prev && prev.aBytes != null && dt > 0 ? Math.max(0, (bytes - prev.aBytes) * 8 / dt) : null;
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

  // ==========================================================================
  //  HOST (PC)
  // ==========================================================================
  function Host() {
    $('#host').hidden = false;
    document.body.classList.add('mode-host');

    const S = Object.assign({}, DEFAULTS, store.get('beam.settings', {}));
    S.mic = false; // never auto-start the mic without a click
    if (params.get('srv')) S.signal = params.get('srv');
    const save = () => store.set('beam.settings', S);

    let roomId = store.get('beam.room', null);
    if (!roomId || !/^[a-z0-9]{6,32}$/.test(roomId)) { roomId = randId(); store.set('beam.room', roomId); }

    const st = {
      peer: null, retryTimer: null, retryN: 0, idRetries: 0, everOpen: false,
      viewers: new Map(), seq: 0,
      display: null, video: null, sysAudio: null,
      ctx: null, dest: null, mixTrack: null, sysGain: null, micGain: null, sysSrc: null, mic: null, micSrc: null,
      paused: false, previewOn: true, lastScale: 1, turnIce: [], statsTimer: null, recallTimer: null, titleTimer: null,
      chat: [], pip: null, leaving: new Map()
    };
    const wire = SOC.Wire();

    const el = {
      pill: $('#signalPill'), preview: $('#preview'), empty: $('#previewEmpty'), paused: $('#previewPaused'),
      hiddenNote: $('#previewHiddenNote'), live: $('#liveBadge'), chip: $('#sendStats'), bar: $('#stageBar'),
      start: $('#startBtn'), change: $('#changeSrcBtn'), pause: $('#pauseBtn'), stop: $('#stopBtn'),
      togglePrev: $('#togglePreviewBtn'), link: $('#shareLink'), copy: $('#copyBtn'), wa: $('#waBtn'),
      share: $('#nativeShareBtn'), qrBtn: $('#qrBtn'), qr: $('#qrBox'), newLink: $('#newLinkBtn'),
      profiles: $('#profiles'), customTag: $('#customTag'), list: $('#viewerList'), empty2: $('#viewerEmpty'),
      count: $('#viewerCount'), reneg: $('#renegHint'), reactLayer: $('#hostReactions')
    };

    // ---------- capability checks
    const canShare = !!(navigator.mediaDevices && navigator.mediaDevices.getDisplayMedia);
    if (!canShare) {
      el.empty.querySelector('h2').textContent = 'Open Beam on your computer';
      el.empty.querySelector('p').textContent = 'Screen sharing needs a desktop browser (Chrome, Edge or Firefox). To watch, open the invite link instead.';
      el.start.disabled = true;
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
        case 'mic': setMic(v); break;
        case 'hostName': renderLink(); broadcast({ type: 'hello', name: S.hostName, live: !!st.video, paused: st.paused }); break;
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
    function iceServers() {
      const list = DEFAULT_ICE.slice();
      const urls = validIce((S.turnUrl || '').split(',').map(s => s.trim()).filter(Boolean));
      if (urls.length) {
        const needsCreds = urls.some(u => /^turns?:/i.test(u));
        if (needsCreds && !(S.turnUser && S.turnPass)) toast('TURN needs a username and password, so it was skipped.', 'warn', 5000);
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

    // ---------- signaling peer
    function setSignal(kind, text) { setPill(el.pill, kind, text); }

    function createPeer() {
      clearTimeout(st.retryTimer);
      if (st.peer && !st.peer.destroyed) { try { st.peer.destroy(); } catch (e) { /* noop */ } }
      setSignal('warn', 'Connecting…');
      let p;
      try {
        p = new Peer(ROOM_PREFIX + roomId, peerOpts(S.signal, iceServers(), S.forceRelay));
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

    // A viewer reached us through signaling but the P2P link never opened:
    // almost always NAT / CGNAT / firewall, fixable only with a TURN relay.
    function warnStalled() {
      const now = Date.now();
      if (now - (st.lastStallWarn || 0) < 60000) return;
      st.lastStallWarn = now;
      const hasTurn = st.turnIce.length > 0 || !!(S.turnUrl && S.turnUser && S.turnPass);
      toast(hasTurn
        ? '⚠ A viewer found your link but could not connect, even with your TURN relay. Double-check the TURN details.'
        : '⚠ A viewer found your link, but your networks block a direct connection. Add a free TURN relay under “Connection & advanced”.', 'bad', 12000);
      const adv = $('details.adv');
      if (adv) { adv.open = true; adv.scrollIntoView({ behavior: 'smooth', block: 'center' }); }
      flashTitle('⚠️');
    }

    function onConn(conn) {
      const stall = setTimeout(() => { if (!conn.open) warnStalled(); }, 12000);
      conn.on('close', () => clearTimeout(stall));
      conn.on('open', () => {
        clearTimeout(stall);
        let v = st.viewers.get(conn.peer);
        if (v && v.conn !== conn) { const oc = v.conn; v.conn = conn; try { oc.close(); } catch (e) { /* noop */ } }
        let fresh = false;
        if (!v) {
          const md = conn.metadata || {};
          const cid = /^[a-z0-9]{6,16}$/.test(md.cid || '') ? md.cid : conn.peer;
          // Same phone reconnecting (reload / network blip): retire the stale entry quietly
          const stale = [...st.viewers.values()].find(x => x.cid === cid);
          if (stale) dropViewer(stale, false);
          v = {
            id: conn.peer, cid, n: stale ? stale.n : ++st.seq, device: String(md.device || '').slice(0, 16), name: SOC.cleanName(md.name),
            conn, call: null, out: null, theirs: null, rxBucket: [], chatBucket: []
          };
          st.viewers.set(conn.peer, v);
          const pendingLeave = st.leaving.get(cid);
          if (pendingLeave) { clearTimeout(pendingLeave); st.leaving.delete(cid); }
          fresh = !stale && !pendingLeave;
        }
        send(v, { type: 'hello', name: S.hostName || '', live: !!st.video, paused: st.paused });
        const defs = SOC.Reactions.customs();
        if (defs.length) send(v, { type: 'rdefs', list: defs });
        if (st.chat.length) send(v, { type: 'history', list: st.chat.slice(-60) });
        if (fresh) {
          toast(`👋 ${label(v)} joined`, 'ok');
          flashTitle('👋');
          sysMsg(`${vname(v)} joined`);
        }
        sendRoom();
        renderViewers();
        ensureStatsLoop();
      });
      conn.on('data', d => {
        const v = st.viewers.get(conn.peer);
        if (!v || v.conn !== conn) return;
        const m = wire.recv(conn, d);
        if (m) onViewerMsg(v, m);
      });
      conn.on('close', () => {
        const v = st.viewers.get(conn.peer);
        if (v && v.conn === conn) dropViewer(v, true);
      });
      conn.on('error', () => { /* close follows */ });
    }

    function onViewerMsg(v, d) {
      switch (d.type) {
        case 'join':
          // Repeat the live state: after a quick reload the first hello can get lost
          send(v, { type: 'state', live: !!st.video, paused: st.paused });
          if (st.video && !callAlive(v.call)) callViewer(v);
          break;
        case 'rejoin': if (st.video) callViewer(v); break;
        case 'react': {
          const def = SOC.Reactions.get(d.e);
          if (!def || !rateOk(v.rxBucket, 10, 1000)) break;
          showRx(def, { name: vname(v) });
          flashTitle(def.e || '✨');
          broadcast({ type: 'react', e: def.id, name: vname(v), from: v.cid }, v);
          break;
        }
        case 'chat': {
          const text = SOC.cleanText(d.text);
          if (!text || !rateOk(v.chatBucket, 6, 4000)) break;
          const m = { id: String(d.id || '').slice(0, 16) || SOC.rid(), name: vname(v), from: v.cid, text, ts: Date.now() };
          pushChat(m);
          broadcast({ type: 'chat', m });
          chat.add(m, false);
          flashTitle('💬');
          break;
        }
        case 'typing':
          chat.setTyping(vname(v));
          broadcast({ type: 'typing', name: vname(v), from: v.cid }, v);
          break;
        case 'name': {
          const n = SOC.cleanName(d.name);
          if (!n || n === v.name) break;
          const old = vname(v);
          v.name = n;
          if (v.el) v.el.querySelector('.viewer-name').textContent = label(v);
          sysMsg(`${old} is now ${n}`);
          break;
        }
        case 'rdefs': {
          if (!Array.isArray(d.list)) break;
          const fresh = [];
          d.list.slice(0, 20).forEach(def => { const r = SOC.Reactions.add(def, false); if (r && r.isNew) fresh.push(r.def); });
          if (fresh.length) broadcast({ type: 'rdefs', list: fresh }, v);
          break;
        }
        case 'stats': v.theirs = d.s && typeof d.s === 'object' ? d.s : null; break;
        case 'bye': dropViewer(v, true); break;
      }
    }

    function dropViewer(v, announce) {
      if (!st.viewers.has(v.id)) return;
      st.viewers.delete(v.id);
      if (v.call) { try { v.call.close(); } catch (e) { /* noop */ } v.call = null; }
      if (v.conn) { try { v.conn.close(); } catch (e) { /* noop */ } }
      if (v.el) v.el.remove();
      if (announce) {
        // Wait a moment: a reload or network blip brings the same phone straight back
        const who = label(v), nm = vname(v);
        clearTimeout(st.leaving.get(v.cid));
        st.leaving.set(v.cid, setTimeout(() => { st.leaving.delete(v.cid); toast(`${who} left`); sysMsg(`${nm} left`); }, 8000));
      }
      sendRoom();
      renderViewers();
    }

    // ---------- chat + reactions (host is the hub: it relays to every viewer)
    const fx = SOC.FX(() => (st.pip ? $('#socialFx') : el.reactLayer));
    function showRx(def, opt) {
      fx.play(def, opt);
    }
    function pushChat(m) {
      st.chat.push(m);
      if (st.chat.length > 120) st.chat.splice(0, st.chat.length - 120);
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
    }
    const chat = SOC.ChatView($('#hostChat'), {
      placeholder: 'Message everyone…',
      empty: 'Chat with your viewers here. They can chat and react from their phones.',
      onSend(text) {
        const m = { id: SOC.rid(), name: hostName(), host: true, from: 'host', text, ts: Date.now() };
        pushChat(m);
        chat.add(m, true);
        broadcast({ type: 'chat', m });
      },
      onTyping() { broadcast({ type: 'typing', name: hostName(), from: 'host' }); }
    });
    function react(def, btn) {
      showRx(def, { from: btn, self: true });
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
    SOC.Strip($('#hostStrip'), { count: 6, onPick: react, onMore: b => picker.toggle(b) });
    SOC.Strip($('#hostStrip2'), { count: 7, onPick: react, onMore: b => picker.toggle(b) });
    const moreBtn = document.createElement('button');
    moreBtn.type = 'button';
    moreBtn.className = 'chat-emoji';
    moreBtn.setAttribute('aria-label', 'Reactions');
    moreBtn.innerHTML = SOC.svg('<circle cx="12" cy="12" r="9"/><path d="M8.5 14.5s1.3 1.8 3.5 1.8 3.5-1.8 3.5-1.8M9 9.5h.01M15 9.5h.01"/>');
    moreBtn.addEventListener('click', e => { e.stopPropagation(); picker.toggle(moreBtn); });
    chat.slot.appendChild(moreBtn);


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
      ph.className = 'card pip-placeholder';
      ph.innerHTML = '<span>💬 Chat is in a floating window</span>';
      const back = document.createElement('button');
      back.className = 'btn btn-ghost btn-sm'; back.textContent = 'Bring it back';
      back.addEventListener('click', () => w.close());
      ph.appendChild(back);
      card.replaceWith(ph);
      w.document.body.appendChild(card);
      st.pip = w;
      popBtn.querySelector('span').textContent = 'Dock';
      chat.toEnd();
      w.addEventListener('pagehide', () => {
        ph.replaceWith(card);
        st.pip = null;
        popBtn.querySelector('span').textContent = 'Pop out';
        chat.toEnd();
      });
    }

    function callAlive(call) {
      const pc = call && call.peerConnection;
      return !!pc && ['new', 'connecting', 'connected', 'disconnected'].includes(pcState(pc));
    }

    function videoTransceiver(pc) {
      return pc.getTransceivers().find(t => t.receiver && t.receiver.track && t.receiver.track.kind === 'video');
    }

    function replaceVideo(call, track) {
      const pc = call && call.peerConnection;
      if (!pc || pcState(pc) === 'closed') return;
      const t = videoTransceiver(pc);
      if (t && t.sender) t.sender.replaceTrack(track).catch(e => console.warn('[beam] replaceTrack', e));
    }

    function callViewer(v) {
      const p = st.peer;
      if (!st.video || !p || p.destroyed || p.disconnected || !p.open) return; // viewer will ask again
      if (v.call) { const old = v.call; v.call = null; try { old.close(); } catch (e) { /* noop */ } }
      const tracks = [st.video];
      if (st.mixTrack) tracks.push(st.mixTrack);
      const stream = new MediaStream(tracks);
      const opts = { codec: S.codec, stereo: S.stereo, sb: Math.round(Math.min(S.videoBitrate * 0.6, 6000)) };
      let call;
      try {
        call = p.call(v.id, stream, { sdpTransform: sdp => mungeSdp(sdp, opts), metadata: opts });
      } catch (e) { console.warn('[beam] call failed', e); return; }
      if (!call) return;
      v.call = call; v.out = null;
      const pc = call.peerConnection;
      const onState = () => {
        if (v.call !== call) return;
        const s = pcState(pc);
        if (s === 'connected') applyEncoding(pc);
        if (s === 'failed') { v.call = null; try { call.close(); } catch (e) { /* noop */ } }
        renderViewers();
      };
      if (pc) {
        pc.addEventListener('connectionstatechange', onState);
        pc.addEventListener('iceconnectionstatechange', onState);
      }
      call.on('close', () => { if (v.call === call) { v.call = null; renderViewers(); } });
      call.on('error', () => { /* state handler covers it */ });
      renderViewers();
    }

    // ---------- encoder parameters (live, no reconnect)
    function applyEncoding(pc) {
      pc._beamQ = (pc._beamQ || Promise.resolve()).then(() => doApplyEncoding(pc)).catch(e => console.warn('[beam] encoding', e));
      return pc._beamQ;
    }
    async function doApplyEncoding(pc) {
      if (pcState(pc) === 'closed') return;
      for (const t of pc.getTransceivers()) {
        const kind = t.receiver && t.receiver.track && t.receiver.track.kind;
        const sender = t.sender;
        if (!sender || !kind) continue;
        const build = full => {
          const p = sender.getParameters();
          if (!p.encodings || !p.encodings.length) return null;
          const enc = p.encodings[0];
          if (kind === 'video') {
            enc.maxBitrate = S.videoBitrate * 1000;
            enc.maxFramerate = S.fps;
            enc.scaleResolutionDownBy = st.lastScale = targetScale();
            if (full) { enc.priority = 'high'; enc.networkPriority = 'high'; p.degradationPreference = S.degradation; }
          } else {
            enc.maxBitrate = S.audioBitrate * 1000;
            if (full) { enc.priority = 'high'; enc.networkPriority = 'high'; }
          }
          return p;
        };
        const p1 = build(true);
        if (!p1) continue;
        try { await sender.setParameters(p1); }
        catch (e) {
          const p2 = build(false);
          if (p2) { try { await sender.setParameters(p2); } catch (e2) { console.warn('[beam] setParameters', e2.message); } }
        }
      }
    }
    // Safety net: if the capture comes in larger than the chosen resolution,
    // let the encoder downscale so the setting always holds.
    function targetScale() {
      const r = RES[S.resolution];
      if (!r || !st.video || !st.video.getSettings) return 1;
      const s = st.video.getSettings();
      if (!s.width || !s.height) return 1;
      const k = Math.max(1, s.width / r[0], s.height / r[1]);
      return Math.round(k * 100) / 100;
    }
    function applyAllEncodings() {
      st.viewers.forEach(v => { const pc = v.call && v.call.peerConnection; if (pc && pcState(pc) === 'connected') applyEncoding(pc); });
    }

    function scheduleRecall() {
      clearTimeout(st.recallTimer);
      st.recallTimer = setTimeout(() => {
        const targets = [...st.viewers.values()].filter(v => v.conn && v.conn.open);
        if (!st.video || !targets.length) return;
        toast('Applying codec change…', '', 1800);
        targets.forEach(v => callViewer(v));
      }, 600);
    }

    // ---------- capture
    function videoConstraints() {
      const c = { frameRate: { ideal: S.fps, max: S.fps }, resizeMode: 'crop-and-scale' };
      const r = RES[S.resolution];
      if (r) { c.width = { max: r[0] }; c.height = { max: r[1] }; }
      return c;
    }

    function applyCapture() {
      if (!st.video) return;
      try { st.video.contentHint = S.contentHint; } catch (e) { /* noop */ }
      const t = st.video;
      t.applyConstraints(videoConstraints())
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
      st.micGain = st.ctx.createGain();
      st.sysGain.connect(st.dest);
      st.micGain.connect(st.dest);
      st.mixTrack = st.dest.stream.getAudioTracks()[0] || null;
      try { if (st.mixTrack) st.mixTrack.contentHint = 'music'; } catch (e) { /* noop */ }
      updateGains();
      st.ctx.resume().catch(() => {});
    }

    function updateGains() {
      if (st.sysGain) st.sysGain.gain.value = (S.audio && !st.paused) ? 1 : 0;
      if (st.micGain) st.micGain.gain.value = (S.mic && !st.paused) ? 1 : 0;
    }

    function connectSysAudio(track) {
      if (st.sysSrc) { try { st.sysSrc.disconnect(); } catch (e) { /* noop */ } st.sysSrc = null; }
      st.sysAudio = track || null;
      if (track && st.ctx) {
        st.sysSrc = st.ctx.createMediaStreamSource(new MediaStream([track]));
        st.sysSrc.connect(st.sysGain);
      }
    }

    async function setMic(on) {
      if (!on) {
        if (st.mic) st.mic.getTracks().forEach(t => t.stop());
        if (st.micSrc) { try { st.micSrc.disconnect(); } catch (e) { /* noop */ } }
        st.mic = null; st.micSrc = null;
        updateGains();
        return;
      }
      ensureMixer();
      try {
        st.mic = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true } });
        if (!S.mic) { st.mic.getTracks().forEach(t => t.stop()); st.mic = null; return; }
        st.micSrc = st.ctx.createMediaStreamSource(st.mic);
        st.micSrc.connect(st.micGain);
        updateGains();
        toast('🎙️ Microphone on', 'ok', 1800);
      } catch (e) {
        toast('Microphone unavailable: ' + (e.message || e.name), 'bad', 5000);
        S.mic = false; save(); syncControls();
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
      let stream;
      if (labSrc) stream = labSrc.stream;
      else {
        const audio = S.audio ? {
          echoCancellation: false, noiseSuppression: false, autoGainControl: false,
          channelCount: 2, sampleRate: 48000, suppressLocalAudioPlayback: false,
          restrictOwnAudio: true // keep this tab's own audio out of the shared system audio
        } : false;
        const opts = {
          video: videoConstraints(), audio,
          systemAudio: S.audio ? 'include' : 'exclude',
          selfBrowserSurface: 'exclude', surfaceSwitching: 'include', monitorTypeSurfaces: 'include'
        };
        try {
          stream = await navigator.mediaDevices.getDisplayMedia(opts);
        } catch (e) {
          if (e.name === 'NotAllowedError' || e.name === 'AbortError') { toast('Sharing cancelled'); return; }
          if (e.name === 'TypeError' || e.name === 'OverconstrainedError') {
            try { stream = await navigator.mediaDevices.getDisplayMedia({ video: true, audio: !!S.audio }); }
            catch (e2) { toast('Could not start sharing: ' + (e2.message || e2.name), 'bad', 6000); return; }
          } else { toast('Could not start sharing: ' + (e.message || e.name), 'bad', 6000); return; }
        }
      }
      const vt = stream.getVideoTracks()[0];
      if (!vt) { stream.getTracks().forEach(t => t.stop()); if (labSrc) labSrc.stop(); toast('No video in the selected source', 'bad'); return; }

      stopDisplay();
      st.display = stream; st.video = vt; st.paused = false; st.labSrc = labSrc;
      try { vt.contentHint = S.contentHint; } catch (e) { /* noop */ }
      vt.addEventListener('ended', () => { if (st.video === vt) stopShare(true); });
      const at = stream.getAudioTracks()[0];
      connectSysAudio(at);
      updateGains();
      if (S.audio && !at && !labSrc) toast('No audio is being shared. Use “Change source” and tick “Share tab audio” or “Share system audio”.', 'warn', 7000);

      setPreview();
      setLiveUi(true);

      st.viewers.forEach(v => {
        if (!(v.conn && v.conn.open)) return;
        if (callAlive(v.call)) { replaceVideo(v.call, vt); const pc = v.call.peerConnection; if (pc && pcState(pc) === 'connected') applyEncoding(pc); }
        else callViewer(v);
      });
      broadcast({ type: 'state', live: true, paused: false });
      ensureStatsLoop();
    }

    function stopShare(fromBrowser) {
      const had = !!st.video;
      stopDisplay();
      st.paused = false;
      updateGains();
      el.preview.srcObject = null;
      st.viewers.forEach(v => { if (v.call) replaceVideo(v.call, null); });
      broadcast({ type: 'state', live: false });
      setLiveUi(false);
      if (had) toast(fromBrowser ? 'Sharing stopped' : 'Stopped sharing');
    }

    function togglePause() {
      if (!st.video) return;
      st.paused = !st.paused;
      st.video.enabled = !st.paused;
      updateGains();
      el.paused.hidden = !st.paused;
      el.pause.querySelector('span').textContent = st.paused ? 'Resume' : 'Pause';
      el.pause.classList.toggle('btn-primary', st.paused);
      el.pause.classList.toggle('btn-ghost', !st.paused);
      broadcast({ type: 'state', live: true, paused: st.paused });
    }

    function setPreview() {
      if (st.video && st.previewOn) {
        el.preview.srcObject = new MediaStream([st.video]);
        el.preview.play().catch(() => {});
      } else el.preview.srcObject = null;
      el.hiddenNote.hidden = !(st.video && !st.previewOn);
      el.togglePrev.classList.toggle('active', !st.previewOn);
    }

    function setLiveUi(live) {
      el.empty.hidden = live;
      el.bar.hidden = !live;
      el.live.hidden = !live;
      el.chip.hidden = !live;
      el.paused.hidden = true;
      el.pause.querySelector('span').textContent = 'Pause';
      el.pause.classList.remove('btn-primary'); el.pause.classList.add('btn-ghost');
      if (!live) { el.hiddenNote.hidden = true; el.chip.textContent = ''; }
      renderViewers();
    }

    el.start.addEventListener('click', () => startShare());
    el.change.addEventListener('click', () => startShare());
    el.stop.addEventListener('click', () => stopShare(false));
    el.pause.addEventListener('click', togglePause);
    el.togglePrev.addEventListener('click', () => { st.previewOn = !st.previewOn; setPreview(); });

    // ---------- link + sharing
    function linkUrl() {
      const u = new URL(location.href);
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
      if (!el.qr.hidden) renderQr();
    }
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
    el.qrBtn.addEventListener('click', () => {
      el.qr.hidden = !el.qr.hidden;
      el.qrBtn.classList.toggle('btn-primary', !el.qr.hidden);
      if (!el.qr.hidden) renderQr();
    });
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
    $('#applyNetBtn').addEventListener('click', async () => {
      if (st.viewers.size && !confirm('Reconnect with the new connection settings?\n\nViewers will reconnect automatically.')) return;
      $('#applyNetBtn').classList.remove('btn-primary');
      await fetchTurn();
      st.everOpen = false; st.idRetries = 0; st.retryN = 0;
      [...st.viewers.values()].forEach(v => dropViewer(v, false));
      renderLink();
      createPeer();
    });

    // ---------- viewer list + stats
    function viewerEl(v) {
      if (v.el) return v.el;
      const d = document.createElement('div');
      d.className = 'viewer';
      d.innerHTML = `<div class="viewer-top">
          <div class="avatar">${v.n}</div>
          <div><div class="viewer-name"></div><div class="viewer-state"><i class="dot"></i><span></span></div></div>
          <button class="icon-btn" title="Disconnect this viewer" aria-label="Disconnect"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6L6 18"/></svg></button>
        </div>
        <div class="vstats"></div><div class="vwarn" hidden></div>`;
      d.querySelector('.viewer-name').textContent = label(v);
      d.querySelector('button').addEventListener('click', () => { send(v, { type: 'kick' }); setTimeout(() => dropViewer(v, false), 150); toast(`${label(v)} disconnected`); });
      v.el = d;
      return d;
    }

    function viewerStatus(v) {
      if (!st.video) return ['', 'Connected · waiting for you to share'];
      const pc = v.call && v.call.peerConnection;
      const s = pc ? pcState(pc) : 'none';
      if (s === 'connected') {
        const path = v.out && v.out.path ? ' · ' + v.out.path : '';
        return ['ok', (st.paused ? 'Paused' : 'Watching') + path];
      }
      if (s === 'disconnected') return ['warn', 'Unstable · recovering…'];
      if (s === 'failed') return ['bad', 'Connection failed · retrying'];
      return ['warn', 'Starting stream…'];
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
        const o = v.out, t = v.theirs;
        const live = !!(st.video && o && v.call && pcState(v.call.peerConnection) === 'connected');
        const box = d.querySelector('.vstats');
        box.hidden = !live;
        if (live) {
          const cells = [
            ['Sending', fmtRate(o.kbps)],
            ['Encoding', o.w ? `${o.w}×${o.h}` : '–'],
            ['FPS out', o.fps != null ? o.fps : '–'],
            ['Her view', t && t.w ? `${shortRes(t.w, t.h)}${t.fps != null ? ' @' + t.fps : ''}` : '–'],
            ['Loss', t && t.loss != null ? t.loss.toFixed(1) + '%' : '–'],
            ['Ping', o.rtt != null ? o.rtt + ' ms' : '–']
          ];
          box.innerHTML = cells.map(([a, b]) => `<div class="vstat"><b>${b}</b><span>${a}</span></div>`).join('');
        }
        const w = d.querySelector('.vwarn');
        let warn = '';
        if (live && o.qlr === 'cpu') warn = '⚠ Your PC can\'t keep up encoding. Try a lower profile or H.264.';
        else if (live && o.qlr === 'bandwidth') warn = '⚠ Network is limiting quality. Try Smooth or Speed.';
        else if (live && t && t.loss > 5) warn = '⚠ Her connection is dropping packets. Try a lower profile.';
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
          const pc = v.call && v.call.peerConnection;
          if (!pc || pcState(pc) === 'closed') { v.out = null; continue; }
          try { v.out = await readStats(pc, 'out', v.out); } catch (e) { /* closed mid-read */ }
        }
        if (st.video && Math.abs(targetScale() - st.lastScale) > 0.01) applyAllEncodings();
        renderViewers();
        updateChip();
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
    let labCard = null, bots = null;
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
      if (labCard && open !== true) { labCard.remove(); labCard = null; return; }
      if (labCard) { labCard.scrollIntoView({ behavior: 'smooth', block: 'nearest' }); return; }
      labCard = document.createElement('section');
      labCard.className = 'card lab-card';
      labCard.innerHTML = `
        <div class="card-head"><h3>🧪 Test mode</h3><button class="icon-btn sm" data-x aria-label="Close">${SOC.svg('<path d="M6 6l12 12M18 6L6 18"/>')}</button></div>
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
      $('.col-side').prepend(labCard);
      const q = s => labCard.querySelector(s);
      const fileIn = q('[data-file]');
      q('[data-x]').addEventListener('click', () => toggleLab(false));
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
      labCard.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }

    // ---------- go
    renderLink();
    fetchTurn().finally(createPeer);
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
      joinName: $('#joinName'), stateChat: $('#stateChatBtn')
    };

    const st = {
      peer: null, conn: null, call: null, joined: false, kicked: false,
      retryTimer: null, peerRetryTimer: null, peerRetryN: 0,
      hostLive: null, hostPaused: false, hostName, mediaOk: false, wantMuted: false,
      stats: null, statsTimer: null, statsN: 0, wake: null, discTimer: null, noStreamTimer: null,
      buffer: store.get('beam.buffer', 'smooth'), idleTimer: null, mode: 'join',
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

    function setState(mode, title, text) {
      st.mode = mode;
      el.player.classList.toggle('blocking', !(mode === 'hidden' || mode === 'paused' || (mode === 'waitingShare' && st.mediaOk)));
      el.player.classList.toggle('in-room', !!(st.lab || (st.conn && st.conn.open)));
      if (mode === 'hidden') { el.state.classList.add('gone'); scheduleIdle(); return; }
      el.state.classList.remove('gone');
      el.state.classList.toggle('soft', mode === 'paused' || (mode === 'waitingShare' && st.mediaOk));
      el.stateTitle.textContent = title;
      el.stateText.textContent = text || '';
      el.join.hidden = mode !== 'join';
      el.joinName.hidden = mode !== 'join';
      el.stateChat.hidden = !(['waitingShare', 'paused'].includes(mode) && st.conn && st.conn.open) || st.chatOpen;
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
      if (st.lab) {
        setStatus('live', 'TEST');
        if (st.mediaOk) setState('hidden'); else setState('connecting', 'Loading test video…', '');
        return;
      }
      const connOpen = !!(st.conn && st.conn.open);
      if (st.hostLive && st.hostPaused) {
        setStatus('warn', 'Paused');
        setState('paused', 'Paused', `${who() || 'The host'} paused the stream. It'll resume right here.`);
      } else if (st.hostLive && st.mediaOk) {
        setStatus('live', 'LIVE');
        setState('hidden');
      } else if (st.hostLive) {
        setStatus('warn', 'Starting…');
        setState('connecting', 'Starting stream…', 'Almost there.');
      } else if (connOpen && st.hostLive === false) {
        setStatus('ok', 'Connected');
        setState('waitingShare', 'Connected 🎉', `Waiting for ${who() || 'the host'} to start sharing…`);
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
      p.on('call', call => onCall(call));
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
      try { conn = p.connect(ROOM_PREFIX + room, { reliable: true, serialization: 'json', metadata: { device: deviceLabel(), name: st.myName, cid: CID } }); }
      catch (e) { conn = null; }
      if (!conn) { scheduleConnect(2000); return; }
      st.conn = conn;
      let opened = false;
      if (!st.mediaOk && st.mode === 'connecting' && !st.failN) {
        setState('connecting', 'Connecting…', `Opening a direct link to ${who() || 'the host'}…`);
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
        opened = true; st.failN = 0;
        tx({ type: 'join' });
        const mine = SOC.Reactions.mine();
        if (mine.length) tx({ type: 'rdefs', list: mine });
        refresh();
        armNoStream();
      });
      conn.on('data', d => {
        if (st.conn !== conn) return;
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
          st.hostLive = !!d.live; st.hostPaused = !!d.paused;
          refresh();
          break;
        case 'state':
          st.hostLive = !!d.live; st.hostPaused = !!d.paused;
          if (st.hostLive) armNoStream();
          refresh();
          break;
        case 'react': {
          const def = SOC.Reactions.get(d.e);
          if (def) showRx(def, { name: SOC.cleanName(d.name) });
          break;
        }
        case 'chat': if (d.m && typeof d.m === 'object') onChat(d.m, false); break;
        case 'history': if (Array.isArray(d.list)) d.list.slice(-80).forEach(m => onChat(m, true)); break;
        case 'typing': if (d.from !== myId()) chat.setTyping(SOC.cleanName(d.name) || 'Someone'); break;
        case 'rdefs': if (Array.isArray(d.list)) d.list.slice(0, 60).forEach(def => SOC.Reactions.add(def, false)); break;
        case 'room': st.watching = Math.max(0, d.n | 0); renderDockSub(); break;
        case 'kick':
          st.kicked = true;
          teardown();
          setStatus('bad', 'Disconnected');
          setState('ended', 'Session ended', `${who() || 'The host'} ended the session.`);
          break;
      }
    }

    function onCall(call) {
      if (st.kicked) { try { call.close(); } catch (e) { /* noop */ } return; }
      const old = st.call;
      st.call = call;
      if (old) { try { old.close(); } catch (e) { /* noop */ } }
      const meta = call.metadata || {};
      try {
        call.answer(undefined, { sdpTransform: sdp => mungeSdp(sdp, { codec: meta.codec, stereo: meta.stereo !== false, sb: meta.sb }) });
      } catch (e) { console.warn('[beam] answer', e); }
      call.on('stream', s => {
        if (st.call !== call) return;
        if (st.hostLive == null) st.hostLive = true; // a picture arriving means the host is sharing
        attach(s);
      });
      call.on('close', () => {
        if (st.call !== call) return;
        st.call = null; st.mediaOk = false;
        refresh(); armNoStream();
      });
      call.on('error', () => { /* state handler covers it */ });
      const pc = call.peerConnection;
      if (pc) {
        const onState = () => onPcState(call, pc);
        pc.addEventListener('connectionstatechange', onState);
        pc.addEventListener('iceconnectionstatechange', onState);
        pc.addEventListener('track', () => applyBuffer(pc));
      }
      st.stats = null;
      ensureStats();
    }

    function onPcState(call, pc) {
      if (st.call !== call) return;
      const s = pcState(pc);
      if (s === 'connected') {
        clearTimeout(st.discTimer);
        applyBuffer(pc);
        if (el.video.srcObject && !el.video.paused) { st.mediaOk = true; refresh(); }
      } else if (s === 'disconnected') {
        setStatus('warn', 'Unstable');
        clearTimeout(st.discTimer);
        st.discTimer = setTimeout(() => { if (st.call === call && pcState(pc) !== 'connected') requestRejoin(); }, 5000);
      } else if (s === 'failed') {
        requestRejoin();
      }
    }

    function requestRejoin() {
      st.mediaOk = false;
      if (st.conn && st.conn.open) { try { st.conn.send({ type: 'rejoin' }); } catch (e) { /* noop */ } }
      else connectHost();
      refresh();
      armNoStream();
    }

    // If the host is live but no media arrives, ask again.
    function armNoStream() {
      clearTimeout(st.noStreamTimer);
      st.noStreamTimer = setTimeout(() => {
        if (st.kicked || !st.joined) return;
        if (st.hostLive && !st.mediaOk && st.conn && st.conn.open) {
          try { st.conn.send({ type: 'rejoin' }); } catch (e) { /* noop */ }
          armNoStream();
        }
      }, 9000);
    }

    function teardown() {
      clearTimeout(st.retryTimer); clearTimeout(st.discTimer); clearTimeout(st.noStreamTimer);
      if (st.call) { try { st.call.close(); } catch (e) { /* noop */ } st.call = null; }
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

    el.video.addEventListener('playing', () => {
      const pc = st.call && st.call.peerConnection;
      if (pc && pcState(pc) === 'connected') { st.mediaOk = true; refresh(); }
      else if (!pc) { st.mediaOk = true; refresh(); }
    });
    el.video.addEventListener('webkitendfullscreen', () => setTimeout(play, 50));
    el.video.addEventListener('pause', () => { if (st.mediaOk && document.visibilityState === 'visible') setTimeout(play, 300); });

    function updateMuteUi() {
      const muted = el.video.muted;
      el.mute.classList.toggle('muted', muted);
      el.mute.setAttribute('aria-label', muted ? 'Unmute' : 'Mute');
      if (!muted) el.unmute.hidden = true;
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
      st.wantMuted = !el.video.muted;
      el.video.muted = st.wantMuted;
      if (!st.wantMuted) { el.unmute.hidden = true; el.video.play().catch(() => {}); }
      updateMuteUi();
      showControls();
    });

    // ---------- fit / fill (button, double-tap or pinch)
    function setFill(on, quiet) {
      if (on === el.player.classList.contains('fill')) return;
      el.player.classList.toggle('fill', on);
      el.fit.classList.toggle('active', on);
      el.fit.setAttribute('aria-label', on ? 'Fit to screen' : 'Fill screen');
      if (!quiet) toast(on ? 'Zoomed to fill' : 'Fit to screen', '', 900);
    }
    const toggleFit = () => setFill(!el.player.classList.contains('fill'));
    el.fit.addEventListener('click', e => { e.stopPropagation(); toggleFit(); showControls(); });

    // ---------- fullscreen
    // Android, desktop and iPad: the whole player (video + chat + reactions)
    // goes fullscreen, and the screen locks to the video's orientation.
    // iPhone has no element fullscreen, so it falls back to the native player.
    const fsElement = () => document.fullscreenElement || document.webkitFullscreenElement || null;
    const canFs = !!((el.player.requestFullscreen || el.player.webkitRequestFullscreen) &&
      (document.fullscreenEnabled || document.webkitFullscreenEnabled));
    function lockOrientation() {
      const o = screen.orientation;
      if (!o || !o.lock || !fsElement()) return;
      const w = el.video.videoWidth, ht = el.video.videoHeight;
      o.lock(w && ht && ht > w * 1.1 ? 'portrait' : 'landscape').catch(() => { /* desktop / not allowed */ });
    }
    async function enterFs() {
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
    el.video.addEventListener('resize', lockOrientation);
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

    // Pinch on the video: spread fingers → fill, pinch in → fit
    const pts = new Map();
    let pinch0 = 0;
    const pdist = () => { const [a, b] = Array.from(pts.values()); return Math.hypot(a.x - b.x, a.y - b.y); };
    el.video.addEventListener('pointerdown', e => {
      pts.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (pts.size === 2) pinch0 = pdist();
    });
    el.video.addEventListener('pointermove', e => {
      if (!pts.has(e.pointerId)) return;
      pts.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (pts.size !== 2 || !pinch0) return;
      const r = pdist() / pinch0;
      if (r > 1.18) { setFill(true); pinch0 = 0; } else if (r < 0.85) { setFill(false); pinch0 = 0; }
    });
    ['pointerup', 'pointercancel', 'pointerleave'].forEach(ev => el.video.addEventListener(ev, e => {
      pts.delete(e.pointerId);
      if (pts.size < 2) pinch0 = 0;
    }));

    // Info sheet
    el.info.addEventListener('click', e => { e.stopPropagation(); el.sheet.hidden = !el.sheet.hidden; el.info.classList.toggle('active', !el.sheet.hidden); showControls(); renderStats(); });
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
    function applyBuffer(pc) {
      if (!canBuffer || !pc) return;
      const ms = st.buffer === 'smooth' ? 400 : null;
      pc.getReceivers().forEach(r => {
        try {
          if ('jitterBufferTarget' in r) r.jitterBufferTarget = ms;
          else if ('playoutDelayHint' in r) r.playoutDelayHint = ms == null ? null : ms / 1000;
        } catch (e) { /* noop */ }
      });
    }
    $$('button', bufSeg).forEach(b => b.addEventListener('click', () => {
      st.buffer = b.dataset.v; store.set('beam.buffer', st.buffer); syncBuffer();
      applyBuffer(st.call && st.call.peerConnection);
    }));
    syncBuffer();


    // ---------- reactions
    const fx = SOC.FX(() => el.reactLayer);
    const myId = () => CID;
    function showRx(def, opt) { fx.play(def, opt); }
    function react(def, btn) {
      showRx(def, { from: btn, self: true });
      tx({ type: 'react', e: def.id });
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
    const chat = SOC.ChatView($('#viewChat'), {
      placeholder: 'Say something…',
      onSend(text) {
        if (!st.lab && !(st.conn && st.conn.open)) { toast('Not connected yet', 'warn', 1600); return false; }
        const m = { id: SOC.rid(), name: st.myName || 'You', text, ts: Date.now() };
        chat.add(m, true);
        tx({ type: 'chat', id: m.id, text });
        if (lab.bots) lab.bots.reply();
        return true;
      },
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
      const msg = { id: String(m.id || '').slice(0, 16), name: SOC.cleanName(m.name), from: m.from, host: !!m.host, sys: !!m.sys, text, ts: Number(m.ts) || Date.now() };
      if (!chat.add(msg, mine) || mine || history || msg.sys) return;
      if (!st.chatOpen) {
        st.unread++;
        renderBadge();
        floats.push(msg);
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
      el.player.classList.toggle('chat-open', open);
      el.dock.setAttribute('aria-hidden', String(!open));
      el.chatBtn.classList.toggle('active', open);
      if (open) {
        st.unread = 0; renderBadge(); floats.clear();
        el.stateChat.hidden = true;
        setTimeout(() => chat.toEnd(), 60);
      } else {
        chat.input.blur();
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
    chat.input.addEventListener('focus', () => { el.player.classList.add('typing'); showControls(); });
    chat.input.addEventListener('blur', () => { el.player.classList.remove('typing'); setTimeout(() => window.scrollTo(0, 0), 50); });

    // ---------- controls auto-hide + gestures
    function showControls() {
      el.player.classList.remove('idle');
      scheduleIdle();
    }
    function scheduleIdle() {
      clearTimeout(st.idleTimer);
      st.idleTimer = setTimeout(() => {
        const sheetsClosed = el.sheet.hidden && (!labSheet || labSheet.hidden);
        if (st.mode === 'hidden' && sheetsClosed && st.mediaOk && !picker.isOpen && !rail.busy &&
            !el.player.classList.contains('typing')) el.player.classList.add('idle');
        else if (st.mode === 'hidden') scheduleIdle();
      }, 3500);
    }
    // Single tap: show / hide controls. Double tap: react. Keep tapping: more reactions.
    let lastTap = 0, tapTimer = null, streakUntil = 0;
    el.stage.addEventListener('click', e => {
      if (e.target.closest('button, input, .sheet, .v-controls, .rx-picker')) return;
      if (!el.state.classList.contains('gone') || pts.size) return;
      const now = Date.now();
      if (now < streakUntil || now - lastTap < 280) {
        clearTimeout(tapTimer); lastTap = 0; streakUntil = now + 600;
        quickReact(e);
        return;
      }
      lastTap = now;
      tapTimer = setTimeout(() => {
        if (el.player.classList.contains('idle')) showControls();
        else if (st.mediaOk && el.sheet.hidden) { clearTimeout(st.idleTimer); el.player.classList.add('idle'); }
      }, 280);
    });
    // One-time tips, the first time the video plays
    el.video.addEventListener('playing', () => {
      if (store.get('beam.tips2', false)) return;
      store.set('beam.tips2', true);
      setTimeout(() => toast('Tip: double-tap the video to react ❤️ · hold a reaction to keep sending', '', 4200), 1500);
    }, { once: true });
    el.player.addEventListener('mousemove', showControls);

    // ---------- stats
    function ensureStats() {
      if (st.statsTimer) return;
      st.statsTimer = setInterval(async () => {
        const pc = st.call && st.call.peerConnection;
        if (!pc || pcState(pc) === 'closed') { el.chip.hidden = true; return; }
        try { st.stats = await readStats(pc, 'in', st.stats); } catch (e) { return; }
        const o = st.stats;
        if (st.mediaOk && o.w) {
          el.chip.hidden = false;
          el.chip.textContent = `${shortRes(o.w, o.h)}${o.fps != null ? o.fps : ''} · ${fmtRate(o.kbps)}`;
        } else el.chip.hidden = true;
        if (!el.sheet.hidden) renderStats();
        if (++st.statsN % 2 === 0 && st.conn && st.conn.open) {
          try {
            st.conn.send({ type: 'stats', s: { w: o.w || 0, h: o.h || 0, fps: o.fps, kbps: o.kbps != null ? Math.round(o.kbps) : null, loss: o.loss != null ? Math.round(o.loss * 10) / 10 : null, path: o.path || null } });
          } catch (e) { /* noop */ }
        }
      }, 1000);
    }
    function renderStats() {
      const o = st.stats || {};
      const rows = [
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
      const pc = st.call && st.call.peerConnection;
      if (st.hostLive && (!pc || ['failed', 'closed'].includes(pcState(pc)))) requestRejoin();
      if (el.video.srcObject && el.video.paused) play();
    }

    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') { requestWake(); nudge(); }
    });
    window.addEventListener('online', nudge);
    window.addEventListener('pagehide', () => { if (st.conn && st.conn.open) { try { st.conn.send({ type: 'bye' }); } catch (e) { /* noop */ } } });

    el.nameInput.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); el.join.click(); } });
    el.join.addEventListener('click', () => {
      st.myName = SOC.cleanName(el.nameInput.value);
      store.set('beam.name', st.myName);
      renderMe();
      el.nameInput.blur();
      st.joined = true;
      try { el.video.load(); } catch (e) { /* noop: unlocks playback on iOS */ }
      requestWake();
      setStatus('warn', 'Connecting');
      setState('connecting', 'Connecting…', 'Reaching the stream…');
      createPeer();
    });
    el.retry.addEventListener('click', fullReconnect);

    // ---------- hidden test mode (tap the logo / "Stream info" title 7×)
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
  }

  // ------------------------------------------------------------------ boot
  function boot() {
    document.body.classList.remove('booting');
    if (typeof Peer !== 'function') {
      document.body.innerHTML = '<div class="noscript">Could not load Beam. Check your connection and refresh.</div>';
      return;
    }
    if (typeof RTCPeerConnection === 'undefined') {
      toast('This browser does not support WebRTC. Please use Chrome or Safari.', 'bad', 10000);
    }
    if (MODE === 'viewer') Viewer(); else Host();
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
  else boot();
})();
