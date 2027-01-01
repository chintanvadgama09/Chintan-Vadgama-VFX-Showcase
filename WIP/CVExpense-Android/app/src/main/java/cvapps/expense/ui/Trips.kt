package cvapps.expense.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.ToastMsg
import cvapps.expense.data.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ── pictures ──────────────────────────────────────────────────
// Six small places, drawn from a handful of shapes in one hue each. [q] builds them up, [run] keeps the sea, the road
// and the lights moving for a while, [shift] slides the layers against each other while you scroll.
const val SCENES = 6
private val HUES = listOf(0xFF22B8AE, 0xFF4CC38A, 0xFF8B7DFF, 0xFFF2B02E, 0xFFFF7A45, 0xFFF2618E).map { Color(it) }
private val CITY = floatArrayOf(.34f, .52f, .42f, .7f, .5f, .84f, .46f, .62f, .38f, .56f, .3f)
private val RIDGES = listOf(floatArrayOf(.52f, .30f, .46f, .20f, .44f, .34f, .50f), floatArrayOf(.70f, .52f, .66f, .44f, .62f, .48f, .68f), floatArrayOf(.86f, .74f, .82f, .70f, .84f, .72f, .80f))

fun DrawScope.scene(look: Int, p: Pal, q: Float, run: Float = 1f, shift: Float = 0f, titled: Boolean = false) {
    val hue = p.tint(HUES[look.coerceIn(0, SCENES - 1)]); val w = size.width; val h = size.height; val path = Path()
    fun mix(k: Float) = lerp(p.card, hue, if (p.dark) k else k * .86f)
    fun up(i: Int, n: Int) = (1f - stagger(q, i, n)) * h * .55f
    fun disc(x: Float, y: Float, r: Float, k: Float) = drawCircle(mix(k), r * h * q.coerceIn(0f, 1f), Offset(x * w + shift * .03f * w, y * h + (1f - q) * h * .4f))
    drawRect(mix(.13f))
    when (look) {
        0 -> { // the sea
            disc(.72f, .46f, .30f, .24f); disc(.72f, .46f, .19f, .95f)
            for (i in 0..2) {
                val y = h * (.60f + .14f * i) + up(i, 3); val amp = h * .035f
                path.rewind(); path.moveTo(-9f, h + 9f); path.lineTo(-9f, y)
                for (s in 0..24) path.lineTo(w * s / 24f, y + sin(s / 24f * 4.2f * PI.toFloat() + i * 1.9f + run * (7f - 1.5f * i) + shift * (1 + i)) * amp)
                path.lineTo(w + 9f, h + 9f); path.close(); drawPath(path, mix(.34f + .19f * i))
                if (i == 0) { // a small sail between the waves
                    val x = w * ((if (titled) .43f else .2f) + .13f * run); val see = (if (titled) .6f else .9f) * q; val b = y + h * .05f; val u = h * .1f
                    path.rewind(); path.moveTo(x, b - 2.6f * u); path.lineTo(x + 1.3f * u, b - .5f * u); path.lineTo(x, b - .5f * u); path.close(); drawPath(path, p.text, alpha = see)
                    path.rewind(); path.moveTo(x - u, b - .3f * u); path.lineTo(x + 1.5f * u, b - .3f * u); path.lineTo(x + u, b + .3f * u); path.lineTo(x - .5f * u, b + .3f * u); path.close(); drawPath(path, p.text, alpha = see)
                }
            }
        }
        1, 3 -> { // mountains, or the road through them
            disc(if (look == 1) .76f else .5f, if (look == 1) .3f else .44f, if (look == 1) .13f else .2f, .95f)
            for ((i, r) in RIDGES.withIndex()) {
                if (look == 3 && i == 2) break
                val dy = up(i, 3); val dx = shift * w * .02f * (i + 1); val lift = if (look == 3) .1f else 0f
                path.rewind(); path.moveTo(-w * .1f, h + 9f)
                for ((s, v) in r.withIndex()) path.lineTo(w * (-.1f + 1.2f * s / (r.size - 1)) + dx, h * (v + lift) + dy)
                path.lineTo(w * 1.1f, h + 9f); path.close(); drawPath(path, mix(.28f + .2f * i))
                if (look == 1 && i == 0) for (s in listOf(1, 3)) { // snow on the two tallest
                    val x = w * (-.1f + 1.2f * s / 6f) + dx; val y = h * r[s] + dy; val d = h * .09f; val sx = d / (h * .2f) * w * .2f
                    path.rewind(); path.moveTo(x, y); path.lineTo(x + sx * .8f, y + d); path.lineTo(x + sx * .25f, y + d * .7f); path.lineTo(x - sx * .2f, y + d * 1.05f); path.lineTo(x - sx * .7f, y + d * .8f); path.close(); drawPath(path, p.text, alpha = .85f)
                }
            }
            if (look == 3) {
                val y0 = h * .68f; drawRect(mix(.5f), Offset(0f, y0 + up(2, 3)), Size(w, h))
                path.rewind(); path.moveTo(w * .485f, y0); path.lineTo(w * .515f, y0); path.lineTo(w * (.5f + .30f * q), h + 2f); path.lineTo(w * (.5f - .30f * q), h + 2f); path.close(); drawPath(path, lerp(p.bg, hue, .06f))
                for (i in 0..5) { // dashes come towards you
                    val z0 = ((i + run * 9f) % 6f) / 6f; val a = z0 * z0; val b = (z0 + .09f).let { it * it }.coerceAtMost(1.1f)
                    path.rewind(); val ya = y0 + (h - y0) * a; val yb = y0 + (h - y0) * b; val wa = w * .012f * a; val wb = w * .012f * b
                    path.moveTo(w / 2 - wa, ya); path.lineTo(w / 2 + wa, ya); path.lineTo(w / 2 + wb, yb); path.lineTo(w / 2 - wb, yb); path.close(); drawPath(path, hue, alpha = q)
                }
            }
        }
        2 -> { // a skyline that switches its lights on
            disc(.2f, .32f, .13f, .9f)
            val n = CITY.size; val bw = w / (n - 1)
            for (i in 0 until n step 1) {
                val back = i % 2 == 1; val hh = h * CITY[i] * stagger(q, i, n); val x = (i - .5f) * bw + shift * w * (if (back) .015f else .03f); val ww = bw * (if (back) 1.05f else .9f)
                drawRoundRect(mix(if (back) .3f else .55f), Offset(x, h - hh), Size(ww, hh + 9f), CornerRadius(h * .02f))
                if (!back) { val c = 2; val rows = (hh / (h * .13f)).toInt(); for (r in 0 until rows) for (k in 0 until c) if ((i * 7 + r * 3 + k * 5) % 4 != 0) {
                    val on = ((run * 3f) - ((i * 5 + r * 3 + k * 7) % 10) / 10f).coerceIn(0f, 1f); val s = h * .034f
                    drawRect(lerp(mix(.4f), p.warnF, on), Offset(x + ww * (.28f + .44f * k) - s / 2, h - hh + h * .07f + r * h * .13f), Size(s, s * 1.3f))
                } }
            }
        }
        4 -> { // home, with somebody in
            disc(.78f, .28f, .12f, .9f)
            path.rewind(); path.moveTo(-9f, h + 9f); path.lineTo(-9f, h * .8f + up(0, 4)); path.quadraticTo(w * .4f, h * .66f + up(0, 4), w + 9f, h * .84f + up(0, 4)); path.lineTo(w + 9f, h + 9f); path.close(); drawPath(path, mix(.36f))
            for ((x, r) in listOf(.16f to .15f, .25f to .11f, .86f to .13f)) { val y = h * .6f + up(1, 4); drawRect(mix(.5f), Offset(w * x - h * .012f, y), Size(h * .024f, h * .24f)); drawCircle(mix(.6f), h * r * q, Offset(w * x + shift * w * .02f + sin(run * 9f + x * 9f) * h * .008f, y)) }
            val u = h * .11f; val cx = w * .52f; val b = h * .84f + up(2, 4)
            drawRect(mix(.95f), Offset(cx - 2.2f * u, b - 3f * u), Size(4.4f * u, 3f * u))
            path.rewind(); path.moveTo(cx - 2.8f * u, b - 2.9f * u); path.lineTo(cx, b - 5.1f * u); path.lineTo(cx + 2.8f * u, b - 2.9f * u); path.close(); drawPath(path, p.text, alpha = .92f)
            drawRoundRect(p.bg, Offset(cx - 1.4f * u, b - 1.7f * u), Size(u, 1.7f * u), CornerRadius(u * .15f)); drawRoundRect(lerp(p.bg, p.warnF, (run * 3f).coerceAtMost(1f)), Offset(cx + .4f * u, b - 1.9f * u), Size(u, u), CornerRadius(u * .15f))
            for (i in 0..2) { val z = (run * 4f + i / 3f) % 1f; drawCircle(p.text, u * (.2f + .3f * z), Offset(cx + 1.6f * u + z * u, b - 5f * u - z * 2f * u), alpha = .3f * (1f - z) * q) }
        }
        else -> { // lights on a string
            for (row in 0..1) {
                val y0 = h * (.16f + .2f * row); val sag = h * (.24f + .05f * row); val dx = shift * w * .02f * (row + 1)
                path.rewind(); for (s in 0..20) { val x = s / 20f; val y = y0 + sag * (1f - (2f * ((x * 2f) % 1f) - 1f).let { it * it }); if (s == 0) path.moveTo(dx - 9f, y) else path.lineTo(x * w + dx, y) }
                drawPath(path, mix(.45f), style = Stroke(h * .012f), alpha = q)
                for (i in 0..8) {
                    val x = (i + .5f) / 9f; val y = y0 + sag * (1f - (2f * ((x * 2f) % 1f) - 1f).let { it * it }); val lit = .55f + .45f * sin(run * 26f + i * 2.1f + row); val c = PALETTE[(i * 2 + row * 3) % 9]
                    val o = Offset(x * w + dx + sin(run * 8f + i) * h * .012f, y + h * .06f); val r = h * .042f * stagger(q, i, 9).coerceAtLeast(0f)
                    drawCircle(c, r * 2.3f, o, alpha = .16f * lit); drawCircle(lerp(p.card, c, .5f + .5f * lit), r, o)
                }
            }
            for (i in 0..13) { val x = (i * .377f) % 1f; val y = ((i * .211f + run * (.9f + (i % 3) * .3f)) % 1f); drawRoundRect(PALETTE[i % 9], Offset(x * w, h * (.55f + .5f * y)), Size(h * .035f, h * .02f * (1f + abs(cos(run * 20f + i)))), CornerRadius(2f), alpha = .8f * q) }
        }
    }
}

