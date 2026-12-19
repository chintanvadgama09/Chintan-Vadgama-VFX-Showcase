package cvapps.expense.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.expense.data.Pt
import cvapps.expense.data.axis
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Charts are single canvases. Greys carry the data, the accent carries the one thing to look at.

/** Measured labels, kept until the font or density changes. */
class Labels(private val m: (String, TextStyle) -> TextLayoutResult) {
    private val c = HashMap<Pair<String, TextStyle>, TextLayoutResult>()
    operator fun invoke(s: String, st: TextStyle): TextLayoutResult { if (c.size > 220) c.clear(); return c.getOrPut(s to st) { m(s, st) } }
}
@Composable
fun rememberLabels(): Labels {
    val tm = rememberTextMeasurer(0); val d = LocalDensity.current
    return remember(tm, d) { Labels { s, st -> tm.measure(s, st, maxLines = 1, density = d) } }
}

private fun DrawScope.grid(p: Pal, lab: Labels, ticks: List<Double>, mx: Double, left: Float, top: Float, h: Float, fmt: (Double) -> String) {
    for (v in ticks) {
        val y = top + h - (v / mx * h).toFloat()
        drawLine(p.line, Offset(left, y), Offset(size.width, y), 1.dp.toPx())
        val g = lab(fmt(v), Ty.mono)
        drawText(g, p.dim, Offset(0f, y - g.size.height / 2f))
    }
}
private fun topRound(x: Float, y: Float, w: Float, b: Float, r: Float, into: Path): Path {
    into.rewind(); val c = CornerRadius(min(r, (b - y) / 2).coerceAtLeast(0f))
    into.addRoundRect(RoundRect(x, y, x + w, b, c, c, CornerRadius.Zero, CornerRadius.Zero)); return into
}

/** Bar heights on their way from one data set to the next. */
private class Melt {
    var prev = FloatArray(0); var next = FloatArray(0)
    val prog = Animatable(1f)
    fun at(i: Int, n: Int): Float { val a = prev.getOrElse(i) { 0f }; return a + (next.getOrElse(i) { 0f } - a) * stagger(prog.value, i, n) }
}

// ── bars ──────────────────────────────────────────────────────
/**
 * Bars with one highlighted value. Drag across to scrub, tap a bar to pick it, tap the label to open it.
 * When the range changes the old shape melts into the new one instead of starting from zero.
 */
