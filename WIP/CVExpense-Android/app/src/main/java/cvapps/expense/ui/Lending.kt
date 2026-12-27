package cvapps.expense.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.expense.Bell
import cvapps.expense.Hub
import cvapps.expense.ToastMsg
import cvapps.expense.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

// ── the tab ───────────────────────────────────────────────────
@Composable
fun LendingTab() {
    val sn = rememberSnap(); val l = sn.lend; val p = pal
    var side by remember { mutableStateOf("all") }
    var q by remember { mutableStateOf("") }
    var folded by remember { mutableStateOf(true) }
    val stage = rememberStage(5)
    TabPage(Tab.Lending, t("nav.friends")) {
        Tx(t("nav.friends"), Ty.h1, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 4.dp).reveal("n.h"), maxLines = 1)
        Seen("n.trips", 1) { TripStrip(sn) }
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 14.dp).reveal("n.l", 2)) {
            Tx(t("nav.lending"), Ty.h3, maxLines = 1)
            Tx(if (l.people.isEmpty()) t("ln.sub") else if (l.open.isEmpty()) t("ln.all_even") else t(if (l.open.size == 1) "ln.open1" else "ln.open", "n" to l.open.size), Ty.sm, p.muted)
        }
        if (l.people.isEmpty()) { Seen("n.empty", 1) { LendEmpty() }; return@TabPage }
        Seen("n.sum", 1) { Totals(sn) }
        Seen("n.act", 2) { Actions() }
        if (l.people.size > 7) Field(q, { q = it }, t("ln.find"), Modifier.fillMaxWidth(), "search", fill = p.card, trailing = if (q.isNotEmpty()) ({ IconBtn("x", t("c.close"), size = 38.dp, iconSize = 17.dp) { q = "" } }) else null)
        if (l.get > 0 && l.owe > 0) Seen("n.seg", 3) { Seg(listOf("all" to t("l.all"), "get" to t("ln.get"), "owe" to t("ln.owe")), side, Modifier.fillMaxWidth(), true) { side = it } }
        val find = q.trim().lowercase()
        fun ok(x: Person) = (find.isEmpty() || x.name.lowercase().contains(find)) && (side == "all" || l.get == 0.0 || l.owe == 0.0 || (side == "get") == (x.balance > 0))
        val open = l.open.filter(::ok)
        if (stage > 2 && open.isNotEmpty()) Seen("n.open", 3) { People(open, sn) }
        if (open.isEmpty() && find.isNotEmpty()) None(t("l.no_match", "q" to q.trim()), Modifier.padding(horizontal = 4.dp))
        val done = l.done.filter { find.isEmpty() || it.name.lowercase().contains(find) }
        if (stage > 3 && done.isNotEmpty()) Seen("n.done", 4) {
            val turn by animateFloatAsState(if (folded) 0f else 1f, snappy(), label = "fold")
            Column(Modifier.fillMaxWidth().card(p)) {
                Row(Modifier.tap { folded = !folded }.fillMaxWidth().padding(horizontal = dims.pad, vertical = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Tx("${t("ln.settled")} · ${done.size}", Ty.body, p.muted); Icon("chevD", p.dim, 17.dp, Modifier.graphicsLayer { rotationZ = 180f * turn })
                }
                AnimatedVisibility(!folded || find.isNotEmpty(), enter = expandVertically(spring(.88f, 380f)) + fadeIn(tween(240, 60)), exit = shrinkVertically(spring(1f, 500f)) + fadeOut(tween(120))) { Column(Modifier.padding(bottom = 6.dp)) { for (x in done) key(x.id) { PersonRow(x, sn) } } }
            }
        }
    }
}

