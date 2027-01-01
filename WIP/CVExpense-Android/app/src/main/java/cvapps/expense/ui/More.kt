package cvapps.expense.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.drawscope.clipRect
import cvapps.expense.Lock
import android.graphics.Color as AColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.ToastMsg
import cvapps.expense.data.*
import cvapps.expense.pay.Pays
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

// ── settings ──────────────────────────────────────────────────
@Composable
fun SetRow(title: String, sub: String? = null, stacked: Boolean = false, ctl: @Composable () -> Unit) {
    if (stacked) Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) { Tx(title, Ty.body); if (sub != null) Tx(sub, Ty.xs, pal.dim); Spacer(Modifier.height(10.dp)); ctl() }
    else Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 12.dp)) { Tx(title, Ty.body); if (sub != null) Tx(sub, Ty.xs, pal.dim) }; ctl() }
}

@Composable
fun Toggle(on: Boolean, label: String, onFlip: (Boolean) -> Unit) {
    val p = pal; val a by animateFloatAsState(if (on) 1f else 0f, spring(.7f, 600f), label = "sw")
    Spacer(Modifier.semantics { contentDescription = label; selected = on }.tap(role = androidx.compose.ui.semantics.Role.Switch) { onFlip(!on) }.size(50.dp, 30.dp).drawBehind {
        rr(lerp(p.card3, p.accent, a.coerceIn(0f, 1f)), size.height / 2)
        val d = 22.dp.toPx(); val w = d + 6.dp.toPx() * (1 - abs(a * 2 - 1)).coerceAtLeast(0f) // stretches on the way across
        rr(lerp(p.muted, p.accentInk, a.coerceIn(0f, 1f)), d / 2, Offset(4.dp.toPx() + (size.width - w - 8.dp.toPx()) * a, (size.height - d) / 2), Size(w, d))
    })
}

/** A card that stays closed until you need it. */
@Composable
private fun Fold(title: String, sub: String, content: @Composable () -> Unit) {
    val p = pal; var open by remember { mutableStateOf(false) }; val a by animateFloatAsState(if (open) 1f else 0f, snappy(), label = "fold")
    Column(Modifier.fillMaxWidth().card(p)) {
        Row(Modifier.tap { open = !open }.fillMaxWidth().padding(horizontal = dims.pad, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) { Tx(title, Ty.body); Tx(sub, Ty.xs, p.dim, maxLines = 1) }
            Icon("chevD", p.dim, 18.dp, Modifier.graphicsLayer { rotationZ = 180f * a })
        }
        AnimatedVisibility(open, enter = expandVertically(spring(.88f, 360f)) + fadeIn(tween(240, 60)), exit = shrinkVertically(spring(1f, 480f)) + fadeOut(tween(120))) { Column(Modifier.padding(horizontal = dims.pad).padding(bottom = dims.pad)) { content() } }
    }
}

private const val COFFEE = "https://buymeacoffee.com/chintanvadgama"

@Composable
private fun Coffee() {
    val p = pal; val ctx = androidx.compose.ui.platform.LocalContext.current; val active = LocalActive.current.value
    val steam = remember { Animatable(0f) }; val fill = rememberEnter(ms = 1100, wait = 200)
    LaunchedEffect(active) { if (active) repeat(6) { steam.snapTo(0f); steam.animateTo(1f, tween(2400, easing = androidx.compose.animation.core.LinearEasing)) } }
    val go = { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(COFFEE))) }.onFailure { Hub.toast = ToastMsg(COFFEE) }; Unit }
    Row(Modifier.tap(onClick = go).fillMaxWidth().card(p).padding(dims.pad), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(58.dp, 66.dp).drawBehind {
            val u = size.width / 58f; val top = 28 * u; val h = 32 * u; val w = 38 * u; val r = CornerRadius(9 * u)
            val col = p.accent
            drawArc(col, -80f, 160f, false, Offset(w - 7 * u, top + 6 * u), Size(17 * u, 17 * u), style = Stroke(3.4f * u))
            drawRoundRect(p.card3, Offset(0f, top), Size(w, h), r)
            val lvl = h * (.16f + .84f * (1f - fill.value));
            clipRect(0f, top + lvl, w, top + h) { drawRoundRect(col, Offset(0f, top), Size(w, h), r) }
            for (i in 0..2) { // three threads of steam, one after another
                val q = (steam.value + i * .33f) % 1f; val a = kotlin.math.sin(q * Math.PI).toFloat() * (if (steam.value >= 1f || steam.value == 0f) 0f else 1f); val x = (9 + i * 10) * u; val y = top - 4 * u - q * 15 * u
                val s = androidx.compose.ui.graphics.Path().apply { moveTo(x, y); quadraticTo(x + 4 * u, y - 3 * u, x, y - 6 * u); quadraticTo(x - 4 * u, y - 9 * u, x, y - 12 * u) }
                drawPath(s, p.muted, a * .8f, Stroke(2.2f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
        })
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Tx(t("cof.t"), Ty.h3, maxLines = 2); Tx(t("cof.b"), Ty.sm, p.muted, Modifier.padding(top = 2.dp)) }
        Spacer(Modifier.width(8.dp)); Icon("arrow", p.accent, 19.dp, weight = 2.2f)
    }
}

