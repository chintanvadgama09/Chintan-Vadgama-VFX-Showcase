/* Networking.
   1) Room codes  — PeerJS's free public broker introduces the two browsers and moves go directly
                    device-to-device. If the networks block that, relay.js carries them instead.
   2) Manual pair — no server at all: swap two codes (copy/paste) between the devices.
   Both produce a Link: { send(obj), onmessage(obj), onclose(), close() }. */
(function () {
  'use strict';
  const PEERJS_URL = 'https://unpkg.com/peerjs@1.5.4/dist/peerjs.min.js';
  const PREFIX = 'chess-arena-lan-v1-';
  const ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const RTC_CONFIG = { iceServers: [{ urls: ['stun:stun.l.google.com:19302', 'stun:stun.cloudflare.com:3478'] }] };

  const Link = Relay.Link;
  // Remembered on this device, so the host can tell "my opponent is back" from "a stranger".
  const clientId = (() => {
    let id = null;
    try { id = localStorage.getItem('chessArena.cid'); } catch (e) { /* ignore */ }
    if (!id) { id = Relay.randomId(); try { localStorage.setItem('chessArena.cid', id); } catch (e) { /* ignore */ } }
    return id;
  })();

  function wrapPeerConn(conn) {
    const l = new Link('room');
    l.send = (o) => { if (conn.open) conn.send(o); };
    l.close = () => { l._closed = true; try { conn.close(); } catch (e) { /* ignore */ } };
    conn.on('data', (d) => l._msg(d));
    conn.on('close', () => l._close());
    conn.on('error', () => l._close());
    // detect dead connections (e.g. phone went to sleep)
    const pc = conn.peerConnection;
    if (pc) pc.addEventListener('connectionstatechange', () => {
      if (['failed', 'closed'].includes(pc.connectionState)) l._close();
    });
    return l;
  }

  function wrapChannel(dc, pc) {
    const l = new Link('manual');
    l.send = (o) => { if (dc.readyState === 'open') dc.send(JSON.stringify(o)); };
    l.close = () => { l._closed = true; try { dc.close(); pc.close(); } catch (e) { /* ignore */ } };
    dc.onmessage = (e) => { try { l._msg(JSON.parse(e.data)); } catch (err) { /* ignore */ } };
    dc.onclose = () => l._close();
    pc.addEventListener('connectionstatechange', () => {
      if (['failed', 'closed'].includes(pc.connectionState)) l._close();
    });
    return l;
  }

  let peerLoading = null;
  function loadPeer() {
    if (window.Peer) return Promise.resolve();
    if (!peerLoading) peerLoading = new Promise((res, rej) => {
      const s = document.createElement('script');
      s.src = PEERJS_URL; s.async = true;
      s.onload = () => res();
      s.onerror = () => { peerLoading = null; rej(new Error('Could not load the connection library. Are you online? Try “Offline pairing” instead.')); };
      document.head.appendChild(s);
    });
    return peerLoading;
  }

  function makeCode(n = 5) {
    let s = '';
    const r = crypto.getRandomValues(new Uint32Array(n));
    for (let i = 0; i < n; i++) s += ALPHABET[r[i] % ALPHABET.length];
    return s;
  }
  const cleanCode = (c) => (c || '').toUpperCase().replace(/[^A-Z0-9]/g, '');

  function openPeer(id) {
    return new Promise((res, rej) => {
      const p = id ? new Peer(id, { debug: 0, config: RTC_CONFIG }) : new Peer({ debug: 0, config: RTC_CONFIG });
      let opened = false;
      p.on('open', () => { opened = true; res(p); });
      p.on('error', (e) => { if (!opened) { try { p.destroy(); } catch (x) { /* ignore */ } rej(e); } });
    });
  }

  function niceError(e) {
    const t = e && e.type;
    if (t === 'peer-unavailable') return 'Room not found. Check the code — the host must keep their page open.';
    if (t === 'network' || t === 'server-error' || t === 'socket-error') return 'Could not reach the pairing server. Try “Offline pairing”.';
    if (t === 'browser-incompatible') return 'This browser does not support WebRTC.';
    return (e && e.message) || 'Connection failed.';
  }

  const wait = (ms) => new Promise((res) => setTimeout(res, ms));

  /** Host a room, reachable both directly (WebRTC) and through the internet relay.
      onLink(link, hello) fires once a guest has picked a route and sent its first message,
      so a guest that tries both routes still only counts as one player.
      Pass `fixedCode` to reopen a room after a refresh or crash. */
  async function host(onLink, onError, fixedCode) {
    const admit = (link) => { link.onmessage = (first) => { link.onmessage = null; onLink(link, first); }; };
    let lastErr;
    for (let i = 0; i < 4; i++) {
      const code = fixedCode || makeCode();
      let peer = null, dead = false;
      const relay = Relay.host(code, admit);
      // when reopening, the pairing server may hold on to our old session for a moment: keep asking
      const claim = () => openPeer(PREFIX + code).catch((e) => {
        if (!fixedCode || dead || e.type !== 'unavailable-id') throw e;
        return wait(4000).then(claim);
      });
      const direct = loadPeer().then(claim).then((p) => {
        if (dead) { p.destroy(); return; }
        peer = p;
        p.on('connection', (conn) => conn.on('open', () => admit(wrapPeerConn(conn))));
        p.on('disconnected', () => { if (!p.destroyed) setTimeout(() => { try { p.reconnect(); } catch (e) { /* ignore */ } }, 1500); });
        p.on('error', (e) => { if (onError && e.type !== 'peer-unavailable' && !relay.isUp()) onError(niceError(e)); });
      });
      const destroy = () => { dead = true; relay.destroy(); if (peer) { try { peer.destroy(); } catch (e) { /* ignore */ } } };
      const directOk = direct.then(() => true, (e) => { lastErr = e; return false; });
      const relayOk = relay.ready.then(() => true, () => false);
      // Normally both routes come up. If one is blocked, the other is enough.
      const ok = await Promise.race([
        fixedCode ? Promise.race([directOk, relayOk]).then((x) => x || Promise.all([directOk, relayOk]).then(([d, r]) => d || r)) : new Promise(() => {}),
        Promise.all([directOk, relayOk]).then(([d, r]) => (lastErr && lastErr.type === 'unavailable-id' ? false : d || r)),
        wait(7000).then(() => Promise.race([
          directOk.then((d) => d || relayOk), relayOk.then((r) => r || directOk), wait(13000).then(() => false)])),
      ]);
      if (ok) return { code, destroy };
      destroy();
      if (fixedCode || !lastErr || lastErr.type !== 'unavailable-id') break;
      lastErr = null;
    }
    throw new Error(lastErr ? niceError(lastErr) : 'Could not reach the pairing servers. Check your internet connection.');
  }

  /** Direct WebRTC attempt. */
  function joinDirect(code) {
    let peer = null, dead = false;
    const kill = () => { dead = true; if (peer) { try { peer.destroy(); } catch (e) { /* ignore */ } } };
    const linked = loadPeer().then(() => openPeer()).then((p) => new Promise((res, rej) => {
      peer = p;
      if (dead) { kill(); return; }
      const conn = p.connect(PREFIX + code, { reliable: true, serialization: 'json' });
      conn.on('open', () => {
        const l = wrapPeerConn(conn), baseClose = l.close;
        l.close = () => { baseClose(); kill(); };
        res(l);
      });
      conn.on('error', rej);
      p.on('error', rej);
    }));
    return { linked, cancel: kill };
  }

  /** Join a room by code. Tries a direct connection first and falls back to the relay. */
  function join(code) {
    code = cleanCode(code);
    return new Promise((res, rej) => {
      const t0 = Date.now();
      let done = false, relay = null, directErr = null, relayLink = null;
      const direct = joinDirect(code);
      const timers = [];
      const finish = (link, err) => {
        if (done) return;
        done = true;
        timers.forEach(clearTimeout);
        if (!link || link !== relayLink) { if (relay) relay.cancel(); }
        if (!link || link === relayLink) direct.cancel();
        if (link) res(link); else rej(new Error(err));
      };
      const startRelay = () => {
        if (relay || done) return;
        relay = Relay.join(code, clientId);
        // both routes work but nobody answers on either: the code is wrong
        relay.ready.then(() => timers.push(setTimeout(() => {
          if (directErr && directErr.type === 'peer-unavailable') finish(null, niceError(directErr));
        }, 6000))).catch(() => {});
        relay.linked.then((l) => {
          relayLink = l;
          // a direct link is faster, so give it until 5 s before settling for the relay
          if (directErr) finish(l); else timers.push(setTimeout(() => finish(l), Math.max(0, 5000 - (Date.now() - t0))));
        });
      };
      direct.linked.then((l) => finish(l), (e) => {
        directErr = e;
        if (relayLink) finish(relayLink); else startRelay();
      });
      timers.push(setTimeout(startRelay, 1200));
      timers.push(setTimeout(() => finish(null, directErr && directErr.type === 'peer-unavailable'
        ? niceError(directErr) : 'Could not connect. Check the code, and make sure the host still has the page open.'), 25000));
    });
  }
  /* ---------- manual (serverless) pairing ---------- */
  function waitIce(pc) {
    return new Promise((res) => {
      if (pc.iceGatheringState === 'complete') return res();
      const t = setTimeout(res, 2500);
      pc.addEventListener('icegatheringstatechange', () => { if (pc.iceGatheringState === 'complete') { clearTimeout(t); res(); } });
    });
  }
  const b64u = (bytes) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  const unb64u = (s) => Uint8Array.from(atob(s.replace(/-/g, '+').replace(/_/g, '/')), (c) => c.charCodeAt(0));

  async function encode(desc) {
    const json = JSON.stringify({ t: desc.type, s: desc.sdp });
    const bytes = new TextEncoder().encode(json);
    if (window.CompressionStream) {
      const cs = new Blob([bytes]).stream().pipeThrough(new CompressionStream('deflate-raw'));
      return 'C1' + b64u(new Uint8Array(await new Response(cs).arrayBuffer()));
    }
    return 'P1' + b64u(bytes);
  }
  async function decode(code) {
    code = (code || '').trim().replace(/\s+/g, '');
    let bytes = unb64u(code.slice(2));
    if (code.startsWith('C1')) {
      const ds = new Blob([bytes]).stream().pipeThrough(new DecompressionStream('deflate-raw'));
      bytes = new Uint8Array(await new Response(ds).arrayBuffer());
    } else if (!code.startsWith('P1')) throw new Error('That does not look like a pairing code.');
    const o = JSON.parse(new TextDecoder().decode(bytes));
    return { type: o.t, sdp: o.s };
  }

  async function manualHost() {
    const pc = new RTCPeerConnection(RTC_CONFIG);
    const dc = pc.createDataChannel('chess', { ordered: true });
    const linkReady = new Promise((res) => { dc.onopen = () => res(wrapChannel(dc, pc)); });
    await pc.setLocalDescription(await pc.createOffer());
    await waitIce(pc);
    return {
      code: await encode(pc.localDescription),
      linkReady,
      async accept(answer) { await pc.setRemoteDescription(await decode(answer)); },
      cancel() { try { pc.close(); } catch (e) { /* ignore */ } },
    };
  }

  async function manualJoin(offer) {
    const pc = new RTCPeerConnection(RTC_CONFIG);
    const linkReady = new Promise((res) => {
      pc.ondatachannel = (e) => { const dc = e.channel; dc.onopen = () => res(wrapChannel(dc, pc)); };
    });
    await pc.setRemoteDescription(await decode(offer));
    await pc.setLocalDescription(await pc.createAnswer());
    await waitIce(pc);
    return { code: await encode(pc.localDescription), linkReady, cancel() { try { pc.close(); } catch (e) { /* ignore */ } } };
  }

  window.Net = { clientId, host, join, manualHost, manualJoin, cleanCode, loadPeer };
})();
