/* ==========================================================================
   Beam · several screens in one room
   Anyone in the room can share, not only the host, and everyone picks what
   they look at.

   capture()  asks the browser (or the Beam app) for a screen
   Caster     sends one screen straight to each person who picked it
   Watcher    receives the one you picked
   Thumbs     a small still now and then, for the picker
   Tiles      the picker itself

   Nothing is sent to people who aren't looking, so a second screen costs no
   upload until someone opens it. The handshake travels through the host, the
   picture doesn't. Only when two people's networks refuse a direct link does
   the host pass the picture on.
   ========================================================================== */
'use strict';
window.BeamScreens = (function () {
  const LINK = window.BeamLink, { svg, cleanName, nameColor } = window.BeamSocial;
  const h = (tag, cls, text) => {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  };
  const stateOf = pc => (pc ? pc.connectionState || pc.iceConnectionState : 'closed');

  // ------------------------------------------------------------- asking for a screen
  function limits(q) {
    const c = { frameRate: { ideal: q.fps, max: q.fps }, resizeMode: 'crop-and-scale' }, r = LINK.RES[q.resolution];
    if (r) { c.width = { max: r[0] }; c.height = { max: r[1] }; }
    return c;
  }
  const canShare = () => !!((window.BeamNative && window.BeamNative.capture) || (navigator.mediaDevices && navigator.mediaDevices.getDisplayMedia));
  /** Does this browser keep Beam's own sound out of a shared "system sound"? */
  function keepsOwnSoundOut() { try { return !!navigator.mediaDevices.getSupportedConstraints().restrictOwnAudio; } catch (e) { return false; } }

  /** q: the quality settings, and `audio`. Gives { stream, video, audio, shared } or null. Tells the person why with say(). */
  async function capture(q, say) {
    const app = window.BeamNative, picked = app && app.pick ? await app.pick(q) : null; // the app's own source picker
    if (app && app.pick && !picked) return null;
    const failed = e => { say('Could not start sharing: ' + (e.message || e.name || e), 'bad', 6000); return null; };
    let stream = null;
    if (app && app.capture) {
      try { stream = await app.capture(q); } catch (e) { return failed(e); }
      if (!stream) { say('Sharing cancelled'); return null; }
    } else {
      const audio = q.audio ? {
        echoCancellation: false, noiseSuppression: false, autoGainControl: false,
        channelCount: 2, sampleRate: 48000, suppressLocalAudioPlayback: false,
        restrictOwnAudio: true // keep this tab's own audio out of the shared system audio
      } : false;
      const opts = {
        video: limits(q), audio, systemAudio: q.audio ? 'include' : 'exclude',
        selfBrowserSurface: 'exclude', surfaceSwitching: 'include', monitorTypeSurfaces: 'include'
      };
      try { stream = await navigator.mediaDevices.getDisplayMedia(opts); } catch (e) {
        if (e.name === 'NotAllowedError' || e.name === 'AbortError') { say('Sharing cancelled'); return null; }
        if (e.name !== 'TypeError' && e.name !== 'OverconstrainedError') return failed(e);
        try { stream = await navigator.mediaDevices.getDisplayMedia({ video: true, audio: !!q.audio }); } catch (e2) { return failed(e2); }
      }
    }
    const video = stream.getVideoTracks()[0], audio = stream.getAudioTracks()[0] || null;
    if (!video) { stream.getTracks().forEach(t => t.stop()); say('No video in the selected source', 'bad'); return null; }
    try { video.contentHint = q.contentHint; } catch (e) { /* noop */ }
    return { stream, video, audio, shared: picked || stream.shared || null };
  }

  // ------------------------------------------------------------- sending a screen
  /* o: ice(), relayOnly(), PC (the app's own connection class), tune(sdp, meta), quality(), send(to, msg), onChange() */
  function Caster(o) {
    const to = new Map(); // id → { link, fixes, fixT }
    let video = null, audio = null;
    const scale = () => LINK.scale(video, o.quality().resolution);
    const apply = p => LINK.encode(p.link, o.quality(), scale);

    function add(id) {
      drop(id);
      const p = { link: null, fixes: 0, fixT: null };
      to.set(id, p);
      const link = p.link = LINK.Host({
        ice: o.ice(), relayOnly: !!(o.relayOnly && o.relayOnly()), PC: o.PC, bare: true,
        video, audio, encoding: LINK.encoding(o.quality(), scale()), meta: () => LINK.meta(o.quality()), tune: o.tune,
        send: m => { if (to.get(id) === p) o.send(id, Object.assign(m, { o: 1 })); },
        onState() {
          if (to.get(id) !== p) return;
          const s = stateOf(link.pc);
          clearTimeout(p.fixT);
          if (s === 'connected') { p.fixes = 0; apply(p); } else if (s === 'disconnected') p.fixT = setTimeout(() => mend(id, p), 2500); else if (s === 'failed') mend(id, p);
          if (o.onChange) o.onChange();
        }
      });
      if (o.onChange) o.onChange();
    }
    // A new path for the same link. If that's no help the person watching asks again, and gets a new one
    function mend(id, p) { if (to.get(id) === p && stateOf(p.link.pc) !== 'connected' && ++p.fixes <= 2) p.link.restart(); }
    function drop(id) {
      const p = to.get(id);
      if (!p) return;
      to.delete(id);
      clearTimeout(p.fixT);
      p.link.close();
      if (o.onChange) o.onChange();
    }
    return {
      get count() { return to.size; },
      get video() { return video; },
      /** Whoever is watching keeps their link: only the tracks change */
      set(v, a) {
        video = v; audio = a;
        to.forEach(p => { p.link.setAudio(a); p.link.setVideo(v).then(() => apply(p)); });
      },
      add, drop, has: id => to.has(id), ids: () => [...to.keys()],
      clear() { [...to.keys()].forEach(drop); },
      onMsg(from, d) { const p = to.get(from); if (p) p.link.onMsg(d); },
      apply() { to.forEach(p => { if (stateOf(p.link.pc) === 'connected') apply(p); }); },
      retune() { to.forEach(p => p.link.retune()); },
      link: id => (to.get(id) || {}).link || null
    };
  }

  // ------------------------------------------------------------- receiving one
  /* o: ice(), relayOnly(), tune(sdp, meta), send(msg), again(): the link is dead, ask for a new one,
        onTracks({video, audio}), onState() */
  function Watcher(o) {
    const link = LINK.Viewer({
      ice: o.ice, relayOnly: o.relayOnly, tune: o.tune, mic: () => null, onFast() {}, onTracks: o.onTracks, onState: o.onState,
      send: m => { if (m.type === 'rejoin') o.again(); else o.send(m); }
    });
    return link;
  }

  // ------------------------------------------------------------- small stills for the picker
  const STILL = /^data:image\/jpeg;base64,[A-Za-z0-9+/]+=*$/;
  const cleanStill = d => (typeof d === 'string' && d.length < 40000 && STILL.test(d) ? d : '');
  async function still(track) {
    if (!track || track.native || track.readyState !== 'live' || !track.enabled) return '';
    const v = document.createElement('video');
    v.muted = true; v.playsInline = true;
    try {
      v.srcObject = new MediaStream([track]);
      const ready = new Promise((res, rej) => { v.addEventListener('loadeddata', res, { once: true }); setTimeout(() => rej(new Error('no picture')), 2500); });
      v.play().catch(() => {});
      await ready;
      const k = 224 / Math.max(v.videoWidth, v.videoHeight, 1), c = h('canvas');
      c.width = Math.max(2, Math.round(v.videoWidth * k)); c.height = Math.max(2, Math.round(v.videoHeight * k));
      const g = c.getContext('2d');
      g.imageSmoothingQuality = 'medium';
      g.drawImage(v, 0, 0, c.width, c.height);
      return cleanStill(c.toDataURL('image/jpeg', 0.6));
    } catch (e) { return ''; } finally { v.srcObject = null; }
  }
  /* o: track() → what's being shared, or null, need() → is there a picker to show it in, send(still) */
  function Thumbs(o) {
    let timer = null, busy = false;
    async function tick() {
      clearTimeout(timer);
      timer = null;
      const t = o.track();
      if (!t || !o.need()) return;
      if (!busy) {
        busy = true;
        const d = await still(t);
        busy = false;
        if (d && o.track() === t && t.enabled) o.send(d);
      }
      if (!timer) timer = setTimeout(tick, 6000);
    }
    return { poke(soon) { if (!timer || soon) { clearTimeout(timer); timer = setTimeout(tick, soon ? 500 : 900); } } };
  }

  // ------------------------------------------------------------- the picker
  const SCREEN = '<rect x="3" y="4.5" width="18" height="12.5" rx="2"/><path d="M8.5 20.5h7"/>';
  /* o: onPick(id) */
  function Tiles(root, o) {
    root.classList.add('tiles');
    const map = new Map();
    /** list: [{ id, name, on, paused, off, still }] */
    function render(list) {
      const ids = new Set(list.map(x => x.id));
      map.forEach((b, id) => { if (!ids.has(id)) { map.delete(id); b.remove(); } });
      list.forEach((x, i) => {
        let b = map.get(x.id);
        if (!b) {
          b = h('button', 'tile');
          b.type = 'button';
          b.innerHTML = `<span class="tile-p"><i></i><img alt="" hidden>${svg(SCREEN)}</span><span class="tile-n"><b></b></span>`;
          b.addEventListener('click', e => { e.stopPropagation(); o.onPick(x.id); });
          map.set(x.id, b);
        }
        if (root.children[i] !== b) root.insertBefore(b, root.children[i] || null);
        const img = b.querySelector('img');
        b.classList.toggle('on', !!x.on);
        b.classList.toggle('paused', !!x.paused);
        b.classList.toggle('off', !!x.off);
        b.setAttribute('aria-pressed', String(!!x.on));
        b.title = x.off ? `${x.name}: not sharing` : x.on ? `You're watching ${x.name}` : `Watch ${x.name}`;
        b.style.setProperty('--c', nameColor(x.name || '?'));
        b.querySelector('b').textContent = x.name;
        const src = x.off ? '' : x.still || '';
        if (b._still !== src) { b._still = src; if (src) img.src = src; else img.removeAttribute('src'); img.hidden = !src; }
      });
      root.classList.toggle('none', !list.length);
    }
    return { render };
  }

  /** The sharers in a list of people from the host: [{ id, n, paused }] */
  const sharing = list => list.filter(p => p.scr).map(p => ({ id: p.id, n: cleanName(p.n) || 'Guest', paused: p.scr === 2 }));

  return { capture, canShare, keepsOwnSoundOut, limits, Caster, Watcher, Thumbs, Tiles, cleanStill, sharing, stateOf };
})();
