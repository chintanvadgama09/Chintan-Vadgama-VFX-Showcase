package cvapps.startrack.cycle

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Bmi
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import cvapps.startrack.ui.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val THIRD = listOf("first", "second", "third")

/** The first page during a pregnancy. */
@Composable
internal fun BumpHome() { val b = Her.bump; val now = Hub.now; val h = hue
    LazyColumn(Modifier.fillMaxSize(), tabList(Tab.Cycle), pagePad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("top") { Head("Pregnancy") }
        if (b == null) { cloud(); item("none") { Card(PAD) { Badge("baby", h.period, 52.dp); T("When is your baby due?", 22, 700, m = Modifier.padding(top = 12.dp)); T("With one date this page follows your pregnancy week by week.", 14, 400, pal.ink2, Modifier.padding(top = 4.dp, bottom = 16.dp)); Btn("Set the date", Modifier.fillMaxWidth(), "calendar", h.period.c, h.period.ink) { go(At.Start(Way.Bump)) } } }; return@LazyColumn }
        val w = b.week(now); val flags = Her.patterns.flags
        flags.filter { it.level >= 3 }.forEach { f -> item("f" + f.id) { FlagCard(f, PAD.reveal("f" + f.id, 0)) } }
        cloud()
        item("week") { WeekCard(b, PAD.spot("cycle").reveal("week", 0)) }
        item("ask") { AskBar(PAD.reveal("ask", 1)) }
        if (Her.waves.lastOrNull()?.let { System.currentTimeMillis() - it.at < 3 * 3_600_000 } == true) item("labour") { Card(PAD, PaddingValues(horizontal = 16.dp, vertical = 5.dp), h.egg.soft) { Lead("wave", "Contractions", Wave.advice(row(Her.waves), w).second, h.egg) { go(At.Waves()) } } }
        item("mood") { CheckIn(PAD.reveal("mood", 2)) }
        tablets()
        item("now") { ThisWeek(b, PAD.reveal("now", 3)) }
        item("next") { NextChecks(b, PAD.reveal("next", 4)) }
        item("tip") { TipOfDay(PAD.reveal("tip", 5)) }
        item("recent") { Recent(PAD.reveal("recent", 6)) }
        flags.filter { it.level < 3 }.take(3).forEach { f -> item("f" + f.id) { FlagCard(f, PAD.reveal("f" + f.id, 6)) } }
        item("doors") { val yoga = door(Lesson.Bump); val n = Her.kicks.lastOrNull { it.secs > 0 }; val packed = Bag.all.count { it.first in Her.bag }
            Doors(PAD.reveal("doors", 7), buildList { add(Door("baby", "Week by week", "Your baby in week ${w.coerceAtLeast(4)}", h.period) { At.Weeks() }); add(Door("check", "Check-ups", Check.ALL.count { w in it.from..it.to && it.id !in Her.checks }.let { if (it == 0) "Nothing due now" else "$it due now" }, h.early) { At.Checks() })
                if (w >= 20) { add(Door("heart", "Kick counter", n?.let { "Last: ${it.n} in ${took(it.secs)}" } ?: "How it moves", h.period) { At.Kicks() }); add(Door("wave", "Contraction timer", "For when it begins", h.egg) { At.Waves() }) }
                if (w >= 24) add(Door("bag", "Hospital bag", if (packed == 0) "What to pack" else "$packed of ${Bag.all.size} packed", h.late) { At.Bag() })
                add(yoga); add(Door("scale", "Your weight", gained(b)?.let { "${signed(it)} kg so far" } ?: "What is usual to gain", h.early) { At.Weight() }) }) }
        item("end") { Column(PAD, horizontalAlignment = Alignment.CenterHorizontally) { if (w >= 34) Btn("The baby is here", Modifier.fillMaxWidth(), "heart", h.period.c, h.period.ink) { go(At.Born()) } else if (w >= 22) SoftBtn("The baby is here already", Modifier.fillMaxWidth(), "heart", tall = true) { go(At.Born()) }; T("The pregnancy has ended", 14, 550, pal.ink2, Modifier.tap("The pregnancy has ended") { go(At.Ended()) }.padding(14.dp)) } }
        item("fine") { Fine("This does not replace your check-ups. When something feels wrong, call, also at night.", Modifier.padding(horizontal = 16.dp)) }
    }
}
internal fun signed(v: Float) = (if (v >= .05f) "+" else if (v <= -.05f) "\u2212" else "") + f1(abs(v))
internal fun took(secs: Int) = if (secs < 60) "$secs s" else "${secs / 60} min"
/** How much she has gained since the start, when both weights are known. */
private fun gained(b: Bump): Float? { val from = Her.before() ?: return null; val last = Hub.weights.lastOrNull()?.takeIf { it.first >= b.began } ?: return null; return last.second - from }