@Composable
private fun LendEmpty() = Column(Modifier.fillMaxWidth().card(pal).padding(horizontal = 20.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val p = pal; val e = rememberEnter(ms = 1100, wait = 150)
    // two people, money sliding between them
    Spacer(Modifier.size(190.dp, 64.dp).drawBehind {
        val r = 30.dp.toPx(); val y = size.height / 2; val a = Offset(r, y); val b = Offset(size.width - r, y); val s = 26.dp.toPx(); val v = e.value
        for ((c, col) in listOf(a to p.ok, b to p.accent)) { drawCircle(p.card2, r * v, c); icon("kid", col, s, Offset(c.x - s / 2, c.y - s / 2), 1.9f, v) }
        val x0 = a.x + r + 10.dp.toPx(); val x1 = b.x - r - 10.dp.toPx(); val z = 30.dp.toPx(); val cx = x0 + (x1 - x0) * (.2f + .3f * v)
        icon("lend", p.text, z, Offset(cx - z / 2, y - z / 2), 2f, v)
    })
    Tx(t("ln.empty_t"), Ty.h3, modifier = Modifier.padding(top = 18.dp), align = TextAlign.Center)
    Tx(t("ln.empty_b"), Ty.body, p.muted, Modifier.padding(top = 6.dp, bottom = 20.dp).widthIn(max = 320.dp), align = TextAlign.Center)
    val a = rememberAnchor(); val b = rememberAnchor()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn(t("ln.add"), "plus", Look.Solid, Modifier.anchor(a)) { Nav.open(Page.Entry(null, lend = true), a.rect, 13.dp, Hub.accent) }
        Btn(t("ln.split"), "split", modifier = Modifier.anchor(b)) { Nav.open(Page.Split, b.rect, 13.dp) }
    }
}

@Composable
private fun Totals(sn: Snap) = Card {
    val p = pal; val l = sn.lend; val c = sn.cur
    Row(Modifier.fillMaxWidth()) {
        for ((get, v) in listOf(true to l.get, false to l.owe)) Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(if (get) "down" else "up", if (get) p.ok else p.danger, 14.dp, weight = 2.3f); Spacer(Modifier.width(6.dp)); Tx(t(if (get) "ln.get" else "ln.owe"), Ty.sm, p.muted, maxLines = 1) }
            Figure(num(v, c, compact = v >= 1e6, dec = 0), c, Ty.fig, modifier = Modifier.padding(top = 5.dp), wait = if (get) 0 else 90)
        }
    }
    // one bar shared by both sides: whoever is owed more pushes the gap over
    val sum = l.get + l.owe; val active = LocalActive.current.value
    val cut = remember { Animatable(.5f) }; val e = rememberEnter(ms = 900, wait = 150)
    LaunchedEffect(l.get, l.owe, active) { if (active && sum > 0) cut.animateTo((l.get / sum).toFloat(), spring(.75f, 130f)) }
    val hatch = rememberHatch(p.dim.copy(alpha = .6f))
    Spacer(Modifier.padding(top = 16.dp).fillMaxWidth().height(12.dp).drawBehind {
        val r = 4.dp.toPx(); val g = 3.dp.toPx(); val w = size.width
        if (sum <= 0) { rr(p.card2, r); drawRoundRect(hatch, cornerRadius = CornerRadius(r)); return@drawBehind }
        val x = w * cut.value.coerceIn(0f, 1f); val k = e.value; val solo = l.get == 0.0 || l.owe == 0.0
        if (l.get > 0) { val ww = (if (solo) x else x - g / 2) * k; if (ww > 1) rr(p.ok, minOf(r, ww / 2), sz = Size(ww, size.height)) }
        if (l.owe > 0) { val ww = (if (solo) w - x else w - x - g / 2) * k; if (ww > 1) rr(p.danger, minOf(r, ww / 2), Offset(w - ww, 0f), Size(ww, size.height)) }
    })
    val net = l.get - l.owe
    if (l.get > 0 && l.owe > 0) Tx(if (abs(net) < .005) t("ln.net_0") else t(if (net > 0) "ln.net_get" else "ln.net_owe", "v" to money(abs(net), c, dec = 0)), Ty.sm, p.dim, Modifier.padding(top = 11.dp))
}