@Composable
fun BarChart(data: List<Pt>, height: Dp, label: String, fmt: (Double) -> String, fmtAxis: (Double) -> String, ticks: Int = 4, modifier: Modifier = Modifier, onOpen: ((Pt) -> Unit)? = null) {
    val p = pal; val lab = rememberLabels(); val buzz = rememberBuzz(); val scope = rememberCoroutineScope()
    val n = data.size
    // One payment (rent, a flight) can dwarf everything else. Past 2.5× the next bar, scale to the rest and draw it broken.
    val ax = remember(data, ticks) {
        val vs = data.map { it.v }.sortedDescending()
        axis(if (vs.size > 6 && vs[1] > 0 && vs[0] > vs[1] * 2.5) vs[1] * 1.3 else vs.firstOrNull() ?: 0.0, ticks)
    }
    val to = remember(data) { FloatArray(n) { i -> if (data[i].v > 0) (data[i].v / ax.max).toFloat().coerceIn(.012f, 1f) else 0f } }
    val top = remember(data) { var b = -1; var mv = 0.0; data.forEachIndexed { i, x -> if (x.v >= mv && x.v > 0) { mv = x.v; b = i } }; b }
    var sel by remember(data.map { it.key }) { mutableIntStateOf(-1) }
    val on = if (sel >= 0) sel else top

    val shape = remember { Melt() }
    val active = LocalActive.current.value
    LaunchedEffect(to, active) {
        if (!active || shape.next === to) return@LaunchedEffect
        val old = shape.next.size
        shape.prev = FloatArray(n) { i -> if (old == 0) 0f else shape.at((i * old / n).coerceAtMost(old - 1), old) }
        shape.next = to
        shape.prog.snapTo(0f); shape.prog.animateTo(1f, tween(if (old == 0) 950 else 620, easing = LinearEasing))
    }
    // marker position as a 0–1 fraction of the width, so it also glides when the number of bars changes
    val mark = remember { Animatable(.5f) }
    val show = remember { Animatable(0f) }
    LaunchedEffect(on, n, active) {
        if (!active) return@LaunchedEffect
        if (on >= 0) { val x = (on + .5f) / n; if (show.value == 0f) mark.snapTo(x); launch { show.animateTo(1f, tween(400, 250)) }; mark.animateTo(x, spring(.78f, 420f)) } else show.animateTo(0f)
    }
    val path = remember { Path() }
    val d = LocalDensity.current
    val left = with(d) { 48.dp.toPx() }
    fun idx(x: Float, w: Float) = ((x - left) / (w - left) * n).toInt().coerceIn(0, n - 1)
    val cur by rememberUpdatedState(on); val open by rememberUpdatedState(onOpen); val pts by rememberUpdatedState(data)

    Spacer(modifier.fillMaxWidth().height(height)
        .semantics { contentDescription = label + if (on >= 0) ": ${data[on].title} ${fmt(data[on].v)}" else "" }
        .pointerInput(n) {
            detectTapGestures { o ->
                val i = idx(o.x, size.width.toFloat())
                if (o.y < 40.dp.toPx() && cur >= 0 || i == cur) { if (cur >= 0) open?.invoke(pts[cur]) } else { buzz.tick(); sel = i }
            }
        }
        .pointerInput(n) {
            detectHorizontalDragGestures(onDragStart = { o -> sel = idx(o.x, size.width.toFloat()); buzz.tick() }) { c, _ ->
                c.consume(); val i = idx(c.position.x, size.width.toFloat()); if (i != sel) { sel = i; buzz.tick() }
            }
        }
        .drawBehind {
            val t0 = 44.dp.toPx(); val b = size.height - 28.dp.toPx(); val h = b - t0; val w = size.width - left
            grid(p, lab, ax.ticks, ax.max, left, t0, h, fmtAxis)
            if (n == 0) return@drawBehind
            val step = w / n; val bw = min(step * .64f, 44.dp.toPx()); val r = if (n > 12) 4.dp.toPx() else 7.dp.toPx()
            val pos = mark.value * n - .5f
            val every = if (n > 12) 5 else 1
            for (i in 0 until n) {
                val cx = left + (i + .5f) * step; val v = shape.at(i, n).coerceAtLeast(0f); val y = b - h * v
                val a = (1f - abs(pos - i)).coerceIn(0f, 1f) * show.value
                if (v > 0.001f) {
                    topRound(cx - bw / 2, y, bw, b, r, path)
                    if (a < 1f) drawPath(path, Brush.verticalGradient(listOf(p.barA, p.barB), y, b))
                    if (a > 0f) drawPath(path, Brush.verticalGradient(0f to p.accentTip, .34f to p.accent, 1f to p.accentLow, startY = y, endY = b), alpha = a)
                    if (data[i].v > ax.max) { // broken: a slanted cut near the top
                        val cy = y + h * .14f; drawLine(p.card, Offset(cx - bw, cy + bw * .28f), Offset(cx + bw, cy - bw * .28f), 3.5.dp.toPx())
                    }
                }
                if ((n - 1 - i) % every == 0) { val g = lab(data[i].label, Ty.mono); drawText(g, lerp(p.dim, p.text, a), Offset(cx - g.size.width / 2f, b + 9.dp.toPx())) }
            }
            if (on < 0 || show.value == 0f) return@drawBehind
            // marker: dashed level, glowing dot, label
            val i0 = floor(pos).toInt().coerceIn(0, n - 1); val i1 = min(i0 + 1, n - 1); val f = (pos - i0).coerceIn(0f, 1f)
            val mv = shape.at(i0, n) * (1 - f) + shape.at(i1, n) * f
            val mx = left + mark.value * w; val my = b - h * mv
            val al = show.value
            if (data[on].v <= ax.max) drawLine(p.text, Offset(left, my), Offset(size.width, my), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())), alpha = .38f * al)
            drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = .55f), Color.Transparent), Offset(mx, my), 18.dp.toPx()), 18.dp.toPx(), Offset(mx, my), al)
            drawCircle(p.card, 8.dp.toPx(), Offset(mx, my), al); drawCircle(p.text, 5.dp.toPx(), Offset(mx, my), al)
            val a1 = lab(fmt(data[on].v), Ty.smM); val a2 = lab(data[on].title, Ty.xs)
            val ch = if (onOpen != null) 14.dp.toPx() else 0f
            val pw = a1.size.width + a2.size.width + ch + 29.dp.toPx(); val ph = 28.dp.toPx()
            val px = (mx - pw / 2).coerceIn(0f, size.width - pw); val py = my - ph - 13.dp.toPx()
            rr(p.card3, ph / 2, Offset(px, py), Size(pw, ph), al)
            drawText(a1, p.text, Offset(px + 11.dp.toPx(), py + (ph - a1.size.height) / 2), al)
            drawText(a2, p.muted, Offset(px + a1.size.width + 18.dp.toPx(), py + (ph - a1.size.height) / 2 + a1.firstBaseline - a2.firstBaseline), al)
            if (ch > 0) icon("chevR", p.dim, 13.dp.toPx(), Offset(px + pw - ch - 7.dp.toPx(), py + (ph - 13.dp.toPx()) / 2), 2.2f, al)
        })
}

