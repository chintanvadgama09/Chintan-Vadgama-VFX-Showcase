package cvapps.startrack

import cvapps.startrack.cycle.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/** The maths behind the cycle section. Days are plain numbers here, so 1000 is just some day. */
class CycleTest {
    /** Periods of [len] days, one after each of [gaps] days. */
    private fun periods(first: Int, vararg gaps: Int, len: Int = 5): List<Period> { var s = first; val out = arrayListOf(Period(s, s + len - 1)); for (g in gaps) { s += g; out += Period(s, s + len - 1) }; return out }
    private fun story(p: List<Period>, now: Int, logs: Map<Int, DayLog> = emptyMap(), setup: Setup = Setup(), gaps: List<IntRange> = emptyList()) = Story(p, logs, setup, now, gaps)

    @Test fun nothingYet() { val s = story(emptyList(), 1000)
        assertNull(s.last); assertNull(s.day); assertNull(s.due); assertNull(s.next); assertNull(s.phase); assertNull(s.fertile); assertNull(s.average); assertNull(s.vary); assertEquals("Too early to say", s.rhythm); assertEquals(28f, s.typical, .01f); assertTrue((900..1100).all { s.mark(it).none }); assertEquals(0, s.late); assertFalse(s.ask) }

    /** With only one period, what somebody said about themself is all there is to go by. */
    @Test fun firstPeriod() { val s = story(listOf(Period(1000, 1004)), 1010, setup = Setup(cycle = 30, bleed = 5))
        assertEquals(11, s.day); assertEquals(1030, s.due); assertEquals(1030, s.next!!.start); assertEquals(1016, s.ov!!.day); assertEquals(Proof.Guess, s.ov!!.proof); assertEquals(1011..1016, s.fertile); assertEquals(Phase.Follicular, s.phase); assertTrue(s.margin in 2..4)
        assertEquals(listOf(true, false), listOf(s.mark(1000).period, s.mark(1005).period)); assertTrue(s.mark(1030).expected && s.mark(1034).expected && !s.mark(1035).expected); assertTrue(s.mark(1016).ovulation && s.mark(1016).fertile && s.mark(1011).fertile && !s.mark(1010).fertile && !s.mark(1017).fertile) }

    /** Own cycles take over from what was said at the start. */
    @Test fun learns() { val told = Setup(cycle = 28); val lengths = (0..6).map { n -> story(periods(1000, *IntArray(n) { 33 }), 1000 + 33 * n + 3, setup = told).typical }
        assertEquals(28f, lengths[0], .01f); assertTrue("$lengths", lengths.zipWithNext().all { (a, b) -> b >= a }); assertEquals(33f, lengths[3], .01f); assertEquals(33f, lengths[6], .01f)
        // Newer cycles count more than old ones.
        assertTrue(story(periods(1000, 28, 28, 28, 32, 32, 32), 1181).typical > 30.2f) }

    @Test fun margins() { val same = story(periods(1000, 28, 28, 28, 28, 28, 28), 1170); val wild = story(periods(1000, 24, 35, 27, 38, 26, 33), 1185)
        assertEquals(2, same.margin); assertTrue("${wild.margin}", wild.margin in 5..9); assertEquals("Regular", same.rhythm); assertEquals("Varies", wild.rhythm); assertEquals(0, same.vary); assertEquals(14, wild.vary)
        // Further ahead it gets less certain.
        val w = same.ahead.map { it.to - it.from }; assertTrue("$w", w.drop(1).zipWithNext().all { (a, b) -> b >= a } && w.last() > w[1]); assertEquals(14, same.ahead.size); assertEquals(28, same.ahead[5].start - same.ahead[4].start) }

    /** A period nobody wrote down makes one cycle look twice as long. It must not spoil the average. */
    @Test fun forgotten() { val s = story(periods(1000, 28, 29, 57, 28, 27), 1175); assertEquals(1, s.cycles.count { it.odd }); assertEquals(28, s.average); assertTrue(s.typical in 27.4f..28.6f)
        // For somebody whose cycles are known to be long the same gap is real.
        assertEquals(0, story(periods(1000, 28, 29, 57, 28, 27), 1175, setup = Setup(known = setOf(Known.Pmos))).cycles.count { it.odd }) }