/** The baby of this week inside a ring that fills up until the date. */
@Composable
private fun WeekCard(b: Bump, m: Modifier) { val p = pal; val h = hue; val now = Hub.now; val w = b.week(now); val left = b.due - now; val x = rememberBook().week(w)
    Card(m, PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 18.dp), onClick = { go(At.Weeks()) }) {
        Journey(b, Modifier.widthIn(max = 300.dp).fillMaxWidth(.8f).align(Alignment.CenterHorizontally)) { Womb(w, Modifier.fillMaxSize().padding(21.dp), b.twins) }
        Fit(b.say(now), 26, 750, m = Modifier.fillMaxWidth().padding(top = 14.dp), align = TextAlign.Center); T("Month ${b.month(now)}, ${THIRD[b.third(now) - 1]} trimester", 14, 500, p.ink2, Modifier.fillMaxWidth().padding(top = 2.dp), TextAlign.Center)
        if (x != null) Row(Modifier.fillMaxWidth().padding(top = 14.dp).clip(R16).background(h.period.soft).padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico("baby", 22.dp, h.period.text, w = 2f); T((if (b.twins) "Each about as big as " else "About as big as ") + x.like + (listOfNotNull(Grow.sayCm(w), Grow.sayG(w)).let { if (it.isEmpty() || w < 4) "" else ". " + it.joinToString(", ") }), 14, 550, m = Modifier.weight(1f)); Ico("next", 16.dp, p.ink3) }
        Row(Modifier.padding(top = 16.dp)) { if (left >= 0) Fact("$left", if (left == 1) "day" else "days", "to go", Modifier.weight(1f)) else Fact("${-left}", if (left == -1) "day" else "days", "past the date", Modifier.weight(1f)); Fact(b.due.date().dayOfMonth.toString(), b.due.date().format(MONTH), "Due date", Modifier.weight(1.6f)) } } }

/** The three parts of a pregnancy as a ring. The star is today. */
@Composable
private fun Journey(b: Bump, m: Modifier, content: @Composable BoxScope.() -> Unit) { val p = pal; val h = hue; val e = rememberEnter("journey", 1300); val at = (b.age(Hub.now) / 280f).coerceIn(0f, 1f)
    Box(m.aspectRatio(1f).semantics { contentDescription = "${(at * 100).toInt()} percent of the way" }.drawWithContent { val k = 9.dp.toPx(); val r = size.minDimension / 2 - 13.dp.toPx(); val box = Offset(center.x - r, center.y - r); val s = Size(2 * r, 2 * r); val go = at * e.value
        listOf(0f to 14f, 14f to 28f, 28f to 40f).forEach { (a, z) -> val from = a / 40 * 360 - 90 + 3.2f; val sweep = (z - a) / 40 * 360 - 6.4f; drawArc(p.sunk, from, sweep, false, box, s, style = Stroke(k, cap = StrokeCap.Round)); val part = ((go * 40 - a) / (z - a)).coerceIn(0f, 1f); if (part > 0) drawArc(h.period.c, from, sweep * part, false, box, s, style = Stroke(k, cap = StrokeCap.Round)) }
        drawContent() // the star lies on top of the picture
        val o = round(center, r, go * 360 - 90); drawCircle(p.card, 13.dp.toPx(), o); drawCircle(h.period.c, 10.5f.dp.toPx(), o); starShape(h.period.ink, o, 21.dp.toPx()) }, Alignment.Center, content = content) }

/** What is going on with the two of them this week. */
@Composable
private fun ThisWeek(b: Bump, m: Modifier) { val p = pal; val h = hue; val w = b.week(Hub.now); val x = rememberBook().week(w) ?: return
    Card(m) { Cap("calendar", "This week", h.period) { More("All weeks") { go(At.Weeks()) } }; T("Your baby", 13, 650, h.period.text, Modifier.padding(top = 10.dp)); T(x.baby, 15, 400, m = Modifier.padding(top = 1.dp)); T("You", 13, 650, h.late.text, Modifier.padding(top = 12.dp)); T(x.you, 15, 400, m = Modifier.padding(top = 1.dp)); T("A good idea", 13, 650, h.early.text, Modifier.padding(top = 12.dp)); T(x.tip, 15, 400, m = Modifier.padding(top = 1.dp)) } }

