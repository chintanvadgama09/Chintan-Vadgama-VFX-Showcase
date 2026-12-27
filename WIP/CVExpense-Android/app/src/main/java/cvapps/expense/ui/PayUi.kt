package cvapps.expense.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.ToastMsg
import cvapps.expense.data.*
import cvapps.expense.pay.Pays
import cvapps.expense.pay.Seen
import cvapps.expense.pay.State
import java.time.Instant
import java.time.ZoneId

/** A payment arrives, drops into the list and gets its place. Plays a few times, then rests on the result. */
@Composable
private fun PayIntro(cur: String) {
    val p = pal; val active = LocalActive.current.value; val a = remember { Animatable(0f) }
    LaunchedEffect(active) { if (active) { repeat(3) { a.snapTo(0f); a.animateTo(1f, tween(4200, easing = LinearEasing)) }; a.snapTo(.86f) } }
    fun part(from: Float, to: Float): Float { val x = ((a.value - from) / (to - from)).coerceIn(0f, 1f); return 1f - (1f - x) * (1f - x) * (1f - x) }
    val food = remember { Settings.from(emptyMap()).cat("food") }
    Box(Modifier.fillMaxWidth().height(172.dp), Alignment.TopCenter) {
        // the notification
        Row(Modifier.graphicsLayer { val i = part(.02f, .16f); val o = part(.42f, .58f); translationY = (-70 + 70 * i + 74 * o).dp.toPx(); alpha = (i * (1f - o)).coerceIn(0f, 1f); val s = 1f - .16f * o; scaleX = s; scaleY = s }.padding(horizontal = 8.dp).fillMaxWidth().bg(p.card3, 20.dp).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.bg(p.accent, 12.dp).size(38.dp), Alignment.Center) { Icon("bolt", p.accentInk, 19.dp, weight = 2f) }; Spacer(Modifier.width(12.dp))
            Column { Tx(t("pay.demo", "v" to money(250.0, cur, dec = 0)), Ty.bodyM, maxLines = 1); Tx(t("pay.demo_b"), Ty.xs, p.muted, maxLines = 1) }
        }
        // what becomes of it
        Row(Modifier.graphicsLayer { val i = part(.46f, .64f); translationY = (62 + 26 * (1 - i)).dp.toPx(); alpha = i; val s = .9f + .1f * i; scaleX = s; scaleY = s }.fillMaxWidth().card(p).padding(dims.pad), verticalAlignment = Alignment.CenterVertically) {
            Box { CatIcon(food); Spacer(Modifier.align(Alignment.BottomEnd).size(17.dp).graphicsLayer { translationX = 5.dp.toPx(); translationY = 5.dp.toPx(); val s = part(.66f, .76f); scaleX = s; scaleY = s }.drawBehind { drawCircle(p.card, size.width / 2 + 2.dp.toPx()); drawCircle(p.ok); val z = size.width * .66f; iconDrawn("check", p.bg, z, Offset((size.width - z) / 2, (size.height - z) / 2), 3.2f, part(.7f, .82f)) }) }
            Spacer(Modifier.width(13.dp)); Column(Modifier.weight(1f)) { Tx("Swiggy", Ty.bodyM, maxLines = 1); Tx("${t("rel.today")} · ${food.name}", Ty.xs, p.dim, maxLines = 1) }; Tx("−" + money(250.0, cur, dec = 0), Ty.bodyM, maxLines = 1)
        }
    }
}

