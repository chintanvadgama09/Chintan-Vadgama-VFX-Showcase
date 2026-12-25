package cvapps.expense.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.abs

@Composable
fun HomeTab() {
    val sn = rememberSnap()
    val stage = rememberStage(6)
    TabPage(Tab.Home, t("nav.overview")) {
        Hello(sn)
        if (sn.txns.isEmpty() && sn.lend.people.isEmpty() && sn.status != "pending") Seen("o.fresh", 1) { Fresh() }
        Seen("o.left", 1) { Left(sn) }
        if (stage > 2) Seen("o.now", 2) { Now(sn) }
        if (stage > 3) Seen("o.lend", 3) { LendLine(sn) }
        if (stage > 4) { Again(sn); Seen("o.recent", 5) { RecentCard(sn) } }
    }
}

@Composable
private fun Hello(sn: Snap) {
    val hr = remember(sn) { LocalTime.now().hour }
    val name = sn.user?.name?.substringBefore(' ')?.takeIf { it.isNotBlank() }
    Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 8.dp).reveal("o.hi")) {
        Tx(t(if (hr in 4..11) "g.morning" else if (hr in 12..16) "g.afternoon" else "g.evening") + (if (name != null) ", $name" else ""), Ty.h1, maxLines = 2)
    }
}

// ── the one number that matters ───────────────────────────────
@Composable
private fun Left(sn: Snap) {
    val p = pal; val a = sn.a; val c = sn.cur; val b = a.budget; val left = b - a.monthOut
    Card(Modifier.tap { Nav.openPart(1) }) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Tx(t(if (b <= 0) "d.k_spent" else if (left < 0) "app.bud_over" else "h.left_m"), Ty.body, p.muted, maxLines = 1); Icon("arrow", p.dim, 17.dp)
        }
        val v = if (b > 0) abs(left) else a.monthOut
        Figure(num(v, c, compact = v >= 1e7, dec = 0), c, Ty.figXl, if (b > 0 && left < 0) p.danger else p.text, modifier = Modifier.padding(top = 2.dp, bottom = 14.dp))
        if (b > 0) {
            Meter((a.monthOut / b).toFloat(), true, a.dayN, a.dim)
            Tx(if (left <= 0) t("h.over") else t("h.safe", "v" to money(a.allowance, c, dec = 0)), Ty.body, p.muted, Modifier.padding(top = 12.dp))
        } else {
            val anchor = rememberAnchor()
            Btn(t("d.set_budget"), "plus", modifier = Modifier.anchor(anchor).fillMaxWidth()) { Nav.open(budgetPage(sn), anchor.rect, 13.dp, p.card2) }
        }
    }
}

@Composable
private fun Now(sn: Snap) {
    val a = sn.a; val c = sn.cur
    Grid(2, dims.gap) {
        @Composable fun one(label: String, v: Double, wait: Int, go: () -> Unit) = Column(Modifier.tap(onClick = go).card(pal).padding(dims.pad)) { Tx(label, Ty.sm, pal.muted, maxLines = 1); Figure(fig(v, c), c, Ty.fig, wait = wait, modifier = Modifier.padding(top = 5.dp)) }
        one(t("rel.today"), a.todayOut, 80) { Nav.openDay(a.t) }
        one(t("h.week"), a.weekOut, 140) { Nav.openMonth(a.m) }
    }
}

