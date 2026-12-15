package com.chintanart.couch;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * STUN and TURN (RFC 8489 and 8656), the parts Couch needs, over UDP. STUN asks a server on the
 * internet which address this phone has out there. TURN borrows an address on a relay server: what
 * the PC sends there comes to this phone, for when the two routers won't let packets through
 * directly. Everything but send() runs on the connection's thread.
 */
final class Turn {
    static final int COOKIE = 0x2112A442;
    static final int BINDING = 0x0001, ALLOCATE = 0x0003, REFRESH = 0x0004, PERMISSION = 0x0008,
            CHANNEL_BIND = 0x0009, SEND = 0x0016, DATA = 0x0017;
    static final int SUCCESS = 0x0100, ERROR = 0x0110;
    static final int A_USERNAME = 0x0006, A_INTEGRITY = 0x0008, A_ERROR = 0x0009, A_CHANNEL = 0x000C,
            A_LIFETIME = 0x000D, A_PEER = 0x0012, A_DATA = 0x0013, A_REALM = 0x0014, A_NONCE = 0x0015,
            A_RELAYED = 0x0016, A_TRANSPORT = 0x0019, A_MAPPED = 0x0020;
    private static final int LIFETIME = 600;                 // seconds; refreshed a minute early
    private static final double PERMISSION_EVERY = 240e3;    // permissions last 5 minutes
    private static final double CHANNEL_EVERY = 300e3;       // channels last 10
    /** Some routers close a path a few seconds after the last packet came back on it, even while
     *  packets go out (measured: open after 6 s, closed after 10). Then the PC's knock, which comes
     *  late, can't reach us. So when the relay has been quiet this long, ask it something. */
    private static final double KEEP_OPEN = 2000;
    private static final SecureRandom RANDOM = new SecureRandom();
    /** Tests: where to describe what the relay does, or null. */
    static volatile java.io.PrintStream debug;

    private static void say(String s) {
        java.io.PrintStream d = debug;
        if (d != null) d.println("turn: " + s);
    }

    /** The PC, reached through the relay. Equal for the same PC address, so it can stand where an
     *  address does: the connection compares where packets came from. */
    static final class Via extends SocketAddress {
        private static final long serialVersionUID = 1L;
        final InetSocketAddress peer;

        Via(InetSocketAddress peer) {
            this.peer = peer;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Via && ((Via) o).peer.equals(peer);
        }

        @Override
        public int hashCode() {
            return peer.hashCode() ^ 0x5bd1e995;
        }

        @Override
        public String toString() {
            return peer.getAddress().getHostAddress() + ":" + peer.getPort() + " (relay)";
        }
    }

    private static final class Req {
        final int type;
        final InetSocketAddress peer;
        final int channel, lifetime;
        byte[] tid;
        boolean signed;
        double sentAt;
        int tries;

        Req(int type, InetSocketAddress peer, int channel, int lifetime) {
            this.type = type;
            this.peer = peer;
            this.channel = channel;
            this.lifetime = lifetime;
        }
    }

    final InetSocketAddress server;
    private final String user, pass;
    private String realm;
    private byte[] nonce, key;
    /** This phone's address on the relay: the PC sends there. */
    volatile InetSocketAddress relayed;
    /** This phone's address on the internet, as the relay sees it. */
    InetSocketAddress mapped;
    /** Why the relay can't be used, or null. */
    String failed;
    /** The PC (through the relay) that sent the packet receive() just returned. */
    Via lastFrom;
    /** Counts permissions and channels the relay granted: the way may have just opened. */
    int granted;

    private double nextRefresh = Double.MAX_VALUE;
    private double lastIn, nextKeepOpen;
    private final Map<ByteBuffer, Req> waiting = new HashMap<>();
    private final Set<InetAddress> wantPermission = new LinkedHashSet<>();
    private final Map<InetAddress, Double> permissionAt = new HashMap<>();
    private final Set<InetSocketAddress> wantChannel = new LinkedHashSet<>();
    private final Map<InetSocketAddress, Integer> channelNumber = new HashMap<>();
    private final Map<InetSocketAddress, Double> channelAt = new HashMap<>();
    private final Map<InetSocketAddress, Integer> bound = new ConcurrentHashMap<>();
    private final Map<Integer, Via> viaChannel = new ConcurrentHashMap<>();
    private final Map<InetSocketAddress, Via> vias = new ConcurrentHashMap<>();
    private int nextChannel = 0x4000;

