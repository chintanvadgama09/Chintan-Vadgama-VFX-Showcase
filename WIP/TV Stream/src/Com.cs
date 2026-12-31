using System;
using System.Diagnostics;
using System.Runtime.InteropServices;

/// <summary>
/// The thin layer between C# and Windows' native video APIs. Objects are raw pointers and calls go
/// straight through their vtables: no wrapper library to ship, and nothing for the garbage collector
/// to do 60 times a second.
/// </summary>
unsafe static class Com
{
    public static void** Vt(IntPtr p) { return *(void***)p; }

    public static void Check(int hr, string what)
    {
        if (hr < 0) throw new COMException(what + " failed (0x" + hr.ToString("X8") + ")", hr);
    }

    public static IntPtr Query(IntPtr p, Guid iid, bool required = true)
    {
        IntPtr o;
        int hr = Marshal.QueryInterface(p, ref iid, out o);
        if (hr < 0 && required) Check(hr, "QueryInterface " + iid);
        return hr < 0 ? IntPtr.Zero : o;
    }

    public static void Release(ref IntPtr p)
    {
        if (p != IntPtr.Zero) { Marshal.Release(p); p = IntPtr.Zero; }
    }
}

/// <summary>One clock for everything: 100 ns units of the performance counter, which is also what
/// Windows stamps on captured frames and sound.</summary>
static class Clock
{
    static readonly double toTicks = 1e7 / Stopwatch.Frequency;
    public const long Ms = 10000, Second = 10000000;
    public static long Now { get { return (long)(Stopwatch.GetTimestamp() * toTicks); } }
}

unsafe static class Dxgi
{
    [DllImport("dxgi.dll")] static extern int CreateDXGIFactory1(ref Guid iid, out IntPtr factory);
    static Guid IID_Factory1 = new Guid("770aae78-f26f-4dba-a829-253c83d1b387");

    [StructLayout(LayoutKind.Sequential)]
    struct AdapterDesc
    {
        public fixed ushort Name[128];     // UTF-16, but "char" would stop it being passed as is
        public uint Vendor, Device, SubSys, Revision;
        public UIntPtr VideoMemory, SystemMemory, SharedMemory;
        public long Luid;
        public uint Flags;
    }

    [StructLayout(LayoutKind.Sequential)]
    struct OutputDesc
    {
        public fixed ushort Name[32];
        public int Left, Top, Right, Bottom, Attached, Rotation;
        public IntPtr Monitor;
    }

    public class Adapter
    {
        public string Name;
        public long Luid;
        public uint Vendor;
        public System.Collections.Generic.List<IntPtr> Monitors = new System.Collections.Generic.List<IntPtr>();
    }

    /// <summary>Calls back with every real graphics card. The pointer is only good during the call.</summary>
    public static void EachAdapter(Action<IntPtr, Adapter> found)
    {
        IntPtr factory;
        Com.Check(CreateDXGIFactory1(ref IID_Factory1, out factory), "CreateDXGIFactory1");
        try
        {
            for (uint i = 0; ; i++)
            {
                IntPtr adapter;
                if (((delegate* unmanaged[Stdcall]<IntPtr, uint, IntPtr*, int>)Com.Vt(factory)[12])(factory, i, &adapter) < 0) break;
                AdapterDesc d;
                ((delegate* unmanaged[Stdcall]<IntPtr, AdapterDesc*, int>)Com.Vt(adapter)[10])(adapter, &d);
                if ((d.Flags & 2) == 0)     // not the software renderer
                {
                    var a = new Adapter { Name = new string((char*)d.Name), Luid = d.Luid, Vendor = d.Vendor };
                    for (uint o = 0; ; o++)
                    {
                        IntPtr output;
                        if (((delegate* unmanaged[Stdcall]<IntPtr, uint, IntPtr*, int>)Com.Vt(adapter)[7])(adapter, o, &output) < 0) break;
                        OutputDesc od;
                        if (((delegate* unmanaged[Stdcall]<IntPtr, OutputDesc*, int>)Com.Vt(output)[7])(output, &od) >= 0) a.Monitors.Add(od.Monitor);
                        Com.Release(ref output);
                    }
                    found(adapter, a);
                }
                Com.Release(ref adapter);
            }
        }
        finally { Com.Release(ref factory); }
    }
}

