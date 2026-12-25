package cvapps.expense.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import cvapps.expense.Hub
import kotlinx.coroutines.delay
import kotlin.math.max
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import cvapps.expense.data.*
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Everything worth looking into, in three parts: one month, the budget, and the longer run. */
@Composable
fun InsightsTab() {
    val sn = rememberSnap()
    var month by remember { mutableIntStateOf(sn.a.m) }
    // the twelve months on the chart stay put while you scrub inside them, and only move when you go past an edge
    var end by remember { mutableIntStateOf(sn.a.m) }
    if (month > end) end = month else if (month < end - 11) end = month + 11
    val part = Nav.part
    TabPage(Tab.Insights, if (part == 0) longMonth(month) else t(if (part == 1) "in.budget" else "in.trends"), top = part) {
        Seg(listOf(0 to t("in.month"), 1 to t("in.budget"), 2 to t("in.trends")), part, Modifier.reveal("a.seg").padding(top = 4.dp, bottom = 4.dp).fillMaxWidth(), true) { Nav.part = it }
        AnimatedContent(part, transitionSpec = {
            val d = if (targetState > initialState) 1 else -1
            (slideInHorizontally(spring(.86f, 330f)) { it / 4 * d } + fadeIn(tween(240, 50))) togetherWith (slideOutHorizontally(spring(1f, 420f)) { -it / 5 * d } + fadeOut(tween(110))) using null
        }, contentAlignment = Alignment.TopCenter, label = "part") { k ->
            val stage = rememberStage(8)
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(dims.gap)) {
                when (k) {
                    0 -> {
                        val now = month == sn.a.m; val upTo = if (now) sn.a.dayN else 31
                        val m = remember(sn.txns, month, sn.a.t) { monthStats(sn.txns, month) }
                        val prev = remember(sn.txns, month, sn.a.t) { monthStats(sn.txns, month - 1, upTo) }
                        MonthHead(month, longMonth(month)) { month += it }
                        Stats(sn, m, prev, month)
                        if (stage > 2) Seen("a.cat", 3) { ByCat(sn, m, month) }
                        if (stage > 3) Seen("a.heat", 4) { Heat(sn, m, month) }
                        if (stage > 4) Seen("a.shift", 5) { Shifts(sn, m, prev, now, upTo) }
                        if (stage > 5) Seen("a.pay", 6) { Methods(sn, m, month) }
                        if (stage > 6) Seen("a.dow", 6) { Weekdays(sn, m, month) }
                    }
                    1 -> {
                        Column(Modifier.padding(start = 4.dp, top = 6.dp, bottom = 8.dp)) {
                            Tx(longMonth(sn.a.m), Ty.h1, maxLines = 1)
                            Tx(if (sn.a.daysLeft == 1) t("b.day_left") else t("b.days_left", "n" to sn.a.daysLeft), Ty.body, pal.muted)
                        }
                        Seen("b.hero", 1) { BudgetCard(sn) }
                        if (stage > 2) Seen("b.pace", 2) { PaceCard(sn) }
                        if (stage > 3) Seen("b.rate", 3) { RatingCard(sn) }
                        if (stage > 4) Limits(sn)
                    }
                    else -> {
                        Seen("t.spend", 1) { SpendingCard(sn) }
                        if (stage > 2) Seen("t.trend", 2) { Trend(sn, month, end) { month = it; Nav.part = 0 } }
                        if (stage > 3) Seen("t.ins", 3) { InsightCard(sn) }
                    }
                }
            }
        }
    }
}

@Composable
fun Kpi(title: String, value: String, cur: String?, note: String, now: Double = 0.0, before: Double = 0.0, goodUp: Boolean = false, unit: String = "", wait: Int = 0,
        spark: List<Double>? = null, sparkOn: Color = pal.accent, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, foot: (@Composable () -> Unit)? = null) {
    Column(modifier.then(if (onClick != null) Modifier.tap(onClick = onClick) else Modifier).card(pal).padding(dims.pad).heightAtLeast(0.dp)) {
        Tx(title, Ty.sm, pal.muted, maxLines = 1)
        Figure(value, cur, Ty.fig, wait = wait, modifier = Modifier.padding(top = 5.dp), unit = unit)
        Spacer(Modifier.weight(1f).height(10.dp))
        if (foot != null) foot() else Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                if (before > 0) { Delta(now, before, goodUp); Spacer(Modifier.height(2.dp)) }
                Tx(note, Ty.xs, pal.dim, maxLines = 2)
            }
            if (spark != null) { Spacer(Modifier.width(8.dp)); Spark(spark, sparkOn) }
        }
    }
}

