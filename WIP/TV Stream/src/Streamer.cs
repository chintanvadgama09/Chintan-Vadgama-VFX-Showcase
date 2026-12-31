using System;
using System.Collections;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Threading;

/// <summary>Everything the user can change. Saved between runs.</summary>
class Settings
{
    public string TvId = "", TvName = "", TvAddress = "";
    public string SourceId = "";
    public string Preset = "balanced";
    public int Lines = 1080;            // 0 = as sharp as the source
    public int Fps = 60;
    public int Mbps = 20;
    public int Delay = 100;
    public bool Hevc = false;
    public bool Adapt = true;
    public bool Cursor = true;
    public bool Sound = true;
    public bool MutePc = true;
    public int SoundKbps = 192;
    public int SoundSync = 0;
    public string Card = "";            // graphics card name, empty = pick for me

    public Settings Copy() { return (Settings)MemberwiseClone(); }
}

class Stats
{
    public int Width, Height, Rate;     // Rate: the bitrate it's aiming for now
    public double Fps, Mbps, RoundTrip, Ack, Encode, Resent;
    public int Skipped, Delay;
    public string Encoder;
}

enum State { Idle, Connecting, Live }

/// <summary>Runs one stream from start to end: connects, captures, encodes, sends, adapts.</summary>
sealed class Streamer
{
    [DllImport("kernel32.dll")] static extern uint SetThreadExecutionState(uint flags);
    [DllImport("winmm.dll")] static extern uint timeBeginPeriod(uint ms);
    [DllImport("winmm.dll")] static extern uint timeEndPeriod(uint ms);
    [DllImport("avrt.dll", CharSet = CharSet.Unicode)] static extern IntPtr AvSetMmThreadCharacteristics(string task, ref uint index);

    /// <summary>State changes, with a line for the user. An empty line on Idle is a normal stop.</summary>
    public event Action<State, string> Changed;
    public event Action<Stats> Measured;
    public event Action<double, bool> TvVolume;

    /// <summary>For testing: also writes the encoded streams to files.</summary>
    public static string Dump;
    /// <summary>For testing: skips the TV and only captures and encodes.</summary>
    public static bool NoTv;
    Stream dumpVideo, dumpSound;

    readonly Tv tv;
    readonly Source source;
    readonly AutoResetEvent wake = new AutoResetEvent(false);
    readonly Thread thread;
    volatile Settings wanted;
    volatile bool stopping;
    volatile string ending = "";

    CastChannel channel;
    Link link;
    CastStream video, audio;
    Sound sound;
    AacEncoder aac;
    long start;
    double encodeMs;

    /// <summary>Sound can't be collected, encoded and sent in less than this. Below it, sound runs a
    /// touch behind the picture, which is too little to notice, instead of breaking up.</summary>
    const int SoundFloor = 110;

    public Streamer(Tv tv, Source source, Settings settings)
    {
        this.tv = tv; this.source = source; wanted = settings.Copy();
        thread = new Thread(Run) { IsBackground = true, Name = "Picture", Priority = ThreadPriority.Highest };
    }

    public void Start() { thread.Start(); }
    public void Stop() { stopping = true; wake.Set(); }
    public bool Wait(int ms) { return thread.Join(ms); }
    /// <summary>New settings take effect right away, without stopping.</summary>
    public void Apply(Settings s) { wanted = s.Copy(); wake.Set(); }
    public void SetTvVolume(double level) { var c = channel; if (c != null) ThreadPool.QueueUserWorkItem(_ => { try { c.SetVolume(level); } catch (Exception) { } }); }

    void Tell(State s, string text) { var c = Changed; if (c != null) c(s, text); }

