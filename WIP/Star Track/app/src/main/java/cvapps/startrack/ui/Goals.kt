@file:OptIn(ExperimentalLayoutApi::class)

package cvapps.startrack.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.startrack.Remind
import cvapps.startrack.data.Comp
import cvapps.startrack.data.Comps
import cvapps.startrack.data.Friends
import cvapps.startrack.data.Game
import cvapps.startrack.data.Habit
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Score
import cvapps.startrack.data.Steps
import cvapps.startrack.data.Sync
import cvapps.startrack.data.Tint
import cvapps.startrack.data.date

/** The names of the levels, the same ranks a fleet has. */
fun levelName(l: Int) = when { l < 5 -> "Cadet"; l < 10 -> "Ensign"; l < 15 -> "Lieutenant"; l < 25 -> "Commander"; l < 40 -> "Captain"; l < 60 -> "Commodore"; else -> "Admiral" }

// ── the tab ───────────────────────────────────────────────────────────────────────────────────────────
@Composable
fun Goals() {
    val p = pal; val d = Hub.day; val g = Hub.game()
    LazyColumn(Modifier.fillMaxSize(), tabList(Tab.Goals), pagePad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("title") { Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T("Goals", 28, 750, m = Modifier.weight(1f), lines = 1); if (d != Hub.now) SoftBtn("Today") { Hub.day = Hub.now }; IcoBtn("medal", "Badges") { Nav.open(Page.Badges) } } }
        item("week") { WeekStrip() }
        item("level") { LevelCard(g, d, Modifier.padding(horizontal = 16.dp).reveal("level", 0)) }
        item("gym") { GymCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth().reveal("gym", 1)) }
        item("plan") { PlanCard(d, Modifier.padding(horizontal = 16.dp).reveal("plan", 1)) }
        item("quests") { QuestsCard(g, d, Modifier.padding(horizontal = 16.dp).reveal("quests", 2)) }
        if (Hub.habits.any { it.steps }) item("steps") { StepsCard(d, Modifier.padding(horizontal = 16.dp).reveal("steps", 3)) }
        item("comps") { CompsCard(Modifier.padding(horizontal = 16.dp).reveal("comps", 4)) }
        item("badges") { BadgesCard(g, Modifier.padding(horizontal = 16.dp).reveal("badges", 5)) }
    }
}

/** Home's way into the Goals tab: level, today's plan and quests, and any challenge waiting. */
@Composable
fun GoalsCard(m: Modifier) { val p = pal; val g = Hub.game(); val now = Hub.now; val day = g.days[now]; val plan = Hub.planned(now); val done = plan.count { it.done(Hub.value(now, it)) }; val q = day?.done?.count { it } ?: 0; val inv = Comps.invites()
    Card(m, PaddingValues(16.dp), onClick = { Nav.go(Tab.Goals) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Ring(g.into.toFloat() / g.span.coerceAtLeast(1), 46.dp, p.accent, thick = 4.dp) { T("${g.level}", 16, 800, lines = 1) }
        Column(Modifier.weight(1f)) { T(if (inv.isNotEmpty()) "${inv[0].nameOf[inv[0].owner] ?: "A friend"} challenged you" else "Level ${g.level} \u00b7 ${levelName(g.level)}", 16, 600, lines = 1)
            T(listOfNotNull(if (plan.isNotEmpty()) "Plan $done of ${plan.size}" else "Plan your day", "quests $q of 3", if (g.shields > 0) "${g.shields} ${if (g.shields == 1) "shield" else "shields"}" else null).joinToString(" \u00b7 "), 13, 400, p.ink2, lines = 1) }
        if (inv.isNotEmpty()) Box(Modifier.size(22.dp).background(p.accent, CircleShape), Alignment.Center) { T("${inv.size}", 12, 750, p.accentInk, lines = 1) } else Ico("next", 18.dp, p.ink3) } } }

