package cvapps.startrack.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cvapps.startrack.ui.*
import kotlin.math.exp
import kotlin.math.roundToInt

/** The four parts of a cycle: what happens, how it often feels, and what fits, with this person's own dates and days. */
@Composable
internal fun PhasesPage(first: Phase?) { val p = pal; val h = hue; val s = Her.story; val b = rememberBook(); val pat = Her.patterns; val buzz = rememberBuzz(); var ph by remember { mutableStateOf(first ?: s.phase ?: Phase.Menstrual) }; val n = s.typical.roundToInt().coerceIn(21, 120); val l = parts(s, n); val (a, z, _) = l.first { it.third == ph }; val tone = h.of(ph); val t = b[ph.topic]
    Leaf("The four phases") {
        item("pick") { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Phase.entries.forEach { x -> val on = x == ph; val c = h.of(x); Column(Modifier.weight(1f).tap(x.label) { if (!on) { buzz.tick(); ph = x } }.clip(R16).background(if (on) c.c else p.card).padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Spacer(Modifier.size(9.dp).background(if (on) c.ink else c.c, CircleShape)); Fit(x.short, 12, 650, if (on) c.ink else p.ink, Modifier.padding(top = 6.dp)) } } } }
        item("curves") { Hormones(s, n, l, ph, Modifier.fillMaxWidth()) }
        if (t != null) item("what") { Card(Modifier.fillMaxWidth()) { T(ph.label, 22, 750); val here = s.phase == ph && s.eggs
            T((if (z > a) "Days $a to $z" else "Day $a") + " of your cycle" + (if (here) ". You are here today" else "") + ".", 14, 600, tone.text, Modifier.padding(top = 2.dp))
            t.text.forEach { T(it, 15, 400, m = Modifier.padding(top = 10.dp), lh = 1.45f) }; t.points.forEach { Point(it, tone) } } }
        val mood = pat.moods[ph]; val signs = pat.traces.filter { it.phase == ph && it.with >= 2 && (Sign.of(it.code)?.adult != true || !Her.teen) }.take(3)
        if (mood != null || signs.isNotEmpty()) item("you") { Card(Modifier.fillMaxWidth(), fill = tone.soft) { T("How it is for you", 16, 650); if (mood != null) Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Face(mood.roundToInt().coerceIn(1, 5), 30.dp); T("Your mood is ${"%.1f".format(java.util.Locale.ENGLISH, mood)} of 5 on average in these days.", 14, 500, m = Modifier.weight(1f)) }
            signs.forEach { x -> Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Box(Modifier.size(30.dp), Alignment.Center) { Ico("pattern", 20.dp, tone.text) }; T("${x.label}, in ${x.with} of ${x.of} cycles.", 14, 500, m = Modifier.weight(1f)) } } } }
        if (t != null && t.helps.isNotEmpty()) item("helps") { Card(Modifier.fillMaxWidth()) { Cap("check", "What helps now", tone); t.helps.forEach { Point(it, tone, "check") } } }
        val tips = b.tips(ph.name.lowercase(), !Her.teen); if (tips.isNotEmpty()) item("tips") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 6.dp)) { Cap("sparkle", "Ideas for these days", tone); tips.forEach { x -> Lead(x.icon, x.title, x.text, tone) { open(x.topic) } } } }
        if (t != null && t.doctor.isNotEmpty()) item("doc") { Card(Modifier.fillMaxWidth()) { Cap("shield", "When to see a doctor"); t.doctor.forEach { Point(it, null) } } }
        item("fine") { Fine(if (s.setup.guard.stops) "With the pill, an injection or a hormonal coil there are no real phases, because no egg ripens. This is how it goes without them." else "The days are worked out from your own cycles. Nobody's body keeps to them exactly.") } }
}
/** A line of a list with its mark. */
@Composable internal fun Point(s: String, tone: Tone?, icon: String? = null, m: Modifier = Modifier) = Row(m.padding(top = 10.dp), Arrangement.spacedBy(12.dp)) { if (icon != null) Ico(icon, 18.dp, tone?.text ?: pal.ink2, Modifier.padding(top = 1.dp), 2.3f) else Spacer(Modifier.padding(top = 7.dp, start = 4.dp, end = 4.dp).size(7.dp).background(tone?.c ?: pal.ink3, CircleShape)); T(s, 15, 400, m = Modifier.weight(1f), lh = 1.4f) }

