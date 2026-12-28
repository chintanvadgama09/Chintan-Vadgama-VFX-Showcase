"""Builds the two 3D figures, app/src/main/assets/man.bin and woman.bin, from the MakeHuman base mesh and its rig.
That mesh, the rig and the shape files are CC0 1.0 (see licenses/CC0-MakeHuman.txt). They go into cache/makehuman, --fetch gets them (6 MB).
What it does: shapes a man and a woman, fits clothes, shoes and hair, paints 24 muscles, keeps the 66 bones the app moves, and packs it.
Everything is in centimetres with the floor at 0, facing +z, and the figure's own left is +x. With --look it also draws pictures of the result."""
import json, os, struct, sys, urllib.request
import numpy as np
from scipy import sparse
from scipy.spatial import ConvexHull
here = os.path.dirname(os.path.abspath(__file__)); C = os.path.join(here, 'cache', 'makehuman'); OUT = os.path.join(here, '..', 'app', 'src', 'main', 'assets')
URL = 'https://raw.githubusercontent.com/makehumancommunity/makehuman/master/makehuman/data/'
MAC = 'targets/macrodetails/'
FILES = ['3dobjs/base.obj', 'rigs/default.mhskel', 'rigs/default_weights.mhw'] + [MAC + f'{r}-{s}-young.target' for r in ('african', 'asian', 'caucasian') for s in ('male', 'female')] + [MAC + f'universal-{k}.target' for k in (
    'male-young-averagemuscle-averageweight', 'male-young-maxmuscle-averageweight', 'male-young-maxmuscle-minweight', 'female-young-averagemuscle-averageweight', 'female-young-maxmuscle-averageweight', 'female-young-averagemuscle-minweight')] + [
    MAC + 'proportions/male-young-maxmuscle-averageweight-idealproportions.target', MAC + 'proportions/female-young-averagemuscle-averageweight-idealproportions.target', 'targets/expression/units/caucasian/eye-left-closure.target', 'targets/expression/units/caucasian/eye-right-closure.target',
    'targets/breast/female-young-averagemuscle-averageweight-mincup-averagefirmness.target', 'targets/stomach/stomach-tone-incr.target', 'targets/torso/torso-vshape-incr.target']

# ── the mesh, its shapes and its bones ─────────────────────────────────────────────
def fetch():
    os.makedirs(C, exist_ok=True)
    for f in FILES:
        p = os.path.join(C, os.path.basename(f))
        if not os.path.exists(p): urllib.request.urlretrieve(URL + f, p); print('got', f)

def load():
    V, F, g = [], [], None
    for l in open(os.path.join(C, 'base.obj')):
        if l.startswith('v '): V.append([float(x) for x in l.split()[1:4]])
        elif l.startswith('g '): g = l.split()[1]
        elif l.startswith('f ') and g == 'body': F.append([int(x.split('/')[0]) - 1 for x in l.split()[1:]])
    return np.array(V), np.array(F)
def target(n):
    d = np.zeros_like(BASE)
    for l in open(os.path.join(C, n + '.target')):
        a = l.split()
        if len(a) == 4 and a[0] != '#': d[int(a[0])] = [float(x) for x in a[1:]]
    return d
def shape(woman):
    s = 'female' if woman else 'male'; v = BASE + sum(target(f'{r}-{s}-young') for r in ('african', 'asian', 'caucasian')) / 3
    mix = {'universal-female-young-averagemuscle-averageweight': .45, 'universal-female-young-maxmuscle-averageweight': .4, 'universal-female-young-averagemuscle-minweight': .15, 'female-young-averagemuscle-averageweight-idealproportions': .8, 'female-young-averagemuscle-averageweight-mincup-averagefirmness': .7, 'stomach-tone-incr': .4} if woman else {
        'universal-male-young-averagemuscle-averageweight': .25, 'universal-male-young-maxmuscle-averageweight': .55, 'universal-male-young-maxmuscle-minweight': .2, 'male-young-maxmuscle-averageweight-idealproportions': .8, 'torso-vshape-incr': .35, 'stomach-tone-incr': .6}
    for k, w in mix.items(): v = v + target(k) * w
    v = (v + target('eye-left-closure') + target('eye-right-closure')) * 10; v[:, 1] -= v[:N, 1].min(); return v

SIDE = ['clavicle', 'shoulder01', 'upperarm01', 'upperarm02', 'lowerarm01', 'lowerarm02', 'wrist'] + [f'finger{f}-{i}' for f in range(1, 6) for i in (1, 2, 3)] + ['upperleg01', 'upperleg02', 'lowerleg01', 'lowerleg02', 'foot', 'toe1-1']
BONES = ['root', 'spine05', 'spine04', 'spine03', 'spine02', 'spine01', 'neck01', 'neck02', 'neck03', 'head'] + [b + '.L' for b in SIDE] + [b + '.R' for b in SIDE]
B = {b: i for i, b in enumerate(BONES)}
def home(b):
    """The bone we keep that a bone of the rig belongs to."""
    if b.startswith('toe'): return B['toe1-1' + b[-2:]]
    if b.startswith('breast'): return B['spine02']
    while b not in B or b == 'root': 
        if b == 'root' or b.startswith('pelvis'): return 0
        b = RIG['bones'][b]['parent']
    return B[b]