fun Context.appInfo() { runCatching { startActivity(Intent(Phone.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } }
private fun Context.openEar() {
    val one = Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS").putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", Pays.ear(this).flattenToString())
    if (Build.VERSION.SDK_INT < 30 || runCatching { startActivity(one) }.isFailure) runCatching { startActivity(Intent(Phone.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
}

@Composable
fun AutoPayPage() {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val ctx = LocalContext.current; val buzz = rememberBuzz()
    val back = Hub.resumes // permissions change in the phone's settings: look again each time you come back
    val sms = remember(back) { Pays.smsOk(ctx) }; val note = remember(back) { Pays.noteOk(ctx) }
    var tried by remember { mutableStateOf(false) }; var noSms by remember { mutableStateOf(false) }
    val ask = rememberNotifyAsk()
    val askSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.all { it }) { Hub.seen(); Pays.choose(on = true); buzz.confirm(); ask() } else noSms = true }
    var wasNote by remember { mutableStateOf(note) }
    LaunchedEffect(note) { if (note && !wasNote) { Pays.choose(on = true); buzz.confirm() }; wasNote = note }
    val stage = rememberStage(5)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.statusBarsPadding().widthIn(max = MaxW).fillMaxWidth().height(TopH).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) { IconBtn("chevL", t("x.back"), size = 44.dp, iconSize = 22.dp, tint = p.text, onClick = close) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).widthIn(max = MaxW).fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(dims.gap)) {
            PayIntro(sn.cur)
            Column(Modifier.rise(1).padding(horizontal = 4.dp, vertical = 6.dp)) { Tx(t("pay.t"), Ty.h1); Tx(t("pay.b"), Ty.body, p.muted, Modifier.padding(top = 5.dp)) }
            Card(Modifier.rise(2)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) { Tx(t("pay.main"), Ty.h3); Tx(t(if (!Pays.on) "pay.is_off" else if (sms || note) "pay.is_on" else "pay.need"), Ty.sm, if (Pays.on) (if (sms || note) p.ok else p.danger) else p.dim, Modifier.padding(top = 1.dp)) }
                    Toggle(Pays.on, t("pay.main")) { on -> Pays.choose(on = on); if (on) { buzz.confirm(); ask() } }
                }
            }
            if (stage > 2) Card(Modifier.rise(3)) {
                Tx(t("pay.from"), Ty.body, p.muted, Modifier.padding(bottom = 6.dp))
                Source("chat", t("pay.sms"), t("pay.sms_b"), sms) { askSms.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)) }
                Source("bell", t("pay.note"), t("pay.note_b"), note) { tried = true; ctx.openEar() }
                AnimatedVisibility(tried && !note && back > 0 || noSms && !sms, enter = expandVertically(spring(.88f, 380f)) + fadeIn(), exit = shrinkVertically(spring(1f, 500f)) + fadeOut()) { Blocked { ctx.appInfo() } }
            }
            if (stage > 3) Card(Modifier.rise(4)) {
                Option(t("pay.mail"), t("pay.mail_b"), Pays.mail) { Pays.choose(mail = it) }
                Option(t("pay.cards"), t("pay.cards_b"), Pays.cards) { Pays.choose(cards = it) }
                Option(t("pay.tell"), t("pay.tell_b"), Pays.tell) { Pays.choose(tell = it); if (it) ask() }
            }
            if (stage > 3) {
                val a = rememberAnchor()
                Row(Modifier.rise(4).anchor(a).tap { if (sms) Nav.open(Page.PastPays, a.rect, CardR) else askSms.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)) }.fillMaxWidth().card(p).padding(dims.pad), verticalAlignment = Alignment.CenterVertically) {
                    Icon("download", p.accent, 20.dp, weight = 2f); Spacer(Modifier.width(13.dp)); Column(Modifier.weight(1f)) { Tx(t("pay.past"), Ty.bodyM); Tx(t("pay.past_b"), Ty.xs, p.dim) }; Icon("chevR", p.dim, 17.dp)
                }
            }
            if (stage > 4) { Recent(sn); Left(sn) }
            Row(Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) { Icon("shield", p.dim, 16.dp, Modifier.padding(top = 1.dp)); Spacer(Modifier.width(10.dp)); Tx(t("pay.private"), Ty.xs, p.dim) }
            Spacer(Modifier.navigationBarsPadding().height(14.dp))
        }
    }
}

