package cvapps.startrack.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import cvapps.startrack.ui.*
import kotlin.math.roundToInt

/** The parts of a usual cycle of this person as one band, the scale under every picture of a pattern. [days] is how many days it shows. */
internal fun parts(s: Story, days: Int): List<Triple<Int, Int, Phase>> { val ov = (s.typical.roundToInt() - s.luteal).coerceIn(s.bleed + 2, maxOf(s.bleed + 2, days - 4)); return listOf(Triple(1, s.bleed, Phase.Menstrual), Triple(s.bleed + 1, ov - 1, Phase.Follicular), Triple(ov, ov + 2, Phase.Ovulation), Triple(ov + 3, days, Phase.Luteal)).filter { it.second >= it.first } }
/** The days written below a picture of [n] days: the first and then every week, or every second or fourth week where they would touch. */
internal fun dayMarks(n: Int): List<Int> { val k = if (n < 49) 7 else if (n < 98) 14 else 28; return listOf(1) + (k..n step k) }
@Composable
internal fun Band(s: Story, days: Int, m: Modifier = Modifier) { val h = hue; val p = pal; val tm = rememberTextMeasurer(); val l = remember(s, days) { if (s.eggs) parts(s, days) else listOf(Triple(1, s.bleed, Phase.Menstrual)) }
    Spacer(m.fillMaxWidth().height(28.dp).semantics { contentDescription = "Days 1 to $days of the cycle" }.drawWithCache { val u = size.width / days; val t = dayMarks(days).map { it to tm.measure("$it", style(11, 550, p.ink3)) }
        onDrawBehind { drawRoundRect(p.sunk, size = Size(size.width, 6.dp.toPx()), cornerRadius = CornerRadius(3.dp.toPx())); for ((a, z, x) in l) drawRoundRect(h.of(x).c, Offset((a - 1) * u + 1.dp.toPx(), 0f), Size((z - a + 1) * u - 2.dp.toPx(), 6.dp.toPx()), CornerRadius(3.dp.toPx())); for ((d, x) in t) drawText(x, topLeft = Offset(((d - .5f) * u - x.size.width / 2f).coerceIn(0f, maxOf(0f, size.width - x.size.width)), 12.dp.toPx())) } }) }
/** How strong a sign was on each day of the cycle: one cell a day, the fuller its colour the stronger. */
@Composable
private fun Strip(v: FloatArray, m: Modifier = Modifier, h: Dp = 18.dp) { val c = hue.late.c; val none = pal.sunk; val e = rememberEnter(v.size, 800)
    Spacer(m.fillMaxWidth().height(h).drawBehind { val u = size.width / v.size; val gap = minOf(1.6f.dp.toPx(), u * .3f); val r = CornerRadius(4.dp.toPx()); clipRect(right = size.width * e.value) { v.forEachIndexed { i, x -> val at = Offset(i * u + gap / 2, 0f); val s = Size(u - gap, size.height); drawRoundRect(none, at, s, r); if (x > 0) drawRoundRect(c, at, s, r, alpha = (.25f + .75f * x).coerceIn(0f, 1f)) } } }) }

@Composable
internal fun SignsPage(mood0: Boolean) { var mood by remember { mutableStateOf(mood0) }; val s = Her.story; val pat = Her.patterns; val bump = Her.setup.way == Way.Bump || Her.setup.way == Way.After
    Leaf("Symptoms and moods") { item("seg") { Seg(listOf("Symptoms", "Moods"), if (mood) 1 else 0, Modifier.fillMaxWidth(), pal.card) { mood = it == 1 } }
        if (!mood) { if (!bump) traces(s, pat); item("list") { SignList(Modifier.fillMaxWidth()) } }
        else { if (!bump) item("curve") { MoodCurve(s, pat, Modifier.fillMaxWidth()) }; if (!bump) item("table") { PhaseTable(s, pat, Modifier.fillMaxWidth()) }; item("grid") { MoodGrid(Modifier.fillMaxWidth()) }; item("feels") { Feels(Modifier.fillMaxWidth()) } }
        // What a sign does is said with its strip already.
        pat.insights.filter { it.icon != "pattern" && (it.icon == "calendar" || it.icon == "egg") != mood }.forEach { x -> item("i" + x.title) { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 5.dp)) { Lead(x.icon, x.title, x.text, hue.late, end = if (x.topic != null) "next" else "") { x.topic?.let { open(it) } } } } }
        item("fine") { Fine("Counted from what you wrote down, never guessed. A pattern needs two cycles, and it does not prove a cause.") } } }