/** "Week 18 to 20, 3 to 23 March". */
private fun whenIs(c: Check, b: Bump) = "Week ${c.from} to ${c.to}, ${span(b.began + c.from * 7, b.began + c.to * 7 + 6)}"
@Composable
private fun NextChecks(b: Bump, m: Modifier) { val p = pal; val h = hue; val now = Hub.now; val w = b.week(now); val l = Check.ALL.filter { it.id !in Her.checks && w <= it.to }.sortedWith(compareBy({ if (w >= it.from) it.to else 100 + it.from })).take(3); val v = Her.visits.filter { !it.done && it.day >= now }.take(2)
    Card(m, PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("check", "What comes next", h.early) { More("All") { go(At.Checks()) } }
        v.forEach { x -> Row(Modifier.fillMaxWidth().tap(x.title) { go(At.Visits()) }.padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { DateTile(x.day, h.early); Column(Modifier.weight(1f)) { T(x.title.ifBlank { "Appointment" }, 15, 650, lines = 2); T(clock(x.min), 13, 400, p.ink2, lines = 1) }; T(away(x.day - now), 13, 600, p.ink2, lines = 1) } }
        if (l.isEmpty() && v.isEmpty()) T("Everything for now is done.", 14, 400, p.ink2, Modifier.padding(vertical = 8.dp))
        l.forEach { c -> Row(Modifier.fillMaxWidth().tap(c.title) { go(At.Checks()) }.padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { DateTile(max(b.began + c.from * 7, now), if (w >= c.from) h.period else null); Column(Modifier.weight(1f)) { T(c.title, 15, 650, lines = 3); T(whenIs(c, b), 13, 400, p.ink2, lines = 3) }; if (w >= c.from) T("now", 13, 600, h.period.text) } } } }

// ── week by week ──
@Composable
internal fun WeeksPage(first: Int?) { val p = pal; val h = hue; val b = Her.bump; val now = Hub.now; val book = rememberBook(); val here = b?.week(now)?.coerceIn(4, 42); val scope = rememberCoroutineScope(); val st = rememberPagerState((first ?: here ?: 4).coerceIn(4, 42) - 4) { 39 }; val w = st.targetPage + 4; val list = rememberLazyListState((w - 7).coerceAtLeast(0)); val buzz = rememberBuzz()
    LaunchedEffect(w) { buzz.tick(); val v = list.layoutInfo.visibleItemsInfo.size; if (v > 0) list.animateScrollToItem((w - 4 - v / 2 + 1).coerceIn(0, 38)) }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding()) { Top("Week by week") { if (here != null && w != here) SoftBtn("Today") { scope.launch { st.animateScrollToPage(here - 4) } } }
        LazyRow(Modifier.fillMaxWidth(), list, PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(39, { it }) { i -> val n = i + 4; val on = n == w; val done = here != null && n < here
            Column(Modifier.width(58.dp).tap("Week $n") { scope.launch { st.animateScrollToPage(i) } }.semantics { selected = on }.clip(R16).background(if (on) h.period.c else if (n == here) h.period.soft else p.card).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { Fit("$n", 18, 750, if (on) h.period.ink else if (done) p.ink2 else p.ink); Fit(b?.let { (it.began + n * 7).date().format(DM) } ?: "week", 11, 550, if (on) h.period.ink else p.ink2) } } }
        HorizontalPager(st, Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp), beyondViewportPageCount = 0) { i -> val n = i + 4; val x = book.week(n)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item("pic") { Card(Modifier.fillMaxWidth()) { Womb(n, Modifier.widthIn(max = 260.dp).fillMaxWidth(.72f).align(Alignment.CenterHorizontally), b?.twins == true)
                    T("Week $n", 26, 750, m = Modifier.fillMaxWidth().padding(top = 12.dp), align = TextAlign.Center); T((b?.let { span(it.began + n * 7, it.began + n * 7 + 6) + (if (n == here) ", now" else "") } ?: ""), 14, 500, p.ink2, Modifier.fillMaxWidth(), TextAlign.Center)
                    if (x != null) T("About as big as ${x.like}", 15, 600, h.period.text, Modifier.fillMaxWidth().padding(top = 8.dp), TextAlign.Center)
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp)) { Grow.sayCm(n)?.let { s -> Fact(s.substringBefore('\u00a0'), s.substringAfter('\u00a0'), if (n < 20) "Head to bottom" else "Head to heel", Modifier.weight(1f)) }; Grow.sayG(n)?.let { s -> Fact(s.substringBefore('\u00a0'), s.substringAfter('\u00a0'), "Weight", Modifier.weight(1f)) } } } }
                if (x != null) item("text") { Card(Modifier.fillMaxWidth()) { Cap("baby", if (b?.twins == true) "Your babies" else "Your baby", h.period); T(x.baby, 15, 400, m = Modifier.padding(top = 4.dp), lh = 1.45f); Cap("heart", "You", h.late, Modifier.padding(top = 18.dp)); T(x.you, 15, 400, m = Modifier.padding(top = 4.dp), lh = 1.45f); Cap("check", "A good idea", h.early, Modifier.padding(top = 18.dp)); T(x.tip, 15, 400, m = Modifier.padding(top = 4.dp), lh = 1.45f) } }
                val due = Check.ALL.filter { n in it.from..it.to }; if (due.isNotEmpty()) item("checks") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 8.dp)) { Cap("calendar", "To have done around now", h.early, Modifier.padding(end = 10.dp)); due.forEach { c -> Tick(c.title, "Week ${c.from} to ${c.to}", c.id in Her.checks, topic = c.topic) { Her.check(c.id) } } } }
                item("grow") { GrowChart(n, Modifier.fillMaxWidth()) }
                item("fine") { Fine("These are averages. Healthy babies differ a lot, above all from week 20 on. What your doctor measures counts more." + if (b?.twins == true) " Twins are usually a little lighter from about week 28 on." else "") }
            } } } }

