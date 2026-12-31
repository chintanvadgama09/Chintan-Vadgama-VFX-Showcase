using System;
using System.Collections;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Security;
using System.Net.Sockets;
using System.Security.Authentication;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;

/// <summary>A TV (or Chromecast) on the network.</summary>
class Tv
{
    public string Id = "", Model = "", Address = "";
    public string Name { get; set; }
    public int Port = 8009;
    public override string ToString() { return Name; }
}

/// <summary>Finds TVs the way Chrome does: asks the network who speaks Google Cast (mDNS).</summary>
static class Finder
{
    /// <summary>Looks for <paramref name="ms"/> milliseconds, reporting each TV as it answers.</summary>
    public static void Search(int ms, Action<Tv> found, Func<bool> stop)
    {
        var query = new List<byte> { 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0 };
        foreach (string part in new[] { "_googlecast", "_tcp", "local" }) { query.Add((byte)part.Length); query.AddRange(Encoding.ASCII.GetBytes(part)); }
        query.AddRange(new byte[] { 0, 0, 12, 0x80, 1 });       // PTR, please answer me directly
        byte[] q = query.ToArray(), answer = new byte[9000];
        var sockets = new List<Socket>();
        foreach (var ip in LocalAddresses())
        {
            try
            {
                var s = new Socket(AddressFamily.InterNetwork, SocketType.Dgram, ProtocolType.Udp);
                s.Bind(new IPEndPoint(ip, 0));
                s.SetSocketOption(SocketOptionLevel.IP, SocketOptionName.MulticastInterface, ip.GetAddressBytes());
                s.SetSocketOption(SocketOptionLevel.IP, SocketOptionName.MulticastTimeToLive, 4);
                sockets.Add(s);
            }
            catch (SocketException) { }
        }
        try
        {
            long end = Clock.Now + ms * Clock.Ms, ask = 0;
            while (Clock.Now < end && !stop() && sockets.Count > 0)
            {
                if (Clock.Now > ask)
                {
                    ask = Clock.Now + 900 * Clock.Ms;
                    foreach (var s in sockets) try { s.SendTo(q, new IPEndPoint(IPAddress.Parse("224.0.0.251"), 5353)); } catch (SocketException) { }
                }
                var ready = new List<Socket>(sockets);
                Socket.Select(ready, null, null, 150000);
                foreach (var s in ready)
                {
                    try
                    {
                        EndPoint from = new IPEndPoint(IPAddress.Any, 0);
                        int n = s.ReceiveFrom(answer, ref from);
                        var tv = Parse(answer, n, ((IPEndPoint)from).Address.ToString());
                        if (tv != null) found(tv);
                    }
                    catch (SocketException) { }
                    catch (IndexOutOfRangeException) { }        // not a well-formed answer
                    catch (ArgumentException) { }
                }
            }
        }
        finally { foreach (var s in sockets) s.Close(); }
    }

    static IEnumerable<IPAddress> LocalAddresses()
    {
        foreach (var card in NetworkInterface.GetAllNetworkInterfaces())
        {
            if (card.OperationalStatus != OperationalStatus.Up || card.NetworkInterfaceType == NetworkInterfaceType.Loopback) continue;
            foreach (var a in card.GetIPProperties().UnicastAddresses)
                if (a.Address.AddressFamily == AddressFamily.InterNetwork) yield return a.Address;
        }
    }

