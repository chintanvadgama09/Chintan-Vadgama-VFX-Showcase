/* ==========================================================================
   Beam · small sounds for messages, reactions and people arriving
   No sound files: every sound is worked out here from how the real thing
   rings: wooden bars, plucked strings, glass, water drops, hands.
   They share one key (D major, five notes), so many at once still sound nice.
   Only this device plays them. They never go into the stream.
   ========================================================================== */
'use strict';
window.BeamSound = (function () {
  const KEY = 'beam.sounds';

  // ------------------------------------------------------------- making a sound
  // Uses nothing from the page: a background worker runs this very function.
  function Synth() {
    const R = 44100, TAU = Math.PI * 2;
    /** Notes of the scale: 0 = D4, 5 = D5, 10 = D6 */
    const hz = n => 293.66 * Math.pow(2, Math.floor(n / 5) + [0, 2, 4, 7, 9][((n % 5) + 5) % 5] / 12);
    function dice(seed) { // the same "random" every time, so a sound never changes
      let s = seed >>> 0 || 1;
      return () => { s ^= s << 13; s >>>= 0; s ^= s >>> 17; s ^= s << 5; s >>>= 0; return s / 4294967296; };
    }
    const soft = (t, a) => (t >= a ? 1 : 0.5 - 0.5 * Math.cos(Math.PI * t / a)); // no click at the start

    /** A struck bar or glass: each overtone fades at its own speed */
    function struck(f, parts, attack, thud, seed) {
      const long = Math.max(...parts.map(p => p[2])), n = Math.ceil(R * long * 1.15), o = new Float32Array(n), r = dice(seed || 7);
      parts.forEach(([ratio, amp, t60]) => {
        if (f * ratio > 15000) return;
        const w = TAU * f * ratio / R, k = Math.exp(-6.91 / (t60 * R)), m = Math.min(n, Math.ceil(R * t60 * 1.15)), ph = r() * 0.6;
        let a = amp;
        for (let i = 0; i < m; i++) { o[i] += Math.sin(w * i + ph) * a; a *= k; }
      });
      const at = Math.ceil(R * attack);
      for (let i = 0; i < at; i++) o[i] *= soft(i, at);
      if (thud) { // the felt or finger touching it
        let lp = 0, lp2 = 0;
        for (let i = 0, m = Math.ceil(R * 0.045); i < m; i++) { lp += 0.09 * (r() * 2 - 1 - lp); lp2 += 0.2 * (lp - lp2); o[i] += lp2 * thud * 7 * Math.exp(-i / (R * 0.009)) * soft(i, R * 0.002); }
      }
      return o;
    }
    const wood = (n, len = 0.75, bright = 1) => struck(hz(n), [[1, 1, len], [1.0016, 0.35, len * 0.8], [3.98, 0.16 * bright, len * 0.22], [9.9, 0.035 * bright, len * 0.07]], 0.004, 0.5, 11 + n);
    const block = f => struck(f, [[1, 1, 0.11], [1.52, 0.4, 0.08], [2.9, 0.12, 0.04]], 0.003, 0.35, f | 0);
    const glass = (n, len = 1.5) => struck(hz(n), [[1, 1, len], [1.0013, 0.55, len * 0.9], [2.01, 0.1, len * 0.5], [2.76, 0.16, len * 0.4], [5.41, 0.045, len * 0.16]], 0.006, 0.12, 31 + n);
    const comb = (n, len = 1.1) => struck(hz(n), [[1, 1, len], [2.003, 0.22, len * 0.6], [3.01, 0.05, len * 0.35], [6.27, 0.06, len * 0.1]], 0.003, 0.3, 53 + n); // the steel comb of a music box

    /** A plucked nylon string (Karplus-Strong) */
    function harp(n, len = 1.4, warm = 0.5) {
      const f = hz(n), period = R / f - warm, size = Math.floor(period), frac = period - size, line = new Float32Array(size), r = dice(97 + n * 13);
      let lp = 0, mean = 0;
      for (let i = 0; i < size; i++) { lp += 0.32 * (r() * 2 - 1 - lp); line[i] = lp; }
      const pick = Math.max(1, Math.round(size * 0.28)), copy = line.slice(); // plucked about a third of the way along
      for (let i = 0; i < size; i++) { line[i] = copy[i] - 0.8 * copy[(i + size - pick) % size]; mean += line[i] / size; }
      for (let i = 0; i < size; i++) line[i] -= mean;
      const m = Math.ceil(R * len), o = new Float32Array(m), g = Math.pow(10, -3 / (f * len)), c = (1 - frac) / (1 + frac);
      let p = 0, x1 = 0, a1 = 0, y1 = 0, big = 1e-6;
      for (let i = 0; i < m; i++) {
        const x = line[p], y = g * ((1 - warm) * x + warm * x1); x1 = x;
        const a = c * y + a1 - c * y1; a1 = y; y1 = a; // tunes the string between two samples
        line[p] = a; p = p + 1 === size ? 0 : p + 1;
        o[i] = x * soft(i, R * 0.0035);
        if (Math.abs(x) > big) big = Math.abs(x);
      }
      for (let i = 0; i < m; i++) o[i] *= Math.min(1, (m - i) / (R * 0.08)) / big;
      return o;
    }
    /** A soft whistle that can glide. Notes: [time, scale step] */
    function hum(notes, len, breath = 0.05, wobble = 0) {
      const m = Math.ceil(R * len), o = new Float32Array(m), r = dice(notes.length * 71 + 3);
      let ph = 0, lp = 0, f = hz(notes[0][1]), k = 0;
      for (let i = 0; i < m; i++) {
        const t = i / R;
        while (k + 1 < notes.length && t >= notes[k + 1][0]) k++;
        f += (hz(notes[k][1]) - f) * 0.0011;
        ph += TAU * f * (1 + wobble * Math.sin(TAU * 5.2 * t) * Math.min(1, t * 4)) / R;
        const e = Math.sin(Math.PI * Math.min(1, Math.pow(t / len, 0.62))); // swells, then fades
        lp += 0.16 * (r() * 2 - 1 - lp);
        o[i] = e * e * (Math.sin(ph) + 0.16 * Math.sin(2 * ph) + 0.05 * Math.sin(3 * ph) + lp * breath);
      }
      return o;
    }
    /** A drop falling into water: a bubble, its note slides up as it closes */
    function drop(f, len = 0.16) {
      const m = Math.ceil(R * len), o = new Float32Array(m);
      let ph = 0;
      for (let i = 0; i < m; i++) { const t = i / R; ph += TAU * f * (1 + 0.55 * Math.min(1, t / 0.07)) / R; o[i] = Math.sin(ph) * Math.exp(-t * 34) * soft(i, R * 0.003); }
      return o;
    }
    /** Air: noise through a filter that opens and closes. shape(0…1) → [pitch in Hz, loudness] */
    function air(len, q, shape, seed, dark) {
      const m = Math.ceil(R * len), o = new Float32Array(m), r = dice(seed);
      let lo = 0, bp = 0, s1 = 0, s2 = 0;
      const d = dark ? 1 - Math.exp(-TAU * dark / R) : 1; // takes the hiss off
      for (let i = 0; i < m; i++) {
        const [f, a] = shape(i / m), g = 2 * Math.sin(Math.PI * Math.min(0.22, f / R));
        const hi = (r() * 2 - 1) - lo - bp / q;
        bp += g * hi; lo += g * bp;
        s1 += d * (bp - s1); s2 += d * (s1 - s2);
        o[i] = s2 * a / Math.sqrt(q);
      }
      return o;
    }
    function clap(seed) {
      const r = dice(seed), f = 950 + r() * 500;
      return air(0.13, 1.6, x => { const t = x * 0.13; return [f, Math.exp(-t * 62) * soft(t, 0.0015)]; }, seed + 5);
    }
    /** A soft drum. The second tone keeps it audible on a phone */
    function drum(f, len = 0.32) {
      const m = Math.ceil(R * len), o = new Float32Array(m);
      let ph = 0;
      for (let i = 0; i < m; i++) { const t = i / R; ph += TAU * f * (1 + 0.6 * Math.exp(-t * 38)) / R; o[i] = (Math.sin(ph) + 0.4 * Math.sin(2 * ph) + 0.12 * Math.sin(3 * ph)) * Math.exp(-t * 6.91 / len) * soft(i, R * 0.004); }
      return o;
    }
    function pop(f, seed) {
      const m = Math.ceil(R * 0.07), o = new Float32Array(m), r = dice(seed);
      let ph = 0, lp = 0;
      for (let i = 0; i < m; i++) { const t = i / R; ph += TAU * f * (0.75 + 0.7 * Math.exp(-t * 130)) / R; lp += 0.3 * (r() * 2 - 1 - lp); o[i] = (Math.sin(ph) * Math.exp(-t * 85) + lp * 0.55 * Math.exp(-t * 240)) * soft(i, R * 0.0012); }
      return o;
    }

    // ------------------------------------------------------------- the sounds
    // Each is a list of [what, when, how loud, left −1 … right 1]
    const seq = (make, notes, step, fall = 0.9, pan = 0) => notes.map((n, i) => [make(n), i * step, Math.pow(fall, i), pan * (i % 2 ? 1 : -1)]);
    const TONES = {
      wood: { name: 'Wood', wet: 0.2, make: () => [[wood(5, 0.85, 0.7), 0, 1, -0.1], [wood(8, 1, 0.55), 0.125, 0.78, 0.12]] },
      harp: { name: 'Harp', wet: 0.24, make: () => [[harp(5, 1.5), 0, 1, -0.15], [harp(8, 1.6), 0.11, 0.85, 0.1], [harp(10, 1.3), 0.21, 0.42, 0.2]] },
      glass: { name: 'Glass', wet: 0.28, make: () => [[glass(8, 1.3), 0, 0.8, -0.12], [glass(6, 1.7), 0.15, 0.85, 0.12]] },
      drop: { name: 'Drop', wet: 0.24, make: () => [[drop(560), 0, 1, -0.1], [drop(840, 0.18), 0.1, 0.8, 0.12]] }
    };
    const RX = {
      // two heartbeats under a warm chord
      '❤️': { wet: 0.2, make: () => [[drum(147, 0.2), 0, 0.62, 0], [drum(131, 0.24), 0.15, 0.5, 0], [harp(4, 1.3), 0.15, 0.5, -0.2], [harp(7, 1.3), 0.19, 0.44, 0.2]] },
      // a giggle on wooden bars
      '😂': { wet: 0.14, make: () => [[7, 0], [8, 0.085], [7, 0.17], [9, 0.29], [8, 0.375], [6, 0.46]].map(([n, t], i) => [wood(n, 0.32, 1.1), t, 1 - i * 0.09, i % 2 ? 0.2 : -0.2]) },
      // "ooh"
      '😮': { wet: 0.22, make: () => [[hum([[0, 4], [0.09, 7]], 0.62, 0.09, 0.006), 0, 1, 0]] },
      // tears
      '😭': { wet: 0.3, make: () => [[1180, 0], [990, 0.12], [1050, 0.27], [780, 0.36], [660, 0.53]].map(([f, t], i) => [drop(f, 0.17), t, 1 - i * 0.1, [0.25, -0.3, 0.05, 0.35, -0.15][i]]) },
      // a few people clapping
      '👏': { flat: 1, wet: 0.16, make: () => { const r = dice(5), o = []; for (let k = 0; k < 4; k++) for (let p = 0; p < 3; p++) o.push([clap(k * 9 + p * 31 + 1), k * 0.135 + r() * 0.034, 0.95 - k * 0.12 - p * 0.18, (p - 1) * 0.5]); return o; } },
      // a flame catching, then crackling
      '🔥': { flat: 1, wet: 0.12, make: () => { const r = dice(77), o = [[air(0.75, 0.9, x => [200 + 620 * Math.sin(Math.PI * Math.pow(x, 0.55)), Math.pow(Math.sin(Math.PI * Math.pow(x, 0.5)), 2)], 9, 1800), 0, 1, 0]]; for (let i = 0; i < 9; i++) o.push([pop(1500 + r() * 1700, i + 3), 0.17 + r() * 0.5, 0.1 + r() * 0.16, r() * 1.4 - 0.7]); return o; } },
      // cork, then falling sparkles
      '🎉': { wet: 0.28, make: () => [[pop(420, 4), 0, 0.9, 0]].concat([12, 10, 13, 9, 11, 8].map((n, i) => [comb(n, 0.8), 0.07 + i * 0.062, 0.5 - i * 0.045, i % 2 ? 0.45 : -0.45])) },
      // a harp sweeping up
      '😍': { wet: 0.28, make: () => seq(n => harp(n, 1.2), [3, 5, 6, 8, 10], 0.062, 0.96, 0.25) },
      // a soft boom, and bits raining down
      '🤯': { flat: 1, wet: 0.24, make: () => [[drum(98, 0.5), 0, 0.9, 0], [air(0.5, 0.8, x => [900 - 640 * x, Math.pow(1 - x, 2.2) * soft(x, 0.04)], 21, 2200), 0, 0.55, 0]].concat([11, 9, 8, 6, 5].map((n, i) => [comb(n, 0.6), 0.13 + i * 0.07, 0.24, i % 2 ? 0.5 : -0.5])) },
      // blink, blink
      '👀': { wet: 0.12, make: () => [[block(784), 0, 0.95, -0.35], [block(988), 0.13, 1, 0.35]] },
      // bones: a dry little rattle down
      '💀': { wet: 0.1, make: () => [10, 9, 8, 7, 5].map((n, i) => [wood(n, 0.2, 2), i * 0.068 + (i === 4 ? 0.05 : 0), 0.95 - i * 0.05, i % 2 ? 0.3 : -0.3]) },
      // hooray: a strummed chord
      '🙌': { wet: 0.22, make: () => [0, 3, 5, 7, 8, 10].map((n, i) => [harp(n, 1.4, 0.42), i * 0.017, 0.8 - i * 0.05, (i - 2.5) * 0.12]) },
      // a small, shy music box
      '🥺': { wet: 0.32, make: () => [[comb(9, 0.9), 0, 0.8, -0.1], [comb(8, 1), 0.17, 0.75, 0.05], [comb(6, 1.4), 0.36, 0.75, 0.1]] },
      // grumble
      '😡': { wet: 0.12, make: () => [[drum(123, 0.24), 0, 1, -0.15], [drum(110, 0.22), 0.11, 0.9, 0.15], [drum(98, 0.42), 0.22, 1, 0]] },
      // ding ding!
      '💯': { wet: 0.24, make: () => [[glass(8, 0.8), 0, 0.75, -0.15], [glass(10, 1.3), 0.1, 0.9, 0.15]] },
      // popcorn
      '🍿': { flat: 1, wet: 0.12, make: () => { const r = dice(41), at = [0, 0.09, 0.15, 0.25, 0.29, 0.38, 0.5]; return at.map((t, i) => [pop(430 + r() * 520, i + 60), t, 0.7 + r() * 0.3, r() * 1.2 - 0.6]); } },
      // a friendly "tok-ting"
      '👍': { wet: 0.16, make: () => [[wood(3, 0.4), 0, 0.85, -0.08], [wood(7, 0.7), 0.09, 1, 0.08]] },
      // drifting off
      '😴': { wet: 0.34, make: () => [[hum([[0, 7], [0.32, 5], [0.62, 3]], 1.15, 0.12, 0.004), 0, 0.9, 0], [harp(0, 1.5), 0.3, 0.28, 0]] }
    };
    /** Someone comes in: a harp opening upwards, with a little light on top */
    const JOIN = { wet: 0.3, make: () => [[wood(3, 0.5, 0.5), 0, 0.35, -0.1], [harp(3, 1.5), 0, 0.9, -0.25], [harp(5, 1.6), 0.13, 0.95, 0], [harp(7, 1.8), 0.26, 1, 0.22], [glass(10, 1.5), 0.4, 0.34, 0.1]] };
    /** Your own reactions: a pluck, each on its own note */
    const own = n => ({ wet: 0.24, make: () => [[harp(n, 1.1), 0, 1, -0.12], [harp(n + 2, 1.2), 0.075, 0.7, 0.12]] });

    /** Puts the parts together, adds a small room around them, and makes all sounds equally loud */
    function mix(def) {
      const parts = def.make(), tail = 0.65, len = Math.max(...parts.map(p => p[1] + p[0].length / R)) + tail, n = Math.ceil(R * len);
      const L = new Float32Array(n), Rt = new Float32Array(n), send = new Float32Array(n);
      parts.forEach(([a, at, g, pan]) => {
        const s = Math.round(at * R), x = (pan + 1) * Math.PI / 4, l = g * Math.cos(x) * 1.414, r = g * Math.sin(x) * 1.414;
        for (let i = 0; i < a.length; i++) { L[s + i] += a[i] * l; Rt[s + i] += a[i] * r; send[s + i] += a[i] * g; }
      });
      // Four echoes feeding each other, losing their edge as they go
      const size = [1423, 1693, 1973, 2287], lines = size.map(z => new Float32Array(z)), pos = [0, 0, 0, 0], damp = [0, 0, 0, 0], fb = size.map(z => Math.pow(10, -3 * z / (R * 0.75))), w = def.wet;
      for (let i = 0; i < n; i++) {
        const v = lines.map((q, k) => { damp[k] += 0.42 * (q[pos[k]] - damp[k]); return damp[k] * fb[k]; }), sum = (v[0] + v[1] + v[2] + v[3]) * 0.5, inn = send[i] * 0.5;
        for (let k = 0; k < 4; k++) { lines[k][pos[k]] = inn + v[k] - sum; pos[k] = pos[k] + 1 === size[k] ? 0 : pos[k] + 1; }
        L[i] += w * (v[0] - v[2]); Rt[i] += w * (v[1] - v[3]);
      }
      // As loud as the ear hears it: low notes count less
      let hl = 0, hr = 0, pl = 0, pr = 0, e = 0, most = 0, peak = 0, dl = 0, dr = 0, ql = 0, qr = 0;
      const kk = Math.exp(-1 / (R * 0.09));
      for (let i = 0; i < n; i++) {
        const a = L[i], b = Rt[i];
        dl = 0.994 * (dl + a - ql); ql = a; L[i] = dl; dr = 0.994 * (dr + b - qr); qr = b; Rt[i] = dr; // no rumble
        hl = 0.978 * (hl + L[i] - pl); pl = L[i]; hr = 0.978 * (hr + Rt[i] - pr); pr = Rt[i];
        e = e * kk + (hl * hl + hr * hr) * 0.5 * (1 - kk); if (e > most) most = e;
        peak = Math.max(peak, Math.abs(L[i]), Math.abs(Rt[i]));
      }
      const g = Math.min(0.068 / Math.sqrt(most || 1), 0.6 / (peak || 1)), out = Math.ceil(R * 0.12);
      let end = n;
      while (end > out && Math.abs(L[end - 1]) * g < 0.0006 && Math.abs(Rt[end - 1]) * g < 0.0006) end--; // too soft to hear
      for (let i = 0; i < end; i++) { const q = g * Math.min(1, (end - i) / out); L[i] *= q; Rt[i] *= q; }
      return { L: L.slice(0, end), R: Rt.slice(0, end), rate: R };
    }

    const find = id => (id === 'join' ? JOIN : id.startsWith('tone-') ? TONES[id.slice(5)] : id.startsWith('rx-') ? RX[id.slice(3)] : own(Number(id.slice(4))));
    return { TONES, RX, find, mix: id => mix(find(id)) };
  }
  const SYN = Synth(), { TONES, RX } = SYN;

  // ------------------------------------------------------------- playing them
  const S = { msg: true, rx: true, join: true, big: true, buzz: true, tone: 'wood', vol: 0.65 };
  // Only phones can vibrate. The app does it itself, so it also works with another app in front
  const canBuzz = () => !!((window.BeamNative && window.BeamNative.buzz) || (navigator.vibrate && window.matchMedia && matchMedia('(pointer: coarse)').matches));
  let buzzAt = -1e9;
  function buzz(pattern) { const n = window.BeamNative; try { if (n && n.buzz) n.buzz(pattern); else navigator.vibrate(pattern); } catch (e) { /* noop */ } }
  const load = () => { try { Object.assign(S, JSON.parse(localStorage.getItem(KEY) || '{}')); } catch (e) { /* noop */ } if (!TONES[S.tone]) S.tone = 'wood'; S.vol = Math.min(1, Math.max(0, Number(S.vol) || 0)); };
  const loud = () => S.vol * S.vol * 1.6; // halfway on the slider also sounds like half
  const subs = new Set(), ready = new Map(), voices = [];
  let ctx = null, master = null, idleT = null, sampled = '', hush = () => '', last = { id: '', at: -1e9, n: 0 }, msgAt = -1e9;
  function changed() { if (master) master.gain.value = loud(); subs.forEach(f => f()); }
  function set(k, v) {
    S[k] = v;
    try { localStorage.setItem(KEY, JSON.stringify(S)); } catch (e) { /* noop */ }
    changed();
  }

  // Works a sound out beside the page, so the picture never waits for it
  let worker = null, waiting = new Map();
  function work(id) {
    if (worker === null) {
      try {
        const u = URL.createObjectURL(new Blob([`const S=(${Synth})();onmessage=e=>{const m=S.mix(e.data);postMessage([e.data,m],[m.L.buffer,m.R.buffer])}`], { type: 'text/javascript' }));
        worker = new Worker(u);
        worker.onmessage = e => { const f = waiting.get(e.data[0]); waiting.delete(e.data[0]); if (f) f(e.data[1]); };
        worker.onerror = () => { worker = false; const l = waiting; waiting = new Map(); l.forEach((f, k) => f(SYN.mix(k))); };
      } catch (e) { worker = false; }
    }
    return worker ? new Promise(res => { waiting.set(id, res); worker.postMessage(id); }) : Promise.resolve(SYN.mix(id));
  }
  function buffer(id) {
    if (!ready.has(id)) {
      ready.set(id, work(id).then(m => {
        const b = ctx.createBuffer(2, m.L.length, m.rate);
        b.getChannelData(0).set(m.L); b.getChannelData(1).set(m.R);
        return b;
      }));
    }
    return ready.get(id);
  }

  function open() {
    if (ctx) return ctx;
    const AC = window.AudioContext || window.webkitAudioContext, SP = window.BeamVoice && window.BeamVoice.Speaker;
    if (!AC) return null;
    // Browsers stay silent until the first tap or key on the page
    if (!window.BeamNative && navigator.userActivation && !navigator.userActivation.hasBeenActive) return null;
    ctx = new AC({ latencyHint: 'interactive' });
    master = ctx.createGain();
    master.gain.value = loud();
    // Many at once: rounded off instead of crackling
    const cap = ctx.createWaveShaper(), curve = new Float32Array(2049);
    for (let i = 0; i < 2049; i++) { const x = (i / 1024 - 1) * 4, a = Math.abs(x); curve[i] = Math.sign(x) * (a < 0.6 ? a : 0.6 + 0.36 * Math.tanh((a - 0.6) / 0.36)); }
    cap.curve = curve;
    const pre = ctx.createGain(); pre.gain.value = 0.25;
    master.connect(pre).connect(cap);
    if (SP && SP.can && !ctx.setSinkId) { // Firefox: only a media element can go to the chosen speaker
      const d = ctx.createMediaStreamDestination(), a = SP.add(new Audio());
      cap.connect(d); a.srcObject = d.stream; a.play().catch(() => {});
    } else { cap.connect(ctx.destination); if (SP && SP.can) SP.add(ctx); }
    return ctx;
  }
  async function play(id, level, rate) {
    const c = open(), asked = performance.now();
    if (!c) return;
    clearTimeout(idleT);
    try {
      if (c.state !== 'running') await c.resume();
      const b = await buffer(id);
      if (c.state !== 'running' || performance.now() - asked > 700) { rest(); return; } // too late to belong to anything
      const s = c.createBufferSource(), g = c.createGain(), v = { s, g };
      s.buffer = b;
      s.playbackRate.value = (rate || 1) * (0.996 + Math.random() * 0.008); // never exactly the same twice
      g.gain.value = level * (0.92 + Math.random() * 0.1) / Math.sqrt(1 + voices.length * 0.4); // a crowd isn't ten times as loud
      s.connect(g).connect(master);
      if (voices.length >= 8) { const o = voices.shift(); o.g.gain.setTargetAtTime(0, c.currentTime, 0.02); o.s.stop(c.currentTime + 0.12); } // the oldest makes room
      voices.push(v);
      s.onended = () => { const i = voices.indexOf(v); if (i >= 0) voices.splice(i, 1); g.disconnect(); rest(); };
      s.start();
    } catch (e) { rest(); }
  }
  // Nothing to play for a while: let the sound hardware sleep
  function rest() { clearTimeout(idleT); idleT = setTimeout(() => { if (ctx && !voices.length && ctx.state === 'running') ctx.suspend().catch(() => {}); }, 12000); }

  const soundOf = def => {
    const id = def.e && !def.img ? def.e : '';
    if (RX[id]) return 'rx-' + id;
    let x = 0; for (const ch of String(def.id || def.e)) x = (x * 31 + ch.codePointAt(0)) >>> 0;
    return 'own-' + (4 + x % 6);
  };
  // The same reaction again and again walks up and down the scale
  const WALK = [1, 1.1225, 1.2599, 1.4983, 1.2599, 1.1225], SWAY = [1, 1.05, 0.96, 1.08, 0.94, 1.03];

  const api = {
    TONES, settings: S, set,
    /** A message arrived. near: the chat is right in front of you */
    message(near) {
      const now = performance.now();
      if (S.buzz && canBuzz() && now - buzzAt > 900) { buzzAt = now; buzz(near ? [28] : [45, 70, 60]); }
      if (!S.msg || hush() || now - msgAt < 260) return;
      const quick = now - msgAt < 2500;
      msgAt = now;
      play('tone-' + S.tone, (near ? 0.6 : 1) * (quick ? 0.7 : 1));
    },
    reaction(def, mine) {
      if (!def || !S.rx || hush()) return;
      const now = performance.now(), id = soundOf(def), again = id === last.id && now - last.at < 700;
      if (again && now - last.at < 85) return;
      last = { id, at: now, n: again ? last.n + 1 : 0 };
      const steps = id.startsWith('rx-') && RX[id.slice(3)].flat ? SWAY : WALK;
      play(id, (mine ? 0.62 : 0.8) * (last.n ? 0.75 : 1), steps[last.n % steps.length]);
    },
    /** Someone came in */
    join() {
      if (S.buzz && canBuzz()) { buzzAt = performance.now(); buzz([35, 80, 35, 80, 90]); }
      if (S.join && !hush()) play('join', 1.1);
    },
    /** Hear one, even with its switch off. Returns the reaction it chose */
    sample(kind) {
      if (kind === 'buzz') { buzz([45, 70, 60]); return ''; }
      if (hush()) { changed(); return ''; }
      if (kind === 'join') { play('join', 1.1); return ''; }
      if (kind !== 'rx') { play('tone-' + S.tone, 1); return ''; }
      const l = Object.keys(RX); let k;
      do k = l[Math.floor(Math.random() * l.length)]; while (k === sampled);
      sampled = k;
      play('rx-' + k, 0.8);
      return k;
    },
    /** Work out the likely ones early, so even the first is on time */
    prepare(defs) {
      if (!open()) return;
      if (ctx.state !== 'running') ctx.resume().catch(() => {});
      const l = (S.msg ? ['tone-' + S.tone] : []).concat(S.join ? ['join'] : []).concat(S.rx ? (defs || []).filter(Boolean).map(soundOf) : []);
      new Set(l).forEach(buffer);
      if (!voices.length) rest();
    },
    /** fn() → why nothing may sound right now ('' = all fine). refresh(): that may have changed */
    quietWhen(fn) { hush = fn; changed(); },
    refresh: changed,
    /** The switches, the choice of tone and the volume. showBig(): what a big notice looks like */
    panel(root, showBig) {
      const svg = p => `<svg viewBox="0 0 24 24">${p}</svg>`, PLAY = '<path d="M8 5.5v13l11-6.5z"/>';
      const EYE = '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>', PHONE = '<rect x="7.5" y="4" width="9" height="16" rx="2"/><path d="M4.5 8.5v7M19.5 8.5v7M2 10.5v3M22 10.5v3"/>';
      const row = (k, title, sub, icon = PLAY, what = 'Hear it') => `<div class="toggle-row"><div><div class="t-title">${title}</div><div class="t-sub">${sub}</div></div><div class="snd-r"><button type="button" class="icon-btn" data-hear="${k}" aria-label="${what}" title="${what}">${svg(icon)}</button><label class="switch"><input type="checkbox" data-snd="${k}" aria-label="${title}"><span></span></label></div></div>`;
      root.classList.add('snd');
      root.innerHTML = row('msg', 'Message tone', 'When someone writes in the chat')
        + `<div class="seg snd-tones" role="group" aria-label="Message tone">${Object.keys(TONES).map(k => `<button type="button" data-tone-id="${k}">${TONES[k].name}</button>`).join('')}</div>`
        + (canBuzz() ? row('buzz', 'Vibrate', 'For messages, and when someone joins', PHONE, 'Feel it') : '')
        + row('rx', 'Reaction sounds', 'Every reaction has its own')
        + row('join', 'Someone joins', 'A little welcome')
        + row('big', 'Big notice when someone joins', 'Off: a small line instead', EYE, 'See it')
        + '<div class="field snd-vol"><label><span>Volume</span><span class="val"></span></label><input type="range" min="0" max="1" step="0.01" aria-label="Volume of these sounds"></div><p class="hint snd-why" hidden></p>';
      const $ = s => root.querySelector(s), vol = $('.snd-vol input');
      const hear = k => { if (k !== 'big') return api.sample(k); if (showBig) showBig(); return ''; };
      root.querySelectorAll('[data-snd]').forEach(i => i.addEventListener('change', () => { set(i.dataset.snd, i.checked); if (i.checked) hear(i.dataset.snd); }));
      root.querySelectorAll('[data-hear]').forEach(b => b.addEventListener('click', () => { const got = hear(b.dataset.hear); if (got) { b.textContent = got; clearTimeout(b._t); b._t = setTimeout(() => { b.innerHTML = svg(PLAY); }, 1100); } }));
      root.querySelectorAll('[data-tone-id]').forEach(b => b.addEventListener('click', () => { set('tone', b.dataset.toneId); api.sample('msg'); }));
      vol.addEventListener('input', () => set('vol', Number(vol.value)));
      vol.addEventListener('change', () => api.sample('msg'));
      const sync = () => {
        root.querySelectorAll('[data-snd]').forEach(i => { i.checked = !!S[i.dataset.snd]; });
        root.querySelectorAll('[data-tone-id]').forEach(b => { b.classList.toggle('on', b.dataset.toneId === S.tone); });
        $('.snd-tones').classList.toggle('off', !S.msg);
        vol.value = S.vol; vol.style.setProperty('--p', S.vol * 100 + '%'); $('.snd-vol .val').textContent = Math.round(S.vol * 100) + '%';
        $('.snd-vol').classList.toggle('off', !S.msg && !S.rx && !S.join);
        const why = $('.snd-why'); why.textContent = hush(); why.hidden = !why.textContent;
      };
      subs.add(sync); sync();
    },
    _: { SYN, get ctx() { return ctx; }, get out() { return master; }, get voices() { return voices.length; } }
  };
  load();
  // Another Beam window on this computer changed them
  window.addEventListener('storage', e => { if (e.key === KEY) { load(); changed(); } });
  return api;
})();