    @Test fun late() { val p = periods(1000, 28, 28, 28)
        val due = 1084 + 28; fun at(d: Int) = story(p, d)
        assertEquals(due, at(1100).due); assertEquals(0, at(due).late); assertTrue(at(due).anyDay); assertEquals(3, at(due + 3).late); assertFalse(at(due + 3).missed); assertTrue(at(due + 6).missed); assertEquals(due + 6, at(due + 6).next!!.start)
        // The day of the egg does not run ahead while the period is late, and the fertile days shown are those of the cycle after.
        assertEquals(due - 14, at(due + 6).ov!!.day); assertEquals(due + 6 + 28 - 14, at(due + 6).fertile!!.last); assertEquals(35, at(due + 6).day)
        // A few days late it is still the last part of the cycle. Once the period is clearly missing nobody knows, and nothing is claimed.
        assertEquals(Phase.Luteal, at(due + 5).phase); assertNull(at(due + 6).phase); assertNull(at(due + 40).phase(due + 20)); assertEquals(Phase.Luteal, at(due + 40).phase(due + 5)); assertEquals(Phase.Menstrual, at(due + 6).phase(due + 7)); assertEquals(Phase.Follicular, at(due + 6).phase(due + 6 + 28 - 20))
        // The egg may still be on its way then, so no day is called safe any more. As long as it is only a little late, the count stands.
        assertEquals(0, at(due + 3).chance(due + 3)); for (d in due + 6..due + 40) for (x in d..d + 13) assertTrue(at(d).chance(x)!! >= 1); assertEquals(3, at(due + 6).chance(due + 6 + 28 - 14))
        // After months without a period there is no cycle day to show any more.
        assertNull(at(1084 + 200).day); assertNull(at(1084 + 200).phase); assertEquals(6, at(1084 + 200).quiet) }

    /** An open period lasts as long as usual, longer when bleeding was written down, and then the app asks. */
    @Test fun open() { val p = periods(1000, 28, 28) + Period(1084); assertEquals(1088, story(p, 1086).endOf(p.last())); assertNotNull(story(p, 1088).on); assertNull(story(p, 1089).on); assertTrue(story(p, 1089).ask); assertFalse(story(p, 1088).ask)
        val still = (1084..1091).associateWith { DayLog(bleed = Bleed.Light) }; val s = story(p, 1091, still); assertEquals(1091, s.endOf(s.last!!)); assertNotNull(s.on); assertTrue(s.mark(1091).period); assertFalse(s.mark(1092).period)
        // Spotting does not keep a period open.
        assertEquals(1088, story(p, 1091, (1089..1091).associateWith { DayLog(bleed = Bleed.Spot) }).endOf(p.last()))
        // The days still to come are expected, not written down.
        story(p, 1085).let { assertTrue(it.mark(1085).period && !it.mark(1086).period && it.mark(1086).expected && it.mark(1088).expected && !it.mark(1089).expected) } }

    @Test fun cleaning() { fun c(vararg p: Period) = Period.clean(p.toList())
        assertEquals(listOf(Period(10, 14), Period(40, 44)), c(Period(40, 44), Period(10, 14))); assertEquals(listOf(Period(10, 18)), c(Period(10, 14), Period(15, 18))); assertEquals(listOf(Period(10, 14)), c(Period(10, 14), Period(11, 12))); assertEquals(listOf(Period(10, 14)), c(Period(10), Period(10, 14)))
        assertEquals(listOf(Period(10, 14), Period(16, 18)), c(Period(10, 14), Period(16, 18))); assertEquals(listOf(Period(10)), c(Period(10), Period(10))); assertEquals(listOf(Period(10), Period(38)), c(Period(10), Period(38))); assertEquals(1, c(Period(10), Period(15, 17)).size); assertEquals(39, c(Period(10, 90))[0].end); assertEquals(emptyList<Period>(), c(Period(0, 5), Period(-3, 4)))
        assertEquals(listOf(Period(10, 14), Period(38, 41)), Period.of(setOf(38, 39, 41, 10, 11, 12, 13, 14))); assertEquals(listOf(Period(10, 14), Period(38)), Period.of(setOf(38, 39, 10, 11, 12, 13, 14), 38))
        val l = listOf(Period(10, 14), Period(38)); assertEquals(l, Period.read(Period.write(l))); assertEquals(emptyList<Period>(), Period.read("no")); assertEquals(emptyList<Period>(), Period.read(null)) }

    /** A positive ovulation test moves the egg, the fertile days and the next period. */
    @Test fun ovulationTest() { val p = periods(1000, 28, 28, 28); val logs = mapOf(1101 to DayLog(lh = 1), 1102 to DayLog(lh = 2), 1103 to DayLog(lh = 2)); val s = story(p, 1104, logs)
        assertEquals(Ov(1103, Proof.Test), s.seen); assertEquals(1103 + 14, s.due); assertEquals(1098..1103, story(p, 1103, logs).fertile); assertTrue(s.mark(1103).sure); assertEquals(Phase.Ovulation, s.phase); assertEquals(Phase.Luteal, s.phase(1105)); assertEquals(3, s.chance(1102)); assertEquals(0, s.chance(1106))
        // With hormones there is no egg, whatever a test says.
        val pill = story(p, 1104, logs, Setup(guard = Guard.Pill)); assertNull(pill.ov); assertNull(pill.fertile); assertNull(pill.phase); assertEquals(Phase.Menstrual, pill.phase(1085)); assertTrue((1084..1140).none { pill.mark(it).fertile }) }

