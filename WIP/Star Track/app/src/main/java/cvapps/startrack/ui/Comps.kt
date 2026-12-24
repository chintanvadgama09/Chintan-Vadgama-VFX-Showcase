@file:OptIn(ExperimentalLayoutApi::class)

package cvapps.startrack.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Comp
import cvapps.startrack.data.Comps
import cvapps.startrack.data.Friends
import cvapps.startrack.data.Gauge
import cvapps.startrack.data.Habit
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Metric
import cvapps.startrack.data.Player
import cvapps.startrack.data.Score
import cvapps.startrack.data.Sync
import cvapps.startrack.data.Tint
import cvapps.startrack.data.date
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DD = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private fun Int.dd() = date().format(DD)
/** A total, as people would write it. */
fun Metric.show(v: Float) = if (g == Gauge.Water) f1(v) else if (v >= 100 || v == Math.floor(v.toDouble()).toFloat()) f0(v) else f1(v)
/** Amounts are typed in a day and kept as totals; counts of days are typed as days. */
private fun total(g: Gauge, per: Float, days: Int) = if (g.days) per.coerceAtMost(days.toFloat()) else per * days

private data class Pick(val g: Gauge, val per: String, val name: String = "", val unit: String = "")

// ── making one ────────────────────────────────────────────────────────────────────────────────────────
@Composable
fun NewCompPage(with: String?) { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val now = Hub.now
    var name by remember { mutableStateOf("") }; var len by remember { mutableIntStateOf(0) }; var custom by remember { mutableStateOf("14") }; var from by remember { mutableIntStateOf(0) }; var mode by remember { mutableIntStateOf(0) }
    val picks = remember { mutableStateListOf(Pick(Gauge.Steps, "8000")) }
    // The friend it was opened for, or the only friend there is.
    val who = remember { mutableStateListOf<String>().also { l -> (with ?: Friends.mates.singleOrNull()?.uid)?.let { l += it } } }; var busy by remember { mutableStateOf(false) }
    var own by remember { mutableStateOf(false) }; var ownName by remember { mutableStateOf("") }; var ownUnit by remember { mutableStateOf("") }
    val days = when (len) { 0 -> 7; 1 -> 30; 2 -> 365; else -> (custom.toIntOrNull() ?: 0).coerceIn(0, 400) }
    val start = when (from) { 0 -> now; 1 -> now + 1; else -> now + (8 - now.date().dayOfWeek.value) }; val end = start + days - 1
    val suggested = (picks.firstOrNull()?.let { if (it.g == Gauge.Own) it.name.ifBlank { "Goal" } else it.g.label.substringBefore(' ').replaceFirstChar { c -> c.uppercase() } } ?: "Star") + " " + when (len) { 0 -> "week"; 1 -> "month"; 2 -> "year"; else -> "challenge" }
    val ok = days >= 2 && picks.isNotEmpty() && who.isNotEmpty() && (mode == 0 || picks.all { (it.per.toFloatOrNull() ?: 0f) > 0f })
    fun make() { if (!ok || busy) return; busy = true
        val ms = picks.map { Metric(it.g, total(it.g, it.per.toFloatOrNull() ?: it.g.perDay, days).let { t -> if (t > 0) t else total(it.g, it.g.perDay, days) }, it.name, it.unit) }
        val mates = Friends.mates.filter { it.uid in who }
        AppScope.launch { val r = Comps.create(name.trim().ifBlank { suggested }, start, end, mode, ms, mates, if (mode == 2) ms.map { it.target } else emptyList()); busy = false
            if (r == null) { buzz.confirm(); Say.it("Sent to ${mates.joinToString(" and ") { it.name }}"); close() } else Say.it(r) } }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); T("New competition", 20, 700) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Card { T("Name", 15, 650, m = Modifier.padding(bottom = 8.dp)); Field(name, { name = it.take(40) }, suggested, Modifier.fillMaxWidth(), icon = "trophy") }
            Card { T("How long", 15, 650, m = Modifier.padding(bottom = 8.dp)); Seg(listOf("Week", "Month", "Year", "Custom"), len) { len = it }
                if (len == 3) Field(custom, { custom = it }, "Days", Modifier.fillMaxWidth().padding(top = 10.dp), number = true, unit = "days")
                T("Starts", 15, 650, m = Modifier.padding(top = 16.dp, bottom = 8.dp)); Seg(listOf("Today", "Tomorrow", "Monday"), from) { from = it }
                T(if (days >= 2) "${start.dd()} to ${end.dd()}, $days days" else "At least 2 days, at most 400", 13, 450, if (days >= 2) p.ink2 else p.warnText, Modifier.padding(top = 8.dp)) }
            Card(Modifier.animateContentSize(snappy())) { Title("What counts") { T("${picks.size} of 3", 13, 600, p.ink2) }
                T(when (mode) { 0 -> "Most at the end wins."; 1 -> "One target for everyone. Type it in a day; days are counted as days."; else -> "Your own target. Everyone else sets theirs when they join." }, 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 6.dp))
                picks.forEachIndexed { i, k -> Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico(k.g.icon, 20.dp, p.ink2) }
                    Column(Modifier.weight(1f)) { T(if (k.g == Gauge.Own) k.name else k.g.label, 15, 600, lines = 1); T(k.g.how, 12, 400, p.ink3, lines = 2) }
                    if (mode != 0) Field(k.per, { v -> picks[i] = k.copy(per = v) }, "0", Modifier.width(112.dp), number = true, unit = if (k.g.days) "days" else if (k.g == Gauge.Own) "${k.unit.ifBlank { "times" }}/d" else "${k.g.unit}/d")
                    IcoBtn("x", "Remove", size = 36.dp, fill = p.sunk, ink = p.ink2) { picks.removeAt(i) } } }
                if (picks.size < 3) { FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Gauge.entries.filter { g -> g == Gauge.Own || picks.none { it.g == g } }.forEach { g ->
                    Row(Modifier.tap(g.label) { buzz.tick(); if (g == Gauge.Own) own = !own else picks += Pick(g, Habit.amount(if (g.days) days.toFloat() else g.perDay).replace(",", "")) }.clip(CircleShape).background(if (g == Gauge.Own && own) p.ink else p.sunk).height(38.dp).padding(start = 10.dp, end = 14.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Ico(if (g == Gauge.Own) "plus" else g.icon, 16.dp, if (g == Gauge.Own && own) p.bg else p.ink2); T(if (g == Gauge.Own) "One of your goals" else g.label, 13, 600, if (g == Gauge.Own && own) p.bg else p.ink, lines = 1) } } }
                    if (own) Column(Modifier.padding(top = 12.dp).clip(R16).background(p.sunk).padding(12.dp)) { T("A goal of your own, like the gym or push-ups. It is added to everyone's plan.", 13, 400, p.ink2, Modifier.padding(bottom = 8.dp))
                        if (Hub.habits.isNotEmpty()) FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Hub.habits.filter { !it.steps }.forEach { h -> Chip(h.name, ownName == h.name) { ownName = h.name; ownUnit = h.unit } } }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Field(ownName, { ownName = it.take(30) }, "Gym, push-ups\u2026", Modifier.weight(1f), fill = p.card); Field(ownUnit, { ownUnit = it.take(12) }, "unit", Modifier.width(96.dp), fill = p.card) }
                        T(if (ownUnit.isBlank()) "No unit: each day it is done counts once." else "Counted in $ownUnit.", 12, 400, p.ink3, Modifier.padding(top = 6.dp))
                        Btn("Add it", Modifier.fillMaxWidth().padding(top = 10.dp), enabled = ownName.isNotBlank(), tall = false) { picks += Pick(Gauge.Own, if (ownUnit.isBlank()) "$days" else "1", ownName.trim(), ownUnit.trim()); own = false; ownName = ""; ownUnit = "" } } } }
            Card { T("How to win", 15, 650, m = Modifier.padding(bottom = 8.dp))
                listOf("Most wins" to "Whoever has the most at the end wins. No target needed.", "First to the target" to "Everyone races to the same target. Whoever gets there first wins.", "Everyone's own target" to "Each person picks a target that suits them. The biggest share of their own target wins.").forEachIndexed { i, (t, s) ->
                    Row(Modifier.fillMaxWidth().tap(t) { mode = i; buzz.tick() }.clip(R16).background(if (mode == i) p.accentSoft else Color.Transparent).padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).drawBehind { drawCircle(if (mode == i) p.accent else p.line, size.minDimension / 2); drawCircle(if (mode == i) p.accentInk else p.card, size.minDimension / (if (mode == i) 5.5f else 2.8f)) })
                        Column(Modifier.weight(1f)) { T(t, 15, 650); T(s, 13, 400, p.ink2) } } } }
            Card { Title("With") { T("${who.size} of 5", 13, 600, p.ink2) }; Spacer(Modifier.height(6.dp))
                if (Friends.mates.isEmpty()) T("Add a friend first. Only friends can be asked.", 14, 400, p.ink2)
                Friends.mates.forEach { f -> val on = f.uid in who; Row(Modifier.fillMaxWidth().tap(f.name) { if (on) who -= f.uid else if (who.size < 5) { who += f.uid; buzz.tick() } else Say.it("Up to 5 friends") }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Avatar(f.name, f.hue, 40.dp); T(f.name, 16, 600, m = Modifier.weight(1f), lines = 1)
                    Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) p.accent else p.sunk), Alignment.Center) { if (on) Ico("check", 16.dp, p.accentInk, w = 2.6f) } } } }
            Row(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy(10.dp)) { Ico("shield", 18.dp, p.ink3); T("Everyone in it sees your name and your totals for these, nothing else from your diary. Each phone counts its own.", 13, 400, p.ink2, Modifier.weight(1f)) }
        }
        Btn(if (busy) "Sending" else "Send the challenge", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), "trophy", enabled = ok && !busy) { make() }
    } }

