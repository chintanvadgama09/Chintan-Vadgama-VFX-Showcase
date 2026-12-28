package cvapps.startrack.cycle

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import cvapps.startrack.ui.*

/** The tab. What is on it depends on what the section is used for. */
@Composable
fun CycleTab() { if (!Her.ready) return; rememberBook(); val active = LocalActive.current.value; LaunchedEffect(HerSync.linked, active) { if (active && HerSync.linked) HerSync.ask() }; Locked { if (!Her.setup.done) Hello() else when (Her.setup.way) { Way.Bump -> BumpHome(); Way.After -> AfterHome(); else -> CycleHome() } } }

@Composable
internal fun Head(title: String = "Cycle", right: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Fit(title, 28, 750, m = Modifier.weight(1f)); right()
    IcoBtn("book", "Library") { go(At.Library()) }; IcoBtn("shield", "Privacy and reminders") { go(At.More()) } }
internal val PAD = Modifier.fillMaxWidth().padding(horizontal = 16.dp)

/** Following the cycle, trying for a baby, and the years in which it changes. */
@Composable
private fun CycleHome() { val s = Her.story; val now = s.now; val adult = !Her.teen; val pat = Her.patterns; val flags = pat.flags; var at by remember(now) { mutableIntStateOf(now) }; val active = LocalActive.current.value; LaunchedEffect(active) { if (!active) at = now }
    val change = s.setup.way == Way.Change; val loose = s.setup.guard == Guard.Other || s.start == null
    LazyColumn(Modifier.fillMaxSize(), tabList(Tab.Cycle), pagePad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("top") { Head { if (at != now) SoftBtn("Today") { at = now } } }
        flags.filter { it.level >= 3 }.forEach { f -> item("f" + f.id) { FlagCard(f, PAD.reveal("f" + f.id, 0)) } }
        cloud()
        if (change && (s.quiet >= 2 || s.start == null) && s.last != null) item("quiet") { QuietCard(s, PAD.spot("cycle").reveal("ring", 0)) }
        else if (loose) item("none") { NoRing(s, PAD.spot("cycle").reveal("ring", 0)) }
        else item("ring") { RingCard(s, at, adult, PAD.spot("cycle").reveal("ring", 0)) { at = it } }
        item("ask") { AskBar(PAD.reveal("ask", 1)) }
        if (s.setup.way == Way.Baby && adult && s.eggs) item("baby") { ChanceCard(s, PAD.reveal("baby", 1)) }
        item("mood") { CheckIn(PAD.reveal("mood", 2)) }
        tablets()
        val next = ahead(s, adult, Her.visits).filter { it.day <= now + 60 }.take(4); if (next.isNotEmpty() && !(change && s.quiet >= 2)) item("next") { Coming(next, PAD.reveal("next", 3)) }
        item("tip") { TipOfDay(PAD.reveal("tip", 4)) }
        item("recent") { Recent(PAD.reveal("recent", 5)) }
        flags.filter { it.level < 3 }.take(3).forEach { f -> item("f" + f.id) { FlagCard(f, PAD.reveal("f" + f.id, 5)) } }
        pat.insights.firstOrNull()?.let { x -> item("insight") { InsightCard(x, pat.insights.size, PAD.reveal("insight", 6)) } }
        item("doors") { val soon = s.on != null || s.next?.let { it.start - now in 0..1 } == true; Doors(PAD.reveal("doors", 7), if (soon) listOf(door(Lesson.Cramps)) else if (change) listOf(door(Lesson.Change)) else emptyList()) }
        item("fine") { Fine(if (adult) "All dates ahead are estimates from what you wrote down. They are no diagnosis, and they cannot prevent a pregnancy." else "All dates ahead are estimates from what you wrote down. They are no diagnosis.", Modifier.padding(horizontal = 16.dp)) }
    }
}
/** The account has a locked copy that this phone has not opened yet. */
internal fun LazyListScope.cloud() { if (HerSync.there && !HerSync.on && !Her.own.alone) item("cloud") { Card(PAD, PaddingValues(16.dp), onClick = { go(At.Cloud()) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Badge("cloud", hue.early); Column(Modifier.weight(1f)) { T("Your cycle data is in your account", 15, 650); T("Open it on this phone with your password.", 13, 400, pal.ink2) }; Ico("next", 16.dp, pal.ink3) } } } }
/** What is due today, to tick off right here. */
internal fun LazyListScope.tablets() { val l = Her.tablets.filter { it.due(Hub.now) }; if (l.isNotEmpty()) item("tablets") { Card(PAD.reveal("tablets", 3), PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("pill", "For today") { More("Change") { go(At.Tablets()) } }; Spacer(Modifier.height(4.dp)); l.forEach { TabletRow(it, Hub.now) } } } }
@Composable internal fun More(label: String, onClick: () -> Unit) = T(label, 14, 600, pal.accentText, Modifier.tap(label, onClick = onClick).padding(vertical = 6.dp, horizontal = 4.dp), lines = 1)

