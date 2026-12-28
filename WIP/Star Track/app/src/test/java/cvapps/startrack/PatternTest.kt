package cvapps.startrack

import cvapps.startrack.cycle.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt
import kotlin.random.Random

/** Patterns in the days written down, what is worth a talk with a doctor, and the maths of a pregnancy. */
class PatternTest {
    private fun periods(first: Int, vararg gaps: Int, len: Int = 5): List<Period> { var s = first; val out = arrayListOf(Period(s, s + len - 1)); for (g in gaps) { s += g; out += Period(s, s + len - 1) }; return out }
    private fun look(p: List<Period>, now: Int, logs: Map<Int, DayLog>, age: Int = 28, setup: Setup = Setup(), bump: Bump? = null, since: Int? = null) = Patterns(Story(p, logs, setup, now, Bump.gaps(listOfNotNull(bump), now)), age, bump, since)
    private fun sign(s: Sign, n: Int = 2) = DayLog(signs = mapOf(s.code to n))

    @Test fun before() { val p = periods(1000, 28, 28, 28, 28); val logs = HashMap<Int, DayLog>(); for (i in 1..4) { logs[1000 + 28 * i - 2] = sign(Sign.Head); logs[1000 + 28 * i] = sign(Sign.Cramps, 3); logs[1001 + 28 * i] = sign(Sign.Cramps) }
        val l = look(p, 1130, logs); val head = l.traces.first { it.code == "he" }; assertEquals(-2, head.near); assertEquals("about 2 days before your period", head.time); assertEquals(4, head.with); val cr = l.traces.first { it.code == "cr" }; assertEquals("around the first day of your period", cr.time); assertEquals(Phase.Menstrual, cr.phase); assertEquals(4, cr.strong)
        assertTrue(l.insights.any { it.title == "Headache" }); assertEquals(1f / 5 * 4, l.row("cr")[0], .21f); assertEquals(28, l.columns)
        // Two days before the next one is due it says so.
        assertEquals(listOf("he"), l.soon(1138).map { it.code }); assertTrue(l.soon(1128).isEmpty()) }

    /** With PCOS a cycle can take two or three months. The pictures show it whole, and the days of the phases are the same ones as in the calendar. */
    @Test fun long() { val pcos = Setup(cycle = 60, known = setOf(Known.Pmos)); val l = look(periods(1000, 66, 74, 58, 71), 1300, (1000..1300).associateWith { DayLog(mood = 3) }, setup = pcos); val s = l.s; val n = s.typical.roundToInt(); assertTrue("$n", n in 60..75); assertTrue("${l.columns}", l.columns in n..n + 10); assertEquals(l.columns, l.curve { it.mood }.count { it == 3f })
        for (days in listOf(n, l.columns)) { val x = parts(s, days); assertEquals(Phase.entries.toList(), x.map { it.third }); assertEquals(1, x[0].first); assertEquals(days, x[3].second); val (a, z) = x[2]; assertEquals(n - s.luteal, a); val d0 = s.start!! - 1
            assertEquals(listOf(Phase.Follicular, Phase.Ovulation, Phase.Ovulation, Phase.Luteal), listOf(a - 1, a, z, z + 1).map { s.phase(d0 + it) }) }
        // The same for every usual length: what the page of the phases says is what the calendar shows.
        for (len in 21..90) for (bleed in 3..7) { if (len - 14 < bleed + 2) continue; val x = Story(periods(1000, len, len, len, len = bleed), emptyMap(), Setup(cycle = len, bleed = bleed, known = setOf(Known.Pmos)), 1000 + 3 * len + 2); val l2 = parts(x, len); for (d in 1..len) assertEquals("$len, $bleed, day $d", l2.first { d in it.first..it.second }.third, x.phase(1000 + 3 * len + d - 1)) }
        // A single cycle that took much longer does not squeeze the others, and a usual one looks as before.
        assertTrue(look(periods(1000, 28, 29, 118, 28, 27), 1240, (1000..1240).associateWith { DayLog(mood = 3) }, setup = pcos.copy(cycle = 28)).columns in 45..60); assertEquals(35, look(periods(1000, 28, 35, 28), 1100, (1000..1100).associateWith { DayLog(mood = 3) }).columns)
        for (k in 21..400) { val m = dayMarks(k); assertEquals(1, m[0]); assertTrue("$k", m.last() <= k && m.zipWithNext().all { (a, b) -> b - a >= 6 } && (k > 150 || m.size <= 8)) }; assertEquals(listOf(1, 7, 14, 21, 28), dayMarks(28)); assertEquals(listOf(1, 14, 28, 42, 56), dayMarks(66)) }

    @Test fun random() { val r = Random(3); val p = periods(1000, 28, 29, 27, 28, 28); val logs = (1000..1145).associateWith { if (r.nextInt(6) == 0) sign(Sign.entries.random(r)) else DayLog(mood = 3) }; assertTrue(look(p, 1145, logs).traces.none { it.near != null && it.with < 2 }) }

