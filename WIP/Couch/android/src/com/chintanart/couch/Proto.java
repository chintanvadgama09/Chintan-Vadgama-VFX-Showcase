package com.chintanart.couch;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Packet types and signing. The other side is native.py on the PC: keep the two in step. */
final class Proto {
    private Proto() {}

    static final String APP_VERSION = "0.3";
    static final int VERSION = 1;
    static final int HELLO = 1, WELCOME = 2, REFUSED = 3, PUNCH = 4;
    static final int INPUT = 16, CTRL = 17, PING = 18, REPORT = 19, BYE = 20;
    static final int VIDEO = 32, PONG = 33, CTRL_OUT = 34, SOUND = 35;
    static final int REFUSED_FULL = 1;

    static final int PACKET = 1200;
    static final int HEAD = 22;              // type, flags, frame, index, pieces, groups, 0, size, captured, PC ms
    static final int PIECE = PACKET - HEAD;
    static final int SIGNED = 9;             // type, session, counter
    static final int REPORT_SIZE = 34;
    static final int KEY_FLAG = 1;
    static final int MAC = 8, LONG_MAC = 16;
    static final int PORT = 8787;

    static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    static Mac mac(byte[] key) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(key, "HmacSHA256"));
            return m;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] hmac(byte[] key, byte[] data) {
        return mac(key).doFinal(data);
    }

    /** Everything is signed with this, made from the code in the link. */
    static byte[] linkKey(String secret) {
        return hmac(utf8(secret), utf8("couch app 1"));
    }

    static byte[] sessionKey(byte[] linkKey, byte[] phoneNonce, byte[] pcNonce) {
        byte[] msg = new byte[7 + 16];
        System.arraycopy(utf8("session"), 0, msg, 0, 7);
        System.arraycopy(phoneNonce, 0, msg, 7, 8);
        System.arraycopy(pcNonce, 0, msg, 15, 8);
        return hmac(linkKey, msg);
    }

    /** Does data[0..end) end with the first `size` bytes of its signature? */
    static boolean signedBy(Mac m, byte[] data, int end, int size) {
        if (end < size) return false;
        byte[] want;
        synchronized (m) {
            m.update(data, 0, end - size);
            want = m.doFinal();
        }
        byte[] got = new byte[size];
        System.arraycopy(data, end - size, got, 0, size);
        byte[] cut = new byte[size];
        System.arraycopy(want, 0, cut, 0, size);
        return MessageDigest.isEqual(cut, got);
    }

    /** Signs data[0..end) into data[end..end+size). */
    static void signInto(Mac m, byte[] data, int end, int size) {
        byte[] sig;
        synchronized (m) {
            m.update(data, 0, end);
            sig = m.doFinal();
        }
        System.arraycopy(sig, 0, data, end, size);
    }

    static int u16(byte[] b, int at) {
        return (b[at] & 0xff) | (b[at + 1] & 0xff) << 8;
    }

    static int i32(byte[] b, int at) {
        return (b[at] & 0xff) | (b[at + 1] & 0xff) << 8 | (b[at + 2] & 0xff) << 16 | (b[at + 3] & 0xff) << 24;
    }

    static void put16(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
    }

    static void put32(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
        b[at + 2] = (byte) (v >> 16);
        b[at + 3] = (byte) (v >> 24);
    }

    static double f64(byte[] b, int at) {
        long v = 0;
        for (int i = 7; i >= 0; i--) v = v << 8 | (b[at + i] & 0xff);
        return Double.longBitsToDouble(v);
    }

    static void putF64(byte[] b, int at, double d) {
        long v = Double.doubleToLongBits(d);
        for (int i = 0; i < 8; i++) b[at + i] = (byte) (v >> (8 * i));
    }
}