/** 0 → 1 over [ms], gliding to a stop. Drives the moving parts of a picture while it is new on screen. */
@Composable
private fun rememberRun(key: Any?, ms: Int = 9000): Animatable<Float, *> {
    val active = LocalActive.current.value; val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key, active) { if (active && a.value < 1f) a.animateTo(1f, tween(ms, easing = androidx.compose.animation.core.CubicBezierEasing(.15f, .45f, .4f, 1f))) }
    return a
}

fun Trip.nameOf(id: String) = if (id == me) t("tr.you") else mate(id)?.name ?: "?"
private fun Trip.days(): String { val a = firstDay ?: return ""; val b = lastDay ?: a; return if (a == b) fmtDay(a) else "${fmtDay(a)} – ${fmtDay(b)}" }
private fun Trip.crew() = t(if (people.size == 1) "tr.n_ppl1" else "tr.n_ppl", "n" to people.size)

/** Where you stand, in words and colour. */
@Composable
private fun standing(x: Trip): Pair<String, Color> {
    val p = pal; val b = x.myBalance
    return when {
        x.boss && x.asks.isNotEmpty() -> t("tr.ask_n", "n" to (x.asks[0].name.ifEmpty { "?" } + if (x.asks.size > 1) " +${x.asks.size - 1}" else "")) to p.accent
        x.unclaimed -> t("tr.claim_hint") to p.accent
        x.items.isEmpty() -> t("tr.none") to p.dim
        b > 0 -> "${t("ln.get")} ${cash(b, x.cur)}" to p.ok
        b < 0 -> "${t("ln.owe")} ${cash(-b, x.cur)}" to p.danger
        x.settled -> t("tr.even") to p.muted
        else -> t("tr.you_even") to p.muted
    }
}

/** Overlapping faces, at most five. */
@Composable
fun Faces(names: List<String>, size: Dp, ring: Color = pal.card) = Row {
    val show = if (names.size > 5) names.take(4) else names
    show.forEachIndexed { i, n -> Box(Modifier.offset(x = -(size * .26f) * i).drawBehind { drawCircle(ring) }.padding(2.dp)) { Face(n, size) } }
    if (names.size > show.size) Box(Modifier.offset(x = -(size * .26f) * show.size).drawBehind { drawCircle(ring) }.padding(2.dp)) { val p = pal; Box(Modifier.size(size).drawBehind { drawCircle(p.card3) }, Alignment.Center) { Tx("+${names.size - show.size}", Ty.tab, p.muted, maxLines = 1) } }
}

// ── on the Friends tab and on Home ────────────────────────────
@Composable
fun TripStrip(sn: Snap) {
    val p = pal; val st = rememberScrollState()
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 9.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Tx(t("tr.trips"), Ty.h3); val j = rememberAnchor()
            Row(Modifier.anchor(j).tap { Nav.open(Page.Join(), j.rect, 16.dp) }.bg(p.card2, 16.dp).height(32.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) { Icon("link", p.muted, 14.dp); Spacer(Modifier.width(7.dp)); Tx(t("tr.join"), Ty.smM, p.muted, maxLines = 1) }
        }
        for (w in sn.s.waits) key(w.trip) { if (sn.trip(w.trip) == null) WaitRow(w) }
        if (sn.trips.isEmpty()) { TripEmpty(); return@Column }
        Row(Modifier.fillMaxWidth().horizontalScroll(st), Arrangement.spacedBy(dims.gap)) {
            sn.trips.forEachIndexed { i, x -> key(x.id) { TripCard(x) { (st.value / 600f - i * .4f) } } }
            val a = rememberAnchor()
            Column(Modifier.anchor(a).tap { Nav.open(Page.EditTrip(null), a.rect, CardR) }.size(132.dp, CARD_H).card(p), Arrangement.Center, Alignment.CenterHorizontally) {
                Box(Modifier.bg(p.accent.copy(alpha = .16f), 15.dp).size(46.dp), Alignment.Center) { Icon("plus", p.accent, 21.dp, weight = 2.2f) }
                Tx(t("tr.new"), Ty.smM, modifier = Modifier.padding(top = 11.dp), maxLines = 1)
            }
        }
    }
}
private val CARD_H = 184.dp

