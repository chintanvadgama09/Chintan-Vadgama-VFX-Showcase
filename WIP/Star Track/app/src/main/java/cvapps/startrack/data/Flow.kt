package cvapps.startrack.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Cuts a yoga class or a dance session into timed steps, so the player only has to follow. Pure sums: how long a session takes is known before anybody starts it. */
object Flow {
    enum class Kind { Ready, Go, Rest }
    /** One breath, one count or one move inside a step. [full] is how full the lungs are at its end, [at] where the figure is by then, or -1 when it moves by itself. */
    class Phase(val label: String, val say: Spoken?, val secs: Float, val full: Float, val at: Float = -1f, val pump: Int = 0)
    /**
     * [item] and [set] say what it belongs to. [side] is 1 for the right, 2 for the left and 0 for both. [phases] go round until [secs] are over. [bpm] is the speed of the music, 0 without any.
     * When a step with [credit] is over, the set counts as done.
     */
    class Step(val kind: Kind, val item: Int, val set: Int, val secs: Float, val title: String, val sub: String, val side: Int = 0, val phases: List<Phase> = emptyList(), val bpm: Float = 0f, val learn: Boolean = false, val song: Int = -1, val credit: Boolean = false, val cues: List<Pair<Float, Spoken>> = emptyList()) {
        /** Which phase it is after [t] seconds, how far into it, and how many have gone by. */
        fun phase(t: Float): Triple<Phase, Float, Int>? { val all = phases.sumOf { it.secs.toDouble() }.toFloat(); if (all <= 0f) return null; val round = (t / all).toInt(); var x = t - round * all
            phases.forEachIndexed { i, p -> if (x < p.secs || i == phases.lastIndex) return Triple(p, (x / p.secs).coerceIn(0f, 1f), round * phases.size + i); x -= p.secs }; return null }
    }

    private const val CHANGE = 6f; private const val AGAIN = 7f
    private fun ready(e: Ex, pace: Int) = if (e.part in Yoga.STILL) 9f else 10f * 100 / pace.coerceAtLeast(40)
    /** Seconds for one move of a salutation: one calm breath in or out, long enough to get there without hurrying. */
    const val MOVE = 4.5f
    private fun move(pace: Int) = MOVE * 100 / pace.coerceAtLeast(40)
    /** Seconds of one set of a dance step. */
    private fun turn(i: Item, r: Rhythm, pace: Int, learn: Boolean) = i.reps * 60f / (r.bpm * pace.coerceAtLeast(40) / 100f * if (learn) Dance.LEARN else 1f)
    private fun intro(s: Dance.Song) = if (s.teaches) 9f else 6f
    private fun breather(slow: Int) = (28f * slow / 100).coerceIn(12f, 70f)

    /** Seconds [i] takes on its own, with getting into it. */
    fun secs(i: Item, pace: Int): Float { val e = i.e; if (e.unit == 'c') return Dance.rhythm(i.ex).let { r -> val t = r.style != ' '; (0 until i.sets).sumOf { turn(i, r, pace, t && it == 0).toDouble() }.toFloat() }
        val one = if (e.unit == 'n') i.reps * (Yoga.FLOWS[e.id]?.size ?: 12) * move(pace) else if (e.sides) i.reps * 2 + CHANGE else i.reps.toFloat(); return ready(e, pace) + one * i.sets + AGAIN * (i.sets - 1) }
    fun secs(s: Session): Float = if (s.mode == Mode.Dance) s.items.sumOf { secs(it, s.pace).toDouble() }.toFloat() + Dance.songs(s.items).let { l -> l.sumOf { intro(it).toDouble() }.toFloat() + l.count { it.teaches } * breather(s.slow) } else s.items.sumOf { secs(it, s.pace).toDouble() }.toFloat()

    /** Every step of [s] in order. [breath] is how long this person breathes in and out. */
    fun steps(s: Session, breath: Pair<Int, Int> = 4 to 6): List<Step> = if (s.mode == Mode.Dance) dance(s) else yoga(s, breath)

