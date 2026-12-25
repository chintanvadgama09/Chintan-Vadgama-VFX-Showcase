/* Beam for Android · the first screen */
'use strict';
(function () {
  const { call, cast, recent, where, info } = window.BeamPhone, $ = s => document.querySelector(s);
  const h = (t, c, x) => { const e = document.createElement(t); if (c) e.className = c; if (x != null) e.textContent = x; return e; };
  const hue = s => { let x = 0x811c9dc5; for (let i = 0; i < s.length; i++) { x ^= s.charCodeAt(i); x = Math.imul(x, 0x01000193); } return (x >>> 0) % 360; };
  function ago(t) {
    const day = 864e5, a = new Date(t).setHours(0, 0, 0, 0), b = new Date().setHours(0, 0, 0, 0), n = Math.round((b - a) / day);
    return n <= 0 ? 'Watched today' : n === 1 ? 'Watched yesterday' : n < 7 ? `Watched ${n} days ago` : 'Watched ' + new Date(t).toLocaleDateString(undefined, { day: 'numeric', month: 'short' });
  }
  function rooms() {
    const box = $('#rooms'), l = recent.list().slice(0, 4);
    box.textContent = '';
    box.hidden = !l.length;
    $('#note').hidden = !!l.length;
    l.forEach(r => {
      const name = String(r.n || '').slice(0, 24), row = h('div', 'rm'), a = h('a'), i = h('i', '', (Array.from(name)[0] || '▶').toUpperCase()), s = h('span'), x = h('button');
      const p = new URLSearchParams({ w: r.w }); if (name) p.set('n', name); if (r.srv) p.set('srv', r.srv);
      a.href = '/index.html?' + p;
      i.style.setProperty('--c', `hsl(${hue(name || '?')}, 55%, 74%)`);
      s.append(h('b', '', name || 'A shared screen'), h('small', '', ago(r.t))); a.append(i, s);
      x.type = 'button'; x.setAttribute('aria-label', 'Remove'); x.innerHTML = '<svg viewBox="0 0 24 24"><path d="M7 7l10 10M17 7L7 17"/></svg>';
      x.addEventListener('click', () => { recent.drop(r.w); rooms(); });
      row.append(a, x); box.appendChild(row);
    });
  }
  function note(t, bad) { const n = $('#note'); n.hidden = !t; n.textContent = t; n.classList.toggle('bad', !!bad); }
  const open = t => { const to = where(t); if (to) location.href = to; return !!to; };
  $('#paste').addEventListener('click', async () => {
    const t = await call('paste').catch(() => '');
    if (open(t)) return;
    $('#type').hidden = false; $('#link').focus();
    note(t ? "What you copied isn't a Beam link. You can also type it here." : 'Nothing copied yet. Copy the invite link first, or type it here.', !!t);
  });
  const go = () => { if (!open($('#link').value)) note("That doesn't look like a Beam link.", true); };
  $('#go').addEventListener('click', go);
  $('#link').addEventListener('keydown', e => { if (e.key === 'Enter') go(); });
  // ---------- scanning a QR code. Read right here by qr.js, no picture leaves the phone
  const SVG = d => `<svg viewBox="0 0 24 24">${d}</svg>`;
  let scan = null;
  function openScan() {
    if (scan) return;
    const root = h('div', 'qs'), s = scan = { root, stream: null, timer: null, done: false, n: 0 };
    root.innerHTML = `<video playsinline muted autoplay></video><div class="qs-hole"><i></i></div>
      <button type="button" class="icon-btn qs-x" aria-label="Close">${SVG('<path d="M6 6l12 12M18 6L6 18"/>')}</button>
      <div class="qs-foot"><b>Point at the code</b><p>On the other screen: open Beam and press “QR”.</p><button type="button" class="btn btn-primary qs-set" hidden>Open settings</button>
        <div class="qs-two"><button type="button" class="btn btn-ghost" data-torch hidden>${SVG('<path d="M8 3h8v4l-2 3v10a1 1 0 0 1-1 1h-2a1 1 0 0 1-1-1V10L8 7zM8 7h8M12 13v2"/>')}<span>Light</span></button>
        <button type="button" class="btn btn-ghost" data-file>${SVG('<rect x="3.5" y="5" width="17" height="14" rx="2.5"/><path d="M4 16l4.5-4.5 4 4 2.5-2.5 5 5"/><path d="M15.5 9.5h.01"/>')}<span>From a picture</span></button></div></div>
      <input type="file" accept="image/*" hidden>`;
    document.body.appendChild(root);
    void root.offsetWidth; root.classList.add('show');
    const q = x => root.querySelector(x), v = q('video'), title = q('.qs-foot b'), text = q('.qs-foot p'), file = q('input');
    const say = (a, b, bad) => { title.textContent = a; text.textContent = b; root.classList.toggle('bad', !!bad); };
    const c = document.createElement('canvas'), g = c.getContext('2d', { willReadFrequently: true });
    /** Part of a picture, at most `size` across, through the reader */
    function look(src, sx, sy, sw, sh, size, limit) {
      const k = Math.min(1, size / Math.max(sw, sh)), w = c.width = Math.round(sw * k), ht = c.height = Math.round(sh * k);
      if (w < 40 || ht < 40) return null;
      g.drawImage(src, sx, sy, sw, sh, 0, 0, w, ht);
      const d = g.getImageData(0, 0, w, ht).data, y = new Uint8Array(w * ht);
      for (let i = 0, j = 0; i < y.length; i++, j += 4) y[i] = (d[j] * 77 + d[j + 1] * 150 + d[j + 2] * 29) >> 8;
      return window.BeamQR.read(y, w, ht, limit);
    }
    function found(t) {
      const to = /chintanart\.in\/EXP\/Beam|^beamapp:/i.test(t) && !/[#&]turn=/.test(t) ? where(t) : '';
      if (!to) { say("That's not a Beam code", 'Beam shows its own code when you press “QR” next to the invite link.', true); return false; }
      s.done = true;
      root.classList.remove('bad'); root.classList.add('ok');
      const n = new URLSearchParams(to.split('?')[1]).get('n');
      say('Got it', n ? `Opening ${n}'s room…` : 'Opening…');
      cast('buzz', { ok: true });
      setTimeout(() => { stopCam(); location.href = to; }, 450);
      return true;
    }
    function tick() {
      if (scan !== s || s.done) return;
      const w = v.videoWidth, ht = v.videoHeight;
      if (w && v.readyState >= 2) {
        // By turns: everything in view, and just the middle in full detail for a code that's far away
        const m = Math.min(w, ht), t = s.n++ % 2 ? look(v, (w - m * 0.62) / 2, (ht - m * 0.62) / 2, m * 0.62, m * 0.62, 720) : look(v, (w - m) / 2, (ht - m) / 2, m, m, 640);
        if (t && found(t)) return;
      }
      s.timer = setTimeout(tick, 70);
    }
    function stopCam() { clearTimeout(s.timer); if (s.stream) s.stream.getTracks().forEach(t => t.stop()); s.stream = null; v.srcObject = null; }
    async function start() {
      if (s.stream || s.done) return;
      let st = null;
      try { st = await navigator.mediaDevices.getUserMedia({ audio: false, video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } } }); } catch (e) {
        if (scan !== s) return;
        const no = e.name === 'NotAllowedError';
        root.classList.add('off');
        q('.qs-set').hidden = !no;
        if (no) say('Beam needs the camera', 'Allow it in Settings under Permissions, or pick a picture of the code.', true); else say("The camera won't start", 'Another app may be using it. You can also pick a picture of the code.', true);
        return;
      }
      if (scan !== s || document.hidden) { st.getTracks().forEach(t => t.stop()); return; }
      s.stream = st; v.srcObject = st; v.play().catch(() => {});
      root.classList.remove('off'); q('.qs-set').hidden = true;
      say('Point at the code', 'On the other screen: open Beam and press “QR”.');
      const tr = st.getVideoTracks()[0], cap = tr.getCapabilities ? tr.getCapabilities() : {}, torch = q('[data-torch]');
      torch.hidden = !cap.torch; torch.classList.remove('on');
      torch.onclick = () => { const on = !torch.classList.contains('on'); tr.applyConstraints({ advanced: [{ torch: on }] }).then(() => torch.classList.toggle('on', on)).catch(() => {}); };
      tick();
    }
    const eye = () => { if (document.hidden) stopCam(); else start(); }; // the camera is never on behind your back
    document.addEventListener('visibilitychange', eye);
    s.close = () => { if (scan !== s) return; scan = null; document.removeEventListener('visibilitychange', eye); stopCam(); root.classList.remove('show'); setTimeout(() => root.remove(), 260); };
    q('.qs-x').addEventListener('click', s.close);
    q('.qs-set').addEventListener('click', () => call('ask', { what: 'app' }).then(() => start()).catch(() => {}));
    q('[data-file]').addEventListener('click', () => file.click());
    file.addEventListener('change', async () => {
      const f = file.files && file.files[0];
      file.value = '';
      if (!f) return;
      let b = null, t = null;
      try { b = await createImageBitmap(f); } catch (e) { say("Can't open that picture", 'Try another one.', true); return; }
      for (const size of [900, 1500, 600, 2200]) { t = look(b, 0, 0, b.width, b.height, size, 700); if (t) break; }
      if (t) found(t); else say('No code in that picture', 'Make sure the whole code is in it, corners too.', true);
    });
    start();
  }
  $('#scan').addEventListener('click', openScan);
  window.beamBack = () => { if (!scan) return false; scan.close(); return true; };
  rooms();
  if (info.sdk >= 31) {
    call('perms').then(p => { $('#links').hidden = !!p.links; }).catch(() => {});
    $('#links').addEventListener('click', async () => { $('#links').hidden = !!(await call('ask', { what: 'links' })); });
  }
})();