/** Length or weight over the weeks. Hold it to read another week. */
@Composable
private fun GrowChart(week: Int, m: Modifier) { val p = pal; val h = hue; val tm = rememberTextMeasurer(); val buzz = rememberBuzz(); var mass by remember { mutableStateOf(false) }; var at by remember { mutableStateOf<Int?>(null) }; val e = rememberEnter("grow$mass", 900); val lo = if (mass) 10 else 4; val now = (at ?: week).coerceIn(lo, 40)
    val v = { w: Int -> if (mass) Grow.g(w)!! / 1000f else Grow.cm(w)!! }; val top = if (mass) 4f else 60f
    Card(m) { Cap("trends", "How it grows", h.period) { T(if (mass) Grow.sayG(now) ?: "" else Grow.sayCm(now) ?: "", 15, 700, lines = 1); T("week $now", 13, 500, p.ink2, lines = 1) }; Seg(listOf("Length", "Weight"), if (mass) 1 else 0, Modifier.fillMaxWidth().padding(top = 12.dp)) { mass = it == 1; at = null }
        Spacer(Modifier.padding(top = 14.dp).fillMaxWidth().height(170.dp).semantics { contentDescription = if (mass) "Weight from week 10 to 40" else "Length from week 4 to 40" }.pointerInput(mass) { awaitEachGesture { val left = 34.dp.toPx(); val pick = { x: Float -> val i = (4 + (x - left) / (size.width - left) * 36 + .5f).toInt().coerceIn(lo, 40); if (i != at) { at = i; buzz.tick() } }; val d = awaitFirstDown(); pick(d.position.x); while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; pick(c.position.x); if (abs(c.position.x - d.position.x) > 12.dp.toPx()) c.consume() }; at = null } }.drawWithCache {
            val left = 34.dp.toPx(); val foot = 20.dp.toPx(); val hh = size.height - foot; val x = { w: Int -> left + (size.width - left - 6.dp.toPx()) * (w - 4) / 36f }; val y = { q: Float -> 4.dp.toPx() + (hh - 4.dp.toPx()) * (1 - q / top) }; val small = style(11, 550, p.ink3)
            // Until week 19 a baby is measured from head to bottom, after that to the heel: two lines, not one with a jump.
            val lines = (if (mass) listOf(10..40) else listOf(4..19, 20..40)).map { r -> smooth(r.map { Offset(x(it), y(v(it))) }) }; val grid = (if (mass) listOf(1f to "1 kg", 2f to "2", 3f to "3", 4f to "4") else listOf(20f to "20 cm", 40f to "40", 60f to "60")).map { it.first to tm.measure(it.second, small) }; val marks = listOf(4, 12, 20, 28, 36, 40).map { it to tm.measure("$it", small) }
            onDrawBehind { for ((q, t) in grid) { drawLine(p.line, Offset(left, y(q)), Offset(size.width, y(q)), 1.dp.toPx()); drawText(t, topLeft = Offset(0f, (y(q) - t.size.height / 2f).coerceAtLeast(0f))) }; drawLine(p.line, Offset(left, hh), Offset(size.width, hh), 1.dp.toPx()); for ((w, t) in marks) drawText(t, topLeft = Offset((x(w) - t.size.width / 2f).coerceAtMost(size.width - t.size.width), size.height - t.size.height))
                clipRect(right = left + (size.width - left) * e.value) { lines.forEach { drawPath(it, h.period.c, style = Stroke(2.4f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
                if (e.value > .98f) { val o = Offset(x(now), y(v(now))); if (at != null) drawLine(p.ink3, Offset(o.x, 0f), Offset(o.x, hh), 1.dp.toPx()); drawCircle(p.card, 8.dp.toPx(), o); drawCircle(h.period.c, 5.5f.dp.toPx(), o) } } })
        if (!mass) T("Until week 19 from head to bottom, from week 20 on from head to heel.", 12, 400, p.ink3, Modifier.padding(top = 8.dp)) } }

// ── check-ups and appointments ──
@Composable
internal fun ChecksPage() { val p = pal; val h = hue; val b = Her.bump; val w = b?.week(Hub.now) ?: 0; val done = Her.checks
    Leaf("Check-ups", { IcoBtn("plus", "New appointment") { go(At.OneVisit(null)) } }) {
        val open = Check.ALL.filter { it.id !in done }; val groups = listOf("Now" to open.filter { w in it.from..it.to }.sortedBy { it.to }, "Later" to open.filter { w < it.from }.sortedBy { it.from }, "Earlier: tick off what you had" to open.filter { w > it.to }, "Done" to Check.ALL.filter { it.id in done })
        groups.filter { it.second.isNotEmpty() }.forEach { (name, l) -> item("h$name") { T(name, 16, 700, m = Modifier.padding(start = 6.dp, top = 6.dp)) }
            l.forEach { c -> item(c.id) { Card(Modifier.fillMaxWidth().animateItem(), PaddingValues(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 12.dp)) { Tick(c.title, b?.let { whenIs(c, it) } ?: "Week ${c.from} to ${c.to}", c.id in done, topic = c.topic) { Her.check(c.id) }
                if (c.id !in done) { T(c.text, 14, 400, p.ink2, Modifier.padding(start = 42.dp, end = 10.dp)); if (c.id == "iron") Row(Modifier.padding(start = 38.dp)) { More("Add them to my tablets") { go(At.OneTablet(Tablet("", "Iron and folic acid", 21 * 60, true))) } } else if (c.id != "plan" && w in c.from - 2..c.to) Row(Modifier.padding(start = 38.dp)) { More("Make an appointment") { go(At.OneVisit(Visit("", Hub.now + 7, 10 * 60, c.title))) } } } } } } }
        item("fine") { Fine("After India's plan for care in pregnancy. Your doctor may leave something out or add to it. Government hospitals do all of it for free, on the 9th of every month also with a specialist.") } } }

@Composable
internal fun VisitsPage() { val p = pal; val h = hue; val now = Hub.now; val (next, past) = Her.visits.partition { !it.done && it.day >= now }
    Leaf("Appointments", { IcoBtn("plus", "New appointment") { go(At.OneVisit(null)) } }) {
        if (Her.visits.isEmpty()) item("none") { Card(Modifier.fillMaxWidth()) { Empty("calendar", "Nothing planned", "Write down the next visit to your doctor, a scan or a blood test. The evening before you get a reminder, if you like.", action = "New appointment") { go(At.OneVisit(null)) } } }
        @Composable fun line(v: Visit) = Row(Modifier.fillMaxWidth().tap(v.title) { go(At.OneVisit(v)) }.padding(vertical = 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { DateTile(v.day, if (v.day >= now && !v.done) h.early else null); Column(Modifier.weight(1f)) { T(v.title.ifBlank { "Appointment" }, 15, 650, lines = 2); T(clock(v.min) + (if (v.note.isBlank()) "" else ". ${v.note.replace('\n', ' ')}"), 13, 400, p.ink2, lines = 2) }; T(if (v.done) "done" else away(v.day - now), 13, 600, p.ink2, lines = 1) }
        if (next.isNotEmpty()) item("next") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("calendar", "Coming up", h.early); next.forEach { line(it) } } }
        if (past.isNotEmpty()) item("past") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("clock", "Past"); past.reversed().take(40).forEach { line(it) } } } } }

@Composable
internal fun VisitSheet(v: Visit?) { val p = pal; val h = hue; val close = LocalClose.current; val buzz = rememberBuzz(); val now = Hub.now; val old = v?.id?.isNotEmpty() == true; val notify = rememberNotify(); var title by remember { mutableStateOf(v?.title ?: "") }; var note by remember { mutableStateOf(v?.note ?: "") }; var day by remember { mutableIntStateOf(v?.day ?: (now + 1)) }; var min by remember { mutableIntStateOf(v?.min ?: (10 * 60)) }; var ring by remember { mutableStateOf(Her.own.on(Ring.Visit)) }; var part by remember { mutableIntStateOf(0) }
    Tall(if (old) "Appointment" else "New appointment", "${mid(day)}, ${clock(min)}") { Field(title, { title = it.take(80) }, "Which doctor or what for", Modifier.fillMaxWidth()); Seg(listOf("Day", "Time", "Notes"), part, Modifier.fillMaxWidth().padding(top = 12.dp)) { part = it }; Spacer(Modifier.height(12.dp))
        when (part) { 0 -> DatePick(day, minOf(now, v?.day ?: now), now + 700) { day = it }
            1 -> TimePick(min) { min = it }
            else -> Lines(note, "What to bring, what to ask", min = 120.dp) { note = it.take(600) } }
        Toggle("Remind me the evening before", "", ring, Modifier.padding(top = 16.dp)) { on -> if (on) notify { ring = true } else ring = false }
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(8.dp)) { if (old) SoftBtn("Delete", Modifier.weight(.8f), "trash", tall = true) { val undo = Her.drop(v!!); close(); Say.it("Appointment deleted", "Undo") { undo() } }
            Btn("Save", Modifier.weight(1f), "check", h.period.c, h.period.ink, enabled = title.isNotBlank()) { buzz.confirm(); if (ring != Her.own.on(Ring.Visit)) Her.set(Her.own.with(Ring.Visit, ring)); Her.put(Visit(if (old) v!!.id else Her.id(), day, min, title.trim(), note.trim(), v?.done == true && day <= now)); close() } }
        if (old && v!!.day <= now) SoftBtn(if (v.done) "Mark as not done" else "Mark as done", Modifier.fillMaxWidth().padding(top = 8.dp), "check", tall = true) { buzz.confirm(); Her.put(v.copy(done = !v.done)); close() } } }

