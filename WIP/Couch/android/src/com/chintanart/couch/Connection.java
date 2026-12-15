package com.chintanart.couch;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketAddress;
import java.net.StandardProtocolFamily;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.crypto.Mac;

/**
 * The link to Couch on the PC: finds it, signs in with the key from the link, keeps the clocks in
 * step, sends controls and reports, and passes video pieces to the Assembler. Plain Java, so it
 * also runs on a PC for testing. One thread does all the receiving.
 */
final class Connection implements Runnable, Assembler.Sink {
    interface Listener {
        /** looking, notfound, live, lost, full, closed */
        void onState(String state);

        void onWelcome(int slot, String hostName, String pcAddress);

        void onCtrl(String json);

        /** A complete frame, in order. On the network thread. */
        void onFrame(Assembler.Frame f);

        void onStats(String json);
    }

    /** Lets the Android side raise the network thread's priority. */
    static volatile Runnable threadSetup;
    /** Tests only: the share of video packets to throw away, as a bad network would. */
    static volatile double testDrop;
    private final java.util.Random dice = new java.util.Random();

    private static final SecureRandom RANDOM = new SecureRandom();

    private final String clientId, name, device;
    private final Mac linkMac;
    private final byte[] linkKey;
    /** Where the PC may be: where it was last time, or what its host page said over the relays. */
    private final List<InetSocketAddress> hints;
    /** Every address on this Wi-Fi, for when the router drops broadcasts (many do). */
    private volatile List<InetSocketAddress> sweep = Collections.emptyList();
    private volatile boolean helloSoon, broadcast = true;
    private final int port;
    private final Listener listener;
    final Assembler assembler = new Assembler(this);

    private volatile boolean running, sayBye;
    private Thread thread;
    private Selector selector;
    private DatagramChannel v4, v6;

    // The session, once the PC answers.
    private volatile int sid;
    private volatile Mac sessionMac;
    private volatile SocketAddress pcAddr;
    private volatile DatagramChannel pcChannel;
    private int counterOut;
    private long counterIn;
    private byte[] nonce;
    private String state = "";
    private double lookingSince, lastHeard, nextHello, nextPing, nextReport, nextStats;
    private int helloCount, pings;
    private boolean saidNotFound;

    // Clocks: PC time = phone time + offset. Taken from the quickest ping, which is the most exact.
    private double offset = Double.NaN, bestRtt = 1e9, rtt = Double.NaN;

    // Delay on the way, for the PC to steer the bitrate.
    private double transitMin = Double.NaN, queue;

    // What the screen showed (decoder thread adds, network thread reads).
    private final Object shownLock = new Object();
    private long shownTotal;
    private int shownN;
    private double sumVideo, sumPc, sumTravel, sumPhone, lastVideo, lastPhone;
    private long statBytes, statMissing, statGot, statFixed, statLost;
    private volatile boolean decoderWantsKey;

    Connection(String secret, String clientId, String name, String device, List<InetSocketAddress> hints, int port,
               Listener listener) {
        this.linkKey = Proto.linkKey(secret);
        this.linkMac = Proto.mac(linkKey);
        this.clientId = clientId;
        this.name = name;
        this.device = device;
        this.hints = new CopyOnWriteArrayList<>();
        if (hints != null) this.hints.addAll(hints);
        this.port = port;
        this.listener = listener;
    }

    void start() {
        running = true;
        thread = new Thread(this, "couch-net");
        thread.start();
    }

    /** From any thread. The goodbye goes from the connection's own thread: Android allows no
     *  network on the main thread. */
    void stop(boolean bye) {
        sayBye = bye;
        running = false;
        Selector s = selector;
        if (s != null) s.wakeup();
    }

    /** More places to look, from any thread. Looks there at once. */
    void addHints(List<InetSocketAddress> more) {
        boolean added = false;
        for (InetSocketAddress a : more) {
            if (!hints.contains(a)) {
                hints.add(a);
                added = true;
            }
        }
        if (added) helloSoon = true;
    }

