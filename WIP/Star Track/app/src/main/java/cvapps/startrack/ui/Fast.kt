@file:OptIn(ExperimentalLayoutApi::class)

package cvapps.startrack.ui

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.cycle.noFast
import cvapps.startrack.data.Bmi
import cvapps.startrack.data.Care
import cvapps.startrack.data.Fast
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Meal
import cvapps.startrack.data.Vrat
import cvapps.startrack.data.Vrats
import cvapps.startrack.data.date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate

// ── fasting: a timer, and the days of a vrat ──────────────────────────────────────────────────────────

/** The time, once in [every] milliseconds, for as long as it is on screen. */
@Composable
private fun rememberClock(every: Long = 15_000): Long { var t by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(Unit) { while (true) { delay(every); t = System.currentTimeMillis() } }; return t }
private fun age() = LocalDate.now().year - Hub.profile.born
private fun bmi() = Hub.kg()?.let { Bmi.of(it, Hub.profile.cm) }
/** "8:40 pm", or "yesterday, 8:40 pm". */
private fun said(t: Long) = clock(Fast.minuteOf(t)).let { c -> when (Fast.dayOf(t) - Hub.now) { 0 -> c; -1 -> "yesterday, $c"; 1 -> "tomorrow, $c"; else -> "${Fast.dayOf(t).date().format(DM)}, $c" } }
/** The food of the last days, or of the first ones since a fast began that was forgotten. */
private fun recent() = minOf(Hub.now - 3, Hub.fast?.let { Fast.dayOf(it.from) } ?: Hub.now).let { a -> (a..minOf(Hub.now, a + 14)).flatMap { Hub.entries(it) } }

/** Ends the fast [at] that time, with the way back. */
private fun end(at: Long) { val f = Hub.fast ?: return; val h = f.gone(at); val back = Hub.endFast(at); Say.it(if (h < 1f) "Too short to count, so it was thrown away" else "${Fast.say(h)} fasted" + if (h >= f.hours) ", goal reached" else "", "Undo") { back() } }

@Composable
fun FastPage(vrat: Boolean) {
    val p = pal; val close = LocalClose.current; var side by remember { mutableStateOf(if (vrat) 1 else 0) }
    LazyColumn(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("top") { Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); T("Fasting and vrat", 20, 700) } }
        item("side") { Seg(listOf("Timer", "Vrat days"), side, Modifier.padding(horizontal = 16.dp).fillMaxWidth(), p.card) { side = it } }
        if (side == 0) {
            item("timer") { TimerCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) }
            item("week") { FastWeek(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) }
            item("care") { Column(Modifier.padding(horizontal = 22.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
                if (Care.Diabetes in Hub.profile.cares) T("You marked diabetes. Fast only if your doctor agrees: your sugar can drop too low.", 13, 600, p.warnText)
                T("Fasting is one way to eat less, not a better one than any other. Drink water, and stop when you feel dizzy or weak. It is not for you while pregnant or breastfeeding, or if eating has ever been a struggle.", 13, 400, p.ink2) } }
        } else vratItems(this)
    }
}

