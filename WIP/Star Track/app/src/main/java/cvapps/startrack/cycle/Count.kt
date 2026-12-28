package cvapps.startrack.cycle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.ui.*
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// Counting what the baby does, and timing what the womb does. Both go on when the page is closed, because only the moments are kept.

private const val HOUR = 3_600_000L
private val CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH); private val STAMP = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.ENGLISH)
private fun at(ms: Long, f: DateTimeFormatter) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(f).replace("AM", "am").replace("PM", "pm")
/** "4:07", or "1:12:30" from an hour on. */
internal fun ticks(secs: Int): String = secs.coerceAtLeast(0).let { s -> if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }
/** The time in milliseconds, running only while it is needed. The screen stays on that long. */
@Composable
private fun rememberTime(run: Boolean): LongState { val t = remember { mutableLongStateOf(System.currentTimeMillis()) }; val v = LocalView.current; LaunchedEffect(run) { t.longValue = System.currentTimeMillis(); while (run) { delay(200); t.longValue = System.currentTimeMillis() } }; DisposableEffect(run) { v.keepScreenOn = run; onDispose { v.keepScreenOn = false } }; return t }

/** A big round button that answers every tap with a wave. */
@Composable
private fun Big(label: String, sub: String, tone: Tone, part: Float, m: Modifier = Modifier, onClick: () -> Unit) { val p = pal; val w = remember { Animatable(1f) }; var n by remember { mutableIntStateOf(0) }; LaunchedEffect(n) { if (n > 0) { w.snapTo(0f); w.animateTo(1f, tween(700, easing = EaseOut)) } }
    Box(m.size(236.dp).drawBehind { val r = size.minDimension / 2 - 12.dp.toPx(); if (w.value < 1f) drawCircle(tone.c, r + 12.dp.toPx() * w.value, alpha = (1 - w.value) * .5f); drawCircle(p.sunk, r, style = Stroke(9.dp.toPx())); if (part > 0) drawArc(tone.c, -90f, 360 * part.coerceAtMost(1f), false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(9.dp.toPx(), cap = StrokeCap.Round)) }, Alignment.Center) {
        Tame { Column(Modifier.size(188.dp).tap(label, deep = true) { n++; onClick() }.clip(CircleShape).background(tone.c), Arrangement.Center, Alignment.CenterHorizontally) { T(label, if (label.length > 9) 24 else 40, 750, tone.ink, align = TextAlign.Center, lines = 2, lh = 1.1f); if (sub.isNotEmpty()) T(sub, 14, 550, tone.ink, Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp), TextAlign.Center, 2) } } } }

