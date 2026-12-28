package cvapps.startrack.cycle

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.ui.*

private enum class Q { What, Last, Long, Health, Extras, From, Due, Before, Birth }

/** The first questions: one at a time, and every answer can be changed later. [first] skips the one about what the section is for. */
@Composable
internal fun StartPage(first: Way?) { val p = pal; val h = hue; val close = LocalClose.current; val buzz = rememberBuzz(); val now = Hub.now; val adult = !Her.teen; val was = Her.setup; val again = was.done; val s = Her.story
    var way by remember { mutableStateOf(first ?: if (again || !adult) was.way.takeIf { adult } ?: Way.Track else null) }
    var last by remember { mutableStateOf(s.last?.start) }; var cycle by remember { mutableFloatStateOf(was.cycle.toFloat()) }; var bleed by remember { mutableFloatStateOf(was.bleed.toFloat()) }; var wavy by remember { mutableStateOf(was.wavy) }; var guard by remember { mutableStateOf(was.guard) }; var known by remember { mutableStateOf(was.known) }
    var soft by remember { mutableStateOf(Hub.profile.periodDays || !again) }; var daily by remember { mutableStateOf(Her.own.on(Ring.Daily)) }; var soon by remember { mutableStateOf(Her.own.on(Ring.Soon)) }
    // A pregnancy or a birth that is there already is only put right.
    val b0 = Her.bump; val b1 = Her.birth
    var from by remember { mutableStateOf(b0?.from ?: if (s.last != null) From.Last else From.Scan) }; var day by remember { mutableStateOf<Int?>(if (b0 == null) s.last?.start else if (b0.from == From.Scan) null else b0.due - Bump.due(b0.from, 0, was.cycle, 8, 0)) }; var wk by remember { mutableIntStateOf(b0?.let { (it.age(now) / 7).coerceIn(4, 42) } ?: 8) }; var dy by remember { mutableIntStateOf(b0?.let { Math.floorMod(it.age(now), 7) } ?: 0) }; var twins by remember { mutableStateOf(b0?.twins == true) }; var kg by remember { mutableStateOf(b0?.kg?.takeIf { it > 0 }?.let { f1(it) } ?: "") }
    var born by remember { mutableStateOf(b1?.over) }; var cut by remember { mutableIntStateOf(if (b1?.cut == true) 1 else 0) }; var feeds by remember { mutableStateOf(if (b1 != null) was.feeds else true) }; var name by remember { mutableStateOf(b1?.name ?: "") }
    val steps = remember(way) { (if (first == null && adult) listOf(Q.What) else emptyList()) + when (way) { null -> emptyList(); Way.Bump -> listOf(Q.From, Q.Due, Q.Before); Way.After -> listOf(Q.Birth); else -> listOfNotNull(Q.Last, Q.Long, Q.Health.takeIf { adult }, Q.Extras) } }
    var at by remember { mutableIntStateOf(0) }; val q = steps.getOrNull(at) ?: Q.What; val a = remember { Animatable(0f) }; LaunchedEffect(at) { a.snapTo(0f); a.animateTo(1f, tween(420, easing = EaseOut)) }; BackHandler(at > 0) { at-- }; val st = rememberLazyListState(); LaunchedEffect(at) { st.scrollToItem(0) }; val notify = rememberNotify()
    // What the answers so far say about the day of birth.
    val due = if (way != Way.Bump) null else (if (from == From.Scan) now else day)?.let { Bump.due(from, it, was.cycle, wk, dy) }?.takeIf { now - (it - Bump.TERM) in 14..Bump.TERM + 21 }
    val ok = when (q) { Q.What -> way != null; Q.Due -> due != null; Q.Birth -> born != null; else -> true }
    fun done() { buzz.confirm()
        when (way) {
            Way.Bump -> Her.expect(Bump(due!!, from, kg = kg.toFloatOrNull()?.takeIf { it in 25f..220f } ?: 0f, twins = twins))
            Way.After -> Her.born(born!!, cut == 1, feeds, name)
            else -> { last?.let { d -> if (Her.periods.none { it.start == d }) Her.periods(Period.clean(Her.periods.filter { kotlin.math.abs(it.start - d) >= Period.SAME } + (if (now - d < bleed.toInt()) Period(d) else Period(d, d + bleed.toInt() - 1)))) }
                Her.set(Her.setup.copy(way = way ?: Way.Track, cycle = cycle.toInt(), bleed = bleed.toInt(), wavy = wavy, guard = if (way == Way.Baby) Guard.None else guard, known = known, done = true, since = if (way == Way.Baby && was.since == 0) now else was.since))
                if (soft != Hub.profile.periodDays) Hub.save(Hub.profile.copy(periodDays = soft)); if (daily != Her.own.on(Ring.Daily) || soon != Her.own.on(Ring.Soon)) Her.set(Her.own.with(Ring.Daily, daily).with(Ring.Soon, soon)) } }
        close(); if (!again) Say.it(if (way == Way.Bump) "Congratulations! Here is your baby's week" else "All set. This is your page now") }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { IcoBtn(if (at == 0) "x" else "back", if (at == 0) "Close" else "Back") { if (at == 0) close() else at-- }
            Row(Modifier.weight(1f).padding(end = 44.dp), Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) { val n = steps.size.coerceAtLeast(if (way == null) 5 else 1); if (n > 1) repeat(n) { i -> Spacer(Modifier.size(if (i == at) 22.dp else 7.dp, 7.dp).background(if (i <= at) h.period.c else p.line, CircleShape)) } } }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = a.value; translationX = (1 - a.value) * 36.dp.toPx() }, st, PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            fun title(t: String, x: String = "") = item("t$q") { Column(Modifier.padding(bottom = 8.dp)) { T(t, 27, 750, lh = 1.2f); if (x.isNotEmpty()) T(x, 15, 400, p.ink2, Modifier.padding(top = 6.dp)) } }
            when (q) {
                Q.What -> { title("What would you like to follow?", "You can switch at any time. Nothing you wrote down gets lost."); Way.entries.forEach { w -> item(w.name) { Pick(w.label, w.sub, way == w, w.icon, fill = pal.card) { way = w } } } }
                Q.Last -> { title("When did your last period start?", "The first day of real bleeding, spotting before it does not count."); item("d") { Card(Modifier.fillMaxWidth(), PaddingValues(12.dp)) { DatePick(last, now - 400, now) { last = if (last == it) null else it } } }; item("x") { Fine(last?.let { "${long(it)}, ${away(it - now)}. If you know older ones, tick them in the calendar later." } ?: "You don't remember? Go on without it. The forecast begins with your next period.") } }
                Q.Long -> { title("How long does it usually take?", "A guess is fine. After three cycles only your own numbers count.")
                    item("c") { Card(Modifier.fillMaxWidth()) { T("From one period to the next", 15, 600); Amount("${cycle.toInt()}", "days", 36, 750, m = Modifier.padding(top = 4.dp, bottom = 10.dp)); Dial(cycle, 18f, 60f, 1f, 7) { cycle = it } } }
                    item("b") { Card(Modifier.fillMaxWidth()) { T("How many days you bleed", 15, 600); Amount("${bleed.toInt()}", if (bleed.toInt() == 1) "day" else "days", 36, 750, m = Modifier.padding(top = 4.dp, bottom = 10.dp)); Dial(bleed, 1f, 12f, 1f, 3) { bleed = it } } }
                    item("w") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 18.dp, vertical = 14.dp)) { Toggle("It changes a lot", "By more than a week from one time to the next, or I don't know", wavy) { wavy = it } } } }
                Q.Health -> { title("What should I know?", "It makes the forecast honest and the hints fit.")
                    if (way != Way.Baby) { item("g0") { T("Birth control", 15, 650, m = Modifier.padding(top = 4.dp)) }; Guard.entries.forEach { g -> item(g.name) { Pick(g.label, g.sub, guard == g, fill = pal.card) { guard = g } } } }
                    item("k") { Column(Modifier.padding(top = 10.dp)) { T("Has a doctor found any of these?", 15, 650, m = Modifier.padding(bottom = 10.dp)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Known.entries.forEach { k -> Chip(k.label, k in known) { buzz.tick(); known = if (k in known) known - k else known + k } } } } } }
                Q.Extras -> { title("A few things that help", "Switch off what you do not need.")
                    item("e") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 18.dp, vertical = 14.dp)) { Column(verticalArrangement = Arrangement.spacedBy(18.dp)) { Toggle("Softer workouts on period days", "Your training plan offers an easier version on days you bleed", soft) { soft = it }
                        Toggle("Tell me two days before", "A reminder that your period is likely to start", soon) { on -> if (on) notify { soon = true } else soon = false }; Toggle("Ask me how the day was", "Every evening at 9, if nothing is written down yet", daily) { on -> if (on) notify { daily = true } else daily = false } } } }
                    item("p") { Fine("Reminders say nothing private on the lock screen. You can also lock this section with your fingerprint, under the shield at the top.") } }
                Q.From -> { title("How do you know how far along you are?", "The baby's date is counted from it."); From.entries.forEach { f -> item(f.name) { Pick(f.label, f.sub, from == f, fill = pal.card) { from = f; if (f != From.Last && day == s.last?.start) day = null } } } }
                Q.Due -> { title(when (from) { From.Last -> "When did your last period start?"; From.Scan -> "What did the last scan say?"; From.Date -> "Which date did your doctor give you?"; else -> "Which day was the transfer?" }, if (from == From.Scan) "How far along you are today. If the scan was a week ago, add a week." else "")
                    if (from == From.Scan) item("w") { Card(Modifier.fillMaxWidth()) { Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) { Wheel(39, wk - 4, { "${it + 4} weeks" }, Modifier.width(150.dp)) { wk = it + 4 }; Wheel(7, dy, { "+ $it" }, Modifier.width(90.dp)) { dy = it } } } }
                    else item("d") { Card(Modifier.fillMaxWidth(), PaddingValues(12.dp)) { DatePick(day, if (from == From.Date) now - 21 else now - 300, if (from == From.Date) now + 280 else now) { day = it } } }
                    item("due") { if (due != null) Card(Modifier.fillMaxWidth(), fill = h.period.soft) { val b = Bump(due); T("Your baby is due around", 14, 500, h.period.text); T(withYear(due), 26, 750); T("Today you are ${b.week(now)} weeks and ${days(b.age(now) % 7)} along.", 14, 400, p.ink2, Modifier.padding(top = 2.dp)) } else if (day != null) Fine("With this date the pregnancy would be over or not have begun yet. Please check it.") } }
                Q.Before -> { title("Two more things", "Leave out what you do not want to say.")
                    item("tw") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 18.dp, vertical = 14.dp)) { Toggle("Twins", "Your weight and food then have other ranges", twins) { twins = it } } }
                    item("kg") { Card(Modifier.fillMaxWidth()) { T("Your weight before the pregnancy", 15, 600); T("For the range that is healthy to gain.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 10.dp)); val w = due?.let { d -> Hub.weights.lastOrNull { it.first <= d - Bump.TERM + 60 }?.second }; Field(kg, { kg = it }, w?.let { "${f1(it)}, from your weigh-ins" } ?: "For example 58", Modifier.fillMaxWidth(), number = true, unit = "kg") } }
                    item("n") { Fine("From now on your food goal follows the pregnancy: no losing weight, no fasting, and more food from the fourth month on. The workouts leave out what is not good for you now.") } }
                Q.Birth -> { title("When was your baby born?"); item("d") { Card(Modifier.fillMaxWidth(), PaddingValues(12.dp)) { DatePick(born, now - 540, now) { born = it } } }
                    item("c") { Card(Modifier.fillMaxWidth()) { T("How?", 15, 600, m = Modifier.padding(bottom = 10.dp)); Seg(listOf("Normal birth", "C-section"), cut) { cut = it }; Spacer(Modifier.height(16.dp)); Toggle("I breastfeed", "You need more food then, and periods often come back later", feeds) { feeds = it }; Field(name, { name = it.take(30) }, "Baby's name, if you like", Modifier.padding(top = 16.dp).fillMaxWidth()) } } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp)) { val end = way != null && at == steps.lastIndex; Btn(if (end) "Done" else if (q == Q.Last && last == null) "I don't remember" else "Next", Modifier.fillMaxWidth(), if (end) "check" else null, h.period.c, h.period.ink, enabled = ok) { if (end) done() else { buzz.key(); at++ } } }
    }
}

/** A switch with its words. The whole line can be tapped. */
@Composable
internal fun Toggle(title: String, sub: String, on: Boolean, m: Modifier = Modifier, onSet: (Boolean) -> Unit) = Row(m.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(title, 15, 600); if (sub.isNotEmpty()) T(sub, 13, 400, pal.ink2) }; Switch(on, Modifier.semanticsLabel(title), onSet) }