    /** This phone's Wi-Fi networks as "address/prefix" (IPv4). Each one's addresses get a hello
     *  of their own, at most 254 of them: the PC answers only one that carries the link's key. */
    void setSweep(List<String> ranges) {
        List<InetSocketAddress> out = new ArrayList<>();
        for (String r : ranges) {
            try {
                int slash = r.indexOf('/');
                byte[] own = InetAddress.getByName(r.substring(0, slash)).getAddress();     // a literal: no lookup
                if (own.length != 4) continue;
                int bits = Math.max(24, Math.min(30, Integer.parseInt(r.substring(slash + 1))));
                int ip = ByteBuffer.wrap(own).getInt(), size = 1 << (32 - bits), base = ip & -size;
                for (int i = 1; i < size - 1; i++) {
                    int x = base | i;
                    if (x != ip) out.add(new InetSocketAddress(InetAddress.getByAddress(ByteBuffer.allocate(4).putInt(x).array()), port));
                }
            } catch (IOException | RuntimeException ignored) {
                // not a range
            }
        }
        sweep = out;
    }

    /** Tests only: no broadcasts, to check the other ways of finding the PC. */
    void setBroadcast(boolean on) {
        broadcast = on;
    }

    static double now() {
        return System.nanoTime() / 1e6;
    }

    // -- sending ------------------------------------------------------------------------

    void sendInput(byte[] packet) {
        sendSigned(Proto.INPUT, packet, packet.length);
    }

    void sendCtrl(String json) {
        byte[] b = Proto.utf8(json);
        sendSigned(Proto.CTRL, b, b.length);
    }

    /** The decoder falls behind. Counted at most every 300 ms; the PC sees the count change. */
    void decoderSlow() {
        double now = now();
        if (now - lastSlow < 300) return;
        lastSlow = now;
        slowCount++;
    }

    private volatile int slowCount;
    private volatile double lastSlow = -1e9;

    /** The decoder can't go on without a full picture. */
    void needKey() {
        decoderWantsKey = true;
        assembler.lostSync();
    }

    private synchronized void sendSigned(int type, byte[] body, int len) {
        Mac m = sessionMac;
        SocketAddress to = pcAddr;
        DatagramChannel ch = pcChannel;
        if (sid == 0 || m == null || to == null || ch == null) return;
        byte[] p = new byte[Proto.SIGNED + len + Proto.MAC];
        p[0] = (byte) type;
        Proto.put32(p, 1, sid);
        Proto.put32(p, 5, ++counterOut);
        System.arraycopy(body, 0, p, Proto.SIGNED, len);
        Proto.signInto(m, p, Proto.SIGNED + len, Proto.MAC);
        try {
            ch.send(ByteBuffer.wrap(p), to);
        } catch (IOException ignored) {
            // no network right now; the next one may get through
        }
    }

    private void sendHello() {
        byte[] id = cut(clientId), nm = cut(name), dev = cut(device);
        byte[] p = new byte[2 + 8 + 3 + id.length + nm.length + dev.length + Proto.LONG_MAC];
        p[0] = Proto.HELLO;
        p[1] = Proto.VERSION;
        System.arraycopy(nonce, 0, p, 2, 8);
        int at = 10;
        for (byte[] f : new byte[][]{id, nm, dev}) {
            p[at++] = (byte) f.length;
            System.arraycopy(f, 0, p, at, f.length);
            at += f.length;
        }
        Proto.signInto(linkMac, p, at, Proto.LONG_MAC);
        List<InetSocketAddress> to2 = targets();
        // Knock on every address now and then too: soon after starting, then every third round.
        if (helloCount == 2 || (helloCount > 2 && helloCount % 3 == 0)) to2.addAll(sweep);
        for (InetSocketAddress to : to2) {
            DatagramChannel ch = to.getAddress() instanceof Inet4Address ? v4 : v6;
            if (ch == null) continue;
            try {
                ch.send(ByteBuffer.wrap(p), to);
            } catch (IOException ignored) {
                // that network isn't reachable from here
            }
        }
    }

    private static byte[] cut(String s) {
        byte[] b = Proto.utf8(s == null ? "" : s);
        return b.length <= 64 ? b : Arrays.copyOf(b, 64);
    }