    void Run()
    {
        timeBeginPeriod(1);
        SetThreadExecutionState(0x80000003);        // keep the PC and its screen awake
        uint task = 0;
        AvSetMmThreadCharacteristics("Capture", ref task);
        var latency = System.Runtime.GCSettings.LatencyMode;
        System.Runtime.GCSettings.LatencyMode = System.Runtime.GCLatencyMode.SustainedLowLatency;
        string error = "";
        try
        {
            Tell(State.Connecting, "Connecting to " + tv.Name);
            Mf.Start();
            using (var wifi = new QuietWifi())
            {
                if (!NoTv)
                {
                    channel = new CastChannel(tv);
                    channel.Ended += why => { ending = why; Stop(); };
                    channel.Progress += text => Tell(State.Connecting, text);
                    channel.Volume += (level, muted) => { var v = TvVolume; if (v != null) v(level, muted); };
                    channel.Launch();
                }
                if (!stopping) Stream();
            }
        }
        catch (Exception e)
        {
            if (!stopping || ending != "") error = e.Message;
            if (Dump != null) File.AppendAllText(Dump + ".log", e + "\r\n");
        }
        finally
        {
            Disconnect();
            if (channel != null) channel.Dispose();
            System.Runtime.GCSettings.LatencyMode = latency;
            SetThreadExecutionState(0x80000000);
            timeEndPeriod(1);
        }
        Tell(State.Idle, ending != "" ? ending : error);
    }

    // ---- agreeing with the TV ----------------------------------------------------------------

    void Negotiate(Settings s)
    {
        Disconnect();
        start = Clock.Now;
        var random = new Random();
        audio = new CastStream(127, 48000, (uint)random.Next(1, 500000), start, Math.Max(SoundFloor, s.Delay));
        video = new CastStream(96, 90000, (uint)random.Next(500001, 1000000), start, s.Delay);
        string address = "127.0.0.1"; int port = 9;
        if (!NoTv)
        {
            var a = Common(audio, 0, "audio_source", "aac", 127, "1/48000");
            a["codecParameter"] = "mp4a.40.2"; a["bitRate"] = s.SoundKbps * 1000; a["sampleRate"] = 48000; a["channels"] = 2;
            var v = Common(video, 1, "video_source", s.Hevc ? "hevc" : "h264", 96, "1/90000");
            v["codecParameter"] = s.Hevc ? "hev1.1.6.L153.B0" : "avc1.640033";
            if (!s.Hevc) { v["profile"] = "high"; v["level"] = "5.1"; }
            v["maxFrameRate"] = "60000/1000"; v["maxBitRate"] = 100000000; v["errorRecoveryMode"] = "castv2";
            v["resolutions"] = new[] { new { width = 3840, height = 2160 } };
            var answer = channel.Offer(new { castMode = "mirroring", receiverGetStatus = true, supportedStreams = new[] { a, v } });
            var accepted = ((IEnumerable)answer["sendIndexes"]).Cast<object>().Select(Convert.ToInt32).ToList();
            if (!accepted.Contains(1)) throw new IOException("The TV can't show " + (s.Hevc ? "HEVC. Switch to H.264." : "this format."));
            address = tv.Address; port = Convert.ToInt32(answer["udpPort"]);
        }
        link = new Link(address, port);
        link.Add(audio); link.Add(video);
        audio.Shift = s.SoundSync * Clock.Ms;
        link.Start();
        aac = new AacEncoder(s.SoundKbps * 1000);
        sound = new Sound(start, s.Sound, s.MutePc, OnSound);
    }

    static Dictionary<string, object> Common(CastStream s, int index, string type, string codec, int payload, string timeBase)
    {
        return new Dictionary<string, object>
        {
            { "index", index }, { "type", type }, { "codecName", codec }, { "rtpProfile", "cast" }, { "rtpPayloadType", payload },
            { "ssrc", s.Ssrc }, { "targetDelay", s.Delay }, { "aesKey", s.Key }, { "aesIvMask", s.Mask }, { "timeBase", timeBase },
            { "rtpExtensions", new[] { "adaptive_playout_delay" } }
        };
    }

    void Disconnect()
    {
        if (sound != null) sound.Dispose();
        if (link != null) link.Dispose();
        if (aac != null) aac.Dispose();
        sound = null; link = null; aac = null;
    }

    void OnSound(short[] pcm, long first)
    {
        aac.Encode(pcm, first * Clock.Second / 48000, (data, n) =>
        {
            if (dumpSound != null) dumpSound.Write(data, 0, n);
            if (!audio.Full) audio.Send(data, n, true, soundFrame * AacEncoder.Samples);
            soundFrame++;
        });
    }
    long soundFrame;

