package cvapps.startrack.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.util.Log
import android.util.LruCache
import android.view.Choreographer
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cvapps.startrack.body.Body
import cvapps.startrack.body.Camera
import cvapps.startrack.body.Moment
import cvapps.startrack.body.Move
import cvapps.startrack.body.Muscle
import cvapps.startrack.body.RAD
import cvapps.startrack.body.Take
import cvapps.startrack.body.V3
import cvapps.startrack.body.wave
import cvapps.startrack.data.Lead
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Who shows what. */
class Cast(val move: Move, val woman: Boolean) {
    override fun equals(other: Any?) = other is Cast && other.move === move && other.woman == woman
    override fun hashCode() = move.id.hashCode() * 2 + if (woman) 1 else 0
}

/** How a view turns when nobody touches it: all the way round, a little to both sides, or not at all. */
enum class Turn { Round, Sway, Still }

/**
 * One view of the figure: what it shows, where its time is and how it is turned. The app changes it from the main thread, and the thread of the [Studio] moves it on and draws it.
 * [clock] is for when somebody else keeps the time, like the guide of a class: it says which moment to show in the frame at that time, or nothing to stay as it is. Without it the move runs by itself.
 * [lungs] then says how full the lungs are.
 */
@Stable
class Scene(turn: Turn = Turn.Round, private val clock: ((Take, Long) -> Moment?)? = null, private val lungs: ((Long) -> Float?)? = null) {
    // ── what the app wants ──
    @Volatile private var cast: Cast? = null; @Volatile private var dress = Dress(true, 0); @Volatile private var glow: FloatArray? = null; @Volatile private var head = 0f; @Volatile private var foot = 0f; @Volatile private var dirty = true
    internal fun set(c: Cast?, d: Dress, g: FloatArray?, over: Float, under: Float) { if (c == cast && d == dress && g === glow && over == head && under == foot) return; cast = c; dress = d; glow = g; head = over; foot = under; dirty = true; Studio.wake() }
    /** False while something lies over it: then it waits, and nothing is drawn. */
    @Volatile internal var awake = true; private set
    internal fun wake(on: Boolean) { if (on != awake) { awake = on; if (on) { dirty = true; Studio.wake() } } }
    var turn by mutableStateOf(turn); private set
    var playing by mutableStateOf(true); private set
    var slow by mutableStateOf(false); private set
    /** The side it is shown from when that is not the best one for the move: 0 is the front. */
    var side by mutableStateOf<Float?>(null); private set
    @Volatile private var jump = -1; @Volatile private var stop = -1; @Volatile private var staying = 0
    fun play(on: Boolean) { playing = on; stop = -1; Studio.wake() }
    fun slow(on: Boolean) { slow = on; if (on) play(true) }
    /** Shows the way into pose [i] and waits there. */
    fun upTo(i: Int) { jump = i; playing = true; Studio.wake() }
    /** For something held against a clock: goes into the pose and stays there, breathing, with side 1 or 2, until it is told 0. */
    fun stay(side: Int) { if (side == staying) return; staying = side; if (side > 0) { playing = true; stop = -1 }; Studio.wake() }
    /** Shows it from [from] and stays there, or with nothing from its best side, turning like [t] says. */
    fun view(t: Turn, from: Float?) { turn = t; side = from; synchronized(this) { aim = floatArrayOf(if (t == Turn.Round) yaw else Float.NaN, 0f, 1f); moved = false; speed = 0f; free = 9f; wait = 0f }; Studio.wake() }

    // ── what the drawing thread tells ──
    /** The pose it is in or on its way to, whether it stands still there, which side works, and for a dance step the count from 1 to 8. */
    var pose by mutableIntStateOf(0); private set
    var still by mutableStateOf(true); private set
    var mirrored by mutableStateOf(false); private set
    var count by mutableIntStateOf(1); private set
    /** Whether somebody has turned it or come closer, so that it is not where the buttons say any more. */
    var moved by mutableStateOf(false); private set
    /** The first picture is there. */
    var shown by mutableStateOf(false); internal set

