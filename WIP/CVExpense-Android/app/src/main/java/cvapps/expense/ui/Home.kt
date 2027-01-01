package cvapps.expense.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.data.*
import cvapps.expense.pay.Pays
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.abs

@Composable
fun HomeTab() {
    val sn = rememberSnap()
    val stage = rememberStage(8)
    TabPage(Tab.Home, t("nav.overview")) {
        Hello(sn)
        val setup = Start(sn)
        Seen("o.left", 1) { Left(sn) }
        if (Pays.built && stage > 1) Caught(sn)
        if (stage > 2) { RecapCard(sn); if (Pays.built && !setup) PayHint(sn) }
        if (stage > 3) Seen("o.now", 2) { Now(sn) }
        if (stage > 4) TripLine(sn)
        if (stage > 5) Seen("o.lend", 3) { LendLine(sn) }
        if (stage > 6) { Again(sn); Seen("o.recent", 5) { RecentCard(sn) } }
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
    val p = pal; val a = sn.a; val c = sn.cur; val b = a.budget; val left = a.left
    // whichever comes first, the other one sits below it, and each opens its own page
    val first = Hub.total && b > 0; val at = rememberAnchor(); val second = b > 0 && (first || a.past.isNotEmpty())
    val toMonth = { Nav.openPart(1) }; val toTotal = { Nav.open(Page.Balance, at.rect, CardR) }
    Card(Modifier.anchor(at).tap(onClick = if (first) toTotal else toMonth)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Tx(t(if (first) "bal.total" else if (b <= 0) "d.k_spent" else if (left < 0) "app.bud_over" else "h.left_m"), Ty.body, p.muted, maxLines = 1); Icon("arrow", p.dim, 17.dp)
        }
        val v = if (first) a.total else if (b > 0) abs(left) else a.monthOut
        Figure(num(v, c, compact = abs(v) >= 1e7, dec = 0), c, Ty.figXl, if (b > 0 && (if (first) a.total else left) < 0) p.danger else p.text, modifier = Modifier.padding(top = 2.dp, bottom = if (second) 2.dp else 14.dp))
        if (second) {
            val w = if (first) left else a.total
            Row(Modifier.tap(onClick = if (first) toMonth else toTotal).padding(top = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Tx(t(if (!first) "bal.total" else if (left < 0) "app.bud_over" else "h.left_m"), Ty.sm, p.muted, maxLines = 1); Spacer(Modifier.width(7.dp))
                Odo(money(if (first) abs(w) else w, c, compact = abs(w) >= 1e7, dec = 0), Ty.btn, if (w < 0) p.danger else p.text); Icon("chevR", p.dim, 15.dp)
            }
        }
        if (b > 0) {
            Meter((a.monthOut / b).toFloat(), true, a.dayN, a.dim)
            Tx(if (left <= 0) (if (a.carry > 0 && a.total > 0) t("bal.covered", "v" to money(a.total, c, dec = 0)) else t("h.over")) else t("h.safe", "v" to money(a.allowance, c, dec = 0)), Ty.body, p.muted, Modifier.padding(top = 12.dp))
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
    val list = remember(sn.own, sn.a.t) { habits(sn.own, sn.a.t) }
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

/** Three small steps for the first days. Goes away once they are done, or when you close it. Returns whether it is showing. */
@Composable
private fun Start(sn: Snap): Boolean {
    val p = pal; var hid by remember { mutableStateOf(Hub.recall("start", "") == "x") }
    val steps = listOf(
        Triple("st.entry", sn.own.isNotEmpty(), "plus" to { r: Rect? -> Nav.open(Page.Entry(null), r, 14.dp) }),
        Triple("st.budget", sn.a.budget > 0, "budgets" to { r: Rect? -> Nav.open(budgetPage(sn), r, 14.dp) }),
        if (Pays.built) Triple("st.auto", Pays.on, "bolt" to { r: Rect? -> Nav.open(Page.AutoPay, r, 14.dp) }) else Triple("st.trip", sn.trips.isNotEmpty() || sn.lend.people.isNotEmpty(), "people" to { r: Rect? -> Nav.open(Page.EditTrip(null), r, 14.dp) }))
    val done = steps.count { it.second }; val show = !hid && sn.status != "pending" && sn.own.size < 40 && done < 3
    // somebody who knows their way around never sees it; the last step still gets its tick before the card leaves
    val was = remember { booleanArrayOf(false) }; if (show) was[0] = true
    LaunchedEffect(done) { if (done == 3 && was[0]) Hub.remember("start", "x") }
    AnimatedVisibility(show, enter = fadeIn(), exit = shrinkVertically(tween(420, 900)) + fadeOut(tween(260, 800))) {
        Box(Modifier.reveal("o.start", 1)) { Column(Modifier.fillMaxWidth().card(p).padding(vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = dims.pad, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Tx(t("st.t"), Ty.h3, modifier = Modifier.weight(1f), maxLines = 1); Tx("$done/3", Ty.smM, p.dim); IconBtn("x", t("c.close"), size = 42.dp, iconSize = 17.dp) { hid = true; Hub.remember("start", "x") }
            }
            for ((k, ok, go) in steps) key(k) {
                val a = rememberAnchor(); val q by animateFloatAsState(if (ok) 1f else 0f, tween(520, easing = EaseOut), label = "step")
                Row(Modifier.anchor(a).tap(enabled = !ok) { go.second(a.rect) }.fillMaxWidth().padding(horizontal = dims.pad, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(34.dp).drawBehind { drawCircle(lerp(p.card2, p.ok, q)); val z = 17.dp.toPx(); val o = Offset((size.width - z) / 2, (size.height - z) / 2); icon(go.first, p.text, z, o, 1.9f, (1f - q * 2f).coerceIn(0f, 1f)); if (q > .1f) iconDrawn("check", p.bg, z, o, 2.8f, q) })
                    Spacer(Modifier.width(13.dp)); Column(Modifier.weight(1f)) { Tx(t(k), Ty.bodyM, if (ok) p.dim else p.text, maxLines = 2); if (!ok) Tx(t("${k}_b"), Ty.xs, p.dim) }
                    if (!ok) Icon("chevR", p.dim, 17.dp)
                }
            }
            if (sn.own.isEmpty()) Box(Modifier.padding(horizontal = 4.dp)) { Link(t("st.sample")) { Hub.loadSample() } }
        } }
    }
    return show
}

/** Offers the automatic part once, and speaks up when the phone has taken its permission away. */
@Composable
private fun PayHint(sn: Snap) {
    val p = pal; val ctx = LocalContext.current; val back = Hub.resumes; var hid by remember { mutableStateOf(Hub.recall("payhint", "") == "x") }
    val broken = remember(back, Pays.on) { Pays.on && !Pays.smsOk(ctx) && !Pays.noteOk(ctx) }
    if (!broken && (Pays.on || hid || sn.own.size < 3)) return
    val a = rememberAnchor(); val e = rememberEnter(ms = 1200, wait = 500)
    Row(Modifier.reveal("o.pay", 1).anchor(a).tap { Nav.open(Page.AutoPay, a.rect, CardR) }.fillMaxWidth().card(p).padding(start = dims.pad, top = 12.dp, bottom = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(40.dp).drawBehind { rr((if (broken) p.danger else p.accent).copy(alpha = .16f), 13.dp.toPx()); val z = 20.dp.toPx(); iconDrawn("bolt", if (broken) p.danger else p.accent, z, Offset((size.width - z) / 2, (size.height - z) / 2), 2.1f, e.value) })
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) { Tx(t(if (broken) "pay.broken" else "pay.hint"), Ty.bodyM); Tx(t(if (broken) "pay.broken_b" else "pay.hint_b"), Ty.xs, p.dim) }
        if (broken) Icon("chevR", p.dim, 17.dp, Modifier.padding(end = 10.dp)) else IconBtn("x", t("c.close"), iconSize = 17.dp) { hid = true; Hub.remember("payhint", "x") }
    }
}

/** Payments that came in by themselves and could be anything: one tap says what they were, and the next one follows. */
@Composable
private fun Caught(sn: Snap) {
    val p = pal; val buzz = rememberBuzz(); val list = remember(sn.own, Pays.log) { Pays.open(sn) }; val keep = remember { arrayOfNulls<Txn>(1) }
    list.firstOrNull()?.let { keep[0] = it }
    AnimatedVisibility(list.isNotEmpty(), enter = expandVertically(spring(.8f, 320f)) + fadeIn(), exit = shrinkVertically(spring(1f, 380f)) + fadeOut(tween(160))) {
        Column(Modifier.fillMaxWidth().card(p).padding(top = 14.dp, bottom = dims.pad)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = dims.pad), Arrangement.SpaceBetween) { Tx(t("pay.what"), Ty.body, p.muted); if (list.size > 1) Tx(t("pay.more", "n" to list.size - 1), Ty.sm, p.dim) }
            AnimatedContent(list.firstOrNull() ?: keep[0]!!, contentKey = { it.id }, transitionSpec = { (slideInVertically(spring(.78f, 300f)) { it / 2 } + fadeIn(tween(240, 90)) + scaleIn(spring(.78f, 300f), .94f)) togetherWith (slideOutHorizontally(tween(260)) { it } + fadeOut(tween(200))) }, label = "caught") { x ->
                Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = dims.pad, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.bg(p.accent.copy(alpha = .16f), 13.dp).size(44.dp), Alignment.Center) { Icon("bolt", p.accent, 21.dp, weight = 2f) }
                        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) { Tx(x.note, Ty.bodyM, maxLines = 1); Tx(relDay(x.day), Ty.xs, p.dim) }; Tx(money(x.amount, sn.cur), Ty.h3, maxLines = 1)
                    }
                    ChipRow {
                        val used = remember(sn.own) { sn.own.asSequence().filter { !it.income && it.category != "other" }.take(200).groupingBy { it.category }.eachCount() }
                        for (r in sn.live.filter { it.cur == sn.cur }.take(1)) key(r.id) { Chip(r.name, false, "people", p.accent) { buzz.confirm(); Hub.moveToTrip(x, r) } }
                        for (c in sn.s.cats(false).filter { it.id != "other" }.sortedByDescending { used[it.id] ?: 0 }) key(c.id) { Chip(c.name, false, c.icon, p.tint(c.color)) { buzz.confirm(); Hub.update(x.copy(category = c.id)) } }
                        Chip(sn.s.cat("other").name, false) { buzz.tick(); Pays.settled(x.id) }
                    }
                }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (x.auto || x.trip.isNotEmpty()) { Icon(if (x.auto) "bolt" else "people", pal.dim, 12.dp, weight = 2f); Spacer(Modifier.width(4.dp)) } // came by itself, or is a share of a trip
                Tx(sub, Ty.xs, pal.dim, maxLines = 1)
            }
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
    val known = remember { sn.txns.take(5).mapTo(HashSet()) { it.id } }
    for (x in sn.txns.take(5)) key(x.id) {
        val a = rememberAnchor(); val fresh = remember { x.id !in known }; val glow = remember { Animatable(if (fresh) 1f else 0f) }; val open = remember { MutableTransitionState(!fresh) }
        // something new makes room for itself and glows for a moment
        LaunchedEffect(Unit) { if (fresh) { known += x.id; delay(260); open.targetState = true; delay(700); glow.animateTo(0f, tween(900)) } }
        val c = pal.accent
        AnimatedVisibility(open, enter = expandVertically(spring(.76f, 330f)) + fadeIn(tween(260, 60))) {
            EntryRow(x, sn, subOf(x, sn), Modifier.anchor(a).tap { Nav.openEntry(x, sn, a.rect) }.drawBehind { if (glow.value > 0f) rr(c, 12.dp.toPx(), Offset(6.dp.toPx(), 0f), Size(size.width - 12.dp.toPx(), size.height), .16f * glow.value) })
        }
    }
}

/** The line under an entry: the category, unless that is already the title because there is no note. */
fun subOf(x: Txn, sn: Snap): String { val more = if (x.trip.isNotEmpty()) sn.trip(x.trip)?.name ?: "" else if (x.note.isNotEmpty()) sn.s.cat(x.category).name else methodName(x.method); return if (more.isEmpty()) relDay(x.day) else "${relDay(x.day)} · $more" }
