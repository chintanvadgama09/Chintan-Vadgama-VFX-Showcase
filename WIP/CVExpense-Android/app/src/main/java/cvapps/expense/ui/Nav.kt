package cvapps.expense.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.data.Agg
import cvapps.expense.data.Cost
import cvapps.expense.data.Lend
import cvapps.expense.data.Loan
import cvapps.expense.data.Settings
import cvapps.expense.data.Snap
import cvapps.expense.data.Txn
import cvapps.expense.data.compute
import cvapps.expense.data.monthOf
import cvapps.expense.data.t
import cvapps.expense.data.today
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class Tab(private val key: String, val icon: String) {
    Home("overview", "home"), Ledger("ledger", "ledger"), Lending("friends", "people"), Insights("insights", "insights");
    val label get() = t("nav.$key")
}

/** What the ledger is showing. Lives here because charts, tiles and search all jump into it. */
@Stable
class LedgerView {
    var month by mutableIntStateOf(monthOf(today()))
    var day by mutableStateOf<Int?>(null)
    var type by mutableStateOf("all")
    var cat by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    fun clear() { month = monthOf(today()); day = null; type = "all"; cat = null; query = "" }
}

sealed interface Page {
    class Entry(val tx: Txn?, val income: Boolean = false, val day: Int? = null, val lend: Boolean = false, val got: Boolean = false) : Page
    /** A lending entry for someone you already have; [settle] fills in what is left to pay. */
    class Owe(val person: String, val gave: Boolean, val loan: Loan? = null, val settle: Double = 0.0) : Page
    class Who(val id: String) : Page
    class EditWho(val id: String) : Page
    class Due(val id: String) : Page
    data object Split : Page
    class Limit(val title: String, val sub: String, val value: Double, val hints: List<Pair<String, Double>>, val off: String = "", val cur: String? = null, val onSave: (Double) -> Unit) : Page
    // trips
    class TripView(val id: String) : Page
    /** Something somebody paid for on a trip. */
    class Spend(val trip: String, val cost: Cost? = null) : Page
    class Settle(val trip: String, val from: String, val to: String, val amount: Double, val cost: Cost? = null) : Page
    /** Null: a new one. */
    class EditTrip(val id: String?) : Page
    class Invite(val id: String) : Page
    class Join(val code: String = "") : Page
    /** Somebody on a trip. */
    class Member(val trip: String, val id: String) : Page
    /** What happened on a trip. */
    class Log(val id: String) : Page
    // payments that add themselves
    data object AutoPay : Page
    data object PastPays : Page
    /** Looking back on a month, or with [year] on the whole year [month] is in. */
    class Recap(val month: Int, val year: Boolean = false) : Page
    /** Everything left so far, month by month. */
    data object Balance : Page
    data object Goal : Page
    data object Search : Page
    data object Settings : Page
    data object Currency : Page
    data object CatFilter : Page
    data object Accent : Page
}

/** Something open on top of the tabs. It grows out of [from] and goes back there when closed. */
@Stable
class Overlay(val page: Page, val from: Rect?, val fromR: Dp, val fill: Color?, val icon: String?) {
    val full = page === Page.Settings || page is Page.Who || page is Page.TripView || page is Page.Log || page === Page.AutoPay || page === Page.Balance || page is Page.Recap
    val p = Animatable(0f)
    var dy by mutableFloatStateOf(0f)
    var leaving by mutableStateOf(false)
}

object Nav {
    var tab by mutableStateOf(Tab.Home); private set
    var prev = Tab.Home; private set
    val stack = mutableStateListOf<Overlay>()
    val ledger = LedgerView()
    /** Which part of Insights is showing: 0 month, 1 budget, 2 trends. */
    var part by mutableIntStateOf(0)
    /** Tapping the current tab again scrolls it to the top. */
    val again = mutableStateMapOf<Tab, Int>()
    val scroll = mutableStateMapOf<Tab, () -> Int>()
    val titles = mutableStateMapOf<Tab, String>()