    static Tv Parse(byte[] b, int n, string from)
    {
        int at = 12, questions = b[4] << 8 | b[5];
        int records = (b[6] << 8 | b[7]) + (b[8] << 8 | b[9]) + (b[10] << 8 | b[11]);
        for (int i = 0; i < questions; i++) { Name(b, ref at); at += 4; }
        var tv = new Tv { Address = from };
        bool video = true;
        for (int i = 0; i < records && at < n; i++)
        {
            Name(b, ref at);
            int type = b[at] << 8 | b[at + 1], length = b[at + 8] << 8 | b[at + 9];
            at += 10;
            if (type == 33) tv.Port = b[at + 4] << 8 | b[at + 5];
            if (type == 16)
                for (int p = at; p < at + length; p += b[p] + 1)
                {
                    string s = Encoding.UTF8.GetString(b, p + 1, b[p]);
                    if (s.StartsWith("fn=")) tv.Name = s.Substring(3);
                    if (s.StartsWith("md=")) tv.Model = s.Substring(3);
                    if (s.StartsWith("id=")) tv.Id = s.Substring(3);
                    int caps;
                    if (s.StartsWith("ca=") && int.TryParse(s.Substring(3), out caps)) video = (caps & 1) != 0;     // speakers have no picture
                }
            at += length;
        }
        return !string.IsNullOrEmpty(tv.Name) && video ? tv : null;
    }

    static string Name(byte[] b, ref int at)
    {
        var s = new StringBuilder();
        int p = at, jumps = 0;
        bool jumped = false;
        while (b[p] != 0)
        {
            if ((b[p] & 0xC0) == 0xC0)
            {
                if (!jumped) at = p + 2;
                jumped = true;
                p = (b[p] & 0x3F) << 8 | b[p + 1];
                if (++jumps > 20) throw new ArgumentException("looping name");
                continue;
            }
            s.Append(Encoding.UTF8.GetString(b, p + 1, b[p])).Append('.');
            p += b[p] + 1;
        }
        if (!jumped) at = p + 1;
        return s.ToString();
    }

    /// <summary>For a TV typed in by address: asks it for its name.</summary>
    public static Tv Ask(string address)
    {
        var r = WebRequest.CreateHttp("http://" + address + ":8008/setup/eureka_info?params=name,device_info");
        r.Timeout = 4000;
        using (var reader = new StreamReader(r.GetResponse().GetResponseStream()))
        {
            var o = new JavaScriptSerializer().Deserialize<Dictionary<string, object>>(reader.ReadToEnd());
            object name, id;
            o.TryGetValue("name", out name); o.TryGetValue("ssdp_udn", out id);
            return new Tv { Address = address, Name = name as string ?? address, Id = (id as string ?? address).Replace("-", "") };
        }
    }
}

/// <summary>The control connection to the TV: starts its built-in screen mirroring, agrees on the
/// formats, watches that it's still there.</summary>
sealed class CastChannel : IDisposable
{
    const string Connection = "urn:x-cast:com.google.cast.tp.connection", Heartbeat = "urn:x-cast:com.google.cast.tp.heartbeat",
        Receiver = "urn:x-cast:com.google.cast.receiver", WebRtc = "urn:x-cast:com.google.cast.webrtc";
    const string Mirroring = "0F5096E8";        // the mirroring app every Google TV and Chromecast has

    readonly TcpClient tcp;
    readonly SslStream ssl;
    readonly JavaScriptSerializer json = new JavaScriptSerializer();
    readonly object sending = new object(), state = new object();
    readonly Thread reader;
    readonly Timer pinger;
    volatile bool closing;
    long lastHeard;
    int request = 1;
    string transport, session;
    IDictionary answer;
    string launchError;
    bool launched;

    /// <summary>The TV ended it (someone pressed Home, another app started, the power went).</summary>
    public event Action<string> Ended;
    public event Action<string> Progress;
    public event Action<double, bool> Volume;

