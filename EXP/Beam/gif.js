/* ==========================================================================
   Beam · moving reactions
   A reaction travels to everyone in the room, so it has to stay small.
   Small GIFs are used exactly as they are. Bigger ones are read here, made
   smaller (size, frames, colours) and written again as a GIF.
   Animated WebP and PNG pictures work too, where the browser can read them.
   ========================================================================== */
'use strict';
window.BeamGif = (function () {
  const MAX = 138000;   // characters of the finished picture (everyone's limit is 140000)
  const SIDE = 128;     // longest side at most, in pixels
  const LONGEST = 6000; // a reaction is on screen for about three seconds
  const FPS = 15;

  // ------------------------------------------------------------- reading a GIF
  function open(b) {
    if (b.length < 14 || b[0] !== 71 || b[1] !== 73 || b[2] !== 70) return null; // "GIF"
    const u16 = i => b[i] | b[i + 1] << 8, w = u16(6), h = u16(8), frames = [];
    let p = 13, common = null, g = { delay: 100, dispose: 0, clear: -1 };
    if (b[10] & 128) { const n = 3 * (2 << (b[10] & 7)); common = b.subarray(p, p + n); p += n; }
    const skip = () => { while (p < b.length && b[p]) p += b[p] + 1; p++; };
    while (p < b.length) {
      const c = b[p++];
      if (c === 0x21) {
        if (b[p] === 0xf9 && b[p + 1] === 4) {
          const f = b[p + 2], d = u16(p + 3);
          g = { delay: d < 2 ? 100 : d * 10, dispose: f >> 2 & 7, clear: f & 1 ? b[p + 5] : -1 }; // browsers do the same with a missing delay
        }
        p++; skip();
      } else if (c === 0x2c) {
        const f = Object.assign({ x: u16(p), y: u16(p + 2), w: u16(p + 4), h: u16(p + 6), pal: common, lace: !!(b[p + 8] & 64) }, g), own = b[p + 8];
        p += 9;
        if (own & 128) { const n = 3 * (2 << (own & 7)); f.pal = b.subarray(p, p + n); p += n; }
        f.at = p; p++; skip();
        if (f.pal && f.w && f.h) frames.push(f);
        g = { delay: 100, dispose: 0, clear: -1 };
      } else break; // the end, or something broken: use what's there
    }
    return w && h && frames.length ? { w, h, frames } : null;
  }

  /** The colour numbers of one frame */
  function unpack(b, f) {
    const out = new Uint8Array(f.w * f.h), min = b[f.at], clear = 1 << min, end = clear + 1;
    const before = new Uint16Array(4096), last = new Uint8Array(4096), stack = new Uint8Array(4097);
    let p = f.at + 1, left = b[p++] || 0, bits = 0, n = 0, size = min + 1, next = end + 1, old = -1, first = 0, o = 0;
    if (min < 1 || min > 11) return out;
    for (let i = 0; i < clear; i++) last[i] = i;
    while (o < out.length) {
      while (n < size) {
        if (!left) { left = b[p++] || 0; if (!left) return out; }
        if (p >= b.length) return out;
        bits |= b[p++] << n; n += 8; left--;
      }
      let c = bits & (1 << size) - 1;
      bits >>>= size; n -= size;
      if (c === clear) { size = min + 1; next = end + 1; old = -1; continue; }
      if (c === end) break;
      let s = 0;
      const now = c;
      if (old < 0) { if (c >= clear) break; first = c; stack[s++] = c; } else {
        if (c > next) break;
        if (c === next) { stack[s++] = first; c = old; }
        while (c >= clear) { stack[s++] = last[c]; c = before[c]; }
        first = last[c]; stack[s++] = first;
        if (next < 4096) { before[next] = old; last[next] = first; if (++next === 1 << size && size < 12) size++; }
      }
      old = now;
      while (s && o < out.length) out[o++] = stack[--s];
    }
    if (!f.lace) return out;
    const rows = new Uint8Array(out.length);
    let y = 0;
    [[0, 8], [4, 8], [2, 4], [1, 2]].forEach(([from, step]) => { for (let r = from; r < f.h; r += step) rows.set(out.subarray(y * f.w, ++y * f.w), r * f.w); });
    return rows;
  }

  const canvas = (doc, w, h) => { const c = doc.createElement('canvas'); c.width = w; c.height = h; return { c, g: c.getContext('2d', { willReadFrequently: true }) }; };
  const breathe = () => new Promise(r => setTimeout(r));
  const fit = (w, h, side) => { const k = Math.min(1, side / Math.max(w, h)); return [Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k))]; };

  /** Calls draw(paint) for each picture that is shown, evenly spread over the time we keep. Returns { ms, n, cut } */
  function plan(delays) {
    const all = delays.reduce((a, d) => a + d, 0), ms = Math.min(all, LONGEST);
    let n = 0, t = 0;
    while (n < delays.length && t < ms) t += delays[n++]; // frames within the time we keep
    return { ms, cut: all > LONGEST + 400, n: Math.max(1, Math.min(n, Math.round(ms / 1000 * FPS))) };
  }
  /** Which source frame is showing at each of the n moments */
  function pickAt(delays, ms, n) {
    const out = [];
    let i = 0, end = delays[0];
    for (let k = 0; k < n; k++) { const t = (k + 0.001) * ms / n; while (t >= end && i < delays.length - 1) end += delays[++i]; out.push(i); }
    return out;
  }

  async function fromGif(b, gif, doc) {
    const { w, h, frames } = gif, delays = frames.map(f => f.delay), t = plan(delays), wanted = pickAt(delays, t.ms, t.n), [sw, sh] = fit(w, h, SIDE);
    const big = canvas(doc, w, h), small = canvas(doc, sw, sh), full = new ImageData(w, h), px = full.data, pics = [];
    small.g.imageSmoothingQuality = 'high';
    for (let i = 0; i <= wanted[wanted.length - 1]; i++) {
      const f = frames[i], ids = unpack(b, f), keep = f.dispose === 3 ? px.slice() : null;
      for (let y = 0; y < f.h && y + f.y < h; y++) for (let x = 0, o = y * f.w, q = ((y + f.y) * w + f.x) * 4; x < f.w && x + f.x < w; x++, o++, q += 4) {
        const c = ids[o];
        if (c === f.clear) continue;
        px[q] = f.pal[c * 3]; px[q + 1] = f.pal[c * 3 + 1]; px[q + 2] = f.pal[c * 3 + 2]; px[q + 3] = 255;
      }
      const times = wanted.filter(x => x === i).length;
      if (times) {
        big.g.putImageData(full, 0, 0);
        small.g.clearRect(0, 0, sw, sh);
        small.g.drawImage(big.c, 0, 0, sw, sh);
        const pic = small.g.getImageData(0, 0, sw, sh).data;
        for (let k = 0; k < times; k++) pics.push(pic);
      }
      if (keep) px.set(keep);
      else if (f.dispose === 2) for (let y = f.y; y < Math.min(h, f.y + f.h); y++) px.fill(0, (y * w + f.x) * 4, (y * w + Math.min(w, f.x + f.w)) * 4);
      if (i % 8 === 7) await breathe();
    }
    return { w: sw, h: sh, pics, ms: t.ms, cut: t.cut };
  }

  /** Anything else that moves: animated WebP or PNG */
  async function fromOther(buf, type, doc) {
    if (typeof ImageDecoder !== 'function' || !(await ImageDecoder.isTypeSupported(type))) return null;
    const d = new ImageDecoder({ data: buf, type });
    try {
      await d.tracks.ready;
      await d.completed;
      const tr = d.tracks.selectedTrack;
      if (!tr || tr.frameCount < 2) return null;
      const delays = [], shots = [];
      let small = null, size = null, sum = 0;
      for (let i = 0; i < Math.min(tr.frameCount, 400) && sum < LONGEST; i++) {
        const { image } = await d.decode({ frameIndex: i });
        if (!small) { size = fit(image.displayWidth, image.displayHeight, SIDE); small = canvas(doc, ...size); small.g.imageSmoothingQuality = 'high'; }
        small.g.clearRect(0, 0, ...size);
        small.g.drawImage(image, 0, 0, ...size);
        delays.push(Math.max(20, (image.duration || 100000) / 1000)); sum += delays[i];
        shots.push(small.g.getImageData(0, 0, ...size).data);
        image.close();
      }
      const t = plan(delays);
      return { w: size[0], h: size[1], pics: pickAt(delays, t.ms, t.n).map(i => shots[i]), ms: t.ms, cut: tr.frameCount > shots.length };
    } finally { d.close(); }
  }

  // ------------------------------------------------------------- writing one
  /** The best few colours for all pictures together: split the fullest box again and again */
  function palette(pics, most) {
    const n = new Uint32Array(32768), r = new Float64Array(32768), g = new Float64Array(32768), b = new Float64Array(32768);
    const step = Math.max(1, Math.floor(pics.length / 24));
    for (let k = 0; k < pics.length; k += step) for (let d = pics[k], i = 0; i < d.length; i += 4) {
      if (d[i + 3] < 128) continue;
      const c = d[i] >> 3 << 10 | d[i + 1] >> 3 << 5 | d[i + 2] >> 3;
      n[c]++; r[c] += d[i]; g[c] += d[i + 1]; b[c] += d[i + 2];
    }
    const cells = [];
    for (let c = 0; c < 32768; c++) if (n[c]) cells.push({ n: n[c], v: [r[c] / n[c], g[c] / n[c], b[c] / n[c]] });
    if (!cells.length) return [[0, 0, 0]];
    const box = l => {
      let ch = 0, wide = -1, sum = 0;
      for (let k = 0; k < 3; k++) { let lo = 255, hi = 0; l.forEach(c => { if (c.v[k] < lo) lo = c.v[k]; if (c.v[k] > hi) hi = c.v[k]; }); const s = (hi - lo) * [0.9, 1.2, 0.7][k]; if (s > wide) { wide = s; ch = k; } }
      l.forEach(c => { sum += c.n; });
      return { l, ch, sum, score: l.length > 1 ? wide * Math.pow(sum, 0.35) : -1 };
    };
    const all = [box(cells)];
    while (all.length < most) {
      let at = 0;
      all.forEach((x, i) => { if (x.score > all[at].score) at = i; });
      const x = all[at];
      if (x.score <= 0) break;
      x.l.sort((p, q) => p.v[x.ch] - q.v[x.ch]);
      let half = 0, i = 0;
      while (i < x.l.length - 1 && half + x.l[i].n / 2 < x.sum / 2) half += x.l[i++].n;
      i = Math.max(1, Math.min(x.l.length - 1, i));
      all.splice(at, 1, box(x.l.slice(0, i)), box(x.l.slice(i)));
    }
    return all.map(x => [0, 1, 2].map(k => Math.round(x.l.reduce((a, c) => a + c.v[k] * c.n, 0) / x.sum)));
  }

  function pack(ids, min, out) {
    const clear = 1 << min, end = clear + 1, dict = new Int32Array(1 << 14), code = new Uint16Array(1 << 14);
    let block = [], bits = 0, n = 0, size = min + 1, next = end + 1;
    const flush = () => { if (block.length) { out.push(block.length, ...block); block = []; } };
    const put = c => { bits |= c << n; n += size; while (n >= 8) { block.push(bits & 255); bits >>>= 8; n -= 8; if (block.length === 255) flush(); } };
    out.push(min);
    dict.fill(-1); put(clear);
    let cur = ids[0];
    for (let i = 1; i < ids.length; i++) {
      const k = cur << 8 | ids[i];
      let s = (k * 40503 >>> 4) & 16383;
      while (dict[s] !== -1 && dict[s] !== k) s = s + 1 & 16383;
      if (dict[s] === k) { cur = code[s]; continue; }
      put(cur);
      if (next < 4096) { dict[s] = k; code[s] = next; if (next++ === 1 << size) size++; } else { put(clear); dict.fill(-1); size = min + 1; next = end + 1; }
      cur = ids[i];
    }
    put(cur); put(end);
    if (n > 0) block.push(bits & 255);
    flush(); out.push(0);
  }

  function write(w, h, pics, ms, colours) {
    const pal = palette(pics, colours), clear = pal.length, min = Math.max(2, Math.ceil(Math.log2(pal.length + 1))), near = new Int16Array(32768).fill(-1);
    const nearest = (r, g, b) => {
      const c = r >> 3 << 10 | g >> 3 << 5 | b >> 3;
      if (near[c] < 0) { let best = 1e9; pal.forEach((p, i) => { const e = (p[0] - r) ** 2 * 0.9 + (p[1] - g) ** 2 * 1.3 + (p[2] - b) ** 2 * 0.6; if (e < best) { best = e; near[c] = i; } }); }
      return near[c];
    };
    const see = pics.some(d => { for (let i = 3; i < d.length; i += 4) if (d[i] < 128) return true; return false; }); // has see-through parts
    const u16 = v => [v & 255, v >> 8], out = [71, 73, 70, 56, 57, 97, ...u16(w), ...u16(h), 0x80 | 7 << 4 | min - 1, 0, 0];
    for (let i = 0; i < 1 << min; i++) out.push(...(pal[i] || [0, 0, 0]));
    out.push(0x21, 0xff, 11, ...Array.from('NETSCAPE2.0', c => c.charCodeAt(0)), 3, 1, 0, 0, 0); // plays forever
    const shown = new Int16Array(w * h).fill(-1), chunks = [];
    let done = 0;
    pics.forEach((d, k) => {
      const ids = new Uint8Array(w * h);
      let x0 = w, x1 = -1, y0 = h, y1 = -1;
      for (let i = 0, q = 0; i < ids.length; i++, q += 4) {
        let v = clear;
        if (d[q + 3] >= 128) {
          const o = see ? -1 : shown[i], p = o >= 0 ? pal[o] : null;
          // Nearly the same as what's already there: leave it alone. That's what keeps the file small
          if (!p || Math.abs(p[0] - d[q]) + Math.abs(p[1] - d[q + 1]) + Math.abs(p[2] - d[q + 2]) > 34) v = shown[i] = nearest(d[q], d[q + 1], d[q + 2]);
        }
        ids[i] = v;
        if (v !== clear) { const x = i % w, y = (i - x) / w; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; }
      }
      if (x1 < 0) { x0 = x1 = y0 = y1 = 0; }
      const fw = x1 - x0 + 1, fh = y1 - y0 + 1, cut = new Uint8Array(fw * fh), end = Math.round((k + 1) * ms / pics.length / 10), f = [];
      for (let y = 0; y < fh; y++) cut.set(ids.subarray((y + y0) * w + x0, (y + y0) * w + x1 + 1), y * fw);
      f.push(0x21, 0xf9, 4, (see ? 2 : 1) << 2 | 1, ...u16(Math.max(2, end - done)), clear, 0, 0x2c, ...u16(x0), ...u16(y0), ...u16(fw), ...u16(fh), 0);
      done = end;
      pack(cut, min, f);
      chunks.push(f);
    });
    const n = out.length + chunks.reduce((a, f) => a + f.length, 0) + 1, file = new Uint8Array(n);
    let o = 0;
    [out, ...chunks, [0x3b]].forEach(l => { file.set(l, o); o += l.length; });
    return file;
  }
  function text(bytes, type) {
    let s = '';
    for (let i = 0; i < bytes.length; i += 8190) s += btoa(String.fromCharCode.apply(null, bytes.subarray(i, i + 8190))); // 8190 is a multiple of 3
    return `data:${type};base64,` + s;
  }

  /** Smaller and smaller until it fits */
  async function shrink(m, doc) {
    const from = canvas(doc, m.w, m.h), top = Math.max(m.w, m.h);
    let side = top, n = m.pics.length, colours = 160;
    for (let tries = 0; tries < 9; tries++) {
      const [w, h] = fit(m.w, m.h, side), to = canvas(doc, w, h), idx = Array.from({ length: n }, (_, i) => Math.floor(i * m.pics.length / n)), seen = new Map();
      to.g.imageSmoothingQuality = 'high';
      const pics = side === top && n === m.pics.length ? m.pics : idx.map(i => {
        if (!seen.has(i)) {
          from.g.putImageData(new ImageData(new Uint8ClampedArray(m.pics[i]), m.w, m.h), 0, 0);
          to.g.clearRect(0, 0, w, h); to.g.drawImage(from.c, 0, 0, w, h);
          seen.set(i, to.g.getImageData(0, 0, w, h).data);
        }
        return seen.get(i);
      });
      const url = text(write(w, h, pics, m.ms, colours), 'image/gif');
      if (url.length <= MAX) return url;
      const k = Math.min(0.92, MAX / url.length * 0.96), least = Math.max(6, Math.ceil(m.ms / 1000 * 6)); // 6 pictures a second still looks like moving
      const fewer = Math.max(Math.min(n, least), Math.round(n * Math.pow(k, 0.4)));
      side = Math.max(44, Math.floor(side * Math.sqrt(k * n / fewer)));
      n = side === 44 ? Math.max(4, Math.round(fewer * 0.7)) : fewer;
      colours = tries ? 64 : 112;
      await breathe();
    }
    return '';
  }

  /** A moving picture → { url, cut }, or null when it doesn't move */
  async function make(file, doc = document) {
    if (!/^image\/(gif|webp|png|apng)$/.test(file.type)) return null;
    if (file.size > 40e6) { if (file.type === 'image/gif') throw new Error('That GIF is too big. Try one under 40 MB'); return null; }
    const buf = await file.arrayBuffer(), b = new Uint8Array(buf), type = file.type === 'image/apng' ? 'image/png' : file.type, gif = type === 'image/gif' ? open(b) : null;
    if (type === 'image/gif' && (!gif || gif.frames.length < 2)) return null;
    if (gif && gif.w * gif.h > 16e6) throw new Error('That GIF is too big');
    const small = b.length * 4 / 3 + 40 < MAX;
    if (gif && small && gif.w * gif.h <= 1e6) return { url: text(b, type), cut: false };
    const m = gif ? await fromGif(b, gif, doc) : await fromOther(buf, type, doc).catch(() => null);
    if (!m) return null;
    if (!gif && small) return { url: text(b, type), cut: false };
    const url = await shrink(m, doc);
    if (!url) throw new Error('That picture is too detailed');
    return { url, cut: m.cut };
  }

  return { make, _: { open, unpack, write, text } };
})();
