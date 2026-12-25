/* ==========================================================================
   Beam · snapshots
   take()   a still of the picture, with the drawings on it
   Shelf    the little card that slides in with Share / Save
   Everything stays on this device.
   ========================================================================== */
'use strict';
window.BeamSnap = (function () {
  const { svg, haptic } = window.BeamSocial;
  const h = (tag, cls, text) => {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  };

  // ------------------------------------------------------------- snapshot
  function take(video, stamp) {
    const w = video.videoWidth, ht = video.videoHeight;
    if (!w || !ht) return Promise.resolve(null);
    const c = h('canvas');
    c.width = w; c.height = ht;
    const g = c.getContext('2d');
    g.drawImage(video, 0, 0, w, ht);
    if (stamp) stamp(g, w, ht);
    return new Promise(res => c.toBlob(res, 'image/jpeg', 0.93));
  }
  function fileName() {
    const d = new Date(), p = n => String(n).padStart(2, '0');
    return `Beam ${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}.${p(d.getMinutes())}.${p(d.getSeconds())}.jpg`;
  }

  function flash(stage) {
    const f = h('div', 'snap-flash');
    stage.appendChild(f);
    try { f.animate([{ opacity: 0.85 }, { opacity: 0 }], { duration: 420, easing: 'ease-out' }).onfinish = () => f.remove(); } catch (e) { f.remove(); }
  }

  function Shelf(root) {
    root.classList.add('shelf');
    function show(blob) {
      const url = URL.createObjectURL(blob), name = fileName();
      const file = typeof File === 'function' ? new File([blob], name, { type: blob.type }) : null;
      const c = h('div', 'shot');
      const m = h('img', 'shot-m');
      m.alt = '';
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

  return { take, flash, Shelf };
})();