// ── running-total lines ───────────────────────────────────────
class Lines(val n: Int, val main: FloatArray, val ref: FloatArray?, val proj: Float?, val target: Float?, val targetLabel: String)

private fun slopes(v: FloatArray, dx: Float): FloatArray { // monotone cubic: a running total never dips below itself
    val n = v.size; val m = FloatArray(n); if (n < 2) return m
    val d = FloatArray(n - 1) { (v[it + 1] - v[it]) / dx }
    m[0] = d[0]; m[n - 1] = d[n - 2]
    for (i in 1 until n - 1) m[i] = if (d[i - 1] * d[i] <= 0) 0f else 2 * d[i - 1] * d[i] / (d[i - 1] + d[i])
    return m
}
private fun curve(v: FloatArray, dx: Float, x0: Float, into: Path) {
    into.rewind(); if (v.isEmpty()) return
    val m = slopes(v, dx); into.moveTo(x0, v[0]); val h = dx / 3
    for (i in 0 until v.size - 1) { val x = x0 + i * dx; into.cubicTo(x + h, v[i] + m[i] * h, x + dx - h, v[i + 1] - m[i + 1] * h, x + dx, v[i + 1]) }
}
private fun onCurve(v: FloatArray, dx: Float, at: Float): Float {
    val i = floor(at).toInt().coerceIn(0, v.size - 1); if (i == v.size - 1) return v[i]
    val s = (at - i).coerceIn(0f, 1f); val m = slopes(v, dx); val s2 = s * s; val s3 = s2 * s
    return (2 * s3 - 3 * s2 + 1) * v[i] + (s3 - 2 * s2 + s) * dx * m[i] + (-2 * s3 + 3 * s2) * v[i + 1] + (s3 - s2) * dx * m[i + 1]
}

