package cvapps.startrack.cycle

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import cvapps.startrack.ui.*
import kotlin.math.abs
import kotlin.math.max

// What was written down over time: the journal, the health records and the tablets.

/** A question to begin with. Another one every day. */
private val PROMPTS = listOf("How was the day? What helped, what did not?", "What did your body tell you today?", "What cost you strength, and what gave you some?", "What was good today, even if it was small?", "What is different from last week?", "What would you like to ask your doctor?", "What do you want to do differently next month?")
private val PROMPTS_BUMP = listOf("What moved today?", "Questions for the next check-up?", "What are you looking forward to, and what worries you?", "A few lines to the baby, to read one day.", "What did you feel for the first time?")

@Composable
internal fun JournalPage(records: Boolean) { var at by remember { mutableIntStateOf(if (records) 1 else 0) }; var q by remember { mutableStateOf("") }; val now = Hub.now; val logs = Her.logs; val adult = !Her.teen; val draft = rememberDraft(now); val r = Her.records
    val notes = remember(logs, q) { logs.entries.filter { it.key != now && it.value.note.isNotBlank() && it.key <= now }.sortedByDescending { it.key }.map { it.key to it.value }.filter { (d, l) -> q.isBlank() || l.note.contains(q.trim(), true) || l.signs.keys.any { Sign.label(it).contains(q.trim(), true) } || l.feels.any { it.label.contains(q.trim(), true) } || long(d).contains(q.trim(), true) } }
    Leaf(if (at == 0) "Journal" else "Health records", { if (at == 1) IcoBtn("plus", "New record") { go(At.OneRecord(null)) } else IcoBtn("calendar", "Pick a day") { go(At.Month()) } }) {
        item("seg") { Seg(listOf("Journal", "Health records"), at, Modifier.fillMaxWidth()) { at = it } }
        if (at == 1) { records(r); return@Leaf }
        item("today") { Card(Modifier.fillMaxWidth()) { Cap("note", "Today", hue.early) { More("Whole day") { draft.save(); go(At.Day(now)) } }; Lines(draft.text, (if (Her.bump != null) PROMPTS_BUMP else PROMPTS).let { it[Math.floorMod(now, it.size)] }, Modifier.padding(top = 12.dp)) { draft.text = it } } }
        item("shift") { Changes(logs, now, adult) }
        if (notes.size > 5 || q.isNotEmpty()) item("find") { Field(q, { q = it }, "Search your notes", Modifier.fillMaxWidth(), icon = "search", fill = pal.card) }
        if (notes.isEmpty()) item("none") { if (q.isEmpty()) Card(Modifier.fillMaxWidth()) { Empty("note", "No older notes yet", "What you write stays here, day by day. You can also write about a day that is over: open it in the calendar.") } else Fine("Nothing found for \u201c${q.trim()}\u201d.") }
        notes.groupBy { it.first.date().let { d -> d.year * 12 + d.monthValue } }.forEach { (k, l) -> item("m$k") { T(l.first().first.date().format(MONTH), 16, 700, m = Modifier.padding(start = 6.dp, top = 8.dp)) }
            l.forEach { (d, x) -> item("d$d") { Entry(d, x, adult) } } }
    } }

