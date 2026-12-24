package cvapps.startrack

import cvapps.startrack.data.Comp
import cvapps.startrack.data.Facts
import cvapps.startrack.data.Game
import cvapps.startrack.data.Gauge
import cvapps.startrack.data.Habit
import cvapps.startrack.data.Heard
import cvapps.startrack.data.Metric
import cvapps.startrack.data.Pace
import cvapps.startrack.data.Player
import cvapps.startrack.data.Score
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Version 1.2: the plan, the game, step counting and competitions. */
class GameTest {
    private val utc = ZoneId.of("UTC")
    private fun ms(day: Int, hour: Int) = day * 86_400_000L + hour * 3_600_000L

    @Test fun levelsGetFurtherApart() {
        assertEquals(0, Game.need(1)); assertEquals(100, Game.need(2)); assertEquals(300, Game.need(3))
        assertEquals(1, Game.level(0)); assertEquals(1, Game.level(99)); assertEquals(2, Game.level(100)); assertEquals(2, Game.level(299)); assertEquals(3, Game.level(300)); assertEquals(99, Game.level(Int.MAX_VALUE / 2))
    }

    @Test fun xpRewardsShowingUpNotEatingLess() {
        assertEquals(15 + 30 + 10 + 25 + 4, Game.xp(Facts(foods = 3, stars = 2, weighed = true), 1, 4))
        assertEquals(6 * 5 + 3 * 25 + 25, Game.xp(Facts(foods = 9), 3, 0)) // foods count up to 6, all three quests open the chest
        assertEquals(2 * 10 + 20, Game.xp(Facts(planned = 2, planDone = 2), 0, 9)) // no streak bonus on a day with no food logged
        assertEquals(0, Game.xp(Facts(kcal = 900f, goalKcal = 2000f), 0, 0))
    }

    @Test fun questsAreTheSameEverywhereAndOnlyWhatYouCanDo() {
        for (d in 20000..20200) { val q = Game.quests(d, false, false); assertEquals(3, q.toSet().size); assertEquals(q, Game.quests(d, false, false))
            assertTrue(q.none { Game.QUESTS[it].needs != 0 }) }
        assertTrue((20000..20200).any { d -> Game.quests(d, true, true).any { Game.QUESTS[it].needs == 2 } })
        assertTrue((20000..20020).map { Game.quests(it, true, true) }.toSet().size > 10) // they change from day to day
    }

    @Test fun questProgress() {
        val protein = Game.QUESTS.first { it.title.startsWith("Reach your protein") }
        assertFalse(protein.ok(Facts(protein = 30f, goalProtein = 60f))); assertEquals(.5f, protein.part(Facts(protein = 30f, goalProtein = 60f)), .001f); assertTrue(protein.ok(Facts(protein = 61f, goalProtein = 60f)))
        val sugar = Game.QUESTS.first { it.title.contains("added sugar") }
        assertFalse(sugar.ok(Facts(foods = 1))); assertTrue(sugar.ok(Facts(foods = 3, added = 12f))); assertFalse(sugar.ok(Facts(foods = 4, added = 30f)))
        val meals = Game.QUESTS.first { it.title == "Log all four meals" }; assertTrue(meals.ok(Facts(meals = 15))); assertEquals(.5f, meals.part(Facts(meals = 5)), .001f)
    }

    private fun play(logged: Set<Int>, today: Int) = Game.play(logged.minOrNull() ?: today, today, { d -> if (d in logged) Facts(foods = 3) else null })

    @Test fun streaksAndShields() {
        // A week in a row earns a shield. It covers the next missed day by itself.
        val a = play((0..6).toSet() + 8, 8); assertEquals(8, a.streak); assertEquals(0, a.shields); assertTrue(a.days[7]!!.shield); assertEquals(8, a.alive)
        // Without a shield a missed day ends the streak.
        assertEquals(1, play(setOf(0, 1, 2, 4), 4).streak)
        // Two missed days with one shield: gone.
        assertEquals(1, play((0..6).toSet() + 9, 9).streak)
        // Nothing yet today: the streak is still alive, but at risk.
        val c = play(setOf(1, 2, 3), 4); assertEquals(3, c.streak); assertTrue(c.atRisk); assertFalse(play(setOf(1, 2, 3, 4), 4).atRisk)
        // At most two shields are kept.
        assertEquals(2, play((0..29).toSet(), 29).shields)
    }