@Composable
private fun Source(icon: String, title: String, sub: String, ok: Boolean, onAsk: () -> Unit) {
    val p = pal; val a by animateFloatAsState(if (ok) 1f else 0f, spring(.7f, 300f), label = "ok")
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(40.dp).drawBehind { val q = a.coerceIn(0f, 1f); rr(lerp(p.card2, p.ok.copy(alpha = 1f), .16f * q), 12.dp.toPx()); val z = 19.dp.toPx(); icon(icon, lerp(p.muted, p.ok, q), z, Offset((size.width - z) / 2, (size.height - z) / 2), 1.8f) })
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Tx(title, Ty.bodyM, maxLines = 2); Tx(sub, Ty.xs, p.dim) }
        AnimatedContent(ok, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "state") { on -> if (on) Spacer(Modifier.size(26.dp).drawBehind { drawCircle(p.ok.copy(alpha = .16f)); val z = 15.dp.toPx(); iconDrawn("check", p.ok, z, Offset((size.width - z) / 2, (size.height - z) / 2), 2.8f, a.coerceIn(0f, 1f)) }) else Btn(t("pay.allow"), look = Look.Solid, h = 38.dp, onClick = onAsk) }
    }
}
@Composable
private fun Option(title: String, sub: String, on: Boolean, onFlip: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) { Tx(title, Ty.body); Tx(sub, Ty.xs, pal.dim) }; Toggle(on, title, onFlip)
}
/** Android keeps these two switches locked for apps that didn't come from Google Play, until you say otherwise. */
@Composable
private fun Blocked(onOpen: () -> Unit) = Column(Modifier.padding(top = 6.dp).fillMaxWidth().bg(pal.card2, 14.dp).padding(14.dp)) {
    Tx(t("pay.blocked_t"), Ty.bodyM); Tx(t("pay.blocked_b"), Ty.sm, pal.muted, Modifier.padding(top = 3.dp, bottom = 9.dp))
    for (i in 1..3) Row(Modifier.padding(vertical = 4.dp)) { val p = pal; Box(Modifier.size(20.dp).drawBehind { drawCircle(p.card3) }, Alignment.Center) { Tx("$i", Ty.tab, p.text) }; Spacer(Modifier.width(10.dp)); Tx(t("pay.step$i"), Ty.sm) }
    Btn(t("pay.app_info"), "arrow", modifier = Modifier.padding(top = 10.dp).fillMaxWidth(), look = Look.Solid) { onOpen() }
}

private fun timeOf(at: Long): String { val z = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()); return "${relDay(z.toLocalDate().toEpochDay().toInt())} · %02d:%02d".format(z.hour, z.minute) }
@Composable
private fun Recent(sn: Snap) {
    val list = Pays.log.items.filter { it.ways != setOf("sms") || it.state != State.Skipped }.take(8); if (list.isEmpty()) return
    val p = pal
    Column(Modifier.fillMaxWidth().card(p).padding(vertical = 8.dp)) {
        Tx(t("pay.recent"), Ty.body, p.muted, Modifier.padding(start = dims.pad, top = 8.dp, bottom = 4.dp))
        for (s in list) key(s.id) {
            val x = sn.own.firstOrNull { it.id == s.txn }; val a = rememberAnchor(); val name = sn.s.payees[s.pay.key]?.name?.ifEmpty { null } ?: s.pay.payee.ifEmpty { t("pay.unnamed") }
            Row(Modifier.anchor(a).tap(enabled = x != null) { if (x != null) Nav.open(Page.Entry(x), a.rect, 14.dp) }.fillMaxWidth().padding(start = dims.pad, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Tx(name, Ty.sm, maxLines = 1); Tx("${timeOf(s.at)} · ${t("pay.st_${s.state.name.lowercase()}")}", Ty.xs, p.dim, maxLines = 1) }
                Tx(money(s.pay.amount, sn.cur), Ty.smM, if (s.state == State.Added) p.text else p.dim, Modifier.padding(horizontal = 8.dp), maxLines = 1)
                val out = sn.s.payees[s.pay.key]?.skip == true
                if (s.pay.key.length > 2) IconBtn("ban", t("pay.skip", "n" to name), size = 36.dp, iconSize = 17.dp, tint = if (out) p.danger else p.dim) { skip(sn, s.pay.key, name, !out) } else Spacer(Modifier.width(36.dp))
            }
        }
    }
}
private fun skip(sn: Snap, k: String, name: String, out: Boolean) {
    val was = sn.s.payees[k]; Hub.setPayee(k, Payee(was?.cat.orEmpty(), was?.name?.ifEmpty { null } ?: name, out))
    Hub.toast = ToastMsg(t(if (out) "pay.skipped" else "pay.unskipped", "n" to name), t("c.undo")) { Hub.setPayee(k, Payee(was?.cat.orEmpty(), was?.name.orEmpty(), !out)) }
}
/** Whoever is never added. */
@Composable
private fun Left(sn: Snap) {
    val list = sn.s.payees.filter { it.value.skip }.toList(); if (list.isEmpty()) return
    Card { Tx(t("pay.left_out"), Ty.body, pal.muted, Modifier.padding(bottom = 2.dp)); for ((k, v) in list) key(k) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Tx(v.name.ifEmpty { k }, Ty.body, modifier = Modifier.weight(1f), maxLines = 1); IconBtn("x", t("s.remove", "n" to v.name), iconSize = 17.dp) { skip(sn, k, v.name, false) } } } }
}

