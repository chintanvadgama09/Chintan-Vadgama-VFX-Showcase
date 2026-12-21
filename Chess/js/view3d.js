/* The 3D board. It only draws: the rules, the clock and the online game live in app.js, which is why
   one player can use 3D while the other uses 2D. Three.js (MIT) is fetched the first time 3D is opened.
   Moves go into a queue. If a new move arrives while an animation is still playing, the rest of that
   animation is fast-forwarded, so the show never holds up the game. The gags are in gags3d.js. */
(function () {
  'use strict';
  const LIBS = ['https://unpkg.com/three@0.160.0/build/three.min.js', 'https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.min.js'];
  const LIB_HASH = 'sha384-qOkzR5Ke/XkQxuGVJ9hpFEpDlcoLtWwVYhnJf06cLIZa2vaIptSqaubivErzmD5O';
  const PI = Math.PI, clamp = (v, a, b) => Math.max(a, Math.min(b, v)), mix = (a, b, t) => a + (b - a) * t;
  const rand = (a, b) => a + Math.random() * (b - a);
  const angleTo = (a, b) => { let d = (b - a) % (2 * PI); if (d > PI) d -= 2 * PI; if (d < -PI) d += 2 * PI; return d; };

  const V = { on: false, force: null, onCamera: null, onLost: null };
  const cfg = { speed: 1, finish: 'toy', faces: true, gags: true, cine: true, reduced: false, clock: false, coords: true, hl: 0.1 };
  let T, G, renderer, scene, camera, host, ray, raf = 0, last = 0, time = 0;

  const FINISH = {
    toy: { w: { color: '#FFE9C9', roughness: 0.3 }, b: { color: '#2E2734', roughness: 0.27 } },
    wood: { w: { color: '#F0C58A', roughness: 0.4, grain: true }, b: { color: '#74402A', roughness: 0.36, grain: true } },
    metal: { w: { color: '#F3C65E', roughness: 0.22, metalness: 1 }, b: { color: '#5D6A82', roughness: 0.27, metalness: 1 } },
    jelly: { w: { color: '#FFAFC6', roughness: 0.06, clearcoat: 1, opacity: 0.84 }, b: { color: '#5A3DDB', roughness: 0.06, clearcoat: 1, opacity: 0.84 } },
  };

  /* ================= TIME: tweens, waits, hit-stop ================= */
  const tweens = new Set();
  let epoch = 0, hurry = 1, slow = 1, frozen = 0;
  const ease = {
    lin: (t) => t, in: (t) => t * t, in3: (t) => t * t * t, out: (t) => 1 - (1 - t) * (1 - t), out3: (t) => 1 - Math.pow(1 - t, 3),
    io: (t) => (t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2),
    back: (t) => 1 + 2.7 * Math.pow(t - 1, 3) + 1.7 * Math.pow(t - 1, 2),
    elastic: (t) => (t <= 0 ? 0 : t >= 1 ? 1 : Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * (2 * PI / 3)) + 1),
    bounce: (t) => { const n = 7.5625, d = 2.75; if (t < 1 / d) return n * t * t; if (t < 2 / d) return n * (t -= 1.5 / d) * t + 0.75; if (t < 2.5 / d) return n * (t -= 2.25 / d) * t + 0.9375; return n * (t -= 2.625 / d) * t + 0.984375; },
  };
  const tw = (ms, fn, e = ease.lin) => new Promise((res) => { tweens.add({ t: 0, d: Math.max(1, ms), fn, e, res }); });
  const wait = (ms) => tw(ms, () => {});
  function stepTweens(ms) {
    for (const w of [...tweens]) {
      w.t += ms;
      const k = Math.min(1, w.t / w.d);
      try { w.fn(w.e(k), k); } catch (err) { console.error(err); }
      if (k >= 1) { tweens.delete(w); w.res(); }
    }
  }
  const hit = (ms) => { if (hurry === 1 && !cfg.reduced) frozen = ms; };

  /* ================= SCENE ================= */
  const pos = (sq) => new T.Vector3((sq & 7) - 3.5, 0, (sq >> 3) - 3.5);
  let tiles, tileAt = [], tileCol = [], tileWant = [], tileHide = new Set(), tilesDirty = true, frameMat, labels, floor, key, spot, flash, hemi, grain, ao, dots;
  const waves = [];
  let piecesG, tempG;
  const KEY = 2.9, HEMI = 0.3;

  function canvasTex(w, h, draw) {
    const c = document.createElement('canvas');
    c.width = w; c.height = h;
    draw(c.getContext('2d'), w, h);
    const t = new T.CanvasTexture(c);
    t.colorSpace = T.SRGBColorSpace;
    t.anisotropy = 4;
    return t;
  }
  function roundRect(w, r) {
    const s = new T.Shape(), a = w / 2;
    s.moveTo(-a + r, -a); s.lineTo(a - r, -a); s.absarc(a - r, -a + r, r, -PI / 2, 0); s.lineTo(a, a - r); s.absarc(a - r, a - r, r, 0, PI / 2);
    s.lineTo(-a + r, a); s.absarc(-a + r, a - r, r, PI / 2, PI); s.lineTo(-a, -a + r); s.absarc(-a + r, -a + r, r, PI, PI * 1.5);
    return s;
  }
  function slab(w, r, depth, bevel, bevelSegments = 3, curveSegments = 6) { // flat rounded box whose top is at y = 0
    return new T.ExtrudeGeometry(roundRect(w - bevel * 2, r), { depth, bevelEnabled: true, bevelSize: bevel, bevelThickness: bevel, bevelSegments, curveSegments })
      .rotateX(-PI / 2).translate(0, -depth - bevel, 0);
  }

  /** soft studio lighting for reflections, built from a few glowing panels */
  function studio() {
    const s = new T.Scene(), box = (w, h, d, x, y, z, c, i, side) => {
      const m = new T.Mesh(new T.BoxGeometry(w, h, d), new T.MeshBasicMaterial({ color: new T.Color(c).multiplyScalar(i), side: side || T.FrontSide }));
      m.position.set(x, y, z); s.add(m);
    };
    box(24, 16, 24, 0, 4, 0, '#CDBFAF', 0.26, T.BackSide);
    box(9, 0.2, 7, 0, 11.5, 0, '#FFFFFF', 3.6);
    box(0.2, 6, 8, -11.5, 5, 2, '#FFE3C4', 4.2);
    box(0.2, 5, 5, 11.5, 5, -3, '#CFE0FF', 3);
    box(7, 4, 0.2, 2, 5, 11.5, '#FFFFFF', 1.8);
    const gen = new T.PMREMGenerator(renderer), env = gen.fromScene(s, 0.03).texture;
    gen.dispose();
    return env;
  }

  function build() {
    Models3D.init(T);
    renderer = new T.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' });
    renderer.setClearColor(0, 0);
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = T.PCFShadowMap;
    renderer.shadowMap.autoUpdate = false;
    renderer.toneMapping = T.ACESFilmicToneMapping;
    renderer.localClippingEnabled = true;
    renderer.domElement.addEventListener('webglcontextlost', (e) => { e.preventDefault(); if (V.on && V.onLost) V.onLost(); });
    scene = new T.Scene();
    scene.environment = studio();
    camera = new T.PerspectiveCamera(25, 1, 0.1, 140);
    ray = new T.Raycaster();

    hemi = new T.HemisphereLight('#FFF6EA', '#A87C5A', HEMI);
    key = new T.DirectionalLight('#FFEACF', KEY);
    key.position.set(-6.5, 10, 3.2);
    key.castShadow = true;
    const small = matchMedia('(pointer: coarse)').matches;
    key.shadow.mapSize.setScalar(small ? 1024 : 2048);
    Object.assign(key.shadow.camera, { left: -7.5, right: 7.5, top: 7.5, bottom: -7.5, near: 1, far: 30 });
    key.shadow.bias = -0.0004; key.shadow.normalBias = 0.025; key.shadow.radius = 2.4;
    // the flash is always in the scene (at zero) because adding lights later would stall the game
    spot = new T.SpotLight('#FFF3D6', 0, 30, 0.22, 0.6, 0);
    flash = new T.PointLight('#FFB070', 0, 7, 1.4);
    scene.add(hemi, key, spot, spot.target, flash);

    grain = canvasTex(256, 256, (c, w, h) => {
      c.fillStyle = '#fff'; c.fillRect(0, 0, w, h);
      for (let i = 0; i < 170; i++) {
        c.strokeStyle = `rgba(90,55,25,${rand(0.02, 0.1)})`; c.lineWidth = rand(0.6, 3);
        const x = rand(0, w), a = rand(2, 9), f = rand(0.01, 0.03);
        c.beginPath(); for (let y = 0; y <= h; y += 8) c.lineTo(x + Math.sin(y * f + i) * a, y); c.stroke();
      }
    });
    grain.wrapS = grain.wrapT = T.RepeatWrapping;

    tiles = new T.InstancedMesh(slab(0.99, 0.035, 0.1, 0.014, 1, 2), new T.MeshStandardMaterial({ map: grain, roughness: 0.5, envMapIntensity: 0.7 }), 64);
    tiles.receiveShadow = true;
    tiles.frustumCulled = false;
    for (let i = 0; i < 64; i++) { tileCol[i] = new T.Color(); tileWant[i] = new T.Color(); tiles.setColorAt(i, tileCol[i]); }
    frameMat = new T.MeshStandardMaterial({ map: grain, roughness: 0.36 });
    const frame = new T.Mesh(slab(9.2, 0.26, 0.28, 0.06), frameMat);
    frame.position.y = -0.016; frame.castShadow = frame.receiveShadow = true;
    labels = new T.Mesh(new T.PlaneGeometry(9.2, 9.2).rotateX(-PI / 2), new T.MeshBasicMaterial({ transparent: true, depthWrite: false }));
    labels.position.y = -0.012;
    floor = new T.Mesh(new T.PlaneGeometry(60, 60).rotateX(-PI / 2), new T.ShadowMaterial({ opacity: 0.2 }));
    floor.position.y = -0.42; floor.receiveShadow = true;

    const soft = canvasTex(128, 128, (c) => {
      const g = c.createRadialGradient(64, 64, 8, 64, 64, 62);
      g.addColorStop(0, 'rgba(30,14,4,.62)'); g.addColorStop(0.55, 'rgba(30,14,4,.34)'); g.addColorStop(1, 'rgba(30,14,4,0)');
      c.fillStyle = g; c.fillRect(0, 0, 128, 128);
    });
    ao = new T.InstancedMesh(new T.PlaneGeometry(1, 1).rotateX(-PI / 2), new T.MeshBasicMaterial({ map: soft, transparent: true, depthWrite: false, toneMapped: false }), 80);
    ao.frustumCulled = false; ao.renderOrder = 1;

    dots = new T.Group();
    piecesG = new T.Group(); tempG = new T.Group();
    scene.add(tiles, frame, labels, floor, ao, dots, piecesG, tempG);
    Object.values(POOLS).forEach((p) => p.init());
    G = Gags3D(K);

    // compile the cut-in-half and see-through shaders now, so the first gag does not stutter
    const warm = new T.Group();
    ['w', 'b'].forEach((c) => {
      const m = makeMats(c);
      Object.values(m).forEach((x) => { x.clippingPlanes = [new T.Plane(new T.Vector3(0, 1, 0), 100)]; warm.add(new T.Mesh(Models3D.geometry('p'), x)); });
    });
    warm.scale.setScalar(0.0001); warm.position.y = -50;
    scene.add(warm);
    fitCamera();
    renderer.compile(scene, camera); // once with the spotlight of the closing scene, once without
    spot.visible = false;
    renderer.compile(scene, camera);
  }

  const baseExposure = () => (cfg.dark ? 0.82 : 0.94);
  function paintBoard() {
    const css = getComputedStyle(document.documentElement), v = (n) => css.getPropertyValue(n).trim();
    const light = new T.Color(v('--light') || '#EBD9BC'), dark = new T.Color(v('--dark') || '#B88A62');
    const rgb = (v('--hl-rgb') || '255,196,0').split(',').map(Number);
    const hl = new T.Color().setRGB(rgb[0] / 255, rgb[1] / 255, rgb[2] / 255, T.SRGBColorSpace);
    cfg.colors = { light, dark, hl, red: new T.Color('#E5383B'), green: new T.Color('#2F9E6E') };
    frameMat.color.copy(dark).lerp(new T.Color('#2A1A10'), 0.62);
    const ink = '#' + light.clone().lerp(dark, 0.25).getHexString();
    if (labels.material.map) labels.material.map.dispose();
    labels.material.map = canvasTex(1150, 1150, (c, w) => {
      if (!cfg.coords) return;
      const u = w / 9.2, mid = w / 2;
      c.fillStyle = ink; c.textAlign = 'center'; c.textBaseline = 'middle';
      c.font = `700 ${u * 0.26}px "DM Sans", system-ui, sans-serif`;
      for (const turn of [0, 1]) { // once for each player
        c.save(); c.translate(mid, mid); if (turn) c.rotate(PI);
        for (let i = 0; i < 8; i++) {
          const k = turn ? 7 - i : i;
          c.fillText('abcdefgh'[k], (i - 3.5) * u, 4.27 * u);
          c.fillText(String(turn ? i + 1 : 8 - i), -4.27 * u, (i - 3.5) * u);
        }
        c.restore();
      }
    });
    labels.material.needsUpdate = true;
    renderer.toneMappingExposure = baseExposure();
    floor.material.opacity = cfg.dark ? 0.45 : 0.2;
    paintTiles(true);
  }

  /* ---------------- tiles: colours, highlights and waves ---------------- */
  let marks = { last: null, check: -1, sel: -1, legal: [] }, hintSq = [], targetSq = -1, studySq = new Map();
  function paintTiles(now) {
    const C = cfg.colors;
    for (let i = 0; i < 64; i++) {
      const c = tileWant[i].copy(((i >> 3) + (i & 7)) % 2 ? C.dark : C.light);
      if (marks.last && (i === marks.last.from || i === marks.last.to)) c.lerp(C.hl, cfg.hl);
      if (i === marks.sel) c.lerp(C.hl, Math.max(0.25, cfg.hl * 2));
      if (hintSq.includes(i)) c.lerp(C.green, 0.6);
      if (studySq.has(i)) c.lerp(C[studySq.get(i)], 0.55);
      if (i === targetSq) c.lerp(new T.Color('#FFFFFF'), 0.4);
      if (i === checkOn) c.lerp(C.red, 0.75);
      if (now) tileCol[i].copy(c);
    }
    tilesDirty = true;
  }
  const M = {}; // scratch objects, filled in start()
  function tileY(x, z) {
    let y = 0;
    for (const w of waves) {
      const d = Math.hypot(x - w.x, z - w.z), u = w.t * 10 - d;
      if (u > 0 && u < 2.4) y += w.a * Math.exp(-d * 0.3) * Math.sin((u / 2.4) * PI);
    }
    return y;
  }
  function stepTiles(dt) {
    let moving = waves.length > 0;
    for (let i = waves.length - 1; i >= 0; i--) { waves[i].t += dt; if (waves[i].t > 1.4) waves.splice(i, 1); }
    let fading = false;
    const k = 1 - Math.exp(-dt * 12);
    for (let i = 0; i < 64; i++) {
      const c = tileCol[i], w = tileWant[i];
      if (Math.abs(c.r - w.r) + Math.abs(c.g - w.g) + Math.abs(c.b - w.b) > 0.002) { c.lerp(w, k); fading = true; tiles.setColorAt(i, c); }
    }
    if (fading || tilesDirty) { if (tilesDirty) for (let i = 0; i < 64; i++) tiles.setColorAt(i, tileCol[i]); tiles.instanceColor.needsUpdate = true; }
    if (moving || tilesDirty) {
      for (let i = 0; i < 64; i++) {
        const x = (i & 7) - 3.5, z = (i >> 3) - 3.5;
        tileAt[i] = tileY(x, z);
        M.m.makeScale(1, tileHide.has(i) ? 0.0001 : 1, 1).setPosition(x, tileHide.has(i) ? -0.3 : tileAt[i], z);
        tiles.setMatrixAt(i, M.m);
      }
      tiles.instanceMatrix.needsUpdate = true;
    }
    tilesDirty = moving;
    return moving || fading;
  }
  const wave = (x, z, a) => { if (!cfg.reduced) waves.push({ x, z, a, t: 0 }); };

  /* ---------------- legal move dots ---------------- */
  let dotGeo, ringGeo, dotMat;
  function showDots(legal, from) {
    dots.clear();
    if (!dotGeo) {
      dotGeo = new T.CircleGeometry(0.15, 28).rotateX(-PI / 2);
      ringGeo = new T.RingGeometry(0.4, 0.47, 40).rotateX(-PI / 2);
      dotMat = new T.MeshBasicMaterial({ color: '#1C1108', transparent: true, opacity: 0.34, depthWrite: false });
    }
    const o = from >= 0 ? pos(from) : null;
    for (const m of legal) {
      const d = new T.Mesh(m.captured ? ringGeo : dotGeo, dotMat), p = pos(m.to);
      d.position.set(p.x, 0.012, p.z); d.renderOrder = 2; d.scale.setScalar(0.001);
      dots.add(d);
      tw(60 + p.distanceTo(o) * 35, () => {}).then(() => tw(220, (k) => d.scale.setScalar(Math.max(0.001, k)), ease.back));
    }
  }

  /* ================= PARTICLES ================= */
  class Pool {
    constructor(n, geo, mat) { Object.assign(this, { n, geo, mat, list: [] }); }
    init() {
      this.mesh = new T.InstancedMesh(this.geo(), this.mat(), this.n);
      this.mesh.frustumCulled = false; this.mesh.count = 0;
      this.mesh.setColorAt(0, new T.Color('#fff'));
      scene.add(this.mesh);
    }
    add(o) { if (this.list.length >= this.n) this.list.shift(); o.t = 0; o.c = new T.Color(o.c || '#fff'); o.r = rand(0, 6); o.vr = rand(-9, 9); this.list.push(o); }
    step(dt) {
      const l = this.list;
      if (!l.length && !this.mesh.count) return false;
      let n = 0;
      for (let i = l.length - 1; i >= 0; i--) {
        const q = l[i];
        q.t += dt;
        if (q.t < 0) continue;
        const k = q.t / q.life;
        if (k >= 1) { l.splice(i, 1); continue; }
        q.v.y -= (q.g || 0) * dt;
        if (q.drag) q.v.multiplyScalar(Math.exp(-q.drag * dt));
        q.p.addScaledVector(q.v, dt);
        if (q.g && q.p.y < 0.04 && Math.abs(q.p.x) < 4.5 && Math.abs(q.p.z) < 4.5 && q.v.y < 0) { q.p.y = 0.04; q.v.y *= -0.45; q.v.x *= 0.7; q.v.z *= 0.7; }
        q.r += q.vr * dt;
        const s = q.s * (q.grow ? Math.sin(Math.min(1, k * 1.25 + 0.12) * PI * 0.8) * (0.6 + k) : Math.min(1, (1 - k) * 2.4));
        M.q.setFromAxisAngle(M.axis, q.r);
        M.m.compose(q.p, M.q, M.s.setScalar(Math.max(0.0001, s)));
        this.mesh.setMatrixAt(n, M.m); this.mesh.setColorAt(n, q.c);
        n++;
      }
      this.mesh.count = n;
      this.mesh.instanceMatrix.needsUpdate = true; this.mesh.instanceColor.needsUpdate = true;
      return true;
    }
  }
  const POOLS = {
    puff: new Pool(240, () => new T.IcosahedronGeometry(1, 2), () => new T.MeshStandardMaterial({ roughness: 1, envMapIntensity: 0.9 })),
    bit: new Pool(260, () => new T.BoxGeometry(1, 1, 1), () => new T.MeshStandardMaterial({ roughness: 0.4 })),
    glow: new Pool(200, () => new T.IcosahedronGeometry(1, 1), () => new T.MeshBasicMaterial({ toneMapped: false })),
  };
  /** burst('puff', position, count, {speed, up, size, life, color(s), gravity}) */
  function burst(kind, at, n, o = {}) {
    if (cfg.reduced) n = Math.ceil(n / 3);
    const cols = [].concat(o.color || '#fff');
    for (let i = 0; i < n; i++) {
      const a = rand(0, 2 * PI), sp = (o.speed || 2) * rand(0.4, 1);
      const v = o.dir ? o.dir.clone().multiplyScalar(sp).add(new T.Vector3(rand(-1, 1), rand(-1, 1), rand(-1, 1)).multiplyScalar(o.spread || 0.5))
        : new T.Vector3(Math.cos(a) * sp, rand(0.2, 1) * (o.up === undefined ? 1.5 : o.up), Math.sin(a) * sp);
      POOLS[kind].add({ p: at.clone().add(new T.Vector3(rand(-1, 1), rand(-0.3, 0.6), rand(-1, 1)).multiplyScalar(o.area || 0.08)), v,
        c: cols[(Math.random() * cols.length) | 0], s: (o.size || 0.08) * rand(0.55, 1.2), life: (o.life || 0.6) * rand(0.7, 1.2), g: o.gravity || 0, drag: o.drag === undefined ? 2.5 : o.drag, grow: kind === 'puff' && !o.solid, });
    }
  }
  const dust = (at, n = 10, size = 0.13) => burst('puff', new T.Vector3(at.x, 0.06, at.z), n, { speed: 2.2, up: 0.5, size, life: 0.55, color: ['#FFF9EF', '#EDE0CC'] });

  /* loose props that bounce and roll (a knocked-out piece's eyeballs, mostly) */
  const loose = [];
  function stepLoose(dt) {
    for (let i = loose.length - 1; i >= 0; i--) {
      const o = loose[i], p = o.obj.position;
      o.t += dt; o.v.y -= 11 * dt;
      p.addScaledVector(o.v, dt);
      const on = Math.abs(p.x) < 4.6 && Math.abs(p.z) < 4.6, fy = (on ? 0 : -0.42) + o.r;
      if (p.y < fy && (on || p.y > -0.6)) { p.y = fy; if (o.v.y < -1) o.onBounce && o.onBounce(Math.min(1, -o.v.y / 5)); o.v.y *= -0.62; o.v.x *= 0.86; o.v.z *= 0.86; }
      M.v.set(o.v.z, 0, -o.v.x); const sp = M.v.length();
      if (sp > 0.01) o.obj.quaternion.premultiply(M.q.setFromAxisAngle(M.v.divideScalar(sp), (sp * dt) / o.r));
      if (o.t > o.life) { const k = 1 - (o.t - o.life) / 0.3; if (k <= 0) { o.obj.removeFromParent(); loose.splice(i, 1); } else o.obj.scale.setScalar(o.s * k); }
    }
    return loose.length > 0;
  }

  /* ---------------- comic words and emoji ---------------- */
  function makeSprite(text, o = {}) {
    const emoji = o.emoji, size = 150, pad = 46;
    const probe = document.createElement('canvas').getContext('2d');
    const font = emoji ? `${size}px "Segoe UI Emoji","Apple Color Emoji","Noto Color Emoji",sans-serif` : `800 ${size}px "Bricolage Grotesque","DM Sans",system-ui,sans-serif`;
    probe.font = font;
    const w = Math.ceil(probe.measureText(text).width) + pad * 2, h = size + pad * 2;
    const map = canvasTex(w, h, (c) => {
      if (o.bubble) {
        c.fillStyle = '#fff'; c.beginPath(); c.roundRect(8, 8, w - 16, h - 44, 60); c.fill();
        c.beginPath(); c.moveTo(w / 2 - 24, h - 40); c.lineTo(w / 2, h - 6); c.lineTo(w / 2 + 24, h - 40); c.fill();
      }
      c.font = font; c.textAlign = 'center'; c.textBaseline = 'middle'; c.lineJoin = 'round';
      const y = h / 2 - (o.bubble ? 14 : 0);
      if (!emoji) {
        c.lineWidth = 34; c.strokeStyle = o.edge || '#1C1A17'; c.strokeText(text, w / 2, y);
        c.lineWidth = 16; c.strokeStyle = '#fff'; c.strokeText(text, w / 2, y);
      }
      c.fillStyle = o.color || '#FF5A1F'; c.fillText(text, w / 2, y);
    });
    const s = new T.Sprite(new T.SpriteMaterial({ map, transparent: true, depthTest: false, depthWrite: false, toneMapped: false }));
    s.renderOrder = 50;
    s.userData.h = (o.size || 0.8); s.userData.w = (o.size || 0.8) * (w / h);
    s.scale.set(0.001, 0.001, 1);
    return s;
  }
  async function word(text, at, o = {}) {
    const s = makeSprite(text, o), y0 = at.y, rot = o.emoji ? 0 : rand(-0.22, 0.22), e = epoch;
    s.position.copy(at); s.material.rotation = rot * 2;
    tempG.add(s);
    const size = (k) => { const z = k * Math.pow(cam.s.z, -0.75); s.scale.set(Math.max(0.001, s.userData.w * z), Math.max(0.001, s.userData.h * z), 1); }; // same size in close-ups
    await tw(190, (k) => { size(k); s.material.rotation = mix(rot * 2, rot, k); }, ease.back);
    await tw(o.life || 520, (k) => { size(1); s.position.y = y0 + k * (o.up === undefined ? 0.25 : o.up); });
    await tw(160, (k) => { size(1 - k); s.material.opacity = 1 - k; }, ease.in);
    if (e === epoch) drop(s);
  }
  function drop(obj) {
    obj.removeFromParent();
    obj.traverse((o) => { if (o.userData.shared) return; if (o.isSprite && o.material.map) o.material.map.dispose(); if (o.geometry && o.userData.own) o.geometry.dispose(); });
  }

  /* ================= PIECES ================= */
  let map = new Array(64).fill(null), bench = { w: [], b: [] }, checkOn = -1;
  const all = new Set();
  const homeYaw = (color, type) => (color === 'w' ? PI : 0) + (type === 'n' ? 0.95 : 0); // knights stand side-on so you can tell what they are from behind

  function smearable(m) {
    m.userData.smear = { value: new T.Vector3() };
    m.onBeforeCompile = (s) => { // cartoon motion blur: the trailing side of a fast piece is dragged out in streaks
      s.uniforms.uSmear = m.userData.smear;
      s.vertexShader = 'uniform vec3 uSmear;\n' + s.vertexShader.replace('#include <begin_vertex>', `#include <begin_vertex>
        float smL = length(uSmear);
        if (smL > 0.001) {
          float back = max(0., -dot(normalize(objectNormal), uSmear / smL));
          transformed -= uSmear * back * (0.45 + 0.55 * sin(position.y * 31. + position.x * 17.) * sin(position.y * 13.));
        }`);
    };
    m.customProgramCacheKey = () => 'smear';
    return m;
  }
  function makeMats(color) {
    const f = (FINISH[cfg.finish] || FINISH.toy)[color];
    const body = smearable(new T.MeshPhysicalMaterial({
      color: f.color, roughness: f.roughness, metalness: f.metalness || 0, clearcoat: f.clearcoat || 0, clearcoatRoughness: 0.18,
      map: f.grain ? grain : null, transparent: !!f.opacity, opacity: f.opacity || 1, envMapIntensity: f.metalness ? 1.25 : 1,
    }));
    body.userData.look = f;
    return {
      body,
      white: new T.MeshStandardMaterial({ color: '#FFFFFF', roughness: 0.18 }),
      black: new T.MeshStandardMaterial({ color: '#17120E', roughness: 0.12 }),
      brow: new T.MeshStandardMaterial({ color: color === 'w' ? '#5B4433' : '#A79C94', roughness: 0.6 }),
    };
  }

  function create(code) {
    const p = { code, color: code[0], ss: 0, sv: 0, up: 0, seed: rand(0, 100), size: 1, sq: -1, mood: 'calm', f: [0.2, 0, 0, 0.5, 0, 0], blink: rand(1, 5), look: null, gl: 0 };
    p.holder = new T.Group(); p.root = new T.Group(); p.body = new T.Group(); p.inner = new T.Group();
    p.holder.add(p.root); p.root.add(p.body); p.body.add(p.inner);
    p.prev = new T.Vector3(); p.dir = new T.Vector3(0, 0, 1);
    p.mats = makeMats(p.color);
    dress(p);
    piecesG.add(p.holder);
    all.add(p);
    return p;
  }
  /** what you can click on: a simple shape that follows the silhouette, so a tall piece does not steal clicks meant for the one behind it */
  const clickShapes = {};
  function clickShape(type) {
    const h = Models3D.HEIGHT[type], w = { p: 0.23, r: 0.31, n: 0.24, b: 0.21, q: 0.27, k: 0.25 }[type];
    return clickShapes[type] || (clickShapes[type] = new T.LatheGeometry([[0, 0], [0.37, 0], [0.36, 0.16], [0.2, 0.3], [0.18, h * 0.5], [w, h * 0.66], [w, h * 0.92], [0, h]].map((a) => new T.Vector2(a[0], a[1])), 12));
  }
  function dress(p) { // (re)build the visible model: new pieces, promotions, finish changes
    p.inner.clear();
    if (p.proxy) p.proxy.removeFromParent();
    p.type = p.code[1]; p.h = Models3D.HEIGHT[p.type];
    p.mesh = new T.Mesh(Models3D.geometry(p.type), p.mats.body);
    p.mesh.castShadow = p.mesh.receiveShadow = true;
    p.face = Models3D.makeFace(p.type, p.mats);
    p.face.group.visible = cfg.faces;
    p.inner.add(p.mesh, p.face.group);
    p.proxy = new T.Mesh(clickShape(p.type), M.blank);
    p.proxy.visible = false; p.proxy.userData.p = p;
    p.root.add(p.proxy);
    p.dressed = p.code;
  }
  function destroy(p) {
    p.holder.removeFromParent();
    all.delete(p);
    Object.values(p.mats).forEach((m) => m.dispose());
  }
  /** back to a normal, undamaged piece */
  function clean(p) {
    p.body.position.set(0, 0, 0); p.body.rotation.set(0, 0, 0); p.body.scale.setScalar(1);
    p.root.rotation.set(0, homeYaw(p.color, p.type), 0); p.root.scale.setScalar(p.size);
    p.holder.visible = p.mesh.visible = true; p.face.group.visible = cfg.faces;
    for (const m of Object.values(p.mats)) { if (m.clippingPlanes) { m.clippingPlanes = null; m.needsUpdate = true; } }
    const l = p.mats.body.userData.look;
    p.mats.body.color.set(l.color); p.mats.body.roughness = l.roughness; p.mats.body.clearcoat = l.clearcoat || 0; p.mats.body.metalness = l.metalness || 0;
    p.mats.black.color.set('#17120E'); p.mats.black.emissive.set(0);
    p.mats.body.userData.smear.value.set(0, 0, 0);
    p.mood = 'calm'; p.look = null; p.busy = false; p.drag = null; p.held = false; p.fear = 0; p.sel = false; p.gl = 0; p.moodT = 0; p.act = null;
    for (const g of [p.inner, p.face.group]) for (const c of [...g.children]) if (c.userData.worn) drop(c); // hats, noses and tomatoes
  }
  function place(p) {
    clean(p);
    if (p.bench) { p.size = 0.6; p.root.scale.setScalar(p.size); p.root.position.copy(benchPos(p)); p.root.rotation.y = benchYaw(p); } else { p.size = 1; p.root.scale.setScalar(1); p.root.position.copy(pos(p.sq)); }
    p.prev.copy(p.root.position);
  }
  // captured pieces line up at the edge of the board, on the side of whoever took them, and watch the rest of the game
  function benchPos(p) {
    const i = bench[p.color].indexOf(p), side = p.color === 'b' ? 1 : -1;
    return new T.Vector3(side * (-4.15 + 0.59 * i), -0.42, side * 5.02);
  }
  const benchYaw = (p) => (p.color === 'b' ? 0 : PI) + (flipped === (p.color === 'b') ? PI : 0);
  const headPos = (p) => new T.Vector3(0, p.face.y, 0).applyMatrix4(p.inner.matrixWorld);

  /* ---------------- faces ---------------- */
  // eyelid, brow tilt, brow height, pupil size, mouth width, mouth height
  const MOODS = {
    calm: [0.12, 0, 0, 0.55, 0, 0], angry: [0.32, 0.5, -0.3, 0.44, 0.5, 0.16], scared: [-0.05, -0.42, 0.25, 0.34, 0.42, 0.34], scream: [-0.1, -0.55, 0.45, 0.24, 0.62, 1.05],
    happy: [0.12, -0.22, 0.35, 0.62, 0.8, 0.42], smug: [0.5, 0.22, -0.05, 0.52, 0.62, 0.14], sad: [0.42, -0.52, 0.12, 0.5, 0.42, 0.18], sleepy: [1.05, -0.12, -0.1, 0.5, 0.26, 0.26],
    dead: [-0.1, -0.2, 0.2, 0.5, 0.5, 0.3], dizzy: [0.05, -0.3, 0.3, 0.4, 0.5, 0.3], puff: [0.75, 0.1, 0.2, 0.5, 0.3, 0.34],
  };
  let gaze = null, asleep = false;
  function stepFace(p, dt, t) {
    const F = p.face, m = MOODS[asleep && !p.busy && !p.sel && p.mood === 'calm' ? 'sleepy' : p.mood] || MOODS.calm, k = 1 - Math.exp(-dt * 16);
    for (let i = 0; i < 6; i++) p.f[i] += (m[i] - p.f[i]) * k;
    p.blink -= dt;
    let lid = p.f[0];
    if (p.blink < 0.13) { lid = Math.max(lid, 1.05); if (p.blink < 0) p.blink = p.mood === 'scared' ? rand(0.4, 1.2) : rand(1.5, 6); }
    // where to look
    const target = p.look || (p.mood === 'calm' || p.busy ? gaze : null) || gaze;
    M.v.set(0, 0, 1);
    if (target) {
      M.v.copy(target).sub(M.v2.setFromMatrixPosition(F.group.matrixWorld));
      F.group.getWorldQuaternion(M.q).invert(); M.v.applyQuaternion(M.q).normalize();
    } else M.v.set(Math.sin(t * 0.7 + p.seed) * 0.5, -0.12 + Math.sin(t * 0.43 + p.seed * 2) * 0.2, 1).normalize();
    M.v.z = Math.max(0.42, M.v.z); M.v.normalize();
    p.dir.lerp(M.v, 1 - Math.exp(-dt * 11)).normalize();
    const dizzy = p.mood === 'dizzy', dead = p.mood === 'dead';
    F.group.getWorldQuaternion(M.q); F.group.getWorldPosition(M.v); M.v2.copy(camera.position).sub(M.v).normalize();
    F.group.visible = p.mesh.visible && M.v.set(0, 0, 1).applyQuaternion(M.q).dot(M.v2) > 0.16; // not seen from behind: skip drawing it
    if (!F.group.visible) return;
    for (const e of F.eyes) {
      const s = p.f[3];
      e.cross.visible = dead; e.pupil.visible = !dead;
      if (dizzy) M.v.set(Math.cos(t * 11 + e.side) * 0.45, Math.sin(t * 11 + e.side) * 0.45, 0.8).normalize(); else M.v.copy(p.dir);
      e.pupil.position.copy(M.v).multiplyScalar(0.8);
      e.pupil.quaternion.setFromUnitVectors(M.fwd, M.v);
      e.pupil.scale.set(s, s, 0.28);
      e.lid.rotation.x = mix(-1.35, 1.4, clamp(lid, 0, 1));
      e.brow.position.set(0, 1.4 + p.f[2], 0.42);
      e.brow.rotation.z = e.side * p.f[1];
    }
    F.mouth.visible = p.f[5] > 0.03;
    F.mouth.scale.set(F.r * p.f[4], F.r * p.f[5], F.r * 0.3);
  }

  /* ---------------- one piece, every frame ---------------- */
  let party = null;
  function stepPiece(p, dt, t) {
    // squash & stretch spring
    const c = cfg.finish === 'jelly' ? 5 : 11, n = Math.max(1, Math.ceil(dt / 0.012)), h = dt / n;
    for (let i = 0; i < n; i++) { p.sv += (-420 * p.ss - c * p.sv) * h; p.ss += p.sv * h; }
    const nap = asleep && !p.busy && !p.bench;
    let sy = clamp(1 + p.ss + (cfg.reduced ? 0 : nap ? 0.035 * Math.sin(t * 1.7 + p.seed) : 0.007 * Math.sin(t * 2.3 + p.seed)), 0.3, 1.9);
    let up = p.sel ? 0.2 + 0.05 * Math.sin(t * 5.5) : p.hov ? 0.06 : 0, x = 0, rz = 0, rx = 0, ry = 0;
    if (p.fear) { x = Math.sin(t * 58 + p.seed) * 0.02 * p.fear; rz = Math.sin(t * 47) * 0.02 * p.fear; }
    if (party && !p.busy && !cfg.reduced) {
      const q = (t - party.t) * 5.2;
      if (party.winner && p.color === party.winner) {
        const s = Math.sin(q - (p.root.position.x + p.root.position.z) * 0.45);
        up += Math.max(0, s) * 0.42; sy *= s > 0 ? 1.06 : 1 + s * 0.14; rz += Math.cos(q * 0.5) * 0.16;
        if (p.type === 'q' || p.type === 'n') ry = q * 0.9;
      } else if (party.winner) { rx += 0.2; rz += Math.sin(t * 2 + p.seed) * 0.05; if (Math.random() < dt * 0.35) tear(p); }
      else rz += Math.sin(q * 0.5 + p.seed) * 0.09;
    }
    let ay = 0;
    if (p.act) { // acting out a reaction (see act() in gags3d.js)
      const q = (t - p.act.t) / p.act.d;
      if (q >= 1) p.act = null;
      else if (q >= 0) { const o = p.act.fn(q); x += o.x || 0; ay = o.y || 0; rx += o.rx || 0; ry += o.ry || 0; rz += o.rz || 0; sy *= o.sy || 1; }
    }
    p.up += (up - p.up) * (1 - Math.exp(-dt * 16));
    const sx = 1 / Math.sqrt(sy);
    p.inner.scale.set(sx, sy, sx);
    p.inner.position.set(x, p.up + ay, 0);
    p.inner.rotation.set(rx, ry, rz);
    if (p.drag) {
      const q = p.root.position, k = 1 - Math.exp(-dt * 20);
      const vx = (p.drag.x - q.x) * k, vz = (p.drag.z - q.z) * k;
      q.x += vx; q.z += vz; q.y += (p.drag.y - q.y) * (1 - Math.exp(-dt * 14));
      const j = 1 - Math.exp(-dt * 9), g = 5; // swings as if held by the head
      p.tx = mix(p.tx || 0, clamp((vz / Math.max(dt, 0.004)) * 0.02 * g, -0.75, 0.75), j);
      p.tz = mix(p.tz || 0, clamp((-vx / Math.max(dt, 0.004)) * 0.02 * g, -0.75, 0.75), j);
      const cs = Math.cos(p.root.rotation.y), sn = Math.sin(p.root.rotation.y);
      p.body.rotation.set(p.tx * cs + p.tz * sn, 0, p.tz * cs - p.tx * sn);
      p.body.position.set(0, 0, 0);
    }
    // turn back to face the right way
    if (!p.busy) {
      p.gl = Math.max(0, p.gl - dt);
      const wish = p.sel || p.gl > 0 || p.drag ? Math.atan2(camera.position.x - p.root.position.x, camera.position.z - p.root.position.z) : p.bench ? benchYaw(p) : homeYaw(p.color, p.type);
      p.root.rotation.y += angleTo(p.root.rotation.y, wish) * (1 - Math.exp(-dt * 9));
      p.holder.position.y = p.bench || !waves.length ? 0 : tileY(p.root.position.x, p.root.position.z);
    } else if (p.root.position.y < 0.05 && waves.length) p.holder.position.y = tileY(p.root.position.x, p.root.position.z); else p.holder.position.y = 0;
    if (p.moodT > 0 && (p.moodT -= dt) <= 0) p.mood = 'calm';
    // motion smear
    const sm = p.mats.body.userData.smear.value;
    M.v.copy(p.root.position).sub(p.prev).divideScalar(Math.max(dt, 0.004));
    p.prev.copy(p.root.position);
    const v = M.v.length();
    if (v > 5 && !cfg.reduced) {
      M.q.copy(p.root.quaternion).multiply(p.body.quaternion).invert();
      M.v.multiplyScalar(Math.min(0.95, (v - 5) * 0.028) / v).applyQuaternion(M.q);
      sm.lerp(M.v, 0.6);
    } else if (sm.lengthSq()) { sm.multiplyScalar(0.5); if (sm.lengthSq() < 1e-5) sm.set(0, 0, 0); }
    if (cfg.faces && p.holder.visible) stepFace(p, dt, t);
  }
  function tear(p) {
    const at = headPos(p);
    POOLS.puff.add({ p: at.add(new T.Vector3(rand(-0.1, 0.1), 0, 0).applyQuaternion(p.root.quaternion)).add(new T.Vector3(0, 0, 0.2).applyQuaternion(p.root.quaternion)), v: new T.Vector3(rand(-0.4, 0.4), 1, rand(-0.4, 0.4)), c: '#58B4F5', s: 0.04, life: 0.8, g: 6, drag: 0 });
  }
  function stepShadows() {
    let i = 0;
    for (const p of all) {
      const q = p.root.position, y = q.y + p.body.position.y + p.up;
      if (!p.holder.visible || !p.mesh.visible || y > 3.2 || p.away) continue;
      const k = 1 - clamp(y / 3.2, 0, 1), w = (p.type === 'p' ? 0.86 : 1.02) * p.size * (0.55 + 0.45 * k) * Math.sqrt(clamp(p.body.scale.x, 0.2, 2)) * k;
      M.m.makeScale(w, 1, w).setPosition(q.x, (p.bench ? -0.41 : 0.006) + p.holder.position.y, q.z);
      ao.setMatrixAt(i++, M.m);
      if (i >= 80) break;
    }
    ao.count = i;
    ao.instanceMatrix.needsUpdate = true;
  }

  /* ================= CAMERA ================= */
  const PHI = 0.64;
  let flipped = false;
  const cam = { side: 0, turn: 0, phi: PHI, zoom: 1, s: { theta: 0, phi: PHI, zoom: 1, w: 0, z: 1 }, focus: null, w: 0, z: 1, spin: 0, trauma: 0 };
  let fitCache = {};
  /** distance and centre that just fit the whole board at this tilt */
  function fit(phi) {
    const key2 = phi.toFixed(2) + '|' + camera.aspect.toFixed(2);
    if (fitCache[key2]) return fitCache[key2];
    const c = M.fitCam; c.fov = camera.fov; c.aspect = camera.aspect; c.near = 0.1; c.far = 200; c.updateProjectionMatrix();
    let r = 24, o = new T.Vector3();
    const pts = [[-4.62, -0.3, 4.62], [4.62, -0.3, 4.62], [-4.62, 0, -4.62], [4.62, 0, -4.62], [-3.5, 0.5, -5.3], [3.5, 0.5, -5.3], [0, 1.75, -3.6], [4.2, -0.42, 5.4]].map((a) => new T.Vector3(...a));
    for (let i = 0; i < 14; i++) {
      c.position.set(0, Math.cos(phi) * r, Math.sin(phi) * r).add(o); c.lookAt(o); c.updateMatrixWorld();
      let mx = 0, lo = 9, hi = -9;
      for (const q of pts) { M.v.copy(q).project(c); mx = Math.max(mx, Math.abs(M.v.x)); lo = Math.min(lo, M.v.y); hi = Math.max(hi, M.v.y); }
      const tan = Math.tan((c.fov * PI) / 360) * r, mid = (lo + hi) / 2;
      o.addScaledVector(M.v2.set(0, 1, 0).applyQuaternion(c.quaternion), mid * tan);
      r *= Math.max(mx / 0.985, (hi - lo) / 2 / 0.93);
    }
    return (fitCache[key2] = { r, o });
  }
  function fitCamera() { stepCamera(10); }
  function stepCamera(dt) {
    const s = cam.s, k = 1 - Math.exp(-dt * 7), kc = 1 - Math.exp(-dt * 3.4);
    cam.spin *= cam.focus ? 1 : Math.exp(-dt * 3);
    const th = cam.side + cam.turn + cam.spin;
    const before = s.theta + s.phi * 3 + s.zoom + s.w + s.z;
    s.theta += (th - s.theta) * (1 - Math.exp(-dt * 5)); s.phi += (cam.phi - s.phi) * k; s.zoom += (cam.zoom - s.zoom) * k;
    s.w += (cam.w - s.w) * kc; s.z += (cam.z - s.z) * kc;
    const f = fit(s.phi), r = f.r / (s.zoom * s.z);
    M.t.copy(f.o).applyAxisAngle(M.up, s.theta);
    if (cam.focus) M.f.lerp(cam.focus, kc); // glide to the action
    M.t.lerp(M.f, s.w);
    camera.position.set(Math.sin(s.theta) * Math.sin(s.phi), Math.cos(s.phi), Math.cos(s.theta) * Math.sin(s.phi)).multiplyScalar(r).add(M.t);
    if (cam.trauma > 0.001) {
      const a = cam.trauma * cam.trauma * 0.34, q = time * 34;
      camera.position.x += Math.sin(q * 1.1) * a; camera.position.y += Math.sin(q * 1.7 + 1) * a; camera.position.z += Math.sin(q * 1.3 + 2) * a;
      cam.trauma = Math.max(0, cam.trauma - dt * 1.7);
    }
    camera.lookAt(M.t);
    camera.updateMatrixWorld();
    return Math.abs(before - (s.theta + s.phi * 3 + s.zoom + s.w + s.z)) > 0.0004 || cam.trauma > 0.001;
  }
  const shake = (a) => { if (!cfg.reduced) cam.trauma = Math.min(1, cam.trauma + a); };
  function cine(at, w, z, force) { if ((cfg.cine || force) && !cfg.reduced) { if (cam.s.w < 0.02) M.f.copy(at); cam.focus = at.clone(); cam.w = w; cam.z = z; } }
  function cineOff() { cam.w = 0; cam.z = 1; }
  const cameraMoved = () => Math.abs(cam.turn) > 0.02 || Math.abs(cam.phi - PHI) > 0.02 || Math.abs(cam.zoom - 1) > 0.02;
  const tellCamera = () => { if (V.onCamera) V.onCamera(cameraMoved()); };
  function resetCamera() { cam.turn = cam.turn % (2 * PI); if (cam.turn > PI) { cam.turn -= 2 * PI; cam.s.theta -= 2 * PI; } if (cam.turn < -PI) { cam.turn += 2 * PI; cam.s.theta += 2 * PI; } cam.turn = 0; cam.phi = PHI; cam.zoom = 1; wakeUp(); tellCamera(); }
  function setSide(f, now) {
    if (flipped === f && !now) return;
    flipped = f;
    cam.s.theta -= Math.round(cam.s.theta / (2 * PI)) * 2 * PI;
    cam.side = f ? PI : 0; cam.turn = 0; cam.spin = 0;
    if (now) cam.s.theta = cam.side;
    tellCamera();
  }

  /* ---------------- turning the camera by hand ---------------- */
  const fingers = new Map();
  let orbit = null;
  function onMove(e) {
    if (!fingers.has(e.pointerId)) return;
    const o = fingers.get(e.pointerId), dx = e.clientX - o.x, dy = e.clientY - o.y;
    if (fingers.size >= 2) {
      const [a, b] = [...fingers.values()], d0 = Math.hypot(a.x - b.x, a.y - b.y);
      o.x = e.clientX; o.y = e.clientY;
      const d1 = Math.hypot(a.x - b.x, a.y - b.y);
      cam.zoom = clamp(cam.zoom * (d1 / Math.max(20, d0)), 0.7, 2.6);
      cam.turn -= dx * 0.004; cam.phi = clamp(cam.phi - dy * 0.003, 0.04, 1.36);
      if (orbit) orbit.moved = true;
    } else if (orbit) {
      o.x = e.clientX; o.y = e.clientY;
      if (!orbit.moved && Math.hypot(e.clientX - orbit.x, e.clientY - orbit.y) < 7) return;
      orbit.moved = true;
      cam.turn -= dx * 0.0085; cam.phi = clamp(cam.phi - dy * 0.006, 0.04, 1.36);
    } else { o.x = e.clientX; o.y = e.clientY; return; }
    wakeUp(); tellCamera();
  }
  function onUp(e) {
    if (!fingers.delete(e.pointerId)) return;
    if (orbit && !fingers.size) { const o = orbit; orbit = null; if (!o.moved && o.tap && e.type === 'pointerup') o.tap(); }
  }

  /* ================= THE MOVE QUEUE ================= */
  let jobs = [], running = false, truth = null, idlers = [], wantCheck = -1;
  function wakeUp() { activeAt = performance.now(); if (asleep) { asleep = false; for (const p of map) if (p) { kick(p, rand(1, 3)); } } }
  let activeAt = 0;

  function hardReset() {
    epoch++;
    tweens.clear(); jobs = []; running = false; hurry = slow = 1; frozen = 0; party = null; gaze = null;
    [...tempG.children].forEach(drop);
    loose.forEach((o) => o.obj.removeFromParent()); loose.length = 0;
    Object.values(POOLS).forEach((p) => { p.list.length = 0; });
    tileHide.clear(); tilesDirty = true;
    key.intensity = KEY; spot.intensity = flash.intensity = 0; spot.visible = false; hemi.intensity = HEMI; renderer.toneMappingExposure = baseExposure();
    cineOff(); cam.spin = 0;
    const l = idlers; idlers = []; l.forEach((f) => f());
  }
  async function pump() {
    if (running) return;
    running = true;
    const e = epoch;
    while (jobs.length) {
      const j = jobs.shift();
      hurry = jobs.length ? 6 : 1;
      try { await perform(j); } catch (err) { console.error(err); }
      if (e !== epoch) return;
    }
    running = false; hurry = 1;
    settle();
  }
  async function perform(j) {
    const { rec, A, X, R } = j;
    A.busy = true; A.sel = false; A.drag = null;
    const home = pos(rec.to);
    if (R) { R.busy = true; await G.castle(A, R, home, pos(R.sq)); } else if (X) { X.busy = true; await G.capture(A, X, home, j); } else if (j.dragged || A.held) await G.drop(A, home);
    else await G.travel(A, home);
    if (rec.promo) await G.promote(A);
    for (const p of [A, R]) if (p) { p.root.position.copy(pos(p.sq)); p.body.position.set(0, 0, 0); p.body.rotation.set(0, 0, 0); p.body.scale.setScalar(1); p.busy = p.held = false; }
  }
  function settle() {
    gaze = null; cineOff();
    if (truth) for (let i = 0; i < 64; i++) if ((map[i] ? map[i].code : null) !== (truth.board[i] || null)) { V.sync(truth.board, truth.captured, { flipped, instant: true }); break; }
    applyCheck();
    const l = idlers; idlers = []; l.forEach((f) => f());
  }
  function applyCheck() {
    if (checkOn === wantCheck) return;
    if (checkOn >= 0 && map[checkOn]) { map[checkOn].fear = 0; }
    for (const p of map) if (p && p.panic) { p.panic = false; p.fear = 0; if (!p.moodT) p.mood = 'calm'; }
    checkOn = wantCheck;
    paintTiles();
    const k = checkOn >= 0 && map[checkOn];
    if (k) { k.panic = true; G.check(k); }
  }
  const kick = (p, v) => { p.sv += v; };
  function mood(p, m, secs = 0) { p.mood = m; p.moodT = secs; }

  function toBench(p, o = {}) {
    const to = benchPos(p), e = epoch;
    const a = p.root.position.clone(), flat = o.flat, s0 = p.body.scale.clone();
    p.away = false;
    if (!o.here) { clean(p); p.busy = true; p.size = 0.6; p.root.scale.setScalar(0.6); p.root.rotation.y = benchYaw(p); a.copy(to).setY(8); p.root.position.copy(a); }
    p.prev.copy(p.root.position);
    const done = () => { if (e !== epoch) return; p.size = 0.6; const m = p.body.scale.y; clean(p); p.root.position.copy(to); p.root.rotation.y = benchYaw(p); if (m < 0.5) kick(p, 16); else kick(p, -7); mood(p, 'dizzy', 2.2); Sound.thud && Sound.thud(0.4); burst('puff', to.clone(), 6, { speed: 1.2, up: 0.4, size: 0.09, life: 0.4, color: '#F4EADB' }); };
    if (!o.here) return tw(520, (k) => p.root.position.lerpVectors(a, to, k), ease.in).then(done);
    const spin = rand(1, 2) * 2 * PI;
    return tw(680, (k) => {
      p.root.position.lerpVectors(a, to, k); p.root.position.y = mix(a.y, to.y, k) + Math.sin(PI * k) * 2.3;
      p.root.scale.setScalar(mix(1, 0.6, k)); p.body.rotation.z = spin * k;
      if (flat) p.body.scale.lerpVectors(s0, M.one, k * 0.3);
    }).then(done);
  }

  /* ---------------- things that happen when nobody is playing ---------------- */
  let nextIdle = 4;
  function stepIdle(dt, now) {
    if (cfg.reduced || running || party || !cfg.faces || !cfg.gags) return;
    if (!asleep && now - activeAt > 32000) { asleep = true; }
    nextIdle -= dt;
    if (nextIdle > 0) return;
    nextIdle = rand(3, 7);
    const list = map.filter((p) => p && !p.busy && !p.sel && !p.drag && !p.fear);
    if (list.length) G.idle(list, asleep);
    if (asleep) nextIdle = rand(0.5, 1.1);
  }

  /* ================= FRAME ================= */
  let slowFrames = 0, ratio = 1, cheap = 0, stillShadows = 0;
  function tick(dtms, now) {
    if (frozen > 0) { frozen -= dtms; stepCamera(dtms / 1000); renderer.render(scene, camera); return true; }
    const ms = dtms * hurry * slow / cfg.speed * (cfg.clock && running ? 1.45 : 1), dt = ms / 1000, real = dtms / 1000;
    time += dt;
    stepTweens(ms);
    stepIdle(real, now);
    if (party && time - party.t > 16) party = null;
    if (party && party.winner && !cfg.reduced && Math.random() < real * 2.5) G.cheer(party.winner);
    let busy = tweens.size > 0 || !!party;
    busy = stepTiles(dt) || busy;
    busy = stepLoose(dt) || busy;
    for (const p of all) { stepPiece(p, Math.min(dt, 0.1), time); if (p.drag || p.sel || p.fear || p.act) busy = true; }
    for (const p of Object.values(POOLS)) busy = p.step(dt) || busy;
    if (flash.intensity > 0) flash.intensity = Math.max(0, flash.intensity - dt * flash.userData.fade);
    stepShadows();
    busy = stepCamera(real) || busy;
    renderer.shadowMap.needsUpdate = busy || stillShadows++ % 6 === 0; // nothing moving: the shadows can wait
    renderer.render(scene, camera);
    return busy;
  }
  let lively = true;
  function cheaper() {
    if (++cheap === 1) { key.shadow.mapSize.setScalar(1024); if (key.shadow.map) { key.shadow.map.dispose(); key.shadow.map = null; } }
    else for (const p of all) { p.mats.body.userData.look.clearcoat = p.mats.body.clearcoat = 0; p.mats.body.needsUpdate = true; }
  }
  function frame(now) {
    if (!V.on) return;
    raf = requestAnimationFrame(frame);
    if (V.paused) return; // only set by step()
    const gap = now - last;
    if (!lively && now - activeAt > 1200 && gap < 30) return; // nothing much going on: save battery
    last = now;
    lively = tick(Math.min(90, gap), now);
    // if the device cannot keep up, draw fewer pixels
    if (lively && gap < 200) {
      slowFrames = gap > 27 ? slowFrames + 1 : Math.max(0, slowFrames - 1);
      if (slowFrames > 50 && (ratio > 1 || cheap < 2)) { slowFrames = 0; if (ratio > 1) { ratio = Math.max(1, ratio - 0.5); resize(); } else cheaper(); }
    }
  }
  function resize() {
    if (!host || !renderer) return;
    const w = host.clientWidth, h = host.clientHeight;
    if (!w || !h) return;
    renderer.setPixelRatio(ratio);
    renderer.setSize(w, h, false);
    camera.aspect = w / h; camera.updateProjectionMatrix();
    lively = true; activeAt = performance.now();
  }

  /* ================= TOOLS FOR THE GAGS ================= */
  const K = {
    cfg, ease, tw, wait, hit, pos, mix, clamp, rand, PI, angleTo, burst, dust, word, drop, wave, shake, cine, cineOff, kick, mood, toBench, headPos, tear, POOLS, loose, V,
    get T() { return T; }, get camera() { return camera; }, get map() { return map; }, get bench() { return bench; }, get epoch() { return epoch; }, get time() { return time; },
    get spot() { return spot; }, get key() { return key; }, get hemi() { return hemi; }, get cam() { return cam; }, get scene() { return scene; }, get flipped() { return flipped; },
    set gaze(v) { gaze = v; }, get hurry() { return hurry; }, set slow(v) { slow = cfg.reduced ? 1 : v; },
    add(o) { tempG.add(o); return o; },
    tile(sq, show) { if (show) tileHide.delete(sq); else tileHide.add(sq); tilesDirty = true; },
    flash(at, color, power, fade) { flash.position.copy(at); flash.color.set(color); flash.intensity = power; flash.userData.fade = fade || power * 5; },
    /** a point in the sky that is visible on screen at (x, y), -1..1, d units from the camera */
    sky(x, y, d) { return new T.Vector3(x, y, 0.5).unproject(camera).sub(camera.position).normalize().multiplyScalar(d).add(camera.position); },
    right() { return new T.Vector3(1, 0, 0).applyQuaternion(camera.quaternion).setY(0).normalize(); },
    sprite: makeSprite,
    /** dim the room so the spotlight stands out (0..1) */
    dim(k) { spot.visible = k > 0; key.intensity = mix(KEY, 0.35, k); hemi.intensity = mix(HEMI, 0.08, k); renderer.toneMappingExposure = mix(baseExposure(), baseExposure() * 0.55, k); },
    redress(p) { dress(p); },
    party(winner) { party = { winner, t: time }; for (const p of map) if (p) { p.fear = 0; mood(p, !winner ? 'calm' : p.color === winner ? 'happy' : 'sad'); } for (const c of ['w', 'b']) for (const p of bench[c]) mood(p, winner && c === winner ? 'happy' : winner ? 'sad' : 'calm'); },
  };

  /* ================= PUBLIC ================= */
  let loading = null;
  function script(src) {
    return new Promise((res, rej) => {
      const s = document.createElement('script');
      s.src = src; s.async = true; s.integrity = LIB_HASH; s.crossOrigin = 'anonymous';
      s.onload = () => res(); s.onerror = () => { s.remove(); rej(new Error('load')); };
      document.head.appendChild(s);
    });
  }
  Object.assign(V, {
    load() {
      if (window.THREE) return Promise.resolve();
      if (!loading) {
        loading = script(LIBS[0]).catch(() => script(LIBS[1])).catch(() => { loading = null; throw new Error('Could not load the 3D engine. It needs internet the first time.'); });
      }
      return loading;
    },
    start(el) {
      host = el;
      if (!renderer) {
        T = window.THREE;
        Object.assign(M, { m: new T.Matrix4(), q: new T.Quaternion(), v: new T.Vector3(), v2: new T.Vector3(), s: new T.Vector3(), t: new T.Vector3(), f: new T.Vector3(), up: new T.Vector3(0, 1, 0), fwd: new T.Vector3(0, 0, 1),
          one: new T.Vector3(1, 1, 1), axis: new T.Vector3(0.4, 0.8, 0.45).normalize(), fitCam: new T.PerspectiveCamera(), blank: new T.MeshBasicMaterial() });
        try { build(); } catch (e) { renderer = null; throw new Error('This browser or graphics card cannot show 3D.'); }
        ratio = Math.min(window.devicePixelRatio || 1, 2);
        new ResizeObserver(resize).observe(host);
        host.addEventListener('wheel', (e) => { if (!V.on) return; e.preventDefault(); cam.zoom = clamp(cam.zoom * Math.exp(-e.deltaY * 0.0011), 0.7, 2.6); wakeUp(); tellCamera(); }, { passive: false });
        host.addEventListener('contextmenu', (e) => e.preventDefault());
        window.addEventListener('pointermove', onMove); window.addEventListener('pointerup', onUp); window.addEventListener('pointercancel', onUp);
      }
      host.appendChild(renderer.domElement);
      V.on = true;
      paintBoard(); resize();
      activeAt = last = performance.now();
      cancelAnimationFrame(raf);
      raf = requestAnimationFrame(frame);
    },
    stop() {
      if (!V.on) return;
      V.on = false;
      cancelAnimationFrame(raf);
      hardReset(); fingers.clear(); orbit = null;
    },
    config(o) {
      const refinish = renderer && o.finish && o.finish !== cfg.finish;
      Object.assign(cfg, o);
      if (!renderer) return;
      if (refinish) for (const p of all) { const old = p.mats; p.mats = makeMats(p.color); dress(p); Object.values(old).forEach((m) => m.dispose()); kick(p, rand(3, 6)); }
      for (const p of all) p.face.group.visible = cfg.faces && p.mesh.visible;
      paintBoard(); lively = true; activeAt = performance.now();
    },

    /** Show this position. Pieces that changed hop to their new squares. */
    sync(board, captured, o = {}) {
      const from = new Map();
      for (const p of all) from.set(p, p.root.position.clone());
      hardReset();
      truth = { board: board.slice(), captured: captured.slice() };
      checkOn = wantCheck = -1;
      if (o.flipped !== undefined) setSide(!!o.flipped, o.intro || o.instant);
      const old = map, pool = [], next = new Array(64).fill(null);
      let reserve = [...bench.w, ...bench.b];
      old.forEach((p, i) => { if (!p) return; if (!o.intro && board[i] === p.code) next[i] = p; else pool.push(p); });
      const take = (list, code, sq) => {
        let b = -1, bd = 1e9;
        list.forEach((p, i) => { if (p.code !== code) return; const d = sq < 0 || p.sq < 0 ? 5 : Math.hypot((p.sq >> 3) - (sq >> 3), (p.sq & 7) - (sq & 7)); if (d < bd) { bd = d; b = i; } });
        return b < 0 ? null : list.splice(b, 1)[0];
      };
      const moved = [];
      for (let i = 0; i < 64; i++) {
        if (!board[i] || next[i]) continue;
        const p = take(pool, board[i], i) || take(reserve, board[i], -1);
        next[i] = p || create(board[i]);
        moved.push([next[i], !p]);
        next[i].sq = i;
      }
      map = next;
      bench = { w: [], b: [] };
      const seats = [];
      for (const code of captured) {
        const p = take(reserve, code, -1) || take(pool, code, -1), q = p || create(code);
        bench[code[0]].push(q); seats.push(q);
      }
      [...pool, ...reserve].forEach(destroy);
      for (const p of all) { if (p.dressed !== p.code) dress(p); p.bench = seats.includes(p); if (p.bench) p.sq = -1; p.away = false; p.panic = false; place(p); if (cfg.finish && !p.mats) p.mats = makeMats(p.color); }
      marks = { last: null, check: -1, sel: -1, legal: [] }; hintSq = []; studySq = new Map(); targetSq = -1; dots.clear(); paintTiles();
      if (o.intro) G.intro(map.filter(Boolean));
      else if (!o.instant) for (const [p, fresh] of moved) G.relocate(p, fresh ? null : from.get(p));
      wakeUp();
    },

    /** Act out a move. `rec` is a move record from chess.js. */
    play(rec, o) {
      const A = map[rec.from], X = rec.captured ? map[rec.captureSq] : null;
      if (!A || A.code !== rec.piece || (rec.captured && !X)) { V.sync(o.board, o.captured, { flipped: o.flipped, instant: true }); return; }
      truth = { board: o.board.slice(), captured: o.captured.slice() };
      let R = null;
      map[rec.from] = null;
      if (X) { map[rec.captureSq] = null; X.sq = -1; X.bench = true; bench[X.color].push(X); }
      map[rec.to] = A; A.sq = rec.to;
      if (rec.promo) A.code = A.color + rec.promoPiece;
      if (rec.castle) {
        const row = rec.to & 56, a = rec.to > rec.from ? row + 7 : row, b = rec.to > rec.from ? row + 5 : row + 3;
        R = map[a]; map[a] = null; map[b] = R; R.sq = b;
      }
      wakeUp();
      party = null;
      if (running) hurry = 6;
      jobs.push({ rec, A, X, R, dragged: o.dragged, mate: o.mate, seed: (rec.from * 64 + rec.to) * 31 + o.board.filter(Boolean).length * 7 + (o.ply || 0) * 13 });
      pump();
    },
    /** roughly how long play() will take, in ms */
    estimate(rec) { const t = rec.captured ? (cfg.gags && !cfg.reduced ? 2300 : 800) : rec.castle ? 1200 : 650; return (t * cfg.speed) / (cfg.clock ? 1.45 : 1); },
    idle() { return running || jobs.length ? new Promise((r) => idlers.push(r)) : Promise.resolve(); },

    marks(m) {
      const changed = m.sel !== marks.sel || m.legal.length !== marks.legal.length;
      marks = m;
      wantCheck = m.check;
      if (!running) applyCheck();
      paintTiles();
      if (!changed && !m.legal.length && !dots.children.length) return;
      if (changed) {
        for (const p of map) if (p) { p.sel = false; if (p.prey) { p.prey = false; p.fear = 0; mood(p, 'calm'); } }
        const s = m.sel >= 0 && map[m.sel];
        if (s) { s.sel = true; mood(s, 'happy', 0.9); kick(s, 4); gaze = null; }
        // whoever can be taken gets nervous
        for (const l of m.legal) if (l.captured) { const q = map[l.captureSq === undefined ? l.to : l.captureSq]; if (q && q.code[0] === l.captured[0]) { q.prey = true; q.fear = 1; mood(q, 'scared'); kick(q, 2); if (s) q.look = null; } }
        gaze = s && !running ? pos(m.sel).setY(1) : null;
        showDots(m.legal, m.sel);
      }
      wakeUp();
    },
    hint(a, b) { hintSq = a === undefined ? [] : [a, b]; paintTiles(); if (a !== undefined && map[a]) { map[a].gl = 1.6; kick(map[a], 8); mood(map[a], 'happy', 1.6); } wakeUp(); },
    /** squares the teacher talks about: [[square, 'do' | 'idea' | 'threat']], the first ones win */
    study(list) {
      const m = new Map(); for (const [s, k] of list) if (!m.has(s)) m.set(s, k === 'threat' ? 'red' : k === 'do' ? 'green' : 'hl');
      if (m.size === studySq.size && [...m].every(([s, k]) => studySq.get(s) === k)) return;
      studySq = m; paintTiles(); wakeUp();
    },
    target(sq) { if (sq === targetSq) return; targetSq = sq; paintTiles(); },
    hover(sq) {
      for (const p of map) if (p) p.hov = p.sq === sq;
      const p = sq >= 0 && map[sq];
      if (p && V.hovSq !== sq) { p.gl = 0.8; kick(p, 1.5); activeAt = performance.now(); }
      V.hovSq = sq;
    },

    /** Which square is under this point? Legal targets (`prefer`) win over an enemy piece standing in front of them, but never over one of your `own`. */
    pick(x, y, prefer = [], own = null) {
      const r = host.getBoundingClientRect();
      M.v2.set(((x - r.left) / r.width) * 2 - 1, 1 - ((y - r.top) / r.height) * 2, 0);
      if (Math.abs(M.v2.x) > 1 || Math.abs(M.v2.y) > 1) return -1;
      ray.setFromCamera(M.v2, camera);
      const hit3 = ray.intersectObjects(map.filter((p) => p && !p.busy && !p.drag).map((p) => p.proxy), false)[0];
      const a = hit3 ? hit3.object.userData.p.sq : -1, o = ray.ray.origin, d = ray.ray.direction, t = -o.y / d.y;
      const c = Math.floor(o.x + d.x * t + 4), q = Math.floor(o.z + d.z * t + 4), b = c >= 0 && c < 8 && q >= 0 && q < 8 ? q * 8 + c : -1;
      if (prefer.includes(a)) return a;
      if (own && a >= 0 && map[a].color === own) return a; // clicked on one of your own: pick that up instead
      if (prefer.includes(b)) return b;
      return a >= 0 ? a : b;
    },
    drag(sq, x, y) {
      const p = map[sq], r = host.getBoundingClientRect();
      if (!p || p.busy) return;
      M.v2.set(((x - r.left) / r.width) * 2 - 1, 1 - ((y - r.top) / r.height) * 2, 0);
      ray.setFromCamera(M.v2, camera);
      const o = ray.ray.origin, d = ray.ray.direction, t = (0.75 - o.y) / d.y;
      if (!p.drag) { p.sel = false; mood(p, 'scared'); Sound.squeak && Sound.squeak(); }
      p.drag = { x: clamp(o.x + d.x * t, -5.5, 5.5), y: 0.55, z: clamp(o.z + d.z * t, -5.5, 5.5) };
      wakeUp();
    },
    /** put a dragged piece back */
    putBack(sq) {
      const p = map[sq];
      if (!p || p.busy) return;
      const a = p.root.position.clone(), up = () => { p.sel = marks.sel === p.sq; };
      p.drag = null; p.held = false; p.root.position.copy(pos(sq));
      if (a.distanceTo(pos(sq)) > 0.02) G.relocate(p, a, true).then(up); else up();
    },
    /** a beaten king lies down */
    lay(sq) { const p = map[sq]; if (p) { p.busy = true; p.body.rotation.z = PI / 2; p.body.position.y = 0.36; mood(p, 'dead'); } },
    /** hover over a square while the player picks a promotion */
    hold(from, to) { const p = map[from]; if (!p || p.busy) return; const t = pos(to); p.drag = { x: t.x, y: 1.15, z: t.z }; p.held = true; mood(p, 'happy'); },

    pointerDown(e) {
      fingers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (fingers.size > 1) { if (!orbit) orbit = { moved: true }; return true; }
      if (e.button > 0) { orbit = { x: e.clientX, y: e.clientY, moved: false }; return true; }
      return false;
    },
    orbitStart(e, tap) { orbit = { x: e.clientX, y: e.clientY, moved: false, tap }; },
    flip(f) { setSide(f); wakeUp(); },
    resetCamera,
    emote(color, emoji) { const k = map.find((p) => p && p.code === color + 'k'); if (k) { wakeUp(); G.emote(k, emoji).catch((e) => console.error(e)); } },

    /** The closing scene. Resolves when it is time to show the result. */
    finale(res) {
      return new Promise((resolve) => {
        let done = false;
        const end = () => { if (!done) { done = true; resolve(); } };
        V.idle().then(async () => {
          if (!V.on) { end(); return; }
          idlers.push(end); // a reset or a switch to 2D must not leave the app waiting
          running = true;
          const e = epoch;
          try { await G.finale(res); } catch (err) { console.error(err); }
          if (e === epoch) { running = false; hurry = 1; cineOff(); }
          end();
        });
      });
    },
    get moved() { return cameraMoved(); },
    /** for testing: stop the clock and advance it by hand */
    async step(ms) { V.paused = true; for (let t = 0; t < ms; t += 16) { tick(16, performance.now()); for (let i = 0; i < 14; i++) await null; } },
    _: { cam, cfg, all, tweens, get map() { return map; }, get running() { return running; }, get renderer() { return renderer; }, get camera() { return camera; } },
  });
  window.View3D = V;
})();
