package cvapps.startrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cvapps.startrack.data.Beat
import cvapps.startrack.data.Dance
import cvapps.startrack.data.Ex
import cvapps.startrack.data.Flow
import cvapps.startrack.data.Lead
import cvapps.startrack.data.Live
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Part
import cvapps.startrack.data.Speak
import cvapps.startrack.data.Train
import cvapps.startrack.data.Yoga
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/** Where a guided session is. It outlives its page, so putting it aside and coming back carries on in the same place. */
private class Guide(val key: Long, val steps: List<Flow.Step>) {
    var i by mutableIntStateOf(0); var t by mutableFloatStateOf(0f); var on by mutableStateOf(true)
    val step get() = steps[i.coerceIn(steps.indices)]
    /** Seconds up to each step, so nothing has to be added up while it moves. */
    val before = FloatArray(steps.size + 1).also { a -> steps.forEachIndexed { k, s -> a[k + 1] = a[k] + s.secs } }
    val through get() = before[i.coerceIn(steps.indices)] + t
    // What was already said or rung in this step.
    var phase = -1; var pump = -1
    /** Tells the figure, which is drawn on a thread of its own, where the class is in the frame at [at]. */
    fun tell(at: Long, runs: Boolean) { tact = Tact(i.coerceIn(steps.indices), t, at, runs, if (steps[0].bpm > 0) Sound.lag() else 0f) }
    @Volatile private var tact = Tact(0, 0f, 0L, false, 0f)
    /** The class as it is in the frame at [at]. When this clock was not told anything for a moment, it goes on by itself for a little while. */
    fun <R> at(at: Long, f: (i: Int, t: Float, lag: Float) -> R): R { val x = tact; return f(x.i, if (x.runs) (x.t + ((at - x.at) / 1e9f).coerceIn(0f, .05f)).coerceAtMost(steps[x.i].secs) else x.t, x.lag) }
}
/** One look at the clock: step [i] of the class, [t] seconds into it, in the frame at [at]. The sound comes [lag] seconds late. */
private class Tact(val i: Int, val t: Float, val at: Long, val runs: Boolean, val lag: Float)
private var guide by mutableStateOf<Guide?>(null)
/** Everything is done and somebody goes back all the same: the last step once more, waiting. */
fun guideAgain() { guide?.let { it.i = it.steps.lastIndex; it.t = 0f; it.on = false } }

