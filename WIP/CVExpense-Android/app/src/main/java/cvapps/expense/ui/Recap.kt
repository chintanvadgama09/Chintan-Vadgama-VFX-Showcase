package cvapps.expense.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cvapps.expense.data.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A month or a year told in a few screens. Everything in it is worked out from your own entries, on the spot. */
class Story(sn: Snap, val month: Int, val year: Boolean) {
    private val from = if (year) month / 12 * 12 else month; private val to = if (year) month else month
    val list = sn.txns.filter { it.mi in from..to && it.day <= sn.a.t }
    private val outs = list.filter { !it.income }
    val total = outs.sumOf { it.amount }; val income = list.sumOf { if (it.income) it.amount else 0.0 }; val n = outs.size
    val cats: List<Pair<Cat, Double>> = outs.groupBy { it.category }.map { (k, v) -> sn.s.cat(k) to v.sumOf { it.amount } }.sortedByDescending { it.second }
    /** The name that comes up most. */
    val often: Triple<String, Int, Double>? = outs.filter { it.note.isNotBlank() }.groupBy { it.note.trim().lowercase() }.values.filter { it.size > 2 }.maxWithOrNull(compareBy<List<Txn>> { it.size }.thenBy { l -> l.sumOf { it.amount } })?.let { Triple(it[0].note.trim(), it.size, it.sumOf { x -> x.amount }) }
    val biggest = outs.maxByOrNull { it.amount }
    /** One bar per day of the month, or per month of the year. */
    val bars: DoubleArray = DoubleArray(if (year) 12 else daysIn(month)).also { b -> for (x in outs) b[if (year) x.mi - from else x.dom - 1] += x.amount }
    val peak = bars.indices.maxByOrNull { bars[it] } ?: 0
    private val first = outs.minOfOrNull { it.day } ?: sn.a.t
    private val days = maxOf(first, firstDay(from))..minOf(sn.a.t, firstDay(to) + daysIn(to) - 1)
    val quiet: Int = outs.mapTo(HashSet()) { it.day }.let { on -> days.count { it !in on } }
    val budget = if (year) 0.0 else sn.a.past.firstOrNull { it.m == month }?.budget ?: sn.a.budget
    /** The month is over, so what it had left is part of the total balance. */
    val over = !year && month < sn.a.m
    val title = if (year) "${month / 12}" else monthOnly(month)
    val enough get() = n >= 8 && cats.isNotEmpty()
}

/** Offered at the end of a month and around New Year. */
@Composable
fun RecapCard(sn: Snap) {
    val dom = dateOf(sn.a.t).dayOfMonth; val newYear = sn.a.m % 12 == 11 && dom >= 20 || sn.a.m % 12 == 0 && dom <= 12
    val m = if (newYear) (if (sn.a.m % 12 == 11) sn.a.m else sn.a.m - 1) else if (sn.a.daysLeft <= 4) sn.a.m else if (dom <= 5) sn.a.m - 1 else return
    val id = "recap:$m${if (newYear) "y" else ""}"; var hid by remember(id) { mutableStateOf(cvapps.expense.Hub.recall(id, "") == "x") }
    if (hid) return
    val s = remember(sn.txns, m, newYear) { Story(sn, m, newYear) }; if (!s.enough) return
    val p = pal; val a = rememberAnchor(); val e = rememberEnter(ms = 1600, wait = 250)
    Row(Modifier.anchor(a).tap { Nav.open(Page.Recap(m, newYear), a.rect, CardR, p.accent) }.fillMaxWidth().drawBehind {
        rr(p.accent, CardR.toPx()) // the shape of the period itself, as a quiet pattern
        val w = size.width * .46f; val bw = w / s.bars.size; val top = s.bars.max().coerceAtLeast(1.0)
        for (i in s.bars.indices) { val h = (size.height * .72f * (s.bars[i] / top) * stagger(e.value, i, s.bars.size)).toFloat(); if (h > 0) rr(p.accentInk, 2.dp.toPx(), Offset(size.width - w - 40.dp.toPx() + i * bw, size.height - h), Size(bw * .68f, h + 1), .16f) }
    }.padding(start = dims.pad, top = 14.dp, bottom = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Tx(t("rc.your", "p" to s.title), Ty.h3, p.accentInk, maxLines = 1); Tx(t("rc.card"), Ty.sm, p.accentInk.copy(alpha = .75f), maxLines = 1) }
        IconBtn("x", t("c.close"), tint = p.accentInk, iconSize = 18.dp) { hid = true; cvapps.expense.Hub.remember(id, "x") }
    }
}