def joints(v):
    J = RIG['joints']; at = lambda b, e='head': v[J[RIG['bones'][b][e]]].mean(0); out = np.array([at('spine05' if b == 'root' else b) for b in BONES])
    for s in '.L', '.R': out[B['toe1-1' + s]] = (at('toe1-1' + s) + at('toe3-1' + s) + at('toe5-1' + s)) / 3
    tips = np.array([at(f'finger{f}-3{s}', 'tail') for s in ('.L', '.R') for f in range(1, 6)] + [at('head', 'tail')]); return out, tips

# ── small tools ───────────────────────────────────────────────────────────────────
def tris(q): return np.vstack([q[:, [0, 1, 2]], q[:, [0, 2, 3]]])
def normals(v, t):
    f = np.cross(v[t[:, 1]] - v[t[:, 0]], v[t[:, 2]] - v[t[:, 0]]); n = np.zeros_like(v)
    for i in range(3): np.add.at(n, t[:, i], f)
    return n / (np.linalg.norm(n, axis=1)[:, None] + 1e-9)
def smoother(q, n):
    e = np.vstack([q[:, [i, (i + 1) % q.shape[1]]] for i in range(q.shape[1])]); e = np.unique(np.sort(e, 1), axis=0); a = sparse.coo_matrix((np.ones(len(e)), (e[:, 0], e[:, 1])), (n, n)); a = (a + a.T).tocsr(); return sparse.diags(1 / np.maximum(1, np.asarray(a.sum(1)).ravel())) @ a
def smooth(v, L, w, times, keep=False):
    """Irons out [v] where [w] is above 0. With [keep] it does not shrink."""
    w = w[:, None] if v.ndim > 1 else w
    for _ in range(times):
        v = v + .55 * w * (L @ v - v)
        if keep: v = v - .57 * w * (L @ v - v)
    return v