    fun go(to: Tab) {
        if (to == tab) { again[to] = (again[to] ?: 0) + 1; return }
        prev = tab; tab = to
    }
    fun open(page: Page, from: Rect? = null, fromR: Dp = 18.dp, fill: Color? = null, icon: String? = null) {
        if (stack.lastOrNull()?.let { !it.leaving && it.page::class == page::class } == true) return
        stack += Overlay(page, from, fromR, fill, icon)
    }
    /** An entry opens as itself; your share of something on a trip opens the whole expense there. */
    fun openEntry(x: Txn, sn: Snap, from: Rect?) {
        if (x.trip.isEmpty()) open(Page.Entry(x), from, 14.dp) else sn.trip(x.trip)?.item(x.cost)?.let { open(Page.Spend(x.trip, it), from, 14.dp) }
    }
    fun openDay(d: Int) { ledger.clear(); ledger.month = monthOf(d); ledger.day = d; goLedger() }
    fun openMonth(m: Int, cat: String? = null, type: String = "all") { ledger.clear(); ledger.month = m; ledger.cat = cat; ledger.type = type; goLedger() }
    fun openPart(i: Int) { part = i; if (tab != Tab.Insights) go(Tab.Insights) }
    private fun goLedger() { again[Tab.Ledger] = (again[Tab.Ledger] ?: 0) + 1; if (tab != Tab.Ledger) go(Tab.Ledger) }
    fun reset() { stack.clear(); prev = Tab.Home; tab = Tab.Home; part = 0; ledger.clear() }
}

// ── data for screens ──────────────────────────────────────────
private val EMPTY by lazy { Settings.from(emptyMap()).let { Snap(emptyList(), it, "local", false, null, compute(emptyList(), it), Lend(emptyList(), today())) } }

/** The current data. A tab that is off screen keeps its last copy and catches up when it is shown again. */
@Composable
fun rememberSnap(): Snap {
    val active = LocalActive.current.value
    val held = remember { arrayOfNulls<Snap>(1) }
    if (active || held[0] == null) Hub.snap?.let { held[0] = it }
    return held[0] ?: EMPTY
}

// ── where things are on screen ────────────────────────────────
class Anchor {
    internal var c: LayoutCoordinates? = null
    val rect: Rect? get() = c?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.width > 0 && it.height > 0 }
}
@Composable fun rememberAnchor() = remember { Anchor() }
fun Modifier.anchor(a: Anchor) = onPlaced { a.c = it }

// ── the morphing sheet ────────────────────────────────────────
/** Closes the sheet this content sits in. */
val LocalClose = staticCompositionLocalOf<() -> Unit> { {} }

private class RR(val r: Rect, val c: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Rounded(RoundRect(r, CornerRadius(c)))
}

/**
 * One container for every overlay. It starts as the thing you touched (the add button, a row, your photo), grows into
 * the sheet, follows your finger when dragged, and during the system back gesture starts shrinking home again.
 */