@Composable
private fun Pill(icon: String, text: String, c: Color, m: Modifier = Modifier) = Row(m.clip(CircleShape).background(pal.sunk).padding(horizontal = 10.dp).height(30.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Ico(icon, 15.dp, c, w = 2.2f); T(text, 13, 650, lines = 1) }

@Composable
private fun LevelCard(g: Game.Status, d: Int, m: Modifier) { val p = pal; val xp = g.days[d]?.xp ?: 0
    Card(m, onClick = { Nav.open(Page.Badges) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Ring(g.into.toFloat() / g.span.coerceAtLeast(1), 82.dp, p.accent, thick = 7.dp) { Column(horizontalAlignment = Alignment.CenterHorizontally) { T("LEVEL", 10, 700, p.ink2, track = .08f, lines = 1); T("${g.level}", 30, 800, lh = 1f, lines = 1) } }
            Column(Modifier.weight(1f)) { T(levelName(g.level), 20, 700, lines = 1); T("${f0(rolling((g.span - g.into).toFloat()))} XP to level ${g.level + 1}", 13, 450, p.ink2, lines = 1)
                FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("flame", when (g.streak) { 0 -> "No streak yet"; 1 -> "1 day"; else -> "${g.streak} days" }, p.warn); if (g.shields > 0) Pill("shield", "${g.shields}", p.water); Pill("bolt", "+$xp XP", p.accentText) } }
        }
        if (g.atRisk && d == Hub.now) Row(Modifier.padding(top = 14.dp).fillMaxWidth().clip(R16).background(p.warn.copy(alpha = .14f)).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico("flame", 20.dp, p.warnText, w = 2.2f)
            T(if (g.shields > 0) "Your ${g.streak}-day streak is safe tonight: a shield covers one missed day. Logging keeps the shield." else "Your ${g.streak}-day streak ends at midnight. Log one thing to keep it.", 13, 550, m = Modifier.weight(1f)) }
        else if (g.streak in 1..6 && d == Hub.now) T("Log ${7 - g.streak} more ${if (7 - g.streak == 1) "day" else "days"} in a row to earn a streak shield. It saves the streak on a day you forget.", 12, 450, p.ink3, Modifier.padding(top = 12.dp))
    } }

// ── the day's plan ────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun PlanCard(d: Int, m: Modifier) { val p = pal; val list = Hub.planned(d); val done = list.count { it.done(Hub.value(d, it)) }; val a = rememberAnchor(); var edit by remember { mutableStateOf(false) }
    Card(m.animateContentSize(snappy()), PaddingValues(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 10.dp)) {
        Title(if (d == Hub.now) "Today's plan" else "Plan for ${dayIn(d)}") { if (list.isNotEmpty()) T("$done of ${list.size}", 13, 600, if (done == list.size) p.goodText else p.ink2, Modifier.padding(end = 10.dp)); Box(Modifier.anchor(a)) { IcoBtn("plus", "Add a goal", size = 38.dp, fill = p.accent, ink = p.accentInk) { Nav.open(Page.Habit(null), a.rect, 19.dp, p.accent) } } }
        if (Hub.habits.isEmpty()) { T("Plan the things you want to do each day, besides eating well. Tick them off as you go: each one is worth 10 XP.", 14, 400, p.ink2, Modifier.padding(top = 6.dp, end = 6.dp))
            FlowRow(Modifier.padding(top = 12.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Habit.IDEAS.take(5).forEach { h -> IdeaChip(h) { Hub.put(h); Say.it("${h.name} is on your plan") } }; IdeaChip(Habit("", "Your own", "plus", "", 1f)) { Nav.open(Page.Habit(null)) } } }
        else if (list.isEmpty()) T("Nothing planned for ${dayIn(d)}.", 14, 400, p.ink2, Modifier.padding(top = 6.dp, bottom = 6.dp))
        if (list.isNotEmpty()) Spacer(Modifier.height(4.dp))
        list.forEach { h -> androidx.compose.runtime.key(h.id) { HabitRow(h, d, edit) } }
        val off = Hub.habits.filter { h -> list.none { it.id == h.id } }
        if (off.isNotEmpty() && Hub.habits.isNotEmpty()) T("Not on ${if (d == Hub.now) "today" else "this day"}: " + off.joinToString(", ") { it.name }, 12, 450, p.ink3, Modifier.padding(top = 4.dp, end = 6.dp), lines = 2)
        if (Hub.habits.isNotEmpty()) Row(Modifier.fillMaxWidth().tap { edit = !edit }.padding(top = 10.dp, bottom = 4.dp), Arrangement.Center) { T(if (edit) "Done" else "Change the plan", 14, 600, p.ink2) }
    } }

