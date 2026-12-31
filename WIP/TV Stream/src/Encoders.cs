using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using System.Threading;

/// <summary>Media Foundation: Windows' own door to the NVIDIA, Intel and AMD hardware encoders.</summary>
unsafe static class Mf
{
    [DllImport("mfplat.dll")] static extern int MFStartup(int version, int flags);
    [DllImport("mfplat.dll")] public static extern int MFCreateMediaType(out IntPtr type);
    [DllImport("mfplat.dll")] public static extern int MFCreateSample(out IntPtr sample);
    [DllImport("mfplat.dll")] public static extern int MFCreateMemoryBuffer(int length, out IntPtr buffer);
    [DllImport("mfplat.dll")] public static extern int MFCreateAttributes(out IntPtr attributes, int size);
    [DllImport("mfplat.dll")] public static extern int MFCreateDXGIDeviceManager(out uint token, out IntPtr manager);
    [DllImport("mfplat.dll")] public static extern int MFCreateDXGISurfaceBuffer(ref Guid iid, IntPtr surface, uint index, int bottomUp, out IntPtr buffer);
    [DllImport("mfplat.dll")] public static extern int MFTEnum2(Guid category, uint flags, IntPtr input, ref TypeInfo output, IntPtr attributes, out IntPtr activates, out int count);
    [DllImport("ole32.dll")] public static extern int CoCreateInstance(ref Guid clsid, IntPtr outer, int context, ref Guid iid, out IntPtr o);

    [StructLayout(LayoutKind.Sequential)] public struct TypeInfo { public Guid Major, Sub; }
    [StructLayout(LayoutKind.Sequential)] public struct OutputData { public uint Stream; public IntPtr Sample; public uint Status; public IntPtr Events; }
    [StructLayout(LayoutKind.Sequential)] public struct StreamInfo { public uint Flags, Size, Alignment; }

    public static readonly Guid
        Transform = new Guid("bf94c121-5b05-4e6f-8000-ba598961414d"), EventGenerator = new Guid("2cd0bd52-bcd5-4b89-b62c-eadc0c031e7d"),
        CodecApi = new Guid("901db4c7-31ce-41a2-85dc-8fa0bf41b8da"), VideoEncoders = new Guid("f79eac7d-e545-4387-bdee-d647d7bde42a"),
        Video = new Guid("73646976-0000-0010-8000-00aa00389b71"), Audio = new Guid("73647561-0000-0010-8000-00aa00389b71"),
        H264 = new Guid("34363248-0000-0010-8000-00aa00389b71"), Hevc = new Guid("43564548-0000-0010-8000-00aa00389b71"),
        Nv12 = new Guid("3231564e-0000-0010-8000-00aa00389b71"), Pcm = new Guid("00000001-0000-0010-8000-00aa00389b71"),
        Aac = new Guid("00001610-0000-0010-8000-00aa00389b71"),
        MajorType = new Guid("48eba18e-f8c9-4687-bf11-0a74c9f96a8f"), SubType = new Guid("f7e34c9a-42e8-4714-b74b-cb29d72c35e5"),
        AvgBitrate = new Guid("20332624-fb0d-4d9e-bd0d-cbf6786c102e"), FrameSize = new Guid("1652c33d-d6b2-4012-b834-72030849a37d"),
        FrameRate = new Guid("c459a2e8-3d2c-4e44-b132-fee5156c7bb0"), PixelAspect = new Guid("c6376a1e-8d0a-4027-be45-6d9a0ad39bb6"),
        Interlace = new Guid("e2724bb8-e676-4806-b4b2-a8d6efb44ccd"), Profile = new Guid("ad76a80b-2d5c-4e0b-b375-64e520137036"),
        YuvMatrix = new Guid("3e23d450-2c75-4d25-a00e-b91670d12327"), Primaries = new Guid("dbfbe4d7-0740-4ee0-8192-850ab0e21935"),
        Transfer = new Guid("5fb0fce9-be5c-4935-a811-ec838f8eed93"), NominalRange = new Guid("c21b8ee5-b956-4071-8daf-325edf5cab11"),
        AsyncUnlock = new Guid("e5666d6b-3422-4eb6-a421-da7db1f8e207"), LowLatency = new Guid("9c27891a-ed7a-40e1-88e8-b22727a024ee"),
        AdapterLuid = new Guid("1d39518c-e220-4da8-a07f-ba172552d6b1"), FriendlyName = new Guid("314ffbae-5b41-4c95-9c19-4e7d586face3"),
        CleanPoint = new Guid("9cdf01d8-a0f0-43ba-b077-eaa06cbd728d"),
        Channels = new Guid("37e48bf5-645e-4c5b-89de-ada9e29b696a"), SampleRate = new Guid("5faeeae7-0290-4c31-9e8a-c534f68d9dba"),
        BytesPerSecond = new Guid("1aab75c8-cfef-451c-ab95-ac034b8e1731"), BlockAlign = new Guid("322de230-9eeb-43bd-ab7a-ff412251541d"),
        BitsPerSample = new Guid("f2deb57f-40fa-4764-aa33-ed4f2d1ff669"), AacPayload = new Guid("bfbabe79-7434-4d1c-94f0-72a3b9e17188");