@Composable
private fun Actions() = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    @Composable fun one(text: String, icon: String, tint: Color, m: Modifier, page: () -> Page) {
        val a = rememberAnchor()
        Column(m.anchor(a).tap { Nav.open(page(), a.rect, 16.dp) }.card(pal, 16.dp).padding(horizontal = 8.dp, vertical = 13.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, tint, 20.dp, weight = 2f); Tx(text, Ty.smM, modifier = Modifier.padding(top = 7.dp), maxLines = 1) }
    }
    one(t("ln.gave"), "up", pal.danger, Modifier.weight(1f)) { Page.Entry(null, lend = true) }
    one(t("ln.got"), "down", pal.ok, Modifier.weight(1f)) { Page.Entry(null, lend = true, got = true) }
    one(t("ln.split_s"), "split", pal.accent, Modifier.weight(1f)) { Page.Split }
}

// ── people ────────────────────────────────────────────────────
@Composable
fun Face(name: String, size: Dp) {
    val p = pal; val c = p.tint(PALETTE[Math.floorMod(name.trim().lowercase().hashCode(), 9)])
    val ini = remember(name) { name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() && it[0].isLetterOrDigit() }.take(2).joinToString("") { it.take(1) }.uppercase().ifEmpty { "?" } }
    Box(Modifier.size(size).drawBehind { drawCircle(lerp(p.card, c, if (p.dark) .2f else .16f)) }, Alignment.Center) { Tx(ini, if (size > 50.dp) Ty.h2 else Ty.smM, c, maxLines = 1) }
}

/** "Due Fri 26 Dec", "Due today" or "Late since…". */
@Composable
private fun dueText(x: Person, now: Int): Pair<String, Color>? {
    val d = x.dueDay ?: return null
    if (x.settled) return null
    return if (d < now) t("ln.late", "d" to fmtDay(d)) to pal.danger else if (d == now) t("ln.due_today") to pal.warn else t("ln.due", "d" to fmtDay(d)) to pal.dim
}

@Composable
private fun People(list: List<Person>, sn: Snap) = Column(Modifier.fillMaxWidth().card(pal).padding(vertical = 6.dp)) { for (x in list) key(x.id) { PersonRow(x, sn) } }