@Composable
fun RecapPage(pg: Page.Recap) {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val ctx = LocalContext.current; val cur = sn.cur
    val s = remember { Story(sn, pg.month, pg.year) }
    val slides = remember { buildList { add(0); if (s.cats.size > 1) add(1); if (s.often != null) add(2); if (s.biggest != null) add(3); add(4) } }
    var at by remember { mutableIntStateOf(0) }; var held by remember { mutableStateOf(false) }; val bar = remember { Animatable(0f) }
    LaunchedEffect(at) { bar.snapTo(0f) }
    LaunchedEffect(at, held) { if (!held) { bar.animateTo(1f, tween(((1f - bar.value) * 6500).toInt(), easing = LinearEasing)); if (at < slides.lastIndex) at++ } }
    fun step(d: Int) { val to = (at + d).coerceIn(0, slides.lastIndex); if (to != at) { at = to; buzz.tick() } }
    val drift = rememberEnter(ms = 40000)
    Box(Modifier.fillMaxSize().drawBehind { // two slow lights behind everything
        val g = drift.value * 9f + at * .7f
        for (i in 0..1) { val c = Offset(size.width * (.5f + .42f * cos(g + i * PI.toFloat())), size.height * (.42f + .3f * sin(g * .8f + i * 2.4f))); val r = size.width * (.85f - .2f * i); drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = if (p.dark) .26f else .2f), p.accent.copy(alpha = 0f)), c, r), r, c) }
    }.semantics { onClick { step(1); true } }.pointerInput(Unit) {
        awaitEachGesture { // left third goes back, the rest goes on, holding pauses
            val d = awaitFirstDown(); val t0 = d.uptimeMillis; held = true; val up = waitForUpOrCancellation(); held = false
            if (up != null && up.uptimeMillis - t0 < 260) step(if (d.position.x < size.width * .32f) -1 else 1)
        }
    }, Alignment.TopCenter) {
        AnimatedContent(slides[at], transitionSpec = { (fadeIn(tween(360, 90)) + scaleIn(spring(.8f, 220f), .92f)) togetherWith (fadeOut(tween(170)) + scaleOut(tween(220), 1.05f)) }, label = "slide") { k ->
            Column(Modifier.widthIn(max = MaxW).fillMaxSize().padding(horizontal = 24.dp).padding(top = 110.dp, bottom = 70.dp), Arrangement.Center) {
                when (k) { 0 -> Opening(s, cur, sn); 1 -> Where(s, cur); 2 -> Often(s, cur); 3 -> Peak(s, cur); else -> Ending(s, cur) { ctx.shareText(s.text(cur)) } }
            }
        }
        Column(Modifier.statusBarsPadding().widthIn(max = MaxW).fillMaxWidth().padding(horizontal = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(5.dp)) { for (i in slides.indices) Spacer(Modifier.weight(1f).height(3.dp).drawBehind { rr(p.text, 9f, alpha = .2f); val q = if (i < at) 1f else if (i == at) bar.value else 0f; if (q > 0f) rr(p.text, 9f, sz = Size(size.width * q, size.height)) }) }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Tx(t("rc.your", "p" to s.title), Ty.smM, p.muted, Modifier.padding(start = 4.dp), maxLines = 1); IconBtn("x", t("c.close"), size = 44.dp, tint = p.text, onClick = close) }
        }
    }
}
private fun Story.text(cur: String) = buildString {
    append(t("rc.your", "p" to title)).append('\n'); append(t("rc.sh_total", "v" to money(total, cur, dec = 0), "n" to n)).append('\n')
    cats.firstOrNull()?.let { append(t("rc.sh_top", "c" to it.first.name, "p" to Math.round(it.second / total * 100))).append('\n') }
    often?.let { append(t("rc.sh_often", "n" to it.first, "k" to it.second)).append('\n') }
    if (quiet > 0) append(t("rc.sh_quiet", "n" to quiet))
}.trim()

