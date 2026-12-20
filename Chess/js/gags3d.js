/* The comedy department of the 3D board: how each piece moves, and what happens to the pieces it takes.
   Every gag is an async function that plays on the tween clock in view3d.js (passed in as K), so it can be
   fast-forwarded or dropped at any moment. Random choices are seeded from the move itself: two players who
   both use 3D see the same gag. */
window.Gags3D = function (K) {
  'use strict';
  const { cfg, ease, tw, wait, hit, mix, clamp, rand, PI, burst, dust, drop, wave, shake, kick, mood, headPos } = K;
  const T = K.T, S = window.Sound, M3 = window.Models3D;
  const V3 = (x, y, z) => new T.Vector3(x, y, z);
  const say = (text, at, o) => { if (!cfg.reduced) K.word(text, at, o); };
  const over = (p, h = 0.45) => V3(p.root.position.x, p.root.position.y + p.h + h, p.root.position.z);
  const mid = (p) => V3(p.root.position.x, p.root.position.y + p.h * 0.5, p.root.position.z);
  const yawOf = (d) => Math.atan2(d.x, d.z);
  const own = (m) => { m.userData.own = true; return m; };
  const mesh = (geo, mat, shadow) => { const m = own(new T.Mesh(geo, mat)); m.castShadow = !!shadow; return m; };
  const std = (color, roughness = 0.4, metalness = 0) => new T.MeshStandardMaterial({ color, roughness, metalness });
  const glowMat = (color, opacity = 1) => new T.MeshBasicMaterial({ color, transparent: true, opacity, depthWrite: false, toneMapped: false, side: T.DoubleSide });

  const pick = (l) => l[(Math.random() * l.length) | 0];

  // seeded dice, so both players see the same joke
  let dice = 1;
  const roll = () => { dice = (dice * 1664525 + 1013904223) >>> 0; return dice / 4294967296; };

  function turn(p, yaw, ms = 110) { const a = p.root.rotation.y, d = K.angleTo(a, yaw); return tw(ms, (k) => { p.root.rotation.y = a + d * k; }, ease.out); }
  /** rotate the body around its middle instead of its foot */
  function tumble(p, rx, rz, ry = 0) {
    const q = p.body.quaternion.setFromEuler(new T.Euler(rx, ry, rz)), c = V3(0, p.h * 0.45, 0);
    p.body.position.copy(c).sub(c.clone().applyQuaternion(q));
  }
  const lean = (p, x, ms, e = ease.out) => { const a = p.body.rotation.x; return tw(ms, (k) => { p.body.rotation.x = mix(a, x, k); }, e); };
  function land(p, power = 1, quiet) {
    kick(p, -7 * power);
    dust(p.root.position, Math.round(7 + 6 * power), 0.1 + 0.04 * power);
    wave(p.root.position.x, p.root.position.z, 0.045 * power * power);
    if (power > 1.2) shake(0.22 * power);
    if (!quiet) { if (power > 1.2) S.thud(power * 0.5); else S.move(); }
  }
  /** everyone nearby flinches */
  function startle(at, r = 2.3) {
    for (const p of K.map) {
      if (!p || p.busy || p.drag) continue;
      const d = Math.hypot(p.root.position.x - at.x, p.root.position.z - at.z);
      if (d < r && d > 0.1) { kick(p, (5 * (r - d)) / r + 1); if (!p.fear) mood(p, 'scared', rand(0.5, 1)); }
    }
  }

  /* ====================== GETTING AROUND ====================== */
  const WALK = {
    /** pawns bunny-hop, and show off with a flip on the double step */
    async p(p, a, b, dist) {
      const n = dist > 1.6 ? 2 : 1;
      for (let i = 0; i < n; i++) {
        const s = a.clone().lerp(b, i / n), e = a.clone().lerp(b, (i + 1) / n), flip = n === 2 && i === 1;
        kick(p, 5); S.boing(flip ? 1.35 : 1.1);
        await tw(flip ? 330 : 230, (k) => { p.root.position.lerpVectors(s, e, k); p.root.position.y = Math.sin(PI * k) * (flip ? 0.95 : 0.42); if (flip) tumble(p, k * 2 * PI, 0); });
        p.body.rotation.set(0, 0, 0); p.body.position.set(0, 0, 0);
        land(p, i === n - 1 ? 0.8 : 0.5);
      }
    },
    /** knights crouch, somersault and crash down */
    async n(p, a, b) {
      S.neigh();
      await tw(150, (k) => { p.body.scale.set(1 + 0.16 * k, 1 - 0.26 * k, 1 + 0.16 * k); }, ease.out);
      S.boing(0.8); S.whoosh(0.4);
      dust(a, 8);
      await tw(560, (k) => {
        p.root.position.lerpVectors(a, b, ease.io(k)); p.root.position.y = 1.75 * 4 * k * (1 - k);
        const u = clamp(k * 5, 0, 1); p.body.scale.set(mix(1.16, 0.95, u), mix(0.74, 1.08, u), mix(1.16, 0.95, u));
        tumble(p, ease.io(clamp((k - 0.12) / 0.76, 0, 1)) * 2 * PI, 0);
      });
      p.body.rotation.set(0, 0, 0); p.body.position.set(0, 0, 0); p.body.scale.setScalar(1);
      land(p, 1.5); startle(b, 1.7);
    },
    /** bishops ice-skate: slalom, then a spin stop with a spray of snow */
    async b(p, a, b, dist) {
      const d = b.clone().sub(a).normalize(), side = V3(d.z, 0, -d.x), n = Math.max(1, Math.round(dist / 1.5)), y0 = yawOf(d);
      S.skate(0.28 + dist * 0.06);
      let next = 0;
      await tw(300 + dist * 75, (k, r) => {
        const s = Math.sin(r * n * PI), w = 0.2 * Math.min(1, dist / 2.5);
        p.root.position.lerpVectors(a, b, k).addScaledVector(side, s * w);
        p.body.rotation.z = -Math.cos(r * n * PI) * 0.3 * Math.sin(PI * Math.min(1, r * 1.05)); p.body.rotation.x = 0.14 * Math.sin(PI * r);
        p.root.rotation.y = y0 + Math.cos(r * n * PI) * 0.35 * Math.sin(PI * r);
        if (r > next) { next += 0.09; burst('puff', p.root.position.clone().setY(0.03), 1, { speed: 0.6, up: 0.8, size: 0.05, life: 0.45, color: '#FFFFFF' }); }
      }, ease.io);
      burst('puff', b.clone().setY(0.05), 12, { dir: d.clone().setY(0.45), speed: 2.6, spread: 0.35, size: 0.09, life: 0.5, color: ['#FFFFFF', '#E3F1FF'] });
      S.scrape();
      const y = p.root.rotation.y;
      await tw(260, (k) => { p.root.rotation.y = y + 2 * PI * k; p.body.rotation.set(0.1 * (1 - k), 0, 0.2 * (1 - k)); }, ease.out);
      kick(p, -4);
    },
    /** rooks are trucks: rev, wheelie, floor it, slam the brakes */
    async r(p, a, b, dist) {
      const d = b.clone().sub(a).normalize(), back = a.clone().addScaledVector(d, -0.16);
      S.rev(0.3 + dist * 0.05);
      await tw(190, (k) => { p.root.position.lerpVectors(a, back, k); p.root.position.x += rand(-0.012, 0.012); p.body.rotation.x = -0.2 * k; }, ease.out);
      burst('puff', back.clone().setY(0.08), 9, { dir: d.clone().negate().setY(0.4), speed: 2.4, size: 0.12, life: 0.6, color: ['#D9D2C8', '#BFB6AA'] });
      let next = 0.1;
      await tw(230 + dist * 52, (k, r) => {
        p.root.position.lerpVectors(back, b, k); p.body.rotation.x = -0.34 * (1 - r) * (1 - r);
        if (r > next) { next += 0.14; burst('puff', p.root.position.clone().setY(0.08), 2, { dir: d.clone().negate().setY(0.5), speed: 1.4, size: 0.1, life: 0.5, color: '#CFC7BC' }); }
      }, ease.in);
      S.skid(); shake(0.16); wave(b.x, b.z, 0.05);
      await tw(130, (k) => { p.body.rotation.x = 0.36 * k; p.body.position.y = 0.02 * k; p.root.position.copy(b).addScaledVector(d, 0.07 * k); }, ease.out);
      await tw(170, (k) => { p.body.rotation.x = 0.36 * (1 - k); p.body.position.y = 0; p.root.position.copy(b).addScaledVector(d, 0.07 * (1 - k)); }, ease.in);
      land(p, 0.9);
    },
    /** queens float over in a pirouette and finish with a bow */
    async q(p, a, b, dist) {
      const turns = 1 + Math.round(dist / 3), y0 = p.root.rotation.y;
      S.twirl(0.4 + dist * 0.07);
      let next = 0;
      await tw(400 + dist * 72, (k, r) => {
        p.root.position.lerpVectors(a, b, k); p.root.position.y = 0.42 * Math.sin(PI * Math.pow(r, 0.8));
        p.root.rotation.y = y0 + turns * 2 * PI * k; p.body.rotation.z = 0.13 * Math.sin(PI * r);
        if (r > next) { next += 0.06; burst('glow', p.root.position.clone().setY(p.root.position.y + rand(0.1, 0.9)), 1, { speed: 0.5, up: 0.4, size: 0.035, life: 0.7, color: ['#FFE27A', '#FFC2E8', '#FFFFFF'], area: 0.35 }); }
      }, ease.io);
      p.body.rotation.z = 0; land(p, 0.6);
      await lean(p, 0.3, 120); await lean(p, 0, 140, ease.io);
    },
    /** kings waddle. Heavily. */
    async k(p, a, b, dist) {
      const n = dist > 1.6 ? 3 : 2;
      for (let i = 0; i < n; i++) {
        const s = a.clone().lerp(b, i / n), e = a.clone().lerp(b, (i + 1) / n), w = i % 2 ? -1 : 1;
        await tw(190, (k) => { p.root.position.lerpVectors(s, e, k); p.root.position.y = Math.sin(PI * k) * 0.13; p.body.rotation.z = w * 0.24 * Math.sin(PI * k); });
        land(p, 0.75, true); shake(0.1); S.thud(0.45);
      }
      p.body.rotation.set(0, 0, 0);
    },
  };

  async function travel(p, to) {
    const a = p.root.position.clone().setY(0), d = to.clone().sub(a), dist = d.length();
    if (dist < 0.02) return;
    K.gaze = p.root.position; // the whole army watches
    if (cfg.reduced) { await tw(260, (k) => p.root.position.lerpVectors(a, to, k), ease.io); S.move(); return; }
    if (!cfg.gags) { await tw(260 + dist * 30, (k) => { p.root.position.lerpVectors(a, to, k); p.root.position.y = Math.sin(PI * k) * (p.type === 'n' ? 1.3 : 0.28); }, ease.io); land(p, 0.8); return; }
    if (p.type !== 'q') await turn(p, yawOf(d), 90);
    await WALK[p.type](p, a, to, dist);
  }
  /** a piece let go from above the board */
  async function fall(p, to, power = 1) {
    const a = p.root.position.clone(), rx = p.body.rotation.x, rz = p.body.rotation.z;
    p.tx = p.tz = 0;
    await tw(90 + a.y * 70, (k) => { p.root.position.lerpVectors(a, to, k); p.root.position.y = a.y * (1 - k * k); p.body.rotation.x = rx * (1 - k); p.body.rotation.z = rz * (1 - k); });
    p.body.position.set(0, 0, 0); p.body.rotation.set(0, 0, 0);
    land(p, power); mood(p, 'happy', 0.6);
  }

  /* ====================== TAKING PIECES ====================== */
  const offstage = (p) => { p.holder.visible = false; p.away = true; };
  /** shoot off into the distance and turn into a twinkle */
  async function blastOff(X, to, ms = 850) {
    const a = X.root.position.clone(), rx = rand(2, 3.5) * 2 * PI, rz = rand(-1, 1) * 2 * PI, up = rand(1.5, 3);
    mood(X, 'scream'); X.fear = 0; S.whistleUp(ms / 1000);
    await tw(ms, (k, r) => {
      X.root.position.lerpVectors(a, to, ease.out(r)); X.root.position.y += Math.sin(PI * r) * up;
      tumble(X, rx * r, rz * r); X.root.scale.setScalar(1 - 0.35 * r);
    });
    offstage(X);
    star(to);
  }
  async function star(at) {
    const s = new T.Shape();
    for (let i = 0; i < 8; i++) { const r = i % 2 ? 0.16 : 1, a = (i / 8) * 2 * PI; if (i) s.lineTo(Math.cos(a) * r, Math.sin(a) * r); else s.moveTo(r, 0); }
    const m = K.add(mesh(new T.ShapeGeometry(s), glowMat('#FFF2B0')));
    m.position.copy(at); S.ting();
    await tw(420, (k) => { m.quaternion.copy(K.camera.quaternion); m.rotateZ(k * 1.4); m.scale.setScalar(Math.max(0.001, Math.sin(PI * k) * 1.5)); });
    drop(m);
  }
  const bitColor = (p) => ({ toy: { w: '#FFE9C9', b: '#2E2734' }, wood: { w: '#F0C58A', b: '#74402A' }, metal: { w: '#F3C65E', b: '#5D6A82' }, jelly: { w: '#FFAFC6', b: '#5A3DDB' } }[cfg.finish] || {})[p.color] || '#999';
  function shatter(X, n = 34) {
    const c = mid(X), col = bitColor(X);
    X.mesh.visible = X.face.group.visible = false; X.away = true;
    burst('bit', c, n, { speed: 4.2, up: 2.6, size: 0.13, life: 1.1, gravity: 12, drag: 0.6, color: [col, col, '#FFB84D'], area: 0.3 });
    if (cfg.faces) eyeballs(X);
  }
  /** googly eyes survive everything */
  function eyeballs(X) {
    for (const s of [-1, 1]) {
      const g = new T.Group(), r = 0.1;
      const a = mesh(new T.SphereGeometry(1, 18, 12), std('#FFFFFF', 0.18), true), b = mesh(new T.SphereGeometry(0.5, 14, 10), std('#17120E', 0.12));
      b.position.z = 0.72; b.scale.z = 0.62; g.add(a, b); g.scale.setScalar(r);
      g.position.copy(mid(X)).add(V3(s * 0.1, 0.25, 0));
      K.add(g);
      K.loose.push({ obj: g, r, s: r, t: 0, life: 2.6, v: V3(s * rand(0.8, 2.2), rand(3.5, 5), rand(-1.8, 1.8)), onBounce: (v) => S.tick(v) });
    }
  }

  const GAGS = {
    /** Bonk. Off into the sunset. */
    async yeet({ A, X, dir }) {
      await lean(A, -0.5, 240); S.whoosh(0.12);
      const a = A.root.position.clone(), b = X.root.position.clone().addScaledVector(dir, -0.5);
      await tw(95, (k) => { A.body.rotation.x = -0.5 + 1.15 * k; A.root.position.lerpVectors(a, b, k); A.root.position.y = 0.16 * Math.sin(PI * k); }, ease.in);
      S.bonk(); hit(90); shake(0.4); kick(X, 9); startle(b);
      say('BONK!', over(X), { color: '#FF5A1F' });
      burst('glow', mid(X).addScaledVector(dir, -0.2), 12, { speed: 3.4, up: 1.5, size: 0.06, life: 0.4, color: ['#FFE27A', '#FF8A3D'] });
      tw(260, (k) => { A.body.rotation.x = 0.65 * (1 - k); A.root.position.lerpVectors(b, a, k); }, ease.out);
      const side = dir.dot(K.right());
      await blastOff(X, K.sky(clamp(side * 0.75 + rand(-0.15, 0.15), -0.8, 0.8), 0.8, 30));
    },
    /** Leap into the sky, come down on top. The victim leaves as a pancake. */
    async pancake({ A, X, x, held }) {
      const a = A.root.position.clone();
      X.look = A.root.position; X.fear = 0; mood(X, 'calm');
      if (!held) await tw(170, (k) => { A.body.scale.set(1 + 0.2 * k, 1 - 0.3 * k, 1 + 0.2 * k); }, ease.out);
      S.boing(0.7); S.whistleDown(0.75);
      say('?', over(X, 0.35), { color: '#4A98E8', size: 0.7, life: 260 });
      const top = held ? 1.6 : 4.1;
      await tw(held ? 480 : 760, (k) => {
        A.root.position.lerpVectors(a, x, ease.out(clamp(k * 1.35, 0, 1)));
        A.root.position.y = mix(a.y, 0.06, k) + top * 4 * k * (1 - k);
        const u = clamp(k * 6, 0, 1); A.body.scale.set(mix(1.2, 0.94, u), mix(0.7, 1.1, u), mix(1.2, 0.94, u));
        if (!held) tumble(A, clamp(k / 0.8, 0, 1) * 4 * PI, 0);
        if (k > 0.62 && X.mood !== 'scream') { mood(X, 'scream'); X.fear = 1.5; }
      });
      A.body.rotation.set(0, 0, 0); A.body.position.set(0, 0, 0); A.body.scale.setScalar(1);
      X.fear = 0; X.body.scale.set(1.75, 0.045, 1.75); X.ss = X.sv = 0;
      S.splat(); hit(110); shake(0.75); wave(x.x, x.z, 0.26); dust(x, 20, 0.18); startle(x, 3.2);
      say('SPLAT!', over(A, 0.3), { color: '#E5383B', size: 1 });
      mood(A, 'smug', 1.4); kick(A, -10);
      await wait(330);
      // the pancake flaps away from underneath
      S.flutter(); kick(A, 6);
      tw(240, (k) => { A.root.position.y = 0.4 * Math.sin(PI * k); });
      K.toBench(X, { here: true, flat: true });
      await wait(230);
    },
    /** One clean cut. A pause. Then it slides apart. (They are fruit inside.) */
    async slice({ A, X, x }) {
      mood(A, 'angry'); await lean(A, 0.25, 150);
      S.shing(); const y0 = A.root.rotation.y, right = K.right(), h = X.h * 0.52;
      const arc = K.add(mesh(new T.RingGeometry(0.55, 1.15, 40, 1, 0, 2.3), glowMat('#FFFFFF', 0.95)));
      arc.position.set(x.x, h, x.z);
      tw(230, (k) => { arc.rotation.set(-PI / 2 + 0.28, 0, 0); arc.rotateZ(-k * 4.6); arc.material.opacity = 1 - k * k; arc.scale.setScalar(0.8 + 0.35 * k); }).then(() => drop(arc));
      await tw(230, (k) => { A.root.rotation.y = y0 + 3 * PI * k; A.body.rotation.x = 0.25 * (1 - k); }, ease.out);
      hit(70);
      // attacker turns his back, very cool. Victim has not noticed yet.
      mood(A, 'smug'); X.fear = 0; mood(X, 'calm');
      X.look = x.clone().addScaledVector(right, 4).setY(1); await wait(230);
      X.look = x.clone().addScaledVector(right, -4).setY(1); say('…?', over(X, 0.3), { color: '#6E685F', size: 0.6, life: 160 }); await wait(260);
      mood(X, 'scream'); X.look = null;
      const tilt = 0.42, n = right.clone().multiplyScalar(Math.sin(tilt)).setY(Math.cos(tilt)), slide = right.clone().multiplyScalar(Math.cos(tilt)).setY(-Math.sin(tilt));
      const c = V3(x.x, h, x.z), planeTop = new T.Plane().setFromNormalAndCoplanarPoint(n, c), planeLow = new T.Plane().setFromNormalAndCoplanarPoint(n.clone().negate(), c);
      const low = new T.Mesh(X.mesh.geometry, X.mats.body.clone());
      low.material.clippingPlanes = [planeLow]; low.castShadow = true;
      X.inner.updateWorldMatrix(true, false); X.inner.matrixWorld.decompose(low.position, low.quaternion, low.scale);
      K.add(low);
      Object.values(X.mats).forEach((m) => { m.clippingPlanes = [planeTop]; });
      const r = M3.radiusAt(X.type, h), face = K.add(mesh(new T.CircleGeometry(1, 36), new T.MeshStandardMaterial({ map: fruit(), roughness: 0.5, side: T.DoubleSide })));
      face.position.copy(c).addScaledVector(n, -0.002); face.quaternion.setFromUnitVectors(V3(0, 0, 1), n); face.scale.set(r / Math.cos(tilt), r, 1);
      S.slide(); burst('puff', c, 8, { speed: 1.4, up: 0.5, size: 0.04, life: 0.5, gravity: 5, solid: true, color: ['#F2475B', '#FF8592'] });
      say('SLICE!', over(X, 0.35), { color: '#2F9E6E' });
      await tw(430, (k) => { const o = slide.clone().multiplyScalar(0.62 * k); X.root.position.copy(x).add(o); planeTop.setFromNormalAndCoplanarPoint(n, c.clone().add(o)); }, ease.in);
      S.thud(0.5);
      burst('puff', x.clone().setY(0.4), 16, { speed: 1.6, up: 1.2, size: 0.2, life: 0.55, color: ['#FFFFFF', '#F4EADB'], area: 0.35 }); S.pop();
      offstage(X); drop(low); drop(face);
      await wait(110);
    },
    /** It was a cannon all along. */
    async cannon({ A, X, x, dir }) {
      await lean(A, -0.12, 120);
      await tw(240, (k) => { A.body.rotation.x = mix(-0.12, 1.02, k); A.body.position.y = 0.14 * k; }, ease.back);
      S.fuse(); const top = () => V3(0, A.h * 0.98, 0).applyMatrix4(A.body.matrixWorld);
      for (let i = 0; i < 4; i++) { burst('glow', top(), 3, { speed: 1.2, up: 1.6, size: 0.04, life: 0.25, color: ['#FFE27A', '#FF8A3D'] }); kick(A, 2 + i); await wait(70); }
      const from = top(), ballM = K.add(mesh(new T.SphereGeometry(0.17, 20, 14), std('#1B1A1D', 0.35, 0.6), true)), to = mid(X), a = A.root.position.clone();
      S.boom(); K.flash(from, '#FFB070', 30, 90); shake(0.5); hit(40); kick(A, -14);
      burst('puff', from, 18, { dir: dir.clone().setY(0.15), speed: 3.2, spread: 0.55, size: 0.17, life: 0.7, color: ['#FFFFFF', '#E9E2D6', '#CFC6B8'] });
      tw(120, (k) => { A.root.position.copy(a).addScaledVector(dir, -0.22 * k); }, ease.out).then(() => tw(260, (k) => { A.root.position.copy(a).addScaledVector(dir, -0.22 * (1 - k)); A.body.rotation.x = 1.02 * (1 - k); A.body.position.y = 0.14 * (1 - k); }, ease.io));
      mood(X, 'scream');
      await tw(70 + from.distanceTo(to) * 32, (k) => ballM.position.lerpVectors(from, to, k));
      drop(ballM); hit(60);
      S.crash(); shake(0.6); wave(x.x, x.z, 0.18); startle(x, 2.8); K.flash(to, '#FF8A3D', 24, 80);
      burst('puff', to, 14, { speed: 2.4, up: 1.4, size: 0.2, life: 0.6, color: ['#FFF4E2', '#FFC98A'] });
      say('KABOOM!', over(X, 0.3), { color: '#FF5A1F', size: 1 });
      shatter(X);
      await wait(430);
    },
    /** If looks could kill. */
    async laser({ A, X, x }) {
      const a = A.root.position.clone(), low = X.mats.body.color.clone(), black = new T.Color('#1A1512');
      S.charge(0.4); mood(A, 'angry');
      await tw(380, (k) => { A.root.position.y = a.y + 0.55 * k; A.mats.black.color.setRGB(0.09 + 0.91 * k, 0.07 * (1 - k), 0.05 * (1 - k)); A.mats.black.emissive.setRGB(1.6 * k, 0.05 * k, 0); }, ease.io);
      const beams = [-1, 1].map((s) => { const g = new T.CylinderGeometry(1, 1, 1, 10, 1, true).translate(0, 0.5, 0).rotateX(PI / 2); const o = K.add(mesh(g, glowMat('#FF2A1F', 0.85))), c = mesh(g, glowMat('#FFE9E0')); c.scale.set(0.42, 0.42, 1); o.add(c); return { o, s }; });
      S.zap(0.5); mood(X, 'scream'); X.fear = 1.6;
      await tw(520, (k) => {
        const t = mid(X);
        for (const { o, s } of beams) {
          const e = A.face.eyes[s < 0 ? 0 : 1].eye.getWorldPosition(V3()); o.position.copy(e); o.lookAt(t.clone().add(V3(rand(-0.03, 0.03), rand(-0.1, 0.1), 0)));
          const w = 0.035 * rand(0.7, 1.3) * Math.min(1, (1 - k) * 8); o.scale.set(w, w, e.distanceTo(t));
        }
        X.mats.body.color.lerpColors(low, black, Math.min(1, k * 1.5)); X.mats.body.clearcoat = 0; X.mats.body.metalness = 0; X.mats.body.roughness = mix(0.4, 1, k);
        if (Math.random() < 0.5) burst('glow', t, 1, { speed: 2.4, up: 1.4, size: 0.04, life: 0.35, color: ['#FFE27A', '#FF5A1F'], gravity: 6 });
        if (Math.random() < 0.35) burst('puff', over(X, -0.2), 1, { speed: 0.3, up: 4, size: 0.11, life: 0.8, color: '#5A524C' });
        K.flash(t, '#FF4020', 14, 60); shake(0.02);
      });
      beams.forEach(({ o }) => drop(o));
      X.fear = 0; mood(X, 'calm'); X.look = K.camera.position.clone();
      tw(400, (k) => { A.root.position.y = a.y + 0.55 * (1 - k); A.mats.black.color.setRGB(mix(1, 0.09, k), 0.07 * k, 0.05 * k); A.mats.black.emissive.setRGB(1.6 * (1 - k), 0, 0); }, ease.io).then(() => { A.mats.black.color.set('#17120E'); A.mats.black.emissive.set(0); });
      X.blink = 0.12; await wait(260); X.blink = 0.12; await wait(260);
      mood(X, 'puff'); kick(X, 6); S.cough(); burst('puff', headPos(X).add(V3(0, 0, 0)), 5, { speed: 0.7, up: 0.9, size: 0.09, life: 0.6, color: '#6B625B' }); say('*cough*', over(X, 0.25), { color: '#6E685F', size: 0.5, life: 260 });
      await wait(340);
      S.crumble();
      await tw(330, (k) => { X.body.scale.set(1 + 0.45 * k, Math.max(0.02, 1 - k), 1 + 0.45 * k); if (Math.random() < 0.8) burst('bit', x.clone().setY(0.2 + (1 - k) * 0.6), 3, { speed: 1.1, up: 1, size: 0.06, life: 0.8, gravity: 9, color: ['#2A2420', '#453C35', '#15110E'], area: 0.25 }); }, ease.in);
      offstage(X);
      burst('puff', x.clone().setY(0.1), 9, { speed: 1.2, up: 0.6, size: 0.13, life: 0.6, color: ['#6B625B', '#8A8078'] });
      if (cfg.faces) eyeballs(X);
      await wait(90);
    },
    /** A royal slap, straight into the camera lens. */
    async splat({ A, X, dir }) {
      const y0 = A.root.rotation.y;
      S.whoosh(0.2);
      await tw(200, (k) => { A.root.rotation.y = y0 - 1.1 * k; A.body.rotation.z = -0.2 * k; }, ease.out);
      await tw(110, (k) => { A.root.rotation.y = y0 - 1.1 + 2.6 * k; A.body.rotation.z = -0.2 + 0.5 * k; }, ease.in);
      S.smack(); hit(90); shake(0.4); startle(X.root.position); say('SMACK!', over(X), { color: '#8B78E6' });
      tw(300, (k) => { A.root.rotation.y = y0 + 1.5 * (1 - k); A.body.rotation.z = 0.3 * (1 - k); }, ease.out);
      mood(X, 'scream'); X.fear = 0; X.away = true; S.whistleUp(0.4);
      const a = X.root.position.clone(), cam = K.camera, s = 0.82 / X.h, spot = V3(rand(-0.16, 0.16), -0.36, -2.3), q = new T.Quaternion(), turns = rand(1.6, 2.4) * 2 * PI;
      const glass = (o) => cam.localToWorld(o.clone());
      await tw(430, (k, r) => { X.root.position.lerpVectors(a, glass(spot), ease.in(r)); X.root.position.y += Math.sin(PI * r) * 0.9; tumble(X, turns * (1 - r), 1.4 * (1 - r)); X.root.scale.setScalar(mix(1, s, r)); q.copy(cam.quaternion); X.root.quaternion.slerp(q, r); });
      X.body.rotation.set(0, 0, 0); X.body.position.set(0, 0, 0);
      S.splat(); shake(0.55); mood(X, 'dead'); burst('puff', glass(spot.clone().setY(0)), 8, { speed: 0.9, up: 0.6, size: 0.04, life: 0.35 });
      // the victim slides down the glass while the game carries on behind it
      const e = K.epoch;
      (async () => {
        const stick = (y) => { X.root.position.copy(glass(V3(spot.x, y, spot.z))); X.root.quaternion.copy(cam.quaternion); X.body.scale.set(1.22, 1.05, 0.2); };
        await tw(430, () => stick(spot.y)); S.squeakSlide();
        await tw(950, (k) => stick(spot.y - 1.5 * (0.18 * Math.sin(k * 9) * k * (1 - k) + k * k)));
        if (e !== K.epoch) return;
        offstage(X); K.toBench(X);
      })();
      await wait(300);
      return 'handled';
    },
    /** Run off the cliff, hover, realise, fall. */
    async trapdoor({ X, x, sq }) {
      const col = cfg.colors[((sq >> 3) + (sq & 7)) % 2 ? 'dark' : 'light'], hole = K.add(mesh(new T.PlaneGeometry(0.97, 0.97).rotateX(-PI / 2), new T.MeshBasicMaterial({ map: pit(), toneMapped: false })));
      hole.position.set(x.x, 0.002, x.z);
      const doors = [-1, 1].map((s) => {
        const g = new T.Group(), d = mesh(new T.BoxGeometry(0.485, 0.05, 0.97), std(col, 0.5), true);
        d.position.set(-s * 0.243, -0.02, 0); g.position.set(x.x + s * 0.485, 0.02, x.z); g.add(d); K.add(g); return { g, s };
      });
      K.tile(sq); X.fear = 0; X.away = true; mood(X, 'calm'); S.creak();
      await tw(230, (k) => doors.forEach(({ g, s }) => { g.rotation.z = -s * 1.95 * k; }), ease.back);
      S.clunk(); X.look = x.clone().setY(-3);
      await wait(260);
      X.look = K.camera.position.clone(); mood(X, 'sad');
      await turn(X, yawOf(K.camera.position.clone().sub(x)), 180);
      say('uh-oh', over(X, 0.3), { color: '#4A98E8', size: 0.75, life: 330 });
      await wait(380);
      mood(X, 'scream'); X.fear = 2; await wait(150); X.fear = 0;
      Object.values(X.mats).forEach((m) => { m.clippingPlanes = [new T.Plane(V3(0, 1, 0), 0)]; });
      S.whistleDown(0.55); kick(X, 12);
      await tw(330, (k) => { X.root.position.y = -2.6 * k; }, ease.in);
      offstage(X);
      await wait(190);
      S.thud(0.35); burst('puff', x.clone().setY(0.05), 7, { speed: 0.5, up: 3, size: 0.12, life: 0.6, color: '#EFE6D8' });
      say('…poof', x.clone().setY(0.6), { color: '#A39C91', size: 0.45, life: 120 });
      await tw(150, (k) => doors.forEach(({ g, s }) => { g.rotation.z = -s * 1.95 * (1 - k); }), ease.in);
      S.clunk(); doors.forEach(({ g }) => drop(g)); drop(hole); K.tile(sq, true); wave(x.x, x.z, 0.05);
    },
    /** They come in peace. They leave with your pawn. */
    async ufo({ X, x }) {
      const u = K.add(saucer()), side = x.x > 0 ? -1 : 1, far = V3(x.x + side * 7, 6.5, x.z - 5), at = V3(x.x, 2.6, x.z);
      S.ufo(1.7); X.look = u.position;
      const spinUp = (t) => { u.userData.rim.rotation.y = t; u.userData.rim.children.forEach((c, i) => { c.material.color.set((Math.floor(t * 2) + i) % 2 ? '#FFE27A' : '#FF5A9E'); }); };
      await tw(520, (k) => { u.position.lerpVectors(far, at, k); u.rotation.z = side * 0.5 * (1 - k); spinUp(k * 6); }, ease.out3);
      const beam = K.add(mesh(new T.CylinderGeometry(0.17, 0.62, 2.5, 32, 1, true), glowMat('#9BF5C8', 0)));
      beam.position.set(x.x, 1.27, x.z);
      await tw(130, (k) => { beam.material.opacity = 0.42 * k; });
      X.fear = 0; mood(X, 'scared'); const y0 = X.root.rotation.y;
      say('bye!', over(X, 0.2), { color: '#3FAE7C', size: 0.6, life: 420, up: 0.6 });
      await tw(760, (k, r) => {
        X.root.position.y = 2.2 * k; X.root.rotation.y = y0 + 9 * k; X.body.rotation.z = Math.sin(r * 14) * 0.25; X.root.scale.setScalar(1 - 0.72 * k * k);
        beam.material.opacity = 0.36 + 0.1 * Math.sin(r * 60); spinUp(6 + r * 12); u.position.y = at.y + Math.sin(r * 12) * 0.05;
        if (Math.random() < 0.4) burst('glow', x.clone().setY(rand(0, 2)), 1, { speed: 0.2, up: 5, size: 0.03, life: 0.5, color: '#C9FFE4', area: 0.4 });
      }, ease.io);
      offstage(X); drop(beam); S.slurp(); kickObj(u);
      await wait(140);
      const s = K.sky(-side * 0.7, 0.85, 34), a = u.position.clone();
      S.whoosh(0.3);
      await tw(330, (k) => { u.position.lerpVectors(a, s, k); u.rotation.z = side * 0.6; u.scale.set(1 + 1.2 * k, 1 - 0.4 * k, 1); spinUp(20 + k * 8); }, ease.in3);
      star(s); drop(u);
    },
    /** 1000 kg. Special delivery. */
    async weight({ X, x }) {
      const w = K.add(anvil()), sh = K.add(mesh(new T.CircleGeometry(0.62, 32).rotateX(-PI / 2), glowMat('#1C1108', 0)));
      sh.position.set(x.x, 0.014, x.z); w.position.set(x.x, 12, x.z); w.rotation.y = yawOf(K.camera.position.clone().sub(x));
      X.fear = 0; mood(X, 'calm'); X.look = w.position; S.whistleDown(0.7);
      tw(640, (k) => { sh.material.opacity = 0.42 * k; sh.scale.setScalar(1.6 - 0.6 * k); });
      await wait(200); say('?', over(X, 0.3), { color: '#4A98E8', size: 0.7, life: 150 }); await wait(220);
      mood(X, 'scream');
      await tw(260, (k) => { w.position.y = mix(9, 0.05, k); }, ease.in);
      drop(sh); X.body.scale.set(1.6, 0.045, 1.6); X.ss = X.sv = 0;
      S.clang(); hit(110); shake(0.85); wave(x.x, x.z, 0.3); dust(x, 24, 0.2); startle(x, 3.4); say('CLANG!', x.clone().setY(1.5), { color: '#1C1A17', size: 1 });
      await wait(380);
      S.boing(0.6);
      const s = K.sky(rand(-0.5, 0.5), 1.4, 15), a = w.position.clone();
      tw(420, (k) => { w.position.lerpVectors(a, s, k); w.rotation.z = k * 3; }, ease.in).then(() => drop(w));
      await wait(130); S.flutter(); K.toBench(X, { here: true, flat: true });
      await wait(150);
    },
    /** A boxing glove on a spring. Obviously. */
    async glove({ X, x, dir }) {
      const r = K.right(), side = roll() < 0.5 ? -1 : 1, out = r.clone().multiplyScalar(side), from = x.clone().addScaledVector(out, 6).setY(4.2), g = K.add(boxingGlove()), to = mid(X).addScaledVector(out, 0.25);
      const put = (k) => { const t = from.clone().lerp(to, k), d = t.distanceTo(from) + 1.5; g.position.copy(t); g.lookAt(to.clone().addScaledVector(out, -3).setY(to.y - 1.9)); g.userData.coil.scale.z = d; };
      X.look = g.position; S.creak();
      await tw(220, (k) => put(0.2 * k), ease.out);
      mood(X, 'scared'); await tw(230, (k) => put(0.2 - 0.07 * Math.sin(k * PI * 4)));
      S.whoosh(0.15); await tw(110, (k) => put(0.2 + 0.8 * k), ease.in);
      S.smack(); hit(100); shake(0.6); startle(x); say('POW!', over(X), { color: '#E5383B', size: 1 });
      burst('glow', to, 14, { speed: 3.6, up: 1.6, size: 0.07, life: 0.4, color: ['#FFE27A', '#FF5A1F'] });
      tw(360, (k) => put(1 - k * 1.1), ease.in).then(() => drop(g));
      await blastOff(X, K.sky(-side * 0.85, 0.5, 26), 700);
    },
    /** 3, 2, 1. */
    async rocket({ A, X, x }) {
      const rk = K.add(rocketModel()), y = X.root.rotation.y;
      const strap = () => { rk.position.copy(V3(0, 0.12, -0.36).applyMatrix4(X.body.matrixWorld)); rk.quaternion.copy(X.root.quaternion).multiply(X.body.quaternion); };
      S.clunk(); X.fear = 0; mood(X, 'calm'); kick(X, 5);
      await tw(200, (k) => { strap(); rk.scale.setScalar(Math.max(0.01, k)); }, ease.back);
      for (const n of ['3', '2', '1']) { say(n, over(X, 0.35), { color: '#FF5A1F', size: 0.8, life: 10, up: 0 }); S.blip(n === '1'); if (n === '2') mood(X, 'scared'); await tw(185, strap); }
      mood(X, 'scream'); S.rocket(1); rk.userData.fire.visible = true; shake(0.4);
      burst('puff', x.clone().setY(0.1), 18, { speed: 2.6, up: 0.4, size: 0.18, life: 0.8, color: ['#FFFFFF', '#E9E2D6', '#FFD9A8'] });
      const s = K.sky(clamp(x.x * 0.12, -0.5, 0.5), 0.62, 19), a = X.root.position.clone();
      await tw(820, (k, r) => {
        const q = a.clone().lerp(s, k), w = 0.5 * Math.sin(PI * r); q.x += Math.sin(r * 15) * w; q.z += Math.cos(r * 15) * w * 0.5;
        X.root.position.copy(q); X.root.rotation.y = y + r * 8; X.body.rotation.x = 0.2 * Math.sin(r * 10); X.root.updateMatrixWorld(true); strap();
        rk.userData.fire.scale.set(1, rand(0.7, 1.4), 1); X.root.scale.setScalar(1 - 0.3 * r);
        burst('puff', rk.position, 1, { speed: 0.4, up: -1, size: 0.12, life: 0.6, color: ['#FFFFFF', '#FFC98A'] });
      }, ease.in);
      offstage(X); drop(rk); S.boom(); shake(0.3);
      for (const c of ['#FF5A1F', '#F5CF3D', '#4A98E8', '#FF6FB5']) burst('glow', s, 16, { speed: 5, up: 3.4, size: 0.12, life: 0.9, color: c, gravity: 3, drag: 1.6 });
      for (const v of [-1, 1]) POOLBURST(s, v);
    },
    /** Pump it up, let it go. */
    async balloon({ A, X, x }) {
      X.fear = 0; mood(X, 'scared');
      for (const g of [1.28, 1.62, 2.05]) {
        kick(A, 6); mood(A, 'puff'); S.inflate(g);
        const s0 = X.body.scale.x;
        await tw(170, (k) => { const s = mix(s0, g, k); X.body.scale.set(s, mix(1, s, 0.55), s); }, ease.back);
        await wait(45);
      }
      mood(A, 'happy'); X.look = K.camera.position.clone(); await wait(260);
      S.pfft(1); mood(X, 'scream'); const a = X.root.position.clone(), q = rand(0, 6), end = K.sky(rand(-0.6, 0.6), 0.95, 17), s1 = X.body.scale.clone();
      await tw(1050, (k, r) => {
        const w = 1.9 * Math.sin(PI * Math.min(1, r * 1.1));
        X.root.position.lerpVectors(a, end, ease.in(r)); X.root.position.x += Math.sin(r * 19 + q) * w - Math.sin(q) * w; X.root.position.z += Math.cos(r * 15 + q) * w - Math.cos(q) * w; X.root.position.y += 1.5 * Math.abs(Math.sin(r * 11));
        X.root.rotation.y = r * 21; X.body.scale.copy(s1).multiplyScalar(mix(1, 0.22, r)); tumble(X, Math.sin(r * 17) * 1.5, r * 9); X.sv += rand(-1, 1);
        if (Math.random() < 0.6) burst('puff', mid(X), 1, { speed: 0.5, up: 0.4, size: 0.07, life: 0.4 });
      });
      offstage(X); star(end);
    },
  };
  function POOLBURST(s, v) { burst('glow', s.clone().add(V3(v * 0.8, 0.3, 0)), 10, { speed: 3.4, up: 2.4, size: 0.08, life: 0.8, color: '#FFFFFF', gravity: 3 }); }
  const SIGNATURE = { p: 'yeet', n: 'pancake', b: 'slice', r: 'cannon', q: 'laser', k: 'splat' };
  const ANYONE = ['trapdoor', 'ufo', 'weight', 'glove', 'rocket', 'balloon'];
  const FROM_ABOVE = ['pancake', 'trapdoor', 'ufo', 'weight', 'rocket', 'glove'];
  let lastGag = '';

  async function capture(A, X, home, j) {
    const x = X.root.position.clone().setY(0), from = K.pos(j.rec.from), dir = x.clone().sub(from).normalize(), held = j.dragged || A.held;
    K.gaze = X.root.position; X.look = A.root.position; mood(X, 'scared'); X.fear = 1;
    if (cfg.reduced || !cfg.gags) { // short and serious
      const a = A.root.position.clone();
      await tw(held ? 120 : 260, (k) => { A.root.position.lerpVectors(a, home, k); A.root.position.y = mix(a.y, 0, k) + (held ? 0 : Math.sin(PI * k) * 0.4); }, ease.in);
      S.capture(); hit(50); A.body.rotation.set(0, 0, 0); land(A, 1, true); shake(0.25); burst('bit', mid(X), 14, { speed: 3, up: 2, size: 0.09, life: 0.7, gravity: 10, color: bitColor(X) });
      K.toBench(X, { here: true });
      return;
    }
    dice = (j.seed * 2654435761) >>> 0; roll(); roll();
    let name = K.V.force || (held ? FROM_ABOVE[(roll() * FROM_ABOVE.length) | 0] : roll() < 0.52 ? SIGNATURE[A.type] : ANYONE[(roll() * ANYONE.length) | 0]);
    if (!K.V.force && name === lastGag) name = ANYONE[(ANYONE.indexOf(name) + 1 + ((roll() * 4) | 0)) % ANYONE.length];
    lastGag = K.V.lastGag = name;
    const tall = ['ufo', 'weight', 'rocket', 'pancake'].includes(name); // these need headroom
    K.cine(x.clone().setY(tall ? 1.3 : 0.6), tall || cfg.clock ? 0.4 : 0.5, cfg.clock ? 1.15 : tall ? 1.2 : 1.42);
    if (held) { // step aside in mid-air and enjoy the view
      const a = A.root.position.clone(), b = x.clone().addScaledVector(dir, -0.95).setY(name === 'pancake' ? 1.2 : 0.75);
      A.drag = null; mood(A, 'smug'); A.tx = A.tz = 0;
      const rx = A.body.rotation.x, rz = A.body.rotation.z;
      await tw(170, (k) => { A.root.position.lerpVectors(a, b, k); A.body.rotation.x = rx * (1 - k); A.body.rotation.z = rz * (1 - k); }, ease.out);
      A.root.rotation.y = yawOf(dir);
    } else {
      mood(A, 'angry');
      const gap = A.root.position.distanceTo(x);
      if ('brq'.includes(A.type) && gap > 1.7) await travel(A, x.clone().addScaledVector(dir, -1.05));
      await turn(A, yawOf(dir), 90);
    }
    turn(X, yawOf(dir) + PI, 140);
    const r = await GAGS[name]({ A, X, x, dir, sq: j.rec.captureSq, held });
    if (r !== 'handled' && X.away) K.toBench(X);
    K.cineOff();
    mood(A, name === 'slice' ? 'smug' : 'happy', 1.2);
    if (held) await fall(A, home, 1.1); else if (A.root.position.clone().setY(0).distanceTo(home) > 0.05) await travel(A, home); else A.root.position.copy(home);
    kick(A, 5);
  }

  /* ---------------- props ---------------- */
  function tex(size, draw) { const c = document.createElement('canvas'); c.width = c.height = size; draw(c.getContext('2d'), size); const t = new T.CanvasTexture(c); t.colorSpace = T.SRGBColorSpace; return t; }
  let pitTex = null; const fruits = [];
  const pit = () => pitTex || (pitTex = tex(128, (c) => { const g = c.createRadialGradient(64, 64, 10, 64, 64, 92); g.addColorStop(0, '#000'); g.addColorStop(0.65, '#0E0704'); g.addColorStop(1, '#3B2415'); c.fillStyle = g; c.fillRect(0, 0, 128, 128); }));
  function fruit() {
    const i = (roll() * 3) | 0;
    return fruits[i] || (fruits[i] = tex(256, (c) => {
      const ring = (r, col) => { c.fillStyle = col; c.beginPath(); c.arc(128, 128, r, 0, 7); c.fill(); };
      const seeds = (n, r, a, b, col) => { c.fillStyle = col; for (let k = 0; k < n; k++) { const t = (k / n) * 2 * PI; c.save(); c.translate(128, 128); c.rotate(t); c.beginPath(); c.ellipse(r, 0, a, b, 0, 0, 7); c.fill(); c.restore(); } };
      if (i === 0) { ring(128, '#2F8F4E'); ring(114, '#DDF2C8'); ring(104, '#F2475B'); ring(60, '#FF6B7A'); seeds(11, 74, 9, 5, '#2A1512'); seeds(6, 38, 8, 4, '#2A1512'); } // watermelon
      else if (i === 1) { ring(128, '#7A5A34'); ring(120, '#8CC63F'); ring(84, '#A9D94F'); seeds(22, 56, 8, 4, '#1F1A12'); ring(34, '#F1F6D3'); } // kiwi
      else { ring(128, '#F28C1E'); ring(118, '#FFF0D2'); c.fillStyle = '#FFA733'; for (let k = 0; k < 9; k++) { const t = (k / 9) * 2 * PI; c.beginPath(); c.moveTo(128 + Math.cos(t) * 12, 128 + Math.sin(t) * 12); c.arc(128, 128, 106, t - 0.29, t + 0.29); c.fill(); } } // orange
    }));
  }
  function saucer() {
    const g = new T.Group();
    const hull = mesh(new T.LatheGeometry([[0, -0.1], [0.3, -0.09], [0.72, 0.02], [0.74, 0.05], [0.4, 0.15], [0.26, 0.18], [0, 0.18]].map((a) => new T.Vector2(a[0], a[1])), 48), std('#B9C3D2', 0.25, 0.9), true);
    const dome = mesh(new T.SphereGeometry(0.28, 28, 14, 0, 2 * PI, 0, PI / 2), new T.MeshPhysicalMaterial({ color: '#9BF5C8', roughness: 0.05, transparent: true, opacity: 0.6, clearcoat: 1 }));
    dome.position.y = 0.16;
    const pilot = mesh(new T.SphereGeometry(0.12, 18, 12), std('#62C370', 0.5)); pilot.position.y = 0.25; pilot.scale.y = 1.2;
    const rimG = new T.Group();
    for (let i = 0; i < 10; i++) { const a = (i / 10) * 2 * PI, l = mesh(new T.SphereGeometry(0.045, 10, 8), glowMat('#FFE27A')); l.position.set(Math.cos(a) * 0.66, 0.06, Math.sin(a) * 0.66); rimG.add(l); }
    for (const s of [-1, 1]) { const e = mesh(new T.SphereGeometry(0.034, 10, 8), std('#111', 0.2)); e.position.set(s * 0.05, 0.28, 0.1); g.add(e); }
    g.add(hull, dome, pilot, rimG); g.userData.rim = rimG; g.scale.setScalar(1.15);
    return g;
  }
  const kickObj = (o) => { const s = o.scale.x; tw(140, (k) => { const u = Math.sin(PI * k); o.scale.set(s * (1 + 0.22 * u), s * (1 - 0.22 * u), s * (1 + 0.22 * u)); }); };
  function anvil() {
    const g = new T.Group(), m = std('#2B2D33', 0.42, 0.7); m.flatShading = true;
    const b = mesh(new T.CylinderGeometry(0.4, 0.62, 0.8, 4).rotateY(PI / 4).translate(0, 0.4, 0), m, true), ring = mesh(new T.TorusGeometry(0.15, 0.045, 12, 28).translate(0, 0.92, 0), m, true);
    const label = mesh(new T.PlaneGeometry(0.62, 0.36), new T.MeshBasicMaterial({ transparent: true, depthWrite: false, map: tex(256, (c) => { c.fillStyle = '#fff'; c.textAlign = 'center'; c.font = '800 92px "Bricolage Grotesque", sans-serif'; c.fillText('1000', 128, 130); c.font = '800 52px "Bricolage Grotesque", sans-serif'; c.fillText('KG', 128, 186); }) }));
    label.geometry.scale(1, 1.7, 1); label.position.set(0, 0.4, 0.375); label.rotation.x = -0.19;
    g.add(b, ring, label);
    return g;
  }
  function boxingGlove() {
    const g = new T.Group(), red = std('#E5383B', 0.3), white = std('#FFF6EC', 0.6);
    const fist = mesh(new T.SphereGeometry(0.36, 28, 20).scale(1, 0.92, 1.12), red, true), thumb = mesh(new T.SphereGeometry(0.16, 18, 12).scale(1, 0.9, 1.6), red, true), cuff = mesh(new T.CylinderGeometry(0.25, 0.29, 0.26, 28).rotateX(PI / 2), white, true);
    thumb.position.set(0.27, 0.12, -0.02); cuff.position.z = -0.42;
    const pts = []; for (let i = 0; i <= 260; i++) { const a = (i / 260) * 2 * PI * 13; pts.push(V3(Math.cos(a) * 0.13, Math.sin(a) * 0.13, -i / 260)); }
    const coil = mesh(new T.TubeGeometry(new T.CatmullRomCurve3(pts), 300, 0.022, 6), std('#C9CED6', 0.3, 0.9), true); coil.position.z = -0.5;
    g.add(fist, thumb, cuff, coil); g.userData.coil = coil;
    return g;
  }
  function rocketModel() {
    const g = new T.Group(), w = std('#FFF6EC', 0.35), red = std('#E5383B', 0.35);
    const b = mesh(new T.CylinderGeometry(0.13, 0.13, 0.62, 24).translate(0, 0.4, 0), w, true), n = mesh(new T.ConeGeometry(0.13, 0.26, 24).translate(0, 0.84, 0), red, true);
    g.add(b, n);
    for (let i = 0; i < 3; i++) { const f = mesh(new T.BoxGeometry(0.03, 0.2, 0.16).translate(0, 0.18, 0.18), red, true); f.rotation.y = (i / 3) * 2 * PI; g.add(f); }
    const fire = new T.Group(), f1 = mesh(new T.ConeGeometry(0.12, 0.6, 16).rotateX(PI).translate(0, -0.22, 0), glowMat('#FF8A3D', 0.9)), f2 = mesh(new T.ConeGeometry(0.06, 0.36, 16).rotateX(PI).translate(0, -0.1, 0), glowMat('#FFF2B0'));
    fire.add(f1, f2); fire.visible = false; g.add(fire); g.userData.fire = fire;
    return g;
  }

  /* ====================== SPECIAL MOMENTS ====================== */
  /** The king shuffles over, the rook vaults him, and they bump. */
  async function castle(king, rook, kh, rh) {
    if (cfg.reduced || !cfg.gags) { const a = king.root.position.clone(), b = rook.root.position.clone(); await tw(380, (k) => { king.root.position.lerpVectors(a, kh, k); rook.root.position.lerpVectors(b, rh, k); rook.root.position.y = Math.sin(PI * k) * 1.9; }, ease.io); S.castle(); land(rook, 1, true); return; }
    K.gaze = king.root.position;
    const d = kh.clone().sub(king.root.position), y = yawOf(d);
    king.drag = null; king.root.position.y = 0; king.body.rotation.set(0, 0, 0); turn(king, y, 100); turn(rook, y + PI, 100);
    mood(king, 'scared'); mood(rook, 'happy');
    const a = rook.root.position.clone();
    const vault = (async () => {
      await wait(190); kick(rook, -6); await wait(110); S.boing(0.8); S.whoosh(0.4); kick(rook, 9);
      await tw(620, (k) => { rook.root.position.lerpVectors(a, rh, ease.io(k)); rook.root.position.y = 2.35 * 4 * k * (1 - k); tumble(rook, 2 * PI * ease.io(k), 0); });
      rook.body.rotation.set(0, 0, 0); rook.body.position.set(0, 0, 0); land(rook, 1.4);
    })();
    if (king.root.position.distanceTo(kh) > 0.05) await WALK.k(king, king.root.position.clone(), kh, 2);
    await vault;
    const c = kh.clone().lerp(rh, 0.5).setY(0.9), q = yawOf(rh.clone().sub(kh));
    mood(king, 'happy', 1.2); mood(rook, 'happy', 1.2);
    await Promise.all([turn(king, q, 110), turn(rook, q + PI, 110)]);
    await Promise.all([lean(king, 0.3, 90), lean(rook, 0.3, 90)]);
    S.castle(); S.ting(); burst('glow', c, 16, { speed: 2.6, up: 1.4, size: 0.06, life: 0.5, color: ['#FFE27A', '#FFFFFF', '#4A98E8'] }); say('BFFs!', c.clone().setY(2.1), { color: '#4A98E8', size: 0.8 });
    kick(king, 6); kick(rook, 6);
    await Promise.all([lean(king, 0, 160), lean(rook, 0, 160)]);
  }

  /** Transformation sequence, complete with spinning. */
  async function promote(p) {
    const at = p.root.position.clone().setY(0), y0 = p.root.rotation.y;
    if (cfg.reduced || !cfg.gags) { K.redress(p); kick(p, 10); S.promote(); return; }
    K.cine(at.clone().setY(1), 0.75, 1.5);
    const pillar = K.add(mesh(new T.CylinderGeometry(0.5, 0.5, 9, 40, 1, true).translate(0, 4.5, 0), glowMat('#FFF0B5', 0)));
    pillar.position.copy(at); mood(p, 'happy'); S.charge(0.75);
    let n = 0;
    await tw(820, (k, r) => {
      p.root.position.y = 0.75 * ease.out(r); p.root.rotation.y = y0 + 26 * r * r; p.body.scale.set(1 - 0.35 * r, 1 + 0.3 * r, 1 - 0.35 * r); pillar.material.opacity = 0.5 * r; pillar.scale.set(1 - 0.3 * r, 1, 1 - 0.3 * r);
      if (r > n) { n += 0.035; const a = r * 30; burst('glow', at.clone().add(V3(Math.cos(a) * 0.55, r * 1.8, Math.sin(a) * 0.55)), 1, { speed: 0.2, up: 2, size: 0.06, life: 0.7, color: ['#FFE27A', '#FF6FB5', '#FFFFFF', '#8B78E6'] }); }
    });
    K.flash(at.clone().setY(1.2), '#FFF2C0', 60, 110); shake(0.35); hit(60);
    K.redress(p); p.body.scale.setScalar(1);
    S.promote(); S.ting();
    for (const c of ['#F5CF3D', '#FF5A1F', '#8B78E6', '#3FAE7C']) burst('bit', at.clone().setY(1.3), 10, { speed: 4, up: 3, size: 0.08, life: 1.2, gravity: 8, color: c });
    say('TA-DA!', at.clone().setY(2.3), { color: '#F5A623', size: 1.05, life: 700 });
    tw(300, (k) => { pillar.material.opacity = 0.5 * (1 - k); pillar.scale.setScalar(1 + k); }).then(() => drop(pillar));
    mood(p, 'happy', 1.6);
    await tw(420, (k) => { p.body.scale.setScalar(mix(0.25, 1, k)); p.root.rotation.y = y0 + 2 * PI * k; }, ease.back);
    await tw(170, (k) => { p.root.position.y = 0.75 * (1 - k); }, ease.in);
    land(p, 1.3);
  }

  function check(k) {
    S.check();
    k.fear = 0.6; mood(k, 'scared');
    if (cfg.reduced) return;
    say('CHECK!', over(k, 0.4), { color: '#E5383B', size: 0.85 });
    kick(k, 9); startle(k.root.position, 1.6);
    k.fear = 0.6;
  }

  /** put a piece on its square without any drama (undo, look back, sync) */
  async function relocate(p, from, sulk) {
    const to = p.root.position.clone();
    p.busy = true;
    if (!from) { await tw(260, (k) => p.body.scale.setScalar(Math.max(0.01, k)), ease.back); p.busy = false; return; }
    p.root.position.copy(from); p.prev.copy(from);
    const d = from.distanceTo(to);
    await tw(sulk ? 170 : 260 + d * 22, (k) => { p.root.position.lerpVectors(from, to, k); p.root.position.y = mix(from.y, to.y, k) + (sulk ? 0 : Math.sin(PI * k) * Math.min(1.6, 0.4 + d * 0.16)); }, sulk ? ease.in : ease.io);
    p.root.position.copy(to); p.busy = false; p.body.rotation.set(0, 0, 0); p.tx = p.tz = 0;
    land(p, 0.6, true);
    if (sulk) { mood(p, 'sad', 0.7); const y = p.root.rotation.y; S.illegal(); p.busy = true; await tw(340, (k) => { p.root.rotation.y = y + Math.sin(k * PI * 4) * 0.35 * (1 - k); }); p.busy = false; } else S.tick(0.6);
  }

  /** the pieces rain down, one file at a time */
  async function intro(list) {
    if (cfg.reduced) return;
    for (const p of list) {
      const to = p.root.position.clone(), c = p.sq & 7, r = p.sq >> 3, back = r === 0 || r === 7;
      const yaw = p.root.rotation.y;
      p.busy = true; p.holder.visible = false; p.away = true;
      wait(120 + c * 75 + (back ? 230 : 0) + (r > 3 ? 0 : 110) + rand(0, 50)).then(async () => {
        p.holder.visible = true; p.away = false; mood(p, 'scream');
        const spin = rand(-1, 1) * 5;
        await tw(440, (k) => { p.root.position.set(to.x, 8 * (1 - k), to.z); p.root.rotation.y = yaw + spin * (1 - k); }, ease.in);
        p.root.position.copy(to); p.busy = false; kick(p, -9); mood(p, 'happy', rand(0.4, 1.2));
        dust(to, 4, 0.1); if (back) wave(to.x, to.z, 0.03); S.tick(1);
      });
    }
    await wait(1500);
  }

  /* ---------------- small talk ---------------- */
  function idle(list, asleep) {
    const p = list[(Math.random() * list.length) | 0];
    if (asleep) { say('z', over(p, 0.1).add(V3(0.15, 0, 0)), { color: '#8B78E6', size: rand(0.3, 0.55), life: 900, up: 0.8 }); return; }
    const near = list.find((q) => q !== p && q.color === p.color && Math.abs(q.root.position.x - p.root.position.x) === 1 && q.root.position.z === p.root.position.z);
    const what = Math.random();
    if (what < 0.3) { kick(p, 8); const y = p.root.position.y; tw(300, (k) => { if (!p.busy) p.root.position.y = y + Math.sin(PI * k) * 0.3; }).then(() => { if (!p.busy) { p.root.position.y = 0; kick(p, -6); } }); mood(p, 'happy', 0.8); } else if (what < 0.5) { p.gl = 1.5; mood(p, 'happy', 1.4); } else if (what < 0.65) { mood(p, 'puff', 1); kick(p, 4); } else if (what < 0.8 && near) { // gossip
      p.look = near.root.position; near.look = p.root.position; mood(p, 'smug', 1.8); mood(near, 'scream', 1.2); kick(near, 6);
      wait(1800).then(() => { p.look = near.look = null; });
    } else { // sneeze
      mood(p, 'puff', 0.5); kick(p, 3);
      wait(420).then(() => {
        if (p.busy) return;
        kick(p, -10); mood(p, 'dizzy', 0.7); S.sneeze(); const d = V3(0, 0, 1).applyQuaternion(p.root.quaternion);
        burst('puff', headPos(p).addScaledVector(d, 0.25), 7, { dir: d, speed: 2.4, spread: 0.3, size: 0.05, life: 0.4 });
        for (const q of list) { const o = q.root.position.clone().sub(p.root.position); if (q !== p && o.length() < 2.6 && o.normalize().dot(d) > 0.6) { kick(q, 6); mood(q, 'scared', 0.8); } }
      });
    }
  }
  function cheer(winner) {
    const side = Math.random() < 0.5 ? -1 : 1, at = V3(side * rand(2.5, 4.6), 0.2, rand(-4, 4));
    burst('bit', at, 14, { dir: V3(-side * 0.35, 1.5, 0), speed: 5.5, spread: 0.5, size: 0.09, life: 1.8, gravity: 6, drag: 0.9, color: ['#FF5A1F', '#F5CF3D', '#3FAE7C', '#8B78E6', '#4A98E8', '#FF6FB5'] });
    S.tick(0.5);
  }

  /* ====================== THE END ====================== */
  async function finale(res) {
    const find = (c) => K.map.find((p) => p && p.code === c + 'k');
    if (!res.winner) {
      const a = find('w'), b = find('b');
      for (const k of [a, b]) if (k) { kick(k, 9); mood(k, 'happy', 2); }
      say('🤝', V3(0, 1.6, 0), { emoji: true, size: 2.4, life: 900 }); S.ting();
      await wait(700); K.party(null); await wait(500);
      return;
    }
    const L = find(res.winner === 'w' ? 'b' : 'w');
    if (!L) return;
    const at = L.root.position.clone().setY(0), mate = res.reason === 'checkmate';
    L.busy = true; L.fear = 0; L.up = 0;
    for (const p of K.map) if (p && p !== L) { p.look = L.root.position; if (p.color === res.winner) mood(p, 'smug'); else mood(p, 'scared'); }
    if (!cfg.reduced) {
      K.cine(at.clone().setY(0.75), mate ? 0.82 : 0.5, mate ? 1.95 : 1.4);
      if (mate) { K.spot.position.set(at.x + 1.5, 10, at.z + 1.5); K.spot.target.position.copy(at); K.spot.target.updateMatrixWorld(); tw(420, (k) => { K.dim(k); K.spot.intensity = 9 * k; }); }
      const c0 = K.cam.spin; tw(mate ? 3400 : 1800, (k) => { K.cam.spin = c0 + 0.75 * k; }, ease.io);
      await wait(mate ? 420 : 260);
      const r = K.right();
      if (mate) {
        mood(L, 'calm'); L.look = at.clone().addScaledVector(r, 5); await wait(330); L.look = at.clone().addScaledVector(r, -5); await wait(360);
        L.look = K.camera.position.clone(); mood(L, 'sad'); say('gulp', over(L, 0.25), { color: '#4A98E8', size: 0.5, life: 250 }); S.gulp(); await wait(430);
      } else if (res.reason === 'resignation') {
        const f = K.add(whiteFlag()); f.position.copy(at).addScaledVector(r, 0.42); mood(L, 'sad'); S.pop();
        await tw(200, (k) => f.scale.setScalar(Math.max(0.01, k)), ease.back); await tw(900, (k) => { f.rotation.z = Math.sin(k * 16) * 0.3; });
        tw(260, (k) => { f.rotation.z = -1.5 * k; }, ease.in).then(() => drop(f));
      } else { mood(L, 'scream'); L.fear = 1; say('⏰', over(L, 0.55), { emoji: true, size: 1.3, life: 650, up: 0 }); S.alarm(); await wait(850); L.fear = 0; }
      // wobble like a dropped coin, then keel over
      mood(L, 'dizzy'); S.wobble(0.9);
      await tw(950, (k) => { const a = 0.06 + 0.34 * k * k, t = 5 * k + 17 * k * k; L.body.rotation.x = a * Math.cos(t); L.body.rotation.z = a * Math.sin(t); });
      const x0 = L.body.rotation.x, z0 = L.body.rotation.z, way = r.dot(V3(1, 0, 0).applyQuaternion(L.root.quaternion)) > 0 ? -1 : 1;
      await tw(430, (k) => { L.body.rotation.x = x0 * (1 - k); L.body.rotation.z = mix(z0, way * PI * 0.5, k); L.body.position.y = 0.36 * k; }, ease.bounce);
      mood(L, 'dead'); S.thud(1); shake(0.6); hit(70); wave(at.x, at.z, 0.26); dust(at, 18, 0.17); startle(at, 3);
      if (mate) {
        say('CHECKMATE!', at.clone().setY(2.2), { color: '#E5383B', size: 1.05, life: 900, up: 0.4 });
        await wait(260);
        const g = K.add(ghost(L)), a = at.clone(); S.angel();
        await tw(1250, (k, t) => { g.position.set(a.x + Math.sin(t * 7) * 0.16, 0.3 + 2.9 * k, a.z); g.quaternion.copy(K.camera.quaternion); g.rotateZ(Math.sin(t * 7) * 0.12); g.traverse((o) => { if (o.material) o.material.opacity = o.userData.o * Math.sin(PI * Math.min(1, t * 1.02 + 0.04)); }); }, ease.io);
        drop(g);
        tw(500, (k) => { K.dim(1 - k); K.spot.intensity = 9 * (1 - k); });
      } else await wait(300);
    } else { L.body.rotation.z = PI / 2; L.body.position.y = 0.36; mood(L, 'dead'); await wait(500); }
    for (const p of K.map) if (p) p.look = null;
    K.cineOff();
    K.party(res.winner);
    mood(L, 'dead');
  }
  function ghost(L) {
    const g = new T.Group(), m = mesh(L.mesh.geometry, glowMat('#FFFFFF', 0.5)); m.userData.o = 0.5; m.userData.own = false;
    const halo = mesh(new T.TorusGeometry(0.2, 0.028, 10, 36).rotateX(PI / 2 - 0.35), glowMat('#FFD84D')); halo.position.y = L.h + 0.14; halo.userData.o = 1;
    g.add(m, halo);
    for (const s of [-1, 1]) {
      const e = mesh(new T.SphereGeometry(0.05, 14, 10).scale(1, 1.5, 0.4), glowMat('#2B2622')); e.position.set(s * 0.085, L.face.y, L.face.z + 0.1); e.userData.o = 0.9;
      const w = mesh(new T.SphereGeometry(0.2, 18, 12).scale(1.2, 0.55, 0.2), glowMat('#FFFFFF')); w.position.set(s * 0.36, L.h * 0.52, -0.06); w.rotation.z = s * 0.5; w.userData.o = 0.75;
      g.add(e, w);
    }
    return g;
  }
  function whiteFlag() {
    const g = new T.Group(), pole = mesh(new T.CylinderGeometry(0.02, 0.02, 1.35, 10).translate(0, 0.67, 0), std('#A9713F', 0.6), true);
    const cloth = mesh(new T.PlaneGeometry(0.62, 0.4).translate(0.31, 1.12, 0), new T.MeshStandardMaterial({ color: '#FFFFFF', roughness: 0.9, side: T.DoubleSide }), true);
    g.add(pole, cloth); g.rotation.y = K.cam.s.theta;
    return g;
  }

  /* ====================== REACTIONS ====================== */
  /** Body language on top of whatever a piece is doing. fn(0..1) returns offsets that stepPiece adds: x, y, rx, ry, rz, sy. */
  function act(p, ms, fn, delay = 0) { if (p && !p.busy) p.act = { t: K.time + delay / 1000, d: ms / 1000, fn }; }
  const hump = (q) => Math.sin(PI * q);
  /** in, hold, out: 0 -> 1 -> 0 */
  const hold = (q, i = 0.15, o = 0.85) => ease.io(clamp(q < o ? q / i : (1 - q) / (1 - o), 0, 1));
  /** something to wear; clean() in view3d.js takes it off again if the board is reset */
  function wear(p, obj, face) {
    let o = obj;
    if (face) { o = new T.Group(); o.position.copy(p.face.group.position); o.rotation.copy(p.face.group.rotation); o.add(obj); obj.userData.peg = o; } // sits where the face is, also when faces are switched off
    o.userData.worn = true; p.inner.add(o);
    return obj;
  }
  const takeOff = (obj) => drop(obj.userData.peg || obj);
  /** where the emoji bubble and the big words go, so that they neither cover the king's face nor leave the screen */
  function spots(k) {
    const head = over(k, 0), r = K.right(), far = head.clone().project(K.camera).y > 0.4;
    if (!far) return { bubble: over(k, 1), word: over(k, 2.2) };
    const near = K.camera.position.clone().sub(head).setY(0).normalize();
    return { bubble: head.clone().addScaledVector(r, head.dot(r) > 0 ? -1 : 1), word: head.clone().setY(0.6).addScaledVector(near, 2.1) };
  }
  const ball = (r, mat, x = 0, y = 0, z = 0) => { const m = mesh(new T.SphereGeometry(r, 20, 14), mat, true); m.position.set(x, y, z); return m; };
  function shades() {
    const o = new T.Group(), m = std('#0E0C0B', 0.08, 0.3);
    for (const s of [-1, 1]) { const l = mesh(new T.BoxGeometry(0.2, 0.135, 0.04), m, true), arm = mesh(new T.BoxGeometry(0.02, 0.03, 0.2), m); l.position.set(s * 0.112, 0, 0); arm.position.set(s * 0.215, 0.04, -0.1); o.add(l, arm); }
    const bar = mesh(new T.BoxGeometry(0.1, 0.035, 0.04), m); bar.position.y = 0.045; o.add(bar);
    return o;
  }
  function partyHat(i) {
    const o = new T.Group(), col = ['#FF5A1F', '#8B78E6', '#3FAE7C', '#F5CF3D', '#4A98E8', '#FF6FB5'];
    const c = mesh(new T.ConeGeometry(0.15, 0.36, 22).translate(0, 0.18, 0), std(col[i % 6], 0.5), true); o.add(c, ball(0.055, std('#FFFFFF', 0.8), 0, 0.37, 0));
    for (let k = 0; k < 2; k++) { const r = mesh(new T.TorusGeometry(0.113 - k * 0.05, 0.014, 8, 24).rotateX(PI / 2), std(col[(i + 2) % 6], 0.5)); r.position.y = 0.09 + k * 0.12; o.add(r); }
    return o;
  }
  function boltMesh(to) {
    const pts = [V3(to.x + rand(-1.4, 1.4), 9.5, to.z + rand(-1, 1))], n = 8;
    for (let i = 1; i < n; i++) { const k = i / n; pts.push(V3(mix(pts[0].x, to.x, k) + rand(-0.5, 0.5), mix(9.5, to.y, k), mix(pts[0].z, to.z, k) + rand(-0.3, 0.3))); }
    pts.push(to.clone());
    const path = new T.CurvePath(); for (let i = 0; i < n; i++) path.add(new T.LineCurve3(pts[i], pts[i + 1]));
    const o = new T.Group(); o.add(mesh(new T.TubeGeometry(path, 90, 0.05, 6), glowMat('#FFFFFF')), mesh(new T.TubeGeometry(path, 90, 0.14, 6), glowMat('#FFE45C', 0.45)));
    return o;
  }
  const FUN = ['#FF5A1F', '#F5CF3D', '#3FAE7C', '#8B78E6', '#4A98E8', '#FF6FB5'];

  /** k: the sender's king, foe: the other one, mine/theirs: their armies, at: where k stands */
  const SHOWS = {
    async '👍'({ k, mine, at }) {
      S.whoosh(0.35); act(k, 620, (q) => ({ y: hump(q) * 1.1, ry: 2 * PI * ease.io(q) }));
      await wait(620); kick(k, -12); S.thud(0.8); S.ting(); shake(0.25); wave(at.x, at.z, 0.12); burst('glow', at.clone().setY(0.2), 18, { speed: 3.4, up: 2.4, size: 0.07, life: 0.7, color: ['#FFE27A', '#FFFFFF', '#FF5A1F'] });
      mine.forEach((p) => { mood(p, 'happy', 1.5); act(p, 900, (q) => ({ rx: 0.34 * Math.max(0, Math.sin(q * 6 * PI)) }), rand(0, 140)); });
    },
    async '👏'({ mine }) {
      mine.forEach((p) => { mood(p, 'happy', 1.8); const s = rand(-0.3, 0.3); act(p, 1700, (q) => ({ rz: Math.sin(q * 14 * PI + s) * 0.17 * hold(q, 0.08, 0.9), y: Math.abs(Math.sin(q * 14 * PI + s)) * 0.09 })); });
      for (let i = 0; i < 9; i++) { S.clap(); if (i % 2) burst('bit', V3(rand(-3, 3), 1.2, mine.length ? pick(mine).root.position.z : 0), 5, { speed: 2, up: 3, size: 0.07, life: 1.1, gravity: 8, color: FUN }); await wait(rand(120, 190)); }
    },
    async '🔥'({ k, mine, at }) {
      S.fuse(); S.whoosh(0.8); mood(k, 'angry', 1.8); mine.forEach((p) => mood(p, 'angry', 1.5));
      K.flash(at.clone().setY(1.2), '#FF7A2A', 26, 14);
      act(k, 1500, (q) => ({ x: Math.sin(q * 60) * 0.025 * hold(q), sy: 1 + 0.12 * hold(q) }));
      for (let i = 0; i < 20; i++) {
        burst('glow', at.clone().setY(0.1), 4, { speed: 0.5, up: 5.5, size: 0.1, life: 0.6, color: ['#FF5A1F', '#F5CF3D', '#FF8A3D'], area: 0.35 });
        if (i % 2 && mine.length) burst('glow', pick(mine).root.position.clone().setY(0.1), 4, { speed: 0.3, up: 4, size: 0.07, life: 0.5, color: ['#FF5A1F', '#F5CF3D'], area: 0.3 });
        await wait(70);
      }
    },
    async '❤️'({ mine }) {
      mine.forEach((p) => { mood(p, 'happy', 2.2); act(p, 2200, (q) => ({ rz: Math.sin(q * 5 * PI) * 0.2 * hold(q, 0.1, 0.9), y: Math.abs(Math.sin(q * 5 * PI)) * 0.05 })); });
      for (let i = 0; i < 12; i++) { if (i % 3 === 0) { S.heart(); mine.forEach((p) => kick(p, 2.4)); } if (mine.length) say(pick(['❤️', '💖', '💕']), over(pick(mine), 0.15), { emoji: true, size: rand(0.35, 0.65), life: 900, up: 1.3 }); await wait(150); }
      S.ting();
    },
    async '😂'({ k, mine }) {
      S.laugh(); mood(k, 'happy', 2);
      mine.forEach((p) => { mood(p, 'happy', 1.8); const s = rand(0, 3); act(p, 1700, (q) => ({ rx: (-0.2 + Math.sin(q * 30 + s) * 0.13) * hold(q, 0.08), rz: Math.sin(q * 9 + s) * 0.1 * hold(q), y: Math.abs(Math.sin(q * 30 + s)) * 0.06 })); });
      for (let i = 0; i < 11; i++) { K.tear(k); if (mine.length) K.tear(pick(mine)); if (i % 4 === 1) say(pick(['HA!', 'HAHA', 'HEHE']), over(pick(mine.length ? mine : [k]), 0.1), { color: pick(['#F5A623', '#FF5A1F', '#8B78E6']), size: 0.45, life: 380 }); await wait(140); }
    },
    async '😮'({ k, mine, at, word }) {
      S.whistleUp(0.45);
      mine.forEach((p) => { const d = p.root.position.distanceTo(at) * 85; wait(d).then(() => { mood(p, 'scream', 1.3); kick(p, 8); }); act(p, 420, (q) => ({ y: hump(q) * 0.5 }), d); });
      await wait(300); say(pick(['WOW!', 'WHOA!']), word, { color: '#FF5A1F', size: 0.9, life: 700 });
    },
    async '😢'({ k, mine, at }) {
      S.sad(); mine.forEach((p) => { mood(p, 'sad', 2.3); act(p, 2300, (q) => ({ rx: 0.3 * hold(q), rz: Math.sin(q * 12) * 0.04 })); });
      const pool = K.add(mesh(new T.CircleGeometry(0.7, 40).rotateX(-PI / 2), new T.MeshStandardMaterial({ color: '#58B4F5', roughness: 0.08, transparent: true, opacity: 0.8 }))); pool.position.copy(at).setY(0.015); pool.scale.setScalar(0.01);
      tw(1700, (q) => pool.scale.setScalar(Math.max(0.01, q)), ease.out);
      for (let i = 0; i < 20; i++) { if (mine.length) K.tear(pick(mine)); K.tear(k); K.tear(k); await wait(90); }
      await tw(400, (q) => pool.scale.setScalar(Math.max(0.01, 1 - q))); drop(pool);
    },
    async '😡'({ k, mine, theirs, at }) {
      S.charge(0.5); mood(k, 'angry', 2.4); mine.forEach((p) => mood(p, 'angry', 2.4));
      await wait(380);
      for (let i = 0; i < 3; i++) {
        mine.forEach((p) => act(p, 240, (q) => ({ y: hump(q) * 0.34 })));
        await wait(240);
        mine.forEach((p) => kick(p, -8)); theirs.forEach((p) => { kick(p, rand(2, 5)); mood(p, 'scared', 0.7); });
        S.thud(1); S.pfft(0.2); shake(0.3); wave(at.x, at.z, 0.14);
        for (const s of [-1, 1]) burst('puff', headPos(k), 4, { dir: K.right().multiplyScalar(s).setY(0.25), speed: 2.6, spread: 0.2, size: 0.09, life: 0.5, color: '#FFFFFF' });
        say('💢', over(k, 0.2).addScaledVector(K.right(), i % 2 ? 0.5 : -0.5), { emoji: true, size: 0.5, life: 260 });
        await wait(170);
      }
    },
    async '😎'({ k, mine, word }) {
      k.gl = 4; mood(k, 'smug', 3.6);
      const o = wear(k, shades(), true); S.slide();
      await tw(950, (q) => o.position.set(0, mix(2.6, 0.005, q), 0.115), ease.io);
      S.shing(); kick(k, 5); burst('glow', headPos(k).add(V3(0, 0.1, 0)), 12, { speed: 2, up: 1, size: 0.05, life: 0.5, color: '#FFFFFF' });
      say('DEAL WITH IT', word, { color: '#1C1A17', size: 0.75, life: 1300 });
      mine.forEach((p) => { mood(p, 'smug', 2.2); act(p, 1300, (q) => ({ rx: -0.14 * hold(q), rz: Math.sin(q * 4 * PI) * 0.1 })); });
      await wait(2300); S.pop(); const x = rand(-2, 2);
      await tw(420, (q) => { o.position.set(x * q, 0.005 + 2.4 * q * (1 - q) + q, 0.115 + q); o.rotation.z = 9 * q; o.scale.setScalar(Math.max(0.01, 1 - q)); }); takeOff(o);
    },
    async '🤔'({ k, mine }) {
      S.hum(false); mood(k, 'smug', 2.2); act(k, 2200, (q) => ({ rz: (q < 0.5 ? 0.3 : -0.3) * hold(q < 0.5 ? q * 2 : q * 2 - 1, 0.25, 0.75) }));
      mine.forEach((p) => { if (p !== k) { const s = rand(-1, 1) < 0 ? -1 : 1; mood(p, pick(['smug', 'calm', 'puff']), 1.9); act(p, rand(1500, 2000), (q) => ({ rz: s * 0.2 * hold(q, 0.25, 0.75) }), rand(0, 300)); } });
      for (let i = 0; i < 6; i++) { S.tick(0.6); if (mine.length) say('?', over(pick(mine), 0.1), { color: pick(FUN), size: rand(0.45, 0.8), life: 650, up: 0.5 }); await wait(270); }
      S.hum(true);
    },
    async '😱'({ mine, theirs, word }) {
      S.scream(); theirs.forEach((p) => mood(p, 'dizzy', 1.2));
      mine.forEach((p) => { mood(p, 'scream', 1.8); const s = rand(0, 9); act(p, 1650, (q) => ({ x: Math.sin(q * 110 + s) * 0.045 * hold(q), rz: Math.sin(q * 90 + s) * 0.07 * hold(q), sy: 1 + 0.22 * hold(q) })); });
      say('AAAAAH!', word, { color: '#8B78E6', size: 1, life: 1300, up: 0.5 });
      for (let i = 0; i < 6; i++) { shake(0.17); if (mine.length) burst('puff', headPos(pick(mine)), 2, { speed: 1.6, up: 2, size: 0.05, life: 0.5, color: '#9FD6FF' }); await wait(230); }
    },
    async '😴'({ k, mine }) {
      mine.forEach((p) => { mood(p, 'sleepy', 3.2); const s = rand(-1, 1) < 0 ? -1 : 1, o = rand(0, 0.6); act(p, 3300, (q) => ({ rz: s * 0.16 * hold(q), sy: 1 + 0.07 * Math.sin(q * 6 * PI + o) })); });
      tw(600, (q) => K.dim(0.55 * q)); S.snore();
      for (let i = 0; i < 11; i++) { say('z', over(i % 3 || !mine.length ? pick(mine.length ? mine : [k]) : k, 0.1).add(V3(0.15, 0, 0)), { color: '#8B78E6', size: rand(0.35, 0.65), life: 900, up: 0.9 }); if (i === 6) S.snore(); await wait(230); }
      await tw(500, (q) => K.dim(0.55 * (1 - q)));
    },
    async '🤯'({ k, at }) {
      S.charge(0.95); mood(k, 'scream', 1);
      act(k, 1000, (q) => ({ x: Math.sin(q * 80) * 0.05 * q, sy: 1 + 0.45 * q * q, rz: Math.sin(q * 63) * 0.08 * q }));
      await wait(980);
      const h = over(k, 0.1); S.boom(); shake(0.75); hit(60); kick(k, -22); K.flash(h, '#FFE0A0', 70, 120); wave(at.x, at.z, 0.22); startle(at, 4); mood(k, 'dizzy', 1.8);
      burst('glow', h, 26, { speed: 3.4, up: 6, size: 0.1, life: 0.8, gravity: 6, color: ['#FF5A1F', '#F5CF3D', '#FFFFFF'] }); burst('bit', h, 22, { speed: 4, up: 7, size: 0.1, life: 1.5, gravity: 9, color: FUN });
      for (let i = 0; i < 9; i++) { burst('puff', h.clone().add(V3(0, i * 0.16, 0)), i > 5 ? 7 : 2, { speed: i > 5 ? 1.7 : 0.3, up: 1.6, size: i > 5 ? 0.26 : 0.15, life: 1, color: ['#FFF6EA', '#E6D9C7'] }); await wait(45); } // a small mushroom cloud
    },
    async '🥳'({ mine }) {
      const hats = mine.map((p, i) => { const o = wear(p, partyHat(i)); o.position.y = p.h - (p.type === 'k' ? 0.2 : p.type === 'q' ? 0.1 : 0.06); o.rotation.z = rand(-0.2, 0.2); o.scale.setScalar(0.01); wait(rand(0, 260)).then(() => tw(240, (q) => o.scale.setScalar(Math.max(0.01, q)), ease.back)); return o; });
      S.pop(); await wait(420); S.horn();
      mine.forEach((p) => { mood(p, 'happy', 3); act(p, 2700, (q) => ({ y: Math.abs(Math.sin(q * 7 * PI)) * 0.34 * hold(q, 0.05, 0.95), ry: Math.sin(q * 5) * 0.7, rz: Math.sin(q * 7 * PI) * 0.12 })); });
      for (let i = 0; i < 6; i++) { const s = i % 2 ? 1 : -1; S.clap(); burst('bit', V3(s * 4.4, 0.2, rand(-3, 3)), 20, { dir: V3(-s * 0.5, 1.5, 0), speed: 6, spread: 0.5, size: 0.09, life: 1.8, gravity: 6, drag: 0.9, color: FUN }); await wait(330); }
      await wait(900); await tw(240, (q) => hats.forEach((o) => o.scale.setScalar(Math.max(0.01, 1 - q))), ease.in); hats.forEach(drop);
    },
    async '💀'({ k, mine, at }) {
      S.wobble(0.5);
      const list = mine.slice().sort((a, b) => a.root.position.distanceTo(at) - b.root.position.distanceTo(at)); // they topple outwards from the king
      const total = 2500;
      list.forEach((p, i) => {
        const s = p.root.position.x >= at.x ? -1 : 1, d = i * 70, side = p.color === 'w' ? s : -s;
        act(p, total, (q) => { const f = q < 0.14 ? ease.bounce(q / 0.14) : q > 0.88 ? 1 - ease.back((q - 0.88) / 0.12) : 1; return { rz: side * -1.45 * f, y: 0.24 * clamp(f, 0, 1) }; }, d);
        wait(d + 60).then(() => { if (!p.busy) mood(p, 'dead', total / 1000 - 0.35); }); wait(d + 150).then(() => { S.tick(0.8); dust(p.root.position, 4, 0.1); });
      });
      await wait(250); shake(0.2); S.thud(0.8);
      const g = K.add(ghost(k)); S.angel();
      await tw(1500, (q, t) => { g.position.set(at.x + Math.sin(t * 7) * 0.18, 0.2 + 3 * q, at.z); g.quaternion.copy(K.camera.quaternion); g.traverse((o) => { if (o.material) o.material.opacity = o.userData.o * hump(Math.min(1, t * 1.02 + 0.04)); }); }, ease.io); drop(g);
      await wait(list.length * 70); list.forEach((p) => { kick(p, 5); }); S.boing(1.2);
    },
    async '🤡'({ k, mine, theirs }) {
      k.gl = 3; const noses = mine.map((p) => { const o = wear(p, ball(p === k ? 0.085 : 0.062, std('#E5241F', 0.25), 0, p.type === 'n' ? -0.16 : -0.075, p.type === 'n' ? 0.3 : 0.13), true); o.scale.setScalar(0.01); tw(260, (q) => o.scale.setScalar(Math.max(0.01, q)), ease.back); return o; });
      S.twirl(0.35); act(k, 500, (q) => ({ ry: 4 * PI * ease.io(q), y: hump(q) * 0.4 })); await wait(520);
      for (let i = 0; i < 3; i++) { S.honk(); mine.forEach((p) => { kick(p, -9); mood(p, 'happy', 1); }); noses.forEach(kickObj); say('HONK', over(k, 0.5).addScaledVector(K.right(), i % 2 ? 1.1 : -1.1), { color: '#E5383B', size: 0.6, life: 300 }); theirs.forEach((p) => { p.look = k.root.position; mood(p, 'smug', 1.2); }); await wait(480); }
      await wait(500); theirs.forEach((p) => { p.look = null; }); await tw(200, (q) => noses.forEach((o) => o.scale.setScalar(Math.max(0.01, 1 - q)))); noses.forEach(takeOff); S.pop();
    },
    async '🐔'({ at }) {
      const s = K.add(K.sprite('🐓', { emoji: true, size: 1.5 })), r = K.right(), row = V3(0, 0, at.z * 0.28), w = s.userData.w, h = s.userData.h, seen = new Set(), eggs = [];
      let next = 0.04, lay = 0.2;
      await tw(2700, (q) => {
        const x = mix(5.9, -5.9, q), hop = Math.abs(Math.sin(q * 11 * PI));
        s.position.copy(row).addScaledVector(r, x); s.position.y = 0.6 + hop * 0.42; s.material.rotation = Math.sin(q * 11 * PI) * 0.22; s.scale.set(w * (1.06 - 0.1 * hop), h * (0.92 + 0.12 * hop), 1);
        if (q > next) { next += 1 / 11; S.cluck(Math.random() < 0.2); burst('puff', s.position.clone().setY(0.1), 3, { speed: 1, up: 1, size: 0.07, life: 0.5, color: '#FFFFFF' }); }
        if (q > lay && lay < 0.9) { lay += 0.19; const e = K.add(mesh(new T.SphereGeometry(0.13, 18, 14).scale(1, 1.32, 1), std('#FFF4E2', 0.35), true)); e.position.copy(s.position).setY(0.16); eggs.push(e); S.pop(); }
        for (const p of K.map) if (p && !p.busy && !seen.has(p)) { const d = V3(p.root.position.x - s.position.x, 0, p.root.position.z - s.position.z).length(); if (d < 1.25) { seen.add(p); kick(p, 9); mood(p, 'scream', 0.9); act(p, 300, (u) => ({ y: hump(u) * 0.4 })); } }
      });
      drop(s);
      for (const e of eggs) { await wait(110); S.squeak(); burst('bit', e.position, 7, { speed: 1.5, up: 1.6, size: 0.05, life: 0.6, gravity: 7, color: ['#FFF4E2', '#F5CF3D'] }); say('🐣', e.position.clone().setY(0.6), { emoji: true, size: 0.6, life: 500 }); drop(e); }
    },
    async '🍅'({ k, foe, theirs }) {
      if (!foe) return;
      mood(k, 'angry', 1.4); act(k, 420, (q) => ({ rx: q < 0.6 ? -0.4 * ease.io(q / 0.6) : mix(-0.4, 0.45, (q - 0.6) / 0.4) })); await wait(300);
      const o = K.add(new T.Group()), from = over(k, -0.2), to = headPos(foe); o.add(ball(0.2, std('#E5382F', 0.25))); for (let i = 0; i < 5; i++) { const l = mesh(new T.ConeGeometry(0.035, 0.15, 6).rotateZ(1.3).translate(0.07, 0.19, 0), std('#3C9A4E', 0.6)); l.rotation.y = (i / 5) * 2 * PI; o.add(l); }
      S.whoosh(0.5); foe.look = o.position; mood(foe, 'scared', 0.7);
      await tw(680, (q) => { o.position.lerpVectors(from, to, q); o.position.y += hump(q) * 1.9; o.rotation.set(q * 11, q * 4, 0); });
      drop(o); foe.look = null; S.splat(); shake(0.3); hit(45); kick(foe, -16); mood(foe, 'dizzy', 2); act(foe, 500, (q) => ({ rx: -0.5 * hump(q) }));
      burst('bit', to, 20, { speed: 3.2, up: 2.6, size: 0.09, life: 0.9, gravity: 9, color: ['#E5382F', '#F2574F', '#C9231C'] }); burst('puff', to, 8, { speed: 2, up: 1, size: 0.1, life: 0.4, color: '#E5382F', solid: true });
      say('SPLAT!', over(foe, 0.5), { color: '#E5383B', size: 0.95 });
      const goo = new T.Group(), red = std('#DB2D25', 0.2); for (let i = 0; i < 7; i++) { const d = mesh(new T.SphereGeometry(i ? rand(0.03, 0.07) : 0.12, 14, 10).scale(1, 1, 0.45), red); d.position.set(i ? rand(-0.16, 0.16) : 0.02, i ? rand(-0.2, 0.15) : 0.03, 0.1); goo.add(d); }
      wear(foe, goo, true); theirs.forEach((p) => { if (p !== foe) { p.look = foe.root.position; mood(p, 'scream', 1); } });
      await tw(1900, (q) => { goo.position.y = -0.28 * q * q; goo.scale.set(1, 1 + 0.5 * q, 1 - 0.4 * q); }, ease.in); takeOff(goo); theirs.forEach((p) => { p.look = null; });
    },
    async '🚀'({ k, at }) {
      const o = K.add(rocketModel()), p0 = at.clone().addScaledVector(K.right(), at.x * K.right().x > 2 ? -0.55 : 0.55); o.position.copy(p0); o.scale.setScalar(0.01); S.pop();
      await tw(260, (q) => o.scale.setScalar(Math.max(0.01, 1.35 * q)), ease.back);
      for (const p of K.map) if (p && !p.busy) p.look = o.position;
      for (const n of ['3', '2', '1']) { S.blip(false); say(n, p0.clone().setY(2.2), { color: '#FF5A1F', size: 0.8, life: 170 }); await tw(300, (q) => { o.position.x = p0.x + Math.sin(q * 70) * 0.02; }); }
      o.userData.fire.visible = true; S.rocket(1.1); S.boom(); shake(0.5); wave(at.x, at.z, 0.15); startle(p0, 2.5);
      let n = 0;
      await tw(1150, (q, t) => { o.position.set(p0.x + Math.sin(t * 22) * 0.05, 11 * q, p0.z); o.rotation.y = t * 9; if (t > n) { n += 0.035; burst('puff', V3(p0.x, Math.max(0.1, 11 * q - 0.3), p0.z), 3, { speed: 0.7, up: -0.4, size: 0.15, life: 0.9, color: ['#FFFFFF', '#E8DFD2'] }); burst('glow', V3(p0.x, Math.max(0.1, 11 * q - 0.1), p0.z), 2, { speed: 0.5, up: -2, size: 0.08, life: 0.35, color: ['#FF8A3D', '#FFE27A'] }); } }, ease.in);
      drop(o); await star(K.sky(0.15, 0.82, 12)); for (const p of K.map) if (p && !p.busy) { p.look = null; mood(p, 'happy', 0.8); } k.gl = 1;
    },
    async '👑'({ k, mine, at, word }) {
      S.angel(); mood(k, 'smug', 2.8); k.gl = 2.6; K.flash(at.clone().setY(2.6), '#FFD45E', 34, 14);
      const ring = K.add(mesh(new T.RingGeometry(0.42, 0.54, 60).rotateX(-PI / 2), glowMat('#FFD84D', 0.9))); ring.position.copy(at).setY(0.02); tw(1900, (q, t) => { ring.scale.setScalar(1 + 0.18 * Math.sin(t * 12)); ring.material.opacity = 0.9 * hold(t); }).then(() => drop(ring));
      act(k, 1900, (q) => ({ y: 0.35 * hold(q), ry: 2 * PI * ease.io(clamp(q * 1.4, 0, 1)) }));
      mine.forEach((p) => { if (p !== k) { const d = p.root.position.distanceTo(at) * 60; act(p, 1500, (q) => ({ rx: 0.62 * hold(q, 0.2, 0.8) }), d); wait(d).then(() => mood(p, 'happy', 1.5)); } });
      say('ALL HAIL!', word, { color: '#E0A100', size: 0.85, life: 1100 });
      for (let i = 0; i < 24; i++) { const t = i * 0.55; burst('glow', at.clone().add(V3(Math.cos(t) * 0.6, i * 0.085, Math.sin(t) * 0.6)), 2, { speed: 0.2, up: 1, size: 0.055, life: 0.8, color: ['#FFE27A', '#FFFFFF', '#FFC83D'] }); await wait(65); }
    },
    async '🍿'({ k, mine, theirs }) {
      mine.forEach((p) => { p.look = theirs.length ? pick(theirs).root.position : null; mood(p, 'happy', 2); });
      act(k, 1900, (q) => ({ x: Math.sin(q * 90) * 0.02, y: Math.abs(Math.sin(q * 40)) * 0.06 }));
      for (let i = 0; i < 26; i++) { S.tick(rand(0.5, 1.1)); burst('puff', over(k, 0.2), 2, { speed: 2.4, up: 3.4, size: 0.085, life: 1.2, gravity: 8, drag: 0.4, solid: true, color: ['#FFF6DC', '#FFE9A8', '#FFFFFF'] }); if (i % 5 === 0 && mine.length) kick(pick(mine), 6); await wait(rand(45, 105)); }
      mine.forEach((p) => { p.look = null; });
    },
    async '👀'({ mine, foe, k }) {
      if (!foe) return;
      const to = foe.root.position; S.squeak();
      mine.forEach((p) => { p.look = to; mood(p, 'smug', 2.4); act(p, 2300, (q) => ({ rx: 0.2 * hold(q, 0.2, 0.88), y: 0.05 * hold(q) }), rand(0, 160)); });
      await wait(650); mood(foe, 'scared', 1.6); act(foe, 1500, (q) => ({ x: Math.sin(q * 90) * 0.03, sy: 1 - 0.2 * hold(q) })); foe.look = k.root.position; S.gulp(); say('…', over(foe, 0.2), { color: '#4A98E8', size: 0.7, life: 700 });
      for (let i = 0; i < 6; i++) { K.tear(foe); await wait(240); }
      mine.forEach((p) => { p.look = null; }); foe.look = null;
    },
    async '🤝'({ k, foe, mine, theirs }) {
      say('🤝', V3(0, 1.7, 0), { emoji: true, size: 2, life: 1300, up: 0.2 }); S.clap(); S.ting(); burst('glow', V3(0, 1.4, 0), 20, { speed: 3.4, up: 1.6, size: 0.07, life: 0.7, color: ['#FFE27A', '#FFFFFF', '#3FAE7C'] });
      for (const p of [k, foe]) if (p) { p.gl = 2; mood(p, 'happy', 2); act(p, 800, (q) => ({ y: Math.abs(Math.sin(q * 2 * PI)) * 0.55 })); }
      for (const p of [...mine, ...theirs]) { if (p === k || p === foe) continue; mood(p, 'happy', 2); act(p, 420, (q) => ({ y: hump(q) * 0.45 }), 250 + (p.root.position.x + 4) * 130); } // a stadium wave
      for (let i = 0; i < 8; i++) { S.tick(0.5); await wait(130); }
    },
    async '⚡'({ k, foe, theirs }) {
      if (!foe) return;
      tw(260, (q) => K.dim(0.75 * q)); S.charge(0.5); mood(k, 'angry', 1.4); mood(foe, 'scared', 0.6); act(k, 500, (q) => ({ y: 0.25 * hump(q) })); await wait(470);
      const top = over(foe, 0), spot = foe.root.position.clone(), m = foe.mats.body, c0 = new T.Color(m.userData.look.color), soot = new T.Color('#1B1714');
      for (let i = 0; i < 2; i++) {
        const o = K.add(boltMesh(top)); S.zap(0.14); S.boom(); shake(0.6); hit(50); K.flash(top, '#FFF6C0', 90, 260); burst('glow', top, 14, { speed: 4, up: 2, size: 0.07, life: 0.4, color: ['#FFFFFF', '#FFE45C'] }); kick(foe, -14); wave(spot.x, spot.z, 0.16); m.color.copy(soot);
        await tw(120, (q) => o.children.forEach((b, j) => { b.material.opacity = (j ? 0.45 : 1) * (Math.random() < 0.3 ? 0.3 : 1 - q * 0.4); })); drop(o); await wait(110);
      }
      startle(spot, 3); mood(foe, 'dizzy', 2); theirs.forEach((p) => { if (p !== foe) mood(p, 'scream', 0.9); }); S.cough(); say('*cough*', over(foe, 0.3), { color: '#6D675F', size: 0.5, life: 800 });
      tw(400, (q) => K.dim(0.75 * (1 - q)));
      for (let i = 0; i < 8; i++) { burst('puff', headPos(foe), 2, { speed: 0.4, up: 2, size: 0.12, life: 0.9, color: ['#4A443D', '#8A8178'] }); await wait(90); }
      await tw(900, (q) => m.color.lerpColors(soot, c0, q)); m.color.copy(c0);
    },
  };

  /** A reaction comes out of the sender's king, and the pieces act it out. */
  async function emote(k, emoji) {
    const at = k.root.position.clone().setY(0), spot = spots(k);
    K.word(emoji, spot.bubble, { emoji: true, bubble: true, size: 1.1, life: cfg.reduced ? 1500 : 1300, up: 0.1 });
    S.pop(); kick(k, 7); k.gl = Math.max(k.gl, 1.6);
    const free = K.map.filter((p) => p && !p.busy), show = SHOWS[emoji];
    if (cfg.reduced || !show) return;
    await show({ k, at, word: spot.word, foe: K.map.find((p) => p && p.type === 'k' && p.color !== k.color), mine: free.filter((p) => p.color === k.color), theirs: free.filter((p) => p.color !== k.color) });
  }

  return { travel, drop: fall, capture, castle, promote, check, relocate, intro, idle, cheer, finale, emote, names: Object.keys(GAGS) };
};