@Composable
private fun Stats(sn: Snap, m: MonthStats, p: MonthStats, month: Int) {
    val c = sn.cur
    val (inc, out) = remember(sn.txns, month) { monthTotals(sn.txns, month, 8) }
    @Composable fun was(v: Double) = if (v > 0) t("a.shift_sub", "m" to "${money(v, c, dec = 0)} · ${monName(p.m)}") else t("a.no_last")
    Grid(2, dims.gap) {
        Kpi(t("a.spent"), fig(m.out, c), c, was(p.out), m.out, p.out, spark = out.toList(), modifier = Modifier.reveal("a.1", 1), onClick = { Nav.openMonth(month, type = "expense") })
        Kpi(t("tx.income"), fig(m.inc, c), c, was(p.inc), m.inc, p.inc, true, wait = 60, spark = inc.toList(), sparkOn = pal.text, modifier = Modifier.reveal("a.2", 2), onClick = { Nav.openMonth(month, type = "income") })
        val rate = if (m.inc > 0) Math.round((m.inc - m.out) / m.inc * 100) else 0
        Kpi(t("a.saved_l"), if (m.inc > 0) rate.toString().replace('-', '−') else "—", null, if (m.inc > 0) money(m.inc - m.out, c, dec = 0) else t("a.log_inc"), unit = if (m.inc > 0) "%" else "", wait = 120, spark = List(8) { max(0.0, inc[it] - out[it]) }, sparkOn = pal.text, modifier = Modifier.reveal("a.3", 3), onClick = { Nav.openMonth(month) })
        Kpi(t("a.avg"), fig(Math.round(m.avg).toDouble(), c), c, t("a.zero_of", "v" to m.zero, "n" to m.elapsed), wait = 180, modifier = Modifier.reveal("a.4", 4))
    }
}

@Composable
private fun Trend(sn: Snap, month: Int, end: Int, onMonth: (Int) -> Unit) {
    val c = sn.cur
    val (inc, out) = remember(sn.txns, end) { monthTotals(sn.txns, end, 12) }
    var on by remember(month, end) { mutableIntStateOf(month - end + 11) }
    Card {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Tx(t("a.trend"), Ty.body, pal.muted, Modifier.weight(1f, fill = false), maxLines = 1)
            Row { Key(pal.grey, t("tx.income"), square = true); Spacer(Modifier.width(14.dp)); Key(pal.accent, t("a.spent"), square = true) }
        }
        val mi = end - 11 + on
        Tx("${fmtMonth(mi)} · ${t("a.in")} ${money(inc[on], c, dec = 0)} · ${t("a.out")} ${money(out[on], c, dec = 0)}", Ty.mono, pal.dim, Modifier.padding(top = 4.dp, bottom = 10.dp), maxLines = 1)
        TrendChart(inc, out, List(12) { monName(end - 11 + it) }, on, 220.dp, t("a.trend"), { short(it, c) }, { on = it }) { on = it; onMonth(end - 11 + it) }
    }
}