@Composable private fun Line(i: Int, wait: Int = 0, content: @Composable () -> Unit) { val e = rememberEnter(ms = 700, wait = 120 + i * 130 + wait); Box(Modifier.graphicsLayer { val q = e.value; alpha = q; translationY = (1f - q) * 38.dp.toPx() }) { content() } }

@Composable
private fun ColumnScope.Opening(s: Story, cur: String, sn: Snap) {
    val p = pal; val e = rememberEnter(ms = 1900, wait = 100); val shown = s.cats.take(7)
    // the kinds of things you spent on, flying out from the middle
    Spacer(Modifier.fillMaxWidth().height(210.dp).drawBehind {
        val c = Offset(size.width / 2, size.height / 2)
        shown.forEachIndexed { i, (k, v) ->
            val q = stagger(e.value, i, shown.size); val g = i * 2.4f + 4.2f + e.value * .5f; val d = (if (i == 0) 0f else (58 + (i % 3) * 22).dp.toPx()) * q; val r = (22 + 26 * (v / s.cats[0].second)).toFloat().dp.toPx() * q.coerceAtLeast(0f)
            val o = c + Offset(cos(g) * d * 1.35f, sin(g) * d * .8f); val col = p.tint(k.color)
            drawCircle(lerp(p.card, col, if (p.dark) .24f else .18f), r, o); val z = r * .95f; if (z > 1f) icon(k.icon, col, z, Offset(o.x - z / 2, o.y - z / 2), 1.8f)
        }
    })
    Line(1) { Tx(t(if (s.year) "rc.o_year" else "rc.o_month", "p" to s.title), Ty.h2, p.muted) }
    Line(2) { Figure(num(s.total, cur, compact = s.total >= 1e7, dec = 0), cur, Ty.hero, wait = 420) }
    Line(3) { Tx(t("rc.o_n", "n" to s.n), Ty.h3, p.muted, Modifier.padding(top = 6.dp)) }
}

@Composable
private fun ColumnScope.Where(s: Story, cur: String) {
    val p = pal; val top = s.cats[0]; val e = rememberEnter(ms = 1500, wait = 500)
    Line(0) { Tx(t("rc.w", "c" to top.first.name), Ty.h1) }
    Line(1) { Tx(t("rc.w_b", "p" to Math.round(top.second / s.total * 100)), Ty.h3, p.muted, Modifier.padding(top = 6.dp, bottom = 26.dp)) }
    s.cats.take(5).forEachIndexed { i, (k, v) -> Line(2 + i) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) { Icon(k.icon, p.tint(k.color), 18.dp); Spacer(Modifier.width(10.dp)); Tx(k.name, Ty.bodyM, modifier = Modifier.weight(1f), maxLines = 1); Tx(money(v, cur, dec = 0), Ty.bodyM, p.muted, maxLines = 1) }
            Spacer(Modifier.fillMaxWidth().height(if (i == 0) 16.dp else 10.dp).drawBehind { rr(p.text, size.height / 2, alpha = .08f); val w = (size.width * v / top.second * stagger(e.value, i, 5)).toFloat(); if (w > size.height) rr(if (i == 0) p.accent else p.text, size.height / 2, sz = Size(w, size.height), alpha = if (i == 0) 1f else .75f - .12f * i) })
        }
    } }
}

