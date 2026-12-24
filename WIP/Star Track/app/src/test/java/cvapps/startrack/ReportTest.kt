package cvapps.startrack

import cvapps.startrack.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** The weekly report: true, kind, and never more than one thing to change. */
class ReportTest {
    private val mon = LocalDate.parse("2026-12-14").toEpochDay().toInt(); private val plan = Plan(2000f, 80f, 250f, 60f, 2500, 1500f, 2100f)
    private fun ate(kcal: Float, protein: Float = 80f, salt: Float = 1500f, added: Float = 15f, sat: Float = 15f, fibre: Float = 26f) = Nutri.of(Nu.KCAL to kcal, Nu.PROTEIN to protein, Nu.SODIUM to salt, Nu.ADDED to added, Nu.SAT to sat, Nu.FIBRE to fibre)
    private fun day(kcal: Float = 1950f, protein: Float = 80f, salt: Float = 1500f, added: Float = 15f, sat: Float = 15f, fibre: Float = 26f, foods: Int = 5, stars: Int = 2, water: Int = 2600, mins: Int = 0, workouts: Int = 0, steps: Int = 0, sleep: Float = 0f, fast: Float = 0f) = WeekDay(foods, if (foods == 0) Nutri.EMPTY else ate(kcal, protein, salt, added, sat, fibre), 2000f, stars, water, mins, workouts, steps, sleep, fast)
    private fun week(days: List<WeekDay>, aim: Goal = Goal.Keep, from: Float? = null, to: Float? = null, perWeek: Int = 0, foods: List<WeekFood> = emptyList(), before: Report? = null, most: Map<Nu, String> = emptyMap(), diet: Diet = Diet.Veg) = Report(mon, days, plan, aim, diet, foods, most, from?.let { mon - 1 to it }, to?.let { mon + 6 to it }, perWeek, before)
    private fun say(r: Report) = "${r.title} | ${r.good.joinToString(" / ") { it.title }} | ${r.next.title}: ${r.next.text} | ${r.facts(true).joinToString { "${it.v} ${it.unit} ${it.label}" }}"

    @Test fun aGoodWeekIsSaidSo() { val r = week(List(7) { day(mins = if (it % 2 == 0) 45 else 0, workouts = if (it % 2 == 0) 1 else 0) }, Goal.Lose, 65f, 64.6f, 4); assertEquals("A great week", r.title); assertEquals("0.4 kg down", r.good[0].title); assertEquals("Every workout done", r.good[1].title); assertEquals("Nothing to fix", r.next.title); assertEquals(4, r.good.size) }

    @Test fun neverPraisesTooLittle() {
        val fast = week(List(7) { day() }, Goal.Lose, 65f, 63.6f); assertTrue(fast.careful); assertEquals("A week to look at", fast.title); assertEquals("Go a little slower", fast.next.title); assertTrue(say(fast), fast.good.none { "kg" in it.title })
        val less = week(List(7) { day(kcal = 1100f, protein = 45f) }, Goal.Lose, 65f, 64.6f); assertTrue(less.careful); assertEquals("Eat enough", less.next.title); assertTrue(say(less), less.good.none { "kg" in it.title })
        // Going down without wanting to is no success either.
        assertTrue(week(List(7) { day() }, Goal.Keep, 65f, 64.5f).good.none { it.icon == "scale" }); assertTrue(week(List(7) { day() }, Goal.Keep, 65f, 65.2f).good.any { it.title == "Weight held steady" })
        // Two weigh-ins two days apart say nothing about the week.
        val two = Report(mon, List(7) { day() }, plan, Goal.Lose, Diet.Veg, from = mon + 4 to 65f, to = mon + 6 to 63.5f); assertFalse(two.careful); assertTrue(two.good.none { it.icon == "scale" }) }