@Composable
fun LineChart(d: Lines, height: Dp, label: String, mainName: String, refName: String, title: (Int) -> String, fmt: (Double) -> String, fmtAxis: (Double) -> String) {
    val p = pal; val lab = rememberLabels(); val buzz = rememberBuzz(); val scope = rememberCoroutineScope()
    val draw = rememberEnter(ms = 1300, wait = 150)
    val peak = maxOf(d.main.maxOrNull() ?: 0f, d.ref?.maxOrNull() ?: 0f, d.target ?: 0f, d.proj ?: 0f)
    val ax = remember(peak) { axis(peak.toDouble()) }
    val x = remember { Animatable(0f) }; val show = remember { Animatable(0f) }
    var sel by remember { mutableIntStateOf(-1) }
    val a = remember { Path() }; val b = remember { Path() }; val fill = remember { Path() }
    val left = with(LocalDensity.current) { 48.dp.toPx() }
    fun pick(px: Float, w: Float) {
        val i = ((px - left) / (w - left) * (d.n - 1)).roundToInt().coerceIn(0, d.n - 1)
        if (i == sel) return
        val first = sel < 0; sel = i; buzz.tick()
        scope.launch { if (first) x.snapTo(i.toFloat()); launch { show.animateTo(1f, tween(140)) }; x.animateTo(i.toFloat(), spring(.85f, 900f)) }
    }
    fun leave() { sel = -1; scope.launch { show.animateTo(0f, tween(260)) } }
    LaunchedEffect(sel) { if (sel >= 0) { kotlinx.coroutines.delay(3500); leave() } }

    Spacer(Modifier.fillMaxWidth().height(height).semantics { contentDescription = label }
        .pointerInput(d.n) { detectTapGestures { pick(it.x, size.width.toFloat()) } }
        .pointerInput(d.n) { detectHorizontalDragGestures(onDragStart = { pick(it.x, size.width.toFloat()) }) { c, _ -> c.consume(); pick(c.position.x, size.width.toFloat()) } }
        .drawBehind {
            val top = 10.dp.toPx(); val bot = size.height - 28.dp.toPx(); val h = bot - top; val w = size.width - left - 4.dp.toPx(); val dx = w / (d.n - 1).coerceAtLeast(1)
            grid(p, lab, ax.ticks, ax.max, left, top, h, fmtAxis)
            fun y(v: Float) = bot - (v / ax.max * h).toFloat()
            for (i in 0 until d.n) if (i == 0 || (i + 1) % 5 == 0) { val g = lab("${i + 1}", Ty.mono); drawText(g, if (i == sel) p.text else p.dim, Offset((left + i * dx - g.size.width / 2f).coerceIn(left, size.width - g.size.width), bot + 9.dp.toPx())) }
            if (d.target != null) {
                val ty = y(d.target)
                drawLine(p.text, Offset(left, ty), Offset(size.width, ty), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())), alpha = .5f)
                drawText(lab(d.targetLabel, Ty.xs), p.muted, Offset(left, ty - 18.dp.toPx()))
            }
            val mv = FloatArray(d.main.size) { y(d.main[it]) }; val rv = d.ref?.let { r -> FloatArray(r.size) { y(r[it]) } }
            val q = draw.value
            clipRect(left = 0f, right = left + (w + 8.dp.toPx()) * q) {
                if (rv != null) { curve(rv, dx, left, b); drawPath(b, p.grey, style = Stroke(1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                if (d.proj != null && mv.isNotEmpty()) drawLine(p.accent, Offset(left + (mv.size - 1) * dx, mv.last()), Offset(left + w, y(d.proj)), 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())))
                if (mv.size > 1) {
                    curve(mv, dx, left, a); fill.rewind(); fill.addPath(a); fill.lineTo(left + (mv.size - 1) * dx, bot); fill.lineTo(left, bot); fill.close()
                    drawPath(fill, Brush.verticalGradient(listOf(p.accent.copy(alpha = .34f), p.accent.copy(alpha = 0f)), mv.min(), bot))
                    drawPath(a, p.accent, style = Stroke(2.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            if (mv.isNotEmpty()) {
                val ex = left + (mv.size - 1) * dx; val pop = ((q * (d.n - 1) - (mv.size - 1)) / 3f + 1f).coerceIn(0f, 1f) * (if (q > .98f) 1f else q)
                drawCircle(p.accent, 9.dp.toPx() * pop, Offset(ex, mv.last()), .26f); drawCircle(p.card, 6.dp.toPx() * pop, Offset(ex, mv.last())); drawCircle(p.accent, 4.5.dp.toPx() * pop, Offset(ex, mv.last()))
            }
            // crosshair
            val s = show.value; val i = if (sel >= 0) sel else x.targetValue.roundToInt()
            if (s > 0f) {
                val cx = left + x.value * dx
                drawLine(Brush.verticalGradient(listOf(Color.Transparent, p.muted), top, top + h * .35f), Offset(cx, top), Offset(cx, bot), 1.dp.toPx(), alpha = s)
                val onMain = x.value <= mv.size - 1 + .01f
                val cy = if (onMain) onCurve(mv, dx, x.value) else rv?.let { onCurve(it, dx, min(x.value, it.size - 1f)) }
                if (cy != null) { drawCircle(p.card, 8.5.dp.toPx(), Offset(cx, cy), s); drawCircle(if (onMain) p.text else p.grey, 5.5.dp.toPx(), Offset(cx, cy), s) }
                tip(p, lab, cx, top, s, title(i), listOfNotNull(
                    d.main.getOrNull(i)?.let { Triple(p.accent, mainName, fmt(it.toDouble())) }, d.ref?.getOrNull(i)?.let { Triple(p.grey, refName, fmt(it.toDouble())) }))
            }
        })
}

private fun DrawScope.tip(p: Pal, lab: Labels, x: Float, top: Float, a: Float, title: String, rows: List<Triple<Color, String, String>>) {
    val pad = 11.dp.toPx(); val lh = 20.dp.toPx(); val g = 14.dp.toPx()
    val h1 = lab(title, Ty.smM); val rs = rows.map { Triple(it.first, lab(it.second, Ty.sm), lab(it.third, Ty.smM)) }
    val w = max(h1.size.width.toFloat(), rs.maxOfOrNull { it.second.size.width + it.third.size.width + 38.dp.toPx() } ?: 0f) + 2 * pad
    val h = pad * 2 + lh * (rs.size + 1)
    val left = if (x + g + w <= size.width) x + g else (x - g - w).coerceAtLeast(0f)
    rr(p.card3, 12.dp.toPx(), Offset(left, top), Size(w, h), a * .96f)
    drawText(h1, p.text, Offset(left + pad, top + pad), a)
    rs.forEachIndexed { i, (c, n, v) ->
        val y = top + pad + lh * (i + 1) + 1.dp.toPx()
        rr(c, 2f, Offset(left + pad, y + n.size.height / 2f - 1.dp.toPx()), Size(12.dp.toPx(), 2.dp.toPx()), a)
        drawText(n, p.muted, Offset(left + pad + 20.dp.toPx(), y), a); drawText(v, p.text, Offset(left + w - pad - v.size.width, y), a)
    }
}

// ── dial ──────────────────────────────────────────────────────
@Composable
fun Dial(v: Float, color: Color, size: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = pal
    val active = LocalActive.current.value
    val a = remember { Animatable(0f) }
    LaunchedEffect(v, active) { if (active) a.animateTo(v.coerceIn(0f, 1f), spring(.72f, 42f)) }
    Box(modifier.size(size).drawBehind {
        val sw = this.size.width * .088f; val r = (this.size.width - sw) / 2
        drawCircle(p.card2, r, style = Stroke(sw))
        val k = a.value.coerceIn(0f, 1f)
        if (k > .002f) {
            drawArc(color, -90f, 360f * k, false, Offset(sw / 2, sw / 2), Size(r * 2, r * 2), style = Stroke(sw, cap = StrokeCap.Round))
            val t = (-90 + 360 * k) * PI.toFloat() / 180
            drawCircle(p.card, sw * .29f, Offset(center.x + r * cos(t), center.y + r * sin(t)))
        }
    }, Alignment.Center, content = content)
}

// ── tiny bars on the KPI cards; the last one is "now" ─────────
@Composable
fun Spark(vals: List<Double>, last: Color, modifier: Modifier = Modifier) {
    val p = pal; val e = rememberEnter(ms = 900, wait = 260)
    val mx = vals.maxOfOrNull { abs(it) }?.takeIf { it > 0 } ?: 1.0
    Spacer(modifier.size(46.dp, 26.dp).drawBehind {
        val n = vals.size; val g = 2.5.dp.toPx(); val w = (size.width - g * (n - 1)) / n
        vals.forEachIndexed { i, v ->
            val h = max(2.dp.toPx(), (abs(v) / mx * size.height).toFloat()) * stagger(e.value, i, n).coerceAtLeast(0f)
            rr(if (i == n - 1) last else p.card3, 1.5.dp.toPx(), Offset(i * (w + g), size.height - h), Size(w, h))
        }
    })
}

// ── income and spending, twelve months ────────────────────────
@Composable
fun TrendChart(inc: DoubleArray, out: DoubleArray, labels: List<String>, on: Int, height: Dp, label: String, fmtAxis: (Double) -> String, onScrub: (Int) -> Unit, onPick: (Int) -> Unit) {
    val p = pal; val lab = rememberLabels(); val buzz = rememberBuzz(); val e = rememberEnter(ms = 1000, wait = 120)
    val n = inc.size; val ax = remember(inc, out) { axis(max(inc.max(), out.max())) }
    val pos = remember { Animatable(on.toFloat()) }
    LaunchedEffect(on) { pos.animateTo(on.toFloat(), spring(.8f, 380f)) }
    val left = with(LocalDensity.current) { 48.dp.toPx() }
    fun idx(x: Float, w: Float) = ((x - left) / (w - left) * n).toInt().coerceIn(0, n - 1)
    val scrub by rememberUpdatedState(onScrub); val pick by rememberUpdatedState(onPick); val now by rememberUpdatedState(on)
    val path = remember { Path() }
    Spacer(Modifier.fillMaxWidth().height(height).semantics { contentDescription = label }
        .pointerInput(n) { detectTapGestures { buzz.tick(); pick(idx(it.x, size.width.toFloat())) } }
        .pointerInput(n) {
            detectHorizontalDragGestures(onDragEnd = { pick(now) }, onDragCancel = { pick(now) }) { c, _ -> c.consume(); val i = idx(c.position.x, size.width.toFloat()); if (i != now) { buzz.tick(); scrub(i) } }
        }
        .drawBehind {
            val top = 10.dp.toPx(); val b = size.height - 28.dp.toPx(); val h = b - top; val step = (size.width - left) / n
            grid(p, lab, ax.ticks, ax.max, left, top, h, fmtAxis)
            val bw = min(step * .36f, 14.dp.toPx()); val g = 2.dp.toPx()
            rr(p.card2, 8.dp.toPx(), Offset(left + pos.value * step, top), Size(step, h + 26.dp.toPx()))
            for (i in 0 until n) {
                val cx = left + (i + .5f) * step; val k = stagger(e.value, i, n).coerceAtLeast(0f); val a = (1f - abs(pos.value - i)).coerceIn(0f, 1f)
                val hi = (inc[i] / ax.max * h).toFloat() * k; val ho = (out[i] / ax.max * h).toFloat() * k
                if (hi > 1) drawPath(topRound(cx - bw - g / 2, b - hi, bw, b, 3.dp.toPx(), path), p.grey, .45f + .55f * a)
                if (ho > 1) drawPath(topRound(cx + g / 2, b - ho, bw, b, 3.dp.toPx(), path), p.accent, .55f + .45f * a)
                if (i % 2 == on % 2 || a > .5f) { val t = lab(labels[i], if (a > .5f) Ty.xs else Ty.mono); drawText(t, lerp(p.dim, p.text, a), Offset((cx - t.size.width / 2f).coerceIn(left, size.width - t.size.width), b + 9.dp.toPx())) }
            }
        })
}

// ── one month as a calendar of spending ───────────────────────
@Composable
fun HeatMap(perDay: DoubleArray, offset: Int, today: Int, sel: Int, label: String, modifier: Modifier = Modifier, onSel: (Int) -> Unit, onOpen: (Int) -> Unit) {
    val p = pal; val lab = rememberLabels(); val buzz = rememberBuzz(); val e = rememberEnter(ms = 900, wait = 100)
    val h1 = rememberHatch(p.accent.copy(alpha = .42f), 4.2.dp); val h2 = rememberHatch(p.accent.copy(alpha = .75f), 3.dp, 1.3.dp)
    val mx = perDay.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val rows = (offset + perDay.size + 6) / 7
    val pop = remember { Animatable(1f) }
    LaunchedEffect(sel) { if (sel >= 0) { pop.snapTo(.82f); pop.animateTo(1f, spring(.42f, 600f)) } }
    val s by rememberUpdatedState(sel); val pick by rememberUpdatedState(onSel); val open by rememberUpdatedState(onOpen)
    fun at(x: Float, y: Float, w: Int, h: Int): Int = ((y / h * rows).toInt().coerceIn(0, rows - 1) * 7 + (x / w * 7).toInt().coerceIn(0, 6) - offset).let { if (it in perDay.indices) it else -1 }
    Spacer(modifier.fillMaxWidth().height((46 * rows).dp).semantics { contentDescription = label }
        .pointerInput(offset, perDay.size) { detectTapGestures { o -> val i = at(o.x, o.y, size.width, size.height); if (i < 0) return@detectTapGestures; if (i == s) open(i) else { buzz.tick(); pick(i) } } }
        .pointerInput(offset, perDay.size) { detectHorizontalDragGestures { c, _ -> c.consume(); val i = at(c.position.x, c.position.y, size.width, size.height); if (i >= 0 && i != s) { buzz.tick(); pick(i) } } }
        .drawBehind {
            val g = 4.dp.toPx(); val cw = (size.width + g) / 7; val ch = size.height / rows; val r = 9.dp.toPx()
            for (i in perDay.indices) {
                val c = (offset + i) % 7; val rw = (offset + i) / 7
                val k = ((e.value * 1.7f - (c + rw) * .06f) / .7f).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) }
                val z = (.6f + .4f * k) * (if (i == sel) pop.value else 1f)
                val w0 = cw - g; val hh = ch - g; val w = w0 * z; val h = hh * z
                val o = Offset(c * cw + (w0 - w) / 2, rw * ch + (hh - h) / 2); val sz = Size(w, h)
                val v = perDay[i]; val q = kotlin.math.sqrt(v / mx); val lv = if (v <= 0) 0 else if (q < .3) 1 else if (q < .5) 2 else if (q < .78) 3 else 4
                val al = k * if (today in 0 until i) .4f else 1f
                rr(if (lv == 4) p.accent else if (lv == 3) lerp(p.card, p.accent, .62f) else p.card2, r, o, sz, al)
                if (lv == 1 || lv == 2) drawRoundRect(if (lv == 1) h1 else h2, o, sz, CornerRadius(r), alpha = al)
                if (i == today || i == sel) drawRoundRect(p.text, Offset(o.x - 1.5.dp.toPx(), o.y - 1.5.dp.toPx()), Size(w + 3.dp.toPx(), h + 3.dp.toPx()), CornerRadius(r + 1.5.dp.toPx()), Stroke(1.5.dp.toPx()), if (i == sel) 1f else .55f)
                drawText(lab("${i + 1}", Ty.tab), if (lv == 0) p.muted else if (lv == 4) p.accentInk else p.text, Offset(o.x + 7.dp.toPx(), o.y + 4.dp.toPx()), al)
            }
        })
}
