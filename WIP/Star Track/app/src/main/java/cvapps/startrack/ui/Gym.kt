package cvapps.startrack.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Active
import cvapps.startrack.data.Aim
import cvapps.startrack.data.Coach
import cvapps.startrack.data.Ex
import cvapps.startrack.data.Gear
import cvapps.startrack.data.Goal
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Item
import cvapps.startrack.data.Maker
import cvapps.startrack.data.Move
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Part
import cvapps.startrack.data.Routine
import cvapps.startrack.data.Session
import cvapps.startrack.data.Train
import cvapps.startrack.data.Workout
import cvapps.startrack.data.date
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import cvapps.startrack.data.SetDone
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.CornerRadius

private val WD = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
/** "today", "tomorrow", "Wednesday", and past a week "Wed 30 Dec". */
fun dayWord(d: Int) = when (d - Hub.now) { 0 -> "today"; 1 -> "tomorrow"; -1 -> "yesterday"; in -6..6 -> d.date().format(WD); else -> d.date().format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)) }
private fun String.cap() = replaceFirstChar { it.uppercase() }
/** "Push on Wednesday", "Push tomorrow". */
private fun Pair<Int, Int>.say(r: Routine) = r.sessions[second].name + " " + dayWord(first).let { if (it.startsWith("to")) it else "on $it" }
private fun Routine.tell(n: Int = 3) = ahead(Hub.now, Train.did(Hub.now), 35).take(n).joinToString(", ") { it.say(this) }
/** Changes the plan and offers the way back. */
private fun change(r: Routine, text: String) { val old = Train.plan; Train.set(r); Say.it(text, "Undo") { Train.set(old) } }
/** Starts a session and opens the player. A workout already going on is carried on with instead. */
fun startWorkout(s: Session) { if (Train.live == null) { if (s.items.isEmpty()) { Nav.open(Page.Day(s.id)); return }; Train.start(s) }; Nav.open(Page.Player()) }

@Composable
private fun Top(title: String, right: @Composable RowScope.() -> Unit = {}) { val close = LocalClose.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); T(title, 20, 700, m = Modifier.weight(1f), lines = 1); right() } }

/** An exercise in a list. */
@Composable
fun ExRow(e: Ex, sub: String, m: Modifier = Modifier, onClick: () -> Unit, right: @Composable RowScope.() -> Unit = {}) = Row(m.fillMaxWidth().tap(e.name, onClick = onClick).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Thumb(e); Column(Modifier.weight(1f)) { T(e.name, 15, 600, lines = 1); T(sub, 13, 400, pal.ink2, lines = 2) }; right() }

/** The round box that ticks a whole exercise off. [part] is how much of it is done already. */
@Composable
fun Tick(on: Boolean, label: String, part: Float = 0f, size: Dp = 44.dp, onClick: () -> Unit) { val p = pal; val buzz = rememberBuzz(); val k by animateFloatAsState(if (on) 1f else 0f, bouncy(), label = "tick")
    Box(Modifier.size(size).tap(label, deep = true) { if (on) buzz.tick() else buzz.confirm(); onClick() }.semantics { contentDescription = label }.drawBehind { val w = 2.dp.toPx(); val r = this.size.minDimension / 2 - 5.dp.toPx(); drawCircle(p.ink3, r, style = Stroke(w), alpha = .7f)
        if (part > 0f && !on) drawArc(p.accent, -90f, 360f * part, false, Offset(center.x - r, center.y - r), Size(r * 2, r * 2), style = Stroke(w * 1.6f, cap = StrokeCap.Round)); if (k > .01f) drawCircle(p.accent, (r + w / 2) * k) }, Alignment.Center) { Ico("check", size * .42f, if (on) p.accentInk else p.ink3, w = 2.6f) } }

/** What to do for an exercise today, and what is done of it: "3 × 10 at 12 kg". */
private fun today(i: Item, sets: List<SetDone>): String { val t = Train.target(i, sets); val e = i.e
    return if (sets.isNotEmpty()) Coach.short(e, sets) + (if (sets.size < i.sets) " \u00b7 ${sets.size} of ${i.sets} sets" else "") else e.say(i.sets, t.reps) + if (t.kg > 0) " at ${Coach.kg(t.kg)} kg" else "" }

/** The exercises of a workout as a list to tick off. */
@Composable
fun Checklist(items: List<Item>, sets: List<List<SetDone>>?, at: Int = -1, open: (Int) -> Unit, tick: (Int) -> Unit) = items.forEachIndexed { k, i -> val done = sets?.getOrNull(k) ?: emptyList(); val full = done.size >= i.sets; val sub = remember(i.ex, i.sets, i.reps, done, Hub.moves) { today(i, done) }
    ExRow(i.e, sub, if (k == at) pal.accentSoft.let { c -> Modifier.drawBehind { val o = 9.dp.toPx(); drawRoundRect(c, Offset(-o, 0f), Size(size.width + 2 * o, size.height), CornerRadius(16.dp.toPx())) } } else Modifier, { open(k) }) { Tick(full, if (full) "${i.e.name} is done" else "Tick off ${i.e.name}", done.size / i.sets.toFloat()) { tick(k) } } }