@Composable
private fun TripCard(x: Trip, shift: () -> Float) {
    val p = pal; val a = rememberAnchor(); val e = rememberEnter(ms = 1300, wait = 120); val run = rememberRun(x.id); val (say, col) = standing(x)
    Column(Modifier.anchor(a).tap { Nav.open(Page.TripView(x.id), a.rect, CardR) }.size(244.dp, CARD_H).graphicsLayer { alpha = if (x.done) .62f else 1f }.card(p).padding(1.dp)) {
        Spacer(Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp)).drawBehind { scene(x.look, p, e.value, run.value, shift()) })
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 14.dp).offset(y = (-15).dp), Arrangement.SpaceBetween, Alignment.Bottom) {
            Faces(x.people.map { it.name }, 27.dp)
            if (x.shared) Icon("link", p.dim, 14.dp)
        }
        Column(Modifier.offset(y = (-9).dp).padding(horizontal = 14.dp)) {
            Tx(x.name, Ty.bodyM, maxLines = 1); Tx(say, Ty.sm, col, maxLines = 1)
        }
    }
}

@Composable
private fun TripEmpty() {
    val p = pal; val e = rememberEnter(ms = 1400, wait = 150); val run = rememberRun(Unit); val a = rememberAnchor()
    Column(Modifier.fillMaxWidth().card(p).padding(1.dp)) {
        Spacer(Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp)).drawBehind { scene(0, p, e.value, run.value) })
        Column(Modifier.padding(dims.pad)) {
            Tx(t("tr.empty_t"), Ty.h3); Tx(t("tr.empty_b"), Ty.body, p.muted, Modifier.padding(top = 4.dp, bottom = 14.dp))
            Btn(t("tr.new"), "plus", Look.Solid, Modifier.anchor(a).fillMaxWidth()) { Nav.open(Page.EditTrip(null), a.rect, 13.dp, Hub.accent) }
        }
    }
}

/** The trip that is going on right now, in one line. */
@Composable
fun TripLine(sn: Snap) {
    val x = sn.live.firstOrNull() ?: sn.trips.firstOrNull { it.unclaimed } ?: return
    val p = pal; val a = rememberAnchor(); val e = rememberEnter(ms = 1200, wait = 200); val run = rememberRun(x.id); val (say, col) = standing(x); val add = rememberAnchor()
    Row(Modifier.anchor(a).tap { Nav.open(Page.TripView(x.id), a.rect, CardR) }.fillMaxWidth().card(p).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(62.dp, 50.dp).clip(RoundedCornerShape(11.dp)).drawBehind { scene(x.look, p, e.value, run.value) }); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Tx(x.name, Ty.bodyM, maxLines = 1); Tx(say, Ty.sm, col, maxLines = 1) }
        if (!x.unclaimed) IconBtn("plus", t("tr.add"), Modifier.anchor(add).padding(start = 8.dp), size = 44.dp, fill = p.card2, tint = p.text) { Nav.open(Page.Spend(x.id), add.rect, 12.dp, p.card2) }
    }
}

// ── money on its way ──────────────────────────────────────────
/** Coins travel from the one who pays to the one who gets it, a few times, then an arrow stays. */
@Composable
fun Flow(color: Color, modifier: Modifier = Modifier, wait: Int = 0, again: Any? = Unit) {
    val p = pal; val active = LocalActive.current.value; val a = remember(again) { Animatable(0f) }
    LaunchedEffect(again, active) { if (active && a.value < 1f) { delay(wait.toLong()); a.animateTo(1f, tween(3200, easing = LinearEasing)) } }
    Spacer(modifier.height(20.dp).drawBehind {
        val y = size.height / 2; val x0 = 5.dp.toPx(); val x1 = size.width - 5.dp.toPx(); val r = 2.6.dp.toPx(); val q = a.value; val rest = ((q - .82f) / .18f).coerceIn(0f, 1f)
        drawLine(lerp(p.line2, color, rest), Offset(x0, y), Offset(x1, y), 1.6.dp.toPx(), StrokeCap.Round)
        if (q < 1f) for (i in 0..2) { val z = q * 4f - i * .3f; if (z > 0f && z < 4f) { val f = z % 1f; val k = f * f * (3 - 2 * f); drawCircle(color, r * (.6f + .7f * sin(f * PI.toFloat())), Offset(x0 + (x1 - x0) * k, y), alpha = (sin(f * PI.toFloat()) * 1.6f).coerceIn(0f, 1f)) } }
        val s = 5.dp.toPx() * rest
        if (rest > 0f) { drawLine(color, Offset(x1, y), Offset(x1 - s, y - s), 1.8.dp.toPx(), StrokeCap.Round); drawLine(color, Offset(x1, y), Offset(x1 - s, y + s), 1.8.dp.toPx(), StrokeCap.Round) }
    })
}

private fun say(x: Trip, from: String, to: String) = if (from == x.me) t("tr.m_you", "n" to x.nameOf(to)) else if (to == x.me) t("tr.m_to_you", "n" to x.nameOf(from)) else t("tr.m_other", "a" to x.nameOf(from), "b" to x.nameOf(to))