    Turn(InetSocketAddress server, String user, String pass) {
        this.server = server;
        this.user = user;
        this.pass = pass;
    }

    /** The first address of a name, IPv4 only (the relay is reached over IPv4). Blocks. */
    static InetSocketAddress resolve(String host, int port) throws IOException {
        for (InetAddress a : InetAddress.getAllByName(host)) {
            if (a instanceof Inet4Address) return new InetSocketAddress(a, port);
        }
        throw new IOException("no IPv4 address for " + host);
    }

    Via via(InetSocketAddress peer) {
        Via v = vias.get(peer);
        if (v == null) {
            v = new Via(peer);
            vias.put(peer, v);
        }
        return v;
    }

    void start(DatagramChannel ch, double now) {
        request(ch, new Req(ALLOCATE, null, 0, LIFETIME), now);
    }

    /** Let the PC at this address send to us through the relay. */
    void permit(InetAddress ip) {
        if (ip instanceof Inet4Address) wantPermission.add(ip);
    }

    /** A channel to the PC there: 4 bytes on each packet instead of 36. */
    void bind(InetSocketAddress peer) {
        if (!(peer.getAddress() instanceof Inet4Address)) return;
        permit(peer.getAddress());
        wantChannel.add(peer);
    }

    void tick(DatagramChannel ch, double now) {
        for (Iterator<Req> it = waiting.values().iterator(); it.hasNext(); ) {
            Req r = it.next();
            if (now - r.sentAt < 500 * (1 << Math.min(r.tries - 1, 4))) continue;
            if (r.tries >= 6) {
                it.remove();
                if (r.type == ALLOCATE) failed = "the relay doesn't answer";
                continue;
            }
            r.tries++;
            r.sentAt = now;
            sendRaw(ch, build(r));
        }
        if (relayed == null) return;
        if (now - lastIn > KEEP_OPEN && now >= nextKeepOpen) {
            nextKeepOpen = now + KEEP_OPEN;
            sendRaw(ch, binding(tid()));       // the answer counts as a packet coming back
        }
        if (now >= nextRefresh) {
            nextRefresh = now + 30e3;          // until the answer sets it
            request(ch, new Req(REFRESH, null, 0, LIFETIME), now);
        }
        for (InetAddress ip : wantPermission) {
            Double at = permissionAt.get(ip);
            if (at == null || now - at > PERMISSION_EVERY) {
                permissionAt.put(ip, now);
                request(ch, new Req(PERMISSION, new InetSocketAddress(ip, 0), 0, 0), now);
            }
        }
        for (InetSocketAddress peer : wantChannel) {
            Double at = channelAt.get(peer);
            if (at == null || now - at > CHANNEL_EVERY) {
                Integer n = channelNumber.get(peer);
                if (n == null) {
                    if (nextChannel > 0x4FFF) continue;
                    n = nextChannel++;
                    channelNumber.put(peer, n);
                }
                channelAt.put(peer, now);
                request(ch, new Req(CHANNEL_BIND, peer, n, 0), now);
            }
        }
    }

    /** Gives the borrowed address back. */
    void close(DatagramChannel ch) {
        if (relayed == null || key == null) return;
        Req r = new Req(REFRESH, null, 0, 0);
        r.tid = tid();
        sendRaw(ch, build(r));
        relayed = null;
    }

    /** From any thread: a packet to the PC through the relay. */
    void send(DatagramChannel ch, InetSocketAddress peer, byte[] p, int off, int len) throws IOException {
        Integer n = bound.get(peer);
        ByteBuffer out;
        if (n != null) {
            out = ByteBuffer.allocate(4 + len);
            out.putShort((short) (int) n).putShort((short) len).put(p, off, len);
            out.flip();
        } else {
            Msg m = new Msg(SEND, tid());
            m.address(A_PEER, peer);
            m.attr(A_DATA, p, off, len);
            out = ByteBuffer.wrap(m.done());
        }
        ch.send(out, server);
    }