@Composable
fun OverlayHost(o: Overlay, top: Boolean, content: @Composable () -> Unit) {
    val p = pal
    val scope = rememberCoroutineScope()
    val fm = LocalFocusManager.current
    val density = LocalDensity.current
    var h by remember { mutableFloatStateOf(0f) }
    val close = remember(o) { { if (!o.leaving) {
        o.leaving = true; fm.clearFocus(true)
        scope.launch { o.p.animateTo(0f, spring(1f, if (o.full) 300f else 360f, .004f)); Nav.stack.remove(o) }
        Unit
    } } }
    val rise = remember(o) { { o.p.value } }
    LaunchedEffect(o) { o.p.animateTo(1f, spring(.8f, 270f, .0008f)) }
    PredictiveBackHandler(top && !o.leaving) { events ->
        try { events.collect { o.p.snapTo(1f - .2f * it.progress) }; close() } catch (e: CancellationException) { scope.launch { o.p.animateTo(1f, snappy()) }; throw e }
    }

    fun target(sz: Size): Rect {
        if (o.full) return Rect(0f, 0f, sz.width, sz.height)
        val w = min(sz.width, with(density) { 600.dp.toPx() }); val l = (sz.width - w) / 2
        return Rect(l, sz.height - h + o.dy, l + w, sz.height + with(density) { 32.dp.toPx() } + o.dy)
    }
    fun start(sz: Size, to: Rect) = o.from ?: to.translate(0f, to.height - o.dy + 40f)
    fun now(sz: Size): Rect { val to = target(sz); return lerp(start(sz, to), to, o.p.value) }

    val settle: (Float) -> Unit = { v ->
        if (o.dy > with(density) { 110.dp.toPx() } || (o.dy > 0 && v > with(density) { 900.dp.toPx() })) close()
        else scope.launch { animate(o.dy, 0f, v, spring(.8f, 500f)) { x, _ -> o.dy = max(0f, x) } }
    }
    val nested = remember(o) { object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || o.dy <= 0f || available.y >= 0f) return Offset.Zero
            val d = max(-o.dy, available.y); o.dy += d; return Offset(0f, d)
        }
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || available.y <= 0f || o.full) return Offset.Zero
            o.dy += available.y; return available
        }
        override suspend fun onPreFling(available: Velocity): Velocity { if (o.dy <= 0f) return Velocity.Zero; settle(available.y); return available }
    } }

    Box(Modifier.fillMaxSize()) {
        Spacer(Modifier.fillMaxSize().drawBehind { drawRect(p.scrim, alpha = o.p.value.coerceIn(0f, 1f)) }.pointerInput(o) { detectTapGestures { close() } })
        val statusTop = WindowInsets.statusBars
        Layout({ CompositionLocalProvider(LocalClose provides close, LocalRise provides rise, content = content) }, Modifier.fillMaxSize()
            .graphicsLayer {
                val q = o.p.value.coerceIn(0f, 1f)
                val r0 = if (o.from != null) o.fromR.toPx() else 26.dp.toPx(); val r1 = if (o.full) 0f else 26.dp.toPx()
                clip = true
                shape = RR(now(size), r0 + (r1 - r0) * q + 4 * q * (1 - q) * (if (o.full) 22.dp.toPx() else 6.dp.toPx()))
            }
            .drawBehind {
                val q = o.p.value.coerceIn(0f, 1f); val face = if (o.full) p.bg else p.card
                drawRect(lerp(o.fill ?: face, face, (q * 2.6f).coerceAtMost(1f)))
                if (o.icon != null && q < .34f) {
                    val c = now(size).center; val s = 24.dp.toPx() * (1 + q)
                    rotate(q * 135f, c) { icon(o.icon, p.accentInk, s, Offset(c.x - s / 2, c.y - s / 2), 2.2f, 1f - q * 3f) }
                }
            }
            .nestedScroll(nested)
            .draggable(rememberDraggableState { d -> o.dy = max(0f, o.dy + d) }, Orientation.Vertical, enabled = !o.full, onDragStopped = { settle(it) })
            .pointerInput(Unit) { detectTapGestures { fm.clearFocus() } }
        ) { ms, c ->
            val w = if (o.full) c.maxWidth else min(c.maxWidth, 600.dp.roundToPx())
            val pl = ms.first().measure(if (o.full) Constraints.fixed(c.maxWidth, c.maxHeight) else Constraints(w, w, 0, c.maxHeight - statusTop.getTop(this) - 10.dp.roundToPx()))
            h = pl.height.toFloat()
            val sz = Size(c.maxWidth.toFloat(), c.maxHeight.toFloat())
            layout(c.maxWidth, c.maxHeight) {
                pl.placeWithLayer((c.maxWidth - w) / 2, if (o.full) 0 else c.maxHeight - pl.height) {
                    val q = o.p.value; val r = now(sz); val to = target(sz)
                    translationX = r.center.x - to.center.x
                    translationY = r.top - (to.top - o.dy)
                    val s = if (o.from == null) 1f else .9f + .1f * q.coerceAtMost(1f)
                    scaleX = s; scaleY = s
                    transformOrigin = TransformOrigin(.5f, 0f)
                    alpha = if (o.from == null) 1f else ((q - .16f) / .5f).coerceIn(0f, 1f)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            }
        }
    }
}

// ── theme, accent and language changes wipe in as a circle ────
object Wipe {
    internal var shot by mutableStateOf<ImageBitmap?>(null)
    internal var at = Offset.Zero
    internal val p = Animatable(0f)

    fun run(v: View, from: Offset?, change: () -> Unit) {
        val act = v.context.activity()
        val root = v.rootView
        if (act == null || shot != null || root.width == 0) { change(); return }
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        at = from ?: Offset(root.width / 2f, root.height / 2f)
        runCatching {
            PixelCopy.request(act.window, bmp, { r -> if (r == PixelCopy.SUCCESS) shot = bmp.asImageBitmap().also { it.prepareToDraw() }; change() }, Handler(Looper.getMainLooper()))
        }.onFailure { change() }
    }
}

@Composable
fun WipeHost() {
    val s = Wipe.shot ?: return
    val path = remember { Path() }
    LaunchedEffect(s) {
        Wipe.p.snapTo(0f)
        repeat(3) { withFrameNanos { } } // let the new look settle underneath first
        Wipe.p.animateTo(1f, tween(620, easing = CubicBezierEasing(.5f, 0f, .25f, 1f)))
        Wipe.shot = null
    }
    Spacer(Modifier.fillMaxSize().drawBehind {
        val a = Wipe.at
        val r = hypot(max(a.x, size.width - a.x), max(a.y, size.height - a.y)) * Wipe.p.value
        path.rewind(); path.addOval(Rect(a, r))
        clipPath(path, ClipOp.Difference) { drawImage(s) }
    }.pointerInput(Unit) { detectTapGestures { } })
}

tailrec fun Context.activity(): Activity? = this as? Activity ?: (this as? ContextWrapper)?.baseContext?.activity()
