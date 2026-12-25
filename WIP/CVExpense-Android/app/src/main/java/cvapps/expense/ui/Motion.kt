package cvapps.expense.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min

// Rule for every animation in the app: the moving value is read while drawing or placing, never while composing.
// A frame then costs a redraw of one layer, which is what keeps 120 Hz phones at 120 Hz.

val EaseOut = CubicBezierEasing(.2f, .8f, .2f, 1f)
val EaseOdo = CubicBezierEasing(.16f, 1f, .3f, 1f)
fun <T> snappy() = spring<T>(dampingRatio = .82f, stiffness = 480f)
fun <T> bouncy() = spring<T>(dampingRatio = .58f, stiffness = 420f)
fun <T> sheetSpring() = spring<T>(dampingRatio = .88f, stiffness = 340f)

// ── touch feedback ────────────────────────────────────────────
class Buzz(private val v: View) {
    private fun go(c: Int) { if (Hub.haptics) v.performHapticFeedback(c) }
    /** Passing over a bar, a day, a tab. */
    fun tick() = go(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
    fun key() = go(HapticFeedbackConstants.KEYBOARD_TAP)
    /** A swipe is far enough to act on release. */
    fun armed() = go(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.CONTEXT_CLICK)
    fun confirm() = go(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK)
    fun reject() = go(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
}
@Composable fun rememberBuzz(): Buzz { val v = LocalView.current; return remember(v) { Buzz(v) } }

// ── press: everything tappable sinks a little, then springs back ──
class PressScale(private val to: Float) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, to)
    override fun equals(other: Any?) = other is PressScale && other.to == to
    override fun hashCode() = to.hashCode()

    private class Node(private val src: InteractionSource, private val to: Float) : Modifier.Node(), DrawModifierNode {
        private val p = Animatable(0f)
        override fun onAttach() {
            coroutineScope.launch {
                src.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press -> launch { p.animateTo(1f, spring(.9f, 1500f)) }
                        is PressInteraction.Release, is PressInteraction.Cancel -> launch {
                            if (p.value < .7f) p.animateTo(.8f, tween(50)) // a quick tap still shows
                            p.animateTo(0f, spring(.48f, 520f))
                        }
                    }
                }
            }
        }
        override fun ContentDrawScope.draw() {
            val s = 1f - (1f - to) * p.value
            if (s == 1f) drawContent() else scale(s) { this@draw.drawContent() }
        }
    }
}
private val Press = PressScale(.965f)
private val PressDeep = PressScale(.9f)

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tap(label: String? = null, deep: Boolean = false, enabled: Boolean = true, role: Role = Role.Button, onLong: (() -> Unit)? = null, onClick: () -> Unit) =
    combinedClickable(interactionSource = null, indication = if (deep) PressDeep else Press, enabled = enabled, onClickLabel = label, role = role, onLongClick = onLong, onClick = onClick)

// ── entrances ─────────────────────────────────────────────────
/** False while a screen is kept alive in the background; entrance animations wait for it. */
val LocalActive = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }

/** Remembers which cards have already made their entrance, so scrolling back never replays it. */
class Reveals { val done = HashSet<Any>() }
val LocalReveals = staticCompositionLocalOf { Reveals() }