// ── the bag ──
@Composable
internal fun BagPage() { val p = pal; val h = hue; val bag = Her.bag; val own = bag.filter { it.length > 1 && (it[0] == '+' || it[0] == '*') }.sortedBy { it.drop(1).lowercase() }; val n = Bag.all.count { it.first in bag } + own.count { it[0] == '*' }; val all = Bag.all.size + own.size; var new by remember { mutableStateOf("") }
    fun add() { val s = new.trim().take(60); if (s.isNotEmpty()) { Her.bag(bag + "+$s"); new = "" } }
    Leaf("Hospital bag") {
        item("top") { Card(Modifier.fillMaxWidth()) { Row(verticalAlignment = Alignment.CenterVertically) { Badge("bag", h.late); Column(Modifier.weight(1f).padding(start = 14.dp)) { T(if (n == all) "All packed" else "$n of $all packed", 20, 700); T("Best about three weeks before the date.", 13, 400, p.ink2) } }; Meter(n / all.toFloat(), h.late.c, Modifier.padding(top = 14.dp)) } }
        Bag.LIST.forEach { (name, l) -> item(name) { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap(if (name.contains("baby")) "baby" else if (name.contains("comes")) "people" else "heart", name, h.late) { T("${l.count { it.first in bag }} of ${l.size}", 13, 600, p.ink2) }; l.forEach { (id, t) -> Tick(t, "", id in bag, tone = h.late) { Her.pack(id) } } } } }
        item("own") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 14.dp)) { Cap("edit", "Your own things", h.late); own.forEach { x -> Row(verticalAlignment = Alignment.CenterVertically) { Tick(x.drop(1), "", x[0] == '*', Modifier.weight(1f), h.late) { Her.bag(bag - x + ((if (x[0] == '*') "+" else "*") + x.drop(1))) }; IcoBtn("x", "Remove ${x.drop(1)}", fill = androidx.compose.ui.graphics.Color.Transparent, ink = p.ink3) { Her.bag(bag - x) } } }
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Field(new, { new = it }, "Add something", Modifier.weight(1f), onDone = { add() }); IcoBtn("plus", "Add", size = 48.dp, fill = h.late.c, ink = h.late.ink) { add() } } } }
        item("fine") { Fine("Ask your hospital what it provides. Many give nappies and pads, some want your own.") } } }

