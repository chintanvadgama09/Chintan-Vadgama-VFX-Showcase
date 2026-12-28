package cvapps.startrack.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import cvapps.startrack.ui.*
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

// The time after a birth, and the years in which the cycle changes and ends.

/** A part of the way back after a birth. [to] is its last day, counted from 0 on the day of birth. */
internal class Stage(val to: Int, val span: String, val name: String, val text: String, val topic: String)
internal val STAGES = listOf(
    Stage(2, "Day 1 to 3", "Arriving", "The bleeding is strong and red, and the womb cramps when you feed. That is how it shrinks. Milk comes in around the third day. Rest, drink, and let others do everything else.", "afterbirth"),
    Stage(13, "Day 4 to 14", "Resting", "The bleeding gets less and browner. Crying for no reason is common now, and it passes by itself within two weeks.", "blues"),
    Stage(41, "Week 3 to 6", "Healing", "The bleeding stops after two to six weeks. Short walks and the pelvic floor are all the sport you need.", "afterbirth"),
    Stage(83, "Week 7 to 12", "Building up", "After the check at six weeks you can slowly begin with sport again. Running and jumping come last.", "pelvic"),
    Stage(182, "Month 4 to 6", "Finding a rhythm", "Some lose a lot of hair now. That is the hormones, and it grows back. If you breastfeed, keep eating more.", "feeding"),
    Stage(Int.MAX_VALUE, "From month 7", "Strong again", "Periods often come back when the baby drinks less. Iron and sleep are worth a look now.", "backperiod"))
internal fun stage(days: Int) = STAGES.first { days <= it.to }

/** Something to have done after a birth: her own check-ups after the WHO's plan, and the baby's vaccines after India's (March 2026). */
internal class Due(val id: String, val title: String, val text: String, val from: Int, val to: Int)
internal fun mother(birth: Int) = listOf(
    Due("post3", "Check-up in the first three days", "Bleeding, blood pressure, temperature, and how feeding goes", birth, birth + 3),
    Due("post14", "Check-up in the second week", "The wound or stitches, feeding, and how you feel", birth + 7, birth + 14),
    Due("post42", "Check-up after six weeks", "Healing, blood pressure, iron, mood, birth control and when to start sport. After sugar in the pregnancy also a sugar test", birth + 42, birth + 56))
internal fun shots(birth: Int) = birth.date().let { b -> fun months(n: Long) = b.plusMonths(n).toEpochDay().toInt()
    listOf(Due("vax0", "At birth", "BCG, polio drops, hepatitis B", birth, birth + 1), Due("vax6", "At 6 weeks", "Five-in-one, polio drops and injection, rotavirus, pneumonia", birth + 42, birth + 56), Due("vax10", "At 10 weeks", "Five-in-one, polio drops, rotavirus", birth + 70, birth + 84), Due("vax14", "At 14 weeks", "Five-in-one, polio drops and injection, rotavirus, pneumonia", birth + 98, birth + 112),
        Due("vax9", "At 9 months", "Measles and rubella, pneumonia booster, vitamin A", months(9), months(12)), Due("vax16", "At 16 months", "Measles and rubella again, and boosters", months(16), months(24))) }

/** "6 weeks + 2 days", and months later on. */
internal fun old(from: Int, now: Int): String { val d = now - from; val m = java.time.Period.between(from.date(), now.date()).toTotalMonths().toInt(); return when { d < 14 -> "Day ${d + 1}"; d < 84 -> "${d / 7} weeks" + (if (d % 7 == 0) "" else " + ${days(d % 7)}"); m < 24 -> "$m months"; else -> "${m / 12} years" } }