// ── the ring ──
@Composable
private fun RingCard(s: Story, at: Int, adult: Boolean, m: Modifier, onAt: (Int) -> Unit) { val p = pal; val h = hue; val c = centre(s, at, adult); val now = s.now
    Card(m.animateContentSize(snappy()), PaddingValues(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 18.dp)) {
        Tame { CycleRing(s, at, adult, Modifier.widthIn(max = 400.dp).fillMaxWidth().align(Alignment.CenterHorizontally), onAt) { val ph = s.phase(at); val mk = s.mark(at); val tone = if (mk.period || mk.expected || s.anyDay && at == now) h.period else ph?.let { h.of(it) }
            Column(Modifier.fillMaxWidth(.62f).tap("Open this day", deep = true) { go(At.Day(min(at, now))) }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Fit(c.top, 13, 550, p.ink2); Fit(c.big, if (c.big.length > 9) 28 else 38, 750, m = Modifier.padding(top = 2.dp), align = TextAlign.Center, lh = 1.15f)
                Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { if (tone != null) Spacer(Modifier.size(9.dp).background(tone.c, CircleShape)); T(c.sub, 15, 600, align = TextAlign.Center, lines = 2) }
                if (c.foot.isNotEmpty()) Fit(c.foot, 13, 450, p.ink2, Modifier.padding(top = 4.dp), TextAlign.Center) } } }
        if (s.eggs) FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp), Arrangement.SpaceEvenly) { Phase.entries.forEach { x -> Key(x.short, Modifier.tap(x.label) { go(At.Phases(x)) }.padding(vertical = 6.dp, horizontal = 4.dp)) { drawCircle(h.of(x).c, 4.5f.dp.toPx()) } } }
        Box(Modifier.padding(top = 12.dp, start = 8.dp, end = 8.dp)) { if (at == now) PeriodButtons(s) else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (at < now) Btn("Open this day", Modifier.weight(1f), "edit", p.sunk, p.ink) { go(At.Day(at)) }; Btn("Back to today", Modifier.weight(1f), fill = p.sunk, ink = p.ink) { onAt(now) } } } }
}
private fun min(a: Int, b: Int) = if (a < b) a else b

/** "My period started", "It is over", and the question that is left open when nobody said so. */
@Composable
internal fun PeriodButtons(s: Story, m: Modifier = Modifier) { val p = pal; val h = hue; val buzz = rememberBuzz(); val now = s.now; val on = s.on; val last = s.last; var ending by remember(on?.start) { mutableStateOf(false) }
    fun end(d: Int) { buzz.confirm(); val undo = Her.finish(d); Say.it("Written down: it lasted ${days(d - (last?.start ?: d) + 1)}", "Undo") { undo() } }
    Column(m.fillMaxWidth().animateContentSize(snappy())) { when {
        on != null && ending -> { T("Which day was the last one?", 15, 600, m = Modifier.padding(start = 4.dp, bottom = 10.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SoftBtn("Today", Modifier.weight(1f), tall = true) { end(now) }; if (on.start < now) SoftBtn("Yesterday", Modifier.weight(1.2f), tall = true) { end(now - 1) }; SoftBtn("Other", Modifier.weight(1f), tall = true) { ending = false; go(At.Month(tick = true)) } } }
        on != null && on.open -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Flow today", Modifier.weight(1.25f), "drop", h.period.c, h.period.ink) { go(At.Day(now)) }; SoftBtn("It is over", Modifier.weight(1f), tall = true) { buzz.tick(); ending = true } }
        on != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SoftBtn("It is still going on", Modifier.weight(1f), tall = true) { buzz.confirm(); Her.periods(Her.periods.map { if (it.start == on.start) Period(it.start) else it }) } }
        s.ask && last != null -> { T("Is your period over? It began on ${mid(last.start)}.", 15, 600, m = Modifier.padding(start = 4.dp, bottom = 10.dp)); val e = s.endOf(last)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Yes, after ${days(e - last.start + 1)}", Modifier.weight(1.4f), fill = h.period.c, ink = h.period.ink) { end(e) }; SoftBtn("Other", Modifier.weight(1f), tall = true) { go(At.Month(tick = true)) } }
            SoftBtn("It is still going on", Modifier.fillMaxWidth().padding(top = 8.dp)) { go(At.Day(now)) } }
        else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Btn("My period started", Modifier.weight(1f), "drop", h.period.c, h.period.ink) { buzz.confirm(); val undo = Her.begin(now); Say.it("Day 1. Take it easy today", "Undo") { undo() } }; IcoBtn("calendar", "It started on another day", size = 54.dp, fill = p.sunk) { go(At.Month(tick = true)) } } } } }

