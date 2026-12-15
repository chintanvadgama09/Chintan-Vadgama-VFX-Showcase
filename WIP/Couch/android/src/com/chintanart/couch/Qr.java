package com.chintanart.couch;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Reads a QR code from a grey picture: a camera frame or a photo. Written for Couch, so the app needs
 * no libraries. It finds the three corner squares, follows the grid (also tilted or seen at an
 * angle), reads the bits and repairs damaged ones the way every QR reader does (Reed-Solomon).
 */
final class Qr {
    private Qr() {
    }

    /** The text in a QR code in the picture, or null. One byte of brightness per pixel, rows `stride` apart. */
    static String read(byte[] lum, int w, int h, int stride) {
        String s = readOnce(lum, w, h, stride);
        if (s != null || w < 160 || h < 160) return s;
        // Grainy pictures and very big codes read better at half the size.
        int hw = w / 2, hh = h / 2;
        byte[] half = new byte[hw * hh];
        for (int y = 0; y < hh; y++) {
            int a = 2 * y * stride, b = a + stride;
            for (int x = 0; x < hw; x++, a += 2, b += 2) {
                half[y * hw + x] = (byte) (((lum[a] & 255) + (lum[a + 1] & 255) + (lum[b] & 255) + (lum[b + 1] & 255)) >> 2);
            }
        }
        return readOnce(half, hw, hh, hw);
    }

    private static String readOnce(byte[] lum, int w, int h, int stride) {
        if (w < 40 || h < 40) return null;
        boolean[] dark = binarize(lum, w, h, stride);
        String s = find(dark, w, h);
        if (s != null) return s;
        for (int i = 0; i < dark.length; i++) dark[i] = !dark[i];      // a light code on a dark background
        return find(dark, w, h);
    }

    // -- black and white ----------------------------------------------------------------------

    /** Dark or light per pixel, against the brightness around it, so shadows and glare don't matter. */
    private static boolean[] binarize(byte[] lum, int w, int h, int stride) {
        int bw = (w + 7) >> 3, bh = (h + 7) >> 3;
        int[] black = new int[bw * bh];
        for (int by = 0; by < bh; by++) {
            int y0 = Math.min(by << 3, h - 8);
            for (int bx = 0; bx < bw; bx++) {
                int x0 = Math.min(bx << 3, w - 8);
                int sum = 0, min = 255, max = 0;
                for (int y = y0; y < y0 + 8; y++) {
                    int o = y * stride + x0;
                    for (int x = 0; x < 8; x++) {
                        int v = lum[o + x] & 255;
                        sum += v;
                        if (v < min) min = v;
                        if (v > max) max = v;
                    }
                }
                int t = sum >> 6;
                if (max - min <= 24) {
                    // All one shade: a light block, unless the blocks next to it say it is a dark one.
                    t = min / 2;
                    if (by > 0 && bx > 0) {
                        int near = (black[(by - 1) * bw + bx] + 2 * black[by * bw + bx - 1] + black[(by - 1) * bw + bx - 1]) / 4;
                        if (min < near) t = near;
                    }
                }
                black[by * bw + bx] = t;
            }
        }
        boolean[] out = new boolean[w * h];
        for (int by = 0; by < bh; by++) {
            int y0 = Math.min(by << 3, h - 8);
            int cy = Math.min(Math.max(by, 2), bh - 3);
            for (int bx = 0; bx < bw; bx++) {
                int x0 = Math.min(bx << 3, w - 8);
                int cx = Math.min(Math.max(bx, 2), bw - 3);
                int sum = 0;
                for (int j = -2; j <= 2; j++) {
                    for (int i = -2; i <= 2; i++) sum += black[(cy + j) * bw + cx + i];
                }
                int t = sum / 25;
                for (int y = y0; y < y0 + 8; y++) {
                    int o = y * stride + x0, p = y * w + x0;
                    for (int x = 0; x < 8; x++) out[p + x] = (lum[o + x] & 255) <= t;
                }
            }
        }
        return out;
    }

    // -- the three corner squares ---------------------------------------------------------------

    /** A corner square seen in the picture: its centre, its module size, and how many scans saw it. */
    private static final class Spot {
        float x, y, size;
        int seen = 1;

        Spot(float x, float y, float size) {
            this.x = x;
            this.y = y;
            this.size = size;
        }
    }

    private static String find(boolean[] d, int w, int h) {
        List<Spot> spots = findSpots(d, w, h);
        if (spots.size() < 3) return null;
        for (Spot[] t : bestTriples(spots)) {
            String s = decodeAt(d, w, h, t);
            if (s != null) return s;
        }
        return null;
    }

    /** Rows cross a corner square as dark, light, dark, light, dark in the ratio 1:1:3:1:1. */
    private static List<Spot> findSpots(boolean[] d, int w, int h) {
        List<Spot> spots = new ArrayList<>();
        int step = Math.max(1, h / 360);
        int[] c = new int[5];
        for (int y = step / 2; y < h; y += step) {
            Arrays.fill(c, 0);
            int state = 0;
            for (int x = 0; x < w; x++) {
                if (d[y * w + x]) {
                    if ((state & 1) == 1) state++;
                    c[state]++;
                } else if ((state & 1) == 1) {
                    c[state]++;
                } else if (state == 4) {
                    if (crossRatio(c, 2f)) found(d, w, h, c, y, x, spots);
                    c[0] = c[2];
                    c[1] = c[3];
                    c[2] = c[4];
                    c[3] = 1;
                    c[4] = 0;
                    state = 3;
                } else {
                    c[++state]++;
                }
            }
            if (state == 4 && crossRatio(c, 2f)) found(d, w, h, c, y, w, spots);
        }
        return spots;
    }

    private static boolean crossRatio(int[] c, float slack) {
        int total = 0;
        for (int v : c) {
            if (v == 0) return false;
            total += v;
        }
        if (total < 7) return false;
        float m = total / 7f, dev = m / slack;
        return Math.abs(m - c[0]) < dev && Math.abs(m - c[1]) < dev && Math.abs(3 * m - c[2]) < 3 * dev
                && Math.abs(m - c[3]) < dev && Math.abs(m - c[4]) < dev;
    }

    private static float centreFromEnd(int[] c, int end) {
        return end - c[4] - c[3] - c[2] / 2f;
    }

    private static void found(boolean[] d, int w, int h, int[] c, int y, int xEnd, List<Spot> spots) {
        int total = c[0] + c[1] + c[2] + c[3] + c[4];
        float cx = centreFromEnd(c, xEnd);
        float cy = crossCheck(d, w, h, (int) cx, y, c[2], total, true);
        if (Float.isNaN(cy)) return;
        cx = crossCheck(d, w, h, (int) cy, (int) cx, c[2], total, false);
        if (Float.isNaN(cx) || !diagonal(d, w, h, (int) cx, (int) cy)) return;
        float size = total / 7f;
        for (Spot s : spots) {
            if (Math.abs(cx - s.x) <= size && Math.abs(cy - s.y) <= size
                    && (Math.abs(size - s.size) <= 1f || Math.abs(size - s.size) <= s.size)) {
                s.x = (s.seen * s.x + cx) / (s.seen + 1);
                s.y = (s.seen * s.y + cy) / (s.seen + 1);
                s.size = (s.seen * s.size + size) / (s.seen + 1);
                s.seen++;
                return;
            }
        }
        spots.add(new Spot(cx, cy, size));
    }

