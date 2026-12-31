using System;
using System.Collections.Generic;
using System.Net;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Threading;

/// <summary>
/// The fast lane to the TV: one UDP socket carrying picture and sound in Google Cast's streaming
/// format. The TV reports back many times a second which frames it has and which pieces it missed,
/// and only those pieces go out again.
/// </summary>
sealed class Link : IDisposable
{
    [StructLayout(LayoutKind.Sequential)] struct QosVersion { public ushort Major, Minor; }
    [DllImport("qwave.dll", SetLastError = true)] static extern bool QOSCreateHandle(ref QosVersion v, out IntPtr handle);
    [DllImport("qwave.dll", SetLastError = true)] static extern bool QOSCloseHandle(IntPtr handle);
    [DllImport("qwave.dll", SetLastError = true)] static extern bool QOSAddSocketToFlow(IntPtr handle, IntPtr socket, byte[] address, int type, uint flags, ref uint flow);

    readonly Socket socket;
    readonly IntPtr qos;
    readonly Thread receiver, keeper;
    readonly List<CastStream> streams = new List<CastStream>();
    volatile bool closing;
    /// <summary>A packet's round trip to the TV, in milliseconds.</summary>
    public double RoundTrip = 5;

    public Link(string address, int port)
    {
        socket = new Socket(AddressFamily.InterNetwork, SocketType.Dgram, ProtocolType.Udp) { SendBufferSize = 4 << 20, ReceiveBufferSize = 1 << 20 };
        socket.IOControl(-1744830452, new byte[4], null);       // a "port unreachable" shouldn't break the socket
        socket.Connect(new IPEndPoint(IPAddress.Parse(address), port));
        // Marks the packets as live video, which Wi-Fi sends ahead of downloads
        try
        {
            var v = new QosVersion { Major = 1 };
            uint flow = 0;
            if (QOSCreateHandle(ref v, out qos)) QOSAddSocketToFlow(qos, socket.Handle, null, 3, 2, ref flow);
        }
        catch (DllNotFoundException) { }
        receiver = new Thread(Receive) { IsBackground = true, Name = "From TV", Priority = ThreadPriority.Highest };
        keeper = new Thread(Keep) { IsBackground = true, Name = "Reports", Priority = ThreadPriority.AboveNormal };
    }

    public void Add(CastStream s) { streams.Add(s); s.Link = this; }
    public void Start() { foreach (var s in streams) s.Report(); receiver.Start(); keeper.Start(); }

    public void Send(byte[] packet, int length)
    {
        try { socket.Send(packet, 0, length, SocketFlags.None); }
        catch (SocketException) { }         // lost like any other packet; the TV will ask again
        catch (ObjectDisposedException) { }
    }

    void Receive()
    {
        var b = new byte[4096];
        while (!closing)
        {
            int n;
            try { n = socket.Receive(b); }
            catch (SocketException) { if (closing) return; Thread.Sleep(5); continue; }
            catch (ObjectDisposedException) { return; }
            try { Parse(b, n); } catch (IndexOutOfRangeException) { }
        }
    }

    static uint U32(byte[] b, int i) { return (uint)(b[i] << 24 | b[i + 1] << 16 | b[i + 2] << 8 | b[i + 3]); }

    void Parse(byte[] b, int n)
    {
        for (int at = 0; at + 8 <= n;)
        {
            int kind = b[at + 1], sub = b[at] & 31, size = ((b[at + 2] << 8 | b[at + 3]) + 1) * 4;
            if (b[at] >> 6 != 2 || at + size > n) return;
            if (kind == 201 || kind == 200)             // receiver report: tells the round trip
            {
                int block = at + (kind == 201 ? 8 : 28);
                for (int i = 0; i < sub && block + 24 <= at + size; i++, block += 24)
                {
                    uint last = U32(b, block + 16), held = U32(b, block + 20);
                    if (last == 0) continue;
                    double ms = (uint)(CastStream.Ntp(Clock.Now) >> 16) - last - held;
                    ms = ms * 1000 / 65536;
                    if (ms >= 0 && ms < 2000) RoundTrip += (ms - RoundTrip) * 0.2;
                }
            }
            else if (kind == 206 && size >= 12)
            {
                uint about = U32(b, at + 8);
                foreach (var s in streams)
                    if (s.Ssrc == about)
                    {
                        if (sub == 1) s.KeyWanted();
                        else if (sub == 15 && size >= 20 && U32(b, at + 12) == 0x43415354) s.Feedback(b, at + 16, at + size);   // "CAST"
                    }
            }
            at += size;
        }
    }

