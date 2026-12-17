package com.chintanart.couch;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

        /** {"nonce", "cands": where the PC can reach this phone, "relay": how the relay is doing},
         *  for the page to pass to the PC over the relays. When it changes. */
        void onCands(String json);

        /** A SOUND packet from the PC: b[0..len). On the network thread; b is reused afterwards. */
        void onSound(byte[] b, int len);
    }

    /** Lets the Android side raise the network thread's priority. */
    static volatile Runnable threadSetup;
    /** Tests only: the share of video packets to throw away, as a bad network would. */
    static volatile double testDrop;
    private final java.util.Random dice = new java.util.Random();

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String[][] STUN = {{"stun.l.google.com", "19302"}, {"stun.cloudflare.com", "3478"}};
    /** How long to try reaching the PC directly before going through the relay too. */
    private static final double RELAY_AFTER = 2000;

    private final String clientId, name, device;
    private final Mac linkMac;
    private final byte[] linkKey;
    /** Where the PC may be: where it was last time, or what its host page said over the relays. */
    private final List<InetSocketAddress> hints;
    /** Every address on this Wi-Fi, for when the router drops broadcasts (many do). */
    private volatile List<InetSocketAddress> sweep = Collections.emptyList();
    private volatile boolean helloSoon, broadcast = true;
    /** Tests: "internet" knocks on internet addresses only ("internet4": IPv4 ones), "turn" only
     *  through the relay. */
    private volatile String only = "";

    // Over the internet.
    private volatile List<InetSocketAddress> stunServers = Collections.emptyList();
    private final Map<ByteBuffer, Boolean> stunAsked = new HashMap<>();
    private InetSocketAddress publicV4;
    private volatile Turn turn, turnNext;
    private volatile String turnWanted = "", turnTrouble;
    /** Our addresses the PC knocked toward lately, as its host page said. Until it has, nothing
     *  goes to its IPv4 internet address: some routers, hit from outside first, then refuse to let
     *  the PC's own knock out that way (measured on a Xiaomi router). */
    private volatile Set<String> knocked = Collections.emptySet();
    /** Where the PC's knocks came from: its router lets us through there. */
    private final List<SocketAddress> opened = new ArrayList<>();
    private double nextStun, nextCands, nextTurnTick;
    private String candsSaid = "";
    private int port4, port6;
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
    // Hitches: moments the picture came late or stood still, and where the time went.
    private static final double HITCH_MS = 80, STILL_MS = 200;
    private static final String[] HITCH = {"network", "PC", "phone", "lost"};
    private final int[] hitches = new int[4];
    private double baseVideo = Double.NaN, basePc, baseTravel, basePhone, lastShownAt = Double.NaN;
    private boolean inHitch;
    private long lostSeen;
    private int lastHitch = -1;
    private double lastHitchMs;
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

    /** Which of our addresses the PC has knocked toward ("ip:port"), from any thread. */
    void pcKnocked(List<String> ours) {
        knocked = new HashSet<>(ours);
        helloSoon = true;
    }

    /** Tests only: "internet" or "turn" (see the field). */
    void setOnly(String s) {
        only = s == null ? "" : s;
    }

    /** A TURN relay to fall back on, from any thread. Its name is looked up on a thread of its own. */
    void setRelay(final String host, final int port, final String user, final String pass) {
        final String id = host + ":" + port + " " + user + " " + pass.hashCode();
        if (id.equals(turnWanted)) return;
        turnWanted = id;
        turnTrouble = null;
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    InetSocketAddress a = Turn.resolve(host, port);
                    if (id.equals(turnWanted)) turnNext = new Turn(a, user, pass);
                } catch (IOException e) {
                    turnTrouble = "can't find " + host;
                }
            }
        }, "couch-relay-lookup");
        t.setDaemon(true);
        t.start();
    }

    private void lookUpStun() {
        Thread t = new Thread(new Runnable() {
            public void run() {
                List<InetSocketAddress> out = new ArrayList<>();
                for (String[] s : STUN) {
                    try {
                        out.add(Turn.resolve(s[0], Integer.parseInt(s[1])));
                    } catch (IOException ignored) {
                        // no internet, or no name lookups: the other one may work
                    }
                }
                stunServers = out;
            }
        }, "couch-stun-lookup");
        t.setDaemon(true);
        t.start();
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
        if (sid == 0 || m == null || to == null) return;
        byte[] p = new byte[Proto.SIGNED + len + Proto.MAC];
        p[0] = (byte) type;
        Proto.put32(p, 1, sid);
        Proto.put32(p, 5, ++counterOut);
        System.arraycopy(body, 0, p, Proto.SIGNED, len);
        Proto.signInto(m, p, Proto.SIGNED + len, Proto.MAC);
        sendTo(p, to);
    }

    /** Straight there, or through the relay. Any thread. */
    private void sendTo(byte[] p, SocketAddress to) {
        try {
            if (to instanceof Turn.Via) {
                Turn t = turn;
                DatagramChannel ch = v4;
                if (t != null && ch != null) t.send(ch, ((Turn.Via) to).peer, p, 0, p.length);
                return;
            }
            DatagramChannel ch = ((InetSocketAddress) to).getAddress() instanceof Inet4Address ? v4 : v6;
            if (ch != null) ch.send(ByteBuffer.wrap(p), to);
        } catch (IOException ignored) {
            // no network right now, or not that kind: the next one may get through
        }
    }

    private static String text(InetSocketAddress a) {
        return Turn.describe(Collections.singletonList(a)).get(0);
    }

    /** An IPv4 address out on the internet: not this network's. */
    private static boolean isInternet4(InetAddress ip) {
        return ip instanceof Inet4Address && !(ip.isSiteLocalAddress() || ip.isLoopbackAddress() || ip.isLinkLocalAddress());
    }

    /** Tests: which ways of reaching the PC count. */
    private boolean allowed(SocketAddress a) {
        String o = only;
        if (o.isEmpty()) return true;
        if (a instanceof Turn.Via) return true;
        if ("turn".equals(o)) return false;
        InetAddress ip = ((InetSocketAddress) a).getAddress();
        if ("internet4".equals(o) && !(ip instanceof Inet4Address)) return false;
        return !(ip.isSiteLocalAddress() || ip.isLoopbackAddress() || ip.isLinkLocalAddress()
                || (ip instanceof Inet6Address && (ip.getAddress()[0] & 0xfe) == 0xfc));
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
        List<SocketAddress> to2 = targets(now());
        // Knock on every address now and then too: soon after starting, then every third round.
        if (helloCount == 2 || (helloCount > 2 && helloCount % 3 == 0)) to2.addAll(sweep);
        for (SocketAddress to : to2) {
            if (allowed(to)) sendTo(p, to);
        }
    }

    private static byte[] cut(String s) {
        byte[] b = Proto.utf8(s == null ? "" : s);
        return b.length <= 64 ? b : Arrays.copyOf(b, 64);
    }

    /** Where to look for the PC: where its knocks came from, where it was last time, what its host
     *  page said; through the relay after a while; then everyone on this network. */
    private List<SocketAddress> targets(double now) {
        Turn t = turn;
        boolean go = "turn".equals(only) || now - lookingSince > RELAY_AFTER;
        Set<String> k = knocked;
        boolean direct4 = publicV4 != null && k.contains(text(publicV4)) || t != null && t.mapped != null && k.contains(text(t.mapped));
        InetSocketAddress relayed = t == null ? null : t.relayed;
        boolean relay = go && relayed != null && k.contains(text(relayed));
        List<SocketAddress> out = new ArrayList<>();
        for (SocketAddress a : opened) {              // proven: the PC's knock came from there
            if (go || !(a instanceof Turn.Via)) out.add(a);
        }
        List<SocketAddress> maybe = new ArrayList<>();
        if (pcAddr != null) maybe.add(pcAddr);
        maybe.addAll(hints);
        if (relayed != null) {
            for (InetSocketAddress h : hints) {
                if (!(h.getAddress() instanceof Inet4Address)) continue;
                t.permit(h.getAddress());                 // so the PC's knock can reach us there
                maybe.add(t.via(h));
            }
        }
        for (SocketAddress a : maybe) {
            if (!out.contains(a) && (a instanceof Turn.Via ? relay : direct4 || !isInternet4(((InetSocketAddress) a).getAddress()))) out.add(a);
        }
        if (!broadcast || !only.isEmpty()) return out;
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
            port4 = ((InetSocketAddress) v4.getLocalAddress()).getPort();
            v4.configureBlocking(false);
            v4.register(selector, SelectionKey.OP_READ);
            try {
                v6 = DatagramChannel.open(StandardProtocolFamily.INET6);
                v6.setOption(StandardSocketOptions.SO_RCVBUF, 4 << 20);
                v6.bind(new InetSocketAddress(InetAddress.getByName("::"), 0));
                port6 = ((InetSocketAddress) v6.getLocalAddress()).getPort();
                v6.configureBlocking(false);
                v6.register(selector, SelectionKey.OP_READ);
            } catch (IOException | UnsupportedOperationException e) {
                v6 = null;
            }
            lookUpStun();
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
                        int n = buf.position();
                        double t = now();
                        Turn tr = turn;
                        if (ch == v4 && tr != null && from.equals(tr.server)) {
                            n = tr.receive(v4, a, n, t);            // the relay's own, or the PC's through it
                            if (n >= 0) handle(a, n, tr.lastFrom, t);
                        } else if (ch == v4 && stunServers.contains(from)) {
                            stunAnswer(a, n);
                        } else {
                            handle(a, n, from, t);
                        }
                        buf.clear();
                    }
                }
                upkeep(now());
            }
        } catch (IOException e) {
            listener.onState("closed");
        } finally {
            if (sayBye) sendSigned(Proto.BYE, new byte[0], 0);    // so the PC frees the controller at once
            Turn t = turn;
            if (t != null && v4 != null) t.close(v4);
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
        knocked = Collections.emptySet();       // the PC knocks again for the new attempt
        nextHello = now;
        nextStun = now;
        nextCands = now;
        helloCount = 0;
        saidNotFound = false;
        setState("looking");
    }

    private void setState(String s) {
        if (s.equals(state)) return;
        state = s;
        listener.onState(s);
    }

    private void handle(byte[] b, int len, SocketAddress from, double now) {
        if (len < 1 || !allowed(from)) return;
        int type = b[0] & 0xff;
        if (type == Proto.VIDEO) {
            if (sid != 0 && from.equals(pcAddr)) {
                lastHeard = now;
                if (testDrop > 0 && dice.nextDouble() < testDrop) return;
                assembler.add(b, len, now);
            }
            return;
        }
        if (type == Proto.SOUND) {
            if (sid != 0 && from.equals(pcAddr)) listener.onSound(b, len);
            return;
        }
        if (type == Proto.WELCOME) {
            welcome(b, len, from, now);
            return;
        }
        if (type == Proto.PUNCH) {
            // The PC opened its router toward us: knock back from where it came.
            if (sid == 0 && len == 10 + Proto.LONG_MAC && b[1] == Proto.VERSION
                    && Arrays.equals(Arrays.copyOfRange(b, 2, 10), nonce) && Proto.signedBy(linkMac, b, len, Proto.LONG_MAC)) {
                if (!opened.contains(from)) {
                    if (opened.size() >= 8) opened.remove(0);
                    opened.add(from);
                    helloSoon = true;
                }
                Turn t = turn;
                if (from instanceof Turn.Via && t != null) t.bind(((Turn.Via) from).peer);
            }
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

    private void welcome(byte[] b, int len, SocketAddress from, double now) {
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
        Turn tr = turn;
        if (from instanceof Turn.Via && tr != null) tr.bind(((Turn.Via) from).peer);
        sid = Proto.i32(b, 2);
        lastHeard = now;
        pings = 0;
        nextPing = now;
        nextReport = now + 100;
        nextStats = now + 1000;
        transitMin = Double.NaN;
        String host = new String(b, 24, nameLen, java.nio.charset.StandardCharsets.UTF_8);
        String where = from instanceof InetSocketAddress ? Turn.describe(Collections.singletonList((InetSocketAddress) from)).get(0)
                : String.valueOf(from);
        listener.onWelcome(b[6] & 0xff, host, where);
    }

    private void upkeep(double now) {
        relayUpkeep(now);
        if (sid == 0) {
            if (v4 != null && now >= nextStun && !stunServers.isEmpty()) askStun(now);
            if (now >= nextCands) {
                nextCands = now + 500;
                sayCands();
            }
            if (helloSoon) {
                helloSoon = false;
                nextHello = now;
            }
            if (now >= nextHello) {
                sendHello();
                helloCount++;
                nextHello = now + (helloCount < 8 ? 250 : 1000);
            }
            if (!saidNotFound && now - lookingSince > 8000) {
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

    // -- over the internet ---------------------------------------------------------------

    private void relayUpkeep(double now) {
        Turn next = turnNext;
        // A new relay login (they change now and then) waits while the old relay carries the game.
        if (next != null && v4 != null && !(sid != 0 && pcAddr instanceof Turn.Via)) {
            turnNext = null;
            Turn old = turn;
            if (old != null) old.close(v4);
            turn = next;
            next.start(v4, now);
        }
        Turn t = turn;
        if (t != null && v4 != null && now >= nextTurnTick) {
            nextTurnTick = now + 50;
            boolean had = t.relayed != null;
            int granted = t.granted;
            if (had && sid == 0) {
                for (InetSocketAddress h : hints) t.permit(h.getAddress());    // before the first knock
            }
            t.tick(v4, now);
            if (sid == 0 && (!had && t.relayed != null || t.granted != granted)) helloSoon = true;
        }
    }

    /** Asks public STUN servers which address this phone has on the internet. */
    private void askStun(double now) {
        if (stunAsked.size() > 20) stunAsked.clear();
        for (InetSocketAddress s : stunServers) {
            byte[] tid = Turn.tid();
            stunAsked.put(ByteBuffer.wrap(tid), Boolean.TRUE);
            try {
                v4.send(ByteBuffer.wrap(Turn.binding(tid)), s);
            } catch (IOException ignored) {
                // asked again soon
            }
        }
        nextStun = now + (publicV4 == null ? 1000 : 20000);
    }

    private void stunAnswer(byte[] b, int len) {
        if (Turn.type(b, len) != (Turn.BINDING | Turn.SUCCESS)) return;
        if (stunAsked.remove(ByteBuffer.wrap(b, 8, 12).slice()) == null) return;
        InetSocketAddress m = Turn.address(b, len, Turn.A_MAPPED);
        if (m != null) publicV4 = m;
    }

    /** Where the PC can reach this phone, for the page to pass on. */
    private void sayCands() {
        List<InetSocketAddress> v4s = new ArrayList<>(), v6s = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress ip : Collections.list(ni.getInetAddresses())) {
                    if (ip.isLoopbackAddress() || ip.isLinkLocalAddress() || ip.isAnyLocalAddress()) continue;
                    if (ip instanceof Inet4Address && port4 > 0) v4s.add(new InetSocketAddress(ip, port4));
                    else if (ip instanceof Inet6Address && port6 > 0 && !ip.isSiteLocalAddress() && (ip.getAddress()[0] & 0xfe) != 0xfc && v6s.size() < 4) {
                        v6s.add(new InetSocketAddress(InetAddress.getByAddress(ip.getAddress()), port6));
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // no networks to list
        }
        Turn t = turn;
        List<InetSocketAddress> all = new ArrayList<>();
        if (publicV4 != null) all.add(publicV4);
        else if (t != null && t.mapped != null) all.add(t.mapped);
        all.addAll(v6s);
        if (t != null && t.relayed != null) all.add(t.relayed);
        for (InetSocketAddress a : v4s) {
            if (!all.contains(a) && all.size() < 12) all.add(a);
        }
        String relay = t == null ? (turnTrouble != null ? "failed: " + turnTrouble : turnWanted.isEmpty() ? "none" : "starting")
                : t.failed != null ? "failed: " + t.failed : t.relayed != null ? "ready" : "starting";
        StringBuilder s = new StringBuilder("{\"nonce\":\"");
        for (byte x : nonce) s.append(String.format("%02x", x & 0xff));
        s.append("\",\"relay\":\"").append(relay.replace("\\", "").replace("\"", "")).append("\",\"cands\":[");
        List<String> text = Turn.describe(all);
        for (int i = 0; i < text.size(); i++) s.append(i > 0 ? "," : "").append('"').append(text.get(i)).append('"');
        s.append("],\"heard\":[");      // where the PC's knocks came from
        for (int i = 0; i < opened.size(); i++) {
            SocketAddress o = opened.get(i);
            s.append(i > 0 ? "," : "").append('"').append(o instanceof InetSocketAddress
                    ? Turn.describe(Collections.singletonList((InetSocketAddress) o)).get(0) : String.valueOf(o)).append('"');
        }
        String json = s.append("]}").toString();
        if (!json.equals(candsSaid)) {
            candsSaid = json;
            listener.onCands(json);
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
        double video = at - captured, travel = f.doneAt - (captured + f.pcMs), phone = at - f.doneAt;
        synchronized (shownLock) {
            shownTotal++;
            shownN++;
            sumVideo += video;
            sumPc += f.pcMs;
            sumTravel += travel;
            sumPhone += phone;
            hitch(video, f.pcMs, travel, phone, at);
        }
    }

    /** Notices hitches and what caused them, for the stats. Under shownLock. */
    private void hitch(double video, double pc, double travel, double phone, double at) {
        long lost = assembler.framesLost;
        double gap = Double.isNaN(lastShownAt) ? 0 : at - lastShownAt;
        lastShownAt = at;
        if (Double.isNaN(baseVideo) || gap > 3000) {          // the start, or after a pause
            baseVideo = video;
            basePc = pc;
            baseTravel = travel;
            basePhone = phone;
            lostSeen = lost;
            return;
        }
        boolean late = video > baseVideo + HITCH_MS;
        // A pause alone isn't one: in frame generation mode the PC sends nothing while the
        // screen stands still. A pause after a lost frame is, and so is a late frame.
        if ((gap > STILL_MS && lost != lostSeen) || (late && !inHitch)) {
            int cause;
            if (lost != lostSeen) {
                cause = 3;                // a frame didn't make it: the picture waited for a fresh one
            } else {
                double net = travel - baseTravel, pcx = pc - basePc, ph = phone - basePhone;
                cause = net >= pcx && net >= ph ? 0 : pcx >= ph ? 1 : 2;
            }
            hitches[cause]++;
            lastHitch = cause;
            lastHitchMs = Math.max(video - baseVideo, gap);
        } else if (late && video - baseVideo > lastHitchMs) {
            lastHitchMs = video - baseVideo;
        }
        lostSeen = lost;
        inHitch = late || (inHitch && video > baseVideo + HITCH_MS / 2);
        if (!inHitch) {
            baseVideo += (video - baseVideo) * 0.05;
            basePc += (pc - basePc) * 0.05;
            baseTravel += (travel - baseTravel) * 0.05;
            basePhone += (phone - basePhone) * 0.05;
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
        synchronized (shownLock) {
            s.append("\"hitches\":{");
            for (int i = 0; i < HITCH.length; i++) s.append(i > 0 ? "," : "").append('"').append(HITCH[i]).append("\":").append(hitches[i]);
            s.append("},");
            if (lastHitch >= 0) {
                s.append("\"lastHitch\":\"").append(HITCH[lastHitch]).append("\",");
                num(s, "lastHitchMs", lastHitchMs);
            }
        }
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