@Composable
fun Modifier.reveal(key: Any, i: Int = 0): Modifier {
    val r = LocalReveals.current
    val active = LocalActive.current.value
    val a = remember { Animatable(if (key in r.done) 1f else 0f) }
    LaunchedEffect(active) { if (active && a.value < 1f) { delay(min(i, 6) * 42L); a.animateTo(1f, spring(.82f, 190f, .001f)); r.done += key } }
    return entrance { a.value }
}
private fun Modifier.entrance(v: () -> Float) = graphicsLayer {
    val q = v()
    alpha = min(1f, q * 1.5f).coerceAtLeast(0f)
    translationY = (1f - q) * 34.dp.toPx()
    val s = .95f + .05f * q
    scaleX = s; scaleY = s
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/**
 * A card that waits until it scrolls into view, then makes its entrance. Everything inside (charts, counters, bars)
 * waits with it, because [LocalActive] stays false until then: nothing plays where nobody is looking.
 */
@Composable
fun Seen(key: Any, i: Int = 0, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val r = LocalReveals.current; val active = LocalActive.current
    var seen by remember { mutableStateOf(key in r.done) }
    val a = remember { Animatable(if (seen) 1f else 0f) }
    val born = remember { android.os.SystemClock.uptimeMillis() }
    LaunchedEffect(seen, active.value) {
        if (!seen || !active.value || a.value >= 1f) return@LaunchedEffect
        if (android.os.SystemClock.uptimeMillis() - born < 500) delay(min(i, 6) * 42L) // the first screenful comes in one after another
        a.animateTo(1f, spring(.8f, 190f, .001f)); r.done += key
    }
    val on = remember { derivedStateOf { active.value && seen } }
    Box(modifier.then(if (seen) Modifier else Modifier.onGloballyPositioned { c -> if (active.value && c.isAttached && c.positionInRoot().y < c.findRootCoordinates().size.height * .93f) seen = true }).entrance { a.value }) {
        CompositionLocalProvider(LocalActive provides on, content = content)
    }
}

/** How far the sheet around this content has opened, 0–1. */
val LocalRise = staticCompositionLocalOf<() -> Float> { { 1f } }
/** Rows of a sheet arrive one after another, tied to the sheet itself: drag it back and they go back too. */
@Composable
fun Modifier.rise(i: Int): Modifier {
    val p = LocalRise.current
    return graphicsLayer {
        val x = ((p() - .3f - i * .045f) / .42f).coerceIn(0f, 1f); val q = 1f - (1f - x) * (1f - x) * (1f - x)
        translationY = (1f - q) * 30.dp.toPx(); alpha = q
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/** A short sideways shake each time [n] goes up. */
@Composable
fun rememberShake(n: Int): Animatable<Float, *> {
    val a = remember { Animatable(0f) }
    LaunchedEffect(n) { if (n > 0) { a.snapTo(0f); a.animateTo(0f, keyframes { durationMillis = 330; -11f at 45; 10f at 105; -7f at 165; 5f at 225; -2f at 280 }) } }
    return a
}

/** Confetti for a debt that is finally gone. Every piece follows its own thrown arc, worked out from one clock. */
@Composable
fun PartyHost() {
    val n = Hub.party; val first = remember { n }
    if (n == first) return
    val p = pal; val clock = remember { Animatable(1f) }
    val bits = remember(n) { val r = java.util.Random(n * 31L); List(72) { FloatArray(7) { r.nextFloat() } } }
    LaunchedEffect(n) { delay(160); clock.snapTo(0f); clock.animateTo(1f, tween(2100, easing = LinearEasing)) }
    val cols = listOf(p.accent, p.ok, p.text, p.warnF, p.accentTip)
    Spacer(Modifier.fillMaxSize().drawBehind {
        val s = clock.value; if (s >= 1f) return@drawBehind
        val t = s * 2.1f; val g = 1150.dp.toPx()
        bits.forEachIndexed { i, b ->
            val side = if (i % 2 == 0) -1f else 1f // two fountains, one from each lower corner
            val x0 = if (side < 0) size.width * .08f else size.width * .92f; val y0 = size.height * .74f
            val x = x0 - side * (70 + 330 * b[0]).dp.toPx() * t * (1f - .22f * t); val y = y0 - (560 + 520 * b[1]).dp.toPx() * t + g * t * t / 2
            val w = (5 + 6 * b[2]).dp.toPx(); val h = w * (.5f + .9f * b[3]); val spin = (b[4] - .5f) * 1400f * t
            rotate(spin, Offset(x, y)) {
                val flat = kotlin.math.abs(kotlin.math.cos(t * (5 + 6 * b[5]))) // tumbling
                drawRoundRect(cols[i % cols.size], Offset(x - w / 2, y - h * flat / 2), Size(w, h * flat), CornerRadius(2.dp.toPx()), alpha = ((1f - s) * 3.2f).coerceAtMost(1f))
            }
        }
    })
}

/** 0 → 1 once, when the screen is first shown. Charts grow with it. */
@Composable
fun rememberEnter(key: Any? = Unit, ms: Int = 900, wait: Int = 0): Animatable<Float, *> {
    val active = LocalActive.current.value
    val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key, active) { if (active && a.value < 1f) { delay(wait.toLong()); a.animateTo(1f, tween(ms, easing = EaseOdo)) } }
    return a
}

/** Staggered progress for item [i] of [n] out of one shared 0–1 value, with a small overshoot. */
fun stagger(p: Float, i: Int, n: Int, spread: Float = .55f): Float {
    val x = (p * (1 + spread) - spread * i / n.coerceAtLeast(1)).coerceIn(0f, 1f)
    val c = 1.25f; val y = x - 1
    return 1 + (c + 1) * y * y * y + c * y * y
}

fun Offset.dist(o: Offset) = (this - o).getDistance()