    static bool started;
    public static void Start()
    {
        if (started) return;
        Com.Check(MFStartup(0x20070, 0), "MFStartup");
        started = true;
    }

    public static void Set(IntPtr a, Guid key, uint value) { Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, Guid*, uint, int>)Com.Vt(a)[21])(a, &key, value), "SetUINT32"); }
    public static void Set(IntPtr a, Guid key, uint high, uint low) { Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, Guid*, ulong, int>)Com.Vt(a)[22])(a, &key, (ulong)high << 32 | low), "SetUINT64"); }
    public static void Set(IntPtr a, Guid key, Guid value) { Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, Guid*, Guid*, int>)Com.Vt(a)[24])(a, &key, &value), "SetGUID"); }
    public static void SetBlob(IntPtr a, Guid key, void* data, uint size) { Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, Guid*, void*, uint, int>)Com.Vt(a)[26])(a, &key, data, size), "SetBlob"); }
    public static uint Get(IntPtr a, Guid key) { uint v = 0; ((delegate* unmanaged[Stdcall]<IntPtr, Guid*, uint*, int>)Com.Vt(a)[7])(a, &key, &v); return v; }
    public static string GetString(IntPtr a, Guid key)
    {
        IntPtr s; uint n;
        if (((delegate* unmanaged[Stdcall]<IntPtr, Guid*, IntPtr*, uint*, int>)Com.Vt(a)[13])(a, &key, &s, &n) < 0) return "";
        string r = Marshal.PtrToStringUni(s);
        Marshal.FreeCoTaskMem(s);
        return r;
    }

    public static int Message(IntPtr t, int message, IntPtr param) { return ((delegate* unmanaged[Stdcall]<IntPtr, int, IntPtr, int>)Com.Vt(t)[23])(t, message, param); }
    public static int SetInputType(IntPtr t, IntPtr type) { return ((delegate* unmanaged[Stdcall]<IntPtr, uint, IntPtr, uint, int>)Com.Vt(t)[15])(t, 0, type, 0); }
    public static int SetOutputType(IntPtr t, IntPtr type) { return ((delegate* unmanaged[Stdcall]<IntPtr, uint, IntPtr, uint, int>)Com.Vt(t)[16])(t, 0, type, 0); }
    public static int Input(IntPtr t, IntPtr sample) { return ((delegate* unmanaged[Stdcall]<IntPtr, uint, IntPtr, uint, int>)Com.Vt(t)[24])(t, 0, sample, 0); }
    public static int Output(IntPtr t, ref OutputData d)
    {
        uint status; fixed (OutputData* p = &d) return ((delegate* unmanaged[Stdcall]<IntPtr, uint, uint, OutputData*, uint*, int>)Com.Vt(t)[25])(t, 0, 1, p, &status);
    }

    public static void SetTime(IntPtr sample, long time, long duration)
    {
        ((delegate* unmanaged[Stdcall]<IntPtr, long, int>)Com.Vt(sample)[36])(sample, time);
        ((delegate* unmanaged[Stdcall]<IntPtr, long, int>)Com.Vt(sample)[38])(sample, duration);
    }
    public static long Time(IntPtr sample) { long t = 0; ((delegate* unmanaged[Stdcall]<IntPtr, long*, int>)Com.Vt(sample)[35])(sample, &t); return t; }
    public static void AddBuffer(IntPtr sample, IntPtr buffer) { Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, int>)Com.Vt(sample)[42])(sample, buffer), "AddBuffer"); }
    public static void SetLength(IntPtr buffer, uint length) { ((delegate* unmanaged[Stdcall]<IntPtr, uint, int>)Com.Vt(buffer)[6])(buffer, length); }
    public static uint MaxLength(IntPtr buffer) { uint n = 0; ((delegate* unmanaged[Stdcall]<IntPtr, uint*, int>)Com.Vt(buffer)[7])(buffer, &n); return n; }
    public static IntPtr Lock(IntPtr buffer, out int length)
    {
        IntPtr data; uint max, now;
        Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, IntPtr*, uint*, uint*, int>)Com.Vt(buffer)[3])(buffer, &data, &max, &now), "Lock");
        length = (int)now;
        return data;
    }
    public static void Unlock(IntPtr buffer) { ((delegate* unmanaged[Stdcall]<IntPtr, int>)Com.Vt(buffer)[4])(buffer); }

    /// <summary>Copies a sample's bytes into a reused array.</summary>
    public static int Read(IntPtr sample, ref byte[] into)
    {
        IntPtr buffer;
        Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, IntPtr*, int>)Com.Vt(sample)[41])(sample, &buffer), "ConvertToContiguousBuffer");
        try
        {
            int n;
            IntPtr data = Lock(buffer, out n);
            if (into == null || into.Length < n) into = new byte[n * 3 / 2];
            Marshal.Copy(data, into, 0, n);
            Unlock(buffer);
            return n;
        }
        finally { Com.Release(ref buffer); }
    }

    /// <summary>Hardware encoders on one graphics card, best first. The caller releases them.</summary>
    public static List<IntPtr> HardwareEncoders(Guid codec, long luid)
    {
        Start();
        var list = new List<IntPtr>();
        IntPtr attributes, array; int count;
        Com.Check(MFCreateAttributes(out attributes, 1), "MFCreateAttributes");
        try
        {
            SetBlob(attributes, AdapterLuid, &luid, 8);
            var type = new TypeInfo { Major = Video, Sub = codec };
            if (MFTEnum2(VideoEncoders, 0x04 | 0x40, IntPtr.Zero, ref type, attributes, out array, out count) < 0) return list;
            for (int i = 0; i < count; i++) list.Add(Marshal.ReadIntPtr(array, i * IntPtr.Size));
            Marshal.FreeCoTaskMem(array);
        }
        finally { Com.Release(ref attributes); }
        return list;
    }

    static readonly Dictionary<string, bool> usable = new Dictionary<string, bool>();

    /// <summary>Whether a card has an encoder that really starts. Some laptops list NVIDIA's, but the
    /// driver refuses to open it.</summary>
    public static bool HasEncoder(Guid codec, long luid)
    {
        lock (usable)
        {
            bool works;
            string key = codec + "/" + luid;
            if (usable.TryGetValue(key, out works)) return works;
            foreach (IntPtr a in HardwareEncoders(codec, luid))
            {
                Guid iid = Transform;
                IntPtr t;
                if (!works && ((delegate* unmanaged[Stdcall]<IntPtr, Guid*, IntPtr*, int>)Com.Vt(a)[33])(a, &iid, &t) >= 0)
                {
                    works = true;
                    Com.Release(ref t);
                    ((delegate* unmanaged[Stdcall]<IntPtr, int>)Com.Vt(a)[34])(a);
                }
                Marshal.Release(a);
            }
            return usable[key] = works;
        }
    }
}

