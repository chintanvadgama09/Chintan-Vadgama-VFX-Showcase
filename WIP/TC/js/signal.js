/**
 * Finding each other over the internet, without servers of our own or accounts.
 *
 * Phone and PC exchange a few small connection messages (WebRTC offer/answer/candidates)
 * through free public MQTT relays. Every message is encrypted with AES-GCM using a key
 * derived from the secret in your link, so the relays only ever see random bytes on a
 * random topic. Once connected, video and controls go directly between phone and PC.
 *
 * Several relays are used at once; whichever is up delivers. Duplicates are dropped.
 */

export const DEFAULT_BROKERS = [
  "wss://broker.emqx.io:8084/mqtt",
  "wss://broker.hivemq.com:8884/mqtt",
  "wss://test.mosquitto.org:8081/mqtt",
  // Port 443, for networks that block the unusual ports above. Public login, not a secret.
  "wss://public:public@public.cloud.shiftr.io/mqtt",
];

const KEEPALIVE_S = 150;   // long, because a host tab behind a game gets its timers slowed to 1/min
const PING_MS = 30000;

const te = new TextEncoder();
const td = new TextDecoder();

// ---------------------------------------------------------------------------
// Minimal MQTT 3.1.1 over WebSocket (CONNECT, SUBSCRIBE, PUBLISH QoS 0, PING)
// ---------------------------------------------------------------------------

function mqttString(s) {
  const b = te.encode(s);
  const out = new Uint8Array(2 + b.length);
  out[0] = b.length >> 8;
  out[1] = b.length & 255;
  out.set(b, 2);
  return out;
}

function concat(...parts) {
  const len = parts.reduce((n, p) => n + p.length, 0);
  const out = new Uint8Array(len);
  let o = 0;
  for (const p of parts) { out.set(p, o); o += p.length; }
  return out;
}

function packet(first, body) {
  const len = [];
  let x = body.length;
  do {
    let d = x % 128;
    x = Math.floor(x / 128);
    if (x > 0) d |= 128;
    len.push(d);
  } while (x > 0);
  return concat(Uint8Array.of(first, ...len), body);
}

class Broker {
  constructor(url, { onPublish, onState }) {
    const u = new URL(url);
    this.user = decodeURIComponent(u.username);
    this.pass = decodeURIComponent(u.password);
    u.username = u.password = "";
    this.url = u.href;
    this.onPublish = onPublish;
    this.onState = onState;
    this.topics = new Set();
    this.queue = [];
    this.ready = false;
    this.stopped = false;
    this.retry = 0;
    this.packetId = 1;
    this.connect();
  }

  connect() {
    if (this.stopped) return;
    let ws;
    try {
      ws = new WebSocket(this.url, ["mqtt"]);
    } catch {
      return this.scheduleReconnect();
    }
    this.ws = ws;
    this.buf = new Uint8Array(0);
    ws.binaryType = "arraybuffer";
    ws.onopen = () => {
      const id = "couch-" + Math.random().toString(36).slice(2, 12);
      const login = this.user ? [mqttString(this.user), mqttString(this.pass)] : [];
      const body = concat(mqttString("MQTT"), Uint8Array.of(4, this.user ? 0xc2 : 0x02, 0, KEEPALIVE_S), mqttString(id), ...login);
      ws.send(packet(0x10, body));
    };
    ws.onmessage = (e) => { this.unanswered = 0; this.receive(new Uint8Array(e.data)); };
    ws.onclose = ws.onerror = () => {
      if (this.ws !== ws) return;
      this.ws = null;
      this.setReady(false);
      clearInterval(this.pinger);
      this.scheduleReconnect();
    };
  }

  scheduleReconnect() {
    if (this.stopped) return;
    const delay = Math.min(15000, 1000 * 2 ** this.retry++);
    setTimeout(() => this.connect(), delay);
  }

  setReady(v) {
    if (this.ready === v) return;
    this.ready = v;
    this.onState();
  }

  receive(chunk) {
    this.buf = this.buf.length ? concat(this.buf, chunk) : chunk;
    for (;;) {
      if (this.buf.length < 2) return;
      let mult = 1, len = 0, i = 1, byte;
      do {
        if (i >= this.buf.length) return;
        byte = this.buf[i++];
        len += (byte & 127) * mult;
        mult *= 128;
      } while (byte & 128);
      if (this.buf.length < i + len) return;
      const type = this.buf[0] >> 4;
      const flags = this.buf[0] & 15;
      const body = this.buf.subarray(i, i + len);
      this.buf = this.buf.slice(i + len);
      this.handle(type, flags, body);
    }
  }

  handle(type, flags, body) {
    if (type === 2) { // CONNACK
      if (body[1] !== 0) { this.ws?.close(); return; }
      this.retry = 0;
      for (const t of this.topics) this.sendSubscribe(t);
      this.setReady(true);
      for (const [t, p] of this.queue.splice(0)) this.publish(t, p);
      clearInterval(this.pinger);
      this.unanswered = 0;
      this.pinger = setInterval(() => this.ping(), PING_MS);
    } else if (type === 3) { // PUBLISH
      const tlen = (body[0] << 8) | body[1];
      const topic = td.decode(body.subarray(2, 2 + tlen));
      let off = 2 + tlen;
      if ((flags >> 1) & 3) off += 2;
      this.onPublish(topic, body.slice(off));
    }
  }

  /** A relay that stops answering (PC slept, network changed) looks open for minutes. Drop it. */
  ping() {
    if (this.unanswered >= 2) {
      const dead = this.ws;
      dead?.onclose?.();
      try { dead?.close(); } catch {}
      return;
    }
    this.unanswered++;
    this.raw(Uint8Array.of(0xc0, 0));
  }