// ── weight ──
/** The range that is usual to gain, and her own weigh-ins in it. */
@Composable
internal fun WeightPage() { val p = pal; val h = hue; val b = Her.bump; val now = Hub.now
    Leaf("Your weight") { if (b == null) return@Leaf; val start = Her.before(); val w = b.week(now).coerceIn(0, 40)
        if (start == null || start <= 0) item("ask") { Card(Modifier.fillMaxWidth()) { T("How much did you weigh before?", 18, 700); T("Then the range that is usual for you can be shown.", 14, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 12.dp)); Before(b) } }
        else { val bmi = Bmi.of(start, Hub.profile.cm); val r = Grow.gain(bmi, w, b.twins); val all = Grow.gain(bmi, b.twins); val l = Hub.weights.filter { it.first >= b.began - 14 && it.first <= now }; val g = l.lastOrNull()?.let { it.second - start }
            item("chart") { Card(Modifier.fillMaxWidth()) { Cap("scale", if (g == null) "Usual for you" else "Since the start", h.early); if (g != null) Amount(signed(g), "kg", 34, 750, m = Modifier.padding(top = 4.dp))
                T(when { g == null -> "In all ${f1(all.start)} to ${f1(all.endInclusive)} kg until the birth."; g < r.start - .5f && w >= 14 -> "In week $w it is usually ${f1(r.start)} to ${f1(r.endInclusive)} kg. You are below that. Tell your doctor at the next check-up."; g > r.endInclusive + .5f -> "In week $w it is usually ${f1(r.start)} to ${f1(r.endInclusive)} kg. You are above that. No reason to eat little now, but worth a word at the next check-up."; else -> "In week $w it is usually ${f1(r.start)} to ${f1(r.endInclusive)} kg. That fits." }, 14, 400, p.ink2, Modifier.padding(top = 2.dp))
                GainChart(b, bmi, start, l, w, Modifier.padding(top = 16.dp)); Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(16.dp)) { Key("Usual range") { drawRoundRect(h.early.soft, cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())) }; if (l.isNotEmpty()) Key("You") { drawCircle(h.early.c, 4.5f.dp.toPx()) } }
                Btn("Weigh in", Modifier.fillMaxWidth().padding(top = 16.dp), "plus", h.early.c, h.early.ink) { Nav.open(Page.Weigh) } } }
            val a = l.lastOrNull(); val z = a?.let { l.lastOrNull { x -> x.first <= a.first - 5 } }; val fast = if (a != null && z != null && now - a.first < 8 && w >= 20) (a.second - z.second) / (a.first - z.first) * 7 else 0f
            if (fast > 1f) item("fast") { FlagCard(Flag("gain", 2, "${f1(fast)} kg in a week is a lot", "It can be water. If your face or hands swell, or you have a headache, have your blood pressure checked today.", "preeclampsia")) }
            item("before") { Card(Modifier.fillMaxWidth()) { T("Weight before the pregnancy", 15, 600, m = Modifier.padding(bottom = 10.dp)); Before(b) } } }
        item("more") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 5.dp)) { Lead("book", "Weight in pregnancy", "What is usual, and why no diet now", h.early) { open("weightbump") }; Lead("leaf", "Eating in pregnancy", "350 kcal more from the fourth month on", h.early) { open("eatbump") } } } } }