/// <summary>One hardware H.264 or HEVC encoder, set up for low lag: no reordering, no look-ahead,
/// every frame comes out before the next goes in.</summary>
unsafe sealed class VideoEncoder : IDisposable
{
    static readonly Guid
        RateControl = new Guid("1c0608e9-370c-4710-8a58-cb6181c42423"), MeanBitrate = new Guid("f7222374-2144-4815-b550-a37f8e12ee52"),
        MaxBitrate = new Guid("9651eae4-39b9-4ebf-85ef-d7f444ec7465"), BufferSize = new Guid("0db96574-b6a4-4c8b-8106-3773de0310cd"),
        GopSize = new Guid("95f31b26-95a4-41aa-9303-246a7fc6eef1"), BFrames = new Guid("8d390aac-dc5c-4200-b57f-814d04babab2"),
        LowLatency = new Guid("9c27891a-ed7a-40e1-88e8-b22727a024ee"), ForceKey = new Guid("398c1b98-8353-475a-9ef2-8f265d260345"),
        Speed = new Guid("98332df8-03cd-476b-89fa-3f9e442dec9f");

    [StructLayout(LayoutKind.Explicit, Size = 24)]
    struct Variant { [FieldOffset(0)] public ushort Type; [FieldOffset(8)] public uint U; [FieldOffset(8)] public short B; }