@Composable
private fun IdeaChip(h: Habit, onClick: () -> Unit) = Row(Modifier.tap(h.name, onClick = onClick).clip(CircleShape).background(pal.sunk).height(40.dp).padding(start = 12.dp, end = 16.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Ico(h.icon, 18.dp, pal.ink2); T(h.name, 14, 550, lines = 1) }

/** One goal. Ticking it fills the ring and pops a check; an amount fills the ring as it grows. */
@Composable
private fun HabitRow(h: Habit, d: Int, edit: Boolean) { val p = pal; val v = Hub.value(d, h); val ok = h.done(v); val buzz = rememberBuzz(); val a = rememberAnchor()
    val k by animateFloatAsState(if (ok) 1f else 0f, bouncy(), label = "done"); val part by animateFloatAsState(if (LocalActive.current.value) (v / h.goal).coerceIn(0f, 1f) else 0f, tween(650, easing = EaseOdo), label = "part")
    fun tick() { val was = ok; Hub.bump(d, h); if (!was && (h.check || h.done(v + h.step))) buzz.confirm() else buzz.tick() }
    Row(Modifier.fillMaxWidth().anchor(a).tap(h.name, onLong = { Nav.open(Page.Habit(h), a.rect) }) { if (edit) Nav.open(Page.Habit(h), a.rect) else if (h.check) tick() else Nav.open(Page.Tally(h, d), a.rect) }.padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).drawBehind { val w = 3.5.dp.toPx(); val r = size.minDimension / 2 - w / 2
            drawCircle(p.sunk, r, style = Stroke(w)); if (part > .005f) drawArc(p.accent, -90f, 360f * part, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
            if (k > .01f) drawCircle(p.accent, (r - w) * k.coerceAtMost(1.15f)) }, Alignment.Center) { Ico(if (ok) "check" else h.icon, 22.dp, if (ok) p.accentInk else p.ink2, Modifier.graphicsLayer { val s = if (ok) .6f + .4f * k else 1f; scaleX = s; scaleY = s }, w = if (ok) 2.6f else 1.9f) }
        Column(Modifier.weight(1f)) { T(h.name, 16, 600, if (ok) p.ink2 else p.ink, lines = 1)
            T(if (h.check) (if (ok) "Done" else h.often) else "${Habit.amount(v)} of ${Habit.amount(h.goal)} ${h.unit}" + (if (h.steps && Hub.autoSteps) " \u00b7 counted" else ""), 13, 400, if (ok) p.goodText else p.ink2, lines = 1) }
        if (edit) { IcoBtn("down", "Move down", size = 36.dp, fill = p.sunk, ink = p.ink2) { Hub.move(h, 1) }; IcoBtn("edit", "Change ${h.name}", size = 36.dp, fill = p.sunk, ink = p.ink2) { Nav.open(Page.Habit(h), a.rect) } }
        else if (!h.check && !ok) IcoBtn("plus", "Add ${Habit.amount(h.step)} ${h.unit}", size = 38.dp, fill = p.sunk) { tick() }
        else if (h.at >= 0) Ico("bell", 16.dp, p.ink3, Modifier.padding(end = 10.dp))
    } }