@Composable
fun PersonRow(x: Person, sn: Snap, onOpen: () -> Unit = {}) {
    val p = pal; val a = rememberAnchor(); val due = dueText(x, sn.a.t); val last = x.loans.firstOrNull()
    Row(Modifier.anchor(a).tap { onOpen(); Nav.open(Page.Who(x.id), a.rect, 14.dp) }.fillMaxWidth().padding(horizontal = dims.pad, vertical = if (Hub.compact) 8.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Face(x.name, 40.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Tx(x.name, Ty.bodyM, maxLines = 1)
            Tx(due?.first ?: last?.let { l -> relDay(l.day) + if (l.note.isNotEmpty()) " · ${l.note}" else "" } ?: "", Ty.xs, due?.second ?: p.dim, maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        if (x.settled) Icon("check", p.ok, 18.dp, weight = 2.2f) else Column(horizontalAlignment = Alignment.End) {
            Tx(money(abs(x.balance), sn.cur), Ty.bodyM, if (x.balance > 0) p.ok else p.danger, maxLines = 1)
            Tx(t(if (x.balance > 0) "ln.get_s" else "ln.owe_s"), Ty.xs, p.dim, maxLines = 1)
        }
    }
}

// ── one person ────────────────────────────────────────────────
@Composable
fun WhoPage(id: String) {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val ctx = LocalContext.current
    val held = remember { arrayOfNulls<Person>(1) }
    val now = sn.lend.find(id)
    LaunchedEffect(now == null) { if (now == null) close() } // deleted here or on another device
    val x = now ?: held[0] ?: return
    held[0] = x
    val c = sn.cur; val bal = x.balance
    // balance after each entry, newest first
    val run = remember(x.loans) { val out = DoubleArray(x.loans.size); var s = 0.0; for (i in x.loans.indices.reversed()) { s += if (x.loans[i].gave) x.loans[i].amount else -x.loans[i].amount; out[i] = s }; out }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.statusBarsPadding().widthIn(max = MaxW).fillMaxWidth().height(TopH).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val e = rememberAnchor()
            IconBtn("chevL", t("x.back"), size = 44.dp, iconSize = 22.dp, tint = p.text, onClick = close); Spacer(Modifier.weight(1f))
            if (x.loans.isNotEmpty()) IconBtn("share", t("ln.share"), size = 44.dp, tint = p.text) { ctx.shareText(statement(x, c)) }
            IconBtn("edit", t("ln.edit"), Modifier.anchor(e), size = 44.dp, tint = p.text) { Nav.open(Page.EditWho(x.id), e.rect, 12.dp) }
        }
        LazyColumn(Modifier.weight(1f).widthIn(max = MaxW).fillMaxWidth(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
            item("top") {
                Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.rise(0)) { Face(x.name, 68.dp) }
                    Tx(x.name, Ty.h2, modifier = Modifier.rise(1).padding(top = 12.dp, start = 16.dp, end = 16.dp), maxLines = 1)
                    if (x.phone.isNotEmpty()) Tx(x.phone, Ty.sm, p.dim, Modifier.rise(1), maxLines = 1)
                    Tx(t(if (x.settled) "ln.settled" else if (bal > 0) "ln.get" else "ln.owe"), Ty.body, p.muted, Modifier.rise(2).padding(top = 18.dp))
                    Figure(num(abs(bal), c), c, Ty.figXl, if (x.settled) p.text else if (bal > 0) p.ok else p.danger, modifier = Modifier.rise(2))
                    if (!x.settled) {
                        val d = rememberAnchor(); val due = dueText(x, sn.a.t)
                        Row(Modifier.rise(3).padding(top = 10.dp).anchor(d).tap { Nav.open(Page.Due(x.id), d.rect, 18.dp) }.bg(p.card2, 18.dp).height(36.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon("bell", due?.second?.let { if (it == p.dim) p.muted else it } ?: p.muted, 15.dp); Spacer(Modifier.width(8.dp))
                            Tx(due?.first ?: t("ln.add_due"), Ty.smM, due?.second?.let { if (it == p.dim) p.text else it } ?: p.muted, maxLines = 1)
                        }
                        Row(Modifier.rise(4).padding(top = 18.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                            if (bal > 0) Btn(t("ln.remind"), "chat", modifier = Modifier.weight(1f), h = 48.dp) { ctx.shareText(t("ln.msg", "n" to x.name.substringBefore(' '), "v" to money(bal, c)) + (x.dueDay?.let { " (" + t("ln.due", "d" to fmtDay(it)) + ")" } ?: "")) }
                            val s = rememberAnchor()
                            Btn(t("ln.settle"), "check", modifier = Modifier.weight(1f).anchor(s), h = 48.dp) { Nav.open(Page.Owe(x.id, bal < 0, settle = abs(bal)), s.rect, 13.dp, p.card2) }
                        }
                    }
                }
            }
            itemsIndexed(x.loans, { _, l -> l.id }) { i, l ->
                val a = rememberAnchor(); val first = i == 0; val last = i == x.loans.lastIndex
                Box(Modifier.animateItem(fadeInSpec = tween(260), placementSpec = spring(.82f, 380f), fadeOutSpec = tween(130)).rise(5 + minOf(i, 4)).slab(p, first, last).padding(top = if (first) 6.dp else 0.dp, bottom = if (last) 6.dp else 0.dp)) {
                    Row(Modifier.anchor(a).tap { Nav.open(Page.Owe(x.id, l.gave, l), a.rect, 14.dp) }.fillMaxWidth().padding(horizontal = dims.pad, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        val col = if (l.gave) p.danger else p.ok
                        Spacer(Modifier.size(38.dp).drawBehind { rr(p.card2, size.width * .28f); val z = 18.dp.toPx(); icon(if (l.gave) "up" else "down", col, z, Offset((size.width - z) / 2, (size.height - z) / 2), 2f) })
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Tx(t(if (l.gave) "ln.gave" else "ln.got"), Ty.bodyM, maxLines = 1); Tx(relDay(l.day) + if (l.note.isNotEmpty()) " · ${l.note}" else "", Ty.xs, p.dim, maxLines = 1) }
                        Column(horizontalAlignment = Alignment.End) { Tx(money(l.amount, c), Ty.bodyM, maxLines = 1); Tx(t("ln.bal", "v" to money(abs(run[i]), c)), Ty.xs, p.dim, maxLines = 1) }
                    }
                }
            }
            if (x.loans.isEmpty()) item("none") { None(t("ln.no_entries"), Modifier.fillMaxWidth().padding(horizontal = 6.dp)) }
        }
        Row(Modifier.widthIn(max = MaxW).fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            for (gave in listOf(true, false)) {
                val a = rememberAnchor(); val col = if (gave) p.danger else p.ok
                Row(Modifier.weight(1f).anchor(a).tap { Nav.open(Page.Owe(x.id, gave), a.rect, 14.dp) }.bg(col.copy(alpha = .14f), 14.dp).height(54.dp), Arrangement.Center, Alignment.CenterVertically) { Icon(if (gave) "up" else "down", col, 18.dp, weight = 2.2f); Spacer(Modifier.width(8.dp)); Tx(t(if (gave) "ln.gave" else "ln.got"), Ty.btn, col, maxLines = 1) }
            }
        }
    }
}

fun Context.shareText(s: String) { runCatching { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), null)) } }
/** The history in words the other person can read, written from your side ("I gave…"). */
private fun statement(x: Person, c: String) = buildString {
    append(x.name).append('\n')
    for (l in x.loans.reversed()) { append("${fmtDay(l.day)} · ${t(if (l.gave) "ln.s_gave" else "ln.s_got", "v" to money(l.amount, c))}"); if (l.note.isNotEmpty()) append(" · ${l.note}"); append('\n') }
    append(if (x.settled) t("ln.settled") else t(if (x.balance > 0) "ln.s_get" else "ln.s_owe", "v" to money(abs(x.balance), c)))
}