@Composable
internal fun AfterHome() { val b = Her.birth; val now = Hub.now; val h = hue; val flags = Her.patterns.flags; val s = Her.story
    LazyColumn(Modifier.fillMaxSize(), tabList(Tab.Cycle), pagePad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("top") { Head("After the birth") }
        if (b == null) { cloud(); item("none") { Card(PAD) { Badge("baby", h.early, 52.dp); T("When was your baby born?", 22, 700, m = Modifier.padding(top = 12.dp)); T("The first weeks are counted from that day.", 14, 400, pal.ink2, Modifier.padding(top = 4.dp, bottom = 16.dp)); Btn("Set the date", Modifier.fillMaxWidth(), "calendar", h.early.c, h.early.ink) { go(At.Start(Way.After)) } } }; item("doors") { Doors(PAD) }; return@LazyColumn }
        flags.filter { it.level >= 3 }.forEach { f -> item("f" + f.id) { FlagCard(f, PAD.reveal("f" + f.id, 0)) } }
        cloud()
        item("way") { Healing(b, PAD.spot("cycle").reveal("way", 0)) }
        if (s.last?.let { it.start > b.over + 42 } == true) item("back") { Card(PAD, PaddingValues(18.dp), h.period.soft) { T("Your period is back", 17, 700, h.period.text); T("Shall this section follow your cycle again? The time after the birth stays in your calendar.", 14, 400, m = Modifier.padding(top = 2.dp, bottom = 12.dp)); Btn("Follow my cycle", icon = "cycle", fill = h.period.c, ink = h.period.ink) { Her.way(Way.Track); Say.it("Welcome back to your cycle") } } }
        item("ask") { AskBar(PAD.reveal("ask", 1)) }
        item("mood") { CheckIn(PAD.reveal("mood", 2)) }
        tablets()
        item("next") { NextDue(b, PAD.reveal("next", 3)) }
        item("tip") { TipOfDay(PAD.reveal("tip", 4)) }
        item("recent") { Recent(PAD.reveal("recent", 5)) }
        flags.filter { it.level < 3 }.take(3).forEach { f -> item("f" + f.id) { FlagCard(f, PAD.reveal("f" + f.id, 5)) } }
        item("doors") { Doors(PAD.reveal("doors", 6), listOf(Door("leaf", "The way back", "Healing, checks, vaccines", h.early) { At.After() }, door(Lesson.After, "First yoga"))) }
        item("fine") { Fine("Six weeks are for healing, not for getting back into shape. When something feels wrong, call.", Modifier.padding(horizontal = 16.dp)) }
    }
}

/** How long it has been, and which part of the way back this is. */
@Composable
private fun Healing(b: Bump, m: Modifier) { val p = pal; val h = hue; val now = Hub.now; val d = (now - b.over).coerceAtLeast(0); val x = stage(d); val weeks = d < 84; val part = if (weeks) d / 84f else (d / 365.25f).coerceAtMost(1f)
    Card(m, PaddingValues(18.dp), onClick = { go(At.After()) }) { Fit(old(b.over, now), 30, 750); T("since " + (if (b.name.isNotBlank()) "${b.name} was born" else if (b.twins) "your babies were born" else "your baby was born"), 14, 500, p.ink2)
        Twelve(part, h.early, Modifier.padding(top = 14.dp), if (weeks) "${d / 7} of 12 weeks" else "${(part * 12).toInt()} of 12 months"); Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) { T("birth", 12, 500, p.ink3); T(if (weeks) "12 weeks" else "a year", 12, 500, p.ink3) }
        T(x.name, 17, 700, h.early.text, Modifier.padding(top = 12.dp)); T(x.text, 15, 400, m = Modifier.padding(top = 2.dp), lh = 1.42f)
        if (d > 42 && Her.story.last?.let { it.start > b.over + 42 } != true) Row(Modifier.padding(top = 14.dp)) { val buzz = rememberBuzz(); SoftBtn("My period is back", icon = "drop") { buzz.confirm(); val undo = Her.begin(now); Say.it("Written down", "Undo") { undo() } } } } }