    void Keep()
    {
        long report = 0;
        while (!closing)
        {
            long now = Clock.Now;
            bool due = now > report;
            if (due) report = now + 200 * Clock.Ms;
            foreach (var s in streams) { if (due) s.Report(); s.Nudge(now); }
            Thread.Sleep(5);
        }
    }

    public void Dispose()
    {
        closing = true;
        socket.Close();
        if (qos != IntPtr.Zero) QOSCloseHandle(qos);
        if (receiver.IsAlive) receiver.Join(500);
        if (keeper.IsAlive) keeper.Join(500);
    }
}

/// <summary>One stream (picture or sound) to the TV.</summary>
sealed class CastStream
{
    sealed class Frame
    {
        public long Id, Sent;
        public byte[][] Packets;
        public int[] Lengths;
        public long[] SentAt;
        public int Count, Bytes;
    }

    const int PacketSize = 1472, MaxFrames = 110;

    static readonly RandomNumberGenerator random = RandomNumberGenerator.Create();
    readonly int payloadType, rate;
    readonly long start;
    readonly byte[] key = new byte[16], mask = new byte[16], counter = new byte[16], pad = new byte[16 * 256], counters = new byte[16 * 256];
    readonly ICryptoTransform aes;
    readonly Dictionary<long, Frame> flying = new Dictionary<long, Frame>();
    readonly Stack<byte[]> spare = new Stack<byte[]>();
    readonly object gate = new object();
    long nextId, acked = -1, lastFeedback, lastRtp = -1;
    ushort sequence;
    uint packets, octets;
    int delay, announce;
    int keyWanted;

    public readonly uint Ssrc;
    public Link Link;
    /// <summary>Shifts when the TV plays this stream, in clock ticks. Positive is later.</summary>
    public long Shift;

    // For the numbers on screen and for adapting the bitrate
    public long BytesSent, PacketsSent, PacketsResent, FramesSent, KeysAsked;
    public double AckMs;                    // from sending a frame to the TV confirming it
    public volatile int TvDelay;            // the delay the TV says it's playing at
    public bool Alive { get { return Interlocked.Read(ref lastFeedback) != 0; } }
    public long LastFeedback { get { return Interlocked.Read(ref lastFeedback); } }

    public CastStream(int payloadType, int rate, uint ssrc, long start, int delay)
    {
        this.payloadType = payloadType; this.rate = rate; this.start = start; this.delay = delay; Ssrc = ssrc;
        random.GetBytes(key); random.GetBytes(mask);
        var a = Aes.Create();
        a.Mode = CipherMode.ECB; a.Padding = PaddingMode.None;
        aes = a.CreateEncryptor(key, null);
    }

    public string Key { get { return Hex(key); } }
    public string Mask { get { return Hex(mask); } }
    static string Hex(byte[] b) { return BitConverter.ToString(b).Replace("-", "").ToLowerInvariant(); }

    /// <summary>How long the TV waits before showing a frame. Can change while streaming.</summary>
    public int Delay
    {
        get { return delay; }
        set { lock (gate) if (delay != value) { delay = value; announce = 20; } }
    }

    /// <summary>Age of the oldest frame the TV hasn't confirmed, in milliseconds.</summary>
    public double Waiting
    {
        get
        {
            lock (gate)
            {
                Frame f;
                return flying.TryGetValue(acked + 1, out f) ? (Clock.Now - f.Sent) / (double)Clock.Ms : 0;
            }
        }
    }

    public bool Full { get { lock (gate) return nextId - acked > MaxFrames; } }
    public void KeyWanted() { KeysAsked++; Interlocked.Exchange(ref keyWanted, 1); }
    public bool TakeKeyWanted() { return Interlocked.Exchange(ref keyWanted, 0) != 0; }

