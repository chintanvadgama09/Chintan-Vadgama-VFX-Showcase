package com.chintanart.couch;

import java.util.ArrayList;
import java.util.List;

/**
 * FFmpeg on the PC writes H.264 the way video files store it: a setup record, then each piece of
 * a frame with its length in front. Android's decoder wants start codes (00 00 00 01) instead.
 */
final class H264 {
    private H264() {}

    static final byte[] START = {0, 0, 0, 1};

    /** The key picture's setup record: its SPS and PPS, each with a start code. Null if broken. */
    static List<byte[]> setup(byte[] b, int at, int len) {
        int end = at + len;
        if (len < 7 || b[at] != 1) return null;
        List<byte[]> out = new ArrayList<>(2);
        int p = at + 5;
        for (int kind = 0; kind < 2; kind++) {
            if (p >= end) return null;
            int n = b[p++] & (kind == 0 ? 0x1f : 0xff);
            for (int i = 0; i < n; i++) {
                if (p + 2 > end) return null;
                int size = (b[p] & 0xff) << 8 | (b[p + 1] & 0xff);
                p += 2;
                if (p + size > end) return null;
                byte[] unit = new byte[4 + size];
                System.arraycopy(START, 0, unit, 0, 4);
                System.arraycopy(b, p, unit, 4, size);
                if (i == 0) out.add(unit);
                p += size;
            }
        }
        return out.size() == 2 ? out : null;
    }

    /** Swaps the 4-byte lengths in b[from..end) for start codes, in place. False if they don't add up. */
    static boolean toStartCodes(byte[] b, int from, int end) {
        int p = from;
        while (p < end) {
            if (p + 4 > end) return false;
            int size = (b[p] & 0xff) << 24 | (b[p + 1] & 0xff) << 16 | (b[p + 2] & 0xff) << 8 | (b[p + 3] & 0xff);
            if (size <= 0 || p + 4 + size > end) return false;
            b[p] = 0;
            b[p + 1] = 0;
            b[p + 2] = 0;
            b[p + 3] = 1;
            p += 4 + size;
        }
        return true;
    }

    /** Width and height from an SPS (with its start code), or null. */
    static int[] size(byte[] sps) {
        try {
            Bits r = new Bits(unescape(sps, 5));
            int profile = r.u(8);
            r.u(16);                                    // constraints, level
            r.ue();                                     // id
            int chroma = 1;
            if (profile == 100 || profile == 110 || profile == 122 || profile == 244 || profile == 44
                    || profile == 83 || profile == 86 || profile == 118 || profile == 128 || profile == 138
                    || profile == 139 || profile == 134 || profile == 135) {
                chroma = r.ue();
                if (chroma == 3) r.u(1);
                r.ue();
                r.ue();
                r.u(1);
                if (r.u(1) == 1) {
                    for (int i = 0; i < (chroma != 3 ? 8 : 12); i++) {
                        if (r.u(1) == 1) skipScaling(r, i < 6 ? 16 : 64);
                    }
                }
            }
            r.ue();                                     // log2 max frame num
            int poc = r.ue();
            if (poc == 0) {
                r.ue();
            } else if (poc == 1) {
                r.u(1);
                r.se();
                r.se();
                int n = r.ue();
                for (int i = 0; i < n; i++) r.se();
            }
            r.ue();                                     // reference frames
            r.u(1);
            int w = (r.ue() + 1) * 16;
            int mapUnits = r.ue() + 1;
            int frameOnly = r.u(1);
            int h = mapUnits * 16 * (2 - frameOnly);
            if (frameOnly == 0) r.u(1);
            r.u(1);
            if (r.u(1) == 1) {
                int left = r.ue(), right = r.ue(), top = r.ue(), bottom = r.ue();
                int cx = chroma == 0 || chroma == 3 ? 1 : 2;
                int cy = (chroma == 1 ? 2 : 1) * (2 - frameOnly);
                w -= cx * (left + right);
                h -= cy * (top + bottom);
            }
            return w > 0 && h > 0 ? new int[]{w, h} : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void skipScaling(Bits r, int n) {
        int last = 8, next = 8;
        for (int j = 0; j < n; j++) {
            if (next != 0) next = (last + r.se() + 256) % 256;
            last = next == 0 ? last : next;
        }
    }

    /** Removes the 03 bytes H.264 puts after 00 00 so its data never looks like a start code. */
    private static byte[] unescape(byte[] b, int from) {
        byte[] out = new byte[b.length - from];
        int n = 0, zeros = 0;
        for (int i = from; i < b.length; i++) {
            if (zeros >= 2 && b[i] == 3) {
                zeros = 0;
                continue;
            }
            zeros = b[i] == 0 ? zeros + 1 : 0;
            out[n++] = b[i];
        }
        return java.util.Arrays.copyOf(out, n);
    }

    private static final class Bits {
        final byte[] b;
        int pos;

        Bits(byte[] b) {
            this.b = b;
        }

        int u(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                if (pos >= b.length * 8) throw new IndexOutOfBoundsException();
                v = v << 1 | (b[pos >> 3] >> (7 - (pos & 7)) & 1);
                pos++;
            }
            return v;
        }

        int ue() {
            int zeros = 0;
            while (u(1) == 0) {
                if (++zeros > 31) throw new IllegalStateException();
            }
            return (1 << zeros) - 1 + u(zeros);
        }

        int se() {
            int k = ue();
            return (k & 1) == 1 ? (k + 1) / 2 : -(k / 2);
        }
    }
}