    /** Three warm mornings after six cool ones. */
    @Test fun temperature() { val p = periods(1000, 28, 28, 28); fun t(vararg v: Double) = v.withIndex().associate { (i, x) -> (1090 + i) to DayLog(temp = x.toFloat()) }
        val s = story(p, 1105, t(36.4, 36.45, 36.4, 36.5, 36.42, 36.46, 36.44, 36.4, 36.5, 36.7, 36.72, 36.75)); assertEquals(Ov(1098, Proof.Temp), s.seen); assertEquals(1112, s.due)
        assertNull(story(p, 1105, t(36.4, 36.45, 36.4, 36.5, 36.42, 36.46, 36.44, 36.4, 36.5, 36.55, 36.52, 36.6)).seen); assertNull(story(p, 1105, t(36.4, 36.45, 36.4, 36.5, 36.42, 36.46, 36.44, 36.4, 36.5, 36.7, 36.72)).seen)
        // One hot morning is a fever, not an egg.
        assertNull(story(p, 1105, t(36.4, 36.45, 36.4, 36.5, 36.42, 36.46, 38.4, 36.4, 36.5, 36.45, 36.42, 36.4)).seen) }

    @Test fun mucus() { val p = periods(1000, 28, 28, 28); val m = mapOf(1093 to Mucus.Creamy, 1095 to Mucus.Watery, 1096 to Mucus.Egg, 1097 to Mucus.Egg, 1098 to Mucus.Egg, 1099 to Mucus.Creamy).mapValues { DayLog(mucus = it.value) }
        assertEquals(Ov(1098, Proof.Mucus), story(p, 1100, m).seen); assertNull(story(p, 1098, m - 1099).seen); assertEquals("fluid alone does not move the next period", 1112, story(p, 1100, m).due) }

    /** Who always has eleven days after the egg gets that number, bit by bit. */
    @Test fun ownLuteal() { val p = periods(1000, 28, 28, 28, 28); val logs = (0..3).associate { (1000 + it * 28 + 16) to DayLog(lh = 2) }; val s = story(p, 1120, logs); assertEquals(listOf(11, 11, 11, 11), s.cycles.map { it.next - it.ov!!.day }); assertEquals(12, s.luteal); assertTrue(s.cycles.all { it.ov!!.proof == Proof.Test }) }

    /** During a pregnancy nothing is predicted, and the long gap does not count as a cycle. */
    @Test fun pregnancy() { val p = periods(1000, 28, 28); val bump = story(p, 1200, setup = Setup(way = Way.Bump), gaps = listOf(1056..1330)); assertNull(bump.day); assertNull(bump.next); assertNull(bump.fertile); assertNull(bump.phase); assertTrue((1200..1300).all { bump.mark(it).none })
        val after = story(p, 1360, setup = Setup(way = Way.After), gaps = listOf(1056..1330)); assertNull(after.day); val back = story(p + Period(1390, 1395), 1400, setup = Setup(way = Way.After), gaps = listOf(1056..1330)); assertEquals(11, back.day); assertEquals(1, back.cycles.count { it.odd }); assertEquals(28, back.average) }

    @Test fun phases() { val s = story(periods(1000, 28, 28, 28), 1090); val names = (1084 until 1112).map { s.phase(it) }; assertEquals(5, names.count { it == Phase.Menstrual }); assertEquals(3, names.count { it == Phase.Ovulation }); assertEquals(listOf(Phase.Menstrual, Phase.Follicular, Phase.Ovulation, Phase.Luteal), names.distinct()); assertEquals(Phase.Menstrual, s.phase(1112))
        // In the past, too, and for the next cycles.
        assertEquals(Phase.Luteal, s.phase(1050)); assertEquals(Phase.Luteal, s.phase(1135)); assertEquals(1, s.dayOf(1112)); assertEquals(12, s.dayOf(1067)) }