/** Twelve weeks or months in a row, with a star where today is. */
@Composable
private fun Twelve(part: Float, tone: Tone, m: Modifier, label: String) { val p = pal; val e = rememberEnter("twelve", 1100)
    Spacer(m.fillMaxWidth().height(28.dp).semanticsLabel(label).drawBehind { val gap = 4.dp.toPx(); val w = (size.width - 11 * gap) / 12; val hh = 9.dp.toPx(); val y = center.y - hh / 2; val at = part * e.value * 12
        for (i in 0..11) { val x = i * (w + gap); val r = CornerRadius(hh / 2); drawRoundRect(p.sunk, Offset(x, y), Size(w, hh), r); val f = (at - i).coerceIn(0f, 1f); if (f > 0) clipRect(right = x + w * f) { drawRoundRect(tone.c, Offset(x, y), Size(w, hh), r) } }
        val o = Offset((size.width * at / 12).coerceIn(13.dp.toPx(), maxOf(13.dp.toPx(), size.width - 13.dp.toPx())), center.y); drawCircle(p.card, 13.dp.toPx(), o); drawCircle(tone.c, 10.5f.dp.toPx(), o); starShape(tone.ink, o, 21.dp.toPx()) }) }

@Composable
private fun NextDue(b: Bump, m: Modifier) { val p = pal; val h = hue; val now = Hub.now; val done = Her.checks
    val l = (mother(b.over).map { it to false } + shots(b.over).map { it to true }).filter { (x, baby) -> x.id !in done && now <= x.to + (if (baby) 90 else 7) }.sortedBy { it.first.from }.take(3); val v = Her.visits.filter { !it.done && it.day >= now }.take(2)
    Card(m, PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("check", "What comes next", h.early) { More("All") { go(At.After()) } }
        v.forEach { x -> Row(Modifier.fillMaxWidth().tap(x.title) { go(At.Visits()) }.padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { DateTile(x.day, h.early); Column(Modifier.weight(1f)) { T(x.title.ifBlank { "Appointment" }, 15, 650, lines = 2); T(clock(x.min), 13, 400, p.ink2, lines = 1) }; T(away(x.day - now), 13, 600, p.ink2, lines = 1) } }
        if (l.isEmpty() && v.isEmpty()) T("Nothing for now.", 14, 400, p.ink2, Modifier.padding(vertical = 8.dp))
        l.forEach { (x, baby) -> val due = now >= x.from; Row(Modifier.fillMaxWidth().tap(x.title) { go(At.After()) }.padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { DateTile(x.from, if (due) h.period else null); Column(Modifier.weight(1f)) { T(if (baby) "Vaccines ${x.title.replaceFirstChar { c -> c.lowercase() }}" else x.title, 15, 650, lines = 3); T(x.text, 13, 400, p.ink2) }; T(if (now > x.to) "open" else if (due) "now" else away(x.from - now), 13, 600, if (due) h.period.text else p.ink2, lines = 1) } } } }

/** Everything about the time after the birth on one page. */
@Composable
internal fun AfterPage() { val p = pal; val close = LocalClose.current; val h = hue; val b = Her.birth; val now = Hub.now; val book = rememberBook(); val done = Her.checks
    Leaf("The way back") { if (b == null) return@Leaf; val d = now - b.over; val here = stage(d)
        item("path") { Card(Modifier.fillMaxWidth()) { STAGES.forEachIndexed { i, x -> val past = d > x.to; val on = x === here; Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).tap(x.name) { open(x.topic) }, Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.width(26.dp).fillMaxHeight().drawBehind { val o = Offset(center.x, 13.dp.toPx()); if (i < STAGES.lastIndex) drawLine(if (past) h.early.c else p.line, Offset(center.x, o.y), Offset(center.x, size.height + o.y), 2.5f.dp.toPx()); if (on) { drawCircle(h.early.c, 13.dp.toPx(), o); starShape(h.early.ink, o, 24.dp.toPx()) } else { drawCircle(p.card, 9.dp.toPx(), o); if (past) drawCircle(h.early.c, 6.5f.dp.toPx(), o) else drawCircle(p.line, 6.dp.toPx(), o, style = Stroke(2.5f.dp.toPx())) } })
            Column(Modifier.weight(1f).padding(top = 1.dp, bottom = if (i < STAGES.lastIndex) 18.dp else 0.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { T(x.name, 16, if (on) 750 else 600, if (on) h.early.text else p.ink, Modifier.weight(1f), lines = 2); T(x.span, 13, 550, p.ink2, lines = 1) }; T(x.text, 14, 400, if (on) p.ink else p.ink2, Modifier.padding(top = 2.dp)) } } } } }
        item("mine") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 8.dp)) { Cap("heart", "Your check-ups", h.period, Modifier.padding(end = 10.dp)); mother(b.over).forEach { x -> Tick(x.title, "${span(x.from, x.to)}. ${x.text}", x.id in done, tone = h.period) { Her.check(x.id) } } } }
        item("shots") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 8.dp)) { Cap("shield", if (b.twins) "The babies' vaccines" else (if (b.name.isBlank()) "The baby" else b.name) + "\u2019s vaccines", h.early, Modifier.padding(end = 10.dp)) { More("More") { open("babyvax") } }; shots(b.over).forEach { x -> Tick(x.title, "From ${mid(x.from)}. ${x.text}", x.id in done) { Her.check(x.id) } }
            T("India\u2019s plan of 2026, free at every government health centre. Your doctor may add some.", 13, 400, p.ink2, Modifier.padding(top = 6.dp, bottom = 8.dp, end = 10.dp)) } }
        item("floor") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 5.dp)) { Lead("move", "Pelvic floor", "Three minutes, guided", h.period) { go(At.Pace(Pace.Floor)) }; Lead("calm", "Breathe", "Six breaths a minute, for a hard moment", h.late) { go(At.Pace(Pace.Breathe)) }; Lead("leaf", Lesson.After.title, if (b.cut && d < Gentle.REST) "After your check at six weeks" else "Neck, shoulders and back, ten minutes", h.early) { go(At.Class(Lesson.After)) } } }
        book["afterdanger"]?.let { t -> item("danger") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp), p.warn.copy(alpha = .14f)) { Cap("warn", "Call on the same day when"); t.points.forEach { Point(it, null) }; FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Call("Ambulance", "108"); Call("Somebody to talk to", "14416") } } } }
        item("read") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 5.dp)) { book.of("after", !Her.teen).filter { it.id != "afterdanger" && (it.id != "caesarean" || b.cut) }.forEach { t -> Lead("book", t.title, t.short, h.egg, brief = true) { open(t.id) } } } }
        item("cycle") { SoftBtn("Follow my cycle again", Modifier.fillMaxWidth(), "cycle", tall = true) { Her.way(Way.Track); close(); Say.it("You can come back here any time, under the shield") } }
        item("fine") { Fine("After the WHO's plan for care after birth and India's national plan for vaccines.") } } }

