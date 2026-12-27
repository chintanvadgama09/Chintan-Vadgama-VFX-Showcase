package cvapps.beam

import android.Manifest
import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.util.Rational
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject

/** Beam's page in a window of its own, with the things a browser can't do on Android wired in. */
class MainActivity : ComponentActivity() {
    private lateinit var web: Web
    private lateinit var root: FrameLayout
    private var proxy: JavaScriptReplyProxy? = null
    private var pageAt = 0 // answers for a page that's gone are dropped

    // What the viewer page last said
    private var watching = false // a picture is showing
    private var joined = false
    private var vw = 16
    private var vh = 9
    private var pipOk = true
    private var listenOk = true
    private var full = false

    /** Keeps the page awake while it has something going, even with another app in front */
    class Web(ctx: Context) : WebView(ctx) {
        var awake = false
        override fun onWindowVisibilityChanged(v: Int) = super.onWindowVisibilityChanged(if (awake) VISIBLE else v)
    }

    // ---------------------------------------------------------------- permissions, one question at a time
    private var asked: ((Boolean) -> Unit)? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> answered(ok) }
    private val settings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { answered(false) }
    private var picked: ((Int, Intent?) -> Unit)? = null
    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> picked?.also { picked = null }?.invoke(r.resultCode, r.data) }
    private var files: ValueCallback<Array<Uri>>? = null
    private val chooser = registerForActivityResult(ActivityResultContracts.GetContent()) { u -> files?.onReceiveValue(if (u == null) null else arrayOf(u)); files = null }

    private fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    private val waiting = ArrayDeque<() -> Unit>()
    /** Runs when no other question is open, or waits until that one is answered */
    private fun turn(f: () -> Unit) { if (asked != null) waiting.addLast(f) else f() }
    private fun answered(yes: Boolean) { val f = asked; asked = null; f?.invoke(yes); while (asked == null) (waiting.removeFirstOrNull() ?: break)() }
    private fun ask(p: String, then: (Boolean) -> Unit) { if (has(p)) then(true) else turn { if (has(p)) then(true) else { asked = then; permission.launch(p) } } }
    private fun micAllowed(then: (Boolean) -> Unit) = ask(Manifest.permission.RECORD_AUDIO) { ok -> if (ok) ShareService.micAllowed(); then(ok) }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(b); alive++
        root = FrameLayout(this).apply { setBackgroundColor(BG) }
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, i ->
            if (full || (Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode)) { v.setPadding(0, 0, 0, i.getInsets(WindowInsetsCompat.Type.ime()).bottom); i } // the page keeps clear of the camera hole itself
            else { val s = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsetsCompat.CONSUMED }
        }
        build()
        web.loadUrl(address(intent) ?: HOME)

        onBackPressedDispatcher.addCallback(this) {
            if (full) web.evaluateJavascript("window.beamBack&&beamBack()", null)
            else web.evaluateJavascript("(window.beamBack&&beamBack())?1:0") { r -> if (r != "1") if (ShareService.sharing) moveTaskToBack(true) else if (web.url?.startsWith(HOME) == false) web.loadUrl(HOME) else finish() }
        }
        addOnPictureInPictureModeChangedListener(::pip)
        Hub.page = { a -> tell("do", a) }
        Rtc.emit = { n, o -> tell(n, o) }
    }

    private fun build() {
        web = Web(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            setBackgroundColor(BG)
            overScrollMode = WebView.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            settings.apply {
                javaScriptEnabled = true; domStorageEnabled = true; mediaPlaybackRequiresUserGesture = false
                allowFileAccess = false; allowContentAccess = false; mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                textZoom = 100; setSupportZoom(false); setSupportMultipleWindows(false); userAgentString += " BeamApp/" + BuildConfig.VERSION_NAME
            }
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            webViewClient = Client()
            webChromeClient = Chrome()
        }
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(web, "beamPhone", setOf(ORIGIN)) { _, m, _, mainFrame, p ->
                if (!mainFrame) return@addWebMessageListener
                val o = try { JSONObject(m.data ?: return@addWebMessageListener) } catch (_: Exception) { return@addWebMessageListener }
                proxy = p
                val i = o.optInt("i"); val at = pageAt
                fun out(k: String, v: Any?) = runOnUiThread { if (i > 0 && at == pageAt) try { p.postMessage(JSONObject().put("i", i).put(k, v ?: JSONObject.NULL).toString()) } catch (_: Exception) {} }
                try { handle(o.optString("n"), o.opt("a"), { out("r", it) }, { out("e", it) }) } catch (e: Exception) { android.util.Log.w("beam", "call " + o.optString("n"), e); out("e", e.message ?: "error") }
            }
        } else android.widget.Toast.makeText(this, "Please update “Android System WebView” in the Play Store", android.widget.Toast.LENGTH_LONG).show()
        root.addView(web, 0)
    }

    private fun tell(n: String, a: Any) { runOnUiThread { try { proxy?.postMessage(JSONObject().put("n", n).put("a", a).toString()) } catch (_: Exception) {} } }

    // ---------------------------------------------------------------- what the page asks for
    private fun handle(n: String, a: Any?, ok: (Any?) -> Unit, bad: (String) -> Unit) {
        val o = a as? JSONObject ?: JSONObject()
        when (n) {
            "hello" -> ok(true)
            "ev" -> Hub.event(o.getString("name"), o.opt("data"))
            "config" -> Hub.config(o)
            "pc" -> Rtc.link(this, o, ok, bad)
            "track" -> if (o.optString("op") == "stop") { ShareService.stop(o.getString("id")); ok(true) } else Rtc.track(o, ok)
            "capture" -> capture(o, ok, bad)
            "perms" -> ok(JSONObject().put("overlay", Settings.canDrawOverlays(this)).put("mic", has(Manifest.permission.RECORD_AUDIO)).put("links", linksOn()))
            "ask" -> when (o.optString("what")) {
                "mic" -> micAllowed { ok(it) }
                "overlay" -> turn { asked = { ShareService.overlayAllowed(); ok(Settings.canDrawOverlays(this)) }; open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
                "app" -> turn { asked = { ok(true) }; open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
                "links" -> if (Build.VERSION.SDK_INT < 31) ok(true) else turn { asked = { ok(linksOn()) }; open(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:$packageName"))) }
            }
            "output" -> ok(output())
            "awake" -> bright(o.optBoolean("on"))
            "light" -> light(o.optDouble("v", -1.0).toFloat())
            "lightNow" -> ok(lightNow())
            "watch" -> viewer(o)
            "fs" -> fullscreen(o.optBoolean("on"), o.optInt("w", 16), o.optInt("h", 9))
            "copy" -> { getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Beam", o.optString("t"))); ok(true) }
            "paste" -> ok(getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.take(6000) ?: "")
            "share" -> { val u = o.optString("uri"); val s = Intent(Intent.ACTION_SEND); if (u.startsWith("content://")) s.setType(o.optString("mime")).putExtra(Intent.EXTRA_STREAM, Uri.parse(u)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) else s.setType("text/plain").putExtra(Intent.EXTRA_TEXT, o.optString("t")); startActivity(Intent.createChooser(s, null)); ok(true) }
            "show" -> { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(o.optString("uri"))).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); ok(true) }
            "save" -> when (o.optString("op")) { "begin" -> { Saver.begin(this, o.getString("id"), o.getString("name"), o.getString("mime")); ok(true) } "part" -> { Saver.part(o.getString("id"), o.getString("d")); ok(true) } else -> ok(Saver.end(this, o.getString("id"))) }
            "buzz" -> web.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30 && o.optBoolean("ok")) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK)
            "vibrate" -> o.optJSONArray("p")?.let { l -> vibrate(LongArray(l.length()) { l.optLong(it).coerceIn(0, 400) }) }
            "home" -> web.loadUrl(HOME)
            "quit" -> { ShareService.stop("*"); ShareService.watch(this, false, ""); web.awake = false; finishAndRemoveTask() } // the timer ran out
        }
    }
    /** Counts as a notification, so it also works with another app in front, and follows the phone's own setting for those */
    private fun vibrate(p: LongArray) {
        if (p.isEmpty()) return
        val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(android.os.VibratorManager::class.java).defaultVibrator else @Suppress("DEPRECATION") getSystemService(android.os.Vibrator::class.java)
        if (!v.hasVibrator()) return
        val e = android.os.VibrationEffect.createWaveform(longArrayOf(0) + p, -1)
        try {
            if (Build.VERSION.SDK_INT >= 33) v.vibrate(e, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_NOTIFICATION))
            else @Suppress("DEPRECATION") v.vibrate(e, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT).build())
        } catch (_: Exception) { }
    }
    private fun open(i: Intent) { try { settings.launch(i) } catch (_: ActivityNotFoundException) { answered(false) } }
    /** Android's own "where should sound come out" panel */
    private fun output(): Boolean = try {
        when {
            Build.VERSION.SDK_INT >= 34 -> android.media.MediaRouter2.getInstance(this).showSystemOutputSwitcher()
            Build.VERSION.SDK_INT >= 31 -> { sendBroadcast(Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").setPackage("com.android.systemui").putExtra("package_name", packageName)); true }
            Build.VERSION.SDK_INT >= 29 -> { startActivity(Intent("com.android.settings.panel.action.MEDIA_OUTPUT").putExtra("com.android.settings.panel.extra.PACKAGE_NAME", packageName)); true }
            else -> false
        }
    } catch (_: Exception) { false }
    private fun linksOn(): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val m = getSystemService(android.content.pm.verify.domain.DomainVerificationManager::class.java)
        val s = try { m.getDomainVerificationUserState(packageName) } catch (_: Exception) { null } ?: return false
        return s.isLinkHandlingAllowed && s.hostToStateMap["chintanart.in"].let { it != null && it != android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_NONE }
    }

    private fun capture(o: JSONObject, ok: (Any?) -> Unit, bad: (String) -> Unit) {
        val go = {
            val m = getSystemService(MediaProjectionManager::class.java)
            val i = if (Build.VERSION.SDK_INT >= 34) m.createScreenCaptureIntent(if (o.optString("kind") == "screen") MediaProjectionConfig.createConfigForDefaultDisplay() else MediaProjectionConfig.createConfigForUserChoice()) else m.createScreenCaptureIntent()
            picked = { code, data -> if (code != RESULT_OK || data == null) ok(null) else { web.awake = true; ShareService.share(this, code, data, o) { r, e -> if (r == null) bad(e) else { ok(r); if (o.optString("kind") == "app") follow() } } } }
            consent.launch(i)
        }
        val sound = { if (o.optBoolean("audio")) micAllowed { yes -> if (!yes) o.put("audio", false); go() } else go() } // Android files the phone's own sound under "microphone"
        if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) ask(Manifest.permission.POST_NOTIFICATIONS) { sound() } else sound()
    }

    // ---------------------------------------------------------------- watching
    /** You picked an app to share while watching someone. Android opened that app right away, on top of Beam:
        come to the front for a moment and shrink into the small window, so you see both. */
    private var shrink = false
    private fun follow() = root.postDelayed({
        if (watching && pipOk && ShareService.sharing && hasPip() && !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && !isInPictureInPictureMode && Settings.canDrawOverlays(this)) {
            shrink = true
            try { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) } catch (_: Exception) { shrink = false }
        }
    }, 900)
    override fun onPostResume() {
        super.onPostResume()
        if (shrink) { shrink = false; if (hasPip()) try { enterPictureInPictureMode(pipParams()) } catch (_: Exception) {} }
    }
    private fun viewer(o: JSONObject) {
        val was = joined
        joined = o.optBoolean("joined"); watching = o.optBoolean("live"); pipOk = o.optBoolean("pip", true); listenOk = o.optBoolean("listen", true)
        if (o.optInt("w") > 0 && o.optInt("h") > 0) { vw = o.optInt("w"); vh = o.optInt("h") }
        web.awake = joined || ShareService.sharing
        bright(joined)
        val keep = joined && listenOk
        if (keep && !was) ShareService.watch(this, true, o.optString("host")) else if (!keep) ShareService.watch(this, false, "")
        if (hasPip() && !isFinishing && !isDestroyed) try { setPictureInPictureParams(pipParams()) } catch (_: Exception) {} // too late, the screen is gone
    }
    /** The brightness of Beam's own window. Your phone's setting stays as it is */
    private fun light(v: Float) { window.attributes = window.attributes.apply { screenBrightness = if (v < 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else v.coerceIn(0.004f, 1f) } }
    private fun lightNow(): Double = try { (Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255.0).coerceIn(0.0, 1.0) } catch (_: Exception) { 0.25 }
    private fun bright(on: Boolean) = if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    private fun hasPip() = Build.VERSION.SDK_INT >= 26 && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    private fun pipParams(): PictureInPictureParams = PictureInPictureParams.Builder().apply {
        val r = (vw.toDouble() / vh).coerceIn(0.42, 2.39)
        setAspectRatio(Rational((r * 1000).toInt(), 1000))
        if (Build.VERSION.SDK_INT >= 31) { setAutoEnterEnabled(watching && pipOk); setSeamlessResizeEnabled(true) }
    }.build()
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in 26..30 && watching && pipOk && hasPip()) try { enterPictureInPictureMode(pipParams()) } catch (_: Exception) {}
    }
    private fun pip(i: PictureInPictureModeChangedInfo) {
        tell("pip", JSONObject().put("on", i.isInPictureInPictureMode))
        ViewCompat.requestApplyInsets(root)
        // Closed with the cross, not opened again: that means you're done watching. Unless you're sharing your own screen too
        if (!i.isInPictureInPictureMode && !ShareService.sharing && lifecycle.currentState == Lifecycle.State.CREATED) web.loadUrl(HOME)
    }
    private fun fullscreen(on: Boolean, w: Int, h: Int) {
        full = on
        WindowCompat.getInsetsController(window, root).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (on) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
        }
        requestedOrientation = if (!on) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else if (h > w * 1.1) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        ViewCompat.requestApplyInsets(root)
    }

    // ---------------------------------------------------------------- the page itself
    private inner class Client : WebViewClient() {
        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? = if (r.url.host == HOST) serve(r.url) else null
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            if (r.url.host == HOST) return false
            val own = link(r.url.toString())
            if (own != null) { v.loadUrl(own); return true }
            try { startActivity(Intent(Intent.ACTION_VIEW, r.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            return true
        }
        override fun onPageStarted(v: WebView, url: String, i: android.graphics.Bitmap?) { fresh() }
        override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { // the page crashed: start it again, keep the app
            val at = v.url
            fresh(); proxy = null
            (v.parent as? ViewGroup)?.removeView(v); v.destroy()
            build(); web.loadUrl(at ?: HOME)
            return true
        }
    }
    /** A new page: nothing from the last one goes on */
    private fun fresh() {
        pageAt++
        light(-1f)
        Rtc.reset(); ShareService.stop("*")
        if (joined) viewer(JSONObject())
        if (full) fullscreen(false, 0, 0)
        bright(false)
        web.awake = false
    }
    private inner class Chrome : WebChromeClient() {
        override fun getDefaultVideoPoster(): android.graphics.Bitmap = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888) // not the big grey play sign
        override fun onPermissionRequest(r: PermissionRequest) = runOnUiThread {
            fun one(p: String) = r.origin.host == HOST && r.resources.contentEquals(arrayOf(p))
            val then = { yes: Boolean -> if (yes) r.grant(r.resources) else r.deny() }
            if (one(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) micAllowed(then)
            else if (one(PermissionRequest.RESOURCE_VIDEO_CAPTURE) && web.url?.startsWith(HOME) == true) ask(Manifest.permission.CAMERA, then) // only to scan a QR code
            else r.deny()
        }
        override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
            files?.onReceiveValue(null); files = cb
            try { chooser.launch(p.acceptTypes.firstOrNull { it.contains('/') } ?: "image/*") } catch (_: Exception) { files = null; return false }
            return true
        }
    }
    private fun serve(u: Uri): WebResourceResponse {
        val path = (u.path ?: "/").trimStart('/').ifEmpty { "index.html" }
        val head = mapOf("Content-Security-Policy" to CSP, "Cache-Control" to "no-cache")
        val mime = when (path.substringAfterLast('.')) { "html" -> "text/html"; "js" -> "text/javascript"; "css" -> "text/css"; "wasm" -> "application/wasm"; "ttf" -> "font/ttf"; "png" -> "image/png"; "svg" -> "image/svg+xml"; else -> "text/plain" }
        return try {
            val body = if (path == "_app/info.js") ("window.BEAM_PHONE=" + JSONObject().put("model", (if (Build.MODEL.startsWith(Build.MANUFACTURER, true)) Build.MODEL else Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL).take(40)).put("sdk", Build.VERSION.SDK_INT).put("version", BuildConfig.VERSION_NAME) + ";").byteInputStream() else assets.open("web/$path")
            WebResourceResponse(mime, if (mime.startsWith("text/")) "utf-8" else null, 200, "OK", head, body)
        } catch (_: java.io.IOException) { WebResourceResponse("text/plain", "utf-8", 404, "Not found", head, "".byteInputStream()) }
    }

    // ---------------------------------------------------------------- links
    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        val to = address(i) ?: return
        if (ShareService.sharing) android.widget.Toast.makeText(this, "Stop sharing first, then open the link again", android.widget.Toast.LENGTH_LONG).show() else web.loadUrl(to)
    }
    private fun address(i: Intent?): String? = when (i?.action) { Intent.ACTION_VIEW -> link(i.dataString); Intent.ACTION_SEND -> link(i.getStringExtra(Intent.EXTRA_TEXT)); else -> null }
    /** Invite links and relay setup links, from anywhere, turned into a page of ours */
    private fun link(text: String?): String? {
        val t = text ?: return null
        Regex("chintanart\\.in/EXP/Beam/?[^\\s]*[#&]turn=([A-Za-z0-9_-]{8,4000})").find(t)?.let { return PAGE + "#turn=" + it.groupValues[1] }
        val m = Regex("(?:chintanart\\.in/EXP/Beam/?(?:index\\.html)?|beamapp:/{2,3}[a-z]*/?)\\?([^\\s#]+)", RegexOption.IGNORE_CASE).find(t) ?: return null
        val q = Uri.parse("https://x/?" + m.groupValues[1])
        val w = Regex("^[A-Za-z0-9]+").find(q.getQueryParameter("w") ?: "")?.value?.takeIf { it.length in 6..32 } ?: return null // links in messages often end with a full stop
        val b = Uri.parse(PAGE).buildUpon().appendQueryParameter("w", w)
        listOf("n", "srv").forEach { k -> q.getQueryParameter(k)?.let { b.appendQueryParameter(k, it.take(200)) } }
        return b.build().toString()
    }

    override fun onDestroy() {
        ShareService.watch(this, false, "")
        ShareService.stop("*")
        Rtc.reset()
        Hub.page = null
        root.removeAllViews(); alive--
        if (isFinishing) {
            // Closed for good: an empty page, which hangs up, time to save, and the process ends by itself (see App.kt)
            web.webViewClient = WebViewClient(); web.loadUrl("about:blank")
            Handler(Looper.getMainLooper()).postDelayed({ if (alive == 0) Process.killProcess(Process.myPid()) else web.destroy() }, 1200) // opened again meanwhile: only this page goes
        } else web.destroy()
        super.onDestroy()
    }

    companion object {
        private var alive = 0 // screens of Beam that are open
        const val HOST = "appassets.androidplatform.net" // set aside by Google for pages that live inside an app
        const val ORIGIN = "https://$HOST"
        const val PAGE = "$ORIGIN/index.html"
        const val HOME = "$ORIGIN/_app/home.html"
        val BG = Color.rgb(9, 9, 11)
        const val CSP = "default-src 'self'; script-src 'self' 'wasm-unsafe-eval'; worker-src 'self' blob:; style-src 'self' 'unsafe-inline'; font-src 'self'; img-src 'self' data: blob:; media-src 'self' data: blob: https:; connect-src 'self' data: blob: https: wss: ws:; object-src 'none'; base-uri 'none'; frame-src 'none'"
    }
}