// ── how you paid ──────────────────────────────────────────────
@Composable
private fun Methods(sn: Snap, m: MonthStats, month: Int) {
    val p = pal; val c = sn.cur; val total = if (m.out > 0) m.out else 1.0
    val hatch = rememberHatch(p.dim.copy(alpha = .6f))
    val cols = listOf(p.accent, p.text, p.grey, p.barA, p.card3)
    fun col(i: Int) = cols[i.coerceAtMost(4)]
    val e = rememberEnter(ms = 900, wait = 100)
    // each share glides to its new size when the month changes
    val w = remember { List(5) { Animatable(0f) } }
    LaunchedEffect(m) { w.forEachIndexed { i, a -> launch { a.animateTo(((m.methods.getOrNull(i)?.v ?: 0.0) / total).toFloat(), spring(.85f, 220f)) } } }
    Card {
        Tx(t("a.methods"), Ty.body, p.muted)
        Spacer(Modifier.padding(top = 12.dp, bottom = 6.dp).fillMaxWidth().height(34.dp).drawBehind {
            val r = 9.dp.toPx(); val g = 3.dp.toPx(); var x = 0f
            if (m.methods.isEmpty()) { rr(p.card2, r); drawRoundRect(hatch, cornerRadius = CornerRadius(r)) }
            val sum = w.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(.0001f)
            for (i in 0..4) { val ww = w[i].value / sum * (size.width + g) * e.value - g; if (ww > 1f && m.methods.isNotEmpty()) { rr(col(i), minOf(r, ww / 2), Offset(x, 0f), Size(ww, size.height)); x += ww + g } }
        })
        if (m.methods.isEmpty()) None(t("a.no_spend", "m" to fmtMonth(month)))
        m.methods.forEachIndexed { i, k ->
            Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(10.dp).bg(col(i), 3.dp)); Spacer(Modifier.width(10.dp))
                Tx(methodName(k.id).ifEmpty { t("a.other_m") }, Ty.body, modifier = Modifier.weight(1f), maxLines = 1)
                Tx("${Math.round(k.v / total * 100)}%", Ty.sm, p.dim); Spacer(Modifier.width(12.dp)); Tx(money(k.v, c, dec = 0), Ty.bodyM)
            }
        }
    }
}

// ── categories, ranked ────────────────────────────────────────
@Composable
private fun ByCat(sn: Snap, m: MonthStats, month: Int) {
    val p = pal; val c = sn.cur; val top = m.cats.firstOrNull()?.v ?: 1.0
    Card {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.SpaceBetween) { Tx(t("a.bycat"), Ty.body, p.muted); if (m.cats.isNotEmpty()) Tx(t("a.ncats", "n" to m.cats.size), Ty.sm, p.dim) }
        if (m.cats.isEmpty()) None(t("a.no_spend", "m" to fmtMonth(month)))
        m.cats.take(10).forEachIndexed { i, k -> androidx.compose.runtime.key(i) {
            val cat = sn.s.cat(k.id); val b = sn.s.catBudgets[k.id] ?: 0.0
            Row(Modifier.tap { Nav.openMonth(month, k.id) }.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CatIcon(cat, 36.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Tx(cat.name, Ty.body, modifier = Modifier.weight(1f, fill = false), maxLines = 1)
                            Tx(if (b > 0) t("a.pct_b", "p" to Math.round(k.v / b * 100)) else "${Math.round(k.v / m.out * 100)}%", Ty.xs, p.dim, Modifier.padding(horizontal = 8.dp), maxLines = 1)
                        }
                        Tx(money(k.v, c, dec = 0), Ty.bodyM)
                    }
                    Spacer(Modifier.height(7.dp))
                    Track((k.v / top).toFloat(), if (i == 0) p.accent else p.grey, back = p.card2, wait = 150 + i * 45)
                }
            }
        } }
    }
}