def iron(v, t, w, s, out):
    """Irons out everything smaller than [s] where [w] is above 0, however fine the mesh is there."""
    a = np.linalg.norm(np.cross(v[t[:, 1]] - v[t[:, 0]], v[t[:, 2]] - v[t[:, 0]]), axis=1); area = np.zeros(len(v)); [np.add.at(area, t[:, i], a) for i in range(3)]; m = np.where(w > 0)[0]; lo, hi = v[m].min(0) - 3 * s, v[m].max(0) + 3 * s; k = np.where(((v > lo) & (v < hi)).all(1))[0]; n = normals(v, t); q = v.copy()
    for part in np.array_split(m, 1 + len(m) // 400): g = np.exp(-((v[part][:, None] - v[k][None]) ** 2).sum(2) / (2 * s * s)) * area[k] * (n[part] @ n[k].T > .2); q[part] = v[part] + ((g @ v[k]) / g.sum(1)[:, None] + n[part] * out - v[part]) * w[part][:, None]
    return q
def step(x, a, b): x = np.clip((x - a) / (b - a), 0, 1); return x * x * (3 - 2 * x)
def inside(poly, x, y):
    """How far inside a closed outline each point is, below 0 is outside."""
    p = np.array(poly, float); d = np.full(len(x), 1e9); odd = np.zeros(len(x), bool)
    for (x0, y0), (x1, y1) in zip(p, np.roll(p, -1, 0)):
        ex, ey = x1 - x0, y1 - y0; u = np.clip(((x - x0) * ex + (y - y0) * ey) / (ex * ex + ey * ey + 1e-9), 0, 1); d = np.minimum(d, np.hypot(x - x0 - u * ex, y - y0 - u * ey))
        odd ^= ((y0 > y) != (y1 > y)) & (x < ex * (y - y0) / (ey if ey else 1e-9) + x0)
    return np.where(odd, d, -d)
def curve(poly, n=8):
    """Rounds an outline off, so few points make a soft shape."""
    p = np.array(poly, float); a, b, c, d = np.roll(p, 1, 0), p, np.roll(p, -1, 0), np.roll(p, -2, 0); out = []
    for i in range(len(p)):
        for t in np.arange(n) / n: out.append(.5 * (2 * b[i] + (c[i] - a[i]) * t + (2 * a[i] - 5 * b[i] + 4 * c[i] - d[i]) * t * t + (3 * b[i] - a[i] - 3 * c[i] + d[i]) * t ** 3))
    return out
def around(v, a, b):
    """Where a point is on a limb from [a] to [b]: how far along, and the angle around it. 0 is the front, 90 the outside, 180 the back, 270 the inside."""
    u = (b - a) / np.linalg.norm(b - a); f = np.array([0, 0, 1.]); f -= u * (f @ u); f /= np.linalg.norm(f); o = np.array([1., 0, 0]); o -= u * (o @ u) + f * (o @ f); o /= np.linalg.norm(o); r = v - a; return r @ u, np.degrees(np.arctan2(r @ o, r @ f))
def onlimb(poly, t, ang, radius):
    k = radius * np.pi / 180; p = [(a, b * k) for a, b in poly]; p = curve(p); return np.max([inside(p, t, (ang + s) * k) for s in (-360, 0, 360)], 0)

# ── muscles, painted once on the man: the woman's mesh has the same points in the same places ─────────────────────
MUSCLES = ['chest', 'front shoulders', 'side shoulders', 'rear shoulders', 'biceps', 'triceps', 'forearms', 'upper traps', 'mid back', 'lats', 'lower back', 'abs', 'obliques', 'hip flexors', 'glutes', 'side glutes', 'quads', 'hamstrings', 'inner thighs', 'calves', 'shins', 'neck', 'feet', 'hands']
def muscles(v, n, w, J):
    x = np.abs(v[:, 0]); y = v[:, 1]; z = v[:, 2]; nz = n[:, 2]; nx = n[:, 0] * np.sign(v[:, 0] + 1e-9); m = v.copy(); m[:, 0] = x
    W = lambda *b: sum(w[:, B[k + s]] for k in b for s in ('.L', '.R')); armw = W('upperarm01', 'upperarm02', 'lowerarm01', 'lowerarm02', 'wrist', *[f'finger{f}-{i}' for f in range(1, 6) for i in (1, 2, 3)]); legw = W('upperleg01', 'upperleg02', 'lowerleg01', 'lowerleg02', 'foot')
    body = (.6 - armw) * 9; j = lambda b: J[B[b + '.L']]; out = {}
    ta, fa = around(m, j('upperarm01'), j('lowerarm01')); tf, ff = around(m, j('lowerarm01'), j('wrist')); tl, fl = around(m, j('upperleg01'), j('lowerleg01')); ts, fs = around(m, j('lowerleg01'), j('foot'))
    arm = (W('shoulder01', 'upperarm01', 'upperarm02', 'clavicle') + .4 * w[:, B['spine01']] - .3) * 12; farm = (W('lowerarm01', 'lowerarm02', 'upperarm02') - .45) * 12; leg = (W('upperleg01', 'upperleg02', 'lowerleg01') + .5 * w[:, 0] - .3) * 12; shin = (W('lowerleg01', 'lowerleg02', 'foot') - .4) * 12
    front = lambda p, a=0.: np.minimum(inside(curve(p), x, y), (nz - a) * 7); back = lambda p, a=0.: np.minimum(inside(curve(p), x, y), (a - nz) * 7); mn = lambda *a: np.min(a, 0)
    out['chest'] = mn(front([(.5, 138.5), (4, 141), (10, 141.5), (16, 139.8), (21, 136.8), (23, 134), (20.5, 130.5), (17, 126.5), (12, 123.6), (6.5, 123.6), (2, 125.4), (.5, 128)], -.35), (.72 - armw) * 9)
    out['front shoulders'] = mn(onlimb([(-7, 30), (0, 42), (6, 50), (11, 62), (14, 80), (12, 45), (8.5, 15), (4, -8), (-1, -22), (-6, -14)], ta, fa, 5.3), arm); out['side shoulders'] = mn(onlimb([(-5, 45), (-6, 90), (-5, 135), (1, 138), (7, 126), (12, 108), (16, 90), (12, 72), (7, 55), (1, 46)], ta, fa, 5.3), arm)
    out['rear shoulders'] = mn(onlimb([(-7, 150), (0, 140), (6, 130), (11, 118), (14, 100), (12, 135), (8.5, 163), (4, 186), (-1, 200), (-6, 192)], ta, fa, 5.3), arm)
    out['biceps'] = mn(onlimb([(7.5, -14), (10, 18), (14, 36), (19, 32), (23, 12), (24.8, -8), (23, -32), (19, -58), (14, -62), (10, -44)], ta, fa, 4.6), arm); out['triceps'] = mn(onlimb([(5.5, 178), (8, 138), (12, 106), (18, 94), (22, 122), (24, 165), (24, 200), (21, 244), (16, 262), (11, 250), (7, 218)], ta, fa, 4.6), arm)
    out['forearms'] = mn(np.minimum(tf - .5 + 1.2 * np.cos(np.radians(ff)), 19.5 - tf + 1.5 * np.cos(np.radians(ff * 2))), farm)
    out['upper traps'] = np.maximum(mn(back([(0, 154), (3.4, 154.5), (5.6, 151), (8.5, 148), (16, 146), (21.5, 144.3), (19, 141.6), (10, 140.6), (3, 139.4), (0, 138.6), (-3, 146)], .55), body, 4.5 - z), mn(front([(4.6, 152), (6.4, 149.6), (9.5, 147.5), (17, 146), (20, 144.6), (15, 143), (9, 144), (6, 146.4)], -.6), body))
    out['mid back'] = mn(back([(-3, 128), (0, 138.6), (3, 139.4), (10, 140), (14, 138), (12.6, 133), (9.6, 126.5), (5.4, 120), (0, 114)], .1), body); out['lats'] = mn(back([(11, 131), (15.5, 134), (20.5, 132.5), (21.5, 128), (20, 122), (17, 116), (14.6, 110.5), (10.5, 105.5), (5.6, 107), (5.8, 115), (8.4, 123)], .42), body)
    out['lower back'] = mn(back([(-3, 106), (0, 115), (3.6, 117.5), (5.6, 113), (6.4, 106.5), (7, 101.5), (3.4, 98.6), (0, 97)], 0), body); out['abs'] = front([(-3, 108), (0, 123.6), (3.6, 123.4), (6.7, 120), (7.4, 113), (7.2, 105), (6.2, 98), (3.6, 92), (0, 89)], .1)
    out['obliques'] = mn(front([(8, 118.5), (11.4, 121), (16, 121.5), (21, 118), (21, 101), (14, 98.8), (9.4, 100.6), (8.1, 108)], -.5), body); out['hip flexors'] = front([(8, 101), (12, 98.6), (15.4, 95.4), (15, 89), (12.4, 82.5), (9, 81), (6.2, 87), (6, 94)], .1)
    out['glutes'] = np.minimum((.4 - z) * 4, back([(.8, 98.5), (4.4, 101.4), (9, 101.6), (13.4, 97.6), (16.6, 91.5), (16, 86.6), (12.6, 83.2), (7, 81.6), (2.6, 83), (.8, 87)], .06)); out['side glutes'] = np.minimum(inside(curve([(-8, 95), (-5.6, 101), (-1, 103.4), (3.6, 102), (4.6, 97), (2, 90.5), (-1.6, 86.4), (-5.4, 89)]), z, y), (nx - .42) * 9)
    out['quads'] = mn(onlimb([(7, 6), (6, 45), (8, 80), (15, 98), (26, 96), (34, 78), (38, 46), (40.5, 22), (40.5, -20), (39.6, -50), (35, -70), (28, -58), (18, -40), (11, -20)], tl, fl, 8), leg); out['inner thighs'] = mn(onlimb([(1, 262), (3, 300), (9, 322), (17, 312), (25, 294), (31, 280), (28, 262), (18, 244), (9, 238), (3, 244)], tl, fl, 8), leg)
    out['hamstrings'] = mn(onlimb([(13, 180), (12, 140), (17, 114), (27, 112), (36, 126), (41, 140), (40, 180), (41, 226), (37, 246), (27, 246), (17, 234), (12, 214)], tl, fl, 8), leg); out['calves'] = mn(onlimb([(.5, 150), (1, 180), (.5, 212), (6, 250), (14, 262), (22, 244), (28, 214), (36, 184), (30, 152), (23, 118), (15, 98), (6, 112)], ts, fs, 5.4), shin)
    out['shins'] = mn(onlimb([(5, 8), (4, 40), (9, 74), (19, 80), (30, 52), (38, 20), (38, -4), (28, -6), (16, -4)], ts, fs, 5.4), shin); out['neck'] = mn((w[:, B['neck01']] + w[:, B['neck02']] + w[:, B['neck03']] - .3) * 8, y - 146.6, 156.5 - y + .3 * np.minimum(z, 0), (nz + .35) * 7)
    out['feet'] = (W('foot', 'toe1-1') - .5) * 5; out['hands'] = (W('wrist', *[f'finger{f}-{i}' for f in range(1, 6) for i in (1, 2, 3)]) - .5) * 5
    return np.stack([out[k] for k in MUSCLES], 1)

# ── clothes and hair ────────────────────────────────────────────────────────────────
def dress(v, n, w, J, woman):
    """How far inside each piece of clothing a point is: top, legs, hair, stripe."""
    x = np.abs(v[:, 0]); y = v[:, 1]; z = v[:, 2]; m = v.copy(); m[:, 0] = x; W = lambda *b: sum(w[:, B[k + s]] for k in b for s in ('.L', '.R')); armw = W('upperarm01', 'upperarm02', 'lowerarm01', 'lowerarm02', 'wrist', *[f'finger{f}-{i}' for f in range(1, 6) for i in (1, 2, 3)])
    j = lambda b: J[B[b + '.L']]; tl, fl = around(m, j('upperleg01'), j('lowerleg01')); ts, fs = around(m, j('lowerleg01'), j('foot')); isback = n[:, 2] < 0
    if woman: neck = [(0, 124), (2.6, 124.4), (5.2, 127), (6.9, 131), (7.6, 137)]; nape = [(0, 129.5), (3, 130), (5.8, 132), (7.4, 135), (7.8, 138)]; arm = [(12, 137), (12.3, 131), (12.6, 126), (14, 121.8), (17, 118.6), (24, 117)]; waist = 97.5
    else: neck = [(0, 137), (3, 137.6), (6, 140.4), (7.8, 144.4), (8.6, 151)]; nape = [(0, 143), (4, 143.6), (7, 145.6), (8.6, 149), (9, 152)]; arm = [(15, 151), (15.2, 144), (15.8, 138), (17.2, 133), (19.4, 128.6), (27, 126)]; waist = 101.5
    side = [(30, arm[-1][1]), (30, 60), (0, 60)]; top = np.where(isback, inside(nape + arm + side, x, y), inside(neck + arm + side, x, y)); top = np.minimum(top, (.62 - armw) * 9); head = w[:, B['head']] + w[:, B['neck03']] + w[:, B['neck02']]; top = np.minimum(top, (.5 - head) * 9)
    top = np.where(x < .4, np.maximum(top, np.minimum(y - 60, (124 if woman else 137) - y) * (~isback) + np.minimum(y - 60, (129.5 if woman else 143) - y) * isback), top)
    if woman: legs = np.minimum(waist - y, (ts < 0) * 99 + (ts >= 0) * (31 - ts)); legs = np.where(y > 60, waist - y, 31 - ts)
    else: legs = np.minimum(waist - y, np.where(y > 85, 99, 25.5 - tl + 1.2 * np.cos(np.radians(fl - 90))))
    top = np.minimum(top, y - waist + 1.6); legs = np.minimum(legs, (.4 - armw) * 20)
    stripe = np.full(len(v), -3.)
    # hair: seen from the side
    if woman: line = [(12.6, 155), (9.6, 153.8), (7.6, 152), (5.6, 151.1), (3.4, 151), (1.9, 149.4), (1.2, 146.6), (0, 144), (-2, 142.8), (-14, 142), (-14, 175), (24, 175), (24, 156.4)]
    else: line = [(13.4, 168.6), (10.8, 167.8), (9.2, 165.8), (7.4, 164.5), (4, 164.3), (2, 162.6), (1.2, 159.6), (0, 156.6), (-2, 155.2), (-14, 154.4), (-14, 190), (24, 190), (24, 169.6)]
    hair = np.minimum(inside(line, z, y), (w[:, B['head']] + w[:, B['neck03']] - .5) * 20)
    return top, legs, hair, stripe

def shoes(v, w, J, s):
    """A trainer around one foot, out of rings from the sole to the collar."""
    a = J[B['foot' + s]]; t = J[B['toe1-1' + s]]; d = (t - a) * [1, 0, 1]; d /= np.linalg.norm(d); o = np.array([d[2], 0, -d[0]]); foot = np.where(w[:, B['foot' + s]] + w[:, B['toe1-1' + s]] + w[:, B['lowerleg02' + s]] > .5)[0]; p = v[foot]; p = p[p[:, 1] < a[1] + 5]
    l = (p - a) @ d; q = (p - a) @ o; h = p[:, 1]; n = 40; ang = np.linspace(0, 2 * np.pi, n, endpoint=False); k = a[1] / 7.2; high = 9.6 * k; rings = []
    levels = np.array([0, 0, .8, 1.7, 1.9, 2.5, 3.1, 3.8, 4.5, 5.2, 5.8, 6.4, 6.9, 7.3, 7.4, 6.2]) * k; grow = [-1.2, .55, .85, .8, .55, .6, .6, .6, .58, .55, .55, .55, .6, .65, .15, .1]
    c = np.array([(l.max() + l.min()) / 2 * .3, (q.max() + q.min()) / 2])
    for y, g in zip(levels, grow):
        m = h >= min(y, 9.2 * k) - .2; P = np.c_[l[m], q[m]]; hull = P[ConvexHull(P).vertices]; mid = np.array([np.clip(0, hull[:, 0].min() + 1, hull[:, 0].max() - 1), (hull[:, 1].min() + hull[:, 1].max()) / 2]) * .5 + c * .5 * np.array([1, 1])
        r = []
        for x in ang:  # the outline from the middle outwards
            e = np.array([np.cos(x), np.sin(x)]); best = 0
            for i in range(len(hull)):
                p0, p1 = hull[i] - mid, hull[(i + 1) % len(hull)] - mid; f = p1 - p0; den = e[0] * f[1] - e[1] * f[0]
                if abs(den) > 1e-9:
                    u = (p0[0] * f[1] - p0[1] * f[0]) / den; b = (p0[0] * e[1] - p0[1] * e[0]) / den
                    if u > 0 and -1e-6 <= b <= 1 + 1e-6: best = max(best, u)
            r.append(best)
        r = np.array(r)
        for _ in range(3): r = .25 * np.roll(r, 1) + .5 * r + .25 * np.roll(r, -1)
        rings.append(np.c_[mid[0] + (r + g) * np.cos(ang), mid[1] + (r + g) * np.sin(ang), np.full(n, y)])
    R = np.array(rings); up = R[3:14].copy()
    for _ in range(2): up[1:-1] = .25 * up[:-2] + .5 * up[1:-1] + .25 * up[2:]
    R[3:14] = up; R[8:, :, 2] += (np.linspace(.2, 1, len(R) - 8)[:, None] * (.9 * np.maximum(0, np.cos(ang)) ** 2 + 1.1 * np.maximum(0, -np.cos(ang)) ** 4 - .5 * np.sin(ang) ** 2)) * k; toe = np.maximum(0, R[:, :, 0] - (l.max() - 3 * k)); R[0:3, :, 2] += np.minimum(1.1, toe[0:3] * .22) * np.array([1, 1, .6])[:, None]   # the tip of the sole comes up a little
    P = R.reshape(-1, 3); X = a * [1, 0, 1] + P[:, :1] * d + P[:, 1:2] * o + np.c_[np.zeros(len(P)), P[:, 2], np.zeros(len(P))]; F = []
    m = len(R)
    for i in range(m - 1):
        for j in range(n): F.append([i * n + j, i * n + (j + 1) % n, (i + 1) * n + (j + 1) % n, (i + 1) * n + j])
    X = np.vstack([X, X[:n].mean(0)]); F = np.array(F); T = tris(F); T = np.vstack([T, [[len(X) - 1, (j + 1) % n, j] for j in range(n)]])
    if np.linalg.det(np.stack([d, [0, 1, 0], o])) > 0: T = T[:, ::-1]
    nr = normals(X, T); mid = X.mean(0)
    if ((X - mid) * nr).sum() < 0: T = T[:, ::-1]
    ld = (X - a) @ d; ball = (t - a) @ d; W = np.zeros((len(X), len(BONES))); toe = step(ld, ball - 2.2 * k, ball + 2.2 * k); leg = step(X[:, 1], 6 * k, 9.5 * k) * .45; W[:, B['toe1-1' + s]] = toe; W[:, B['lowerleg02' + s]] = leg * (1 - toe); W[:, B['foot' + s]] = (1 - toe) * (1 - leg)
    return X, T, W, np.c_[(ld - ball) / k / 4, ((X - a) @ o - (t - a) @ o * .5) / k * (1 if s == '.L' else -1), X[:, 1] / k / 2, np.full(len(X), 2.5)]

def ball(c, r, squash=(1, 1, 1), n=14):
    """The bun."""
    P = [[0, 1, 0]] + [[np.sin(a) * np.cos(b), np.cos(a), np.sin(a) * np.sin(b)] for a in np.linspace(0, np.pi, n // 2 + 1)[1:-1] for b in np.linspace(0, 2 * np.pi, n, endpoint=False)] + [[0, -1, 0]]; P = np.array(P); T = []; m = n // 2 - 1
    for j in range(n): T += [[0, 1 + (j + 1) % n, 1 + j], [len(P) - 1, 1 + (m - 1) * n + j, 1 + (m - 1) * n + (j + 1) % n]]
    for i in range(m - 1):
        for j in range(n): a, b = 1 + i * n + j, 1 + i * n + (j + 1) % n; T += [[a, b, b + n], [a, b + n, a + n]]
    return P * r * np.array(squash) + c, np.array(T)

def light(v, n, t):
    """How open to the sky around it each point is, 0..1, looking no further than a hand's width: the soft dark in folds and between things."""
    rng = np.random.default_rng(1); a = np.linalg.norm(np.cross(v[t[:, 1]] - v[t[:, 0]], v[t[:, 2]] - v[t[:, 0]]), axis=1); k = rng.choice(len(t), 260000, p=a / a.sum()); u = np.sqrt(rng.random(len(k))); s = rng.random(len(k)); P = v[t[k, 0]] * (1 - u)[:, None] + v[t[k, 1]] * (u * (1 - s))[:, None] + v[t[k, 2]] * (u * s)[:, None]
    seen = np.zeros(len(v)); total = np.zeros(len(v)); g = .55
    for i in range(96):
        z = 1 - 2 * (i + .5) / 96; r = np.sqrt(1 - z * z); f = i * 2.39996; d = np.array([r * np.cos(f), z, r * np.sin(f)]); e = np.cross(d, [0, 0, 1.] if abs(d[2]) < .9 else [1., 0, 0]); e /= np.linalg.norm(e); h = np.cross(d, e)
        A = np.floor(np.c_[P @ e, P @ h] / g).astype(int); lo = A.min(0) - 2; sz = A.max(0) - lo + 3; key = (A[:, 0] - lo[0]) * sz[1] + A[:, 1] - lo[1]; D = P @ d; top = np.full(sz.prod(), -1e9); np.maximum.at(top, key, D); c = np.maximum(0, n @ d); near = v + n * .5
        Q = np.floor(np.c_[near @ e, near @ h] / g).astype(int) - lo; Q = np.clip(Q, 0, sz - 1); q = top[Q[:, 0] * sz[1] + Q[:, 1]]; gap = q - near @ d; free = np.where(gap < .7, 1., np.clip(gap / 14, 0, 1)); seen += c * free; total += c
    return seen / np.maximum(total, 1e-6)

# ── putting it together ─────────────────────────────────────────────────────────────
def build(woman):
    v0 = shape(woman); J, tips = joints(v0); v = v0[:N].copy(); w = WEIGHTS; L = smoother(QUADS, N); T = tris(QUADS); n = normals(v, T); k = 1. if not woman else .92
    top, legs, hair, stripe = dress(v, n, w, J, woman)
    # nothing shows through the clothes
    cloth = np.maximum(step(top, 0, 2.5), step(legs, 0, 2.5)); chest = cloth * step(v[:, 2], 2, 5) * step(v[:, 1], J[B['spine02']][1] + 1, J[B['spine02']][1] + 5) * (1 - step(v[:, 1], J[B['spine01']][1] + 7, J[B['spine01']][1] + 12)); v = iron(v, T, chest, 2.6, .55) if woman else smooth(v, L, chest, 5, keep=True)
    crotch = J[B['upperleg01.L']][1] - 8 * k; seat = step(legs, 0, 2) * (1 - step(np.abs(v[:, 1] - crotch - 4 * k), 5 * k, 14 * k)) * (1 - step(np.abs(v[:, 0]), 3.5 * k, 8 * k)); v = smooth(v, L, seat, 26); belly = step(top, 0, 2) * (1 - step(np.abs(v[:, 1] - J[B['spine04']][1]), 3, 8)) * step(v[:, 2], 0, 4) * (1 - step(np.abs(v[:, 0]), 2, 6)); v = smooth(v, L, belly, 8, keep=True)
    n = normals(v, T); v = v + n * (.22 * step(top, -.05, .5) + .34 * step(legs, -.05, .5) + (1.05 if not woman else .7) * step(hair, -.1, 3))[:, None]; v = smooth(v, L, step(hair, .4, 2), 6)
    parts = [(v, T, w, np.c_[top, legs, hair, stripe], MUSCLE)]; far = np.full((N, 4), -3.); footw = sum(w[:, B[b + s]] for b in ('foot', 'toe1-1') for s in ('.L', '.R'))
    if woman:
        P, F = ball(np.array([0, 160.2, -1.1]), 3.3, (1.05, .9, 1), 22); W = np.zeros((len(P), len(BONES))); W[:, B['head']] = 1; parts.append((P, F, W, np.tile([-3., -3, 3, -3], (len(P), 1)), np.full((len(P), len(MUSCLES)), -9.)))
    # a foot is drawn bare or in its shoe
    low = {s: J[B['foot' + s]][1] - .7 * k for s in ('.L', '.R')}; bare = ((footw[T].min(1) > .35) & (v[T][:, :, 1].max(1) < max(low.values()))); common = [parts[0][1][~bare]] + [p[1] for p in parts[1:]]; off = [0]
    for p in parts: off.append(off[-1] + len(p[0]))
    groups = [np.vstack([t + o for t, o in zip(common, off)]), T[bare]]; shoe = []
    for s in ('.L', '.R'):
        X, F, W, D = shoes(v, w, J, s); shoe.append(F + off[-1]); parts.append((X, F, W, D, np.full((len(X), len(MUSCLES)), -9.))); off.append(off[-1] + len(X))
    groups.append(np.vstack(shoe)); V, W, D, M = (np.vstack([p[i] for p in parts]) for i in (0, 2, 3, 4)); nb = len(V) - sum(len(p[0]) for p in parts[-2:])
    skin = np.vstack(groups[:2]); nr = normals(V, np.vstack([skin, groups[2]])); ao = np.ones(len(V)); a1 = light(V, nr, skin); shod = np.vstack([groups[0], groups[2]]); a2 = light(V, nr, shod); ao[:nb] = a1[:nb]; ao[nb:] = a2[nb:]
    # leave out what nobody can see: the inside of the mouth and the like
    dark = a1 < .02; g0 = groups[0]; groups[0] = g0[~(dark[g0].all(1))]
    use = np.zeros(len(V), bool); [use.__setitem__(np.unique(g), True) for g in groups]; new = np.cumsum(use) - 1; groups = [new[g] for g in groups]
    return dict(v=V[use], n=nr[use], w=W[use], paint=D[use], m=M[use], ao=ao[use], groups=groups, J=J, tips=tips)

def order(t, n):
    """Triangles next to each other, so the phone's graphics chip works out few points twice."""
    c = t.min(1); return t[np.argsort(c, kind='stable')]
def pack(b, name):
    v = b['v']; lo = v.min(0); sc = (v.max(0) - lo).max() / 65535; idx = np.argsort(-b['w'], 1)[:, :4]; ww = np.take_along_axis(b['w'], idx, 1); ww /= ww.sum(1)[:, None]; wq = np.floor(ww * 255).astype(int); wq[:, 0] += 255 - wq.sum(1)
    m = np.clip(.5 + b['m'] / 3.2, 0, 1); mi = np.argsort(-m, 1)[:, :4]; mw = np.take_along_axis(m, mi, 1); mw = np.where(mw < .02, 0, mw); mi = np.where(mw > 0, mi + len(MUSCLES) * (v[:, :1] < 0), 0); a = np.zeros(len(v), dtype=[('p', '<u2', 3), ('ao', 'u1'), ('x', 'u1'), ('n', 'i1', 4), ('b', 'u1', 4), ('w', 'u1', 4), ('mi', 'u1', 4), ('mw', 'u1', 4), ('d', 'u1', 4)])
    a['p'] = np.round((v - lo) / sc); a['ao'] = np.round(b['ao'] * 255); a['n'][:, :3] = np.round(b['n'] * 127); a['b'] = idx; a['w'] = wq; a['mi'] = mi; a['mw'] = np.round(mw * 255); a['d'] = np.round(np.clip(.5 + b['paint'] / 5, 0, 1) * 255)
    # points spread over the skin, to feel the floor with: closer together on hands and feet, and the same on both sides
    ok = np.zeros(len(v), bool); ok[np.unique(np.vstack(b['groups'][:2]))] = True; ok &= b['ao'] > .3; ids = np.where(ok)[0]; P = v[ids]; half = np.where(P[:, 0] >= -.05)[0]; Q = P[half]; fine = 1 + 1.6 * b['w'][ids[half]][:, [i for i, n in enumerate(BONES) if any(x in n for x in ('finger', 'wrist', 'foot', 'toe'))]].sum(1); d = np.full(len(half), 1e9); pick = []; i = int(np.argmin(Q[:, 1]))
    for _ in range(190): pick.append(ids[half[i]]); d = np.minimum(d, np.linalg.norm(Q - Q[i], axis=1) * fine); i = int(np.argmax(d))
    pick = list(dict.fromkeys(pick + [ids[int(np.argmin(np.linalg.norm(P - v[p] * [-1, 1, 1], axis=1)))] for p in pick]))
    out = struct.pack('<4s7i', b'STB1', len(v), *[len(g) * 3 for g in b['groups']], len(BONES), len(pick), len(b['tips'])) + np.float32([*lo, sc]).tobytes() + b['J'].astype('<f4').tobytes() + b['tips'].astype('<f4').tobytes() + np.array(pick, '<u2').tobytes()
    out += a.tobytes() + b''.join(order(g, len(v)).astype('<u2').tobytes() for g in b['groups']); open(os.path.join(OUT, name), 'wb').write(out); print(name, len(v), 'points', [len(g) for g in b['groups']], 'triangles', len(out) // 1024, 'KB')

if __name__ == '__main__':
    if '--fetch' in sys.argv: fetch()
    N = 13380; BASE, QUADS = load(); SMOOTH = smoother(QUADS, N); RIG = json.load(open(os.path.join(C, 'default.mhskel'))); WEIGHTS = np.zeros((N, len(BONES)))
    for k, l in json.load(open(os.path.join(C, 'default_weights.mhw')))['weights'].items():
        for i, x in l:
            if i < N: WEIGHTS[i, home(k)] += x
    WEIGHTS /= WEIGHTS.sum(1)[:, None]; man = shape(False); JM, _ = joints(man); MUSCLE = muscles(man[:N], normals(man[:N], tris(QUADS)), WEIGHTS, JM)
    for woman, name in ((False, 'man.bin'), (True, 'woman.bin')):
        b = build(woman); pack(b, name)
        if '--look' in sys.argv: np.savez(os.path.join(sys.argv[sys.argv.index('--look') + 1], name[:-4] + '.npz'), **{k: b[k] for k in ('v', 'n', 'paint', 'm', 'ao', 'J')}, g0=b['groups'][0], g1=b['groups'][1], g2=b['groups'][2])