/** Without a rhythm to follow: nothing written down yet, a long time ago, or a kind of birth control that stops it. */
@Composable
private fun NoRing(s: Story, m: Modifier) { val p = pal; val h = hue; val last = s.last
    Card(m, PaddingValues(20.dp)) { Badge("cycle", h.period, 52.dp)
        if (s.setup.guard == Guard.Other && last != null) { T("Day ${s.now - last.start + 1}", 30, 750, m = Modifier.padding(top = 12.dp)); T("since your last bleeding began. With an injection, an implant or a hormonal coil it follows no rhythm, so there is no forecast. It can get rare or stop, and that is not harmful.", 14, 400, p.ink2, Modifier.padding(top = 2.dp)) }
        else { T(if (last == null) "When did your last period start?" else "It has been a while", 22, 700, m = Modifier.padding(top = 12.dp)); T(if (last == null) "Tick its days in the calendar. With one date the forecast begins, and with every cycle it gets better." else "Your last period began on ${mid(last.start)}. If there were others since then, tick them in the calendar.", 14, 400, p.ink2, Modifier.padding(top = 4.dp)) }
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp)) { Btn("Open calendar", Modifier.weight(1f), "calendar", h.period.c, h.period.ink) { go(At.Month(tick = true)) } }
        Spacer(Modifier.height(8.dp)); if (s.on == null) SoftBtn("It started today", Modifier.fillMaxWidth(), "drop") { val undo = Her.begin(s.now); Say.it("Day 1. Take it easy today", "Undo") { undo() } } else PeriodButtons(s) } }