/** The clock itself: how long it has been, and how long it still is. */
@Composable
private fun TimerCard(m: Modifier) { val p = pal; val buzz = rememberBuzz(); val now = rememberClock(); val f = Hub.fast; val most = Fast.most(age(), bmi()); val off = noFast(); var hours by remember { mutableIntStateOf((f?.hours ?: Hub.fastHours).coerceAtMost(most)) }; var shift by remember { mutableStateOf(false) }
    val t = maxOf(now, f?.from ?: 0); val h = f?.gone(t) ?: 0f; val over = f != null && h >= f.hours; val lost = h >= 30f; val ate = if (f == null) null else Fast.broke(f, recent())
    if (off != null && f == null) { Card(m) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Box(Modifier.size(46.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico("moon", 22.dp, p.ink2) }; Column(Modifier.weight(1f)) { T("No fasting for now", 20, 700); T(off, 14, 400, p.ink2, Modifier.padding(top = 2.dp)) } } }; return }
    Card(m.animateContentSize(snappy())) {
        if (off != null) Row(Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(R16).background(p.warn.copy(alpha = .14f)).padding(14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico("warn", 20.dp, p.warnText, w = 2.1f); T(off, 14, 500, m = Modifier.weight(1f)) }
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Orbit(if (f == null) 0f else (h / f.hours).coerceAtMost(1f), Modifier.size(232.dp)) { Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (f == null) { T("$hours h", 44, 750, lh = 1.1f, lines = 1); T("${24 - hours} hours to eat in", 13, 500, p.ink2) }
            else { T("%d:%02d".format((h * 60).toInt() / 60, (h * 60).toInt() % 60), 46, 750, lh = 1.1f, lines = 1); T(if (over) "goal reached" else "of ${f.hours} hours", 13, 550, if (over) p.goodText else p.ink2) } } } }
        if (f == null) {
            Row(Modifier.padding(top = 16.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Fast.HOURS.filter { it <= most }.forEach { x -> val on = x == hours; Box(Modifier.weight(1f).tap("$x hours") { buzz.tick(); hours = x }.clip(R16).background(if (on) p.ink else p.sunk).height(46.dp), Alignment.Center) { T("$x h", 15, 650, if (on) p.bg else p.ink, lines = 1) } } }
            Fast.why(age(), bmi())?.let { T(it, 13, 400, p.ink2, Modifier.padding(top = 10.dp)) }
            Btn("Start fasting now", Modifier.fillMaxWidth().padding(top = 14.dp), "play") { buzz.confirm(); Hub.fast(Fast(System.currentTimeMillis(), hours)) }
            Fast.lastFood(recent(), now)?.let { e -> SoftBtn("Count from ${e.meal.label.lowercase().let { if (it == "snacks") "your snack" else it }}, ${said(e.at)}", Modifier.fillMaxWidth().padding(top = 8.dp), tall = true) { buzz.confirm(); Hub.fast(Fast(e.at, hours)) } }
        } else {
            T(if (lost) "This has been running for ${h.toInt()} hours. Was it over long ago?" else Fast.stage(h), 14, 500, p.ink2, Modifier.fillMaxWidth().padding(top = 12.dp), TextAlign.Center)
            // The two ends of it. The first can be moved when you were late in starting the clock.
            Row(Modifier.padding(top = 16.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1f).tap("Change the start") { shift = !shift }.clip(R16).background(p.sunk).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Started", 13, 450, p.ink2); T(said(f.from).replaceFirstChar { it.uppercase() }, 15, 650, lines = 1) }; Ico(if (shift) "minus" else "edit", 16.dp, p.ink3) }
                Column(Modifier.weight(1f).clip(R16).background(p.sunk).padding(horizontal = 14.dp, vertical = 12.dp)) { T(if (over) "Goal was" else "Goal", 13, 450, p.ink2); T(said(f.until).replaceFirstChar { it.uppercase() }, 15, 650, lines = 1) } }
            if (shift) { val at = Fast.minuteOf(f.from); var hh by remember { mutableIntStateOf(at / 60) }; var mm by remember { mutableIntStateOf(at % 60 / 5 * 5) }
                fun move() = Hub.fast(Fast(Fast.last(hh * 60 + mm, System.currentTimeMillis()), f.hours))
                Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) { Wheel(24, hh, { val x = (it + 11) % 12 + 1; "$x ${if (it < 12) "am" else "pm"}" }, Modifier.width(140.dp)) { hh = it; move() }; T(":", 28, 700, p.ink3); Wheel(12, mm / 5, { "%02d".format(it * 5) }, Modifier.width(100.dp)) { mm = it * 5; move() } } }
            if (ate != null) Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(R16).background(p.accentSoft).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T("You logged ${ate.name} at ${said(ate.at)}.", 14, 550, m = Modifier.weight(1f), lines = 2); Btn("End it then", tall = false, fill = p.accent) { buzz.confirm(); end(ate.at) } }
            Btn(if (over) "End fast" else "End fast early", Modifier.fillMaxWidth().padding(top = 14.dp), if (over) "check" else null, if (over) p.accent else p.sunk, if (over) p.accentInk else p.ink) { buzz.confirm(); end(System.currentTimeMillis()) }
            if (h < 1f || lost) Row(Modifier.fillMaxWidth().tap { buzz.tick(); Hub.fast(null); Say.it("Thrown away", "Undo") { Hub.fast(f) } }.padding(top = 14.dp), Arrangement.Center) { T("Throw it away", 14, 600, p.ink2) }
        }
    }
}