    public CastChannel(Tv tv)
    {
        tcp = new TcpClient { NoDelay = true };
        var connect = tcp.BeginConnect(tv.Address, tv.Port, null, null);
        if (!connect.AsyncWaitHandle.WaitOne(5000)) { tcp.Close(); throw new IOException(tv.Name + " didn't answer. Is it on, and on the same Wi-Fi?"); }
        try { tcp.EndConnect(connect); }
        catch (SocketException e) { throw new IOException(tv.Name + " didn't answer. Is it on, and on the same Wi-Fi?", e); }
        // Every Cast device signs its own certificate, so there is no name to check it against
        ssl = new SslStream(tcp.GetStream(), false, (s, c, chain, errors) => true);
        ssl.AuthenticateAsClient(tv.Address, null, SslProtocols.Tls12, false);
        lastHeard = Clock.Now;
        Send("receiver-0", Connection, new { type = "CONNECT", origin = new { } });
        reader = new Thread(Read) { IsBackground = true, Name = "Cast control" };
        reader.Start();
        pinger = new Timer(_ =>
        {
            if (closing) return;
            if (Clock.Now - lastHeard > 12 * Clock.Second) { End("The TV stopped answering."); return; }
            try { Send("receiver-0", Heartbeat, new { type = "PING" }); } catch (Exception) { End("The connection to the TV broke."); }
        }, null, 3000, 3000);
    }

    /// <summary>Opens the TV's mirroring screen.</summary>
    public void Launch()
    {
        Send("receiver-0", Receiver, new { type = "LAUNCH", requestId = ++request, appId = Mirroring });
        long end = Clock.Now + 45 * Clock.Second;       // someone may have to press Allow on the TV
        lock (state)
            while (transport == null)
            {
                if (launchError != null) throw new IOException(launchError);
                if (closing) throw new IOException("The TV closed the connection.");
                if (Clock.Now > end) throw new IOException("The TV didn't open its mirroring screen.");
                Monitor.Wait(state, 200);
            }
        launched = true;
        Send(transport, Connection, new { type = "CONNECT", origin = new { } });
    }

    /// <summary>Offers the streams and returns the TV's answer.</summary>
    public IDictionary Offer(object offer)
    {
        lock (state) answer = null;
        Send(transport, WebRtc, new { type = "OFFER", seqNum = ++request, offer });
        long end = Clock.Now + 10 * Clock.Second;
        lock (state)
            while (answer == null)
            {
                if (closing) throw new IOException("The TV closed the connection.");
                if (Clock.Now > end) throw new IOException("The TV didn't agree on a format.");
                Monitor.Wait(state, 200);
            }
        if (answer["result"] as string != "ok") throw new IOException("The TV turned this format down. Try H.264 or a lower resolution.");
        return (IDictionary)answer["answer"];
    }

    public void SetVolume(double level) { Send("receiver-0", Receiver, new { type = "SET_VOLUME", requestId = ++request, volume = new { level } }); }

    void Read()
    {
        try
        {
            while (!closing)
            {
                byte[] head = Exactly(4);
                int length = head[0] << 24 | head[1] << 16 | head[2] << 8 | head[3];
                if (length < 0 || length > 1 << 20) throw new IOException("bad message");
                byte[] m = Exactly(length);
                lastHeard = Clock.Now;
                string from, ns, text;
                Unpack(m, out from, out ns, out text);
                if (text == null) continue;
                var o = json.Deserialize<Dictionary<string, object>>(text);
                object type;
                if (!o.TryGetValue("type", out type)) continue;
                Handle(from, ns, type as string, o);
            }
        }
        catch (Exception) { End("The TV closed the connection."); }
    }

