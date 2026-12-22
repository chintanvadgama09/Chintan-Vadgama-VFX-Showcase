package cvapps.startrack.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Bmi
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The orbit: a 270 degree flight path with the star flying along it as you eat.
 * Past the goal it goes round a second time in coral, so "over" is something you see, not something you read.
 */
@Composable
fun Orbit(v: Float, m: Modifier = Modifier, thick: Dp = 13.dp, color: Color = pal.accent, over: Color = pal.warn, content: @Composable BoxScope.() -> Unit) {
    val p = pal; val a = remember { Animatable(0f) }; val active = LocalActive.current.value
    LaunchedEffect(v, active) { if (active) a.animateTo(v.coerceIn(0f, 1.9f), spring(.78f, 55f, .0005f)) }
    Box(m.drawBehind {
        val t = thick.toPx(); val r = (size.minDimension - t * 1.5f) / 2; val c = Offset(size.width / 2, size.height / 2 + r * .08f); val box = Offset(c.x - r, c.y - r); val s = Size(2 * r, 2 * r); val x = a.value
        // ticks inside the path, one per 10%
        for (i in 0..30) { val g = (135 + 9 * i) * PI.toFloat() / 180; val big = i % 3 == 0; val q0 = r - t * .95f; val q1 = q0 - (if (big) 7 else 4) * density; val lit = i / 30f <= x
            drawLine(if (lit) p.ink2 else p.line, Offset(c.x + q0 * cos(g), c.y + q0 * sin(g)), Offset(c.x + q1 * cos(g), c.y + q1 * sin(g)), 1.6f * density, StrokeCap.Round) }
        drawArc(p.sunk, 135f, 270f, false, box, s, style = Stroke(t, cap = StrokeCap.Round))
        if (x > .003f) drawArc(color, 135f, 270f * min(1f, x), false, box, s, style = Stroke(t, cap = StrokeCap.Round))
        if (x > 1f) drawArc(over, 135f, 270f * min(1f, x - 1f), false, box, s, style = Stroke(t, cap = StrokeCap.Round))
        val g = (135 + 270 * (if (x > 1f) x - 1f else x)) * PI.toFloat() / 180; val at = Offset(c.x + r * cos(g), c.y + r * sin(g))
        drawCircle(p.card, t * .98f, at); drawCircle(if (x > 1f) over else color, t * .8f, at); starShape(if (x > 1f) Color.White else if (color == p.accent) p.accentInk else p.goodInk, at, t * 1.75f)
    }, Alignment.Center, content = content)
}

@Composable
fun Ring(v: Float, size: Dp, color: Color, m: Modifier = Modifier, thick: Dp = 3.dp, content: @Composable BoxScope.() -> Unit = {}) { val p = pal; val a by animateFloatAsState(if (LocalActive.current.value) v.coerceIn(0f, 1f) else 0f, tween(800, easing = EaseOdo), label = "ring")
    Box(m.size(size).drawBehind { val t = thick.toPx(); val s = Size(this.size.width - t, this.size.height - t); drawArc(p.line, 0f, 360f, false, Offset(t / 2, t / 2), s, style = Stroke(t)); if (a > .005f) drawArc(color, -90f, 360 * a, false, Offset(t / 2, t / 2), s, style = Stroke(t, cap = StrokeCap.Round)) }, Alignment.Center, content = content) }

/** Seven days you can swipe back through. The ring round each date is how much of the calorie goal was eaten. */
@Composable
fun WeekStrip(m: Modifier = Modifier) {
    val now = Hub.now; val monday = now - (now.date().dayOfWeek.value - 1); val weeks = 104
    fun page(d: Int) = weeks - 1 - (monday - (d - (d.date().dayOfWeek.value - 1))) / 7
    val st = rememberPagerState(page(Hub.day).coerceIn(0, weeks - 1)) { weeks }; val buzz = rememberBuzz(); val p = pal
    LaunchedEffect(Hub.day) { val q = page(Hub.day).coerceIn(0, weeks - 1); if (q != st.currentPage && !st.isScrollInProgress) st.animateScrollToPage(q) }
    HorizontalPager(st, m.fillMaxWidth(), beyondViewportPageCount = 0) { w ->
        val first = monday - (weeks - 1 - w) * 7
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), Arrangement.SpaceBetween) {
            for (i in 0..6) { val d = first + i; val on = d == Hub.day; val later = d > now; val v = Hub.progress(d); val fill by animateFloatAsState(if (on) 1f else 0f, spring(.7f, 500f), label = "day")
                Column(Modifier.weight(1f).tap(d.date().toString(), deep = true, enabled = !later) { if (!on) { buzz.tick(); Hub.day = d } }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    T("MTWTFSS"[i].toString(), 12, 600, if (d == now) p.accentText else p.ink3)
                    Box(Modifier.padding(top = 6.dp).size(40.dp).drawBehind {
                        val t = 3.dp.toPx(); val c = center; val r = (size.minDimension - t) / 2
                        if (!later) drawCircle(p.card, r - t); if (fill > 0) drawCircle(p.accent, (r + t / 2) * (.6f + .4f * fill), alpha = fill)
                        if (!on && v > .01f) drawArc(if (v > 1.08f) p.warn else p.accent, -90f, 360 * v.coerceAtMost(1f), false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(t, cap = StrokeCap.Round)) }, Alignment.Center) {
                        T(d.date().dayOfMonth.toString(), 15, if (on || d == now) 700 else 550, if (on) p.accentInk else if (later) p.ink3 else p.ink) }
                } } } }
}

