package cvapps.startrack.cycle

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import cvapps.startrack.ui.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.max

private val ROW = 48.dp
private fun Int.month() = date().let { it.year * 12 + it.monthValue - 1 }
private fun first(month: Int) = LocalDate.of(Math.floorDiv(month, 12), Math.floorMod(month, 12) + 1, 1)
private fun rows(month: Int) = first(month).let { (it.dayOfWeek.value - 1 + it.lengthOfMonth() + 6) / 7 }

/** What a day looks like in a calendar. */
private enum class Look { None, Period, Expected, Fertile, Egg, EggSeen;  val group get() = when (this) { None -> 0; Period -> 1; Expected -> 2; else -> 3 } }
private fun Mark.look(adult: Boolean) = when { period -> Look.Period; expected -> Look.Expected; ovulation -> if (sure) Look.EggSeen else Look.Egg; fertile && adult -> Look.Fertile; else -> Look.None }

@Composable private fun WeekNames() = Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) { "MTWTFSS".forEach { Box(Modifier.weight(1f), Alignment.Center) { T("$it", 12, 600, pal.ink3) } } }

/** One month. The stretches of days are drawn behind the numbers in one go, so a period is one long pill, also over the end of a week. */
@Composable
private fun Grid(month: Int, picked: Int?, now: Int, look: (Int) -> Look, dot: (Int) -> Int, say: (Int) -> String, able: (Int) -> Boolean, m: Modifier = Modifier, /** The days after it are a little lighter: they are still to come. */ pale: Int = now, onDay: (Int) -> Unit) { val p = pal; val h = hue
    val one = first(month); val d0 = one.toEpochDay().toInt(); val lead = one.dayOfWeek.value - 1; val len = one.lengthOfMonth(); val n = rows(month); val looks = List(len) { look(d0 + it) }; val before = look(d0 - 1).group; val after = look(d0 + len).group
    Column(m.fillMaxWidth().clipToBounds().drawBehind { val w = size.width / 7; val row = ROW.toPx(); val ph = 38.dp.toPx(); val inset = 3.dp.toPx(); val dash = Stroke(1.5f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
        for (r in 0 until n) { var c = 0; while (c < 7) { val i = r * 7 + c - lead; val g = looks.getOrNull(i)?.group ?: 0; if (g == 0) { c++; continue }
            var e = c; while (e + 1 < 7 && looks.getOrNull(r * 7 + e + 1 - lead)?.group == g) e++
            // Where it goes on in the week before or after, the end is left open at the edge.
            val a = r * 7 + c - lead; val z = r * 7 + e - lead; val left = (if (a == 0) before else looks[a - 1].group) == g; val right = (if (z == len - 1) after else looks[z + 1].group) == g
            val x0 = c * w + if (left) (if (c == 0) -ph else 0f) else inset; val x1 = (e + 1) * w - if (right) (if (e == 6) -ph else 0f) else inset; val y = r * row + (row - ph) / 2; val rr = CornerRadius(ph / 2)
            when (g) { 1 -> drawRoundRect(h.period.c, Offset(x0, y), Size(x1 - x0, ph), rr); 2 -> { drawRoundRect(h.period.soft, Offset(x0, y), Size(x1 - x0, ph), rr); drawRoundRect(h.period.c, Offset(x0 + 1, y + 1), Size(x1 - x0 - 2, ph - 2), rr, dash) }; else -> drawRoundRect(h.egg.soft, Offset(x0, y), Size(x1 - x0, ph), rr) }
            c = e + 1 } }
        looks.forEachIndexed { i, l -> if (l == Look.Egg || l == Look.EggSeen) { val k = i + lead; val o = Offset((k % 7 + .5f) * w, (k / 7 + .5f) * row); if (l == Look.EggSeen) drawCircle(h.egg.c, 18.dp.toPx(), o) else drawCircle(h.egg.c, 17.dp.toPx(), o, style = Stroke(2.dp.toPx())) } }
        if (picked != null && picked - d0 in 0 until len) { val k = picked - d0 + lead; drawCircle(p.ink, 21.dp.toPx(), Offset((k % 7 + .5f) * w, (k / 7 + .5f) * row), style = Stroke(2.dp.toPx())) } }) {
        for (r in 0 until n) Row(Modifier.fillMaxWidth().height(ROW)) { for (c in 0..6) { val i = r * 7 + c - lead; if (i !in 0 until len) { Spacer(Modifier.weight(1f)); continue }; val d = d0 + i; val l = looks[i]; val can = able(d)
            val ink = when (l) { Look.Period -> h.period.ink; Look.EggSeen -> h.egg.ink; else -> if (!can) p.ink3 else if (d > pale && l == Look.None) p.ink2 else p.ink }; val k = dot(d)
            Box(Modifier.weight(1f).fillMaxHeight().tap(null, deep = true, enabled = can) { onDay(d) }.semantics(mergeDescendants = true) { contentDescription = say(d); selected = d == picked }, Alignment.Center) {
                T("${i + 1}", 15, if (d == now) 800 else if (l == Look.None) 500 else 650, ink, lines = 1)
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) { if (d == now) Spacer(Modifier.size(12.dp, 3.dp).background(ink, CircleShape)) else { if (k and 1 != 0) Spacer(Modifier.size(4.dp).background(if (l == Look.Period || l == Look.EggSeen) ink else h.late.c, CircleShape)); if (k and 2 != 0) Spacer(Modifier.size(4.dp).background(if (l == Look.Period || l == Look.EggSeen) ink else h.early.c, R12)) } } } } } }
}

