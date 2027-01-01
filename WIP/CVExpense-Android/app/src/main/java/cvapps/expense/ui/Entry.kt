package cvapps.expense.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.ToastMsg
import cvapps.expense.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

// ── typing an amount ──────────────────────────────────────────
/** The expression behind the keypad: digits, one decimal point per number, + and −. */
class Typed(start: Double) {
    var expr by mutableStateOf(if (start > 0) trimNum(start) else "")
    var fresh by mutableStateOf(start > 0) // the first digit replaces a value that was already there
    var nudge by mutableIntStateOf(0)
    val value get() = evaluate(expr)
    val hasSum get() = Regex("""\d[+-]""").containsMatchIn(expr)

    fun press(key: String): Boolean {
        if (fresh && (key[0].isDigit() || key == ".")) expr = ""
        fresh = false
        var k = key; val last = expr.split('+', '-').last()
        when {
            k == "back" -> expr = expr.dropLast(1)
            k == "=" -> { val v = value; expr = if (v > 0) trimNum(v) else "" }
            k == "+" || k == "-" -> { if (expr.isEmpty()) return no(); expr = if (expr.last() in "+-") expr.dropLast(1) + k else expr + k }
            k == "." -> { if ('.' in last) return no(); expr += if (last.isEmpty()) "0." else "." }
            else -> {
                if ('.' in last && last.substringAfter('.').length >= 2) return no()
                if (last.replace(".", "").length >= 9) return no()
                if (last == "0") expr = expr.dropLast(1)
                if (k == "00" && (last.isEmpty() || last == "0")) k = "0"
                expr += k
            }
        }
        return true
    }
    fun no(): Boolean { nudge++; return false }
}

/** Big amount with a caret. Each new character pops in; the line shrinks to fit and shakes when something isn't allowed. */
@Composable
fun AmountLine(ty: Typed, cur: String, color: Color, caret: Boolean) {
    val p = pal
    val shown = pretty(ty.expr, cur)
    val fit by animateFloatAsState(if (shown.length > 16) .44f else if (shown.length > 12) .56f else if (shown.length > 8) .76f else 1f, spring(.8f, 420f), label = "fit")
    val shake = rememberShake(ty.nudge)
    var blink by remember { mutableStateOf(true) }
    LaunchedEffect(ty.expr, caret) { blink = true; while (caret) { delay(540); blink = !blink } }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.height(62.dp).graphicsLayer { scaleX = fit; scaleY = fit; translationX = shake.value.dp.toPx() }.semantics(mergeDescendants = true) { contentDescription = money(ty.value, cur) }, verticalAlignment = Alignment.CenterVertically) {
            Tx(sym(cur), Ty.amount.copy(fontFamily = Fonts.regular), p.dim, maxLines = 1)
            Spacer(Modifier.width(5.dp))
            if (ty.expr.isEmpty()) Tx("0", Ty.amount, p.barA)
            shown.forEachIndexed { i, ch ->
                key(i) {
                    val a = remember { Animatable(if (ty.fresh || i < shown.length - 2) 1f else 0f) }
                    LaunchedEffect(Unit) { a.animateTo(1f, spring(.55f, 620f)) }
                    Tx(if (ch == ' ') "\u2009" else ch.toString(), Ty.amount, if (ch == '+' || ch == '−') p.accent else color, Modifier.graphicsLayer { val v = a.value; alpha = v.coerceIn(0f, 1f); val s = .5f + .5f * v; scaleX = s; scaleY = s; translationY = (1f - v) * 16.dp.toPx() }, maxLines = 1)
                }
            }
            Spacer(Modifier.padding(start = 3.dp).size(2.5.dp, 42.dp).drawBehind { if (caret && blink) rr(p.accent, 2.dp.toPx()) })
        }
        AnimatedVisibility(ty.hasSum, enter = expandVertically(spring(.85f, 500f)) + fadeIn(), exit = shrinkVertically(spring(1f, 600f)) + fadeOut(tween(90))) { Tx("= " + money(ty.value, cur, dec = 2), Ty.body, p.muted) }
    }
}