// ── what is under it ──
@Composable
internal fun AskBar(m: Modifier) { val p = pal; val a = rememberAnchor()
    Row(m.anchor(a).tap("Ask the assistant") { go(At.Chat(), a.rect) }.clip(CircleShape).background(p.card).padding(start = 18.dp, end = 6.dp).height(56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico("sparkle", 21.dp, hue.late.text, w = 2.1f); Fit(when (Her.setup.way) { Way.Bump -> "Ask about you and your baby\u2026"; Way.After -> "Ask about healing, feeding, sleep\u2026"; Way.Change -> "Ask about hot flushes, sleep\u2026"; Way.Baby -> "Ask about fertile days, tests\u2026"; else -> "Ask about your cycle, food, pain\u2026" }, 15, 450, p.ink2, Modifier.weight(1f), least = .8f); IcoBtn("mic", "Ask by voice", fill = p.sunk) { go(At.Chat(speak = true), a.rect) } } }

/** Five faces, and the signs that are most likely today. One tap each. */
@Composable
internal fun CheckIn(m: Modifier) { val p = pal; val now = Hub.now; val l = Her.day(now); val buzz = rememberBuzz(); val way = Her.setup.way; val pat = Her.patterns
    // The order stays put while somebody is tapping.
    // While a cycle is followed they come from its pattern, otherwise from what was noted lately.
    val signs = remember(now, way) { val own = if (way == Way.Track || way == Way.Baby) runCatching { pat.soon(now).map { it.code } }.getOrDefault(emptyList()) + pat.traces.take(4).map { it.code } else (now - 13..now).flatMap { Her.logs[it]?.signs?.keys ?: emptySet() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(4).map { it.key }; (l.signs.keys + own + Sign.first(way).map { it.code }).distinct().filter { c -> Sign.of(c)?.adult != true || !Her.teen }.take(6) }
    Card(m, PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 16.dp)) { Cap("mood", "How are you today?") { More("More") { go(At.Day(now)) } }
        Faces(l.mood, Modifier.padding(top = 10.dp, end = 4.dp)) { v -> buzz.tick(); Her.put(now, l.copy(mood = if (l.mood == v) 0 else v)) }
        FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { signs.forEach { c -> SignChip(c, l.signs[c] ?: 0) { Her.put(now, Her.day(now).with(c, it)) } } } } }
@Composable internal fun Faces(at: Int, m: Modifier = Modifier, onPick: (Int) -> Unit) = Tame { Row(m.fillMaxWidth(), Arrangement.SpaceBetween) { for (v in 1..5) Column(Modifier.tap(MOODS[v], deep = true) { onPick(v) }.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) { Face(v, 46.dp, at == 0 || at == v); T(MOODS[v], 12, if (at == v) 700 else 500, if (at == v) pal.ink else pal.ink2, Modifier.padding(top = 5.dp), lines = 1) } } }

/** A small leaf of a calendar. */
@Composable internal fun DateTile(d: Int, tone: Tone?, m: Modifier = Modifier) = Column(m.size(46.dp, 50.dp).clip(R12).background(tone?.soft ?: pal.sunk), Arrangement.Center, Alignment.CenterHorizontally) { Fit("${d.date().dayOfMonth}", 18, 700, tone?.text ?: pal.ink, lh = 1.1f); Fit(d.date().format(MON), 11, 600, tone?.text ?: pal.ink2, lh = 1.1f) }
internal fun Hues.next(k: Char): Tone = when (k) { 'p' -> period; 'f', 'o' -> egg; else -> early }
@Composable
private fun Coming(l: List<Next>, m: Modifier) { val p = pal; val h = hue; val now = Hub.now
    Card(m, PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("calendar", "What comes next") { More("Calendar") { go(At.Month()) } }
        l.forEach { x -> Row(Modifier.fillMaxWidth().tap(x.title) { if (x.kind == 'v') go(At.Visits()) else go(At.Month(x.day)) }.padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { DateTile(x.day, h.next(x.kind)); Column(Modifier.weight(1f)) { T(x.title, 15, 650, lines = 2); T(x.text, 13, 400, p.ink2, lines = 3) }; T(away(x.day - now), 13, 600, p.ink2, lines = 1) } } } }

/** One thing that fits today: to the part of the cycle, the week of the pregnancy, or the time after it. */
@Composable
internal fun TipOfDay(m: Modifier) { val b = rememberBook(); val me = Her.me; val on = Shelf.ask?.on(me) ?: return; val t = b.tip(on, me.now, me.adult) ?: b.tip("none", me.now, me.adult) ?: return; val h = hue; val tone = if (me.pregnant || me.s.setup.way == Way.After) h.early else h.of(me.s.phase)
    Card(m, PaddingValues(16.dp), tone.soft, onClick = { open(t.topic) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Ico(t.icon, 22.dp, tone.text, w = 2.1f); Column(Modifier.weight(1f)) { T("For today", 12, 650, tone.text); T(t.title, 15, 650, m = Modifier.padding(top = 1.dp)); T(t.text, 14, 400, pal.ink2, Modifier.padding(top = 2.dp)) } } } }

/** The signs of the last seven days, a dot for each day. The bigger the dot, the stronger it was. */
@Composable
internal fun Recent(m: Modifier) { val p = pal; val h = hue; val now = Hub.now; val logs = Her.logs; val week = (now - 6..now).toList(); val top = remember(logs, now) { week.flatMap { logs[it]?.signs?.keys ?: emptySet() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key } }; val moods = week.map { logs[it]?.mood ?: 0 }
    Card(m, PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 16.dp)) { Cap("pattern", "The last seven days") { More("Patterns") { go(At.Signs()) } }
        if (top.isEmpty() && moods.all { it == 0 }) T("Nothing written down yet. A tap a day is enough to find patterns after two or three cycles.", 14, 400, p.ink2, Modifier.padding(top = 6.dp, end = 4.dp))
        else { @Composable fun line(name: String, what: String, onClick: () -> Unit, cell: @Composable (Int) -> Unit) = Row(Modifier.fillMaxWidth().tap(name, onClick = onClick).semantics { contentDescription = what }.height(34.dp), verticalAlignment = Alignment.CenterVertically) { Fit(name, 14, 550, m = Modifier.weight(1f).padding(end = 8.dp)); week.indices.forEach { i -> Box(Modifier.size(26.dp), Alignment.Center) { cell(i) } } }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { Spacer(Modifier.weight(1f)); week.forEach { d -> Box(Modifier.width(26.dp), Alignment.Center) { T("MTWTFSS"[d.date().dayOfWeek.value - 1].toString(), 12, 600, if (d == now) p.ink else p.ink3) } } }
            if (moods.any { it > 0 }) line("Mood", "Mood on ${moods.count { it > 0 }} of seven days", { go(At.Signs(true)) }) { i -> if (moods[i] > 0) Face(moods[i], 21.dp) else Spacer(Modifier.size(4.dp).background(p.line, CircleShape)) }
            top.forEach { c -> line(Sign.label(c), "${Sign.label(c)} on ${week.count { d -> (logs[d]?.signs?.get(c) ?: 0) > 0 }} of seven days", { go(At.Sign(c)) }) { i -> val v = logs[week[i]]?.signs?.get(c) ?: 0; Spacer(Modifier.size(20.dp).drawBehind { if (v == 0) drawCircle(p.line, 2.dp.toPx()) else drawCircle(h.late.c, (3f + 2f * v).dp.toPx(), alpha = .5f + .1666f * v) }) } } } } }

@Composable
private fun InsightCard(x: Insight, n: Int, m: Modifier) { val p = pal
    Card(m, PaddingValues(16.dp), onClick = { go(At.Signs()) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Badge(x.icon, hue.late); Column(Modifier.weight(1f)) { T(x.title, 15, 650, lines = 2); T(x.text, 13, 400, p.ink2, lines = 4); if (n > 1) T("${n - 1} more", 13, 600, p.accentText, Modifier.padding(top = 4.dp)) }; Ico("next", 16.dp, p.ink3) } } }

@Composable
internal fun Tile(icon: String, title: String, sub: String, tone: Tone?, m: Modifier, onClick: () -> Unit) = Column(m.tap(title, onClick = onClick).clip(R24).background(pal.card).padding(16.dp)) { val n = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) 2 else 1; Badge(icon, tone, 38.dp); Fit(title, 15, 650, m = Modifier.padding(top = 12.dp), lines = n); Fit(sub, 13, 400, pal.ink2, lines = n, least = .8f) }
internal class Door(val icon: String, val title: String, val sub: String, val tone: Tone?, val at: () -> At)
/** Everything else in the section, two in a row. */
@Composable
internal fun Doors(m: Modifier, first: List<Door> = emptyList()) { val h = hue; val s = Her.story; val way = s.setup.way; val b = Shelf.book; val adult = !Her.teen; val now = s.now; val cycles = way != Way.Bump && way != Way.After
    val l = buildList { addAll(first)
        if (way == Way.Change) add(Door("sun", "Pre-menopause", if (s.quiet > 0) "${s.quiet} months without a period" else "What changes now", h.late) { At.Change() })
        if (cycles) { add(Door("calendar", "Calendar", "All your dates", h.period) { At.Month() })
            if (adult && s.eggs) add(Door("egg", "Fertile days", s.fertile?.let { if (now in it) "Now" else if (it.first > now) "From ${dayMonth(it.first)}" else "Signs and planning" } ?: "Signs and planning", h.egg) { At.Fertile() })
            add(Door("cycle", "Phases", s.phase?.label ?: "What happens when", h.early) { At.Phases() }) }
        add(Door("pattern", "Symptoms and moods", if (Her.patterns.traces.isEmpty()) "Patterns over time" else "${Her.patterns.traces.size} kinds noted", h.late) { At.Signs() })
        if (cycles) add(Door("clock", "History", s.average?.let { "$it days on average" } ?: "Past periods", h.period) { At.Past() })
        if (adult && (way == Way.Bump || way == Way.After || way == Way.Change)) add(Door("move", "Pelvic floor", "Three minutes, guided", h.period) { At.Pace(Pace.Floor) })
        add(Door("calm", "Breathe", "Six breaths a minute", h.early) { At.Pace(Pace.Breathe) })
        add(Door("note", "Journal", Her.logs.filter { it.value.note.isNotBlank() }.keys.maxOrNull()?.let { "Last: ${away(it - now)}" } ?: "Write a few lines", h.early) { At.Journal() })
        add(Door("shield", "Health records", if (Her.records.isEmpty()) "Values, scans, vaccines" else "${Her.records.size} kept", h.egg) { At.Journal(true) })
        add(Door("calendar", "Appointments", Her.visits.firstOrNull { !it.done && it.day >= now }?.let { away(it.day - now).cap() } ?: "None planned", h.early) { At.Visits() })
        add(Door("pill", "Tablets", if (Her.tablets.isEmpty()) "Pill, iron, vitamins" else "${Her.tablets.size} on your list", h.late) { At.Tablets() })
        add(Door("book", "Library", "${b.topics.count { adult || !it.adult }} answers", h.egg) { At.Library() })
        add(Door("up2", "For your doctor", "A report as PDF", h.period) { At.Report() }) }
    Column(m, Arrangement.spacedBy(12.dp)) { l.chunked(2).forEach { r -> Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) { r.forEach { d -> Tile(d.icon, d.title, d.sub, d.tone, Modifier.weight(1f).fillMaxHeight()) { go(d.at()) } }; if (r.size == 1) Spacer(Modifier.weight(1f)) } } } }