    void Handle(string from, string ns, string type, Dictionary<string, object> o)
    {
        if (type == "PING") Send(from, Heartbeat, new { type = "PONG" });
        else if (type == "CLOSE" && from == transport) End("The streaming was closed on the TV.");
        else if (type == "ANSWER") lock (state) { answer = o; Monitor.PulseAll(state); }
        else if (type == "LAUNCH_ERROR") lock (state) { launchError = "The TV refused to start mirroring."; Monitor.PulseAll(state); }
        else if (type == "LAUNCH_STATUS")
        {
            if ((o["status"] as string ?? "").Contains("PENDING") && Progress != null) Progress("Press Allow on your TV");
        }
        else if (type == "RECEIVER_STATUS")
        {
            var status = o["status"] as IDictionary;
            if (status == null) return;
            var v = status["volume"] as IDictionary;
            if (v != null && Volume != null) Volume(Convert.ToDouble(v["level"] ?? 0), v["muted"] is bool && (bool)v["muted"]);
            var apps = status["applications"] as IEnumerable;
            IDictionary app = apps == null ? null : apps.OfType<IDictionary>().FirstOrDefault(a => a["appId"] as string == Mirroring);
            lock (state)
            {
                if (transport == null && app != null && app["transportId"] != null)
                {
                    session = app["sessionId"] as string;
                    transport = app["transportId"] as string;
                    Monitor.PulseAll(state);
                    return;
                }
            }
            if (launched && (app == null || app["sessionId"] as string != session)) End("The streaming was closed on the TV.");
        }
    }

    void End(string why)
    {
        if (closing) return;
        closing = true;
        lock (state) Monitor.PulseAll(state);
        if (Ended != null) Ended(why);
    }

    byte[] Exactly(int n)
    {
        var b = new byte[n];
        for (int at = 0; at < n;)
        {
            int got = ssl.Read(b, at, n - at);
            if (got <= 0) throw new EndOfStreamException();
            at += got;
        }
        return b;
    }

    // The messages are one small protobuf: 1 version, 2 from, 3 to, 4 namespace, 5 type, 6 text
    void Send(string to, string ns, object message)
    {
        var m = new MemoryStream();
        m.Write(new byte[4], 0, 4);
        m.WriteByte(0x08); m.WriteByte(0);
        Field(m, 2, "sender-0"); Field(m, 3, to); Field(m, 4, ns);
        m.WriteByte(0x28); m.WriteByte(0);
        Field(m, 6, json.Serialize(message));
        byte[] b = m.ToArray();
        int n = b.Length - 4;
        b[0] = (byte)(n >> 24); b[1] = (byte)(n >> 16); b[2] = (byte)(n >> 8); b[3] = (byte)n;
        lock (sending) { ssl.Write(b, 0, b.Length); ssl.Flush(); }
    }

    static void Field(Stream m, int number, string s)
    {
        byte[] b = Encoding.UTF8.GetBytes(s);
        m.WriteByte((byte)(number << 3 | 2));
        int n = b.Length;
        while (n > 127) { m.WriteByte((byte)(n | 128)); n >>= 7; }
        m.WriteByte((byte)n);
        m.Write(b, 0, b.Length);
    }

    static void Unpack(byte[] m, out string from, out string ns, out string text)
    {
        from = ns = text = null;
        int at = 0;
        while (at < m.Length)
        {
            long key = VarInt(m, ref at);
            if ((key & 7) == 0) { VarInt(m, ref at); continue; }
            if ((key & 7) != 2) return;
            int n = (int)VarInt(m, ref at);
            string s = key >> 3 == 7 ? null : Encoding.UTF8.GetString(m, at, n);
            if (key >> 3 == 2) from = s; else if (key >> 3 == 4) ns = s; else if (key >> 3 == 6) text = s;
            at += n;
        }
    }

    static long VarInt(byte[] m, ref int at)
    {
        long v = 0;
        for (int shift = 0; ; shift += 7) { byte b = m[at++]; v |= (long)(b & 127) << shift; if (b < 128) return v; }
    }

    /// <summary>Closes the mirroring screen on the TV and hangs up.</summary>
    public void Dispose()
    {
        bool wasOpen = !closing;
        closing = true;
        pinger.Dispose();
        try
        {
            if (wasOpen && session != null)
            {
                Send("receiver-0", Receiver, new { type = "STOP", requestId = ++request, sessionId = session });
                Thread.Sleep(150);      // let it out before hanging up
            }
        }
        catch (Exception) { }
        tcp.Close();
    }
}
