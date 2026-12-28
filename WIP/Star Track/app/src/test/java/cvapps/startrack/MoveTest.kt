package cvapps.startrack

import cvapps.startrack.body.Body
import cvapps.startrack.body.Bone
import cvapps.startrack.body.MOVES
import cvapps.startrack.body.Moment
import cvapps.startrack.body.Muscle
import cvapps.startrack.body.SHARED
import cvapps.startrack.body.STAND
import cvapps.startrack.body.Take
import cvapps.startrack.body.V3
import cvapps.startrack.body.moveOf
import cvapps.startrack.data.Ex
import cvapps.startrack.data.Flow
import cvapps.startrack.data.Item
import cvapps.startrack.data.Lead
import cvapps.startrack.data.Learn
import cvapps.startrack.data.Live
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Part
import cvapps.startrack.data.Session
import cvapps.startrack.data.Worked
import cvapps.startrack.data.Yoga
import cvapps.startrack.ui.Pace
import java.io.File
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The figure: every exercise is shown the way a person can really move, on both bodies, and in a class it does what the class does, at the same moment and without hurry. */
class MoveTest {
    private val man by lazy { Body(File("src/main/assets/man.bin").readBytes(), false) }; private val woman by lazy { Body(File("src/main/assets/woman.bin").readBytes(), true) }
    private fun <T, R> List<T>.atOnce(f: (T) -> R): List<R> = parallelStream().map { f(it) }.toList()

    @Test fun everyExerciseIsShown() { assertTrue("${Moves.all.size}", Moves.all.size >= 340)
        for (e in Moves.all) { assertTrue("no move for ${e.id}", moveOf(e.id) != null); for (h in listOf("", "D", "B", "K", "R", "DB", "DBKR")) { val m = moveOf(e.id, h, e.motion)!!; assertTrue("${e.id} shows nothing that works", e.part == Part.Rest || (m.main + m.help + m.stretch).isNotEmpty()) }
            val m = moveOf(e.id)!!; Yoga.FLOWS[e.id]?.let { assertEquals("poses of ${e.id}", it.size, m.poses.size) }; assertEquals(e.id, m.poses.size * 2, m.times.size); assertEquals("${e.id} dances", e.mode == Mode.Dance, m.dance) }
        val known = Moves.all.map { it.id }.toSet(); for (id in MOVES.keys) assertTrue("$id belongs to nothing", id.substringBeforeLast('.').let { it in known } || id in known)
        // Something of its own for each, never the same picture twice by accident.
        val lines = MOVES.values.groupBy { it.poses.joinToString("/") + it.flags.keys }.filter { it.value.size > 1 }.map { g -> g.value.map { it.id } }; for (g in lines) assertTrue("the same: $g", g.any { it.startsWith("y.") } && g.any { !it.startsWith("y.") } || g.all { Moves.of(it)?.part == Part.Breath }) }

    /** What is at the edge of what people can do, looked at and left like that. */
    private val known = listOf("diamond 2: left forearm", "diamond 2: right forearm", "surya 4: left hip", "surya 9: right hip", "onelegstand 2: left wrist", "onelegstand 1: left hand", "sidebend 2: right forearm", "sidebend 4: left forearm", "quadset 1: left wrist", "quadset 1: right wrist", "quadset 2: left wrist", "quadset 2: right wrist", "y.side 2: right forearm", "y.side 4: left forearm", "y.surya 4: left hip", "y.surya 9: right hip", "y.vira1 2: right ankle", "y.vakra 2: left hand", "y.matsyendra 2: left hand", "d.punjab: right hand jumps", "d.punjab: left hand jumps", "d.dhoom: 6")
    @Test fun nobodyBendsTheWrongWay() { val wrong = MOVES.values.flatMap { m -> listOf(m to man, m to woman) }.atOnce { (m, b) -> Look.check(b, m, SHARED) }.flatten().distinct().filter { l -> known.none { it in l } }; assertTrue(wrong.joinToString("\n"), wrong.isEmpty()) }