    // ── how it is turned: shared by both threads, so only touched while holding this ──
    private var yaw = 0f; private var tilt = 0f; private var zoom = 1f; /** How far the middle of the picture is off the middle of the figure, in halves of its height without the zoom. */ private var dx = 0f; private var dy = 0f; private var speed = 0f; private var held = false; private var free = 0f; private var wait = 0f; /** Where it turns to by itself: around, up and how close. */ private var aim: FloatArray? = null; private var look: Muscle? = null; private var whole = false
    /** Turns it with the finger, [by] degrees around. */
    @Synchronized fun drag(by: Float) { aim = null; held = true; yaw += by; if (by != 0f) moved = true; Studio.wake() }
    /** Two fingers: [k] times closer, around the place [x], [y] they are at, and moved along by [mx] and [my]. All of it counts from 0 to 1 over the picture, whose width by its height is [aspect]. While the whole figure is to be seen, moving them turns it instead. */
    @Synchronized fun pinch(k: Float, x: Float, y: Float, mx: Float, my: Float, aspect: Float) { aim = null; held = true; moved = true; val room = 1 - head - foot; val z = (zoom * k).coerceIn(.8f, 3.2f); val f = 1 / zoom - 1 / z; dx += across(x, aspect) * f; dy += upward(y) * f; zoom = z
        if (z > 1.05f) { dx -= 2 * mx * aspect / room / z; dy += 2 * my / room / z } else { yaw -= mx * 190; tilt = (tilt + my / aspect * 114).coerceIn(-14f, 60f) }
        val far = (1 - 1 / z).coerceAtLeast(0f); dx = dx.coerceIn(-far * aspect / room, far * aspect / room); dy = dy.coerceIn(-far, far); Studio.wake() }
    /** A place of the picture, counted from the middle of the part the figure is in, in halves of its height. */
    private fun across(x: Float, aspect: Float) = (2 * x - 1) * aspect / (1 - head - foot)
    private fun upward(y: Float) = (1 - 2 * y - foot + head) / (1 - head - foot)
    /** The finger is gone; [v] is how fast it was, in degrees a second. */
    @Synchronized fun release(v: Float) { held = false; speed = v.coerceIn(-500f, 500f); free = 0f; wait = 3.5f; Studio.wake() }
    /** Back to where it was before somebody turned it. */
    @Synchronized fun reset() { aim = floatArrayOf(Float.NaN, 0f, 1f); moved = false; speed = 0f; free = 0f; wait = 1f; Studio.wake() }
    /** Turns to the other side: the back when it shows the front. */
    @Synchronized fun other() { val y = yaw - 360 * round(yaw / 360); aim = floatArrayOf(if (abs(y) < 90) 180f else 0f, 0f, 1f); moved = true; speed = 0f; free = 0f; wait = 7f; Studio.wake() }
    /** Turns to where a muscle can be seen best, and comes closer unless it should stay as [far] as it is. */
    @Synchronized fun show(m: Muscle, far: Boolean = false) { look = m; whole = far; moved = true; speed = 0f; Studio.wake() }