@Composable
fun EditWhoSheet(id: String) {
    val sn = rememberSnap(); val x = sn.lend.find(id); val close = LocalClose.current; val buzz = rememberBuzz()
    var name by remember { mutableStateOf(x?.name ?: "") }; var phone by remember { mutableStateOf(x?.phone ?: "") }
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(t("ln.edit"))
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
            Field(name, { name = it }, t("ln.name_ph"), Modifier.fillMaxWidth().semantics { contentDescription = t("ln.name_ph") }, "kid", max = 60)
            Field(phone, { phone = it }, t("ln.phone"), Modifier.fillMaxWidth().semantics { contentDescription = t("ln.phone") }, "phone", max = 24, phone = true)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            if (x != null) ArmedIcon { close(); Hub.removePerson(x) }
            Btn(t("tx.save_ch"), look = Look.Solid, modifier = Modifier.weight(1f), h = 52.dp) { if (x == null || name.isBlank()) buzz.reject() else { Hub.editPerson(x, name, phone.trim()); buzz.confirm(); close() } }
        }
        BottomGap()
    }
}

// ── due dates ─────────────────────────────────────────────────
/** Asks for notifications the first time something needs them, never before. */
@Composable
fun rememberNotifyAsk(then: (Boolean) -> Unit = {}): () -> Unit {
    val ctx = LocalContext.current; val done by rememberUpdatedState(then)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (!ok) Hub.toast = ToastMsg(t("bell.off"), ms = 6000); done(ok) }
    return { if (Bell.allowed(ctx)) done(true) else if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

@Composable
fun DueSheet(id: String) {
    val sn = rememberSnap(); val x = sn.lend.find(id); val close = LocalClose.current; val buzz = rememberBuzz(); val td = sn.a.t
    val ask = rememberNotifyAsk()
    fun set(d: Int?) { if (x != null) { Hub.setDue(x, d?.let(::str) ?: ""); buzz.confirm(); if (d != null) ask() }; close() }
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(t("ln.due_t"))
        Tx(t("ln.due_sub"), Ty.sm, pal.dim, Modifier.padding(horizontal = 18.dp).padding(bottom = 12.dp))
        DueChips(td, x?.dueDay) { set(it) }
        Box(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp)) { Calendar(x?.dueDay ?: (td + 7), future = true) { set(it) } }
        if (x?.dueDay != null) Btn(t("ln.no_due"), modifier = Modifier.padding(horizontal = 16.dp).padding(top = 10.dp).fillMaxWidth(), h = 48.dp) { set(null) }
        BottomGap()
    }
}
@Composable
fun DueChips(td: Int, sel: Int?, onPick: (Int) -> Unit) = ChipRow {
    val end = firstDay(monthOf(td) + 1) - 1
    // near the end of a month two of these can be the same day: show it once
    for ((k, d) in listOf("ln.in_week" to td + 7, "ln.in_2w" to td + 14, "ln.month_end" to end, "ln.in_month" to nextMonth(td, dateOf(td).dayOfMonth)).distinctBy { it.second }) if (d > td) Chip(t(k), sel == d) { onPick(d) }
}