// ── on Home ───────────────────────────────────────────────────────────────────────────────────────────
/** Today's workout, big while there is something to do and one quiet line when there is not. */
@Composable
fun GymCard(m: Modifier) { val p = pal; val plan = Train.plan; val live = Train.live; val now = Hub.now; val s = Train.planned(now); val did = Train.on(now).firstOrNull(); val next = Train.ahead().firstOrNull { it.first > now }; val go = { if (Nav.tab != Tab.Train) Nav.go(Tab.Train) }
    val x = live?.session ?: s?.takeIf { did == null }
    if (x != null && plan != null || live != null) { x!!; val ex = (live?.item ?: x.items.firstOrNull())?.e
        Card(m, onClick = go) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(if (live != null) "Workout going on" else "Today's workout", 13, 600, p.accentText); T(x.name, 24, 750, lines = 1)
                T(if (live != null) "${live.done} of ${live.of} sets done" else "${x.items.size} exercises \u00b7 about ${x.mins(Train.aim())} min", 14, 400, p.ink2, lines = 1) }; if (ex != null) Thumb(ex, 72.dp) }
            if (live != null) Meter(live.done / live.of.coerceAtLeast(1).toFloat(), p.accent, Modifier.padding(top = 14.dp))
            Btn(if (live == null) "Start workout" else if (live.over) "Save workout" else "Continue", Modifier.fillMaxWidth().padding(top = 14.dp), if (live?.over == true) "check" else "play") { if (live?.over == true) Nav.open(Page.Player(true)) else startWorkout(x) } } }
    else Card(m, PaddingValues(16.dp), onClick = go) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).background(if (did != null) p.accent else p.sunk, CircleShape), Alignment.Center) { Ico(if (did != null) "check" else if (plan == null) "dumbbell" else "bed", 22.dp, if (did != null) p.accentInk else p.ink2, w = if (did != null) 2.6f else 1.9f) }
        val nx = if (plan != null && next != null) "Next: ${next.say(plan)}" else ""
        Column(Modifier.weight(1f)) { T(if (did != null) "${did.first.name} done" else if (plan == null) "Workouts" else "Rest day", 16, 650, lines = 1); T(if (plan == null && did == null) "A plan for each day, made for the equipment you have" else nx.ifEmpty { "${did?.first?.mins ?: 0} min" }, 13, 400, p.ink2, lines = 2) }
        if (plan == null && did == null) Btn("Set up", tall = false) { Nav.open(Page.GymSetup) } else Ico("next", 18.dp, p.ink3) } } }

// ── the tab ───────────────────────────────────────────────────────────────────────────────────────────
@Composable
fun Workouts() { val p = pal; val plan = Train.plan; val live = Train.live; val now = Hub.now; var d by remember(now) { mutableIntStateOf(now) }; val st = tabList(Tab.Train); val scope = rememberCoroutineScope(); val pad = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    LazyColumn(Modifier.fillMaxSize(), st, pagePad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("title") { Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T("Workouts", 28, 750, m = Modifier.weight(1f), lines = 1); if (d != now) SoftBtn("Today") { d = now }; if (plan != null) IcoBtn("edit", "Change plan") { Nav.open(Page.GymSetup) } } }
        if (plan != null) item("days") { DayStrip(plan, d) { d = it } }
        // A workout on a day that has no plan, or another one than planned, still needs its way back in.
        if (live != null && (d != now || Train.planned(now)?.id != live.session.id)) item("live") { GymCard(pad) }
        if (plan == null) item("intro") { Card(pad) { Row(Modifier.fillMaxWidth().height(150.dp)) { listOf("goblet", "pushup", "bridge").forEach { Figure(Moves.of(it)!!, Modifier.weight(1f)) } }
            T("A workout for each day", 24, 750, m = Modifier.padding(top = 10.dp)); T("Tick what you have at home or at the gym, even if that is nothing. Star Track fills every training day with exercises that suit it, and raises the weights as you get stronger.", 15, 400, p.ink2, Modifier.padding(top = 6.dp))
            listOf("swap" to "Skip a day and everything after it moves along", "check" to "Tick exercises off, or go set by set with a rest timer", "flame" to "Counts towards your XP and competitions").forEach { (i, t) -> Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico(i, 20.dp, p.accentText, w = 2.1f); T(t, 14, 550) } }
            Btn("Make my plan", Modifier.fillMaxWidth().padding(top = 20.dp)) { Nav.open(Page.GymSetup) } } }
        else { item("day") { DayCard(plan, d, pad) }; item("next") { NextCard(plan, pad) { d = it; scope.launch { st.animateScrollToItem(0) } } } }
        if (plan != null || Train.history().isNotEmpty()) item("progress") { ProgressCard(plan, pad) }
        item("more") { Card(pad, PaddingValues(horizontal = 18.dp, vertical = 4.dp)) { @Composable fun row(icon: String, t: String, v: String, on: Boolean, f: () -> Unit) = Row(Modifier.fillMaxWidth().tap(t, onClick = f).padding(vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico(icon, 20.dp, p.ink2); T(t, 15, 600, m = Modifier.weight(1f)); T(v, 15, 600, if (on) p.accentText else p.ink2); Ico("next", 16.dp, p.ink3) }
            row("run", "Log a walk, a run or a match", "", false) { Hub.day = now; Nav.open(Page.Moves) }
            if (plan != null) { Line(); row("bell", "Remind me on training days", if (Hub.trainUp.on) clock(Hub.trainUp.at) else "Off", Hub.trainUp.on) { Nav.open(Page.Clock("Workout reminder", "gym")) } } } }
    } }