    @Test fun badgesFollowTheDiary() {
        val s = Game.play(0, 13, { d -> Facts(foods = 3, stars = 3, water = 2500, goalWater = 2500) }, Game.Extra(mine = 12, friends = 1))
        val got = s.badges.filter { it.got }.map { it.id }.toSet()
        assertTrue(got.containsAll(setOf("first", "week", "perfect", "starlight", "water", "reader", "friend"))); assertFalse("month" in got); assertFalse("champion" in got)
        assertEquals(14f / 30f, s.badges.first { it.id == "month" }.part, .001f)
    }

    @Test fun aBadgeIsCelebratedOnce() {
        val alone = { friends: Int -> Game.play(0, 13, { d -> Facts(foods = 3) }, Game.Extra(friends = friends)) }
        // The very first look celebrates nothing, whatever is there.
        assertTrue(alone(1).fresh(null).isEmpty())
        // A new friend: told once, and never again once it was noted.
        val before = alone(0).badges.filter { it.got }.map { it.id }.toSet(); val new = alone(1).fresh(before); assertEquals(listOf("friend"), new.map { it.id }); val seen = before + new.map { it.id }
        assertTrue(alone(1).fresh(seen).isEmpty())
        // At the next start the friends are not loaded yet. The badge stays, and does not come back as news when they are.
        val start = alone(0).with(seen); assertTrue(start.badges.first { it.id == "friend" }.got); assertTrue(start.fresh(seen).isEmpty()); assertTrue(alone(1).with(seen).fresh(seen).isEmpty())
        assertEquals(alone(1).badgesGot, start.badgesGot); assertEquals(alone(0).xp, start.xp)
    }

    @Test fun newsIsToldOnce() {
        // A phone that never listened takes what is there as old, but only once the cloud itself has answered.
        val a = Heard(null, listOf("x"), false); assertTrue(a.fresh.isEmpty()); assertNull(a.keep); val b = Heard(null, listOf("x"), true); assertTrue(b.fresh.isEmpty()); assertEquals(setOf("x"), b.keep)
        // New: told, and noted at once, even from a copy that is not confirmed. The confirmation then tells nothing again.
        val c = Heard(setOf("x"), listOf("x", "y"), false); assertEquals(listOf("y"), c.fresh); assertEquals(setOf("x", "y"), c.keep); assertTrue(Heard(c.keep, listOf("x", "y"), true).fresh.isEmpty())
        // An empty copy without internet forgets nothing. When the cloud says it is gone it is forgotten, and told again if it comes back.
        assertEquals(setOf("x", "y"), Heard(c.keep, emptyList(), false).keep); val gone = Heard(c.keep, listOf("x"), true); assertEquals(setOf("x"), gone.keep); assertEquals(listOf("y"), Heard(gone.keep, listOf("x", "y"), true).fresh)
    }

    @Test fun aResultWaitsForTheLastTotals() {
        val c = { day: Int -> comp(0, listOf(Player("a", "Asha", 1, listOf(5f), day = 107), Player("b", "Bo", 2, listOf(6f), day = day))) }
        assertFalse(c(106).settled(106)); assertFalse(c(106).settled(107)); assertTrue(c(107).settled(107)); assertTrue(c(90).settled(108)); assertTrue(c(106).over(107)); assertFalse(c(107).settled(105))
    }

    @Test fun stepsAreSplitAcrossMidnight() {
        assertEquals(mapOf(20000 to 1200), Pace.split(Pace.Reading(5000, ms(20000, 8)), Pace.Reading(6200, ms(20000, 12)), utc))
        assertEquals(mapOf(20000 to 500, 20001 to 500), Pace.split(Pace.Reading(100, ms(20000, 23)), Pace.Reading(1100, ms(20001, 1)), utc))
        val three = Pace.split(Pace.Reading(0, ms(20000, 12)), Pace.Reading(4800, ms(20002, 12)), utc); assertEquals(4800, three.values.sum()); assertEquals(1200, three[20000]); assertEquals(2400, three[20001]); assertEquals(1200, three[20002])
        assertEquals(mapOf(20000 to 300), Pace.split(Pace.Reading(9000, ms(20000, 8)), Pace.Reading(300, ms(20000, 9)), utc)) // the phone restarted
        assertTrue(Pace.split(Pace.Reading(10, ms(20000, 9)), Pace.Reading(10, ms(20000, 8)), utc).isEmpty())
    }