    public delegate void Encoded(byte[] data, int length, bool key, long time);

    readonly Encoded output;
    readonly int fps;
    IntPtr activate, transform, events, codec, manager;
    readonly Thread thread;
    readonly SemaphoreSlim wanted = new SemaphoreSlim(0);
    volatile bool closing;
    byte[] buffer;
    int inside;
    public volatile Exception Failed;
    public string Name;
    /// <summary>Frames given to the encoder that haven't come out yet.</summary>
    public int Inside { get { return Volatile.Read(ref inside); } }

    public VideoEncoder(Gpu gpu, Guid format, int width, int height, int fps, int bitrate, Encoded output)
    {
        this.output = output; this.fps = fps;
        Exception last = null;
        foreach (IntPtr candidate in Mf.HardwareEncoders(format, gpu.Luid))
        {
            if (transform != IntPtr.Zero) { Marshal.Release(candidate); continue; }
            activate = candidate;
            try { Open(gpu, format, width, height, bitrate); }
            catch (Exception e) { last = e; Close(); }
        }
        if (transform == IntPtr.Zero) throw last ?? new NotSupportedException(gpu.Name + " has no " + (format == Mf.Hevc ? "HEVC" : "H.264") + " encoder.");
        thread = new Thread(Pump) { IsBackground = true, Name = "Encoder", Priority = ThreadPriority.Highest };
        thread.Start();
    }