/** How far a goal got: type it in, or add a usual step. */
@Composable
fun TallySheet(h: Habit, d: Int) { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); var v by remember { mutableStateOf(Habit.amount(Hub.value(d, h)).replace(",", "").takeIf { it != "0" } ?: "") }
    fun save() { val x = v.toFloatOrNull() ?: 0f; val was = h.done(Hub.value(d, h)); Hub.set(d, h.id, x); if (!was && h.done(x)) buzz.confirm(); close() }
    Sheet(h.name, "${dayName(d)} \u00b7 goal ${Habit.amount(h.goal)} ${h.unit}") {
        Field(v, { v = it }, "0", Modifier.fillMaxWidth(), number = true, icon = h.icon, unit = h.unit, onDone = { save() })
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { listOf(1f, 2f, 5f).map { it * h.step }.forEach { s -> SoftBtn("+${Habit.amount(s)}", Modifier.weight(1f)) { buzz.tick(); v = Habit.amount((v.toFloatOrNull() ?: 0f) + s).replace(",", "") } } }
        if (h.steps) StepsSwitch(Modifier.padding(top = 16.dp))
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) { SoftBtn("Change goal", Modifier.weight(.8f), tall = true) { close(); Nav.open(Page.Habit(h)) }; Btn("Save", Modifier.weight(1f)) { save() } }
    } }

// ── adding and changing goals ─────────────────────────────────────────────────────────────────────────
@Composable
fun HabitSheet(h0: Habit?) { val p = pal; val ctx = LocalContext.current; val close = LocalClose.current; val buzz = rememberBuzz()
    var base by remember { mutableStateOf(h0) }; var name by remember { mutableStateOf(h0?.name ?: "") }; var icon by remember { mutableStateOf(h0?.icon ?: "target") }; var amount by remember { mutableStateOf(h0 != null && !h0.check) }
    var target by remember { mutableStateOf(h0?.takeIf { !it.check }?.let { Habit.amount(it.target).replace(",", "") } ?: "") }; var unit by remember { mutableStateOf(h0?.unit ?: "min") }; var days by remember { mutableIntStateOf(h0?.days ?: 127) }
    var at by remember { mutableIntStateOf(h0?.at ?: -1) }; var sure by remember { mutableStateOf(false) }
    fun pick(i: Habit) { base = i; name = i.name; icon = i.icon; amount = !i.check; target = if (i.check) "" else Habit.amount(i.target).replace(",", ""); unit = i.unit.ifEmpty { "min" }; buzz.tick() }
    val ok = name.isNotBlank() && (!amount || (target.toFloatOrNull() ?: 0f) > 0f) && days != 0
    fun save() { if (!ok) return; val b = base; val h = Habit(if (h0 != null) h0.id else if (b?.steps == true) Habit.STEPS else "", name.trim().take(40), icon, if (amount) unit.trim().take(12).ifEmpty { "times" } else "", if (amount) target.toFloat() else 1f, days, at); Hub.put(h); buzz.confirm(); Say.it(if (h0 == null) "${h.name} is on your plan" else "Saved"); close() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (!it) Say.it("Notifications are off for Star Track in your phone's settings") }
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet(if (h0 == null) "Add to your plan" else "Change goal", if (h0 == null) "Something to do on the days you pick" else null) {
        if (h0 == null) { T("Ideas", 15, 650, m = Modifier.padding(bottom = 8.dp)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Habit.IDEAS.filter { i -> Hub.habits.none { it.name.equals(i.name, true) || i.steps && it.steps } }.forEach { i -> IdeaChip(i) { pick(i) } } }
            T("Or make your own", 15, 650, m = Modifier.padding(top = 18.dp, bottom = 8.dp)) }
        Field(name, { name = it }, "Go to the gym, read, call home\u2026", Modifier.fillMaxWidth(), icon = icon)
        LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(Habit.ICONS) { i -> val on = i == icon; Box(Modifier.size(42.dp).tap(i, deep = true) { icon = i; buzz.tick() }.clip(CircleShape).background(if (on) p.ink else p.sunk), Alignment.Center) { Ico(i, 20.dp, if (on) p.bg else p.ink2) } } }
        Seg(listOf("Just do it", "An amount"), if (amount) 1 else 0, Modifier.padding(top = 16.dp)) { amount = it == 1 }
        if (amount) { Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Field(target, { target = it }, "How much", Modifier.weight(1f), number = true); Field(unit, { unit = it }, "unit", Modifier.width(120.dp)) }
            LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(Habit.UNITS) { u -> Chip(u, unit == u) { unit = u } } }
            T("A day. Tap + on the plan to add to it, or type the number in.", 12, 450, p.ink3, Modifier.padding(top = 6.dp)) }
        T("On these days", 15, 650, m = Modifier.padding(top = 18.dp, bottom = 8.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { "MTWTFSS".forEachIndexed { i, c -> val on = days and (1 shl i) != 0; Box(Modifier.size(40.dp).tap("MTWTFSS"[i].toString(), deep = true) { days = days xor (1 shl i); buzz.tick() }.clip(CircleShape).background(if (on) p.ink else p.sunk), Alignment.Center) { T(c.toString(), 14, 700, if (on) p.bg else p.ink2) } } }
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp)) { listOf("Every day" to 127, "Weekdays" to 31, "Weekends" to 96).forEach { (l, v) -> Chip(l, days == v) { days = v } } }
        Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Remind me", 15, 650); T(if (at >= 0) "At ${clock(at)}, if it is not done yet" else "Off", 13, 400, p.ink2) }
            Switch(at >= 0) { on -> at = if (on) 18 * 60 else -1; if (on && Build.VERSION.SDK_INT >= 33 && !Remind.allowed(ctx)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) } }
        if (at >= 0) Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.Center, Alignment.CenterVertically) { Wheel(24, at / 60, { val x = (it + 11) % 12 + 1; "$x ${if (it < 12) "am" else "pm"}" }, Modifier.width(140.dp)) { at = it * 60 + at % 60 }; T(":", 28, 700, p.ink3); Wheel(12, (at % 60) / 5, { "%02d".format(it * 5) }, Modifier.width(100.dp)) { at = at / 60 * 60 + it * 5 } }
        Btn(if (h0 == null) "Add to plan" else "Save", Modifier.fillMaxWidth().padding(top = 20.dp), enabled = ok) { save() }
        if (h0 != null) Row(Modifier.fillMaxWidth().tap { if (!sure) sure = true else { Hub.remove(h0); buzz.reject(); Say.it("${h0.name} removed from the plan", "Undo") { Hub.put(h0) }; close() } }.padding(vertical = 14.dp), Arrangement.Center) { T(if (sure) "Tap again to remove it. Past days keep their ticks." else "Remove from plan", 14, 600, if (sure) p.warnText else p.ink2) }
    } } }

