package cvapps.startrack.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.ui.*

/** A number with its name, for a row of them. */
@Composable internal fun Fact(v: String, unit: String, label: String, m: Modifier = Modifier) = Column(m) { Amount(v, unit, 24, 750); T(label, 13, 450, pal.ink2, lines = 1) }

/** Every period and every cycle so far, as bars that can be compared at a glance. */
@Composable
internal fun PastPage() { val p = pal; val h = hue; val s = Her.story; val now = s.now; val list = s.periods.reversed(); val longest = maxOf(s.cycles.filter { !it.odd }.maxOfOrNull { it.length } ?: 0, s.day ?: 0, 35)
    Leaf("History", { IcoBtn("plus", "Add a period") { go(At.Month(tick = true)) } }) {
        if (list.isEmpty()) item("none") { Card(Modifier.fillMaxWidth()) { Empty("clock", "No period yet", "Tick the days of your last periods in the calendar. Three or more make a good forecast.", action = "Open calendar") { go(At.Month(tick = true)) } } }
        else { item("facts") { Card(Modifier.fillMaxWidth()) { Row { Fact(s.average?.toString() ?: "\u2013", "days", "Cycle", Modifier.weight(1f)); Fact("${s.bleed}", "days", "Period", Modifier.weight(1f)); Fact(s.vary?.let { "$it" } ?: "\u2013", "days", "Difference", Modifier.weight(1f)) }
                val teen = Her.teen; T(when { s.good.size < 3 -> "After three full cycles there is more to say here. So far: ${s.good.size}."; s.rhythm == "Regular" -> "Regular: your cycles differ by ${days(s.vary!!)} at most. Up to 9 is usual."; else -> "${s.rhythm}: from ${s.shortest} to ${s.longest} days. Up to 9 days of difference is usual" + (if (teen) ", in the first years after the first period it can be much more." else ".") }, 14, 400, p.ink2, Modifier.padding(top = 12.dp))
                More("What is normal?") { open("normal") } } }
            item("key") { FlowRow(Modifier.fillMaxWidth().padding(horizontal = 6.dp), Arrangement.spacedBy(16.dp)) { Key("Period") { drawRoundRect(h.period.c, cornerRadius = CornerRadius(4.dp.toPx())) }; Key("Rest of the cycle") { drawRoundRect(p.line, cornerRadius = CornerRadius(4.dp.toPx())) }; if (s.eggs && list.any { x -> val c = s.cycles.firstOrNull { it.start == x.start }; if (c == null) s.ov?.day?.let { it <= now } == true else c.ov != null && !c.odd }) Key("Ovulation") { drawCircle(h.egg.c, 5.dp.toPx()) } } }
            item("bars") { Card(Modifier.fillMaxWidth(), PaddingValues(vertical = 8.dp)) { list.forEachIndexed { i, x -> val c = s.cycles.firstOrNull { it.start == x.start }; val open = c == null; val e = s.endOf(x); val bleed = (if (x.open) minOf(e, now) else e) - x.start + 1
                val len = c?.length ?: (s.day ?: (now - x.start + 1)); val ov = if (open) s.ov?.day?.takeIf { it <= now } else c!!.ov?.day; val odd = c?.odd == true
                Column(Modifier.fillMaxWidth().tap("Change this period") { go(At.Edit(x)) }.semantics(mergeDescendants = true) { contentDescription = "${withYear(x.start)}: ${days(bleed)} of bleeding, " + if (open) "going on" else "cycle of ${days(len)}" }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { T(if (i == 0 || e >= now - 330) mid(x.start) else withYear(x.start), 14, 600, m = Modifier.weight(1f), lines = 1); T(if (open) (if (s.start == x.start) "day $len" else "") else if (odd) (if (s.gaps.any { g -> g.first < c!!.next && g.last >= c.start }) "pregnancy" else "$len days, left out") else days(len), 14, 600, if (odd) p.ink3 else p.ink, lines = 1) }
                    val grow = rememberEnter("bar${x.start}", 700, i.coerceAtMost(8) * 40)
                    Spacer(Modifier.padding(top = 7.dp).fillMaxWidth().height(14.dp).drawBehind { val g = grow.value; val u = size.width / longest; val r = CornerRadius(size.height / 2); val w = (len.coerceAtMost(longest) * u * g).coerceAtLeast(size.height)
                        if (!odd) { drawRoundRect(p.sunk, size = Size(w, size.height), cornerRadius = r); if (open) (s.due?.takeIf { s.start == x.start && it > now })?.let { due -> drawRoundRect(p.line, Offset(1f, 1f), Size((due - x.start) * u * g - 2f, size.height - 2f), r, androidx.compose.ui.graphics.drawscope.Stroke(1.2f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))) } }
                        drawRoundRect(h.period.c, size = Size((bleed * u * g).coerceAtLeast(size.height), size.height), cornerRadius = r, alpha = if (odd) .45f else 1f)
                        if (ov != null && !odd) { val o = Offset((ov - x.start + .5f) * u * g, size.height / 2); drawCircle(p.card, 6.5f.dp.toPx(), o); drawCircle(h.egg.c, 4.5f.dp.toPx(), o) } })
                    T("Bled for ${days(bleed)}" + (if (x.open && s.on?.start == x.start) " so far" else if (x.open) ", as usual (no last day given)" else ""), 13, 400, p.ink2, Modifier.padding(top = 5.dp)) } } } }
            item("fine") { Fine("Tap a period to change it. A gap that is far too long for you is left out of the averages: most likely a period was not written down.") } }
    }
}

/** Changing the first or last day of a period, or taking it out. */
@Composable
internal fun EditSheet(x: Period) { val p = pal; val h = hue; val close = LocalClose.current; val buzz = rememberBuzz(); val now = Hub.now; val s = Her.story; var a by remember { mutableIntStateOf(x.start) }; var z by remember { mutableStateOf(if (x.open) null else x.end) }; var which by remember { mutableIntStateOf(0) }
    val others = Her.periods.filter { it.start != x.start }; val lo = others.filter { it.start < x.start }.maxOfOrNull { s.endOf(it) + 2 } ?: (now - 366 * 40); val hi = others.filter { it.start > x.start }.minOfOrNull { it.start - 2 } ?: now
    Tall("Change this period", if (z == null) "From ${mid(a)}, no last day yet" else "${span(a, z!!).cap()}, ${days(z!! - a + 1)}") {
        Seg(listOf("First day", "Last day"), which, Modifier.fillMaxWidth()) { which = it }; Spacer(Modifier.height(14.dp))
        key(which) { DatePick(if (which == 0) a else z, if (which == 0) lo else a, if (which == 0) minOf(hi, now) else minOf(hi, now, a + Period.LONGEST - 1)) { d -> if (which == 0) { val len = z?.let { it - a }; a = d; if (len != null) z = minOf(d + len, hi, now) } else z = d } }
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("Delete", Modifier.weight(.8f), "trash", tall = true) { val undo = Her.periods(others); close(); Say.it("Taken out of your calendar", "Undo") { undo() } }
            Btn("Save", Modifier.weight(1f), "check", h.period.c, h.period.ink, enabled = a != x.start || (z ?: 0) != x.end) { buzz.confirm(); val undo = Her.periods(others + Period(a, z ?: 0)); close(); Say.it("Changed", "Undo") { undo() } } } }
}
