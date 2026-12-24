package cvapps.startrack

import cvapps.startrack.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** The Indian calendar, vrat food and the fasting timer. */
class FastTest {
    @Before fun load() { if (Catalog.foods.isEmpty()) File("src/main/assets/foods.tsv").useLines { Catalog.fill(it) } }
    private fun day(s: String) = LocalDate.parse(s).toEpochDay().toInt()

    private fun list(k: Vrat, from: String, to: String) = (day(from)..day(to)).filter { d -> Vrats.all(d).any { it.kind == k } }.map { it.date().toString().drop(5) }
    private fun same(k: Vrat, year: Int, want: String) = assertEquals("$k $year", want.trim().split(Regex("\\s+")).joinToString(" "), list(k, "$year-01-01", "$year-12-31").joinToString(" "))

    /** The days as printed in published calendars for 2026 and 2027. */
    @Test fun calendarIsRight() {
        same(Vrat.Ekadashi, 2026, "01-14 01-29 02-13 02-27 03-15 03-29 04-13 04-27 05-13 05-27 06-11 06-25 07-10 07-25 08-09 08-23 09-07 09-22 10-06 10-22 11-05 11-20 12-04 12-20")
        same(Vrat.Ekadashi, 2027, "01-03 01-18 02-02 02-17 03-04 03-18 04-02 04-17 05-02 05-16 06-01 06-14 06-30 07-14 07-29 08-12 08-28 09-11 09-26 10-11 10-25 11-10 11-24 12-09 12-23")
        same(Vrat.Chaturthi, 2026, "01-06 02-05 03-06 04-05 05-05 06-03 07-03 08-02 08-31 09-29 10-29 11-27 12-26")
        same(Vrat.Pradosh, 2026, "01-01 01-16 01-30 02-14 03-01 03-16 03-30 04-15 04-28 05-14 05-28 06-12 06-27 07-12 07-26 08-10 08-25 09-08 09-24 10-08 10-23 11-06 11-22 12-06 12-21")
        same(Vrat.Purnima, 2026, "01-03 02-01 03-03 04-01 05-01 05-30 06-29 07-29 08-27 09-26 10-25 11-24 12-23")
        for ((k, s) in listOf(Vrat.Shivratri to "2025-02-26 2026-02-15 2027-03-06", Vrat.Janmashtami to "2025-08-16 2026-09-04 2027-08-25", Vrat.RamNavami to "2025-04-06 2026-03-26 2027-04-15", Vrat.Teej to "2025-08-26 2026-09-14", Vrat.Karva to "2025-10-10 2026-10-29")) for (x in s.split(' ')) assertTrue("$k $x, got ${list(k, x.take(4) + "-01-01", x.take(4) + "-12-31")}", x.drop(5) in list(k, x.take(4) + "-01-01", x.take(4) + "-12-31") && list(k, x.take(4) + "-01-01", x.take(4) + "-12-31").size == 1)
        fun nine(x: String) = Vrats.all(day(x)).firstOrNull { it.kind == Vrat.Navratri }?.name
        assertEquals("Sharad Navratri, day 1", nine("2025-09-22")); assertEquals("Sharad Navratri, day 10", nine("2025-10-01")); assertEquals(null, nine("2025-10-02")); assertEquals("Chaitra Navratri, day 1", nine("2026-03-19")); assertEquals("Sharad Navratri, day 1", nine("2026-10-11")); assertEquals(null, nine("2026-10-10"))
        assertEquals("Padmini Ekadashi", Vrats.on(day("2026-05-27"), setOf(Vrat.Ekadashi))!!.name); assertEquals("Nirjala Ekadashi", Vrats.on(day("2026-06-25"), setOf(Vrat.Ekadashi))!!.name)
        assertEquals(listOf("08-03", "08-10", "08-17", "08-24"), list(Vrat.Sawan, "2026-01-01", "2026-12-31")); assertEquals(listOf("08-17", "08-24", "08-31", "09-07"), list(Vrat.Shravan, "2026-01-01", "2026-12-31"))
        // The leap month of 2023 made Sawan eight Mondays long in the North, and left Gujarat with four.
        assertEquals(8, list(Vrat.Sawan, "2023-01-01", "2023-12-31").size); assertEquals(4, list(Vrat.Shravan, "2023-01-01", "2023-12-31").size) }

    /** Every year has its 24 to 27 Ekadashis and one of each of the great days, as far ahead as anybody will need. */
    @Test fun noYearGoesWrong() { for (y in 2024..2060) { val n = list(Vrat.Ekadashi, "$y-01-01", "$y-12-31").size; assertTrue("$y has $n Ekadashis", n in 23..27); for (k in listOf(Vrat.Shivratri, Vrat.Janmashtami, Vrat.RamNavami, Vrat.Teej, Vrat.Karva)) assertEquals("$k $y", 1, list(k, "$y-01-01", "$y-12-31").size)
        for (d in list(Vrat.Navratri, "$y-01-01", "$y-12-31").size.let { listOf(it) }) assertTrue("$y has $d days of Navratri", d in 16..20) } }