// ── daily heatmap ─────────────────────────────────────────────
@Composable
private fun Heat(sn: Snap, m: MonthStats, month: Int) {
    val p = pal; val c = sn.cur
    val offset = (dow(firstDay(month)) + 6) % 7 // Monday first
    val today = if (month == sn.a.m) sn.a.dayN - 1 else -1
    var sel by remember(month) { mutableIntStateOf(-1) }
    val h1 = rememberHatch(p.accent.copy(alpha = .42f), 3.dp); val h2 = rememberHatch(p.accent.copy(alpha = .75f), 2.4.dp, 1.2.dp)
    Card {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Tx(t("a.heat"), Ty.body, p.muted, Modifier.weight(1f, fill = false), maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tx(t("a.less"), Ty.xs, p.dim)
                Spacer(Modifier.padding(horizontal = 7.dp).size(76.dp, 12.dp).drawBehind {
                    for (i in 0..4) { val o = Offset(i * 16.dp.toPx(), 0f); val s = Size(12.dp.toPx(), 12.dp.toPx()); val r = 3.5.dp.toPx()
                        rr(if (i == 4) p.accent else if (i == 3) lerp(p.card, p.accent, .62f) else p.card3, r, o, s)
                        if (i == 1 || i == 2) drawRoundRect(if (i == 1) h1 else h2, o, s, CornerRadius(r)) }
                })
                Tx(t("a.more"), Ty.xs, p.dim)
            }
        }
        // the line under the title names the day you touched
        val d = if (sel >= 0) sel else m.maxIdx
        Row(Modifier.padding(top = 4.dp, bottom = 12.dp).then(if (d >= 0) Modifier.tap { Nav.openDay(firstDay(month) + d) } else Modifier), verticalAlignment = Alignment.CenterVertically) {
            Tx(if (d < 0) t("a.no_spend", "m" to fmtMonth(month)) else if (sel < 0) t("a.peak", "v" to money(m.maxDay, c, dec = 0), "d" to "${d + 1} ${monName(month)}") else "${d + 1} ${monName(month)} · ${money(m.perDay[d], c)}", Ty.mono, if (sel >= 0) p.text else p.dim)
            if (d >= 0) Icon("chevR", p.dim, 14.dp)
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) { for (i in listOf(1, 2, 3, 4, 5, 6, 0)) Tx(Lang.loc.dow[i], Ty.xs, p.dim, Modifier.weight(1f).padding(start = 7.dp), maxLines = 1) }
        HeatMap(m.perDay, offset, today, sel, t("a.heat"), onSel = { sel = it }) { Nav.openDay(firstDay(month) + it) }
    }
}

// ── what moved against last month ─────────────────────────────
@Composable
private fun Shifts(sn: Snap, m: MonthStats, q: MonthStats, now: Boolean, upTo: Int) {
    val p = pal; val c = sn.cur
    val moves = remember(m, q) {
        if (q.out <= 0) emptyList() else {
            val was = q.cats.associate { it.id to it.v }; val cur = m.cats.associate { it.id to it.v }
            (was.keys + cur.keys).map { it to ((cur[it] ?: 0.0) - (was[it] ?: 0.0)) }.filter { abs(it.second) >= .5 }.sortedByDescending { abs(it.second) }.take(7)
        }
    }
    val span = moves.maxOfOrNull { abs(it.second) } ?: 1.0
    Card {
        CardHead(t("a.shift"), if (now) t("a.shift_td", "m" to fmtMonth(q.m), "n" to upTo) else t("a.shift_sub", "m" to fmtMonth(q.m)))
        Spacer(Modifier.height(10.dp))
        if (moves.isEmpty()) { None(t("a.no_last")); return@Card }
        moves.forEachIndexed { i, (id, d) -> androidx.compose.runtime.key(i) {
            val up = d > 0
            Column(Modifier.tap { Nav.openMonth(m.m, id) }.fillMaxWidth().padding(vertical = 7.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Tx(sn.s.cat(id).name, Ty.sm, p.muted, Modifier.weight(1f, fill = false), maxLines = 1); Tx((if (up) "+" else "") + money(d, c, dec = 0), Ty.smM, if (up) p.text else p.ok) }
                Spacer(Modifier.height(6.dp))
                Diverge((d / span).toFloat(), if (up) p.accent else p.grey, 120 + i * 45)
            }
        } }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) { Tx("← " + t("a.shift_less"), Ty.xs, p.dim); Tx(t("a.shift_more") + " →", Ty.xs, p.dim) }
    }
}

@Composable
private fun Diverge(v: Float, color: Color, wait: Int) {
    val p = pal; val active = LocalActive.current.value
    val a = remember { Animatable(0f) }
    LaunchedEffect(v, active) { if (active) { if (a.value == 0f) kotlinx.coroutines.delay(wait.toLong()); a.animateTo(v, spring(.8f, 180f)) } }
    Spacer(Modifier.fillMaxWidth().height(9.dp).drawBehind {
        val mid = size.width / 2; val w = mid * abs(a.value); val r = 3.dp.toPx()
        rr(p.card2, r); if (w > .5f) rr(color, r, Offset(if (a.value < 0) mid - w else mid, 0f), Size(w, size.height))
        drawLine(p.line2, Offset(mid, -3.dp.toPx()), Offset(mid, size.height + 3.dp.toPx()), 1.dp.toPx())
    })
}