// ── choosing people ───────────────────────────────────────────
/** The phone's own contact screen. It hands over the one contact you tap, so the app needs no access to the rest. */
private class PickPhone : ActivityResultContract<Unit, Pair<Boolean, Uri?>>() {
    override fun createIntent(context: Context, input: Unit) = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
    /** Whether something was picked, and where to read it. */
    override fun parseResult(resultCode: Int, intent: Intent?) = (resultCode == Activity.RESULT_OK) to (intent?.data ?: intent?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri)
}

@Composable
fun rememberContactPicker(onPick: (String, String) -> Unit): () -> Unit {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val pick by rememberUpdatedState(onPick)
    val go = rememberLauncherForActivityResult(PickPhone()) { (picked, uri) ->
        if (picked) scope.launch {
            fun read() = if (uri == null) null else runCatching {
                ctx.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)!!
                    .use { if (it.moveToFirst()) (it.getString(0) ?: "") to (it.getString(1) ?: "") else null }
            }.getOrNull()
            // a contact saved a moment ago can take a second look to show up
            val r = withContext(Dispatchers.IO) { read() ?: run { delay(400); read() } }
            if (r == null || (r.first.isBlank() && r.second.isBlank())) Hub.toast = ToastMsg(t("ln.no_contact"), error = true) else pick(r.first.ifBlank { r.second }, r.second)
        }
    }
    return { runCatching { go.launch(Unit) }.onFailure { Hub.toast = ToastMsg(t("ln.no_contact"), error = true) } }
}

/** What is being typed about a lending entry. Kept outside the fields so switching to Expense and back loses nothing. */
class LendDraft(x: Person?, l: Loan?, gave: Boolean) {
    var gave by mutableStateOf(l?.gave ?: gave)
    var name by mutableStateOf(x?.name ?: ""); var phone by mutableStateOf("")
    var day by mutableStateOf(l?.day ?: today())
    var due by mutableStateOf(x?.dueDay); var dueSet by mutableStateOf(false)
    var note by mutableStateOf(l?.note ?: "")
    var miss by mutableStateOf(0)

    /** True once it is saved. Shakes whatever is missing otherwise. */
    fun save(ty: Typed, fixed: Person?, old: Loan?): Boolean {
        val v = ty.value
        if (v <= 0) { ty.no(); return false }
        if (fixed == null && name.isBlank()) { miss++; return false }
        val (x, new) = if (fixed != null) fixed to false else Hub.personFor(name, phone)
        Hub.addLoan(x, new, Loan(old?.id ?: Hub.newId(), gave, v, str(day), note.trim(), old?.createdAt ?: System.currentTimeMillis()), if (dueSet) due?.let(::str) ?: "" else null)
        return true
    }
}

@Composable
fun WhoField(name: String, miss: Int, onFocus: (Boolean) -> Unit, onName: (String) -> Unit, onContact: (String, String) -> Unit) {
    val p = pal; val pick = rememberContactPicker(onContact); val shake = rememberShake(miss); val fm = LocalFocusManager.current
    Field(name, onName, t("ln.who"), Modifier.fillMaxWidth().padding(horizontal = 16.dp).graphicsLayer { translationX = shake.value.dp.toPx() }.semantics { contentDescription = t("ln.name_ph") }, "kid", max = 60, onFocus = onFocus, trailing = {
        Row(Modifier.tap { fm.clearFocus(); pick() }.bg(p.card3, 10.dp).height(38.dp).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically) { Icon("contact", p.text, 16.dp); Spacer(Modifier.width(7.dp)); Tx(t("ln.contacts"), Ty.smM, maxLines = 1) }
    })
}