/** A date that slides to its new value when the plan moves. */
@Composable
private fun Rolling(s: String, content: @Composable (String) -> Unit) = AnimatedContent(s, transitionSpec = { (slideInVertically(snappy()) { it } + fadeIn()) togetherWith (slideOutVertically(snappy()) { -it } + fadeOut()) }, label = "moved") { content(it) }

@Composable
private fun DayStrip(plan: Routine, d: Int, pick: (Int) -> Unit) { val p = pal; val now = Hub.now; val buzz = rememberBuzz(); val from = now - 7; val ahead = remember(plan, Hub.moves, now) { Train.ahead(28).toMap() }; val st = rememberLazyListState(6)
    LazyRow(Modifier.fillMaxWidth().padding(top = 4.dp), st, PaddingValues(horizontal = 12.dp)) { items(35, { from + it }) { i -> val x = from + i; val did = Train.on(x).firstOrNull(); val s = ahead[x]?.let { plan.sessions[it] }; val on = x == d; val off = x in plan.off && did == null
        Column(Modifier.width(62.dp).tap(x.date().toString(), deep = true) { buzz.tick(); pick(x) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(if (x == now) "Today" else x.date().dayOfWeek.name.take(3).lowercase().cap(), 12, 600, if (x == now) p.accentText else p.ink3, lines = 1)
            Box(Modifier.padding(vertical = 6.dp).size(46.dp).drawBehind { val w = 2.5.dp.toPx(); if (did != null) drawCircle(p.accent) else if (on) drawCircle(p.ink) else drawCircle(p.card); if (s != null && !on) drawCircle(p.accent, size.minDimension / 2 - w / 2, style = Stroke(w)); if (did != null && on) drawCircle(p.ink, size.minDimension / 2 - w / 2, style = Stroke(w)) }, Alignment.Center) {
                if (did != null) Ico("check", 20.dp, p.accentInk, w = 2.8f) else T("${x.date().dayOfMonth}", 16, if (s != null || on) 700 else 500, if (on) p.bg else if (s != null) p.ink else p.ink3) }
            Rolling(did?.first?.name ?: s?.name ?: if (off) "Skipped" else if (x >= now) "Rest" else "") { T(it, 11, if (s != null || did != null) 600 else 450, if (s != null || did != null) p.ink2 else p.ink3, lines = 1, align = TextAlign.Center) }
        } } } }

@Composable
private fun DayCard(plan: Routine, d: Int, m: Modifier) { val p = pal; val now = Hub.now; val done = Train.on(d); val s = Train.planned(d); val a = rememberAnchor(); val live = Train.live?.takeIf { d == now && it.session.id == s?.id }
    Column(m.animateContentSize(snappy()), Arrangement.spacedBy(12.dp)) {
        done.forEach { (mv, w) -> key(mv.id) { DoneCard(mv, w) } }
        if (s != null) Card(Modifier.fillMaxWidth()) { val x = live?.session ?: s; val ticks = live?.let { l -> x.items.indices.count { l.full(it) } } ?: 0
            Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(if (live != null) "Going on" else dayWord(d).cap(), 13, 600, p.accentText); T(x.name, 26, 750, lines = 2, lh = 1.2f)
                    T(if (live != null) "$ticks of ${x.items.size} exercises done" else "${x.items.size} exercises \u00b7 about ${x.mins(plan.aim)} min", 14, 400, p.ink2) }
                if (live == null) IcoBtn("edit", "Change ${s.name}", size = 40.dp, fill = p.sunk, ink = p.ink2) { Nav.open(Page.Day(s.id)) } }
            if (live != null) Meter(live.done / live.of.coerceAtLeast(1).toFloat(), p.accent, Modifier.padding(top = 12.dp))
            val miss = if (d == now && live == null) Train.missed() else null
            if (miss != null) Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(R16).background(p.sunk).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico("swap", 18.dp, p.ink2); T("${dayWord(miss).cap()} went by without a workout, so everything moved along by itself.", 13, 450, p.ink2, Modifier.weight(1f)) }
            Spacer(Modifier.height(8.dp)); val look = { k: Int -> Nav.open(Page.Exercise(x.items[k].ex)) }
            // Only today's can be ticked. Taking the only tick back leaves no half-started workout behind.
            if (d == now && (live != null || Train.live == null)) Checklist(x.items, live?.sets, open = look) { k -> Train.tick(x, k); if (Train.live?.done == 0) Train.drop() }
            else x.items.forEachIndexed { k, i -> ExRow(i.e, i.e.say(i.sets, i.reps), onClick = { look(k) }) }
            if (live != null) Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) { if (live.over) Btn("Save workout", Modifier.weight(1f), "check") { Nav.open(Page.Player(true)) } else { SoftBtn("Finish", Modifier.weight(.6f), "check", tall = true) { Nav.open(Page.Player(true)) }; Btn("Continue", Modifier.weight(1f), "play") { Nav.open(Page.Player()) } } }
            else { Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) { SoftBtn("Skip", Modifier.weight(.6f).anchor(a), "skip", tall = true) { Nav.open(Page.Skip(d), a.rect) }
                    if (d == now) Btn("Start", Modifier.weight(1f), "play") { startWorkout(s) } else SoftBtn("Do it today", Modifier.weight(1f), "play", tall = true) { startWorkout(s) } }
                if (d == now) Box(Modifier.fillMaxWidth().tap("I already did all of it") { Train.did(s); Say.it("${s.name} logged. Next: ${Train.plan!!.tell(1)}") }.padding(top = 14.dp, bottom = 2.dp), Alignment.Center) { T("I already did all of it", 14, 600, p.ink2) } }
        } else if (done.isEmpty()) Card(Modifier.fillMaxWidth()) { val off = d in plan.off; val next = Train.ahead(35).firstOrNull { it.first > d }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(52.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico(if (off) "skip" else if (d < now) "calendar" else "bed", 24.dp, p.ink2) }
                Column(Modifier.weight(1f)) { T(if (off) "Skipped" else if (d < now) "No workout" else "Rest day", 20, 700); T(when { d < now -> dayWord(d).cap(); off -> "Everything after it moved along." + if (next != null) " Next: ${next.say(plan)}." else ""; next != null -> "Muscles grow while you rest. Next: ${next.say(plan)}."; else -> "Muscles grow while you rest." }, 14, 400, p.ink2) } }
            if (d >= now) SoftBtn(if (off) "Put it back" else if (d == now) "Train anyway" else "Train on this day", Modifier.fillMaxWidth().padding(top = 14.dp), if (off) "swap" else "plus", tall = true) { change(plan.add(d), if (off) "Back on the plan" else "Added. Everything after it comes sooner.") } }
    } }