// ── quests ────────────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun QuestsCard(g: Game.Status, d: Int, m: Modifier) { val p = pal; val day = g.days[d]
    Card(m) { val n = day?.done?.count { it } ?: 0
        Title(if (d == Hub.now) "Today's quests" else "Quests") { T(if (day == null || day.quests.isEmpty()) "" else "$n of 3", 13, 600, if (n == 3) p.goodText else p.ink2) }
        if (day == null || day.quests.isEmpty()) T(if (day?.shield == true) "A streak shield covered this day." else "Nothing was logged on this day.", 14, 400, p.ink2, Modifier.padding(top = 8.dp))
        else { T("Three new ones every day. ${Game.QUEST_XP} XP each.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 6.dp))
            day.quests.forEachIndexed { i, q -> QuestRow(Game.QUESTS[q], day.done[i], day.parts[i], d) }
            val all = n == 3; val k by animateFloatAsState(if (all) 1f else 0f, bouncy(), label = "chest")
            Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(R16).background(if (all) p.accentSoft else p.sunk).padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Ico("gift", 24.dp, if (all) p.accentText else p.ink3, Modifier.graphicsLayer { rotationZ = -12f * k * (1 - k) * 4; val s = 1f + .15f * k * (1 - k) * 4; scaleX = s; scaleY = s })
                T(if (all) "Daily chest opened: +${Game.CHEST_XP} XP" else "Finish all three to open the daily chest", 14, 600, if (all) p.ink else p.ink2, Modifier.weight(1f)) } } } }