// ── movements ──
/** Ten movements, and how long they took. What counts is whether it is different from the other days. */
@Composable
internal fun KicksPage() { val p = pal; val h = hue; val buzz = rememberBuzz(); val all = Her.kicks; val run = all.lastOrNull()?.takeIf { it.secs == 0 && System.currentTimeMillis() - it.at < 3 * HOUR }; val t by rememberTime(run != null); val done = all.filter { it.secs > 0 }; val w = Her.bump?.week(Hub.now) ?: 40; val secs = run?.let { ((t - it.at) / 1000).toInt() } ?: 0; val slow = run != null && secs >= 7200
    Leaf("Kick counter") {
        if (w < 28) item("early") { Fine("Before week 28 it still moves without a pattern, so counting says little. By week 24 you should have felt something. If not, tell your doctor.") }
        item("count") { Card(Modifier.fillMaxWidth(), PaddingValues(20.dp)) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            T(if (run == null) "Lie down on your left side, in a quiet room. Then start, and tap each time it kicks, rolls or pushes." else ticks(secs), if (run == null) 15 else 34, if (run == null) 400 else 750, if (run == null) p.ink2 else p.ink, Modifier.padding(bottom = 16.dp), TextAlign.Center)
            Big(if (run == null) "Start" else "${run.n}", if (run == null) "" else if (run.n == 0) "Tap when it moves" else "of 10", h.period, (run?.n ?: 0) / 10f) { val now = System.currentTimeMillis()
                if (run == null) { buzz.confirm(); Her.kicks(done + Kicks(now, 0, 0)) } else if (run.n + 1 < 10) { buzz.key(); Her.kicks(done + run.copy(n = run.n + 1)) } else { buzz.confirm(); val s = ((now - run.at) / 1000).toInt().coerceAtLeast(1); val undo = Her.kicks(done + Kicks(run.at, 10, s)); Say.it("10 movements in ${took(s)}", "Undo") { undo() } } }
            if (run != null) Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp)) { if (run.n > 0) SoftBtn("One less", icon = "undo") { Her.kicks(done + run.copy(n = run.n - 1)) }; SoftBtn("Stop", icon = "x") { val undo = Her.kicks(if (run.n > 0) done + run.copy(secs = secs.coerceAtLeast(1)) else done); Say.it(if (run.n > 0) "Kept: ${run.n} in ${took(secs)}" else "Stopped", "Undo") { undo() } } } } } }
        if (slow) item("slow") { FlagCard(Flag("kicks", 3, "Fewer than 10 in two hours", "Call your hospital now, also at night. Do not wait until tomorrow. Most of the time all is well, but it has to be looked at.", "movements")) }
        else item("know") { Card(Modifier.fillMaxWidth(), PaddingValues(16.dp), p.warn.copy(alpha = .14f)) { T("Less than usual, or different?", 15, 650); T("Call your hospital at once, whatever the counter says. Babies do not move less towards the end.", 14, 400, p.ink2, Modifier.padding(top = 2.dp)); More("More about it") { open("movements") } } }
        val full = done.filter { it.n >= 10 }.takeLast(14); if (full.size > 1) item("chart") { Card(Modifier.fillMaxWidth()) { Cap("trends", "Minutes for ten", h.period); val top = full.maxOf { it.secs } / 60f; val e = rememberEnter("kicks${full.size}", 800); val mid = full.map { it.secs }.sorted()[full.size / 2]
            T("Usually about ${took(mid)}. It is your baby's own time that counts, no table.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 14.dp))
            Row(Modifier.fillMaxWidth().height(110.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) { full.forEachIndexed { i, k -> Column(Modifier.weight(1f).widthIn(max = 40.dp).semantics(mergeDescendants = true) { contentDescription = "${at(k.at, STAMP)}: ${took(k.secs)}" }, Arrangement.Bottom, Alignment.CenterHorizontally) { T("${(k.secs / 60f).roundToInt()}", 11, 600, p.ink2, lines = 1); Spacer(Modifier.padding(top = 3.dp).widthIn(max = 22.dp).fillMaxWidth().weight(1f, false).height(78.dp).drawBehind { val hh = (size.height * k.secs / 60f / top * stagger(e.value, i, full.size, .5f)).coerceAtLeast(3.dp.toPx()); drawRoundRect(h.period.c, Offset(0f, size.height - hh), Size(size.width, hh), CornerRadius(4.dp.toPx())) }) } }; if (full.size < 6) Spacer(Modifier.weight(6f - full.size)) } } }
        if (done.isNotEmpty()) item("list") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 8.dp)) { Cap("clock", "So far"); done.reversed().take(20).forEach { k -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { T(at(k.at, STAMP), 14, 500, m = Modifier.weight(1f), lines = 2); T("${k.n} in ${took(k.secs)}", 14, 650, if (k.n < 10 && k.secs >= 7200) p.warnText else p.ink); IcoBtn("x", "Delete", size = 40.dp, fill = androidx.compose.ui.graphics.Color.Transparent, ink = p.ink3) { val undo = Her.kicks(all - k); Say.it("Deleted", "Undo") { undo() } } } } } } } }

// ── contractions ──
/** The contractions that belong together: everything since the last break of two hours. */
internal fun row(l: List<Wave>): List<Wave> { var i = l.size - 1; while (i > 0 && l[i].at - l[i - 1].at < 2 * HOUR) i--; return if (l.isEmpty()) l else l.drop(i) }