    /** Checks the 1:1:3:1:1 runs across (vertical) or along (not vertical) a line; the centre, or NaN. */
    private static float crossCheck(boolean[] d, int w, int h, int fixed, int start, int max, int total, boolean vertical) {
        int len = vertical ? h : w;
        int[] c = new int[5];
        int i = start;
        while (i >= 0 && px(d, w, fixed, i, vertical)) {
            c[2]++;
            i--;
        }
        if (i < 0) return Float.NaN;
        while (i >= 0 && !px(d, w, fixed, i, vertical) && c[1] <= max) {
            c[1]++;
            i--;
        }
        if (i < 0 || c[1] > max) return Float.NaN;
        while (i >= 0 && px(d, w, fixed, i, vertical) && c[0] <= max) {
            c[0]++;
            i--;
        }
        if (c[0] > max) return Float.NaN;
        i = start + 1;
        while (i < len && px(d, w, fixed, i, vertical)) {
            c[2]++;
            i++;
        }
        if (i == len) return Float.NaN;
        while (i < len && !px(d, w, fixed, i, vertical) && c[3] < max) {
            c[3]++;
            i++;
        }
        if (i == len || c[3] >= max) return Float.NaN;
        while (i < len && px(d, w, fixed, i, vertical) && c[4] < max) {
            c[4]++;
            i++;
        }
        if (c[4] >= max) return Float.NaN;
        int t = c[0] + c[1] + c[2] + c[3] + c[4];
        if (5 * Math.abs(t - total) >= 2 * total) return Float.NaN;
        return crossRatio(c, 2f) ? centreFromEnd(c, i) : Float.NaN;
    }

    /** The pixel at `fixed` across and `i` along: (x=fixed, y=i) when vertical, else (x=i, y=fixed). */
    private static boolean px(boolean[] d, int w, int fixed, int i, boolean vertical) {
        return vertical ? d[i * w + fixed] : d[fixed * w + i];
    }

    private static boolean diagonal(boolean[] d, int w, int h, int cx, int cy) {
        int[] c = new int[5];
        int i = 0;
        while (cy >= i && cx >= i && d[(cy - i) * w + cx - i]) {
            c[2]++;
            i++;
        }
        if (c[2] == 0) return false;
        while (cy >= i && cx >= i && !d[(cy - i) * w + cx - i]) {
            c[1]++;
            i++;
        }
        if (c[1] == 0) return false;
        while (cy >= i && cx >= i && d[(cy - i) * w + cx - i]) {
            c[0]++;
            i++;
        }
        if (c[0] == 0) return false;
        i = 1;
        while (cy + i < h && cx + i < w && d[(cy + i) * w + cx + i]) {
            c[2]++;
            i++;
        }
        while (cy + i < h && cx + i < w && !d[(cy + i) * w + cx + i]) {
            c[3]++;
            i++;
        }
        if (c[3] == 0) return false;
        while (cy + i < h && cx + i < w && d[(cy + i) * w + cx + i]) {
            c[4]++;
            i++;
        }
        if (c[4] == 0) return false;
        return crossRatio(c, 1.333f);
    }

    /** Three squares that could be one code's corners: similar sizes, at a near right angle. Best first. */
    private static List<Spot[]> bestTriples(List<Spot> all) {
        List<Spot> s = new ArrayList<>(all);
        Collections.sort(s, new Comparator<Spot>() {
            public int compare(Spot a, Spot b) {
                return b.seen - a.seen;
            }
        });
        if (s.size() > 12) s = s.subList(0, 12);
        final List<Spot[]> out = new ArrayList<>();
        final List<Float> score = new ArrayList<>();
        for (int i = 0; i < s.size(); i++) {
            for (int j = i + 1; j < s.size(); j++) {
                for (int k = j + 1; k < s.size(); k++) {
                    Spot a = s.get(i), b = s.get(j), c = s.get(k);
                    float big = Math.max(a.size, Math.max(b.size, c.size)), small = Math.min(a.size, Math.min(b.size, c.size));
                    if (big > small * 1.6f) continue;
                    float[] sq = {d2(a, b), d2(b, c), d2(a, c)};
                    Arrays.sort(sq);
                    if (sq[1] > sq[0] * 2.6f) continue;                       // the two short sides: about equal
                    float right = sq[2] / (sq[0] + sq[1]);
                    if (right < 0.6f || right > 1.6f) continue;               // the long side: the diagonal
                    float side = (float) Math.sqrt(sq[0]) / big;
                    if (side < 10 || side > 200) continue;                    // 14 to 170 modules apart
                    float sc = Math.abs(right - 1) + (sq[1] / sq[0] - 1) + (big / small - 1);
                    int at = 0;
                    while (at < score.size() && score.get(at) <= sc) at++;
                    out.add(at, new Spot[] {a, b, c});
                    score.add(at, sc);
                }
            }
        }
        return out.size() > 6 ? out.subList(0, 6) : out;
    }

    private static float d2(Spot a, Spot b) {
        float dx = a.x - b.x, dy = a.y - b.y;
        return dx * dx + dy * dy;
    }

    private static float dist(Spot a, Spot b) {
        return (float) Math.sqrt(d2(a, b));
    }

    // -- the grid ----------------------------------------------------------------------------------