// ── pre-menopause ──
/** The months without a period as a ring of twelve. When it is full, the last one was the menopause. */
@Composable
internal fun QuietCard(s: Story, m: Modifier) { val p = pal; val h = hue; val n = s.quiet; val full = n >= 12; val e = rememberEnter("quiet", 1200); val since = s.last?.let { s.now - s.endOf(it) } ?: 0
    Card(m, PaddingValues(18.dp)) {
        Box(Modifier.widthIn(max = 260.dp).fillMaxWidth(.72f).aspectRatio(1f).align(Alignment.CenterHorizontally).semanticsLabel("$n of 12 months without a period").drawBehind { val k = 13.dp.toPx(); val r = size.minDimension / 2 - 15.dp.toPx(); val box = Offset(center.x - r, center.y - r); val sz = Size(2 * r, 2 * r); val at = (since / 30.44f).coerceAtMost(12f) * e.value
            for (i in 0..11) { val a = i * 30f - 90 + 6.5f; drawArc(p.sunk, a, 17f, false, box, sz, style = Stroke(k, cap = StrokeCap.Round)); val f = (at - i).coerceIn(0f, 1f); if (f > .05f) drawArc(h.late.c, a, 17f * f, false, box, sz, style = Stroke(k, cap = StrokeCap.Round)) }
            if (!full) { val o = round(center, r, at * 30 - 90); drawCircle(p.card, 14.dp.toPx(), o); drawCircle(h.late.c, 11.5f.dp.toPx(), o); starShape(h.late.ink, o, 23.dp.toPx()) } }, Alignment.Center) { Tame { Column(horizontalAlignment = Alignment.CenterHorizontally) { T("$n", 48, 750, lines = 1, lh = 1.1f); T(if (n == 1) "month" else "months", 15, 600, lines = 1); Fit("without a period", 13, 450, p.ink2) } } }
        T(if (full) "Twelve months and more: your last period was the menopause." else "After twelve months in a row the last one was the menopause. A new period starts the count again.", 14, 400, p.ink2, Modifier.fillMaxWidth().padding(top = 14.dp), TextAlign.Center)
        if (full) { T("Any bleeding from now on belongs in front of a doctor, even a few drops.", 14, 600, m = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), align = TextAlign.Center); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SoftBtn("Why?", Modifier.weight(.7f), tall = true) { open("afterbleed") }; SoftBtn("I am bleeding", Modifier.weight(1f), "drop", tall = true) { go(At.Day(s.now)) } } } else PeriodButtons(s, Modifier.padding(top = 14.dp)) } }

