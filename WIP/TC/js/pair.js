/**
 * Joining with a 6-digit code instead of the whole link.
 *
 * The phone and the PC's Couch page meet on the same free public relays the link uses (signal.js).
 * The code itself is never sent. Both sides run SPAKE2 (RFC 9382), a key exchange that only works
 * when both used the same code: someone watching the relays learns nothing they could test guesses
 * against, and a stranger pretending to be a phone gets one guess per try. The PC answers with its
 * link, locked with the key only the right code gives. After 10 wrong tries the PC stops answering
 * until you make a new code there, so 6 digits are plenty.
 */

import { Channel, DEFAULT_BROKERS, randomId } from "./signal.js";

const TOPIC = "couch/v1/pair";
const ASK = `${TOPIC}/q`;
export const MAX_TRIES = 10;

const te = new TextEncoder();
const td = new TextDecoder();

// ---------------------------------------------------------------------------
// The P-256 curve, in plain BigInt (the browser's crypto can't add points)
// ---------------------------------------------------------------------------

const P = 2n ** 256n - 2n ** 224n + 2n ** 192n + 2n ** 96n - 1n;
const N = 0xffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551n;
const B = 0x5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604bn;
const G = [
  0x6b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296n,
  0x4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5n,
];

const mod = (a, m = P) => { const r = a % m; return r < 0n ? r + m : r; };

function pow(b, e, m = P) {
  let r = 1n;
  b = mod(b, m);
  while (e > 0n) {
    if (e & 1n) r = r * b % m;
    b = b * b % m;
    e >>= 1n;
  }
  return r;
}

const onCurve = (p) => !!p && p[0] >= 0n && p[0] < P && p[1] >= 0n && p[1] < P
  && mod(p[1] * p[1] - p[0] * p[0] * p[0] + 3n * p[0] - B) === 0n;

// Points as [X, Y, Z] (Jacobian) inside the sums, so there's one division per multiplication.
const INF = [1n, 1n, 0n];

function dbl([X, Y, Z]) {
  if (Z === 0n || Y === 0n) return INF;
  const d = Z * Z % P, g = Y * Y % P, b = X * g % P;
  const a = 3n * mod(X - d) * (X + d) % P;
  const X3 = mod(a * a - 8n * b);
  return [X3, mod(a * mod(4n * b - X3) - 8n * g * g), mod((Y + Z) ** 2n - g - d)];
}

function addTo(p, [x2, y2]) {
  const [X1, Y1, Z1] = p;
  if (Z1 === 0n) return [x2, y2, 1n];
  const zz = Z1 * Z1 % P, u2 = x2 * zz % P, s2 = y2 * Z1 % P * zz % P;
  const H = mod(u2 - X1), r = mod(2n * (s2 - Y1));
  if (H === 0n) return r === 0n ? dbl(p) : INF;
  const HH = H * H % P, I = 4n * HH % P, J = H * I % P, V = X1 * I % P;
  const X3 = mod(r * r - J - 2n * V);
  return [X3, mod(r * (V - X3) - 2n * Y1 * J), mod((Z1 + H) ** 2n - zz - HH)];
}

function affine([X, Y, Z]) {
  if (Z === 0n) return null;
  const zi = pow(Z, P - 2n), zi2 = zi * zi % P;
  return [X * zi2 % P, Y * zi2 % P * zi % P];
}

function mul(k, q) {
  let r = INF;
  for (let i = BigInt(k.toString(2).length) - 1n; i >= 0n; i--) {
    r = dbl(r);
    if ((k >> i) & 1n) r = addTo(r, q);
  }
  return affine(r);
}

const add = (a, b) => (!a ? b : !b ? a : affine(addTo([a[0], a[1], 1n], b)));
const neg = (a) => a && [a[0], mod(-a[1])];

const big = (bytes) => BigInt("0x" + ([...bytes].map((b) => b.toString(16).padStart(2, "0")).join("") || "0"));
const hex32 = (n) => n.toString(16).padStart(64, "0");
const sha256 = async (data) => new Uint8Array(await crypto.subtle.digest("SHA-256", typeof data === "string" ? te.encode(data) : data));

