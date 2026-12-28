package cvapps.startrack

import cvapps.startrack.cycle.*
import cvapps.startrack.data.Fast
import cvapps.startrack.data.Goal
import cvapps.startrack.data.Diet
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import cvapps.startrack.data.Plan
import cvapps.startrack.data.Report
import cvapps.startrack.data.WeekDay
import cvapps.startrack.data.date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** The words and dates the Cycle section shows, and what the rest of the app says because of it. */
class WordsTest {
    private val book = File("src/main/assets/health.txt").useLines { Book.read(it) }
    private fun day(s: String) = LocalDate.parse(s).toEpochDay().toInt()
    private val first = day("2026-09-01"); private fun periods(vararg gaps: Int): List<Period> { var s = first; val o = arrayListOf(Period(s, s + 4)); for (g in gaps) { s += g; o += Period(s, s + 4) }; return o }
    private fun story(p: List<Period>, now: Int, setup: Setup = Setup(done = true), logs: Map<Int, DayLog> = emptyMap(), gaps: List<IntRange> = emptyList()) = Story(p, logs, setup, now, gaps)
    private val secret = Regex("pregnan|birth|baby|breastf|milk|period|cycle|trimester|week \\d", RegexOption.IGNORE_CASE)

    // ── the ring and what comes next ──
    @Test fun ring() { val p = periods(28, 28, 28); val last = p.last().start
        val said = (0..40).map { d -> centre(story(p, last + d), last + d, true) }
        assertEquals(Centre("Today", "Day 1", "of your period", "Usually 5 days"), said[0]); assertEquals("Day 5", said[4].big); assertEquals(Centre("Today", "Day 8", "Follicular phase", "Period in 21 days"), said[7]); assertEquals("Ovulation phase", said[14].sub); assertEquals("Luteal phase", said[20].sub)
        assertEquals(listOf("Any day now", "Any day now", "Any day now"), said.subList(27, 30).map { it.big }); assertEquals("Day 28 of your cycle", said[27].foot); val late = said.first { "late" in it.big }; assertTrue("$late", Regex("\\d+ days late").matches(late.big) && late.sub.startsWith("It was due on ")); assertEquals("12 days late", said[40].big)
        said.forEach { c -> assertTrue("$c", c.big.length <= 12 && c.sub.length <= 32 && c.foot.length <= 24 && c.big.isNotBlank() && c.sub.isNotBlank()) } }

    /** Tapping any day of the ring, on any day of any cycle, gives something that fits. Under eighteen nothing is called fertile. */
    @Test fun everyDay() { for (gaps in listOf(intArrayOf(), intArrayOf(28, 28), intArrayOf(24, 35, 27, 38), intArrayOf(21, 21, 22), intArrayOf(45, 60, 52))) { val p = periods(*gaps); val last = p.last().start
        for (n in 0..70) { val s = story(p, last + n); for (d in last..last + n + 12) for (adult in listOf(true, false)) { val c = centre(s, d, adult); assertTrue("$c", c.big.isNotBlank() && c.big.length <= 12 && c.top.length <= 11 && c.sub.length <= 32 && c.foot.length <= 24); if (!adult) assertFalse("$c", "ertile" in "$c") }
            for (adult in listOf(true, false)) { val l = ahead(s, adult); assertEquals(l.sortedBy { it.day }, l); assertTrue("$l", l.all { it.day >= s.now && it.title.isNotBlank() && it.text.isNotBlank() }); if (!adult) assertTrue(l.none { it.kind == 'f' }); assertEquals(l.size, l.distinctBy { it.kind }.size) } } } }

    @Test fun comingUp() { val p = periods(28, 28, 28); val now = p.last().start + 7; val l = ahead(story(p, now), true, listOf(Visit("a", now + 3, 14 * 60 + 5, "Scan"), Visit("b", now + 9, 600, "", done = true), Visit("c", now - 1, 600, "Over")))
        assertEquals(listOf("Fertile days", "Ovulation, likely", "Next period", "Scan"), listOf('f', 'o', 'p', 'v').map { k -> l.first { it.kind == k }.title }); assertEquals("2:05 pm", l.first { it.kind == 'v' }.text); assertEquals(4, l.size)
        // Hormones: no egg, no fertile days, and what comes is no real period.
        val pill = ahead(story(p, now, Setup(guard = Guard.Pill, done = true)), true); assertEquals(listOf("Next bleeding"), pill.map { it.title }); assertTrue(pill[0].text, "break of your pack" in pill[0].text) }