@Composable
private fun Entry(d: Int, l: DayLog, adult: Boolean) { val p = pal; val signs = (l.signs.entries.filter { adult || Sign.of(it.key)?.adult != true }.sortedByDescending { it.value }.map { Sign.label(it.key) } + l.feels.map { it.label }).take(5)
    Card(Modifier.fillMaxWidth(), PaddingValues(14.dp), onClick = { go(At.Day(d)) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { DateTile(d, l.bleed?.let { hue.period }); Column(Modifier.weight(1f)) { T(l.note.trim(), 15, 400, lines = 5, lh = 1.42f); if (signs.isNotEmpty()) T(signs.joinToString(", "), 13, 400, p.ink2, Modifier.padding(top = 6.dp), lines = 2) }; if (l.mood > 0) Face(l.mood, 26.dp) } } }

/** What got stronger, weaker, new or gone since the week before. */
@Composable
private fun Changes(logs: Map<Int, DayLog>, now: Int, adult: Boolean) { val p = pal; val h = hue; val l = remember(logs, now) { shifts(logs, now).filter { adult || Sign.of(it.code)?.adult != true }.take(5) }; val mood = { r: IntRange -> r.mapNotNull { logs[it]?.mood?.takeIf { m -> m > 0 } }.let { if (it.size < 3) null else it.average() } }; val a = mood(now - 6..now); val b = mood(now - 13..now - 7); val m = if (a != null && b != null && abs(a - b) >= .5) a - b else null
    Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 12.dp)) { Cap("swap", "What changed", h.late) { More("Patterns") { go(At.Signs()) } }
        if (l.isEmpty() && m == null) T(if (logs.keys.count { it > now - 14 } < 6) "After two weeks with a few check-ins you see here what got better or worse." else "Nothing much against the week before.", 14, 400, p.ink2, Modifier.padding(top = 4.dp, bottom = 4.dp))
        @Composable fun line(name: String, word: String, up: Boolean, good: Boolean, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().tap(name, onClick = onClick).padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(30.dp).background(if (good) p.sunk else h.late.soft, CircleShape), Alignment.Center) { Ico(if (up) "up2" else "down2", 15.dp, if (good) p.ink2 else h.late.text, w = 2.4f) }; T(name, 15, 600, m = Modifier.weight(1f), lines = 2); T(word, 13, 450, p.ink2, Modifier.widthIn(max = 180.dp), TextAlign.End, 2) }
        if (m != null) line("Mood", if (m > 0) "Better than the week before" else "Lower than the week before", m > 0, m > 0) { go(At.Signs(true)) }
        l.forEach { x -> line(Sign.label(x.code), x.word, x.now > x.was, x.now < x.was) { go(At.Sign(x.code)) } } } }

// ── health records ──
private fun LazyListScope.records(r: List<Record>) {
    if (r.isEmpty()) item("none") { Fine("Blood values, scans, vaccines and medicines, in one place for the next visit to the doctor. They go into the report as well.") }
    Kind.entries.filter { it.number }.forEach { k -> val l = r.filter { it.kind == k }.sortedBy { it.day }; if (l.isNotEmpty()) item(k.name) { Values(k, l) } }
    val rest = r.filter { !it.kind.number }.sortedByDescending { it.day }; if (rest.isNotEmpty()) item("rest") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 6.dp)) { Cap("shield", "Kept here", hue.egg); rest.forEach { x -> Lead(x.kind.icon, x.title.ifBlank { x.kind.label }, "${if (x.title.isBlank()) "" else x.kind.label + ", "}${mid(x.day)}" + (if (x.note.isBlank()) "" else ". ${x.note.replace('\n', ' ')}"), hue.egg) { go(At.OneRecord(x)) } } } }
    item("add") { Card(Modifier.fillMaxWidth()) { Cap("plus", "Add", hue.egg); Kinds(Modifier.padding(top = 12.dp)) { go(At.OneRecord(null, it)) } } }
}
@Composable
private fun Kinds(m: Modifier, onPick: (Kind) -> Unit) { val p = pal; Column(m, Arrangement.spacedBy(8.dp)) { Kind.entries.chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEach { k -> Row(Modifier.weight(1f).tap(k.label) { onPick(k) }.clip(R16).background(p.sunk).heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico(k.icon, 19.dp, hue.egg.text, w = 2f); Fit(k.label, 13, 600, m = Modifier.weight(1f), lines = 2, lh = 1.2f) } }; if (r.size == 1) Spacer(Modifier.weight(1f)) } } } }

/** One kind of value over time: the last one big, all of them as a line, and what it means where that is the same everywhere. */
@Composable
private fun Values(k: Kind, l: List<Record>) { val p = pal; val h = hue; val pregnant = Her.bump != null; var at by remember(l) { mutableStateOf<Int?>(null) }; var all by remember { mutableStateOf(false) }; val x = l[at ?: l.lastIndex]; val word = x.word(pregnant && x === l.last())
    Card(Modifier.fillMaxWidth().animateContentSize(snappy())) { Cap(k.icon, k.label, h.egg) { IcoBtn("plus", "New value: ${k.label}", size = 36.dp) { go(At.OneRecord(null, k)) } }
        Amount(x.said.substringBefore(' '), k.unit, 30, 750, m = Modifier.padding(top = 2.dp)); T(mid(x.day) + (word?.let { ". ${it.first}" } ?: ""), 14, 500, if (word?.second == false) p.warnText else p.ink2)
        if (l.size > 1) ValueChart(k, l, at, if (k == Kind.Hb) listOf(if (pregnant) 11f else 12f) else if (k == Kind.Pressure) listOf(140f, 90f) else if (k == Kind.Sugar) listOf(if (pregnant) 92f else 100f) else emptyList(), Modifier.padding(top = 14.dp)) { at = it }
        if (k == Kind.Pressure && l.size > 1) Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(16.dp)) { Key("Upper value") { drawCircle(h.period.c, 4.5f.dp.toPx()) }; Key("Lower value") { drawCircle(h.early.c, 4.5f.dp.toPx()) } }
        l.reversed().take(if (all) 60 else 3).forEach { r -> Row(Modifier.fillMaxWidth().tap("Change ${r.said}") { go(At.OneRecord(r)) }.padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T(mid(r.day), 14, 450, p.ink2, Modifier.weight(1f), lines = 1); T(r.said, 14, 650, lines = 1); Ico("next", 14.dp, p.ink3) } }
        if (l.size > 3) More(if (all) "Fewer" else "All ${l.size}") { all = !all } } }