// ── one competition ───────────────────────────────────────────────────────────────────────────────────
@Composable
fun CompPage(id: String) { val p = pal; val close = LocalClose.current; val kept = remember { arrayOfNulls<Comp>(1) }; Comps.all.firstOrNull { it.id == id }?.let { kept[0] = it }; val c = kept[0]; val now = Hub.now; val u = Sync.user?.uid
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); T(c?.name ?: "Competition", 20, 700, m = Modifier.weight(1f), lines = 1) }
        if (c == null || Comps.all.none { it.id == id }) { Empty("trophy", "Not here any more", "It was deleted, or you are no longer in it."); return@Column }
        val me = c.player(u); val table = remember(c) { Score.table(c) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("when") { WhenCard(c) }
            if (me == null && !c.over(now)) item("invite") { InviteCard(c) }
            if (c.over(now) && table.isNotEmpty()) item("won") { WinnerCard(c, table) }
            item("board") { BoardCard(c, table) }
            if (c.metrics.size > 1) c.metrics.forEachIndexed { i, m -> item("m$i") { MetricCard(c, i, m) } }
            item("actions") { Actions(c) }
            item("nav") { Spacer(Modifier.navigationBarsPadding()) }
        }
    } }

@Composable
private fun WhenCard(c: Comp) { val p = pal; val now = Hub.now; val gone = (now - c.start + 1).coerceIn(0, c.days)
    Card(Modifier.reveal("when" + c.id)) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) {
        T(when { c.over(now) -> "Finished"; c.soon(now) -> "Starts ${if (c.start - now == 1) "tomorrow" else c.start.dd()}"; c.end == now -> "Last day"; else -> "${c.end - now + 1} days left" }, 22, 750, lines = 1)
        T("${c.start.dd()} to ${c.end.dd()} \u00b7 ${Comp.MODES[c.mode].lowercase()}", 13, 450, p.ink2, lines = 1) }; Ico("calendar", 24.dp, p.ink3) }
        val k by animateFloatAsState(if (LocalActive.current.value) gone.toFloat() / c.days else 0f, tween(900, easing = EaseOdo), label = "time")
        Spacer(Modifier.padding(top = 12.dp).fillMaxWidth().height(8.dp).drawBehind { drawRoundRect(p.sunk, cornerRadius = CornerRadius(size.height / 2)); if (k > 0) drawRoundRect(p.ink, size = Size(size.width * k, size.height), cornerRadius = CornerRadius(size.height / 2)) })
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { c.metrics.forEach { m -> Row(Modifier.clip(CircleShape).background(p.sunk).height(32.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Ico(m.g.icon, 15.dp, p.ink2); T(m.title + if (c.mode == 1) " \u00b7 ${m.show(m.target)} ${m.u}" else "", 13, 600, lines = 1) } } } } }