// ── lending in one line ───────────────────────────────────────
@Composable
private fun LendLine(sn: Snap) {
    val p = pal; val l = sn.lend; val c = sn.cur; val here = rememberAnchor()
    if (l.open.isEmpty()) {
        Row(Modifier.anchor(here).tap { if (l.people.isEmpty()) Nav.open(Page.Entry(null, lend = true), here.rect, CardR) else Nav.go(Tab.Lending) }.fillMaxWidth().card(p).padding(horizontal = dims.pad, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon("lend", p.muted, 19.dp); Spacer(Modifier.width(12.dp))
            Tx(t(if (l.people.isEmpty()) "h.lend_hint" else "ln.all_even"), Ty.body, p.muted, Modifier.weight(1f), maxLines = 2); Icon("chevR", p.dim, 17.dp)
        }
        return
    }
    Column(Modifier.tap { Nav.go(Tab.Lending) }.fillMaxWidth().card(p).padding(dims.pad)) {
        Row(Modifier.fillMaxWidth()) {
            for ((get, v) in listOf(true to l.get, false to l.owe)) Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(if (get) "down" else "up", if (get) p.ok else p.danger, 14.dp, weight = 2.3f); Spacer(Modifier.width(6.dp)); Tx(t(if (get) "ln.get" else "ln.owe"), Ty.sm, p.muted, maxLines = 1) }
                Figure(fig(v, c), c, Ty.figMd, wait = 200, modifier = Modifier.padding(top = 4.dp))
            }
        }
        val late = l.late.firstOrNull() ?: l.open.firstOrNull { it.dueDay == sn.a.t }
        if (late != null) Row(Modifier.padding(top = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon("bell", if (l.late.isEmpty()) p.warn else p.danger, 14.dp); Spacer(Modifier.width(7.dp))
            Tx("${late.name} · " + (if (l.late.isEmpty()) t("ln.due_today") else t("ln.late", "d" to fmtDay(late.dueDay ?: 0))) + (if (l.late.size > 1) " · +${l.late.size - 1}" else ""), Ty.sm, if (l.late.isEmpty()) p.warn else p.danger, maxLines = 1)
        }
    }
}

// ── what you log all the time, one tap away ───────────────────
@Composable
private fun Again(sn: Snap) {
    val p = pal; val buzz = rememberBuzz()
    val list = remember(sn.txns, sn.a.t) { habits(sn.txns, sn.a.t) }
    if (list.isEmpty()) return
    Column(Modifier.reveal("o.again", 4)) {
        Tx(t("h.again"), Ty.sm, p.dim, Modifier.padding(start = 4.dp, bottom = 7.dp, top = 2.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            for (x in list) key(x.id) {
                val k = sn.s.cat(x.category); val hit = remember { Animatable(0f) }; val scope = rememberCoroutineScope()
                Row(Modifier.tap(t("x.repeat")) { buzz.confirm(); Hub.repeatToday(x); scope.launch { hit.snapTo(1f); delay(700); hit.animateTo(0f, spring(.8f, 260f)) } }
                    .drawBehind { cardFace(p, 14.dp.toPx(), fill = lerp(p.card, p.ok, .22f * hit.value.coerceIn(0f, 1f))) }.height(44.dp).padding(start = 12.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(17.dp).drawBehind { val h = hit.value.coerceIn(0f, 1f); icon(k.icon, p.tint(k.color), size.width, alpha = 1f - h); if (h > 0f) iconDrawn("check", p.ok, size.width, Offset.Zero, 2.6f, h) })
                    Spacer(Modifier.width(9.dp)); Tx(x.note.ifEmpty { k.name }, Ty.sm, maxLines = 1); Spacer(Modifier.width(7.dp)); Tx(money(x.amount, sn.cur), Ty.smM, p.muted, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Fresh() = Card {
    val a = rememberAnchor()
    Tx(t("d.fresh_t"), Ty.h3)
    Tx(t("l.fresh"), Ty.body, pal.muted, Modifier.padding(top = 4.dp, bottom = 14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn(t("app.add_entry"), "plus", Look.Solid, Modifier.anchor(a)) { Nav.open(Page.Entry(null), a.rect, 13.dp, Hub.accent) }
        Btn(t("l.sample")) { Hub.loadSample() }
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
private fun RecentCard(sn: Snap) = Column(Modifier.fillMaxWidth().card(pal).padding(top = dims.pad, bottom = 6.dp)) {
    Row(Modifier.fillMaxWidth().padding(horizontal = dims.pad), Arrangement.SpaceBetween) { Tx(t("d.recent_t"), Ty.body, pal.muted); Link(t("d.view_all")) { Nav.openMonth(sn.a.m) } }
    Spacer(Modifier.height(4.dp))
    if (sn.txns.isEmpty()) None(t("d.empty"), Modifier.padding(horizontal = dims.pad))
    for (x in sn.txns.take(5)) key(x.id) {
        val a = rememberAnchor()
        EntryRow(x, sn, subOf(x, sn), Modifier.anchor(a).tap { Nav.open(Page.Entry(x), a.rect, 14.dp, null) })
    }
}

/** The line under an entry: the category, unless that is already the title because there is no note. */
fun subOf(x: Txn, sn: Snap): String { val more = if (x.note.isNotEmpty()) sn.s.cat(x.category).name else methodName(x.method); return if (more.isEmpty()) relDay(x.day) else "${relDay(x.day)} · $more" }
