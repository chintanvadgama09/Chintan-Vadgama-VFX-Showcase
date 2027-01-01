package cvapps.expense.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.ToastMsg
import cvapps.expense.data.*
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale

// Friends on a trip: who is waiting, who may do what, what happened, and how to pay each other.

/** The trip this sheet is about, also while it is closing after the trip has gone. */
@Composable
fun heldTrip(sn: Snap, id: String): Trip? { val held = remember { arrayOfNulls<Trip>(1) }; val x = sn.trip(id) ?: held[0]; held[0] = x; return x }

fun Trip.role(m: Mate): String = when {
    !shared -> ""
    m.uid.isEmpty() -> t("tr.r_none")
    m.uid == owner -> t("tr.r_owner")
    m.uid in admins -> t("tr.r_admin")
    else -> t("tr.joined")
}

// ── waiting to be let in ──────────────────────────────────────
/** Seen by admins, at the top of the trip. */
@Composable
fun Requests(x: Trip) = Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = dims.gap).card(pal).padding(vertical = 6.dp)) {
    val p = pal; val buzz = rememberBuzz()
    for (a in x.asks) key(a.uid) {
        val n = a.name.ifEmpty { "?" }
        Row(Modifier.fillMaxWidth().padding(start = dims.pad, end = 8.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Face(n, 36.dp)
            Column(Modifier.weight(1f).padding(horizontal = 11.dp)) { Tx(n, Ty.bodyM, maxLines = 1); Tx(t("tr.ask_s"), Ty.xs, p.dim, maxLines = 2) }
            Btn(t("tr.let_in"), look = Look.Solid, h = 40.dp) { buzz.confirm(); Hub.answer(x, a, true) }
            IconBtn("x", t("tr.decline", "n" to n), iconSize = 18.dp) { buzz.tick(); Hub.answer(x, a, false) }
        }
    }
}

/** Seen by the one who asked, on the Friends tab. */
@Composable
fun WaitRow(w: Wait) {
    val p = pal; val buzz = rememberBuzz()
    Row(Modifier.padding(bottom = dims.gap).fillMaxWidth().card(p).padding(start = dims.pad, end = 6.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon("lock", p.accent, 18.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Tx(w.name.ifEmpty { Trip.showCode(w.code) }, Ty.bodyM, maxLines = 1); Tx(t("tr.waiting"), Ty.xs, p.dim, maxLines = 2) }
        IconBtn("x", t("tr.wait_x"), iconSize = 18.dp) { buzz.tick(); Hub.cancelWait(w) }
    }
}

// ── one person ────────────────────────────────────────────────
@Composable
fun MemberSheet(pg: Page.Member) {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val ctx = LocalContext.current
    val x = heldTrip(sn, pg.trip) ?: return; val m = x.mate(pg.id) ?: run { LaunchedEffect(Unit) { close() }; return }
    val mine = m.id == x.me; val edits = mine || x.boss; val pays = x.cur == "INR"; val ownUpi = mine || (x.boss && m.uid.isEmpty())
    var name by remember { mutableStateOf(m.name) }; var upi by remember { mutableStateOf(m.upi.ifEmpty { if (mine) sn.s.upi else "" }) }
    var miss by remember { mutableIntStateOf(0) }; val shake = rememberShake(miss)
    fun save() {
        val u = if (upi.isBlank()) "" else readUpi(upi) ?: run { miss++; buzz.reject(); Hub.toast = ToastMsg(t("tr.upi_bad"), error = true); return }
        Hub.editMate(x, m, name, u); buzz.confirm(); close()
    }
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(x.nameOf(m.id))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
            Row(Modifier.rise(0).fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Face(m.name, 52.dp)
                Column(Modifier.padding(start = 13.dp)) {
                    Tx(m.name, Ty.bodyM, maxLines = 1); val r = x.role(m); if (r.isNotEmpty()) Tx(r, Ty.sm, p.muted)
                }
            }
            if (edits) Field(name, { name = it }, t("ln.name_ph"), Modifier.rise(1).fillMaxWidth().semantics { contentDescription = t("ln.name_ph") }, "kid", max = 40)
            if (pays && ownUpi) {
                Field(upi, { upi = it.trim() }, t("tr.upi_ph"), Modifier.rise(2).fillMaxWidth().graphicsLayer { translationX = shake.value.dp.toPx() }.semantics { contentDescription = t("tr.upi") }, "phone", max = 96)
                Tx(t(if (mine) "tr.upi_s" else "tr.upi_s2", "n" to m.name), Ty.xs, p.dim, Modifier.padding(horizontal = 4.dp))
            } else if (pays && m.upi.isNotEmpty()) Row(Modifier.tap(t("tr.copy")) { ctx.copyText(m.upi); buzz.confirm() }.fillMaxWidth().bg(p.card2, 13.dp).padding(horizontal = 15.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Tx(t("tr.upi"), Ty.xs, p.dim); Tx(m.upi, Ty.body, maxLines = 1) }; Tx(t("tr.copy"), Ty.smM, p.accent)
            }
            if (x.shared && x.mineToEnd && !mine && m.uid.isNotEmpty()) {
                SetRow(t("tr.r_admin"), t("tr.admin_s")) { Toggle(m.uid in x.admins, t("tr.r_admin")) { buzz.tick(); Hub.setAdmin(x, m, it) } }
                ArmedBtn(t("tr.hand"), t("tr.hand_q", "n" to m.name), "repeat", Modifier.fillMaxWidth(), 46.dp) { Hub.handOver(x, m); close() }
                Tx(t("tr.hand_s"), Ty.xs, p.dim, Modifier.padding(horizontal = 4.dp))
            }
            if (x.canRemove(m)) ArmedBtn(t("tr.out"), t("tr.out_q", "n" to m.name), "logout", Modifier.fillMaxWidth(), 46.dp) { Hub.removeMate(x, m); close() }
            else if (!mine && x.boss && m.uid.isEmpty()) Tx(t("tr.cant_out"), Ty.xs, p.dim, Modifier.padding(horizontal = 4.dp))
        }
        if (edits) Btn(t("tx.save_ch"), look = Look.Solid, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(), h = 52.dp) { save() }
        BottomGap()
    }
}