/// <summary>A Direct3D device on one graphics card, shared by capture, scaling and encoding so a
/// frame never has to leave the card until it's compressed.</summary>
unsafe sealed class Gpu : IDisposable
{
    [DllImport("d3d11.dll")]
    static extern int D3D11CreateDevice(IntPtr adapter, int driverType, IntPtr software, uint flags, uint[] levels, uint levelCount,
        uint sdk, out IntPtr device, out uint level, out IntPtr context);

    public static readonly Guid IID_Texture2D = new Guid("6f15aaf2-d208-4e89-9ab4-489535d34f9c");
    static readonly Guid IID_Multithread = new Guid("9b7e4e00-342c-4106-a19f-4f2704f689f0");
    static readonly Guid IID_VideoDevice = new Guid("10ec4d5b-975a-4689-b9e4-d0aac30fe333");
    static readonly Guid IID_VideoContext = new Guid("61f21c45-3c0e-4a74-9cea-67100d9ad5e4");
    public static readonly Guid IID_DxgiDevice = new Guid("54ec77fa-1377-44e6-8c32-88fd5f44c84c");

    public const int BGRA = 87, NV12 = 103;

    public IntPtr Device, Context, VideoDevice, VideoContext;
    public string Name;
    public long Luid;

    [StructLayout(LayoutKind.Sequential)]
    struct TextureDesc { public uint Width, Height, Mips, Array; public int Format; public uint Samples, SampleQuality; public int Usage; public uint Bind, Cpu, Misc; }

    public Gpu(long luid)
    {
        Dxgi.EachAdapter((adapter, info) =>
        {
            if (Device != IntPtr.Zero || info.Luid != luid) return;
            uint level;
            // BGRA support for capture, video support for the scaler and the encoder
            Com.Check(D3D11CreateDevice(adapter, 0, IntPtr.Zero, 0x20 | 0x800, new uint[] { 0xb100, 0xb000 }, 2, 7, out Device, out level, out Context), "D3D11CreateDevice");
            Name = info.Name; Luid = info.Luid;
        });
        if (Device == IntPtr.Zero) throw new InvalidOperationException("That graphics card isn't available any more.");

        IntPtr mt = Com.Query(Device, IID_Multithread);
        ((delegate* unmanaged[Stdcall]<IntPtr, int, int>)Com.Vt(mt)[5])(mt, 1);
        Com.Release(ref mt);

        // Ask to go ahead of a game that has the card at 100%. Windows may say no; that's fine.
        IntPtr dx = Com.Query(Device, IID_DxgiDevice);
        ((delegate* unmanaged[Stdcall]<IntPtr, int, int>)Com.Vt(dx)[10])(dx, 7);
        Com.Release(ref dx);

        VideoDevice = Com.Query(Device, IID_VideoDevice);
        VideoContext = Com.Query(Context, IID_VideoContext);
    }

    public IntPtr Texture(int width, int height, int format, uint bind)
    {
        var d = new TextureDesc { Width = (uint)width, Height = (uint)height, Mips = 1, Array = 1, Format = format, Samples = 1, Bind = bind };
        IntPtr t;
        Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, TextureDesc*, void*, IntPtr*, int>)Com.Vt(Device)[5])(Device, &d, null, &t), "CreateTexture2D");
        return t;
    }

    public static void Size(IntPtr texture, out int width, out int height)
    {
        TextureDesc d;
        ((delegate* unmanaged[Stdcall]<IntPtr, TextureDesc*, void>)Com.Vt(texture)[10])(texture, &d);
        width = (int)d.Width; height = (int)d.Height;
    }

    public void Dispose()
    {
        Com.Release(ref VideoContext); Com.Release(ref VideoDevice);
        Com.Release(ref Context); Com.Release(ref Device);
    }
}

/// <summary>Scales a captured picture and turns it into the NV12 the encoder wants, on the card's
/// video hardware.</summary>
unsafe sealed class Scaler : IDisposable
{
    [StructLayout(LayoutKind.Sequential)]
    struct ContentDesc { public int FrameFormat; public uint InNum, InDen, InWidth, InHeight, OutNum, OutDen, OutWidth, OutHeight; public int Usage; }
    [StructLayout(LayoutKind.Sequential)]
    struct InputViewDesc { public uint FourCC; public int Dimension; public uint Mip, Slice; }
    [StructLayout(LayoutKind.Sequential)]
    struct OutputViewDesc { public int Dimension; public uint A, B, C; }
    [StructLayout(LayoutKind.Sequential)]
    struct Stream { public int Enable; public uint OutputIndex, InputFrame, Past, Future; public IntPtr PastSurfaces, Input, FutureSurfaces, PastRight, InputRight, FutureRight; }
    [StructLayout(LayoutKind.Sequential)]
    struct Rect { public int Left, Top, Right, Bottom; }

