package cvapps.startrack.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import cvapps.startrack.ui.*
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** How likely a pregnancy is, in words. The number behind it is in [Story.chance]. */
internal val CHANCE = listOf("Low", "Possible", "High", "Highest")

/** The next two weeks, a bar for each day: the higher, the more likely. */
@Composable
internal fun Fortnight(s: Story, m: Modifier = Modifier) { val p = pal; val h = hue; val now = s.now; val e = rememberEnter("fortnight", 900); val none = quietDays(s)
    Row(m.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { for (i in 0 until 14) { val d = now + i; val c = s.chance(d) ?: 0; val bleed = s.mark(d).let { it.period || it.expected }; val egg = s.egg(d)?.day == d
        Column(Modifier.weight(1f).tap("${mid(d)}: ${CHANCE[c].lowercase()}" + (if (egg) ", ovulation" else ""), deep = true) { go(At.Month(d)) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.fillMaxWidth().height(if (none) 10.dp else 64.dp).drawWithCache { val top = floatArrayOf(.1f, .38f, .7f, 1f)[c]; onDrawBehind { val g = stagger(e.value, i, 14, .5f); val hh = max(size.width * .5f, size.height * top * g); drawRoundRect(if (c == 0) p.sunk else h.egg.c, Offset(0f, size.height - hh), Size(size.width, hh), CornerRadius(5.dp.toPx()), alpha = floatArrayOf(1f, .4f, .7f, 1f)[c])
                if (egg && g > .9f) drawCircle(h.egg.ink, 3.2f.dp.toPx(), Offset(size.width / 2, size.height - hh + 9.dp.toPx())) } })
            Fit("MTWTFSS"[d.date().dayOfWeek.value - 1].toString(), 11, 600, if (i == 0) p.ink else p.ink3, Modifier.padding(top = 5.dp)); Fit("${d.date().dayOfMonth}", 12, if (i == 0) 750 else 550, if (bleed) h.period.text else if (i == 0) p.ink else p.ink2) } } } }

/** Whether none of the next fourteen days is a fertile one. */
private fun quietDays(s: Story) = (0 until 14).all { (s.chance(s.now + it) ?: 0) == 0 }

/** On the first page, for somebody who hopes for a baby. */
@Composable
internal fun ChanceCard(s: Story, m: Modifier) { val p = pal; val h = hue; val now = s.now; val c = s.chance(now); val o = s.ov
    Card(m, onClick = { go(At.Fertile()) }) { Cap("heart", "Your chance today", h.egg) { More("More") { go(At.Fertile()) } }
        if (c == null) T("The count begins with your next period.", 14, 400, p.ink2, Modifier.padding(top = 6.dp))
        else { T(CHANCE[c], 26, 750, m = Modifier.padding(top = 4.dp)); T(advice(s), 14, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 14.dp)); Fortnight(s)
            if (o != null && o.proof == Proof.Guess && o.day - now in 0..5 && s.logs[now]?.lh != 2) T("From today an ovulation test can show the exact day. Test around noon, once a day.", 13, 500, h.egg.text, Modifier.padding(top = 12.dp)) } } }
/** What to do today, in one sentence. */
private fun advice(s: Story): String { val now = s.now; val o = s.ov ?: return ""; val f = s.fertile
    return when { s.late > max(5, s.margin) -> "Your period is ${days(s.late)} late. A test from the pharmacy is reliable now."; s.on != null -> "Rest first. Your next fertile days are about ${f?.let { span(max(it.first, now), it.last) } ?: "two weeks away"}."
        o.day - now in 0..2 -> if (o.day == now) "Today is most likely the day of the egg. Today and the two days before are the best." else "The best days are now, until ${dayMonth(o.day)}."
        o.day - now in 3..5 -> "Your fertile days have begun. Every day or every second day is right, until ${dayMonth(o.day)}."
        o.day > now -> "Your fertile days are likely from ${span(o.day - 5, o.day)}."
        now - o.day == 1 -> "The egg came most likely yesterday. It lives for a day at most."
        else -> { val t = (s.due ?: now) + 1; "Now it is waiting. A pregnancy test is reliable from ${if (t <= now) "today" else dayMonth(t)} on." } } }