@Composable
private fun InviteCard(c: Comp) { val p = pal; val buzz = rememberBuzz(); var busy by remember { mutableStateOf(false) }; val goals = remember { mutableStateListOf(*c.metrics.map { Habit.amount(if (it.g.days) it.target else it.target / c.days).replace(",", "") }.toTypedArray()) }
    Card(fill = p.accentSoft) { T("${c.nameOf[c.owner] ?: "A friend"} challenged you", 18, 700); T(if (c.mode == 2) "Pick a target that suits you. Each day counts what your diary and plan already track." else "Each day counts what your diary and plan already track. Nothing extra to do.", 14, 400, p.ink2, Modifier.padding(top = 4.dp))
        if (c.mode == 2) c.metrics.forEachIndexed { i, m -> Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico(m.g.icon, 20.dp, p.ink2); T(m.title, 15, 600, m = Modifier.weight(1f), lines = 1); Field(goals[i], { goals[i] = it }, "0", Modifier.width(120.dp), number = true, unit = if (m.g.days) "days" else "${m.u}/d", fill = p.card) } }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
            SoftBtn("No thanks", Modifier.weight(1f)) { busy = true; AppScope.launch { Comps.leave(c)?.let { Say.it(it) }; busy = false } }
            Btn("I'm in", Modifier.weight(1f), tall = false, enabled = !busy) { busy = true; buzz.confirm(); AppScope.launch { val g = if (c.mode == 2) c.metrics.mapIndexed { i, m -> total(m.g, goals[i].toFloatOrNull() ?: 0f, c.days).takeIf { it > 0 } ?: m.target } else emptyList(); Comps.accept(c, g)?.let { Say.it(it) } ?: Say.it("You're in. Good luck!"); busy = false } } }
        T("They see your name and your totals for these, nothing else.", 12, 400, p.ink3, Modifier.padding(top = 10.dp)) } }