private val KEYS = listOf("1", "2", "3", "back", "4", "5", "6", "+", "7", "8", "9", "-", ".", "0", "00", "=")

/** Small phones get a tighter keypad so the date, payment and note rows stay in view. */
@Composable
fun shortScreen(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 780.dp

/** Reacts the moment a finger lands, not when it lifts, so fast typing never drops a digit. Hold ⌫ to clear. */
@Composable
private fun Keypad(ty: Typed, gap: Dp = 6.dp) {
    val buzz = rememberBuzz()
    val press: (String) -> Unit = { if (ty.press(it)) buzz.key() else buzz.reject() }
    Grid(4, gap, rowH = if (shortScreen()) 42.dp else 50.dp) { for (k in KEYS) KeyBtn(k, { if (k == "back") { ty.expr = ""; buzz.armed() } }) { press(k) } }
}

@Composable
private fun KeyBtn(k: String, onHold: () -> Unit, onPress: () -> Unit) {
    val p = pal; val lab = rememberLabels(); val scope = rememberCoroutineScope()
    val a = remember { Animatable(0f) }
    val press by rememberUpdatedState(onPress); val hold by rememberUpdatedState(onHold)
    val op = !k[0].isDigit() && k != "."
    val face = if (op) p.card3 else p.card2; val ink = if (op) p.muted else p.text
    Spacer(Modifier.semantics { contentDescription = if (k == "back") "Backspace" else k; role = Role.Button; onClick { press(); true } }
        .pointerInput(k) {
            awaitEachGesture {
                awaitFirstDown().consume()
                press()
                scope.launch { a.snapTo(1f) }
                if (k == "back") { if (withTimeoutOrNullCompat(420)) hold() }
                else waitForUpOrCancellation()
                scope.launch { a.animateTo(0f, spring(.5f, 380f)) }
            }
        }
        .drawBehind {
            val v = a.value; val s = 1f - .07f * v; val w = size.width * s; val h = size.height * s
            rr(lerp(face, p.line2, v.coerceIn(0f, 1f)), 13.dp.toPx() + 4.dp.toPx() * v, Offset((size.width - w) / 2, (size.height - h) / 2), Size(w, h))
            if (k == "back") { val z = 21.dp.toPx(); icon("back", ink, z, Offset((size.width - z) / 2, (size.height - z) / 2)) }
            else { val g = lab(if (k == "-") "−" else k, Ty.key); drawText(g, ink, Offset((size.width - g.size.width) / 2f, (size.height - g.size.height) / 2f)) }
        })
}
/** Waits for the finger to lift; true if it was still down after [ms]. */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.withTimeoutOrNullCompat(ms: Long): Boolean {
    val up = withTimeoutOrNull(ms) { waitForUpOrCancellation(); true }
    if (up == null) { waitForUpAfterHold(); return true }
    return false
}
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.waitForUpAfterHold() {
    while (true) if (awaitPointerEvent().changes.all { !it.pressed }) return
}

/** Gives its place to the keyboard: shrinks by exactly as much as the keyboard covers, so nothing above it moves. */
@Composable
private fun Modifier.yieldToKeyboard(): Modifier {
    val ime = WindowInsets.ime; val nav = WindowInsets.navigationBars
    return clipToBounds().layout { m, c ->
        val pl = m.measure(c); val cover = (ime.getBottom(this) - nav.getBottom(this)).coerceAtLeast(0)
        val h = (pl.height - cover).coerceAtLeast(0)
        layout(pl.width, h) { if (h > 0) pl.placeWithLayer(0, 0) { alpha = (h.toFloat() / pl.height).let { it * it } } }
    }
}
/** Space under the last button: the larger of the navigation bar and the keyboard. */
@Composable
fun BottomGap(extra: Dp = 12.dp) {
    val ime = WindowInsets.ime; val nav = WindowInsets.navigationBars
    Spacer(Modifier.layout { m, c -> val h = maxOf(ime.getBottom(this), nav.getBottom(this)) + extra.roundToPx(); val pl = m.measure(c); layout(pl.width, h) { } })
}

// ── chips in scrolling rows ───────────────────────────────────
@Composable
fun ChipRow(content: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { content() }

/** A row of chips that glides to the chosen one when it changes by itself. */
@Composable
fun OneRow(sel: Int, key: Any, content: @Composable () -> Unit) {
    val st = rememberScrollState(); val xs = remember { ArrayList<Int>() }; val first = remember { booleanArrayOf(true) }
    LaunchedEffect(key) { kotlinx.coroutines.yield(); val to = ((xs.getOrNull(sel) ?: 0) - 60).coerceAtLeast(0); if (first[0]) st.scrollTo(to) else st.animateScrollTo(to, spring(.9f, 300f)); first[0] = false }
    Layout(content, Modifier.fillMaxWidth().horizontalScroll(st)) { ms, c ->
        val g = 8.dp.roundToPx(); var x = 16.dp.roundToPx(); val ps = ms.map { it.measure(androidx.compose.ui.unit.Constraints()) }; xs.clear(); for (q in ps) { xs += x; x += q.width + g }
        layout(maxOf(x - g + 16.dp.roundToPx(), c.minWidth), ps.maxOfOrNull { it.height } ?: 0) { ps.forEachIndexed { i, q -> q.place(xs[i], 0) } }
    }
}
/** Two rows (one on short screens) that scroll sideways together; each chip goes to the shorter row. Starts with the chosen one in view. */
@Composable
private fun TwoRows(sel: Int, resetKey: Any, content: @Composable () -> Unit) {
    val st = rememberScrollState()
    val xs = remember { ArrayList<Int>() }
    val one = shortScreen(); val first = remember { booleanArrayOf(true) }
    LaunchedEffect(resetKey) { kotlinx.coroutines.yield(); val to = ((xs.getOrNull(sel) ?: 0) - 60).coerceAtLeast(0); if (first[0]) st.scrollTo(to) else st.animateScrollTo(to, spring(.9f, 300f)); first[0] = false }
    Layout(content, Modifier.fillMaxWidth().horizontalScroll(st)) { ms, c ->
        val g = 8.dp.roundToPx(); val pad = 16.dp.roundToPx(); val w = intArrayOf(pad, pad)
        val ps = ms.map { it.measure(androidx.compose.ui.unit.Constraints()) }; val at = ArrayList<Pair<Int, Int>>(); xs.clear()
        for (x in ps) { val r = if (one || w[0] <= w[1]) 0 else 1; at += w[r] to r; xs += w[r]; w[r] += x.width + g }
        val h = ps.maxOfOrNull { it.height } ?: 0
        layout(maxOf(maxOf(w[0], w[1]) - g + pad, c.minWidth), if (one) h else h * 2 + g) { ps.forEachIndexed { i, x -> x.place(at[i].first, at[i].second * (h + g)) } }
    }
}

@Composable
private fun SheetHead(title: String, middle: (@Composable RowScope.() -> Unit)? = null) {
    val close = LocalClose.current; val p = pal
    Spacer(Modifier.fillMaxWidth().height(14.dp).drawBehind { val w = 34.dp.toPx(); rr(p.line2, 9f, Offset((size.width - w) / 2, 7.dp.toPx()), Size(w, 4.dp.toPx())) })
    Row(Modifier.fillMaxWidth().padding(start = if (title.isEmpty()) 14.dp else 18.dp, end = 10.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (title.isNotEmpty()) Tx(title, Ty.h3, modifier = Modifier.weight(1f), maxLines = 1)
        if (title.isEmpty()) Row(Modifier.weight(1f)) { middle?.invoke(this) } else middle?.invoke(this)
        IconBtn("x", t("c.close"), onClick = close)
    }
}
@Composable fun SheetTitle(title: String) = SheetHead(title)

// ── new / edit entry ──────────────────────────────────────────
private class Hint(val note: String, val cat: String, val method: String, val amount: Double)

/** The amount at the top of every sheet; tapping it brings the keypad back. */
@Composable
fun AmountBox(ty: Typed, cur: String, color: Color, caret: Boolean, onTap: () -> Unit) {
    val short = shortScreen(); val tap by rememberUpdatedState(onTap)
    Box(Modifier.rise(0).fillMaxWidth().pointerInput(Unit) { detectTapGestures { tap() } }.padding(top = if (short) 2.dp else 8.dp, bottom = if (short) 6.dp else 12.dp)) { AmountLine(ty, cur, color, caret) }
}

/** Keypad ([pad] 0) or a calendar in the same place (1 for the entry's date, 2 for a due date). */
@Composable
fun PadArea(pad: Int, ty: Typed, day: Int, onDay: (Int) -> Unit) = Box(Modifier.rise(5).yieldToKeyboard().padding(horizontal = 16.dp).padding(top = 6.dp)) {
    AnimatedContent(pad, transitionSpec = { (fadeIn(tween(200, 40)) + scaleIn(spring(.8f, 420f), .94f)) togetherWith (fadeOut(tween(110)) + scaleOut(tween(150), .96f)) }, label = "pad") { k ->
        if (k == 0) Keypad(ty) else Calendar(day, k == 2, onDay)
    }
}

@Composable
fun EntrySheet(pg: Page.Entry) {
    val sn = rememberSnap(); val p = pal; val cur = sn.cur; val x = pg.tx
    val close = LocalClose.current; val buzz = rememberBuzz(); val fm = LocalFocusManager.current
    val ty = remember { Typed(x?.amount ?: 0.0) }
    var mode by remember { mutableIntStateOf(if (pg.lend) 2 else if (x?.income ?: pg.income) 1 else 0) } // expense, income, lending
    val income = mode == 1; val lend = mode == 2
    fun usual(inc: Boolean): String { val l = sn.s.cats(inc); val r = Hub.recall("cat:$inc", l[0].id); return if (l.any { it.id == r }) r else l[0].id }
    var cat by remember { mutableStateOf(x?.category ?: usual(income)) }
    var day by remember { mutableIntStateOf(x?.day ?: pg.day ?: today()) }
    var method by remember { mutableStateOf(x?.method ?: Hub.recall("method", "upi")) }
    var note by remember { mutableStateOf(x?.note ?: "") }
    var monthly by remember { mutableStateOf(false) }
    var chose by remember { mutableStateOf(x != null) } // once you pick a category yourself, nothing changes it
    var trip by remember { mutableStateOf<String?>(null) }
    val trips = remember(sn.live) { sn.live.filter { it.cur == cur }.take(3) }
    val draft = remember { LendDraft(null, null, !pg.got) }
    var typing by remember { mutableStateOf(false) }
    var pad by remember { mutableIntStateOf(0) }
    val ask = rememberNotifyAsk()
    val tint by animateFloatAsState(if (income || lend && !draft.gave) 1f else 0f, tween(260), label = "tint")

    fun save() {
        if (lend) { if (draft.save(ty, null, null)) { buzz.confirm(); close() } else buzz.reject(); return }
        if (ty.expr.isEmpty()) Smart.split(note)?.let { (n, v) -> note = n; ty.expr = trimNum(v) } // "chai 20"
        val amount = ty.value
        if (amount <= 0) { ty.no(); buzz.reject(); return }
        val to = trip?.let { id -> trips.firstOrNull { it.id == id } }
        if (to != null && !income) {
            val n = Txn(x?.id ?: "", false, amount, cat, str(day), method, note.trim(), x?.createdAt ?: System.currentTimeMillis(), x?.auto == true)
            if (x != null) Hub.moveToTrip(n, to) else {
                val c = Cost(Hub.newId(), false, amount, n.note, cat, n.date, to.me, "", evenSplit(amount, to.people.map { it.id }, cur), true, n.createdAt)
                Hub.addCost(to, c, true)
            }
            buzz.confirm(); close(); return
        }
        Hub.remember("cat:$income", cat); Hub.remember("method", method)
        val name = sn.s.cat(cat).name
        if (x != null) {
            Hub.toast = ToastMsg("${t("tx.updated")} · $name · ${money(amount, cur)}")
            Hub.update(Txn(x.id, income, amount, cat, str(day), method, note.trim(), x.createdAt, x.auto)) // may answer with something better to say
        } else {
            val n = Txn(Hub.newId(), income, amount, cat, str(day), method, note.trim(), System.currentTimeMillis())
            Hub.addNew(n)
            val rule = if (monthly) Hub.repeatMonthly(n) else null
            Hub.toast = ToastMsg("${t(if (income) "tx.income" else "tx.saved")} · $name · ${money(amount, cur)}${if (rule != null) " · " + t("rep.monthly") else if (day != today()) " · " + relDay(day) else ""}", t("c.undo")) {
                Hub.remove(n); if (rule != null) Hub.setRules(Hub.snap?.s?.rules.orEmpty().filter { it.id != rule.id })
            }
        }
        buzz.confirm(); close()
    }

    Column(Modifier.fillMaxWidth()) {
        SheetHead(if (x != null) t("tx.edit") else "") {
            val kinds = listOf(0 to t("tx.expense"), 1 to t("tx.income")) + if (x == null) listOf(2 to t("nav.lending")) else emptyList()
            Seg(kinds, mode, if (x == null) Modifier.weight(1f, fill = false) else Modifier) { m -> mode = m; if (m != 0) trip = null; pad = 0; fm.clearFocus(); if (m < 2 && sn.s.cats(m == 1).none { c -> c.id == cat }) cat = usual(m == 1) }
            Spacer(Modifier.width(2.dp))
        }
        AmountBox(ty, cur, lerp(p.text, p.ok, tint), !typing && pad == 0) { fm.clearFocus(); pad = 0 }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            AnimatedContent(lend, transitionSpec = {
                val d = if (targetState) 1 else -1
                (slideInHorizontally(spring(.86f, 380f)) { it / 5 * d } + fadeIn(tween(220, 40))) togetherWith (slideOutHorizontally(spring(.95f, 420f)) { -it / 5 * d } + fadeOut(tween(110))) using SizeTransform(clip = false) { _, _ -> spring(.9f, 420f) }
            }, label = "kind") { lending ->
                if (lending) LendFields(draft, sn, null, pad, { pad = it }) { typing = it }
                else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val inc = remember { arrayOf(income) }; if (mode < 2) inc[0] = income // sliding away: keep what was there
                    val cats = remember(inc[0], sn.s) { sn.s.cats(inc[0]) }
                    Box(Modifier.rise(1)) { TwoRows(cats.indexOfFirst { it.id == cat }, if (chose) inc[0] else inc[0] to cat) { for (c in cats) key(c.id) { Chip(c.name, c.id == cat, c.icon, p.tint(c.color)) { cat = c.id; chose = true; buzz.tick() } } } }
                    Spacer(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).drawBehind { drawRect(p.line) })
                    val td = today()
                    val short = shortScreen() // date and payment share one row there, so the note field still fits
                    Box(Modifier.rise(2)) { ChipRow {
                        Chip(t("tx.today"), day == td && pad == 0) { day = td; pad = 0; buzz.tick() }
                        Chip(t("tx.yesterday"), day == td - 1 && pad == 0) { day = td - 1; pad = 0; buzz.tick() }
                        Chip(if (day == td || day == td - 1) t("tx.pick") else fmtDay(day), pad == 1 || day < td - 1 || day > td, "calendar") { fm.clearFocus(); pad = if (pad == 1) 0 else 1; buzz.tick() }
                        if (short) { Spacer(Modifier.padding(horizontal = 2.dp).size(1.dp, 38.dp).bg(p.line2, 0.dp)); for (m in METHODS) Chip(methodName(m), m == method) { method = m; buzz.tick() } }
                        if (x == null) Chip(t("rep.chip"), monthly, "repeat") { monthly = !monthly; buzz.tick() }
                    } }
                    if (!short) Box(Modifier.rise(3)) { ChipRow { for (m in METHODS) Chip(methodName(m), m == method) { method = m; buzz.tick() } } }
                    Column(Modifier.rise(4).padding(horizontal = 16.dp)) {
                        Field(note, { note = it; if (!chose && !income) Smart.cat(it, sn)?.let { g -> cat = g } }, t("tx.note_ph"), Modifier.fillMaxWidth().semantics { contentDescription = t("tx.note") }, "edit", onFocus = { typing = it; if (it) pad = 0 else if (ty.expr.isEmpty()) Smart.split(note)?.let { (n, v) -> note = n; ty.expr = trimNum(v) } })
                    }
                    // on a trip: one tap shares it with everybody there
                    if (trips.isNotEmpty() && !income) Box(Modifier.rise(4)) { ChipRow { for (r in trips) key(r.id) { Chip(t("tr.with", "n" to r.name), trip == r.id, "people", p.accent) { trip = if (trip == r.id) null else r.id; buzz.tick() } } } }
                    // what you wrote before comes back with its category and payment method
                    val old = remember(sn.txns, inc[0]) { sn.txns.asSequence().filter { it.note.isNotEmpty() && it.income == inc[0] }.distinctBy { it.note.lowercase() to it.category }.take(400).map { Hint(it.note, it.category, it.method, it.amount) }.toList() }
                    val q = note.trim().lowercase()
                    val hits = remember(q, old, cat) { old.filter { h -> if (q.isEmpty()) h.cat == cat else h.note.lowercase().let { q in it && q != it } }.take(8) }
                    AnimatedVisibility(typing && hits.isNotEmpty(), enter = expandVertically(spring(.9f, 500f)) + fadeIn(), exit = shrinkVertically(spring(1f, 600f)) + fadeOut(tween(90))) {
                        ChipRow { for (h in hits) { val c = sn.s.cat(h.cat); Chip(h.note, false, c.icon, p.tint(c.color)) { note = h.note; cat = h.cat; chose = true; if (h.method.isNotEmpty()) method = h.method; if (ty.expr.isEmpty()) ty.expr = trimNum(h.amount); buzz.tick(); fm.clearFocus() } } }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        PadArea(pad, ty, if (lend) (if (pad == 2) draft.due ?: (sn.a.t + 7) else draft.day) else day) { v ->
            if (!lend) day = v else if (pad == 2) { draft.due = v; draft.dueSet = true; ask() } else draft.day = v
            pad = 0; buzz.tick()
        }
        Row(Modifier.rise(6).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
            if (x != null) {
                ArmedIcon { Hub.removeWithUndo(x); close() }
                Box(Modifier.semantics { contentDescription = t("x.repeat") }.tap(deep = true) { Hub.repeatToday(x); buzz.confirm(); close() }.bg(p.card2, 14.dp).size(52.dp), Alignment.Center) { Icon("repeat", p.text, 19.dp) }
            }
            Btn(if (x != null) t("tx.save_ch") else t("tx.save"), look = Look.Solid, modifier = Modifier.weight(1f), h = 52.dp) { save() }
        }
        BottomGap()
    }
}

/** Delete as an icon; the first tap widens it into a question, the second does it. */
@Composable
fun ArmedIcon(ask: String = t("tx.confirm"), icon: String = "trash", name: String = t("c.delete"), onClick: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    val buzz = rememberBuzz(); val p = pal
    LaunchedEffect(armed) { if (armed) { delay(3000); armed = false } }
    Row(Modifier.semantics { contentDescription = name }.tap(deep = true) { if (armed) { buzz.confirm(); onClick() } else { armed = true; buzz.armed() } }
        .drawBehind { rr(if (armed) p.danger else p.danger.copy(alpha = .14f), 14.dp.toPx()) }.height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp), Alignment.Center) { Icon(icon, if (armed) Color.White else p.danger, 19.dp) }
        AnimatedVisibility(armed, enter = androidx.compose.animation.expandHorizontally(spring(.8f, 500f)) + fadeIn(), exit = androidx.compose.animation.shrinkHorizontally(spring(1f, 600f)) + fadeOut()) { Tx(ask, Ty.smM, Color.White, Modifier.padding(end = 16.dp), maxLines = 1) }
    }
}

// ── calendar, the same size as the keypad it replaces ─────────
@Composable
fun Calendar(sel: Int, future: Boolean = false, onPick: (Int) -> Unit) {
    val p = pal; val buzz = rememberBuzz(); val lab = rememberLabels()
    var month by remember { mutableIntStateOf(monthOf(sel)) }
    val step: (Int) -> Unit = { month += it; buzz.tick() }
    val short = shortScreen()
    Column(Modifier.height(if (short) 186.dp else 218.dp).pointerInput(Unit) {
        var sum = 0f; var done = false
        detectHorizontalDragGestures(onDragStart = { sum = 0f; done = false }) { c, d -> c.consume(); sum += d; if (!done && abs(sum) > 40.dp.toPx()) { done = true; step(if (sum < 0) 1 else -1) } }
    }) {
        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
            Tx(longMonth(month), Ty.bodyM, modifier = Modifier.weight(1f).padding(start = 8.dp), maxLines = 1)
            IconBtn("chevL", t("l.prev"), size = 34.dp) { step(-1) }; IconBtn("chevR", t("l.next"), size = 34.dp) { step(1) }
        }
        Row(Modifier.fillMaxWidth().height(18.dp)) { for (i in listOf(1, 2, 3, 4, 5, 6, 0)) Tx(Lang.loc.dow2[i], Ty.tab, p.dim, Modifier.weight(1f), align = TextAlign.Center, maxLines = 1) }
        AnimatedContent(month, transitionSpec = {
            val d = if (targetState > initialState) 1 else -1
            (slideInHorizontally(spring(.9f, 420f)) { it / 4 * d } + fadeIn(tween(180))) togetherWith (slideOutHorizontally(spring(.9f, 420f)) { -it / 4 * d } + fadeOut(tween(110)))
        }, label = "cal") { m ->
            val off = (dow(firstDay(m)) + 6) % 7; val n = daysIn(m); val rows = (off + n + 6) / 7; val f = firstDay(m); val td = today()
            Spacer(Modifier.fillMaxWidth().height(if (short) 134.dp else 166.dp).semantics { contentDescription = longMonth(m) }.pointerInput(m) { detectTapGestures { o -> val i = (o.y / size.height * rows).toInt() * 7 + (o.x / size.width * 7).toInt() - off; if (i in 0 until n) onPick(f + i) } }
                .drawBehind {
                    val w = size.width / 7; val h = size.height / rows; val r = minOf(h, 34.dp.toPx()) / 2 - 1
                    for (i in 0 until n) {
                        val c = Offset(((off + i) % 7 + .5f) * w, ((off + i) / 7 + .5f) * h); val on = f + i == sel
                        if (on) drawCircle(p.text, r, c) else if (f + i == td) drawCircle(p.accent, 2.dp.toPx(), Offset(c.x, c.y + r - 1.dp.toPx()))
                        val g = lab("${i + 1}", if (on) Ty.smM else Ty.sm); drawText(g, if (on) p.bg else if (if (future) f + i < td else f + i > td) p.dim else p.text, Offset(c.x - g.size.width / 2f, c.y - g.size.height / 2f))
                    }
                })
        }
    }
}

// ── one amount: budgets and limits ────────────────────────────
@Composable
fun LimitSheet(pg: Page.Limit) {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val buzz = rememberBuzz()
    val ty = remember { Typed(pg.value) }
    Column(Modifier.fillMaxWidth()) {
        SheetHead(pg.title)
        Tx(pg.sub, Ty.sm, p.dim, Modifier.padding(horizontal = 18.dp))
        Spacer(Modifier.height(14.dp))
        AmountLine(ty, pg.cur ?: sn.cur, p.text, true)
        Spacer(Modifier.height(12.dp))
        if (pg.hints.isNotEmpty()) { ChipRow { for ((l, v) in pg.hints) Chip("$l · ${money(v, sn.cur, dec = 0)}", ty.value == v) { ty.expr = trimNum(v); ty.fresh = true; buzz.tick() } }; Spacer(Modifier.height(10.dp)) }
        Box(Modifier.padding(horizontal = 16.dp)) { Keypad(ty) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
            if (pg.value > 0) Btn(pg.off.ifEmpty { t("x.no_limit") }, h = 52.dp) { pg.onSave(0.0); buzz.confirm(); close() }
            Btn(t("x.set"), look = Look.Solid, modifier = Modifier.weight(1f), h = 52.dp) { if (ty.value > 0) { pg.onSave(ty.value); buzz.confirm(); close() } else { ty.no(); buzz.reject() } }
        }
        BottomGap()
    }
}