/** The fasts of the last seven days, once there is one. */
@Composable
private fun FastWeek(m: Modifier) { val p = pal; val now = Hub.now; val goals = Hub.goals; val week = remember(goals, now) { (now - 6..now).map { goals[it]?.get(Fast.DONE) ?: 0f } }; if (week.all { it == 0f }) return
    val best = remember(goals) { goals.values.maxOf { it[Fast.DONE] ?: 0f } }; var at by remember { mutableStateOf<Int?>(null) }
    Card(m) { Title("Last 7 days") { T(at?.let { "${dayName(now - 6 + it)}: ${if (week[it] > 0) Fast.say(week[it]) else "none"}" } ?: "Longest ever ${Fast.say(best)}", 13, 600, p.ink2) }
        Bars(week, (now - 6..now).map { "MTWTFSS"[it.date().dayOfWeek.value - 1].toString() }, Hub.fastHours.toFloat(), p.accent, false, at, Modifier.padding(top = 14.dp)) { at = it } } }

// ── vrat days ─────────────────────────────────────────────────────────────────────────────────────────
private fun vratItems(l: androidx.compose.foundation.lazy.LazyListScope) = with(l) {
    item("today") { val p = pal; val d = Hub.now; val h = Hub.vrat(d); val buzz = rememberBuzz(); val usual = Vrats.on(d, Hub.profile.vrats)
        Card(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), fill = if (h != null) p.accentSoft else p.card) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(46.dp).background(if (h != null) p.accent else p.sunk, CircleShape), Alignment.Center) { Ico("moon", 22.dp, if (h != null) p.accentInk else p.ink2) }
                Column(Modifier.weight(1f)) { T(if (h != null) "Today: ${h.name}" else "Fasting today?", 17, 650, lines = 2); T(if (h != null) "Food ideas are vrat food only, and foods with grain or pulses say so." else if (usual != null) "You are not keeping ${usual.name} this time." else "Any day can be a vrat day.", 13, 400, p.ink2) } }
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { if (h != null) { SoftFill("Not today", Modifier.weight(.8f)) { buzz.tick(); Hub.vrat(d, false) }; Btn("What to eat", Modifier.weight(1f), "sparkle", tall = false) { Nav.open(Page.Ideas(cvapps.startrack.data.Suggest.next(Hub.plate(d), Meal.now()), d)) } } else SoftBtn("Keep today as a vrat", Modifier.weight(1f), "moon") { buzz.confirm(); Hub.vrat(d, true) } } } }
    item("picks") { val p = pal; val buzz = rememberBuzz(); val mine = Hub.profile.vrats; var all by remember { mutableStateOf(false) }
        Card(Modifier.padding(horizontal = 16.dp).fillMaxWidth().animateContentSize(snappy())) { Title("Which ones do you keep?"); T(mine.lastOrNull()?.let { "${it.label}: ${it.sub.replaceFirstChar { c -> c.lowercase() }}." } ?: "Pick them once. The app knows the dates, year after year.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Vrat.entries.filter { all || it < Vrat.Shivratri || it in mine }.forEach { v -> val on = v in mine; Row(Modifier.tap(v.label) { buzz.tick(); Hub.save(Hub.profile.copy(vrats = if (on) mine - v else mine + v)) }.clip(CircleShape).background(if (on) p.ink else p.sunk).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { if (on) Ico("check", 14.dp, p.bg, w = 2.6f); T(v.label, 14, 600, if (on) p.bg else p.ink, lines = 1) } }
                if (!all) Row(Modifier.tap("More days") { buzz.tick(); all = true }.clip(CircleShape).background(p.sunk).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Ico("plus", 14.dp, p.ink2, w = 2.4f); T("More", 14, 600, p.ink2) } } } }
    item("next") { val p = pal; val mine = Hub.profile.vrats; val now = Hub.now; var more by remember { mutableStateOf(false) }
        val days by androidx.compose.runtime.produceState(emptyList<cvapps.startrack.data.Holy>(), mine, now) { value = withContext(Dispatchers.Default) { Vrats.next(now, mine, 20) } }
        if (days.isNotEmpty() && mine.isNotEmpty()) Card(Modifier.padding(horizontal = 16.dp).fillMaxWidth().animateContentSize(snappy())) { Title("Coming up"); Spacer(Modifier.height(4.dp))
            days.take(if (more) 20 else 5).forEach { h -> val left = h.day - now; Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(h.name, 15, 600, lines = 1); T(h.day.date().format(java.time.format.DateTimeFormatter.ofPattern(if (h.day.date().year == now.date().year) "EEEE, d MMMM" else "EEEE, d MMM yyyy", java.util.Locale.ENGLISH)), 13, 400, p.ink2, lines = 1) }; T(if (left == 1) "Tomorrow" else "In $left days", 13, 600, if (left <= 2) p.accentText else p.ink3) } }
            if (!more && days.size > 5) SoftBtn("Show more", Modifier.fillMaxWidth().padding(top = 6.dp)) { more = true }
            Line(Modifier.padding(top = 12.dp, bottom = 10.dp)); val notify = rememberNotify()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Tell me the evening before", 15, 600); T(if (Hub.vratUp.on) "At ${clock(Hub.vratUp.at)}" else "Off", 13, 400, p.ink2) }; Switch(Hub.vratUp.on) { on -> if (on) notify { Hub.alarm("vrat", Hub.Alarm(true, Hub.vratUp.at)) } else Hub.alarm("vrat", Hub.Alarm(false, Hub.vratUp.at)) } } } }
    item("note") { val p = pal; Column(Modifier.padding(horizontal = 22.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) { if (Care.Diabetes in Hub.profile.cares) T("You marked diabetes. Talk to your doctor before you keep a vrat, and do not go long without eating.", 13, 600, p.warnText)
        if (noFast() != null) T("Going without food is not for you right now. Keep the day with prayers, and eat vrat food at regular times: fruit, milk, curd, nuts, sabudana, and enough water. Ask your doctor first.", 13, 600, p.warnText)
        T("Worked out from the sun and the moon over central India, the way families keep it (smarta). Your own calendar, or a Vaishnava one, can differ by a day.", 13, 400, p.ink2) } }
}
@Composable private fun SoftFill(label: String, m: Modifier, f: () -> Unit) = Btn(label, m, fill = pal.card, ink = pal.ink, tall = false, onClick = f)

