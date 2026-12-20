/* Flat motion-graphics effects (canvas) + synthesized sound effects (WebAudio, no files). */
(function () {
  'use strict';

  /* ======================= PARTICLES ======================= */
  const canvas = document.getElementById('fx');
  const ctx = canvas.getContext('2d');
  let W = 0, H = 0, DPR = 1;
  const parts = [];
  let running = false;

  function resize() {
    DPR = Math.min(window.devicePixelRatio || 1, 2);
    W = window.innerWidth; H = window.innerHeight;
    canvas.width = W * DPR; canvas.height = H * DPR;
    ctx.setTransform(DPR, 0, 0, DPR, 0, 0);
  }
  window.addEventListener('resize', resize);
  resize();

  const rand = (a, b) => a + Math.random() * (b - a);
  const pick = (arr) => arr[(Math.random() * arr.length) | 0];
  const easeOut = (t) => 1 - Math.pow(1 - t, 3);

  const PAL = {
    accent: '#FF5A1F', butter: '#F5CF3D', mint: '#3FAE7C', lilac: '#8B78E6', sky: '#4A98E8', ink: '#1C1A17', cream: '#FBF8F1', red: '#E5383B',
  };

  function add(p) {
    parts.push(Object.assign({ vx: 0, vy: 0, g: 0, drag: 0.97, life: 60, age: 0, delay: 0, size: 4, rot: 0, vr: 0, color: PAL.ink, type: 'dot', shrink: true }, p));
    if (!running) { running = true; last = performance.now(); spare = 17; requestAnimationFrame(loop); }
  }

  // Lives and speeds below are counted in 1/60 s. Screens run at anything from 30 to 144 Hz, so go by the clock, not by frames.
  let last = 0, spare = 0;
  function loop(now) {
    spare = Math.min(120, spare + Math.max(0, now - last)); last = now;
    const steps = Math.floor(spare / 16.67); spare -= steps * 16.67;
    ctx.clearRect(0, 0, W, H);
    for (let i = parts.length - 1; i >= 0; i--) {
      const p = parts[i];
      for (let k = 0; k < steps; k++) {
        if (p.delay > 0) { p.delay--; continue; }
        p.age++;
        p.vx *= p.drag; p.vy *= p.drag; p.vy += p.g;
        p.x += p.vx; p.y += p.vy; p.rot += p.vr;
      }
      if (p.age > p.life) { parts.splice(i, 1); continue; }
      if (!p.age) continue; // still waiting for its delay
      const t = p.age / p.life;
      const s = p.shrink ? p.size * (1 - easeOut(t) * 0.85) : p.size;
      ctx.globalAlpha = 1;
      ctx.fillStyle = p.color; ctx.strokeStyle = p.color;
      switch (p.type) {
        case 'ring': {
          const r = p.r0 + (p.r1 - p.r0) * easeOut(t);
          ctx.lineWidth = Math.max(0.5, p.width * (1 - t));
          ctx.beginPath(); ctx.arc(p.x, p.y, r, 0, Math.PI * 2); ctx.stroke();
          break;
        }
        case 'disc': { // solid circle that pops out then shrinks to nothing
          const r = p.size * (t < 0.35 ? easeOut(t / 0.35) : 1 - easeOut((t - 0.35) / 0.65));
          ctx.beginPath(); ctx.arc(p.x, p.y, Math.max(0, r), 0, Math.PI * 2); ctx.fill();
          break;
        }
        case 'ray': { // starburst line moving outward
          const a = p.angle, d0 = p.r0 + (p.r1 - p.r0) * easeOut(t), len = p.len * (1 - t);
          ctx.lineWidth = p.width; ctx.lineCap = 'round';
          ctx.beginPath();
          ctx.moveTo(p.x + Math.cos(a) * d0, p.y + Math.sin(a) * d0);
          ctx.lineTo(p.x + Math.cos(a) * (d0 + len), p.y + Math.sin(a) * (d0 + len));
          ctx.stroke();
          break;
        }
        case 'streak': { // speed line, shrinks toward its head
          const len = p.len * (1 - easeOut(t));
          ctx.globalAlpha = 1 - t;
          ctx.lineWidth = p.width; ctx.lineCap = 'round';
          ctx.beginPath(); ctx.moveTo(p.x, p.y); ctx.lineTo(p.x - p.ux * len, p.y - p.uy * len); ctx.stroke();
          break;
        }
        case 'square': {
          ctx.save(); ctx.translate(p.x, p.y); ctx.rotate(p.rot);
          ctx.fillRect(-s / 2, -s / 2, s, s); ctx.restore();
          break;
        }
        case 'tri': {
          ctx.save(); ctx.translate(p.x, p.y); ctx.rotate(p.rot);
          ctx.beginPath(); ctx.moveTo(0, -s); ctx.lineTo(s * 0.87, s * 0.5); ctx.lineTo(-s * 0.87, s * 0.5); ctx.closePath(); ctx.fill();
          ctx.restore();
          break;
        }
        case 'confetti': {
          ctx.globalAlpha = Math.min(1, (1 - t) * 4);
          ctx.save(); ctx.translate(p.x, p.y); ctx.rotate(p.rot);
          ctx.scale(1, Math.cos(p.age * 0.13 + p.phase));
          if (p.round) { ctx.beginPath(); ctx.arc(0, 0, s / 2.4, 0, Math.PI * 2); ctx.fill(); }
          else ctx.fillRect(-s / 2, -s / 4, s, s / 2);
          ctx.restore();
          p.vx += Math.sin(p.age * 0.05 + p.phase) * 0.04;
          break;
        }
        default: {
          ctx.beginPath(); ctx.arc(p.x, p.y, Math.max(0.3, s), 0, Math.PI * 2); ctx.fill();
        }
      }
    }
    ctx.globalAlpha = 1;
    if (parts.length) requestAnimationFrame(loop); else { running = false; ctx.clearRect(0, 0, W, H); }
  }

  const PIECE_COL = { w: [PAL.cream, '#E9E2D3'], b: [PAL.ink, '#4A443D'] };

  function burst(x, y, sq, n, colors, speed, types) {
    for (let i = 0; i < n; i++) {
      const a = rand(0, Math.PI * 2), sp = rand(speed * 0.35, speed) * sq / 70;
      add({ type: pick(types), x, y, vx: Math.cos(a) * sp, vy: Math.sin(a) * sp, drag: 0.9, g: 0.05, life: rand(26, 44),
        size: rand(sq * 0.045, sq * 0.09), color: pick(colors), rot: rand(0, 6), vr: rand(-0.2, 0.2) });
    }
  }

  const FX = {
    PAL,
    get reduced() { return document.body.classList.contains('reduce-fx'); },

    capture(x, y, sq, color) {
      add({ type: 'disc', x, y, size: sq * 0.42, life: 16, color: PAL.accent });
      add({ type: 'ring', x, y, r0: sq * 0.25, r1: sq * 0.95, width: sq * 0.07, life: 22, color: PAL.ink });
      if (this.reduced) return;
      for (let k = 0; k < 8; k++) {
        add({ type: 'ray', x, y, angle: (k / 8) * Math.PI * 2 + 0.2, r0: sq * 0.35, r1: sq * 0.9, len: sq * 0.28, width: sq * 0.045, life: 18, delay: 2, color: PAL.ink });
      }
      burst(x, y, sq, 14, PIECE_COL[color], 7, ['tri', 'square']);
      burst(x, y, sq, 10, [PAL.accent, PAL.butter], 6, ['dot', 'square']);
    },

    /** speed lines that chase the moving piece (durMs = move duration) */
    trail(x1, y1, x2, y2, sq, durMs) {
      if (this.reduced) return;
      const dx = x2 - x1, dy = y2 - y1, d = Math.hypot(dx, dy);
      if (d < sq * 0.9) return;
      const ux = dx / d, uy = dy / d, frames = Math.max(8, (durMs || 250) / 16.7);
      const n = Math.min(10, 3 + Math.round(d / sq) * 2);
      for (let i = 0; i < n; i++) {
        const t = 0.2 + (i / n) * 0.6, off = rand(-0.32, 0.32) * sq;
        const x = x1 + dx * t - uy * off, y = y1 + dy * t + ux * off;
        add({ type: 'streak', x, y, ux, uy, len: rand(0.5, 1.1) * sq, width: rand(1.2, 2.6) * sq / 70,
          delay: Math.round(t * frames * 0.85), life: 14, color: i % 3 ? 'rgba(255,255,255,.85)' : 'rgba(28,26,23,.35)' });
      }
    },

    land(x, y, sq) {
      add({ type: 'ring', x, y: y + sq * 0.05, r0: sq * 0.3, r1: sq * 0.62, width: sq * 0.035, life: 16, color: 'rgba(28,26,23,.45)' });
    },

    check(x, y, sq) {
      add({ type: 'ring', x, y, r0: sq * 0.4, r1: sq * 1.3, width: sq * 0.08, life: 26, color: PAL.red });
      add({ type: 'ring', x, y, r0: sq * 0.4, r1: sq * 1.0, width: sq * 0.05, life: 26, delay: 7, color: PAL.red });
    },

    castle(x, y, sq) {
      add({ type: 'ring', x, y, r0: sq * 0.3, r1: sq * 0.9, width: sq * 0.05, life: 22, color: PAL.sky });
      if (!this.reduced) burst(x, y, sq, 12, [PAL.sky, PAL.lilac], 5, ['dot', 'square']);
    },

    promote(x, y, sq) {
      add({ type: 'disc', x, y, size: sq * 0.8, life: 24, color: PAL.butter });
      add({ type: 'ring', x, y, r0: sq * 0.4, r1: sq * 1.5, width: sq * 0.08, life: 30, color: PAL.accent });
      for (let k = 0; k < 12; k++) {
        add({ type: 'ray', x, y, angle: (k / 12) * Math.PI * 2, r0: sq * 0.5, r1: sq * 1.4, len: sq * 0.4, width: sq * 0.05, life: 26, delay: 3, color: k % 2 ? PAL.accent : PAL.butter });
      }
      if (!this.reduced) burst(x, y, sq, 18, [PAL.butter, PAL.accent, PAL.mint], 8, ['square', 'tri', 'dot']);
    },

    explosion(x, y, sq, color) {
      add({ type: 'disc', x, y, size: sq * 0.7, life: 18, color: PAL.red });
      for (let k = 0; k < 3; k++) add({ type: 'ring', x, y, r0: sq * 0.4, r1: sq * (1.8 + k * 0.8), width: sq * 0.1, life: 32 + k * 6, delay: k * 5, color: [PAL.ink, PAL.accent, PAL.butter][k] });
      for (let k = 0; k < 16; k++) add({ type: 'ray', x, y, angle: (k / 16) * Math.PI * 2, r0: sq * 0.7, r1: sq * 2.2, len: sq * 0.6, width: sq * 0.06, life: 26, delay: 4, color: k % 2 ? PAL.ink : PAL.red });
      burst(x, y, sq * 1.3, 24, PIECE_COL[color].concat([PAL.red, PAL.accent]), 9, ['tri', 'square', 'dot']);
    },

    confetti(colors) {
      const n = this.reduced ? 40 : 150;
      colors = colors || [PAL.accent, PAL.butter, PAL.mint, PAL.lilac, PAL.sky, PAL.ink];
      for (let i = 0; i < n; i++) {
        add({ type: 'confetti', x: rand(0, W), y: rand(-H * 0.35, -10), vx: rand(-1.2, 1.2), vy: rand(1.5, 4), g: 0.04, drag: 0.995,
          life: rand(170, 260), size: rand(9, 15), color: pick(colors), rot: rand(0, 6), vr: rand(-0.12, 0.12), phase: rand(0, 6),
          shrink: false, round: Math.random() < 0.3, delay: (Math.random() * 45) | 0 });
      }
    },

    pops(colors) { // flat "fireworks": dot rings popping across the screen
      if (this.reduced) return;
      colors = colors || [PAL.accent, PAL.butter, PAL.mint, PAL.lilac, PAL.sky];
      for (let k = 0; k < 6; k++) {
        const x = rand(W * 0.12, W * 0.88), y = rand(H * 0.1, H * 0.5), d = k * 14 + ((Math.random() * 8) | 0), c = pick(colors);
        add({ type: 'disc', x, y, size: 26, life: 18, delay: d, color: c });
        for (let i = 0; i < 14; i++) {
          const a = (i / 14) * Math.PI * 2;
          add({ type: 'dot', x, y, vx: Math.cos(a) * 5.5, vy: Math.sin(a) * 5.5, drag: 0.9, g: 0.03, life: 36, size: 5, color: c, delay: d + 3 });
        }
      }
    },

    /* ---- for the reactions; s = size in px ---- */
    rays(x, y, s, color) { for (let k = 0; k < 9; k++) add({ type: 'ray', x, y, angle: (k / 9) * Math.PI * 2 + 0.3, r0: s * 0.5, r1: s * 1.05, len: s * 0.34, width: s * 0.06, life: 20, color }); },
    rings(x, y, s, colors) { colors.forEach((color, i) => add({ type: 'ring', x, y, r0: s * 0.3, r1: s * (1.5 + i * 0.45), width: s * 0.1, life: 34 + i * 5, delay: i * 5, color })); },
    pow(x, y, s, colors) {
      this.rings(x, y, s * 0.8, colors.slice(0, 2)); this.rays(x, y, s, colors[1] || colors[0]);
      burst(x, y, s, 16, colors, 8, ['tri', 'square', 'dot']);
    },
    /** a confetti cannon pointing along angle a */
    cannon(x, y, s, a) {
      const n = this.reduced ? 10 : 46, cols = [PAL.accent, PAL.butter, PAL.mint, PAL.lilac, PAL.sky];
      for (let i = 0; i < n; i++) { const q = a + rand(-0.36, 0.36), v = rand(0.08, 0.3) * s; add({ type: 'confetti', x, y, vx: Math.cos(q) * v, vy: Math.sin(q) * v, g: 0.14, drag: 0.965, life: rand(90, 150), size: rand(8, 13), color: pick(cols), phase: rand(0, 6), vr: rand(-0.15, 0.15), rot: rand(0, 6), shrink: false, round: Math.random() < 0.3 }); }
    },

    clear() { parts.length = 0; },
  };

  /* ======================= SOUND ======================= */
  const Sound = {
    on: true,
    ctx: null,
    master: null,
    init() {
      if (this.ctx) { if (this.ctx.state === 'suspended') this.ctx.resume(); return true; }
      const AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) return false;
      this.ctx = new AC();
      this.master = this.ctx.createGain();
      this.master.gain.value = 0.55;
      this.master.connect(this.ctx.destination);
      return true;
    },
    _ok() { return this.on && this.init() && this.ctx.state !== 'closed'; },
    tone(freq, dur, { type = 'sine', vol = 0.2, when = 0, to = null, attack = 0.005 } = {}) {
      if (!this._ok()) return;
      const t = this.ctx.currentTime + when;
      const o = this.ctx.createOscillator(), g = this.ctx.createGain();
      o.type = type; o.frequency.setValueAtTime(freq, t);
      if (to) o.frequency.exponentialRampToValueAtTime(to, t + dur);
      g.gain.setValueAtTime(0.0001, t);
      g.gain.exponentialRampToValueAtTime(vol, t + attack);
      g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
      o.connect(g); g.connect(this.master);
      o.start(t); o.stop(t + dur + 0.02);
    },
    noise(dur, { vol = 0.3, freq = 1500, q = 1, when = 0, type = 'bandpass' } = {}) {
      if (!this._ok()) return;
      const t = this.ctx.currentTime + when;
      const len = Math.max(1, Math.floor(this.ctx.sampleRate * dur));
      const buf = this.ctx.createBuffer(1, len, this.ctx.sampleRate);
      const d = buf.getChannelData(0);
      for (let i = 0; i < len; i++) d[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / len, 3);
      const src = this.ctx.createBufferSource(); src.buffer = buf;
      const f = this.ctx.createBiquadFilter(); f.type = type; f.frequency.value = freq; f.Q.value = q;
      const g = this.ctx.createGain(); g.gain.value = vol;
      src.connect(f); f.connect(g); g.connect(this.master);
      src.start(t);
    },
    move() { this.noise(0.06, { vol: 0.9, freq: 2400, q: 0.9 }); this.tone(190, 0.06, { type: 'triangle', vol: 0.22, to: 130 }); },
    capture() {
      this.noise(0.13, { vol: 1.0, freq: 1100, q: 0.7 });
      this.noise(0.06, { vol: 0.7, freq: 4200, q: 2, when: 0.01 });
      this.tone(170, 0.16, { type: 'triangle', vol: 0.2, to: 70 });
    },
    castle() { this.move(); setTimeout(() => this.move(), 110); },
    check() { this.tone(784, 0.1, { type: 'square', vol: 0.06 }); this.tone(1046, 0.16, { type: 'square', vol: 0.06, when: 0.1 }); },
    promote() { [523, 659, 784, 1047].forEach((f, i) => this.tone(f, 0.22, { type: 'triangle', vol: 0.14, when: i * 0.06 })); },
    select() { this.tone(700, 0.04, { type: 'sine', vol: 0.05 }); },
    illegal() { this.tone(200, 0.1, { type: 'square', vol: 0.05, to: 150 }); },
    start() { [392, 523, 659, 784].forEach((f, i) => this.tone(f, 0.3, { type: 'triangle', vol: 0.11, when: i * 0.08 })); },
    notify() { this.tone(880, 0.1, { vol: 0.12 }); this.tone(1175, 0.18, { vol: 0.12, when: 0.09 }); },
    pop() { this.tone(600, 0.08, { vol: 0.1, to: 1100 }); },
    win() {
      [523, 659, 784, 1047].forEach((f, i) => this.tone(f, 0.45, { type: 'triangle', vol: 0.14, when: i * 0.11 }));
      [523, 659, 784].forEach((f) => this.tone(f * 2, 1.1, { type: 'sine', vol: 0.07, when: 0.5 }));
    },
    lose() { [392, 349, 311, 262].forEach((f, i) => this.tone(f, 0.45, { type: 'triangle', vol: 0.12, when: i * 0.17 })); },
    draw() { [440, 554, 440].forEach((f, i) => this.tone(f, 0.3, { type: 'sine', vol: 0.12, when: i * 0.14 })); },

    /* ---- sound effects for the 3D gags ---- */
    /** breathy noise that swells, with a filter sweeping from one pitch to another */
    air(dur, { from = 600, to = 2000, vol = 0.4, q = 1.2, when = 0, peak = 0.4, flat = false, trem = 0 } = {}) {
      if (!this._ok()) return;
      const c = this.ctx, t = c.currentTime + when, len = Math.max(1, Math.floor(c.sampleRate * dur));
      const buf = c.createBuffer(1, len, c.sampleRate), d = buf.getChannelData(0);
      for (let i = 0; i < len; i++) d[i] = (Math.random() * 2 - 1) * (trem ? 0.5 + 0.5 * Math.sign(Math.sin((i / c.sampleRate) * trem * 6.283)) : 1);
      const s = c.createBufferSource(), f = c.createBiquadFilter(), g = c.createGain();
      s.buffer = buf; f.type = 'bandpass'; f.Q.value = q;
      f.frequency.setValueAtTime(from, t); f.frequency.exponentialRampToValueAtTime(to, t + dur);
      g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(vol, t + dur * peak);
      if (flat) g.gain.setValueAtTime(vol, t + dur * 0.85);
      g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
      s.connect(f); f.connect(g); g.connect(this.master); s.start(t);
    },
    /** a tone with vibrato */
    wob(freq, dur, { type = 'sine', vol = 0.12, to = null, rate = 8, depth = 20, rateTo = null, when = 0 } = {}) {
      if (!this._ok()) return;
      const c = this.ctx, t = c.currentTime + when, o = c.createOscillator(), l = c.createOscillator(), lg = c.createGain(), g = c.createGain();
      o.type = type; o.frequency.setValueAtTime(freq, t); if (to) o.frequency.exponentialRampToValueAtTime(to, t + dur);
      l.frequency.setValueAtTime(rate, t); if (rateTo) l.frequency.exponentialRampToValueAtTime(rateTo, t + dur);
      lg.gain.value = depth; l.connect(lg); lg.connect(o.frequency);
      g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(vol, t + Math.min(0.06, dur / 3)); g.gain.setValueAtTime(vol, t + dur * 0.75); g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
      o.connect(g); g.connect(this.master); o.start(t); l.start(t); o.stop(t + dur + 0.03); l.stop(t + dur + 0.03);
    },
    tick(v = 1) { this.noise(0.03, { vol: 0.5 * v, freq: 2800, q: 1.5 }); this.tone(330, 0.04, { type: 'triangle', vol: 0.08 * v, to: 220 }); },
    thud(v = 0.6) { this.tone(110, 0.2, { type: 'sine', vol: 0.5 * v, to: 42 }); this.noise(0.12, { vol: 0.9 * v, freq: 420, q: 0.7 }); },
    boing(p = 1) { this.wob(190 * p, 0.3, { type: 'triangle', vol: 0.13, to: 420 * p, rate: 26, depth: 36 * p }); },
    squeak() { this.tone(900, 0.1, { vol: 0.07, to: 1700 }); },
    whoosh(d = 0.3) { this.air(d, { from: 500, to: 2600, vol: 0.45 }); },
    bonk() { this.tone(520, 0.14, { type: 'triangle', vol: 0.4, to: 240 }); this.tone(1040, 0.07, { vol: 0.2, to: 500 }); this.noise(0.08, { vol: 1, freq: 900, q: 0.8 }); },
    smack() { this.noise(0.09, { vol: 1.6, freq: 1900, q: 0.6 }); this.tone(160, 0.14, { type: 'triangle', vol: 0.4, to: 60 }); },
    splat() { this.noise(0.2, { vol: 1.3, freq: 700, q: 0.6, type: 'lowpass' }); this.air(0.18, { from: 1800, to: 300, vol: 0.5, peak: 0.1 }); this.tone(240, 0.16, { vol: 0.25, to: 70 }); },
    whistleUp(d = 0.8) { this.tone(600, d, { vol: 0.07, to: 2400, attack: 0.04 }); },
    whistleDown(d = 0.8) { this.tone(2200, d, { vol: 0.07, to: 420, attack: 0.04 }); },
    ting() { [2093, 3136, 4186].forEach((f, i) => this.tone(f, 0.5, { vol: 0.05, when: i * 0.02 })); },
    neigh() { this.wob(1150, 0.36, { type: 'sawtooth', vol: 0.045, to: 520, rate: 17, depth: 130 }); },
    skate(d) { this.air(d, { from: 3200, to: 5200, vol: 0.2, q: 2.4, flat: true }); },
    scrape() { this.air(0.2, { from: 5200, to: 2200, vol: 0.45, q: 1.5, peak: 0.2 }); },
    rev(d) { this.wob(62, d + 0.2, { type: 'sawtooth', vol: 0.12, to: 190, rate: 30, depth: 12 }); },
    skid() { this.wob(980, 0.2, { type: 'sawtooth', vol: 0.05, to: 720, rate: 42, depth: 90 }); this.air(0.2, { from: 2400, to: 1500, vol: 0.4 }); },
    twirl(d) { [659, 784, 988, 1175, 1319, 1568].forEach((f, i) => this.tone(f, 0.28, { vol: 0.055, when: (i / 6) * d })); },
    flutter() { for (let i = 0; i < 6; i++) this.noise(0.05, { vol: 0.45, freq: 900 + i * 90, q: 1.4, when: i * 0.075 }); },
    shing() { this.air(0.5, { from: 4200, to: 8200, vol: 0.4, q: 5, peak: 0.12 }); this.tone(2637, 0.6, { vol: 0.05 }); this.tone(3951, 0.5, { vol: 0.035 }); },
    slide() { this.air(0.4, { from: 1400, to: 500, vol: 0.28, q: 2, peak: 0.6 }); },
    fuse() { this.air(0.32, { from: 4000, to: 6500, vol: 0.28, q: 0.8, flat: true }); },
    boom() { this.tone(130, 0.55, { vol: 0.75, to: 30 }); this.noise(0.5, { vol: 1.6, freq: 300, q: 0.5, type: 'lowpass' }); this.noise(0.14, { vol: 1.1, freq: 1400, q: 0.5 }); },
    crash() { this.noise(0.28, { vol: 1.3, freq: 2200, q: 0.5 }); [0.05, 0.11, 0.19, 0.28].forEach((w) => this.noise(0.06, { vol: 0.7, freq: 2000 + Math.random() * 3000, q: 3, when: w })); },
    charge(d) { this.wob(140, d, { type: 'sawtooth', vol: 0.05, to: 1100, rate: 20, rateTo: 60, depth: 24 }); },
    zap(d) { this.wob(760, d, { type: 'sawtooth', vol: 0.07, to: 420, rate: 70, depth: 260 }); this.air(d, { from: 2600, to: 4200, vol: 0.22, flat: true, peak: 0.1 }); },
    cough() { [0, 0.17].forEach((w) => { this.noise(0.1, { vol: 0.9, freq: 620, q: 1.3, when: w }); this.tone(210, 0.08, { type: 'sawtooth', vol: 0.05, to: 130, when: w }); }); },
    crumble() { for (let i = 0; i < 9; i++) this.noise(0.05, { vol: 0.5, freq: 600 + Math.random() * 1600, q: 1.6, when: i * 0.04 }); },
    squeakSlide() { this.wob(1500, 0.95, { vol: 0.05, to: 620, rate: 11, depth: 120 }); },
    creak() { this.wob(170, 0.28, { type: 'sawtooth', vol: 0.05, to: 330, rate: 31, depth: 40 }); },
    clunk() { this.tone(260, 0.07, { type: 'square', vol: 0.07, to: 120 }); this.noise(0.05, { vol: 0.9, freq: 1500, q: 1 }); },
    ufo(d) { this.wob(620, d, { vol: 0.075, rate: 7, depth: 170 }); this.wob(310, d, { type: 'triangle', vol: 0.05, rate: 7, depth: 80 }); },
    slurp() { this.tone(300, 0.2, { vol: 0.14, to: 1500 }); this.noise(0.05, { vol: 0.5, freq: 1600, when: 0.2 }); },
    clang() { [311, 523, 830, 1397].forEach((f, i) => this.tone(f, 0.9 - i * 0.14, { type: i ? 'sine' : 'triangle', vol: 0.2 - i * 0.035 })); this.thud(1.1); this.noise(0.08, { vol: 1.2, freq: 3200, q: 0.8 }); },
    blip(high) { this.tone(high ? 1320 : 880, 0.11, { type: 'square', vol: 0.05 }); },
    rocket(d) { this.air(d, { from: 320, to: 1500, vol: 0.85, q: 0.6, peak: 0.12, flat: true }); this.whistleUp(d); },
    inflate(g) { this.air(0.17, { from: 700, to: 1500 * g * 0.6, vol: 0.4, q: 2 }); this.tone(240 * g, 0.17, { vol: 0.1, to: 330 * g }); },
    pfft(d) { this.wob(330, d, { type: 'sawtooth', vol: 0.06, to: 760, rate: 24, rateTo: 46, depth: 130 }); this.air(d, { from: 900, to: 2600, vol: 0.42, trem: 26, flat: true, peak: 0.06 }); },
    gulp() { this.tone(260, 0.09, { vol: 0.2, to: 130 }); this.tone(170, 0.1, { vol: 0.16, to: 380, when: 0.1 }); },
    alarm() { for (let i = 0; i < 10; i++) this.tone(i % 2 ? 1760 : 1480, 0.05, { type: 'square', vol: 0.06, when: i * 0.08 }); },
    wobble(d) { let t = 0, g = 0.19; while (t < d) { this.tone(230, 0.06, { type: 'triangle', vol: 0.16, to: 170, when: t }); t += g; g = Math.max(0.04, g * 0.82); } },
    angel() { [523, 659, 784, 1047, 1319].forEach((f, i) => this.tone(f, 1.1, { vol: 0.06, when: i * 0.13, attack: 0.05 })); },
    clap() { this.noise(0.05, { vol: 1.3, freq: 1500, q: 0.9 }); this.noise(0.09, { vol: 0.7, freq: 2600, q: 0.8, when: 0.012 }); },
    laugh() { for (let i = 0; i < 7; i++) this.wob(560 - i * 34, 0.11, { type: 'triangle', vol: 0.12, to: 400 - i * 26, rate: 18, depth: 24, when: 0.16 + i * 0.16 }); },
    heart() { this.tone(82, 0.16, { vol: 0.6, to: 46 }); this.tone(70, 0.16, { vol: 0.38, to: 40, when: 0.13 }); },
    sad() { [[311, 0], [294, 0.3], [277, 0.6]].forEach(([f, w]) => this.wob(f, 0.26, { type: 'sawtooth', vol: 0.055, rate: 6, depth: 4, when: w })); this.wob(261, 1.05, { type: 'sawtooth', vol: 0.06, to: 228, rate: 6, depth: 13, when: 0.9 }); },
    hum(up) { this.wob(up ? 170 : 205, 0.42, { type: 'triangle', vol: 0.16, to: up ? 262 : 176, rate: 5, depth: 4 }); },
    scream() { this.wob(760, 1.35, { type: 'sawtooth', vol: 0.06, to: 1280, rate: 13, rateTo: 19, depth: 62 }); this.air(1.3, { from: 1500, to: 3200, vol: 0.22, flat: true, peak: 0.2 }); },
    snore() { this.air(0.75, { from: 220, to: 560, vol: 0.7, q: 2.2, trem: 22, flat: true, peak: 0.7 }); this.tone(900, 0.5, { vol: 0.035, to: 380, when: 0.82, attack: 0.08 }); },
    horn() { [[0, 'square', 392], [0, 'square', 494], [0.18, 'square', 523], [0.18, 'square', 659]].forEach(([w, type, f]) => this.wob(f, w ? 0.6 : 0.14, { type, vol: 0.045, rate: 22, depth: 9, when: w })); },
    honk() { this.wob(330, 0.12, { type: 'sawtooth', vol: 0.1, to: 300, rate: 40, depth: 22 }); this.wob(430, 0.17, { type: 'sawtooth', vol: 0.1, to: 350, rate: 40, depth: 26, when: 0.13 }); },
    cluck(big) { this.wob(big ? 640 : 480, big ? 0.34 : 0.07, { type: 'sawtooth', vol: 0.07, to: big ? 1050 : 700, rate: 28, depth: 60 }); if (!big) this.tone(760, 0.05, { type: 'square', vol: 0.03, to: 420, when: 0.07 }); },
    msg() { this.tone(660, 0.09, { vol: 0.11, to: 720 }); this.tone(990, 0.14, { vol: 0.1, when: 0.08 }); },
    sneeze() { this.air(0.12, { from: 900, to: 1500, vol: 0.18 }); this.noise(0.14, { vol: 0.9, freq: 2600, q: 0.7, when: 0.14 }); this.tone(620, 0.09, { vol: 0.08, to: 300, when: 0.14 }); },
  };

  window.FX = FX;
  window.Sound = Sound;
})();