@Composable
private fun Monthly(sn: Snap) = Card {
    val p = pal
    Tx(t("rep.title"), Ty.body, p.muted, Modifier.padding(bottom = 4.dp))
    for (r in sn.s.rules.sortedBy { it.nextDay }) key(r.id) {
        val c = sn.s.cat(r.category); val name = r.note.ifEmpty { c.name }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            CatIcon(c, 36.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Tx(name, Ty.bodyM, maxLines = 1); Tx("${if (r.income) "+" else ""}${money(r.amount, sn.cur)} · ${t("rep.next", "d" to fmtDay(r.nextDay))}", Ty.xs, p.dim, maxLines = 1) }
            IconBtn("x", t("s.remove", "n" to name), iconSize = 17.dp) { Hub.setRules(sn.s.rules.filter { it.id != r.id }); Hub.toast = ToastMsg(t("rep.stopped", "n" to name), t("c.undo")) { Hub.setRules(Hub.snap?.s?.rules.orEmpty() + r) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPage() {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current
    val view = LocalView.current; val act = remember(view) { view.context.activity() }
    val s = rememberScrollState(); val stage = rememberStage(6); val buzz = rememberBuzz()
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { if (it != null) Hub.export(it, true) }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { if (it != null) Hub.export(it, false) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) Hub.import(it) }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.statusBarsPadding().widthIn(max = MaxW).fillMaxWidth().height(TopH).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn("chevL", t("x.back"), size = 44.dp, iconSize = 22.dp, tint = p.text, onClick = close)
            Tx(t("nav.settings"), Ty.h3, modifier = Modifier.padding(start = 4.dp), maxLines = 1)
        }
        Column(Modifier.weight(1f).imePadding().verticalScroll(s).widthIn(max = MaxW).fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(dims.gap)) {
            Account(sn) { act?.let { Hub.signIn(it) } }

            Card {
                Tx(t("s.appearance"), Ty.body, p.muted, Modifier.padding(bottom = 4.dp))
                SetRow(t("s.accent"), if (sn.cloud) t("s.synced") else null, true) {
                    val plus = rememberAnchor()
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        val now = hex(Hub.accent); val preset = Hub.ACCENTS.any { it.first == now }
                        for ((c, n) in Hub.ACCENTS) { val a = rememberAnchor(); Swatch(parseHex(c)!!, c == now, n, Modifier.anchor(a)) { if (c != now) { buzz.tick(); Wipe.run(view, a.rect?.center) { Hub.chooseAccent(parseHex(c)!!) } } } }
                        Swatch(if (preset) p.card3 else Hub.accent, !preset, t("s.custom_col"), Modifier.anchor(plus), "plus") { Nav.open(Page.Accent, plus.rect, 19.dp) }
                    }
                }
                SetRow(t("s.theme"), stacked = true) {
                    val a = rememberAnchor()
                    Seg(listOf("dark" to t("s.dark"), "light" to t("s.light"), "system" to t("x.system")), Hub.theme, Modifier.fillMaxWidth().anchor(a), true) { v ->
                        val i = listOf("dark", "light", "system").indexOf(v)
                        Wipe.run(view, a.rect?.let { Offset(it.left + it.width * (i + .5f) / 3, it.center.y) }) { Hub.chooseTheme(v) }
                    }
                }
                SetRow(t("s.text"), stacked = true) { Seg(listOf(.95f to "S", 1.1f to "M", 1.22f to "L", 1.36f to "XL"), Hub.scale, Modifier.fillMaxWidth(), true) { v -> Wipe.run(view, null) { Hub.chooseScale(v) } } }
            }

            if (stage > 2) Card {
                Tx(t("s.prefs"), Ty.body, p.muted, Modifier.padding(bottom = 4.dp))
                SetRow(t("s.lang"), if (sn.cloud) t("s.synced") else null, true) {
                    val a = rememberAnchor()
                    Seg(LANGS, Lang.code, Modifier.fillMaxWidth().anchor(a), true) { v -> Wipe.run(view, a.rect?.let { Offset(it.left + it.width * (LANGS.indexOfFirst { l -> l.first == v } + .5f) / 3, it.center.y) }) { Hub.chooseLang(v) } }
                }
                val a = rememberAnchor()
                SetRow(t("s.currency"), t("s.cur_sub")) {
                    Row(Modifier.anchor(a).tap { Nav.open(Page.Currency, a.rect, 13.dp, p.card2) }.bg(p.card2, 13.dp).height(42.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Tx("${sym(sn.cur).trim()}  ${sn.cur}", Ty.bodyM); Spacer(Modifier.width(6.dp)); Icon("chevD", p.dim, 15.dp) }
                }
            }

            if (stage > 1) AutoPayRow()
            if (stage > 2) Card {
                val ask = rememberNotifyAsk { ok -> if (ok) Hub.chooseBell(21) }
                SetRow(t("bell.t"), t("bell.s")) { Toggle(Hub.bellHour >= 0, t("bell.t")) { if (it) ask() else Hub.chooseBell(-1) } }
                AnimatedVisibility(Hub.bellHour >= 0, enter = expandVertically(spring(.88f, 380f)) + fadeIn(), exit = shrinkVertically(spring(1f, 500f)) + fadeOut(tween(100))) {
                    Seg(listOf(19, 20, 21, 22).map { it to "${it - 12} PM" }, Hub.bellHour, Modifier.padding(top = 4.dp, bottom = 10.dp).fillMaxWidth(), true) { Hub.chooseBell(it) }
                }
                if (sn.cloud) {
                    val tell = rememberNotifyAsk { ok -> if (ok) Hub.chooseAlerts(true) }; val on = remember(Hub.resumes, Hub.alerts, Hub.toast) { Hub.alerts && cvapps.expense.Bell.allowed(Hub.ctx) }
                    SetRow(t("bell.trip"), t("bell.trip_s")) { Toggle(on, t("bell.trip")) { if (it) tell() else Hub.chooseAlerts(false) } }
                }
                SetRow(t("lock.t"), t("lock.s")) { Toggle(Hub.lock, t("lock.t")) { on ->
                    val host = act ?: return@Toggle
                    if (!on) Lock.ask(host) { Hub.chooseLock(false) } else if (!Lock.possible(host)) Hub.toast = ToastMsg(t("lock.none"), error = true) else Lock.ask(host) { Hub.chooseLock(true); buzz.confirm() }
                } }
                TotalSwitch()
                SetRow(t("x.haptics"), t("x.haptics_s")) { Toggle(Hub.haptics, t("x.haptics")) { Hub.chooseHaptics(it); if (it) buzz.confirm() } }
                SetRow(t("s.spacing")) { Seg(listOf(false to t("s.airy"), true to t("s.compact")), Hub.compact) { Hub.chooseCompact(it) } }
            }

            if (stage > 3 && sn.s.rules.isNotEmpty()) Monthly(sn)
            if (stage > 3) Fold(t("s.cats"), if (sn.s.customCats.isEmpty()) t("s.cats_sub") else sn.s.customCats.joinToString { it.name }) { Categories(sn) }

            if (stage > 4) Fold(t("s.data"), t("s.data_sub")) {
                SetRow(t("s.csv"), t("s.csv_sub")) { Btn("CSV", "download") { runCatching { csv.launch("expenses-${str(today())}.csv") } } }
                SetRow(t("s.backup"), t("s.backup_sub")) { Btn(t("s.backup_btn"), "download") { runCatching { json.launch("expense-backup-${str(today())}.json") } } }
                SetRow(t("s.restore"), t("s.restore_sub")) { Btn(t("s.import"), "upload") { runCatching { open.launch(arrayOf("application/json", "text/*", "application/octet-stream")) } } }
                SetRow(t("s.sample"), t("s.sample_sub")) { Btn(t("s.load")) { Hub.loadSample() } }
                if (sn.own.isNotEmpty()) { Spacer(Modifier.height(6.dp)); ArmedBtn("${t("s.wipe")} · ${t("s.n_entries", "n" to sn.own.size)}", t("s.wipe_confirm"), modifier = Modifier.fillMaxWidth()) { Hub.wipe() } }
            }
            if (stage > 4) Seen("s.coffee") { Coffee() }
            Tx("Expense ${remember { runCatching { Hub.ctx.packageManager.getPackageInfo(Hub.ctx.packageName, 0).versionName }.getOrNull() ?: "" }}", Ty.mono, p.dim, Modifier.fillMaxWidth().padding(vertical = 10.dp), align = TextAlign.Center)
            Spacer(Modifier.navigationBarsPadding()); BottomGap(16.dp)
        }
    }
}

/** Payments that add themselves. The plain copy of the app only says where to find them. */
@Composable
private fun AutoPayRow() {
    val p = pal; val a = rememberAnchor()
    Row((if (Pays.built) Modifier.anchor(a).tap { Nav.open(Page.AutoPay, a.rect, CardR) } else Modifier).fillMaxWidth().card(p).padding(dims.pad), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(42.dp).drawBehind { rr(if (Pays.on) p.accent else p.card2, 13.dp.toPx()); val z = 20.dp.toPx(); icon("bolt", if (Pays.on) p.accentInk else p.muted, z, Offset((size.width - z) / 2, (size.height - z) / 2), 2f) })
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) { Tx(t("pay.main"), Ty.bodyM); Tx(t(if (!Pays.built) "pay.not_here" else if (Pays.on) "pay.row_on" else "pay.row_off"), Ty.xs, p.dim) }
        if (Pays.built) Icon("chevR", p.dim, 17.dp)
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Account(sn: Snap, onSignIn: () -> Unit) = Card {
    val p = pal; val u = sn.user; val close = LocalClose.current
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Tx(t("s.account"), Ty.body, p.muted)
        Row(Modifier.bg(if (sn.cloud) p.ok.copy(alpha = .14f) else p.card2, 99.dp).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            val c = if (sn.cloud) p.ok else p.muted
            Icon(if (sn.cloud) "cloud" else "device", c, 14.dp); Spacer(Modifier.width(6.dp)); Tx(if (sn.cloud && sn.status != "synced") t("sync.${sn.status}") else t(if (sn.cloud) "s.cloud" else "s.device_only"), Ty.xs, c, maxLines = 1)
        }
    }
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(sn, 50.dp); Spacer(Modifier.width(13.dp))
        Column { Tx(u?.name ?: u?.email ?: t("who.guest"), Ty.h3, maxLines = 1); Tx(if (sn.cloud) u?.email ?: "" else t("s.local_only"), Ty.sm, p.dim, maxLines = 2) }
    }
    Tx("${t("s.n_entries", "n" to sn.txns.size)} · ${t(if (sn.cloud) "s.synced_g" else "s.sign_hint")}", Ty.sm, p.muted, Modifier.padding(top = 12.dp, bottom = 12.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!sn.cloud) Btn(t("s.sign_in"), "login", Look.Solid) { onSignIn() }
        Btn(t(if (sn.cloud) "s.sign_out" else "s.exit"), "logout") { close(); Hub.signOut() }
    }
}

