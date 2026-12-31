using System;
using System.IO;
using System.Linq;
using System.Reflection;
using System.Runtime.Versioning;
using System.Threading;

[assembly: AssemblyTitle("TV Stream")]
[assembly: AssemblyProduct("TV Stream")]
[assembly: AssemblyVersion("1.0.0.0")]
[assembly: TargetFramework(".NETFramework,Version=v4.8", FrameworkDisplayName = ".NET Framework 4.8")]

static class Program
{
    [STAThread]
    static int Main(string[] args)
    {
        if (args.Length > 0 && args[0] == "--test") return Test(args);
        bool first;
        using (new Mutex(true, "TV Stream by CV", out first))
        {
            if (!first) { App.ShowRunning(); return 0; }
            return App.Run();
        }
    }

    /// <summary>
    /// Streams without the window and logs the numbers:
    /// --test seconds outputPrefix tvAddress|none [setting=value …]
    /// </summary>
    static int Test(string[] args)
    {
        string prefix = args[2];
        var s = new Settings { MutePc = false };
        foreach (string a in args.Skip(4))
        {
            var p = a.Split(new[] { '=' }, 2);
            var f = typeof(Settings).GetField(p[0]);
            f.SetValue(s, Convert.ChangeType(p[1], f.FieldType));
        }
        File.WriteAllText(prefix + ".log", "");
        Action<string> log = t => { lock (args) File.AppendAllText(prefix + ".log", t + "\r\n"); };
        if (args[3] == "none") Streamer.NoTv = true;
        Streamer.Dump = prefix;
        var tv = new Tv { Address = args[3], Name = "Test TV" };
        var source = s.SourceId == "" ? Sources.Screens()[0] : Sources.OpenWindows().First(w => w.Title.Contains(s.SourceId));
        var streamer = new Streamer(tv, source, s);
        streamer.Changed += (state, text) => log(state + " " + text);
        streamer.Measured += m => log(string.Format("{0}x{1} {2:0.0}fps {3:0.00}/{4:0.0}Mbps rtt {5:0.0} ack {6:0.0} enc {7:0.0} resent {8:0.0%} skipped {9} tvdelay {10} [{11}]",
            m.Width, m.Height, m.Fps, m.Mbps, m.Rate / 1e6, m.RoundTrip, m.Ack, m.Encode, m.Resent, m.Skipped, m.Delay, m.Encoder));
        streamer.Start();
        if (!streamer.Wait(int.Parse(args[1]) * 1000)) { streamer.Stop(); streamer.Wait(6000); }
        log("cpu " + System.Diagnostics.Process.GetCurrentProcess().TotalProcessorTime.TotalSeconds.ToString("0.0") + " s, memory " + Environment.WorkingSet / 1048576 + " MB");
        return 0;
    }
}