private val MONTH_YEAR = java.time.format.DateTimeFormatter.ofPattern("MMM yyyy", java.util.Locale.ENGLISH)
private fun nice(span: Float): Float { var s = 1f; while (s * 10 <= span) s *= 10; while (s > span) s /= 10; return when { span / s >= 6 -> s * 2; span / s >= 3 -> s; else -> s / 2 } }
@Composable
private fun ValueChart(k: Kind, l: List<Record>, at: Int?, marks: List<Float>, m: Modifier, onAt: (Int?) -> Unit) { val p = pal; val h = hue; val tm = rememberTextMeasurer(); val e = rememberEnter("v${k.name}${l.size}", 900); val buzz = rememberBuzz(); val set by rememberUpdatedState(onAt); val vs = l.map { it.v } + (if (k.two) l.map { it.w } else emptyList()); val lo0 = vs.min(); val hi0 = vs.max(); val near = marks.filter { it > lo0 - (hi0 - lo0) - 1 && it < hi0 + (hi0 - lo0) + 1 }; val lo1 = minOf(lo0, near.minOrNull() ?: lo0); val hi1 = maxOf(hi0, near.maxOrNull() ?: hi0); val pad = max((hi1 - lo1) * .12f, k.step); val lo = lo1 - pad; val hi = hi1 + pad; val d0 = l.first().day; val span = max(1, l.last().day - d0)
    Spacer(m.fillMaxWidth().height(130.dp).semantics { contentDescription = "${k.label} from ${mid(d0)} to ${mid(l.last().day)}: ${l.joinToString { it.said }}" }.pointerInput(l) { awaitEachGesture { val left = 38.dp.toPx(); var last = -1; fun pick(x: Float) { val d = d0 + (x - left) / (size.width - left - 8.dp.toPx()) * span; val i = l.indices.minBy { abs(l[it].day - d) }; if (i != last) { last = i; buzz.tick(); set(i) } }
        val d = awaitFirstDown(); pick(d.position.x); while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; pick(c.position.x); if (abs(c.position.x - d.position.x) > 12.dp.toPx()) c.consume() }; set(null) } }.drawWithCache {
        val left = 38.dp.toPx(); val foot = 20.dp.toPx(); val hh = size.height - foot; val x = { d: Int -> left + (size.width - left - 8.dp.toPx()) * (d - d0) / span }; val y = { v: Float -> hh * (hi - v) / (hi - lo) }; val small = style(11, 550, p.ink3); val step = nice(hi - lo); val grid = generateSequence(kotlin.math.ceil(lo / step) * step) { it + step }.takeWhile { it <= hi }.map { it to tm.measure(if (step < 1) "%.1f".format(java.util.Locale.ENGLISH, it) else "%.0f".format(it), small) }.toList()
        val a = l.map { Offset(x(it.day), y(it.v)) }; val b = if (k.two) l.map { Offset(x(it.day), y(it.w)) } else emptyList(); val la = smooth(a.distinctBy { it.x }); val lb = smooth(b.distinctBy { it.x }); val f = if (span > 300) MONTH_YEAR else DM; val first = tm.measure(d0.date().format(f), small); val end = tm.measure(l.last().day.date().format(f), small); val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())); val one = if (k.two) h.period else h.egg
        onDrawBehind { for ((v, t) in grid) { drawLine(p.line, Offset(left, y(v)), Offset(size.width, y(v)), 1.dp.toPx()); drawText(t, topLeft = Offset(0f, y(v) - t.size.height / 2f)) }; for (v in near) drawLine(p.ink2, Offset(left, y(v)), Offset(size.width, y(v)), 1.4f.dp.toPx(), pathEffect = dash)
            drawText(first, topLeft = Offset(left, size.height - first.size.height)); if (d0 != l.last().day) drawText(end, topLeft = Offset(size.width - end.size.width, size.height - end.size.height))
            clipRect(right = left + (size.width - left) * e.value + 8.dp.toPx()) { val st = Stroke(2.4f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round); drawPath(la, one.c, style = st); if (k.two) drawPath(lb, h.early.c, style = st); fun dots(o: List<Offset>, c: Color) = o.forEachIndexed { i, q -> if (i == at) drawCircle(c, 7.dp.toPx(), q); drawCircle(p.card, 5.5f.dp.toPx(), q, alpha = if (i == at) 0f else 1f); drawCircle(c, 4.dp.toPx(), q) }
                dots(a, one.c); dots(b, h.early.c) } } }) }