/** What was done that day. */
@Composable
private fun DoneCard(mv: Move, w: Workout) { val p = pal
    Card(Modifier.fillMaxWidth()) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Done", 13, 650, p.goodText); T(mv.name, 24, 750, lines = 1) }; IcoBtn("trash", "Delete this workout", size = 40.dp, fill = p.sunk, ink = p.ink2) { Train.remove(mv) { t, undo -> Say.it(t, "Undo", undo) } } }
        T(listOf("${mv.mins} min", "${mv.kcal} kcal", "${w.sets} ${if (w.sets == 1) "set" else "sets"}", if (w.volume > 0) "${f0(w.volume)} kg lifted" else "").filter { it.isNotEmpty() }.joinToString(" \u00b7 "), 14, 400, p.ink2, Modifier.padding(bottom = 6.dp))
        w.done.forEach { (id, l) -> Moves.of(id)?.let { e -> ExRow(e, Coach.short(e, l), onClick = { Nav.open(Page.Exercise(id)) }) } } } }

/** The sessions to come, with the day each falls on. Skip one and the dates roll forward. Tap one to see it, skip it or change it. */
@Composable
private fun NextCard(plan: Routine, m: Modifier, pick: (Int) -> Unit) { val p = pal; val now = Hub.now; val l = remember(plan, Hub.moves, now) { Train.ahead(42).filter { it.first > now }.take(max(3, plan.sessions.size - 1).coerceAtMost(6)) }; if (l.isEmpty()) return
    Card(m, PaddingValues(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 10.dp)) { Title("Coming up"); T("${plan.aim.label} \u00b7 ${plan.perWeek} ${if (plan.perWeek == 1) "day" else "days"} a week \u00b7 ${plan.mins} min", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 6.dp))
        l.forEach { (d, i) -> val s = plan.sessions[i]; Row(Modifier.fillMaxWidth().tap(s.name) { pick(d) }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.size(48.dp).clip(R12).background(p.sunk), Arrangement.Center, Alignment.CenterHorizontally) { Rolling(d.date().dayOfWeek.name.take(3).lowercase().cap()) { T(it, 11, 600, p.ink2, lh = 1.1f) }; Rolling("${d.date().dayOfMonth}") { T(it, 17, 750, lh = 1.1f) } }
            Column(Modifier.weight(1f)) { T(s.name, 16, 600, lines = 1); T("${s.items.size} exercises \u00b7 about ${s.mins(plan.aim)} min", 13, 400, p.ink2, lines = 1) }; Ico("next", 16.dp, p.ink3) } } } }

