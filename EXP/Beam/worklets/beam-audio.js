/* Beam · audio-thread helpers
   They run off the main thread, so voice levels and ducking keep working while
   the Beam tab is in the background (where normal timers slow to a crawl). */

// A soft noise gate: learns how loud the room is, and closes gently between
// sentences instead of chopping.
class BeamGate extends AudioWorkletProcessor {
  constructor() {
    super();
    this.floor = 0.002;
    this.open = false;
    this.hold = 0;
    this.gain = 0;
    this.holdBlocks = Math.round(0.28 * sampleRate / 128);
    this.up = 1 - Math.exp(-1 / (0.004 * sampleRate));
    this.down = 1 - Math.exp(-1 / (0.09 * sampleRate));
  }
  process(inputs, outputs) {
    const x = inputs[0] && inputs[0][0], y = outputs[0][0];
    if (!x || !y) return true;
    let s = 0;
    for (let i = 0; i < x.length; i++) s += x[i] * x[i];
    const rms = Math.sqrt(s / x.length);
    // The room's level: drops quickly, rises slowly, and barely moves while someone talks
    this.floor += (rms - this.floor) * (rms < this.floor ? 0.04 : this.open ? 0.00002 : 0.0004);
    const openAt = Math.min(0.02, Math.max(0.004, this.floor * 3));
    if (rms > openAt) { this.open = true; this.hold = this.holdBlocks; }
    else if (rms < openAt * 0.6 && --this.hold <= 0) this.open = false;
    const target = this.open ? 1 : 0, k = this.open ? this.up : this.down;
    let g = this.gain;
    for (let i = 0; i < x.length; i++) { g += (target - g) * k; y[i] = x[i] * g; }
    this.gain = g;
    return true;
  }
}
registerProcessor('beam-gate', BeamGate);

// Reports loudness about 12 times a second
class BeamMeter extends AudioWorkletProcessor {
  constructor() {
    super();
    this.n = 0;
    this.sum = 0;
    this.count = 0;
    this.every = Math.round(0.08 * sampleRate / 128);
    this.alive = true;
    this.port.onmessage = () => { this.alive = false; };
  }
  process(inputs) {
    const x = inputs[0] && inputs[0][0];
    if (x) { for (let i = 0; i < x.length; i++) this.sum += x[i] * x[i]; this.count += x.length; }
    if (++this.n >= this.every) {
      this.port.postMessage(this.count ? Math.sqrt(this.sum / this.count) : 0);
      this.n = 0; this.sum = 0; this.count = 0;
    }
    return this.alive;
  }
}
registerProcessor('beam-meter', BeamMeter);