@Composable
private fun Swatch(c: Color, on: Boolean, label: String, modifier: Modifier = Modifier, icon: String? = null, onClick: () -> Unit) {
    val p = pal; val a by animateFloatAsState(if (on) 1f else 0f, spring(.6f, 500f), label = "swatch")
    val ink = if (icon != null && !on) p.muted else Color(0xFF120D0A)
    Spacer(modifier.semantics { contentDescription = label; selected = on }.tap(deep = true, onClick = onClick).size(36.dp).drawBehind {
        val r = size.width / 2
        drawCircle(c, r - 4.5.dp.toPx() * a)
        if (a > .01f) drawCircle(c, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()), alpha = a.coerceIn(0f, 1f))
        val s = 16.dp.toPx(); if (icon != null) icon(icon, ink, s, Offset(r - s / 2, r - s / 2), 2.2f) else if (a > .01f) icon("check", ink, s * a, Offset(r - s * a / 2, r - s * a / 2), 2.6f)
    })
}

// ── custom categories ─────────────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Categories(sn: Snap) = Column {
    val p = pal; val buzz = rememberBuzz(); val fm = LocalFocusManager.current
    var name by remember { mutableStateOf("") }; var income by remember { mutableStateOf(false) }
    var ic by remember { mutableStateOf(Ico.NAMES[0]) }; var col by remember { mutableIntStateOf(0) }
    val cc = sn.s.customCats
    if (cc.isEmpty()) Tx(t("s.no_custom", "n" to sn.s.cats(false).size), Ty.sm, p.dim, Modifier.padding(bottom = 8.dp))
    for (c in cc) key(c.id) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            CatIcon(c, 36.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Tx(c.name, Ty.bodyM, maxLines = 1); Tx(t(if (c.income) "tx.income" else "tx.expense"), Ty.xs, p.dim) }
            IconBtn("x", t("s.remove", "n" to c.name), iconSize = 17.dp) {
                val used = sn.txns.count { it.category == c.id }
                Hub.setCustomCats(cc.filter { it.id != c.id })
                Hub.toast = ToastMsg(t("s.removed", "n" to c.name) + if (used > 0) t("s.uncat", "n" to used) else "", t("c.undo")) { Hub.setCustomCats(Hub.snap?.s?.customCats.orEmpty() + c) }
            }
        }
    }
    Column(Modifier.padding(top = 6.dp).fillMaxWidth().bg(p.card2, 14.dp).padding(12.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CatIcon(Cat("", "", ic, PALETTE[col], income), 46.dp, p.card3); Spacer(Modifier.width(10.dp))
            Field(name, { name = it }, t("s.cat_ph"), Modifier.weight(1f), max = 24, fill = p.card)
        }
        Seg(listOf(false to t("tx.expense"), true to t("tx.income")), income, Modifier.fillMaxWidth(), true) { income = it }
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(4.dp), maxItemsInEachRow = 8) {
            for (n in Ico.NAMES.take(24)) key(n) {
                val a by animateFloatAsState(if (n == ic) 1f else 0f, spring(.8f, 700f), label = "ic")
                Spacer(Modifier.semantics { contentDescription = n; selected = n == ic }.tap(deep = true) { ic = n; buzz.tick() }.size(36.dp).drawBehind { rr(p.text, 10.dp.toPx(), alpha = a.coerceIn(0f, 1f)); val s = 18.dp.toPx(); icon(n, lerp(p.muted, p.bg, a.coerceIn(0f, 1f)), s, Offset((size.width - s) / 2, (size.height - s) / 2)) })
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            PALETTE.forEachIndexed { i, c ->
                val a by animateFloatAsState(if (i == col) 1f else 0f, spring(.6f, 600f), label = "c")
                Spacer(Modifier.semantics { contentDescription = t("s.colour", "n" to i + 1); selected = i == col }.tap(deep = true) { col = i; buzz.tick() }.size(26.dp).drawBehind { drawCircle(c, size.width / 2 - 4.dp.toPx() * a); if (a > .01f) drawCircle(c, size.width / 2 - 1.dp.toPx(), style = Stroke(1.8.dp.toPx()), alpha = a.coerceIn(0f, 1f)) })
            }
        }
        Btn(t("s.add_cat"), "plus", if (name.isBlank()) Look.Plain else Look.Solid, Modifier.fillMaxWidth()) {
            val n = name.trim(); if (n.isEmpty()) { buzz.reject(); return@Btn }
            Hub.setCustomCats(cc + Cat("c_" + System.currentTimeMillis().toString(36), n, ic, PALETTE[col], income))
            name = ""; fm.clearFocus(); buzz.confirm(); Hub.toast = ToastMsg(t("s.cat_added", "n" to n))
        }
    }
}