/** The lending half of the entry sheet. */
@Composable
fun LendFields(d: LendDraft, sn: Snap, fixed: Person?, pad: Int, onPad: (Int) -> Unit, withDue: Boolean = true, onType: (Boolean) -> Unit) {
    val fm = LocalFocusManager.current; val buzz = rememberBuzz(); val td = sn.a.t; val p = pal
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Seg(listOf(true to t("ln.gave"), false to t("ln.got")), d.gave, Modifier.rise(1).padding(horizontal = 16.dp).fillMaxWidth(), true) { d.gave = it }
        if (fixed == null) {
            WhoField(d.name, d.miss, { onType(it); if (it) onPad(0) }, { d.name = it; d.phone = "" }) { n, ph -> d.name = n; d.phone = ph; buzz.tick() }
            val q = d.name.trim().lowercase()
            val near = remember(sn.lend, q) { sn.lend.people.sortedByDescending { it.last }.filter { q.isEmpty() || (it.name.lowercase().contains(q) && it.name.lowercase() != q) }.take(12) }
            if (near.isNotEmpty()) ChipRow { for (x in near) key(x.id) { Chip(x.name, false) { d.name = x.name; d.phone = x.phone; fm.clearFocus(); buzz.tick() } } }
        }
        ChipRow {
            Chip(t("tx.today"), d.day == td && pad != 1) { d.day = td; onPad(0); buzz.tick() }
            if (fixed == null || d.day == td - 1) Chip(t("tx.yesterday"), d.day == td - 1 && pad != 1) { d.day = td - 1; onPad(0); buzz.tick() }
            Chip(if (d.day == td || d.day == td - 1) t("tx.pick") else fmtDay(d.day), pad == 1 || d.day < td - 1 || d.day > td, "calendar") { fm.clearFocus(); onPad(if (pad == 1) 0 else 1); buzz.tick() }
            if (withDue) Chip(d.due?.let { t("ln.due", "d" to fmtDay(it)) } ?: t("ln.due_t"), pad == 2 || d.due != null, "bell") { fm.clearFocus(); if (d.due != null && pad != 2) { d.due = null; d.dueSet = true } else onPad(if (pad == 2) 0 else 2); buzz.tick() }
        }
        Field(d.note, { d.note = it }, t("tx.note_ph"), Modifier.padding(horizontal = 16.dp).fillMaxWidth().semantics { contentDescription = t("tx.note") }, "edit", onFocus = { onType(it); if (it) onPad(0) })
        if (fixed == null) Tx(t("ln.apart"), Ty.xs, p.dim, Modifier.padding(horizontal = 18.dp))
    }
}

/** A new or existing entry for one person, or paying them off (the amount is filled in, change it for a part payment). */
@Composable
fun OweSheet(pg: Page.Owe) {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val fm = LocalFocusManager.current
    val x = sn.lend.find(pg.person) ?: return
    val ty = remember { Typed(pg.loan?.amount ?: pg.settle) }; val d = remember { LendDraft(x, pg.loan, pg.gave) }
    var pad by remember { mutableStateOf(0) }; var typing by remember { mutableStateOf(false) }
    val ask = rememberNotifyAsk()
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(if (pg.settle > 0) "${t("ln.settle")} · ${x.name}" else x.name)
        AmountBox(ty, sn.cur, if (d.gave) p.text else p.ok, !typing && pad == 0) { fm.clearFocus(); pad = 0 }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { LendFields(d, sn, x, pad, { pad = it }, withDue = pg.settle == 0.0) { typing = it }; Spacer(Modifier.height(2.dp)) }
        PadArea(pad, ty, if (pad == 2) d.due ?: (sn.a.t + 7) else d.day) { v -> if (pad == 2) { d.due = v; d.dueSet = true; ask() } else d.day = v; pad = 0; buzz.tick() }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
            if (pg.loan != null) ArmedIcon { Hub.removeLoan(x, pg.loan); close() }
            Btn(if (pg.loan != null) t("tx.save_ch") else if (pg.settle > 0) t("ln.settle") else t("tx.save"), look = Look.Solid, modifier = Modifier.weight(1f), h = 52.dp) { if (d.save(ty, x, pg.loan)) { buzz.confirm(); close() } else buzz.reject() }
        }
        BottomGap()
    }
}

