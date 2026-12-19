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
    if (!running) { running = true; requestAnimationFrame(loop); }
  }

  function loop() {
    ctx.clearRect(0, 0, W, H);
    for (let i = parts.length - 1; i >= 0; i--) {
      const p = parts[i];
      if (p.delay > 0) { p.delay--; continue; }
      p.age++;
      if (p.age > p.life) { parts.splice(i, 1); continue; }
      p.vx *= p.drag; p.vy *= p.drag; p.vy += p.g;
      p.x += p.vx; p.y += p.vy; p.rot += p.vr;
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
  };

  window.FX = FX;
  window.Sound = Sound;
})();