// ── on Home and Goals ─────────────────────────────────────────────────────────────────────────────────
/** Whether there is anything about fasting to show for the day on Home. */
@Composable
fun fastOnHome(d: Int): Boolean = Hub.vrat(d) != null || d == Hub.now && (Hub.fast != null || evening() || eve() != null)
/** The vrat of tomorrow, from the late afternoon on, while the shops are open. Once before Navratri is enough. */
private fun eve() = if (java.time.LocalTime.now().hour < 17) null else Hub.vrat(Hub.now + 1)?.takeIf { !(it.kind == Vrat.Navratri && Hub.vrat(Hub.now)?.kind == Vrat.Navratri) }
/** In the evening, for people who use the timer these days: dinner is logged, so the next fast can begin. */
private fun evening(): Boolean = java.time.LocalTime.now().hour >= 19 && noFast() == null && (Hub.now - 3..Hub.now).any { (Hub.goals[it]?.get(Fast.DONE) ?: 0f) > 0f } && Hub.entries(Hub.now).any { it.meal == Meal.Dinner }

/** The fast going on and the vrat of the day, each on one line. */
@Composable
fun FastCard(d: Int, m: Modifier) { val p = pal; val buzz = rememberBuzz(); val f = Hub.fast; val h = Hub.vrat(d); val today = d == Hub.now; val eve = if (today) eve() else null
    Card(m, PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
        if (h != null) Row(Modifier.fillMaxWidth().tap(h.name) { Nav.open(Page.Fast(true)) }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.accentSoft, CircleShape), Alignment.Center) { Ico("moon", 21.dp, p.accentText) }
            Column(Modifier.weight(1f)) { T(h.name, 16, 600, lines = 1); T(if (today) "Food ideas are vrat food today" else "A vrat day", 13, 400, p.ink2, lines = 1) }; Ico("next", 16.dp, p.ink3) }
        if (eve != null) { if (h != null) Line(); Row(Modifier.fillMaxWidth().tap(eve.name) { Nav.open(Page.Fast(true)) }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico("moon", 21.dp, p.ink2) }
            Column(Modifier.weight(1f)) { T("${eve.name.substringBefore(", day")} ${if (eve.kind == Vrat.Navratri) "starts" else "is"} tomorrow", 16, 600, lines = 2); T("Is there fruit, curd and sabudana at home?", 13, 400, p.ink2, lines = 1) }; Ico("next", 16.dp, p.ink3) } }
        if (today && (f != null || h == null && evening())) { if (h != null || eve != null) Line(); val now = rememberClock(20_000)
            if (f != null) { val t = maxOf(now, f.from); val x = f.gone(t); val over = x >= f.hours; val ate = Fast.broke(f, recent())
                Row(Modifier.fillMaxWidth().tap("Fasting timer") { Nav.open(Page.Fast()) }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Ring(x / f.hours, 42.dp, p.accent, thick = 4.dp) { Ico(if (over) "check" else "clock", 18.dp, if (over) p.goodText else p.ink2, w = if (over) 2.6f else 2f) }
                    Column(Modifier.weight(1f)) { T("Fasting, ${Fast.say(x)}", 16, 600, lines = 1); T(if (ate != null) "You logged food. Is it over?" else if (over) "${f.hours} hours reached" else "${Fast.say(f.hours - x)} to go", 13, 400, if (over) p.goodText else p.ink2, lines = 1) }; if (over) Btn("End", tall = false) { buzz.confirm(); end(ate?.at ?: System.currentTimeMillis()) } else Ico("next", 16.dp, p.ink3) } }
            else Row(Modifier.fillMaxWidth().tap("Fasting timer") { Nav.open(Page.Fast()) }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico("clock", 21.dp, p.ink2) }
                Column(Modifier.weight(1f)) { T("Done eating for today?", 16, 600, lines = 1); T("Start your ${Hub.fastHours}-hour fast", 13, 400, p.ink2, lines = 1) }; val e = Fast.lastFood(recent(), now); Btn("Start", tall = false) { buzz.confirm(); Hub.fast(Fast(e?.at ?: System.currentTimeMillis(), Hub.fastHours.coerceAtMost(Fast.most(age(), bmi())))) } } }
    }
}

