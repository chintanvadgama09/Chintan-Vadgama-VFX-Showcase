package cvapps.expense.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.max

@Composable
fun OverviewTab() {
    val sn = rememberSnap()
    val stage = rememberStage(9)
    TabPage(Tab.Overview, t("nav.overview")) {
        Hello(sn)
        if (sn.txns.isEmpty() && sn.status != "pending") Fresh()
        Kpis(sn)
        if (stage > 2) SpendingCard(sn)
        if (stage > 3) RateCard(sn)
        if (stage > 4) PaceCard(sn)
        if (stage > 5) InsightCard(sn)
        if (stage > 6) RecentCard(sn)
        if (stage > 7) WhereCard(sn)
    }
}

@Composable
private fun Hello(sn: Snap) {
    val a = sn.a
    val hr = remember(sn) { LocalTime.now().hour }
    val name = sn.user?.name?.substringBefore(' ')?.takeIf { it.isNotBlank() }
    val m = monthOnly(a.m); val v = money(a.monthOut, sn.cur, dec = 0)
    val p = if (a.prevOutToDate > 0) Math.round((change(a.monthOut, a.prevOutToDate) ?: 0.0) * 100) else 0L
    Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 10.dp).reveal("o.hi")) {
        Tx(t(if (hr in 4..11) "g.morning" else if (hr in 12..16) "g.afternoon" else "g.evening") + (if (name != null) ", $name" else ""), Ty.h1, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        Tx(if (a.monthOut == 0.0) t("g.none", "m" to m) else if (p != 0L) t(if (p < 0) "g.less" else "g.more", "v" to v, "m" to m, "p" to abs(p)) else t("g.spent", "v" to v, "m" to m), Ty.body, pal.muted)
    }
}

