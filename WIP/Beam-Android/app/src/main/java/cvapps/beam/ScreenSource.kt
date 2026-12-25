package cvapps.beam

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import org.webrtc.EglBase
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoFrame
import org.webrtc.VideoSource
import kotlin.math.max
import kotlin.math.min

/** The phone's screen (or one app) as a WebRTC picture.
 *  Android draws straight into a texture at the size that gets sent, so nothing is copied or scaled twice. */
class ScreenSource(
    private val ctx: Context, private val projection: MediaProjection, egl: EglBase.Context, private val source: VideoSource,
    private var maxLong: Int, private var maxShort: Int, private var fps: Int, private val onSize: (Int, Int) -> Unit
) {
    private val helper = SurfaceTextureHelper.create("beam-screen", egl)
    private val out = source.capturerObserver
    private val main = Handler(Looper.getMainLooper())
    private val displays = ctx.getSystemService(DisplayManager::class.java)
    private var vd: VirtualDisplay? = null
    private var surface: Surface? = null
    private var fullW = 0
    private var fullH = 0
    private var partial = false // one app: Android tells us its size
    @Volatile var width = 0; private set
    @Volatile var height = 0; private set
    @Volatile private var closed = false

    // Only touched on the helper's thread
    private var lastTs = 0L
    private var nextTs = 0L
    private var lastAt = 0L

    private val rotation = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) { if (id == Display.DEFAULT_DISPLAY && !partial) { val (w, h) = screen(ctx); resize(w, h) } }
    }

    fun start() {
        val (w, h) = screen(ctx)
        fullW = w; fullH = h
        fit()
        helper.setTextureSize(width, height)
        surface = Surface(helper.surfaceTexture)
        helper.startListening(::onFrame)
        out.onCapturerStarted(true)
        vd = projection.createVirtualDisplay("Beam", width, height, dpi(), DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, main)
        displays.registerDisplayListener(rotation, main)
        helper.handler.postDelayed(::still, 300)
    }

    /** Android's word on how big the shared app or screen is (Android 14 and up) */
    fun captured(w: Int, h: Int) { partial = true; resize(w, h) }

    fun limit(long: Int, short: Int, fps: Int) {
        maxLong = long; maxShort = short; this.fps = fps
        apply()
    }

    private fun resize(w: Int, h: Int) {
        if (w < 2 || h < 2 || (w == fullW && h == fullH)) return
        fullW = w; fullH = h
        apply()
    }

    private fun apply() {
        if (closed || vd == null) return
        val (ow, oh) = width to height
        fit()
        if (ow == width && oh == height) return
        helper.setTextureSize(width, height)
        try { vd?.resize(width, height, dpi()) } catch (e: Exception) { android.util.Log.w("beam", "resize", e) }
        onSize(width, height)
    }

    // Upright and sideways screens both fit inside the chosen quality
    private fun fit() {
        val l = max(fullW, fullH).toDouble(); val s = min(fullW, fullH).toDouble()
        val k = max(1.0, max(if (maxLong > 0) l / maxLong else 1.0, if (maxShort > 0) s / maxShort else 1.0))
        width = (fullW / k / 2).toInt() * 2
        height = (fullH / k / 2).toInt() * 2
    }

    private fun dpi() = max(72, (ctx.resources.displayMetrics.densityDpi * (width.toDouble() / max(1, fullW))).toInt())

    private fun onFrame(f: VideoFrame) {
        if (closed) return
        val now = System.nanoTime()
        val gap = 1_000_000_000L / max(1, fps)
        // A 90 or 120 Hz screen draws more than we send. Keep an even beat instead of taking whatever comes first.
        val fresh = f.timestampNs > lastTs
        if (fresh && f.timestampNs + 2_500_000 < nextTs) return
        val ts = if (fresh) f.timestampNs else max(now, lastTs + 1000)
        nextTs = max(nextTs + gap, ts + gap / 2)
        lastTs = ts
        lastAt = now
        f.buffer.retain()
        val v = VideoFrame(f.buffer, f.rotation, ts)
        out.onFrameCaptured(v)
        v.release()
    }

    // Nothing moves on a still screen, so Android sends nothing. Repeat the last picture a few times a second:
    // it sharpens up, and someone who joins sees it at once.
    private fun still() {
        if (closed) return
        if (System.nanoTime() - lastAt > 190_000_000) helper.forceFrame()
        helper.handler.postDelayed(::still, 200)
    }

    fun stop() {
        if (closed) return
        closed = true
        displays.unregisterDisplayListener(rotation)
        vd?.release(); vd = null
        helper.stopListening()
        out.onCapturerStopped()
        surface?.release()
        helper.dispose()
    }

    companion object {
        fun screen(ctx: Context): Pair<Int, Int> {
            val wm = ctx.getSystemService(WindowManager::class.java)
            if (Build.VERSION.SDK_INT >= 30) return wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
            val m = DisplayMetrics()
            @Suppress("DEPRECATION") ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m)
            return m.widthPixels to m.heightPixels
        }
    }
}
