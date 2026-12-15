package com.chintanart.couch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;

/**
 * Puts frames back together from their pieces, rebuilds missing pieces from the repair pieces, and
 * hands complete frames on in order. When a frame is lost for good, every frame after it is useless
 * until the next key picture, so it asks for one and waits.
 */
final class Assembler {
    interface Sink {
        void frame(Frame f);
    }

    static final class Frame {
        int id;
        boolean key;
        byte[] data;
        int size;
        long captured;           // PC clock, ms (32 bits)
        int pcMs;                // capture to sending, on the PC
        double firstAt, doneAt;  // this phone's clock, ms
    }

    private static final class Partial {
        final int id, count, size, rate, blocks;
        final byte[] data;
        final boolean[] have;
        final byte[][] fixes;
        final int[] blockHave, blockFixes, fixStart;
        int haveData;
        boolean key;
        long captured;
        int pcMs;
        double firstAt, lastAt;

        Partial(int id, int count, int size, int rate) {
            this.id = id;
            this.count = count;
            this.size = size;
            this.rate = rate;
            blocks = (count + Repair.BLOCK - 1) / Repair.BLOCK;
            data = new byte[size];
            have = new boolean[count];
            blockHave = new int[blocks];
            blockFixes = new int[blocks];
            fixStart = new int[blocks + 1];
            for (int b = 0; b < blocks; b++) fixStart[b + 1] = fixStart[b] + Repair.repairsFor(blockSize(b), rate);
            fixes = new byte[fixStart[blocks]][];
        }

        int blockSize(int b) {
            return Math.min(Repair.BLOCK, count - b * Repair.BLOCK);
        }

        int length(int i) {
            return i == count - 1 ? size - i * Proto.PIECE : Proto.PIECE;
        }

        int pieces() {
            return count + fixes.length;
        }
    }

    /** Pieces of a frame: how many there were, and how many came. Settled once the frame goes quiet. */
    private static final class Tally {
        int expected, got;
        double lastAt;
    }

    static final double WAIT_MS = 25;       // a later frame is done: how long to wait for the one before
    static final double STALL_MS = 120;     // no new piece of the next frame for this long, while later ones arrive
    static final double SETTLE_MS = 150;

    private final Sink sink;
    private final HashMap<Integer, Partial> open = new HashMap<>();
    private final HashMap<Integer, Frame> ready = new HashMap<>();
    private final HashMap<Integer, Tally> tallies = new HashMap<>();
    private int nextId;
    private boolean needKey = true;
    private double waitingSince = -1;

    long piecesGot, piecesMissing, piecesFixed, framesDone, framesLost, bytes;

    Assembler(Sink sink) {
        this.sink = sink;
    }

    synchronized boolean needsKey() {
        return needKey;
    }

    /** The decoder can't go on: wait for a key picture. */
    synchronized void lostSync() {
        needKey = true;
        ready.clear();
        waitingSince = -1;
    }

    synchronized void reset() {
        open.clear();
        ready.clear();
        tallies.clear();
        needKey = true;
        waitingSince = -1;
    }

    /** One VIDEO packet, b[0..len). */
    void add(byte[] b, int len, double now) {
        Frame done;
        synchronized (this) {
            done = addLocked(b, len, now);
        }
        if (done != null) settle(done, now);
    }

    private Frame addLocked(byte[] b, int len, double now) {
        bytes += len;
        if (len < Proto.HEAD) return null;
        int flags = b[1] & 0xff;
        int id = Proto.i32(b, 2);
        int index = Proto.u16(b, 6);
        int count = Proto.u16(b, 8);
        int rate = b[10] & 0xff;
        int size = Proto.i32(b, 12);
        if (count == 0 || rate == 0 || rate > 64 || size <= (count - 1) * Proto.PIECE || size > count * Proto.PIECE) return null;
        piecesGot++;
        Tally t = tallies.get(id);
        if (t == null) {
            t = new Tally();
            tallies.put(id, t);
        }
        t.got++;
        t.lastAt = now;
        if (!needKey && id - nextId < 0) return null;            // shown already, or given up on
        if (ready.containsKey(id)) return null;                    // done; a late repair piece
        Partial p = open.get(id);
        if (p == null) {
            if (open.size() > 48) prune(now);
            p = new Partial(id, count, size, rate);
            p.key = (flags & Proto.KEY_FLAG) != 0;
            p.captured = Proto.i32(b, 16) & 0xffffffffL;
            p.pcMs = Proto.u16(b, 20);
            p.firstAt = now;
            open.put(id, p);
            t.expected = p.pieces();
        } else if (p.count != count || p.rate != rate || p.size != size) {
            return null;
        }
        if (index >= p.pieces()) return null;
        p.lastAt = now;
        int pieceLen = len - Proto.HEAD;
        int block;
        if (index < count) {
            if (p.have[index] || pieceLen != p.length(index)) return null;
            System.arraycopy(b, Proto.HEAD, p.data, index * Proto.PIECE, pieceLen);
            p.have[index] = true;
            p.haveData++;
            block = index / Repair.BLOCK;
            p.blockHave[block]++;
        } else {
            int q = index - count;
            if (p.fixes[q] != null || pieceLen > Proto.PIECE) return null;
            block = 0;
            while (p.fixStart[block + 1] <= q) block++;
            byte[] f = new byte[pieceLen];
            System.arraycopy(b, Proto.HEAD, f, 0, pieceLen);
            p.fixes[q] = f;
            p.blockFixes[block]++;
        }
        rebuild(p, block);
        if (p.haveData < p.count) return null;
        open.remove(id);
        framesDone++;
        Frame f = new Frame();
        f.id = id;
        f.key = p.key;
        f.data = p.data;
        f.size = p.size;
        f.captured = p.captured;
        f.pcMs = p.pcMs;
        f.firstAt = p.firstAt;
        f.doneAt = now;
        return f;
    }

