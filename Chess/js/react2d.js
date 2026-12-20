/* Reactions on the flat board: every emoji gets its own little show. The list here is also what the picker,
   the 3D board (gags3d.js) and the online protocol use. Drawn with ordinary elements and the Web Animations API,
   plus the particle canvas in fx.js. */
(function () {
  'use strict';
  const rand = (a, b) => a + Math.random() * (b - a);
  const pick = (l) => l[(Math.random() * l.length) | 0];
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const S = window.Sound, FX = window.FX, P = FX.PAL;
  const calm = () => FX.reduced || (window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches);

  /** Everything one show needs. c = { layer, home: sender's king, from: where the big emoji stands, to: the other king, up, shake, px };
      x and y are in % of the board. Shows can overlap, so each gets its own set. */
  const stage = (c) => {

  /** put a character on the board; s = size as a share of the board */
  function el(text, x, y, s, cls) {
    const e = document.createElement('div');
    e.className = 'rx' + (cls ? ' ' + cls : '');
    e.textContent = text;
    e.style.left = x + '%'; e.style.top = y + '%';
    e.style.fontSize = `calc(var(--size) * ${s})`;
    c.layer.appendChild(e);
    return e;
  }
  /** animate, then remove */
  function go(e, frames, duration, o = {}) {
    const a = e.animate(frames, Object.assign({ duration, easing: 'ease-out', fill: 'both' }, o));
    if (!o.keep) a.onfinish = () => e.remove();
    return a;
  }
  const T = (x = 0, y = 0, sx = 1, r = 0, sy = sx) => `translate(${x}em, ${y}em) rotate(${r}deg) scale(${sx}, ${sy})`;
  /** something that flies off: vx, vy in em, rises (or falls) over its life */
  function fly(text, x, y, s, vx, vy, ms, o = {}) {
    const r = o.spin === undefined ? rand(-60, 60) : o.spin, g = o.g || 0;
    const f = [];
    for (let i = 0; i <= 8; i++) { const t = i / 8; f.push({ offset: t, transform: T(vx * t + (o.sway || 0) * Math.sin(t * 7 + x), vy * t + g * t * t, t < 0.12 ? t / 0.12 : 1 - (o.shrink === false ? 0 : 0.5) * Math.max(0, t - 0.7) / 0.3, r * t), opacity: t > 0.75 ? (1 - t) * 4 : 1 }); }
    return go(el(text, x, y, s), f, ms, { easing: 'linear', delay: o.delay || 0 });
  }
  function word(text, x, y, s, o = {}) {
    const e = el(text, x, y, s, 'word'), r = o.rot === undefined ? rand(-12, 12) : o.rot;
    if (o.color) e.style.color = o.color;
    e.style.width = 'auto'; e.style.margin = '0'; e.style.translate = '-50% -50%';
    return go(e, [{ transform: T(0, 0, 0, r * 3), offset: 0 }, { transform: T(0, 0, 1.25, r), offset: 0.14 }, { transform: T(0, 0, 1, r), offset: 0.22 }, { transform: T(0, o.rise === undefined ? -0.3 : o.rise, 1, r), opacity: 1, offset: 0.8 }, { transform: T(0, o.rise === undefined ? -0.4 : o.rise * 1.2, 0.7, r), opacity: 0, offset: 1 }], o.ms || 1100, { delay: o.delay || 0 });
  }
  /** the big one: pops out of the sender's king, does its act, leaves. acts = [[time 0..1, transform, extra], ...] */
  function hero(text, acts, ms, o = {}) {
    const e = el(text, c.from.x, c.from.y, o.size || 0.19);
    const dx = (c.home.x - c.from.x) / 100 / (o.size || 0.19), dy = (c.home.y - c.from.y) / 100 / (o.size || 0.19);
    const f = o.raw ? [] : [{ offset: 0, transform: T(dx, dy, 0, -40) }, { offset: 0.07, transform: T(0, -0.12, 1.28, 6, 1.05) }, { offset: 0.11, transform: T(0, 0.04, 0.88, -3, 1.14) }, { offset: 0.15, transform: T() }];
    for (const [at, transform, extra] of acts) f.push(Object.assign({ offset: at, transform }, extra));
    if (!o.raw) { if (!o.stay) f.push({ offset: 0.92, transform: o.last || T() }); f.push({ offset: 1, transform: o.out || T(0, -0.5, 0, 30), opacity: o.fade ? 0 : 1 }); }
    go(e, f, ms, { easing: o.easing || 'ease-in-out' });
    return e;
  }
  function tint(background, frames, ms, o) { const e = document.createElement('div'); e.className = 'rx-tint'; e.style.background = background; c.layer.appendChild(e); go(e, frames, ms, o); return e; }
  const flash = (color, ms = 260) => tint(color, [{ opacity: 0.9 }, { opacity: 0 }], ms);
  const pulse = (color, ms) => tint(color, [{ opacity: 0 }, { opacity: 1, offset: 0.2 }, { opacity: 0.7, offset: 0.75 }, { opacity: 0 }], ms);
  const at = (p) => c.px(p.x, p.y); // where that is on the screen, for fx.js
  /** shakes: n wiggles between two times */
  const jig = (t0, t1, n, fn) => Array.from({ length: n }, (_, i) => [t0 + ((t1 - t0) * i) / (n - 1), fn(i, i / (n - 1))]);

  const SHOW = {
    '👍': async () => {
      hero('👍', [[0.28, T(-0.15, -0.5, 1.75, -28)], [0.36, T(-0.15, -0.55, 1.8, -30)], [0.44, T(0, 0.1, 1.15, 4, 0.8)], [0.5, T(0, -0.06, 1, 0, 1.12)], [0.58, T()], [0.7, T(0, -0.12, 1.06, -10)], [0.8, T()]], 1900);
      S.whoosh(0.35);
      await wait(840);
      const p = at(c.from); FX.pow(p.x, p.y, p.s * 1.5, [P.butter, P.accent]); S.thud(0.9); S.ting(); c.shake();
      for (let i = 0; i < 6; i++) fly(pick(['✨', '⭐']), c.from.x, c.from.y, 0.055, rand(-4, 4), rand(-4, 1), 900);
    },
    '👏': async () => {
      hero('👏', [0, 1, 2, 3, 4].flatMap((i) => [[0.2 + i * 0.13, T(0, -0.05, 1.18, i % 2 ? 9 : -9)], [0.25 + i * 0.13, T(0, 0.05, 0.86, i % 2 ? 5 : -5, 1.1)]]), 1900);
      for (let i = 0; i < 5; i++) {
        await wait(i ? 247 : 430);
        S.clap(); const p = at(c.from); FX.rays(p.x, p.y, p.s * 1.3, i % 2 ? P.accent : P.butter);
        fly('👏', rand(8, 92), c.up ? rand(80, 92) : rand(8, 20), rand(0.05, 0.08), 0, c.up ? -2.2 : 2.2, 800, { spin: rand(-30, 30) });
      }
    },
    '🔥': async () => {
      const y = c.up ? 100 : 0, d = c.up ? -1 : 1;
      const g = tint(`linear-gradient(${c.up ? 0 : 180}deg, rgba(255,90,31,.75), rgba(255,170,40,.35) 28%, transparent 56%)`, [{ opacity: 0 }, { opacity: 1, offset: 0.18 }, { opacity: 0.7, offset: 0.35 }, { opacity: 1, offset: 0.5 }, { opacity: 0.75, offset: 0.65 }, { opacity: 0 }], 2100);
      g.style.transformOrigin = '50% 100%';
      hero('🔥', jig(0.2, 0.86, 9, (i) => T(i % 2 ? 0.05 : -0.05, i % 2 ? -0.1 : 0, i % 2 ? 1.22 : 1.08, i % 2 ? 5 : -5, i % 2 ? 1.42 : 1.12)), 2100);
      S.fuse(); setTimeout(() => S.whoosh(0.9), 120);
      for (let i = 0; i < 16; i++) {
        const e = el('🔥', 3 + i * 6.3, y, rand(0.09, 0.16)), h = rand(0.35, 0.95);
        go(e, [{ offset: 0, transform: T(0, 0.8, 0.2) }, { offset: 0.2, transform: T(0, d * h + (c.up ? 0 : -0.2), 1) }, { offset: 0.35, transform: T(0.06, d * h * 0.8, 0.95, 6, 1.2) }, { offset: 0.5, transform: T(-0.06, d * h * 1.1, 1.05, -6, 0.95) }, { offset: 0.65, transform: T(0.05, d * h * 0.85, 0.95, 5, 1.2) }, { offset: 0.8, transform: T(0, d * h, 1) }, { offset: 1, transform: T(0, d * h * 2.4, 0), opacity: 0.4 }], rand(1500, 2000), { delay: rand(0, 260), easing: 'ease-in-out' });
      }
    },
    '❤️': async () => {
      hero('❤️', [[0.22, T(0, 0, 1.4)], [0.28, T(0, 0, 0.95)], [0.34, T(0, 0, 1.3)], [0.42, T()], [0.56, T(0, 0, 1.45)], [0.62, T(0, 0, 0.95)], [0.68, T(0, 0, 1.35)], [0.78, T()]], 2200, { out: T(0, -0.2, 2.4), fade: true });
      for (let i = 0; i < 18; i++) fly(pick(['❤️', '❤️', '💖', '💕', '💗']), rand(4, 96), c.up ? rand(88, 104) : rand(60, 104), rand(0.05, 0.11), 0, -rand(5, 9), rand(1500, 2400), { delay: i * 55, spin: rand(-20, 20), sway: 0.4 });
      for (const d of [430, 260, 490, 260]) { await wait(d); S.heart(); }
      S.ting();
    },
    '😂': async () => {
      hero('😂', jig(0.18, 0.88, 13, (i) => T(i % 2 ? 0.07 : -0.07, i % 2 ? -0.16 : 0.03, i % 2 ? 1.1 : 1.02, i % 2 ? 15 : -15, i % 2 ? 1.05 : 0.93)), 2100);
      S.laugh();
      for (let i = 0; i < 12; i++) { const s = i % 2 ? 1 : -1; fly('💧', c.from.x + s * 5, c.from.y - 1, 0.05, s * rand(2, 4.5), -rand(1.5, 3), 750, { g: 5, delay: 260 + i * 120, spin: s * 50 }); }
      for (let i = 0; i < 5; i++) word(pick(['HA', 'HA!', 'HAHA']), c.from.x + (i % 2 ? 1 : -1) * rand(14, 24), c.from.y + rand(-10, 8), rand(0.06, 0.09), { delay: 240 + i * 270, ms: 620, color: pick([P.accent, '#F5A623', P.lilac]) });
    },
    '😮': async () => {
      hero('😮', [[0.2, T(0, 0.04, 0.9, 0, 0.8)], [0.36, T(0, -0.2, 1.5, 0, 1.75)], [0.42, T(0, -0.15, 1.62, 0, 1.5)], [0.7, T(0, -0.15, 1.55, 0, 1.6)], [0.8, T()]], 1900);
      S.whistleUp(0.5);
      await wait(620);
      const p = at(c.from); FX.rings(p.x, p.y, p.s * 1.6, [P.accent, P.butter, P.lilac]);
      word(pick(['WOW!', 'WHOA!', 'OH!']), c.from.x, c.from.y + (c.up ? -24 : 24), 0.13, { color: P.accent });
    },
    '😢': async () => {
      tint('linear-gradient(rgba(40,70,120,.5), rgba(60,110,170,.22))', [{ opacity: 0 }, { opacity: 1, offset: 0.2 }, { opacity: 1, offset: 0.75 }, { opacity: 0 }], 2500);
      const pool = document.createElement('div'); pool.className = 'rx-blob';
      Object.assign(pool.style, { background: 'rgba(88,180,245,.85)', width: '34%', height: '9%', left: c.from.x - 17 + '%', top: c.from.y + 6 + '%' }); c.layer.appendChild(pool);
      go(pool, [{ transform: 'scale(0)' }, { transform: 'scale(1)', offset: 0.65 }, { transform: 'scale(1)', offset: 0.85 }, { transform: 'scale(1.1,0)' }], 2500, { easing: 'linear' });
      hero('😢', [[0.3, T(0, 0.08, 1.02, -5, 0.94)], [0.45, T(0, 0, 1, 4)], [0.6, T(0, 0.1, 1.04, -4, 0.9)], [0.75, T(0, 0.02, 1, 3)]], 2500, { out: T(0, 0.8, 0.2), last: T(0, 0.1, 1.05, 0, 0.88), fade: true });
      S.sad();
      for (let i = 0; i < 26; i++) fly('💧', rand(2, 98), -6, rand(0.035, 0.06), 0, rand(15, 26), rand(620, 900), { spin: 0, delay: 150 + i * 62, shrink: false });
      for (let i = 0; i < 8; i++) fly('💧', c.from.x + (i % 2 ? 4 : -4), c.from.y + 2, 0.045, (i % 2 ? 1 : -1) * 0.7, 2.2, 520, { spin: 0, delay: 400 + i * 190 });
    },
    '😡': async () => {
      pulse('radial-gradient(circle, transparent 38%, rgba(229,56,59,.7))', 2000);
      hero('😡', [[0.3, T(0, 0, 1.35)]].concat(jig(0.34, 0.8, 16, (i) => T(i % 2 ? 0.07 : -0.07, i % 3 ? 0.03 : -0.03, 1.45, i % 2 ? 4 : -4))), 2000);
      S.charge(0.6);
      for (let i = 0; i < 3; i++) {
        await wait(i ? 330 : 620);
        S.thud(0.9); S.pfft(0.22); c.shake();
        for (const s of [-1, 1]) { go(el('💨', c.from.x + s * 12, c.from.y - 4, 0.09), [{ transform: T(0, 0, 0.3) + (s > 0 ? ' scaleX(-1)' : '') }, { transform: T(s * 1.6, -0.5, 1.2) + (s > 0 ? ' scaleX(-1)' : ''), opacity: 0 }], 520); }
        word('💢', c.from.x + (i - 1) * 16, c.from.y - 14, 0.08, { ms: 500, color: P.red });
      }
    },
    '😎': async () => {
      const f = c.from, y = f.y, s = 0.2;
      const face = el('🙂', f.x, y, s);
      go(face, [{ transform: T(0, 0, 0, -40) }, { transform: T(0, 0, 1.2), offset: 0.12 }, { transform: T(), offset: 0.2 }, { transform: T(), offset: 0.97 }, { transform: T() }], 1050);
      const g = el('🕶️', f.x, y - 3, s * 0.82);
      go(g, [{ transform: T(0, -5, 1, 0), opacity: 1 }, { transform: T(0, -0.12), offset: 0.85 }, { transform: T(0, 0) }], 1030, { easing: 'cubic-bezier(.3,0,.6,1)' });
      S.slide();
      await wait(1030);
      S.shing(); const p = at(f); FX.rays(p.x, p.y, p.s * 1.6, P.butter);
      go(el('😎', f.x, y, s), [{ transform: T(0, 0, 1.3) }, { transform: T(), offset: 0.12 }, { transform: T(0, 0, 1, -9), offset: 0.35 }, { transform: T(0, 0, 1, 9), offset: 0.6 }, { transform: T(), offset: 0.85 }, { transform: T(1.2, 0, 0, 200) }], 1500, { easing: 'ease-in-out' });
      word('DEAL WITH IT', 50, f.y + (c.up ? -22 : 22), 0.1, { rot: 0, rise: 0, ms: 1350, color: P.ink });
      for (const q of [[-9, -8], [10, -5], [7, 9]]) fly('✨', f.x + q[0], y + q[1], 0.06, 0, -0.4, 700, { delay: rand(0, 200) });
    },
    '🤔': async () => {
      hero('🤔', [[0.3, T(0, 0, 1.08, -14)], [0.45, T(0, 0, 1.08, -14)], [0.55, T(0, 0, 1.08, 14)], [0.75, T(0, 0, 1.08, 14)]], 2500);
      S.hum(false);
      word('Hmm…', c.from.x, c.from.y + (c.up ? -20 : 20), 0.09, { ms: 1900, delay: 250, color: P.lilac, rot: -4 });
      for (let i = 0; i < 6; i++) { setTimeout(() => S.tick(0.5), 350 + i * 260); fly('❓', c.from.x + (i % 2 ? 1 : -1) * rand(8, 18), c.from.y - 4, rand(0.05, 0.1), (i % 2 ? 1 : -1) * 0.6, -rand(1.6, 3), 1100, { delay: 350 + i * 260, spin: rand(-40, 40) }); }
      await wait(1300); S.hum(true);
    },
    '😱': async () => {
      pulse('radial-gradient(circle, transparent 30%, rgba(60,30,110,.65))', 1900);
      hero('😱', jig(0.17, 0.86, 22, (i, k) => T((i % 2 ? 1 : -1) * (0.04 + 0.06 * k), 0, 1.1 + 0.35 * k, (i % 2 ? 1 : -1) * 3, 1.15 + 0.7 * k)), 1900, { last: T(0, 0, 1.4, 0, 1.8), easing: 'linear' });
      S.scream();
      const w = el('AAAAAAH!', 50, c.from.y + (c.up ? -30 : 30), 0.1, 'word'); w.style.width = 'auto'; w.style.margin = 0; w.style.translate = '-50% -50%'; w.style.color = P.lilac;
      go(w, jig(0, 1, 20, (i, k) => ({ transform: T(rand(-0.06, 0.06), rand(-0.06, 0.06), Math.min(1, k * 4) * (1 + 0.5 * k), rand(-2, 2)), opacity: k > 0.9 ? 0 : 1 })).map((a) => Object.assign({ offset: a[0] }, a[1])), 1700, { delay: 200, easing: 'linear' });
      for (let i = 0; i < 4; i++) { await wait(330); c.shake(); }
    },
    '😴': async () => {
      tint('rgba(24,24,70,.6)', [{ opacity: 0 }, { opacity: 1, offset: 0.25 }, { opacity: 1, offset: 0.75 }, { opacity: 0 }], 3000);
      fly('🌙', 84, 14, 0.13, 0, 0, 3000, { spin: 10, shrink: false });
      for (let i = 0; i < 9; i++) go(el('✦', rand(5, 78), rand(4, 34), rand(0.02, 0.04), 'star'), [{ opacity: 0 }, { opacity: 1, offset: 0.3, color: '#fff' }, { opacity: 0.3, offset: 0.5, color: '#fff' }, { opacity: 1, offset: 0.7, color: '#fff' }, { opacity: 0 }], 2900, { delay: i * 30 });
      hero('😴', [[0.28, T(0, 0, 1.14, -8, 1.1)], [0.44, T(0, 0.04, 0.98, -10, 0.92)], [0.6, T(0, 0, 1.14, -8, 1.1)], [0.76, T(0, 0.04, 0.98, -10, 0.92)]], 3000);
      S.snore();
      for (let i = 0; i < 6; i++) word('z', c.from.x + 8 + i * 1.5, c.from.y - 8 - i * 2, 0.05 + i * 0.015, { delay: 420 + i * 340, ms: 1200, rise: -1.6, color: '#B9ACFF', rot: 14 });
      await wait(1500); S.snore();
    },
    '🤯': async () => {
      const f = c.from;
      go(el('😳', f.x, f.y, 0.19), [{ offset: 0, transform: T(0, 0, 0) }, { offset: 0.12, transform: T(0, 0, 1.1) }].concat(jig(0.2, 1, 16, (i, k) => ({ transform: T((i % 2 ? 1 : -1) * 0.05 * k, 0, 1 + 0.75 * k * k, (i % 2 ? 1 : -1) * 5 * k) })).map((a) => Object.assign({ offset: a[0] }, a[1]))), 1000, { easing: 'linear' });
      S.charge(0.95);
      await wait(1000);
      flash('#FFF3D0'); S.boom(); c.shake(true);
      const p = at(f); FX.pow(p.x, p.y, p.s * 2.6, [P.accent, P.butter, P.red]); FX.rings(p.x, p.y, p.s * 2.4, [P.ink, P.accent, P.butter]);
      go(el('🤯', f.x, f.y, 0.24), [{ transform: T(0, 0, 1.9) }, { transform: T(0, 0, 0.9, 8), offset: 0.14 }, { transform: T(0, 0, 1.06, -5), offset: 0.3 }, { transform: T(), offset: 0.45 }, { transform: T(), offset: 0.85 }, { transform: T(0, -0.4, 0, 30) }], 1500);
      for (let i = 0; i < 14; i++) fly(pick(['🧠', '💥', '✨', '❗', '💫']), f.x, f.y - 4, rand(0.05, 0.1), rand(-6, 6), rand(-7, -1), rand(900, 1300), { g: 6, spin: rand(-300, 300) });
    },
    '🥳': async () => {
      hero('🥳', [[0.25, T(0, -0.35, 1.15, -14)], [0.35, T(0, 0.04, 1.08, 0, 0.85)], [0.45, T(0, -0.35, 1.15, 14)], [0.55, T(0, 0.04, 1.08, 0, 0.85)], [0.65, T(0, -0.35, 1.15, -14)], [0.75, T(0, 0.04, 1.08, 0, 0.85)]], 2500);
      for (const s of [0, 1]) go(el('🎉', s ? 93 : 7, 92, 0.15), [0, 1, 2, 3, 4, 5].map((i) => ({ transform: `${s ? 'scaleX(-1) ' : ''}${T(0, 0, i === 0 || i === 5 ? 0 : i === 2 ? 1.35 : 1, i === 2 ? -20 : 0)}` })), 1500);
      for (let i = 0; i < 7; i++) fly('🎈', rand(6, 94), 108, rand(0.08, 0.13), rand(-0.4, 0.4), -rand(9, 13), rand(2000, 2800), { delay: i * 90, spin: rand(-12, 12), sway: 0.25, shrink: false });
      await wait(560); S.horn(); S.clap();
      const a = c.px(7, 92), b = c.px(93, 92); FX.cannon(a.x, a.y, a.s, -1.05); FX.cannon(b.x, b.y, b.s, -2.1);
      await wait(620); S.tick(); FX.cannon(a.x, a.y, a.s, -1.2); FX.cannon(b.x, b.y, b.s, -1.95);
    },
    '💀': async () => {
      hero('💀', [[0.24, T(0, 0, 1, -9)], [0.3, T(0, 0, 1, 11)], [0.36, T(0, 0, 1, -15)], [0.42, T(0, 0, 1, 20)], [0.52, T(0.3, 0.28, 1, 92)], [0.56, T(0.3, 0.16, 1, 84)], [0.6, T(0.3, 0.28, 1, 90)]], 2700, { last: T(0.3, 0.28, 1, 90), out: T(0.3, 0.5, 0, 90), easing: 'ease-in' });
      S.wobble(0.7);
      await wait(1390);
      S.thud(1); c.shake(); const p = c.px(c.from.x + 5, c.from.y + 8); FX.rays(p.x, p.y, p.s * 1.2, '#CFC7BC');
      word('R.I.P.', c.from.x, c.from.y + (c.up ? -22 : 22), 0.09, { color: P.ink, ms: 1300, rot: -5 });
      await wait(200); S.angel();
      fly('👻', c.from.x + 4, c.from.y, 0.13, 0.4, -4.2, 1700, { spin: 0, sway: 0.35 });
    },
    '🤡': async () => {
      const s = c.from.x > 50 ? 1 : -1;
      hero('🤡', [[0, T(s * 3.6, 0, 1, s * 540)], [0.28, T(0, 0, 1, 0)], [0.34, T(0, 0.05, 1.3, 0, 0.72)], [0.4, T(0, -0.05, 0.9, 0, 1.15)], [0.46, T()], [0.54, T(0, 0.05, 1.3, 0, 0.72)], [0.6, T(0, -0.05, 0.9, 0, 1.15)], [0.66, T()], [0.8, T()], [1, T(-s * 4, 0, 1, -s * 540)]], 2300, { raw: true, easing: 'ease-out' });
      S.twirl(0.4);
      await wait(720);
      for (let i = 0; i < 2; i++) { S.honk(); word('HONK', c.from.x + (i ? 1 : -1) * 18, c.from.y - 12, 0.1, { color: P.red, ms: 650 }); for (let k = 0; k < 4; k++) fly(pick(['🎵', '🎶', '🔴']), c.from.x, c.from.y, 0.06, rand(-4, 4), rand(-4, 1), 800); await wait(460); }
    },
    '🐔': async () => {
      const y = c.from.y, n = 9;
      const e = el('🐓', 0, y, 0.17); e.style.left = '0';
      const len = 1 / 0.17, f = [];
      for (let i = 0; i <= n * 2; i++) { const k = i / (n * 2); f.push({ offset: k, transform: T(len * (1.12 - 1.24 * k), i % 2 ? -0.35 : 0, 1, i % 2 ? 10 : -10) }); }
      go(e, f, 2500, { easing: 'linear' });
      for (let i = 0; i < n; i++) {
        const x = 112 - 124 * ((i + 0.5) / n);
        S.cluck(i === 4); const p = c.px(Math.max(0, Math.min(100, x)), y + 5); FX.rays(p.x, p.y, p.s * 0.6, '#D9C7A6');
        if (i % 2 && i < 8) { const egg = el('🥚', x + 6, y + 4, 0.07); go(egg, [{ transform: T(0, -0.8, 0.4), offset: 0 }, { transform: T(0, 0.1, 1.2, 0, 0.8), offset: 0.1 }, { transform: T(), offset: 0.16 }, { transform: T(0, 0, 1, -12), offset: 0.5 }, { transform: T(0, 0, 1, 12), offset: 0.56 }, { transform: T(0, 0, 1, -12), offset: 0.62 }, { transform: T(), offset: 0.7 }, { transform: T(0, 0, 1.3), offset: 1 }], 1300, {}).finished.then(() => { if (i === 3 || i === 7) { const q = c.px(x + 6, y + 4); FX.rays(q.x, q.y, q.s * 0.7, P.butter); S.squeak(); } }); setTimeout(() => fly('🐣', x + 6, y + 4, 0.08, 0, -0.5, 1000, { spin: 0 }), 1290); }
        await wait(276);
      }
    },
    '🍅': async () => {
      const a = c.home, b = c.to, s = 0.1, dx = (b.x - a.x) / 100 / s, dy = (b.y - a.y) / 100 / s, f = [];
      for (let i = 0; i <= 12; i++) { const k = i / 12; f.push({ transform: T(dx * k, dy * k - Math.sin(Math.PI * k) * 1.6, 1 + Math.sin(Math.PI * k) * 1.1, 620 * k) }); }
      const hand = el('🍅', a.x, a.y, s); go(hand, [{ transform: T(0, 0, 0) }, { transform: T(0, 0, 1.35), offset: 0.6 }, { transform: T(0, c.up ? 0.4 : -0.4, 1.1, -40) }], 420);
      S.pop(); await wait(420); S.whoosh(0.5);
      go(el('🍅', a.x, a.y, s), f, 620, { easing: 'linear' });
      await wait(620);
      S.splat(); c.shake(); splat(b);
      word('SPLAT!', Math.max(24, Math.min(76, b.x)), b.y + (c.up ? 17 : -17), 0.11, { color: P.red });
    },
    '🚀': async () => {
      const x = c.from.x, y = c.up ? 88 : 74;
      const e = el('🚀', x, y, 0.2), base = -45, f = [{ offset: 0, transform: T(0, 0, 0, base) }, { offset: 0.08, transform: T(0, 0, 1.15, base) }];
      for (let i = 0; i < 14; i++) f.push({ offset: 0.12 + i * 0.03, transform: T(i % 2 ? 0.03 : -0.03, 0.02 * i / 2, 1, base + (i % 2 ? 2 : -2)) });
      f.push({ offset: 0.62, transform: T(0, -0.4, 1, base) }, { offset: 1, transform: T(0, -7, 1.15, base) });
      go(e, f, 2000, { easing: 'ease-in' });
      S.charge(0.8);
      for (let i = 0; i < 14; i++) fly('💨', x, y + 7, rand(0.06, 0.11), rand(-2.2, 2.2), rand(0, 0.8), 800, { delay: 200 + i * 65, spin: rand(-90, 90) });
      await wait(1050); S.rocket(0.9); c.shake(true);
      for (let i = 0; i < 12; i++) fly(pick(['🔥', '✨', '💨']), x + rand(-2, 2), y + 4 - i * 6, rand(0.05, 0.09), rand(-0.7, 0.7), rand(1, 2.4), 650, { delay: 130 + i * 48 });
      word('WHOOOSH', 50, 50, 0.1, { delay: 300, color: P.sky, rot: -8 });
    },
    '👑': async () => {
      const r = tint('repeating-conic-gradient(from 0deg, rgba(255,214,90,.55) 0 12deg, transparent 12deg 24deg)', [{ opacity: 0 }, { opacity: 1, offset: 0.3 }, { opacity: 1, offset: 0.75 }, { opacity: 0 }], 2500, { delay: 500 });
      Object.assign(r.style, { inset: 'auto', left: c.from.x - 125 + '%', top: c.from.y - 125 + '%', width: '250%', height: '250%', borderRadius: '50%' });
      r.animate([{ transform: 'rotate(0)' }, { transform: 'rotate(70deg)' }], { duration: 3000 });
      hero('👑', [[0, T(0, -4, 1.1, -20)], [0.22, T(0, 0, 1.1, 0)], [0.27, T(0, 0.1, 1.25, 0, 0.75)], [0.34, T(0, -0.35, 1, 8)], [0.42, T(0, 0.04, 1.08, 0, 0.92)], [0.48, T()], [0.62, T(0, -0.1, 1.08, -7)], [0.76, T(0, -0.1, 1.08, 7)], [0.9, T()], [1, T(0, -0.6, 0, 180)]], 2500, { raw: true, size: 0.21, easing: 'ease-in' });
      S.whistleDown(0.5);
      await wait(550); S.thud(0.5); S.angel();
      for (let i = 0; i < 12; i++) fly('✨', c.from.x + rand(-20, 20), c.from.y + rand(-16, 14), rand(0.04, 0.08), 0, -rand(0.5, 1.4), 900, { delay: i * 110, spin: 60 });
    },
    '🍿': async () => {
      hero('🍿', jig(0.2, 0.84, 18, (i) => T(i % 2 ? 0.035 : -0.035, i % 3 ? 0 : -0.07, 1.06, i % 2 ? 4 : -4)), 2300, { easing: 'linear' });
      for (let i = 0; i < 20; i++) {
        await wait(rand(40, 130)); S.tick(rand(0.4, 1));
        const k = document.createElement('div'); k.className = 'rx-blob'; const d = rand(2, 3.6);
        Object.assign(k.style, { width: d + '%', height: d * 0.9 + '%', left: c.from.x - d / 2 + '%', top: c.from.y - 6 + '%', background: '#FFF6DC', boxShadow: 'inset -3px -3px 0 #F3D27A, 5px 3px 0 -1px #FFF6DC, -4px 3px 0 -1px #FFEFC2' }); c.layer.appendChild(k);
        const vx = rand(-900, 900), up = rand(500, 1300), f = []; for (let j = 0; j <= 8; j++) { const t = j / 8; f.push({ transform: `translate(${vx * t}%, ${-up * 2.2 * t + up * 3 * t * t}%) rotate(${500 * t}deg) scale(${j ? 1 : 0.2})`, opacity: j > 6 ? (8 - j) / 2 : 1 }); }
        go(k, f, rand(800, 1200), { easing: 'linear' });
      }
    },
    '👀': async () => {
      const s = c.from.x > 50 ? 1 : -1, w = 0.2; // peeks in from the side
      const e = el('👀', s > 0 ? 100 : 0, c.from.y, w);
      go(e, [{ offset: 0, transform: T(s * 0.9, 0) }, { offset: 0.1, transform: T(s * 0.1, 0) }, { offset: 0.3, transform: T(s * 0.1, 0) }, { offset: 0.36, transform: T(s * 0.9, 0) }, { offset: 0.46, transform: T(-s * 0.75, 0, 1.15, -s * 8) }, { offset: 0.52, transform: T(-s * 0.7, 0, 1.1, 0) }, { offset: 0.56, transform: T(-s * 0.7, 0, 1.1, 0, 0.08) }, { offset: 0.6, transform: T(-s * 0.7, 0, 1.1) }, { offset: 0.64, transform: T(-s * 0.7, 0, 1.1, 0, 0.08) }, { offset: 0.68, transform: T(-s * 0.7, 0, 1.1) }, { offset: 0.88, transform: T(-s * 0.7, 0, 1.25) }, { offset: 1, transform: T(s * 1, 0) }], 2600, { easing: 'ease-in-out' });
      S.squeak(); await wait(1120); S.squeak();
      const p = at(c.to); FX.rings(p.x, p.y, p.s * 0.8, [P.accent, P.butter]);
      word('I see you', Math.max(26, Math.min(74, c.from.x - s * 8)), c.from.y + (c.up ? -17 : 17), 0.075, { color: P.lilac, ms: 1200, rot: -4 });
    },
    '🤝': async () => {
      const y = 50, d = 1 / 0.17;
      go(el('🤜', 50, y, 0.17), [{ transform: T(-d * 0.65, 0.2, 1, -14) }, { transform: T(-0.7, 0.05, 1.05, 4), offset: 0.85 }, { transform: T(-0.25, 0, 1) }], 620, { easing: 'cubic-bezier(.5,0,.8,.6)' });
      go(el('🤛', 50, y, 0.17), [{ transform: T(d * 0.65, 0.2, 1, 14) }, { transform: T(0.7, 0.05, 1.05, -4), offset: 0.85 }, { transform: T(0.25, 0, 1) }], 620, { easing: 'cubic-bezier(.5,0,.8,.6)' });
      S.whoosh(0.5);
      await wait(610);
      S.clap(); S.ting(); c.shake(); const p = c.px(50, 50); FX.pow(p.x, p.y, p.s * 1.8, [P.butter, P.mint, P.sky]);
      go(el('🤝', 50, y, 0.24), [{ transform: T(0, 0, 1.5) }, { transform: T(0, 0.02, 0.94), offset: 0.1 }, { transform: T(0, -0.24, 1), offset: 0.22 }, { transform: T(0, 0.2, 1), offset: 0.34 }, { transform: T(0, -0.24, 1), offset: 0.46 }, { transform: T(0, 0.2, 1), offset: 0.58 }, { transform: T(0, 0, 1), offset: 0.68 }, { transform: T(0, 0, 1), offset: 0.88 }, { transform: T(0, 0, 0, 20) }], 1700, { easing: 'ease-in-out' });
      for (let i = 0; i < 8; i++) fly('✨', 50, 50, 0.06, rand(-5, 5), rand(-4, 3), 900);
    },
    '⚡': async () => {
      const b = c.to, p = at(b);
      tint('rgba(20,20,50,.6)', [{ opacity: 0 }, { opacity: 1, offset: 0.25 }, { opacity: 1, offset: 0.7 }, { opacity: 0 }], 1900);
      go(el('🌩️', b.x, Math.max(10, b.y - 34), 0.2), [{ transform: T(0, -1.5, 0.8), opacity: 0 }, { transform: T(), opacity: 1, offset: 0.2 }, { transform: T(), opacity: 1, offset: 0.8 }, { transform: T(0, -1, 0.8), opacity: 0 }], 1800);
      S.charge(0.4);
      await wait(480);
      for (let i = 0; i < 2; i++) {
        flash('#FFFBE0', 240); S.zap(0.16); S.boom(); c.shake(true);
        const e = el('⚡', b.x, b.y, 0.36); e.style.transformOrigin = '50% 70%'; e.style.marginTop = '-1.1em';
        go(e, [{ transform: T(0, -1.4, 0.7, 0, 2) }, { transform: T(0, 0, 1.1, 0, 1.2), offset: 0.16 }, { transform: T(0.04, 0, 1, 3), offset: 0.3 }, { transform: T(-0.04, 0, 1, -3), opacity: 1, offset: 0.5 }, { transform: T(0, 0, 1.1), opacity: 0 }], 460);
        FX.pow(p.x, p.y, p.s * 1.7, [P.butter, '#FFFFFF']);
        await wait(380);
      }
      for (let i = 0; i < 6; i++) fly('💨', b.x + rand(-3, 3), b.y, rand(0.05, 0.08), rand(-0.6, 0.6), -rand(1, 2.4), 1000, { delay: i * 70 });
    },
  };
  function splat(b) {
    const red = ['#E5383B', '#D02A2E', '#F2574F'];
    for (let i = 0; i < 12; i++) {
      const d = i ? rand(2, 7) : 13, a = rand(0, 6.28), r = i ? rand(4, 11) : 0, e = document.createElement('div'); e.className = 'rx-blob';
      Object.assign(e.style, { width: d + '%', height: d + '%', left: b.x + Math.cos(a) * r - d / 2 + '%', top: b.y + Math.sin(a) * r - d / 2 + '%', background: red[i % 3] }); c.layer.appendChild(e);
      go(e, [{ transform: 'scale(0)' }, { transform: 'scale(1.25)', offset: 0.06 }, { transform: 'scale(1)', offset: 0.1 }, { transform: 'translateY(6%) scale(1,1.08)', opacity: 1, offset: 0.7 }, { transform: `translateY(${rand(40, 120)}%) scale(.8,1.4)`, opacity: 0 }], 2000);
    }
    const p = at(b); FX.pow(p.x, p.y, p.s * 1.2, red);
  }
  return { show: SHOW, plain: (emoji) => hero(emoji, [[0.5, T(0, -0.1)]], 1500) };
  };

  const LIST = ['👍', '👏', '🔥', '❤️', '😂', '😮', '😢', '😡', '😎', '🤔', '😱', '😴', '🤯', '🥳', '💀', '🤡', '🐔', '🍅', '🚀', '👑', '🍿', '👀', '🤝', '⚡'];
  const NAMES = { '👍': 'Nice', '👏': 'Applause', '🔥': 'On fire', '❤️': 'Love it', '😂': 'Laughing', '😮': 'Wow', '😢': 'Crying', '😡': 'Angry', '😎': 'Deal with it', '🤔': 'Thinking', '😱': 'Scream', '😴': 'Sleepy', '🤯': 'Mind blown', '🥳': 'Party', '💀': 'Dead', '🤡': 'Clown', '🐔': 'Chicken', '🍅': 'Throw a tomato', '🚀': 'Lift-off', '👑': 'Royalty', '🍿': 'Popcorn', '👀': 'Watching you', '🤝': 'Handshake', '⚡': 'Lightning' };

  window.Reactions = {
    LIST, NAMES,
    /** o: { layer, king:{x,y}, foe:{x,y}, up (sender sits at the bottom), shake(big), px(x%,y%) -> {x,y,s} on screen } */
    play(emoji, o) {
      const cl = (v, a, b) => Math.max(a, Math.min(b, v));
      if (o.layer.childElementCount > 160) o.layer.textContent = ''; // somebody is hammering the button
      const ctx = { ...o, home: o.king, to: o.foe, from: { x: cl(o.king.x, 24, 76), y: cl(o.king.y, 24, 76) } };
      const s = stage(ctx);
      if (!s.show[emoji]) return;
      S.pop();
      if (calm() || !o.layer.animate) { s.plain(emoji); return; }
      s.show[emoji]().catch((e) => console.error(e));
    },
  };
})();
