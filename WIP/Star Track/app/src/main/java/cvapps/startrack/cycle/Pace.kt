package cvapps.startrack.cycle

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.ui.*
import kotlin.math.ceil

/** Two small exercises that need nothing but a circle to follow. */
enum class Pace(val title: String) { Breathe("Breathe"), Floor("Pelvic floor") }

/** One move of the circle: what to do, for how long, and how big the circle is at its end. [quick] ones get there within half a second and wait. */
internal class Move(val what: String, val note: String, val secs: Float, val to: Float, val quick: Boolean)
internal fun moves(k: Pace, minutes: Int, hold: Int): List<Move> = if (k == Pace.Breathe) (1..minutes * 6).flatMap { listOf(Move("Breathe in", "through your nose", 4f, 1f, false), Move("Breathe out", "slowly, through your mouth", 6f, .42f, false)) }
    else (1..10).flatMap { listOf(Move("Squeeze", "$it of 10", hold.toFloat(), .5f, true), Move("Let go", "$it of 10", maxOf(hold, 3).toFloat(), 1f, true)) } + (1..10).flatMap { listOf(Move("Quick", "$it of 10", 1f, .5f, true), Move("Let go", "$it of 10", 1f, 1f, true)) }
private val SOFT = CubicBezierEasing(.42f, 0f, .58f, 1f)

@Composable
internal fun PacePage(k: Pace) { val p = pal; val h = hue; val buzz = rememberBuzz(); val tone = if (k == Pace.Breathe) h.early else h.period; val v = LocalView.current; var run by remember { mutableStateOf(false) }; var over by remember { mutableStateOf(false) }; var pick by remember { mutableIntStateOf(if (k == Pace.Breathe) 1 else HOLDS.indexOf(Her.own.hold).coerceAtLeast(0)) }
    val plan = remember(k, pick) { moves(k, listOf(1, 3, 5)[pick.coerceIn(0, 2)], HOLDS[pick.coerceIn(0, 3)]) }; val ends = remember(plan) { var t = 0f; plan.map { t += it.secs; t } }; val total = ends.last(); val time = remember(plan) { mutableFloatStateOf(0f) }; val rest = if (k == Pace.Breathe) .42f else 1f
    val i by remember(plan) { derivedStateOf { ends.indexOfFirst { time.floatValue < it }.let { if (it < 0) plan.lastIndex else it } } }; val left by remember(plan) { derivedStateOf { ceil(ends[i] - time.floatValue).toInt().coerceAtLeast(1) } }
    /** How big the circle is now. Only read while drawing. */
    fun big(): Float { if (!run) return rest; val x = plan[i]; val from = if (i == 0) rest else plan[i - 1].to; val t = time.floatValue - (ends[i] - x.secs); return from + (x.to - from) * SOFT.transform((t / if (x.quick) .5f else x.secs).coerceIn(0f, 1f)) }
    LaunchedEffect(run, plan) { if (!run) return@LaunchedEffect; val from = withFrameNanos { it }; while (time.floatValue < total) withFrameNanos { time.floatValue = (it - from) / 1e9f }; buzz.confirm(); over = true; run = false }
    LaunchedEffect(run, i) { if (run) buzz.tick() }; DisposableEffect(run) { v.keepScreenOn = run; onDispose { v.keepScreenOn = false } }
    Leaf(k.title) {
        item("circle") { Card(Modifier.fillMaxWidth(), PaddingValues(20.dp)) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.widthIn(max = 320.dp).fillMaxWidth(.92f).aspectRatio(1f).drawBehind { val r = size.minDimension / 2 - 5.dp.toPx(); val st = Stroke(5.dp.toPx(), cap = StrokeCap.Round); drawCircle(p.sunk, r, style = st); if (run) drawArc(tone.c, -90f, 360 * time.floatValue / total, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = st); val full = r - 14.dp.toPx(); drawCircle(tone.soft, full); drawCircle(tone.c, full * big()) }, Alignment.Center) {
                // Words stay on the solid circle: it is never smaller than they are.
                Tame { Column(Modifier.fillMaxWidth(.36f).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) { T(if (run) plan[i].what else if (over) "Well done" else "Ready", 19, 750, tone.ink, align = TextAlign.Center, lines = 2, lh = 1.12f); if (run) T("$left", 26, 700, tone.ink, lines = 1, lh = 1.15f) } } }
            T(if (run) plan[i].note.let { if (k == Pace.Floor && plan[i].secs == 1f) "Quick ones: $it" else it }.cap() else if (k == Pace.Breathe) "Sit or lie down. Let the belly rise and fall." else "Squeeze as if you wanted to hold back urine and wind. The belly stays soft, and you go on breathing.", 15, 500, p.ink2, Modifier.padding(top = 16.dp).heightIn(min = 42.dp), TextAlign.Center)
            Btn(if (run) "Stop" else if (over) "Once more" else "Start", Modifier.fillMaxWidth().padding(top = 10.dp), fill = if (run) p.sunk else tone.c, ink = if (run) p.ink else tone.ink) { buzz.key(); time.floatValue = 0f; over = false; run = !run } } } }
        if (!run) item("set") { Card(Modifier.fillMaxWidth()) { T(if (k == Pace.Breathe) "Minutes" else "Seconds to hold", 15, 600, m = Modifier.padding(bottom = 10.dp)); Seg(if (k == Pace.Breathe) listOf("1", "3", "5") else HOLDS.map { "$it" }, pick, Modifier.fillMaxWidth()) { pick = it; over = false; if (k == Pace.Floor) Her.set(Her.own.copy(hold = HOLDS[it])) }
            if (k == Pace.Floor) T("Begin with 2 and go up when it gets easy. After ten long ones come ten quick ones. ${(total / 60).let { if (it < 2) "Under two" else "About ${it.toInt() + 1}" }} minutes in all.", 13, 400, p.ink2, Modifier.padding(top = 10.dp)) } }
        item("why") { Card(Modifier.fillMaxWidth()) { if (k == Pace.Breathe) { T("Breathing out longer than in slows the heart and loosens the shoulders. It helps with stress, before sleep, with cramps, and to get through a hot flush or a contraction.", 14, 400, p.ink2); More("Stress and your cycle") { open("stress") } } else { T("This muscle carries bladder, womb and gut. Trained every day, it stops drops when you cough or jump, after a birth and in later years. It takes two to three months until you notice it.", 14, 400, p.ink2); if (!Her.teen) More("More about it") { open("pelvic") } } } } } }
internal val HOLDS = listOf(2, 5, 8, 10)