function b64(bytes) {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function unb64(text) {
  const s = atob(text.replace(/-/g, "+").replace(/_/g, "/"));
  return Uint8Array.from(s, (c) => c.charCodeAt(0));
}

/** A point as 65 bytes (04, x, y) in base64url, and back. Back refuses anything not on the curve. */
function enc(p) {
  const h = "04" + hex32(p[0]) + hex32(p[1]);
  return b64(Uint8Array.from(h.match(/../g), (x) => parseInt(x, 16)));
}

function dec(text) {
  const b = typeof text === "string" && text.length < 100 ? unb64(text) : null;
  if (!b || b.length !== 65 || b[0] !== 4) throw new Error("not a point");
  const p = [big(b.subarray(1, 33)), big(b.subarray(33))];
  if (!onCurve(p)) throw new Error("not on the curve");
  return p;
}

/** A point nobody knows the logarithm of, from a public label (try x = hash, hash+1, ...). */
async function pointFrom(label) {
  for (let i = 0; ; i++) {
    const x = mod(big(await sha256(`couch pair ${label} ${i}`)));
    const y2 = mod(x * x * x - 3n * x + B);
    const y = pow(y2, (P + 1n) / 4n);
    if (y * y % P === y2) return [x, y & 1n ? P - y : y];
  }
}

let fixed = null;
const fixedPoints = () => (fixed ||= Promise.all([pointFrom("M"), pointFrom("N")]));

function randomScalar() {
  for (;;) {
    const k = mod(big(crypto.getRandomValues(new Uint8Array(48))), N);
    if (k !== 0n) return k;
  }
}

async function scalarOf(code) {
  return mod(big(await sha256(`couch pair code v1|${code}`)), N - 1n) + 1n;
}

/** The shared secret's keys: one locks the link, the other proves the phone got it. */
async function keys(id, X, Y, K, w) {
  const h = await sha256(["couch pair v1", id, X, Y, hex32(K[0]), hex32(K[1]), hex32(w)].join("|"));
  const raw = await sha256(new Uint8Array([...te.encode("lock|"), ...h]));
  return {
    lock: await crypto.subtle.importKey("raw", raw, "AES-GCM", false, ["encrypt", "decrypt"]),
    proof: b64(await sha256(new Uint8Array([...te.encode("proof|"), ...h]))).slice(0, 22),
  };
}

async function seal(key, obj) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, te.encode(JSON.stringify(obj))));
  return b64(new Uint8Array([...iv, ...ct]));
}

async function open(key, box) {
  const b = unb64(box);
  const pt = await crypto.subtle.decrypt({ name: "AES-GCM", iv: b.subarray(0, 12) }, key, b.subarray(12));
  return JSON.parse(td.decode(pt));
}

/** Codes need the browser's crypto and BigInt; pages on plain http (same Wi-Fi) don't get the crypto. */
export const canPair = () => !!(globalThis.crypto?.subtle && globalThis.WebSocket && typeof BigInt === "function");

/** "482 913", "482-913" or "482913" -> "482913"; anything else -> null. */
export function readCode(text) {
  const d = String(text).replace(/[\s-]/g, "");
  return /^\d{6}$/.test(d) ? d : null;
}

// ---------------------------------------------------------------------------
// The phone
// ---------------------------------------------------------------------------

/**
 * Asks whichever PC has this code for its link. Resolves with the link's part after # ("r=...&n=...").
 * Rejects with Error("wrong"), ("locked"), ("no-answer") or ("offline").
 */
