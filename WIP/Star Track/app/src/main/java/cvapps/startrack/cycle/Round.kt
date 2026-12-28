package cvapps.startrack.cycle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import cvapps.startrack.ui.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Degrees left open at the top, where one cycle ends and the next begins. */
private const val OPEN = 18f
/** Pearls at least this far from the edge, so that a swollen one still fits. */
private fun Density.radius(w: Float) = w / 2 - 21.dp.toPx()

/**
 * The cycle as a ring of days, one pearl each. Drag round it to look at any day: the pearls swell under the finger, and every day clicks.
 * The star is today, the same one that flies along the calories on the Home tab. Behind the pearls lie the days of the period and the fertile ones.
 */
@Composable
internal fun CycleRing(s: Story, at: Int, adult: Boolean, m: Modifier = Modifier, onAt: (Int) -> Unit, content: @Composable () -> Unit) {
    val p = pal; val h = hue; val buzz = rememberBuzz(); val tm = rememberTextMeasurer(); val start = s.start ?: return; val today = s.now - start
    val n = max(today + 1, (s.due ?: (start + 28)) - start).coerceIn(15, 120); val due = (s.due ?: (start + n)) - start
    val marks = remember(s) { List(n) { s.mark(start + it) } }; val parts = remember(s) { List(n) { s.phase(start + it) } }
    val enter = rememberEnter("cycle", 1300); val pos = remember(start) { Animatable((at - start).toFloat()) }; var held by remember { mutableStateOf(false) }; val set by rememberUpdatedState(onAt); val now by rememberUpdatedState(at)
    LaunchedEffect(at, start) { pos.animateTo((at - start).toFloat(), spring(.72f, 420f)) }
    val lift = animateFloatAsState(if (held) 1f else if (at != s.now) .72f else 0f, spring(.7f, 300f), label = "lift"); val words = centre(s, at, adult)
    Box(m.aspectRatio(1f).semantics { contentDescription = "${words.top}: ${words.big}, ${words.sub}. ${words.foot}" }.pointerInput(n, start) { awaitEachGesture {
        val d = awaitFirstDown(); val c = Offset(size.width / 2f, size.height / 2f); val r = (d.position - c).getDistance(); if (abs(r - radius(size.width.toFloat())) > 27.dp.toPx()) return@awaitEachGesture
        fun pick(o: Offset) { val a = ((atan2(o.y - c.y, o.x - c.x) * 180f / PI.toFloat() + 90f - OPEN / 2) + 360f) % 360f; val i = if (a > 360f - OPEN / 2) 0 else (a / (360f - OPEN) * n).toInt().coerceIn(0, n - 1); if (start + i != now) { buzz.tick(); set(start + i) } }
        d.consume(); held = true; pick(d.position); while (true) { val x = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; x.consume(); if (!x.pressed) break; pick(x.position) }; held = false } }.drawWithCache {
        val r = radius(size.width); val c = Offset(size.width / 2, size.height / 2); val step = (360f - OPEN) / n; fun deg(i: Float) = -90f + OPEN / 2 + step * (i + .5f)
        val base = min(2 * PI.toFloat() * r * step / 360f * .37f, 8.6f.dp.toPx()); val box = Offset(c.x - r, c.y - r); val full = Size(2 * r, 2 * r); val band = Stroke(base * 2 + 9.dp.toPx(), cap = StrokeCap.Round)
        // Stretches of days that belong together, for the bands behind the pearls.
        fun runs(f: (Mark) -> Boolean): List<IntRange> { val out = ArrayList<IntRange>(); var a = -1; for (i in 0..n) if (i < n && f(marks[i])) { if (a < 0) a = i } else if (a >= 0) { out += a until i; a = -1 }; return out }
        val bleeds = runs { it.period || it.expected }; val eggs = if (adult) runs { it.fertile } else emptyList()
        val signs = (7..n step if (n > 60) 14 else 7).map { it to tm.measure("$it", style(11, 550, p.ink3)) }
        onDrawBehind { val e = enter.value; val x = pos.value; val up = lift.value; val part = (e * 1.25f).coerceAtMost(1f)
            for ((l, t) in listOf(bleeds to h.period, eggs to h.egg)) for (z in l) { val a = deg(z.first.toFloat()); val b = deg(min(z.last.toFloat(), n * part)); if (b >= a) drawArc(t.soft, a, max(b - a, .1f), false, box, full, style = band) }
            for ((d, t) in signs) { val o = round(c, r - base - 17.dp.toPx(), deg(d - 1f)); drawText(t, topLeft = Offset(o.x - t.size.width / 2f, o.y - t.size.height / 2f), alpha = part) }
            for (i in 0 until n) { val g = stagger(e, i, n, .5f).coerceIn(0f, 1.15f); if (g <= .01f) continue; val far = abs(i - x); val swell = 1f + up * .78f * exp(-(far / 1.25f) * (far / 1.25f)); val o = round(c, r, deg(i.toFloat())); val mk = marks[i]
                val late = i >= due && !mk.period; val t = if (mk.period || mk.expected) h.period else if (parts[i] == null) null else h.of(parts[i]); val gone = i <= today; val q = base * swell * g
                if (late) drawCircle(p.ink3, q * .78f, o, style = Stroke(1.8f.dp.toPx()))
                else if (gone) drawCircle(t?.c ?: p.ink3, q, o) else { drawCircle(p.card, q * .86f, o); drawCircle(t?.c ?: p.ink3, q * .86f, o, alpha = .42f) }
                // The day of the egg has a ring of its own: closed when it was seen, thin when it is only counted.
                if (mk.ovulation) drawCircle(h.egg.c, q + 3.6f.dp.toPx(), o, style = Stroke((if (mk.sure) 2.6f else 1.3f).dp.toPx())) }
            // The star flies to today when the page opens. After more days than the ring has it waits on the last pearl.
            run { val i = today.coerceIn(0, n - 1); val o = round(c, r, deg(i * ((e - .15f) / .85f).coerceIn(0f, 1f))); val t = marks[i].let { if (it.period || it.expected && s.on != null) h.period else parts[i]?.let { x -> h.of(x) } }; val k = base.coerceAtLeast(6.dp.toPx()); drawCircle(p.card, k + 6.5f.dp.toPx(), o); drawCircle(t?.c ?: p.ink, k + 4.dp.toPx(), o); starShape(t?.ink ?: p.bg, o, (k + 4.dp.toPx()) * 2.1f) }
            if (up > .02f && (at != s.now || held)) { val o = round(c, r, deg(x)); drawCircle(p.ink, base * 1.78f + 3.5f.dp.toPx(), o, alpha = up.coerceIn(0f, 1f), style = Stroke(2.dp.toPx())) } } }, Alignment.Center) { content() }
}