    private static String decodeAt(boolean[] d, int w, int h, Spot[] t) {
        // The corner opposite the long side is top left. Which of the others is top right depends on
        // whether the code is mirrored, and codes aren't.
        float ab = d2(t[0], t[1]), bc = d2(t[1], t[2]), ac = d2(t[0], t[2]);
        Spot a, b, c;
        if (bc >= ab && bc >= ac) {
            b = t[0];
            a = t[1];
            c = t[2];
        } else if (ac >= bc && ac >= ab) {
            b = t[1];
            a = t[0];
            c = t[2];
        } else {
            b = t[2];
            a = t[0];
            c = t[1];
        }
        if ((c.x - b.x) * (a.y - b.y) - (c.y - b.y) * (a.x - b.x) < 0) {
            Spot x = a;
            a = c;
            c = x;
        }
        Spot bl = a, tl = b, tr = c;
        float ms = (moduleSizeAlong(d, w, h, tl, tr) + moduleSizeAlong(d, w, h, tl, bl)) / 2f;
        if (!(ms >= 1f)) ms = (tl.size + tr.size + bl.size) / 3f;
        float est = (dist(tl, tr) + dist(tl, bl)) / 2f / ms + 7f;
        int v0 = Math.round((est - 17f) / 4f);

        // The corners of the squares' dark rings show how the code is tilted; centres alone can't.
        double ux = tr.x - tl.x, uy = tr.y - tl.y, vx = bl.x - tl.x, vy = bl.y - tl.y;
        double lu = Math.hypot(ux, uy), lv = Math.hypot(vx, vy);
        ux /= lu;
        uy /= lu;
        vx /= lv;
        vy /= lv;
        Corners k = new Corners(tl, tr, bl);
        k.tl = ringCorners(d, w, h, tl, ms, ux, uy, vx, vy);
        k.tr = ringCorners(d, w, h, tr, ms, ux, uy, vx, vy);
        k.bl = ringCorners(d, w, h, bl, ms, ux, uy, vx, vy);

        // Big codes say their size next to two corner squares. Those blocks sit at fixed spots beside the
        // squares, so they read right even through a map made with a slightly wrong size.
        if (v0 >= 6) {
            int guess = Math.min(Math.max(v0, 7), 40);
            double[] m = fit(k.points(17 + 4 * guess));
            boolean[] g = m == null ? null : grid(d, w, h, m, 17 + 4 * guess);
            int real = g == null ? 0 : versionBits(g, 17 + 4 * guess);
            if (real > 0) {
                String s = readVersion(d, w, h, k, real, false);
                if (s != null) return s;
            }
        }
        // Sizes near the estimate, the one whose timing lines (dark, light, dark...) fit best first.
        List<double[]> tries = new ArrayList<>();
        for (int v = v0 - 2; v <= v0 + 2; v++) {
            if (v < 1 || v > 40) continue;
            double[] m = fit(k.points(17 + 4 * v));
            if (m != null) tries.add(new double[] {timing(d, w, h, m, 17 + 4 * v), v});
        }
        Collections.sort(tries, new Comparator<double[]>() {
            public int compare(double[] a, double[] b) {
                return Double.compare(b[0], a[0]);
            }
        });
        for (int i = 0; i < tries.size() && i < 3; i++) {
            if (tries.get(i)[0] < 0.6) break;
            String s = readVersion(d, w, h, k, (int) tries.get(i)[1], true);
            if (s != null) return s;
        }
        return null;
    }

    private static String readVersion(boolean[] d, int w, int h, Corners k, int v, boolean checkVersion) {
        int dim = 17 + 4 * v;
        List<double[]> pts = k.points(dim);
        double[] m = fit(pts);
        if (m == null) return null;
        if (v >= 7 && checkVersion) {
            boolean[] g = grid(d, w, h, m, dim);
            int real = g == null ? 0 : versionBits(g, dim);
            if (real > 0 && real != v) return readVersion(d, w, h, k, real, false);
        }
        if (v >= 2) m = alignments(d, w, h, pts, m, v);
        boolean[] g = grid(d, w, h, m, dim);
        return g == null ? null : decodeGrid(g, dim, v);
    }

    /** What is known about where the grid is: the squares' centres and, where they could be traced, ring corners. */
    private static final class Corners {
        final Spot c0, c1, c2;
        double[] tl, tr, bl;

        Corners(Spot tl, Spot tr, Spot bl) {
            c0 = tl;
            c1 = tr;
            c2 = bl;
        }

        /** Pairs {grid u, grid v, picture x, picture y}; the last one is a guess (null if none needed). */
        List<double[]> points(int dim) {
            List<double[]> p = new ArrayList<>();
            p.add(new double[] {3.5, 3.5, c0.x, c0.y});
            p.add(new double[] {dim - 3.5, 3.5, c1.x, c1.y});
            p.add(new double[] {3.5, dim - 3.5, c2.x, c2.y});
            corners(p, tl, 0, 0);
            corners(p, tr, dim - 7, 0);
            corners(p, bl, 0, dim - 7);
            if (p.size() < 5) {
                // No ring could be traced: guess the fourth corner as if the code were seen face on.
                p.add(new double[] {dim - 3.5, dim - 3.5, c1.x - c0.x + c2.x, c1.y - c0.y + c2.y, 1});
            }
            return p;
        }

        private static void corners(List<double[]> p, double[] c, int u, int v) {
            if (c == null) return;
            p.add(new double[] {u, v, c[0], c[1]});
            p.add(new double[] {u + 7, v, c[2], c[3]});
            p.add(new double[] {u + 7, v + 7, c[4], c[5]});
            p.add(new double[] {u, v + 7, c[6], c[7]});
        }
    }