// ── before the first questions ──
@Composable
private fun Hello() { val p = pal; val h = hue
    LazyColumn(Modifier.fillMaxSize(), tabList(Tab.Cycle), pagePad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("top") { Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) { T("Cycle", 28, 750) } }
        cloud()
        item("hello") { Card(PAD.spot("cycle").reveal("hello", 0), PaddingValues(20.dp)) { Demo(Modifier.align(Alignment.CenterHorizontally)); T("Know your body's rhythm", 24, 750, m = Modifier.padding(top = 14.dp), align = TextAlign.Center); 
            T(if (Her.teen) "Your period, how you feel, and answers to the questions one does not always want to ask." else "Your period, your fertile days, a pregnancy or the years when it all changes, and answers to your questions.", 15, 400, p.ink2, Modifier.padding(top = 6.dp))
            Btn("Set it up, one minute", Modifier.fillMaxWidth().padding(top = 18.dp), fill = h.period.c, ink = h.period.ink) { go(At.Start()) } } }
        item("why") { Card(PAD.reveal("why", 1), PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 8.dp)) {
            listOf(Triple("lock", "Only yours", "Everything stays on this phone. Friends never see any of it, and there is no company behind it that could."), Triple("pattern", "It learns you", "Forecasts, patterns and hints come from your own days, not from an average woman."), Triple("sparkle", "It answers", "Ask in your own words, also without internet. ${Shelf.book.topics.count { !Her.teen || !it.adult }.let { if (it == 0) "Many" else "$it" }} subjects, checked against doctors' guidelines.")).forEach { (i, t, x) -> Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp)) { Badge(i, if (i == "lock") h.early else if (i == "pattern") h.late else h.egg); Column(Modifier.weight(1f)) { T(t, 15, 650); T(x, 13, 400, p.ink2) } } } } }
    }
}
/** The ring with a made-up cycle, to show what it will look like. */
@Composable
private fun Demo(m: Modifier) { val h = hue; val p = pal; val e = rememberEnter("demo", 1800)
    Spacer(m.size(190.dp).drawBehind { val r = size.width / 2 - 14.dp.toPx(); val n = 28
        for (i in 0 until n) { val g = stagger(e.value, i, n, .5f); val t = when (i) { in 0..4 -> h.period; in 5..11 -> h.early; in 12..14 -> h.egg; else -> h.late }; drawCircle(t.c, 7.dp.toPx() * g, round(center, r, -90f + 360f / n * (i + .5f)), alpha = if (i <= 9) 1f else .45f) }
        val o = round(center, r, -90f + 360f / n * (9.5f * e.value)); drawCircle(p.card, 14.dp.toPx(), o); drawCircle(h.early.c, 11.5f.dp.toPx(), o); starShape(h.early.ink, o, 24.dp.toPx()); icon("drop", h.period.c, 44.dp.toPx(), center - Offset(22.dp.toPx(), 22.dp.toPx()), fill = true, alpha = e.value) }) }