    private val parts = intArrayOf(0, Bone.HEAD, Bone.L + Bone.HAND, Bone.R + Bone.HAND, Bone.L + Bone.SHIN, Bone.R + Bone.SHIN, Bone.L + Bone.FOOT, Bone.R + Bone.FOOT)
    private fun where(k: Take, m: Moment): List<V3> { k.show(m); return parts.map { k.rig.pos[it] } }
    /** The fastest any part of the figure gets in a class of [e] alone, in cm a second. */
    private fun fastest(e: Ex, sets: Int, reps: Int): Pair<Float, String> { val s = Session("t", "Test", "", listOf(Item(e.id, sets, reps))); val steps = Flow.steps(s); val k = Take(man, moveOf(e.id)!!); var last: List<V3>? = null; var side = false; var most = 0f; var at = ""
        for ((i, x) in steps.withIndex()) { var t = 0f; while (t < x.secs) { val m = Lead.at(k, e, steps, i, t); val now = where(k, m); assertTrue("${e.id} is nowhere at $i $t", now.all { it.len < 1000f }); if (m.mirrored != side) { side = m.mirrored; if (!k.even) last = null }
            last?.let { l -> for (j in l.indices) { val v = (now[j] - l[j]).len * 25; if (v > most) { most = v; at = "${x.kind} ${"%.1f".format(t)} of ${x.secs}" } } }; last = now; t += .04f }; }
        return most to at }
    @Test fun aClassNeverHurries() { val l = Moves.all.filter { it.mode == Mode.Yoga }.atOnce { e -> e to fastest(e, 2, if (e.unit == 'n') 3 else 34) }.sortedByDescending { it.second.first }; println("fastest: " + l.take(14).joinToString { "${it.first.id} ${it.second.first.toInt()} (${it.second.second})" }); for ((e, v) in l) assertTrue("${e.id}: ${v.first} cm/s at ${v.second}", v.first < 200f) }

    @Test fun theFigureDoesWhatTheClassDoes() {
        // A pose that is held: on its way while everybody gets ready, there when it begins, first the right side, then the left.
        val e = Moves.of("y.vira2")!!; val steps = Flow.steps(Session("t", "Test", "", listOf(Item(e.id, 1, 40)))); val k = Take(man, moveOf(e.id)!!); assertEquals(listOf(0, 1, 2, 2), steps.map { it.side })
        fun at(i: Int, t: Float) = Lead.at(k, e, steps, i, t)
            assertTrue(at(0, 0f).let { it.u == 0f && it.mirrored }); for (t in listOf(1f, 20f, 34f)) assertTrue("$t", at(1, t).let { it.still && it.to == 1 && it.mirrored }); assertEquals(0, at(1, 39.9f).to); assertTrue(at(3, 20f).let { it.still && it.to == 1 && !it.mirrored })
        // A salutation: every breath its pose, and there well before the next one.
        val y = Moves.of("y.surya")!!; val sun = Flow.steps(Session("t", "Test", "", listOf(Item(y.id, 1, 2)))); val z = Take(man, moveOf(y.id)!!); for (r in 1..2) for (p in 0 until 12) { val m = Lead.at(z, y, sun, r, (p + .9f) * Flow.MOVE); assertTrue("round $r pose $p", m.to == p && m.still && m.mirrored == (r == 2)); assertEquals(Yoga.FLOWS.getValue(y.id)[p].name, sun[r].phase((p + .9f) * Flow.MOVE)!!.first.label) }
        // A dance step: on the beat that is heard, not the one that is sent.
        val d = Moves.of("d.garba")!!; val dance = Flow.steps(Session("t", "Test", "", listOf(Item(d.id, 2, 32)))); val q = Take(man, moveOf(d.id)!!); val go = dance.indexOfFirst { it.kind == Flow.Kind.Go }; val beat = 60 / dance[go].bpm; for (n in 1..12) { val a = Lead.at(q, d, dance, go, n * beat * q.move.beats + .3f, .3f); assertTrue("beat $n: ${a.from} ${a.to} ${a.u}", a.u > .97f || a.u < .03f) } }

    @Test fun aClassBeginsAtItsBeginning() { for (id in listOf("y.tree", "y.vira1", "y.arrive", "y.surya", "d.garba")) { val s = Session("t", "Test", "", listOf(Item(id, 2, 30), Item("y.tada", 1, 30).takeIf { id[0] == 'y' } ?: Item("d.step", 2, 32))); val st = Flow.steps(s); assertEquals(id, 0, Flow.resume(st, Live.begin(s, 0, 0))) }
        // Coming back in the middle of a pose with two sides starts with the first side again.
        val s = Session("t", "Test", "", listOf(Item("y.tree", 2, 30))); val st = Flow.steps(s); val l = Live.begin(s, 0, 0).let { it.copy(sets = listOf(it.sets[0] + Flow.done(s, st[3]))) }; assertEquals(1, st[Flow.resume(st, l)].side); assertEquals(1, st[Flow.resume(st, l)].set) }

