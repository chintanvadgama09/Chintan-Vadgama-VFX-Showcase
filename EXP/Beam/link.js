/* ==========================================================================
   Beam · media link
   One peer connection per viewer carries everything: the picture, the movie's
   sound, voices both ways, and a lossy "fast" channel for pointers and levels.

   It's set up over the data channel that's already open, so it doesn't wait on
   the signaling server, and it's ready before you press Start: sharing then only
   swaps a track in, with nothing left to negotiate.

   The host always makes the offers. The viewer only answers.
   ========================================================================== */
'use strict';
window.BeamLink = (function () {
  const FAST = { negotiated: true, id: 1, ordered: false, maxRetransmits: 0 };
  const RES = {
    '2160': [3840, 2160], '1440': [2560, 1440], '1080': [1920, 1080],
    '720': [1280, 720], '540': [960, 540], '360': [640, 360]
  };

  function rid() {
    const b = new Uint8Array(6);
    crypto.getRandomValues(b);
    return Array.from(b, x => x.toString(16).padStart(2, '0')).join('');
  }
  function config(ice, relayOnly) {
    const c = { iceServers: ice, bundlePolicy: 'max-bundle', rtcpMuxPolicy: 'require' };
    if (relayOnly) c.iceTransportPolicy = 'relay';
    return c;
  }

  // Candidates can overtake the description they belong to: hold them until it's in
  function Candidates(pc) {
    let ready = false, held = [];
    const put = c => pc.addIceCandidate(c).catch(e => console.warn('[beam] candidate', e.message));
    return {
      add(c) { if (c && typeof c === 'object') { if (ready) put(c); else if (held.length < 100) held.push(c); } },
      flush() { ready = true; held.forEach(put); held = []; }
    };
  }
  function openFast(pc, onFast) {
    const ch = pc.createDataChannel('fast', FAST);
    ch.onmessage = e => {
      if (typeof e.data !== 'string' || e.data.length > 4000) return;
      let m = null;
      try { m = JSON.parse(e.data); } catch (err) { return; }
      if (m && typeof m === 'object') onFast(m);
    };
    return ch;
  }
  function sendFast(ch, msg) {
    if (!ch || ch.readyState !== 'open' || ch.bufferedAmount > 16000) return false;
    try { ch.send(JSON.stringify(msg)); return true; } catch (e) { return false; }
  }
  function watch(pc, fn) {
    pc.addEventListener('connectionstatechange', fn);
    pc.addEventListener('iceconnectionstatechange', fn);
  }

  /* o: ice, relayOnly, video, audio, voice (tracks or null), encoding,
        meta() → what the viewer needs to tune its answer, tune(sdp, meta),
        send(msg), onState(), onVoice(track), onFast(msg),
        PC: the app's own connection class, for a screen that's captured outside the page,
        bare: only picture and sound (the voices have a link of their own) */
  function Host(o) {
    const sid = rid();
    const pc = new (o.PC || RTCPeerConnection)(config(o.ice, o.relayOnly));
    const own = o.PC ? () => [] : () => [new MediaStream()];
    // Three separate streams on purpose. Browsers hold tracks of one stream back to line them up, and
    // after a pause or a new source that can cost half a second. The viewer keeps the lips in sync itself.
    const tv = pc.addTransceiver(o.video || 'video', { direction: 'sendonly', streams: own(), sendEncodings: [o.encoding || {}] });
    const ta = pc.addTransceiver(o.audio || 'audio', { direction: 'sendonly', streams: own() });
    const tm = o.bare ? null : pc.addTransceiver(o.voice || 'audio', { direction: 'sendrecv', streams: own() });
    const fast = o.bare ? null : openFast(pc, o.onFast);
    const cands = Candidates(pc);
    let busy = false, again = null, closed = false, answerT = null;

    pc.onicecandidate = e => { if (e.candidate && !closed) o.send({ type: 'rtc', s: sid, k: 'ice', c: e.candidate.toJSON() }); };
    pc.ontrack = e => { if (tm && e.transceiver === tm) o.onVoice(e.track); };
    watch(pc, () => { if (!closed) o.onState(); });

    async function negotiate(restart) {
      if (closed) return;
      if (busy) { again = { restart: !!(restart || (again && again.restart)) }; return; }
      busy = true;
      try {
        const offer = await pc.createOffer(restart ? { iceRestart: true } : undefined);
        const meta = o.meta();
        const sdp = o.tune(offer.sdp, meta);
        await pc.setLocalDescription({ type: 'offer', sdp });
        if (closed) return;
        o.send({ type: 'rtc', s: sid, k: 'offer', sdp, m: { v: tv.mid, a: ta.mid, t: tm ? tm.mid : null }, t: meta });
        clearTimeout(answerT);
        answerT = setTimeout(done, 10000); // never stay stuck if the answer got lost
      } catch (e) {
        console.warn('[beam] offer', e);
        done();
      }
    }
    function done() {
      clearTimeout(answerT);
      busy = false;
      if (again && !closed) { const a = again; again = null; negotiate(a.restart); }
    }
    async function onMsg(d) {
      if (closed || d.s !== sid) return;
      if (d.k === 'ice') { cands.add(d.c); return; }
      if (d.k !== 'answer' || typeof d.sdp !== 'string' || pc.signalingState !== 'have-local-offer') return;
      try { await pc.setRemoteDescription({ type: 'answer', sdp: d.sdp }); cands.flush(); }
      catch (e) { console.warn('[beam] answer', e); }
      done();
      if (!closed) o.onState();
    }
    const swap = (t, track) => (closed ? Promise.resolve() : t.sender.replaceTrack(track || null).catch(e => console.warn('[beam] replaceTrack', e.message)));

    negotiate(false);
    return {
      pc, onMsg,
      get mids() { return { video: tv.mid, audio: ta.mid, voice: tm ? tm.mid : null }; },
      senders: { video: tv.sender, audio: ta.sender, voice: tm ? tm.sender : null },
      setVideo: t => swap(tv, t),
      setAudio: t => swap(ta, t),
      retune: () => negotiate(false),
      restart: () => negotiate(true),
      fast: m => sendFast(fast, m),
      close() { closed = true; clearTimeout(answerT); try { pc.close(); } catch (e) { /* noop */ } }
    };
  }

  // ---------- how the picture and sound are sent. q: { resolution, fps, videoBitrate, audioBitrate, degradation }
  /** Safety net: if the capture comes in larger than the chosen resolution, let the encoder shrink it so the setting always holds */
  function scale(track, resolution) {
    const r = RES[resolution];
    if (!r || !track || !track.getSettings) return 1;
    const s = track.getSettings();
    if (!s.width || !s.height) return 1;
    // Long side against long side, so an upright phone or a tall window isn't shrunk to a stamp
    const k = Math.max(1, Math.max(s.width, s.height) / r[0], Math.min(s.width, s.height) / r[1]);
    return Math.round(k * 100) / 100;
  }
  const encoding = (q, by) => ({ maxBitrate: q.videoBitrate * 1000, maxFramerate: q.fps, scaleResolutionDownBy: by, priority: 'high', networkPriority: 'high' });
  /** What the other side needs to know to tune its answer */
  const meta = q => ({ codec: q.codec, stereo: q.stereo, sb: Math.round(Math.min(q.videoBitrate * 0.6, 6000)) });
  /** Changes a running link, one change after the other */
  function encode(link, q, by) {
    link.q = (link.q || Promise.resolve()).then(() => apply(link, q, by)).catch(e => console.warn('[beam] encoding', e));
  }
  async function apply(link, q, by) {
    if (link.pc.signalingState === 'closed') return;
    const set = async (sender, edit) => {
      for (const full of [true, false]) { // some browsers refuse the priority fields: try again without them
        const p = sender.getParameters();
        if (!p.encodings || !p.encodings.length) return;
        edit(p, p.encodings[0]);
        if (full) { p.encodings[0].priority = 'high'; p.encodings[0].networkPriority = 'high'; if (sender === link.senders.video) p.degradationPreference = q.degradation; }
        try { await sender.setParameters(p); return; } catch (e) { if (!full) console.warn('[beam] setParameters', e.message); }
      }
    };
    await set(link.senders.video, (p, enc) => { enc.maxBitrate = q.videoBitrate * 1000; enc.maxFramerate = q.fps; enc.scaleResolutionDownBy = by(); });
    await set(link.senders.audio, (p, enc) => { enc.maxBitrate = q.audioBitrate * 1000; });
    if (link.senders.voice) await set(link.senders.voice, (p, enc) => { enc.maxBitrate = 64000; });
  }

  /* o: ice (list, or a function that gives it), relayOnly(), tune(sdp, meta), send(msg), mic() → track or null,
        onTracks({video, audio, voice}), onState(), onFast(msg) */
  function Viewer(o) {
    let pc = null, sid = null, fast = null, cands = null, tm = null, mids = {}, chain = Promise.resolve();
    const early = new Map(); // candidates that arrived before their offer

    function reset() {
      const old = pc;
      pc = null; sid = null; fast = null; tm = null; cands = null; mids = {};
      if (old) { try { old.close(); } catch (e) { /* noop */ } }
    }
    function create(id) {
      reset();
      sid = id;
      const p = new RTCPeerConnection(config(typeof o.ice === 'function' ? o.ice() : o.ice, !!(o.relayOnly && o.relayOnly())));
      pc = p;
      cands = Candidates(p);
      fast = openFast(p, m => { if (pc === p) o.onFast(m); });
      p.onicecandidate = e => { if (pc === p && e.candidate) o.send({ type: 'rtc', s: id, k: 'ice', c: e.candidate.toJSON() }); };
      watch(p, () => { if (pc === p) o.onState(); });
      (early.get(id) || []).forEach(c => cands.add(c));
      early.clear();
    }
    async function onOffer(d) {
      const fresh = d.s !== sid;
      // The phone closed our side of this link (it does that to sleeping pages): only a new one will help
      if (!fresh && pc && pc.signalingState === 'closed') { o.send({ type: 'rejoin' }); return; }
      if (fresh) create(d.s);
      const p = pc, m = d.m || {};
      await p.setRemoteDescription({ type: 'offer', sdp: d.sdp });
      if (pc !== p) return;
      const by = mid => p.getTransceivers().find(t => t.mid === mid);
      const v = by(m.v), a = by(m.a), t = m.t == null ? null : by(m.t);
      mids = { video: m.v, audio: m.a, voice: m.t };
      if (t) {
        t.direction = 'sendrecv'; // room for our mic, so talking later needs no new handshake
        tm = t;
        if (fresh) await t.sender.replaceTrack(o.mic() || null).catch(() => {});
      }
      const ans = await p.createAnswer();
      const sdp = o.tune(ans.sdp, d.t || {});
      await p.setLocalDescription({ type: 'answer', sdp });
      if (pc !== p) return;
      cands.flush();
      o.send({ type: 'rtc', s: d.s, k: 'answer', sdp });
      if (fresh) o.onTracks({ video: v && v.receiver.track, audio: a && a.receiver.track, voice: t && t.receiver.track });
    }
    return {
      get pc() { return pc; },
      get mids() { return mids; },
      onMsg(d) {
        if (d.k === 'ice') {
          if (d.s === sid && cands) cands.add(d.c);
          else if (typeof d.s === 'string') {
            if (!early.has(d.s)) { if (early.size > 3) early.clear(); early.set(d.s, []); }
            const l = early.get(d.s);
            if (l.length < 60) l.push(d.c);
          }
          return;
        }
        if (d.k !== 'offer' || typeof d.sdp !== 'string' || typeof d.s !== 'string') return;
        chain = chain.then(() => onOffer(d)).catch(e => console.warn('[beam] offer', e));
      },
      setMic(track) { if (tm) tm.sender.replaceTrack(track || null).catch(e => console.warn('[beam] mic', e.message)); },
      get micSender() { return tm ? tm.sender : null; },
      fast: m => sendFast(fast, m),
      close: reset
    };
  }

  return { Host, Viewer, RES, scale, encoding, meta, encode };
})();