/** The signs over the last cycles, one above the other on the same scale. */
private fun androidx.compose.foundation.lazy.LazyListScope.traces(s: Story, pat: Patterns) { val l = pat.traces.filter { Sign.of(it.code)?.adult != true || !Her.teen }.take(10)
    item("when") { val p = pal; Card(Modifier.fillMaxWidth()) { Cap("pattern", "When it comes", hue.late)
        if (l.isEmpty()) T("Nothing to see yet. Write down what you notice for a few weeks, and it shows up here on the day of your cycle it came.", 14, 400, p.ink2, Modifier.padding(top = 6.dp))
        else { T(if (pat.cycles < 2) "One cycle so far. From the second one on, patterns can be told apart from chance." else "Your last ${pat.cycles} cycles, one above the other. The fuller the colour, the stronger and the more often.", 13, 400, p.ink2, Modifier.padding(top = 2.dp))
            l.forEach { t -> Column(Modifier.fillMaxWidth().tap(t.label) { go(At.Sign(t.code)) }.padding(top = 16.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { T(t.label, 15, 600, m = Modifier.weight(1f), lines = 2); T("${t.with} of ${t.of} cycles", 13, 500, p.ink2, lines = 1) }; Strip(pat.row(t.code), Modifier.padding(top = 7.dp).semantics { contentDescription = t.time?.let { "Mostly $it" } ?: "On ${t.days} days" }); t.time?.let { T(it.cap(), 13, 400, p.ink2, Modifier.padding(top = 5.dp)) } } }
            Band(s, pat.columns, Modifier.padding(top = 16.dp)); if (s.eggs) FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(14.dp)) { Phase.entries.forEach { x -> val c = hue.of(x).c; Key(x.short) { drawCircle(c, 4.5f.dp.toPx()) } } } } } } }

/** Everything ever noted, the most frequent first. */
@Composable
private fun SignList(m: Modifier) { val p = pal; val logs = Her.logs; val now = Hub.now; val l = remember(logs, now) { val by = HashMap<String, IntArray>(); logs.forEach { (d, x) -> x.signs.keys.forEach { c -> by.getOrPut(c) { IntArray(2) }.let { it[0]++; it[1] = maxOf(it[1], d) } } }; by.entries.filter { Sign.of(it.key)?.adult != true || !Her.teen }.sortedByDescending { it.value[0] } }
    Card(m, PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("clock", "Everything you noted"); if (l.isEmpty()) T("Nothing yet.", 14, 400, p.ink2, Modifier.padding(top = 4.dp, bottom = 8.dp))
        l.forEach { (c, v) -> Row(Modifier.fillMaxWidth().tap(Sign.label(c)) { go(At.Sign(c)) }.padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(Sign.label(c), 15, 600, lines = 2); T("Last ${away(v[1] - now)}", 13, 400, p.ink2, lines = 1) }; T(days(v[0]), 14, 600, p.ink2); Ico("next", 16.dp, p.ink3) } } } }

/** One sign: when it comes, and every day it was there. */
@Composable
internal fun SignSheet(code: String) { val p = pal; val h = hue; val s = Her.story; val pat = Her.patterns; val now = Hub.now; val logs = Her.logs; val l = remember(logs) { logs.entries.mapNotNull { (d, x) -> x.signs[code]?.let { d to it } }.sortedByDescending { it.first } }; val t = pat.traces.firstOrNull { it.code == code }; val topic = Sign.of(code)?.let { Patterns.topic(it) }; val close = LocalClose.current; val cycles = Her.setup.way != Way.Bump && Her.setup.way != Way.After
    Tall(Sign.label(code), if (l.isEmpty()) "Not written down yet" else "On ${days(l.size)}, last ${away(l[0].first - now)}") {
        if (t != null && cycles && l.isNotEmpty()) { t.time?.let { T("In ${t.with} of your last ${t.of} cycles, mostly $it.", 15, 500, m = Modifier.padding(bottom = 12.dp)) }; Strip(pat.row(code), h = 26.dp); Band(s, pat.columns, Modifier.padding(top = 8.dp, bottom = 14.dp)) }
        l.take(6).forEach { (d, v) -> Row(Modifier.fillMaxWidth().tap(long(d)) { go(At.Day(d)) }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Spacer(Modifier.size(20.dp).drawBehind { drawCircle(h.late.c, (3f + 2f * v).dp.toPx(), alpha = .5f + .1666f * v) }); T(mid(d), 15, 600, m = Modifier.weight(1f), lines = 1); s.dayOf(d)?.takeIf { cycles }?.let { T("day $it", 13, 500, p.ink2) }; T(STRENGTH[v], 14, 500, p.ink2) } }
        if (l.size > 6) T("and ${l.size - 6} more days", 13, 400, p.ink3, Modifier.padding(top = 4.dp))
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(8.dp)) { if (code in Her.setup.own) SoftBtn("Remove from my list", Modifier.weight(1f), "trash", tall = true) { Her.set(Her.setup.copy(own = Her.setup.own - code)); close(); Say.it("Not asked any more. The days you noted it stay") }
            if (topic != null && Shelf.book[topic] != null) Btn("What helps", Modifier.weight(1f), "book", h.late.c, h.late.ink) { open(topic) } else if (code !in Her.setup.own) SoftBtn("Close", Modifier.weight(1f), tall = true) { close() } } } }

