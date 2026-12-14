// Fast video: frames encoded on the PC's GPU arrive over a data channel, get decoded right
// away and are drawn the moment they're ready. The browser's normal video keeps a safety
// buffer and can't be told how old a frame is; here both are under our control.

const CONFIG = 0, KEY = 1;
const FIRST = 1, LAST = 2;        // flags on each piece of a frame
const META = 17;                  // kind u8, captured f64, encoded f64
const TOO_MANY = 10;              // frames waiting for the decoder: this phone can't keep up

const avg = (list) => (list.length ? list.reduce((a, b) => a + b, 0) / list.length : null);

/** Matches this phone's clock to the PC's, using the pings. */
export class Clock {
  constructor() { this.reset(); }
  reset() { this.samples = []; this.offset = null; }
  add(rtt, hostNow, now) {
    this.samples.push({ rtt, offset: hostNow + rtt / 2 - now });
    if (this.samples.length > 15) this.samples.shift();
    // The quickest round trip is the one least distorted by waiting.
    this.offset = this.samples.reduce((a, b) => (b.rtt < a.rtt ? b : a)).offset;
  }
  /** The PC's clock right now, or null before the first ping. */
  now() { return this.offset == null ? null : performance.now() + this.offset; }
}

export const canFastVideo = () => "VideoDecoder" in window && "EncodedVideoChunk" in window;

export class FastVideo {
  /** onLive(bool): the picture is (not) coming from here. onBroken(): this phone can't play it. */
  constructor(canvas, { clock, onLive, onBroken }) {
    this.canvas = canvas;
    this.ctx = canvas.getContext("2d", { alpha: false, desynchronized: true });
    this.clock = clock;
    this.onLive = onLive;
    this.onBroken = onBroken;
    this.live = false;
    this.clear();
    setInterval(() => {
      if (this.live && !document.hidden && performance.now() - this.lastFrame > 2500) this.setLive(false);
    }, 500);
  }

  clear() {
    this.run = (this.run || 0) + 1;
    this.parts = [];
    this.config = null;
    this.needKey = true;
    this.times = new Map();
    this.frameNo = 0;
    this.overloads = 0;
    this.totals = { pc: [], travel: [], phone: [], total: [], frames: 0, bytes: 0 };
    try { if (this.decoder?.state !== "closed") this.decoder?.close(); } catch {}
    this.decoder = null;
  }

  attach(channel) {
    this.stop();
    this.channel = channel;
    channel.binaryType = "arraybuffer";
    channel.onmessage = (e) => { if (this.channel === channel) this.piece(new Uint8Array(e.data)); };
    channel.onclose = () => { if (this.channel === channel) this.stop(); };
  }

  stop() {
    this.channel = null;
    this.clear();
    this.setLive(false);
  }

  /** The PC stopped sending for now. Listen for it to start again. */
  pause() {
    this.clear();
    this.setLive(false);
  }

  setLive(on) {
    if (this.live === on) return;
    this.live = on;
    this.onLive(on);
  }

  piece(b) {
    if (b[0] & FIRST) this.parts = [];
    this.parts.push(b.subarray(1));
    if (!(b[0] & LAST)) return;
    let data = this.parts[0];
    if (this.parts.length > 1) {
      data = new Uint8Array(this.parts.reduce((n, p) => n + p.length, 0));
      let at = 0;
      for (const p of this.parts) { data.set(p, at); at += p.length; }
    }
    this.parts = [];
    if (data.length > META) this.packet(data);
  }

  packet(data) {
    const view = new DataView(data.buffer, data.byteOffset, data.length);
    const kind = view.getUint8(0);
    const body = data.subarray(META);
    if (kind === CONFIG) return this.configure(body.slice());
    if (!this.decoder || this.decoder.state !== "configured") return;
    if (this.needKey && kind !== KEY) return;
    if (this.decoder.decodeQueueSize > TOO_MANY) {
      // Showing old frames would only add delay. Continue from the next full picture.
      this.needKey = true;
      if (++this.overloads >= 4) this.fail("too slow");
      return;
    }
    this.needKey = false;
    const id = ++this.frameNo * 1000;
    this.times.set(id, { captured: view.getFloat64(1, true), encoded: view.getFloat64(9, true), arrived: this.clock.now() });
    if (this.times.size > 60) this.times.delete(this.times.keys().next().value);
    this.totals.bytes += data.length;
    try {
      this.decoder.decode(new EncodedVideoChunk({ type: kind === KEY ? "key" : "delta", timestamp: id, data: body }));
    } catch (err) { this.fail(err); }
  }

  configure(description) {
    const hex = (n) => n.toString(16).padStart(2, "0");
    const run = this.run;
    try {
      if (!this.decoder || this.decoder.state === "closed") {
        this.decoder = new VideoDecoder({
          output: (frame) => this.show(frame),
          error: (err) => { if (run === this.run) this.fail(err); },
        });
      }
      this.decoder.configure({
        codec: `avc1.${hex(description[1])}${hex(description[2])}${hex(description[3])}`,
        description, optimizeForLatency: true,
      });
      this.needKey = true;
    } catch (err) { this.fail(err); }
  }

  show(frame) {
    const { canvas, totals } = this;
    if (canvas.width !== frame.displayWidth || canvas.height !== frame.displayHeight) {
      canvas.width = frame.displayWidth;
      canvas.height = frame.displayHeight;
    }
    this.ctx.drawImage(frame, 0, 0);
    const t = this.times.get(frame.timestamp);
    this.times.delete(frame.timestamp);
    frame.close();
    this.lastFrame = performance.now();
    totals.frames++;
    const now = this.clock.now();
    if (t && t.arrived != null) {
      totals.pc.push(t.encoded - t.captured);
      totals.travel.push(Math.max(0, t.arrived - t.encoded));
      totals.phone.push(now - t.arrived);
      totals.total.push(Math.max(0, now - t.captured));
    }
    this.setLive(true);
  }

  fail(err) {
    console.warn("fast video", err);
    this.stop();
    this.onBroken();
  }

  /** Averages since the last call. */
  take() {
    const t = this.totals;
    this.totals = { pc: [], travel: [], phone: [], total: [], frames: 0, bytes: 0 };
    return { pc: avg(t.pc), travel: avg(t.travel), phone: avg(t.phone), total: avg(t.total), frames: t.frames, bytes: t.bytes };
  }
}