    void Open(Gpu gpu, Guid format, int width, int height, int bitrate)
    {
        Name = Mf.GetString(activate, Mf.FriendlyName);
        Guid iid = Mf.Transform;
        IntPtr t;
        Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, Guid*, IntPtr*, int>)Com.Vt(activate)[33])(activate, &iid, &t), "Starting " + Name);
        transform = t;

        IntPtr attributes;
        Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, IntPtr*, int>)Com.Vt(t)[8])(t, &attributes), "GetAttributes");
        Mf.Set(attributes, Mf.AsyncUnlock, 1);
        Mf.Set(attributes, Mf.LowLatency, 1);
        Com.Release(ref attributes);

        uint token;
        Com.Check(Mf.MFCreateDXGIDeviceManager(out token, out manager), "MFCreateDXGIDeviceManager");
        Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, uint, int>)Com.Vt(manager)[7])(manager, gpu.Device, token), "ResetDevice");
        Com.Check(Mf.Message(t, 2, manager), "Handing the graphics card to " + Name);

        codec = Com.Query(t, Mf.CodecApi, false);
        // Constant bitrate, so no sudden big frames. Intel ignores bitrate changes in that mode while
        // it runs; its peak-limited mode does the same job and follows them.
        Tune(RateControl, Name.Contains("Intel") ? 1u : 0u);
        Tune(LowLatency, true);
        Tune(BFrames, 0);
        Tune(GopSize, 1 << 20);             // key frames only when the TV asks for one
        Tune(Speed, 33);
        SetRate(bitrate);

        IntPtr type;
        Com.Check(Mf.MFCreateMediaType(out type), "MFCreateMediaType");
        Mf.Set(type, Mf.MajorType, Mf.Video);
        Mf.Set(type, Mf.SubType, format);
        Mf.Set(type, Mf.AvgBitrate, (uint)bitrate);
        Mf.Set(type, Mf.Profile, format == Mf.Hevc ? 1u : 100u);
        Describe(type, width, height);
        int hr = Mf.SetOutputType(t, type);
        Com.Release(ref type);
        Com.Check(hr, Name + " at " + width + "×" + height);

        Com.Check(Mf.MFCreateMediaType(out type), "MFCreateMediaType");
        Mf.Set(type, Mf.MajorType, Mf.Video);
        Mf.Set(type, Mf.SubType, Mf.Nv12);
        Describe(type, width, height);
        hr = Mf.SetInputType(t, type);
        Com.Release(ref type);
        Com.Check(hr, Name + " input");

        events = Com.Query(t, Mf.EventGenerator);
        Mf.Message(t, 0x10000000, IntPtr.Zero);                         // begin streaming
        Com.Check(Mf.Message(t, 0x10000003, IntPtr.Zero), Name);        // start of stream
    }

    void Describe(IntPtr type, int width, int height)
    {
        Mf.Set(type, Mf.FrameSize, (uint)width, (uint)height);
        Mf.Set(type, Mf.FrameRate, (uint)fps, 1);
        Mf.Set(type, Mf.PixelAspect, 1, 1);
        Mf.Set(type, Mf.Interlace, 2);
        Mf.Set(type, Mf.YuvMatrix, 1);
        Mf.Set(type, Mf.Primaries, 2);
        Mf.Set(type, Mf.Transfer, 5);
        Mf.Set(type, Mf.NominalRange, 2);
    }

    bool Tune(Guid what, Variant v)
    {
        int hr = codec == IntPtr.Zero ? -1 : ((delegate* unmanaged[Stdcall]<IntPtr, Guid*, Variant*, int>)Com.Vt(codec)[9])(codec, &what, &v);
        return hr >= 0;
    }
    bool Tune(Guid what, uint value) { return Tune(what, new Variant { Type = 19, U = value }); }
    bool Tune(Guid what, bool value) { return Tune(what, new Variant { Type = 11, B = (short)(value ? -1 : 0) }); }

    /// <summary>Changes the bitrate while running.</summary>
    public void SetRate(int bitrate)
    {
        Tune(MeanBitrate, (uint)bitrate);
        Tune(MaxBitrate, (uint)bitrate);
        Tune(BufferSize, (uint)((long)bitrate * 4 / fps));      // a frame can't be much bigger than its share
    }

    /// <summary>Gives the encoder one picture. False if it's too busy to take it.</summary>
    public bool Submit(IntPtr texture, long time, bool key)
    {
        if (Failed != null) throw Failed;
        if (!wanted.Wait(100)) return false;
        IntPtr buffer, sample;
        Guid iid = Gpu.IID_Texture2D;
        Com.Check(Mf.MFCreateDXGISurfaceBuffer(ref iid, texture, 0, 0, out buffer), "MFCreateDXGISurfaceBuffer");
        Mf.SetLength(buffer, Mf.MaxLength(buffer));
        Com.Check(Mf.MFCreateSample(out sample), "MFCreateSample");
        try
        {
            Mf.AddBuffer(sample, buffer);
            Mf.SetTime(sample, time, Clock.Second / fps);
            if (key) Tune(ForceKey, 1);
            Interlocked.Increment(ref inside);
            int hr = Mf.Input(transform, sample);
            if (hr < 0) { Interlocked.Decrement(ref inside); Com.Check(hr, Name); }
            return true;
        }
        finally { Com.Release(ref sample); Com.Release(ref buffer); }
    }

    void Pump()
    {
        try
        {
            while (!closing)
            {
                IntPtr e;
                int hr = ((delegate* unmanaged[Stdcall]<IntPtr, uint, IntPtr*, int>)Com.Vt(events)[3])(events, 0, &e);
                if (hr < 0) { if (!closing) Failed = new COMException(Name + " stopped (0x" + hr.ToString("X8") + ")", hr); return; }
                uint kind;
                ((delegate* unmanaged[Stdcall]<IntPtr, uint*, int>)Com.Vt(e)[33])(e, &kind);
                Com.Release(ref e);
                if (kind == 601) wanted.Release();              // wants a picture
                else if (kind == 602) Take();                   // has a frame
                else if (kind == 1) { Failed = new COMException(Name + " reported an error."); return; }
            }
        }
        catch (Exception x) { if (!closing) Failed = x; }
    }

    void Take()
    {
        var d = new Mf.OutputData();
        int hr = Mf.Output(transform, ref d);
        if (hr == unchecked((int)0xC00D6D61))                   // it settled its format and wants that confirmed
        {
            IntPtr t = transform, type;
            Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, uint, uint, IntPtr*, int>)Com.Vt(t)[14])(t, 0, 0, &type), Name);
            hr = Mf.SetOutputType(t, type);
            Com.Release(ref type);
            Com.Check(hr, Name);
            return;
        }
        Com.Check(hr, Name);
        Com.Release(ref d.Events);
        if (d.Sample == IntPtr.Zero) return;
        bool key; long time; int n;
        try
        {
            key = Mf.Get(d.Sample, Mf.CleanPoint) != 0;
            time = Mf.Time(d.Sample);
            n = Mf.Read(d.Sample, ref buffer);
        }
        finally { Com.Release(ref d.Sample); }
        Interlocked.Decrement(ref inside);
        if (!closing) output(buffer, n, key, time);
    }

    void Close()
    {
        if (activate != IntPtr.Zero && transform != IntPtr.Zero) ((delegate* unmanaged[Stdcall]<IntPtr, int>)Com.Vt(activate)[34])(activate);
        Com.Release(ref events); Com.Release(ref codec); Com.Release(ref transform); Com.Release(ref manager); Com.Release(ref activate);
    }

    public void Dispose()
    {
        closing = true;
        if (transform != IntPtr.Zero)
        {
            Mf.Message(transform, 0x10000002, IntPtr.Zero);     // end of stream
            Mf.Message(transform, 0, IntPtr.Zero);              // flush
            ((delegate* unmanaged[Stdcall]<IntPtr, int>)Com.Vt(activate)[34])(activate);    // shutdown wakes the event thread
        }
        if (thread != null) thread.Join(1000);
        Com.Release(ref events); Com.Release(ref codec); Com.Release(ref transform); Com.Release(ref manager); Com.Release(ref activate);
    }
}

