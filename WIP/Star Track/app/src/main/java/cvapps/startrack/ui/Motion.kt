package cvapps.startrack.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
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
    /** Time is up. Strong enough to feel with the phone on the floor next to you. */
    fun ring() { if (Hub.haptics) runCatching { v.context.getSystemService(android.os.Vibrator::class.java).vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 160, 110, 160, 110, 260), -1)) } }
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
    if (key in r.done) return this
    val active = LocalActive.current.value
    val a = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        delay(min(i, 7) * 42L)
        r.done += key
        a.animateTo(1f, tween(560, easing = EaseOut))
    }
    return graphicsLayer {
        val v = a.value
        alpha = min(1f, v * 1.5f)
        translationY = (1f - v) * 30.dp.toPx()
        val s = .96f + .04f * v
        scaleX = s; scaleY = s
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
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

/** 0 to 1 and back, for ever: a flame that flickers, a dot that breathes. Read it while drawing. */
@Composable
fun rememberFlicker(ms: Int = 650): State<Float> = androidx.compose.animation.core.rememberInfiniteTransition(label = "flicker")
    .animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(ms, easing = EaseOut), androidx.compose.animation.core.RepeatMode.Reverse), label = "flicker")