    // ── only the drawing thread ──
    private var on: Cast? = null; private var take: Take? = null; private var camera: Camera? = null; private var now: Moment? = null; private var t = 0f; private var pause = .5f; private var fade = 0f; private var dip = 1f; private var flipped = false; private var breath = 0f; private var phase = 0f; private var air = 0f
    /** Goes [dt] seconds on to the frame at [at]. Says whether there is something new to draw. */
    internal fun step(dt: Float, at: Long, get: (Cast) -> Take): Boolean { val want = cast; val was = on; var new = dirty; dirty = false
        // Another move: this one fades out first.
        if (want != was) { if (was != null && fade > 0f) { fade -= dt / .14f; if (fade > 0f) return true }; fade = 0f; new = true; if (want == null) { on = null; take = null; now = null; shown = false; return true }; val k = get(want); take = k; on = want; camera = Camera(k.hull)
            if (was == null || was.move !== want.move) { t = 0f; pause = .45f; stop = -1; jump = -1; phase = 0f; now = null; flipped = false; dip = 1f; synchronized(this) { yaw = home(k); tilt = 0f; zoom = 1f; dx = 0f; dy = 0f; moved = false; aim = null; speed = 0f; free = 0f; wait = 0f } } }
        val k = take ?: return new; if (fade < 1f || dip < 1f) new = true; fade = (fade + dt / .28f).coerceAtMost(1f); dip = (dip + dt / .4f).coerceAtMost(1f)
        jump.let { j -> if (j >= 0) { jump = -1; stop = j; t = k.startOf(j); dip = 0f; pause = .25f } }
        val run = clock != null || playing; if (run) { breath += dt; new = true }
        staying.let { s -> if (s > 0 && clock == null && k.both && k.moment(t).mirrored != (s == 2)) { t = if (s == 2) k.whole / 2 else 0f; dip = 0f; pause = .3f } }
        val m = if (clock != null) clock.invoke(k, at) ?: now ?: k.into(0f, false) else { if (playing) { if (pause > 0) pause -= dt else { val next = t + dt * if (slow) .5f else 1f; val a = k.moment(t); val b = k.moment(next); val s = stop; if (staying > 0 && k.holds && a.still && a.to == k.longest) { } else if (s >= 0 && (b.to == s && b.still || a.to == s && b.from == s || k.keys.size == 1)) { if (b.to == s) t = next; playing = false; stop = -1 } else t = next } }; k.moment(t) }
        // The other side. When it starts somewhere else in the room, that is hidden behind a short dip.
        val flip = m.mirrored != flipped; val cut = m.fade > .8f || clock != null && !k.even; if (flip) { flipped = m.mirrored; if (cut && m.fade < .1f) dip = 0f }
        look?.let { x -> look = null; k.show(m); val f = facing(k, x, m.mirrored); if (whole) { f[1] = 0f; f[2] = 1f }; synchronized(this) { aim = f; free = 0f; wait = 7f } }
        synchronized(this) { if (flip && turn != Turn.Round && !moved) { if (cut) { yaw = home(k); phase = 0f } else aim = floatArrayOf(Float.NaN, 0f, 1f) }
            val a = aim; if (a != null) { new = true; val to = if (a[0].isNaN()) home(k) else a[0]; val u = 1 - exp(-dt * 5.5f); val d = to + 360 * round((yaw - to) / 360) - yaw; yaw += d * u; tilt += (a[1] - tilt) * u; zoom += (a[2] - zoom) * u; dx -= dx * u; dy -= dy * u; if (abs(d) < .4f && abs(a[1] - tilt) < .4f && abs(a[2] - zoom) < .01f && abs(dx) + abs(dy) < .01f) { aim = null; phase = 0f; dx = 0f; dy = 0f } }
            else if (held) new = true
            else { if (abs(speed) > 4f) { yaw += speed * dt; speed *= exp(-dt * 3.2f); free = 0f; new = true } else { speed = 0f; free += dt }
                // It starts to turn again by itself, slowly, a while after the last touch. Not while somebody looks at something closely.
                when (turn) { Turn.Round -> { new = true; if (zoom > NEAR) free = 0f; yaw += dt * 15f * wave(((free - wait) / 1.6f).coerceIn(0f, 1f)) }; Turn.Sway -> { new = true; if (moved) { if (free > 5f) { aim = floatArrayOf(Float.NaN, 0f, 1f); moved = false } } else { phase += dt; yaw = home(k) + 24f * sin(phase * 2 * PI.toFloat() / 17f) * wave((phase / 3f).coerceIn(0f, 1f)) } }; Turn.Still -> {} } } }
        air = lungs?.invoke(at) ?: k.lungs(m, breath); pose = if (m.u < .08f && m.from >= 0) m.from else m.to; still = m.still; mirrored = m.mirrored; if (k.move.dance && clock == null) count = (t / k.beat).toInt() % 8 + 1; now = m; return new }
    /** The side this is seen best from, or the one somebody chose. */
    private fun home(k: Take): Float { side?.let { return if (it == 90f && k.move.cam < 0) -90f else it }; val c = k.move.cam; return if (flipped && !k.move.dance) -c else c }
    /** The side a muscle faces to at [m]. */
    private fun facing(k: Take, x: Muscle, other: Boolean): FloatArray { val b = k.b; val g = k.move.glow; val l = abs(g[x.ordinal]) > 0; val r = abs(g[x.ordinal + Move.MUSCLES]) > 0; var n = V3.O
        for (i in 0 until b.points step 3) for (j in 0..3) { val id = b.muscle(i, j); if (id % Move.MUSCLES != x.ordinal || b.strength(i, j) < .6f) continue; val left = (id < Move.MUSCLES) != other; if (if (l != r) left != l else !left) continue; n += k.rig.rot[b.bone(i, 0)] * b.normal(i) }
        val u = n.unit(V3.FRONT); val y = if (V3(u.x, 0f, u.z).len < .25f) yaw else atan2(u.x, u.z) / RAD; return floatArrayOf(y, (asin(u.y.coerceIn(-1f, 1f)) / RAD - 10f).coerceIn(0f, 42f), 1.25f) }
    /** The muscle at a place of the picture (for a hand the forearm, where the muscles are that move it), both from 0 to 1, left to right and top to bottom. [aspect] is its width by its height. */
    internal fun at(x: Float, y: Float, aspect: Float): Muscle? { val k = take ?: return null; val c = camera ?: return null; k.show(now ?: return null); val b = k.b; val sx = across(x, aspect); val sy = upward(y)
        val near = ArrayList<FloatArray>(); for (i in 0 until b.points) { val q = b.point(i); var v = V3.O; var n = V3.O; for (j in 0..3) { val w = b.weight(i, j); if (w <= 0f) continue; val o = b.bone(i, j); val r = k.rig.rot[o]; v += (r * (q - b.rest[o]) + k.rig.pos[o]) * w; if (j == 0) n = r * b.normal(i) }
            if (n dot (v - c.eye) > 0) continue; val s = c.see(v); val d = hypot(s.x - sx, s.y - sy); if (d < REACH * 2) near.add(floatArrayOf(i.toFloat(), d, s.z)) }
        // Only what is in front counts: an arm hides the chest behind it.
        for (r in floatArrayOf(REACH, REACH * 2)) { val l = near.filter { it[1] < r }; if (l.isEmpty()) continue; val z = l.minOf { it[2] } + 7f; val sum = FloatArray(Move.MUSCLES); for (p in l) if (p[2] < z) for (j in 0..3) sum[b.muscle(p[0].toInt(), j) % Move.MUSCLES] += b.strength(p[0].toInt(), j) * (1 - p[1] / r); val m = sum.indices.maxBy { sum[it] }; if (sum[m] > .12f) return Muscle.entries[m].let { if (it == Muscle.Hands) Muscle.Forearm else it } }
        return null }
    internal fun draw(p: Painter, w: Int, h: Int, wide: Int, tall: Int) { val k = take; val c = camera; val m = now; if (k == null || c == null || m == null) { p.clear(); return }; val over = head; val under = foot; val y: Float; val up: Float; val z: Float; val sx: Float; val sy: Float; synchronized(this) { y = yaw; up = tilt; z = zoom; sx = dx * z; sy = dy * z }
        c.look(y, (k.above(c) + up).coerceIn(1f, 72f), z * .95f, w / (h * (1 - over - under).coerceAtLeast(.2f)), sx, sy); p.show(k, m, c, Frame(w, h, dress, fade * fade * dip, air, over, under, glow = glow), wide, tall) }
}
/** How near to the finger a point of the skin has to be, as a share of half the height of the picture. */
private const val REACH = .028f
/** From how close on it does not turn by itself. */
private const val NEAR = 1.3f
/** How far above the floor the camera looks from. */
private fun Take.above(c: Camera) = if (move.high == 9f) c.high else move.high

