/* Beam for Android · the first screen */
'use strict';
(function () {
  const { call, recent, where, info } = window.BeamPhone, $ = s => document.querySelector(s);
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
    $('#paste').classList.toggle('btn-primary', !l.length); $('#paste').classList.toggle('btn-ghost', !!l.length);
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
  rooms();
  if (info.sdk >= 31) {
    call('perms').then(p => { $('#links').hidden = !!p.links; }).catch(() => {});
    $('#links').addEventListener('click', async () => { $('#links').hidden = !!(await call('ask', { what: 'links' })); });
  }
})();