// ── splitting a bill ──────────────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplitSheet() {
    val sn = rememberSnap(); val p = pal; val c = sn.cur; val close = LocalClose.current; val buzz = rememberBuzz(); val fm = LocalFocusManager.current
    val ty = remember { Typed(0.0) }
    val picked = remember { mutableStateListOf<Pair<String, String>>() }
    var typed by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var miss by remember { mutableStateOf(0) }
    var me by remember { mutableStateOf(true) }; var log by remember { mutableStateOf(true) }; var typing by remember { mutableStateOf(false) }
    fun has(n: String) = picked.any { it.first.equals(n.trim(), true) }
    fun add(n: String, ph: String) { if (n.isNotBlank() && !has(n)) picked += n.trim() to ph }
    val cat = remember(sn.s) { val l = sn.s.cats(false); val r = Hub.recall("cat:false", l[0].id); l.firstOrNull { it.id == r } ?: l[0] }
    val total = ty.value; val ways = picked.size + if (me) 1 else 0; val each = shareOf(total, ways, c); val mine = if (me) Math.round((total - each * picked.size) * 100) / 100.0 else 0.0
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(t("ln.split"))
        AmountBox(ty, c, p.text, !typing) { fm.clearFocus() }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            WhoField(typed, miss, { typing = it; if (!it) { add(typed, ""); typed = "" } }, { v -> val q = v.split(','); q.dropLast(1).forEach { add(it, "") }; typed = if (q.size > 1) q.last().trimStart() else v }) { n, ph -> add(n, ph); buzz.tick() }
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                Chip(t("ln.me"), me) { me = !me; buzz.tick() }
                for ((n, ph) in picked.toList()) key(n) { Chip(n, true) { picked.remove(n to ph); buzz.tick() } }
                val q = typed.trim().lowercase()
                for (x in sn.lend.people.filter { !has(it.name) && (q.isEmpty() || it.name.lowercase().contains(q)) }.sortedByDescending { it.last }.take(8)) key("+" + x.id) { Chip(x.name, false) { add(x.name, x.phone); typed = ""; buzz.tick() } }
            }
            Field(note, { note = it }, t("tx.note_ph"), Modifier.padding(horizontal = 16.dp).fillMaxWidth().semantics { contentDescription = t("tx.note") }, "edit", onFocus = { typing = it })
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).bg(p.card2, 14.dp).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Tx(if (picked.isEmpty()) t("ln.pick_ppl") else t("ln.each", "v" to money(each, c)), Ty.bodyM, if (picked.isEmpty()) p.muted else p.text, maxLines = 1)
                    if (me) Tx(t("ln.log_mine", "v" to money(mine, c), "c" to cat.name), Ty.xs, p.dim, maxLines = 2)
                }
                if (me) { Spacer(Modifier.width(10.dp)); Toggle(log, t("ln.log_mine", "v" to money(mine, c), "c" to cat.name)) { log = it } }
            }
            Spacer(Modifier.height(2.dp))
        }
        PadArea(0, ty, 0) { }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp)) {
            Btn(t("ln.split_go"), look = Look.Solid, modifier = Modifier.fillMaxWidth(), h = 52.dp) {
                add(typed, ""); typed = ""
                val n = picked.size + if (me) 1 else 0; val e = shareOf(total, n, c)
                if (total <= 0 || e <= 0) { ty.no(); buzz.reject() } else if (picked.isEmpty()) { miss++; buzz.reject() } else {
                    Hub.split(total, e, picked.toList(), note.trim(), if (me && log) cat.id else null); buzz.confirm(); close()
                }
            }
        }
        BottomGap()
    }
}