@Composable
private fun Weekdays(sn: Snap, m: MonthStats, month: Int) {
    val c = sn.cur
    val data = remember(m, Lang.idx) { listOf(1, 2, 3, 4, 5, 6, 0).map { Pt(it, m.dow[it], Lang.loc.dow[it], Lang.loc.dowPl[it]) } }
    Card {
        Tx(t("a.dow"), Ty.body, pal.muted, maxLines = 1); Spacer(Modifier.height(4.dp))
        Box { BarChart(data, 210.dp, t("a.dow"), { money(it, c, dec = 0) }, { short(it, c) }, 3) }
    }
}

// ── spending ──────────────────────────────────────────────────
@Composable
private fun SpendingCard(sn: Snap) {
    val c = sn.cur; val range = Hub.range
    val data = remember(sn.txns, range, Lang.idx, sn.a.t) { series(sn.txns, range) }
    val total = remember(data) { data.sumOf { it.v } }
    val days = if (range == "7D") 7 else if (range == "30D") 30 else 0
    val prev = remember(sn.txns, range) { if (days > 0) prevTotal(sn.txns, range) else 0.0 }
    Card {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Tx(t("d.spending"), Ty.body, pal.muted, maxLines = 1)
            Seg(listOf("7D" to "7D", "30D" to "30D", "6M" to "6M", "12M" to "12M"), range) { Hub.chooseRange(it) }
        }
        Figure(num(total, c, compact = total >= 1e7, dec = 0), c, Ty.figLg, modifier = Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 4.dp, bottom = 6.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
            if (prev > 0) { Delta(total, prev); Tx(t("d.vs_prev"), Ty.sm, pal.dim, maxLines = 1); Tx("·", Ty.sm, pal.dim) }
            Tx(if (days > 0) t("d.avg_d", "v" to money(total / days, c, dec = 0)) else t("d.avg_m", "v" to money(total / data.size, c, dec = 0)), Ty.sm, pal.dim, maxLines = 1)
        }
        BarChart(data, 250.dp, t("d.spending"), { money(it, c) }, { short(it, c) }) { if (days > 0) Nav.openDay(it.key) else Nav.openMonth(it.key, type = "expense") }
    }
}