/** Where somebody seems to be on the way to the menopause: 0 still regular, 1 the lengths begin to differ, 2 periods are left out, 3 over. After STRAW+10. Null when it cannot be told. */
internal fun step(s: Story): Int? = when { s.last == null -> null; s.quiet >= 12 -> 3; s.setup.guard.stops -> null; s.now - (s.last?.start ?: s.now) >= 60 || s.cycles.takeLast(8).any { it.length in 60..364 } -> 2; s.good.size < 3 -> null; s.good.take(6).map { it.length }.zipWithNext().count { (a, b) -> kotlin.math.abs(a - b) >= 7 } >= 2 -> 1; else -> 0 }

@Composable
internal fun ChangePage() { val p = pal; val h = hue; val s = Her.story; val now = s.now; val book = rememberBook(); val adult = !Her.teen; val logs = Her.logs; val year = now.date().year
    Leaf("Pre-menopause", { IcoBtn("note", "Write down today") { go(At.Day(now)) } }) {
        if (s.quiet >= 2) item("quiet") { QuietCard(s, Modifier.fillMaxWidth()) }
        item("where") { val at = step(s); Card(Modifier.fillMaxWidth()) { Cap("sun", "Where you seem to be", h.late)
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(6.dp)) { listOf("Regular", "Differs", "Left out", "Over").forEachIndexed { i, x -> val on = at == i; Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Spacer(Modifier.fillMaxWidth().height(26.dp).drawBehind { val hh = 8.dp.toPx(); drawRoundRect(if (at != null && i <= at) h.late.c else p.sunk, Offset(0f, center.y - hh / 2), Size(size.width, hh), CornerRadius(hh / 2)); if (on) { drawCircle(p.card, 13.dp.toPx(), center); drawCircle(h.late.c, 10.5f.dp.toPx(), center); starShape(h.late.ink, center, 21.dp.toPx()) } }); Fit(x, 12, if (on) 700 else 500, if (on) p.ink else p.ink2, Modifier.padding(top = 2.dp)) } } }
            T(when (at) { 0 -> "Your cycles are still regular. Signs such as hot flushes or bad sleep can begin before that changes."; 1 -> "From one cycle to the next the length differs by a week or more. That is how the first part usually begins."; 2 -> "There were 60 days or more between two periods. That is typical for the later part, often one to three years before the last one."; 3 -> "More than twelve months have passed since your last period."; else -> if (s.setup.guard.stops) "The pill, an injection or a hormonal coil makes its own rhythm, so your bleeding does not show it." else "With three cycles in the calendar this can be told." }, 14, 400, p.ink2, Modifier.padding(top = 12.dp))
            Row { More("What it means") { open("change") }; Spacer(Modifier.width(12.dp)); More("My periods") { go(At.Past()) } } } }
        item("today") { val l = Her.day(now); Card(Modifier.fillMaxWidth()) { Cap("pattern", "Today", h.late) { More("All") { go(At.Day(now)) } }; FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Sign.first(Way.Change).filter { adult || !it.adult }.take(9).forEach { x -> SignChip(x.code, l.signs[x.code] ?: 0) { Her.put(now, Her.day(now).with(x.code, it)) } } } } }
        item("weeks") { Weeks12(logs, now, Modifier.fillMaxWidth()) }
        item("horm") { Years(Modifier.fillMaxWidth()) }
        for ((name, ids) in listOf("What changes in your body" to listOf("changeperiods", "flushes", "dryness", "joints", "bones", "heart"), "Mood and mind" to listOf("moodchange", "fog", "sleep", "stress"), "What helps, and when to go" to listOf("treat", "contraception", "afterbleed", "earlymeno", "menopause"))) item(name) { val l = ids.mapNotNull { book[it] }.filter { adult || !it.adult }; if (l.isNotEmpty()) Card(Modifier.fillMaxWidth(), PaddingValues(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 6.dp)) { T(name, 16, 650, m = Modifier.padding(start = 2.dp)); l.forEach { t -> Lead(ICONS[t.id] ?: "book", t.title, t.short, h.late, brief = true) { open(t.id) } } } }
        item("pace") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 5.dp)) { Lead("calm", "Breathe with me", "Six breaths a minute, for a hot flush or a bad night", h.early) { go(At.Pace(Pace.Breathe)) }; Lead("leaf", Lesson.Change.title, "Steady legs, then a cool breath", h.early) { go(At.Class(Lesson.Change)) }; Lead("move", "Pelvic floor", "Three minutes, guided", h.early) { go(At.Pace(Pace.Floor)) } } }
        item("year") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 8.dp)) { Cap("shield", "Have it looked at in $year", h.egg, Modifier.padding(end = 10.dp))
            YEARLY.forEach { (id, x, topic) -> Tick(x.first, x.second, "y$year.$id" in Her.checks, tone = h.egg, topic = topic) { Her.check("y$year.$id") } } } }
        item("fine") { Fine("Nothing of this is an illness. But nobody has to put up with it either: there is good help for nearly every sign.") } } }
