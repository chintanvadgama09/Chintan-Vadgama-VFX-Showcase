package cvapps.expense.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.data.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign

private sealed interface Line { val key: Any }
private class DayLine(val day: Int, val net: Double) : Line { override val key get() = -day }
private class TxLine(val x: Txn, val last: Boolean) : Line { override val key get() = x.id }

private class Found(val lines: List<Line>, val out: Double, val inc: Double, val n: Int)

private fun find(sn: Snap, v: LedgerView, month: Int): Found {
    val q = v.query.trim().lowercase(); val searching = q.isNotEmpty()
    val list = sn.txns.filter { x ->
        (searching || (x.mi == month && (v.day == null || x.day == v.day))) && (v.type == "all" || x.income == (v.type == "income")) && (v.cat == null || x.category == v.cat) &&
            (!searching || x.note.lowercase().contains(q) || sn.s.cat(x.category).name.lowercase().contains(q) || trimNum(x.amount).contains(q) || methodName(x.method).lowercase() == q)
    }
    val lines = ArrayList<Line>(list.size * 2); var out = 0.0; var inc = 0.0; var i = 0
    while (i < list.size) {
        val d = list[i].day; var j = i; var net = 0.0
        while (j < list.size && list[j].day == d) { val x = list[j]; if (x.income) { inc += x.amount; net += x.amount } else { out += x.amount; net -= x.amount }; j++ }
        lines += DayLine(d, net)
        for (k in i until j) lines += TxLine(list[k], k == j - 1)
        i = j
    }
    return Found(lines, out, inc, list.size)
}

@Composable
fun LedgerTab() {
    val sn = rememberSnap(); val v = Nav.ledger; val p = pal
    val st = rememberLazyListState()
    val active = LocalActive.current.value
    val held = remember { arrayOfNulls<Found>(1) }
    val f = if (!active && held[0] != null) held[0]!! else remember(sn.txns, sn.s, v.month, v.day, v.type, v.cat, v.query.trim(), Lang.idx) { find(sn, v, v.month) }
    held[0] = f
    val searching = v.query.isNotBlank()
    val title = if (searching) t("l.all_time") else longMonth(v.month)
    LaunchedEffect(st) { Nav.scroll[Tab.Ledger] = { if (st.firstVisibleItemIndex > 0) 2000 else st.firstVisibleItemScrollOffset } }
    SideEffect { if (Nav.titles[Tab.Ledger] != title) Nav.titles[Tab.Ledger] = title }
    val n = Nav.again[Tab.Ledger] ?: 0; val first = remember { n }
    LaunchedEffect(n) { if (n != first) { if (st.firstVisibleItemIndex > 12) st.scrollToItem(12); st.animateScrollToItem(0) } }
    LaunchedEffect(v.month, v.type, v.cat, v.day) { if (st.firstVisibleItemIndex > 4) st.scrollToItem(0) }
    val step: (Int) -> Unit = { v.day = null; v.month += it }

    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = MaxW).fillMaxSize(), st, PaddingValues(start = 12.dp, end = 12.dp, top = topInset(), bottom = bottomInset())) {
            item("head", "head") { Box(Modifier.reveal("l.h")) { MonthHead(v.month, title, onStep = step) } }
            item("sums", "sums") { Sums(f, sn.cur) }
            item("tools", "tools") { Tools(sn, v) }
            if (f.n == 0) item("empty", "empty") { Empty(sn, v, searching) }
            items(f.lines, { it.key }, { if (it is DayLine) 0 else 1 }) { line ->
                val m = Modifier.animateItem(fadeInSpec = tween(240), placementSpec = spring(.86f, 420f), fadeOutSpec = tween(130))
                when (line) {
                    is DayLine -> DayHead(line, sn.cur, m)
                    is TxLine -> SwipeRow(line.x, sn, line.last, m)
                }
            }
        }
    }
}

@Composable
private fun Sums(f: Found, c: String) = Row(Modifier.reveal("l.sums", 1).fillMaxWidth().card(pal).padding(vertical = 13.dp, horizontal = dims.pad), Arrangement.spacedBy(10.dp)) {
    @Composable fun cell(l: String, v: String, m: Modifier) = Column(m) { Tx(l, Ty.xs, pal.dim, maxLines = 1); Spacer(Modifier.height(2.dp)); Odo(v, Ty.btn, pal.text) }
    fun f2(v: Double) = money(v, c, compact = abs(v) >= 1e6, dec = 0)
    cell(t("a.spent"), f2(f.out), Modifier.weight(1.15f)); cell(t("tx.income"), f2(f.inc), Modifier.weight(1.15f)); cell(t("l.net"), f2(f.inc - f.out), Modifier.weight(1.15f)); cell(t("l.entries"), "${f.n}", Modifier.weight(.7f))
}

