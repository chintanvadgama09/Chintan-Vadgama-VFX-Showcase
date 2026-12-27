package cvapps.beam

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import androidx.core.graphics.PathParser
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The bubble that follows you into other apps, and everything that comes out of it.
 *  Tap it: chat, mic, pause. Hold it: reactions. Every part is a small window of its own that's
 *  removed when it has nothing to show, so games and videos underneath stay smooth. */
@SuppressLint("ClickableViewAccessibility", "ViewConstructor", "SetTextI18n")
class Overlay(service: Context) {
    // Windows need to follow the screen as it turns, which a plain service context doesn't
    private val ctx: Context = if (Build.VERSION.SDK_INT >= 31) service.createDisplayContext(service.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(0)).createWindowContext(LayoutParams.TYPE_APPLICATION_OVERLAY, null) else service
    private val app = service.applicationContext
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val d = service.resources.displayMetrics.density
    private fun dp(v: Number) = (v.toFloat() * d).roundToInt()
    private var sw = 0
    private var sh = 0
    private var dead = false

    private val bubble = Bubble(ctx)
    private val bp = params(dp(SIZE), dp(SIZE), LayoutParams.FLAG_NOT_FOCUSABLE)
    private var bubbleOn = false
    private var unread = 0

    init {
        measure()
        bp.x = if (Hub.side == "left") sw - dp(SIZE) - dp(6) else dp(6) // across from the reactions
        bp.y = (sh * 0.3f).toInt()
        bubble.setOnTouchListener(Drag())
        bubble.contentDescription = "Beam. Tap for chat and controls, hold for reactions."
        config()
        rest()
    }

    private val turned = object : android.content.ComponentCallbacks {
        override fun onConfigurationChanged(c: Configuration) { main.postDelayed({ if (!dead) reflow() }, 60) }
        @Deprecated("") override fun onLowMemory() {}
    }.also { ctx.registerComponentCallbacks(it) }

    private fun measure() { val (w, h) = ScreenSource.screen(ctx); sw = w; sh = h }
    private fun reflow() {
        val left = bp.x < sw / 2; val k = bp.y.toFloat() / max(1, sh)
        measure()
        bp.x = if (left) dp(6) else sw - dp(SIZE) - dp(6); bp.y = (k * sh).toInt().coerceIn(dp(30), sh - dp(100))
        if (bubbleOn) update(bubble, bp)
        panel?.let { hidePanel() }
        rxWin?.let { remove(it); rxWin = null }
        inkWin?.let { remove(it); inkWin = null }
    }

    private fun params(w: Int, h: Int, flags: Int) = LayoutParams(w, h, if (Build.VERSION.SDK_INT >= 26) LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") LayoutParams.TYPE_PHONE,
        flags or LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        title = "Beam"
    }
    private fun add(v: View, p: LayoutParams): Boolean = try { wm.addView(v, p); true } catch (e: Exception) { android.util.Log.w("beam", "window", e); false }
    private fun update(v: View, p: LayoutParams) { if (v.isAttachedToWindow) try { wm.updateViewLayout(v, p) } catch (_: Exception) {} }
    private fun remove(v: View) { try { wm.removeViewImmediate(v) } catch (_: Exception) {} }

    // ---------------------------------------------------------------- from the room
    fun config() {
        if (Hub.bubble && !bubbleOn) { bubbleOn = add(bubble, bp); bubble.scaleX = 0f; bubble.scaleY = 0f; bubble.animate().scaleX(1f).scaleY(1f).setDuration(360).setInterpolator(OvershootInterpolator(1.6f)).start() }
        else if (!Hub.bubble && bubbleOn) { hidePanel(); bubbleOn = false; remove(bubble) }
        if (!Hub.showRx) rxWin?.let { remove(it); rxWin = null }
        panel?.quick()
    }
    fun state() { bubble.invalidate(); panel?.state() }
    fun level(v: Float, name: String?) { bubble.talk(v); panel?.talking(if (v > 0.05f) name else null) }

    private var rxWin: RxView? = null
    fun react(r: Hub.Rx, name: String) {
        if (!Hub.showRx || dead) return
        val v = rxWin ?: run {
            val n = RxView(ctx) { rxWin?.let { remove(it) }; rxWin = null }
            val w = dp(118 + 40 * Hub.scale)
            // Under 80% solid, or Android stops touches from reaching the app below
            val p = params(w, (sh * 0.66f).toInt(), LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE).apply { alpha = clear(); y = (sh * 0.32f).toInt(); x = when (Hub.side) { "left" -> 0; "mix" -> (sw - w) / 2; else -> sw - w } }
            if (!add(n, p)) return
            rxWin = n
            n
        }
        v.play(r, if (Hub.showNames) name else "", Hub.scale, Hub.calm)
    }
    private fun clear() = if (Build.VERSION.SDK_INT >= 31) min(0.8f, app.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch) else 0.8f