private val ICONS = mapOf("changeperiods" to "drop", "flushes" to "thermo", "dryness" to "drop2", "joints" to "move", "bones" to "bolt", "heart" to "heart", "moodchange" to "mood", "fog" to "note", "sleep" to "bed", "stress" to "calm", "treat" to "pill", "contraception" to "shield", "afterbleed" to "warn", "earlymeno" to "clock", "menopause" to "sun")
private val YEARLY = listOf(Triple("bp", "Blood pressure" to "It rises in these years, mostly without being felt", "heart"), Triple("sugar", "Sugar and cholesterol" to "A blood test on an empty stomach", "heart"), Triple("breast", "Breasts, by a doctor or nurse" to "Besides looking after them yourself every month", "breastcheck"), Triple("cervix", "Test for cervical cancer" to "Every five years between 30 and 65", "cervix"), Triple("bones", "Vitamin D and bones" to "Ask whether a test makes sense for you", "bones"))

/** What was noted in each of the last twelve weeks: one small chart for each sign, all with the same scale, days out of seven. */
@Composable
private fun Weeks12(logs: Map<Int, DayLog>, now: Int, m: Modifier) { val p = pal; val h = hue; val e = rememberEnter("w12", 900)
    val rows = remember(logs, now) { val all = (now - 83..now).flatMap { logs[it]?.signs?.keys ?: emptySet() }.groupingBy { it }.eachCount(); (listOf(Sign.Hot, Sign.Sweat, Sign.Sleep).map { it.code }.filter { it in all } + all.entries.sortedByDescending { it.value }.map { it.key }).distinct().filter { Sign.of(it)?.adult != true || !Her.teen }.take(5).map { c -> c to (11 downTo 0).map { w -> (now - w * 7 - 6..now - w * 7).count { d -> (logs[d]?.signs?.get(c) ?: 0) > 0 } } } }
    Card(m) { Cap("trends", "The last twelve weeks", h.late); if (rows.isEmpty()) T("What you tap above shows up here, week by week. That way you see whether something helps.", 14, 400, p.ink2, Modifier.padding(top = 6.dp)) else { T("On how many days of each week. The last column is this week.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 4.dp))
        rows.forEach { (c, l) -> val was = l[10]; val on = l[11]; Row(Modifier.fillMaxWidth().tap(Sign.label(c)) { go(At.Sign(c)) }.padding(vertical = 8.dp).semantics { contentDescription = "${Sign.label(c)}: ${days(on)} this week, ${days(was)} the week before" }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(Sign.label(c), 14, 600, lines = 2); T(if (on == 0 && was == 0) "Not lately" else "${days(on)}, before that $was", 12, 450, p.ink2, lines = 2) }
            Spacer(Modifier.size(150.dp, 36.dp).drawBehind { val gap = 3.dp.toPx(); val w = (size.width - 11 * gap) / 12; l.forEachIndexed { i, v -> val x = i * (w + gap); val r = CornerRadius(2.5f.dp.toPx()); drawRoundRect(p.sunk, Offset(x, 0f), Size(w, size.height), r); if (v > 0) { val hh = size.height * v / 7 * stagger(e.value, i, 12, .5f); drawRoundRect(h.late.c, Offset(x, size.height - hh), Size(w, hh), r, alpha = if (i == 11) 1f else .62f) } } }) } } } } }