@Composable
private fun ProgressCard(plan: Routine?, m: Modifier = Modifier) { val p = pal; val now = Hub.now; val h = Train.history(); val monday = now - (now.date().dayOfWeek.value - 1)
    val weeks = remember(h, monday) { (7 downTo 0).map { w -> val a = monday - 7 * w; h.filter { it.first.day in a..a + 6 }.sumOf { it.first.mins }.toFloat() } }; val n = h.count { it.first.day >= monday }
    // The best set of each lift, the ones done most often first.
    val best = remember(h) { h.flatMap { it.second.done }.groupBy { it.first }.mapNotNull { (id, l) -> Moves.of(id)?.takeIf { it.loaded }?.let { e -> Triple(e, l.flatMap { it.second }.filter { it.kg > 0 }.maxByOrNull { Coach.strength(it) } ?: return@let null, l.size) } }.sortedByDescending { it.third }.take(4) }
    Card(m) { Title("Progress") { T("${h.size} ${if (h.size == 1) "workout" else "workouts"}", 13, 600, p.ink2) }
        if (h.isEmpty()) { T("Your minutes, weights and best lifts show up here after the first workout.", 14, 400, p.ink2, Modifier.padding(top = 6.dp)); return@Card }
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { val of = plan?.perWeek ?: 3; Ring(n / of.toFloat(), 56.dp, p.accent, thick = 5.dp) { T("$n", 18, 750) }
            Column { T(if (n >= of) "This week's plan is done" else "$n of $of this week", 16, 650); T("${f0(weeks.last())} ${if (weeks.last().roundToInt() == 1) "minute" else "minutes"} so far", 13, 400, p.ink2) } }
        if (weeks.count { it > 0 } > 1) { T("Minutes a week", 13, 600, p.ink2, Modifier.padding(top = 16.dp, bottom = 8.dp)); Bars(weeks, weeks.indices.map { i -> if (i % 2 == 1) (monday - 7 * (7 - i)).date().format(DM) else "" }, 0f, p.accent, false, null) { } }
        if (best.isNotEmpty()) { T("Best sets", 13, 600, p.ink2, Modifier.padding(top = 14.dp)); best.forEach { (e, s, _) -> ExRow(e, "${s.reps} reps at ${Coach.kg(s.kg)} kg", onClick = { Nav.open(Page.Exercise(e.id)) }) { Ico("next", 16.dp, p.ink3) } } } } }

// ── skipping ──────────────────────────────────────────────────────────────────────────────────────────
@Composable
fun SkipSheet(d: Int) { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val plan = remember { Train.plan } ?: return; val s = remember { Train.planned(d) } ?: return; val now = Hub.now; val first = Train.ahead(42).firstOrNull()?.first == d
    fun go(r: Routine, t: String) { buzz.confirm(); close(); change(r, t) }
    @Composable fun row(icon: String, t: String, sub: String, main: Boolean = false, f: () -> Unit) = Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).tap(t, onClick = f).clip(R24).background(if (main) p.accentSoft else p.sunk).padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Ico(icon, 22.dp, if (main) p.accentText else p.ink2, w = 2.1f); Column(Modifier.weight(1f)) { T(t, 16, 650); T(sub, 13, 400, p.ink2) } }
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet("Skip ${s.name}?", if (d == now) "Rest is part of training. What should happen to it?" else "On ${dayWord(d).removePrefix("on ")}") {
        val along = plan.skip(d); row("swap", "Move everything along", along.tell() + ".", true) { go(along, "Moved. ${along.tell(1)}.") }
        if (!plan.trains(d + 1)) { val r = plan.later(d); row("down2", "Do it ${if (d == now) "tomorrow" else "the day after"}", "Only this one moves. Your other days stay as they are.") { go(r, "${s.name} moved to ${dayWord(d + 1)}") } }
        if (first) { val r = plan.leaveOut(d); row("x", "Leave it out", "Drop it this time. ${r.tell(1)}.") { go(r, "Left out. ${r.tell(1)}.") } }
        T("Away or not well? Take a break", 15, 650, m = Modifier.padding(top = 8.dp)); T("Everything waits and carries on where you left off.", 13, 400, p.ink2, Modifier.padding(bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("3 days" to 3, "A week" to 7, "2 weeks" to 14).forEach { (l, n) -> SoftBtn(l, Modifier.weight(1f)) { val r = plan.skip(d, n); go(r, "Enjoy the break. ${r.tell(1)}.") } } }
    } } }

// ── making the plan ───────────────────────────────────────────────────────────────────────────────────
private val HOME = setOf(Gear.Dumbbells); private val FULL = setOf(Gear.Dumbbells, Gear.Barbell, Gear.Bench, Gear.Kettlebell, Gear.Bar, Gear.Dips, Gear.Cable, Gear.Machines, Gear.Treadmill, Gear.Bike, Gear.Cross)