// ── small pickers ─────────────────────────────────────────────
@Composable
fun CurrencySheet() {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val buzz = rememberBuzz()
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(t("s.currency")); Spacer(Modifier.height(6.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            for (c in CURRENCIES) Row(Modifier.tap { buzz.tick(); Hub.save("currency" to c.code); close() }.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.bg(p.card2, 11.dp).size(42.dp), Alignment.Center) { Tx(c.sym.trim(), if (c.sym.length > 1) Ty.tab else Ty.h3) }
                Column(Modifier.weight(1f).padding(start = 12.dp)) { Tx(c.name, Ty.bodyM); Tx(c.code, Ty.xs, p.dim) }
                if (c.code == sn.cur) Icon("check", p.accent, 20.dp, weight = 2.4f)
            }
        }
        BottomGap()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatFilterSheet() {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val v = Nav.ledger
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(t("tx.category"))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            for (inc in listOf(false, true)) if (v.type == "all" || (v.type == "income") == inc) {
                Tx(t(if (inc) "tx.income" else "tx.expense"), Ty.sm, p.dim, Modifier.padding(top = 12.dp, bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (c in sn.s.cats(inc)) Chip(c.name, v.cat == c.id, c.icon, p.tint(c.color)) { buzz.tick(); v.cat = c.id; close() } }
            }
            Spacer(Modifier.height(8.dp))
        }
        BottomGap()
    }
}