export async function pairWithCode(code, { brokers = DEFAULT_BROKERS, timeoutMs = 15000 } = {}) {
  const [M, Nfix] = await fixedPoints();
  const w = await scalarOf(code);
  const x = randomScalar();
  const X = enc(add(mul(x, G), mul(w, M)));
  const wN = neg(mul(w, Nfix));
  const id = randomId(9);
  return new Promise((resolve, reject) => {
    let done = false, answers = 0, locked = false, wrongTimer = null;
    const finish = (err, frag) => {
      if (done) return;
      done = true;
      clearInterval(again);
      clearTimeout(timer);
      clearTimeout(wrongTimer);
      setTimeout(() => ch.stop(), err ? 0 : 2000);    // let the proof go out first
      if (err) reject(new Error(err)); else resolve(frag);
    };
    const ch = new Channel(brokers, async (topic, m) => {
      if (done || m.id !== id) return;
      if (m.locked === true) {
        locked = true;
        wrongTimer ||= setTimeout(() => finish(answers ? "wrong" : "locked"), 2500);
        return;
      }
      if (typeof m.Y !== "string" || typeof m.box !== "string") return;
      answers++;
      try {
        const K = mul(x, add(dec(m.Y), wN));
        if (!K) throw new Error("no key");
        const k = await keys(id, X, m.Y, K, w);
        const { frag } = await open(k.lock, m.box);       // fails unless both used the same code
        if (typeof frag !== "string" || !/(^|&)r=[\w-]{12,64}(&|$)/.test(frag)) throw new Error("bad link");
        ch.publish(ASK, { id, proof: k.proof });
        finish(null, frag);
      } catch {
        // A wrong code, or another PC's answer. Give the right PC a moment to answer too.
        wrongTimer ||= setTimeout(() => finish("wrong"), 2500);
      }
    });
    ch.subscribe(`${TOPIC}/a/${id}`);
    const ask = () => ch.publish(ASK, { id, X });
    ask();
    const again = setInterval(ask, 3000);                  // a relay may still have been connecting
    const timer = setTimeout(() => finish(answers ? "wrong" : locked ? "locked" : ch.everConnected ? "no-answer" : "offline"), timeoutMs);
  });
}

// ---------------------------------------------------------------------------
// The PC (the host page)
// ---------------------------------------------------------------------------

/**
 * Answers phones that ask with this PC's code. state() gives {code, frag, locked}: frag is the link's
 * part after #. onTry(ok) reports each finished try: true when a phone proved it had the code, false
 * when a try went unproven for a minute (a wrong code). The server counts those and locks the code.
 */
export class PairHost {
  constructor({ brokers, state, onTry }) {
    this.urls = [...new Set([...DEFAULT_BROKERS, ...(brokers || [])])];
    this.state = state;
    this.onTry = onTry;
    this.answers = new Map();   // id -> {X, msg, proof, timer, proven}
    this.recent = [];
  }

  start() {
    this.ch = new Channel(this.urls, (topic, m) => this.handle(m).catch((err) => console.warn("pairing", err)));
    this.ch.subscribe(ASK);
    return this;
  }

  stop() {
    this.ch?.stop();
    for (const a of this.answers.values()) clearTimeout(a.timer);
    this.answers.clear();
  }

  async handle(m) {
    if (typeof m.id !== "string" || !/^[\w-]{8,40}$/.test(m.id)) return;
    const seen = this.answers.get(m.id);
    if (typeof m.proof === "string") {
      if (seen && !seen.proven && m.proof === seen.proof) {
        seen.proven = true;
        clearTimeout(seen.timer);
        this.onTry(true);
      }
      return;
    }
    if (typeof m.X !== "string") return;
    const reply = `${TOPIC}/a/${m.id}`;
    const s = this.state();
    if (!s?.code || !s.frag) return;
    if (s.locked) { this.ch.publish(reply, { id: m.id, locked: true }); return; }
    if (seen) {                                          // the same try, asked again
      if (seen.X === m.X) this.ch.publish(reply, seen.msg);
      return;
    }
    const now = Date.now();
    this.recent = this.recent.filter((t) => now - t < 10000);
    if (this.recent.length >= 6) return;               // a flood of tries: answer a few at a time
    this.recent.push(now);
    let X;
    try { X = dec(m.X); } catch { return; }
    const [M, Nfix] = await fixedPoints();
    const w = await scalarOf(s.code);
    const y = randomScalar();
    const Y = enc(add(mul(y, G), mul(w, Nfix)));
    const K = mul(y, add(X, neg(mul(w, M))));
    if (!K) return;
    const k = await keys(m.id, m.X, Y, K, w);
    const msg = { id: m.id, Y, box: await seal(k.lock, { frag: s.frag }) };
    const entry = { X: m.X, msg, proof: k.proof, proven: false };
    entry.timer = setTimeout(() => {
      this.answers.delete(m.id);
      if (!entry.proven) this.onTry(false);
    }, 60000);
    this.answers.set(m.id, entry);
    if (this.answers.size > 50) {
      const [oldId, old] = this.answers.entries().next().value;
      clearTimeout(old.timer);
      this.answers.delete(oldId);
    }
    this.ch.publish(reply, msg);
  }
}

/** For the tests only. */
export const curve = { P, N, G, mul, add, neg, onCurve, enc, dec, pointFrom, scalarOf };