@Composable
internal fun RecordSheet(r: Record?, k0: Kind?) { val p = pal; val h = hue; val close = LocalClose.current; val buzz = rememberBuzz(); val now = Hub.now; var kind by remember { mutableStateOf(r?.kind ?: k0) }; val k = kind
    if (k == null) { Tall("New record", "What would you like to keep?") { Kinds(Modifier) { buzz.tick(); kind = it } }; return }
    fun say(v: Float) = if (v <= 0) "" else if (v == v.toInt().toFloat()) "${v.toInt()}" else "%.2f".format(java.util.Locale.ENGLISH, v).trimEnd('0')
    var v by remember { mutableStateOf(say(r?.v ?: 0f)) }; var w by remember { mutableStateOf(say(r?.w ?: 0f)) }; var title by remember { mutableStateOf(r?.title ?: "") }; var note by remember { mutableStateOf(r?.note ?: "") }; var day by remember { mutableIntStateOf(r?.day ?: now) }; var part by remember { mutableIntStateOf(0) }
    val a = v.toFloatOrNull(); val b = w.toFloatOrNull(); val fine = a != null && a in k.low..k.high; val fine2 = !k.two || b != null && b in 30f..200f && a != null && b < a; val ok = if (k.number) fine && fine2 else title.isNotBlank(); val word = if (k.number && ok) Record("", day, k, a!!, b ?: 0f).word(Her.bump != null && now - day < 60) else null
    Tall(k.label, mid(day)) { Seg(listOf(if (k.number) "Value" else "What", "Day", "Notes"), part, Modifier.fillMaxWidth()) { part = it }; Spacer(Modifier.height(14.dp))
        when (part) { 0 -> if (k.number) { Field(v, { v = it }, if (k.two) "Upper value, for example 118" else "For example ${say(k.usual)}", Modifier.fillMaxWidth(), number = true, unit = k.unit); if (k.two) Field(w, { w = it }, "Lower value, for example 76", Modifier.padding(top = 8.dp).fillMaxWidth(), number = true, unit = k.unit)
                T(if (v.isNotEmpty() && !fine) "Please check: usually between ${say(k.low)} and ${say(k.high)} ${k.unit}." else if (k.two && w.isNotEmpty() && !fine2) "The lower value has to be smaller than the upper one." else word?.first ?: if (k.unit == "ng/mL" || k == Kind.Tsh || k == Kind.B12) "The usual range stands on the report of the laboratory." else "", 14, 500, if (v.isNotEmpty() && !fine || k.two && w.isNotEmpty() && !fine2 || word?.second == false) p.warnText else p.ink2, Modifier.padding(top = 10.dp, start = 4.dp)) }
            else Field(title, { title = it.take(120) }, when (k) { Kind.Scan -> "What was looked at"; Kind.Screen -> "Which test, and its result"; Kind.Vaccine -> "Which vaccine"; Kind.Diagnosis -> "What was found"; Kind.Medicine -> "Which medicine, and how much"; Kind.Surgery -> "Which operation"; else -> "What is it about" }, Modifier.fillMaxWidth())
            1 -> DatePick(day, now - 366 * 40, now) { day = it }
            else -> Lines(note, when (k) { Kind.Medicine -> "How often, since when, who prescribed it"; Kind.Vaccine -> "Which dose, when the next one is due"; else -> "Where, which doctor, what was said" }, min = 120.dp) { note = it.take(2000) } }
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(8.dp)) { if (r != null) SoftBtn("Delete", Modifier.weight(.8f), "trash", tall = true) { val undo = Her.drop(r); close(); Say.it("Record deleted", "Undo") { undo() } }
            Btn("Save", Modifier.weight(1f), "check", h.egg.c, h.egg.ink, enabled = ok) { buzz.confirm(); Her.put(Record(r?.id ?: Her.id(), day, k, if (k.number) a!! else 0f, if (k.two) b!! else 0f, title.trim(), note.trim())); close() } } } }