    private fun yoga(s: Session, breath: Pair<Int, Int>): List<Step> { val out = ArrayList<Step>(); val calm = listOf(Phase("Breathe in", Speak.IN, breath.first.toFloat(), 1f), Phase("Breathe out", Speak.OUT, breath.second.toFloat(), 0f))
        s.items.forEachIndexed { n, i -> val e = i.e; val name = Spoken.of(e); val flow = Yoga.FLOWS[e.id]
            out += Step(Kind.Ready, n, 0, ready(e, s.pace), e.name, e.aka, cues = listOf(.3f to (if (n == 0) name else Speak.NEXT + name)))
            for (set in 0 until i.sets) { if (set > 0) out += Step(Kind.Rest, n, set, AGAIN, "Once more", e.name, cues = listOf(.2f to Speak.AGAIN))
                when {
                    flow != null -> for (r in 0 until i.reps) { val side = if (e.id == "y.surya") 1 + r % 2 else 0; val l = flow.mapIndexed { k, m -> Phase(m.name, Spoken(m.name, m.hi) + (if (m.inhale) Speak.IN else Speak.OUT), move(s.pace), if (m.inhale) 1f else 0f, k / (flow.size - 1f)) }
                        out += Step(Kind.Go, n, set, l.size * move(s.pace), e.name, "Round ${r + 1} of ${i.reps}", side, l, credit = r == i.reps - 1) }
                    e.id == "y.nidra" -> out += Step(Kind.Go, n, set, i.reps.toFloat(), e.name, e.aka, 0, calm.map { Phase(it.label, null, it.secs, it.full) }, credit = true, cues = Speak.NIDRA.mapIndexed { k, w -> 3f + (i.reps - 25f) * k / Speak.NIDRA.size to w })
                    e.part == Part.Breath -> out += Step(Kind.Go, n, set, i.reps.toFloat(), e.name, e.aka, 0, pattern(e.id, breath), credit = true, cues = if (i.reps > 40) listOf(i.reps - 10f to Speak.TEN) else emptyList())
                    e.sides -> for (side in 1..2) { if (side == 2) out += Step(Kind.Rest, n, set, CHANGE, "Change sides", e.name, 2, cues = listOf(.1f to Speak.OTHER)); out += Step(Kind.Go, n, set, i.reps.toFloat(), e.name, if (side == 1) "Right side" else "Left side", side, calm, credit = side == 2, cues = hold(e, i.reps, side)) }
                    else -> out += Step(Kind.Go, n, set, i.reps.toFloat(), e.name, e.aka, 0, if (e.part == Part.Rest) calm.map { Phase(it.label, null, it.secs, it.full) } else calm, credit = true, cues = hold(e, i.reps, 0)) } } }
        return out }
    /** What is said during a pose: which side, a breath to follow, halfway on long ones, and when to come out. In a rest it stays quiet until the end. */
    private fun hold(e: Ex, n: Int, side: Int): List<Pair<Float, Spoken>> = buildList { if (e.part == Part.Rest) { if (n > 40) add(n - 12f to Speak.WAKE); return@buildList }; if (side == 1) add(.2f to Speak.RIGHT); if (n >= 30) add(n / 2f to (if (e.level > 1 || e.part == Part.Steady) Speak.STEADY else Speak.SOFT)); add(n - 4f to Speak.RELEASE) }

    private fun pattern(id: String, b: Pair<Int, Int>): List<Phase> { val out = ArrayList<Phase>()
        for (p in (Yoga.PATTERN[id] ?: "i1 o1").split(' ')) { val x = p.dropWhile { !it.isDigit() }.toFloat(); val inn = b.first * x; val ex = b.second * x
            when (p.takeWhile { !it.isDigit() }) { "i" -> out += Phase("Breathe in", Speak.IN, inn, 1f); "o" -> out += Phase("Breathe out", Speak.OUT, ex, 0f); "oi" -> out += Phase("Breathe out", Speak.OUT, inn, 0f); "h" -> out += Phase("Hold", Speak.HOLD, inn, out.last().full)
                "il" -> out += Phase("In, left", Speak.INL, inn, 1f); "or" -> out += Phase("Out, right", Speak.OUTR, ex, 0f); "ir" -> out += Phase("In, right", Speak.INR, inn, 1f); "ol" -> out += Phase("Out, left", Speak.OUTL, ex, 0f); "u" -> out += Phase("Hum", Speak.HUM, ex, 0f)
                "*" -> out += Phase("Short breaths out", Speak.PUMP, x, .5f, pump = x.toInt()); "b" -> out += Phase("Strong breaths", Speak.STRONG, x * 1.6f, .5f, pump = x.toInt()); "_" -> out += Phase("Breathe normally", Speak.NORMAL, x, .5f) } }
        return out }