/** Fertile days, how they are known, and how to plan a baby. Only for adults. */
@Composable
internal fun FertilePage() { val p = pal; val h = hue; val s = Her.story; val now = s.now; val baby = s.setup.way == Way.Baby; val b = rememberBook(); val year = Her.age >= 35
    Leaf(if (baby) "Trying for a baby" else "Fertile days") {
        if (!s.eggs) item("none") { Card(Modifier.fillMaxWidth()) { Badge("egg", h.egg); T("No fertile days to show", 18, 700, m = Modifier.padding(top = 10.dp)); T("With ${s.setup.guard.label.lowercase()} there is usually no egg, so nothing can be counted. When you stop, change it under the shield at the top of the Cycle page.", 14, 400, p.ink2, Modifier.padding(top = 2.dp)) } }
        else if (s.start == null) item("none") { Card(Modifier.fillMaxWidth()) { Empty("egg", "It begins with a period", "Tick the first day of your last period, then your fertile days can be counted.", action = "Open calendar") { go(At.Month(tick = true)) } } }
        else { val c = s.chance(now) ?: 0
            item("now") { Card(Modifier.fillMaxWidth()) { Cap("heart", if (baby) "Your chance today" else "Chance of a pregnancy today", h.egg); T(CHANCE[c], 30, 750, m = Modifier.padding(top = 4.dp)); if (baby) T(advice(s), 15, 400, p.ink2, Modifier.padding(top = 2.dp)); Fortnight(s, Modifier.padding(top = 16.dp))
                T(if (s.missed) "Your period is ${days(s.late)} late. Until it is here an egg can come on any day, so no day is called unlikely." else "The best days are the two before the egg and its own day" + (if (quietDays(s)) ". None of them is in the next two weeks." else if (s.ov?.proof == Proof.Guess) ". The dot is where it is expected, give or take ${days(s.margin)}." else ". The dot is the egg."), 13, 400, p.ink2, Modifier.padding(top = 12.dp)) } }
            item("next") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("calendar", "Your next fertile days") { More("Calendar") { go(At.Month(s.fertile?.first)) } }
                val l = (listOfNotNull(s.ov?.day?.takeIf { it >= now }) + s.ahead.drop(1).map { it.ov }).distinct().take(4); l.forEach { o -> Row(Modifier.fillMaxWidth().tap("Open in the calendar") { go(At.Month(o)) }.padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { DateTile(max(o - 5, now), h.egg); Column(Modifier.weight(1f)) { T(span(max(o - 5, now), o).cap(), 15, 650, lines = 2); T("Ovulation ${if (o == s.ov?.day && s.ov!!.proof != Proof.Guess) "on" else "likely around"} ${mid(o)}", 13, 400, p.ink2, lines = 3) }; T(if (now >= o - 5) "now" else away(o - 5 - now), 13, 600, p.ink2, lines = 1) } }
                if (s.missed) T("Counted as if your period came today.", 13, 400, p.ink2, Modifier.padding(top = 4.dp, bottom = 8.dp)) } }
            item("proof") { ProofCard(s, Modifier.fillMaxWidth()) } }
        if (baby) { item("plan") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 8.dp)) { Cap("check", "Before you get pregnant", h.early, Modifier.padding(end = 10.dp)) { T("${PLAN.count { it.id in Her.checks }} of ${PLAN.size}", 14, 600, p.ink2) }; Spacer(Modifier.height(4.dp)); PLAN.forEach { x -> Tick(x.title, x.sub, x.id in Her.checks, topic = x.topic) { Her.check(x.id) } } } }
            item("since") { val n = s.setup.since.takeIf { it > 0 }?.let { ((now - it) / 30.44f).toInt() }; val limit = if (year) 6 else 12; Card(Modifier.fillMaxWidth()) { Cap("clock", "How long it takes", h.late); if (n != null) { T(if (n == 0) "Your first month" else if (n == 1) "1 month so far" else "$n months so far", 20, 700, m = Modifier.padding(top = 6.dp)); Meter((n.toFloat() / limit).coerceAtMost(1f), h.late.c, Modifier.padding(top = 10.dp, bottom = 4.dp)) }
                T(if (n != null && n >= limit) "After $limit months it is time for both of you to see a doctor. Mostly simple tests come first, and often something simple helps." else "More than eight in ten couples get there within a year. ${if (year) "From 35 on, see a doctor after six months, not twelve." else "If it has not worked after twelve months, see a doctor together."}", 14, 400, p.ink2, Modifier.padding(top = 6.dp)); More("When it takes long") { open("notyet") } } }
            item("yes") { Card(Modifier.fillMaxWidth(), fill = h.period.soft) { T("A test was positive?", 17, 650); T("Then this page becomes your pregnancy: week by week, check-ups, and food and training to match.", 14, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 12.dp)); Btn("I am pregnant", Modifier.fillMaxWidth(), "baby", h.period.c, h.period.ink) { go(At.Start(Way.Bump)) } } } }
        else item("no") { Card(Modifier.fillMaxWidth(), fill = p.warn.copy(alpha = .14f)) { Cap("warn", "No protection against a pregnancy"); T("These are estimates. An egg can come earlier or later, also when your cycle is always regular. Do not use them to decide when you need no protection.", 14, 400, p.ink2, Modifier.padding(top = 4.dp)); More("Why there are no safe days") { open("safedays") } } }
        item("read") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 6.dp)) { Cap("book", "Good to know"); (if (baby) listOf("conceive", "his", "age", "lhtest", "mucus", "temperature") else listOf("fertile", "ovsigns", "safedays", "contraception", "emergency", "age")).mapNotNull { b[it] }.forEach { t -> Lead("book", t.title, t.short, h.egg, brief = true) { open(t.id) } } } } } }