    // ---- the picture -------------------------------------------------------------------------

    Gpu PickCard(Settings s)
    {
        var cards = new List<Dxgi.Adapter>();
        Dxgi.EachAdapter((p, a) => { if (Mf.HasEncoder(s.Hevc ? Mf.Hevc : Mf.H264, a.Luid)) cards.Add(a); });
        if (cards.Count == 0) throw new NotSupportedException("No graphics card in this PC can encode " + (s.Hevc ? "HEVC. Switch to H.264." : "H.264."));
        IntPtr monitor = Sources.MonitorOf(source);
        // The card that drives the screen already has the picture, so nothing needs copying across
        var card = cards.FirstOrDefault(c => c.Name == s.Card) ?? cards.FirstOrDefault(c => c.Monitors.Contains(monitor)) ?? cards[0];
        return new Gpu(card.Luid);
    }

    static void Fit(int width, int height, int lines, out int w, out int h)
    {
        int maxH = lines == 0 ? 2160 : lines, maxW = maxH * 16 / 9;
        double scale = Math.Min(1, Math.Min(maxW / (double)width, maxH / (double)height));
        w = Math.Max(144, (int)Math.Round(width * scale / 2) * 2);
        h = Math.Max(144, (int)Math.Round(height * scale / 2) * 2);
    }

    void Encoded(byte[] data, int n, bool key, long time)
    {
        encodeMs += ((Clock.Now - time) / (double)Clock.Ms - encodeMs) * 0.1;
        if (dumpVideo != null) dumpVideo.Write(data, 0, n);
        if (NoTv) { video.BytesSent += n; video.FramesSent++; return; }
        video.Send(data, n, key, video.RtpAt(time));
    }