@Composable
private fun Fresh() = Card(Modifier.reveal("o.fresh", 1)) {
    val a = rememberAnchor()
    Tx(t("d.fresh_t"), Ty.h3)
    Tx(t("l.fresh"), Ty.body, pal.muted, Modifier.padding(top = 4.dp, bottom = 14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn(t("app.add_entry"), "plus", Look.Solid, Modifier.anchor(a)) { Nav.open(Page.Entry(null), a.rect, 13.dp, Hub.accent) }
        Btn(t("l.sample")) { Hub.loadSample() }
    }
}

// ── month at a glance ─────────────────────────────────────────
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
private fun Kpis(sn: Snap) {
    val a = sn.a; val c = sn.cur
    val (inc, out) = remember(sn.txns, a.m) { monthTotals(sn.txns, a.m, 8) }
    Grid(2, dims.gap) {
        Kpi(t("d.k_spent"), fig(a.monthOut, c), c, if (a.prevOutToDate > 0) t("d.vs_last", "v" to money(a.prevOutToDate, c, dec = 0)) else t("d.no_prev"),
            a.monthOut, a.prevOutToDate, spark = out.toList(), modifier = Modifier.reveal("o.k1", 1), onClick = { Nav.openMonth(a.m, type = "expense") })
        Kpi(t("d.k_in"), fig(a.monthIn, c), c, if (a.prevInToDate > 0) t("d.vs_last", "v" to money(a.prevInToDate, c, dec = 0)) else t("d.no_prev"),
            a.monthIn, a.prevInToDate, true, wait = 60, spark = inc.toList(), sparkOn = pal.text, modifier = Modifier.reveal("o.k2", 2), onClick = { Nav.openMonth(a.m, type = "income") })
        Kpi(t("d.net"), fig(a.net, c), c, if (a.monthIn > 0) (if (a.net >= 0) t("d.saved_p", "p" to Math.round(a.net / a.monthIn * 100)) else t("d.over_in")) else t("a.log_inc"),
            wait = 120, spark = List(8) { max(0.0, inc[it] - out[it]) }, sparkOn = pal.text, modifier = Modifier.reveal("o.k3", 3), onClick = { Nav.openMonth(a.m) })
        val over = a.budget > 0 && a.todayOut > a.allowance
        Kpi(t("d.k_today"), fig(a.todayOut, c), c, "", wait = 180, modifier = Modifier.reveal("o.k4", 4), onClick = { Nav.openDay(a.t) }) {
            Column {
                Tx(t(if (a.budget > 0) "d.of_safe" else "d.of_avg", "v" to money(a.allowance, c, dec = 0)), Ty.xs, pal.dim, maxLines = 2)
                Spacer(Modifier.height(9.dp))
                Track(if (a.allowance > 0) (a.todayOut / a.allowance).toFloat() else if (a.todayOut > 0) 1f else 0f, if (over) pal.danger else pal.accent, wait = 400)
            }
        }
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
    Card(Modifier.reveal("o.spend", 5)) {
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

// ── rating ────────────────────────────────────────────────────
@Composable
private fun RateCard(sn: Snap) {
    val a = sn.a; val c = sn.cur; val r = a.rating
    Card(Modifier.reveal("o.rate", 6).tap { Nav.go(Tab.Budgets) }) {
        CardHead(t("r.title")) { Icon("arrow", pal.dim, 17.dp) }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RateDial(r, 148.dp, if (r == null) t("d.set_budget") else r.label)
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(11.dp)) {
                Kv(t("r.proj"), if (r != null) money(r.proj, c, dec = 0) else "—")
                Kv(t("b.monthly"), if (a.budget > 0) money(a.budget, c, dec = 0) else "—")
                val over = a.budget > 0 && a.monthOut > a.budget
                Kv(t(if (over) "app.bud_over" else "d.remaining"), if (a.budget > 0) money(abs(a.budget - a.monthOut), c, dec = 0) else "—", if (over) pal.danger else pal.text)
            }
        }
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
    Card(Modifier.reveal("o.pace", 7)) {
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
    Column(Modifier.reveal("o.ins", 7).fillMaxWidth().card(p).drawBehind {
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

// ── recent entries ────────────────────────────────────────────
@Composable
fun EntryRow(x: Txn, sn: Snap, sub: String, modifier: Modifier = Modifier) {
    val c = sn.s.cat(x.category)
    Row(modifier.fillMaxWidth().padding(horizontal = dims.pad, vertical = if (Hub.compact) 8.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
        CatIcon(c); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Tx(x.note.ifEmpty { c.name }, Ty.bodyM, maxLines = 1)
            Tx(sub, Ty.xs, pal.dim, maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        Tx((if (x.income) "+" else "−") + money(x.amount, sn.cur), Ty.bodyM, if (x.income) pal.ok else pal.text, maxLines = 1)
    }
}

@Composable
private fun RecentCard(sn: Snap) = Column(Modifier.reveal("o.recent", 7).fillMaxWidth().card(pal).padding(top = dims.pad, bottom = 6.dp)) {
    Row(Modifier.fillMaxWidth().padding(horizontal = dims.pad), Arrangement.SpaceBetween) { Tx(t("d.recent_t"), Ty.body, pal.muted); Link(t("d.view_all")) { Nav.openMonth(sn.a.m) } }
    Spacer(Modifier.height(4.dp))
    if (sn.txns.isEmpty()) None(t("d.empty"), Modifier.padding(horizontal = dims.pad))
    for (x in sn.txns.take(6)) androidx.compose.runtime.key(x.id) {
        val a = rememberAnchor()
        EntryRow(x, sn, "${relDay(x.day)} · ${sn.s.cat(x.category).name}", Modifier.anchor(a).tap { Nav.open(Page.Entry(x), a.rect, 14.dp, null) })
    }
}

// ── where it goes ─────────────────────────────────────────────
@Composable
private fun WhereCard(sn: Snap) = Card(Modifier.reveal("o.where", 7)) {
    val a = sn.a; val c = sn.cur
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Tx(t("d.where"), Ty.body, pal.muted); Link(t("d.view_all")) { Nav.go(Tab.Analytics) } }
    Spacer(Modifier.height(8.dp))
    if (a.cats.isEmpty()) None(t("a.no_spend", "m" to fmtMonth(a.m)))
    else Grid(2, 8.dp) {
        for (k in a.cats.take(6)) {
            val m = sn.s.cat(k.id)
            Column(Modifier.tap { Nav.openMonth(a.m, k.id) }.bg(pal.card2, 14.dp).padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { CatIcon(m, 32.dp, pal.card3); Tx("${Math.round(k.v / a.monthOut * 100)}%", Ty.xs, pal.dim) }
                Tx(m.name, Ty.sm, pal.muted, Modifier.padding(top = 12.dp), maxLines = 1)
                Tx(money(k.v, c, compact = k.v >= 1e5, dec = 0), Ty.btn, maxLines = 1)
            }
        }
    }
}