/** What the two hormones do over the years: the first swings, then falls, the second gets less from the start. A sketch. */
@Composable
private fun Years(m: Modifier) { val p = pal; val h = hue; val e = rememberEnter("years", 1500)
    Card(m) { Cap("wave", "What the hormones do", h.late) { More("More") { open("hormones") } }
        Spacer(Modifier.padding(top = 12.dp).fillMaxWidth().height(150.dp).semanticsLabel("Oestrogen swings more and more before the last period and stays low after it. Progesterone gets less from the beginning.").drawWithCache { val a = .28f; val z = .72f; fun fall(x: Float, at: Float, w: Float) = 1 / (1 + exp((x - at) / w))
            fun path(f: (Float) -> Float) = Path().apply { for (i in 0..240) { val x = i / 240f; val y = size.height * (1 - f(x).coerceIn(0f, 1f)); if (i == 0) moveTo(0f, y) else lineTo(x * size.width, y) } }
            val es = path { x -> val wild = exp(-((x - .56f) / .15f).let { it * it }); .12f + .5f * fall(x, .74f, .028f) + (.045f + .27f * wild) * fall(x, .76f, .02f) * sin(2 * PI.toFloat() * (x * 11f + x * x * 3f)) }; val pr = path { x -> .06f + .44f * fall(x, .48f, .085f) + .05f * fall(x, .6f, .05f) * sin(2 * PI.toFloat() * (x * 11f + .35f)) }; val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            onDrawBehind { drawRoundRect(h.late.soft, Offset(a * size.width, 0f), Size((z - a) * size.width, size.height), CornerRadius(10.dp.toPx())); drawLine(p.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()); drawLine(p.ink2, Offset(z * size.width, 0f), Offset(z * size.width, size.height), 1.5f.dp.toPx(), pathEffect = dash)
                clipRect(right = size.width * e.value, bottom = size.height + 4) { val st = Stroke(2.4f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round); drawPath(pr, h.late.c, style = st); drawPath(es, h.early.c, style = st) } } })
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { T("before", 12, 550, p.ink2, Modifier.weight(.28f), lines = 1); T("pre-menopause", 12, 650, h.late.text, Modifier.weight(.44f), TextAlign.Center, 1); T("after it", 12, 550, p.ink2, Modifier.weight(.28f), TextAlign.End, 1) }
        FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(6.dp)) { Key("Oestrogen") { drawCircle(h.early.c, 4.5f.dp.toPx()) }; Key("Progesterone") { drawCircle(h.late.c, 4.5f.dp.toPx()) }; Key("Last period") { drawLine(p.ink2, Offset(center.x, 0f), Offset(center.x, size.height), 1.5f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))) } }
        T("Oestrogen does not simply fall. It swings, and that brings good weeks and bad ones. Progesterone gets less first, which is why periods change and sleep gets lighter. A sketch, not your own values.", 13, 400, p.ink2, Modifier.padding(top = 10.dp)) } }