/** Where a BMI falls, with the healthy band for Asian Indians marked. */
@Composable
fun BmiScale(b: Float, m: Modifier = Modifier) { val p = pal; val lo = 15f; val hi = 32f; val x by animateFloatAsState(if (LocalActive.current.value) ((b - lo) / (hi - lo)).coerceIn(.02f, .98f) else .02f, spring(.7f, 70f), label = "bmi")
    Spacer(m.fillMaxWidth().height(20.dp).semantics { contentDescription = "BMI ${f1(b)}, ${Bmi.word(b)}" }.drawBehind { val h = 8.dp.toPx(); val y = size.height / 2 - h / 2; val gap = 3.dp.toPx()
        listOf(Triple(lo, 18.5f, p.amber), Triple(18.5f, 23f, p.good), Triple(23f, 25f, p.amber), Triple(25f, hi, p.warn)).forEach { (a, z, c) -> val x0 = (a - lo) / (hi - lo) * size.width + if (a > lo) gap / 2 else 0f; val x1 = (z - lo) / (hi - lo) * size.width - if (z < hi) gap / 2 else 0f; drawRoundRect(c, Offset(x0, y), Size(x1 - x0, h), CornerRadius(h / 2)) }
        val c = Offset(x * size.width, size.height / 2); drawCircle(p.card, 10.dp.toPx(), c); drawCircle(p.ink, 6.5f.dp.toPx(), c) }) }

/** Daily bars with the goal as a dashed line. Tap or hold a bar to pick its day. */
@Composable
fun Bars(v: List<Float>, labels: List<String>, goal: Float, color: Color, limit: Boolean, picked: Int?, m: Modifier = Modifier, onPick: (Int?) -> Unit) {
    val p = pal; val tm = rememberTextMeasurer(); val grow = rememberEnter(v, 800); val buzz = rememberBuzz(); val top = max(v.maxOrNull() ?: 0f, goal * 1.15f).coerceAtLeast(1f)
    Spacer(m.fillMaxWidth().height(190.dp).pointerInput(v) { detectTapGestures { o -> val i = (o.x / (size.width / v.size.toFloat())).toInt().coerceIn(0, v.size - 1); buzz.tick(); onPick(if (picked == i) null else i) } }.drawWithCache {
        val foot = 24.dp.toPx(); val h = size.height - foot; val slot = size.width / v.size; val w = min(slot * .62f, 26.dp.toPx())
        onDrawBehind { val g = grow.value
            v.forEachIndexed { i, x -> val e = stagger(g, i, v.size, .4f); val bh = (h * x / top * e).coerceAtLeast(if (x > 0) w.coerceAtMost(8.dp.toPx()) else 0f); val cx = slot * (i + .5f); val over = limit && x > goal; val dim = picked != null && picked != i
                if (x <= 0f) drawCircle(p.line, 2.dp.toPx(), Offset(cx, h - 3.dp.toPx()))
                else drawRoundRect(if (over) p.warn else color, Offset(cx - w / 2, h - bh), Size(w, bh), CornerRadius(min(w / 2, 9.dp.toPx())), alpha = if (dim) .35f else 1f)
                if (labels[i].isNotEmpty()) { val t = tm.measure(labels[i], style(11, 550, if (picked == i) p.ink else p.ink3)); drawText(t, topLeft = Offset((cx - t.size.width / 2).coerceIn(0f, size.width - t.size.width), h + 7.dp.toPx())) } }
            if (goal > 0) { val y = h - h * goal / top; drawLine(p.ink2, Offset(0f, y), Offset(size.width, y), 1.4f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())), alpha = .7f) } }
    })
}