// ── one trip ──────────────────────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TripPage(id: String) {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current
    val held = remember { arrayOfNulls<Trip>(1) }; val now = sn.trip(id)
    // a trip you have just joined needs a moment to arrive; one that disappears was deleted, here or elsewhere
    LaunchedEffect(now == null) { if (now == null) { if (held[0] == null) delay(10_000); close() } }
    val x = now ?: held[0] ?: run { Box(Modifier.fillMaxSize(), Alignment.Center) { Mark(60.dp, busy = true) }; return }
    held[0] = x
    val ctx = LocalContext.current; val bell = rememberNotifyAsk()
    LaunchedEffect(x.log.firstOrNull()?.id) { cvapps.expense.Alerts.opened(ctx, id) }
    LaunchedEffect(x.shared && !x.unclaimed) { if (x.shared && !x.unclaimed && Hub.alerts && Hub.recall("tripbell", "").isEmpty()) { Hub.remember("tripbell", "1"); delay(1200); bell() } } // asked once, with the first shared trip
    val st = rememberLazyListState(); val e = rememberEnter(ms = 1400, wait = 160); val run = rememberRun(id, 14000)
    val byDay = remember(x) { x.items.groupBy { it.day }.toList() }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(Modifier.weight(1f).widthIn(max = MaxW).fillMaxWidth(), st, PaddingValues(bottom = 18.dp)) {
            item("top") { Hero(x, close, { e.value }, { run.value }) { if (st.firstVisibleItemIndex == 0) st.firstVisibleItemScrollOffset.toFloat() else 0f } }
            if (x.boss && x.asks.isNotEmpty()) item("asks") { Requests(x) }
            if (x.unclaimed) item("claim") { Claim(x) }
            item("stand") {
                Column(Modifier.rise(2).fillMaxWidth().padding(horizontal = 12.dp).card(p).padding(dims.pad)) {
                    val b = x.myBalance
                    Tx(if (x.items.isEmpty()) t("tr.none") else if (b == 0.0) t(if (x.settled) "tr.even" else "tr.you_even") else t(if (b > 0) "ln.get" else "ln.owe"), Ty.body, p.muted)
                    Figure(num(abs(b), x.cur, dec = if (paise(b) % 100 == 0L) 0 else 2), x.cur, Ty.figXl, if (b > 0) p.ok else if (b < 0) p.danger else p.text, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
                    Track(if (x.total > 0) (x.mine / x.total).toFloat() else 0f, p.accent, h = 6.dp, wait = 250)
                    FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween) { Tx("${t("tr.mine")} ${cash(x.mine, x.cur)}", Ty.sm, maxLines = 1); Tx("${t("tr.total")} ${cash(x.total, x.cur)}", Ty.sm, p.muted, maxLines = 1) }
                    if (x.budget > 0) { val over = x.total > x.budget
                        Spacer(Modifier.height(13.dp)); Track((x.total / x.budget).toFloat(), if (over) p.danger else p.ok, h = 6.dp, wait = 350)
                        FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween) { Tx("${t("tr.budget")} ${cash(x.budget, x.cur)}", Ty.sm, maxLines = 1); Tx(t(if (over) "tr.b_over" else "tr.b_left", "v" to cash(abs(x.budget - x.total), x.cur)), Ty.sm, if (over) p.danger else p.muted, maxLines = 1) }
                    }
                    if (x.cur != sn.cur) Tx(t("tr.other_cur", "a" to x.cur, "b" to sn.cur), Ty.xs, p.dim, Modifier.padding(top = 9.dp))
                }
            }
            if (x.moves.isNotEmpty()) item("moves") {
                Column(Modifier.rise(3).fillMaxWidth().padding(horizontal = 12.dp).padding(top = dims.gap).card(p).padding(vertical = 6.dp)) {
                    Tx(t("tr.moves"), Ty.body, p.muted, Modifier.padding(start = dims.pad, end = dims.pad, top = 9.dp, bottom = 4.dp))
                    x.moves.forEachIndexed { i, m -> key(m.from + m.to) { MoveRow(x, m, i) } }
                    val me = x.mate(x.me)
                    if (x.shared && x.cur == "INR" && me != null && me.upi.isEmpty() && x.moves.any { it.to == x.me }) { val a = rememberAnchor()
                        Row(Modifier.anchor(a).tap { Nav.open(Page.Member(x.id, x.me), a.rect, 12.dp) }.fillMaxWidth().padding(horizontal = dims.pad, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { Icon("plus", p.accent, 16.dp); Tx(t("tr.upi_add"), Ty.sm, p.accent, Modifier.padding(start = 9.dp)) }
                    }
                }
            }
            if (x.people.size > 1 && x.items.isNotEmpty()) item("ppl") { Box(Modifier.rise(4)) { Everybody(x) } }
            if (x.shared && x.log.isNotEmpty()) item("log") { Box(Modifier.rise(4)) { LastAct(x) } }
            if (x.done) item("done") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = dims.gap).card(p).padding(dims.pad), verticalAlignment = Alignment.CenterVertically) { Icon("check", p.ok, 18.dp, weight = 2.2f); Spacer(Modifier.width(10.dp)); Tx(t("tr.is_done"), Ty.body, p.muted, Modifier.weight(1f)); if (x.boss) Btn(t("tr.reopen")) { Hub.closeTrip(x, false) } }
            }
            for ((d, list) in byDay) {
                item("d$d") { Row(Modifier.animateItem().fillMaxWidth().padding(horizontal = 12.dp).padding(top = dims.gap).slab(p, true, false).padding(start = dims.pad, end = dims.pad, top = 13.dp, bottom = 5.dp), Arrangement.SpaceBetween) {
                    Tx(relDay(d), Ty.smM, p.muted); val sum = list.sumOf { if (it.pay) 0.0 else it.amount }; if (sum > 0) Tx(cash(sum, x.cur), Ty.sm, p.dim)
                } }
                items(list, { it.id }) { c -> CostRow(x, c, sn, c === list.last(), Modifier.animateItem(fadeInSpec = tween(260), placementSpec = spring(.82f, 380f), fadeOutSpec = tween(130)).padding(horizontal = 12.dp)) }
            }
            if (x.items.isEmpty() && !x.unclaimed && !x.done) item("none") { Tx(t("tr.first"), Ty.body, p.dim, Modifier.rise(4).fillMaxWidth().padding(horizontal = 36.dp, vertical = 26.dp), align = TextAlign.Center) }
        }
        if (!x.unclaimed && !x.done) Row(Modifier.widthIn(max = MaxW).fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
            val a = rememberAnchor(); Btn(t("tr.add"), "plus", Look.Solid, Modifier.anchor(a).fillMaxWidth(), 54.dp) { Nav.open(Page.Spend(x.id), a.rect, 13.dp, Hub.accent) }
        } else Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun Hero(x: Trip, close: () -> Unit, q: () -> Float, run: () -> Float, off: () -> Float) {
    val p = pal; val e = rememberAnchor(); val inv = rememberAnchor()
    Box(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Spacer(Modifier.fillMaxWidth().height(248.dp).graphicsLayer { translationY = off() * .4f; clip = true }.drawBehind {
            scene(x.look, p, q(), run(), off() / 220f, titled = true)
            drawRect(Brush.verticalGradient(listOf(p.bg.copy(alpha = .5f), Color.Transparent), 0f, size.height * .4f)); drawRect(Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg), size.height * .34f, size.height))
        })
        Row(Modifier.statusBarsPadding().fillMaxWidth().height(TopH).padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            val glass = p.bg.copy(alpha = .55f)
            IconBtn("chevL", t("x.back"), size = 42.dp, iconSize = 22.dp, fill = glass, tint = p.text, onClick = close); Spacer(Modifier.weight(1f))
            if (!x.unclaimed) IconBtn("edit", t("tr.edit"), Modifier.anchor(e), size = 42.dp, fill = glass, tint = p.text) { Nav.open(Page.EditTrip(x.id), e.rect, 12.dp) }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 16.dp)) {
            Tx(x.name, Ty.h1, modifier = Modifier.rise(0), maxLines = 2)
            Tx(listOf(x.crew(), x.days()).filter { it.isNotEmpty() }.joinToString(" · "), Ty.sm, p.muted, Modifier.rise(0).padding(top = 1.dp), maxLines = 1)
            Row(Modifier.rise(1).padding(top = 11.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Faces(x.people.map { it.name }, 34.dp, p.bg)
                if (!x.unclaimed) Row(Modifier.anchor(inv).tap { Nav.open(Page.Invite(x.id), inv.rect, 20.dp) }.bg(p.text, 20.dp).height(40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Icon("link", p.bg, 16.dp, weight = 2f); Spacer(Modifier.width(8.dp)); Tx(t("tr.invite"), Ty.smM, p.bg, maxLines = 1) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Claim(x: Trip) = Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = dims.gap).card(pal).padding(dims.pad)) {
    val buzz = rememberBuzz()
    Tx(t("tr.claim_t"), Ty.h3); Tx(t("tr.claim_b"), Ty.sm, pal.muted, Modifier.padding(top = 3.dp, bottom = 13.dp))
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for (m in x.people.filter { it.uid.isEmpty() }) key(m.id) { Chip(m.name, false, "kid") { buzz.confirm(); Hub.claim(x, m) } }
        Chip(t("tr.claim_new"), false, "plus", pal.accent) { buzz.confirm(); Hub.claim(x, null) }
    }
}

@Composable
private fun MoveRow(x: Trip, m: Move, i: Int) {
    val p = pal; val mine = m.from == x.me || m.to == x.me; val col = if (m.to == x.me) p.ok else if (m.from == x.me) p.danger else p.muted; val a = rememberAnchor()
    Row(Modifier.fillMaxWidth().padding(horizontal = dims.pad, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Face(x.mate(m.from)?.name ?: "?", 34.dp); Flow(col, Modifier.width(42.dp).padding(horizontal = 4.dp), 420 + i * 160, m.amount); Face(x.mate(m.to)?.name ?: "?", 34.dp)
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) { Tx(say(x, m.from, m.to), Ty.sm, if (mine) p.text else p.muted, maxLines = 2); Tx(cash(m.amount, x.cur), Ty.bodyM, if (mine) col else p.text, maxLines = 1) }
        if (!x.unclaimed) Btn(t("tr.settle"), modifier = Modifier.anchor(a), h = 40.dp) { Nav.open(Page.Settle(x.id, m.from, m.to, m.amount), a.rect, 13.dp, p.card2) }
    }
}

/** Everybody's side of it: what they paid against what they used. */
@Composable
private fun Everybody(x: Trip) {
    val p = pal; var open by remember { mutableStateOf(false) }; val turn by animateFloatAsState(if (open) 1f else 0f, snappy(), label = "fold")
    val paid = remember(x) { HashMap<String, Long>().apply { for (c in x.items) if (!c.pay) put(c.by, (get(c.by) ?: 0L) + paise(c.amount)) } }
    val used = remember(x) { HashMap<String, Long>().apply { for (c in x.items) if (!c.pay) for ((k, v) in c.split) put(k, (get(k) ?: 0L) + paise(v)) } }
    val top = maxOf(paid.values.maxOrNull() ?: 1L, used.values.maxOrNull() ?: 1L, 1L).toFloat()
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = dims.gap).card(p)) {
        Row(Modifier.tap { open = !open }.fillMaxWidth().padding(horizontal = dims.pad, vertical = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Tx(t("tr.each"), Ty.body, p.muted); Icon("chevD", p.dim, 17.dp, Modifier.graphicsLayer { rotationZ = 180f * turn }) }
        AnimatedVisibility(open, enter = expandVertically(spring(.88f, 380f)) + fadeIn(tween(240, 60)), exit = shrinkVertically(spring(1f, 500f)) + fadeOut(tween(120))) {
            Column(Modifier.padding(horizontal = dims.pad).padding(bottom = dims.pad), Arrangement.spacedBy(13.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Key(p.text, t("tr.k_paid"), square = true); Key(p.accent, t("tr.k_used"), square = true) }
                x.people.forEachIndexed { i, m -> key(m.id) { val a = (paid[m.id] ?: 0L); val b = (used[m.id] ?: 0L)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Face(m.name, 32.dp); Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Tx(x.nameOf(m.id), Ty.sm, modifier = Modifier.weight(1f, false), maxLines = 1); Tx("${cash(a / 100.0, x.cur)} · ${cash(b / 100.0, x.cur)}", Ty.xs, p.dim, maxLines = 1) }
                            Spacer(Modifier.height(5.dp)); Track(a / top, p.text, wait = i * 60); Spacer(Modifier.height(3.dp)); Track(b / top, p.accent, wait = i * 60 + 80)
                        }
                    }
                } }
            }
        }
    }
}