    @Test fun mood() { val p = periods(1000, 28, 28, 28); val logs = (1000..1090).associateWith { d -> val x = (d - 1000) % 28; DayLog(mood = if (x >= 19) 2 else 4) }; val l = look(p, 1090, logs); assertEquals(4f, l.moods[Phase.Follicular]!!, .01f); assertTrue(l.moods[Phase.Luteal]!! < 2.7f); assertTrue(l.insights.any { it.title == "Your mood follows your cycle" }); assertEquals(4f, l.curve { it.mood }[8], .01f); assertEquals(2f, l.curve { it.mood }[25], .01f)
        assertEquals(listOf("pmdd"), l.flags.map { it.id }) }

    private fun ids(l: Patterns) = l.flags.map { it.id }
    @Test fun quiet() { assertEquals(emptyList<String>(), ids(look(periods(1000, 28, 27, 29, 28), 1130, emptyMap()))); assertEquals(emptyList<String>(), ids(look(emptyList(), 1130, emptyMap()))); assertEquals(emptyList<String>(), ids(look(periods(1000), 1010, (1000..1004).associateWith { DayLog(Bleed.Medium, mapOf("cr" to 2)) }))) }

    @Test fun flags() { val p = periods(1000, 28, 28, 28); fun on(vararg d: Int, f: (Int) -> DayLog) = d.associateWith(f)
        assertEquals(listOf("heavy"), ids(look(p, 1090, on(1056, 1057, 1058, 1084, 1085, 1086) { DayLog(Bleed.Heavy) })))
        assertEquals(listOf("pain"), ids(look(p, 1090, on(1056, 1057, 1084, 1085) { sign(Sign.Cramps, 3) })))
        assertEquals(listOf("lasts"), ids(look(periods(1000, 28, 28, len = 10), 1070, emptyMap())))
        assertEquals(listOf("short"), ids(look(periods(1000, 19, 20, 19), 1062, emptyMap()))); assertEquals(listOf("long"), ids(look(periods(1000, 42, 43, 44), 1135, emptyMap()))); assertEquals(emptyList<String>(), ids(look(periods(1000, 42, 43, 44), 1135, emptyMap(), age = 14)))
        assertEquals(listOf("none"), ids(look(p, 1084 + 95, emptyMap()))); assertEquals(emptyList<String>(), ids(look(p, 1084 + 95, emptyMap(), setup = Setup(guard = Guard.Other))))
        assertEquals(listOf("between"), ids(look(p, 1090, on(1049, 1077) { DayLog(Bleed.Spot) }))); assertEquals("spotting with the egg is common", emptyList<String>(), ids(look(p, 1090, on(1042, 1070) { DayLog(Bleed.Spot) })))
        assertEquals(listOf("burn"), ids(look(p, 1090, on(1090) { sign(Sign.Burn) }))); assertEquals(3, look(p, 1090, on(1090) { sign(Sign.Burn).with("fe", 1) }).flags[0].level)
        assertEquals(listOf("low"), ids(look(p, 1100, (1088..1099).associateWith { DayLog(mood = 2) }))); assertEquals(emptyList<String>(), ids(look(p, 1100, (1088..1099).associateWith { DayLog(mood = if (it % 3 == 0) 2 else 4) })))
        assertEquals(listOf("after.year"), ids(look(listOf(Period(1000, 1004), Period(1400, 1403)), 1405, emptyMap(), 52, Setup(way = Way.Change)))) }

    @Test fun flagsInPregnancy() { val b = Bump(1280); val p = periods(1000); fun at(week: Int, l: DayLog) = ids(look(p, 1000 + week * 7, mapOf(1000 + week * 7 to l), setup = Setup(way = Way.Bump), bump = b))
        assertEquals(listOf("bump.blood"), at(9, DayLog(Bleed.Spot))); assertEquals(listOf("bump.pressure"), at(30, sign(Sign.Head, 3))); assertEquals(emptyList<String>(), at(10, sign(Sign.Head, 3))); assertEquals(listOf("bump.fever"), at(20, DayLog(temp = 38.5f))); assertEquals(listOf("bump.itch"), at(33, sign(Sign.Itch))); assertEquals(listOf("bump.tight"), at(33, sign(Sign.Tight, 3))); assertEquals(emptyList<String>(), at(39, sign(Sign.Tight, 3))); assertEquals(emptyList<String>(), at(20, sign(Sign.Nausea)))
        assertEquals(listOf("after.fever"), ids(look(p, 1290, mapOf(1290 to sign(Sign.Fever)), setup = Setup(way = Way.After), bump = b.copy(over = 1280, end = End.Born), since = 10))) }

    @Test fun everySignHasATopic() { Sign.entries.forEach { assertNotNull(Patterns.topic(it)) } }