    /** As soon as a block has as many repair pieces as it misses, solve for the missing ones. */
    private void rebuild(Partial p, int b) {
        int start = b * Repair.BLOCK, k = p.blockSize(b);
        int e = k - p.blockHave[b];
        if (e == 0 || p.blockFixes[b] < e) return;
        int[] miss = new int[e];
        for (int i = start, n = 0; n < e; i++) if (!p.have[i]) miss[n++] = i;
        int[] rows = new int[e];
        byte[][] sums = new byte[e][];
        for (int q = p.fixStart[b], n = 0; n < e; q++) {
            if (p.fixes[q] == null) continue;
            rows[n] = q - p.fixStart[b];
            sums[n++] = p.fixes[q].clone();
        }
        // Take out what the pieces we have put into each repair piece. What's left is the missing ones.
        for (int r = 0; r < e; r++) {
            byte[] s = sums[r];
            for (int i = start; i < start + k; i++) {
                if (!p.have[i]) continue;
                byte[] mul = Repair.MUL[Repair.coef(rows[r], i - start)];
                int at = i * Proto.PIECE, n = Math.min(s.length, p.length(i));
                for (int x = 0; x < n; x++) s[x] ^= mul[p.data[at + x] & 0xff];
            }
        }
        int[][] a = new int[e][e];
        for (int r = 0; r < e; r++) for (int c = 0; c < e; c++) a[r][c] = Repair.coef(rows[r], miss[c] - start);
        if (!Repair.invert(a)) return;
        for (int c = 0; c < e; c++) {
            int at = miss[c] * Proto.PIECE, n = p.length(miss[c]);
            for (int r = 0; r < e; r++) {
                byte[] mul = Repair.MUL[a[c][r]];
                byte[] s = sums[r];
                int m = Math.min(n, s.length);
                for (int x = 0; x < m; x++) p.data[at + x] ^= mul[s[x] & 0xff];
            }
            p.have[miss[c]] = true;
        }
        p.haveData += e;
        p.blockHave[b] += e;
        piecesFixed += e;
    }

    /** In order, and only what the decoder can use. */
    private void settle(Frame f, double now) {
        List<Frame> out = new ArrayList<>(4);
        synchronized (this) {
            if (needKey) {
                if (!f.key) return;
                needKey = false;
                nextId = f.id;
                dropBefore(f.id);
            }
            if (f.id == nextId) {
                out.add(f);
                nextId++;
                drain(out, now);
            } else if (f.id - nextId > 0) {
                ready.put(f.id, f);
                if (waitingSince < 0) waitingSince = now;
            }
        }
        for (Frame x : out) sink.frame(x);
    }

    private void drain(List<Frame> out, double now) {
        Frame next;
        while ((next = ready.remove(nextId)) != null) {
            out.add(next);
            nextId++;
        }
        waitingSince = ready.isEmpty() ? -1 : now;
    }

    /** Settles the counts and gives up on frames that aren't coming. Called often. */
    void tick(double now) {
        List<Frame> out = new ArrayList<>(4);
        synchronized (this) {
            for (Iterator<Tally> it = tallies.values().iterator(); it.hasNext(); ) {
                Tally t = it.next();
                if (now - t.lastAt < SETTLE_MS) continue;
                if (t.expected > t.got) piecesMissing += t.expected - t.got;
                it.remove();
            }
            if (needKey) return;
            boolean stuck = waitingSince >= 0 && now - waitingSince > WAIT_MS;
            if (!stuck) {
                Partial p = open.get(nextId);
                if (p != null && now - p.lastAt > STALL_MS) {
                    for (Partial q : open.values()) {
                        if (q.id - nextId > 0 && q.lastAt > p.lastAt) { stuck = true; break; }
                    }
                }
            }
            if (!stuck) return;
            framesLost++;
            open.remove(nextId);
            // A later key picture that's already here lets us carry on at once.
            Frame from = null;
            for (Frame r : ready.values()) {
                if (r.key && (from == null || r.id - from.id < 0)) from = r;
            }
            if (from == null) {
                needKey = true;
                ready.clear();
                waitingSince = -1;
                return;
            }
            nextId = from.id;
            dropBefore(from.id);
            drain(out, now);
        }
        for (Frame x : out) sink.frame(x);
    }

    private void dropBefore(int id) {
        for (Iterator<Integer> it = ready.keySet().iterator(); it.hasNext(); ) {
            if (it.next() - id < 0) it.remove();
        }
        for (Iterator<Partial> it = open.values().iterator(); it.hasNext(); ) {
            if (it.next().id - id < 0) it.remove();
        }
    }

    private void prune(double now) {
        for (Iterator<Partial> it = open.values().iterator(); it.hasNext(); ) {
            Partial p = it.next();
            if (now - p.lastAt > 1000 || (!needKey && p.id - nextId < 0)) it.remove();
        }
    }
}