@Composable
private fun CostRow(x: Trip, c: Cost, sn: Snap, last: Boolean, m: Modifier) {
    val p = pal; val a = rememberAnchor(); val cat = sn.s.cat(c.category)
    Row(m.slab(p, false, last).padding(bottom = if (last) 6.dp else 0.dp).anchor(a).tap { Nav.open(if (c.pay) Page.Settle(x.id, c.by, c.to, c.amount, c) else Page.Spend(x.id, c), a.rect, 14.dp) }.fillMaxWidth().padding(horizontal = dims.pad, vertical = if (Hub.compact) 8.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (c.pay) Spacer(Modifier.size(38.dp).drawBehind { rr(p.ok.copy(alpha = .14f), size.width * .28f); val z = 18.dp.toPx(); icon("lend", p.ok, z, Offset((size.width - z) / 2, (size.height - z) / 2), 2f) }) else CatIcon(cat)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Tx(if (c.pay) t("tr.settled_row") else c.note.ifEmpty { cat.name }, Ty.bodyM, maxLines = 1)
            Tx(if (c.pay) "${x.nameOf(c.by)} → ${x.nameOf(c.to)}" else t(if (c.by == x.me) "tr.by_you" else "tr.by", "n" to x.nameOf(c.by)), Ty.xs, p.dim, maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Tx(cash(c.amount, x.cur), Ty.bodyM, if (c.pay) p.ok else p.text, maxLines = 1)
            if (!c.pay && x.me.isNotEmpty()) Tx(c.split[x.me]?.let { t("tr.share_v", "v" to cash(it, x.cur)) } ?: t("tr.not_yours"), Ty.xs, p.dim, maxLines = 1)
        }
    }
}

// ── an expense ────────────────────────────────────────────────
@Composable
fun SpendSheet(pg: Page.Spend) {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val fm = LocalFocusManager.current
    val held = remember { arrayOfNulls<Trip>(1) }; val x = sn.trip(pg.trip) ?: held[0] ?: return; held[0] = x; val c = pg.cost
    if (c != null && remember { !x.canChange(x.item(c.id) ?: c) }) { SeeCost(x, x.item(c.id) ?: c, sn); return }
    val ty = remember { Typed(c?.amount ?: 0.0) }; val td = sn.a.t
    var note by remember { mutableStateOf(c?.note ?: "") }; var cat by remember { mutableStateOf(c?.category ?: "food") }; var chose by remember { mutableStateOf(c != null) }
    var day by remember { mutableIntStateOf(c?.day ?: td) }; var by by remember { mutableStateOf(c?.by ?: x.me) }
    val who = remember { mutableStateListOf<String>().apply { addAll(c?.split?.keys ?: x.people.map { it.id }) } }
    var even by remember { mutableStateOf(c?.even ?: true) }
    val parts = remember { mutableStateMapOf<String, Typed>().apply { if (c != null && !c.even) for (m in x.people) put(m.id, Typed(c.split[m.id] ?: 0.0)) } }
    var sel by remember { mutableStateOf<String?>(null) }; var pad by remember { mutableIntStateOf(0) }; var typing by remember { mutableStateOf(false) }; var miss by remember { mutableIntStateOf(0) }
    val shake = rememberShake(miss)
    val total = ty.value; val left = paise(total) - parts.values.sumOf { paise(it.value) }
    fun save() {
        if (even && ty.expr.isEmpty()) Smart.split(note)?.let { (n, v) -> note = n; ty.expr = trimNum(v) } // "chai 20"
        val total = ty.value
        if (total <= 0) { sel = null; ty.no(); buzz.reject(); return }
        val split = if (even) evenSplit(total, x.people.map { it.id }.filter { it in who }, x.cur) else parts.mapValues { it.value.value }.filterValues { it > 0 }
        if (split.isEmpty() || !even && left != 0L) { miss++; buzz.reject(); return }
        Hub.addCost(x, Cost(c?.id ?: Hub.newId(), false, total, note.trim(), cat, str(day), by, "", split, even, c?.at ?: System.currentTimeMillis()), c == null)
        buzz.confirm(); close()
    }
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(if (c != null) t("tx.edit") else x.name)
        AmountBox(ty, x.cur, p.text, !typing && pad == 0 && sel == null) { fm.clearFocus(); pad = 0; sel = null }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            Field(note, { note = it; if (!chose) Smart.cat(it, sn)?.let { g -> cat = g } }, t("tr.what_ph"), Modifier.rise(1).padding(horizontal = 16.dp).fillMaxWidth().semantics { contentDescription = t("tx.note") }, "edit", onFocus = { typing = it; if (it) { pad = 0; sel = null } })
            val cats = remember(sn.s) { sn.s.cats(false) }
            Box(Modifier.rise(1)) { OneRow(cats.indexOfFirst { it.id == cat }, cat) { for (k in cats) key(k.id) { Chip(k.name, k.id == cat, k.icon, p.tint(k.color)) { cat = k.id; chose = true; buzz.tick() } } } }
            Tx(t("tr.paid_by_t"), Ty.xs, p.dim, Modifier.rise(2).padding(start = 18.dp, top = 2.dp))
            Box(Modifier.rise(2)) { ChipRow { for (m in x.people) key(m.id) { Chip(x.nameOf(m.id), by == m.id) { by = m.id; buzz.tick() } } } }
            Row(Modifier.rise(3).fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Seg(listOf(true to t("tr.even_m"), false to t("tr.exact_m")), even) { e ->
                    even = e; sel = null
                    if (!e) { val start = evenSplit(total, x.people.map { it.id }.filter { it in who }, x.cur); for (m in x.people) parts[m.id] = Typed(start[m.id] ?: 0.0) } else parts.clear()
                }
                val off = !even && left != 0L
                Tx(if (even) (if (who.isEmpty()) t("tr.nobody") else t("ln.each", "v" to cash(evenSplit(total, who.toList(), x.cur).values.firstOrNull() ?: 0.0, x.cur))) else if (off) t(if (left > 0) "tr.short" else "tr.over", "v" to cash(abs(left) / 100.0, x.cur)) else t("tr.adds_up"),
                    Ty.sm, if (off || who.isEmpty()) p.danger else p.muted, Modifier.graphicsLayer { translationX = shake.value.dp.toPx() }, maxLines = 1)
            }
            if (even) Box(Modifier.rise(3)) { ChipRow { for (m in x.people) key(m.id) { Chip(x.nameOf(m.id), m.id in who) { if (!who.remove(m.id)) who += m.id; buzz.tick() } } } }
            else Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().bg(p.card2, 14.dp).padding(vertical = 4.dp)) {
                for (m in x.people) key(m.id) {
                    val on = sel == m.id; val part = parts.getOrPut(m.id) { Typed(0.0) }
                    Row(Modifier.tap { fm.clearFocus(); pad = 0; part.fresh = true; sel = if (on) null else m.id; buzz.tick() }.fillMaxWidth().drawBehind { if (on) rr(p.card3, 11.dp.toPx(), Offset(4.dp.toPx(), 0f), Size(size.width - 8.dp.toPx(), size.height)) }.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Face(m.name, 28.dp); Spacer(Modifier.width(10.dp)); Tx(x.nameOf(m.id), Ty.sm, modifier = Modifier.weight(1f), maxLines = 1)
                        if (on && left != 0L && paise(part.value) + left >= 0) Box(Modifier.tap { part.expr = trimNum((paise(part.value) + left) / 100.0); part.fresh = true; buzz.confirm() }.bg(p.accent.copy(alpha = .18f), 9.dp).padding(horizontal = 10.dp, vertical = 5.dp)) { Tx(t("tr.rest"), Ty.xs, p.accent, maxLines = 1) }
                        Spacer(Modifier.width(10.dp)); Tx(if (part.expr.isEmpty()) cash(0.0, x.cur) else sym(x.cur) + pretty(part.expr, x.cur), Ty.bodyM, if (part.value > 0) p.text else p.dim, maxLines = 1)
                    }
                }
            }
            Box(Modifier.rise(4)) { ChipRow {
                Chip(t("tx.today"), day == td && pad == 0) { day = td; pad = 0; buzz.tick() }; Chip(t("tx.yesterday"), day == td - 1 && pad == 0) { day = td - 1; pad = 0; buzz.tick() }
                Chip(if (day == td || day == td - 1) t("tx.pick") else fmtDay(day), pad == 1 || day < td - 1 || day > td, "calendar") { fm.clearFocus(); sel = null; pad = if (pad == 1) 0 else 1; buzz.tick() }
            } }
            Spacer(Modifier.height(2.dp))
        }
        PadArea(pad, sel?.let { parts[it] } ?: ty, day) { day = it; pad = 0; buzz.tick() }
        Row(Modifier.rise(6).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
            if (c != null) ArmedIcon { Hub.removeCost(x, c); close() }
            Btn(t(if (c != null) "tx.save_ch" else "tx.save"), look = Look.Solid, modifier = Modifier.weight(1f), h = 52.dp) { save() }
        }
        BottomGap()
    }
}