/** Everybody, with what they may do. Tapping one opens them. */
@Composable
fun PeopleList(x: Trip) {
    val p = pal
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().bg(p.card2, 14.dp).padding(vertical = 5.dp)) {
        for (m in x.people) key(m.id) {
            val a = rememberAnchor()
            Row(Modifier.anchor(a).tap { Nav.open(Page.Member(x.id, m.id), a.rect, 12.dp) }.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Face(m.name, 32.dp)
                Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
                    Tx(x.nameOf(m.id) + if (m.id == x.me && !isMe(m.name)) " · ${m.name}" else "", Ty.sm, maxLines = 1)
                    val r = x.role(m); if (r.isNotEmpty()) Tx(r, Ty.tab, if (x.isBoss(m.uid)) p.accent else if (m.uid.isNotEmpty()) p.ok else p.dim, maxLines = 1)
                }
                Icon("chevR", p.dim, 15.dp)
            }
        }
        for (u in x.nameless) key(u) {
            val n = x.nameless(u)?.ifEmpty { null } ?: "?"
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Face(n, 32.dp); Column(Modifier.weight(1f).padding(horizontal = 11.dp)) { Tx(n, Ty.sm, maxLines = 1); Tx(t("tr.r_new"), Ty.tab, p.dim, maxLines = 2) }
                if (x.boss && u != x.owner && (x.mineToEnd || u !in x.admins)) ArmedBtn(t("tr.out_1"), t("tx.confirm"), null, h = 36.dp) { Hub.removeAccount(x, u, n) }
            }
        }
    }
}

// ── an expense you can look at but not change ─────────────────
@Composable
fun SeeCost(x: Trip, c: Cost, sn: Snap) {
    val p = pal; val cat = sn.s.cat(c.category)
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(if (c.pay) t("tr.settled_row") else c.note.ifEmpty { cat.name })
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 6.dp)) {
            Figure(num(c.amount, x.cur, dec = if (paise(c.amount) % 100 == 0L) 0 else 2), x.cur, Ty.figXl, if (c.pay) p.ok else p.text, modifier = Modifier.rise(0))
            Tx(listOf(if (c.pay) "${x.nameOf(c.by)} → ${x.nameOf(c.to)}" else t(if (c.by == x.me) "tr.by_you" else "tr.by", "n" to x.nameOf(c.by)), fmtDay(c.day)).joinToString(" · "), Ty.sm, p.muted, Modifier.rise(1).padding(top = 3.dp, bottom = 12.dp))
            if (!c.pay) Column(Modifier.rise(2).fillMaxWidth().bg(p.card2, 14.dp).padding(vertical = 5.dp)) {
                for (m in x.people) { val v = c.split[m.id] ?: continue; key(m.id) { Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Face(m.name, 28.dp); Tx(x.nameOf(m.id), Ty.sm, modifier = Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1); Tx(cash(v, x.cur), Ty.smM, maxLines = 1) } } }
            }
            Row(Modifier.rise(3).fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon("lock", p.dim, 16.dp); Spacer(Modifier.width(10.dp))
                val who = x.adder(c).takeIf { it.isNotEmpty() && it != x.my }?.let { x.whoIs(it)?.name ?: x.nameless(it) }
                Tx(if (x.done && !c.pay) t("tr.done_lock") else if (who != null) t("tr.who_can", "n" to who) else t("tr.not_own"), Ty.sm, p.muted)
            }
        }
        BottomGap()
    }
}