/** Any accent you like, previewed live on a bar chart before it is applied. */
@Composable
fun AccentSheet() {
    val p = pal; val close = LocalClose.current; val view = LocalView.current
    val hsv = remember { FloatArray(3).also { AColor.colorToHSV(Hub.accent.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(hsv[0] / 360f) }; // dark to vivid on the first 60% of the slider, vivid to pale on the rest
    var lum by remember { mutableFloatStateOf(if (hsv[2] < .99f) ((hsv[2] - .5f) / .5f * .6f).coerceIn(0f, .6f) else (.6f + (.86f - hsv[1]) / .46f * .4f).coerceIn(.6f, 1f)) }
    fun col(l: Float = lum) = Color(AColor.HSVToColor(if (l < .6f) floatArrayOf(hue * 360f, .86f, .5f + .5f * l / .6f) else floatArrayOf(hue * 360f, .86f - .46f * (l - .6f) / .4f, 1f)))
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        SheetTitle(t("s.custom_col"))
        Spacer(Modifier.padding(horizontal = 18.dp, vertical = 16.dp).fillMaxWidth().height(96.dp).drawBehind {
            val hs = floatArrayOf(.42f, .6f, .5f, .78f, 1f, .66f, .55f, .72f, .48f); val g = 7.dp.toPx(); val w = (size.width - g * 8) / 9; val c = col()
            hs.forEachIndexed { i, h -> val hh = size.height * h; val o = Offset(i * (w + g), size.height - hh); val r = CornerRadius(7.dp.toPx())
                if (i == 4) drawRoundRect(Brush.verticalGradient(0f to lerp(c, Color.White, .5f), .35f to c, 1f to c.copy(alpha = .75f), startY = o.y, endY = size.height), o, Size(w, hh), r) else drawRoundRect(p.card3, o, Size(w, hh), r) }
        })
        Column(Modifier.padding(horizontal = 18.dp), Arrangement.spacedBy(8.dp)) {
            Tx(t("x.hue"), Ty.sm, p.muted)
            Slide(hue, t("x.hue"), Brush.horizontalGradient(List(13) { Color(AColor.HSVToColor(floatArrayOf(it * 30f, .75f, .95f))) }), { col() }) { hue = it }
            Tx(t("x.light"), Ty.sm, p.muted, Modifier.padding(top = 6.dp))
            Slide(lum, t("x.light"), Brush.horizontalGradient(0f to col(0f), .6f to col(.6f), 1f to col(1f)), { col() }) { lum = it }
        }
        Btn(t("x.done"), look = Look.Solid, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp).fillMaxWidth(), h = 52.dp) { val c = col(); close(); Wipe.run(view, null) { Hub.chooseAccent(c) } }
        BottomGap()
    }
}

