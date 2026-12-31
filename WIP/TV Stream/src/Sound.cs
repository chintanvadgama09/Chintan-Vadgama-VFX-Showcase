using System;
using System.Runtime.InteropServices;
using System.Threading;

/// <summary>
/// Whatever the PC is playing, as a never-ending run of 1024-sample pieces. Windows sends nothing at
/// all while the PC is quiet, so the gaps are filled with silence: the TV needs an unbroken stream to
/// keep sound and picture together.
/// </summary>
sealed class Sound : IDisposable
{
    [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] class DeviceEnumerator { }
    [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IDeviceEnumerator
    {
        [PreserveSig] int EnumAudioEndpoints(int flow, int state, out IntPtr devices);
        [PreserveSig] int GetDefaultAudioEndpoint(int flow, int role, out IDevice device);
    }
    [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IDevice
    {
        [PreserveSig] int Activate(ref Guid iid, int context, IntPtr p, [MarshalAs(UnmanagedType.IUnknown)] out object o);
        [PreserveSig] int OpenPropertyStore(int access, out IntPtr store);
        [PreserveSig] int GetId([MarshalAs(UnmanagedType.LPWStr)] out string id);
    }
    [ComImport, Guid("1CB9AD4C-DBFA-4C32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IAudioClient
    {
        [PreserveSig] int Initialize(int mode, uint flags, long buffer, long period, ref WaveFormat format, IntPtr session);
        [PreserveSig] int GetBufferSize(out uint frames);
        [PreserveSig] int GetStreamLatency(out long latency);
        [PreserveSig] int GetCurrentPadding(out uint frames);
        [PreserveSig] int IsFormatSupported(int mode, IntPtr format, out IntPtr closest);
        [PreserveSig] int GetMixFormat(out IntPtr format);
        [PreserveSig] int GetDevicePeriod(out long normal, out long minimum);
        [PreserveSig] int Start();
        [PreserveSig] int Stop();
        [PreserveSig] int Reset();
        [PreserveSig] int SetEventHandle(IntPtr handle);
        [PreserveSig] int GetService(ref Guid iid, [MarshalAs(UnmanagedType.IUnknown)] out object o);
    }
    [ComImport, Guid("C8ADBD64-E71E-48A0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface ICaptureClient
    {
        [PreserveSig] int GetBuffer(out IntPtr data, out uint frames, out uint flags, out ulong position, out ulong time);
        [PreserveSig] int ReleaseBuffer(uint frames);
        [PreserveSig] int GetNextPacketSize(out uint frames);
    }
    [ComImport, Guid("5CDF2C82-841E-4546-9722-0CF74078229A"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IEndpointVolume
    {
        [PreserveSig] int RegisterControlChangeNotify(IntPtr n);
        [PreserveSig] int UnregisterControlChangeNotify(IntPtr n);
        [PreserveSig] int GetChannelCount(out uint n);
        [PreserveSig] int SetMasterVolumeLevel(float db, IntPtr context);
        [PreserveSig] int SetMasterVolumeLevelScalar(float level, IntPtr context);
        [PreserveSig] int GetMasterVolumeLevel(out float db);
        [PreserveSig] int GetMasterVolumeLevelScalar(out float level);
        [PreserveSig] int SetChannelVolumeLevel(uint c, float db, IntPtr context);
        [PreserveSig] int SetChannelVolumeLevelScalar(uint c, float level, IntPtr context);
        [PreserveSig] int GetChannelVolumeLevel(uint c, out float db);
        [PreserveSig] int GetChannelVolumeLevelScalar(uint c, out float level);
        [PreserveSig] int SetMute([MarshalAs(UnmanagedType.Bool)] bool mute, IntPtr context);
        [PreserveSig] int GetMute([MarshalAs(UnmanagedType.Bool)] out bool mute);
    }
    [StructLayout(LayoutKind.Sequential, Pack = 2)]
    struct WaveFormat { public ushort Tag, Channels; public uint Rate, BytesPerSecond; public ushort Align, Bits, Extra; }

    const int Rate = 48000, Piece = AacEncoder.Samples;
    readonly long start;
    readonly Action<short[], long> output;     // one piece of stereo samples, and the number of its first sample
    readonly Thread thread;
    volatile bool closing, on, mute;
    readonly short[] piece = new short[Piece * 2];
    int filled;             // samples in the unfinished piece
    long written;           // samples so far, counted from the start time
    short[] incoming = new short[9600];

    IDevice device; IAudioClient client; ICaptureClient reader; IEndpointVolume volume;
    string deviceId;
    bool muted;
    public volatile string Problem;
    /// <summary>Loudest sample lately, 0 to 1.</summary>
    public volatile float Level;

    public Sound(long start, bool on, bool mutePc, Action<short[], long> output)
    {
        this.start = start; this.output = output; this.on = on; mute = mutePc;
        thread = new Thread(Run) { IsBackground = true, Name = "Sound", Priority = ThreadPriority.Highest };
        thread.Start();
    }

    public bool On { set { on = value; } }
    public bool MutePc { set { mute = value; } }

    void Run()
    {
        long nextCheck = 0;
        try
        {
            while (!closing)
            {
                long now = Clock.Now;
                if (now > nextCheck)
                {
                    nextCheck = now + Clock.Second;
                    if (!on) Release();
                    else if (client == null || DefaultId() != deviceId) Open();
                }
                ApplyMute(on && mute);
                if (client != null && !Drain()) { Release(); nextCheck = 0; }
                // Nothing playing (or sound is off): keep the stream going, a little behind real time
                long due = (now - start) * Rate / Clock.Second - (client == null ? 480 : 1200);
                if (written < due) Silence(due - written);
                Thread.Sleep(3);
            }
        }
        catch (Exception e) { Problem = e.Message; }
        Release();
    }

    static string DefaultId()
    {
        IDevice d; string id = null;
        var e = (IDeviceEnumerator)new DeviceEnumerator();
        if (e.GetDefaultAudioEndpoint(0, 0, out d) >= 0 && d != null) { d.GetId(out id); Marshal.ReleaseComObject(d); }
        Marshal.ReleaseComObject(e);
        return id;
    }

    void Open()
    {
        Release();
        var e = (IDeviceEnumerator)new DeviceEnumerator();
        int hr = e.GetDefaultAudioEndpoint(0, 0, out device);
        Marshal.ReleaseComObject(e);
        if (hr < 0) { Problem = "This PC has no sound output to stream."; device = null; return; }
        device.GetId(out deviceId);
        object o;
        Guid iid = typeof(IAudioClient).GUID;
        if (device.Activate(ref iid, 23, IntPtr.Zero, out o) < 0) { Problem = "Windows didn't open the sound device."; return; }
        client = (IAudioClient)o;
        // Record what's playing (loopback), converted by Windows to 48 kHz stereo
        var f = new WaveFormat { Tag = 1, Channels = 2, Rate = Rate, BytesPerSecond = Rate * 4, Align = 4, Bits = 16 };
        hr = client.Initialize(0, 0x00020000 | 0x80000000 | 0x08000000, 100 * Clock.Ms, 0, ref f, IntPtr.Zero);
        iid = typeof(ICaptureClient).GUID;
        if (hr >= 0) hr = client.GetService(ref iid, out o);
        if (hr >= 0) { reader = (ICaptureClient)o; hr = client.Start(); }
        if (hr < 0) { Problem = "Windows didn't share the PC's sound (0x" + hr.ToString("X8") + ")."; Release(); return; }
        iid = typeof(IEndpointVolume).GUID;
        if (device.Activate(ref iid, 23, IntPtr.Zero, out o) >= 0) volume = (IEndpointVolume)o;
        Problem = null;
    }

    bool Drain()
    {
        uint frames;
        while (true)
        {
            int hr = reader.GetNextPacketSize(out frames);
            if (hr < 0) return false;
            if (frames == 0) return true;
            IntPtr data; uint flags; ulong position, time;
            if (reader.GetBuffer(out data, out frames, out flags, out position, out time) < 0) return false;
            int n = (int)frames;
            if (incoming.Length < n * 2) incoming = new short[n * 2];
            if ((flags & 2) != 0) Array.Clear(incoming, 0, n * 2);
            else Marshal.Copy(data, incoming, 0, n * 2);
            reader.ReleaseBuffer(frames);

            int peak = 0;
            for (int i = 0; i < n * 2; i++) { int v = Math.Abs((int)incoming[i]); if (v > peak) peak = v; }
            Level = Math.Max(peak / 32768f, Level * 0.95f);

            // Where these samples belong. Small differences are just timing noise; bigger ones mean
            // the sound started again after a pause, or the two clocks drifted apart.
            long at = ((long)time - start) * Rate / Clock.Second, off = at - written;
            int skip = 0;
            if (off > 960) Silence(off);
            else if (off < -960) skip = (int)Math.Min(n, -off);
            Write(incoming, skip, n - skip);
        }
    }

    void Silence(long samples)
    {
        while (samples > 0)
        {
            int n = (int)Math.Min(samples, Piece - filled);
            Array.Clear(piece, filled * 2, n * 2);
            Advance(n);
            samples -= n;
        }
    }

    void Write(short[] from, int skip, int samples)
    {
        while (samples > 0)
        {
            int n = Math.Min(samples, Piece - filled);
            Array.Copy(from, skip * 2, piece, filled * 2, n * 2);
            Advance(n);
            skip += n; samples -= n;
        }
    }

    void Advance(int n)
    {
        filled += n; written += n;
        if (filled < Piece) return;
        filled = 0;
        output(piece, written - Piece);
    }

    void ApplyMute(bool want)
    {
        if (volume == null || want == muted) return;
        if (want)
        {
            bool already;
            volume.GetMute(out already);
            if (already) return;                // the user's own mute stays theirs
        }
        volume.SetMute(want, IntPtr.Zero);
        muted = want;
    }

    void Release()
    {
        ApplyMute(false);
        if (client != null) client.Stop();
        if (volume != null) Marshal.ReleaseComObject(volume);
        if (reader != null) Marshal.ReleaseComObject(reader);
        if (client != null) Marshal.ReleaseComObject(client);
        if (device != null) Marshal.ReleaseComObject(device);
        volume = null; reader = null; client = null; device = null; deviceId = null; Level = 0;
    }

    public void Dispose() { closing = true; thread.Join(1500); }
}