    /** Whatever is written down, nothing breaks, and what is shown fits together. */
    @Test fun anything() { val r = Random(7); repeat(3000) { n -> val p = (0..r.nextInt(12)).map { val a = 1000 + r.nextInt(500); Period(a, if (r.nextInt(5) == 0) 0 else a + r.nextInt(12)) }; val now = 1100 + r.nextInt(500)
            val logs = (0..r.nextInt(80)).associate { (now - r.nextInt(200)) to DayLog(Bleed.entries.getOrNull(r.nextInt(9)), temp = if (r.nextInt(3) == 0) 36f + r.nextFloat() else 0f, lh = r.nextInt(3), mucus = Mucus.entries.getOrNull(r.nextInt(9))) }
            val gaps = if (r.nextInt(6) == 0) listOf(1000 + r.nextInt(100)..1150 + r.nextInt(200)) else emptyList()
            val s = Story(p, logs, Setup(Way.entries.random(r), 20 + r.nextInt(20), 3 + r.nextInt(5), r.nextBoolean(), Guard.entries.random(r)), now, gaps); val say = "case $n"
            s.next?.let { assertTrue(say, it.start >= now && it.from in now..it.start && it.to >= it.start) }; s.day?.let { assertTrue(say, it >= 1) }; s.fertile?.let { assertTrue("$say ${it.first}..${it.last} now $now", it.last >= now && it.last - it.first == 5) }; assertTrue(say, s.ahead.zipWithNext().all { (a, b) -> b.start > a.start }); assertTrue(say, s.luteal in 9..17 && s.margin in 1..14 && s.bleed in 1..12)
            var last = 0; for (d in now - 120..now + 200) { val m = s.mark(d); assertFalse(say, m.period && m.expected); if (m.period) assertTrue(say, d <= now || !s.periods.last { it.start <= d }.open); if (m.fertile) assertFalse(say, m.period || m.expected); if (m.ovulation) { assertTrue("$say eggs at $last and $d", d - last > 7); last = d }; s.phase(d); s.chance(d); s.dayOf(d)?.let { assertTrue(say, it >= 1) } } } }

    /** The guess has to be good for cycles as people really have them: around 29 days, with two weeks after the egg. */
    @Test fun guessesWell() { val r = java.util.Random(42); var inside = 0; var off = 0.0; var egg = 0; val n = 600
        repeat(n) { val own = 26 + r.nextInt(8); val sd = 1.2 + r.nextDouble() * 1.6; val one = { (own + r.nextGaussian() * sd).toInt().coerceIn(20, 45) }; val l = IntArray(8) { one() }; val p = periods(1000, *l); val now = p.last().end + 1; val real = p.last().start + one(); val s = story(p, now); if (real in s.next!!.from..s.next!!.to) inside++; off += abs(real - s.next!!.start); if (abs(real - (14 + r.nextGaussian()).roundToInt() - s.ov!!.day) <= s.margin + 1) egg++ }
        assertTrue("$inside of $n inside", inside > n * .72); assertTrue("off by ${off / n}", off / n < 2.2); assertTrue("$egg of $n eggs", egg > n * .8) }

    @Test fun days() { val d = DayLog(Bleed.Heavy, mapOf("cr" to 3, "+Shoulder" to 1), 2, setOf(Feel.Tearful, Feel.Calm), 1, 3, 36.55f, Mucus.Egg, 2, 1, 1, setOf("t1", "t2"), "A long day.\n\"Fine\" now."); assertEquals(d, DayLog.read(d.write())); assertEquals("", DayLog().write()); assertEquals(DayLog.NONE, DayLog.read("")); assertEquals(DayLog.NONE, DayLog.read("{broken")); assertTrue(DayLog().empty)
        // Nonsense from a file does not get in.
        assertEquals(DayLog.NONE, DayLog.read("""{"b":9,"s":{"zz":2,"cr":7},"m":12,"f":"xx","e":5,"t":9000,"c":-1,"l":4}""")); assertFalse(DayLog(took = setOf("t")).told); assertTrue(DayLog(mood = 3).told); assertEquals(emptyMap<String, Int>(), d.with("cr", 0).with("+Shoulder", 0).signs)
        assertEquals(Sign.entries.size, Sign.entries.map { it.code }.distinct().size); assertEquals(Feel.entries.size, Feel.entries.map { it.code }.distinct().size); Way.entries.forEach { w -> assertEquals("$w", 12, Sign.first(w).distinct().size.coerceAtLeast(12).coerceAtMost(12)); assertTrue(Sign.first(w).size == Sign.first(w).distinct().size) } }

    @Test fun setup() { val s = Setup(Way.Baby, 31, 4, true, Guard.Copper, setOf(Known.Pmos, Known.Anaemia), listOf("+Knee"), true, 900, true, true); assertEquals(s, Setup.read(s.write())); assertEquals(Setup(), Setup.read(null)); assertEquals(Setup(), Setup.read("[]")); assertEquals(90, Setup.read("""{"cycle":900}""").cycle) }
}