    /**
     * A packet from the relay server. When it carries one from the PC, moves that to b[0..) and
     * returns its length, with lastFrom saying who sent it. Otherwise -1.
     */
    int receive(DatagramChannel ch, byte[] b, int len, double now) {
        lastIn = now;
        if (len >= 4 && (b[0] & 0xC0) == 0x40) {               // channel data
            int n = u16(b, 2);
            Via v = viaChannel.get(u16(b, 0));
            if (v == null || 4 + n > len) return -1;
            System.arraycopy(b, 4, b, 0, n);
            lastFrom = v;
            return n;
        }
        int type = type(b, len);
        say("got " + Integer.toHexString(type) + " (" + len + " bytes)");
        if (type < 0) return -1;
        if (type == DATA) {
            InetSocketAddress peer = address(b, len, A_PEER);
            int[] size = new int[1];
            int at = find(b, len, A_DATA, size);
            if (peer == null || at < 0) return -1;
            System.arraycopy(b, at, b, 0, size[0]);
            lastFrom = via(peer);
            return size[0];
        }
        Req r = waiting.remove(ByteBuffer.wrap(b, 8, 12).slice());
        if (r == null) return -1;
        if (type == (r.type | SUCCESS)) {
            succeeded(r, b, len, now);
        } else if (type == (r.type | ERROR)) {
            int[] size = new int[1];
            int at = find(b, len, A_ERROR, size);
            int code = at < 0 || size[0] < 4 ? 0 : (b[at + 2] & 7) * 100 + (b[at + 3] & 0xff);
            say("error " + code + " to " + Integer.toHexString(r.type));
            String rlm = text(b, len, A_REALM);
            byte[] nnc = bytes(b, len, A_NONCE);
            if ((code == 401 && !r.signed || code == 438) && nnc != null) {
                if (rlm != null) realm = rlm;
                nonce = nnc;
                if (realm != null) {
                    key = md5(user + ":" + realm + ":" + pass);
                    r.tid = null;
                    request(ch, r, now);
                    return -1;
                }
            }
            if (r.type == ALLOCATE) failed = "the relay said " + code + (code == 401 ? " (wrong username or password)" : "");
        }
        return -1;
    }

    private void succeeded(Req r, byte[] b, int len, double now) {
        if (r.type == ALLOCATE || r.type == REFRESH) {
            int[] size = new int[1];
            int at = find(b, len, A_LIFETIME, size);
            long life = at >= 0 && size[0] >= 4 ? ByteBuffer.wrap(b, at, 4).getInt() & 0xffffffffL : LIFETIME;
            nextRefresh = now + Math.max(30, life - 60) * 1000.0;
        }
        if (r.type == ALLOCATE) {
            relayed = address(b, len, A_RELAYED);
            mapped = address(b, len, A_MAPPED);
            if (relayed == null) failed = "the relay gave no address";
        } else if (r.type == CHANNEL_BIND) {
            bound.put(r.peer, r.channel);
            viaChannel.put(r.channel, via(r.peer));
            granted++;
        } else if (r.type == PERMISSION) {
            granted++;
        }
    }

    private void request(DatagramChannel ch, Req r, double now) {
        if (r.tid == null) r.tid = tid();
        r.signed = key != null;
        r.sentAt = now;
        r.tries = 1;
        say("asks " + Integer.toHexString(r.type) + (r.peer != null ? " for " + r.peer : ""));
        waiting.put(ByteBuffer.wrap(r.tid), r);
        sendRaw(ch, build(r));
    }

    private byte[] build(Req r) {
        Msg m = new Msg(r.type, r.tid);
        if (r.type == ALLOCATE) m.attr(A_TRANSPORT, new byte[]{17, 0, 0, 0});
        if (r.type == ALLOCATE || r.type == REFRESH) m.attr(A_LIFETIME, ByteBuffer.allocate(4).putInt(r.lifetime).array());
        if (r.type == CHANNEL_BIND) m.attr(A_CHANNEL, new byte[]{(byte) (r.channel >> 8), (byte) r.channel, 0, 0});
        if (r.peer != null) m.address(A_PEER, r.peer);
        if (r.signed) {
            m.attr(A_USERNAME, Proto.utf8(user));
            m.attr(A_REALM, Proto.utf8(realm));
            m.attr(A_NONCE, nonce);
            m.sign(key);
        }
        return m.done();
    }

    private void sendRaw(DatagramChannel ch, byte[] msg) {
        try {
            ch.send(ByteBuffer.wrap(msg), server);
        } catch (IOException ignored) {
            // sent again later
        }
    }

    // -- messages -------------------------------------------------------------------------

    static byte[] tid() {
        byte[] t = new byte[12];
        RANDOM.nextBytes(t);
        return t;
    }

    /** A STUN Binding request: "what's my address?" */
    static byte[] binding(byte[] tid) {
        return new Msg(BINDING, tid).done();
    }

    static final class Msg {
        private final ByteBuffer b = ByteBuffer.allocate(1500);

        Msg(int type, byte[] tid) {
            b.putShort((short) type).putShort((short) 0).putInt(COOKIE).put(tid);
        }