// ── what happened ─────────────────────────────────────────────
private fun Act.icon() = when (k) {
    "add" -> "plus"; "edit", "name", "p_name" -> "edit"; "del", "unpay" -> "trash"; "pay", "upi" -> "lend"; "join", "claim", "in", "p_add", "start" -> "people"; "ask", "unask", "no", "ask1", "ask0", "pause1", "pause0" -> "lock"
    "leave", "out" -> "logout"; "done" -> "check"; "open" -> "repeat"; "code" -> "link"; "admin", "unadmin", "owner" -> "shield"; "budget" -> "budgets"; else -> "dots"
}

/** The newest line on the trip itself; it opens the whole list. */
@Composable
fun LastAct(x: Trip) {
    val a = x.log.firstOrNull() ?: return; val p = pal; val at = rememberAnchor()
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = dims.gap).anchor(at).tap { Nav.open(Page.Log(x.id), at.rect, CardR) }.card(p).padding(horizontal = dims.pad, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) { Tx(t("tr.log"), Ty.body, p.muted, maxLines = 1); Tx(x.tell(a), Ty.sm, modifier = Modifier.padding(top = 2.dp), maxLines = 1) }
        Icon("chevR", p.dim, 17.dp)
    }
}

@Composable
fun LogPage(id: String) {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val ctx = LocalContext.current; val x = heldTrip(sn, id) ?: return
    val days = remember(x) { x.log.groupBy { Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay().toInt() }.toList() }; val clock = remember { DateFormat.getTimeFormat(ctx) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.statusBarsPadding().widthIn(max = MaxW).fillMaxWidth().height(TopH).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn("chevL", t("x.back"), size = 44.dp, iconSize = 22.dp, tint = p.text, onClick = close); Tx(t("tr.log"), Ty.h3, modifier = Modifier.padding(start = 4.dp), maxLines = 1)
        }
        LazyColumn(Modifier.weight(1f).widthIn(max = MaxW).fillMaxWidth(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            for ((d, list) in days) {
                item("d$d") { Row(Modifier.fillMaxWidth().padding(top = dims.gap).slab(p, true, false).padding(start = dims.pad, end = dims.pad, top = 13.dp, bottom = 5.dp)) { Tx(relDay(d), Ty.smM, p.muted) } }
                items(list, { it.id }) { a ->
                    val c = if (a.k in setOf("add", "edit", "pay")) x.item(a.on) else null; val at = rememberAnchor(); val last = a === list.last()
                    val open = if (c == null) Modifier else Modifier.anchor(at).tap { Nav.open(if (c.pay) Page.Settle(x.id, c.by, c.to, c.amount, c) else Page.Spend(x.id, c), at.rect, 14.dp) }
                    Row(Modifier.slab(p, false, last).padding(bottom = if (last) 6.dp else 0.dp).then(open).fillMaxWidth().padding(horizontal = dims.pad, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.bg(p.card2, 11.dp).size(34.dp), Alignment.Center) { Icon(a.icon(), if (a.k == "del" || a.k == "unpay") p.danger else if (a.k == "pay") p.ok else p.muted, 16.dp) }
                        Tx(x.tell(a), Ty.sm, modifier = Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 3); Tx(clock.format(Date(a.at)), Ty.xs, p.dim, maxLines = 1)
                    }
                }
            }
            item("end") { Tx(t("tr.log_s"), Ty.xs, p.dim, Modifier.fillMaxWidth().padding(20.dp).navigationBarsPadding(), align = TextAlign.Center) }
        }
    }
}

// ── the invitation as a picture ───────────────────────────────
/** Always dark on white with an empty border, because that is what every camera reads. */
@Composable
fun QrCode(text: String, size: Dp, modifier: Modifier = Modifier) {
    val m = remember(text) { Qr.of(text) } ?: return
    Spacer(modifier.semantics { contentDescription = t("tr.qr") }.bg(Color.White, 18.dp).size(size).drawBehind {
        val n = m.size + 8; val s = this.size.width / n
        // one rectangle per run, a hair too wide, so no light seams show between the squares
        for (r in m.indices) { var c = 0; while (c < m.size) { if (!m[r][c]) { c++; continue }; val from = c; while (c < m.size && m[r][c]) c++; drawRect(Color(0xFF111111), Offset((from + 4) * s, (r + 4) * s), Size((c - from) * s + .4f, s + .4f)) } }
    })
}

// ── paying a friend ───────────────────────────────────────────
/** Opens the phone's UPI apps with everything filled in. Whether it was paid is never assumed: you say so afterwards. */
fun Context.payUpi(to: Mate, amount: Double, note: String) {
    val u = Uri.parse("upi://pay").buildUpon().appendQueryParameter("pa", to.upi).appendQueryParameter("pn", to.name).appendQueryParameter("am", String.format(Locale.ROOT, "%.2f", amount)).appendQueryParameter("cu", "INR").appendQueryParameter("tn", note.take(50)).build()
    val i = Intent(Intent.ACTION_VIEW, u)
    val any = packageManager.queryIntentActivities(i, 0).isNotEmpty()
    if (!any || runCatching { startActivity(Intent.createChooser(i, null)) }.isFailure) Hub.toast = ToastMsg(t("tr.no_upi"), error = true, ms = 6000)
}