/** The way in, on the Goals tab: one line that says what is going on, or what is next. */
/** Under Goals. */
@Composable
fun FastRow() { val p = pal; val f = Hub.fast; val now = Hub.now; val mine = Hub.profile.vrats
    val next by androidx.compose.runtime.produceState<cvapps.startrack.data.Holy?>(null, mine, now) { value = withContext(Dispatchers.Default) { Vrats.next(now, mine, 1).firstOrNull() } }
    val h = Hub.vrat(now); val line = if (f != null) "Fasting, ${Fast.say(f.gone(maxOf(rememberClock(20_000), f.from)))} of ${f.hours} h" else if (h != null) "Today: ${h.name}" else next?.takeIf { mine.isNotEmpty() }?.let { "Next: ${it.name}, ${if (it.day - now == 1) "tomorrow" else it.day.date().format(DM)}" } ?: if (noFast() != null) "The dates of Ekadashi, Navratri and more" else "A timer, and the dates of Ekadashi, Navratri and more"
    Row(Modifier.fillMaxWidth().tap("Fasting and vrat") { Nav.open(Page.Fast(f == null && mine.isNotEmpty())) }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico("moon", 21.dp, p.ink2) }; Column(Modifier.weight(1f)) { T("Fasting and vrat", 16, 600, lines = 1); T(line, 13, 400, p.ink2, lines = 1) }; Ico("next", 16.dp, p.ink3) }
}