    /** Where to look for the PC: where it was last time, then everyone on this network. */
    private List<InetSocketAddress> targets() {
        List<InetSocketAddress> out = new ArrayList<>(hints);
        SocketAddress last = pcAddr;
        if (last instanceof InetSocketAddress && !out.contains(last)) out.add(0, (InetSocketAddress) last);
        if (!broadcast) return out;
        try {
            out.add(new InetSocketAddress(InetAddress.getByName("255.255.255.255"), port));
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress b = ia.getBroadcast();
                    if (b != null) out.add(new InetSocketAddress(b, port));
                }
            }
        } catch (IOException ignored) {
            // no networks to list
        }
        return out;
    }

    // -- receiving ----------------------------------------------------------------------

    @Override
    public void run() {
        Runnable setup = threadSetup;
        if (setup != null) setup.run();
        try {
            selector = Selector.open();
            v4 = DatagramChannel.open(StandardProtocolFamily.INET);
            v4.setOption(StandardSocketOptions.SO_BROADCAST, true);
            v4.setOption(StandardSocketOptions.SO_RCVBUF, 4 << 20);
            // On Android "any address" is the IPv6 one, which an IPv4 socket refuses: name each.
            v4.bind(new InetSocketAddress(InetAddress.getByName("0.0.0.0"), 0));
            v4.configureBlocking(false);
            v4.register(selector, SelectionKey.OP_READ);
            try {
                v6 = DatagramChannel.open(StandardProtocolFamily.INET6);
                v6.setOption(StandardSocketOptions.SO_RCVBUF, 4 << 20);
                v6.bind(new InetSocketAddress(InetAddress.getByName("::"), 0));
                v6.configureBlocking(false);
                v6.register(selector, SelectionKey.OP_READ);
            } catch (IOException | UnsupportedOperationException e) {
                v6 = null;
            }
            beginLooking(now());
            ByteBuffer buf = ByteBuffer.allocate(2048);
            byte[] a = buf.array();
            while (running) {
                selector.select(5);
                selector.selectedKeys().clear();
                for (DatagramChannel ch : new DatagramChannel[]{v4, v6}) {
                    if (ch == null) continue;
                    SocketAddress from;
                    while ((from = ch.receive(buf)) != null) {
                        handle(a, buf.position(), from, ch, now());
                        buf.clear();
                    }
                }
                upkeep(now());
            }
        } catch (IOException e) {
            listener.onState("closed");
        } finally {
            if (sayBye) sendSigned(Proto.BYE, new byte[0], 0);    // so the PC frees the controller at once
            close(v4);
            close(v6);
            try {
                if (selector != null) selector.close();
            } catch (IOException ignored) {
                // closing anyway
            }
        }
    }

    private static void close(DatagramChannel ch) {
        try {
            if (ch != null) ch.close();
        } catch (IOException ignored) {
            // closing anyway
        }
    }

    private void beginLooking(double now) {
        sid = 0;
        sessionMac = null;
        nonce = new byte[8];
        RANDOM.nextBytes(nonce);
        assembler.reset();
        lookingSince = now;
        nextHello = now;
        helloCount = 0;
        saidNotFound = false;
        setState("looking");
    }

    private void setState(String s) {
        if (s.equals(state)) return;
        state = s;
        listener.onState(s);
    }

    private void handle(byte[] b, int len, SocketAddress from, DatagramChannel ch, double now) {
        if (len < 1) return;
        int type = b[0] & 0xff;
        if (type == Proto.VIDEO) {
            if (sid != 0 && from.equals(pcAddr)) {
                lastHeard = now;
                if (testDrop > 0 && dice.nextDouble() < testDrop) return;
                assembler.add(b, len, now);
            }
            return;
        }
        if (type == Proto.WELCOME) {
            welcome(b, len, from, ch, now);
            return;
        }
        if (type == Proto.REFUSED) {
            if (len == 26 && Arrays.equals(Arrays.copyOfRange(b, 2, 10), nonce) && Proto.signedBy(linkMac, b, len, Proto.LONG_MAC)) {
                setState(b[1] == Proto.REFUSED_FULL ? "full" : "closed");
            }
            return;
        }
        if (type != Proto.PONG && type != Proto.CTRL_OUT) return;
        Mac m = sessionMac;
        if (m == null || len < Proto.SIGNED + Proto.MAC || Proto.i32(b, 1) != sid || !Proto.signedBy(m, b, len, Proto.MAC)) return;
        long counter = Proto.i32(b, 5) & 0xffffffffL;
        if (counter <= counterIn) return;
        counterIn = counter;
        lastHeard = now;
        pcAddr = from;          // the PC may answer from another address after a network change
        pcChannel = ch;
        int bodyLen = len - Proto.SIGNED - Proto.MAC;
        if (type == Proto.PONG && bodyLen >= 16) {
            double sent = Proto.f64(b, Proto.SIGNED), pcTime = Proto.f64(b, Proto.SIGNED + 8);
            double r = now - sent;
            rtt = Double.isNaN(rtt) ? r : rtt * 0.7 + r * 0.3;
            bestRtt += 0.5;     // let a newer measurement win over time
            if (r <= bestRtt) {
                bestRtt = r;
                offset = pcTime - (sent + r / 2);
            }
            if (!"live".equals(state)) setState("live");
        } else if (type == Proto.CTRL_OUT) {
            listener.onCtrl(new String(b, Proto.SIGNED, bodyLen, java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    private void welcome(byte[] b, int len, SocketAddress from, DatagramChannel ch, double now) {
        if (sid != 0 || len < 40 || b[1] != Proto.VERSION) return;
        if (!Arrays.equals(Arrays.copyOfRange(b, 7, 15), nonce) || !Proto.signedBy(linkMac, b, len, Proto.LONG_MAC)) return;
        int nameLen = b[23] & 0xff;
        if (24 + nameLen + Proto.LONG_MAC != len) return;
        byte[] pcNonce = Arrays.copyOfRange(b, 15, 23);
        sessionMac = Proto.mac(Proto.sessionKey(linkKey, nonce, pcNonce));
        synchronized (this) {
            counterOut = 0;
        }
        counterIn = 0;
        pcAddr = from;
        pcChannel = ch;
        sid = Proto.i32(b, 2);
        lastHeard = now;
        pings = 0;
        nextPing = now;
        nextReport = now + 100;
        nextStats = now + 1000;
        transitMin = Double.NaN;
        String host = new String(b, 24, nameLen, java.nio.charset.StandardCharsets.UTF_8);
        String where = from instanceof InetSocketAddress ? ((InetSocketAddress) from).getAddress().getHostAddress()
                + ":" + ((InetSocketAddress) from).getPort() : String.valueOf(from);
        listener.onWelcome(b[6] & 0xff, host, where);
    }

    private void upkeep(double now) {
        if (sid == 0) {
            if (helloSoon) {
                helloSoon = false;
                nextHello = now;
            }
            if (now >= nextHello) {
                sendHello();
                helloCount++;
                nextHello = now + (helloCount < 8 ? 250 : 1000);
            }
            if (!saidNotFound && now - lookingSince > 5000) {
                saidNotFound = true;
                setState("notfound");
            }
            return;
        }
        assembler.tick(now);
        if (now - lastHeard > 3000) {
            setState("lost");
            beginLooking(now);
            return;
        }
        if (now >= nextPing) {
            byte[] t = new byte[8];
            Proto.putF64(t, 0, now);
            sendSigned(Proto.PING, t, 8);
            nextPing = now + (++pings < 6 ? 100 : 500);
        }
        if (now >= nextReport) {
            report();
            nextReport = now + 100;
        }
        if (now >= nextStats) {
            stats(now);
            nextStats = now + 1000;
        }
    }

    // -- frames and timing --------------------------------------------------------------

    @Override
    public void frame(Assembler.Frame f) {
        // Time from sending to arriving, in mixed clocks: only its changes mean anything.
        double transit = f.doneAt - (f.captured + f.pcMs);
        if (Double.isNaN(transitMin) || transit < transitMin) transitMin = transit;
        else transitMin += 0.02;    // slowly forget, in case the clocks drift apart
        queue = queue * 0.7 + (transit - transitMin) * 0.3;
        listener.onFrame(f);
    }

    /** When the decoder handed a frame to the screen. Decoder thread. */
    void shown(Assembler.Frame f, double at) {
        if (Double.isNaN(offset)) return;
        double captured = unwrap(f.captured, at) - offset;
        synchronized (shownLock) {
            shownTotal++;
            shownN++;
            sumVideo += at - captured;
            sumPc += f.pcMs;
            sumTravel += f.doneAt - (captured + f.pcMs);
            sumPhone += at - f.doneAt;
        }
    }

    /** The PC's 32-bit millisecond count back to a full one, from roughly what it is now. */
    private double unwrap(long captured, double phoneNow) {
        double pcNow = phoneNow + offset;
        long back = ((long) pcNow - captured) & 0xffffffffL;
        if (back > 0x80000000L) back -= 0x100000000L;
        return pcNow - back;
    }

    private void report() {
        Assembler a = assembler;
        byte[] r = new byte[Proto.REPORT_SIZE];
        long shown;
        synchronized (shownLock) {
            shown = shownTotal;
        }
        Proto.put32(r, 0, (int) shown);
        Proto.put32(r, 4, (int) a.framesLost);
        Proto.put32(r, 8, (int) a.piecesGot);
        Proto.put32(r, 12, (int) a.piecesMissing);
        Proto.put32(r, 16, (int) a.piecesFixed);
        Proto.put32(r, 20, (int) a.bytes);
        Proto.put16(r, 24, (int) Math.max(-32000, Math.min(32000, Math.round(queue))));
        Proto.put16(r, 26, (int) Math.max(0, Math.min(65535, Math.round(lastPhone))));
        boolean wantKey = a.needsKey() || decoderWantsKey;
        decoderWantsKey = false;
        r[28] = (byte) (wantKey ? 1 : 0);
        r[29] = (byte) slowCount;
        Proto.put16(r, 30, Double.isNaN(rtt) ? 0 : (int) Math.min(65535, Math.round(rtt)));
        Proto.put16(r, 32, (int) Math.max(0, Math.min(65535, Math.round(lastVideo))));
        sendSigned(Proto.REPORT, r, r.length);
    }

    private void stats(double now) {
        int n;
        double video, pc, travel, phone;
        synchronized (shownLock) {
            n = shownN;
            video = n > 0 ? sumVideo / n : Double.NaN;
            pc = n > 0 ? sumPc / n : Double.NaN;
            travel = n > 0 ? sumTravel / n : Double.NaN;
            phone = n > 0 ? sumPhone / n : Double.NaN;
            shownN = 0;
            sumVideo = sumPc = sumTravel = sumPhone = 0;
        }
        if (n > 0) {
            lastVideo = video;
            lastPhone = phone;
        }
        Assembler a = assembler;
        long bytes = a.bytes - statBytes, got = a.piecesGot - statGot, missing = a.piecesMissing - statMissing;
        long fixed = a.piecesFixed - statFixed, lost = a.framesLost - statLost;
        statBytes = a.bytes;
        statGot = a.piecesGot;
        statMissing = a.piecesMissing;
        statFixed = a.piecesFixed;
        statLost = a.framesLost;
        StringBuilder s = new StringBuilder("{");
        num(s, "fps", n);
        num(s, "delay", video);
        num(s, "pc", pc);
        num(s, "travel", travel);
        num(s, "phone", phone);
        num(s, "controls", rtt);
        num(s, "mbps", bytes * 8 / 1e6);
        num(s, "loss", got + missing > 0 ? 100.0 * missing / (got + missing) : 0);
        num(s, "fixed", fixed);
        num(s, "lostFrames", lost);
        num(s, "queue", queue);
        s.setLength(s.length() - 1);
        listener.onStats(s.append('}').toString());
    }

    private static void num(StringBuilder s, String k, double v) {
        s.append('"').append(k).append("\":");
        if (Double.isNaN(v) || Double.isInfinite(v)) s.append("null");
        else s.append(Math.round(v * 10) / 10.0);
        s.append(',');
    }
}
