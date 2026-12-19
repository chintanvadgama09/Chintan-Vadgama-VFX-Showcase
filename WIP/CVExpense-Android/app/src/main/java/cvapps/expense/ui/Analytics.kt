package cvapps.expense.ui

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

@Composable
fun AnalyticsTab() {
    val sn = rememberSnap()
    var month by remember { mutableIntStateOf(sn.a.m) }
    // the twelve months on the chart stay put while you scrub inside them, and only move when you go past an edge
    var end by remember { mutableIntStateOf(sn.a.m) }
    if (month > end) end = month else if (month < end - 11) end = month + 11
    val stage = rememberStage(9)
    val now = month == sn.a.m; val upTo = if (now) sn.a.dayN else 31
    val m = remember(sn.txns, month, sn.a.t) { monthStats(sn.txns, month) }
    val prev = remember(sn.txns, month, sn.a.t) { monthStats(sn.txns, month - 1, upTo) }
    TabPage(Tab.Analytics, longMonth(month)) {
        MonthHead(month, longMonth(month), Modifier.reveal("a.h")) { month += it }
        Stats(sn, m, prev, month)
        if (stage > 2) Trend(sn, month, end) { month = it }
        if (stage > 3) Heat(sn, m, month)
        if (stage > 4) ByCat(sn, m, month)
        if (stage > 5) Shifts(sn, m, prev, now, upTo)
        if (stage > 6) Weekdays(sn, m, month)
        if (stage > 7) Methods(sn, m, month)
    }
}

@Composable
private fun Stats(sn: Snap, m: MonthStats, p: MonthStats, month: Int) {
    val c = sn.cur
    Grid(2, dims.gap) {
        Kpi(t("a.spent"), fig(m.out, c), c, if (p.out > 0) t("a.shift_sub", "m" to "${money(p.out, c, dec = 0)} · ${monName(p.m)}") else t("a.no_last"), m.out, p.out, modifier = Modifier.reveal("a.1", 1), onClick = { Nav.openMonth(month, type = "expense") })
        Kpi(t("a.avg"), fig(Math.round(m.avg).toDouble(), c), c, if (m.maxIdx >= 0) t("a.peak", "v" to money(m.maxDay, c, dec = 0), "d" to "${m.maxIdx + 1} ${monName(month)}") else "—", wait = 60, modifier = Modifier.reveal("a.2", 2))
        val rate = if (m.inc > 0) Math.round((m.inc - m.out) / m.inc * 100) else 0
        Kpi(t("a.saved_l"), if (m.inc > 0) rate.toString().replace('-', '−') else "—", null, if (m.inc > 0) t("a.of_inc", "v" to money(m.inc, c, dec = 0)) else t("a.log_inc"), unit = if (m.inc > 0) "%" else "", wait = 120, modifier = Modifier.reveal("a.3", 3))
        Kpi(t("a.zero"), "${m.zero}", null, t("a.of_days", "n" to m.elapsed), wait = 180, modifier = Modifier.reveal("a.4", 4))
    }
}

@Composable
private fun Trend(sn: Snap, month: Int, end: Int, onMonth: (Int) -> Unit) {
    val c = sn.cur
    val (inc, out) = remember(sn.txns, end) { monthTotals(sn.txns, end, 12) }
    var on by remember(month, end) { mutableIntStateOf(month - end + 11) }
    Card(Modifier.reveal("a.trend", 5)) {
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
    Card(Modifier.reveal("a.pay", 7)) {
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
    Card(Modifier.reveal("a.cat", 7)) {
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
    Card(Modifier.reveal("a.heat", 6)) {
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
    Card(Modifier.reveal("a.shift", 7)) {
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
    Card(Modifier.reveal("a.dow", 7)) {
        Tx(t("a.dow"), Ty.body, pal.muted, maxLines = 1); Spacer(Modifier.height(4.dp))
        Box { BarChart(data, 210.dp, t("a.dow"), { money(it, c, dec = 0) }, { short(it, c) }, 3) }
    }
}