/** The arrows and the name of the month. The name opens two wheels, for a date long ago. */
@Composable
private fun Months(month: Int, lo: Int, hi: Int, onMonth: (Int) -> Unit) { val p = pal; var wheels by remember { mutableStateOf(false) }
    Column(Modifier.animateContentSize(snappy())) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { IcoBtn("back", "Month before", size = 40.dp, fill = if (month > lo) p.sunk else Color.Transparent, ink = if (month > lo) p.ink else p.line) { if (month > lo) onMonth(month - 1) }
            Row(Modifier.weight(1f).tap("Pick month and year") { wheels = !wheels }.padding(vertical = 8.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Fit(first(month).format(MONTH), 17, 650); Ico(if (wheels) "minus" else "down", 14.dp, p.ink3) }
            IcoBtn("next", "Month after", size = 40.dp, fill = if (month < hi) p.sunk else Color.Transparent, ink = if (month < hi) p.ink else p.line) { if (month < hi) onMonth(month + 1) } }
        if (wheels) { val y0 = Math.floorDiv(lo, 12); val y1 = Math.floorDiv(hi, 12); Row(Modifier.fillMaxWidth(), Arrangement.Center) { Wheel(12, Math.floorMod(month, 12), { LocalDate.of(2024, it + 1, 1).format(MON) }, Modifier.width(110.dp)) { onMonth((Math.floorDiv(month, 12) * 12 + it).coerceIn(lo, hi)) }; Wheel(y1 - y0 + 1, Math.floorDiv(month, 12) - y0, { "${y0 + it}" }, Modifier.width(130.dp)) { onMonth(((y0 + it) * 12 + Math.floorMod(month, 12)).coerceIn(lo, hi)) } } } } }

/** Picks one day, anywhere a date is needed. */
@Composable
internal fun DatePick(at: Int?, from: Int, to: Int, m: Modifier = Modifier, onPick: (Int) -> Unit) { val now = Hub.now; val buzz = rememberBuzz(); var month by remember { mutableIntStateOf((at ?: now.coerceIn(from, to)).month()) }
    Column(m.fillMaxWidth()) { Months(month, from.month(), to.month()) { month = it }; WeekNames(); Grid(month, at, now, { Look.None }, { 0 }, { long(it) }, { it in from..to }, pale = to) { buzz.tick(); onPick(it) } } }