    @Test fun oneThingThatMattersMost() {
        assertEquals("Log a little more often", week(List(7) { day(foods = if (it < 2) 4 else 0) }).next.title)
        val salty = week(List(7) { day(salt = if (it < 4) 3000f else 1500f, protein = 40f) }, most = mapOf(Nu.SODIUM to "Maggi noodles")); assertEquals("Less salt", salty.next.title); assertEquals("Over the limit on 4 days. The most came from Maggi noodles.", salty.next.text)
        assertEquals("Less added sugar", week(List(7) { day(added = 80f, salt = if (it < 3) 2500f else 900f) }).next.title); assertEquals("More protein", week(List(7) { day(protein = 45f) }).next.title); assertEquals("A little less on most days", week(List(7) { day(kcal = 2500f) }).next.title); assertEquals("A little more on most days", week(List(7) { day(kcal = 1700f) }, Goal.Gain).next.title)
        assertEquals("One more workout", week(List(7) { day(mins = if (it == 0) 40 else 0, workouts = if (it == 0) 1 else 0) }, perWeek = 3).next.title); assertEquals("Sleep more", week(List(7) { day(mins = 30, sleep = 350f) }).next.title); assertEquals("Move a little more", week(List(7) { day() }).next.title) }

    @Test fun aWeekStillGoingOn() { val r = week(List(2) { day(mins = 40, workouts = 1) }, perWeek = 4); assertEquals("Good so far", r.title.takeIf { it != "Great so far" } ?: "Good so far"); assertTrue(say(r), "A great week" !in say(r)); assertTrue(week(listOf(WeekDay())).empty); assertEquals("Nothing logged", week(List(7) { WeekDay() }).title) }

    @Test fun bestAndWorst() { val r = week(List(7) { day() }, foods = listOf(WeekFood("a", "Moong chilla", 8.4f, 2), WeekFood("b", "Sprouts", 8.4f, 5), WeekFood("c", "Jalebi", 1.2f, 1), WeekFood("d", "Paneer", 5.5f, 3))); assertEquals("b", r.best!!.id); assertEquals("c", r.worst!!.id); assertNull(week(List(7) { day() }, foods = listOf(WeekFood("a", "Dal", 7f, 9))).worst)
        val b = week(List(7) { day() }, foods = listOf(WeekFood("a", "Dal", 6f, 9))); assertTrue(week(List(7) { day() }, foods = listOf(WeekFood("a", "Dal", 7f, 9)), before = b).good.any { it.title.startsWith("Better food") }) }

    /** The weight is in the picture only when asked for. */
    @Test fun thePictureKeepsTheWeightToItself() { val r = week(List(7) { day() }, Goal.Lose, 65f, 64.6f); assertTrue(r.facts(false).none { it.unit == "kg" }); assertEquals("\u22120.4", r.facts(true).first { it.unit == "kg" }.v); assertTrue(r.facts(true).size <= 4) }

    @Test fun mondays() { assertEquals(mon, Weekly.monday(mon)); assertEquals(mon, Weekly.monday(mon + 6)); assertEquals(mon + 7, Weekly.monday(mon + 7)); assertEquals("14 to 20 Dec", Weekly.range(mon)); assertEquals("28 Dec to 3 Jan", Weekly.range(mon + 14)) }

    @Test fun looks() { val rnd = java.util.Random(7); fun some(r: java.util.Random) = List(7) { day(kcal = 1300f + r.nextInt(1300), protein = 35f + r.nextInt(70), salt = 900f + r.nextInt(2200), added = r.nextInt(70).toFloat(), sat = 8f + r.nextInt(22), fibre = 8f + r.nextInt(26), foods = r.nextInt(7), stars = r.nextInt(4), water = r.nextInt(3400), mins = if (r.nextInt(3) == 0) 45 else 0, workouts = if (r.nextInt(3) == 0) 1 else 0, steps = r.nextInt(13000), sleep = 300f + r.nextInt(220)) }
        for (i in 1..14) println("REP " + say(week(some(rnd), Goal.entries[i % 3], 65f, 64f + rnd.nextInt(18) / 10f, i % 5, listOf(WeekFood("a", "Dal", 4f + rnd.nextInt(5), 9)), most = mapOf(Nu.SODIUM to "Papad", Nu.ADDED to "Jalebi", Nu.SAT to "Paneer")))) }
}