/// <summary>Windows' own AAC encoder: 1024 samples of 48 kHz stereo in, one ADTS frame out.</summary>
unsafe sealed class AacEncoder : IDisposable
{
    public const int Samples = 1024;
    IntPtr transform;
    byte[] buffer;
    readonly int outputSize;

    public AacEncoder(int bitrate)
    {
        Mf.Start();
        Guid clsid = new Guid("93AF0C51-2275-45d2-A35B-F2BA21CAED00"), iid = Mf.Transform;
        Com.Check(Mf.CoCreateInstance(ref clsid, IntPtr.Zero, 1, ref iid, out transform), "AAC encoder");
        IntPtr type;
        Com.Check(Mf.MFCreateMediaType(out type), "MFCreateMediaType");
        Mf.Set(type, Mf.MajorType, Mf.Audio);
        Mf.Set(type, Mf.SubType, Mf.Pcm);
        Mf.Set(type, Mf.BitsPerSample, 16); Mf.Set(type, Mf.SampleRate, 48000); Mf.Set(type, Mf.Channels, 2);
        Mf.Set(type, Mf.BlockAlign, 4); Mf.Set(type, Mf.BytesPerSecond, 192000);
        int hr = Mf.SetInputType(transform, type);
        Com.Release(ref type);
        Com.Check(hr, "AAC input");
        Com.Check(Mf.MFCreateMediaType(out type), "MFCreateMediaType");
        Mf.Set(type, Mf.MajorType, Mf.Audio);
        Mf.Set(type, Mf.SubType, Mf.Aac);
        Mf.Set(type, Mf.BitsPerSample, 16); Mf.Set(type, Mf.SampleRate, 48000); Mf.Set(type, Mf.Channels, 2);
        Mf.Set(type, Mf.BytesPerSecond, (uint)(bitrate / 8)); Mf.Set(type, Mf.AacPayload, 1);
        hr = Mf.SetOutputType(transform, type);
        Com.Release(ref type);
        Com.Check(hr, "AAC at " + bitrate / 1000 + " kbps");
        Mf.StreamInfo info;
        IntPtr t = transform;
        ((delegate* unmanaged[Stdcall]<IntPtr, uint, Mf.StreamInfo*, int>)Com.Vt(t)[7])(t, 0, &info);
        outputSize = Math.Max(8192, (int)info.Size);
        Mf.Message(transform, 0x10000000, IntPtr.Zero);
        Mf.Message(transform, 0x10000003, IntPtr.Zero);
    }