// ── settling up ───────────────────────────────────────────────
@Composable
fun SettleSheet(pg: Page.Settle) {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val buzz = rememberBuzz()
    val held = remember { arrayOfNulls<Trip>(1) }; val x = sn.trip(pg.trip) ?: held[0] ?: return; held[0] = x
    if (pg.cost != null && remember { !x.canChange(pg.cost) }) { SeeCost(x, pg.cost, sn); return }
    val ctx = LocalContext.current; val to = x.mate(pg.to)?.takeIf { pg.cost == null && pg.from == x.me && x.cur == "INR" && it.upi.isNotEmpty() }
    val ty = remember { Typed(pg.amount) }; val col = if (pg.to == x.me) p.ok else p.text
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(t("tr.settle_t"))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Row(Modifier.rise(0).fillMaxWidth().padding(horizontal = 30.dp).padding(top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((i, id) in listOf(pg.from, pg.to).withIndex()) {
                if (i == 1) Flow(p.ok, Modifier.weight(1f).padding(horizontal = 12.dp).padding(bottom = 22.dp), 500)
                Column(Modifier.width(92.dp), horizontalAlignment = Alignment.CenterHorizontally) { Face(x.mate(id)?.name ?: "?", 56.dp); Tx(x.nameOf(id), Ty.smM, modifier = Modifier.padding(top = 7.dp), maxLines = 1) }
            }
        }
        AmountBox(ty, x.cur, col, true) { }
        Tx(t(if (to != null) "tr.upi_how" else "tr.settle_b"), Ty.xs, p.dim, Modifier.rise(2).fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 6.dp), align = TextAlign.Center)
        }
        PadArea(0, ty, 0) { }
        if (to != null) Row(Modifier.rise(6).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
            Btn(t("tr.upi_pay"), "phone", modifier = Modifier.weight(1f), h = 52.dp) { if (ty.value > 0) ctx.payUpi(to, ty.value, x.name) else { ty.no(); buzz.reject() } }
            Btn(t("tr.upi_copy"), h = 52.dp) { ctx.copyText(to.upi); buzz.confirm() }
        }
        Row(Modifier.rise(6).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
            if (pg.cost != null) ArmedIcon { Hub.removeCost(x, pg.cost); close() }
            Btn(t(if (pg.cost != null) "tx.save_ch" else "tr.mark_paid"), "check", Look.Solid, Modifier.weight(1f), 52.dp) {
                val v = ty.value; if (v <= 0) { ty.no(); buzz.reject(); return@Btn }
                Hub.addCost(x, Cost(pg.cost?.id ?: Hub.newId(), true, v, pg.cost?.note ?: "", "", pg.cost?.date ?: str(today()), pg.from, pg.to, emptyMap(), true, pg.cost?.at ?: System.currentTimeMillis()), pg.cost == null)
                buzz.confirm(); close()
            }
        }
        BottomGap()
    }
}