@Composable
internal fun MonthPage(day: Int?, tick: Boolean) { val p = pal; val h = hue; val s = Her.story; val now = s.now; val adult = !Her.teen; val buzz = rememberBuzz(); val scope = rememberCoroutineScope(); val close = LocalClose.current; val track = s.setup.way != Way.Bump
    var picked by remember { mutableIntStateOf(day ?: now) }; var edit by remember { mutableStateOf(tick) }; val was = remember(edit) { Her.periods.flatMap { x -> (x.start..minOf(now, s.endOf(x))) }.toSet() }; var ticks by remember(edit) { mutableStateOf(was) }
    val here = now.month(); val lo = minOf(here - 60, (s.periods.firstOrNull()?.start ?: now).month() - 6); val hi = here + 12; val st = rememberPagerState(((day ?: now).month().coerceIn(lo, hi)) - lo) { hi - lo + 1 }; val month = lo + st.currentPage
    val tall by animateDpAsState(ROW * rows(month), snappy(), label = "month"); val visits = Her.visits
    androidx.activity.compose.BackHandler(edit && !tick) { edit = false }
    fun save() { buzz.confirm(); val old = Her.periods; val open = old.lastOrNull()?.takeIf { it.open && it.start in ticks }?.start ?: 0; val runs = Period.of(ticks, open)
        // A period that was ticked up to today or yesterday, and is shorter than usual, may well go on.
        val last = runs.lastOrNull(); val l = if (last != null && !last.open && last.end >= now - 1 && last.end - last.start + 1 < s.bleed && last.start !in old.map { it.start }) runs.dropLast(1) + Period(last.start) else runs
        val undo = Her.periods(l); edit = false; Say.it("${l.size} ${if (l.size == 1) "period" else "periods"} in your calendar", "Undo") { undo() }; if (tick) close() }
    Leaf(if (edit) "Your period days" else "Calendar", { if (!edit) { if (month != here) SoftBtn("Today") { picked = now; scope.launch { st.animateScrollToPage(here - lo) } }; if (track) IcoBtn("edit", "Tick period days") { edit = true } } },
        foot = if (edit) ({ Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SoftBtn("Cancel", Modifier.weight(.8f), tall = true) { if (tick) close() else edit = false }; Btn("Save", Modifier.weight(1f), "check", h.period.c, h.period.ink, enabled = ticks != was) { save() } } }) else null) {
        item("grid") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 14.dp)) { Months(month, lo, hi) { scope.launch { st.scrollToPage(it - lo) } }; WeekNames()
            HorizontalPager(st, Modifier.fillMaxWidth().height(tall), beyondViewportPageCount = 1, verticalAlignment = Alignment.Top) { i -> val mo = lo + i
                if (edit) Grid(mo, null, now, { if (it in ticks) Look.Period else Look.None }, { 0 }, { "${long(it)}, ${if (it in ticks) "period" else "no period"}" }, { it <= now }) { d -> buzz.tick()
                    // The first tap on an empty stretch fills in as many days as usual. After that every tap is one day.
                    ticks = if (d in ticks) ticks - d else if ((d - 2..d + 2).any { it in ticks }) ticks + d else ticks + (d until d + s.bleed).filter { it <= now } }
                else Grid(mo, picked, now, { s.mark(it).look(adult) }, { d -> (if (Her.logs[d]?.told == true) 1 else 0) or (if (visits.any { it.day == d }) 2 else 0) }, { d -> long(d) + word(s, d, adult) }, { true }) { d -> buzz.tick(); picked = d } }
            if (!edit) FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp, start = 6.dp, end = 6.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(6.dp)) { if (track) { Key("Period") { drawCircle(h.period.c) }; Key("Likely") { drawCircle(h.period.soft); drawCircle(h.period.c, style = Stroke(1.2f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))) }
                if (s.eggs) { if (adult) Key("Fertile") { drawCircle(h.egg.soft) }; Key("Ovulation") { drawCircle(h.egg.c, size.width / 2 - 1.dp.toPx(), style = Stroke(1.8f.dp.toPx())) } } }; Key("Noted") { drawCircle(h.late.c, 2.5f.dp.toPx()) }; Key("Appointment") { drawCircle(h.early.c, 2.5f.dp.toPx()) } } } }
        if (edit) item("how") { Fine("Tap the first day and the usual ${days(s.bleed)} are filled in. Tap a day again to take it out. Go back month by month for older ones: the more there are, the better the forecast.") }
        else { item("day") { DayPanel(picked, Modifier.fillMaxWidth()) }; if (track) item("dates") { Dates(month, s, adult) } }
    }
}
private fun word(s: Story, d: Int, adult: Boolean) = s.mark(d).let { if (it.period) ", period" else if (it.expected) ", period likely" else if (it.ovulation) ", ovulation${if (it.sure) "" else " likely"}" else if (it.fertile && adult) ", fertile" else "" } + if (Her.logs[d]?.told == true) ", something noted" else ""