// ── tablets ──
/** What is often taken, when, and what to look out for. */
private class Preset(val name: String, val min: Int, val hint: String, val ways: Set<Way>, val run: Int = 0, val rest: Int = 0, val adult: Boolean = false)
private val EVERY = Way.entries.toSet()
private val PRESETS = listOf(Preset("The pill", 21 * 60, "At the same time every day", setOf(Way.Track, Way.After, Way.Change), 21, 7, true), Preset("Folic acid", 9 * 60, "Every day, with or without food", setOf(Way.Baby, Way.Bump)), Preset("Iron and folic acid", 21 * 60, "With lemon water, one hour away from tea, coffee and milk", setOf(Way.Bump, Way.After)), Preset("Iron", 11 * 60, "With lemon water, one hour away from tea, coffee and milk", setOf(Way.Track, Way.Baby, Way.Change)),
    Preset("Calcium", 13 * 60, "With a meal, and at another time than iron", setOf(Way.Bump, Way.After, Way.Change)), Preset("Vitamin D", 13 * 60, "With a meal that has some fat. Often once a week", EVERY, 1, 6), Preset("Thyroid tablet", 7 * 60, "On an empty stomach, half an hour before breakfast", EVERY), Preset("Hormones", 21 * 60, "At the same time every day", setOf(Way.Change)), Preset("Blood pressure tablet", 9 * 60, "At the same time every day", setOf(Way.Change)))
private fun hint(t: Tablet) = PRESETS.firstOrNull { it.name.equals(t.name.trim(), true) }?.hint ?: ""