@Composable
private fun Slide(v: Float, label: String, track: Brush, thumb: () -> Color, onChange: (Float) -> Unit) {
    val p = pal; val set by rememberUpdatedState(onChange); val grip = remember { Animatable(0f) }; val scope = androidx.compose.runtime.rememberCoroutineScope()
    Spacer(Modifier.semantics { contentDescription = label }.fillMaxWidth().height(40.dp).pointerInput(Unit) {
        val r = 14.dp.toPx()
        fun at(x: Float) = ((x - r) / (size.width - 2 * r)).coerceIn(0f, 1f)
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume(); set(at(d.position.x)); scope.launchIn { grip.animateTo(1f, spring(.6f, 700f)) }
            drag(d.id) { it.consume(); set(at(it.position.x)) }
            scope.launchIn { grip.animateTo(0f, spring(.6f, 500f)) }
        }
    }.drawBehind {
        val r = 14.dp.toPx(); val h = 12.dp.toPx(); val y = (size.height - h) / 2
        drawRoundRect(track, Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
        val c = Offset(r + v * (size.width - 2 * r), size.height / 2); val rr = r + 3.dp.toPx() * grip.value
        drawCircle(p.card, rr + 2.dp.toPx(), c); drawCircle(Color.White, rr, c); drawCircle(thumb(), rr - 3.dp.toPx(), c)
    })
}
private fun CoroutineScope.launchIn(b: suspend () -> Unit) { launch { b() } }

// ── search: pages, actions and every entry ────────────────────
private class Cmd(val text: String, val icon: String, val run: () -> Unit)