private class Step(val id: String, val title: String, val sub: String, val topic: String)
/** What is good to have done before a pregnancy. Ticked off, it is kept with the check-ups. */
private val PLAN = listOf(Step("pre.folic", "Folic acid, 400 micrograms a day", "Best three months before, and until week 12", "prepare"), Step("pre.check", "A check-up", "Blood pressure, sugar, haemoglobin, thyroid, blood group", "prepare"), Step("pre.thal", "Thalassaemia test, both of you", "Common in India, and good to know before", "prepare"), Step("pre.vac", "Vaccines", "Rubella at least a month before a pregnancy", "prepare"),
    Step("pre.med", "Medicines you take every day", "Ask if they are fine. Never stop them on your own", "prepare"), Step("pre.smoke", "No smoking and no alcohol", "For both of you", "conceive"), Step("pre.his", "His part", "New sperm take about three months", "his"))

/** What speaks for the day of the egg: temperature, fluid and tests of one cycle on the same scale. */
@Composable
private fun ProofCard(s: Story, m: Modifier) { val p = pal; val h = hue; val now = s.now; val all = remember(s) { (s.cycles.filter { !it.odd }.map { it.start to it.next } + listOfNotNull(s.start?.let { it to now + 1 })).filter { (a, e) -> (a until e).any { d -> s.logs[d]?.let { it.temp > 0 || it.lh > 0 || it.mucus != null } == true } }.takeLast(12) }; var back by remember { mutableIntStateOf(0) }
    Card(m) { Cap("thermo", "How exact is it?", h.early); val o = s.ov
        T(when (o?.proof) { Proof.Temp -> "Your temperature went up. The egg came around ${dayMonth(o.day)}, that is as sure as it gets at home."; Proof.Test -> "Your ovulation test was positive. The egg came around ${dayMonth(o.day)}."; Proof.Mucus -> "Your fluid points to ${dayMonth(o.day)}. A test or the temperature would make it surer."; else -> "So far it is only counted from the length of your cycles. Three signs of your body say more: the fluid, an ovulation test, and the temperature on waking." }, 14, 400, p.ink2, Modifier.padding(top = 4.dp))
        val pick = all.getOrNull(all.lastIndex - back.coerceIn(0, max(0, all.lastIndex)))
        if (pick != null) { val (a, e) = pick; if (all.size > 1) Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { IcoBtn("back", "Earlier cycle", size = 38.dp, fill = if (back < all.lastIndex) p.sunk else p.card, ink = if (back < all.lastIndex) p.ink else p.ink3) { if (back < all.lastIndex) back++ }; Fit(if (e > now) "This cycle" else "From ${withYear(a)}", 14, 600, m = Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Center); IcoBtn("next", "Later cycle", size = 38.dp, fill = if (back > 0) p.sunk else p.card, ink = if (back > 0) p.ink else p.ink3) { if (back > 0) back-- } }
            SignChart(s, a, e, Modifier.padding(top = 12.dp)) }
        SoftBtn(if (s.setup.signs || s.setup.way == Way.Baby) "Write down today's signs" else "Track these signs, too", Modifier.fillMaxWidth().padding(top = 14.dp), "plus") { if (!s.setup.signs) Her.set(Her.setup.copy(signs = true)); go(At.Day(now)) }; More("How to read them") { open("ovsigns") } } }