// ── making and changing a trip ────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditTripSheet(pg: Page.EditTrip) {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val fm = LocalFocusManager.current
    val held = remember { arrayOfNulls<Trip>(1) }; val x = pg.id?.let { sn.trip(it) } ?: held[0]; held[0] = x; if (pg.id != null && x == null) return
    var name by remember { mutableStateOf(x?.name ?: "") }; var look by remember { mutableIntStateOf(x?.look ?: 0) }; var typed by remember { mutableStateOf("") }
    val crew = remember { mutableStateListOf<String>() }; var miss by remember { mutableIntStateOf(0) }; val shake = rememberShake(miss); var who by remember { mutableIntStateOf(0) }
    val boss = x == null || x.boss; val first = remember { FocusRequester() }
    if (x == null) LaunchedEffect(Unit) { delay(260); first.requestFocus() }
    fun has(n: String) = crew.any { it.equals(n.trim(), true) } || x?.people?.any { it.name.equals(n.trim(), true) } == true
    fun add(n: String) { val v = n.trim(); if (v.isEmpty() || has(v)) return; if (x != null) Hub.addMate(x, v) else crew += v }
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(if (x == null) t("tr.new") else if (boss) t("tr.edit") else x.name)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp)) {
            if (!boss) Tx(t("tr.only_admin_s"), Ty.sm, p.muted, Modifier.rise(0).padding(horizontal = 18.dp))
            if (boss) Field(name, { name = it }, t("tr.name_ph"), Modifier.rise(0).padding(horizontal = 16.dp).fillMaxWidth().graphicsLayer { translationX = shake.value.dp.toPx() }.semantics { contentDescription = t("tr.name_ph") }, max = 60, focus = first)
            if (boss) Row(Modifier.rise(1).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(9.dp)) {
                for (i in 0 until SCENES) key(i) {
                    val on by animateFloatAsState(if (look == i) 1f else 0f, spring(.6f, 480f), label = "look"); val e = rememberEnter(ms = 1000, wait = 160 + i * 60); val run = remember { Animatable(1f) }
                    LaunchedEffect(look == i) { if (look == i) { run.snapTo(0f); run.animateTo(1f, tween(6000)) } }
                    Spacer(Modifier.semantics { contentDescription = t("tr.look", "n" to i + 1); selected = look == i }.tap { look = i; buzz.tick() }.size(98.dp, 66.dp).drawBehind { val o = 2.dp.toPx(); if (on > .01f) drawRoundRect(p.accent, cornerRadius = CornerRadius(15.dp.toPx()), style = Stroke(o * on.coerceAtLeast(0f)), topLeft = Offset(o / 2, o / 2), size = Size(size.width - o, size.height - o)) }
                        .padding(4.dp).clip(RoundedCornerShape(11.dp)).drawBehind { scene(i, p, e.value, run.value) })
                }
            }
            Tx(t(if (x == null) "tr.who_t" else "tr.people"), Ty.sm, p.muted, Modifier.rise(2).padding(start = 18.dp, top = 2.dp))
            if (boss) Box(Modifier.rise(2)) { WhoField(typed, who, { if (!it) { add(typed); typed = "" } }, { v -> val q = v.split(','); q.dropLast(1).forEach { add(it) }; typed = if (q.size > 1) q.last().trimStart() else v }) { n, _ -> add(n); buzz.tick() } }
            if (x == null) FlowRow(Modifier.rise(3).fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                Chip(t("tr.you"), true) { }
                for (n in crew.toList()) key(n) { Chip(n, true) { crew.remove(n); buzz.tick() } }
                val q = typed.trim().lowercase(); val known = (sn.trips.flatMap { r -> r.people.filter { it.id != r.me }.map { it.name } } + sn.lend.people.map { it.name }).distinctBy { it.lowercase() }
                for (n in known.filter { !has(it) && (q.isEmpty() || it.lowercase().contains(q)) }.take(8)) key("+$n") { Chip(n, false) { add(n); typed = ""; buzz.tick() } }
            } else Box(Modifier.rise(3)) { PeopleList(x) }
            if (x != null && boss) { val a = rememberAnchor(); val set = { Nav.open(Page.Limit(t("tr.budget"), t("tr.budget_s"), x.budget, emptyList(), t("goal.remove"), x.cur) { Hub.setTripBudget(x, it) }, a.rect, 13.dp, p.card2) }
                Row(Modifier.rise(3).padding(horizontal = 18.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) { Tx(t("tr.budget"), Ty.body); Tx(t("tr.budget_s"), Ty.xs, p.dim) }
                    Btn(if (x.budget > 0) cash(x.budget, x.cur) else t("x.set"), modifier = Modifier.anchor(a), onClick = set)
                }
            }
        }
        if (x != null && boss && !x.unclaimed) Btn(t(if (x.done) "tr.reopen" else "tr.finish"), if (x.done) "repeat" else "check", modifier = Modifier.padding(horizontal = 16.dp).padding(top = 6.dp).fillMaxWidth(), h = 48.dp) { Hub.closeTrip(x, !x.done); buzz.confirm(); close() }
        Row(Modifier.rise(4).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            if (x != null) if (boss && !x.mineToEnd) ArmedIcon(t("tr.leave_q"), "logout", t("tr.leave")) { close(); Hub.removeTrip(x) }
                else if (boss) ArmedIcon(t(if (x.shared) "tr.end_q" else "tx.confirm")) { close(); Hub.removeTrip(x) }
                else ArmedBtn(t("tr.leave"), t("tr.leave_q"), "logout", Modifier.weight(1f), 52.dp) { close(); Hub.removeTrip(x) }
            if (boss) Btn(t(if (x == null) "tr.create" else "tx.save_ch"), look = Look.Solid, modifier = Modifier.weight(1f), h = 52.dp) {
                add(typed); typed = ""
                if (name.isBlank()) { miss++; buzz.reject(); return@Btn }
                buzz.confirm(); close()
                if (x == null) Nav.open(Page.TripView(Hub.newTrip(name, look, crew.toList()).id)) else if (name.trim() != x.name || look != x.look) Hub.editTrip(x, name, look)
            }
        }
        BottomGap()
    }
}

// ── bringing friends in ───────────────────────────────────────
const val SITE = "https://chintanart.in/WIP/CVExpense/"