@Composable
fun SearchSheet() {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val view = LocalView.current
    var q by remember { mutableStateOf("") }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(140); fr.requestFocus() }
    val dark = isDark()
    val cmds = remember(Lang.idx, dark) {
        listOf(
            Cmd(t("pal.add_exp"), "up") { Nav.open(Page.Entry(null, false)) }, Cmd(t("pal.add_inc"), "down") { Nav.open(Page.Entry(null, true)) },
            Cmd(t("ln.add"), "lend") { Nav.open(Page.Entry(null, lend = true)) }, Cmd(t("ln.split"), "split") { Nav.open(Page.Split) }, Cmd(t("tr.new"), "people") { Nav.open(Page.EditTrip(null)) },
        ) + Tab.entries.map { tab -> Cmd(tab.label, tab.icon) { if (Nav.tab != tab) Nav.go(tab) } } + listOf(
            Cmd(t("in.budget"), "budgets") { Nav.openPart(1) },
            Cmd(t("bal.total"), "trend") { Nav.open(Page.Balance) },
            Cmd(t("nav.settings"), "settings") { Nav.open(Page.Settings) },
            Cmd(t("pal.theme"), if (dark) "sun" else "moon") { Wipe.run(view, null) { Hub.chooseTheme(if (dark) "light" else "dark") } },
        )
    }
    val ql = q.trim().lowercase()
    val shown = cmds.filter { ql.isEmpty() || it.text.lowercase().contains(ql) }
    val hits = remember(ql, sn.txns) { if (ql.length < 2) emptyList() else sn.txns.asSequence().filter { it.note.lowercase().contains(ql) || sn.s.cat(it.category).name.lowercase().contains(ql) || trimNum(it.amount).startsWith(ql) }.take(30).toList() }
    val who = remember(ql, sn.lend) { if (ql.isEmpty()) emptyList() else sn.lend.people.filter { it.name.lowercase().contains(ql) || it.phone.contains(ql) }.take(6) }
    Column(Modifier.fillMaxWidth().height(620.dp)) {
        Spacer(Modifier.fillMaxWidth().height(14.dp).drawBehind { val w = 34.dp.toPx(); rr(p.line2, 9f, Offset((size.width - w) / 2, 7.dp.toPx()), Size(w, 4.dp.toPx())) })
        Field(q, { q = it }, t("x.ph"), Modifier.padding(horizontal = 14.dp, vertical = 6.dp).fillMaxWidth(), "search", focus = fr, trailing = { IconBtn("x", t("c.close"), size = 38.dp, iconSize = 17.dp) { if (q.isEmpty()) close() else q = "" } })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp)) {
            items(who, { "p" + it.id }) { x -> Box(Modifier.animateItem()) { PersonRow(x, sn) } }
            items(shown, { it.text }) { c ->
                Row(Modifier.animateItem().tap { close(); c.run() }.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.bg(p.card2, 11.dp).size(38.dp), Alignment.Center) { Icon(c.icon, p.text, 18.dp) }
                    Tx(c.text, Ty.body, modifier = Modifier.weight(1f).padding(start = 12.dp), maxLines = 1); Icon("chevR", p.dim, 16.dp)
                }
            }
            items(hits, { it.id }) { x -> val a = rememberAnchor(); EntryRow(x, sn, subOf(x, sn), Modifier.animateItem().anchor(a).tap { Nav.openEntry(x, sn, a.rect) }) }
            if (shown.isEmpty() && hits.isEmpty() && who.isEmpty()) item { None(t("pal.none"), Modifier.padding(horizontal = 18.dp)) }
        }
        BottomGap(0.dp)
    }
}