    // ── pregnancy ──
    @Test fun due() { assertEquals(1280, Bump.due(From.Last, 1000)); assertEquals(1287, Bump.due(From.Last, 1000, 35)); assertEquals(1000 + 280 - 87, Bump.due(From.Scan, 1000, weeks = 12, days = 3)); assertEquals(1261, Bump.due(From.Five, 1000)); assertEquals(1263, Bump.due(From.Three, 1000))
        val b = Bump(1280); assertEquals(0, b.age(1000)); assertEquals("12 weeks + 3 days", b.say(1087)); assertEquals("1 week", b.say(1007)); assertEquals(listOf(1, 2, 2, 3), listOf(97, 98, 195, 196).map { b.third(1000 + it) }); assertEquals(listOf(1, 3, 5, 9, 10), listOf(4, 12, 20, 38, 40).map { b.month(1000 + it * 7) })
        val x = b.copy(twins = true, kg = 61.5f, name = "Laddu", over = 1200, end = End.Born, cut = true); assertEquals(listOf(b, x), Bump.list(Bump.write(listOf(b, x)))); assertEquals(emptyList<Bump>(), Bump.list("?")); assertEquals(listOf(1000..1200), Bump.gaps(listOf(x), 1500)) }

    /** Only a weight from around the start counts as the one before. One from later says nothing about it. */
    @Test fun weightBefore() { val b = Bump(1280); assertNull(b.weight(emptyList())); assertNull(b.weight(listOf(1200 to 65f))); assertNull(b.weight(listOf(600 to 50f, 1200 to 65f))); assertEquals(58f, b.weight(listOf(990 to 58f, 1200 to 65f))!!, 0f); assertEquals(60f, b.weight(listOf(600 to 50f, 1040 to 60f))!!, 0f); assertEquals(55f, b.copy(kg = 55f).weight(listOf(990 to 58f))!!, 0f) }

    @Test fun baby() { assertNull(Grow.cm(3)); assertNull(Grow.g(9)); assertEquals("6\u00a0mm", Grow.sayCm(6)); assertEquals("5.4\u00a0cm", Grow.sayCm(12)); assertEquals("51\u00a0cm", Grow.sayCm(40)); assertEquals("60\u00a0g", Grow.sayG(12)); assertEquals("3.6\u00a0kg", Grow.sayG(41)); (4..40).forEach { w -> assertNotNull(Grow.cm(w)); if (w > 4 && w != 20) assertTrue("$w", Grow.cm(w)!! > Grow.cm(w - 1)!!); if (w > 10) assertTrue(Grow.g(w)!! > Grow.g(w - 1)!!) }
        assertEquals(11.5f..16f, Grow.gain(22f)); assertEquals(16f, Grow.gain(22f, 40).endInclusive, .01f); assertEquals(2f, Grow.gain(22f, 13).endInclusive, .01f); assertEquals(5f, Grow.gain(33f, 40).start, .01f); assertEquals(0, Grow.kcal(13)); assertEquals(350, Grow.kcal(14)); assertEquals(600, Grow.nursing(0)); assertEquals(520, Grow.nursing(6)) }

    @Test fun contractions() { fun waves(every: Double, secs: Int, n: Int) = (0 until n).map { Wave((it * every * 60_000).toLong(), secs) }
        assertEquals(0, Wave.advice(waves(10.0, 40, 2), 39).first); assertEquals(1, Wave.advice(waves(10.0, 40, 5), 39).first); assertEquals(2, Wave.advice(waves(5.0, 60, 6), 39).first); assertEquals(3, Wave.advice(waves(8.0, 40, 4), 34).first); assertEquals(3, Wave.advice(waves(1.5, 40, 8), 39).first); assertEquals(3, Wave.advice(waves(6.0, 130, 3), 39).first); assertEquals(1, Wave.advice(waves(4.0, 20, 6), 39).first); assertEquals(5 to 60, Wave.average(waves(5.0, 60, 6))) }

    @Test fun lists() { val v = listOf(Visit("a", 1100, 600, "Scan", "Bring reports")); assertEquals(v, Visit.read(Visit.write(v))); val k = listOf(Kicks(5L, 10, 900)); assertEquals(k, Kicks.read(Kicks.write(k))); val w = listOf(Wave(5L, 60)); assertEquals(w, Wave.read(Wave.write(w))); val t = listOf(Tablet("p", "Pill", 1200, true, 21, 7, 1000)); assertEquals(t, Tablet.read(Tablet.write(t)))
        assertEquals(listOf(true, true, false, false, true), listOf(1000, 1020, 1021, 1027, 1028).map { t[0].due(it) }); assertEquals(Bag.all.size, Bag.all.map { it.first }.distinct().size); assertEquals(Check.ALL.size, Check.ALL.map { it.id }.distinct().size); assertTrue(Check.ALL.all { it.from <= it.to }) }
}