private fun smooth(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private val BREATHES = setOf(Part.Loosen, Part.Breath, Part.Rest)
/** Where the flat figure is at [t], on phones that cannot show the other one. A dancer follows the beat that is heard, a salutation goes from pose to pose, and in a pose that is held only the breath moves. */
private fun pose(m: Motion, e: Ex, s: Flow.Step, t: Float): Float = when {
    m.dance -> if (s.kind == Flow.Kind.Go) max(0f, t - Sound.lag()) * s.bpm / 60 / m.round else 0f
    // Before it begins the figure shows the way into the pose, again and again.
    s.kind != Flow.Kind.Go -> smooth((t % 5f) / 2.4f)
    else -> { val (p, u, n) = s.phase(t) ?: return 1f; if (p.at >= 0) { val k = n % s.phases.size; val from = if (k == 0) 0f else s.phases[k - 1].at; from + (p.at - from) * smooth(u / .6f) } else if (e.part in BREATHES) Lead.lung(s, t) else 1f - .04f * (1 - Lead.lung(s, t)) } }

/** Leads through a yoga class or a dance session by itself: what to do now, how, for how long, and what comes next. Hands free. */
@Composable
fun ColumnScope.Guided(l: Live, finish: () -> Unit) { val p = pal; val buzz = rememberBuzz(); val dance = l.session.mode == Mode.Dance
    val g = remember(l.start) { guide?.takeIf { it.key == l.start } ?: Guide(l.start, Flow.steps(l.session, Train.fit().breath)).also { it.i = Flow.resume(it.steps, l).coerceIn(it.steps.indices); guide = it } }
    val s = g.step; val e = l.session.items[s.item].e; val rests = dance && s.kind == Flow.Kind.Rest
    // The figure follows the clock of the class, frame by frame. In a breather it breathes along.
    val moves = remember(g, Train.plan) { l.session.items.map { it.e.move3() } }; val breather = remember { Moves.of("d.breath")?.move3() }; val mo = if (Studio.broken) null else if (rests) breather else moves[s.item]; val flat = remember(e.id, mo == null) { if (mo == null) Motion.of(e.motion) else null }
    val scene = remember(g, moves) { val exs = l.session.items.map { it.e }; Scene(Turn.Sway, { k, now -> g.at(now) { i, t, lag -> val x = g.steps[i]; if (k.move !== if (dance && x.kind == Flow.Kind.Rest) breather else moves[x.item]) null else Lead.at(k, exs[x.item], g.steps, i, t, lag) } }, { now -> if (dance) null else g.at(now) { i, t, _ -> Lead.lung(g.steps, i, t) } }) }

    /** Starts what belongs to the step that begins now, or that goes on after a break. */
    fun enter() { val x = g.step; g.phase = -1; g.pump = -1
        if (dance) { if (x.bpm > 0 && x.kind != Flow.Kind.Rest) Sound.play(Dance.rhythm(l.session.items[x.item].ex), x.bpm, (if (x.kind == Flow.Kind.Ready) g.t - x.secs else g.t) * x.bpm / 60) else Sound.hush() } else Sound.hum()
        if (!dance && g.t < .05f && x.kind == Flow.Kind.Go) Sound.chime(if (l.session.items[x.item].e.part in Yoga.STILL) Beat.Chime.Bowl else Beat.Chime.Ding) }
    fun go(k: Int) { buzz.tick(); g.i = k.coerceIn(g.steps.indices); g.t = 0f; g.tell(System.nanoTime(), false); if (g.on) enter() }
    fun next() { val k = if (dance) (g.i + 1).takeIf { it < g.steps.size } ?: -1 else g.steps.indices.firstOrNull { it > g.i && (g.steps[it].item != g.step.item || g.steps[it].set != g.step.set) } ?: -1; if (k < 0) { Sound.hush(); finish() } else go(k) }
    fun prev() { if (dance) { go(if (g.t > 3f) g.i else g.i - 1); return }; val first = g.steps.indexOfFirst { it.item == g.step.item }; go(if (g.i > first || g.t > 4f || first == 0) first else g.steps.indexOfFirst { it.item == g.steps[first - 1].item }) }
    /** Moves the clock on by [dt] and does what falls into that moment. False when it was the last. */
    fun tick(dt: Float): Boolean { val x = g.step; val a = g.t; val b = a + dt; x.cues.forEach { (at, w) -> if (at >= a && at < b) Sound.say(w, x.kind != Flow.Kind.Go || dance) }
        if (x.kind == Flow.Kind.Go) x.phase(b)?.let { (ph, u, n) -> val air = l.session.items[x.item].e.part == Part.Breath
            if (n != g.phase) { g.phase = n; val say = ph.say != null && if (ph.at >= 0) true else if (air) n < 2 * x.phases.size else x.secs >= 25 && n in 2..3; if (say) Sound.say(ph.say, ph.at >= 0); if (air && !(say && Sound.voice) && ph.pump == 0) Sound.chime(if (ph.full >= 1f) Beat.Chime.In else Beat.Chime.Out) }
            if (ph.pump > 0) (u * ph.pump).toInt().let { k -> if (k != g.pump) { g.pump = k; Sound.chime(Beat.Chime.Tick) } } }
        if (b < x.secs) { g.t = b; return true }
        if (x.credit) Train.live?.let { v -> if (v.sets[x.item].size <= x.set) Train.edit(v.copy(sets = v.sets.mapIndexed { k, y -> if (k == x.item) y + Flow.done(v.session, x) else y }, at = x.item, last = System.currentTimeMillis())) }
        if (g.i >= g.steps.lastIndex) { Sound.hush(); Sound.chime(Beat.Chime.Done); Sound.say(Speak.DONE); buzz.ring(); g.on = false; return false }
        g.i++; g.t = b - x.secs; enter(); return true }

    // The end is told inside the frame: the clock stopping restarts this, and nothing after the loop would run any more.
    LaunchedEffect(g, g.on) { if (!g.on) { Sound.hush(); g.tell(System.nanoTime(), false); return@LaunchedEffect }; enter(); var was = 0L; var more = true; while (more) withFrameNanos { now -> if (was != 0L) more = tick(((now - was) / 1e9f).coerceAtMost(1f)); was = now; g.tell(now, more); if (!more) finish() } }
    // It waits while the app is out of sight: nobody follows a figure they cannot see.
    val owner = LocalLifecycleOwner.current; DisposableEffect(owner) { val o = LifecycleEventObserver { _, x -> if (x == Lifecycle.Event.ON_PAUSE) g.on = false }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); Sound.hush() } }

    Spacer(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().height(8.dp).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(p.sunk, cornerRadius = r); val w = size.width * g.through / g.before.last().coerceAtLeast(1f); if (w > 1) drawRoundRect(p.accent, size = Size(w.coerceAtLeast(size.height), size.height), cornerRadius = r) })
    val left by remember(g) { derivedStateOf { ceil(g.step.secs - g.t).toInt() } }; val label by remember(g) { derivedStateOf { g.step.takeIf { it.kind == Flow.Kind.Go }?.phase(g.t)?.first?.label } }; val count by remember(g) { derivedStateOf { val x = g.step; val b = (if (x.kind == Flow.Kind.Ready) g.t - x.secs else g.t - Sound.lag()) * x.bpm / 60; Math.floorMod(floor(b).toInt(), 8) + 1 } }
    val ready = s.kind == Flow.Kind.Ready; val rest = s.kind == Flow.Kind.Rest; val after = g.steps.drop(g.i + 1).firstOrNull { it.kind != Flow.Kind.Rest && (it.item != s.item || dance && it.set != s.set) }
    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
        Box(Modifier.padding(top = 4.dp).weight(1f).fillMaxWidth().clip(R24).background(p.card)) { if (mo != null) Model(scene, mo, "${e.name}, shown in 3D. Drag to turn it, tap to pause.", head = .03f, foot = .02f) { buzz.confirm(); g.on = !g.on } else if (flat != null) FigureAt(flat, Modifier.padding(10.dp), swap = s.side == 2) { pose(flat, e, s, g.t) }
            val tag = when { ready -> if (!dance) "Get ready" else if (s.sub.startsWith("Song")) s.sub else s.title; rest -> s.title; s.side == 1 && e.sides -> "Right side"; s.side == 2 && e.sides -> "Left side"; else -> s.sub.takeIf { dance || it.startsWith("Round") } }
            if (tag != null) Box(Modifier.padding(12.dp).clip(CircleShape).background(if (s.learn || ready || rest) p.accentSoft else p.sunk).padding(horizontal = 14.dp, vertical = 8.dp)) { T(tag, 13, 650, if (s.learn || ready || rest) p.accentText else p.ink) }
            IcoBtn("info", "How to do it", Modifier.align(Alignment.TopEnd).padding(10.dp), 40.dp, p.sunk, p.ink2) { g.on = false; Nav.open(Page.Exercise(e.id)) }
            // From behind, left is left, which is easier to dance along with.
            if (dance && mo != null) { val back = scene.side != null; Row(Modifier.align(Alignment.BottomEnd).padding(10.dp).tap(if (back) "See it from the front" else "See it from behind", deep = true) { buzz.tick(); scene.view(Turn.Sway, if (back) null else 180f) }.clip(CircleShape).background(p.sunk).height(40.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ico("turn", 18.dp, p.ink2, w = 2.1f); T(if (back) "Front" else "Behind", 13, 600, p.ink2, lines = 1) } } }
        T(if (dance && rest) "Breather" else e.name, 26, 750, m = Modifier.padding(top = 14.dp), lines = 1); T(if (dance && rest) "Walk around and drink something." else e.aka, 15, 500, p.ink2, lines = 1)
        if (mo != null && !rests) Marks(mo, Modifier.padding(top = 4.dp))
        if (LocalConfiguration.current.screenHeightDp >= 680) T(if (dance && rest) "" else e.how, 14, 400, p.ink2, Modifier.padding(top = 6.dp).heightIn(min = 56.dp), lines = 3)
        Row(Modifier.padding(top = 12.dp).fillMaxWidth().height(84.dp).clip(R24).background(p.card).padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            if (dance) Spacer(Modifier.size(132.dp, 44.dp).drawBehind { val r = 6.dp.toPx(); val b = (if (ready) g.t - s.secs else g.t - Sound.lag()) * s.bpm / 60; val at = Math.floorMod(floor(b).toInt(), 8); val u = b - floor(b); for (k in 0 until 8) { val x = r + (size.width - 2 * r) / 3 * (k % 4); val y = if (k < 4) r + 3.dp.toPx() else size.height - r - 3.dp.toPx(); val on = k == at && !rest; drawCircle(if (on) p.accent else p.line, r * (if (on) 1.7f - .7f * u.coerceIn(0f, 1f) else 1f), Offset(x, y)) } })
            else Spacer(Modifier.size(60.dp).drawBehind { val r = size.minDimension / 2; drawCircle(p.accentSoft, r); drawCircle(p.accent, r * (.34f + .62f * (if (s.kind == Flow.Kind.Go) Lead.lung(s, g.t) else 0f))) })
            Column(Modifier.weight(1f)) { T(if (dance) (if (rest) "Rest" else if (ready) "Count in" else if (s.learn) "Slowly" else "With the beat") else label ?: if (rest) "Change" else "Get into it", 19, 700, lines = 1); T(if (after != null) "Next: ${after.title}" else "Last one", 13, 400, p.ink2, lines = 1) }
            T(if (dance && !rest) "$count" else if (left >= 100) Flow.clock(left.toFloat()) else "$left", if (left >= 100 && !dance) 24 else 34, 750) }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { IcoBtn("prev", "Back", size = 56.dp) { prev() }
        Box(Modifier.size(76.dp).tap(if (g.on) "Pause" else "Go on", deep = true) { buzz.confirm(); g.on = !g.on }.clip(CircleShape).background(p.accent), Alignment.Center) { Ico(if (g.on) "pause" else "play", 32.dp, p.accentInk, w = 2.6f, fill = !g.on) }
        IcoBtn("skip", "Skip", size = 56.dp) { next() } }
}

/** "24:10 left" of a guided session. */
@Composable
fun GuideLeft(l: Live) { val g = guide?.takeIf { it.key == l.start }; val x by remember(g) { derivedStateOf { if (g == null) -1 else ((g.before.last() - g.through) / 1f).toInt() } }; T(if (x < 0) l.tell else "${Flow.clock(x.toFloat())} left", 13, 500, pal.ink2, lines = 1) }
