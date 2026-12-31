using System;
using System.Collections.Generic;
using System.Collections.ObjectModel;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Interop;
using System.Windows.Markup;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Threading;

/// <summary>The window. Everything in it applies at once, also while streaming.</summary>
sealed class App
{
    [DllImport("dwmapi.dll")] static extern int DwmSetWindowAttribute(IntPtr w, int what, ref int value, int size);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern IntPtr FindWindow(string kind, string title);
    [DllImport("user32.dll")] static extern bool ShowWindow(IntPtr w, int how);
    [DllImport("user32.dll")] static extern bool SetForegroundWindow(IntPtr w);

    static readonly string file = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "TV Stream", "settings.json");

    class Preset { public int Lines, Fps, Mbps, Delay; public bool Hevc; }
    static readonly Dictionary<string, Preset> presets = new Dictionary<string, Preset>
    {
        { "balanced", new Preset { Lines = 1080, Fps = 60, Mbps = 20, Delay = 100 } },
        { "games", new Preset { Lines = 1080, Fps = 60, Mbps = 25, Delay = 50 } },
        { "movies", new Preset { Lines = 0, Fps = 60, Mbps = 40, Delay = 300, Hevc = true } },
        { "desktop", new Preset { Lines = 0, Fps = 60, Mbps = 30, Delay = 80, Hevc = true } },
    };

    readonly Window window;
    readonly Settings settings;
    readonly ObservableCollection<Tv> tvs = new ObservableCollection<Tv>();
    readonly DispatcherTimer save, volumeTimer;
    Streamer streamer;
    State state = State.Idle;
    bool filling, searching, closing, volumeFromTv;
    bool hevcWorks = true;
    int lastSkipped, calm;

    T Get<T>(string name) where T : class { return (T)window.FindName(name); }
    TextBlock Text(string name) { return Get<TextBlock>(name); }
    CheckBox Check(string name) { return Get<CheckBox>(name); }
    Slider Slide(string name) { return Get<Slider>(name); }
    ComboBox Combo(string name) { return Get<ComboBox>(name); }
    Brush Paint(string name) { return (Brush)window.FindResource(name); }

    public static void ShowRunning()
    {
        IntPtr w = FindWindow(null, "TV Stream");
        if (w == IntPtr.Zero) return;
        ShowWindow(w, 9);
        SetForegroundWindow(w);
    }

    public static int Run()
    {
        var application = new Application();
        return application.Run(new App().window);
    }

    App()
    {
        using (var s = typeof(App).Assembly.GetManifestResourceStream("Window.xaml")) window = (Window)XamlReader.Load(s);
        using (var s = typeof(App).Assembly.GetManifestResourceStream("icon.ico"))
            window.Icon = BitmapFrame.Create(s, BitmapCreateOptions.None, BitmapCacheOption.OnLoad);
        window.SourceInitialized += (s, e) =>
        {
            IntPtr h = new WindowInteropHelper(window).Handle;
            int on = 1, colour = 0x1A1615;
            DwmSetWindowAttribute(h, 20, ref on, 4);
            DwmSetWindowAttribute(h, 35, ref colour, 4);        // title bar in the window's own colour (Windows 11)
        };
        window.MaxHeight = Math.Max(560, SystemParameters.WorkArea.Height);

        settings = Load();
        save = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(600) };
        save.Tick += (s, e) => { save.Stop(); Store(); };
        volumeTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(80) };
        volumeTimer.Tick += (s, e) => { volumeTimer.Stop(); if (streamer != null) streamer.SetTvVolume(Slide("Volume").Value / 100); };

        Choices("Lines", new[] { "720p", "1080p", "1440p", "4K", "Same as PC" }, new[] { 720, 1080, 1440, 2160, 0 }, v => settings.Lines = v);
        Choices("Fps", new[] { "30", "60" }, new[] { 30, 60 }, v => settings.Fps = v);
        Choices("Format", new[] { "H.264", "HEVC" }, new[] { 0, 1 }, v => settings.Hevc = v == 1);
        Choices("SoundKbps", new[] { "96", "128", "192" }, new[] { 96, 128, 192 }, v => settings.SoundKbps = v, false);
        foreach (string name in presets.Keys)
        {
            string p = name;
            Get<RadioButton>("P_" + p).Checked += (s, e) => { if (!filling) UsePreset(p); };
        }
        Slide("Mbps").ValueChanged += (s, e) => { if (!filling) { settings.Mbps = Round(FromSlider(e.NewValue, 2, 100)); Changed(true); } };
        Slide("Delay").ValueChanged += (s, e) => { if (!filling) { settings.Delay = Round(FromSlider(e.NewValue, 30, 600)); Changed(true); } };
        Slide("Sync").ValueChanged += (s, e) => { if (!filling) { settings.SoundSync = (int)e.NewValue; Changed(false); } };
        Switch("Adapt", v => settings.Adapt = v);
        Switch("CursorOn", v => settings.Cursor = v);
        Switch("SoundOn", v => settings.Sound = v);
        Switch("MutePc", v => settings.MutePc = v);
        Slide("Volume").ValueChanged += (s, e) => { if (!volumeFromTv && !volumeTimer.IsEnabled) volumeTimer.Start(); };

        var tvList = Combo("Tvs");
        tvList.ItemsSource = tvs;
        tvList.SelectionChanged += (s, e) =>
        {
            var tv = tvList.SelectedItem as Tv;
            if (tv != null) { settings.TvId = tv.Id; settings.TvName = tv.Name; settings.TvAddress = tv.Address; Later(); }
            Show();
        };
        if (settings.TvAddress != "")
        {
            tvs.Add(new Tv { Id = settings.TvId, Name = settings.TvName, Address = settings.TvAddress });
            tvList.SelectedIndex = 0;
        }
        Get<Button>("Refresh").Click += (s, e) => Search();
        Get<Button>("ByAddress").Click += (s, e) =>
        {
            var box = Get<StackPanel>("AddressBox");
            box.Visibility = box.Visibility == Visibility.Visible ? Visibility.Collapsed : Visibility.Visible;
            if (box.Visibility == Visibility.Visible) Get<TextBox>("Address").Focus();
        };
        Get<Button>("Add").Click += (s, e) => AddTv(Get<TextBox>("Address").Text.Trim());

        var shows = Combo("Shows");
        shows.DropDownOpened += (s, e) => FillSources();
        shows.SelectionChanged += (s, e) =>
        {
            var source = shows.SelectedItem as Source;
            if (filling || source == null) return;
            settings.SourceId = source.Id;
            Later();
            if (streamer != null) Restart();
        };
        FillSources();

        Get<Button>("Go").Click += (s, e) => { if (state == State.Idle) Start(); else Stop(); };
        window.Closing += (s, e) =>
        {
            closing = true;
            Store();
            if (streamer != null) { streamer.Stop(); streamer.Wait(4000); }     // closes it on the TV and unmutes this PC
        };
        window.Loaded += (s, e) => { Search(); FindCards(); };
        Fill();
        Show();
    }

    // ---- settings ------------------------------------------------------------------------------

    static Settings Load()
    {
        try { return new JavaScriptSerializer().Deserialize<Settings>(File.ReadAllText(file)) ?? new Settings(); }
        catch (Exception) { return new Settings(); }        // first run, or a file someone edited by hand
    }

    void Store()
    {
        try { Directory.CreateDirectory(Path.GetDirectoryName(file)); File.WriteAllText(file, new JavaScriptSerializer().Serialize(settings)); }
        catch (IOException) { }
        catch (UnauthorizedAccessException) { }
    }

    void Later() { save.Stop(); save.Start(); }

    void Changed(bool quality)
    {
        if (quality) settings.Preset = "";
        Fill();
        Later();
        if (streamer != null) streamer.Apply(settings);
    }

    void UsePreset(string name)
    {
        var p = presets[name];
        settings.Lines = p.Lines; settings.Fps = p.Fps; settings.Mbps = p.Mbps; settings.Delay = p.Delay; settings.Hevc = p.Hevc && hevcWorks;
        settings.Preset = name;
        Changed(false);
    }

    void Choices(string name, string[] labels, int[] values, Action<int> set, bool quality = true)
    {
        var row = Get<Panel>(name);
        for (int i = 0; i < labels.Length; i++)
        {
            int v = values[i];
            var b = new RadioButton { Content = labels[i], Tag = v, GroupName = name, Style = (Style)window.FindResource("Choice") };
            b.Checked += (s, e) => { if (!filling) { set(v); Changed(quality); } };
            row.Children.Add(b);
        }
    }

    void Pick(string name, int value) { foreach (RadioButton b in Get<Panel>(name).Children) b.IsChecked = (int)b.Tag == value; }

    void Switch(string name, Action<bool> set)
    {
        RoutedEventHandler h = (s, e) => { if (!filling) { set(Check(name).IsChecked == true); Changed(false); } };
        Check(name).Checked += h; Check(name).Unchecked += h;
    }

    // The sliders run 0-100 but grow by proportion, so the low end is as easy to set as the high end
    static double FromSlider(double at, double low, double high) { return low * Math.Pow(high / low, at / 100); }
    static double ToSlider(double v, double low, double high) { return 100 * Math.Log(v / low) / Math.Log(high / low); }
    static int Round(double v) { return v < 20 ? (int)Math.Round(v) : v < 100 ? (int)Math.Round(v / 5) * 5 : (int)Math.Round(v / 10) * 10; }

    /// <summary>Puts the settings into the controls.</summary>
    void Fill()
    {
        filling = true;
        Pick("Lines", settings.Lines); Pick("Fps", settings.Fps); Pick("Format", settings.Hevc ? 1 : 0); Pick("SoundKbps", settings.SoundKbps);
        foreach (string p in presets.Keys) Get<RadioButton>("P_" + p).IsChecked = settings.Preset == p;
        // Leave a slider alone while it's being dragged: rounding would pull it from under the mouse
        if (!Slide("Mbps").IsMouseCaptureWithin) Slide("Mbps").Value = ToSlider(settings.Mbps, 2, 100);
        if (!Slide("Delay").IsMouseCaptureWithin) Slide("Delay").Value = ToSlider(settings.Delay, 30, 600);
        Slide("Sync").Value = settings.SoundSync;
        Check("Adapt").IsChecked = settings.Adapt; Check("CursorOn").IsChecked = settings.Cursor;
        Check("SoundOn").IsChecked = settings.Sound; Check("MutePc").IsChecked = settings.MutePc;
        Check("MutePc").IsEnabled = settings.Sound;
        filling = false;

        Text("MbpsText").Text = settings.Mbps + " Mbps";
        Text("DelayText").Text = settings.Delay + " ms";
        Text("DelayHint").Text = settings.Delay < 60 ? "Very quick. Any Wi-Fi hiccup shows as a small stutter."
            : settings.Delay <= 120 ? "Quick enough to play and to use the mouse." : settings.Delay <= 250 ? "Rides out most Wi-Fi hiccups."
            : "For watching. Too slow to play or use the mouse.";
        Text("SyncText").Text = settings.SoundSync == 0 ? "Matches the picture" : Math.Abs(settings.SoundSync) + " ms " + (settings.SoundSync < 0 ? "earlier" : "later");
        Text("FormatHint").Text = !hevcWorks ? "This PC's graphics card can't make HEVC video."
            : settings.Hevc ? "Sharper at the same bitrate. Switching format restarts the picture." : "Works on every TV. Switching format restarts the picture.";
        var source = Combo("Shows").SelectedItem as Source;
        int height = source != null && source.IsScreen ? SourceLines(source) : 0;
        Text("LinesHint").Text = height > 0 && settings.Lines > height ? "This screen has " + height + " lines, so it's sent as it is and the TV enlarges it."
            : settings.Lines == 0 ? "No scaling, up to 4K." : "";
        Text("LinesHint").Visibility = Text("LinesHint").Text == "" ? Visibility.Collapsed : Visibility.Visible;
    }

    static int SourceLines(Source s)
    {
        int lines;
        var parts = s.Detail.Split(new[] { " × ", " · " }, StringSplitOptions.None);
        return parts.Length > 1 && int.TryParse(parts[1], out lines) ? lines : 0;
    }

    void FindCards()
    {
        ThreadPool.QueueUserWorkItem(_ =>
        {
            var names = new List<string>();
            bool hevc = false;
            try
            {
                var all = new List<Dxgi.Adapter>();
                Dxgi.EachAdapter((p, a) => all.Add(a));
                foreach (var a in all)
                {
                    bool h = Mf.HasEncoder(Mf.Hevc, a.Luid);
                    hevc |= h;
                    if (h || Mf.HasEncoder(Mf.H264, a.Luid)) names.Add(a.Name);
                }
            }
            catch (Exception) { return; }       // starting a stream will say what's wrong
            window.Dispatcher.BeginInvoke(new Action(() =>
            {
                hevcWorks = hevc;
                foreach (RadioButton b in Get<Panel>("Format").Children) if ((int)b.Tag == 1) b.IsEnabled = hevc;
                if (!hevc && settings.Hevc) { settings.Hevc = false; Later(); }
                var list = Combo("Cards");
                Get<Grid>("CardRow").Visibility = names.Count > 1 ? Visibility.Visible : Visibility.Collapsed;
                list.Items.Add("Pick for me");
                foreach (string n in names) list.Items.Add(n);
                list.SelectedItem = names.Contains(settings.Card) ? settings.Card : "Pick for me";
                list.SelectionChanged += (s, e) => { settings.Card = list.SelectedIndex > 0 ? (string)list.SelectedItem : ""; Changed(false); };
                Fill();
            }));
        });
    }

    // ---- TVs and sources -----------------------------------------------------------------------

    void Search()
    {
        if (searching) return;
        searching = true;
        Get<Button>("Refresh").IsEnabled = false;
        Show();
        new Thread(() =>
        {
            try { Finder.Search(tvs.Count == 0 ? 8000 : 4000, tv => window.Dispatcher.BeginInvoke(new Action(() => Found(tv))), () => closing); }
            catch (Exception) { }           // no network: the list stays as it is
            window.Dispatcher.BeginInvoke(new Action(() => { searching = false; Get<Button>("Refresh").IsEnabled = true; Show(); }));
        }) { IsBackground = true, Name = "TV search" }.Start();
    }

    void Found(Tv tv)
    {
        var list = Combo("Tvs");
        for (int i = 0; i < tvs.Count; i++)
        {
            if (tvs[i].Id != tv.Id && tvs[i].Address != tv.Address) continue;
            if (tvs[i].Address == tv.Address && tvs[i].Name == tv.Name && tvs[i].Port == tv.Port) return;
            bool chosen = list.SelectedIndex == i;          // it moved to another address or was renamed
            tvs[i] = tv;
            if (chosen) list.SelectedIndex = i;
            return;
        }
        tvs.Add(tv);
        if (list.SelectedIndex < 0) list.SelectedIndex = 0;
    }

    void AddTv(string address)
    {
        System.Net.IPAddress ip;
        if (!System.Net.IPAddress.TryParse(address, out ip) || address.Split('.').Length != 4) { Say("That isn't an IP address. It looks like 192.168.1.20."); return; }
        Get<Button>("Add").IsEnabled = false;
        ThreadPool.QueueUserWorkItem(_ =>
        {
            Tv tv = null;
            try { tv = Finder.Ask(address); } catch (Exception) { }
            window.Dispatcher.BeginInvoke(new Action(() =>
            {
                Get<Button>("Add").IsEnabled = true;
                if (tv == null) { Say("Nothing with Google Cast answered at " + address + "."); return; }
                Found(tv);
                Combo("Tvs").SelectedItem = tvs.First(t => t.Address == tv.Address);
                Get<StackPanel>("AddressBox").Visibility = Visibility.Collapsed;
                Show();
            }));
        });
    }

    void FillSources()
    {
        var list = Combo("Shows");
        var all = Sources.Screens();
        all.AddRange(Sources.OpenWindows());
        filling = true;
        list.ItemsSource = all;
        list.SelectedItem = all.FirstOrDefault(s => s.Id == settings.SourceId) ?? all.FirstOrDefault();
        filling = false;
    }

    // ---- streaming -----------------------------------------------------------------------------

    void Start()
    {
        var tv = Combo("Tvs").SelectedItem as Tv;
        if (tv == null) { Search(); return; }
        FillSources();                                      // the window may have closed since
        var source = Combo("Shows").SelectedItem as Source;
        if (source == null) return;
        var s = new Streamer(tv, source, settings);
        streamer = s;
        lastSkipped = 0; calm = 0;
        s.Changed += (now, text) => window.Dispatcher.BeginInvoke(new Action(() => { if (streamer == s) Became(now, text); }));
        s.Measured += m => window.Dispatcher.BeginInvoke(new Action(() => { if (streamer == s) Numbers(m); }));
        s.TvVolume += (level, muted) => window.Dispatcher.BeginInvoke(new Action(() =>
        {
            if (streamer != s || volumeTimer.IsEnabled || Slide("Volume").IsMouseCaptureWithin) return;
            volumeFromTv = true; Slide("Volume").Value = level * 100; volumeFromTv = false;
        }));
        Became(State.Connecting, "Connecting to " + tv.Name);
        s.Start();
    }

    void Stop()
    {
        if (streamer == null) return;
        streamer.Stop();
        Get<Button>("Go").IsEnabled = false;
        Say("Stopping");
    }

    /// <summary>Another screen or window was chosen while streaming.</summary>
    void Restart()
    {
        var old = streamer;
        streamer = null;
        old.Stop();
        Became(State.Connecting, "Switching");
        Get<Button>("Go").IsEnabled = false;
        ThreadPool.QueueUserWorkItem(_ =>
        {
            old.Wait(5000);
            window.Dispatcher.BeginInvoke(new Action(() => { Get<Button>("Go").IsEnabled = true; if (!closing) Start(); }));
        });
    }

    void Became(State now, string text)
    {
        state = now;
        if (now == State.Idle) { streamer = null; Get<Button>("Go").IsEnabled = true; }
        Show();
        if (text != "") Say(text);
    }

    void Say(string text) { Text("Under").Text = text; }

    void Numbers(Stats m)
    {
        if (state != State.Live) return;
        Text("NumFps").Text = Math.Round(m.Fps) + " fps";
        Text("NumMbps").Text = m.Mbps.ToString(m.Mbps < 10 ? "0.0" : "0") + " Mbps";
        Text("NumWifi").Text = "Wi-Fi " + Math.Max(1, Math.Round(m.RoundTrip)) + " ms";
        Text("Big").Text = m.Delay + " ms delay";
        if (m.Skipped > lastSkipped || m.Resent > 0.1) calm = 0; else calm++;
        lastSkipped = m.Skipped;
        string size = m.Width + " × " + m.Height;
        Say(calm < 6 && m.Skipped > 0 ? "The Wi-Fi is struggling. A longer delay or lower quality will smooth it out."
            : m.Rate < settings.Mbps * 1e6 * 0.8 ? size + ", at " + Math.Round(m.Rate / 1e6) + " Mbps for now to suit the Wi-Fi" : size);
    }

    /// <summary>Makes the window match what's going on.</summary>
    void Show()
    {
        var tv = Combo("Tvs").SelectedItem as Tv;
        bool live = state == State.Live;
        Get<Border>("Screen").BorderBrush = live ? Paint("Red") : new SolidColorBrush(Color.FromRgb(0x4A, 0x4E, 0x59));
        Get<System.Windows.Shapes.Ellipse>("Tally").Fill = live ? Paint("Red") : state == State.Connecting ? Paint("Ink") : new SolidColorBrush(Color.FromRgb(0x5B, 0x5F, 0x69));
        Text("StateText").Text = live ? "Live on " + tv.Name : state == State.Connecting ? "Connecting" : tv != null ? "Ready" : searching ? "Looking" : "No TV";
        Text("Big").FontSize = live ? 30 : 22;
        if (!live)
        {
            Text("Big").Text = tv != null ? tv.Name : searching ? "Looking for your TV" : "No TV found";
            Say(tv != null ? "" : searching ? "It needs to be on, and on the same Wi-Fi as this PC." : "Turn the TV on, check it's on this Wi-Fi, then look again.");
        }
        Get<UniformGrid>("Numbers").Visibility = live ? Visibility.Visible : Visibility.Collapsed;
        Get<DockPanel>("VolumeRow").Visibility = live ? Visibility.Visible : Visibility.Collapsed;
        Combo("Tvs").IsEnabled = Get<Button>("ByAddress").IsEnabled = state == State.Idle;
        var go = Get<Button>("Go");
        go.Content = state == State.Idle ? (tv == null && !searching ? "Look again" : "Start streaming") : live ? "Stop streaming" : "Cancel";
        go.Background = state == State.Idle ? Paint("Red") : Paint("Ink");
        if (state == State.Idle) go.IsEnabled = tv != null || !searching;
    }
}
