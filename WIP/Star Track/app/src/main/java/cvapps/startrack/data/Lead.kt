package cvapps.startrack.data

import cvapps.startrack.body.Moment
import cvapps.startrack.body.Take
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * What the figure does at each moment of a class. It goes calmly into a pose while the class gets ready, holds it as long as everybody else and comes back out when the voice says so,
 * takes one pose for every breath in a loosening or a salutation, and dances on the beat that is heard.
 */
object Lead {
    /** Parts that move with the breath instead of holding still. */
    private val BREATHES = setOf(Part.Loosen, Part.Breath, Part.Rest)
    /** Seconds before it sets out, and how much of a breath a pose of a salutation takes: the rest is for being there. */
    private const val WAIT = .5f; private const val MOVES = .74f
    private fun smooth(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** Seconds a beat takes while nobody plays music: slow enough to learn the step, and never slower than the slowest song. */
    fun beat(id: String) = 60f / maxOf(Dance.rhythm(id).bpm * Dance.LEARN, 72f)
    /** How full the lungs are in step [i] after [t] seconds. Between two sets they start from where they were left. */
    fun lung(steps: List<Flow.Step>, i: Int, t: Float): Float { val s = steps[i]; if (s.kind == Flow.Kind.Go) return lung(s, t)
        val n = max(1, (s.secs / 5f).toInt()); val x = .5f - .5f * cos(t.coerceIn(0f, s.secs) / s.secs * n * 2 * PI.toFloat()); val was = steps.getOrNull(i - 1)?.takeIf { it.item == s.item && it.kind == Flow.Kind.Go } ?: return x; return x + (lung(was, was.secs) - x) * (1 - smooth(t / 2f)) }
    /** How full they are while [s] is on. */
    fun lung(s: Flow.Step, t: Float): Float {
        val (p, u, n) = s.phase(t) ?: return 0f; val from = if (n == 0) 0f else s.phases[(n - 1) % s.phases.size].full; return if (p.pump > 0) from + (.5f + .3f * sin(u * p.pump * 2 * PI.toFloat()) - from) * smooth(u * p.pump) else from + (p.full - from) * smooth(u) }

    /** Seconds the exercise of step [i] has been on already. Something that keeps moving goes on from there instead of starting over. */
    private fun since(steps: List<Flow.Step>, i: Int): Float { var x = 0f; var k = i - 1; while (k >= 0 && steps[k].item == steps[i].item) x += steps[k--].secs; return x }

    /** Whether the other side works than the one the move is written for. A class starts with the right one. */
    private fun other(e: Ex, s: Flow.Step) = if (e.sides) s.side != 2 else s.side == 2

    /** The moment of [k] to show in step [i] of a class after [t] seconds. [lag] is how far behind the clock the music is. */
    fun at(k: Take, e: Ex, steps: List<Flow.Step>, i: Int, t: Float, lag: Float = 0f): Moment { val s = steps[i]; val x = t.coerceIn(0f, s.secs); val go = s.kind == Flow.Kind.Go; val o = other(e, s)
        if (k.move.dance) return k.at(if (s.kind == Flow.Kind.Rest) x / 10f else (if (go) x - lag else x - s.secs - lag) * s.bpm / 60 / k.round, false)
        // A salutation: every breath has its pose.
        if (Yoga.FLOWS[e.id] != null) { val n = k.keys.size; if (!go) return k.pose(n - 1); val (_, u, c) = s.phase(x) ?: return k.pose(n - 1); return k.step(c % n, u / MOVES, o) }
        if (e.part in BREATHES) { if (e.part != Part.Loosen) return breathing(k, lung(steps, i, x)); if (k.move.going) return k.moment(since(steps, i) + x); return if (go) loosen(k, s, x) else if (s.kind == Flow.Kind.Ready) k.demo(x, s.secs) else k.into(0f, false) }
        // Something that keeps moving, like standing up from a chair again and again.
        if (k.move.going) return k.moment(since(steps, i) + x).let { if (it.mirrored == o || !e.sides) it else Moment(it.from, it.to, it.u, o, it.effort, it.still, it.fade) }
        // A pose that is held. The way in starts while everybody gets ready, and whatever is left of it comes at the start.
        if (!go) return k.into(x - WAIT, o)
        val before = steps.getOrNull(i - 1)?.takeIf { it.item == s.item && it.kind != Flow.Kind.Go }?.secs ?: 0f; val back = (k.move.times[0] * 1.3f).coerceIn(2f, 4f); val out = s.secs - back
        return if (x > out && s.secs > back + 4f) k.out((x - out) / back, o) else k.into(x + before - WAIT, o) }

    /** Between empty and full. */
    private fun breathing(k: Take, lung: Float) = k.at(if (k.move.filling) lung else 1 - lung, false)
    /** One pose for every breath, and back in the first one when the time is over. */
    private fun loosen(k: Take, s: Flow.Step, x: Float): Moment { val all = s.phases.sumOf { it.secs.toDouble() }.toFloat(); if (all <= 0f) return k.moment(x)
        // The last breath that is over before the end leaves time to come back.
        var end = 0f; var n = 0; while (true) { val d = s.phases[n % s.phases.size].secs; if (end + d > s.secs - 1.8f) break; end += d; n++ }
        if (x < end || n == 0) { val (_, u, c) = s.phase(x)!!; return k.breath(c, u) }
        val last = k.breath(n - 1, 1f); val u = (x - end) / min(3f, s.secs - end); return if (last.to == 0) Moment(last.from, 0, 1f, last.mirrored, .3f, true) else Moment(last.to, 0, smooth(u), last.mirrored, .5f - .2f * smooth(u), u >= 1f) }
}
