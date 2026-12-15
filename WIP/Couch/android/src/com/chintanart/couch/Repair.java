package com.chintanart.couch;

/**
 * Reed-Solomon repair pieces, the same as native.py makes them. A frame's pieces go in blocks of up
 * to 64; each block gets m repair pieces, and any m of its pieces can go missing.
 *
 * Repair piece j of a block = XOR over its pieces i of coef(j, i) * piece i, in GF(256). The
 * coefficients form a Cauchy matrix, so the equations for any set of missing pieces can be solved.
 */
final class Repair {
    private Repair() {}

    static final int BLOCK = 64;
    static final byte[][] MUL = new byte[256][256];
    private static final int[] EXP = new int[512], LOG = new int[256], INV = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            EXP[i] = x;
            LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) x ^= 0x11d;
        }
        for (int i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
        for (int a = 1; a < 256; a++) INV[a] = EXP[255 - LOG[a]];
        for (int c = 1; c < 256; c++) {
            for (int a = 1; a < 256; a++) MUL[c][a] = (byte) EXP[LOG[c] + LOG[a]];
        }
    }

    static int mul(int a, int b) {
        return a == 0 || b == 0 ? 0 : EXP[LOG[a] + LOG[b]];
    }

    static int coef(int j, int i) {
        return INV[(64 + j) ^ i];
    }

    /** Repair pieces for a block of k pieces, when the frame says `perSixtyFour`. */
    static int repairsFor(int k, int perSixtyFour) {
        return Math.max(1, (k * perSixtyFour + 63) / 64);
    }

    /** Inverts a square matrix over GF(256) in place. False if it can't be (it always can here). */
    static boolean invert(int[][] a) {
        int n = a.length;
        int[][] inv = new int[n][n];
        for (int i = 0; i < n; i++) inv[i][i] = 1;
        for (int col = 0; col < n; col++) {
            int pivot = col;
            while (pivot < n && a[pivot][col] == 0) pivot++;
            if (pivot == n) return false;
            int[] t = a[col]; a[col] = a[pivot]; a[pivot] = t;
            t = inv[col]; inv[col] = inv[pivot]; inv[pivot] = t;
            int f = INV[a[col][col]];
            for (int c = 0; c < n; c++) {
                a[col][c] = mul(a[col][c], f);
                inv[col][c] = mul(inv[col][c], f);
            }
            for (int r = 0; r < n; r++) {
                if (r == col || a[r][col] == 0) continue;
                int g = a[r][col];
                for (int c = 0; c < n; c++) {
                    a[r][c] ^= mul(g, a[col][c]);
                    inv[r][c] ^= mul(g, inv[col][c]);
                }
            }
        }
        for (int r = 0; r < n; r++) a[r] = inv[r];
        return true;
    }
}