@Composable
fun GymSetupPage() { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val old = remember { Train.plan }
    var gear by remember { mutableStateOf(old?.gear ?: emptySet()) }; var days by remember { mutableIntStateOf(old?.days ?: 0b0010101) }; var mins by remember { mutableIntStateOf(old?.mins ?: 45) }
    var aim by remember { mutableStateOf(old?.aim ?: when (Hub.profile.goal) { Goal.Lose -> Aim.Lean; Goal.Gain -> Aim.Muscle; else -> Aim.Fit }) }; var level by remember { mutableIntStateOf(old?.level ?: if (Hub.profile.active >= Active.Mid) 2 else 1) }
    val n = Integer.bitCount(days); val same = old != null && old.gear == gear && old.mins == mins && old.aim == aim && old.level == level && old.perWeek == n
    fun save() { if (n == 0) return; buzz.confirm(); val r = if (same) old!!.copy(days = days) else Maker.make(aim, level, mins, days, gear, Hub.now, System.nanoTime()).let { x -> if (old != null) x.copy(off = old.off) else x }
        if (old == null) { Train.set(r); Say.it("Your plan is ready. ${r.tell(1)}.") } else change(r, if (same) "Your days are changed" else "New sessions made"); close(); if (Nav.tab != Tab.Train) Nav.go(Tab.Train) }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding()) { Top(if (old == null) "Your workout plan" else "Change plan")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Card { Title("What do you have?") { T(if (gear.isEmpty()) "Nothing is fine" else "${gear.size} ticked", 13, 600, p.ink2) }; T("At home or at your gym. Exercises are picked to suit it.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 12.dp))
                Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) { listOf("Nothing" to emptySet(), "Dumbbells" to HOME, "Full gym" to FULL).forEach { (l, g) -> val on = gear == g; Box(Modifier.weight(1f).tap(l) { gear = g; buzz.tick() }.clip(CircleShape).background(if (on) p.ink else p.sunk).height(40.dp), Alignment.Center) { T(l, 14, 600, if (on) p.bg else p.ink, lines = 1) } } }
                Gear.entries.chunked(3).forEach { r -> Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) { r.forEach { g -> val on = g in gear
                    Column(Modifier.weight(1f).tap(g.label, deep = true) { gear = if (on) gear - g else gear + g; buzz.tick() }.clip(R16).background(if (on) p.accentSoft else p.sunk).then(if (on) Modifier.border(2.dp, p.accent, R16) else Modifier).height(82.dp).padding(6.dp), Arrangement.Center, Alignment.CenterHorizontally) { Ico(g.icon, 28.dp, if (on) p.accentText else p.ink2); T(g.label, 12, if (on) 700 else 550, if (on) p.ink else p.ink2, Modifier.padding(top = 6.dp), TextAlign.Center, 1) } }
                    repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } } }
            Card { Title("Which days?") { T(if (n == 0) "Pick at least one" else "$n a week", 13, 600, if (n == 0) p.warnText else p.ink2) }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) { listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday").forEachIndexed { i, l -> val on = days and (1 shl i) != 0; Box(Modifier.size(42.dp).tap(l, deep = true) { days = days xor (1 shl i); buzz.tick() }.clip(CircleShape).background(if (on) p.ink else p.sunk), Alignment.Center) { T(l.take(1), 15, 700, if (on) p.bg else p.ink2) } } }
                T("How long?", 15, 650, m = Modifier.padding(top = 18.dp, bottom = 8.dp)); val ls = listOf(20, 30, 45, 60); Seg(ls.map { "$it min" }, ls.indexOf(mins).coerceAtLeast(0)) { mins = ls[it] } }
            Card { Title("What for?"); Spacer(Modifier.height(10.dp)); Aim.entries.chunked(2).forEach { r -> Row(Modifier.padding(bottom = 8.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { r.forEach { a -> val on = a == aim
                    Column(Modifier.weight(1f).fillMaxHeight().tap(a.label) { aim = a; buzz.tick() }.clip(R16).background(if (on) p.accentSoft else p.sunk).then(if (on) Modifier.border(2.dp, p.accent, R16) else Modifier).padding(14.dp)) { T(a.label, 15, 650); T(a.sub, 12, 400, p.ink2) } } } }
                T("How used to it are you?", 15, 650, m = Modifier.padding(top = 12.dp, bottom = 8.dp)); Seg(listOf("New to it", "Some months", "Years"), level - 1) { level = it + 1 } }
            if (n > 0) Card { Title("You will get"); T(Maker.names(Maker.split(aim, level, n)).joinToString("  \u2192  "), 15, 600, m = Modifier.padding(top = 8.dp)); T("They come round in this order. Miss or skip a day and the next training day simply carries on from there.", 13, 400, p.ink2, Modifier.padding(top = 4.dp)) }
            T("Pregnant, or living with a heart, joint or back problem? Ask your doctor first. Stop if something hurts.", 12, 400, p.ink3, Modifier.padding(horizontal = 6.dp))
        }
        Btn(if (old == null) "Make my plan" else if (same) "Save" else "Make new sessions", Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(vertical = 12.dp), enabled = n > 0 && (old == null || !same || days != old.days)) { save() }
    } }