    void Stream()
    {
        Gpu gpu = null; Capture capture = null; Scaler scaler = null; VideoEncoder encoder = null;
        Settings s = null;
        if (Dump != null) { dumpVideo = File.Create(Dump + ".video"); dumpSound = File.Create(Dump + ".aac"); }
        try
        {
            IntPtr last = IntPtr.Zero;                  // the picture sent last, for when nothing moves
            bool fresh = false, key = true, live = false;
            long due = 0, lastSent = 0, nextTick = 0, began = Clock.Now, tickAt = Clock.Now, lastForced = 0;
            long bytes = 0, frames = 0, sent = 0, resent = 0, lastCut = 0, lastRise = 0;
            int skipped = 0, skippedTick = 0, arrived = 0; long submitting = 0;
            double rate = 0;

            while (!stopping)
            {
                // ---- settings that changed
                Settings now = wanted;
                if (now != s)
                {
                    bool format = s == null || now.Hevc != s.Hevc || now.SoundKbps != s.SoundKbps;
                    bool card = s == null || now.Hevc != s.Hevc || now.Card != s.Card;
                    if (format) { Negotiate(now); soundFrame = 0; began = Clock.Now; bytes = frames = sent = resent = 0; }
                    if (card || now.Fps != s.Fps || now.Lines != s.Lines)
                    {
                        if (encoder != null) encoder.Dispose();
                        if (scaler != null) scaler.Dispose();
                        encoder = null; scaler = null; last = IntPtr.Zero;
                    }
                    if (card)
                    {
                        if (capture != null) capture.Dispose();
                        if (gpu != null) gpu.Dispose();
                        gpu = PickCard(now);
                        capture = new Capture(gpu, source, now.Cursor, wake);
                        fresh = false;
                    }
                    else if (now.Cursor != s.Cursor) capture.Cursor = now.Cursor;
                    video.Delay = now.Delay;
                    audio.Delay = Math.Max(SoundFloor, now.Delay);
                    Interlocked.Exchange(ref audio.Shift, now.SoundSync * Clock.Ms);
                    sound.On = now.Sound; sound.MutePc = now.MutePc;
                    if (s == null || now.Mbps != s.Mbps || format || !now.Adapt) { rate = now.Mbps * 1e6; if (encoder != null) encoder.SetRate((int)rate); }
                    s = now;
                }

                if (capture.Closed) { ending = source.IsScreen ? "That screen was disconnected." : "The window you were streaming was closed."; break; }

                // ---- the next picture
                if (capture.Advance()) { fresh = true; arrived++; }
                long t = Clock.Now, interval = Clock.Second / s.Fps;
                key |= video.TakeKeyWanted();
                bool isDue = t >= due - interval / 4;
                bool send = isDue && (fresh || last != IntPtr.Zero && (key || t - lastSent > 200 * Clock.Ms));

                if (send)
                {
                    // Behind? Better to leave a picture out than to let the delay grow
                    double waiting = NoTv ? 0 : video.Waiting;
                    if (video.Full && !NoTv || waiting > s.Delay + 80 || encoder != null && encoder.Inside > 2)
                    {
                        if (waiting > 600 && t - lastForced > 600 * Clock.Ms && !video.Full) { key = true; lastForced = t; }     // start afresh from a whole picture
                        else { send = false; if (fresh) skipped++; due = t + interval / 2; }
                    }
                }

                if (send)
                {
                    long time = t;
                    if (fresh)
                    {
                        int w, h, ow, oh;
                        IntPtr texture = capture.Texture(out w, out h, out time);
                        try
                        {
                            int tw, th;
                            Gpu.Size(texture, out tw, out th);
                            Fit(w, h, s.Lines, out ow, out oh);
                            if (scaler == null || scaler.InWidth != tw || scaler.InHeight != th || scaler.Width != ow || scaler.Height != oh)
                            {
                                bool resized = scaler == null || encoder == null || scaler.Width != ow || scaler.Height != oh;
                                if (scaler != null) scaler.Dispose();
                                scaler = new Scaler(gpu, tw, th, ow, oh, s.Fps);
                                if (resized)
                                {
                                    if (encoder != null) encoder.Dispose();
                                    encoder = new VideoEncoder(gpu, s.Hevc ? Mf.Hevc : Mf.H264, ow, oh, s.Fps, (int)rate, Encoded);
                                    key = true;
                                }
                            }
                            last = scaler.Convert(texture, w, h);
                        }
                        finally { Com.Release(ref texture); capture.Done(); }
                        fresh = false;
                        if (time > t || t - time > 50 * Clock.Ms) time = t;
                    }
                    long before = Clock.Now;
                    if (encoder.Submit(last, time, key)) key = false;
                    submitting += Clock.Now - before;
                    lastSent = t;
                    due += interval;
                    if (due < t) due = t + interval;
                }

                // ---- twice a second: numbers, and is the Wi-Fi keeping up?
                if (t > nextTick)
                {
                    nextTick = t + Clock.Second / 2;
                    double seconds = Math.Max(0.001, (t - tickAt) / (double)Clock.Second);
                    tickAt = t;
                    long dSent = video.PacketsSent - sent, dResent = video.PacketsResent - resent;
                    double lost = dSent > 20 ? dResent / (double)dSent : 0;
                    if (!live && (NoTv ? video.FramesSent > 0 : video.Alive)) { live = true; Tell(State.Live, ""); }
                    if (!NoTv && t - Math.Max(began, video.LastFeedback) > 8 * Clock.Second)
                        throw new IOException(video.Alive ? "The TV stopped receiving the stream." : "The TV opened its mirroring screen, but no picture got through. A guest Wi-Fi or a VPN can cause this.");

                    if (s.Adapt && live && !NoTv && encoder != null)
                    {
                        double limit = Math.Max(35, s.Delay * 0.7);
                        bool trouble = video.AckMs > limit || video.Waiting > limit * 1.5 || lost > 0.1 || skipped > skippedTick;
                        if (trouble && t - lastCut > Clock.Second) { rate = Math.Max(2e6, rate * 0.8); lastCut = t; encoder.SetRate((int)rate); }
                        else if (!trouble && rate < s.Mbps * 1e6 && t - lastCut > 4 * Clock.Second && t - lastRise > Clock.Second)
                        {
                            rate = Math.Min(s.Mbps * 1e6, rate * 1.08); lastRise = t; encoder.SetRate((int)rate);
                        }
                    }
                    var m = Measured;
                    if (m != null && scaler != null && encoder != null)
                        m(new Stats
                        {
                            Width = scaler.Width, Height = scaler.Height, Rate = (int)rate, Encoder = encoder.Name,
                            Fps = (video.FramesSent - frames) / seconds, Mbps = (video.BytesSent - bytes) * 8 / seconds / 1e6,
                            RoundTrip = link.RoundTrip, Ack = video.AckMs, Encode = encodeMs, Resent = lost, Skipped = skipped,
                            Delay = NoTv ? s.Delay : video.TvDelay
                        });
                    if (Dump != null && encoder != null) File.AppendAllText(Dump + ".log", "  arrived " + arrived + ", waited for encoder " + submitting / Clock.Ms + " ms, key frames asked for " + video.KeysAsked + ", sound sent " + audio.FramesSent + " unconfirmed for " + audio.Waiting.ToString("0") + " ms\r\n");
                    arrived = 0; submitting = 0;
                    bytes = video.BytesSent; frames = video.FramesSent; sent = video.PacketsSent; resent = video.PacketsResent; skippedTick = skipped;
                }

                long until = Math.Min(nextTick, fresh ? due - interval / 4 : lastSent + 200 * Clock.Ms);
                int sleep = (int)Math.Max(0, Math.Min(100, (until - Clock.Now + Clock.Ms - 1) / Clock.Ms));
                if (sleep > 0) wake.WaitOne(sleep);
            }
        }
        finally
        {
            if (encoder != null) encoder.Dispose();
            if (scaler != null) scaler.Dispose();
            if (capture != null) capture.Dispose();
            if (gpu != null) gpu.Dispose();
            Disconnect();
            if (dumpVideo != null) { dumpVideo.Dispose(); dumpSound.Dispose(); dumpVideo = dumpSound = null; }
        }
    }
}