/** Weight over time: a smooth line that draws itself, with the target marked. */
@Composable
fun WeightLine(pts: List<Pair<Int, Float>>, goal: Float, m: Modifier = Modifier, h: Dp = 170.dp, bare: Boolean = false) {
    // A target far from the data would squash the line flat, so it is only drawn once it is near.
    val top = pts.maxOf { it.second }; val low = pts.minOf { it.second }; val target = if (goal > 0 && goal > low - maxOf(2f, top - low) && goal < top + maxOf(2f, top - low)) goal else 0f
    val p = pal; val tm = rememberTextMeasurer(); val grow = rememberEnter(pts, 1100)
    Spacer(m.fillMaxWidth().height(h).drawWithCache {
        val vs = pts.map { it.second } + if (target > 0 && !bare) listOf(target) else emptyList(); val lo = vs.min() - .3f; val hi = vs.max() + .3f; val pad = if (bare) 5.dp.toPx() else 14.dp.toPx(); val foot = if (bare) 0f else 22.dp.toPx(); val right = if (bare) 0f else 40.dp.toPx(); val hh = size.height - foot - 2 * pad
        val d0 = pts.first().first; val span = max(1, pts.last().first - d0).toFloat(); val at = pts.map { (d, k) -> Offset(pad + (size.width - right - 2 * pad) * (d - d0) / span, pad + hh * (hi - k) / (hi - lo)) }
        val line = Path().apply { at.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else { val q = at[i - 1]; val mx = (q.x + o.x) / 2; cubicTo(mx, q.y, mx, o.y, o.x, o.y) } } }
        val area = Path().apply { addPath(line); lineTo(at.last().x, size.height - foot); lineTo(at.first().x, size.height - foot); close() }
        val pm = PathMeasure().apply { setPath(line, false) }; val shade = Brush.verticalGradient(listOf(p.accent.copy(alpha = if (p.dark) .22f else .4f), p.accent.copy(alpha = 0f)), 0f, size.height - foot); val lineC = if (p.dark) p.accent else p.accentText
        onDrawBehind { val g = grow.value
            if (target > 0 && !bare) { val y = pad + hh * (hi - target) / (hi - lo); drawLine(p.ink3, Offset(0f, y), Offset(size.width - right, y), 1.4f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))); val t = tm.measure(f1(target), style(12, 600, p.ink2)); drawText(t, topLeft = Offset(size.width - t.size.width, y - t.size.height / 2)) }
            if (at.size > 1) { clipRect(right = size.width * g) { drawPath(area, shade) }; val seg = Path(); pm.getSegment(0f, pm.length * g, seg, true); drawPath(seg, lineC, style = Stroke((if (bare) 2.6f else 3f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            val tip = if (at.size > 1) pm.getPosition(pm.length * g) else at.first(); drawCircle(p.card, 7.dp.toPx(), tip); drawCircle(lineC, 4.5f.dp.toPx(), tip)
            if (!bare) listOf(pts.first().first to at.first().x, pts.last().first to at.last().x).distinct().forEachIndexed { i, (d, x) -> val t = tm.measure(d.date().format(DM), style(11, 550, p.ink3)); drawText(t, topLeft = Offset((x - t.size.width / 2f).coerceIn(0f, size.width - t.size.width), size.height - t.size.height)) } }
    })
}
val DM: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH)

/** Three months as dots. A bright dot is a logged day; coral means over the calorie goal. */
@Composable
fun DotMonths(m: Modifier = Modifier) { val p = pal; val now = LocalDate.now(); val log = Hub.log; val enter = rememberEnter(Unit, 1000)
    Row(m.fillMaxWidth(), Arrangement.spacedBy(18.dp)) { for (k in 2 downTo 0) { val month = now.withDayOfMonth(1).minusMonths(k.toLong())
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { T(month.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH), 13, 600, p.ink2)
            Spacer(Modifier.padding(top = 10.dp).fillMaxWidth().height(86.dp).drawBehind { val lead = month.dayOfWeek.value - 1; val step = size.width / 7; val row = size.height / 6
                for (d in 1..month.lengthOfMonth()) { val i = lead + d - 1; val day = month.toEpochDay().toInt() + d - 1; val c = Offset(step * (i % 7 + .5f), row * (i / 7 + .5f)); val full = !log[day].isNullOrEmpty(); val e = stagger(enter.value, i + (2 - k) * 10, 60, .5f)
                    drawCircle(if (full) (if (Hub.progress(day) > 1.08f) p.warn else p.accent) else p.line, (if (full) 4.2f else 2.4f).dp.toPx() * (if (full) e.coerceIn(0f, 1.2f) else 1f), c, alpha = if (day > Hub.now) .4f else 1f) } }) } } }
}