// ── sign in ───────────────────────────────────────────────────
@Composable
fun AuthScreen() {
    val p = pal; val view = LocalView.current
    val vals = remember { listOf(1592.4, 12840.0, 642.75, 38210.0, 7.89, 24519.0) }
    val bars = remember { List(6) { k -> FloatArray(9) { i -> .22f + .78f * ((i * 37 + k * 53 + i * k * 11) % 17) / 16f } } }
    var i by remember { mutableIntStateOf(0) }
    val h = remember { List(9) { Animatable(0f) } }
    LaunchedEffect(Unit) { while (true) { delay(2600); i++ } }
    LaunchedEffect(i) { h.forEachIndexed { k, a -> launchIn { delay(k * 34L); a.animateTo(bars[i % 6][k], spring(.68f, 110f)) } } }
    val hatch = rememberHatch(p.accent.copy(alpha = .5f), 5.dp, 1.2.dp)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().drawBehind {
            drawRect(hatch, size = Size(size.width, size.height * .5f))
            drawRect(Brush.radialGradient(listOf(p.accent.copy(alpha = .20f), p.bg.copy(alpha = .92f), p.bg), Offset(size.width, 0f), size.width * 1.15f))
        }.statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 460.dp).fillMaxSize()) {
                Row(Modifier.padding(top = 18.dp).reveal("s.m"), verticalAlignment = Alignment.CenterVertically) { Mark(38.dp, Hub.signingIn); Spacer(Modifier.width(12.dp)); Tx("Expense", Ty.h3) }
                Spacer(Modifier.weight(.7f))
                Column(Modifier.reveal("s.card", 1).fillMaxWidth().card(p, 24.dp).padding(20.dp)) {
                    Tx(t("auth.mock"), Ty.sm, p.muted)
                    Figure(num(vals[i % 6], "USD", dec = 2), "USD", Ty.figLg, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.padding(top = 18.dp).fillMaxWidth().height(110.dp).drawBehind {
                        val g = 8.dp.toPx(); val w = (size.width - 8 * g) / 9; val top = h.indices.maxBy { h[it].value }
                        h.forEachIndexed { k, a -> val hh = size.height * a.value.coerceAtLeast(0f); val o = Offset(k * (w + g), size.height - hh); val r = CornerRadius(7.dp.toPx())
                            drawRoundRect(if (k == top) Brush.verticalGradient(0f to p.accentTip, .34f to p.accent, 1f to p.accentLow, startY = o.y, endY = size.height) else Brush.verticalGradient(listOf(p.barA, p.barB), o.y, size.height), o, Size(w, hh), r) }
                    })
                }
                Spacer(Modifier.weight(1f))
                Tx(t("auth.h"), Ty.hero, modifier = Modifier.reveal("s.h", 2))
                Tx(t("auth.p"), Ty.btn, p.muted, Modifier.padding(top = 12.dp, bottom = 26.dp).reveal("s.p", 3))
                Row(Modifier.reveal("s.b1", 4).tap { view.context.activity()?.let { Hub.signIn(it) } }.bg(p.text, 16.dp).fillMaxWidth().height(54.dp), Arrangement.Center, Alignment.CenterVertically) {
                    AnimatedContent(Hub.signingIn, transitionSpec = { fadeIn(tween(160)) + slideInVertically { it / 2 } togetherWith fadeOut(tween(100)) }, label = "g") { busy ->
                        if (busy) Wave(p.bg) else Row(verticalAlignment = Alignment.CenterVertically) { GoogleG(20.dp); Spacer(Modifier.width(12.dp)); Tx(t("auth.google"), Ty.btn, p.bg) }
                    }
                }
                Box(Modifier.reveal("s.b2", 5).padding(top = 8.dp, bottom = 18.dp).tap { Hub.tryLocal() }.fillMaxWidth().height(50.dp), Alignment.Center) { Tx(t("auth.local"), Ty.btn, p.muted) }
            }
        }
        ToastHost(above = 136.dp) // clear of both buttons
    }
}

@Composable
private fun Wave(c: Color) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { while (true) { a.snapTo(0f); a.animateTo(1f, tween(900, easing = androidx.compose.animation.core.LinearEasing)) } }
    Spacer(Modifier.size(44.dp, 24.dp).drawBehind { for (i in 0..2) { val k = kotlin.math.sin((a.value - i * .16f) * 2 * Math.PI.toFloat()).coerceAtLeast(0f); drawCircle(c, 3.5.dp.toPx(), Offset(size.width / 2 + (i - 1) * 14.dp.toPx(), size.height / 2 - k * 5.dp.toPx())) } })
}

// ── app lock ──────────────────────────────────────────────────
@Composable
fun LockScreen(act: android.app.Activity) {
    val p = pal; val ask = { Lock.ask(act) { Hub.unlock() } }
    androidx.activity.compose.BackHandler { act.moveTaskToBack(true) }
    LaunchedEffect(Unit) { delay(280); ask() }
    Column(Modifier.fillMaxSize().drawBehind { drawRect(p.bg) }.pointerInput(Unit) { detectTapGestures { } }.statusBarsPadding().navigationBarsPadding(), Arrangement.Center, Alignment.CenterHorizontally) {
        Mark(64.dp, busy = true)
        Tx(t("lock.on"), Ty.h2, modifier = Modifier.padding(top = 22.dp, bottom = 24.dp))
        Btn(t("lock.open"), "lock", Look.Solid, h = 52.dp) { ask() }
    }
}