/** The day that is picked: where it is in the cycle, what was written down, and what can be done. */
@Composable
private fun DayPanel(d: Int, m: Modifier) { val p = pal; val h = hue; val s = Her.story; val now = s.now; val adult = !Her.teen; val l = Her.day(d); val buzz = rememberBuzz(); val k = s.dayOf(d); val mark = s.mark(d); val bump = Her.bump
    Card(m.animateContentSize(snappy())) { T(long(d), 18, 700); val ph = s.phase(d); val tone = if (mark.period || mark.expected) h.period else ph?.let { h.of(it) }
        val where = if (bump != null) (if (d >= bump.began && d <= bump.due + 14) "Week ${bump.week(d)} + ${bump.age(d) % 7}" + (if (d == bump.due) ", your due date" else "") else "") else listOfNotNull(k?.let { "Day $it" }, if (mark.period) "Period" else if (mark.expected) "Period likely" else if (mark.ovulation) (if (mark.sure) "Ovulation" else "Ovulation likely") else ph?.label, if (adult && mark.fertile) "fertile" else null).joinToString(", ")
        if (where.isNotEmpty()) Row(Modifier.padding(top = 3.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { if (tone != null && bump == null) Spacer(Modifier.size(9.dp).background(tone.c, CircleShape)); T(where, 14, 500, p.ink2) }
        s.ahead.firstOrNull { d in it.from..it.to && d > now && it.from != it.to }?.takeIf { bump == null }?.let { T("Your period may start between ${span(it.from, it.to)}.".replace(" to ", " and "), 14, 400, p.ink2, Modifier.padding(top = 6.dp)) }
        if (l.told || l.temp > 0 || l.lh > 0 || l.mucus != null) Noted(l, Modifier.padding(top = 12.dp), adult)
        Her.visits.filter { it.day == d }.forEach { v -> Row(Modifier.fillMaxWidth().padding(top = 10.dp).tap(v.title) { go(At.OneVisit(v)) }.clip(R16).background(p.sunk).padding(horizontal = 14.dp, vertical = 11.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico("calendar", 18.dp, h.early.text); T(v.title, 14, 600, m = Modifier.weight(1f), lines = 2); T(clock(v.min), 14, 500, p.ink2) } }
        if (d <= now) { val open = s.last?.takeIf { it.open && d >= it.start && d - it.start < 15 }; val can = Her.counts(d) && Her.setup.way != Way.Bump
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { Btn(if (l.told) "Change" else "Write it down", Modifier.weight(1f), "edit", p.sunk, p.ink, tall = false) { go(At.Day(d)) }
                if (can && open != null) SoftBtn("Last day of it", Modifier.weight(1.1f), "drop") { buzz.confirm(); val undo = Her.finish(d); Say.it("Period: ${span(open.start, d)}", "Undo") { undo() } }
                else if (can && !mark.period) SoftBtn("Period began", Modifier.weight(1.1f), "drop") { buzz.confirm(); val undo = Her.begin(d); Say.it("A period from ${mid(d)}", "Undo") { undo() } } } }
        else Row(Modifier.padding(top = 14.dp)) { SoftBtn("Add an appointment", Modifier.fillMaxWidth(), "plus") { go(At.OneVisit(Visit("", d, 600, ""))) } } } }

/** What was written down about a day, in a few chips and the first lines of the journal. */
@Composable
internal fun Noted(l: DayLog, m: Modifier = Modifier, adult: Boolean = !Her.teen, lines: Int = 3) { val p = pal; val h = hue
    Column(m) { FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            @Composable fun tag(s: String, tone: Tone?, lead: (@Composable () -> Unit)? = null) = Row(Modifier.clip(CircleShape).background(tone?.soft ?: p.sunk).padding(start = if (lead != null) 6.dp else 12.dp, end = 12.dp).height(32.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { lead?.invoke(); T(s, 13, 600, tone?.text ?: p.ink, lines = 1) }
            l.bleed?.let { b -> tag(if (b == Bleed.Spot) b.label else "${b.label} flow", h.period) { Drop(b, 18.dp, h.period.text) } }
            if (l.mood > 0) tag(MOODS[l.mood], null) { Face(l.mood, 21.dp) }
            l.signs.entries.sortedByDescending { it.value }.filter { adult || Sign.of(it.key)?.adult != true }.forEach { (c, v) -> tag(Sign.label(c) + if (v == 1) "" else ", ${STRENGTH[v].lowercase()}", h.late) }
            l.feels.sorted().forEach { tag(it.label, null) }
            if (l.energy > 0) tag(ENERGY[l.energy], null); if (l.sleep > 0) tag(SLEEP[l.sleep], null)
            if (adult) { if (l.temp > 0) tag("%.2f \u00b0C".format(java.util.Locale.ENGLISH, l.temp), h.egg); l.mucus?.let { tag("Fluid: ${it.label.lowercase()}", h.egg) }; if (l.lh > 0) tag(if (l.lh == 2) "Ovulation test positive" else "Ovulation test negative", h.egg); if (l.sex > 0) tag(if (l.sex == 1) "Sex, protected" else "Sex", null); if (l.test > 0) tag(if (l.test == 2) "Pregnancy test positive" else "Pregnancy test negative", null) } }
        if (l.note.isNotBlank()) T(l.note.trim(), 14, 400, p.ink2, Modifier.padding(top = 10.dp), lines = lines) } }

/** The dates of the month that is open, as a list. */
@Composable
private fun Dates(month: Int, s: Story, adult: Boolean) { val h = hue; val p = pal; val a = first(month).toEpochDay().toInt(); val z = a + first(month).lengthOfMonth() - 1
    val l = remember(month, s, Her.visits, adult) { buildList {
        s.periods.filter { s.endOf(it) >= a && it.start <= z }.forEach { x -> val e = s.endOf(x); if (e <= s.now || !x.open) add(Next('p', x.start, "Period", if (x.open) "Began ${mid(x.start)}" else "${span(x.start, e)}, ${days(e - x.start + 1)}")) else add(Next('p', x.start, "Period", "Since ${dayMonth(x.start)}")) }
        s.ahead.filter { it.start in a..z }.forEach { add(Next('p', it.start, "Period likely", if (it.from == it.to) dayMonth(it.start) else "Between ${span(it.from, it.to)}".replace(" to ", " and "))) }
        (a..z).filter { s.mark(it).ovulation }.forEach { o -> val e = s.egg(o); if (adult) add(Next('f', o - 5, "Fertile days", span(o - 5, o))); add(Next('o', o, if (e?.proof == Proof.Guess) "Ovulation likely" else "Ovulation", e?.proof?.label ?: "")) }
        Her.visits.filter { it.day in a..z }.forEach { add(Next('v', it.day, it.title.ifBlank { "Appointment" }, clock(it.min))) } }.sortedBy { it.day } }
    if (l.isNotEmpty()) Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("calendar", "Dates in ${first(month).format(MONTH)}"); l.forEach { x -> Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { DateTile(x.day, h.next(x.kind)); Column(Modifier.weight(1f)) { T(x.title, 15, 650, lines = 2); T(x.text, 13, 400, p.ink2, lines = 2) } } } } }
