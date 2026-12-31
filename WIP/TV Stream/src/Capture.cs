using System;
using System.Collections.Generic;
using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;
using System.Runtime.InteropServices.WindowsRuntime;
using System.Text;
using System.Threading;
using ApiInformation = Windows.Foundation.Metadata.ApiInformation;
using Windows.Graphics.Capture;
using Windows.Graphics.DirectX;
using Windows.Graphics.DirectX.Direct3D11;

/// <summary>Something that can be put on the TV: a whole screen or one window.</summary>
class Source
{
    public string Id { get; set; }
    public string Title { get; set; }
    public string Detail { get; set; }
    public IntPtr Handle;
    public bool IsScreen;
    public override string ToString() { return Title; }
}

/// <summary>Finds the screens and windows there are to stream.</summary>
static class Sources
{
    [StructLayout(LayoutKind.Sequential)] struct Rect { public int Left, Top, Right, Bottom; }
    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    struct MonitorInfo { public int Size; public Rect Monitor, Work; public uint Flags; [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string Device; }
    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    struct DisplayDevice
    {
        public int Size;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string Name;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string Description;
        public uint Flags;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string Id;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string Key;
    }
    delegate bool MonitorProc(IntPtr monitor, IntPtr dc, ref Rect r, IntPtr data);
    delegate bool WindowProc(IntPtr window, IntPtr data);
    [DllImport("user32.dll")] static extern bool EnumDisplayMonitors(IntPtr dc, IntPtr clip, MonitorProc proc, IntPtr data);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern bool GetMonitorInfo(IntPtr monitor, ref MonitorInfo info);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern bool EnumDisplayDevices(string device, uint index, ref DisplayDevice d, uint flags);
    [DllImport("user32.dll")] static extern bool EnumWindows(WindowProc proc, IntPtr data);
    [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr w);
    [DllImport("user32.dll")] static extern bool IsIconic(IntPtr w);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetWindowText(IntPtr w, StringBuilder s, int max);
    [DllImport("user32.dll")] static extern IntPtr GetWindowLongPtr(IntPtr w, int index);
    [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr w, out uint pid);
    [DllImport("dwmapi.dll")] static extern int DwmGetWindowAttribute(IntPtr w, int what, out int value, int size);

    public static List<Source> Screens()
    {
        var list = new List<Source>();
        EnumDisplayMonitors(IntPtr.Zero, IntPtr.Zero, delegate(IntPtr m, IntPtr dc, ref Rect r, IntPtr data)
        {
            var info = new MonitorInfo { Size = Marshal.SizeOf(typeof(MonitorInfo)) };
            if (!GetMonitorInfo(m, ref info)) return true;
            var d = new DisplayDevice { Size = Marshal.SizeOf(typeof(DisplayDevice)) };
            string name = EnumDisplayDevices(info.Device, 0, ref d, 0) ? d.Description : "";
            bool main = (info.Flags & 1) != 0;
            var s = new Source
            {
                Id = "screen:" + info.Device, Handle = m, IsScreen = true,
                Title = main ? "Main screen" : "Screen " + info.Device.Substring(info.Device.Length - 1),
                Detail = (info.Monitor.Right - info.Monitor.Left) + " × " + (info.Monitor.Bottom - info.Monitor.Top) + (name == "" || name.StartsWith("Generic") ? "" : " · " + name)
            };
            if (main) list.Insert(0, s); else list.Add(s);
            return true;
        }, IntPtr.Zero);
        return list;
    }

    public static List<Source> OpenWindows()
    {
        var list = new List<Source>();
        uint self = (uint)System.Diagnostics.Process.GetCurrentProcess().Id;
        EnumWindows((w, data) =>
        {
            if (!IsWindowVisible(w) || IsIconic(w)) return true;
            if (((long)GetWindowLongPtr(w, -20) & 0x80) != 0) return true;      // tool window
            int cloaked;
            if (DwmGetWindowAttribute(w, 14, out cloaked, 4) == 0 && cloaked != 0) return true;
            var title = new StringBuilder(200);
            GetWindowText(w, title, 200);
            uint pid;
            GetWindowThreadProcessId(w, out pid);
            if (title.Length == 0 || pid == self || title.ToString() == "Program Manager") return true;
            string app = "";
            try { using (var p = System.Diagnostics.Process.GetProcessById((int)pid)) app = p.ProcessName; } catch { }
            list.Add(new Source { Id = "window:" + title, Title = title.ToString(), Detail = app, Handle = w });
            return true;
        }, IntPtr.Zero);
        return list;
    }

    [DllImport("user32.dll")] static extern IntPtr MonitorFromWindow(IntPtr w, uint flags);
    public static IntPtr MonitorOf(Source s) { return s.IsScreen ? s.Handle : MonitorFromWindow(s.Handle, 2); }
}

/// <summary>Windows Graphics Capture. Pictures arrive on the graphics card the moment Windows shows
/// them, and only when something on screen changed.</summary>
sealed class Capture : IDisposable
{
    [ComImport, Guid("3628E81B-3CAC-4C60-B7F4-23CE0E0C3356"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IItemInterop
    {
        IntPtr CreateForWindow(IntPtr window, ref Guid iid);
        IntPtr CreateForMonitor(IntPtr monitor, ref Guid iid);
    }
    [ComImport, Guid("A9B3D012-3DF2-4EE3-B8D1-8695F457D3C1"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IDxgiAccess { IntPtr GetInterface(ref Guid iid); }
    [DllImport("d3d11.dll")] static extern int CreateDirect3D11DeviceFromDXGIDevice(IntPtr dxgi, out IntPtr device);

    readonly GraphicsCaptureItem item;
    readonly IDirect3DDevice device;
    readonly Direct3D11CaptureFramePool pool;
    readonly GraphicsCaptureSession session;
    readonly AutoResetEvent wake;
    Direct3D11CaptureFrame held;
    Windows.Graphics.SizeInt32 size;
    public volatile bool Closed;

    public int Width { get { return size.Width; } }
    public int Height { get { return size.Height; } }

    public Capture(Gpu gpu, Source source, bool cursor, AutoResetEvent wake)
    {
        this.wake = wake;
        if (!GraphicsCaptureSession.IsSupported()) throw new NotSupportedException("This version of Windows can't capture the screen this way.");
        var interop = (IItemInterop)WindowsRuntimeMarshal.GetActivationFactory(typeof(GraphicsCaptureItem));
        Guid iid = new Guid("79C3F95B-31F7-4EC2-A464-632EF5D30760");
        IntPtr raw;
        try { raw = source.IsScreen ? interop.CreateForMonitor(source.Handle, ref iid) : interop.CreateForWindow(source.Handle, ref iid); }
        catch (Exception e) { throw new InvalidOperationException("“" + source.Title + "” isn't there any more. Pick it again.", e); }
        item = (GraphicsCaptureItem)Marshal.GetObjectForIUnknown(raw);
        Marshal.Release(raw);
        item.Closed += (s, e) => { Closed = true; wake.Set(); };
        size = item.Size;

        IntPtr dxgi = Com.Query(gpu.Device, Gpu.IID_DxgiDevice), d;
        int hr = CreateDirect3D11DeviceFromDXGIDevice(dxgi, out d);
        Com.Release(ref dxgi);
        Com.Check(hr, "CreateDirect3D11DeviceFromDXGIDevice");
        device = (IDirect3DDevice)Marshal.GetObjectForIUnknown(d);
        Marshal.Release(d);

        pool = Direct3D11CaptureFramePool.CreateFreeThreaded(device, DirectXPixelFormat.B8G8R8A8UIntNormalized, 3, size);
        pool.FrameArrived += (p, e) => wake.Set();
        session = pool.CreateCaptureSession(item);
        const string type = "Windows.Graphics.Capture.GraphicsCaptureSession";
        if (ApiInformation.IsPropertyPresent(type, "IsCursorCaptureEnabled")) SetCursor(cursor);
        if (ApiInformation.IsPropertyPresent(type, "IsBorderRequired")) HideBorder();
        if (ApiInformation.IsPropertyPresent(type, "MinUpdateInterval")) FullSpeed();
        session.StartCapture();
    }

    // Newer Windows features, each in its own method so an older Windows never has to load it.
    [MethodImpl(MethodImplOptions.NoInlining)] void SetCursor(bool on) { session.IsCursorCaptureEnabled = on; }
    [MethodImpl(MethodImplOptions.NoInlining)] void HideBorder() { try { session.IsBorderRequired = false; } catch { } }
    [MethodImpl(MethodImplOptions.NoInlining)] void FullSpeed() { try { session.MinUpdateInterval = TimeSpan.FromMilliseconds(2); } catch { } }

    public bool Cursor { set { try { SetCursor(value); } catch { } } }

    /// <summary>Moves on to the newest picture. False if nothing new came.</summary>
    public bool Advance()
    {
        bool any = false;
        while (true)
        {
            var f = pool.TryGetNextFrame();
            if (f == null) return any;
            if (held != null) held.Dispose();
            held = f;
            any = true;
        }
    }

    /// <summary>The newest picture as a Direct3D texture (release it), and when it was on screen.</summary>
    public IntPtr Texture(out int width, out int height, out long time)
    {
        width = held.ContentSize.Width; height = held.ContentSize.Height;
        time = held.SystemRelativeTime.Ticks;
        var surface = held.Surface;
        Guid iid = Gpu.IID_Texture2D;
        IntPtr t = ((IDxgiAccess)(object)surface).GetInterface(ref iid);
        Marshal.ReleaseComObject(surface);
        return t;
    }

    /// <summary>Call once done with the held picture, so Windows can reuse it. A window that changed
    /// size gets buffers of the new size from here on.</summary>
    public void Done()
    {
        if (held == null) return;
        var now = held.ContentSize;
        held.Dispose();
        held = null;
        if ((now.Width != size.Width || now.Height != size.Height) && now.Width > 0 && now.Height > 0)
        {
            size = now;
            pool.Recreate(device, DirectXPixelFormat.B8G8R8A8UIntNormalized, 3, size);
        }
    }

    public void Dispose()
    {
        try { if (held != null) held.Dispose(); } catch { }
        try { session.Dispose(); } catch { }
        try { pool.Dispose(); } catch { }
        try { device.Dispose(); } catch { }
    }
}