// ── one session, to look at and change ────────────────────────────────────────────────────────────────
/** A number with minus and plus. */
@Composable
private fun Count(label: String, v: Int, step: Int, range: IntRange, m: Modifier, on: (Int) -> Unit) { val p = pal; val buzz = rememberBuzz()
    Column(m.clip(R16).background(p.sunk).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) { T(label, 12, 550, p.ink2); Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { IcoBtn("minus", "Fewer $label", size = 38.dp) { buzz.tick(); on((v - step).coerceIn(range)) }; T("$v", 20, 750); IcoBtn("plus", "More $label", size = 38.dp) { buzz.tick(); on((v + step).coerceIn(range)) } } } }

@Composable
fun DayPage(id: String) { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val plan = Train.plan; val s = plan?.sessions?.firstOrNull { it.id == id }; var open by remember { mutableStateOf<String?>(null) }; var name by remember { mutableStateOf(s?.name ?: "") }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) { if (plan == null || s == null) { Top("Session"); Empty("dumbbell", "Not in your plan any more", "The plan was made again."); return@Column }
        fun put(l: List<Item>) = Train.set(Train.plan!!.with(s.copy(items = l)))
        val have = s.items.map { it.ex }.toSet()
        Top(s.name) { SoftBtn("Shuffle", icon = "shuffle") { buzz.confirm(); open = null; change(plan.with(Maker.again(plan, s, System.nanoTime())), "Other exercises picked") } }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item("name") { Field(name, { name = it.take(40); if (name.isNotBlank()) Train.set(Train.plan!!.with(s.copy(name = name.trim()))) }, "Name", Modifier.fillMaxWidth(), fill = p.card, icon = "edit") }
            item("sum") { T("About ${s.mins(plan.aim)} min with ${Maker.WARM} to warm up \u00b7 ${s.trains.lowercase()}", 13, 450, p.ink2, Modifier.padding(horizontal = 4.dp)) }
            items(s.items, { it.ex }) { i -> val e = i.e; val on = open == i.ex; val at = s.items.indexOf(i)
                Card(Modifier.animateItem().fillMaxWidth().animateContentSize(snappy()), PaddingValues(12.dp)) { ExRow(e, e.say(i.sets, i.reps) + " \u00b7 " + e.part.label.lowercase(), onClick = { open = if (on) null else i.ex }) { IcoBtn("info", "How to do ${e.name}", size = 38.dp, fill = p.sunk, ink = p.ink2) { Nav.open(Page.Exercise(i.ex)) } }
                    if (on) { Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { Count("sets", i.sets, 1, 1..10, Modifier.weight(1f)) { v -> put(s.items.map { if (it.ex == i.ex) it.copy(sets = v) else it }) }; Count(if (e.sides) "${e.word} a side" else e.word, i.reps, if (e.timed) 5 else 1, if (e.timed) 5..300 else 1..100, Modifier.weight(1f)) { v -> put(s.items.map { if (it.ex == i.ex) it.copy(reps = v) else it }) } }
                        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { SoftBtn("Swap", Modifier.weight(1f), "swap") { Nav.open(Page.Pick("Instead of ${e.name}", e.part, have) { x -> open = x.id; put(s.items.map { if (it.ex == i.ex) Maker.item(x, plan).copy(sets = i.sets) else it }) }) }
                            IcoBtn("down", "Move down", size = 42.dp, fill = p.sunk) { if (at < s.items.lastIndex) put(s.items.toMutableList().also { val x = it[at]; it[at] = it[at + 1]; it[at + 1] = x }) else Say.it("Already last") }
                            IcoBtn("trash", "Remove ${e.name}", size = 42.dp, fill = p.sunk, ink = p.warnText) { if (s.items.size == 1) Say.it("Keep at least one exercise") else { val was = Train.plan; put(s.items - i); Say.it("${e.name} removed", "Undo") { Train.set(was) } } } } } } }
            item("add") { SoftBtn("Add an exercise", Modifier.fillMaxWidth(), "plus", tall = true) { Nav.open(Page.Pick("Add an exercise", null, have) { x -> open = x.id; put(s.items + Maker.item(x, plan)) }) } }
        }
        Btn(if (Train.live != null) "Back to your workout" else "Do this now", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), "play") { close(); startWorkout(s) }
    } }