/** The waking temperature as a line, below it the fluid as bars and the tests as rings. Hold it to read a day. */
@Composable
private fun SignChart(s: Story, a: Int, e: Int, m: Modifier) { val p = pal; val h = hue; val tm = rememberTextMeasurer(); val buzz = rememberBuzz(); val n = max(e - a, if (e > s.now) s.typical.roundToInt() else 0).coerceAtLeast(21); val days = a until e; var at by remember(a) { mutableStateOf<Int?>(null) }
    val temps = remember(s, a) { days.mapNotNull { d -> s.logs[d]?.temp?.takeIf { it > 0 }?.let { d - a to it } } }; val warm = remember(s, a) { s.warm(a, e - 1) }; val egg = s.egg(a)?.takeIf { it.proof != Proof.Guess }?.day; val wet = remember(s, a) { days.mapNotNull { d -> s.logs[d]?.mucus?.let { d - a to it } } }; val tests = remember(s, a) { days.mapNotNull { d -> s.logs[d]?.lh?.takeIf { it > 0 }?.let { d - a to it } } }; val draw = rememberEnter("chart$a", 1000); val wetRow = if (wet.isEmpty()) 0.dp else 26.dp; val lanes = wetRow + (if (tests.isEmpty()) 0.dp else 26.dp) + 22.dp
    val lo = if (temps.isEmpty()) 36f else floor(temps.minOf { it.second } * 5 - .3f) / 5; val hi = if (temps.isEmpty()) 37f else max(ceil(temps.maxOf { it.second } * 5 + .3f) / 5, lo + .6f)
    val said = at?.let { i -> val l = s.logs[a + i]; "Day ${i + 1}" + listOfNotNull(l?.temp?.takeIf { it > 0 }?.let { "%.2f\u00b0".format(java.util.Locale.ENGLISH, it) }, l?.mucus?.label?.lowercase(), l?.lh?.takeIf { it > 0 }?.let { if (it == 2) "test positive" else "test negative" }).joinToString("") { ", $it" } }
    Column(m.fillMaxWidth()) { T(said ?: if (temps.isNotEmpty()) "Temperature on waking, \u00b0C" else "Hold the picture to read a day", 13, 600, p.ink2, lines = 2)
        Spacer(Modifier.padding(top = 8.dp).fillMaxWidth().height(if (temps.isEmpty()) lanes else lanes + 140.dp).semantics { contentDescription = "Temperature, fluid and tests by day of the cycle" }.pointerInput(a, e) { awaitEachGesture { val left = 34.dp.toPx(); val pick = { x: Float -> val i = ((x - left) / (size.width - left) * n).toInt().coerceIn(0, e - a - 1); if (i != at) { at = i; buzz.tick() } }; val d = awaitFirstDown(); pick(d.position.x); while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; pick(c.position.x); if (abs(c.position.x - d.position.x) > 12.dp.toPx()) c.consume() }; at = null } }.drawWithCache {
            val left = 34.dp.toPx(); val u = (size.width - left) / n; val room = size.height - lanes.toPx() - 8.dp.toPx(); val small = style(11, 550, p.ink3); val x = { i: Int -> left + (i + .5f) * u }; val y = { t: Float -> room * (hi - t) / (hi - lo) + 4.dp.toPx() }
            val grid = if (temps.isEmpty()) emptyList() else { val k = ((hi - lo) / .2f).roundToInt(); val step = if (k > 6) 2 else 1; (0..k step step).map { lo + it * .2f } }.map { it to tm.measure("%.1f".format(java.util.Locale.ENGLISH, it), small) }
            val names = listOf(tm.measure("Fluid", small), tm.measure("Test", small)); val marks = dayMarks(n).map { it to tm.measure("$it", small) }; val line = smooth(temps.map { Offset(x(it.first), y(it.second)) }); val top = size.height - lanes.toPx()
            onDrawBehind { val end = left + (size.width - left) * draw.value
                egg?.let { d -> drawRoundRect(h.egg.soft, Offset(x(d - a - 5) - u / 2, 0f), Size(u * 6, size.height - 18.dp.toPx()), CornerRadius(8.dp.toPx())); drawLine(h.egg.c, Offset(x(d - a), 0f), Offset(x(d - a), size.height - 18.dp.toPx()), 1.5f.dp.toPx()) }
                for ((t, w) in grid) { drawLine(p.line, Offset(left, y(t)), Offset(size.width, y(t)), 1.dp.toPx()); drawText(w, topLeft = Offset(0f, y(t) - w.size.height / 2f)) }
                if (warm != null) drawLine(p.ink3, Offset(left, y(warm.second + .03f)), Offset(size.width, y(warm.second + .03f)), 1.3f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
                clipRect(right = end + 6.dp.toPx()) { drawPath(line, h.early.c, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); temps.forEach { (i, t) -> val o = Offset(x(i), y(t)); drawCircle(p.card, 4.5f.dp.toPx(), o); drawCircle(h.early.c, 3.2f.dp.toPx(), o) } }
                val floor = top + wetRow.toPx(); if (wet.isNotEmpty()) drawText(names[0], topLeft = Offset(0f, top + 8.dp.toPx())); if (tests.isNotEmpty()) drawText(names[1], topLeft = Offset(0f, floor + 8.dp.toPx())); drawLine(p.line, Offset(left, floor), Offset(size.width, floor), 1.dp.toPx())
                wet.forEach { (i, w) -> val hh = (4 + 4.5f * w.ordinal).dp.toPx() * draw.value; drawRoundRect(h.late.c, Offset(x(i) - u * .32f, floor - hh), Size(u * .64f, hh), CornerRadius(2.dp.toPx()), alpha = .4f + .15f * w.ordinal) }
                tests.forEach { (i, v) -> val o = Offset(x(i), floor + 16.dp.toPx()); val r = (u * .36f).coerceIn(2.dp.toPx(), 5.dp.toPx()); if (v == 2) drawCircle(h.egg.c, r, o) else drawCircle(p.ink3, r - .6f.dp.toPx(), o, style = Stroke(1.4f.dp.toPx())) }
                for ((d, w) in marks) drawText(w, topLeft = Offset((x(d - 1) - w.size.width / 2f).coerceIn(left, maxOf(left, size.width - w.size.width)), size.height - w.size.height))
                at?.let { i -> drawLine(p.ink, Offset(x(i), 0f), Offset(x(i), size.height - 18.dp.toPx()), 1.dp.toPx()) } } })
        FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(6.dp)) { if (wet.isNotEmpty()) Key("Fluid, higher is wetter") { drawRoundRect(h.late.c, cornerRadius = CornerRadius(3.dp.toPx())) }; if (tests.isNotEmpty()) { Key("Positive") { drawCircle(h.egg.c, 5.dp.toPx()) }; Key("Negative") { drawCircle(p.ink3, 4.4f.dp.toPx(), style = Stroke(1.4f.dp.toPx())) } }; if (egg != null) Key("Fertile days") { drawRoundRect(h.egg.soft, cornerRadius = CornerRadius(3.dp.toPx())); drawLine(h.egg.c, Offset(size.width * .8f, 0f), Offset(size.width * .8f, size.height), 1.5f.dp.toPx()) } } } }