@Composable
private fun Before(b: Bump) { val start = Her.before(); var kg by remember { mutableStateOf(start?.let { f1(it) } ?: "") }; val v = kg.replace(',', '.').toFloatOrNull()?.takeIf { it in 25f..220f }; val buzz = rememberBuzz()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Field(kg, { kg = it }, "For example 58", Modifier.weight(1f), number = true, unit = "kg"); Btn("Save", fill = hue.early.c, ink = hue.early.ink, enabled = v != null && v != start, tall = false) { buzz.confirm(); Her.bumps(Her.bumps.map { if (it == b) it.copy(kg = v!!) else it }) } } }
@Composable
private fun GainChart(b: Bump, bmi: Float, start: Float, l: List<Pair<Int, Float>>, week: Int, m: Modifier) { val p = pal; val h = hue; val tm = rememberTextMeasurer(); val e = rememberEnter("gain", 1000); val pts = l.map { (d, k) -> (d - b.began) / 7f to k - start }; val top = max(Grow.gain(bmi, b.twins).endInclusive, (pts.maxOfOrNull { it.second } ?: 0f)) + 1; val low = min(0f, (pts.minOfOrNull { it.second } ?: 0f)) - 1
    Spacer(m.fillMaxWidth().height(190.dp).semantics { contentDescription = "Weight gained by week of the pregnancy" }.drawWithCache { val left = 34.dp.toPx(); val foot = 20.dp.toPx(); val hh = size.height - foot; val x = { w: Float -> left + (size.width - left - 6.dp.toPx()) * w.coerceIn(0f, 41f) / 41 }; val y = { k: Float -> hh * (top - k) / (top - low) }; val small = style(11, 550, p.ink3)
        val band = Path().apply { for (w in 0..40) { val o = Offset(x(w.toFloat()), y(Grow.gain(bmi, w, b.twins).endInclusive)); if (w == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }; for (w in 40 downTo 0) lineTo(x(w.toFloat()), y(Grow.gain(bmi, w, b.twins).start)); close() }; val at = pts.map { Offset(x(it.first), y(it.second)) }; val line = smooth(at.distinctBy { it.x }); val step = if (top - low > 16) 5 else if (top - low > 9) 3 else 2; val grid = (0..top.toInt() step step).map { it to tm.measure(if (it == 0) "0 kg" else "+$it", small) }; val marks = listOf(0, 10, 20, 30, 40).map { it to tm.measure(if (it == 0) "week" else "$it", small) }
        onDrawBehind { drawPath(band, h.early.soft); for ((k, t) in grid) { drawLine(p.line, Offset(left, y(k.toFloat())), Offset(size.width, y(k.toFloat())), 1.dp.toPx()); drawText(t, topLeft = Offset(0f, (y(k.toFloat()) - t.size.height / 2f))) }; for ((w, t) in marks) drawText(t, topLeft = Offset(if (w == 0) left else (x(w.toFloat()) - t.size.width / 2f).coerceAtMost(size.width - t.size.width), size.height - t.size.height))
            drawLine(p.ink3, Offset(x(week.toFloat()), 0f), Offset(x(week.toFloat()), hh), 1.dp.toPx()); clipRect(right = left + (size.width - left) * e.value + 8.dp.toPx()) { if (at.size > 1) drawPath(line, h.early.c, style = Stroke(2.4f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); at.takeLast(30).forEach { drawCircle(p.card, 5.dp.toPx(), it); drawCircle(h.early.c, 3.6f.dp.toPx(), it) } } } }) }

// ── the end of it ──
@Composable
internal fun BornSheet() { val p = pal; val h = hue; val close = LocalClose.current; val buzz = rememberBuzz(); val now = Hub.now; val b = Her.bump; var day by remember { mutableIntStateOf(now) }; var cut by remember { mutableIntStateOf(0) }; var feeds by remember { mutableStateOf(true) }; var name by remember { mutableStateOf("") }
    Tall("Welcome, little one", "Congratulations! When did it happen?") { DatePick(day, maxOf(now - 120, b?.let { it.began + 20 * 7 } ?: 0), now) { day = it }; Spacer(Modifier.height(14.dp)); Seg(listOf("Normal birth", "C-section"), cut, Modifier.fillMaxWidth()) { cut = it }
        Toggle("I breastfeed", "You need more food then", feeds, Modifier.padding(top = 16.dp)) { feeds = it }; Field(name, { name = it.take(30) }, if (b?.twins == true) "Their names, if you like" else "Baby's name, if you like", Modifier.padding(top = 16.dp).fillMaxWidth())
        Btn("Go on to the time after", Modifier.fillMaxWidth().padding(top = 18.dp), "heart", h.period.c, h.period.ink) { buzz.confirm(); Her.born(day, cut == 1, feeds, name); close(); Say.it(if (name.isBlank()) "All the best for you both" else "All the best for you and ${name.trim()}") } } }

/** A pregnancy that ended without a birth, or was set up by mistake. Few words, and nothing that cheers. */
@Composable
internal fun EndedSheet() { val p = pal; val ctx = androidx.compose.ui.platform.LocalContext.current; val close = LocalClose.current; val now = Hub.now; val b = Her.bump; var day by remember { mutableIntStateOf(now) }; var pick by remember { mutableIntStateOf(0) }
    Tall("The pregnancy has ended") { Pick("It ended", "A loss, or a decision", pick == 0) { pick = 0 }; Spacer(Modifier.height(8.dp)); Pick("It was set up by mistake", "Then it is taken out as if it had never been there", pick == 1) { pick = 1 }
        if (pick == 0) { T("We are sorry. You do not have to write anything down here. With the day, this page can go back to your cycle.", 14, 400, p.ink2, Modifier.padding(top = 16.dp, bottom = 12.dp)); DatePick(day, b?.began ?: (now - 300), now) { day = it }
            FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("What happens now", icon = "book") { open("loss") }; SoftBtn("Talk to somebody: 14416", icon = "phone") { dial(ctx, "14416") } } }
        Btn(if (pick == 0) "Go back to my cycle" else "Take it out", Modifier.fillMaxWidth().padding(top = 18.dp), fill = p.ink, ink = p.bg) { if (pick == 0) Her.lost(day) else Her.mistake(); close() } } }
