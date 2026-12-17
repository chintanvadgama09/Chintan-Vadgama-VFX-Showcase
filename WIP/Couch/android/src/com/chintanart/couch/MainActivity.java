package com.chintanart.couch;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.hardware.input.InputManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Base64;
import android.util.Log;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The video fills the screen on a SurfaceView. Couch's own phone page sits on top in a WebView with
 * a see-through background: it draws the controls and menus, and talks to the PC through this app.
 */
public final class MainActivity extends Activity implements Connection.Listener, Decoder.Listener, SurfaceHolder.Callback {
    private static final String TAG = "couch";
    /** The phone page, served from inside the app. The name can't exist on the internet. */
    static final String ORIGIN = "https://app.couch.invalid/";

    private FrameLayout root;
    private SurfaceView video;
    private WebView web;
    private Decoder decoder;
    private volatile Connection conn;
    private JSONObject joinedWith;           // to reconnect after the app was in the background
    private WifiManager.WifiLock wifi, wifiFast;
    private Sound sound;
    private final Controller pad = new Controller();
    private volatile String padName = "";
    private volatile InputDevice padDevice;
    private SharedPreferences prefs;
    private String debugHint;
    private int debugPort = Proto.PORT;      // tests use another Couch than the real one
    private String debugLook = "all";        // tests: "relay", "sweep", "internet" or "turn" alone
    private String linkKeyId;
    private volatile int videoW, videoH;
    private volatile boolean fill, pictureSaid;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("couch", MODE_PRIVATE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        Connection.threadSetup = new Runnable() {
            public void run() {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
            }
        };
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        video = new SurfaceView(this);
        video.getHolder().addCallback(this);
        root.addView(video, new FrameLayout.LayoutParams(1, 1, Gravity.CENTER));
        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        setUpWeb(web);
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (r - l != or - ol || b - t != ob - ot) placeVideo();
            }
        });
        setContentView(root);
        decoder = new Decoder(this);
        sound = new Sound();
        setVolumeControlStream(AudioManager.STREAM_MUSIC);      // the volume keys change the game's sound
        InputManager input = (InputManager) getSystemService(Context.INPUT_SERVICE);
        if (input != null) {
            input.registerInputDeviceListener(new InputManager.InputDeviceListener() {
                public void onInputDeviceAdded(int id) {
                    findController();
                }

                public void onInputDeviceRemoved(int id) {
                    findController();
                }

                public void onInputDeviceChanged(int id) {
                    findController();
                }
            }, null);
        }
        findController();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, new android.window.OnBackInvokedCallback() {
                public void onBackInvoked() {
                    back();
                }
            });
        }
        web.loadUrl(ORIGIN + "index.html" + hashFrom(getIntent(), true));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String hash = hashFrom(intent, false);
        if (!hash.isEmpty()) {
            stopConnection(true);
            joinedWith = null;
            web.loadUrl(ORIGIN + "index.html" + hash);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (joinedWith != null && conn == null) startConnection(joinedWith);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (conn != null) {
            stopConnection(true);              // the PC keeps the controller for half a minute
            toPage(ev("state", "state", "paused"));
        }
    }

    // -- a game controller on the phone ----------------------------------------------------------

    /** Looks for a controller. When one comes or goes, the page shows or hides its own controls. */
    private void findController() {
        InputDevice found = null;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (Controller.isController(d)) {
                found = d;
                break;
            }
        }
        String name = found == null ? "" : found.getName();
        padDevice = found;
        if (name.equals(padName)) return;
        padName = name;
        if (found == null) {
            pad.reset();
            sendPad();
        }
        Log.i(TAG, found == null ? "controller gone" : "controller: " + name);
        toPage(ev("controller", "name", name));
    }

    /** The controller's own changes go to the PC at once. */
    private void sendPad() {
        Connection c = conn;
        byte[] b = pad.changed();
        if (c != null && b != null) c.sendInput(b);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (conn != null && Controller.isController(e.getDevice()) && pad.key(e)) {
            if (e.getRepeatCount() == 0) sendPad();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (conn != null && (e.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                && e.getAction() == MotionEvent.ACTION_MOVE) {
            pad.motion(e);
            sendPad();
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }

    /** Rumble from the game, on the controller's motors if it has any. */
    @SuppressWarnings("deprecation")
    private void rumblePad(double large, double small) {
        InputDevice d = padDevice;
        if (d == null) return;
        Vibrator v = null;
        if (Build.VERSION.SDK_INT >= 31) {
            int[] ids = d.getVibratorManager().getVibratorIds();
            if (ids.length > 0) v = d.getVibratorManager().getVibrator(ids[0]);
        } else {
            v = d.getVibrator();
        }
        if (v == null || !v.hasVibrator()) return;
        double strength = Math.max(large, small * 0.7);
        if (strength < 0.05) {
            v.cancel();
            return;
        }
        int amp = (int) Math.max(1, Math.min(255, Math.round(strength * 255)));
        // A second at most: the game keeps sending rumble while it lasts.
        v.vibrate(VibrationEffect.createOneShot(1000, v.hasAmplitudeControl() ? amp : VibrationEffect.DEFAULT_AMPLITUDE));
    }

    @Override
    protected void onDestroy() {
        stopConnection(true);
        decoder.release();
        sound.release();
        web.destroy();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        back();
    }

    private void back() {
        web.evaluateJavascript("window.couchApp ? couchApp.back() : false", new android.webkit.ValueCallback<String>() {
            public void onReceiveValue(String handled) {
                if (!"true".equals(handled)) finish();
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    // -- links ------------------------------------------------------------------------------

    private static final Pattern LINK = Pattern.compile("#(\\S*r=[\\w-]{12,64}\\S*)");
    private static final Pattern CODE = Pattern.compile("^[\\w-]{12,64}$");

    /** "#r=…" from a link this app was opened with or shared to, or "" for none. */
    private String hashFrom(Intent intent, boolean first) {
        if (intent == null) return "";
        if (first) {
            debugHint = intent.getStringExtra("hint");
            debugPort = intent.getIntExtra("port", Proto.PORT);
            String look = intent.getStringExtra("look");
            if (look != null) debugLook = look;
        }
        String text = null;
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) text = intent.getData().toString();
        else if (Intent.ACTION_SEND.equals(intent.getAction())) text = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (text == null) return "";
        String hash = linkHash(text);
        if (!hash.isEmpty()) return hash;
        return CODE.matcher(text.trim()).matches() ? "#r=" + text.trim() : "";
    }

    /** "#r=…" from text with a Couch link in it, or "" if there is none. */
    static String linkHash(String text) {
        Matcher m = LINK.matcher(text);
        return m.find() ? "#" + m.group(1) : "";
    }

    // -- scanning the PC's QR code -------------------------------------------------------------

    private static final int SCAN = 7;
    /** After the photo picker was opened from the scanner, the page could stay black until touched. */
    private boolean redrawPage;

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus && redrawPage) {
            redrawPage = false;
            web.postDelayed(new Runnable() {
                public void run() {
                    // A change the eye can't see makes the page draw itself again.
                    web.evaluateJavascript("document.documentElement.style.opacity='0.99';"
                            + "requestAnimationFrame(()=>requestAnimationFrame(()=>document.documentElement.style.opacity=''))", null);
                }
            }, 300);
        }
    }

    @SuppressWarnings("deprecation")
    private void startScan(String mode) {
        startActivityForResult(new Intent(this, ScanActivity.class).putExtra(ScanActivity.MODE, mode), SCAN);
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != SCAN) return;
        redrawPage = true;
        String hash = result == RESULT_OK && data != null ? linkHash(String.valueOf(data.getStringExtra(ScanActivity.TEXT))) : "";
        if (!hash.isEmpty()) {
            Log.i(TAG, "scanned a Couch link");
            stopConnection(true);
            joinedWith = null;
            web.loadUrl(ORIGIN + "index.html" + hash);
        } else if (data != null && data.getStringExtra(ScanActivity.ERROR) != null) {
            toPage(ev("scan", "error", data.getStringExtra(ScanActivity.ERROR)));
        }
    }

    // -- the page -----------------------------------------------------------------------------

    private static final Map<String, String> TYPES = new HashMap<>();

    static {
        TYPES.put("html", "text/html");
        TYPES.put("js", "text/javascript");
        TYPES.put("css", "text/css");
        TYPES.put("svg", "image/svg+xml");
        TYPES.put("png", "image/png");
        TYPES.put("json", "application/json");
        TYPES.put("webmanifest", "application/manifest+json");
    }

    private void setUpWeb(WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        s.setTextZoom(100);
        w.setVerticalScrollBarEnabled(false);
        w.setHorizontalScrollBarEnabled(false);
        w.setOverScrollMode(View.OVER_SCROLL_NEVER);
        w.addJavascriptInterface(new Bridge(), "CouchApp");
        w.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                Log.i(TAG, "page: " + m.message() + " (" + m.sourceId() + ":" + m.lineNumber() + ")");
                return true;
            }
        });
        w.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (!ORIGIN.startsWith(u.getScheme() + "://" + u.getHost() + "/")) return null;
                String path = u.getPath() == null || u.getPath().equals("/") ? "/index.html" : u.getPath();
                if (path.contains("..")) return notFound();
                String ext = path.substring(path.lastIndexOf('.') + 1);
                try {
                    InputStream in = getAssets().open("web" + path);
                    Map<String, String> headers = new HashMap<>();
                    headers.put("Cache-Control", "no-cache");
                    String type = TYPES.containsKey(ext) ? TYPES.get(ext) : "application/octet-stream";
                    return new WebResourceResponse(type, "utf-8", 200, "OK", headers, in);
                } catch (IOException e) {
                    return notFound();
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                String url = req.getUrl().toString();
                if (url.startsWith(ORIGIN)) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, req.getUrl()));    // other sites open in the browser
                } catch (RuntimeException ignored) {
                    // nothing can open it
                }
                return true;
            }
        });
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", new HashMap<String, String>(), null);
    }

    /** {t: kind, key: value, ...} for the page. */
    private static JSONObject ev(String t, Object... kv) {
        JSONObject o = new JSONObject();
        try {
            o.put("t", t);
            for (int i = 0; i + 1 < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return o;
    }

    private void toPage(final JSONObject e) {
        final String js = "window.couchApp && couchApp.on(" + e + ")";
        runOnUiThread(new Runnable() {
            public void run() {
                web.evaluateJavascript(js, null);
            }
        });
    }

    /** Called by the page. Runs on a WebView thread. */
    final class Bridge {
        @JavascriptInterface
        public String info() {
            return ev("info", "version", Proto.APP_VERSION).toString();
        }

        @JavascriptInterface
        public void connect(String json) {
            try {
                final JSONObject j = new JSONObject(json);
                runOnUiThread(new Runnable() {
                    public void run() {
                        joinedWith = j;
                        startConnection(j);
                    }
                });
            } catch (JSONException e) {
                Log.w(TAG, "connect", e);
            }
        }

        /** What the PC's host page sent over the relays: {cands: ["ip:port", ...], iceServers,
         *  knocked: which of ours the PC knocked toward}. */
        @JavascriptInterface
        public void hint(String json) {
            Connection c = conn;
            if (c == null) return;
            List<InetSocketAddress> more = new ArrayList<>();
            try {
                Object v = new JSONTokener(json).nextValue();
                JSONArray a = v instanceof JSONArray ? (JSONArray) v : v instanceof JSONObject ? ((JSONObject) v).optJSONArray("cands") : null;
                for (int i = 0; a != null && i < a.length() && i < 16; i++) addHint(more, a.optString(i));
                if (v instanceof JSONObject) {
                    useRelay(c, ((JSONObject) v).optJSONArray("iceServers"));
                    JSONArray k = ((JSONObject) v).optJSONArray("knocked");
                    List<String> ours = new ArrayList<>();
                    for (int i = 0; k != null && i < k.length() && i < 16; i++) ours.add(k.optString(i));
                    if (!ours.isEmpty()) c.pcKnocked(ours);
                    Log.d(TAG, "the PC knocked toward " + ours.size() + " of our addresses");
                }
            } catch (JSONException e) {
                return;
            }
            c.addHints(more);
        }

        /** Opens the camera to scan the QR code on the PC ("camera"), or a photo of it ("photo"). */
        @JavascriptInterface
        public void scan(final String mode) {
            runOnUiThread(new Runnable() {
                public void run() {
                    startScan("photo".equals(mode) ? "photo" : "camera");
                }
            });
        }

        @JavascriptInterface
        public void leave() {
            runOnUiThread(new Runnable() {
                public void run() {
                    joinedWith = null;
                    stopConnection(true);
                }
            });
        }

        @JavascriptInterface
        public void input(String b64) {
            Connection c = conn;
            if (c != null) c.sendInput(pad.fromPage(Base64.decode(b64, Base64.NO_WRAP)));
        }

        /** The name of the game controller connected to the phone, or "". */
        @JavascriptInterface
        public String controller() {
            return padName;
        }

        /** Rumble on the phone's controller: strengths from 0 to 1. */
        @JavascriptInterface
        public void rumble(final double large, final double small) {
            runOnUiThread(new Runnable() {
                public void run() {
                    rumblePad(large, small);
                }
            });
        }

        @JavascriptInterface
        public void ctrl(String json) {
            Connection c = conn;
            if (c != null) c.sendCtrl(json);
        }

        /** Game sound on or off. The PC stops sending it while it's off. */
        @JavascriptInterface
        public void sound(boolean on) {
            sound.setOn(on);
            Connection c = conn;
            if (c != null) c.sendCtrl("{\"type\":\"sound\",\"on\":" + on + "}");
        }

        @JavascriptInterface
        public void setFill(final boolean on) {
            runOnUiThread(new Runnable() {
                public void run() {
                    fill = on;
                    placeVideo();
                }
            });
        }
    }

    // -- the connection -------------------------------------------------------------------------

    private void startConnection(JSONObject j) {
        stopConnection(false);
        String secret = j.optString("secret");
        if (secret.length() < 12) return;
        linkKeyId = "pc." + Integer.toHexString(secret.hashCode());
        List<InetSocketAddress> hints = new ArrayList<>();
        addHint(hints, debugHint);
        addHint(hints, prefs.getString(linkKeyId, null));
        JSONArray more = j.optJSONArray("hints");
        for (int i = 0; more != null && i < more.length(); i++) addHint(hints, more.optString(i));
        pictureSaid = false;
        holdWifi(true);
        conn = new Connection(secret, j.optString("clientId"), j.optString("name"), j.optString("device"), hints, debugPort, this);
        if ("all".equals(debugLook) || "sweep".equals(debugLook)) conn.setSweep(wifiRanges());
        conn.setBroadcast("all".equals(debugLook));
        conn.setOnly(debugLook.startsWith("internet") || "turn".equals(debugLook) ? debugLook : "");
        conn.start();
    }

    private void stopConnection(boolean bye) {
        Connection c = conn;
        conn = null;
        if (c != null) c.stop(bye);
        pad.reset();                           // a button let go meanwhile shouldn't stay held
        sound.reset();
        holdWifi(false);
    }

    /** This phone's IPv4 Wi-Fi and Ethernet networks, as "address/prefix". Never mobile data. */
    @SuppressWarnings("deprecation")
    private List<String> wifiRanges() {
        List<String> out = new ArrayList<>();
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return out;
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            LinkProperties lp = cm.getLinkProperties(n);
            if (caps == null || lp == null) continue;
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) continue;
            for (LinkAddress la : lp.getLinkAddresses()) {
                if (la.getAddress() instanceof Inet4Address && la.getAddress().isSiteLocalAddress()) {
                    out.add(la.getAddress().getHostAddress() + "/" + la.getPrefixLength());
                }
            }
        }
        return out;
    }

    private static final Pattern TURN_URL = Pattern.compile("^turn:([^:?\\[\\]]+|\\[[0-9a-fA-F:.]+\\]):(\\d{1,5})(\\?transport=udp)?$");

    /** The first TURN relay over UDP among the PC's iceServers. */
    private static void useRelay(Connection c, JSONArray servers) {
        for (int i = 0; servers != null && i < servers.length(); i++) {
            JSONObject s = servers.optJSONObject(i);
            if (s == null || s.optString("username").isEmpty() || s.optString("credential").isEmpty()) continue;
            Object urls = s.opt("urls");
            JSONArray list = urls instanceof JSONArray ? (JSONArray) urls : new JSONArray().put(String.valueOf(urls));
            for (int k = 0; k < list.length(); k++) {
                Matcher m = TURN_URL.matcher(list.optString(k));
                if (!m.matches()) continue;
                int port = Integer.parseInt(m.group(2));
                if (port < 1 || port > 65535) continue;
                c.setRelay(m.group(1).replace("[", "").replace("]", ""), port, s.optString("username"), s.optString("credential"));
                return;
            }
        }
    }

    /** "relay", "lan" or "internet": how the app reached the PC. */
    private static String via(String address) {
        if (address.endsWith("(relay)")) return "relay";
        try {
            String host = address.substring(0, address.lastIndexOf(':')).replace("[", "").replace("]", "");
            InetAddress ip = InetAddress.getByName(host);       // a literal: no lookup
            return ip.isSiteLocalAddress() || ip.isLinkLocalAddress() || ip.isLoopbackAddress() ? "lan" : "internet";
        } catch (IOException | RuntimeException e) {
            return "internet";
        }
    }

    private static void addHint(List<InetSocketAddress> out, String hostPort) {
        if (hostPort == null || hostPort.isEmpty()) return;
        int colon = hostPort.lastIndexOf(':');
        try {
            String host = (colon > 0 ? hostPort.substring(0, colon) : hostPort).replace("[", "").replace("]", "");
            int port = colon > 0 ? Integer.parseInt(hostPort.substring(colon + 1)) : Proto.PORT;
            // Addresses only: a name would need a lookup, and this runs on the main thread.
            if (!host.matches("[0-9.]+") && !host.contains(":")) return;
            InetSocketAddress a = new InetSocketAddress(host, port);
            if (!out.contains(a)) out.add(a);
        } catch (RuntimeException ignored) {
            // not an address
        }
    }

    /** Wi-Fi saves power by waking up only now and then, which adds delay. Not while playing.
     *  Both kinds of lock: some phones honour only the older one, some only the newer. */
    @SuppressWarnings("deprecation")
    private void holdWifi(boolean on) {
        if (on && wifi == null) {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return;
            wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "couch");
            wifi.setReferenceCounted(false);
            wifi.acquire();
            if (Build.VERSION.SDK_INT >= 29) {
                wifiFast = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "couch-fast");
                wifiFast.setReferenceCounted(false);
                wifiFast.acquire();
            }
        } else if (!on && wifi != null) {
            wifi.release();
            wifi = null;
            if (wifiFast != null) wifiFast.release();
            wifiFast = null;
        }
    }

    @Override
    public void onState(String state) {
        toPage(ev("state", "state", state));
    }

    @Override
    public void onWelcome(int slot, String hostName, String pcAddress) {
        String how = via(pcAddress);
        Log.i(TAG, "found the PC at " + pcAddress + ("relay".equals(how) ? "" : " (" + how + ")"));
        if (linkKeyId != null && !"relay".equals(how)) prefs.edit().putString(linkKeyId, pcAddress).apply();
        toPage(ev("welcome", "slot", slot, "hostName", hostName, "via", how));
    }

    @Override
    public void onCands(String json) {
        try {
            JSONObject o = new JSONObject(json).put("t", "cands");
            Log.d(TAG, "cands " + o.optJSONArray("cands") + " relay " + o.optString("relay") + " heard " + o.optJSONArray("heard"));
            toPage(o);
        } catch (JSONException e) {
            Log.w(TAG, "cands", e);
        }
    }

    @Override
    public void onCtrl(String json) {
        try {
            toPage(ev("ctrl", "msg", new JSONObject(json)));
        } catch (JSONException e) {
            Log.w(TAG, "ctrl", e);
        }
    }

    @Override
    public void onFrame(Assembler.Frame f) {
        decoder.frame(f);
    }

    @Override
    public void onSound(byte[] b, int len) {
        sound.packet(b, len);
    }

    @Override
    public void onStats(String json) {
        try {
            JSONObject s = new JSONObject(json).put("height", videoH).put("width", videoW);
            Log.d(TAG, "stats " + s);
            toPage(ev("stats", "stats", s));
        } catch (JSONException ignored) {
            // can't happen
        }
    }

    // -- the picture -------------------------------------------------------------------------

    @Override
    public void onSize(int w, int h) {
        videoW = w;
        videoH = h;
        runOnUiThread(new Runnable() {
            public void run() {
                placeVideo();
            }
        });
        toPage(ev("size", "w", w, "h", h));
    }

    @Override
    public void onShown(Assembler.Frame f, double at) {
        Connection c = conn;
        if (c != null) c.shown(f, at);
        if (!pictureSaid) {
            pictureSaid = true;
            toPage(ev("picture"));
        }
    }

    @Override
    public void onTrouble() {
        Connection c = conn;
        if (c != null) c.needKey();
    }

    @Override
    public void onSlow() {
        Connection c = conn;
        if (c != null) c.decoderSlow();
    }

    /** Fit the picture on the screen, or fill it and crop the edges. */
    private void placeVideo() {
        int W = root.getWidth(), H = root.getHeight(), w = videoW, h = videoH;
        if (W == 0 || H == 0) return;
        if (w == 0 || h == 0) {
            w = W;
            h = H;
        }
        double scale = fill ? Math.max((double) W / w, (double) H / h) : Math.min((double) W / w, (double) H / h);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) Math.round(w * scale), (int) Math.round(h * scale), Gravity.CENTER);
        video.setLayoutParams(lp);
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        decoder.setSurface(holder.getSurface());
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        // The decoder must be done with the surface before this returns.
        final CountDownLatch done = new CountDownLatch(1);
        decoder.setSurface(null);
        decoder.whenIdle(new Runnable() {
            public void run() {
                done.countDown();
            }
        });
        try {
            done.await(500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