    @Test fun habitsTravelAndKnowTheirDays() {
        val l = listOf(Habit("h1", "Gym", "dumbbell", "", 1f, 31, 18 * 60, 20000), Habit(Habit.STEPS, "Walk", "steps", "steps", 8000f), Habit("h2", "Read", "nope", "pages", 20f, 96))
        val back = Habit.read(Habit.write(l)); assertEquals(3, back.size); assertEquals("Gym", back[0].name); assertEquals(31, back[0].days); assertEquals(1080, back[0].at); assertEquals(20000, back[0].made); assertTrue(back[0].check)
        assertTrue(back[1].steps); assertEquals(1000f, back[1].step); assertEquals("target", back[2].icon) // unknown icons fall back
        val monday = LocalDate.of(2026, 12, 21).toEpochDay().toInt(); assertTrue(back[0].on(monday)); assertFalse(back[0].on(monday + 5)); assertTrue(back[2].on(monday + 6)); assertEquals("Weekdays", back[0].often)
        assertEquals("8,000", Habit.amount(8000f)); assertEquals("2.5", Habit.amount(2.5f)); assertTrue(Habit.read("not json").isEmpty())
    }

    @Test fun metricsTravel() {
        val m = Metric(Gauge.Own, 21f, "Push|ups", "reps"); val b = Metric.decode(m.encode())!!
        assertEquals(Gauge.Own, b.g); assertEquals(21f, b.target); assertEquals("Push/ups", b.name); assertEquals("reps", b.u); assertNull(Metric.decode("99|x")); assertEquals("times", Metric(Gauge.Own, 1f, "Gym").u)
    }

    private fun comp(mode: Int, players: List<Player>, target: Float = 70_000f) = Comp("c", "a", "Step week", 100, 106, mode, listOf(Metric(Gauge.Steps, target)), listOf("a", "b", "c"), players)

    @Test fun mostWins() {
        val c = comp(0, listOf(Player("a", "Asha", 1, listOf(50_000f)), Player("b", "Bo", 2, listOf(60_000f)), Player("c", "Cy", 3, listOf(60_000f))))
        val t = Score.table(c); assertEquals(listOf("b", "c", "a"), t.map { it.uid }); assertEquals(1, Score.place(c, t[0])); assertEquals(1, Score.place(c, t[1])); assertEquals(3, Score.place(c, t[2]))
        assertEquals(50_000f / 60_000f, Score.overall(c, t[2]), .001f)
    }

    @Test fun firstToTheTargetWinsARace() {
        val c = comp(1, listOf(Player("a", "Asha", 1, listOf(90_000f), hit = listOf(105)), Player("b", "Bo", 2, listOf(71_000f), hit = listOf(103)), Player("c", "Cy", 3, listOf(35_000f))))
        val t = Score.table(c); assertEquals(listOf("b", "a", "c"), t.map { it.uid }); assertEquals(1, Score.place(c, t[0])); assertEquals(2, Score.place(c, t[1])); assertEquals(.5f, Score.overall(c, t[2]), .001f)
    }

    @Test fun ownTargetsAreFair() {
        val c = comp(2, listOf(Player("a", "Asha", 1, listOf(40_000f), goal = listOf(35_000f)), Player("b", "Bo", 2, listOf(80_000f), goal = listOf(100_000f))))
        assertEquals(listOf("a", "b"), Score.table(c).map { it.uid }); assertEquals(100_000f, c.target(c.player("b"), 0)); assertEquals(70_000f, c.target(null, 0))
    }

    @Test fun tallyCountsOnlyTheCompetitionsDays() {
        val c = comp(1, emptyList(), 20_000f); val (v, hit, today) = Score.tally(c, 104, emptyList()) { _, d -> if (d in 99..110) 6000f else 0f }
        assertEquals(listOf(30_000f), v); assertEquals(listOf(103), hit); assertEquals(listOf(6000f), today)
        val (after, _, _) = Score.tally(c, 120, emptyList()) { _, _ -> 1000f }; assertEquals(listOf(7000f), after) // stops at the last day
        assertEquals(listOf("b", "c"), Comp("c", "a", "x", 1, 2, 0, emptyList(), listOf("a", "b", "c"), listOf(Player("a", "A", 0, emptyList()))).waiting)
    }
}
