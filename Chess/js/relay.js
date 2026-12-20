/* Internet relay — used when two networks will not allow a direct WebRTC connection
   (mobile data, strict routers, carrier-grade NAT).

   Messages travel over secure WebSockets through free public MQTT brokers (no account).
   - Every frame is AES-GCM encrypted with a key derived from the room code, and the topic
     name is derived from the code too, so the brokers never see the code or the moves.
   - Both brokers are used at once; either one is enough.
   - Frames are numbered, acknowledged and re-sent, so a network hiccup loses nothing. */
(function () {
  'use strict';
  const BROKERS = ['wss://broker.emqx.io:8084/mqtt', 'wss://broker.hivemq.com:8884/mqtt'];
  const RESEND_MS = 2500, PING_MS = 10000, DEAD_MS = 75000;
  const enc = new TextEncoder(), dec = new TextDecoder();

  class Link {
    constructor(kind) { this.kind = kind; this.onmessage = null; this.onclose = null; this._closed = false; }
    _msg(d) { if (this.onmessage) this.onmessage(d); }
    _close() { if (this._closed) return; this._closed = true; if (this.onclose) this.onclose(); }
  }

  const hex = (bytes) => Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
  const randomId = (n = 8) => hex(crypto.getRandomValues(new Uint8Array(n)));

  async function deriveKeys(code) {
    if (!window.crypto || !crypto.subtle) throw new Error('This page must be opened over https.');
    const base = await crypto.subtle.importKey('raw', enc.encode(code), 'PBKDF2', false, ['deriveBits']);
    const bits = new Uint8Array(await crypto.subtle.deriveBits(
      { name: 'PBKDF2', hash: 'SHA-256', salt: enc.encode('chess-arena-relay-v1'), iterations: 100000 }, base, 384));
    const key = await crypto.subtle.importKey('raw', bits.slice(0, 32), 'AES-GCM', false, ['encrypt', 'decrypt']);
    return { key, topic: 'chess-arena/v1/' + hex(bits.slice(32)) };
  }

  /* ---------------- minimal MQTT 3.1.1 client: one subscription, QoS 0 ---------------- */
  const str = (s) => { const b = enc.encode(s); return [b.length >> 8, b.length & 255, ...b]; };
  function packet(type, body) {
    const len = [];
    let n = body.length;
    do { let d = n % 128; n = Math.floor(n / 128); if (n) d |= 128; len.push(d); } while (n);
    const out = new Uint8Array(1 + len.length + body.length);
    out[0] = type; out.set(len, 1); out.set(body, 1 + len.length);
    return out;
  }

  class Pipe {
    constructor(url, topic, onPayload, onUp) {
      Object.assign(this, { url, topic, onPayload, onUp, up: false, stopped: false, retry: 1000 });
      this.open();
    }
    open() {
      if (this.stopped) return;
      let ws;
      try { ws = new WebSocket(this.url, 'mqtt'); } catch (e) { this.again(); return; }
      this.ws = ws;
      ws.binaryType = 'arraybuffer';
      let buf = new Uint8Array(0), lastRx = Date.now();
      // Do not wait for the browser's own close event: on a dead network it can take minutes.
      const drop = (now) => {
        if (this.ws !== ws) return;
        this.ws = null; this.up = false;
        clearInterval(beat); clearTimeout(giveUp);
        ws.onopen = ws.onmessage = ws.onclose = null;
        try { ws.close(); } catch (e) { /* ignore */ }
        if (now) this.retry = 0;
        this.again();
      };
      const beat = setInterval(() => {
        if (Date.now() - lastRx > 50000) drop();               // silent for too long: reconnect
        else if (ws.readyState === 1) ws.send(packet(0xC0, []));
      }, 20000);
      const giveUp = setTimeout(() => { if (!this.up) drop(); }, 12000);
      this.checkStale = () => { if (Date.now() - lastRx > 25000) drop(true); };
      ws.onopen = () => ws.send(packet(0x10, [...str('MQTT'), 4, 2, 0, 60, ...str('ca' + randomId(8))]));
      ws.onmessage = (e) => {
        lastRx = Date.now();
        const add = new Uint8Array(e.data), all = new Uint8Array(buf.length + add.length);
        all.set(buf); all.set(add, buf.length); buf = all;
        for (;;) { // a WebSocket message may hold several packets, or part of one
          let len = 0, mul = 1, i = 1, more = true;
          while (more && i < buf.length && i < 5) { len += (buf[i] & 127) * mul; mul *= 128; more = !!(buf[i++] & 128); }
          if (more || buf.length < i + len) break;
          const type = buf[0] >> 4, body = buf.slice(i, i + len);
          buf = buf.slice(i + len);
          if (type === 2) {
            if (body[1] !== 0) { drop(); return; }
            ws.send(packet(0x82, [0, 1, ...str(this.topic), 0]));
          } else if (type === 9) {
            if (body[2] === 0x80) { drop(); return; }
            this.up = true; this.retry = 1000; clearTimeout(giveUp); this.onUp();
          } else if (type === 3) this.onPayload(body.slice(2 + (body[0] << 8) + body[1]));
        }
      };
      ws.onclose = () => drop();
    }
    again() {
      if (this.stopped) return;
      clearTimeout(this.timer);
      this.timer = setTimeout(() => this.open(), this.retry);
      this.retry = Math.min(15000, Math.max(1000, this.retry * 2));
    }
    /** the page is visible / online again: reconnect right away instead of waiting */
    wake() {
      if (this.stopped) return;
      if (this.ws) this.checkStale(); else { this.retry = 0; this.again(); }
    }
    publish(topic, bytes) { if (this.up && this.ws.readyState === 1) this.ws.send(packet(0x30, [...str(topic), ...bytes])); }
    close() { this.stopped = true; clearTimeout(this.timer); if (this.ws) this.ws.close(); }
  }

  /** Encrypted bus over all brokers. Frames are small JSON objects. */
  function openBus(code, inbox, onFrame) {
    let pipes = [], keys = null, closed = false, markUp;
    const up = new Promise((res) => { markUp = res; });
    const ready = deriveKeys(code).then((k) => {
      keys = k;
      if (closed) return up;
      const onPayload = async (bytes) => {
        let f;
        try {
          const plain = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: bytes.slice(0, 12) }, keys.key, bytes.slice(12));
          f = JSON.parse(dec.decode(plain));
        } catch (e) { return; } // not ours
        if (!closed && f && typeof f.s === 'string') onFrame(f);
      };
      pipes = BROKERS.map((u) => new Pipe(u, `${k.topic}/${inbox}`, onPayload, markUp));
      return up;
    });
    const wake = () => { if (!document.hidden) pipes.forEach((p) => p.wake()); };
    document.addEventListener('visibilitychange', wake);
    window.addEventListener('online', wake);
    const bus = {
      ready,
      isUp: () => pipes.some((p) => p.up),
      async seal(frame) {
        const iv = crypto.getRandomValues(new Uint8Array(12));
        const data = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, keys.key, enc.encode(JSON.stringify(frame))));
        const out = new Uint8Array(12 + data.length);
        out.set(iv); out.set(data, 12);
        return out;
      },
      sendRaw(to, bytes) { pipes.forEach((p) => p.publish(`${keys.topic}/${to}`, bytes)); },
      send(to, frame) { if (keys) bus.seal(frame).then((b) => bus.sendRaw(to, b)); },
      close() {
        closed = true;
        document.removeEventListener('visibilitychange', wake);
        window.removeEventListener('online', wake);
        setTimeout(() => pipes.forEach((p) => p.close()), 400); // let the goodbye out first
      },
    };
    return bus;
  }

  /** Ordered, loss-proof link on top of the bus. */
  function makeLink(bus, to, sid, onEnd) {
    const l = new Link('relay');
    let out = 0, got = 0, queue = [], lastRx = Date.now(), lastTick = Date.now(), lastPing = 0, bye = null;
    const early = new Map();
    const frame = (o) => bus.send(to, Object.assign({ s: sid }, o));
    bus.seal({ s: sid, k: 'bye' }).then((b) => { bye = b; }); // prepared now: there is no time to encrypt while a page unloads
    const end = () => { clearInterval(timer); onEnd(); };
    const timer = setInterval(() => {
      const now = Date.now();
      if (now - lastTick > 10000) lastRx = now; // we were asleep (phone locked, tab frozen): give the other side a chance
      lastTick = now;
      if (now - lastRx > DEAD_MS) { end(); l._close(); return; }
      if (queue.length) queue.slice(0, 20).forEach(frame);
      else if (now - lastPing > PING_MS) { lastPing = now; frame({ k: 'p' }); }
    }, RESEND_MS);
    l.send = (o) => {
      if (l._closed) return;
      const m = { k: 'd', n: ++out, b: o };
      queue.push(m); frame(m);
    };
    l.close = () => { if (l._closed) return; l._closed = true; end(); if (bye) bus.sendRaw(to, bye); };
    l._frame = (f) => {
      if (l._closed) return;
      lastRx = Date.now();
      if (f.k === 'a') queue = queue.filter((m) => m.n > f.n);
      else if (f.k === 'bye') { end(); l._close(); }
      else if (f.k === 'd') {
        if (f.n > got && f.n < got + 200) early.set(f.n, f.b);
        while (early.has(got + 1)) { const b = early.get(++got); early.delete(got); l._msg(b); }
        frame({ k: 'a', n: got });
      }
    };
    return l;
  }

  function host(code, onLink) {
    const links = new Map(), gone = new Set();
    const bus = openBus(code, 'h', (f) => {
      const sid = f.s, to = 'g/' + sid;
      let l = links.get(sid);
      if (f.k === 'syn' && !gone.has(sid)) {
        if (!l) {
          if (links.size >= 20) return;
          l = makeLink(bus, to, sid, () => { links.delete(sid); gone.add(sid); });
          l.clientId = f.c;
          links.set(sid, l);
          onLink(l);
        }
        bus.send(to, { s: sid, k: 'ok' });
      } else if (l) l._frame(f);
      else if (f.k !== 'bye') bus.send(to, { s: sid, k: 'bye' }); // a session we already dropped: tell it to rejoin
    });
    bus.ready.catch(() => {});
    return { ready: bus.ready, isUp: bus.isUp, destroy() { [...links.values()].forEach((l) => l.close()); bus.close(); } };
  }

  function join(code, clientId) {
    const sid = randomId(8);
    let link = null, done = false, timer = 0, resolve;
    const linked = new Promise((res) => { resolve = res; });
    const bus = openBus(code, 'g/' + sid, (f) => {
      if (f.s !== sid) return;
      if (f.k === 'ok') {
        if (link || done) return;
        clearInterval(timer);
        link = makeLink(bus, 'h', sid, () => bus.close());
        resolve(link);
      } else if (link) link._frame(f);
    });
    const knock = () => bus.send('h', { s: sid, k: 'syn', c: clientId });
    bus.ready.then(() => { if (!done) { knock(); timer = setInterval(knock, 1200); } }).catch(() => {});
    return { ready: bus.ready, linked, cancel() { done = true; clearInterval(timer); if (link) link.close(); else bus.close(); } };
  }

  window.Relay = { Link, host, join, randomId };
})();
