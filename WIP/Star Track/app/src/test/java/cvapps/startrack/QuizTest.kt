package cvapps.startrack

import cvapps.startrack.data.Care
import cvapps.startrack.data.Fit
import cvapps.startrack.data.Hurt
import cvapps.startrack.data.Leave
import cvapps.startrack.data.Maker
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Question
import cvapps.startrack.data.Quiz
import cvapps.startrack.data.Told
import cvapps.startrack.data.Topic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The questions before a workout plan. */
class QuizTest {
    private fun must(m: Mode, vararg j: Care, still: Boolean = false, weighed: Boolean = true) = Quiz.must(m, j.toList(), still, weighed).map { it.topic }
    private fun may(m: Mode, cares: Map<Care, Hurt> = emptyMap(), male: Boolean = true, was: Told = Told(), all: Boolean = false) = Quiz.may(m, cares, male, was, false, all).map { it.topic }

    @Test fun neededOnesComeFirst() {
        assertEquals(listOf(Topic.Aim, Topic.Level, Topic.Joints, Topic.Health, Topic.Gear, Topic.Days), must(Mode.Gym)); assertEquals(listOf(Topic.Aim, Topic.Level, Topic.Joints, Topic.How, Topic.How, Topic.Health, Topic.Days), must(Mode.Yoga, Care.Knee, Care.Back)); assertTrue(Topic.Styles in must(Mode.Dance)); assertTrue(Topic.Weight in must(Mode.Gym, weighed = false))
        assertEquals("each joint gets its own page, in the same order as the list", listOf(Care.Knee, Care.Back), Quiz.must(Mode.Gym, listOf(Care.Back, Care.Knee), false, true).mapNotNull { it.care })
        assertEquals("known health is only looked over", listOf(Topic.Aim, Topic.Level, Topic.Still, Topic.Gear, Topic.Days), must(Mode.Gym, Care.Knee, still = true))
        for (m in Mode.entries) assertTrue(Quiz.may(m, emptyMap(), false, Told(), false, false).none { it in Quiz.must(m, Care.joints, false, false) }) }

    /** Nobody with a bad knee is asked how many squats they manage. */
    @Test fun nobodyTriesWhatHurts() {
        for (h in listOf(Hurt.Now, Hurt.Sore)) { assertTrue(may(Mode.Gym, mapOf(Care.Knee to h)).none { it == Topic.Legs || it == Topic.Wind }); assertTrue(may(Mode.Gym, mapOf(Care.Wrist to h)).none { it == Topic.Push }); assertTrue(may(Mode.Gym, mapOf(Care.Back to h)).none { it == Topic.Hold || it == Topic.Legs }); assertTrue(may(Mode.Yoga, mapOf(Care.Ankle to h)).none { it == Topic.Steady }) }
        assertTrue(may(Mode.Gym, mapOf(Care.Knee to Hurt.Old)).contains(Topic.Legs)); for (c in listOf(Care.Heart, Care.Surgery)) assertTrue(may(Mode.Gym, mapOf(c to Hurt.Sore)).none { it in setOf(Topic.Push, Topic.Hold, Topic.Legs) }) }

    @Test fun nothingIsAskedTwice() { val was = Told(wind = 1, drive = 1, time = 2, sleep = 1, asked = true); val l = may(Mode.Dance, male = false, was = was); assertTrue("$l", l.none { it in setOf(Topic.Wind, Topic.Drive, Topic.Time, Topic.Period) }); assertTrue(may(Mode.Dance, male = false, was = was, all = true).containsAll(listOf(Topic.Wind, Topic.Drive, Topic.Time, Topic.Period)))
        for (m in Mode.entries) for (male in listOf(true, false)) { val q = Quiz.may(m, emptyMap(), male, Told(), false, true); assertEquals(q.size, q.toSet().size); assertEquals(!male, Question(Topic.Period) in q) } }

    /** The app promises that each answer changes something. This holds it to that, for every answer of every question. */
    @Test fun everyAnswerChangesThePlan() { fun f(t: Told) = Fit(30, true, 172f, 66f, level = 2, told = t)
        val none = f(Told())
        fun same(a: Fit, b: Fit, m: Mode) = Moves.all.filter { it.mode == m }.all { a.ok(it) == b.ok(it) && a.cap(it) == b.cap(it) && a.able(it) == b.able(it) } && a.rest == b.rest && a.warm == b.warm && a.tempo == b.tempo && a.flow == b.flow && a.holds == b.holds
        val ask = mapOf(Topic.Push to { i: Int -> Told(push = i) }, Topic.Hold to { i -> Told(hold = i) }, Topic.Legs to { i -> Told(legs = i) }, Topic.Wind to { i -> Told(wind = i) }, Topic.Bend to { i -> Told(bend = i) }, Topic.Steady to { i -> Told(steady = i) }, Topic.Sleep to { i -> Told(sleep = i) }, Topic.Drive to { i -> Told(drive = i) }, Topic.Quiet to { i -> Told(quiet = i == 0) })
        for (m in Mode.entries) for (q in Quiz.may(m, emptyMap(), true, Told(), false, true)) { val make = ask[q.topic] ?: continue; assertTrue("$m ${q.topic} changes nothing", (0..3).any { !same(f(make(it)), none, m) }); for (i in 0..2) assertTrue("$m ${q.topic} $i is remembered", i == 1 && q.topic == Topic.Quiet || i == 2 && q.topic == Topic.Quiet || f(make(i)).sign(m) != none.sign(m)) }
        for (m in listOf(Mode.Gym, Mode.Yoga)) for (l in Leave.of(m)) assertTrue("$m $l", l.ids.any { Moves.of(it)!!.mode == m })
        assertNotEquals("mornings start slower", none.warm, f(Told(time = 0)).warm); assertTrue(Maker.plan(Mode.Yoga, cvapps.startrack.data.Aim.Whole, 30, 21, emptySet(), "", 20_808, 1, f(Told(time = 0))).sessions.all { it.items.size > 5 }) }
}
