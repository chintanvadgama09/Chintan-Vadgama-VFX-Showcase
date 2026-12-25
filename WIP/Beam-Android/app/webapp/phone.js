/* Beam for Android · talking to the app around this page */
'use strict';
window.BeamPhone = (function () {
  const N = window.beamPhone, wait = new Map(), on = {};
  let seq = 0;
  if (N) N.onmessage = e => {
    let m = null;
    try { m = JSON.parse(e.data); } catch (x) { return; }
    if (m.i) { const w = wait.get(m.i); if (w) { wait.delete(m.i); if ('e' in m) w[1](new Error(m.e)); else w[0](m.r); } } else if (on[m.n]) on[m.n](m.a);
  };
  const post = o => { if (N) N.postMessage(JSON.stringify(o)); };
  /** Ask, and wait for the answer */
  const call = (n, a) => new Promise((res, rej) => { if (!N) { rej(new Error('no app')); return; } const i = ++seq; wait.set(i, [res, rej]); post({ i, n, a }); });
  /** Just tell */
  const cast = (n, a) => post({ n, a });
  cast('hello');

  // Rooms you've watched, so the next time is one tap
  const KEY = 'beam.rooms';
  const recent = {
    list() { try { const l = JSON.parse(localStorage.getItem(KEY) || '[]'); return Array.isArray(l) ? l.filter(r => r && typeof r.w === 'string' && /^[a-z0-9]{6,32}$/i.test(r.w)) : []; } catch (e) { return []; } },
    save(l) { try { localStorage.setItem(KEY, JSON.stringify(l.slice(0, 8))); } catch (e) { /* noop */ } },
    add(r) { recent.save([Object.assign({ t: Date.now() }, r)].concat(recent.list().filter(x => x.w !== r.w))); },
    drop(w) { recent.save(recent.list().filter(x => x.w !== w)); }
  };
  /** An invite link, a relay setup link or a bare room code → where to go, or '' */
  function where(text) {
    const t = String(text || '').trim(), turn = /[#&]turn=([A-Za-z0-9_-]{8,4000})/.exec(t);
    if (turn) return '/index.html#turn=' + turn[1];
    let q = null, w = '';
    try { q = new URL((/https?:\/\/\S+/.exec(t) || [t])[0]).searchParams; w = (/^[a-z0-9]+/i.exec(q.get('w') || '') || [''])[0]; } catch (e) { if (/^[a-z0-9]{6,32}$/i.test(t)) w = t; }
    if (!/^[a-z0-9]{6,32}$/i.test(w)) return '';
    const p = new URLSearchParams({ w });
    if (q) ['n', 'srv'].forEach(k => { if (q.get(k)) p.set(k, q.get(k)); });
    return '/index.html?' + p;
  }
  return { call, cast, on, recent, where, info: window.BEAM_PHONE || { model: 'Android phone', sdk: 0 } };
})();