@Composable
internal fun TabletsPage() { val p = pal; val h = hue; val l = Her.tablets; val now = Hub.now; val logs = Her.logs; val way = Her.setup.way
    Leaf("Tablets", { IcoBtn("plus", "New tablet") { go(At.OneTablet(null)) } }) {
        if (l.isEmpty()) item("none") { Card(Modifier.fillMaxWidth()) { Empty("pill", "Nothing here yet", "What you take every day gets a tick on the first page of this section, and a reminder if you like.") } }
        l.forEach { t -> item(t.id) { val first = logs.entries.filter { t.id in it.value.took }.minOfOrNull { it.key }; val row = (now - 13..now).toList(); val due = row.filter { first != null && it >= first && t.due(it) && (it < now || t.id in Her.day(it).took) }; val took = due.count { t.id in Her.day(it).took }
            Card(Modifier.fillMaxWidth(), PaddingValues(16.dp), onClick = { go(At.OneTablet(t)) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Badge("pill", h.late); Column(Modifier.weight(1f)) { T(t.name, 16, 650, lines = 2); T((if (t.on) clock(t.min) else "Without a reminder") + pack(t, now), 13, 400, p.ink2, lines = 2) }; Ico("next", 16.dp, p.ink3) }
                hint(t).let { if (it.isNotEmpty()) T(it, 13, 400, p.ink2, Modifier.padding(top = 10.dp)) }
                if (due.isNotEmpty()) { Row(Modifier.fillMaxWidth().padding(top = 14.dp).semantics { contentDescription = "Taken on $took of ${due.size} days" }, Arrangement.SpaceBetween) { row.forEach { d -> val on = t.id in Her.day(d).took; Column(horizontalAlignment = Alignment.CenterHorizontally) { Spacer(Modifier.size(16.dp).drawBehind { if (on) drawCircle(h.early.c, 7.dp.toPx()) else if (d in due) drawCircle(p.ink3, 6.dp.toPx(), style = Stroke(1.8f.dp.toPx())) else drawCircle(p.line, 2.5f.dp.toPx()) }); T("MTWTFSS"[d.date().dayOfWeek.value - 1].toString(), 11, 550, if (d == now) p.ink else p.ink3, Modifier.padding(top = 4.dp)) } } }
                    T("Taken on $took of ${due.size} days in the last two weeks", 13, 500, p.ink2, Modifier.padding(top = 8.dp)) } } } }
        val more = PRESETS.filter { x -> way in x.ways && !(x.adult && Her.teen) && l.none { it.name.equals(x.name, true) } }; if (more.isNotEmpty()) item("add") { Card(Modifier.fillMaxWidth()) { T("Often taken", 16, 650, m = Modifier.padding(bottom = 12.dp)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { more.forEach { x -> SoftBtn(x.name, icon = "plus") { go(At.OneTablet(Tablet("", x.name, x.min, false, x.run, x.rest, if (x.run > 0) now else 0))) } } } } }
        item("fine") { Fine("Only take what your doctor or pharmacist agreed to, above all in a pregnancy. This list reminds you, it does not prescribe.") } } }

@Composable
internal fun TabletSheet(t: Tablet?) { val p = pal; val h = hue; val close = LocalClose.current; val buzz = rememberBuzz(); val now = Hub.now; val old = t?.id?.isNotEmpty() == true; val notify = rememberNotify(); var name by remember { mutableStateOf(t?.name ?: "") }; var min by remember { mutableIntStateOf(t?.min ?: (9 * 60)) }; var on by remember { mutableStateOf(t?.on ?: false) }
    var how by remember { mutableIntStateOf(if (t == null || t.run <= 0) 0 else if (t.run == 1) 1 else 2) }; var run by remember { mutableIntStateOf(t?.run?.takeIf { it > 1 } ?: 21) }; var rest by remember { mutableIntStateOf(t?.rest?.takeIf { it > 0 && t.run > 1 } ?: 7) }; var from by remember { mutableIntStateOf(t?.from?.takeIf { it > 0 } ?: now) }
    Tall(if (old) "Tablet" else "New tablet", hint(Tablet("", name)).ifEmpty { null }) { Field(name, { name = it.take(60) }, "Name", Modifier.fillMaxWidth()); Seg(listOf("Every day", "Once a week", "With a break"), how, Modifier.fillMaxWidth().padding(top = 12.dp)) { how = it }
        if (how == 1) { T("On which day?", 15, 600, m = Modifier.padding(top = 16.dp, bottom = 10.dp)); Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { for (i in 1..7) { val me = from.date().dayOfWeek.value == i; Box(Modifier.size(42.dp).tap(java.time.DayOfWeek.of(i).name.lowercase().cap()) { buzz.tick(); from = now - Math.floorMod(now.date().dayOfWeek.value - i, 7) }.background(if (me) h.late.c else p.sunk, CircleShape), Alignment.Center) { T("MTWTFSS"[i - 1].toString(), 15, 650, if (me) h.late.ink else p.ink) } } } }
        if (how == 2) { Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { listOf(21 to 7, 24 to 4, 26 to 2).forEach { (a, b) -> Chip("$a and $b", run == a && rest == b, fill = p.sunk) { buzz.tick(); run = a; rest = b } } }; T("$run days of tablets, then $rest without. When did you take the first one of this pack?", 14, 400, p.ink2, Modifier.padding(top = 10.dp, bottom = 10.dp)); DatePick(from, now - 60, now) { from = it } }
        Toggle("Remind me", if (on) "It says nothing private, unless you allow it under the shield" else "Every time it is due", on, Modifier.padding(top = 18.dp)) { x -> if (x) notify { on = true } else on = false }
        if (on) TimePick(min, Modifier.padding(top = 4.dp)) { min = it }
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(8.dp)) { if (old) SoftBtn("Delete", Modifier.weight(.8f), "trash", tall = true) { val undo = Her.drop(t!!); close(); Say.it("${t.name} deleted", "Undo") { undo() } }
            Btn("Save", Modifier.weight(1f), "check", h.late.c, h.late.ink, enabled = name.isNotBlank()) { buzz.confirm(); Her.put(Tablet(if (old) t!!.id else Her.id(), name.trim(), min, on, when (how) { 0 -> 0; 1 -> 1; else -> run }, when (how) { 0 -> 0; 1 -> 6; else -> rest }, if (how == 0) 0 else from)); close() } }
        if (how == 2 && !Her.teen) More("Forgot one?") { open("pill") } } }