    /** The outer corners of a corner square's dark ring, in grid order (top left, top right, bottom right,
     *  bottom left), or null if the ring touches other dark pixels and can't be traced. */
    private static double[] ringCorners(boolean[] d, int w, int h, Spot s, float ms, double ux, double uy, double vx, double vy) {
        int x = (int) s.x, y = (int) s.y;
        if (x < 0 || y < 0 || x >= w || y >= h || !d[y * w + x]) return null;
        // Walk out: centre (dark), gap (light), ring (dark).
        int state = 0, steps = (int) (6 * s.size) + 2;
        while (state < 2 && steps-- > 0) {
            x++;
            if (x >= w) return null;
            if (d[y * w + x] == (state == 1)) state++;
        }
        if (state < 2) return null;
        float limit = 6f * Math.max(ms, s.size);
        int maxArea = (int) (60 * limit * limit / 36) + 64;
        int[] stack = new int[maxArea + 8];
        java.util.BitSet seen = new java.util.BitSet();
        int sp = 0, area = 0;
        stack[sp++] = y * w + x;
        seen.set(y * w + x);
        double[] best = {-1e18, -1e18, -1e18, -1e18};
        int[] at = new int[4];
        while (sp > 0) {
            int p = stack[--sp];
            int px = p % w, py = p / w;
            if (++area > maxArea || Math.abs(px - s.x) > limit || Math.abs(py - s.y) > limit) return null;
            double a = (px + 0.5 - s.x) * ux + (py + 0.5 - s.y) * uy, b = (px + 0.5 - s.x) * vx + (py + 0.5 - s.y) * vy;
            double[] score = {-a - b, a - b, a + b, -a + b};
            for (int i = 0; i < 4; i++) {
                if (score[i] > best[i]) {
                    best[i] = score[i];
                    at[i] = p;
                }
            }
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = px + dx, ny = py + dy;
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                    int q = ny * w + nx;
                    if (!d[q] || seen.get(q)) continue;
                    seen.set(q);
                    if (sp >= stack.length) return null;
                    stack[sp++] = q;
                }
            }
        }
        if (area < 12 * ms * ms) return null;                   // too small for a ring
        double[] out = new double[8];
        double[][] dir = {{-ux - vx, -uy - vy}, {ux - vx, uy - vy}, {ux + vx, uy + vy}, {-ux + vx, -uy + vy}};
        for (int i = 0; i < 4; i++) {
            double l = Math.hypot(dir[i][0], dir[i][1]);
            out[2 * i] = at[i] % w + 0.5 + 0.5 * dir[i][0] / l;    // the pixel's outer corner, not its middle
            out[2 * i + 1] = at[i] / w + 0.5 + 0.5 * dir[i][1] / l;
        }
        return out;
    }

    /** How many timing modules (row and column 6, alternating) read right through this map: 0 to 1. */
    private static double timing(boolean[] d, int w, int h, double[] m, int dim) {
        int ok = 0, n = 0;
        for (int i = 8; i < dim - 8; i++) {
            boolean want = (i & 1) == 0;
            int a = at(d, w, h, m, i + 0.5, 6.5), b = at(d, w, h, m, 6.5, i + 0.5);
            if (a == (want ? 1 : 0)) ok++;
            if (b == (want ? 1 : 0)) ok++;
            n += 2;
        }
        return n == 0 ? 0 : ok / (double) n;
    }

    /** 1 dark, 0 light, -1 outside the picture. */
    private static int at(boolean[] d, int w, int h, double[] m, double u, double v) {
        double z = m[6] * u + m[7] * v + 1;
        double x = (m[0] * u + m[1] * v + m[2]) / z, y = (m[3] * u + m[4] * v + m[5]) / z;
        if (!(x >= 0 && y >= 0 && x < w && y < h)) return -1;
        return d[(int) y * w + (int) x] ? 1 : 0;
    }

    private static boolean[] grid(boolean[] d, int w, int h, double[] m, int dim) {
        boolean[] g = new boolean[dim * dim];
        int outside = 0;
        for (int r = 0; r < dim; r++) {
            for (int c = 0; c < dim; c++) {
                int v = at(d, w, h, m, c + 0.5, r + 0.5);
                if (v < 0 && ++outside > dim) return null;
                g[r * dim + c] = v == 1;
            }
        }
        return g;
    }

    /** Finds the small alignment squares one by one, nearest the corners first, and refits the map with
     *  each, so codes seen at an angle and bent pictures still line up. */
    private static double[] alignments(boolean[] d, int w, int h, List<double[]> pts, double[] m, int v) {
        int[] at = ALIGN[v - 1];
        final int dim = 17 + 4 * v;
        List<int[]> todo = new ArrayList<>();
        for (int i = 0; i < at.length; i++) {
            for (int j = 0; j < at.length; j++) {
                if (i == 0 && (j == 0 || j == at.length - 1) || i == at.length - 1 && j == 0) continue;
                todo.add(new int[] {at[j], at[i]});
            }
        }
        Collections.sort(todo, new Comparator<int[]>() {
            int far(int[] p) {
                return Math.min(Math.max(p[0], p[1]), Math.min(Math.max(dim - p[0], p[1]), Math.max(p[0], dim - p[1])));
            }

            public int compare(int[] a, int[] b) {
                return far(a) - far(b);
            }
        });
        List<double[]> fitted = new ArrayList<>(pts);
        for (int[] c : todo) {
            double[] p = alignmentNear(d, w, h, m, c[0] + 0.5, c[1] + 0.5);
            if (p == null) continue;
            for (int i = fitted.size() - 1; i >= 0; i--) {
                if (fitted.get(i).length > 4) fitted.remove(i);      // a real point now: drop the guess
            }
            fitted.add(new double[] {c[0] + 0.5, c[1] + 0.5, p[0], p[1]});
            double[] better = fit(fitted);
            if (better != null) m = better;
        }
        return m;
    }

    /** Looks around where the map puts an alignment square (dark ring, light ring, dark centre) and
     *  returns its centre, or null if nothing there looks like one. */
    private static double[] alignmentNear(boolean[] d, int w, int h, double[] m, double u, double v) {
        int best = -1;
        double sx = 0, sy = 0;
        int count = 0;
        for (double s = -3; s <= 3; s += 0.25) {
            for (double t = -3; t <= 3; t += 0.25) {
                int score = 0;
                for (int j = -2; j <= 2; j++) {
                    for (int i = -2; i <= 2; i++) {
                        int want = Math.max(Math.abs(i), Math.abs(j)) == 1 ? 0 : 1;
                        if (at(d, w, h, m, u + s + i, v + t + j) == want) score++;
                    }
                }
                if (score > best) {
                    best = score;
                    sx = sy = 0;
                    count = 0;
                }
                if (score == best) {
                    sx += s;
                    sy += t;
                    count++;
                }
            }
        }
        if (best < 23) return null;
        double gu = u + sx / count, gv = v + sy / count, z = m[6] * gu + m[7] * gv + 1;
        return new double[] {(m[0] * gu + m[1] * gv + m[2]) / z, (m[3] * gu + m[4] * gv + m[5]) / z};
    }

    /** ZXing's trick: from a square's centre toward another, centre to the edge of the outer ring is 3.5 modules. */
    private static float moduleSizeAlong(boolean[] d, int w, int h, Spot p, Spot q) {
        float a = runBothWays(d, w, h, (int) p.x, (int) p.y, (int) q.x, (int) q.y);
        float b = runBothWays(d, w, h, (int) q.x, (int) q.y, (int) p.x, (int) p.y);
        if (Float.isNaN(a)) return b / 7f;
        if (Float.isNaN(b)) return a / 7f;
        return (a + b) / 14f;
    }

    private static float runBothWays(boolean[] d, int w, int h, int fx, int fy, int tx, int ty) {
        float r = run(d, w, fx, fy, tx, ty);
        float scale = 1f;
        int ox = fx - (tx - fx);
        if (ox < 0) {
            scale = fx / (float) (fx - ox);
            ox = 0;
        } else if (ox >= w) {
            scale = (w - 1 - fx) / (float) (ox - fx);
            ox = w - 1;
        }
        int oy = (int) (fy - (ty - fy) * scale);
        scale = 1f;
        if (oy < 0) {
            scale = fy / (float) (fy - oy);
            oy = 0;
        } else if (oy >= h) {
            scale = (h - 1 - fy) / (float) (oy - fy);
            oy = h - 1;
        }
        ox = (int) (fx + (ox - fx) * scale);
        return r + run(d, w, fx, fy, ox, oy) - 1f;
    }

    /** Distance from (fx, fy) toward (tx, ty) through dark, light, dark, to the next light pixel. */
    private static float run(boolean[] d, int w, int fx, int fy, int tx, int ty) {
        boolean steep = Math.abs(ty - fy) > Math.abs(tx - fx);
        if (steep) {
            int t = fx;
            fx = fy;
            fy = t;
            t = tx;
            tx = ty;
            ty = t;
        }
        int dx = Math.abs(tx - fx), dy = Math.abs(ty - fy);
        int err = -dx / 2, xs = fx < tx ? 1 : -1, ys = fy < ty ? 1 : -1;
        int state = 0, end = tx + xs;
        for (int x = fx, y = fy; x != end; x += xs) {
            int rx = steep ? y : x, ry = steep ? x : y;
            if ((state == 1) == d[ry * w + rx]) {
                if (state == 2) return (float) Math.hypot(x - fx, y - fy);
                state++;
            }
            err += dy;
            if (err > 0) {
                if (y == ty) break;
                y += ys;
                err -= dx;
            }
        }
        if (state == 2) return (float) Math.hypot(tx + xs - fx, ty - fy);
        return Float.NaN;
    }

    /** The perspective map from grid (u, v) to picture (x, y) that best fits the pairs {u, v, x, y, ...}:
     *  x = (m0 u + m1 v + m2) / (m6 u + m7 v + 1), y likewise with m3 m4 m5. Least squares. */
    private static double[] fit(List<double[]> pts) {
        int n = pts.size();
        if (n < 4) return null;
        // Centre and scale both sides first, so the numbers stay well behaved.
        double mu = 0, mv = 0, mx = 0, my = 0;
        for (double[] p : pts) {
            mu += p[0];
            mv += p[1];
            mx += p[2];
            my += p[3];
        }
        mu /= n;
        mv /= n;
        mx /= n;
        my /= n;
        double su = 0, sx = 0;
        for (double[] p : pts) {
            su += Math.hypot(p[0] - mu, p[1] - mv);
            sx += Math.hypot(p[2] - mx, p[3] - my);
        }
        if (su == 0 || sx == 0) return null;
        su = Math.sqrt(2) * n / su;
        sx = Math.sqrt(2) * n / sx;
        double[][] a = new double[8][9];
        for (double[] p : pts) {
            double u = (p[0] - mu) * su, v = (p[1] - mv) * su, x = (p[2] - mx) * sx, y = (p[3] - my) * sx;
            double[][] rows = {{u, v, 1, 0, 0, 0, -u * x, -v * x, x}, {0, 0, 0, u, v, 1, -u * y, -v * y, y}};
            for (double[] r : rows) {
                for (int i = 0; i < 8; i++) {
                    for (int j = 0; j < 9; j++) a[i][j] += r[i] * r[j];
                }
            }
        }
        for (int c = 0; c < 8; c++) {
            int p = c;
            for (int r = c + 1; r < 8; r++) {
                if (Math.abs(a[r][c]) > Math.abs(a[p][c])) p = r;
            }
            if (Math.abs(a[p][c]) < 1e-12) return null;
            double[] t = a[c];
            a[c] = a[p];
            a[p] = t;
            for (int r = 0; r < 8; r++) {
                if (r == c) continue;
                double f = a[r][c] / a[c][c];
                for (int k = c; k < 9; k++) a[r][k] -= f * a[c][k];
            }
        }
        double[] q = new double[9];
        for (int i = 0; i < 8; i++) q[i] = a[i][8] / a[i][i];
        q[8] = 1;
        // Undo the scaling: M = S_x^-1 * Q * S_u, with S = [[s, 0, -s m], [0, s, -s m], [0, 0, 1]].
        double[] su3 = {su, 0, -su * mu, 0, su, -su * mv, 0, 0, 1};
        double[] sxi = {1 / sx, 0, mx, 0, 1 / sx, my, 0, 0, 1};
        double[] r = mul3(sxi, mul3(q, su3));
        if (Math.abs(r[8]) < 1e-12) return null;
        double[] m = new double[8];
        for (int i = 0; i < 8; i++) m[i] = r[i] / r[8];
        return m;
    }

    private static double[] mul3(double[] a, double[] b) {
        double[] c = new double[9];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                for (int k = 0; k < 3; k++) c[3 * i + j] += a[3 * i + k] * b[3 * k + j];
            }
        }
        return c;
    }
    // -- the bits ------------------------------------------------------------------------------------

    private static boolean bit(boolean[] g, int dim, int x, int y) {
        return g[y * dim + x];
    }

    private static int bch(int data, int dataBits, int gen, int genBits) {
        int r = data << (genBits - 1);
        for (int i = dataBits + genBits - 2; i >= genBits - 1; i--) {
            if ((r >> i & 1) != 0) r ^= gen << (i - genBits + 1);
        }
        return data << (genBits - 1) | r;
    }

    /** The version in the two version blocks of a big code, or 0 if neither reads. */
    private static int versionBits(boolean[] g, int dim) {
        int a = 0, b = 0;
        for (int y = 5; y >= 0; y--) {
            for (int x = dim - 9; x >= dim - 11; x--) a = a << 1 | (bit(g, dim, x, y) ? 1 : 0);
        }
        for (int x = 5; x >= 0; x--) {
            for (int y = dim - 9; y >= dim - 11; y--) b = b << 1 | (bit(g, dim, x, y) ? 1 : 0);
        }
        int best = 0, bestDiff = 4;
        for (int v = 7; v <= 40; v++) {
            int code = bch(v, 6, 0x1F25, 13);
            int diff = Math.min(Integer.bitCount(code ^ a), Integer.bitCount(code ^ b));
            if (diff < bestDiff) {
                bestDiff = diff;
                best = v;
            }
        }
        return best;
    }

    private static String decodeGrid(boolean[] g, int dim, int v) {
        // Format: error correction level and mask, twice, next to the corner squares.
        int f1 = 0, f2 = 0;
        for (int x = 0; x < 6; x++) f1 = f1 << 1 | (bit(g, dim, x, 8) ? 1 : 0);
        f1 = f1 << 1 | (bit(g, dim, 7, 8) ? 1 : 0);
        f1 = f1 << 1 | (bit(g, dim, 8, 8) ? 1 : 0);
        f1 = f1 << 1 | (bit(g, dim, 8, 7) ? 1 : 0);
        for (int y = 5; y >= 0; y--) f1 = f1 << 1 | (bit(g, dim, 8, y) ? 1 : 0);
        for (int y = dim - 1; y >= dim - 7; y--) f2 = f2 << 1 | (bit(g, dim, 8, y) ? 1 : 0);
        for (int x = dim - 8; x < dim; x++) f2 = f2 << 1 | (bit(g, dim, x, 8) ? 1 : 0);
        int format = -1, bestDiff = 4;
        for (int unmasked = 0; unmasked < 2 && format < 0; unmasked++) {
            int extra = unmasked == 0 ? 0 : 0x5412;          // some makers forget to mask it
            for (int f = 0; f < 32; f++) {
                int code = bch(f, 5, 0x537, 11) ^ 0x5412;
                int diff = Math.min(Integer.bitCount(code ^ f1 ^ extra), Integer.bitCount(code ^ f2 ^ extra));
                if (diff < bestDiff) {
                    bestDiff = diff;
                    format = f;
                }
            }
        }
        if (format < 0) return null;
        int level = format >> 3, mask = format & 7;

        boolean[] fn = functionModules(dim, v);
        for (int r = 0; r < dim; r++) {
            for (int c = 0; c < dim; c++) {
                if (masked(mask, r, c)) g[r * dim + c] = !g[r * dim + c];
            }
        }
        int[] spec = BLOCKS[v - 1][level];
        int ec = spec[0], n1 = spec[1], d1 = spec[2], n2 = spec[3], d2 = spec[4];
        int total = n1 * (d1 + ec) + n2 * (d2 + ec);
        int[] raw = new int[total];
        int at = 0, cur = 0, nbits = 0;
        boolean up = true;
        for (int x = dim - 1; x > 0; x -= 2) {
            if (x == 6) x--;
            for (int k = 0; k < dim; k++) {
                int y = up ? dim - 1 - k : k;
                for (int col = 0; col < 2; col++) {
                    if (fn[y * dim + x - col]) continue;
                    cur = cur << 1 | (g[y * dim + x - col] ? 1 : 0);
                    if (++nbits == 8) {
                        if (at < total) raw[at++] = cur;
                        cur = 0;
                        nbits = 0;
                    }
                }
            }
            up = !up;
        }
        if (at != total) return null;

        // Codewords are dealt to the blocks in turn; the longer blocks have one more data byte.
        int nb = n1 + n2;
        int[][] blocks = new int[nb][];
        for (int i = 0; i < nb; i++) blocks[i] = new int[(i < n1 ? d1 : d2) + ec];
        int p = 0;
        for (int i = 0; i < d1; i++) {
            for (int b = 0; b < nb; b++) blocks[b][i] = raw[p++];
        }
        for (int b = n1; b < nb; b++) blocks[b][d1] = raw[p++];
        for (int i = 0; i < ec; i++) {
            for (int b = 0; b < nb; b++) blocks[b][(b < n1 ? d1 : d2) + i] = raw[p++];
        }
        int dataLen = n1 * d1 + n2 * d2;
        byte[] data = new byte[dataLen];
        int q = 0;
        for (int b = 0; b < nb; b++) {
            if (!correct(blocks[b], ec)) return null;
            int len = b < n1 ? d1 : d2;
            for (int i = 0; i < len; i++) data[q++] = (byte) blocks[b][i];
        }
        return parse(data, v);
    }

    private static boolean masked(int mask, int i, int j) {
        switch (mask) {
            case 0: return ((i + j) & 1) == 0;
            case 1: return (i & 1) == 0;
            case 2: return j % 3 == 0;
            case 3: return (i + j) % 3 == 0;
            case 4: return ((i / 2 + j / 3) & 1) == 0;
            case 5: return i * j % 6 == 0;
            case 6: return i * j % 6 < 3;
            default: return ((i + j + i * j % 3) & 1) == 0;
        }
    }

    /** Modules that aren't data: corner squares, timing lines, alignment squares, format and version. */
    private static boolean[] functionModules(int dim, int v) {
        boolean[] f = new boolean[dim * dim];
        region(f, dim, 0, 0, 9, 9);
        region(f, dim, dim - 8, 0, 8, 9);
        region(f, dim, 0, dim - 8, 9, 8);
        int[] at = ALIGN[v - 1];
        for (int i = 0; i < at.length; i++) {
            for (int j = 0; j < at.length; j++) {
                if (i == 0 && (j == 0 || j == at.length - 1) || i == at.length - 1 && j == 0) continue;
                region(f, dim, at[j] - 2, at[i] - 2, 5, 5);
            }
        }
        region(f, dim, 6, 9, 1, dim - 17);
        region(f, dim, 9, 6, dim - 17, 1);
        if (v >= 7) {
            region(f, dim, dim - 11, 0, 3, 6);
            region(f, dim, 0, dim - 11, 6, 3);
        }
        return f;
    }

    private static void region(boolean[] f, int dim, int left, int top, int width, int height) {
        for (int y = top; y < top + height; y++) {
            for (int x = left; x < left + width; x++) f[y * dim + x] = true;
        }
    }

    // -- the message ---------------------------------------------------------------------------------

    private static final String ALNUM = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:";

    private static String parse(byte[] data, int v) {
        int size = v <= 9 ? 0 : v <= 26 ? 1 : 2;
        int[] pos = {0};
        StringBuilder out = new StringBuilder();
        Charset eci = null;
        while (left(data, pos) >= 4) {
            int mode = bits(data, pos, 4);
            if (mode == 0) break;
            if (mode == 7) {                                   // ECI: what the bytes after it are in
                int b = bits(data, pos, 8), n;
                if ((b & 0x80) == 0) n = b;
                else if ((b & 0xC0) == 0x80) n = (b & 0x3F) << 8 | bits(data, pos, 8);
                else n = (b & 0x1F) << 16 | bits(data, pos, 16);
                eci = n == 26 ? Charset.forName("UTF-8") : n == 3 || n == 1 ? Charset.forName("ISO-8859-1") : eci;
                continue;
            }
            if (mode == 3) {                                   // part of a series: skip the header
                bits(data, pos, 16);
                continue;
            }
            if (mode == 5 || mode == 9) {                      // FNC1 marks
                if (mode == 9) bits(data, pos, 8);
                continue;
            }
            if (mode == 1) {
                int n = bits(data, pos, new int[] {10, 12, 14}[size]);
                while (n >= 3) {
                    int x = bits(data, pos, 10);
                    if (x < 0 || x > 999) return null;
                    out.append(String.format(java.util.Locale.ROOT, "%03d", x));
                    n -= 3;
                }
                if (n == 2) {
                    int x = bits(data, pos, 7);
                    if (x < 0 || x > 99) return null;
                    out.append(String.format(java.util.Locale.ROOT, "%02d", x));
                } else if (n == 1) {
                    int x = bits(data, pos, 4);
                    if (x < 0 || x > 9) return null;
                    out.append(x);
                }
            } else if (mode == 2) {
                int n = bits(data, pos, new int[] {9, 11, 13}[size]);
                while (n >= 2) {
                    int x = bits(data, pos, 11);
                    if (x < 0 || x >= 45 * 45) return null;
                    out.append(ALNUM.charAt(x / 45)).append(ALNUM.charAt(x % 45));
                    n -= 2;
                }
                if (n == 1) {
                    int x = bits(data, pos, 6);
                    if (x < 0 || x >= 45) return null;
                    out.append(ALNUM.charAt(x));
                }
            } else if (mode == 4) {
                int n = bits(data, pos, new int[] {8, 16, 16}[size]);
                if (n < 0 || left(data, pos) < n * 8) return null;
                byte[] b = new byte[n];
                for (int i = 0; i < n; i++) b[i] = (byte) bits(data, pos, 8);
                out.append(text(b, eci));
            } else if (mode == 8) {
                int n = bits(data, pos, new int[] {8, 10, 12}[size]);
                if (n < 0 || left(data, pos) < n * 13) return null;
                byte[] b = new byte[2 * n];
                for (int i = 0; i < n; i++) {
                    int x = bits(data, pos, 13);
                    int a = x / 0xC0 << 8 | x % 0xC0;
                    a += a < 0x1F00 ? 0x8140 : 0xC140;
                    b[2 * i] = (byte) (a >> 8);
                    b[2 * i + 1] = (byte) a;
                }
                out.append(new String(b, Charset.forName("Shift_JIS")));
            } else {
                return null;
            }
        }
        return out.length() == 0 ? null : out.toString();
    }

    private static String text(byte[] b, Charset eci) {
        if (eci != null) return new String(b, eci);
        try {
            return Charset.forName("UTF-8").newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) {
            return new String(b, Charset.forName("ISO-8859-1"));
        }
    }

    private static int left(byte[] data, int[] pos) {
        return data.length * 8 - pos[0];
    }

    /** The next n bits, or -1 past the end. */
    private static int bits(byte[] data, int[] pos, int n) {
        if (n < 0 || left(data, pos) < n) {
            pos[0] = data.length * 8;
            return -1;
        }
        int r = 0;
        for (int i = 0; i < n; i++, pos[0]++) r = r << 1 | (data[pos[0] >> 3] >> (7 - (pos[0] & 7)) & 1);
        return r;
    }

    // -- Reed-Solomon repair over GF(256), as QR codes use it ------------------------------------------

    private static final int[] EXP = new int[512], LOG = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            EXP[i] = x;
            LOG[x] = i;
            x <<= 1;
            if (x >= 256) x ^= 0x11D;
        }
        for (int i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
    }

    private static int mul(int a, int b) {
        return a == 0 || b == 0 ? 0 : EXP[LOG[a] + LOG[b]];
    }

    private static int inv(int a) {
        return EXP[255 - LOG[a]];
    }

    // Polynomials: coefficients from the highest power down, no leading zeros (zero is {0}).
    private static int[] norm(int[] c) {
        int i = 0;
        while (i < c.length - 1 && c[i] == 0) i++;
        return i == 0 ? c : Arrays.copyOfRange(c, i, c.length);
    }

    private static int deg(int[] p) {
        return p.length - 1;
    }

    private static int coef(int[] p, int degree) {
        return p[p.length - 1 - degree];
    }

    private static int eval(int[] p, int a) {
        int r = 0;
        for (int c : p) r = mul(a, r) ^ c;
        return r;
    }

    private static int[] add(int[] a, int[] b) {
        int[] big = a.length >= b.length ? a : b, small = a.length >= b.length ? b : a;
        int[] s = big.clone();
        int off = big.length - small.length;
        for (int i = 0; i < small.length; i++) s[off + i] ^= small[i];
        return norm(s);
    }

    private static int[] times(int[] a, int[] b) {
        int[] p = new int[a.length + b.length - 1];
        for (int i = 0; i < a.length; i++) {
            for (int j = 0; j < b.length; j++) p[i + j] ^= mul(a[i], b[j]);
        }
        return norm(p);
    }

    private static int[] monomial(int degree, int c) {
        if (c == 0) return new int[] {0};
        int[] p = new int[degree + 1];
        p[0] = c;
        return p;
    }

    /** Fixes up to ec/2 wrong codewords in place; false if there are more. */
    static boolean correct(int[] r, int ec) {
        int[] synd = new int[ec];
        boolean clean = true;
        for (int i = 0; i < ec; i++) {
            synd[ec - 1 - i] = eval(r, EXP[i]);
            if (synd[ec - 1 - i] != 0) clean = false;
        }
        if (clean) return true;
        // Euclid's algorithm on x^ec and the syndromes gives the error locator and evaluator.
        int[] rLast = monomial(ec, 1), rr = norm(synd), tLast = {0}, t = {1};
        while (2 * deg(rr) >= ec) {
            int[] rLastLast = rLast, tLastLast = tLast;
            rLast = rr;
            tLast = t;
            if (rLast[0] == 0) return false;
            rr = rLastLast;
            int[] q = {0};
            int lead = inv(coef(rLast, deg(rLast)));
            while (deg(rr) >= deg(rLast) && rr[0] != 0) {
                int dd = deg(rr) - deg(rLast), s = mul(coef(rr, deg(rr)), lead);
                q = add(q, monomial(dd, s));
                rr = add(rr, times(rLast, monomial(dd, s)));
            }
            t = add(times(q, tLast), tLastLast);
            if (deg(rr) >= deg(rLast)) return false;
        }
        int z = coef(t, 0);
        if (z == 0) return false;
        int iz = inv(z);
        int[] sigma = times(t, new int[] {iz}), omega = times(rr, new int[] {iz});
        int n = deg(sigma);
        if (n == 0 || 2 * n > ec) return false;
        int[] loc = new int[n];
        int e = 0;
        for (int i = 1; i < 256 && e < n; i++) {
            if (eval(sigma, i) == 0) loc[e++] = inv(i);
        }
        if (e != n) return false;
        for (int i = 0; i < n; i++) {
            int xi = inv(loc[i]), den = 1;
            for (int j = 0; j < n; j++) {
                if (i != j) den = mul(den, mul(loc[j], xi) ^ 1);
            }
            if (den == 0) return false;
            int pos = r.length - 1 - LOG[loc[i]];
            if (pos < 0) return false;
            r[pos] ^= mul(eval(omega, xi), inv(den));
        }
        for (int i = 0; i < ec; i++) {
            if (eval(r, EXP[i]) != 0) return false;
        }
        return true;
    }

    // -- tables (from the QR standard, via segno) --------------------------------------------------------

    // [version-1][format EC bits] = {EC codewords per block, blocks, data each, blocks, data each}
    private static final int[][][] BLOCKS = {
        {{10, 1, 16, 0, 0}, {7, 1, 19, 0, 0}, {17, 1, 9, 0, 0}, {13, 1, 13, 0, 0}},
        {{16, 1, 28, 0, 0}, {10, 1, 34, 0, 0}, {28, 1, 16, 0, 0}, {22, 1, 22, 0, 0}},
        {{26, 1, 44, 0, 0}, {15, 1, 55, 0, 0}, {22, 2, 13, 0, 0}, {18, 2, 17, 0, 0}},
        {{18, 2, 32, 0, 0}, {20, 1, 80, 0, 0}, {16, 4, 9, 0, 0}, {26, 2, 24, 0, 0}},
        {{24, 2, 43, 0, 0}, {26, 1, 108, 0, 0}, {22, 2, 11, 2, 12}, {18, 2, 15, 2, 16}},
        {{16, 4, 27, 0, 0}, {18, 2, 68, 0, 0}, {28, 4, 15, 0, 0}, {24, 4, 19, 0, 0}},
        {{18, 4, 31, 0, 0}, {20, 2, 78, 0, 0}, {26, 4, 13, 1, 14}, {18, 2, 14, 4, 15}},
        {{22, 2, 38, 2, 39}, {24, 2, 97, 0, 0}, {26, 4, 14, 2, 15}, {22, 4, 18, 2, 19}},
        {{22, 3, 36, 2, 37}, {30, 2, 116, 0, 0}, {24, 4, 12, 4, 13}, {20, 4, 16, 4, 17}},
        {{26, 4, 43, 1, 44}, {18, 2, 68, 2, 69}, {28, 6, 15, 2, 16}, {24, 6, 19, 2, 20}},
        {{30, 1, 50, 4, 51}, {20, 4, 81, 0, 0}, {24, 3, 12, 8, 13}, {28, 4, 22, 4, 23}},
        {{22, 6, 36, 2, 37}, {24, 2, 92, 2, 93}, {28, 7, 14, 4, 15}, {26, 4, 20, 6, 21}},
        {{22, 8, 37, 1, 38}, {26, 4, 107, 0, 0}, {22, 12, 11, 4, 12}, {24, 8, 20, 4, 21}},
        {{24, 4, 40, 5, 41}, {30, 3, 115, 1, 116}, {24, 11, 12, 5, 13}, {20, 11, 16, 5, 17}},
        {{24, 5, 41, 5, 42}, {22, 5, 87, 1, 88}, {24, 11, 12, 7, 13}, {30, 5, 24, 7, 25}},
        {{28, 7, 45, 3, 46}, {24, 5, 98, 1, 99}, {30, 3, 15, 13, 16}, {24, 15, 19, 2, 20}},
        {{28, 10, 46, 1, 47}, {28, 1, 107, 5, 108}, {28, 2, 14, 17, 15}, {28, 1, 22, 15, 23}},
        {{26, 9, 43, 4, 44}, {30, 5, 120, 1, 121}, {28, 2, 14, 19, 15}, {28, 17, 22, 1, 23}},
        {{26, 3, 44, 11, 45}, {28, 3, 113, 4, 114}, {26, 9, 13, 16, 14}, {26, 17, 21, 4, 22}},
        {{26, 3, 41, 13, 42}, {28, 3, 107, 5, 108}, {28, 15, 15, 10, 16}, {30, 15, 24, 5, 25}},
        {{26, 17, 42, 0, 0}, {28, 4, 116, 4, 117}, {30, 19, 16, 6, 17}, {28, 17, 22, 6, 23}},
        {{28, 17, 46, 0, 0}, {28, 2, 111, 7, 112}, {24, 34, 13, 0, 0}, {30, 7, 24, 16, 25}},
        {{28, 4, 47, 14, 48}, {30, 4, 121, 5, 122}, {30, 16, 15, 14, 16}, {30, 11, 24, 14, 25}},
        {{28, 6, 45, 14, 46}, {30, 6, 117, 4, 118}, {30, 30, 16, 2, 17}, {30, 11, 24, 16, 25}},
        {{28, 8, 47, 13, 48}, {26, 8, 106, 4, 107}, {30, 22, 15, 13, 16}, {30, 7, 24, 22, 25}},
        {{28, 19, 46, 4, 47}, {28, 10, 114, 2, 115}, {30, 33, 16, 4, 17}, {28, 28, 22, 6, 23}},
        {{28, 22, 45, 3, 46}, {30, 8, 122, 4, 123}, {30, 12, 15, 28, 16}, {30, 8, 23, 26, 24}},
        {{28, 3, 45, 23, 46}, {30, 3, 117, 10, 118}, {30, 11, 15, 31, 16}, {30, 4, 24, 31, 25}},
        {{28, 21, 45, 7, 46}, {30, 7, 116, 7, 117}, {30, 19, 15, 26, 16}, {30, 1, 23, 37, 24}},
        {{28, 19, 47, 10, 48}, {30, 5, 115, 10, 116}, {30, 23, 15, 25, 16}, {30, 15, 24, 25, 25}},
        {{28, 2, 46, 29, 47}, {30, 13, 115, 3, 116}, {30, 23, 15, 28, 16}, {30, 42, 24, 1, 25}},
        {{28, 10, 46, 23, 47}, {30, 17, 115, 0, 0}, {30, 19, 15, 35, 16}, {30, 10, 24, 35, 25}},
        {{28, 14, 46, 21, 47}, {30, 17, 115, 1, 116}, {30, 11, 15, 46, 16}, {30, 29, 24, 19, 25}},
        {{28, 14, 46, 23, 47}, {30, 13, 115, 6, 116}, {30, 59, 16, 1, 17}, {30, 44, 24, 7, 25}},
        {{28, 12, 47, 26, 48}, {30, 12, 121, 7, 122}, {30, 22, 15, 41, 16}, {30, 39, 24, 14, 25}},
        {{28, 6, 47, 34, 48}, {30, 6, 121, 14, 122}, {30, 2, 15, 64, 16}, {30, 46, 24, 10, 25}},
        {{28, 29, 46, 14, 47}, {30, 17, 122, 4, 123}, {30, 24, 15, 46, 16}, {30, 49, 24, 10, 25}},
        {{28, 13, 46, 32, 47}, {30, 4, 122, 18, 123}, {30, 42, 15, 32, 16}, {30, 48, 24, 14, 25}},
        {{28, 40, 47, 7, 48}, {30, 20, 117, 4, 118}, {30, 10, 15, 67, 16}, {30, 43, 24, 22, 25}},
        {{28, 18, 47, 31, 48}, {30, 19, 118, 6, 119}, {30, 20, 15, 61, 16}, {30, 34, 24, 34, 25}},
    };

    // [version-1] = alignment pattern centres
    private static final int[][] ALIGN = {
        {},
        {6, 18},
        {6, 22},
        {6, 26},
        {6, 30},
        {6, 34},
        {6, 22, 38},
        {6, 24, 42},
        {6, 26, 46},
        {6, 28, 50},
        {6, 30, 54},
        {6, 32, 58},
        {6, 34, 62},
        {6, 26, 46, 66},
        {6, 26, 48, 70},
        {6, 26, 50, 74},
        {6, 30, 54, 78},
        {6, 30, 56, 82},
        {6, 30, 58, 86},
        {6, 34, 62, 90},
        {6, 28, 50, 72, 94},
        {6, 26, 50, 74, 98},
        {6, 30, 54, 78, 102},
        {6, 28, 54, 80, 106},
        {6, 32, 58, 84, 110},
        {6, 30, 58, 86, 114},
        {6, 34, 62, 90, 118},
        {6, 26, 50, 74, 98, 122},
        {6, 30, 54, 78, 102, 126},
        {6, 26, 52, 78, 104, 130},
        {6, 30, 56, 82, 108, 134},
        {6, 34, 60, 86, 112, 138},
        {6, 30, 58, 86, 114, 142},
        {6, 34, 62, 90, 118, 146},
        {6, 30, 54, 78, 102, 126, 150},
        {6, 24, 50, 76, 102, 128, 154},
        {6, 28, 54, 80, 106, 132, 158},
        {6, 32, 58, 84, 110, 136, 162},
        {6, 26, 54, 82, 110, 138, 166},
        {6, 30, 58, 86, 114, 142, 170},
    };
}