    // ── after a birth ──
    @Test fun ages() { val b = day("2026-10-15"); val at = { d: Int -> old(b, b + d) }; assertEquals(listOf("Day 1", "Day 14", "2 weeks", "6 weeks + 1 day", "6 weeks + 2 days", "11 weeks + 6 days"), listOf(0, 13, 14, 43, 44, 83).map(at)); assertEquals("2 months", at(84)); assertEquals("6 months", old(b, day("2027-04-15"))); assertEquals("23 months", old(b, day("2028-10-14"))); assertEquals("2 years", old(b, day("2028-10-15")))
        assertEquals(listOf("Arriving", "Resting", "Healing", "Building up", "Finding a rhythm", "Strong again"), listOf(0, 3, 41, 42, 84, 400).map { stage(it).name }); STAGES.forEach { assertNotNull(it.topic, book[it.topic]) } }
    /** India's plan counts weeks of seven days, and months by the calendar. */
    @Test fun vaccines() { val b = day("2026-01-31"); val l = shots(b); assertEquals(listOf("vax0", "vax6", "vax10", "vax14", "vax9", "vax16"), l.map { it.id }); assertEquals(listOf(0, 42, 70, 98), l.take(4).map { it.from - b }); assertEquals("2026-10-31", l[4].from.date().toString()); assertEquals("2027-05-31", l[5].from.date().toString())
        val m = mother(b); (l + m).forEach { assertTrue(it.id, it.from < it.to && it.title.isNotBlank() && it.text.isNotBlank()) }; assertEquals(l.map { it.from }, l.map { it.from }.sorted()); assertEquals(m.map { it.from }, m.map { it.from }.sorted()); assertEquals(9, (l + m).map { it.id }.distinct().size) }

    // ── pre-menopause ──
    @Test fun whereSheIs() { val even = periods(28, 28, 29, 28, 28); val wild = periods(28, 38, 25, 36, 24); val gap = periods(28, 30, 75, 40); fun at(p: List<Period>, d: Int, s: Setup = Setup(Way.Change, done = true)) = step(story(p, p.last().start + d, s))
        assertNull(step(story(emptyList(), first))); assertNull("too few to say", at(periods(28), 5)); assertEquals(0, at(even, 5)); assertEquals(1, at(wild, 5)); assertEquals(2, at(gap, 5)); assertEquals("60 days without one", 2, at(even, 70)); assertEquals("a year without one", 3, at(even, 400)); assertNull("a hormonal coil says nothing", at(even, 30, Setup(Way.Change, guard = Guard.Other, done = true))) }

    // ── breathing and the pelvic floor ──
    @Test fun pace() { for (m in 1..10) assertEquals(m * 60f, moves(Pace.Breathe, m, 2).sumOf { it.secs.toDouble() }.toFloat(), .01f); val a = moves(Pace.Floor, 0, 2); assertEquals(40, a.size); assertEquals(70f, a.sumOf { it.secs.toDouble() }.toFloat(), .01f); val b = moves(Pace.Floor, 0, 10); assertEquals("as long to let go as to squeeze", 220f, b.sumOf { it.secs.toDouble() }.toFloat(), .01f); assertTrue(a.all { it.to in .3f..1f && it.secs > 0 }) }

    // ── the library ──
    @Test fun phoneNumbers() { val of = { id: String -> numbers(book[id]!!).map { it.second } }; assertTrue("14416" in of("lowmood")); assertTrue(of("bumpdanger").toString(), of("bumpdanger").any { it == "108" || it == "102" }); assertTrue("112" in of("numbers") && "181" in of("numbers") && "1098" in of("numbers"))
        // 104 kcal or 112 g are no numbers to call.
        val t = Topic("x", "X", false, "cycle", emptyList(), "", listOf("It has 112 g of 104 kcal, 108 mg, 102 days, 1,098 steps and 181% more."), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()); assertEquals(emptyList<Any>(), numbers(t)) }
    @Test fun whatToRead() { val p = periods(28, 28, 28); val now = p.last().start + 9; fun me(age: Int, setup: Setup, bump: Bump? = null, since: Int? = null, at: Int = now) = story(p, at, setup).let { s -> Me(s, Patterns(s, age, bump, since), age, bump = bump, since = since) }
        val all = listOf(me(28, Setup(done = true)), me(28, Setup(done = true), at = now + 40), me(15, Setup(done = true)), me(32, Setup(Way.Baby, since = now - 400, done = true)), me(30, Setup(Way.Bump, done = true), Bump(now + 200)), me(30, Setup(Way.Bump, done = true), Bump(now + 20)), me(30, Setup(Way.After, done = true), since = 20), me(47, Setup(Way.Change, done = true)))
        all.forEach { m -> val l = fitting(book, m); assertTrue("${m.s.setup.way} ${l.map { it.id }}", l.size in 3..5 && l.distinct().size == l.size); if (!m.adult) assertTrue(l.none { it.adult }) }; assertTrue(fitting(book, all[3]).any { it.id == "notyet" } || fitting(book, all[3]).size == 5) }