    private fun dance(s: Session): List<Step> { val out = ArrayList<Step>(); val songs = Dance.songs(s.items); val many = songs.count { it.teaches }; var no = 0; var cheer = 0
        songs.forEachIndexed { k, song -> val r = song.rhythm; val bpm = r.bpm * s.pace.coerceAtLeast(40) / 100f; val first = song.items.first; if (song.teaches) no++; val title = r.label
            out += Step(Kind.Ready, first, 0, intro(song), title, if (song.teaches) "Song $no of $many" else s.items[first].e.name, bpm = if (song.teaches) bpm * Dance.LEARN else bpm, song = k, cues = listOf(.2f to Spoken(r.label, r.hi) + (if (song.teaches) Speak.LEARN else null), intro(song) - 2.6f to Speak.COUNT))
            val sets = song.items.maxOf { s.items[it].sets }
            for (set in 0 until sets) song.items.filter { set < s.items[it].sets }.forEachIndexed { q, n -> val i = s.items[n]; val learn = song.teaches && set == 0; val t = turn(i, r, s.pace, learn); val fast = set == 1 && q == 0 && song.teaches
                val cues = ArrayList<Pair<Float, Spoken>>(); cues += .05f to (if (fast) Speak.FULL + Spoken.of(i.e) else Spoken.of(i.e)); if (!learn && song.teaches && q == 1) cues += t * .55f to Speak.CHEER[cheer++ % Speak.CHEER.size]
                // The next step is announced while the last eight counts of this one are still going.
                out += Step(Kind.Go, n, set, t, i.e.name, if (learn) "Learn it" else if (song.teaches) "Round ${set + 1} of $sets" else r.label, 0, emptyList(), if (learn) bpm * Dance.LEARN else bpm, learn, k, true, cues) }
            if (song.teaches) out += Step(Kind.Rest, song.items.last, 0, breather(s.slow), "Breather", "Walk around, drink something", song = k, cues = listOf(.4f to Speak.BREATHER)) }
        return out }

    /** Where to go on in [steps] when the sets in [l] are done already: after the last one of them, and only then back to what was skipped. A pose with two sides starts over with the first. */
    fun resume(steps: List<Step>, l: Live): Int { fun did(x: Step) = l.sets.getOrNull(x.item)?.let { d -> d.size > x.set } == true
        val last = steps.indexOfLast { it.credit && did(it) }; var i = steps.withIndex().firstOrNull { (k, x) -> k > last && x.credit }?.index ?: steps.indexOfFirst { it.credit && !did(it) }; if (i < 0) return steps.size
        val s = steps[i]; var k = i; while (k > 0 && steps[k - 1].let { (it.kind != Kind.Rest || it.side == 2) && it.item == s.item && !it.credit && (it.set == s.set || it.kind == Kind.Ready) }) k--; return k }
    /** Seconds from step [i] to the end. */
    fun left(steps: List<Step>, i: Int) = steps.drop(i).sumOf { it.secs.toDouble() }.toFloat()
    /** The set that a finished step stands for. */
    fun done(s: Session, st: Step) = SetDone(s.items[st.item].reps, 0f)
    fun close(a: Float, b: Float) = abs(a - b) < max(20f, b * .02f)
    fun clock(secs: Float) = secs.roundToInt().coerceAtLeast(0).let { "%d:%02d".format(it / 60, it % 60) }
}