/**
 * How many dots a picture may have on this phone. It is told how long after the one before every frame came and, now and then, how long the phone needed to draw one.
 * When they come too late because drawing takes so long, there are fewer dots, and more again when there is time to spare.
 */
internal class Pace { var dots = MOST; private set; private var gap = .016f; private var cost = 0f; private var n = 0
    /** Whether to take the time of this frame. */
    val probe get() = n % 15 == 5
    fun took(seconds: Float) { cost = if (cost == 0f) seconds else cost + (seconds - cost) * .35f }
    /** The next frame came [dt] seconds after the last one, or 0 for the first. Says whether the number of dots is another one from now on. */
    fun frame(dt: Float): Boolean { if (dt <= 0f || dt > .25f) { n = 0; gap = .016f; return false }; gap += (dt - gap) * .05f; n++
        dots = if (n > 90 && gap > .024f && cost > SLOW && dots > LEAST) (dots * STEP).coerceAtLeast(LEAST) else if (n > 600 && cost > 0f && cost < SLOW * STEP && dots < MOST) (dots / STEP).coerceAtMost(MOST) else return false; n = 0; gap = .016f; cost = 0f; return true }
    companion object { const val MOST = 1_200_000f; const val LEAST = 260_000f; const val STEP = .6f; /** Seconds for a picture that are too many. One step up can never cost more than this, so it does not go up and down. */ const val SLOW = .011f }
}