    // ── small words ──
    @Test fun small() { assertEquals(listOf("today", "tomorrow", "yesterday", "in 5 days", "3 days ago"), listOf(0, 1, -1, 5, -3).map(::away)); assertEquals(listOf("1 day", "2 days", "0 days"), listOf(1, 2, 0).map(::days)); assertEquals("1 to 5 September", span(first, first + 4)); assertEquals("0:59", ticks(59)); assertEquals("12:05", ticks(725)); assertEquals("1:02:03", ticks(3723)); assertEquals("45 s", took(45)); assertEquals("12 min", took(725)) }
    @Test fun weekToWeek() { val now = first + 20; val logs = (now - 13..now).associateWith { d -> DayLog(mood = 3).with("cr", if (d > now - 7) 0 else 2).with("he", if (d > now - 7) 1 else 0).with("ti", 1) }; assertEquals(listOf("cr" to "Gone this week", "he" to "New this week"), shifts(logs, now).map { it.code to it.word }); assertEquals("two days say nothing", emptyList<Any>(), shifts(logs.filterKeys { it > now - 9 }, now)) }
    @Test fun ownStaysHere() { val o = Own(lock = true, home = true, plain = false, rings = mapOf(Ring.Daily to (true to 1300)), hold = 6, plan = "w2", news = true); assertEquals(o, Own.read(o.write())); assertTrue("never leaves the phone", Row("-own", o.write(), 1).local && Row("-plans", "{}", 1).local); assertNull(Row.file(listOf(Row("-own", o.write(), 1), Row("-plans", "{}", 1)))) }

    // ── the rest of the app ──
    @Test fun noFasting() { assertNull(Fast.off(null)); assertNull(Fast.off(Carry(null, 200))); assertNotNull(Fast.off(Carry(null, 200, feeds = true))); assertNotNull(Fast.off(Carry(null, 30))); assertNotNull(Fast.off(Carry(8)))
        for (c in listOf(Carry(8), Carry(null, 30), Carry(null, 200, feeds = true))) { val open = Fast.off(c)!!; val shut = Fast.off(Carry(c.week, c.days, feeds = c.feeds, hush = true))!!; assertTrue(open, secret.containsMatchIn(open)); assertFalse(shut, secret.containsMatchIn(shut)) } }
    /** No praise for losing weight or for going without food, and nobody is told to eat less. */
    @Test fun report() { val plan = Plan(2350f, 80f, 250f, 60f, 2500, 1500f, 2100f); val mon = day("2026-12-14")
        fun week(kcal: Float, fast: Float, from: Float, to: Float, her: Carry?, aim: Goal = Goal.Lose) = Report(mon, List(7) { WeekDay(5, Nutri.of(Nu.KCAL to kcal, Nu.PROTEIN to 85f, Nu.SODIUM to 1500f, Nu.ADDED to 15f, Nu.SAT to 15f, Nu.FIBRE to 26f), 2350f, 2, 2600, 0, 0, 0, 0f, fast) }, plan, aim, Diet.Veg, from = mon - 1 to from, to = mon + 6 to to, perWeek = 3, her = her)
        fun all(r: Report) = (r.good + r.next).joinToString(" | ") { "${it.title}: ${it.text}" }
        for (her in listOf(Carry(20), Carry(null, 20), Carry(null, 300, feeds = true))) { val a = all(week(2300f, 15f, 65f, 64.6f, her)); assertFalse(a, "kg down" in a || "fast" in a.lowercase().replace("breakfast", "").replace("breastfeed", "")); val b = all(week(3000f, 0f, 65f, 65f, her)); assertFalse(b, "A little less" in b) }
        val same = all(week(2300f, 0f, 65f, 64.6f, null)); assertTrue(same, "0.4 kg down" in same)
        val lost = week(2300f, 0f, 62f, 60.6f, Carry(12)); assertEquals("Eat enough", lost.next.title); assertTrue(lost.next.text, "doctor" in lost.next.text)
        // The first weeks after a birth: a kilo in a week is normal then, and nobody is asked to train.
        val heal = all(week(2300f, 0f, 66f, 64.6f, Carry(null, 14))); assertFalse(heal, "workout" in heal.lowercase() || "Move a little" in heal || "Eat enough" in heal) }
}