// ── payments from before ──────────────────────────────────────
@Composable
fun PastPaysSheet() {
    val sn = rememberSnap(); val p = pal; val ctx = LocalContext.current; val close = LocalClose.current; val buzz = rememberBuzz()
    var days by remember { mutableIntStateOf(30) }; var found by remember { mutableStateOf<List<Pays.Old>?>(null) }; val off = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(days) {
        found = null; val from = Instant.now().atZone(ZoneId.systemDefault()).toLocalDate().minusDays(days.toLong()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val l = Pays.past(ctx, from); off.clear(); for (o in l) if (o.maybe) off[o.seen.id] = true; found = l
    }
    val list = found; val pick = list.orEmpty().filter { off[it.seen.id] != true }
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(t("pay.past"))
        Seg(listOf(30 to t("pay.m1"), 90 to t("pay.m3"), 365 to t("pay.y1")), days, Modifier.rise(0).padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), true) { days = it }
        AnimatedContent(list, Modifier.weight(1f, fill = false), transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(120)) }, label = "past") { l ->
            if (l == null) Box(Modifier.fillMaxWidth().height(220.dp), Alignment.Center) { Mark(54.dp, busy = true) }
            else if (l.isEmpty()) Column(Modifier.fillMaxWidth().height(220.dp).padding(horizontal = 34.dp), Arrangement.Center, Alignment.CenterHorizontally) { Icon("check", p.ok, 30.dp, weight = 2f); Tx(t("pay.none"), Ty.body, p.muted, Modifier.padding(top = 12.dp), align = TextAlign.Center) }
            else LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(l, { it.seen.id }) { o ->
                    val on = off[o.seen.id] != true; val a by animateFloatAsState(if (on) 1f else 0f, spring(.7f, 600f), label = "pick"); val c = sn.s.cat(o.entry.category)
                    Row(Modifier.semantics { selected = on }.tap { off[o.seen.id] = on; buzz.tick() }.fillMaxWidth().graphicsLayer { alpha = .5f + .5f * a.coerceIn(0f, 1f) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CatIcon(c, 36.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Tx(o.entry.note, Ty.bodyM, maxLines = 1); Tx(if (o.maybe) t("pay.maybe") else "${relDay(o.entry.day)} · ${c.name}", Ty.xs, if (o.maybe) p.warn else p.dim, maxLines = 1) }
                        Tx(money(o.entry.amount, sn.cur), Ty.bodyM, modifier = Modifier.padding(horizontal = 12.dp), maxLines = 1)
                        Spacer(Modifier.size(24.dp).drawBehind { val q = a.coerceIn(0f, 1f); drawCircle(lerp(p.line2, p.accent, q)); drawCircle(p.card, (size.width / 2 - 1.6.dp.toPx()) * (1f - q)); val z = 14.dp.toPx(); if (q > .02f) iconDrawn("check", p.accentInk, z, Offset((size.width - z) / 2, (size.height - z) / 2), 3f, q) })
                    }
                }
            }
        }
        if (!list.isNullOrEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp)) {
            Btn(if (pick.isEmpty()) t("x.done") else t("pay.add_n", "n" to pick.size, "v" to money(pick.sumOf { it.entry.amount }, sn.cur, dec = 0)), look = Look.Solid, modifier = Modifier.fillMaxWidth(), h = 52.dp) {
                val rest = list - pick.toSet(); if (pick.isNotEmpty()) { val add = Pays.addPast(pick, rest); Hub.addMany(add) { Pays.dropPast(pick) } } else Pays.addPast(emptyList(), rest)
                buzz.confirm(); close()
            }
        }
        BottomGap()
    }
}