/** A smooth line through points that never swings past them: a high day stays the highest. */
internal fun smooth(l: List<Offset>) = Path().apply { if (l.isEmpty()) return@apply; val k = FloatArray(l.size - 1) { (l[it + 1].y - l[it].y) / (l[it + 1].x - l[it].x) }
    val t = FloatArray(l.size) { i -> if (i == 0 || i == l.lastIndex) k.getOrElse(if (i == 0) 0 else i - 1) { 0f } else { val a = k[i - 1]; val b = k[i]; if (a * b <= 0) 0f else 2 * a * b / (a + b) } }
    moveTo(l[0].x, l[0].y); for (i in 1 until l.size) { val a = l[i - 1]; val b = l[i]; val d = (b.x - a.x) / 3; cubicTo(a.x + d, a.y + t[i - 1] * d, b.x - d, b.y - t[i] * d, b.x, b.y) } }

/** The average mood on every day of the cycle. The five faces are the scale. Hold it to read a day. */
@Composable
private fun MoodCurve(s: Story, pat: Patterns, m: Modifier) { val p = pal; val h = hue; val v = remember(pat) { pat.curve { it.mood } }; val n = v.size; val buzz = rememberBuzz(); var at by remember { mutableStateOf<Int?>(null) }; val e = rememberEnter("mood", 1100); val some = v.count { it > 0 }
    Card(m) { Cap("mood", "Your mood through the cycle", h.late) { T(at?.takeIf { v[it] > 0 }?.let { "Day ${it + 1}: ${"%.1f".format(java.util.Locale.ENGLISH, v[it])} of 5" } ?: "", 13, 600, p.ink2, lines = 1) }
        if (some < 5) T("Tap a face a day. After a few weeks you see here on which days you feel best, and which ones are hard.", 14, 400, p.ink2, Modifier.padding(top = 6.dp))
        else { T(if (pat.cycles < 2) "One cycle so far." else "The average of your last ${pat.cycles} cycles.", 13, 400, p.ink2, Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 14.dp).height(170.dp)) { Column(Modifier.fillMaxHeight().padding(end = 8.dp), Arrangement.SpaceBetween) { for (i in 5 downTo 1) Face(i, 22.dp) }
                Spacer(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "Average mood by day of the cycle" }.pointerInput(n, v) { awaitEachGesture { val pick = { x: Float -> val i = (x / size.width * n).toInt().coerceIn(0, n - 1); val near = (0 until n).filter { v[it] > 0 }.minByOrNull { kotlin.math.abs(it - i) }; if (near != at) { at = near; buzz.tick() } }; val d = awaitFirstDown(); pick(d.position.x); while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; pick(c.position.x); if (kotlin.math.abs(c.position.x - d.position.x) > 12.dp.toPx()) c.consume() }; at = null } }.drawWithCache {
                    val r = 11.dp.toPx(); val u = size.width / n; val y = { x: Float -> r + (size.height - 2 * r) * (5 - x) / 4 }; val pts = (0 until n).filter { v[it] > 0 }.map { Offset((it + .5f) * u, y(v[it])) }
                    val line = smooth(pts); val area = Path().apply { addPath(line); lineTo(pts.last().x, size.height); lineTo(pts.first().x, size.height); close() }
                    onDrawBehind { for (i in 1..5) drawLine(p.line, Offset(0f, y(i.toFloat())), Offset(size.width, y(i.toFloat())), 1.dp.toPx())
                        clipRect(right = size.width * e.value) { drawPath(area, h.late.c, alpha = .1f); drawPath(line, h.late.c, style = Stroke(2.4f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); pts.forEach { drawCircle(h.late.c, 2.6f.dp.toPx(), it) } }
                        at?.let { i -> val o = Offset((i + .5f) * u, y(v[i])); drawLine(p.ink3, Offset(o.x, 0f), Offset(o.x, size.height), 1.dp.toPx()); drawCircle(p.card, 8.dp.toPx(), o); drawCircle(h.late.c, 5.5f.dp.toPx(), o) } } }) }
            Row { Spacer(Modifier.width(30.dp)); Band(s, n, Modifier.weight(1f).padding(top = 8.dp)) } } } }