/// <summary>
/// Every minute or so Windows makes the Wi-Fi card look around for other networks. Nothing gets sent
/// while it does, and a stream shows that as a hitch. This asks Windows to hold off while streaming.
/// It goes back to normal when the stream ends, and by itself if the app closes.
/// </summary>
sealed class QuietWifi : IDisposable
{
    [DllImport("wlanapi.dll")] static extern int WlanOpenHandle(uint version, IntPtr reserved, out uint negotiated, out IntPtr handle);
    [DllImport("wlanapi.dll")] static extern int WlanCloseHandle(IntPtr handle, IntPtr reserved);
    [DllImport("wlanapi.dll")] static extern int WlanEnumInterfaces(IntPtr handle, IntPtr reserved, out IntPtr list);
    [DllImport("wlanapi.dll")] static extern int WlanSetInterface(IntPtr handle, ref Guid card, int what, int size, ref int value, IntPtr reserved);
    [DllImport("wlanapi.dll")] static extern void WlanFreeMemory(IntPtr p);

    IntPtr handle;

    public QuietWifi()
    {
        try
        {
            uint version; IntPtr list;
            if (WlanOpenHandle(2, IntPtr.Zero, out version, out handle) != 0) { handle = IntPtr.Zero; return; }
            if (WlanEnumInterfaces(handle, IntPtr.Zero, out list) != 0) return;
            int count = Marshal.ReadInt32(list);
            for (int i = 0; i < count; i++)
            {
                IntPtr entry = list + 8 + i * 532;                  // GUID, 256 characters of name, state
                if (Marshal.ReadInt32(entry + 528) != 1) continue;  // not connected
                var id = (Guid)Marshal.PtrToStructure(entry, typeof(Guid));
                int off = 0, on = 1;
                WlanSetInterface(handle, ref id, 2, 4, ref off, IntPtr.Zero);   // background scans
                WlanSetInterface(handle, ref id, 3, 4, ref on, IntPtr.Zero);    // media streaming mode
            }
            WlanFreeMemory(list);
        }
        catch (DllNotFoundException) { }
        catch (EntryPointNotFoundException) { }
    }

    public void Dispose()
    {
        if (handle != IntPtr.Zero) WlanCloseHandle(handle, IntPtr.Zero);    // both settings end with the handle
        handle = IntPtr.Zero;
    }
}