    /// <summary>Sends one encoded frame. Called from one thread only.</summary>
    public void Send(byte[] data, int length, bool isKey, long rtp)
    {
        Frame f;
        lock (gate)
        {
            if (rtp <= lastRtp) rtp = lastRtp + 1;
            lastRtp = rtp;
            f = new Frame { Id = nextId++, Bytes = length };
            bool extension = announce > 0;
            if (extension) announce--;
            int header = 12 + 7 + (extension ? 4 : 0), room = PacketSize - header;
            f.Count = Math.Max(1, (length + room - 1) / room);
            f.Packets = new byte[f.Count][]; f.Lengths = new int[f.Count]; f.SentAt = new long[f.Count];
            uint ts = (uint)rtp;
            StartCipher(f.Id);
            for (int i = 0, at = 0; i < f.Count; i++)
            {
                byte[] p = spare.Count > 0 ? spare.Pop() : new byte[PacketSize];
                int n = Math.Min(room, length - at), last = f.Count - 1;
                p[0] = 0x80;
                p[1] = (byte)(payloadType | (i == last ? 0x80 : 0));
                // 2, 3: sequence number, filled in at sending
                p[4] = (byte)(ts >> 24); p[5] = (byte)(ts >> 16); p[6] = (byte)(ts >> 8); p[7] = (byte)ts;
                p[8] = (byte)(Ssrc >> 24); p[9] = (byte)(Ssrc >> 16); p[10] = (byte)(Ssrc >> 8); p[11] = (byte)Ssrc;
                p[12] = (byte)((isKey ? 0x80 : 0) | 0x40 | (extension ? 1 : 0));
                p[13] = (byte)f.Id;
                p[14] = (byte)(i >> 8); p[15] = (byte)i;
                p[16] = (byte)(last >> 8); p[17] = (byte)last;
                p[18] = (byte)(isKey ? f.Id : f.Id - 1);
                if (extension) { p[19] = 1 << 2; p[20] = 2; p[21] = (byte)(delay >> 8); p[22] = (byte)delay; }
                Cipher(data, at, p, header, n);
                f.Packets[i] = p; f.Lengths[i] = header + n;
                at += n;
            }
            f.Sent = Clock.Now;
            flying[f.Id] = f;
            FramesSent++;
        }
        // A burst faster than the Wi-Fi can take gets dropped somewhere on the way, so big frames go
        // out in small groups
        for (int i = 0; i < f.Count; i++)
        {
            if (i > 0 && i % 24 == 0) { long until = Clock.Now + Clock.Ms / 2; while (Clock.Now < until) Thread.SpinWait(50); }
            lock (gate) if (f.Packets != null) Transmit(f, i, false);
        }
    }

    void Transmit(Frame f, int i, bool again)
    {
        byte[] p = f.Packets[i];
        p[2] = (byte)(sequence >> 8); p[3] = (byte)sequence;
        sequence++;
        f.SentAt[i] = Clock.Now;
        Link.Send(p, f.Lengths[i]);
        packets++; octets += (uint)(f.Lengths[i] - 12);
        PacketsSent++; BytesSent += f.Lengths[i];
        if (again) PacketsResent++;
    }

    // AES-128 in counter mode. The counter starts from the frame's number mixed with the secret mask.
    int padAt;
    void StartCipher(long id)
    {
        Array.Clear(counter, 0, 16);
        counter[8] = (byte)(id >> 24); counter[9] = (byte)(id >> 16); counter[10] = (byte)(id >> 8); counter[11] = (byte)id;
        for (int i = 0; i < 16; i++) counter[i] ^= mask[i];
        padAt = pad.Length;
    }

    void Cipher(byte[] from, int at, byte[] to, int into, int n)
    {
        for (int i = 0; i < n; i++)
        {
            if (padAt == pad.Length)
            {
                for (int c = 0; c < counters.Length; c += 16)
                {
                    Buffer.BlockCopy(counter, 0, counters, c, 16);
                    for (int k = 15; k >= 0 && ++counter[k] == 0; k--) { }
                }
                aes.TransformBlock(counters, 0, counters.Length, pad, 0);
                padAt = 0;
            }
            to[into + i] = (byte)(from[at + i] ^ pad[padAt++]);
        }
    }