/** Draws every figure in the app. It works on a thread of its own, so a list stays smooth while its pictures come in. */
object Studio {
    /** This phone cannot do it: the flat figures are shown instead. */
    var broken by mutableStateOf(false); private set
    private lateinit var app: Context
    private val hand by lazy { Handler(HandlerThread("figure", Process.THREAD_PRIORITY_DISPLAY).apply { start() }.looper) }
    private val main by lazy { Handler(Looper.getMainLooper()) }
    fun begin(c: Context) { if (!::app.isInitialized) app = c.applicationContext }

    // ── only the drawing thread ───────────────────────────────────────────────────────────────────────
    private class Screen(val scene: Scene, val from: SurfaceTexture, /** How large its window is. */ var wide: Int, var tall: Int) { var to: EGLSurface = EGL_NO_SURFACE; /** How many dots are drawn for it. */ var w = 1; var h = 1; var seen = true; /** Frames to draw even when nothing moves: a phone may need one or two of them to get to a new size. */ var fresh = 3; var drawn = 0
        /** Draws no more than [most] dots and stretches them. The window itself always has the size Android gives it: Android sets that again whenever the app comes back. */
        fun fit(most: Float) { val k = sqrt(most / (wide * tall.toFloat())).coerceAtMost(1f); w = (wide * k).roundToInt().coerceAtLeast(1); h = (tall * k).roundToInt().coerceAtLeast(1); fresh = 3; drawn = 0 } }
    private val pace = Pace()
    private val screens = ArrayList<Screen>(); private var display = EGL_NO_DISPLAY; private var context = EGL_NO_CONTEXT; private var idle = EGL_NO_SURFACE; private lateinit var config: EGLConfig; private var painter: Painter? = null; private var ticking = false; private var last = 0L; private var trouble = 0
    private val bodies = arrayOfNulls<Body>(2); private val takes = object : LinkedHashMap<Cast, Take>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<Cast, Take>) = size > 16 }
    private fun body(woman: Boolean): Body { val i = if (woman) 1 else 0; return bodies[i] ?: Body(app.assets.open(if (woman) "woman.bin" else "man.bin").use { it.readBytes() }, woman).also { bodies[i] = it } }
    /** Works out a move. A view that shows it and a picture of it must not share one, because both move it. Dance steps go at the calm speed they are learned at. */
    private fun take(c: Cast) = Take(body(c.woman), c.move).also { if (c.move.dance) it.beat = Lead.beat(c.move.id) }

    private fun start(): Painter { painter?.let { return it }; val v = IntArray(2); display = eglGetDisplay(EGL_DEFAULT_DISPLAY); check(eglInitialize(display, v, 0, v, 1)) { "no display" }
        val l = arrayOfNulls<EGLConfig>(64); val n = IntArray(1); check(eglChooseConfig(display, intArrayOf(EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL_SURFACE_TYPE, EGL_WINDOW_BIT or EGL_PBUFFER_BIT, EGL_NONE), 0, l, 0, 64, n, 0) && n[0] > 0) { "no config" }
        // The picture is copied onto the window, so the window has to store its colours the same way.
        fun of(c: EGLConfig, what: Int) = IntArray(1).also { eglGetConfigAttrib(display, c, what, it, 0) }[0]
            config = l.filterNotNull().firstOrNull { c -> intArrayOf(EGL_RED_SIZE, EGL_GREEN_SIZE, EGL_BLUE_SIZE, EGL_ALPHA_SIZE).all { of(c, it) == 8 } && of(c, EGL_SAMPLES) == 0 } ?: l[0]!!
        context = eglCreateContext(display, config, EGL_NO_CONTEXT, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE), 0); check(context != EGL_NO_CONTEXT) { "no context" }; idle = eglCreatePbufferSurface(display, config, intArrayOf(EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE), 0); check(eglMakeCurrent(display, idle, idle, context)) { "not current" }
        return Painter().also { painter = it } }
    /** Gives everything up. The next picture starts anew. */
    private fun end() { painter = null; if (display != EGL_NO_DISPLAY) { eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT); for (s in screens) { if (s.to != EGL_NO_SURFACE) eglDestroySurface(display, s.to); s.to = EGL_NO_SURFACE }; if (idle != EGL_NO_SURFACE) eglDestroySurface(display, idle); if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context) }; idle = EGL_NO_SURFACE; context = EGL_NO_CONTEXT }
    /** Something went wrong. It gets two more tries before the flat figures take over for good. */
    private fun fail(e: Throwable) { Log.w("figure", e); runCatching { end() }; if (++trouble > 2) broken = true }

    private fun frame(at: Long) { ticking = false; if (broken) return; if (last != 0L && at - last < 9_500_000L) { tick(); return }; val gap = if (last == 0L) 0f else (at - last) / 1e9f; val dt = gap.coerceIn(0f, .05f); last = at; var more = false; if (pace.frame(gap)) for (s in screens) s.fit(pace.dots); val probe = pace.probe; var spent = 0L
        for (s in screens.toList()) if (s.seen && s.scene.awake) try { val p = start(); if (s.to == EGL_NO_SURFACE) { s.fit(pace.dots); s.to = eglCreateWindowSurface(display, config, s.from, intArrayOf(EGL_NONE), 0) ?: EGL_NO_SURFACE; check(s.to != EGL_NO_SURFACE) { "no surface" } }
            if (s.scene.step(dt, at, ::take) || s.fresh > 0) { more = true; check(eglMakeCurrent(display, s.to, s.to, context)) { "surface lost" }; if (probe) { p.finish(); spent -= System.nanoTime() }; s.scene.draw(p, s.w, s.h, actual(s, EGL_WIDTH, s.wide), actual(s, EGL_HEIGHT, s.tall)); if (probe) { p.finish(); spent += System.nanoTime() }; if (s.drawn < 3) { s.drawn++; p.check() }; check(eglSwapBuffers(display, s.to)) { "swap ${eglGetError()}" }; if (s.fresh > 0) s.fresh--; trouble = 0; if (!s.scene.shown) s.scene.shown = true } } catch (e: Exception) { fail(e); more = true }
        if (spent > 0) pace.took(spent / 1e9f); if (more) tick() else last = 0L }
    /** How big the window of [s] really is. Right after a new size was asked for it can still have the old one. */
    private fun actual(s: Screen, what: Int, want: Int) = if (s.fresh > 1 && eglQuerySurface(display, s.to, what, sized, 0) && sized[0] > 0) sized[0] else want
    private val sized = IntArray(1)
    private fun tick() { if (!ticking) { ticking = true; Choreographer.getInstance().postFrameCallback(::frame) } }

    // ── for the views ─────────────────────────────────────────────────────────────────────────────────
    fun wake() { if (!broken) hand.post { if (screens.any { it.seen }) tick() } }
    /** Finds out which muscle of [s] somebody touched. */
    internal fun touch(s: Scene, x: Float, y: Float, then: (Muscle?) -> Unit) { hand.post { val m = try { screens.firstOrNull { it.scene === s }?.let { s.at(x, y, it.wide / it.tall.toFloat()) } } catch (e: Exception) { null }; main.post { then(m) } } }
    internal fun open(s: Scene, t: SurfaceTexture, w: Int, h: Int) { hand.post { screens.add(Screen(s, t, w, h)); tick() } }
    internal fun size(t: SurfaceTexture, w: Int, h: Int) { hand.post { screens.firstOrNull { it.from === t }?.let { it.wide = w; it.tall = h; it.fit(pace.dots); tick() } } }
    internal fun seen(t: SurfaceTexture, on: Boolean) { hand.post { screens.firstOrNull { it.from === t }?.let { it.seen = on; it.fresh = 3; if (on) tick() } } }
    /** The view is gone; what it drew on is given back once nothing is drawn on it any more. */
    internal fun close(t: SurfaceTexture) { hand.post { screens.firstOrNull { it.from === t }?.let { s -> screens.remove(s); if (s.to != EGL_NO_SURFACE) { eglMakeCurrent(display, idle, idle, context); eglDestroySurface(display, s.to) } }; t.release() } }

    // ── pictures that stand still ─────────────────────────────────────────────────────────────────────
    /** A picture somebody waits for. [yaw] is null for the side the move is seen best from. */
    class Shot(val cast: Cast, val w: Int, val h: Int, val accent: Int, val yaw: Float? = null, val glow: FloatArray? = null, /** The pose, or -1 for the one that says best what this is. */ val pose: Int = -1, val key: String = "${cast.move.id}|${cast.woman}|$w|$h|$accent|$yaw|$pose|${glow?.contentHashCode()}")
    private val kept = object : LruCache<String, Bitmap>(40 * 1024 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount }
    private val waiting = ArrayList<Pair<Shot, (Bitmap) -> Unit>>()
    fun kept(s: Shot): Bitmap? = kept[s.key]
    /** Asks for a picture. The last one asked for comes first, because that is what is on screen now. Gives what takes the request back. */
    fun ask(s: Shot, done: (Bitmap) -> Unit): () -> Unit { val x = s to done; synchronized(waiting) { waiting.add(x) }; hand.post(::shoot); return { synchronized(waiting) { waiting.remove(x) } } }
    private fun shoot() { val (s, done) = synchronized(waiting) { waiting.removeLastOrNull() } ?: return; if (broken) return
        try { val b = kept[s.key] ?: run { val p = start(); val k = takes.getOrPut(s.cast) { take(s.cast) }; val m = if (s.pose < 0) k.still else k.pose(s.pose); val c = Camera(if (s.pose < 0) k.hull(m) else k.hull, true); c.look(s.yaw ?: k.move.cam, k.above(c), .93f, s.w / s.h.toFloat()); eglMakeCurrent(display, idle, idle, context); p.still(k, m, c, Frame(s.w, s.h, Dress(false, s.accent), flip = true, floor = s.glow == null, glow = s.glow)).also { p.check(); it.prepareToDraw(); kept.put(s.key, it); trouble = 0 } }; done(b) }
        catch (e: Exception) { fail(e); if (!broken) { synchronized(waiting) { waiting.add(0, s to done) }; hand.post(::shoot) } } }
}