    private var inkWin: InkView? = null
    fun ink(o: JSONObject) {
        if (dead) return
        val v = inkWin ?: run {
            val n = InkView(ctx) { inkWin?.let { remove(it) }; inkWin = null }
            if (!add(n, params(sw, sh, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE).apply { alpha = clear() })) return
            inkWin = n
            n
        }
        v.add(o)
    }

    fun message(m: Hub.Msg) {
        panel?.add(m)
        if (m.mine || m.note || panel != null) return
        unread++; bubble.invalidate()
        if (!Hub.showChat || !bubbleOn) return
        toast(m.name, (if (m.reText.isEmpty()) "" else "↩ " + m.reText.take(60) + "\n") + m.text, 5200)
        main.postDelayed({ if (awake()) Hub.saw(listOf(m)) }, 1300) // long enough to read it
    }
    fun changed(m: Hub.Msg) { panel?.changed(m) }
    private fun awake() = app.getSystemService(android.os.PowerManager::class.java).isInteractive && !app.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked
    fun note(t: String, ms: Long = 3000) { if (panel == null) toast(null, t, ms) }

    // ---------------------------------------------------------------- someone joined: big, at the top
    private var banner: View? = null
    private val bannerOff = Runnable { banner?.let { v -> banner = null; v.animate().alpha(0f).translationY(-40 * d).setDuration(220).withEndAction { remove(v) }.start() } }
    fun big(name: String, title: String, sub: String, ms: Long = 5200) {
        if (dead) return
        main.removeCallbacks(bannerOff); banner?.let(::remove); banner = null
        val tint = Type.color(name)
        val face = label(name.trim().take(1).uppercase().ifEmpty { "?" }, 23, 0xFF0B0B0D.toInt(), true).apply { gravity = Gravity.CENTER; background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(tint) } }
        val text = col().apply { addView(label(title, 19, Color.WHITE, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(-2, -2)); if (sub.isNotBlank()) addView(label(sub, 13, 0xFFB4B4BD.toInt(), false), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(5) }) }
        val card = row().apply {
            background = GradientDrawable().apply { setColor(0xF0181819.toInt()); cornerRadius = 25 * d; setStroke(max(1, dp(1.2)), (tint and 0xFFFFFF) or 0x73000000) }
            setPadding(dp(12), dp(12), dp(22), dp(12))
            addView(face, LinearLayout.LayoutParams(dp(50), dp(50)))
            addView(text, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(14) })
        }
        val wide = min(dp(400), sw - dp(24))
        card.measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
        val room = dp(16) // for the little bounce
        val wrap = FrameLayout(ctx).apply { clipChildren = false; addView(card, FrameLayout.LayoutParams(card.measuredWidth, card.measuredHeight, Gravity.CENTER)) }
        val p = params(card.measuredWidth + room, card.measuredHeight + room, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE).apply { alpha = clear(); x = (sw - width) / 2; y = dp(44) }
        if (!add(wrap, p)) return
        banner = wrap
        if (!Hub.calm) { card.alpha = 0f; card.scaleX = 0.8f; card.scaleY = 0.8f; card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(OvershootInterpolator(1.7f)).start() }
        main.postDelayed(bannerOff, ms)
    }
    fun bring() { if (bubbleOn) { bp.x = dp(6); update(bubble, bp); wake() } }

    fun close() {
        if (dead) return
        dead = true
        main.removeCallbacksAndMessages(null)
        ctx.unregisterComponentCallbacks(turned)
        listOfNotNull(rxWin, inkWin, tip, banner, arc, bin, panel?.root).forEach(::remove)
        if (bubbleOn) remove(bubble)
    }

    // ---------------------------------------------------------------- the bubble
    private inner class Bubble(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Type.bold(c); textSize = 10.5f * d }
        private val tri = Path()
        private var lv = 0f
        private var want = 0f
        fun talk(v: Float) { want = v.coerceIn(0f, 1f); if (want > 0.02f || lv > 0.02f) invalidate() }
        override fun onDraw(c: Canvas) {
            val m = width / 2f; val r = 23f * d
            lv += (want - lv) * 0.35f
            if (lv > 0.02f) { p.style = Paint.Style.STROKE; p.strokeWidth = (1.5f + 3 * lv) * d; p.color = GREEN; c.drawCircle(m, m, r + (1.5f + 2 * lv) * d, p); if (want > 0.02f || lv > 0.03f) postInvalidateOnAnimation() }
            p.style = Paint.Style.FILL; p.color = SURFACE; c.drawCircle(m, m, r, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = d; p.color = 0x33FFFFFF; c.drawCircle(m, m, r - d / 2, p)
            tri.rewind(); tri.moveTo(m - 5 * d, m - 8 * d); tri.lineTo(m + 9 * d, m); tri.lineTo(m - 5 * d, m + 8 * d); tri.close()
            p.style = Paint.Style.FILL_AND_STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = 2.4f * d; p.color = Color.WHITE; c.drawPath(tri, p)
            p.style = Paint.Style.FILL
            val s = if (Hub.paused || Hub.hidden) AMBER else RED
            p.color = SURFACE; c.drawCircle(m + 16 * d, m - 16 * d, 7.5f * d, p); p.color = s; c.drawCircle(m + 16 * d, m - 16 * d, 5 * d, p)
            if (unread > 0) {
                val n = if (unread > 9) "9+" else "$unread"; val hw = max(9 * d, t.measureText(n) / 2 + 5 * d)
                p.color = SURFACE; c.drawRoundRect(m - 15 * d - hw - 2 * d, m + 5 * d, m - 15 * d + hw + 2 * d, m + 27 * d, 11 * d, 11 * d, p)
                p.color = Color.WHITE; c.drawRoundRect(m - 15 * d - hw, m + 7 * d, m - 15 * d + hw, m + 25 * d, 9 * d, 9 * d, p)
                t.color = 0xFF09090B.toInt(); c.drawText(n, m - 15 * d, m + 19.8f * d, t)
            }
        }
    }

    private val sleep = Runnable { if (panel == null && arc == null) bubble.animate().alpha(0.5f).setDuration(400).start() }
    private fun wake() { main.removeCallbacks(sleep); bubble.animate().alpha(1f).setDuration(120).start() }
    private fun rest() { main.removeCallbacks(sleep); main.postDelayed(sleep, 3500) }

    private inner class Drag : View.OnTouchListener {
        private var x0 = 0f; private var y0 = 0f; private var bx = 0; private var by = 0
        private var moving = false; private var held = false
        private var glide: Animator? = null
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        private val hold = Runnable { held = true; bubble.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); openArc() }

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    glide?.cancel(); wake()
                    x0 = e.rawX; y0 = e.rawY; bx = bp.x; by = bp.y; moving = false; held = false
                    bubble.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).start()
                    main.postDelayed(hold, 260)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - x0; val dy = e.rawY - y0
                    if (held) { arc?.aim(e.rawX, e.rawY); return true }
                    if (!moving && hypot(dx, dy) > slop) { moving = true; main.removeCallbacks(hold); hidePanel(); hideTip(); showBin() }
                    if (moving) {
                        bp.x = bx + dx.toInt(); bp.y = (by + dy.toInt()).coerceIn(0, sh - dp(SIZE))
                        bin?.near(bp.x + dp(SIZE) / 2f, bp.y + dp(SIZE) / 2f)
                        update(bubble, bp)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(hold)
                    bubble.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(OvershootInterpolator()).start()
                    when {
                        held -> closeArc(e.actionMasked == MotionEvent.ACTION_UP)
                        moving -> { val gone = bin?.hot == true; hideBin(); if (gone) drop() else snap() }
                        e.actionMasked == MotionEvent.ACTION_UP -> if (panel == null) showPanel() else hidePanel()
                    }
                    rest()
                }
            }
            return true
        }
        private fun snap() {
            val from = bp.x; val to = if (from + dp(SIZE) / 2 < sw / 2) dp(6) else sw - dp(SIZE) - dp(6)
            glide = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 340; interpolator = OvershootInterpolator(1.1f)
                addUpdateListener { bp.x = (from + (to - from) * (it.animatedValue as Float)).toInt(); update(bubble, bp) }
                start()
            }
        }
        // Dropped on the cross: the bubble goes away, sharing goes on
        private fun drop() { Hub.act("bubble", false); hidePanel(); bubbleOn = false; remove(bubble); toast(null, "Bubble hidden. You're still sharing. Turn it back on inside Beam.", 4500) }
    }

    private var bin: Bin? = null
    private inner class Bin(c: Context) : View(c) {
        var hot = false; private set
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var k = 1f
        fun near(x: Float, y: Float) { val on = hypot(x - sw / 2f, y - (sh - dp(92))) < dp(64); if (on != hot) { hot = on; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); animate().scaleX(if (on) 1.2f else 1f).scaleY(if (on) 1.2f else 1f).setDuration(140).start(); invalidate() } }
        override fun onDraw(c: Canvas) {
            val m = width / 2f
            p.style = Paint.Style.FILL; p.color = if (hot) RED else SURFACE; c.drawCircle(m, m, 27 * d * k, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 2.4f * d; p.strokeCap = Paint.Cap.ROUND; p.color = Color.WHITE
            c.drawLine(m - 7 * d, m - 7 * d, m + 7 * d, m + 7 * d, p); c.drawLine(m + 7 * d, m - 7 * d, m - 7 * d, m + 7 * d, p)
        }
    }
    private fun showBin() {
        val b = Bin(ctx); val s = dp(84)
        if (add(b, params(s, s, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE).apply { x = (sw - s) / 2; y = sh - dp(92) - s / 2; alpha = clear() })) { bin = b; b.alpha = 0f; b.translationY = 40 * d; b.animate().alpha(1f).translationY(0f).setDuration(180).start() }
    }
    private fun hideBin() { bin?.let(::remove); bin = null }

    // ---------------------------------------------------------------- hold: reactions fan out, slide to one and let go
    private var arc: Arc? = null
    private inner class Arc(c: Context, private val cx: Float, private val cy: Float, private val left: Boolean) : View(c) {
        private val list = Hub.quick.take(7)
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val size = dp(38)
        private var hot = -1
        private val pops = FloatArray(list.size) { 0f }
        private val born = System.nanoTime()
        private val step = 29f
        // Near the top or bottom the fan leans back onto the screen
        private val lean: Float = run { val y = bp.y + dp(SIZE) / 2f; val room = dp(150); when { y < room -> 46f * (1 - y / room); y > sh - room -> -46f * (1 - (sh - y) / room); else -> 0f } }
        private fun angle(i: Int): Float { val a = (i - (list.size - 1) / 2f) * step + lean; return if (left) a else 180f - a }
        val picked get() = list.getOrNull(hot)
        fun aim(rx: Float, ry: Float) {
            val dx = rx - (bp.x + dp(SIZE) / 2f); val dy = ry - (bp.y + dp(SIZE) / 2f)
            var best = -1
            if (hypot(dx, dy) > 34 * d) {
                val a = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat(); var near = step * 0.75f
                for (i in list.indices) { val off = abs(((a - angle(i)) % 360 + 540) % 360 - 180); if (off < near) { near = off; best = i } }
            }
            if (best != hot) { hot = best; if (best >= 0) bubble.performHapticFeedback(if (Build.VERSION.SDK_INT >= 27) HapticFeedbackConstants.TEXT_HANDLE_MOVE else HapticFeedbackConstants.CLOCK_TICK); postInvalidateOnAnimation() }
        }
        override fun onDraw(c: Canvas) {
            val t = (System.nanoTime() - born) / 1e9f
            var busy = t < 0.4f
            for (i in list.indices) {
                val k = ease(((t - i * 0.016f) / 0.2f).coerceIn(0f, 1f))
                val want = if (i == hot) 1f else 0f
                pops[i] += (want - pops[i]) * 0.32f; if (abs(want - pops[i]) > 0.01f) busy = true
                val a = angle(i) * PI.toFloat() / 180; val r = (104 + 14 * pops[i]) * d * k
                val x = cx + cos(a) * r; val y = cy + sin(a) * r; val s = k * (1 + 0.42f * pops[i])
                p.style = Paint.Style.FILL; p.color = SURFACE; p.alpha = (235 * k).toInt(); c.drawCircle(x, y, 22 * d * s, p)
                if (pops[i] > 0.02f) { p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = Color.WHITE; p.alpha = (255 * pops[i]).toInt(); c.drawCircle(x, y, 22 * d * s, p); p.style = Paint.Style.FILL }
                p.alpha = (255 * k).toInt()
                val b = Art.of(list[i], size); val h = 14.5f * d * s
                box.set(x - h, y - h * b.height / b.width, x + h, y + h * b.height / b.width); c.drawBitmap(b, null, box, p)
            }
            if (busy) postInvalidateOnAnimation()
        }
        private val box = RectF()
        private fun ease(t: Float): Float { val u = t - 1; return u * u * (2.4f * u + 1.4f) + 1 }
    }
    private fun openArc() {
        hidePanel(); hideTip()
        val s = dp(330); val cx = bp.x + dp(SIZE) / 2; val cy = bp.y + dp(SIZE) / 2
        val a = Arc(ctx, s / 2f, s / 2f, cx < sw / 2)
        // Touchable, though the finger already belongs to the bubble: Android makes untouchable windows see-through
        if (add(a, params(s, s, LayoutParams.FLAG_NOT_FOCUSABLE).apply { x = cx - s / 2; y = cy - s / 2 })) arc = a
    }
    private fun closeArc(send: Boolean) {
        val a = arc ?: return
        arc = null
        a.picked?.takeIf { send }?.let { Hub.act("react", it.id); react(it, ""); bubble.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
        a.animate().alpha(0f).setDuration(130).withEndAction { remove(a) }.start()
    }

    // ---------------------------------------------------------------- a message next to the bubble
    private var tip: View? = null
    private val tipOff = Runnable { tip?.let { v -> tip = null; v.animate().alpha(0f).translationY(8 * d).setDuration(200).withEndAction { remove(v) }.start() } }
    private fun hideTip() { main.removeCallbacks(tipOff); tip?.let(::remove); tip = null }
    private fun toast(name: String?, text: String, ms: Long) {
        if (dead) return
        hideTip()
        val left = !bubbleOn || bp.x < sw / 2; val w = min(dp(270), sw - dp(SIZE) - dp(30))
        val v = col().apply { background = pill(SURFACE, 16, true); setPadding(dp(13), dp(8), dp(13), dp(9)) }
        if (name != null) v.addView(label(name, 12, Type.color(name), true))
        v.addView(label(text, 14, Color.WHITE, false).apply { maxLines = 4; ellipsize = TextUtils.TruncateAt.END; maxWidth = w })
        val wrap = FrameLayout(ctx).apply { addView(v, FrameLayout.LayoutParams(-2, -2, (if (left) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL)) }
        val y0 = (if (bubbleOn) bp.y else dp(60)) - dp(26)
        val p = params(w, dp(SIZE + 52), LayoutParams.FLAG_NOT_FOCUSABLE or (if (bubbleOn) 0 else LayoutParams.FLAG_NOT_TOUCHABLE)).apply { x = if (!bubbleOn) (sw - w) / 2 else if (left) bp.x + dp(SIZE + 4) else bp.x - w - dp(4); y = max(0, y0); if (!bubbleOn) alpha = clear() }
        if (bubbleOn) { wake(); rest(); v.setOnClickListener { hideTip(); showPanel() } }
        // Only as tall as the message, so it doesn't swallow touches around it
        wrap.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
        p.width = wrap.measuredWidth; p.height = wrap.measuredHeight
        if (bubbleOn) { p.y = max(0, bp.y + (dp(SIZE) - p.height) / 2); if (!left) p.x = bp.x - p.width - dp(4) } else p.x = (sw - p.width) / 2
        if (!add(wrap, p)) return
        tip = wrap
        wrap.alpha = 0f; wrap.translationX = (if (left) -14 else 14) * d; wrap.scaleX = 0.94f; wrap.scaleY = 0.94f
        wrap.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(OvershootInterpolator(1.2f)).start()
        main.postDelayed(tipOff, ms)
    }

    // ---------------------------------------------------------------- tap: chat and controls
    private var panel: Panel? = null
    private fun showPanel() {
        if (panel != null || dead) return
        hideTip(); wake()
        unread = 0; bubble.invalidate()
        panel = Panel().also { if (!it.open()) panel = null }
    }
    private fun hidePanel() { panel?.shut(); panel = null; rest() }

    private inner class Panel {
        private val w = min(dp(316), sw - dp(24))
        private val h = min(dp(430), sh - dp(48))
        private val list = col()
        private val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; addView(list); isFillViewport = true; overScrollMode = View.OVER_SCROLL_NEVER }
        private val head = label("", 13, Color.WHITE, true)
        private val sub = label("", 12, MUTED, false)
        private val dot = View(ctx)
        private val strip = LinearLayout(ctx)
        private val input = EditText(ctx)
        private lateinit var mic: Btn
        private lateinit var pause: Btn
        private var re: Hub.Msg? = null
        private val reBar = row().apply { background = pill(0xFF1F1F24.toInt(), 12, false); visibility = View.GONE; setPadding(dp(12), dp(4), dp(2), dp(4)) }
        private val reText = label("", 12, 0xFFC8C8D0.toInt(), false).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
        private var openLine: Line? = null
        private val lines = HashMap<String, Line>()
        private val body = col()
        val root = object : FrameLayout(ctx) {
            override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.keyCode == KeyEvent.KEYCODE_BACK && e.action == KeyEvent.ACTION_UP) { hidePanel(); return true }; return super.dispatchKeyEvent(e) }
            override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { hidePanel(); return true }; return super.onTouchEvent(e) }
        }
        private val left = bp.x < sw / 2
        private val lp = params(w, h, LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH).apply {
            x = if (left) min(bp.x + dp(SIZE + 4), sw - w - dp(8)) else max(dp(8), bp.x - w - dp(4))
            y = (bp.y - dp(40)).coerceIn(dp(34), max(dp(34), sh - h - dp(30)))
            softInputMode = LayoutParams.SOFT_INPUT_ADJUST_NOTHING or LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
        }
        private val clock = object : Runnable { override fun run() { time(); main.postDelayed(this, 1000) } }

        init {
            body.background = pill(SURFACE, 22, true); body.clipToOutline = true
            root.addView(body, FrameLayout.LayoutParams(-1, -1))
            // Top: what's happening
            val top = row().apply { setPadding(dp(16), dp(10), dp(6), dp(4)) }
            dot.background = pill(RED, 9, false)
            top.addView(dot, LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(8) })
            top.addView(col().apply { addView(head); addView(sub) }, LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(icon("M9 4H5a1 1 0 0 0-1 1v14a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-4M13 4h7v7M20 4l-9 9", "Open Beam") { hidePanel(); ctx.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) })
            top.addView(icon("M6 6l12 12M18 6L6 18", "Close") { hidePanel() })
            body.addView(top)
            // Reactions
            quick()
            body.addView(HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(strip); setPadding(dp(8), dp(4), dp(8), dp(4)); clipToPadding = false })
            // Chat
            body.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            list.setPadding(dp(14), dp(6), dp(14), dp(6)); list.gravity = Gravity.BOTTOM
            if (Hub.chat.isEmpty()) list.addView(label("No messages yet. Say hi 👋", 13, MUTED, false).apply { gravity = Gravity.CENTER; tag = "empty" }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(20) })
            Hub.chat.takeLast(40).forEach { add(it, false) }
            val line = row().apply { setPadding(dp(10), dp(4), dp(10), dp(8)) }
            input.apply {
                hint = "Message everyone…"; setHintTextColor(MUTED); setTextColor(Color.WHITE); textSize = 15f; typeface = Type.medium(ctx)
                background = pill(0xFF1F1F24.toInt(), 20, false); setPadding(dp(15), 0, dp(15), 0); isSingleLine = true
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
                imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                filters = arrayOf(InputFilter.LengthFilter(300))
                setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_SEND) { send(); true } else false }
                setOnFocusChangeListener { _, on -> if (on) lift() }
            }
            line.addView(input, LinearLayout.LayoutParams(0, dp(40), 1f))
            line.addView(icon("M21 3L10 14M21 3l-7 18-4-7-7-4z", "Send") { send() })
            body.addView(reBar, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(10), dp(4), dp(10), 0) })
            body.addView(line)
            // Controls
            val foot = row().apply { setPadding(dp(10), dp(8), dp(10), dp(10)); setBackgroundColor(0xFF0E0E11.toInt()) }
            mic = Btn("M12 3a3 3 0 0 0-3 3v5a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3zM5 11a7 7 0 0 0 14 0M12 18v3") { Hub.act("mic") }
            pause = Btn("M8 5v14M16 5v14") { Hub.act("pause") }
            val stop = Btn("M7 7h10v10H7z") { hidePanel(); Hub.act("stop") }.apply { set("Stop", 0x33FF5A6A, 0xFFFF8A95.toInt()) }
            listOf(mic, pause, stop).forEachIndexed { i, b -> foot.addView(b.v, LinearLayout.LayoutParams(0, dp(42), 1f).apply { if (i > 0) marginStart = dp(8) }) }
            body.addView(foot)
            state()
        }

        fun open(): Boolean {
            if (!add(root, lp)) return false
            main.post(clock)
            if (Build.VERSION.SDK_INT >= 33) root.findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { hidePanel() }
            body.pivotX = if (left) 0f else w.toFloat(); body.pivotY = (bp.y + dp(SIZE) / 2f - lp.y).coerceIn(0f, h.toFloat())
            body.scaleX = 0.7f; body.scaleY = 0.7f; body.alpha = 0f
            body.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(210).setInterpolator(OvershootInterpolator(0.9f)).start()
            toEnd()
            Hub.saw(Hub.chat)
            return true
        }
        fun shut() {
            main.removeCallbacks(clock)
            ctx.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(root.windowToken, 0)
            lp.flags = lp.flags or LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_NOT_FOCUSABLE; update(root, lp)
            body.animate().scaleX(0.86f).scaleY(0.86f).alpha(0f).setDuration(120).setInterpolator(DecelerateInterpolator()).setListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) { remove(root) } }).start()
        }
        // Make room for the keyboard: to the top, and short enough to stay above it
        private fun lift() {
            lp.y = dp(34); update(root, lp)
            if (Build.VERSION.SDK_INT >= 30) root.setOnApplyWindowInsetsListener { _, i ->
                val k = i.getInsets(WindowInsets.Type.ime()).bottom
                val room = if (k > 0) max(dp(210), min(h, sh - k - dp(44))) else h
                if (lp.height != room) { lp.height = room; update(root, lp); toEnd() }
                i
            } else { lp.height = min(h, (sh * 0.5f).toInt()); update(root, lp) }
        }
        private fun send() { val t = input.text.toString().trim(); if (t.isEmpty()) return; Hub.act("say", t, re?.id ?: ""); input.setText(""); answer(null) }

        // Hold or tap a message: react or reply
        private fun answer(m: Hub.Msg?) {
            re = m
            if (reBar.childCount == 0) { reBar.addView(reText, LinearLayout.LayoutParams(0, -2, 1f)); reBar.addView(icon("M6 6l12 12M18 6L6 18", "Don't reply") { answer(null) }.apply { layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)) }) }
            reBar.visibility = if (m == null) View.GONE else View.VISIBLE
            if (m == null) return
            reText.text = "↩ " + (if (m.mine) "You" else m.name) + ": " + m.text.replace('\n', ' ')
            input.requestFocus()
            ctx.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
        }
        private inner class Line(val m: Hub.Msg) {
            val v = col()
            private val chips = row()
            private val body = col().apply { background = pill(if (m.mine) Color.WHITE else 0xFF26262B.toInt(), 15, false); setPadding(dp(12), dp(7), dp(12), dp(8)) }
            private val words = label(m.text, 14, if (m.mine) 0xFF09090B.toInt() else Color.WHITE, false).apply { maxWidth = w - dp(70) }
            private var menu: View? = null
            private val side = if (m.mine) Gravity.END else Gravity.START
            init {
                if (!m.mine) v.addView(label(m.name, 11, Type.color(m.name), true), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(4); bottomMargin = dp(2) })
                if (m.reText.isNotEmpty()) body.addView(label("↩ " + m.reName + ": " + m.reText, 12, if (m.mine) 0xFF5B5B64.toInt() else 0xFFA1A1AA.toInt(), false).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; maxWidth = w - dp(70) }, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(4) })
                body.addView(words)
                v.addView(body, LinearLayout.LayoutParams(-2, -2).apply { gravity = side })
                v.addView(chips, LinearLayout.LayoutParams(-2, -2).apply { gravity = side; topMargin = dp(3) })
                if (m.id.isNotEmpty()) {
                    body.isClickable = true; body.isFocusable = false
                    body.setOnClickListener { toggle() }
                    body.setOnLongClickListener { toggle(); true }
                }
                paint()
            }
            fun paint() {
                if (m.mine) { // one grey tick: sent. Two green ones: seen
                    val s = android.text.SpannableString(m.text + (if (m.seen) "  ✓✓" else "  ✓")); val at = m.text.length + 2
                    s.setSpan(android.text.style.ForegroundColorSpan(if (m.seen) 0xFF0F9F5A.toInt() else 0xFFA1A1AA.toInt()), at, s.length, 0); s.setSpan(android.text.style.RelativeSizeSpan(0.85f), at, s.length, 0); s.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), at, s.length, 0)
                    words.text = s; words.contentDescription = m.text + (if (m.seen) ", seen" else ", sent")
                }
                chips.removeAllViews()
                chips.visibility = if (m.rx.isEmpty()) View.GONE else View.VISIBLE
                m.rx.take(6).forEachIndexed { i, r ->
                    chips.addView(row().apply {
                        background = pill(if (r.own) 0xFF45454D.toInt() else 0xFF26262B.toInt(), 12, true); setPadding(dp(7), dp(3), dp(7), dp(3)); contentDescription = r.emoji
                        addView(ImageView(ctx).apply { setImageBitmap(Art.of(r, dp(15))) })
                        if (r.n > 1) addView(label("${r.n}", 11, Color.WHITE, true).apply { setPadding(dp(4), 0, 0, 0) })
                        setOnClickListener { Hub.act("mrx", m.id, r.id) }
                    }, LinearLayout.LayoutParams(-2, dp(24)).apply { if (i > 0) marginStart = dp(4) })
                }
            }
            fun toggle() {
                val was = menu; openLine?.close()
                if (was != null) return
                body.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                val bar = row().apply { background = pill(0xFF2E2E34.toInt(), 19, true); setPadding(dp(4), 0, dp(2), 0) }
                listOf("❤️", "😂", "😮", "😭", "👍", "🔥").forEach { e ->
                    bar.addView(ImageView(ctx).apply { setImageBitmap(Art.of(Hub.Rx(e, e, "", "", ""), dp(23))); scaleType = ImageView.ScaleType.CENTER; background = tap(17); contentDescription = e; setOnClickListener { close(); Hub.act("mrx", m.id, e) } }, LinearLayout.LayoutParams(dp(35), dp(38)))
                }
                bar.addView(icon("M9 14L4 9l5-5M4 9h10a6 6 0 0 1 6 6v4", "Reply") { close(); answer(m) }.apply { layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)) })
                v.addView(bar, LinearLayout.LayoutParams(-2, -2).apply { gravity = side; topMargin = dp(5) })
                menu = bar; openLine = this
                bar.scaleX = 0.8f; bar.scaleY = 0.8f; bar.alpha = 0f; bar.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(170).setInterpolator(OvershootInterpolator(1.4f)).start()
                scroll.post { val r = android.graphics.Rect(0, 0, bar.width, bar.height + dp(6)); bar.requestRectangleOnScreen(r, false) }
            }
            fun close() { menu?.let(v::removeView); menu = null; if (openLine === this) openLine = null }
        }
        fun changed(m: Hub.Msg) { lines[m.id]?.paint() }
        private fun toEnd() { scroll.post { scroll.fullScroll(View.FOCUS_DOWN) } }

        fun add(m: Hub.Msg, move: Boolean = true) {
            list.findViewWithTag<View>("empty")?.let(list::removeView)
            if (m.note) list.addView(label(m.text, 12, MUTED, false).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            else {
                val b = Line(m)
                if (m.id.isNotEmpty()) lines[m.id] = b
                list.addView(b.v, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8); gravity = if (m.mine) Gravity.END else Gravity.START })
            }
            while (list.childCount > 60) list.removeViewAt(0)
            if (move) { toEnd(); if (awake()) Hub.saw(listOf(m)) }
        }
        fun quick() {
            strip.removeAllViews()
            Hub.quick.forEach { r ->
                strip.addView(ImageView(ctx).apply {
                    setImageBitmap(Art.of(r, dp(27))); scaleType = ImageView.ScaleType.CENTER; background = tap(20); contentDescription = r.emoji
                    setOnClickListener { Hub.act("react", r.id); react(r, ""); animate().cancel(); scaleX = 1.35f; scaleY = 1.35f; animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(2.4f)).start() }
                }, LinearLayout.LayoutParams(dp(41), dp(41)))
            }
        }
        fun talking(n: String?) { sub.text = if (n != null) "$n is talking" else status() }
        private fun status() = if (Hub.hidden) "Go back to the app you share" else when (Hub.viewers) { 0 -> "Nobody is watching yet"; 1 -> "1 person watching"; else -> "${Hub.viewers} people watching" }
        private fun time() { val s = max(0, (System.currentTimeMillis() - Hub.since) / 1000); head.text = (if (Hub.paused) "Paused" else "Live") + " · " + if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }
        fun state() {
            time(); sub.text = status(); dot.background = pill(if (Hub.paused || Hub.hidden) AMBER else RED, 9, false)
            mic.set(if (Hub.mic) "Mic on" else "Mic off", if (Hub.mic) 0x333DDC97 else 0xFF242428.toInt(), if (Hub.mic) GREEN else Color.WHITE)
            pause.set(if (Hub.paused) "Resume" else "Pause", if (Hub.paused) Color.WHITE else 0xFF242428.toInt(), if (Hub.paused) 0xFF09090B.toInt() else Color.WHITE)
        }
    }

    // ---------------------------------------------------------------- building blocks
    private fun col() = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun label(t: String, sp: Int, color: Int, bold: Boolean) = TextView(ctx).apply { text = t; textSize = sp.toFloat(); setTextColor(color); typeface = if (bold) Type.bold(ctx) else Type.medium(ctx); includeFontPadding = false; setLineSpacing(2 * d, 1f) }
    private fun pill(c: Int, r: Int, edge: Boolean) = GradientDrawable().apply { setColor(c); cornerRadius = r * d; if (edge) setStroke(max(1, dp(0.8)), 0x26FFFFFF) }
    private fun tap(r: Int) = RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FFFFFF), null, pill(Color.WHITE, r, false))
    private inner class Glyph(c: Context, svg: String) : View(c) {
        var tint = Color.WHITE
        private val path = PathParser.createPathFromPathData(svg)
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = 2f }
        override fun onDraw(c: Canvas) { p.color = tint; val s = 18 * d / 24; c.save(); c.translate((width - 18 * d) / 2, (height - 18 * d) / 2); c.scale(s, s); c.drawPath(path, p); c.restore() }
    }
    private fun icon(svg: String, what: String, go: () -> Unit) = Glyph(ctx, svg).apply { tint = 0xFFA1A1AA.toInt(); background = tap(20); contentDescription = what; layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)); setOnClickListener { go() } }
    private inner class Btn(svg: String, go: () -> Unit) {
        private val g = Glyph(ctx, svg); private val t = label("", 13, Color.WHITE, true)
        val v: ViewGroup = row().apply { gravity = Gravity.CENTER; addView(g, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(7) }); addView(t); foreground = tap(13); setOnClickListener { go() } }
        fun set(s: String, bg: Int, fg: Int) { t.text = s; t.setTextColor(fg); g.tint = fg; g.invalidate(); v.background = pill(bg, 13, false); v.contentDescription = s }
    }

    private companion object {
        const val SIZE = 58
        const val SURFACE = 0xFF131316.toInt()
        const val MUTED = 0xFF8B8B94.toInt()
        const val RED = 0xFFFF5A6A.toInt()
        const val AMBER = 0xFFFFB547.toInt()
        const val GREEN = 0xFF3DDC97.toInt()
    }
}