@Composable
internal fun WavesPage() { val p = pal; val h = hue; val buzz = rememberBuzz(); val all = Her.waves; val now0 = System.currentTimeMillis(); val open = all.lastOrNull()?.takeIf { it.secs == 0 && now0 - it.at < 20 * 60_000L }; val rest = if (open == null) all.filter { it.secs > 0 } else all.dropLast(1).filter { it.secs > 0 }
    val l = row(rest + listOfNotNull(open)).let { x -> if (open == null && x.isNotEmpty() && now0 - x.last().at > 6 * HOUR) emptyList() else x }; val t by rememberTime(open != null || l.isNotEmpty()); val w = Her.bump?.week(Hub.now) ?: 40; val secs = open?.let { ((t - it.at) / 1000).toInt() } ?: 0; val (level, text) = if (secs > 120) 3 to "This one has lasted longer than two minutes. Call your hospital now." else Wave.advice(l, w); val avg = Wave.average(l)
    Leaf("Contractions") {
        item("big") { Card(Modifier.fillMaxWidth(), PaddingValues(20.dp)) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { val last = l.lastOrNull { it.secs > 0 }
            T(if (open != null) "Breathe out slowly" else if (last == null) "Tap when your belly gets hard" else "Last one began ${ticks(((t - last.at) / 1000).toInt())} ago", 15, 500, p.ink2, Modifier.padding(bottom = 14.dp), TextAlign.Center)
            Big(if (open != null) ticks(secs) else "It begins", if (open != null) "Tap when it is over" else "", if (open != null) h.egg else h.period, if (open != null) secs / 60f else 0f) { val x = System.currentTimeMillis(); if (open == null) { buzz.confirm(); Her.waves(rest + Wave(x)) } else { buzz.key(); Her.waves(rest + open.copy(secs = ((x - open.at) / 1000).toInt().coerceAtLeast(1))) } }
            if (l.isNotEmpty()) Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("Remove last", icon = "undo") { val undo = Her.waves(if (open != null) rest else rest.dropLast(1)); Say.it("Removed", "Undo") { undo() } }; SoftBtn("Start over", icon = "x") { val undo = Her.waves(emptyList()); Say.it("All cleared", "Undo") { undo() } } } } } }
        item("say") { val hot = level >= 3; Card(Modifier.fillMaxWidth(), PaddingValues(18.dp), if (hot) p.warn.copy(alpha = .16f) else if (level == 2) h.egg.soft else p.card) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Ico(if (hot) "warn" else if (level == 2) "bag" else "info", 22.dp, if (hot) p.warnText else if (level == 2) h.egg.text else p.ink2, Modifier.padding(top = 1.dp), 2.1f); Column(Modifier.weight(1f)) { T(text, 15, 600)
            if (level >= 2) FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Call("Ambulance", "102"); Call("Emergency", "108") } } }
            if (avg != null) Row(Modifier.padding(top = 16.dp)) { Fact("${avg.first}", "min", "apart", Modifier.weight(1f)); Fact("${avg.second}", "s", "long", Modifier.weight(1f)); Fact("${l.count { it.secs > 0 }}", "", "in a row", Modifier.weight(1f)) } } }
        if (l.isNotEmpty()) item("line") { Card(Modifier.fillMaxWidth()) { Cap("wave", "The last hour", h.period); Spacer(Modifier.padding(top = 12.dp).fillMaxWidth().height(46.dp).semantics { contentDescription = "${l.count { t - it.at < HOUR }} contractions in the last hour" }.drawBehind { drawRoundRect(p.sunk, cornerRadius = CornerRadius(10.dp.toPx())); val u = size.width / HOUR
                for (i in 1..5) drawLine(p.line, Offset(size.width / 6 * i, 0f), Offset(size.width / 6 * i, size.height), 1.dp.toPx())
                l.forEach { x -> val a = size.width - (t - x.at) * u; val b = a + (if (x.secs > 0) x.secs * 1000L else t - x.at) * u; if (b > 0) drawRoundRect(if (x.secs == 0) h.egg.c else h.period.c, Offset(a.coerceAtLeast(0f), 7.dp.toPx()), Size((b - a.coerceAtLeast(0f)).coerceAtLeast(3.dp.toPx()), size.height - 14.dp.toPx()), CornerRadius(2.dp.toPx())) } })
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) { T("an hour ago", 12, 500, p.ink3); T("now", 12, 500, p.ink3) } } }
        if (l.any { it.secs > 0 }) item("list") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 18.dp, vertical = 14.dp)) { Row(Modifier.fillMaxWidth()) { T("Began", 13, 600, p.ink2, Modifier.weight(1.2f)); T("Lasted", 13, 600, p.ink2, Modifier.weight(1f)); T("After the one before", 13, 600, p.ink2, Modifier.weight(1.4f), TextAlign.End, 1) }
            val z = l.filter { it.secs > 0 }; z.indices.reversed().take(30).forEach { i -> val x = z[i]; Row(Modifier.fillMaxWidth().padding(top = 11.dp)) { T(at(x.at, CLOCK), 15, 600, m = Modifier.weight(1.2f), lines = 1); T(if (x.secs < 60) "${x.secs} s" else ticks(x.secs), 15, 600, m = Modifier.weight(1f), lines = 1); T(if (i == 0) "\u2013" else ticks(((x.at - z[i - 1].at) / 1000).toInt()), 15, 600, m = Modifier.weight(1.4f), align = TextAlign.End, lines = 1) } } } }
        item("when") { Card(Modifier.fillMaxWidth()) { Cap("warn", "Go at once when"); listOf("the water breaks, above all when it is green or brown", "you bleed", "the baby moves less", "it is before week 37", "one lasts over two minutes, or six come in ten minutes").forEach { Point(it, null) }; More("How labour begins") { open("labour") } } } } }
