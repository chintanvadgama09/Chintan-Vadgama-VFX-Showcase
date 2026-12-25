/* Beam for Android · reads QR codes. All on the phone, nothing is sent anywhere.

   BeamQR.read(gray, width, height, limit) → the text in the code, or null
   gray: one byte per pixel, 0 is black. limit: give up after so many milliseconds

   How: every pixel is compared with its own neighbourhood (so shadows and glare don't matter), the three
   square corners are found by their 1:1:3:1:1 rhythm, the small fourth mark gives the perspective, and
   then the grid is read and repaired with the code's own error correction. */
'use strict';
(function (root) {
  // ------------------------------------------------------------- black or white
  function binarize(g, w, h) {
    const S = 8, bw = Math.ceil(w / S), bh = Math.ceil(h / S), avg = new Float32Array(bw * bh);
    for (let by = 0; by < bh; by++) for (let bx = 0; bx < bw; bx++) {
      let sum = 0, min = 255, max = 0, n = 0;
      const x1 = Math.min(w, bx * S + S), y1 = Math.min(h, by * S + S);
      for (let y = by * S; y < y1; y++) for (let x = bx * S, i = y * w + x; x < x1; x++, i++) { const v = g[i]; sum += v; n++; if (v < min) min = v; if (v > max) max = v; }
      let a = sum / n;
      if (max - min <= 24) { // one even patch: is it paper or ink? Ask the neighbours that are already known
        a = min / 2;
        if (bx && by) { const nb = (avg[(by - 1) * bw + bx] + 2 * avg[by * bw + bx - 1] + avg[(by - 1) * bw + bx - 1]) / 4; if (min < nb) a = nb; }
      }
      avg[by * bw + bx] = a;
    }
    const out = new Uint8Array(w * h);
    for (let by = 0; by < bh; by++) for (let bx = 0; bx < bw; bx++) {
      let s = 0, n = 0;
      for (let y = Math.max(0, by - 2); y <= Math.min(bh - 1, by + 2); y++) for (let x = Math.max(0, bx - 2); x <= Math.min(bw - 1, bx + 2); x++) { s += avg[y * bw + x]; n++; }
      const t = s / n, x1 = Math.min(w, bx * S + S), y1 = Math.min(h, by * S + S);
      for (let y = by * S; y < y1; y++) for (let x = bx * S, i = y * w + x; x < x1; x++, i++) out[i] = g[i] <= t ? 1 : 0;
    }
    return out;
  }

  // ------------------------------------------------------------- the three corners
  const fits = c => { // black, white, black, white, black in the rhythm 1:1:3:1:1?
    const n = c[0] + c[1] + c[2] + c[3] + c[4];
    if (n < 7) return 0;
    const m = n / 7, d = m * 0.6;
    return Math.abs(c[0] - m) < d && Math.abs(c[1] - m) < d && Math.abs(c[2] - 3 * m) < 3 * d && Math.abs(c[3] - m) < d && Math.abs(c[4] - m) < d ? n : 0;
  };
  /** Along a line through (x, y): the middle of the pattern there, and its length */
  function cross(b, w, h, x, y, dx, dy, max) {
    const c = [0, 0, 0, 0, 0], at = (i, j) => (i < 0 || j < 0 || i >= w || j >= h ? -1 : b[j * w + i]);
    let i = x, j = y;
    while (at(i, j) === 1) { c[2]++; i -= dx; j -= dy; }
    while (at(i, j) === 0 && c[1] <= max) { c[1]++; i -= dx; j -= dy; }
    while (at(i, j) === 1 && c[0] <= max) { c[0]++; i -= dx; j -= dy; }
    i = x + dx; j = y + dy;
    let fwd = 0;
    while (at(i, j) === 1) { c[2]++; fwd++; i += dx; j += dy; }
    while (at(i, j) === 0 && c[3] <= max) { c[3]++; i += dx; j += dy; }
    while (at(i, j) === 1 && c[4] <= max) { c[4]++; i += dx; j += dy; }
    const n = fits(c);
    return n ? { n, mid: fwd - (c[2] - 1) / 2 } : null;
  }
  function finders(b, w, h) {
    const found = [];
    const stop = performance.now() + 60;
    const step = Math.max(1, Math.min(3, Math.floor(h / 360)));
    for (let y = step; y < h; y += step) {
      if (performance.now() > stop) break;
      const c = [0, 0, 0, 0, 0];
      let s = 0;
      const row = y * w;
      const test = end => {
        if (!fits(c)) return;
        let cx = end - c[4] - c[3] - c[2] / 2 - 0.5;
        const v = cross(b, w, h, Math.round(cx), y, 0, 1, c[2] * 2);
        if (!v) return;
        const cy = y + v.mid, z = cross(b, w, h, Math.round(cx), Math.round(cy), 1, 0, c[2] * 2);
        if (!z) return;
        cx = Math.round(cx) + z.mid;
        if (Math.max(v.n, z.n) > 2.2 * Math.min(v.n, z.n)) return;
        if (!cross(b, w, h, Math.round(cx), Math.round(cy), 1, 1, c[2] * 2) && !cross(b, w, h, Math.round(cx), Math.round(cy), 1, -1, c[2] * 2)) return;
        const m = (v.n + z.n) / 14, old = found.find(f => Math.abs(f.x - cx) < f.m * 2.5 && Math.abs(f.y - cy) < f.m * 2.5);
        if (old) { const k = old.k; old.x = (old.x * k + cx) / (k + 1); old.y = (old.y * k + cy) / (k + 1); old.m = (old.m * k + m) / (k + 1); old.k++; } else found.push({ x: cx, y: cy, m, k: 1 });
      };
      for (let x = 0; x < w; x++) {
        const dark = b[row + x] === 1;
        if (dark === (s % 2 === 0)) { c[s]++; continue; }
        if (s === 0 && !c[0]) continue; // white before the first black
        if (s < 4) { c[++s] = 1; continue; }
        test(x);
        c[0] = c[2]; c[1] = c[3]; c[2] = c[4]; c[3] = 1; c[4] = 0; s = 3;
      }
      if (s === 4) test(w);
    }
    return found;
  }
  const dist = (a, b) => Math.hypot(a.x - b.x, a.y - b.y);
  /** The likeliest threes, as [top left, top right, bottom left] */
  function triples(f) {
    f = f.slice().sort((a, b) => b.k - a.k).slice(0, 12);
    const out = [];
    for (let i = 0; i < f.length; i++) for (let j = i + 1; j < f.length; j++) for (let k = j + 1; k < f.length; k++) {
      const t = [f[i], f[j], f[k]], ms = t.map(p => p.m), mn = Math.min(...ms), mx = Math.max(...ms);
      if (mx > mn * 2.6) continue;
      const d = [dist(t[1], t[2]), dist(t[0], t[2]), dist(t[0], t[1])];
      for (let o = 0; o < 3; o++) { // each could be the top left one: at an angle it isn't always the one opposite the longest side
        const p = t[o], [q, r] = t.filter((_, n) => n !== o), a = dist(p, q), c = dist(p, r), long = d[o];
        if (Math.min(a, c) < mn * 9) continue;
        const skew = Math.abs(a - c) / Math.max(a, c), right = Math.abs(long * long - a * a - c * c) / (a * a + c * c);
        if (skew > 0.62 || right > 0.75) continue;
        const turn = (q.x - p.x) * (r.y - p.y) - (q.y - p.y) * (r.x - p.x);
        out.push({ s: skew + right + (mx / mn - 1) * 0.6 - Math.min(20, p.k + q.k + r.k) * 0.01, t: turn > 0 ? [p, q, r] : [p, r, q] });
      }
    }
    return out.sort((a, b) => a.s - b.s).slice(0, 9).map(x => x.t);
  }

  // ------------------------------------------------------------- the grid
  /** Four points in the picture for four points in the code */
  function perspective(src, dst) { // both [[x, y] × 4]. Solves the usual eight unknowns
    const A = [];
    for (let i = 0; i < 4; i++) {
      const [x, y] = src[i], [u, v] = dst[i];
      A.push([x, y, 1, 0, 0, 0, -u * x, -u * y, u], [0, 0, 0, x, y, 1, -v * x, -v * y, v]);
    }
    for (let c = 0; c < 8; c++) {
      let p = c;
      for (let r = c + 1; r < 8; r++) if (Math.abs(A[r][c]) > Math.abs(A[p][c])) p = r;
      if (Math.abs(A[p][c]) < 1e-9) return null;
      [A[c], A[p]] = [A[p], A[c]];
      for (let r = 0; r < 8; r++) { if (r === c) continue; const k = A[r][c] / A[c][c]; for (let j = c; j < 9; j++) A[r][j] -= k * A[c][j]; }
    }
    const m = A.map((r, i) => r[8] / r[i]);
    return (x, y) => { const d = m[6] * x + m[7] * y + 1; return [(m[0] * x + m[1] * y + m[2]) / d, (m[3] * x + m[4] * y + m[5]) / d]; };
  }
  /** How well a 5×5 mark (black ring, white ring, black dot) fits here */
  function markScore(b, w, h, pts, ox, oy) {
    let s = 0;
    for (let k = 0, y = -2; y <= 2; y++) for (let x = -2; x <= 2; x++, k++) {
      const i = Math.round(pts[k][0] + ox - 0.5), j = Math.round(pts[k][1] + oy - 0.5);
      if (k - s > 4) return 0;
      if (i < 0 || j < 0 || i >= w || j >= h) return -1;
      const want = Math.max(Math.abs(x), Math.abs(y)) !== 1 ? 1 : 0;
      if (b[j * w + i] === want) s++;
    }
    return s;
  }
  function sample(b, w, h, map, n) {
    const m = new Uint8Array(n * n);
    for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) {
      let k = 0;
      for (const [dx, dy] of [[0.5, 0.5], [0.3, 0.5], [0.7, 0.5], [0.5, 0.3], [0.5, 0.7]]) { // the middle counts double
        const [px, py] = map(x + dx, y + dy), i = Math.floor(px), j = Math.floor(py);
        if (i < 0 || j < 0 || i >= w || j >= h) return null;
        k += b[j * w + i] ? (dx === 0.5 && dy === 0.5 ? 2 : 1) : 0;
      }
      m[y * n + x] = k >= 3 ? 1 : 0;
    }
    return m;
  }
  /** How many pixels the black square in the middle of a corner covers */
  function area(b, w, h, p) {
    const x0 = Math.round(p.x), y0 = Math.round(p.y), max = p.m * p.m * 40 + 40, seen = new Set(), todo = [y0 * w + x0];
    if (b[todo[0]] !== 1) return 0;
    seen.add(todo[0]);
    while (todo.length) {
      const i = todo.pop(), x = i % w;
      if (seen.size > max) return 0;
      for (const j of [x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, i - w, i + w]) if (j >= 0 && j < w * h && b[j] === 1 && !seen.has(j)) { seen.add(j); todo.push(j); }
    }
    return seen.size;
  }
  /** Where the fourth corner must be. The nearer a corner square is, the bigger it looks, and that gives the tilt away */
  function fourth(b, w, h, tl, tr, bl) {
    const flat = [tr.x - tl.x + bl.x + 0.5, tr.y - tl.y + bl.y + 0.5], s = [tl, tr, bl].map(p => area(b, w, h, p));
    if (s.some(x => !x)) return [flat];
    const [a, c, d] = s.map(x => Math.cbrt(1 / x)), e = c + d - a;
    if (e < a * 0.3) return [flat];
    return [[(tr.x * c + bl.x * d - tl.x * a) / e + 0.5, (tr.y * c + bl.y * d - tl.y * a) / e + 0.5], flat];
  }
  let until = 0; // a busy picture must not hold up the next one
  function tryTriple(b, w, h, [tl, tr, bl]) {
    // Along the sides themselves, so a tilted code is measured the right way
    const side = (p, q) => dist(p, q) / ((sized(b, w, h, p, q) + sized(b, w, h, q, p)) / 2 || (p.m + q.m) / 2);
    const across = (side(tl, tr) + side(tl, bl)) / 2 + 7, first = Math.round((across - 17) / 4);
    const c = p => [p.x + 0.5, p.y + 0.5], seen = new Set(), ends = fourth(b, w, h, tl, tr, bl);
    for (const v of [first, first + 1, first - 1, first + 2, first - 2]) {
      if (v < 1 || v > 40 || seen.has(v)) continue;
      if (performance.now() > until) return null;
      seen.add(v);
      const n = v * 4 + 17, from = [[3.5, 3.5], [n - 3.5, 3.5], [3.5, n - 3.5]], to = [c(tl), c(tr), c(bl)];
      const maps = [];
      if (v > 1) for (const end of ends) {
        // The small mark near the fourth corner. Look around where a flat code would have it, wider and wider
        const map = perspective(from.concat([[n - 3.5, n - 3.5]]), to.concat([end])), m = (tl.m + tr.m + bl.m) / 3;
        if (!map) continue;
        const hits = [], R = Math.max(5, n * 0.16) * m, st = Math.max(0.5, m / 3), mid = map(n - 6.5, n - 6.5);
        const pts = [];
        for (let y = -2; y <= 2; y++) for (let x = -2; x <= 2; x++) pts.push(map(n - 6.5 + x, n - 6.5 + y));
        for (let oy = -R; oy <= R; oy += st) for (let ox = -R; ox <= R; ox += st) { const s = markScore(b, w, h, pts, ox, oy); if (s >= 21) hits.push([s - Math.hypot(ox, oy) / R * 2, ox, oy, s]); }
        hits.sort((p, q) => q[0] - p[0]);
        const spots = [];
        for (const t of hits) {
          if (spots.length > 3) break;
          if (spots.some(p => Math.hypot(p[1] - t[1], p[2] - t[2]) < m * 2)) continue;
          // the middle of all the good fits right around it
          const near = hits.filter(p => p[3] >= t[3] && Math.hypot(p[1] - t[1], p[2] - t[2]) < m * 1.2);
          spots.push([0, near.reduce((q, p) => q + p[1], 0) / near.length, near.reduce((q, p) => q + p[2], 0) / near.length]);
        }
        spots.forEach(p => maps.push(perspective(from.concat([[n - 6.5, n - 6.5]]), to.concat([[mid[0] + p[1], mid[1] + p[2]]]))));
      }
      ends.forEach(e => maps.push(perspective(from.concat([[n - 3.5, n - 3.5]]), to.concat([e]))));
      for (const map of maps) {
        if (!map) continue;
        const g = sample(b, w, h, map, n);
        if (!g) continue;
        const t = decode(g, n);
        if (t != null) return t;
      }
    }
    return null;
  }
  /** Size of one module at p, measured in the direction of q */
  function sized(b, w, h, p, q) {
    const d = dist(p, q), dx = (q.x - p.x) / d, dy = (q.y - p.y) / d;
    const run = (sx, sy) => { // from the middle: black, white, black, then white again = 3.5 modules
      let s = 0;
      for (let t = 0; t < p.m * 8; t += 0.5) {
        const i = Math.round(p.x + sx * t), j = Math.round(p.y + sy * t);
        if (i < 0 || j < 0 || i >= w || j >= h) return 0;
        if ((b[j * w + i] === 1) !== (s % 2 === 0)) { if (++s === 3) return t; }
      }
      return 0;
    };
    const a = run(dx, dy), c = run(-dx, -dy);
    return a && c ? (a + c) / 7 : (a || c) / 3.5;
  }

  // ------------------------------------------------------------- what the modules say
  const ECC = [ // correction bytes per block, then blocks. L, M, Q, H for versions 1 to 40
    [7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30],
    [10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28],
    [13, 22, 18, 26, 18, 24, 18, 22, 20, 24, 28, 26, 24, 20, 30, 24, 28, 28, 26, 30, 28, 30, 30, 30, 30, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30],
    [17, 28, 22, 16, 22, 28, 26, 26, 24, 28, 24, 28, 22, 24, 24, 30, 28, 28, 26, 28, 30, 24, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30]
  ], BLOCKS = [
    [1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25],
    [1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49],
    [1, 1, 2, 2, 4, 4, 6, 6, 8, 8, 8, 10, 12, 16, 12, 17, 16, 18, 21, 20, 23, 23, 25, 27, 29, 34, 34, 35, 38, 40, 43, 45, 48, 51, 53, 56, 59, 62, 65, 68],
    [1, 1, 2, 4, 4, 4, 5, 6, 8, 8, 11, 11, 16, 16, 18, 16, 19, 21, 25, 25, 25, 34, 30, 32, 35, 37, 40, 42, 45, 48, 51, 54, 57, 60, 63, 66, 70, 74, 77, 81]
  ];
  const FORMATS = Array.from({ length: 32 }, (_, d) => { let r = d; for (let i = 0; i < 10; i++) r = (r << 1) ^ ((r >> 9) * 0x537); return ((d << 10) | r) ^ 0x5412; });
  const bits = x => { let n = 0; while (x) { x &= x - 1; n++; } return n; };
  const MASK = [(x, y) => (x + y) % 2, (x, y) => y % 2, x => x % 3, (x, y) => (x + y) % 3, (x, y) => (Math.floor(x / 3) + Math.floor(y / 2)) % 2, (x, y) => x * y % 2 + x * y % 3, (x, y) => (x * y % 2 + x * y % 3) % 2, (x, y) => ((x + y) % 2 + x * y % 3) % 2];

  function decode(g, n) {
    const straight = read(g, n);
    if (straight != null) return straight;
    const t = new Uint8Array(n * n); // seen in a mirror
    for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) t[x * n + y] = g[y * n + x];
    return read(t, n);
  }
  function read(g, n) {
    const at = (x, y) => g[y * n + x], v = (n - 17) / 4;
    let a = 0, b = 0;
    for (let i = 0; i <= 5; i++) a |= at(8, i) << i;
    a |= at(8, 7) << 6; a |= at(8, 8) << 7; a |= at(7, 8) << 8;
    for (let i = 9; i < 15; i++) a |= at(14 - i, 8) << i;
    for (let i = 0; i < 8; i++) b |= at(n - 1 - i, 8) << i;
    for (let i = 8; i < 15; i++) b |= at(8, n - 15 + i) << i;
    let best = 9, f = 0;
    FORMATS.forEach((x, i) => { const d = Math.min(bits(x ^ a), bits(x ^ b)); if (d < best) { best = d; f = i; } });
    if (best > 3) return null;
    const level = [1, 0, 3, 2][f >> 3], mask = MASK[f & 7];

    // Everything that isn't data
    const fn = new Uint8Array(n * n), box = (x, y, w, h) => { for (let j = Math.max(0, y); j < Math.min(n, y + h); j++) for (let i = Math.max(0, x); i < Math.min(n, x + w); i++) fn[j * n + i] = 1; };
    box(0, 0, 9, 9); box(n - 8, 0, 8, 9); box(0, n - 8, 9, 8); box(6, 0, 1, n); box(0, 6, n, 1);
    if (v > 1) {
      const c = Math.floor(v / 7) + 2, st = v === 32 ? 26 : Math.ceil((v * 4 + 4) / (c * 2 - 2)) * 2, pos = [6];
      for (let i = 0, p = n - 7; i < c - 1; i++, p -= st) pos.splice(1, 0, p);
      pos.forEach((y, i) => pos.forEach((x, j) => { if (!((!i && !j) || (!i && j === c - 1) || (i === c - 1 && !j))) box(x - 2, y - 2, 5, 5); }));
    }
    if (v > 6) { box(n - 11, 0, 3, 6); box(0, n - 11, 6, 3); }

    const raw = [];
    let cur = 0, k = 0;
    for (let r = n - 1; r >= 1; r -= 2) {
      if (r === 6) r = 5;
      for (let i = 0; i < n; i++) for (let j = 0; j < 2; j++) {
        const x = r - j, y = ((r + 1) & 2) === 0 ? n - 1 - i : i;
        if (fn[y * n + x]) continue;
        cur = (cur << 1) | (at(x, y) ^ (mask(x, y) === 0 ? 1 : 0));
        if (++k === 8) { raw.push(cur); cur = 0; k = 0; }
      }
    }
    // Put the blocks back together, repair each one
    const nb = BLOCKS[level][v - 1], ec = ECC[level][v - 1], total = raw.length, short = nb - total % nb, len = Math.floor(total / nb);
    const blocks = Array.from({ length: nb }, () => []);
    let p = 0;
    for (let i = 0; i <= len - ec; i++) for (let j = 0; j < nb; j++) if (i < len - ec || j >= short) blocks[j].push(raw[p++]);
    for (let i = 0; i < ec; i++) for (let j = 0; j < nb; j++) blocks[j].push(raw[p++]);
    const data = [];
    for (const bl of blocks) { if (!repair(bl, ec)) return null; for (let i = 0; i < bl.length - ec; i++) data.push(bl[i]); }
    return text(data, v);
  }

  // Reed-Solomon over GF(256)
  const EXP = new Uint8Array(512), LOG = new Uint8Array(256);
  for (let i = 0, x = 1; i < 255; i++) { EXP[i] = EXP[i + 255] = x; LOG[x] = i; x = x << 1 ^ (x > 127 ? 0x11d : 0); }
  const mul = (a, b) => (a && b ? EXP[LOG[a] + LOG[b]] : 0), inv = a => EXP[255 - LOG[a]];
  function repair(m, ec) {
    const n = m.length, S = [];
    let bad = false;
    for (let i = 0; i < ec; i++) { let s = 0; for (let j = 0; j < n; j++) s = mul(s, EXP[i]) ^ m[j]; S.push(s); if (s) bad = true; }
    if (!bad) return true;
    let C = [1], B = [1], L = 0, sh = 1, d0 = 1; // Berlekamp-Massey. C[0] is the constant term
    for (let i = 0; i < ec; i++) {
      let d = S[i];
      for (let j = 1; j <= L; j++) d ^= mul(C[j] || 0, S[i - j]);
      if (!d) { sh++; continue; }
      const T = C.slice(), k = mul(d, inv(d0));
      for (let j = 0; j < B.length; j++) C[j + sh] = (C[j + sh] || 0) ^ mul(k, B[j]);
      for (let j = 0; j < C.length; j++) C[j] = C[j] || 0;
      if (2 * L <= i) { L = i + 1 - L; B = T; d0 = d; sh = 1; } else sh++;
    }
    if (L > ec / 2) return false;
    const spots = [];
    for (let j = 0; j < n; j++) { let s = 0; const x = 255 - (n - 1 - j) % 255; for (let i = 0; i < C.length; i++) s ^= mul(C[i], EXP[(x * i) % 255]); if (!s) spots.push(j); }
    if (spots.length !== L) return false;
    const O = []; // error values, the way Forney does it
    for (let i = 0; i < ec; i++) { let s = 0; for (let j = 0; j <= i && j < C.length; j++) s ^= mul(C[j], S[i - j]); O.push(s); }
    for (const j of spots) {
      const e = (n - 1 - j) % 255, xi = 255 - e;
      let num = 0, den = 0;
      for (let i = 0; i < L; i++) num ^= mul(O[i], EXP[(xi * i) % 255]);
      for (let i = 1; i < C.length; i += 2) den ^= mul(C[i], EXP[(xi * (i - 1)) % 255]);
      if (!den) return false;
      m[j] ^= mul(mul(num, inv(den)), EXP[e]);
    }
    for (let i = 0; i < ec; i++) { let s = 0; for (let j = 0; j < n; j++) s = mul(s, EXP[i]) ^ m[j]; if (s) return false; }
    return true;
  }

  const ALNUM = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:';
  function text(d, v) {
    let p = 0, out = '';
    const left = () => d.length * 8 - p, get = n => { let x = 0; for (let i = 0; i < n; i++, p++) x = x * 2 + ((d[p >> 3] >> (7 - (p & 7))) & 1); return x; };
    const size = v < 10 ? 0 : v < 27 ? 1 : 2, bytes = [];
    const flush = () => { if (bytes.length) { out += new TextDecoder().decode(new Uint8Array(bytes)); bytes.length = 0; } };
    while (left() >= 4) {
      const mode = get(4);
      if (!mode) break;
      if (mode === 4) { const n = get([8, 16, 16][size]); if (left() < n * 8) return null; for (let i = 0; i < n; i++) bytes.push(get(8)); continue; }
      flush();
      if (mode === 1) {
        let n = get([10, 12, 14][size]);
        if (left() < Math.floor(n * 10 / 3)) return null;
        for (; n >= 3; n -= 3) out += String(get(10)).padStart(3, '0');
        if (n === 2) out += String(get(7)).padStart(2, '0'); else if (n === 1) out += get(4);
      } else if (mode === 2) {
        let n = get([9, 11, 13][size]);
        if (left() < Math.floor(n * 5.5)) return null;
        for (; n >= 2; n -= 2) { const x = get(11); out += (ALNUM[Math.floor(x / 45)] || '') + ALNUM[x % 45]; }
        if (n) out += ALNUM[get(6)] || '';
      } else if (mode === 7) { const a = get(8); if (a & 128) get(a & 64 ? 16 : 8); } else return null; // 7: names an alphabet. The rest never holds a link
    }
    flush();
    return out;
  }

  // ------------------------------------------------------------- all of it
  function readAll(g, w, h, limit = 160) {
    until = performance.now() + limit;
    const b = binarize(g, w, h);
    for (const flip of [0, 1]) { // light on dark works too
      if (flip) for (let i = 0; i < b.length; i++) b[i] ^= 1;
      const f = finders(b, w, h);
      if (f.length < 3) continue;
      for (const t of triples(f)) { const s = tryTriple(b, w, h, t); if (s) return s; }
    }
    return null;
  }
  root.BeamQR = { read: readAll, _: { decode, binarize, finders, triples } };
})(typeof window === 'undefined' ? globalThis : window);