@Composable
private fun ColumnScope.Often(s: Story, cur: String) {
    val p = pal; val (name, n, sum) = s.often!!; val e = rememberEnter(ms = 2200, wait = 300); val show = n.coerceAtMost(60)
    // one stamp for every single time
    Spacer(Modifier.fillMaxWidth().height(200.dp).drawBehind {
        val cols = if (show <= 12) 6 else if (show <= 28) 7 else 10; val g = size.width / cols; val r = g * .33f; val rows = (show + cols - 1) / cols; val y0 = size.height - rows * g
        for (i in 0 until show) { val q = stagger(e.value, i, show, 1.1f); if (q <= 0f) continue; val o = Offset(g * (i % cols + .5f), y0 + g * (i / cols + .5f)); drawCircle(if (i == show - 1) p.accent else p.text, r * q.coerceAtLeast(0f), o, alpha = if (i == show - 1) 1f else .14f + .5f * i / show) }
    })
    Line(2) { Tx(name, Ty.h1, modifier = Modifier.padding(top = 26.dp), maxLines = 2) }
    Line(3) { Tx(t("rc.of", "n" to n), Ty.h2, p.accent, Modifier.padding(top = 4.dp)) }
    Line(4) { Tx(t("rc.of_b", "v" to money(sum, cur, dec = 0)), Ty.h3, p.muted, Modifier.padding(top = 4.dp)) }
}

@Composable
private fun ColumnScope.Peak(s: Story, cur: String) {
    val p = pal; val e = rememberEnter(ms = 1500, wait = 250); val x = s.biggest!!; val top = s.bars.max().coerceAtLeast(1.0)
    Spacer(Modifier.fillMaxWidth().height(190.dp).drawBehind {
        val n = s.bars.size; val g = size.width / n; val w = (g * .66f)
        for (i in 0 until n) { val h = (size.height * (s.bars[i] / top) * stagger(e.value, i, n)).toFloat().coerceAtLeast(3.dp.toPx() * e.value); rr(if (i == s.peak) p.accent else p.text, minOf(w / 2, 5.dp.toPx()), Offset(i * g + (g - w) / 2, size.height - h), Size(w, h), if (i == s.peak) 1f else .2f) }
    })
    Line(2) { Tx(if (s.year) t("rc.p_year", "m" to monthOnly(s.month / 12 * 12 + s.peak)) else t("rc.p_month", "d" to fmtDay(firstDay(s.month) + s.peak)), Ty.h1, modifier = Modifier.padding(top = 26.dp)) }
    Line(3) { Tx(t("rc.p_v", "v" to money(s.bars[s.peak], cur, dec = 0)), Ty.h3, p.muted, Modifier.padding(top = 6.dp)) }
    if (x.note.isNotEmpty()) Line(4) { Tx(t("rc.p_big", "n" to x.note, "v" to money(x.amount, cur, dec = 0)), Ty.h3, p.muted, Modifier.padding(top = 6.dp)) }
}

@Composable
private fun ColumnScope.Ending(s: Story, cur: String, onShare: () -> Unit) {
    val p = pal; val e = rememberEnter(ms = 1300, wait = 200); val left = if (s.budget > 0) s.budget - s.total else s.income - s.total; val good = left > 0 && (s.budget > 0 || s.income > 0)
    LaunchedEffect(Unit) { if (good) { kotlinx.coroutines.delay(500); cvapps.expense.Hub.cheer() } }
    Spacer(Modifier.size(104.dp).drawBehind { val r = size.width / 2; drawCircle(p.accent, r * stagger(e.value, 0, 2)); val z = r * 1.05f; iconDrawn(if (good) "check" else "spark", p.accentInk, z, Offset(r - z / 2, r - z / 2), 2.2f, ((e.value - .35f) / .65f).coerceIn(0f, 1f)) })
    Line(1) { Tx(t("rc.e_quiet", "n" to s.quiet), Ty.h1, modifier = Modifier.padding(top = 28.dp)) }
    if (good || s.budget > 0) Line(2) { Tx(t(if (s.budget > 0) (if (left >= 0) "rc.e_under" else "rc.e_over") else "rc.e_kept", "v" to money(abs(left), cur, dec = 0)), Ty.h3, p.muted, Modifier.padding(top = 8.dp)) }
    if (s.over && s.budget > 0 && left > 0) Line(2) { Tx(t("rc.e_carry"), Ty.sm, p.dim, Modifier.padding(top = 3.dp)) }
    Line(3) { Btn(t("rc.share"), "share", Look.Solid, Modifier.padding(top = 30.dp).fillMaxWidth(), 54.dp, onShare) }
}