    /// <summary>The TV's report: everything up to a frame has arrived, and these pieces are missing.</summary>
    public void Feedback(byte[] b, int at, int end)
    {
        long now = Clock.Now;
        Interlocked.Exchange(ref lastFeedback, now);
        lock (gate)
        {
            long upTo = Expand(b[at]);
            int losses = b[at + 1];
            TvDelay = b[at + 2] << 8 | b[at + 3];
            if (upTo > acked && upTo < nextId)
            {
                Frame newest;
                if (flying.TryGetValue(upTo, out newest)) AckMs += ((now - newest.Sent) / (double)Clock.Ms - AckMs) * 0.1;
                for (long id = acked + 1; id <= upTo; id++) Drop(id);
                acked = upTo;
            }
            at += 4;
            for (int i = 0; i < losses && at + 4 <= end; i++, at += 4)
            {
                Frame f;
                if (!flying.TryGetValue(Expand(b[at]), out f)) continue;
                int packet = b[at + 1] << 8 | b[at + 2], more = b[at + 3];
                if (packet == 0xFFFF) { for (int p = 0; p < f.Count; p++) Again(f, p, now); continue; }
                Again(f, packet, now);
                for (int bit = 0; bit < 8; bit++) if ((more >> bit & 1) != 0) Again(f, packet + 1 + bit, now);
            }
        }
    }

    // The TV repeats its list until the pieces arrive, so one that's still on its way isn't sent twice
    void Again(Frame f, int packet, long now)
    {
        if (packet >= f.Count || f.SentAt[packet] == 0) return;
        if (now - f.SentAt[packet] < (long)(Math.Max(4, Link.RoundTrip * 1.2) * Clock.Ms)) return;
        Transmit(f, packet, true);
    }

    void Drop(long id)
    {
        Frame f;
        if (!flying.TryGetValue(id, out f)) return;
        flying.Remove(id);
        if (spare.Count < 1024) foreach (var p in f.Packets) spare.Push(p);
        f.Packets = null;
    }

    long Expand(byte low)       // only the low 8 bits of a frame's number travel
    {
        long newest = nextId - 1, id = newest & ~255L | low;
        return id > newest ? id - 256 : id;
    }

    /// <summary>If the very end of a frame got lost, the TV can't know it's missing. When it has gone
    /// quiet, the last piece goes out again to make it look.</summary>
    public void Nudge(long now)
    {
        lock (gate)
        {
            Frame f;
            if (nextId == 0 || !flying.TryGetValue(nextId - 1, out f)) return;
            int last = f.Count - 1;
            long quiet = (long)(Math.Max(20, Link.RoundTrip * 2) * Clock.Ms);
            if (f.SentAt[last] != 0 && now - f.SentAt[last] > quiet && now - lastFeedback > quiet) Transmit(f, last, true);
        }
    }

    static readonly long ntpBase = (DateTime.UtcNow.Ticks - new DateTime(1900, 1, 1, 0, 0, 0, DateTimeKind.Utc).Ticks) - Clock.Now;
    public static ulong Ntp(long time)
    {
        ulong t = (ulong)(time + ntpBase);
        return (t / 10000000) << 32 | (t % 10000000 << 32) / 10000000;
    }

    public long RtpAt(long time) { return (long)((time - start) * (double)rate / Clock.Second); }

    /// <summary>Tells the TV how the stream's clock lines up with real time.</summary>
    public void Report()
    {
        long now = Clock.Now;
        ulong ntp = Ntp(now);
        uint rtp = (uint)RtpAt(now - Interlocked.Read(ref Shift));
        var p = new byte[28];
        p[0] = 0x80; p[1] = 200; p[3] = 6;
        for (int i = 0; i < 4; i++)
        {
            int s = 24 - 8 * i;
            p[4 + i] = (byte)(Ssrc >> s);
            p[8 + i] = (byte)(ntp >> (s + 32)); p[12 + i] = (byte)(ntp >> s);
            p[16 + i] = (byte)(rtp >> s); p[20 + i] = (byte)(packets >> s); p[24 + i] = (byte)(octets >> s);
        }
        Link.Send(p, 28);
    }
}