@Composable
private fun QuestRow(q: Game.Quest, ok: Boolean, part: Float, d: Int) { val p = pal; val buzz = rememberBuzz(); val k by animateFloatAsState(if (ok) 1f else 0f, bouncy(), label = "quest"); val was = remember(d) { booleanArrayOf(ok) }
    LaunchedEffect(ok) { if (ok && !was[0]) buzz.confirm(); was[0] = ok }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).drawBehind { drawCircle(p.sunk); if (k > .01f) drawCircle(p.accent, size.minDimension / 2 * k.coerceAtMost(1.1f)) }, Alignment.Center) { Ico(if (ok) "check" else q.icon, 19.dp, if (ok) p.accentInk else p.ink2, w = if (ok) 2.6f else 1.9f) }
        Column(Modifier.weight(1f)) { T(q.title, 15, 600, if (ok) p.ink2 else p.ink, lines = 1); if (!ok) Meter(part, p.accent, Modifier.padding(top = 6.dp), h = 5.dp) }
        T("+${Game.QUEST_XP}", 14, 700, if (ok) p.goodText else p.ink3, lines = 1)
    } }

// ── steps ─────────────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun StepsCard(d: Int, m: Modifier) { val p = pal; val h = Hub.habits.firstOrNull { it.steps } ?: return; val n = Hub.steps(d)
    val week = remember(Hub.goals, d) { (d - 6..d).map { Hub.steps(it).toFloat() } }; val labels = remember(d) { (d - 6..d).map { "MTWTFSS"[it.date().dayOfWeek.value - 1].toString() } }
    Card(m, onClick = { Nav.open(Page.Tally(h, d)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Ico("steps", 18.dp, p.accentText, w = 2.1f); T("Steps", 15, 600) }
            Amount(f0(rolling(n.toFloat())), "/ ${Habit.amount(h.target)}", 30, 750, m = Modifier.padding(top = 4.dp)); T(if (n >= h.target) "Goal reached" else "${f0(h.target - n)} to go \u00b7 about ${f1((h.target - n) * .00075f)} km", 13, 450, if (n >= h.target) p.goodText else p.ink2) }
            Ring(n / h.target, 64.dp, p.accent, thick = 6.dp) { Ico("steps", 24.dp, p.ink2) } }
        // An empty week is a big blank chart: show it once there is something in it.
        if (week.any { it > 0 }) Bars(week, labels, h.target, p.accent, false, null, Modifier.padding(top = 14.dp)) { }
        StepsSwitch(Modifier.padding(top = 12.dp))
    } }

/** Lets the phone count steps. Asks for the activity permission first on Android 10 and newer. */
@Composable
private fun StepsSwitch(m: Modifier) { val p = pal; val ctx = LocalContext.current; val has = remember { Steps.has(ctx) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) { Hub.autoSteps(true); Say.it("Counting from now. Steps before this are not known.") } else Say.it("Star Track needs the activity permission to count steps") }
    if (!has) { T("This phone has no step sensor. Type your steps in instead.", 13, 400, p.ink3, m); return }
    Row(m.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Count my steps", 15, 600); T(if (Hub.autoSteps) "With this phone's step sensor. Typed-in steps still count." else "Uses the phone's own step sensor. Nothing else is read.", 12, 400, p.ink2) }
        Switch(Hub.autoSteps) { on -> if (!on) Hub.autoSteps(false) else if (Steps.allowed(ctx)) { Hub.autoSteps(true); Say.it("Counting from now") } else if (Build.VERSION.SDK_INT >= 29) ask.launch(Manifest.permission.ACTIVITY_RECOGNITION) } } }