    /** Every meal the app suggests on a vrat day is one, and everyday food with grain or pulses is told apart from it. */
    @Test fun vratFood() { val bad = ArrayList<String>()
        for ((text, parts, _) in Suggest.check()) if (text.substringBefore('|').any { it == 'V' || it == 'v' }) parts.forEach { b -> Vrats.because(b.food!!)?.let { bad += "$text: ${b.food!!.name} has $it" } }
        val no = "roti|poha|idli|dosa|dal|rajma|chole|naan|paratha|khichdi|veg pulao|samosa|pav bhaji|maggi|upma|besan chilla|dhokla|thepla|egg omelette|chicken curry|fish curry|vada pav|bread|daliya|oats|moong|biscuit|khakhra|veg biryani|kadhi|jalebi|whole moong|beer"
        for (s in no.split('|')) { val f = Eaten.read("1 $s").single().food; if (f == null || Vrats.because(f) == null) bad += "$s: ${f?.name} has nothing" }
        for (s in "sabudana khichdi|sabudana vada|rajgira roti|kuttu puri|makhana|banana|apple|milk|curd|paneer|almonds|sweet potato|samo khichdi|farali chivda|vrat aloo|coconut water|singhara halwa|sabudana kheer|peanuts".split('|')) { val f = Eaten.read("1 $s").single().food; if (f == null || Vrats.because(f) != null) bad += "$s: ${f?.name} has ${f?.let { Vrats.because(it) }}" }
        assertTrue(bad.joinToString("\n"), bad.isEmpty()) }
    @Test fun vratFoodLooks() { val l = Catalog.foods.filter { !it.packaged }; l.groupBy { Vrats.because(it) ?: "nothing" }.forEach { (k, v) -> println("VR == $k: " + v.joinToString("; ") { it.name }) } }

    /** The timer: what it starts from, what may have ended it, and that a day without food keeps the streak. */
    @Test fun timer() { val h = Fast.HOUR; val z = java.time.ZoneId.systemDefault(); val d = day("2026-12-24")
        fun at(d: Int, hour: Int, min: Int = 0) = d.date().atTime(hour, min).atZone(z).toInstant().toEpochMilli()
        val f = Fast(at(d, 20, 30), 16); assertEquals(at(d + 1, 12, 30), f.until); assertEquals("16 h", Fast.say(f.gone(f.until))); assertEquals("13 h 20 min", Fast.say(f.gone(f.from + 13 * h + 20 * 60_000))); assertEquals("45 min", Fast.say(.75f)); assertEquals(0f, f.gone(f.from - h), 0f)
        assertEquals(f.write(), Fast.read(f.write())!!.write()); assertEquals(null, Fast.read("")); assertEquals(null, Fast.read(null)); assertEquals(null, Fast.read("x|y"))
        assertEquals(at(d, 20, 30), Fast.last(20 * 60 + 30, at(d + 1, 9))); assertEquals(at(d + 1, 7), Fast.last(7 * 60, at(d + 1, 9)))
        fun food(day: Int, hour: Int, min: Int, kcal: Float, meal: Meal) = Entry(1, day, meal, "x", "Poha", 100f, false, Nutri.EMPTY.with(Nu.KCAL, kcal), at(day, hour, min), null)
        val dinner = food(d, 20, 50, 400f, Meal.Dinner); val tea = food(d + 1, 7, 0, 5f, Meal.Breakfast); val poha = food(d + 1, 9, 10, 250f, Meal.Breakfast)
        assertEquals(null, Fast.broke(f, listOf(dinner, tea))); assertEquals(poha, Fast.broke(f, listOf(dinner, tea, poha))); assertEquals(dinner, Fast.lastFood(listOf(dinner, tea), at(d, 22))); assertEquals(null, Fast.lastFood(listOf(dinner), at(d + 1, 12))); assertEquals(null, Fast.lastFood(listOf(dinner), at(d, 20, 55)))
        assertEquals(12, Fast.most(16, 22f)); assertEquals(12, Fast.most(30, 17.9f)); assertEquals(20, Fast.most(30, 22f)); assertEquals(20, Fast.most(30, null)); assertTrue(Fast.why(30, 22f) == null && Fast.why(16, 22f) != null)
        val ate = Facts(foods = 3); fun run(gap: Facts?) = Game.play(1, 5, { if (it == 3) gap else ate }).streak
        assertEquals(2, run(null)); assertEquals(4, run(Facts(fasted = true))); assertEquals(2, run(Facts())) }

    @Test fun looks() { for (y in 2025..2027) { println("CAL == $y"); for (d in day("$y-01-01")..day("$y-12-31")) for (h in Vrats.all(d)) if (h.kind!! < Vrat.Mon && h.kind != Vrat.Pradosh && h.kind != Vrat.Chaturthi && h.kind != Vrat.Purnima && (h.kind != Vrat.Navratri || h.name.endsWith("day 1") || Vrats.all(d + 1).none { it.kind == Vrat.Navratri })) println("CAL ${d.date()} ${h.name}") }
        for (d in day("2026-01-01")..day("2026-12-31")) for (h in Vrats.all(d)) if (h.kind == Vrat.Purnima || h.kind == Vrat.Chaturthi || h.kind == Vrat.Pradosh) println("CAL2 ${d.date()} ${h.name}")
        val (a, b) = Moon.light(day("2026-06-21")); println("CAL sun 21 June $a $b") }
}