// ── the exercises ─────────────────────────────────────────────────────────────────────────────────────
@Composable
fun PickPage(a: Page.Pick) { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); var q by remember { mutableStateOf("") }; var g by remember { mutableStateOf(a.part?.group) }; val gear = Train.plan?.gear ?: emptySet(); var unit by remember { mutableIntStateOf(0) }; val st = rememberLazyListState()
    // Same muscle first, then what you have the equipment for.
    val (yes, no) = remember(q, g, gear) { val w = q.trim().lowercase().split(' ').filter { it.isNotEmpty() }; Moves.all.filter { e -> e.id !in a.not && (g == null || e.part.group == g) && w.all { it in e.name.lowercase() || it in e.part.label.lowercase() || it in e.part.group.lowercase() } }.sortedBy { if (it.part == a.part) 0 else 1 }.partition { it.fits(gear) } }
    LaunchedEffect(q, g) { st.scrollToItem(0) }; fun pick(e: Ex) { buzz.confirm(); close(); a.then(e) }
    fun about(e: Ex) = e.part.label + " \u00b7 " + (if (e.free) "no equipment" else e.uses(gear).map { c -> Gear.entries.first { it.code == c }.label.lowercase() }.joinToString(", "))
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) { Top(a.title)
        Field(q, { q = it }, "Search ${Moves.all.size} exercises", Modifier.padding(horizontal = 16.dp), icon = "search", fill = p.card, action = ImeAction.Search)
        LazyRow(Modifier.padding(vertical = 10.dp), rememberLazyListState((Part.GROUPS.indexOf(a.part?.group) - 1).coerceAtLeast(0)), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(Part.GROUPS) { x -> Chip(x, g == x) { g = if (g == x) null else x } } }
        LazyColumn(Modifier.weight(1f), st, PaddingValues(start = 20.dp, end = 16.dp, bottom = 24.dp)) {
            items(yes, { it.id }) { e -> ExRow(e, about(e), onClick = { pick(e) }) { IcoBtn("info", "How to do ${e.name}", size = 38.dp, ink = p.ink2) { Nav.open(Page.Exercise(e.id)) } } }
            if (no.isNotEmpty()) { item("no") { T("Needs other equipment", 16, 650, m = Modifier.padding(top = 18.dp, bottom = 4.dp)) }; items(no, { it.id }) { e -> ExRow(e, about(e), onClick = { pick(e) }) { IcoBtn("info", "How to do ${e.name}", size = 38.dp, ink = p.ink2) { Nav.open(Page.Exercise(e.id)) } } } }
            if (q.isNotBlank()) item("own") { Card(Modifier.fillMaxWidth().padding(top = 16.dp, end = 4.dp)) { T("Add \u201c${q.trim()}\u201d as your own", 16, 650); Seg(listOf("Reps", "Each side", "Seconds", "Minutes"), unit, Modifier.padding(vertical = 12.dp)) { unit = it }; Btn("Add it", Modifier.fillMaxWidth(), tall = false) { Moves.of(Moves.own(q, "resm"[unit]))?.let { pick(it) } } } }
        } } }

@Composable
fun ExerciseSheet(id: String) { val p = pal; val e = Moves.of(id) ?: return; val past = remember(Hub.moves) { Train.past(id) }; val have = Train.plan?.gear ?: emptySet()
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet(e.name, listOf(e.part.label, if (e.free) "no equipment" else e.uses(have).map { c -> Gear.entries.first { it.code == c }.label.lowercase() }.joinToString(" and "), listOf("easy", "medium", "hard")[e.level - 1]).joinToString(" \u00b7 ")) {
        if (e.motion.isNotEmpty()) Box(Modifier.fillMaxWidth().height(230.dp).clip(R24).background(p.sunk).padding(10.dp)) { Figure(e) }
        T(e.how, 16, 450, m = Modifier.padding(top = 16.dp))
        if (past.isNotEmpty()) { val top = past.flatMap { it.second }.maxByOrNull { Coach.strength(it) }!!
            Row(Modifier.padding(top = 18.dp).fillMaxWidth().clip(R24).background(p.sunk).padding(16.dp), Arrangement.SpaceBetween) { @Composable fun n(v: String, l: String) = Column { T(v, 20, 750, lh = 1.15f); T(l, 12, 450, p.ink2) }
                n(if (top.kg > 0) "${Coach.kg(top.kg)} kg \u00d7 ${top.reps}" else "${top.reps} ${e.word}", "best set"); n("${past.size}", if (past.size == 1) "time done" else "times done"); n(dayWord(past[0].first).cap(), "last") }
            val line = past.map { (d, l) -> d to l.maxOf { if (e.loaded && top.kg > 0) it.kg else it.reps.toFloat() } }.distinctBy { it.first }.reversed().takeLast(40)
            if (line.size > 1) { T(if (e.loaded && top.kg > 0) "Heaviest set, kg" else "Best set, ${e.word}", 13, 600, p.ink2, Modifier.padding(top = 16.dp, bottom = 6.dp)); WeightLine(line, 0f, h = 140.dp) }
            T("Last times", 16, 650, m = Modifier.padding(top = 16.dp, bottom = 2.dp)); past.take(6).forEach { (d, l) -> Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.SpaceBetween) { T(dayWord(d).cap(), 14, 450, p.ink2); T(Coach.short(e, l), 14, 600) } } }
    } } }
