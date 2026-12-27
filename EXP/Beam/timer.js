/* ==========================================================================
   Beam · auto close
   Fall asleep, and Beam stops by itself. The one who shares uses it to end
   the room for everyone, someone who watches uses it to leave the room.
   It goes by the clock, so a phone that slept for a while isn't fooled.
   ========================================================================== */
'use strict';
window.BeamTimer = (function () {
  const SOC = window.BeamSocial, svg = SOC.svg;
  const CLOCK = '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2M5 3.5L2.5 6M19 3.5L21.5 6"/>';
  const h = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
  const MOST = 12 * 60; // minutes
  /** 4000000 → "1h 7m", 300000 → "5m", 42000 → "0:42" */
  function short(ms) {
    const s = Math.max(0, Math.ceil(ms / 1000));
    if (s < 60) return '0:' + String(s).padStart(2, '0');
    const m = Math.ceil(s / 60);
    return m < 60 ? m + 'm' : Math.floor(m / 60) + 'h' + (m % 60 ? ' ' + m % 60 + 'm' : '');
  }
  function exact(ms) {
    const s = Math.max(0, Math.ceil(ms / 1000)), p = n => String(n).padStart(2, '0'), hr = Math.floor(s / 3600);
    return (hr ? hr + ':' + p(Math.floor(s / 60) % 60) : Math.floor(s / 60)) + ':' + p(s % 60);
  }
  const clock = t => new Date(t).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  const last = {
    get() { try { return Math.min(MOST, Math.max(1, Number(localStorage.getItem('beam.closeCustom')) || 90)); } catch (e) { return 90; } },
    set(m) { try { localStorage.setItem('beam.closeCustom', m); } catch (e) { /* noop */ } }
  };

  /* o: key (what to remember it under), sub (one line about what happens), title(left) → text of the last-minute card,
        root() → where that card goes, onEnd(late), onWarn(seconds, or 0 when it's called off) */
  function Timer(o) {
    let ends = 0, from = 0, warned = false, card = null, tick = null;
    const subs = new Set(), KEY = 'beam.close.' + o.key;
    const left = () => (ends ? Math.max(0, ends - Date.now()) : 0);
    const keep = () => { try { if (ends) sessionStorage.setItem(KEY, JSON.stringify({ ends, from })); else sessionStorage.removeItem(KEY); } catch (e) { /* noop */ } };
    const paint = () => subs.forEach(f => f());
    const warnAt = () => (ends - from <= 180000 ? 20000 : 60000);

    function hideCard() { if (!card) return; const c = card; card = null; c.classList.remove('show'); setTimeout(() => c.remove(), 260); }
    function showCard() {
      const c = card = h('div', 'tmr-card'), ring = h('div', 'tmr-ring'), text = h('div', 'tmr-t'), row = h('div', 'tmr-row');
      ring.innerHTML = '<svg viewBox="0 0 44 44"><circle cx="22" cy="22" r="19"/><circle class="go" cx="22" cy="22" r="19" pathLength="100"/></svg><b></b>';
      text.append(h('b', '', o.title), h('span', '', o.sub));
      const btn = (cls, label, fn) => { const b = h('button', 'btn btn-sm ' + cls, label); b.type = 'button'; b.addEventListener('click', e => { e.stopPropagation(); fn(); }); row.appendChild(b); };
      btn('btn-primary', '10 more minutes', () => api.add(10));
      btn('btn-ghost', 'Stay open', () => api.set(0));
      c.setAttribute('role', 'alertdialog');
      c.append(ring, text, row);
      ['pointerdown', 'click'].forEach(n => c.addEventListener(n, e => e.stopPropagation()));
      o.root().appendChild(c);
      void c.offsetWidth;
      c.classList.add('show');
    }
    function step() {
      if (!ends) return;
      const ms = left();
      if (ms <= 0) {
        const late = Date.now() - ends;
        ends = 0; keep(); clearInterval(tick); hideCard(); paint();
        o.onEnd(late > 120000);
        return;
      }
      if (ms <= warnAt()) {
        if (!warned) { warned = true; showCard(); if (o.onWarn) o.onWarn(Math.round(ms / 1000)); }
        if (card) { card.querySelector('.tmr-ring b').textContent = Math.ceil(ms / 1000); card.querySelector('.go').style.strokeDashoffset = 100 - ms / warnAt() * 100; }
      }
      paint();
    }
    function run() {
      clearInterval(tick);
      if (warned && left() > warnAt()) { warned = false; hideCard(); if (o.onWarn) o.onWarn(0); }
      tick = setInterval(step, 500);
      keep(); step();
    }
    const api = {
      get on() { return !!ends; }, get left() { return left(); }, get ends() { return ends; },
      /** Minutes from now. 0 turns it off */
      set(min) {
        if (!min) { const was = warned; ends = 0; warned = false; clearInterval(tick); hideCard(); keep(); paint(); if (was && o.onWarn) o.onWarn(0); return; }
        from = Date.now(); ends = from + Math.min(MOST, min) * 60000;
        run();
      },
      add(min) { if (!ends) return; ends = Math.min(Date.now() + MOST * 60000, ends + min * 60000); if (left() > ends - from) from = Date.now(); run(); },
      /** The page was reloaded: carry on */
      resume() {
        let v = null;
        try { v = JSON.parse(sessionStorage.getItem(KEY) || 'null'); } catch (e) { /* noop */ }
        if (!v || !(v.ends > Date.now() + 5000)) return;
        ends = v.ends; from = v.from || Date.now(); run();
      },
      /** The choice of times. While it runs: how long, and a way to change your mind */
      panel(root) {
        root.classList.add('tmr');
        root.innerHTML = `<div class="tmr-head">${svg(CLOCK)}<div><div class="t-title">Auto close</div><div class="t-sub"></div></div></div>
          <div class="seg tmr-pick" role="group" aria-label="Auto close after">${[[10, '10 min'], [30, '30 min'], [60, '1 hour'], ['c', 'Custom']].map(([v, t]) => `<button type="button" data-m="${v}">${t}</button>`).join('')}</div>
          <form class="tmr-own" hidden><label><input type="number" inputmode="numeric" min="0" max="12" data-h aria-label="Hours"><span>h</span></label><label><input type="number" inputmode="numeric" min="0" max="59" data-min aria-label="Minutes"><span>min</span></label><button class="btn btn-primary btn-sm">Start</button></form>
          <div class="tmr-run" hidden><div class="tmr-n"><b></b><span></span></div><button type="button" class="btn btn-ghost btn-sm" data-add>+10 min</button><button type="button" class="btn btn-ghost btn-sm" data-off>Turn off</button><i class="tmr-bar"><u></u></i></div>`;
        const q = s => root.querySelector(s), own = q('.tmr-own'), hh = q('[data-h]'), mm = q('[data-min]');
        const total = () => Math.min(MOST, Math.max(0, hh.value | 0) * 60 + Math.max(0, mm.value | 0));
        const open = on => { own.hidden = !on; q('[data-m="c"]').classList.toggle('on', on); };
        q('.t-sub').textContent = o.sub;
        root.querySelectorAll('[data-m]').forEach(b => b.addEventListener('click', () => {
          if (b.dataset.m !== 'c') { open(false); api.set(Number(b.dataset.m)); return; }
          if (own.hidden) { const m = last.get(); hh.value = Math.floor(m / 60); mm.value = m % 60; }
          open(own.hidden);
        }));
        own.addEventListener('submit', e => { e.preventDefault(); const m = total(); if (!m) { mm.focus(); return; } last.set(m); open(false); hh.blur(); mm.blur(); api.set(m); });
        [hh, mm].forEach(i => { i.addEventListener('focus', () => i.select()); i.addEventListener('input', () => { own.querySelector('.btn').disabled = !total(); }); });
        q('[data-add]').addEventListener('click', () => api.add(10));
        q('[data-off]').addEventListener('click', () => api.set(0));
        const sync = () => {
          q('.tmr-pick').hidden = !!ends; q('.tmr-run').hidden = !ends;
          root.classList.toggle('on', !!ends);
          if (!ends) return;
          q('.tmr-n b').textContent = exact(left());
          q('.tmr-n span').textContent = 'left · closes at ' + clock(ends);
          q('.tmr-bar u').style.transform = `scaleX(${Math.max(0, Math.min(1, left() / (ends - from)))})`;
        };
        subs.add(sync); sync();
      },
      /** A small sign with the time left */
      sign(el, always) {
        const sync = () => { el.hidden = !ends && !always; el.classList.toggle('on', !!ends); el.classList.toggle('soon', warned); const t = el.querySelector('span') || el; t.textContent = ends ? short(left()) : ''; };
        subs.add(sync); sync();
      }
    };
    document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') step(); });
    return api;
  }
  return { Timer, CLOCK, _: { short, exact } };
})();
