/* Networking: peer-to-peer WebRTC data channels.
   1) Room codes  — PeerJS's free public broker only introduces the two browsers; after that,
                    moves go directly device-to-device (over your LAN when you share one).
   2) Manual pair — no server at all: swap two codes (copy/paste) between the devices.
   Both produce a Link: { send(obj), onmessage(obj), onclose(), close() }. */
(function () {
  'use strict';
  const PEERJS_URL = 'https://unpkg.com/peerjs@1.5.4/dist/peerjs.min.js';
  const PREFIX = 'chess-arena-lan-v1-';
  const ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const RTC_CONFIG = { iceServers: [{ urls: 'stun:stun.l.google.com:19302' }] };

  class Link {
    constructor(kind) { this.kind = kind; this.onmessage = null; this.onclose = null; this._closed = false; }
    _msg(d) { if (this.onmessage) this.onmessage(d); }
    _close() { if (this._closed) return; this._closed = true; if (this.onclose) this.onclose(); }
  }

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

  /** Host a room. onLink(link) fires for every guest that connects (also reconnects). */
  async function host(onLink, onError) {
    await loadPeer();
    let lastErr;
    for (let i = 0; i < 4; i++) {
      const code = makeCode();
      try {
        const peer = await openPeer(PREFIX + code);
        peer.on('connection', (conn) => conn.on('open', () => onLink(wrapPeerConn(conn))));
        peer.on('disconnected', () => { if (!peer.destroyed) setTimeout(() => { try { peer.reconnect(); } catch (e) { /* ignore */ } }, 1500); });
        peer.on('error', (e) => { if (onError && e.type !== 'peer-unavailable') onError(niceError(e)); });
        return { code, destroy: () => { try { peer.destroy(); } catch (e) { /* ignore */ } } };
      } catch (e) {
        lastErr = e;
        if (e.type !== 'unavailable-id') break;
      }
    }
    throw new Error(niceError(lastErr));
  }

  /** Join a room by code. Resolves with a Link. */
  async function join(code) {
    await loadPeer();
    code = cleanCode(code);
    let peer;
    try { peer = await openPeer(); } catch (e) { throw new Error(niceError(e)); }
    return new Promise((res, rej) => {
      const fail = (msg) => { clearTimeout(timer); try { peer.destroy(); } catch (e) { /* ignore */ } rej(new Error(msg)); };
      const timer = setTimeout(() => fail('Timed out. Are both devices online, and is the code right?'), 20000);
      const conn = peer.connect(PREFIX + code, { reliable: true, serialization: 'json' });
      conn.on('open', () => {
        clearTimeout(timer);
        const l = wrapPeerConn(conn);
        const baseClose = l.close;
        l.close = () => { baseClose(); try { peer.destroy(); } catch (e) { /* ignore */ } };
        res(l);
      });
      peer.on('error', (e) => fail(niceError(e)));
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

  window.Net = { host, join, manualHost, manualJoin, cleanCode, loadPeer };
})();