@Composable
private fun WinnerCard(c: Comp, t: List<Player>) { val p = pal; val w = t.first(); val u = Sync.user?.uid
    // Until every phone has sent its last total, the winner may still change.
    if (t.size > 1 && !c.settled(Hub.now)) { Card { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Ico("clock", 32.dp, p.ink2); Column(Modifier.weight(1f)) { T("Counting the last day", 20, 750); T("${if (w.uid == u) "You are" else "${w.name} is"} ahead. It is final once everyone's app has sent its totals, by tomorrow at the latest.", 14, 450, p.ink2) } } }; return }
    val mine = w.uid == u
    Card(fill = if (mine) p.accent else p.card) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Ico("trophy", 40.dp, if (mine) p.accentInk else p.amber, w = 2f)
        Column(Modifier.weight(1f)) { T(if (t.size < 2) "Finished" else if (mine) "You won!" else "${w.name} won", 22, 750, if (mine) p.accentInk else p.ink); T(if (t.size < 2) "Nobody else joined this one." else if (mine) "First place out of ${t.size}. Well played." else "You came ${Score.place(c, c.player(u) ?: w).th()} of ${t.size}.", 14, 450, if (mine) p.accentInk.copy(alpha = .75f) else p.ink2) } } } }

/** Everyone, best first. One bar each: how far along they are overall. */
@Composable
private fun BoardCard(c: Comp, t: List<Player>) { val p = pal; val u = Sync.user?.uid; val now = Hub.now; val single = c.metrics.size == 1
    Card(pad = PaddingValues(vertical = 16.dp)) { Title(if (single) c.metrics[0].title else "Standings", Modifier.padding(horizontal = 18.dp)) { if (single && c.mode == 1) T("to ${c.metrics[0].show(c.metrics[0].target)} ${c.metrics[0].u}", 13, 600, p.ink2) }
        Spacer(Modifier.height(6.dp)); val top = t.maxOfOrNull { Score.overall(c, it) }?.coerceAtLeast(.0001f) ?: 1f
        t.forEach { pl -> val place = Score.place(c, pl); val s = Score.overall(c, pl); val look = remember(pl.hue, p.dark) { Tint.look(pl.hue, p.dark) }
            val k by animateFloatAsState(if (LocalActive.current.value) (if (c.mode == 0) s / top else s).coerceIn(0f, 1f) else 0f, tween(900, easing = EaseOdo), label = "bar")
            Column(Modifier.fillMaxWidth().background(if (pl.uid == u) p.accentSoft else Color.Transparent).padding(horizontal = 18.dp, vertical = 10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(22.dp), Alignment.Center) { if (place == 1 && s > 0) Ico("crown", 20.dp, p.amber, w = 2.1f) else T("$place", 15, 700, p.ink3, lines = 1) }
                    Avatar(pl.name, pl.hue, 40.dp)
                    Column(Modifier.weight(1f)) { T(if (pl.uid == u) "You" else pl.name, 16, 650, lines = 1)
                        val td = if (single) pl.today.getOrNull(0) ?: 0f else 0f
                        T(if (single) "${c.metrics[0].show(pl.v.getOrElse(0) { 0f })} ${c.metrics[0].u}" + (if (c.mode == 2) " of ${c.metrics[0].show(c.target(pl, 0))}" else "") + (if (td > 0 && pl.day == now && !c.over(now)) " \u00b7 +${c.metrics[0].show(td)} today" else "") else if (c.mode == 0 && place == 1 && s > 0) "In the lead" else "${Math.round(s * 100)}%" + if (c.mode == 0) " of the leader's" else " of the target", 13, 450, p.ink2, lines = 1) }
                    if (c.mode != 0 && c.metrics.indices.all { pl.hit.getOrElse(it) { 0 } > 0 }) Ico("flag", 18.dp, p.goodText, w = 2.2f) }
                Spacer(Modifier.padding(start = 34.dp, top = 8.dp).fillMaxWidth().height(6.dp).drawBehind { drawRoundRect(p.sunk, cornerRadius = CornerRadius(size.height / 2)); if (k > .003f) drawRoundRect(Color(if (p.dark) look.fill else look.text), size = Size((size.width * k).coerceAtLeast(size.height), size.height), cornerRadius = CornerRadius(size.height / 2)) })
            } }
        c.waiting.forEach { id -> Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Spacer(Modifier.width(22.dp)); Avatar(c.nameOf[id] ?: "?", if (id == u) Hub.hue else 0, 40.dp); Column(Modifier.weight(1f)) { T(if (id == u) "You" else c.nameOf[id] ?: "A friend", 16, 600, p.ink2, lines = 1); T(if (id == u) "Not in yet: answer above" else "Invited, not in yet", 13, 400, p.ink3) } } } } }