@Composable
fun InviteSheet(id: String) {
    val sn = rememberSnap(); val p = pal; val ctx = LocalContext.current; val buzz = rememberBuzz(); val close = LocalClose.current
    val held = remember { arrayOfNulls<Trip>(1) }; val x = sn.trip(id) ?: held[0] ?: return; held[0] = x
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(t("tr.invite_t"))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).fillMaxWidth().padding(horizontal = 18.dp).padding(top = 6.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val open = x.shared && !x.paused
            if (open) QrCode("$SITE?trip=${x.code}", 196.dp, Modifier.rise(1)) else Ring(x)
            Tx(t(if (!sn.cloud) "tr.need_acc" else if (x.shared && x.paused) "tr.paused_b" else if (x.shared) "tr.invite_qr" else "tr.invite_b"), Ty.body, p.muted, Modifier.rise(2).padding(top = 14.dp, bottom = 16.dp), align = TextAlign.Center)
            if (open) {
                val e = rememberEnter(x.code, 1100)
                Row(Modifier.rise(3).semantics { contentDescription = Trip.showCode(x.code) }.tap(t("tr.copy")) { ctx.copyText(Trip.showCode(x.code)); buzz.confirm() }.bg(p.card2, 14.dp).padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Trip.showCode(x.code).forEachIndexed { i, ch -> Tx("$ch", Ty.h2, if (ch == '-') p.dim else p.text, Modifier.padding(horizontal = 1.5.dp).graphicsLayer { val q = stagger(e.value, i, 11); alpha = q.coerceIn(0f, 1f); translationY = (1f - q) * 18.dp.toPx() }, maxLines = 1) }
                }
                Tx(t(if (x.ask) "tr.code_ask" else "tr.code_b"), Ty.xs, p.dim, Modifier.padding(top = 9.dp), align = TextAlign.Center)
            }
            if (x.shared && x.boss) Column(Modifier.rise(4).padding(top = 12.dp).fillMaxWidth()) {
                SetRow(t("tr.ask"), t("tr.ask_b")) { Toggle(x.ask, t("tr.ask")) { buzz.tick(); Hub.askFirst(x, it) } }
                SetRow(t("tr.pause"), t("tr.pause_b")) { Toggle(x.paused, t("tr.pause")) { buzz.tick(); Hub.pauseJoining(x, it) } }
                SetRow(t("tr.renew"), t("tr.renew_b")) { ArmedBtn(t("tr.renew_go"), t("tx.confirm"), null, h = 40.dp) { Hub.renewCode(x) } }
            }
        }
        val link = "$SITE?trip=${x.code}"
        Row(Modifier.rise(4).fillMaxWidth().padding(horizontal = 16.dp)) {
            if (!sn.cloud) Btn(t("s.sign_in"), "login", Look.Solid, Modifier.fillMaxWidth(), 52.dp) { close(); Nav.open(Page.Settings) }
            else if (x.shared && x.paused) { }
            else if (x.shared) Btn(t("tr.send"), "share", Look.Solid, Modifier.fillMaxWidth(), 52.dp) { ctx.shareText(t("tr.msg", "n" to x.name, "l" to link, "c" to Trip.showCode(x.code))) }
            else Btn(t(if (Hub.linking) "tr.making" else "tr.make"), if (Hub.linking) null else "link", Look.Solid, Modifier.fillMaxWidth(), 52.dp) { Hub.invite(x) { buzz.confirm() } }
        }
        BottomGap()
    }
}

/** Everybody around one table. */
@Composable
private fun Ring(x: Trip) {
    val p = pal; val e = rememberEnter(ms = 1200, wait = 140); val list = x.people.take(8)
    Box(Modifier.rise(1).size(172.dp, 132.dp), Alignment.Center) {
        Spacer(Modifier.size(172.dp, 132.dp).drawBehind { val r = Size(size.width * .7f, size.height * .66f); drawOval(p.line2, Offset((size.width - r.width) / 2, (size.height - r.height) / 2), r, style = Stroke(1.4.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(9f, 11f), e.value * 160f)), alpha = e.value) })
        Spacer(Modifier.size(58.dp, 46.dp).graphicsLayer { val s = stagger(e.value, 0, 3); scaleX = s; scaleY = s }.clip(RoundedCornerShape(13.dp)).drawBehind { scene(x.look, p, e.value) })
        list.forEachIndexed { i, m -> Box(Modifier.graphicsLayer { val g = (i.toFloat() / list.size + .75f) * 2 * PI.toFloat(); val q = stagger(e.value, i, list.size); translationX = cos(g) * 62.dp.toPx() * q; translationY = sin(g) * 46.dp.toPx() * q; scaleX = q; scaleY = q }.drawBehind { drawCircle(p.card) }.padding(2.dp)) { Face(m.name, 32.dp) } }
    }
}

@Composable
fun JoinSheet(pg: Page.Join) {
    val sn = rememberSnap(); val p = pal; val buzz = rememberBuzz(); val close = LocalClose.current; val fm = LocalFocusManager.current
    var code by remember { mutableStateOf(if (pg.code.isNotEmpty()) Trip.showCode(pg.code) else "") }; var miss by remember { mutableIntStateOf(0) }; val shake = rememberShake(miss); val e = rememberEnter(ms = 1300, wait = 100); val run = rememberRun(Unit)
    fun go() {
        val c = Trip.readCode(code); if (c == null) { miss++; buzz.reject(); return }
        fm.clearFocus(); Hub.join(c) { id -> buzz.confirm(); Hub.remember("join", ""); close(); if (id != null) Nav.open(Page.TripView(id)) else Hub.toast = ToastMsg(t("tr.asked"), ms = 8000) }
    }
    LaunchedEffect(Unit) { if (pg.code.isNotEmpty() && !sn.cloud) Hub.remember("join", pg.code) } // comes back after signing in
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(t("tr.join_t"))
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 12.dp)) {
            Spacer(Modifier.rise(0).fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).drawBehind { scene(3, p, e.value, run.value) })
            Tx(t(if (sn.cloud) "tr.join_b" else "tr.need_acc"), Ty.body, p.muted, Modifier.rise(1).padding(vertical = 14.dp, horizontal = 2.dp))
            Field(code, { code = it }, "ABCDE-12345", Modifier.rise(2).fillMaxWidth().graphicsLayer { translationX = shake.value.dp.toPx() }.semantics { contentDescription = t("tr.code") }, "link", max = 200) { if (sn.cloud) go() }
        }
        Row(Modifier.rise(3).fillMaxWidth().padding(horizontal = 16.dp)) {
            if (sn.cloud) Btn(t(if (Hub.linking) "tr.joining" else "tr.join_go"), look = Look.Solid, modifier = Modifier.fillMaxWidth(), h = 52.dp) { go() }
            else Btn(t("s.sign_in"), "login", Look.Solid, Modifier.fillMaxWidth(), 52.dp) { Trip.readCode(code)?.let { Hub.remember("join", it) }; close(); Nav.open(Page.Settings) }
        }
        BottomGap()
    }
}

fun android.content.Context.copyText(s: String) {
    getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("", s))
    if (android.os.Build.VERSION.SDK_INT < 33) Hub.toast = ToastMsg(t("tr.copied")) // newer phones show their own confirmation
}
