/* ==========================================================================
   Beam · voice chat
   Mic      a microphone with switchable noise removal and hold-to-talk
   Devices  which microphone and which speaker, by name
   Hub      the host's mixer: everyone hears everyone except themselves
   Faces    who's in the room, and who's talking
   Panel    the voice settings, shared by the PC and the phone
   Menu     the quick list next to the mic button: microphone, speaker, test sound
   All noise removal runs on this device. No voice is sent to any server.
   ========================================================================== */
'use strict';
window.BeamVoice = (function () {
  const { store, svg, nameColor, haptic } = window.BeamSocial;
  const AC = window.AudioContext || window.webkitAudioContext;
  const LIB = 'vendor/noise/', WORKLETS = 'worklets/beam-audio.js';
  const TALKING = 0.011; // about −39 dB
  const RELEASE = 15000; // muted this long → let go of the mic (light off, phone audio back to full quality)

  const MODES = [
    { id: 'off', name: 'Off', sub: 'No clean-up. Good for music or a studio mic.' },
    { id: 'standard', name: 'Standard', sub: 'Your browser\'s own noise removal. Least delay.' },
    { id: 'strong', name: 'Strong', sub: 'AI that removes steady noise like fans and hum.' },
    { id: 'max', name: 'Max', sub: 'A bigger AI that also removes typing and clicks. Slightly more delay and battery.' }
  ];
  const AI = {
    strong: { js: 'rnnoise.js', id: '@sapphi-red/web-noise-suppressor/rnnoise', wasm: () => (simd() ? 'rnnoise_simd.wasm' : 'rnnoise.wasm') },
    max: { js: 'gtcrn.js', id: '@sapphi-red/web-noise-suppressor/gtcrn', wasm: () => 'gtcrn.wasm' }
  };

  const h = (tag, cls, text) => {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  };
  function simd() {
    try { return WebAssembly.validate(new Uint8Array([0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 96, 0, 1, 123, 3, 2, 1, 0, 10, 10, 1, 8, 0, 65, 0, 253, 15, 253, 98, 11])); }
    catch (e) { return false; }
  }

  // ------------------------------------------------------------- loading
  const loaded = new WeakMap(); // context → { url: promise }
  function addModule(ctx, url) {
    if (!ctx.audioWorklet) return Promise.reject(new Error('no AudioWorklet'));
    let m = loaded.get(ctx);
    if (!m) loaded.set(ctx, m = {});
    return m[url] || (m[url] = ctx.audioWorklet.addModule(url).catch(e => { delete m[url]; throw e; }));
  }
  const bins = {};
  function binary(name) {
    return bins[name] || (bins[name] = fetch(LIB + name).then(r => {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      return r.arrayBuffer();
    }).catch(e => { delete bins[name]; throw e; }));
  }
  const MONO = { numberOfInputs: 1, numberOfOutputs: 1, outputChannelCount: [1], channelCount: 1, channelCountMode: 'explicit' };
  async function denoiser(ctx, mode) {
    const m = AI[mode];
    const [wasmBinary] = await Promise.all([binary(m.wasm()), addModule(ctx, LIB + m.js)]);
    return new AudioWorkletNode(ctx, m.id, Object.assign({ processorOptions: { maxChannels: 1, wasmBinary } }, MONO));
  }
  function newContext() {
    try { return new AC({ latencyHint: 'interactive', sampleRate: 48000 }); } // the AI models need 48 kHz
    catch (e) { return new AC(); }
  }
  function meter(ctx, from, fn) {
    const n = new AudioWorkletNode(ctx, 'beam-meter', { numberOfInputs: 1, numberOfOutputs: 0, channelCount: 1, channelCountMode: 'explicit' });
    n.port.onmessage = e => fn(e.data);
    from.connect(n);
    return { stop() { n.port.onmessage = null; try { n.port.postMessage(0); from.disconnect(n); } catch (e) { /* already gone */ } } };
  }

  // ------------------------------------------------------------- which microphone, which speaker
  const tidy = l => String(l || '').replace(/^(Default|Communications) - /, '').replace(/\s*\([0-9a-f]{4}:[0-9a-f]{4}\)/i, '').replace(/\s*\(Bluetooth\)$/i, '').trim();
  // Listed as microphones, but they record what the computer plays (or nothing)
  const NOT_A_MIC = /stereo ?mix|what u hear|wave ?out|loopback|monitor of|cable (output|input|in\b)|vb-?audio|voicemeeter|blackhole|soundflower|steam streaming|virtual/i;
  const WIRELESS = /bluetooth|hands-?free|airpods|buds/i;
  const LIKELY = /webcam|camera|usb|array|built-?in|headset|yeti|r\u00f8de|rode|hyperx|fifine/i;
  const Devices = {
    /** { all: [{ id, name, fake, wireless }], def, com }: def and com are what the system uses by default */
    async list(kind) {
      let l = [];
      try { l = (await navigator.mediaDevices.enumerateDevices()).filter(d => d.kind === kind && d.deviceId && d.label); } catch (e) { /* none */ }
      const real = l.filter(d => d.deviceId !== 'default' && d.deviceId !== 'communications')
        .map(d => ({ id: d.deviceId, name: tidy(d.label), fake: NOT_A_MIC.test(d.label), wireless: WIRELESS.test(d.label) }));
      const same = id => { const a = l.find(d => d.deviceId === id); return (a && real.find(d => d.name === tidy(a.label))) || null; };
      return { all: real, def: same('default'), com: same('communications') };
    },
    /** "Automatic": the system's own choice, unless that isn't a microphone at all */
    auto(l, skip) {
      const ok = d => !!d && !d.fake && !(skip && skip.has(d.id));
      if (!l.def || ok(l.def)) return l.def;
      const score = d => (LIKELY.test(d.name) ? 2 : 0) - (/^line\b|line in/i.test(d.name) ? 3 : 0) - (d.wireless ? 2.5 : 0) + (l.com === d ? 0.5 : 0);
      return l.all.filter(ok).sort((a, b) => score(b) - score(a))[0] || l.def;
    },
    onChange(fn) { try { navigator.mediaDevices.addEventListener('devicechange', fn); } catch (e) { /* noop */ } }
  };

  // Every voice and movie Beam plays goes to the speaker chosen here
  const Speaker = (function () {
    const can = 'setSinkId' in HTMLMediaElement.prototype, els = new Set();
    let id = store.get('beam.speaker', ''), name = store.get('beam.speakerName', ''), there = true;
    async function put(el) {
      if (!can) return;
      const want = there ? id : '';
      if ((el.sinkId || '') === want) return;
      try { await el.setSinkId(want); } catch (e) { try { await el.setSinkId(''); } catch (e2) { /* keeps the old one */ } }
    }
    async function refresh() {
      if (!can || !id) { there = true; els.forEach(put); return; }
      const l = await Devices.list('audiooutput');
      const d = l.all.find(x => x.id === id) || l.all.find(x => x.name === name);
      there = !l.all.length || !!d; // unplugged: use the system's until it's back
      if (d && d.id !== id) { id = d.id; store.set('beam.speaker', id); }
      els.forEach(put);
    }
    Devices.onChange(refresh);
    if (id) refresh();
    let tone = null;
    return {
      can,
      get id() { return id; },
      get name() { return name; },
      get missing() { return !!id && !there; },
      add(el) { els.add(el); put(el); return el; },
      remove(el) { els.delete(el); },
      async set(v, n) { id = v || ''; name = n || ''; store.set('beam.speaker', id); store.set('beam.speakerName', name); await refresh(); },
      /** Two soft notes, so you know where Beam's sound comes out */
      async test() {
        if (!tone) {
          const rate = 24000, len = rate * 0.9 | 0, b = new DataView(new ArrayBuffer(44 + len * 2)), txt = (o, t) => { for (let i = 0; i < t.length; i++) b.setUint8(o + i, t.charCodeAt(i)); };
          txt(0, 'RIFF'); b.setUint32(4, 36 + len * 2, true); txt(8, 'WAVEfmt '); b.setUint32(16, 16, true); b.setUint16(20, 1, true); b.setUint16(22, 1, true);
          b.setUint32(24, rate, true); b.setUint32(28, rate * 2, true); b.setUint16(32, 2, true); b.setUint16(34, 16, true); txt(36, 'data'); b.setUint32(40, len * 2, true);
          for (let i = 0; i < len; i++) {
            const t = i / rate, note = (f, at) => (t < at ? 0 : Math.sin(6.2832 * f * (t - at)) * Math.exp(-(t - at) * 6) * Math.min(1, (t - at) * 90));
            b.setInt16(44 + i * 2, (note(587, 0) + note(880, 0.2)) * 7600, true);
          }
          tone = this.add(new Audio(URL.createObjectURL(new Blob([b], { type: 'audio/wav' }))));
        }
        await put(tone);
        tone.currentTime = 0;
        return tone.play().catch(() => {});
      }
    };
  })();

  // ------------------------------------------------------------- microphone
  /* o: context() → AudioContext, mixed (true: the caller connects mic.out itself),
        onTrack(track or null), onChange(), onLevel(heard by others, raw, cleaned),
        say(text, kind, ms, { label, fn }), choose(): show the list of microphones */
  function Mic(o) {
    const S = Object.assign({ mode: 'strong', gate: false, echo: true, device: '', deviceName: '' }, store.get('beam.voice', {}));
    if (!MODES.some(m => m.id === S.mode)) S.mode = 'strong';
    const st = { on: false, starting: false, blocked: false, used: false, stream: null, track: null, raw: 0, clean: 0, name: '', id: '', peak: 0, silent: false };
    const HUSH = 0.00012; // quieter than any real microphone in any room
    const skip = new Set(); // tried by "Automatic", and nothing came out
    let quietT = null;
    let ctx = null, out = null, dest = null, graph = null, releaseT = null, job = Promise.resolve(), wanted = false, testing = false;

    function ensure() {
      if (!ctx) {
        ctx = o.context();
        out = ctx.createGain();
        out.gain.value = 0;
        if (!o.mixed) {
          dest = ctx.createMediaStreamDestination();
          dest.channelCount = 1;
          out.connect(dest);
        }
      }
      if (ctx.state !== 'running') ctx.resume().catch(() => {});
      return ctx;
    }
    function change() { if (o.onChange) o.onChange(); }

    async function open() {
      const a = {
        echoCancellation: S.echo, noiseSuppression: S.mode === 'standard', autoGainControl: S.mode !== 'off',
        channelCount: { ideal: 1 }, sampleRate: { ideal: 48000 }
      };
      const ask = c => navigator.mediaDevices.getUserMedia({ audio: c });
      const get = async id => {
        try { return await ask(id ? Object.assign({ deviceId: { exact: id } }, a) : a); }
        catch (e) {
          if (e.name === 'NotAllowedError' || e.name === 'SecurityError' || (!id && e.name === 'NotFoundError')) throw e;
          return ask(id ? a : true);
        }
      };
      let l = await Devices.list('audioinput');
      const mine = S.device ? l.all.find(d => d.id === S.device) || l.all.find(d => d.name === S.deviceName) : null;
      const auto = () => { const d = Devices.auto(l, skip); return d && d !== l.def ? d : null; };
      let use = mine || auto(), stream = await get(use && use.id);
      if (!l.all.length) { // a browser hides the names until the first time you allow the microphone
        l = await Devices.list('audioinput');
        use = S.device ? null : auto();
        if (use) { stream.getTracks().forEach(t => t.stop()); stream = await get(use.id); }
      }
      const t = stream.getAudioTracks()[0], now = l.all.find(d => d.name === tidy(t.label));
      st.name = tidy(t.label); st.id = now ? now.id : '';
      if (S.device && !mine && l.all.length) say(`“${S.deviceName || 'Your microphone'}” isn't connected, so Beam uses “${st.name}”`, 'warn', 6000);
      else if (use && !mine && l.def && store.get('beam.micNote', '') !== use.name) {
        store.set('beam.micNote', use.name);
        say(l.def.fake ? `Using “${use.name}”. Your PC's default, “${l.def.name}”, isn't a real microphone.` : `Using “${use.name}”`, 'ok', 9000, CHOOSE);
      }
      return stream;
    }
    const CHOOSE = o.choose ? { label: 'Change', fn: () => o.choose() } : undefined;
    // On, but nothing at all comes in: try the next one, or say so. Never leave someone talking to a dead mic.
    function listen() {
      clearTimeout(quietT);
      quietT = setTimeout(() => {
        if (!st.on || !graph || st.peak > HUSH) return;
        if (ctx && ctx.state !== 'running') { ctx.resume().catch(() => {}); say('Click once inside Beam so your microphone can start', 'warn', 6000); listen(); return; }
        queue(async () => {
          if (!st.on || !graph || st.peak > HUSH) return;
          const was = st.name;
          if (!S.device && st.id) {
            skip.add(st.id);
            const l = await Devices.list('audioinput'), next = Devices.auto(l, skip);
            if (next && !next.fake && !next.wireless && !skip.has(next.id)) {
              await build(); applyMute(); change(); listen();
              say(`No sound came from “${was}”, so Beam switched to “${st.name}”`, 'warn', 9000, CHOOSE);
              return;
            }
          }
          st.silent = true; change();
          say(`Your mic is on, but no sound comes from “${was}”`, 'warn', 12000, o.choose ? { label: 'Choose a mic', fn: () => o.choose() } : undefined);
        }).catch(() => {});
      }, 3800);
    }

    function teardown() {
      if (!graph) return;
      const g = graph;
      graph = null;
      g.meters.forEach(m => m.stop());
      g.nodes.forEach(n => {
        try { n.disconnect(); } catch (e) { /* noop */ }
        if (n.port && n._ai) n.port.postMessage('destroy');
      });
      g.stream.getTracks().forEach(t => { t.onended = null; t.stop(); });
      if (g.copy) g.copy.stop();
      st.stream = null; st.raw = st.clean = 0;
      if (o.onLevel) o.onLevel(0, 0);
    }

    // mic → rumble filter → AI → gate → mute switch → (track or mixer)
    async function build() {
      const c = ensure();
      const stream = await open();
      st.used = true;
      const nodes = [], meters = [];
      let note = '';
      try {
        await addModule(c, WORKLETS).catch(() => { note = 'basic'; });
        const src = c.createMediaStreamSource(stream);
        nodes.push(src);
        let tail = src;
        const add = n => { tail.connect(n); nodes.push(n); tail = n; return n; };
        if (AI[S.mode]) {
          try {
            const ai = await denoiser(c, S.mode);
            ai._ai = true;
            const hp = c.createBiquadFilter();
            hp.type = 'highpass'; hp.frequency.value = 80; hp.Q.value = 0.7;
            add(hp); add(ai);
          } catch (e) {
            console.warn('[beam] noise removal', e);
            note = 'ai';
            // Fall back to the browser's own filter rather than sending a noisy mic
            const t = stream.getAudioTracks()[0];
            t.applyConstraints({ noiseSuppression: true, echoCancellation: S.echo, autoGainControl: true }).catch(() => {});
          }
        }
        if (S.gate && note !== 'basic') add(new AudioWorkletNode(c, 'beam-gate', MONO));
        if (note !== 'basic') {
          st.peak = 0; st.silent = false;
          meters.push(meter(c, src, r => { st.raw = r; if (r > st.peak) st.peak = r; if (st.silent && r > HUSH * 3) { st.silent = false; change(); } }));
          let alive = !nodes.some(n => n._ai), dead = 0;
          meters.push(meter(c, tail, r => {
            st.clean = r;
            // The AI starts up in the background. If this device can't run it, nobody would hear a thing: switch over
            if (r > 0) alive = true;
            else if (!alive && st.raw > TALKING && ++dead === 25) { say('AI noise removal can\'t run on this device, so Standard is on instead', 'warn'); update('mode', 'standard'); }
            if (o.onLevel) o.onLevel(st.on ? r : 0, st.raw, r);
          }));
        }
        teardown();
        tail.connect(out);
        const direct = !o.mixed && tail === src; // nothing to process: skip the audio graph and its delay
        // Others get their own copy, so muting it (or testing the mic) never touches the original
        const track = direct ? stream.getAudioTracks()[0].clone() : dest ? dest.stream.getAudioTracks()[0] : null;
        if (track && direct) track.enabled = false;
        try { if (track) track.contentHint = 'speech'; } catch (e) { /* noop */ }
        graph = { stream, nodes, meters, tail, src, copy: direct ? track : null };
        st.stream = stream;
        stream.getAudioTracks()[0].onended = () => {
          if (!graph || graph.stream !== stream) return;
          const was = st.name;
          queue(async () => {
            if (!st.on) { drop(); return; }
            try { await build(); applyMute(); change(); listen(); say(`“${was}” was disconnected. Beam uses “${st.name}” now.`, 'warn', 6000, CHOOSE); }
            catch (e) { set(false); drop(); say('Your microphone was disconnected', 'warn'); }
          });
        };
        if (track !== st.track) { st.track = track; if (o.onTrack) o.onTrack(track); }
        if (note === 'ai') say('AI noise removal couldn\'t load, so Standard is on instead', 'warn');
      } catch (e) {
        stream.getTracks().forEach(t => t.stop());
        throw e;
      }
    }
    function say(t, k, ms, act) { if (o.say) o.say(t, k, ms, act); }

    function applyMute() { // the actual mute switch
      if (out) out.gain.setTargetAtTime(st.on ? 1 : 0, ctx.currentTime, 0.008);
      if (graph && graph.copy) graph.copy.enabled = st.on;
    }
    function drop() {
      clearTimeout(releaseT);
      if (testing) return;
      teardown();
      if (st.track) { st.track = null; if (o.onTrack) o.onTrack(null); }
      change();
    }
    const queue = fn => (job = job.then(fn, fn));

    function set(on) {
      wanted = !!on;
      clearTimeout(releaseT);
      if (!on) {
        st.on = false; st.starting = false; st.silent = false;
        clearTimeout(quietT);
        applyMute(); change();
        releaseT = setTimeout(() => { if (!st.on) queue(async () => { if (!wanted) drop(); }); }, RELEASE);
        return Promise.resolve(false);
      }
      if (st.blocked) { say('The host muted you', 'warn'); wanted = false; return Promise.resolve(false); }
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia || !AC) { say('This browser can\'t use a microphone here', 'bad'); wanted = false; return Promise.resolve(false); }
      if (graph) { ensure(); st.on = true; applyMute(); change(); listen(); return Promise.resolve(true); }
      st.starting = true; change();
      ensure(); // inside the tap, so the browser lets audio start
      return queue(async () => {
        if (!wanted) return false;
        try { if (!graph) await build(); }
        catch (e) {
          st.starting = false; wanted = false; change();
          say(e.name === 'NotAllowedError' ? 'Allow the microphone for this page, then try again'
            : e.name === 'NotFoundError' ? 'No microphone found' : 'Couldn\'t start the microphone: ' + (e.message || e.name), 'bad');
          return false;
        }
        st.starting = false;
        if (wanted) { st.on = true; listen(); } else set(false);
        applyMute(); change();
        return st.on;
      });
    }
    // Changing a setting while the mic is live swaps the filter underneath it
    function update(k, v) {
      if (S[k] === v) return;
      S[k] = v;
      store.set('beam.voice', S);
      change();
      if (!graph) return;
      queue(async () => {
        try { await build(); applyMute(); change(); if (st.on) listen(); }
        catch (e) { say('Couldn\'t switch: ' + (e.message || e.name), 'bad'); set(false); drop(); }
      });
    }

    // Records the raw mic and the cleaned one side by side, so you can compare them
    async function test(ms, onStep) {
      testing = true;
      clearTimeout(releaseT);
      try {
        await queue(async () => { if (!graph) await build(); });
        if (!graph) throw new Error('No microphone');
        applyMute();
        onStep('rec');
        const rec = node => {
          const d = ctx.createMediaStreamDestination();
          node.connect(d);
          const r = new MediaRecorder(d.stream), parts = [];
          r.ondataavailable = e => parts.push(e.data);
          const done = new Promise(res => { r.onstop = () => { try { node.disconnect(d); } catch (e) { /* rebuilt */ } res(new Blob(parts, { type: r.mimeType })); }; });
          r.start();
          return { stop() { r.stop(); return done; } };
        };
        const a = rec(graph.src), b = rec(graph.tail);
        await new Promise(r => setTimeout(r, ms));
        const [before, after] = await Promise.all([a.stop(), b.stop()]);
        return { before, after };
      } finally {
        testing = false;
        applyMute();
        if (!st.on) releaseT = setTimeout(() => { if (!st.on) drop(); }, 2000);
      }
    }

    return {
      settings: S,
      get on() { return st.on; },
      get starting() { return st.starting; },
      get blocked() { return st.blocked; },
      get ready() { return st.used; },
      /** The microphone in use, by name, and whether nothing comes out of it */
      get name() { return st.name; },
      get silent() { return st.silent; },
      get track() { return st.track; },
      get out() { ensure(); return out; },
      set, test,
      toggle: () => set(!(st.on || st.starting)),
      setMode: m => update('mode', m),
      setGate: b => update('gate', !!b),
      setEcho: b => update('echo', !!b),
      setDevice(d, name) { skip.clear(); S.deviceName = d ? name || '' : ''; if (S.device === (d || '')) store.set('beam.voice', S); update('device', d || ''); },
      block(b) {
        if (st.blocked === !!b) return;
        st.blocked = !!b;
        if (b && (st.on || st.starting)) set(false);
        change();
      }
    };
  }

  // One button, two habits: tap to switch the mic on or off, or hold to talk and let go to mute
  function talkButton(btn, mic) {
    let t0 = 0, wasOn = false, known = true, down = false;
    btn.addEventListener('pointerdown', e => {
      if (e.button > 0) return;
      e.stopPropagation();
      down = true;
      t0 = Date.now(); wasOn = mic.on || mic.starting; known = mic.ready;
      try { btn.setPointerCapture(e.pointerId); } catch (err) { /* noop */ }
      haptic(10);
      if (!wasOn) mic.set(true);
      btn.classList.add('held');
    });
    const up = () => {
      if (!down) return;
      down = false;
      btn.classList.remove('held');
      const held = Date.now() - t0 > 380;
      // The first time, the browser's permission prompt interrupts the press: treat that as a tap
      if (wasOn ? !held : held && known) mic.set(false);
    };
    btn.addEventListener('pointerup', up);
    btn.addEventListener('pointercancel', up);
    btn.addEventListener('click', e => { e.stopPropagation(); if (e.detail === 0) mic.toggle(); }); // keyboard
    btn.addEventListener('contextmenu', e => e.preventDefault());
  }
  // M switches the mic, holding T talks
  function talkKeys(mic, enabled) {
    let held = false;
    const typing = e => { const t = e.target; return !!(t && t.closest && t.closest('input:not([type=checkbox]):not([type=range]), textarea, select, [contenteditable]')); };
    window.addEventListener('keydown', e => {
      if (e.repeat || e.ctrlKey || e.metaKey || e.altKey || typing(e) || !enabled()) return;
      if (e.code === 'KeyM') mic.toggle();
      else if (e.code === 'KeyT' && !mic.on) { held = true; mic.set(true); }
    });
    const end = () => { if (held) { held = false; mic.set(false); } };
    window.addEventListener('keyup', e => { if (e.code === 'KeyT') end(); });
    window.addEventListener('blur', end);
  }

  const quant = r => (r < 0.002 ? 0 : Math.max(0, Math.min(9, Math.round((20 * Math.log10(r) + 54) / 4.6))));

  // Turns a stream of loudness readings into "talking" with a little patience between words
  function Speakers(onChange) {
    const seen = new Map();
    let talking = false;
    return {
      put(id, r) {
        const now = Date.now(), s = seen.get(id) || { lv: 0, at: 0 };
        s.lv = quant(r);
        if (r > TALKING) s.at = now;
        seen.set(id, s);
        let any = false;
        seen.forEach(x => { if (now - x.at < 650) any = true; });
        if (any !== talking) { talking = any; onChange(any); }
      },
      drop(id) { seen.delete(id); },
      levels() {
        const now = Date.now(), o = {};
        seen.forEach((s, id) => { if (now - s.at < 350) o[id] = Math.max(1, s.lv); });
        return o;
      },
      get talking() { return talking; }
    };
  }

  // ------------------------------------------------------------- host mixer
  /* o: onLevels({id: 1–9}), onTalking(bool), onMic(), onMicLevel(clean, raw), say() */
  function Hub(o) {
    const peers = new Map();
    let ctx = null, last = 0, sent = false, volume = store.get('beam.voiceVol', 1);
    const speakers = Speakers(b => o.onTalking(b));

    function context() {
      if (!ctx) {
        ctx = newContext();
        addModule(ctx, WORKLETS).catch(() => {});
        // Browsers keep audio off until the first click on the page
        const wake = () => {
          if (ctx.state !== 'running') ctx.resume().catch(() => {});
          peers.forEach(p => { if (p.el && p.el.paused) p.el.play().catch(() => {}); });
        };
        ['pointerdown', 'keydown'].forEach(ev => window.addEventListener(ev, wake, true));
      }
      return ctx;
    }
    function heard(id, r) {
      speakers.put(id, r);
      const now = performance.now();
      if (now - last < 75) return;
      last = now;
      const l = speakers.levels(), any = Object.keys(l).length > 0;
      if (any || sent) o.onLevels(l);
      sent = any;
    }
    const mic = Mic({ context, mixed: true, onChange: o.onMic, onLevel: (live, raw, clean) => { heard('host', live); o.onMicLevel(clean || 0, raw || 0); }, say: o.say, choose: o.choose });

    function apply(p) {
      if (p.el) { p.el.muted = p.blocked; try { p.el.volume = Math.min(1, volume); } catch (e) { /* noop */ } }
      if (p.gain) p.gain.gain.setTargetAtTime(p.blocked ? 0 : 1, ctx.currentTime, 0.01);
    }
    function unhook(p) {
      if (p.meter) p.meter.stop();
      [p.src, p.gain].forEach(n => { if (n) { try { n.disconnect(); } catch (e) { /* noop */ } } });
      if (p.el) { Speaker.remove(p.el); p.el.pause(); p.el.srcObject = null; }
      p.src = p.gain = p.el = p.meter = null;
    }
    return {
      mic,
      /** The mix this viewer should hear: everyone but them. Returns a track. */
      add(id) {
        let p = peers.get(id);
        if (p) return p.track;
        const c = context();
        p = { bus: c.createMediaStreamDestination(), blocked: false };
        p.bus.channelCount = 1;
        p.track = p.bus.stream.getAudioTracks()[0];
        try { p.track.contentHint = 'speech'; } catch (e) { /* noop */ }
        mic.out.connect(p.bus);
        peers.forEach(q => { if (q.gain) q.gain.connect(p.bus); });
        peers.set(id, p);
        return p.track;
      },
      /** A viewer's voice has arrived: play it here and mix it for the others */
      async voice(id, track) {
        const p = peers.get(id);
        if (!p) return;
        unhook(p);
        const c = context(), stream = new MediaStream([track]);
        // Played by a plain element, so echo cancellation knows about it
        p.el = Speaker.add(new Audio());
        p.el.srcObject = stream;
        p.el.autoplay = true;
        p.el.play().catch(() => {});
        p.src = c.createMediaStreamSource(stream);
        p.gain = c.createGain();
        p.src.connect(p.gain);
        peers.forEach(q => { if (q !== p) p.gain.connect(q.bus); });
        apply(p);
        const gain = p.gain;
        try { await addModule(c, WORKLETS); } catch (e) { return; }
        if (p.gain === gain && peers.get(id) === p) p.meter = meter(c, gain, r => heard(p.name || id, r));
      },
      /** Levels are reported under this id (the viewer's stable one) */
      name(id, stable) { const p = peers.get(id); if (p) p.name = stable; },
      remove(id) {
        const p = peers.get(id);
        if (!p) return;
        peers.delete(id);
        unhook(p);
        speakers.drop(p.name || id);
        try { mic.out.disconnect(p.bus); } catch (e) { /* noop */ }
        peers.forEach(q => { if (q.gain) { try { q.gain.disconnect(p.bus); } catch (e) { /* noop */ } } });
      },
      block(id, on) { const p = peers.get(id); if (p) { p.blocked = !!on; if (ctx) apply(p); } },
      get volume() { return volume; },
      set volume(v) { volume = v; store.set('beam.voiceVol', v); peers.forEach(p => { if (ctx) apply(p); }); },
      get asleep() { return !!ctx && ctx.state !== 'running'; }
    };
  }

  // ------------------------------------------------------------- viewer side
  /* o: setTrack(track), onMic(), say() */
  function Talk(o) {
    let ctx = null;
    const el = Speaker.add(new Audio());
    el.autoplay = true;
    el.setAttribute('playsinline', '');
    const mic = Mic({ context: () => ctx || (ctx = newContext()), mixed: false, onTrack: o.setTrack, onChange: o.onMic, onLevel: o.onLevel, say: o.say, choose: o.choose });
    let vol = store.get('beam.voiceVol', 1), settable = true;
    try { el.volume = 0.5; settable = el.volume === 0.5; el.volume = vol; } catch (e) { settable = false; }
    return {
      mic, el, volumeWorks: settable,
      /** Call inside a tap: phones only allow sound that a tap started */
      unlock() {
        if (el.srcObject) return;
        el.src = 'data:audio/wav;base64,UklGRiQAAABXQVZFZm10IBAAAAABAAEAQB8AAEAfAAABAAgAZGF0YQAAAAA=';
        el.play().catch(() => {});
      },
      hear(track) {
        el.removeAttribute('src');
        el.srcObject = track ? new MediaStream([track]) : null;
        if (track) el.play().catch(() => {});
      },
      nudge() { if (el.srcObject && el.paused) el.play().catch(() => {}); },
      get volume() { return vol; },
      set volume(v) { vol = v; store.set('beam.voiceVol', v); try { el.volume = v; } catch (e) { /* noop */ } }
    };
  }

  // ------------------------------------------------------------- faces
  const MIC_ON = '<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5 11a7 7 0 0 0 14 0M12 18v3"/>';
  const MIC_OFF = '<path d="M9 9v2a3 3 0 0 0 5 2.2M15 10V6a3 3 0 0 0-5.7-1.3M5 11a7 7 0 0 0 11.3 5.5M19 11a7 7 0 0 1-.6 2.8M12 18v3M4 4l16 16"/>';
  const first = s => (Array.from(s || '?')[0] || '?').toUpperCase();

  /* o: me (id), quiet (only show people whose mic is on), onTap(person) */
  function Faces(root, o) {
    root.classList.add('faces');
    const map = new Map();
    function render(list) {
      const show = list.filter(p => !o.quiet || p.mic);
      const ids = new Set(show.map(p => p.id));
      map.forEach((f, id) => {
        if (ids.has(id)) return;
        map.delete(id);
        f.classList.add('out');
        setTimeout(() => f.remove(), 240);
      });
      show.forEach(p => {
        let f = map.get(p.id);
        if (!f) {
          f = h(o.onTap && p.id !== o.me ? 'button' : 'div', 'face');
          if (f.tagName === 'BUTTON') { f.type = 'button'; f.addEventListener('click', e => { e.stopPropagation(); o.onTap(f._p); }); }
          f.innerHTML = '<span class="face-av"><i></i><b></b><em></em></span><span class="face-n"></span>';
          map.set(p.id, f);
          root.appendChild(f);
        }
        f._p = p;
        const name = p.id === o.me ? 'You' : p.n || 'Guest';
        f.style.setProperty('--c', nameColor(p.n || 'Guest'));
        f.querySelector('b').textContent = first(p.n || 'Guest');
        f.querySelector('.face-n').textContent = name;
        f.querySelector('em').innerHTML = svg(p.mic && !p.blk ? MIC_ON : MIC_OFF);
        f.classList.toggle('mic', !!p.mic && !p.blk);
        f.classList.toggle('blk', !!p.blk);
        if (o.onTap && p.id !== o.me) f.title = p.blk ? `Let ${name} talk` : `Mute ${name} for everyone`;
        if (!(p.mic && !p.blk)) f.classList.remove('talk');
      });
      root.classList.toggle('none', !show.length);
    }
    return {
      render,
      tap(id) { const f = map.get(id); if (f && o.onTap && id !== o.me) o.onTap(f._p); },
      levels(l) {
        map.forEach((f, id) => {
          const v = l[id] | 0;
          f.classList.toggle('talk', v > 0);
          f.style.setProperty('--lv', (v / 9).toFixed(2));
        });
        root.classList.toggle('talking', Object.keys(l).length > 0);
      }
    };
  }

  // ------------------------------------------------------------- settings panel
  const quietly = async () => { // names are hidden until the microphone was allowed once
    try { (await navigator.mediaDevices.getUserMedia({ audio: true })).getTracks().forEach(t => t.stop()); return true; } catch (e) { return false; }
  };
  const bar = r => (r < 0.0008 ? 0 : Math.max(0, Math.min(1, (20 * Math.log10(r) + 62) / 56)));

  /* o: mic, rows: [{title, sub, get, set}], sliders: [{title, get, set}], keys: bool, say(),
        full (everything open, for a settings page), speaker (the phone app's own chooser) */
  function Panel(root, o) {
    const mic = o.mic, S = mic.settings;
    root.classList.add('vp');
    root.classList.toggle('full', !!o.full);
    root.innerHTML = `
      <div class="field"><label><span>Microphone</span><select class="vp-dev"></select></label></div>
      <div class="vp-meter" aria-hidden="true"><i class="raw"></i><i class="clean"></i></div>
      <div class="vp-cap"><span class="vp-state"></span><span class="vp-key"><i class="raw"></i>Mic <i class="clean"></i>What others hear</span></div>
      <div class="field vp-out"><label><span>Speaker</span></label><div class="vp-outrow"><select class="vp-spk" aria-label="Speaker"></select><button type="button" class="btn btn-ghost" data-tone>Test</button></div></div>
      <div class="field"><span class="lbl">Noise removal</span><div class="seg vp-modes"></div><p class="vp-sub"></p></div>
      <div class="vp-test"><button type="button" class="btn btn-ghost btn-sm" data-t="go">${svg(MIC_ON)}<span>Test my mic</span></button>
        <button type="button" class="btn btn-ghost btn-sm" data-t="before" hidden>Before</button><button type="button" class="btn btn-ghost btn-sm" data-t="after" hidden>After</button></div>
      <${o.full ? 'div' : 'details'} class="vp-more">${o.full ? '' : '<summary>More voice settings<svg class="chev" viewBox="0 0 24 24"><path d="M6 9l6 6 6-6"/></svg></summary>'}<div class="vp-body">
        <div class="vp-rows"></div></div></${o.full ? 'div' : 'details'}>`;
    const q = s => root.querySelector(s);
    const raw = q('.vp-meter .raw'), clean = q('.vp-meter .clean'), stateEl = q('.vp-state'), sub = q('.vp-sub');

    MODES.forEach(m => {
      const b = h('button', '', m.name);
      b.type = 'button';
      b.dataset.v = m.id;
      b.addEventListener('click', () => { mic.setMode(m.id); });
      q('.vp-modes').appendChild(b);
    });
    const rows = [
      { title: 'Noise gate', sub: 'Full silence between sentences', get: () => S.gate, set: v => mic.setGate(v) },
      { title: 'Echo cancellation', sub: 'Keep on unless everyone wears headphones', get: () => S.echo, set: v => mic.setEcho(v) }
    ].concat(o.rows || []);
    const checks = rows.map(r => {
      const row = h('div', 'toggle-row');
      row.innerHTML = '<div><div class="t-title"></div><div class="t-sub"></div></div><label class="switch"><input type="checkbox"><span></span></label>';
      row.querySelector('.t-title').textContent = r.title;
      row.querySelector('.t-sub').textContent = r.sub;
      const c = row.querySelector('input');
      c.setAttribute('aria-label', r.title);
      c.addEventListener('change', () => r.set(c.checked));
      q('.vp-rows').appendChild(row);
      return () => { c.checked = !!r.get(); };
    });
    (o.sliders || []).forEach(s => {
      const f = h('div', 'field vp-vol');
      f.innerHTML = '<label><span></span><span class="val"></span></label><input type="range" min="0" max="1" step="0.01">';
      f.querySelector('label span').textContent = s.title;
      const r = f.querySelector('input'), v = f.querySelector('.val');
      r.setAttribute('aria-label', s.title);
      const show = () => { v.textContent = Math.round(r.value * 100) + '%'; r.style.setProperty('--p', r.value * 100 + '%'); };
      r.value = s.get();
      r.addEventListener('input', () => { show(); s.set(Number(r.value)); });
      show();
      if (s.bind) s.bind(v => { if (!r.matches(':active')) { r.value = v; show(); } });
      q('.vp-body').prepend(f);
    });

    const dev = q('.vp-dev'), spk = q('.vp-spk'), out = q('.vp-out');
    function fill(sel, l, auto, now) {
      sel.textContent = '';
      sel.add(new Option(auto, ''));
      l.all.slice().sort((a, b) => a.fake - b.fake).forEach(d => sel.add(new Option(d.name, d.id)));
      if (now && ![...sel.options].some(x => x.value === now.id)) sel.add(new Option(now.name + ' (not connected)', now.id));
      sel.value = now ? now.id : '';
      if (sel.selectedIndex < 0) sel.selectedIndex = 0;
    }
    async function devices() {
      const l = await Devices.list('audioinput'), a = Devices.auto(l);
      fill(dev, l, a ? `Automatic · ${a.name}` : 'Automatic', S.device ? { id: S.device, name: S.deviceName || 'Your microphone' } : null);
      if (!l.all.length && !mic.ready) dev.add(new Option('Show my microphones…', '?'));
      if (Speaker.can) {
        const s = await Devices.list('audiooutput');
        fill(spk, s, s.def ? `Automatic · ${s.def.name}` : 'Automatic', Speaker.id ? { id: Speaker.id, name: Speaker.name || 'Your speaker' } : null);
      } else if (o.speaker) {
        spk.hidden = true;
        const b = q('[data-tone]'); b.textContent = 'Choose where sound comes out'; b.classList.add('btn-block');
      } else out.hidden = true;
    }
    dev.addEventListener('change', async () => {
      if (dev.value === '?') { await quietly(); devices(); return; }
      mic.setDevice(dev.value, dev.value ? dev.selectedOptions[0].text : '');
    });
    spk.addEventListener('change', () => Speaker.set(spk.value, spk.value ? spk.selectedOptions[0].text : ''));
    q('[data-tone]').addEventListener('click', () => { if (Speaker.can) Speaker.test(); else if (o.speaker) o.speaker(); });
    Devices.onChange(devices);
    devices();

    // Before / after test
    const go = q('[data-t=go]'), players = {};
    let playing = null;
    const quiet = () => { if (playing) { playing.pause(); playing = null; } root.querySelectorAll('[data-t]').forEach(b => b.classList.remove('active')); };
    go.addEventListener('click', async () => {
      if (go.disabled) return;
      quiet();
      go.disabled = true;
      const label = go.querySelector('span');
      const stop = () => { go.disabled = false; go.classList.remove('rec'); label.textContent = 'Test again'; };
      label.textContent = 'Starting…';
      try {
        const r = await mic.test(4000, () => { go.classList.add('rec'); label.textContent = 'Say something…'; });
        ['before', 'after'].forEach(k => {
          if (players[k]) URL.revokeObjectURL(players[k].src);
          if (players[k]) Speaker.remove(players[k]);
          players[k] = Speaker.add(new Audio(URL.createObjectURL(r[k])));
          players[k].onended = quiet;
          q(`[data-t=${k}]`).hidden = false;
        });
        stop();
        play('after');
      } catch (e) {
        stop();
        if (o.say) o.say(e.name === 'NotAllowedError' ? 'Allow the microphone for this page, then try again' : 'Couldn\'t test the microphone', 'bad');
      }
    });
    function play(k) {
      quiet();
      playing = players[k];
      playing.currentTime = 0;
      playing.play().catch(() => {});
      q(`[data-t=${k}]`).classList.add('active');
    }
    ['before', 'after'].forEach(k => q(`[data-t=${k}]`).addEventListener('click', () => play(k)));

    let shown = '';
    function sync() {
      const key = [S.device, mic.name].join('|');
      if (key !== shown) { shown = key; devices(); }
      root.querySelectorAll('.vp-modes button').forEach(b => b.classList.toggle('on', b.dataset.v === S.mode));
      sub.textContent = MODES.find(m => m.id === S.mode).sub;
      checks.forEach(f => f());
      stateEl.textContent = mic.blocked ? 'Muted by the host' : mic.starting ? 'Starting…' : mic.silent ? 'No sound from this microphone' : mic.on ? 'You\'re live' : o.keys ? 'Mic off · M to switch, hold T to talk' : 'Mic off · tap it, or hold to talk';
      root.classList.toggle('live', mic.on && !mic.silent);
      root.classList.toggle('dead', mic.silent);
    }
    sync();
    return {
      sync, devices,
      level(clean_, raw_) {
        raw.style.transform = `scaleX(${bar(raw_).toFixed(3)})`;
        clean.style.transform = `scaleX(${bar(clean_).toFixed(3)})`;
      }
    };
  }

  // ------------------------------------------------------------- quick menu next to the mic button
  /* o: mic, root (where it may appear, for full screen), more(): the full settings, speaker (the phone app's own chooser) */
  function Menu(o) {
    const mic = o.mic, S = mic.settings;
    let box = null, anchor = null, lv = null;
    const OK = '<path d="M5 12.5l4.5 4.5L19 7.5"/>';
    function row(name, note, on, fn, dim) {
      const b = h('button', 'am-i' + (on ? ' on' : '') + (dim ? ' dim' : '')), t = h('span');
      b.type = 'button'; b.setAttribute('role', 'menuitemradio'); b.setAttribute('aria-checked', String(!!on));
      b.innerHTML = svg(OK);
      t.append(h('b', '', name)); if (note) t.append(h('small', '', note));
      b.append(t);
      b.addEventListener('click', fn);
      return b;
    }
    async function render() {
      const to = box;
      if (!to) return;
      const l = await Devices.list('audioinput'), s = Speaker.can ? await Devices.list('audiooutput') : null;
      if (box !== to) return;
      const top = to.scrollTop, f = document.createDocumentFragment(), head = t => f.append(h('div', 'am-h', t));
      const a = Devices.auto(l);
      head('Microphone');
      const m = h('div', 'am-lv'); lv = h('i'); m.append(lv); f.append(m);
      const use = (id, name) => { mic.setDevice(id, name); render(); };
      f.append(row('Automatic', a ? a.name : 'What your device uses', !S.device, () => use('', '')));
      l.all.slice().sort((x, y) => x.fake - y.fake).forEach(d => f.append(row(d.name, d.fake ? 'Records the computer\'s sound, not your voice' : d.wireless ? 'Makes these earphones sound like a phone call' : /^speakerphone/i.test(d.name) ? 'Voices play out loud' : /earpiece/i.test(d.name) ? 'Voices play at your ear' : mic.silent && mic.name === d.name ? 'No sound comes from it' : '', S.device === d.id, () => use(d.id, d.name), d.fake)));
      if (!l.all.length && !mic.ready) f.append(row('Show my microphones', 'Needs your permission first', false, async () => { await quietly(); render(); }));
      if (s && s.all.length) {
        head('Speaker');
        const out = (id, name) => { Speaker.set(id, name).then(render); };
        f.append(row('Automatic', s.def ? s.def.name : 'What your device uses', !Speaker.id, () => out('', '')));
        s.all.slice().sort((x, y) => x.fake - y.fake).forEach(d => f.append(row(d.name, '', Speaker.id === d.id, () => out(d.id, d.name), d.fake)));
      }
      const foot = h('div', 'am-f'), btn = (t, fn) => { const b = h('button', 'btn btn-ghost btn-sm', t); b.type = 'button'; b.addEventListener('click', fn); foot.append(b); };
      if (Speaker.can) btn('Test sound', () => Speaker.test()); else if (o.speaker) btn('Speaker…', () => { close(); o.speaker(); });
      if (o.more) btn('All voice settings', () => { close(); o.more(); });
      f.append(foot);
      to.replaceChildren(f);
      to.scrollTop = top;
      place();
    }
    function place() {
      if (!box) return;
      const small = innerWidth < 620;
      box.classList.toggle('as-sheet', small);
      if (small) { box.style.left = box.style.bottom = box.style.maxHeight = ''; return; }
      const r = anchor.getBoundingClientRect();
      box.style.left = Math.max(10, Math.min(innerWidth - 330, r.left)) + 'px';
      box.style.bottom = innerHeight - r.top + 10 + 'px';
      box.style.maxHeight = Math.max(200, r.top - 24) + 'px';
    }
    const away = e => { if (box && !box.contains(e.target) && !anchor.contains(e.target)) close(); };
    const esc = e => { if (e.key === 'Escape') { e.stopPropagation(); close(); } };
    function close() {
      if (!box) return;
      const b = box;
      box = lv = null;
      anchor.classList.remove('active');
      document.removeEventListener('pointerdown', away, true); document.removeEventListener('keydown', esc, true); window.removeEventListener('resize', place);
      b.classList.remove('show');
      setTimeout(() => b.remove(), 180);
    }
    async function open(at) {
      if (box) { close(); return; }
      anchor = at;
      box = h('div', 'am'); box.setAttribute('role', 'menu');
      box.addEventListener('click', e => e.stopPropagation());
      (o.root || document.body).append(box);
      at.classList.add('active');
      document.addEventListener('pointerdown', away, true); document.addEventListener('keydown', esc, true); window.addEventListener('resize', place);
      await render();
      if (box) { void box.offsetWidth; box.classList.add('show'); }
    }
    Devices.onChange(render);
    return { toggle: open, close, render, get isOpen() { return !!box; }, level(raw) { if (lv) lv.style.transform = `scaleX(${bar(raw).toFixed(3)})`; } };
  }

  return { MODES, Mic, Hub, Talk, Faces, Panel, Menu, Devices, Speaker, Speakers, talkButton, talkKeys, MIC_ON, MIC_OFF, _: { denoiser, newContext, addModule, meter, WORKLETS } };
})();