// ── competitions on the Goals tab ─────────────────────────────────────────────────────────────────────
@Composable
private fun CompsCard(m: Modifier) { val p = pal; val u = Sync.user?.uid; val now = Hub.now; val a = rememberAnchor()
    val list = Comps.all.filter { it.id !in Comps.hidden && (u == null || u in it.people) && now <= it.end + 14 }.sortedWith(compareBy<Comp> { if (u != null && it.player(u) == null) 0 else if (it.over(now)) 3 else if (it.soon(now)) 2 else 1 }.thenBy { it.end })
    Card(m.anchor(a), PaddingValues(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 12.dp)) {
        Title("Competitions") { if (Friends.on && u != null && !Comps.refused) Btn("New", icon = "plus", tall = false) { Nav.open(Page.NewComp(), a.rect) } }
        when {
            u == null || !Friends.on -> { T("Race your friends to a step count, a water goal or one of your own goals, for a week, a month, a year or any number of days.", 14, 400, p.ink2, Modifier.padding(top = 6.dp, bottom = 12.dp)); SoftBtn(if (u == null) "Sign in to start" else "Turn on friends first", Modifier.fillMaxWidth(), "people", tall = true) { Nav.open(Page.Friends) } }
            Comps.refused -> T("The cloud refused. Its rules are older than this version of Star Track: see SETUP.md.", 14, 500, p.warnText, Modifier.padding(top = 6.dp, bottom = 6.dp))
            list.isEmpty() -> T(if (Friends.mates.isEmpty()) "Add a friend first, then challenge them here." else "No competitions yet. Try a step week with ${Friends.mates.first().name}.", 14, 400, p.ink2, Modifier.padding(top = 6.dp, bottom = 6.dp))
            else -> { Spacer(Modifier.height(4.dp)); list.forEach { c -> androidx.compose.runtime.key(c.id) { CompRow(c) } } }
        } } }

/** One competition in a list: who is in it, where you stand, how long is left. */
@Composable
fun CompRow(c: Comp, m: Modifier = Modifier) { val p = pal; val u = Sync.user?.uid; val now = Hub.now; val me = c.player(u); val t = remember(c) { Score.table(c) }; val a = rememberAnchor()
    Row(m.fillMaxWidth().anchor(a).tap(c.name) { Nav.open(Page.Comp(c.id), a.rect) }.padding(vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.width((40 + 18 * (minOf(c.people.size, 3) - 1)).dp)) { c.people.take(3).forEachIndexed { i, id -> val pl = c.player(id); Box(Modifier.zIndex(3f - i).offset(x = (18 * i).dp).size(40.dp).background(p.card, CircleShape), Alignment.Center) { Avatar(pl?.name ?: c.nameOf[id] ?: "?", pl?.hue ?: 0, 35.dp, Modifier.graphicsLayer { alpha = if (pl == null) .45f else 1f }) } } }
        Column(Modifier.weight(1f)) { T(c.name, 16, 600, lines = 1)
            val line = when { me == null -> "${c.nameOf[c.owner] ?: "A friend"} invited you"; c.over(now) -> t.firstOrNull()?.let { if (it.uid == u) "Finished \u00b7 you won" else "Finished \u00b7 ${it.name} won" } ?: "Finished"
                c.soon(now) -> "Starts ${if (c.start - now == 1) "tomorrow" else "in ${c.start - now} days"}"; else -> { val left = c.end - now + 1; val place = Score.place(c, me); "${if (left == 1) "Last day" else "$left days left"} \u00b7 ${place.th()} of ${c.players.size}" } }
            T(line, 13, 450, if (me == null) p.accentText else p.ink2, lines = 1) }
        if (me == null) Box(Modifier.size(10.dp).background(p.accent, CircleShape)) else if (c.over(now) && t.firstOrNull()?.uid == u && c.players.size > 1) Ico("trophy", 20.dp, p.amber, w = 2.1f) else Ico("next", 16.dp, p.ink3)
    } }
fun Int.th() = "$this" + if (this % 100 in 11..13) "th" else when (this % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }

/** In Trends: how much of the plan got done, day by day, and for each goal. */
@Composable
fun PlanTrend(days: Int, m: Modifier) { val p = pal; val now = Hub.now; if (Hub.habits.isEmpty()) return
    val per = remember(Hub.goals, Hub.habits, days, now) { (now - days + 1..now).map { d -> val pl = Hub.planned(d); if (pl.isEmpty()) -1f else pl.count { it.done(Hub.value(d, it)) } * 100f / pl.size } }
    val bars = remember(per) { if (days <= 30) per.map { it.coerceAtLeast(0f) } else per.chunked(7).map { w -> w.filter { it >= 0 }.let { if (it.isEmpty()) 0f else it.average().toFloat() } } }
    val each = remember(Hub.goals, Hub.habits, days, now) { Hub.habits.map { h -> val on = (now - days + 1..now).filter { d -> h.on(d) && h.made <= d }; Triple(h, on.count { h.done(Hub.value(it, h)) }, on.size) } }
    val avg = per.filter { it >= 0 }.let { if (it.isEmpty()) 0f else it.average().toFloat() }
    Card(m) { Title("Plan done") { T("${Math.round(avg)}% on average", 13, 600, p.ink2) }; Spacer(Modifier.height(14.dp))
        Bars(bars, bars.map { "" }, 100f, p.accent, false, null) { }
        each.forEach { (h, done, of) -> Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico(h.icon, 18.dp, p.ink2); T(h.name, 14, 550, m = Modifier.weight(1f), lines = 1); T(if (of == 0) "not planned" else "$done of $of days", 13, 600, p.ink2, lines = 1) } } } }

