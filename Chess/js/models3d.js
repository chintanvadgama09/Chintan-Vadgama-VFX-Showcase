/* 3D chess pieces, modelled entirely in code (no model files).
   Turned pieces are lathe profiles. The knight and the bishop's head are sculpted as blended
   signed-distance blobs and turned into a smooth mesh with surface nets.
   Every piece also gets a cartoon face: eyes, eyelids, brows and a mouth that view3d.js animates.
   1 unit = 1 board square. Pieces look towards +z. */
(function () {
  'use strict';
  let T = null;
  const shapes = {};

  /* ---------------- geometry helpers ---------------- */
  function merge(parts) {
    const out = new T.BufferGeometry(), idx = [];
    let base = 0;
    for (const g of parts) {
      const n = g.attributes.position.count;
      if (g.index) for (const i of g.index.array) idx.push(base + i); else for (let i = 0; i < n; i++) idx.push(base + i);
      base += n;
    }
    out.setIndex(idx);
    for (const [name, size] of [['position', 3], ['normal', 3], ['uv', 2]]) {
      const arr = new Float32Array(parts.reduce((s, g) => s + g.attributes.position.count, 0) * size);
      let o = 0;
      for (const g of parts) { if (g.attributes[name]) arr.set(g.attributes[name].array, o); o += g.attributes.position.count * size; }
      out.setAttribute(name, new T.BufferAttribute(arr, size));
    }
    return out;
  }
  function lathe(draw, seg = 34) {
    const p = new T.Path();
    draw(p);
    return new T.LatheGeometry(p.getPoints(6).map((v) => new T.Vector2(Math.max(0, v.x), v.y)), seg);
  }
  const ball = (r, x, y, z, d = 16) => new T.SphereGeometry(r, d, Math.round(d * 0.75)).translate(x, y, z);

  /* ---------------- sculpting ---------------- */
  const len = Math.hypot;
  const smin = (a, b, k) => { const h = Math.max(k - Math.abs(a - b), 0) / k; return Math.min(a, b) - h * h * k * 0.25; };
  const smax = (a, b, k) => -smin(-a, -b, k);
  const orb = (x, y, z, cx, cy, cz, r) => len(x - cx, y - cy, z - cz) - r;
  /** tapered capsule from a (radius ra) to b (radius rb) */
  function bone(x, y, z, ax, ay, az, ra, bx, by, bz, rb) {
    const dx = bx - ax, dy = by - ay, dz = bz - az, px = x - ax, py = y - ay, pz = z - az;
    const t = Math.max(0, Math.min(1, (px * dx + py * dy + pz * dz) / (dx * dx + dy * dy + dz * dz)));
    return len(px - dx * t, py - dy * t, pz - dz * t) - (ra + (rb - ra) * t);
  }

  const MANE = [[1.14, 0.05, 0.062], [1.1, -0.08, 0.075], [0.98, -0.18, 0.08], [0.84, -0.23, 0.08], [0.69, -0.25, 0.076], [0.55, -0.245, 0.068]];
  function knightSDF(x, y, z) {
    x = Math.abs(x);
    let d = bone(x, y, z, 0, 0.2, 0, 0.235, 0, 0.5, 0, 0.19);                      // chest
    d = smin(d, bone(x, y, z, 0, 0.5, 0, 0.19, 0, 0.93, -0.05, 0.14), 0.09);       // neck
    d = smin(d, orb(x, y, z, 0, 0.97, 0.03, 0.16), 0.08);                          // skull
    d = smin(d, orb(x, y, z, 0, 0.88, 0.09, 0.15), 0.08);                          // cheeks
    d = smin(d, bone(x, y, z, 0, 0.93, 0.1, 0.135, 0, 0.78, 0.34, 0.1), 0.08);     // snout
    d = smin(d, orb(x, y, z, 0, 0.765, 0.36, 0.112), 0.05);                        // nose
    d = smin(d, bone(x, y, z, 0, 0.71, 0.3, 0.062, 0, 0.74, 0.16, 0.08), 0.04);    // jaw
    for (const m of MANE) d = smin(d, orb(x * 1.25, y, z, 0, m[0], m[1], m[2]), 0.03);
    d = smin(d, bone(x, y, z, 0.085, 1.07, -0.03, 0.052, 0.12, 1.23, -0.05, 0.016), 0.04); // ears
    d = smax(d, -orb(x, y, z, 0.05, 0.8, 0.462, 0.026), 0.015);                    // nostrils
    d = smax(d, -bone(x, y, z, 0, 0.715, 0.44, 0.012, 0.14, 0.725, 0.33, 0.01), 0.012); // mouth
    return d;
  }
  function bishopHeadSDF(x, y, z) {
    let d = bone(x, y, z, 0, 0.95, 0, 0.222, 0, 1.2, 0, 0.055);
    // the classic cut: a thin slanted slab taken out of the right side
    const cx = x - 0.1, cy = y - 1.06, a = 0.95, off = Math.abs(cx * Math.sin(a) - cy * Math.cos(a)) - 0.02;
    const slab = Math.max(off, 0.035 - x);
    d = smax(d, -slab, 0.012);
    return smin(d, orb(x, y, z, 0, 1.285, 0, 0.062), 0.02);
  }

  const CORNERS = [0, 1, 2, 3, 4, 5, 6, 7].map((c) => [c & 1, (c >> 1) & 1, (c >> 2) & 1]);
  const EDGES = [[0, 1], [2, 3], [4, 5], [6, 7], [0, 2], [1, 3], [4, 6], [5, 7], [0, 4], [1, 5], [2, 6], [3, 7]];
  /** surface nets: sample f on a grid and return a smooth mesh of f = 0 */
  function sculpt(f, lo, hi, h) {
    const nx = Math.ceil((hi[0] - lo[0]) / h) + 1, ny = Math.ceil((hi[1] - lo[1]) / h) + 1, nz = Math.ceil((hi[2] - lo[2]) / h) + 1;
    const at = (i, j, k) => i + nx * (j + ny * k);
    const F = new Float32Array(nx * ny * nz), id = new Int32Array(nx * ny * nz).fill(-1);
    for (let k = 0; k < nz; k++) for (let j = 0; j < ny; j++) for (let i = 0; i < nx; i++) F[at(i, j, k)] = f(lo[0] + i * h, lo[1] + j * h, lo[2] + k * h);
    const pos = [], nor = [], uv = [], idx = [], e = h * 0.35;
    for (let k = 0; k < nz - 1; k++) for (let j = 0; j < ny - 1; j++) for (let i = 0; i < nx - 1; i++) {
      const v = CORNERS.map((c) => F[at(i + c[0], j + c[1], k + c[2])]);
      let x = 0, y = 0, z = 0, n = 0;
      for (const [a, b] of EDGES) {
        if ((v[a] < 0) === (v[b] < 0)) continue;
        const t = v[a] / (v[a] - v[b]), A = CORNERS[a], B = CORNERS[b];
        x += A[0] + (B[0] - A[0]) * t; y += A[1] + (B[1] - A[1]) * t; z += A[2] + (B[2] - A[2]) * t; n++;
      }
      if (!n) continue;
      x = lo[0] + (i + x / n) * h; y = lo[1] + (j + y / n) * h; z = lo[2] + (k + z / n) * h;
      let gx = 0, gy = 0, gz = 0;
      for (let pass = 0; pass < 2; pass++) { // slide the point onto the true surface, then keep its normal
        gx = f(x + e, y, z) - f(x - e, y, z); gy = f(x, y + e, z) - f(x, y - e, z); gz = f(x, y, z + e) - f(x, y, z - e);
        const l = len(gx, gy, gz) || 1; gx /= l; gy /= l; gz /= l;
        if (!pass) { const d = Math.max(-h, Math.min(h, f(x, y, z))); x -= gx * d; y -= gy * d; z -= gz * d; }
      }
      id[at(i, j, k)] = pos.length / 3;
      pos.push(x, y, z); nor.push(gx, gy, gz); uv.push(x + 0.5, y);
    }
    const quad = (a, b, c, d, flip) => { if (a < 0 || b < 0 || c < 0 || d < 0) return; if (flip) idx.push(a, c, b, a, d, c); else idx.push(a, b, c, a, c, d); };
    for (let k = 1; k < nz - 1; k++) for (let j = 1; j < ny - 1; j++) for (let i = 1; i < nx - 1; i++) {
      const s = F[at(i, j, k)] < 0;
      if (s !== F[at(i + 1, j, k)] < 0) quad(id[at(i, j - 1, k - 1)], id[at(i, j, k - 1)], id[at(i, j, k)], id[at(i, j - 1, k)], !s);
      if (s !== F[at(i, j + 1, k)] < 0) quad(id[at(i - 1, j, k - 1)], id[at(i - 1, j, k)], id[at(i, j, k)], id[at(i, j, k - 1)], !s);
      if (s !== F[at(i, j, k + 1)] < 0) quad(id[at(i - 1, j - 1, k)], id[at(i, j - 1, k)], id[at(i, j, k)], id[at(i - 1, j, k)], !s);
    }
    const g = new T.BufferGeometry();
    g.setAttribute('position', new T.Float32BufferAttribute(pos, 3));
    g.setAttribute('normal', new T.Float32BufferAttribute(nor, 3));
    g.setAttribute('uv', new T.Float32BufferAttribute(uv, 2));
    g.setIndex(idx);
    return g;
  }

  /* ---------------- the six pieces ---------------- */
  /** shared foot: rounded rim, a step, then in to the waist */
  function foot(p, r) {
    p.moveTo(0, 0); p.lineTo(r - 0.03, 0);
    p.quadraticCurveTo(r, 0, r, 0.035); p.lineTo(r, 0.075);
    p.quadraticCurveTo(r, 0.125, r - 0.05, 0.13);
    p.quadraticCurveTo(r - 0.07, 0.135, r - 0.07, 0.155);
    p.quadraticCurveTo(r - 0.065, 0.205, r - 0.115, 0.215);
  }
  function collar(p, r, y, inner) {
    p.lineTo(r - 0.02, y - 0.02);
    p.quadraticCurveTo(r + 0.008, y, r - 0.02, y + 0.024);
    p.lineTo(inner, y + 0.045);
  }
  const BUILD = {
    p: () => lathe((p) => {
      foot(p, 0.31);
      p.bezierCurveTo(0.135, 0.29, 0.115, 0.36, 0.11, 0.44);
      collar(p, 0.205, 0.475, 0.11);
      p.absarc(0, 0.71, 0.215, -1.03, Math.PI / 2, false);
    }),
    r: () => {
      const body = lathe((p) => {
        foot(p, 0.35);
        p.bezierCurveTo(0.205, 0.32, 0.195, 0.5, 0.205, 0.64);
        p.quadraticCurveTo(0.215, 0.72, 0.3, 0.735);
        p.quadraticCurveTo(0.322, 0.74, 0.322, 0.765); p.lineTo(0.322, 0.89);
        p.lineTo(0.205, 0.89); p.lineTo(0.2, 0.82); p.lineTo(0, 0.82);
      });
      const teeth = [];
      for (let i = 0; i < 6; i++) {
        const a = (i / 6) * Math.PI * 2 + 0.2, w = 0.64, s = new T.Shape();
        s.absarc(0, 0, 0.31, a, a + w, false); s.absarc(0, 0, 0.215, a + w, a, true);
        teeth.push(new T.ExtrudeGeometry(s, { depth: 0.11, bevelEnabled: true, bevelSize: 0.011, bevelThickness: 0.014, bevelSegments: 1, curveSegments: 5 }).rotateX(-Math.PI / 2).translate(0, 0.885, 0));
      }
      return merge([body, ...teeth]);
    },
    n: () => merge([
      lathe((p) => { foot(p, 0.345); p.quadraticCurveTo(0.2, 0.24, 0, 0.26); }),
      sculpt(knightSDF, [-0.3, 0.1, -0.38], [0.3, 1.3, 0.52], 0.026),
    ]),
    b: () => merge([
      lathe((p) => {
        foot(p, 0.33);
        p.bezierCurveTo(0.14, 0.33, 0.11, 0.5, 0.105, 0.68);
        collar(p, 0.225, 0.725, 0.13);
        p.lineTo(0, 0.8);
      }),
      sculpt(bishopHeadSDF, [-0.26, 0.7, -0.26], [0.26, 1.38, 0.26], 0.0205),
    ]),
    q: () => {
      const g = [lathe((p) => {
        foot(p, 0.37);
        p.bezierCurveTo(0.16, 0.36, 0.125, 0.62, 0.125, 0.86);
        collar(p, 0.25, 0.905, 0.15);
        p.bezierCurveTo(0.17, 1.05, 0.2, 1.17, 0.275, 1.27);
        p.quadraticCurveTo(0.262, 1.295, 0.235, 1.28);
        p.quadraticCurveTo(0.2, 1.255, 0.17, 1.28);
        p.quadraticCurveTo(0.12, 1.36, 0, 1.365);
      })];
      for (let i = 0; i < 8; i++) { const a = (i / 8) * Math.PI * 2 + 0.39; g.push(ball(0.048, Math.sin(a) * 0.262, 1.305, Math.cos(a) * 0.262, 10)); }
      g.push(ball(0.068, 0, 1.415, 0));
      return merge(g);
    },
    k: () => {
      const g = [lathe((p) => {
        foot(p, 0.385);
        p.bezierCurveTo(0.18, 0.38, 0.145, 0.68, 0.145, 0.92);
        collar(p, 0.265, 0.965, 0.165);
        p.bezierCurveTo(0.18, 1.12, 0.21, 1.24, 0.27, 1.335);
        p.quadraticCurveTo(0.28, 1.365, 0.25, 1.375);
        p.bezierCurveTo(0.17, 1.44, 0.09, 1.465, 0, 1.47);
      })];
      const s = new T.Shape(), a = 0.034, t = 0.11, u = 0.245; // cross
      [[-a, 0], [a, 0], [a, t], [t, t], [t, t + 2 * a], [a, t + 2 * a], [a, u], [-a, u], [-a, t + 2 * a], [-t, t + 2 * a], [-t, t], [-a, t]].forEach((v, i) => (i ? s.lineTo(v[0], v[1]) : s.moveTo(v[0], v[1])));
      g.push(new T.ExtrudeGeometry(s, { depth: 0.05, bevelEnabled: true, bevelSize: 0.014, bevelThickness: 0.014, bevelSegments: 2 }).translate(0, 1.455, -0.025));
      return merge(g);
    },
  };
  const HEIGHT = { p: 0.93, r: 1.02, n: 1.25, b: 1.35, q: 1.48, k: 1.72 };

  /* ---------------- faces ---------------- */
  // y, z: middle of the eyes; r: eye size; dx: half the eye distance; my, mz: mouth, relative to the eyes
  const FACE = {
    p: { y: 0.75, z: 0.165, r: 0.090, dx: 0.091, my: -0.13, mz: 0.028 },
    r: { y: 0.57, z: 0.165, r: 0.093, dx: 0.095, my: -0.14, mz: 0.03 },
    n: { y: 1.0, z: 0.15, r: 0.086, dx: 0.097, my: -0.262, mz: 0.315 },
    b: { y: 0.98, z: 0.175, r: 0.088, dx: 0.090, my: -0.135, mz: 0.025 },
    q: { y: 1.1, z: 0.145, r: 0.093, dx: 0.094, my: -0.13, mz: 0.02 },
    k: { y: 1.16, z: 0.16, r: 0.100, dx: 0.100, my: -0.14, mz: 0.02 },
  };
  function faceParts() {
    if (shapes.eye) return shapes;
    shapes.eye = new T.SphereGeometry(1, 16, 10);
    shapes.lid = new T.SphereGeometry(1.07, 16, 6, 0, Math.PI * 2, 0, Math.PI / 2);
    shapes.brow = new T.CapsuleGeometry(0.17, 1.15, 3, 8).rotateZ(Math.PI / 2);
    const bar = new T.BoxGeometry(1.5, 0.34, 0.2);
    shapes.cross = merge([bar.clone().rotateZ(Math.PI / 4), bar.clone().rotateZ(-Math.PI / 4)]);
    return shapes;
  }
  /** mats: { body, white, black, brow } */
  function makeFace(type, mats) {
    const f = FACE[type], s = faceParts(), g = new T.Group(), up = 0.45, c = Math.cos(up), n = Math.sin(up);
    g.position.set(0, f.y, f.z);
    g.rotation.x = -up; // faces look up a little, towards the player
    const eyes = [-1, 1].map((side) => {
      const eye = new T.Group();
      eye.position.x = side * f.dx;
      eye.scale.setScalar(f.r);
      const white = new T.Mesh(s.eye, mats.white), pupil = new T.Mesh(s.eye, mats.black);
      const lid = new T.Mesh(s.lid, mats.body), cross = new T.Mesh(s.cross, mats.black), brow = new T.Mesh(s.brow, mats.brow);
      cross.position.z = 0.95; cross.visible = false;
      pupil.scale.set(0.5, 0.5, 0.28);
      eye.add(white, pupil, lid, cross, brow);
      g.add(eye);
      return { side, eye, white, pupil, lid, cross, brow };
    });
    const mouth = new T.Mesh(s.eye, mats.black);
    mouth.position.set(0, f.my * c - f.mz * n, f.my * n + f.mz * c);
    mouth.rotation.x = up;
    mouth.visible = false;
    g.add(mouth);
    return { group: g, eyes, mouth, r: f.r, y: f.y, z: f.z };
  }

  window.Models3D = {
    HEIGHT,
    init(three) { T = three; },
    geometry(type) {
      if (!shapes[type]) { shapes[type] = BUILD[type](); shapes[type].computeBoundingSphere(); }
      return shapes[type];
    },
    /** widest radius of a piece around height y (for the watermelon cut) */
    radiusAt(type, y) {
      const a = this.geometry(type).attributes.position;
      let r = 0;
      for (let i = 0; i < a.count; i++) if (Math.abs(a.getY(i) - y) < 0.05) r = Math.max(r, len(a.getX(i), a.getZ(i)));
      return r || 0.15;
    },
    makeFace, merge, lathe: (fn, seg) => lathe(fn, seg),
  };
})();