private fun bell(d: Float, at: Float, l: Float, r: Float = l): Float { val x = (d - at) / (if (d < at) l else r); return exp(-x * x / 2) }
/** How three hormones usually rise and fall, drawn over this person's days. A sketch and no measurement, and it says so. */
@Composable
private fun Hormones(s: Story, n: Int, l: List<Triple<Int, Int, Phase>>, ph: Phase, m: Modifier) { val p = pal; val h = hue; val e = rememberEnter("hormones", 1300); val ov = l.first { it.third == Phase.Ovulation }.first + .5f; val mid = ov + (n - ov) / 2f; val w = (n - ov) / 4.6f; val today = s.day?.takeIf { it in 1..n && s.eggs && !s.missed }
    Card(m) { Cap("wave", "What the hormones do", h.early) { More("More") { open("hormones") } }
        Spacer(Modifier.padding(top = 12.dp).fillMaxWidth().height(150.dp).semantics { contentDescription = "Oestrogen rises until ovulation and again after it. LH peaks a day before ovulation. Progesterone rises after ovulation and falls before the next period." }.drawWithCache {
            val u = size.width / n; val top = 10.dp.toPx(); val hh = size.height - top; fun path(f: (Float) -> Float) = Path().apply { for (i in 0..n * 4) { val d = i / 4f; val y = top + hh * (1 - f(d).coerceIn(0f, 1f)); if (i == 0) moveTo(0f, y) else lineTo(d * u, y) } }
            val es = path { d -> .1f + .8f * bell(d, ov - 1.5f, ov * .24f, 1.5f) + .42f * bell(d, mid, w) }; val pr = path { d -> .05f + .85f * bell(d, mid, w * .95f) }; val lh = path { d -> .08f + .9f * bell(d, ov - .8f, .75f) }; val (a, z, _) = l.first { it.third == ph }
            onDrawBehind { drawRoundRect(h.of(ph).soft, Offset((a - 1) * u, 0f), Size((z - a + 1) * u, size.height), CornerRadius(10.dp.toPx())); drawLine(p.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                clipRect(right = size.width * e.value, bottom = size.height + 4) { val st = Stroke(2.4f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round); drawPath(lh, h.egg.c, style = st); drawPath(pr, h.late.c, style = st); drawPath(es, h.early.c, style = st) }
                if (today != null) { val x = (today - .5f) * u; drawLine(p.ink, Offset(x, 16.dp.toPx()), Offset(x, size.height), 1.5f.dp.toPx()); drawCircle(p.card, 11.dp.toPx(), Offset(x, 11.dp.toPx())); drawCircle(p.ink, 9.dp.toPx(), Offset(x, 11.dp.toPx())); starShape(p.bg, Offset(x, 11.dp.toPx()), 18.dp.toPx()) } } })
        Band(s, n, Modifier.padding(top = 8.dp)); FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(6.dp)) { Key("Oestrogen") { drawCircle(h.early.c, 4.5f.dp.toPx()) }; Key("LH, starts ovulation") { drawCircle(h.egg.c, 4.5f.dp.toPx()) }; Key("Progesterone") { drawCircle(h.late.c, 4.5f.dp.toPx()) } }
        T("A sketch of the usual course, not a measurement of yours." + if (today != null) " The star is today." else "", 12, 400, p.ink3, Modifier.padding(top = 10.dp))
        if (s.missed && s.eggs) T("Your period is ${days(s.late)} late. Until it comes, nobody can say which part of the cycle you are in.", 14, 500, p.ink2, Modifier.padding(top = 8.dp)) } }