  raw(bytes) {
    if (this.ws?.readyState === WebSocket.OPEN) this.ws.send(bytes);
  }

  sendSubscribe(topic) {
    const id = this.packetId = (this.packetId % 65535) + 1;
    this.raw(packet(0x82, concat(Uint8Array.of(id >> 8, id & 255), mqttString(topic), Uint8Array.of(0))));
  }

  subscribe(topic) {
    this.topics.add(topic);
    if (this.ready) this.sendSubscribe(topic);
  }

  publish(topic, payload) {
    if (!this.ready) {
      this.queue.push([topic, payload]);
      if (this.queue.length > 40) this.queue.shift();
      return;
    }
    this.raw(packet(0x30, concat(mqttString(topic), payload)));
  }

  stop() {
    this.stopped = true;
    clearInterval(this.pinger);
    try { this.raw(Uint8Array.of(0xe0, 0)); this.ws?.close(); } catch {}
  }
}

/**
 * Plain JSON messages on named topics, over all relays at once. For joining with a code (pair.js),
 * whose messages are made to be public. Copies (one per relay) are dropped.
 */
export class Channel {
  constructor(urls, onMessage) {
    this.onMessage = onMessage;
    this.seen = new Set();
    this.seenOrder = [];
    this.everConnected = false;
    this.brokers = [];
    for (const url of urls) {
      try {
        this.brokers.push(new Broker(url, {
          onPublish: (topic, payload) => this.receive(topic, payload),
          onState: () => { if (this.connected) this.everConnected = true; },
        }));
      } catch (err) {
        console.warn("bad relay address", url, err);
      }
    }
  }

  get connected() {
    return this.brokers.filter((b) => b.ready).length;
  }

  subscribe(topic) {
    for (const b of this.brokers) b.subscribe(topic);
  }

  publish(topic, msg) {
    const payload = te.encode(JSON.stringify({ ...msg, mid: randomId(8) }));
    for (const b of this.brokers) b.publish(topic, payload);
  }

  receive(topic, payload) {
    if (payload.length > 4096) return;
    let msg;
    try {
      msg = JSON.parse(td.decode(payload));
    } catch {
      return;
    }
    if (!msg || typeof msg !== "object" || typeof msg.mid !== "string" || this.seen.has(msg.mid)) return;
    this.seen.add(msg.mid);
    this.seenOrder.push(msg.mid);
    if (this.seenOrder.length > 500) this.seen.delete(this.seenOrder.shift());
    this.onMessage(topic, msg);
  }

  stop() {
    this.brokers.forEach((b) => b.stop());
    this.brokers = [];
  }
}

// ---------------------------------------------------------------------------
// Encrypted rooms
// ---------------------------------------------------------------------------

async function sha256(text) {
  return new Uint8Array(await crypto.subtle.digest("SHA-256", te.encode(text)));
}
const hex = (bytes) => [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("");
export const randomId = (n = 12) => hex(crypto.getRandomValues(new Uint8Array(n))).slice(0, n * 2);

export function canUseRelay() {
  return !!(globalThis.crypto?.subtle && globalThis.WebSocket);
}

/**
 * role "host": listens for phones, can reply to one phone (pid) or all.
 * role "phone": talks to the host and hears replies addressed to its pid.
 */
export class Relay {
  constructor({ secret, role, pid, brokers, onMessage, onStatus }) {
    this.secret = secret;
    this.role = role;
    this.pid = pid;
    this.urls = brokers?.length ? brokers : DEFAULT_BROKERS;
    this.onMessage = onMessage;
    this.onStatus = onStatus;
    this.seen = new Set();
    this.seenOrder = [];
    this.brokers = [];
  }

  async start() {
    const room = hex(await sha256(`couch:room:${this.secret}`)).slice(0, 32);
    const raw = await sha256(`couch:key:${this.secret}`);
    this.key = await crypto.subtle.importKey("raw", raw, "AES-GCM", false, ["encrypt", "decrypt"]);
    this.base = `couch/v1/${room}`;
    const topics = this.role === "host" ? [`${this.base}/p`] : [`${this.base}/h/${this.pid}`, `${this.base}/h/all`];
    for (const url of this.urls) {
      let b;
      try {
        b = new Broker(url, {
          onPublish: (topic, payload) => this.receive(payload),
          onState: () => this.onStatus?.(this.connected),
        });
      } catch (err) {
        console.warn("bad relay address", url, err); // a typo in config.json; use the others
        continue;
      }
      topics.forEach((t) => b.subscribe(t));
      this.brokers.push(b);
    }
    return this;
  }

  get connected() {
    return this.brokers.filter((b) => b.ready).length;
  }

  async send(msg, toPid) {
    if (!this.key) return;
    const body = { ...msg, mid: randomId(8) };
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const ct = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv }, this.key, te.encode(JSON.stringify(body))));
    const payload = concat(iv, ct);
    const topic = this.role === "host" ? `${this.base}/h/${toPid || "all"}` : `${this.base}/p`;
    for (const b of this.brokers) b.publish(topic, payload);
  }

  async receive(payload) {
    if (payload.length < 29) return;
    let msg;
    try {
      const pt = await crypto.subtle.decrypt({ name: "AES-GCM", iv: payload.subarray(0, 12) }, this.key, payload.subarray(12));
      msg = JSON.parse(td.decode(pt));
    } catch {
      return; // not ours, or tampered with
    }
    if (!msg.mid || this.seen.has(msg.mid)) return;
    this.seen.add(msg.mid);
    this.seenOrder.push(msg.mid);
    if (this.seenOrder.length > 500) this.seen.delete(this.seenOrder.shift());
    this.onMessage(msg);
  }

  stop() {
    this.brokers.forEach((b) => b.stop());
    this.brokers = [];
  }
}