/** Mood, energy and sleep in each part of the cycle, side by side. */
@Composable
private fun PhaseTable(s: Story, pat: Patterns, m: Modifier) { if (!s.eggs) return; val p = pal; val h = hue; val mood = pat.moods; val en = remember(pat) { pat.average { it.energy } }; val sl = remember(pat) { pat.average { it.sleep } }; if (mood.isEmpty() && en.isEmpty() && sl.isEmpty()) return
    Card(m) { Cap("cycle", "Phase by phase", h.early); Row(Modifier.fillMaxWidth().padding(top = 12.dp)) { T("", 12, 600, m = Modifier.weight(1.35f)); listOf("Mood", "Energy", "Sleep").forEach { Fit(it, 12, 600, p.ink2, Modifier.weight(1f)) } }
        Phase.entries.forEach { x -> Row(Modifier.fillMaxWidth().tap(x.label) { go(At.Phases(x)) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1.35f).padding(end = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Spacer(Modifier.size(9.dp).background(h.of(x).c, CircleShape)); Fit(x.short, 14, 600) }
            @Composable fun cell(v: Float?, of: Float, unit: String) = Column(Modifier.weight(1f).padding(end = 12.dp).semantics(mergeDescendants = true) { if (v == null) contentDescription = "Not enough days" }) { if (v == null) T("\u2013", 14, 500, p.ink3) else { Fit(unit, 13, 600); Meter(v / of, h.of(x).c, Modifier.padding(top = 4.dp), h = 5.dp) } }
            cell(mood[x], 5f, mood[x]?.let { "%.1f".format(java.util.Locale.ENGLISH, it) } ?: ""); cell(en[x], 3f, en[x]?.let { listOf("Little", "Some", "A lot")[(it.roundToInt() - 1).coerceIn(0, 2)] } ?: ""); cell(sl[x], 3f, sl[x]?.let { listOf("Bad", "Okay", "Good")[(it.roundToInt() - 1).coerceIn(0, 2)] } ?: "") } }
        T("Mood goes from 1 to 5. A dash means fewer than three days to go by.", 12, 400, p.ink3, Modifier.padding(top = 4.dp)) } }

/** The faces of the last five weeks. */
@Composable
private fun MoodGrid(m: Modifier) { val p = pal; val now = Hub.now; val logs = Her.logs; val monday = now - (now.date().dayOfWeek.value - 1); val said = (monday - 28..now).count { (logs[it]?.mood ?: 0) > 0 }
    Card(m) { Cap("calendar", "Day by day") { T("$said check-ins", 13, 500, p.ink2) }; Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp)) { "MTWTFSS".forEach { Box(Modifier.weight(1f), Alignment.Center) { T("$it", 12, 600, p.ink3) } } }
        for (w in 4 downTo 0) Row(Modifier.fillMaxWidth()) { for (i in 0..6) { val d = monday - w * 7 + i; val v = logs[d]?.mood ?: 0; Column(Modifier.weight(1f).tap(if (v > 0) "${mid(d)}: ${MOODS[v]}" else mid(d), deep = true, enabled = d <= now) { go(At.Day(d)) }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) { if (v > 0) Face(v, 30.dp) else Box(Modifier.size(30.dp), Alignment.Center) { Spacer(Modifier.size(if (d > now) 3.dp else 6.dp).background(p.line, CircleShape)) }; T("${d.date().dayOfMonth}", 11, if (d == now) 750 else 500, if (d == now) p.ink else p.ink3) } } } } }

/** The feelings of the last thirty days, counted. */
@Composable
private fun Feels(m: Modifier) { val p = pal; val h = hue; val now = Hub.now; val logs = Her.logs; val l = remember(logs, now) { (now - 29..now).flatMap { logs[it]?.feels ?: emptySet() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value } }; if (l.isEmpty()) return; val top = l.first().value.toFloat()
    Card(m) { Cap("heart", "Feelings of the last 30 days"); l.take(8).forEach { (f, n) -> Row(Modifier.fillMaxWidth().padding(top = 11.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Fit(f.label, 14, 550, m = Modifier.width(128.dp)); Meter(n / top, if (f.good) h.egg.c else h.late.c, Modifier.weight(1f), h = 8.dp); T("$n", 14, 650, m = Modifier.width(22.dp)) } }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(16.dp)) { Key("Feels good") { drawCircle(h.egg.c, 4.5f.dp.toPx()) }; Key("Feels hard") { drawCircle(h.late.c, 4.5f.dp.toPx()) } } } }