@Composable
private fun Tools(sn: Snap, v: LedgerView) {
    val p = pal; val a = rememberAnchor()
    Column(Modifier.reveal("l.tools", 2).padding(top = dims.gap)) {
        Field(v.query, { v.query = it }, t("l.search_ph"), Modifier.fillMaxWidth().semantics { contentDescription = t("l.search") }, "search", fill = p.card,
            trailing = if (v.query.isNotEmpty()) ({ IconBtn("x", t("c.close"), size = 38.dp, iconSize = 17.dp) { v.query = "" } }) else null)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Seg(listOf("all" to t("l.all"), "expense" to t("tx.expense"), "income" to t("tx.income")), v.type) { v.type = it }
            Spacer(Modifier.width(8.dp))
            val c = v.cat?.let { sn.s.cat(it) }
            Row(Modifier.anchor(a).tap { if (v.cat != null) v.cat = null else Nav.open(Page.CatFilter, a.rect, 18.dp) }.bg(if (c != null) p.text else p.card2, 18.dp).height(36.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Tx(c?.name ?: t("tx.category"), Ty.smM, if (c != null) p.bg else p.muted, Modifier.weight(1f, fill = false), maxLines = 1)
                Spacer(Modifier.width(4.dp)); Icon(if (c != null) "x" else "chevD", if (c != null) p.bg else p.dim, 15.dp)
            }
        }
        val d = v.day; val keep = remember { arrayOf(d) }; if (d != null) keep[0] = d
        AnimatedVisibility(d != null && v.query.isBlank(), enter = expandVertically(spring(.85f, 420f)) + fadeIn(), exit = shrinkVertically(spring(1f, 500f)) + fadeOut()) {
            Row(Modifier.padding(top = 8.dp).tap { v.day = null }.bg(p.accent.copy(alpha = .15f), 18.dp).height(36.dp).padding(start = 14.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Tx(t("l.showing", "d" to relDay(keep[0] ?: 0)), Ty.smM); Spacer(Modifier.width(8.dp)); Icon("x", p.text, 15.dp)
            }
        }
    }
}

@Composable
private fun DayHead(l: DayLine, c: String, m: Modifier) = Box(m.padding(top = dims.gap)) {
    Row(Modifier.fillMaxWidth().slab(pal, top = true, bottom = false).padding(start = dims.pad, end = dims.pad, top = 13.dp, bottom = 5.dp), Arrangement.SpaceBetween) {
        Row { Tx(relDay(l.day), Ty.smM, pal.muted); if (l.day >= today() - 1 && l.day <= today()) Tx(fmtDay(l.day), Ty.sm, pal.dim, Modifier.padding(start = 8.dp)) }
        Tx((if (l.net > 0) "+" else "") + money(l.net, c), Ty.sm, pal.dim)
    }
}

/** Swipe left to delete (with undo), right to add the same entry again today, tap to edit. */
@Composable
private fun SwipeRow(x: Txn, sn: Snap, last: Boolean, modifier: Modifier) {
    val p = pal; val buzz = rememberBuzz(); val scope = rememberCoroutineScope(); val a = rememberAnchor()
    var dx by remember { mutableFloatStateOf(0f) }
    val pop = remember { Animatable(0f) }
    val now by rememberUpdatedState(x)
    val c = sn.s.cat(x.category)
    val repeat = t("x.repeat"); val delete = t("c.delete")
    val lab = rememberLabels()
    Box(modifier.slab(p, top = false, bottom = last).drawWithContent { // a swiped row stays inside its card
        if (dx == 0f) drawContent() else clipRect(1.dp.toPx(), 0f, size.width - 1.dp.toPx(), size.height) { this@drawWithContent.drawContent() }
    }.drawBehind {
        if (dx == 0f) return@drawBehind
        // what will happen on release, revealed behind the row
        val del = dx < 0; val armed = abs(dx) > 88.dp.toPx(); val w = abs(dx); val ins = 1.dp.toPx()
        val col = if (del) p.danger else p.ok; val k = pop.value
        val left = if (del) size.width - w else 0f
        clipRect(left + ins, 0f, left + w - ins, size.height - if (last) ins else 0f) {
            drawRect(col, alpha = .14f + .86f * k)
            val ink = if (armed) (if (p.dark) p.bg else p.card) else col
            val s = 20.dp.toPx(); val cx = if (del) size.width - 34.dp.toPx() else 34.dp.toPx(); val cy = size.height / 2
            scale(.8f + .2f * min(1f, w / 88.dp.toPx()) + .22f * k * (1 - k) * 4, Offset(cx, cy)) { icon(if (del) "trash" else "repeat", ink, s, Offset(cx - s / 2, cy - s / 2), 2f) }
            if (w > 130.dp.toPx()) { val g = lab(if (del) delete else repeat, Ty.smM); drawText(g, ink, Offset(if (del) cx - 20.dp.toPx() - g.size.width else cx + 20.dp.toPx(), cy - g.size.height / 2f)) }
        }
    }) {
        EntryRow(x, sn, listOf(if (x.note.isNotEmpty()) c.name else "", if (x.trip.isNotEmpty()) sn.trip(x.trip)?.name ?: "" else methodName(x.method)).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.anchor(a)
            .semantics { customActions = listOf(CustomAccessibilityAction(delete) { Hub.removeWithUndo(now); true }, CustomAccessibilityAction(repeat) { Hub.repeatToday(now); true }) }
            .pointerInput(x.id) {
                val arm = 88.dp.toPx()
                fun end() {
                    val d = dx
                    scope.launch {
                        if (d < -arm && Hub.mayRemove(now)) { animate(d, -size.width.toFloat(), animationSpec = tween(170)) { v, _ -> dx = v }; buzz.confirm(); Hub.removeWithUndo(now) }
                        else { if (d > arm) { buzz.confirm(); Hub.repeatToday(now) }; launch { pop.animateTo(0f) }; animate(d, 0f, animationSpec = spring(.72f, 420f)) { v, _ -> dx = v } }
                    }
                }
                detectHorizontalDragGestures(onDragEnd = ::end, onDragCancel = { scope.launch { animate(dx, 0f) { v, _ -> dx = v }; pop.snapTo(0f) } }) { ch, d ->
                    ch.consume()
                    val was = abs(dx) > arm
                    dx += if (was && sign(d) == sign(dx)) d * .45f else d // gets heavier once it is far enough
                    val isArmed = abs(dx) > arm
                    if (isArmed != was) { if (isArmed) buzz.armed() else buzz.tick(); scope.launch { pop.animateTo(if (isArmed) 1f else 0f, spring(.7f, 700f)) } }
                }
            }
            .graphicsLayer { translationX = dx }
            .drawWithContent { if (dx != 0f) drawRect(p.card, Offset(1.dp.toPx(), 0f), Size(size.width - 2.dp.toPx(), size.height - if (last) 1.dp.toPx() else 0f)); drawContent() }
            .tap { Nav.openEntry(x, sn, a.rect) })
    }
}

@Composable
private fun Empty(sn: Snap, v: LedgerView, searching: Boolean) = Column(Modifier.padding(top = dims.gap).fillMaxWidth().card(pal).padding(horizontal = 24.dp, vertical = 44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val a = rememberAnchor(); val fresh = sn.txns.isEmpty()
    Box(Modifier.bg(pal.card2, 18.dp).size(60.dp), Alignment.Center) { Icon(if (searching) "search" else "receipt", pal.muted, 26.dp) }
    Tx(if (searching) t("l.no_match", "q" to v.query.trim()) else if (fresh) t("l.fresh") else t("l.empty_m", "m" to (v.day?.let { relDay(it) } ?: fmtMonth(v.month))), Ty.body, pal.muted, Modifier.padding(top = 16.dp, bottom = 18.dp).widthIn(max = 300.dp), align = TextAlign.Center)
    if (!searching) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn(t("app.add_entry"), "plus", Look.Solid, Modifier.anchor(a)) { Nav.open(Page.Entry(null, day = v.day ?: if (v.month < sn.a.m) firstDay(v.month) else null), a.rect, 13.dp, Hub.accent) }
        if (fresh) Btn(t("l.sample")) { Hub.loadSample() }
    }
}