        Msg attr(int type, byte[] v) {
            return attr(type, v, 0, v.length);
        }

        Msg attr(int type, byte[] v, int off, int len) {
            b.putShort((short) type).putShort((short) len).put(v, off, len);
            while (b.position() % 4 != 0) b.put((byte) 0);
            return this;
        }

        Msg address(int type, InetSocketAddress a) {
            byte[] ip = a.getAddress().getAddress();
            byte[] head = b.array();
            ByteBuffer v = ByteBuffer.allocate(4 + ip.length);
            v.put((byte) 0).put((byte) (ip.length == 4 ? 1 : 2)).putShort((short) (a.getPort() ^ (COOKIE >>> 16)));
            for (int i = 0; i < ip.length; i++) v.put((byte) (ip[i] ^ head[4 + i]));      // cookie, then transaction id
            return attr(type, v.array());
        }

        /** MESSAGE-INTEGRITY: HMAC-SHA1 of everything before it, with the length already counting it. */
        void sign(byte[] key) {
            int end = b.position();
            b.putShort(2, (short) (end - 20 + 24));
            try {
                Mac m = Mac.getInstance("HmacSHA1");
                m.init(new SecretKeySpec(key, "HmacSHA1"));
                m.update(b.array(), 0, end);
                attr(A_INTEGRITY, m.doFinal());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        byte[] done() {
            b.putShort(2, (short) (b.position() - 20));
            byte[] out = new byte[b.position()];
            System.arraycopy(b.array(), 0, out, 0, out.length);
            return out;
        }
    }

    /** The message type of a STUN message in b[0..len), or -1 if it isn't one. */
    static int type(byte[] b, int len) {
        if (len < 20 || (b[0] & 0xC0) != 0 || ByteBuffer.wrap(b, 4, 4).getInt() != COOKIE) return -1;
        if (20 + u16(b, 2) > len) return -1;
        return u16(b, 0);
    }

    /** Where an attribute's value starts, with its length in size[0]; -1 if it isn't there. */
    static int find(byte[] b, int len, int attr, int[] size) {
        int end = Math.min(len, 20 + u16(b, 2)), at = 20;
        while (at + 4 <= end) {
            int t = u16(b, at), n = u16(b, at + 2);
            if (at + 4 + n > end) return -1;
            if (t == attr) {
                size[0] = n;
                return at + 4;
            }
            at += 4 + ((n + 3) & ~3);
        }
        return -1;
    }

    /** An XOR-…-ADDRESS attribute. */
    static InetSocketAddress address(byte[] b, int len, int attr) {
        int[] size = new int[1];
        int at = find(b, len, attr, size);
        if (at < 0 || size[0] < 8) return null;
        int n = b[at + 1] == 1 ? 4 : b[at + 1] == 2 ? 16 : 0;
        if (n == 0 || size[0] < 4 + n) return null;
        byte[] ip = new byte[n];
        for (int i = 0; i < n; i++) ip[i] = (byte) (b[at + 4 + i] ^ b[4 + i]);
        try {
            return new InetSocketAddress(InetAddress.getByAddress(ip), u16(b, at + 2) ^ (COOKIE >>> 16));
        } catch (IOException e) {
            return null;
        }
    }

    private static byte[] bytes(byte[] b, int len, int attr) {
        int[] size = new int[1];
        int at = find(b, len, attr, size);
        if (at < 0) return null;
        byte[] out = new byte[size[0]];
        System.arraycopy(b, at, out, 0, out.length);
        return out;
    }

    private static String text(byte[] b, int len, int attr) {
        byte[] v = bytes(b, len, attr);
        return v == null ? null : new String(v, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static int u16(byte[] b, int at) {
        return (b[at] & 0xff) << 8 | (b[at + 1] & 0xff);
    }

    private static byte[] md5(String s) {
        try {
            return MessageDigest.getInstance("MD5").digest(Proto.utf8(s));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Addresses for the PC to try, best first, as "ip:port" or "[ip]:port". */
    static List<String> describe(List<InetSocketAddress> list) {
        List<String> out = new ArrayList<>();
        for (InetSocketAddress a : list) {
            String ip = a.getAddress().getHostAddress();
            int pct = ip.indexOf('%');
            if (pct >= 0) ip = ip.substring(0, pct);
            out.add(ip.contains(":") ? "[" + ip + "]:" + a.getPort() : ip + ":" + a.getPort());
        }
        return out;
    }
}