    public void Encode(short[] pcm, long time, Action<byte[], int> output)
    {
        IntPtr b, sample; int n;
        Com.Check(Mf.MFCreateMemoryBuffer(Samples * 4, out b), "MFCreateMemoryBuffer");
        Com.Check(Mf.MFCreateSample(out sample), "MFCreateSample");
        try
        {
            Marshal.Copy(pcm, 0, Mf.Lock(b, out n), Samples * 2);
            Mf.Unlock(b);
            Mf.SetLength(b, Samples * 4);
            Mf.AddBuffer(sample, b);
            Mf.SetTime(sample, time, Clock.Second * Samples / 48000);
            Com.Check(Mf.Input(transform, sample), "AAC encoder");
        }
        finally { Com.Release(ref sample); Com.Release(ref b); }

        while (true)
        {
            Com.Check(Mf.MFCreateMemoryBuffer(outputSize, out b), "MFCreateMemoryBuffer");
            Com.Check(Mf.MFCreateSample(out sample), "MFCreateSample");
            try
            {
                Mf.AddBuffer(sample, b);
                var d = new Mf.OutputData { Sample = sample };
                int hr = Mf.Output(transform, ref d);
                Com.Release(ref d.Events);
                if (hr == unchecked((int)0xC00D6D72)) return;       // needs more input
                Com.Check(hr, "AAC encoder");
                n = Mf.Read(sample, ref buffer);
            }
            finally { Com.Release(ref sample); Com.Release(ref b); }
            if (n > 0) output(buffer, n);
        }
    }

    public void Dispose() { Com.Release(ref transform); }
}