    const int Ring = 8;     // the encoder may still be reading the last few
    readonly Gpu gpu;
    IntPtr enumerator, processor;
    readonly IntPtr[] textures = new IntPtr[Ring], views = new IntPtr[Ring];
    int next;
    public readonly int InWidth, InHeight, Width, Height;

    public Scaler(Gpu gpu, int inWidth, int inHeight, int width, int height, int fps)
    {
        this.gpu = gpu; InWidth = inWidth; InHeight = inHeight; Width = width; Height = height;
        var d = new ContentDesc { InNum = (uint)fps, InDen = 1, InWidth = (uint)inWidth, InHeight = (uint)inHeight, OutNum = (uint)fps, OutDen = 1, OutWidth = (uint)width, OutHeight = (uint)height, Usage = 1 };
        IntPtr e, p;
        IntPtr vd = gpu.VideoDevice, vc = gpu.VideoContext;
        Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, ContentDesc*, IntPtr*, int>)Com.Vt(vd)[10])(vd, &d, &e), "CreateVideoProcessorEnumerator");
        enumerator = e;
        Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, uint, IntPtr*, int>)Com.Vt(vd)[4])(vd, e, 0, &p), "CreateVideoProcessor");
        processor = p;

        uint full = 2 << 4, tv = 1 << 2 | 1 << 4;       // RGB 0-255 in, BT.709 16-235 out
        ((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, uint, uint*, void>)Com.Vt(vc)[28])(vc, p, 0, &full);
        ((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, uint*, void>)Com.Vt(vc)[15])(vc, p, &tv);
        // No driver "enhancements": they change the picture and cost time
        ((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, uint, int, void>)Com.Vt(vc)[37])(vc, p, 0, 0);
        var target = new Rect { Right = width, Bottom = height };
        ((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, uint, int, Rect*, void>)Com.Vt(vc)[31])(vc, p, 0, 1, &target);

        for (int i = 0; i < Ring; i++)
        {
            textures[i] = gpu.Texture(width, height, Gpu.NV12, 0x20);
            var vdsc = new OutputViewDesc { Dimension = 1 };
            IntPtr v;
            Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, IntPtr, OutputViewDesc*, IntPtr*, int>)Com.Vt(vd)[9])(vd, textures[i], e, &vdsc, &v), "CreateVideoProcessorOutputView");
            views[i] = v;
        }
    }

    /// <summary>Returns one of the scaler's own textures; it stays valid for the next few calls.</summary>
    public IntPtr Convert(IntPtr source, int contentWidth, int contentHeight)
    {
        IntPtr vd = gpu.VideoDevice, vc = gpu.VideoContext, input;
        var d = new InputViewDesc { Dimension = 1 };
        Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, IntPtr, InputViewDesc*, IntPtr*, int>)Com.Vt(vd)[8])(vd, source, enumerator, &d, &input), "CreateVideoProcessorInputView");
        try
        {
            var from = new Rect { Right = Math.Min(contentWidth, InWidth), Bottom = Math.Min(contentHeight, InHeight) };
            ((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, uint, int, Rect*, void>)Com.Vt(vc)[30])(vc, processor, 0, 1, &from);
            var s = new Stream { Enable = 1, Input = input };
            int i = next; next = (next + 1) % Ring;
            Com.Check(((delegate* unmanaged[Stdcall]<IntPtr, IntPtr, IntPtr, uint, uint, Stream*, int>)Com.Vt(vc)[53])(vc, processor, views[i], 0, 1, &s), "VideoProcessorBlt");
            return textures[i];
        }
        finally { Com.Release(ref input); }
    }

    public void Dispose()
    {
        for (int i = 0; i < Ring; i++) { Com.Release(ref views[i]); Com.Release(ref textures[i]); }
        Com.Release(ref processor); Com.Release(ref enumerator);
    }
}