@Composable
fun RateDial(r: Rating?, size: androidx.compose.ui.unit.Dp, label: String) = Dial(((r?.score ?: 0.0) / 5).toFloat(), pal.level(r?.level), size) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Odo(r?.text ?: "—", if (size > 160.dp) Ty.dial else Ty.figLg, pal.text, wait = 120)
        Tx(label, Ty.sm, if (r == null) pal.dim else pal.level(r.level).let { if (it == pal.text) pal.muted else if (r.level == 3) pal.warn else it }, Modifier.width(size * .62f), maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun Kv(label: String, value: String, color: Color = pal.text, modifier: Modifier = Modifier) = Column(modifier) {
    Tx(label, Ty.xs, pal.dim, maxLines = 1); Spacer(Modifier.height(1.dp)); Odo(value, Ty.btn, color)
}

// ── month pace ────────────────────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaceCard(sn: Snap) {
    val a = sn.a; val c = sn.cur
    val lines = remember(sn, Lang.idx) {
        val (now, last) = pace(sn.txns, a); val r = a.rating
        Lines(max(a.dim, last.size), now, if (last.last() > 0) last else null, if (r != null && a.daysLeft > 1) r.proj.toFloat() else null,
            if (a.budget > 0) a.budget.toFloat() else null, "${t("r.budget")} ${short(a.budget, c)}")
    }
    Card {
        CardHead(t("d.pace"), t("d.pace_sub"))
        FlowRow(Modifier.padding(top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(16.dp)) {
            Key(pal.accent, t("d.this_m")); if (lines.ref != null) Key(pal.grey, t("d.last_m")); if (lines.proj != null) Key(pal.accent, t("b.proj"), dashed = true)
        }
        LineChart(lines, 230.dp, t("d.pace"), t("d.this_m"), t("d.last_m"), { t("d.day", "n" to it + 1) }, { money(it, c, dec = 0) }, { short(it, c) })
    }
}

// ── insights ──────────────────────────────────────────────────
@Composable
private fun InsightCard(sn: Snap) {
    val p = pal
    val list = remember(sn, Lang.idx) { insights(sn) }
    val n = list.size
    val many = 10000
    val st = rememberPagerState(many / 2 * n) { if (n > 1) many * n else n }
    val active = LocalActive.current.value
    val scope = rememberCoroutineScope(); val buzz = rememberBuzz()
    LaunchedEffect(st.settledPage, active, n) { if (active && n > 1) { delay(6500); if (!st.isScrollInProgress) st.animateScrollToPage(st.currentPage + 1, animationSpec = spring(1f, 90f)) } }
    val hatch = rememberHatch(p.accent.copy(alpha = if (p.dark) .55f else .42f), 5.dp, 1.2.dp)
    Column(Modifier.fillMaxWidth().card(p).drawBehind {
        val w = 1.dp.toPx(); val at = Offset(w, w); val sz = Size(size.width - 2 * w, size.height - 2 * w); val r = CornerRadius(CardR.toPx() - w)
        drawRoundRect(hatch, at, sz, r)
        drawRoundRect(Brush.radialGradient(listOf(p.accent.copy(alpha = .16f), p.card.copy(alpha = .93f), p.card), Offset(size.width, 0f), size.width * .95f), at, sz, r)
    }) {
        HorizontalPager(st, Modifier.height(172.dp), key = { it }) { i ->
            val s = list[Math.floorMod(i, n)]
            val off = { (i - st.currentPage - st.currentPageOffsetFraction).coerceIn(-1f, 1f) }
            Column(Modifier.fillMaxWidth().padding(start = dims.pad, end = dims.pad, top = dims.pad)) {
                Row(Modifier.graphicsLayer { translationX = off() * 30.dp.toPx(); alpha = 1f - abs(off()) }, verticalAlignment = Alignment.CenterVertically) {
                    Icon("spark", p.accent, 15.dp); Spacer(Modifier.width(7.dp)); Tx(s.k, Ty.smM, p.muted, maxLines = 1)
                }
                Tx(s.t, Ty.h2, modifier = Modifier.padding(top = 12.dp).graphicsLayer { translationX = off() * 70.dp.toPx(); alpha = 1f - abs(off()) }, maxLines = 2)
                Tx(s.b, Ty.body, p.muted, Modifier.padding(top = 6.dp).graphicsLayer { translationX = off() * 120.dp.toPx(); alpha = 1f - abs(off()) }, maxLines = 3)
            }
        }
        Row(Modifier.padding(start = dims.pad, end = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f).height(6.dp).drawBehind {
                var x = 0f; val g = 5.dp.toPx(); val d = 6.dp.toPx()
                val pos = st.currentPage + st.currentPageOffsetFraction
                for (k in 0 until n) {
                    val raw = abs(Math.floorMod(pos.toInt(), n) + (pos - pos.toInt()) - k); val near = minOf(raw, n - raw)
                    val on = (1f - near).coerceIn(0f, 1f); val w = d + 14.dp.toPx() * on
                    rr(androidx.compose.ui.graphics.lerp(p.card3, p.text, on), d / 2, Offset(x, 0f), Size(w, d)); x += w + g
                }
            })
            if (n > 1) {
                IconBtn("chevL", t("l.prev_i"), size = 34.dp, iconSize = 18.dp) { buzz.tick(); scope.launch { st.animateScrollToPage(st.currentPage - 1, animationSpec = snappy()) } }
                IconBtn("chevR", t("l.next_i"), size = 34.dp, iconSize = 18.dp) { buzz.tick(); scope.launch { st.animateScrollToPage(st.currentPage + 1, animationSpec = snappy()) } }
            }
        }
    }
}
