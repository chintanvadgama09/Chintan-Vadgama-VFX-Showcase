/* ==========================================================================
   Beam · snapshots and instant clips
   Buffer   keeps the last half minute in memory and saves it on request
   Shelf    the little card that slides in with Share / Save
   Everything stays on this device. Voices are never recorded.

   Browsers record MP4 as a run of short fragments. Players on phones and in
   chat apps often refuse those, and a buffer has to be cut at the front anyway,
   so remux() rebuilds the fragments it needs into one ordinary MP4. Frames are
   copied as they are: nothing is encoded twice.
   ========================================================================== */
'use strict';
window.BeamClips = (function () {
  const { svg, haptic } = window.BeamSocial;
  const h = (tag, cls, text) => {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  };

  // ------------------------------------------------------------- reading MP4
  const u32 = (b, i) => ((b[i] << 24) | (b[i + 1] << 16) | (b[i + 2] << 8) | b[i + 3]) >>> 0;
  const u64 = (b, i) => u32(b, i) * 4294967296 + u32(b, i + 4);
  const name4 = (b, i) => String.fromCharCode(b[i], b[i + 1], b[i + 2], b[i + 3]);
  function* boxes(b, from, to) {
    let i = from;
    while (i + 8 <= to) {
      let size = u32(b, i), head = 8;
      if (size === 1) { size = u64(b, i + 8); head = 16; } else if (size === 0) size = to - i;
      if (size < head || i + size > to) return;
      yield { type: name4(b, i + 4), at: i, body: i + head, end: i + size };
      i += size;
    }
  }
  function child(b, box, type) { for (const c of boxes(b, box.body, box.end)) if (c.type === type) return c; return null; }
  function path(b, box, ...types) { for (const t of types) { box = box && child(b, box, t); } return box; }
  const copy = (b, box) => b.slice(box.at, box.end);

  function readMoov(b) {
    const moov = boxes(b, 0, b.length).next().value, tracks = {};
    for (const t of boxes(b, moov.body, moov.end)) {
      if (t.type !== 'trak') continue;
      const tkhd = child(b, t, 'tkhd'), mdhd = path(b, t, 'mdia', 'mdhd'), hdlr = path(b, t, 'mdia', 'hdlr');
      const minf = path(b, t, 'mdia', 'minf'), stbl = child(b, minf, 'stbl');
      const id = b[tkhd.body] === 1 ? u32(b, tkhd.body + 20) : u32(b, tkhd.body + 12);
      const kind = name4(b, hdlr.body + 8) === 'vide' ? 'video' : 'audio';
      tracks[id] = {
        id, kind, scale: b[mdhd.body] === 1 ? u32(b, mdhd.body + 20) : u32(b, mdhd.body + 12),
        tkhd: copy(b, tkhd), hdlr: copy(b, hdlr), mhd: copy(b, child(b, minf, kind === 'video' ? 'vmhd' : 'smhd')),
        dinf: copy(b, child(b, minf, 'dinf')), stsd: copy(b, child(b, stbl, 'stsd')), dur: 0, size: 0, flags: 0
      };
    }
    const mvex = child(b, moov, 'mvex');
    if (mvex) for (const x of boxes(b, mvex.body, mvex.end)) {
      const t = x.type === 'trex' && tracks[u32(b, x.body + 4)];
      if (t) { t.dur = u32(b, x.body + 12); t.size = u32(b, x.body + 16); t.flags = u32(b, x.body + 20); }
    }
    return tracks;
  }

  // One moof + mdat → a list of frames with their times
  function readFragment(moof, mdat, moofPos, mdatPos, tracks) {
    const out = [], root = boxes(moof, 0, moof.length).next().value;
    for (const traf of boxes(moof, root.body, root.end)) {
      if (traf.type !== 'traf') continue;
      const tf = child(moof, traf, 'tfhd'), fl = u32(moof, tf.body) & 0xffffff, tr = tracks[u32(moof, tf.body + 4)];
      if (!tr) continue;
      let i = tf.body + 8, base = moofPos, dur = tr.dur, size = tr.size, flags = tr.flags;
      if (fl & 0x1) { base = u64(moof, i); i += 8; }
      if (fl & 0x2) i += 4;
      if (fl & 0x8) { dur = u32(moof, i); i += 4; }
      if (fl & 0x10) { size = u32(moof, i); i += 4; }
      if (fl & 0x20) { flags = u32(moof, i); i += 4; }
      const td = child(moof, traf, 'tfdt');
      let dts = td ? (moof[td.body] === 1 ? u64(moof, td.body + 4) : u32(moof, td.body + 4)) : 0, pos = 0;
      for (const run of boxes(moof, traf.body, traf.end)) {
        if (run.type !== 'trun') continue;
        const rf = u32(moof, run.body) & 0xffffff, n = u32(moof, run.body + 4);
        let j = run.body + 8, firstFlags = null;
        if (rf & 0x1) { pos = base + (u32(moof, j) | 0); j += 4; }
        if (rf & 0x4) { firstFlags = u32(moof, j); j += 4; }
        for (let k = 0; k < n; k++) {
          let d = dur, s = size, f = k === 0 && firstFlags != null ? firstFlags : flags, c = 0;
          if (rf & 0x100) { d = u32(moof, j); j += 4; }
          if (rf & 0x200) { s = u32(moof, j); j += 4; }
          if (rf & 0x400) { f = u32(moof, j); j += 4; }
          if (rf & 0x800) { c = u32(moof, j) | 0; j += 4; }
          const at = pos - mdatPos;
          if (at < 0 || at + s > mdat.length) throw new Error('fragment out of range');
          out.push({ track: tr.id, dts, dur: d, cto: c, key: !(f & 0x10000), data: mdat.subarray(at, at + s) });
          pos += s; dts += d;
        }
      }
    }
    return out;
  }

  // ------------------------------------------------------------- writing MP4
  const be32 = n => [(n >>> 24) & 255, (n >>> 16) & 255, (n >>> 8) & 255, n & 255];
  function join(parts) {
    const all = new Uint8Array(parts.reduce((n, p) => n + p.length, 0));
    let i = 0;
    parts.forEach(p => { all.set(p, i); i += p.length; });
    return all;
  }
  const box = (type, ...parts) => {
    const n = parts.reduce((s, p) => s + p.length, 8);
    return join([be32(n), Array.from(type, c => c.charCodeAt(0)), ...parts]);
  };
  const words = list => { const b = new Uint8Array(list.length * 4), v = new DataView(b.buffer); list.forEach((n, i) => v.setUint32(i * 4, n)); return b; };
  const table = (type, rows, entry) => box(type, words([0, rows.length / (entry || 1)]), words(rows));
  function runs(values) { // [3,3,3,5] → [3,3, 1,5]
    const out = [];
    values.forEach(v => { if (out.length && out[out.length - 1] === v) out[out.length - 2]++; else out.push(1, v); });
    return out;
  }

  function remux(tracks, frames) {
    const list = Object.values(tracks).map(t => ({ t, f: frames.filter(x => x.track === t.id) })).filter(x => x.f.length);
    const secs = x => x.f.reduce((n, f) => n + f.dur, 0) / x.t.scale;
    // One chunk per track per second, so players never have to seek far
    const chunks = [];
    list.forEach(x => {
      let start = 0, t0 = x.f[0].dts;
      x.chunks = [];
      const cut = end => { const c = { x, f: x.f.slice(start, end), at: (x.f[start].dts - x.f[0].dts) / x.t.scale, off: 0 }; x.chunks.push(c); chunks.push(c); start = end; };
      x.f.forEach((f, i) => { if (i > start && f.dts - t0 >= x.t.scale) { cut(i); t0 = f.dts; } });
      cut(x.f.length);
    });
    chunks.sort((a, b) => a.at - b.at || (a.x.t.kind === 'video' ? -1 : 1));

    const MS = 1000, total = Math.max(...list.map(secs));
    const identity = [0x10000, 0, 0, 0, 0x10000, 0, 0, 0, 0x40000000];
    const build = () => {
      const traks = list.map(x => {
        const { t, f } = x, dur = f.reduce((n, s) => n + s.dur, 0);
        const tkhd = t.tkhd.slice();
        tkhd.set(be32(Math.round(secs(x) * MS)), tkhd[8] === 1 ? 40 : 28); // same place for our lengths: v1 keeps its high word at 0
        const stsc = [];
        x.chunks.forEach((c, i) => { if (!stsc.length || stsc[stsc.length - 2] !== c.f.length) stsc.push(i + 1, c.f.length, 1); });
        const stbl = [t.stsd, table('stts', runs(f.map(s => s.dur)), 2), table('stsc', stsc, 3), box('stsz', words([0, 0, f.length]), words(f.map(s => s.data.length))), table('stco', x.chunks.map(c => c.off))];
        if (f.some(s => s.cto)) { const c = runs(f.map(s => s.cto)); stbl.splice(2, 0, box('ctts', words([0x01000000, c.length / 2]), words(c.map(n => n >>> 0)))); }
        if (t.kind === 'video') stbl.push(table('stss', f.map((s, i) => (s.key ? i + 1 : 0)).filter(Boolean)));
        return box('trak', tkhd, box('mdia', box('mdhd', words([0, 0, 0, t.scale, dur, 0x55c40000])), t.hdlr, box('minf', t.mhd, t.dinf, box('stbl', ...stbl))));
      });
      return box('moov', box('mvhd', words([0, 0, 0, MS, Math.round(total * MS), 0x10000, 0x01000000, 0, 0, ...identity, 0, 0, 0, 0, 0, 0, Math.max(...list.map(x => x.t.id)) + 1])), ...traks);
    };
    const ftyp = box('ftyp', [105, 115, 111, 109], words([512]), Array.from('isomiso2avc1mp41', c => c.charCodeAt(0)));
    let off = ftyp.length + build().length + 8;
    chunks.forEach(c => { c.off = off; c.f.forEach(s => { off += s.data.length; }); });
    const data = [];
    chunks.forEach(c => c.f.forEach(s => data.push(s.data)));
    const size = data.reduce((n, d) => n + d.length, 8);
    return new Blob([ftyp, build(), new Uint8Array([...be32(size), 109, 100, 97, 116]), ...data], { type: 'video/mp4' });
  }

  // Feeds on whatever the recorder hands over and keeps the newest `keep` seconds of it
  function Mp4Ring(keep) {
    let pend = new Uint8Array(0), pos = 0, tracks = null, moof = null, frags = [];
    const sec = f => f.dts / tracks[f.track].scale;
    const isVid = f => tracks[f.track].kind === 'video';
    return {
      get length() { return frags.length ? frags[frags.length - 1].end - frags[0].start : 0; },
      feed(bytes) {
        pend = pend.length ? join([pend, bytes]) : bytes;
        let i = 0;
        while (i + 8 <= pend.length) {
          let size = u32(pend, i), head = 8;
          if (size === 1) { if (i + 16 > pend.length) break; size = u64(pend, i + 8); head = 16; }
          if (size < head) throw new Error('open-ended box');
          if (i + size > pend.length) break;
          const type = name4(pend, i + 4), b = pend.slice(i, i + size);
          if (type === 'moov') tracks = readMoov(b);
          else if (type === 'moof') moof = { b, pos: pos + i };
          else if (type === 'mdat' && moof && tracks) {
            const f = readFragment(moof.b, b, moof.pos, pos + i, tracks), v = f.filter(isVid);
            moof = null;
            if (f.length) {
              const t = (v.length ? v : f).map(sec), z = (v.length ? v : f).slice(-1)[0];
              frags.push({ f, start: Math.min(...t), end: sec(z) + z.dur / tracks[z.track].scale });
            }
          }
          i += size;
        }
        pos += i;
        pend = pend.slice(i);
        while (frags.length > 2 && frags[frags.length - 1].end - frags[1].start > keep + 3) frags.shift();
      },
      /** The last `secs` seconds as an ordinary MP4 (starts on the nearest key frame before that) */
      cut(secs) {
        const all = [].concat(...frags.map(x => x.f));
        const vids = all.filter(isVid);
        if (!vids.length) return null;
        const want = frags[frags.length - 1].end - secs;
        const keys = vids.filter(f => f.key);
        if (!keys.length) return null;
        const from = keys.filter(f => sec(f) <= want + 0.05).pop() || keys[0], t0 = sec(from);
        const use = all.filter(f => (isVid(f) ? f.dts >= from.dts : sec(f) >= t0 - 0.012));
        return remux(tracks, use);
      }
    };
  }

  // Browsers that can't record MP4: two overlapping recordings, so one always reaches back far enough
  function WebmPair(stream, type, bits, keep) {
    let recs = [], timer = null;
    const begin = () => {
      const x = { parts: [], t0: performance.now(), r: new MediaRecorder(stream, { mimeType: type, videoBitsPerSecond: bits }) };
      x.r.ondataavailable = e => { if (e.data.size) x.parts.push(e.data); };
      x.r.start(1000);
      recs.push(x);
      if (recs.length > 2) { const o = recs.shift(); try { o.r.stop(); } catch (e) { /* noop */ } }
    };
    begin();
    timer = setInterval(begin, keep * 1000);
    return {
      get length() { return recs.length ? (performance.now() - recs[0].t0) / 1000 : 0; },
      async cut() {
        const x = recs[0];
        await new Promise(res => { x.r.addEventListener('dataavailable', res, { once: true }); x.r.requestData(); setTimeout(res, 800); });
        return new Blob(x.parts, { type: 'video/webm' });
      },
      stop() { clearInterval(timer); recs.forEach(x => { try { x.r.stop(); } catch (e) { /* noop */ } }); recs = []; }
    };
  }

  /* o: stream() → MediaStream or null, size() → a text that changes with the picture's size, onState() */
  function Buffer(o) {
    const KEEP = 30;
    const can = t => { try { return MediaRecorder.isTypeSupported(t); } catch (e) { return false; } };
    const has = typeof MediaRecorder !== 'undefined';
    const mp4 = has && ['video/mp4;codecs=avc1.640028,mp4a.40.2', 'video/mp4;codecs=avc1.42E01E,mp4a.40.2', 'video/mp4;codecs=avc1.42E01E,opus'].find(can);
    const webm = has && ['video/webm;codecs=vp8,opus', 'video/webm'].find(can);
    let on = false, rec = null, ring = null, old = null, pair = null, chain = Promise.resolve(), again = null, fails = 0, wake = null, size = '', resized = 0;

    function stop() {
      clearTimeout(again);
      if (rec) { const r = rec; rec = null; r.onstop = r.onerror = null; try { r.stop(); } catch (e) { /* noop */ } }
      if (pair) { pair.stop(); pair = null; }
    }
    function start() {
      stop();
      const s = o.stream();
      if (!on || !s || !s.getVideoTracks().length) return;
      if (mp4 && fails < 4) {
        const r = new MediaRecorder(s, { mimeType: mp4, videoBitsPerSecond: 6e6, audioBitsPerSecond: 160000, videoKeyFrameIntervalDuration: 1000 });
        const mine = Mp4Ring(KEEP);
        if (ring && ring.length > 3) old = ring; // what we had before a restart is still worth saving
        ring = mine; rec = r; size = o.size();
        r.ondataavailable = e => {
          if (rec !== r || check()) return; // a last piece after a restart, or one with the new size already in it
          chain = chain.then(() => e.data.arrayBuffer()).then(b => {
            if (!b.byteLength) return;
            mine.feed(new Uint8Array(b));
            if (ring === mine && mine.length > 8) { old = null; fails = 0; }
            if (wake) wake();
          }).catch(err => { console.warn('[beam] clip', err); fails = 9; if (rec === r) start(); });
        };
        // Recorders give up when the picture changes size: pick straight up again
        r.onerror = r.onstop = () => { if (rec !== r) return; rec = null; fails++; again = setTimeout(start, 250); };
        try { r.start(1000); } catch (e) { console.warn('[beam] clip', e); fails = 9; start(); }
      } else if (webm) {
        try { pair = WebmPair(s, webm, 4e6, KEEP); } catch (e) { console.warn('[beam] clip', e); }
      }
    }
    // One MP4 can only hold one picture size, and recorders write garbage after a change instead of
    // stopping. So a new size (weak network, another window) starts a new recording.
    function check() {
      if (!rec || o.size() === size) return false;
      resized = performance.now();
      start();
      return true;
    }
    const best = () => (ring && ring.length > 5 ? ring : old && old.length > (ring ? ring.length : 0) ? old : ring);
    return {
      supported: !!(mp4 || webm),
      check,
      /** True if the last clip is short because the picture changed size */
      get short() { return !pair && !!resized && performance.now() - resized < KEEP * 1000 && this.seconds < KEEP - 5; },
      get on() { return on; },
      get seconds() { const x = pair || best(); return x ? Math.min(KEEP, x.length) : 0; },
      set(v) { if (on === !!v) return; on = !!v; fails = 0; resized = 0; if (on) start(); else { stop(); ring = old = null; } if (o.onState) o.onState(); },
      /** The source changed (new share, reconnect) */
      refresh() { if (on) start(); },
      async save() {
        if (pair) return pair.cut();
        if (rec && rec.state === 'recording') {
          const fresh = new Promise(res => { wake = res; setTimeout(res, 900); });
          rec.requestData();
          await fresh;
          wake = null;
        }
        await chain;
        const x = best();
        return x && x.length > 0.5 ? x.cut(KEEP) : null;
      }
    };
  }

  // ------------------------------------------------------------- snapshot
  function snapshot(video, stamp) {
    const w = video.videoWidth, ht = video.videoHeight;
    if (!w || !ht) return Promise.resolve(null);
    const c = h('canvas');
    c.width = w; c.height = ht;
    const g = c.getContext('2d');
    g.drawImage(video, 0, 0, w, ht);
    if (stamp) stamp(g, w, ht);
    return new Promise(res => c.toBlob(res, 'image/jpeg', 0.93));
  }
  function fileName(ext) {
    const d = new Date(), p = n => String(n).padStart(2, '0');
    return `Beam ${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}.${p(d.getMinutes())}.${p(d.getSeconds())}.${ext}`;
  }

  function flash(stage) {
    const f = h('div', 'snap-flash');
    stage.appendChild(f);
    try { f.animate([{ opacity: 0.85 }, { opacity: 0 }], { duration: 420, easing: 'ease-out' }).onfinish = () => f.remove(); } catch (e) { f.remove(); }
  }

  function Shelf(root) {
    root.classList.add('shelf');
    function show(blob, ext) {
      const url = URL.createObjectURL(blob), name = fileName(ext), video = ext !== 'jpg';
      const file = typeof File === 'function' ? new File([blob], name, { type: blob.type }) : null;
      const c = h('div', 'shot');
      const m = h(video ? 'video' : 'img', 'shot-m');
      if (video) { m.muted = m.loop = m.autoplay = true; m.playsInline = true; m.setAttribute('playsinline', ''); }
      m.src = url;
      const row = h('div', 'shot-row');
      const btn = (label, cls, fn) => { const b = h('button', 'btn btn-sm ' + cls, label); b.type = 'button'; b.addEventListener('click', fn); row.appendChild(b); return b; };
      let t = null;
      const gone = () => {
        clearTimeout(t);
        try { c.animate([{ opacity: 1 }, { opacity: 0, transform: 'translateX(-30px) scale(.9)' }], { duration: 240, easing: 'ease-in', fill: 'forwards' }); } catch (e) { /* noop */ }
        setTimeout(() => { c.remove(); setTimeout(() => URL.revokeObjectURL(url), 20000); }, 240);
      };
      const arm = ms => { clearTimeout(t); t = setTimeout(gone, ms); };
      const canShare = !!(file && navigator.canShare && navigator.share && matchMedia('(pointer: coarse)').matches && navigator.canShare({ files: [file] }));
      if (canShare) btn('Share', 'btn-primary', () => { clearTimeout(t); navigator.share({ files: [file] }).then(gone, () => arm(8000)); });
      btn('Save', canShare ? 'btn-ghost' : 'btn-primary', () => {
        const app = window.BeamNative;
        if (app && app.save) app.save(blob, name); // the phone app puts it in the gallery
        else { const a = h('a'); a.href = url; a.download = name; document.body.appendChild(a); a.click(); a.remove(); }
        gone();
      });
      const x = h('button', 'lc-x'); x.type = 'button'; x.setAttribute('aria-label', 'Discard'); x.innerHTML = svg('<path d="M6 6l12 12M18 6L6 18"/>'); x.addEventListener('click', gone);
      c.append(m, x, row);
      c.addEventListener('click', e => e.stopPropagation());
      c.addEventListener('pointerenter', () => clearTimeout(t));
      c.addEventListener('pointerleave', () => arm(6000));
      while (root.children.length > 1) root.firstChild.remove();
      root.appendChild(c);
      haptic(20);
      try { c.animate([{ opacity: 0, transform: 'translate(60px,-90px) scale(1.7)' }, { opacity: 1, transform: 'translate(0,4px) scale(.97)', offset: 0.7 }, { opacity: 1, transform: 'none' }], { duration: 560, easing: 'cubic-bezier(.2,.9,.3,1)' }); } catch (e) { /* noop */ }
      arm(14000);
    }
    return { show };
  }

  return { Buffer, snapshot, flash, Shelf, _: { Mp4Ring, remux } };
})();