// ── badges ────────────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun BadgesCard(g: Game.Status, m: Modifier) { val p = pal; val next = remember(g) { g.badges.filter { !it.got }.sortedByDescending { it.part }.take(3) }; val got = g.badges.filter { it.got }
    Card(m, onClick = { Nav.open(Page.Badges) }) {
        Title("Badges") { T("${got.size} of ${g.badges.size}", 13, 600, p.ink2); Ico("next", 16.dp, p.ink3, Modifier.padding(start = 4.dp)) }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) { (got.takeLast(1) + next).take(4).forEach { b -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Medal(b, 54.dp); T(b.title, 12, 600, m = Modifier.padding(top = 6.dp), align = TextAlign.Center, lines = 2) } } } } }

/** A badge: coloured once earned; until then grey, with a ring that fills as you get closer. */
@Composable
fun Medal(b: Game.Badge, size: Dp, m: Modifier = Modifier) { val p = pal; val part by animateFloatAsState(if (LocalActive.current.value) b.part else 0f, tween(800, easing = EaseOdo), label = "badge")
    Box(m.size(size).drawBehind { val w = 3.dp.toPx(); val r = this.size.minDimension / 2
        if (b.got) { drawCircle(p.accent, r); drawCircle(p.accentInk.copy(alpha = .12f), r - w * 1.6f, style = Stroke(w * .6f)) }
        else { drawCircle(p.sunk, r); if (part > .01f) drawArc(p.accent, -90f, 360f * part, false, Offset(w / 2, w / 2), Size(this.size.width - w, this.size.height - w), style = Stroke(w, cap = StrokeCap.Round)) } }, Alignment.Center) {
        Ico(if (b.got) b.icon else b.icon, size * .44f, if (b.got) p.accentInk else p.ink3, w = 2f) } }

@Composable
fun BadgesSheet() { val p = pal; val g = Hub.game()
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet("Badges", "${g.badgesGot} of ${g.badges.size} earned \u00b7 level ${g.level}, ${f0(g.xp.toFloat())} XP") {
        Row(Modifier.fillMaxWidth().clip(R24).background(p.sunk).padding(16.dp), Arrangement.SpaceBetween) { @Composable fun n(v: String, l: String) = Column { T(v, 24, 750, lh = 1.1f); T(l, 12, 450, p.ink2) }
            n("${g.best}", "best streak"); n("${g.quests}", "quests done"); n("${g.perfect}", "three-star days") }
        Spacer(Modifier.height(16.dp))
        g.badges.chunked(3).forEach { r -> Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(10.dp)) { r.forEach { b -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Medal(b, 64.dp); T(b.title, 13, 650, if (b.got) p.ink else p.ink2, Modifier.padding(top = 8.dp), TextAlign.Center, 1); T(if (b.got) b.text else "${b.text} \u00b7 ${Math.round(b.part * 100)}%", 11, 400, p.ink3, align = TextAlign.Center, lines = 3) } }
            repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } }
        T("XP: 5 per food logged (up to 6), 15 per star, 10 for a weigh-in, 10 per activity (up to 2), 10 per plan goal done and 20 more for the whole plan, ${Game.QUEST_XP} per quest, ${Game.CHEST_XP} for the chest, and a streak bonus. Never for eating less.", 12, 400, p.ink3)
    } } }