@Composable
private fun MetricCard(c: Comp, i: Int, m: Metric) { val p = pal; val u = Sync.user?.uid; val rows = remember(c) { c.players.sortedByDescending { it.v.getOrElse(i) { 0f } } }; val top = rows.maxOfOrNull { it.v.getOrElse(i) { 0f } }?.coerceAtLeast(.0001f) ?: 1f
    Card { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Ico(m.g.icon, 20.dp, p.ink2); T(m.title, 17, 650, m = Modifier.weight(1f), lines = 1); if (c.mode == 1) T("to ${m.show(m.target)} ${m.u}", 13, 600, p.ink2) }
        rows.forEach { pl -> val v = pl.v.getOrElse(i) { 0f }; val t = if (c.mode == 0) top else c.target(pl, i)
            Column(Modifier.padding(top = 12.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T(if (pl.uid == u) "You" else pl.name, 14, 600, m = Modifier.weight(1f), lines = 1); T("${m.show(v)}${if (c.mode != 0) " / ${m.show(t)}" else ""} ${m.u}", 14, 650, lines = 1) }
                Meter(if (t > 0) v / t else 0f, Color(Tint.look(pl.hue, p.dark).let { if (p.dark) it.fill else it.text }), Modifier.padding(top = 6.dp), h = 6.dp) } } } }

@Composable
private fun Actions(c: Comp) { val p = pal; val close = LocalClose.current; val u = Sync.user?.uid; val now = Hub.now; var sure by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    fun run(f: suspend () -> String?, ok: String, shut: Boolean = false) { if (busy) return; busy = true; AppScope.launch { val r = f(); busy = false; sure = ""; Say.it(r ?: ok); if (r == null && shut) close() } }
    @Composable fun line(key: String, label: String, again: String, warn: Boolean = false, act: () -> Unit) = Row(Modifier.fillMaxWidth().tap(label) { if (sure == key || again.isEmpty()) act() else sure = key }.padding(vertical = 12.dp), Arrangement.Center) { T(if (sure == key) again else label, 15, 600, if (warn && sure == key) p.warnText else p.ink2) }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (c.owner == u && !c.over(now)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { SoftBtn("A week more", Modifier.weight(1f), "plus") { run({ Comps.ends(c, (c.end + 7).coerceAtMost(c.start + 399)) }, "A week longer") }
                SoftBtn("Finish today", Modifier.weight(1f), "flag") { run({ Comps.ends(c, maxOf(c.start, now)) }, "It ends tonight") } }
            line("del", "Delete for everyone", "Tap again: it goes for everyone", true) { run({ Comps.delete(c) }, "Deleted", true) } }
        else if (c.owner == u) line("del", "Delete for everyone", "Tap again: it goes for everyone", true) { run({ Comps.delete(c) }, "Deleted", true) }
        else if (c.player(u) != null && !c.over(now)) line("leave", "Leave this competition", "Tap again: your totals leave with you", true) { run({ Comps.leave(c) }, "You left", true) }
        if (c.over(now)) line("hide", "Remove from my list", "") { Comps.hide(c); close() }
    } }