    @Test fun theMapAddsUp() { fun Worked.red(m: Muscle, lot: Float? = null) = glow(lot)[m.ordinal]
        val w = Worked.of(Session("t", "Test", "", listOf(Item("pushup", 4, 12), Item("squat", 3, 12), Item("y.hasta", 2, 30)))); assertEquals(4f, w.of(Muscle.Chest), 0f); assertEquals(1f, w.red(Muscle.Chest), 0f); assertTrue(Muscle.Quads in w.aims && w.of(Muscle.Quads) >= 3f)
        // What only helps gets half a set, what is only pulled is blue, and what nobody touched is missing.
        assertEquals(2f, w.of(Muscle.Triceps), 0f); assertEquals(.45f, w.red(Muscle.Triceps), 0f); assertTrue(Muscle.Lats in w.missing && w.red(Muscle.Lats) == 0f); for (m in w.stretched) assertEquals(-1f, w.red(m), 0f); assertTrue(w.stretched.isNotEmpty())
        // For a week it takes more sets than that.
        assertEquals(.45f, w.red(Muscle.Chest, Worked.LOT), 0f); assertEquals(1f, Worked(listOf(Moves.of("pushup")!! to 6)).red(Muscle.Chest, Worked.LOT), 0f); assertTrue(Worked(emptyList()).empty)
        for (e in Moves.all) { val x = Worked(listOf(e to 3)); val g = x.glow(); for (i in 0 until 24) assertEquals(e.id, g[i], g[i + 24], 0f); assertEquals(e.id, e.part == Part.Rest || !x.empty, true); for (m in x.aims) assertEquals(e.id, 1, Worked.rank(e, m)) }
        // Whatever muscle is picked in the library, there is something to show.
        for (m in Muscle.entries - Muscle.Hands) assertTrue("${m.label}: ${Moves.all.count { Worked.rank(it, m) > 0 }}", Moves.all.count { Worked.rank(it, m) > 0 } >= 6 && Moves.all.any { Worked.rank(it, m) in 1..2 })
        for (b in listOf(man, woman)) assertTrue(Take(b, STAND).notes.toString(), Take(b, STAND).notes.isEmpty()); for (m in MOVES.values) assertTrue("${m.id}: picture ${m.pic}", m.pic in 1..m.poses.size) }

    @Test fun theWordsFit() { for (e in Moves.all) { val m = moveOf(e.id)!!; val names = Learn.steps(e, m); assertEquals(e.id, m.poses.size, names.size); assertTrue("${e.id} $names", names.all { it.isNotBlank() && it.length < 40 }); for (k in m.poses.indices) for (still in listOf(true, false)) { val (a, b) = Learn.says(e, m, k, still); assertTrue("${e.id} $a", a.isNotBlank() && a.length < 34 && !a.endsWith(".")); assertTrue("${e.id} $b", "breath" in b.lowercase()) }
            val u = URI(Learn.video(e)); assertEquals("www.youtube.com", u.host); assertTrue(e.id, Learn.search(e).length in 8..90 && Learn.search(e).trim() == Learn.search(e)) }
        for (f in listOf("SEARCH", "WRONG")) { val x = Learn.javaClass.getDeclaredField(f).also { it.isAccessible = true }.get(null) as String; for (l in x.trim().lines()) { assertEquals(l, 1, l.count { it == '|' }); for (id in (if (f == "SEARCH") l.substringBefore('|') else l.substringAfter('|')).split(' ')) assertTrue("$f: $id", Moves.of(id) != null) } }
        val none = Moves.all.filter { it.part !in setOf(Part.Own) && it.mode != Mode.Dance && Learn.tips(it).isEmpty() }.map { it.id }; println("no tips: $none"); val many = Moves.all.filter { Learn.tips(it).size > 3 }.map { it.id }; println("many tips: $many")
        println(Moves.all.filter { it.mode == Mode.Gym }.take(400).filterIndexed { i, _ -> i % 23 == 0 }.joinToString("\n") { "${it.id}: ${Learn.search(it)}" }) }
    /** Plays a phone that needs [ms] for a whole picture and [idle] for an empty one, and shows a picture at every [beat] at most. Gives how many dots it draws at the end, and how often that changed. */
    private fun phone(ms: Float, idle: Float = 2f, beat: Float = 16.7f, secs: Int = 300, busy: IntRange = IntRange.EMPTY): Pair<Float, Int> { val p = Pace(); var t = 0f; var n = 0; var dt = 0f
        while (t < secs * 1000) { if (p.frame(dt / 1000)) n++; val k = if ((t / 1000).toInt() in busy) 5f else 1f; val cost = (idle + ms * p.dots / Pace.MOST) * k; if (p.probe) p.took(cost / 1000); dt = beat * kotlin.math.ceil(cost / beat); t += dt }; return p.dots to n }
    @Test fun thePictureSettles() { for (beat in listOf(16.7f, 11.1f)) { assertEquals(Pace.MOST to 0, phone(3f, beat = beat)); assertEquals(Pace.MOST to 0, phone(12f, beat = beat)) }
        // A slow phone gets there within a few steps and stays, instead of going up and down.
        for (ms in listOf(16f, 20f, 26f, 35f, 50f, 80f, 150f)) { val (dots, n) = phone(ms); assertTrue("$ms: $dots after $n", n in 1..3 && dots < Pace.MOST) }
        // A phone that was only busy for a while has every dot back afterwards, and one that shows 30 pictures a second anyway keeps them.
        val (dots, n) = phone(5f, busy = 20..32); assertEquals(Pace.MOST, dots, 1f); assertTrue("$n", n in 2..6); assertEquals(Pace.MOST to 0, phone(5f, beat = 33.4f)) }
}
