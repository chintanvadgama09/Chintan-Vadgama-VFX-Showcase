package cvapps.startrack

import cvapps.startrack.data.Aim
import cvapps.startrack.data.Coach
import cvapps.startrack.data.Gear
import cvapps.startrack.data.Item
import cvapps.startrack.data.Live
import cvapps.startrack.data.Maker
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Move
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Part
import cvapps.startrack.data.Port
import cvapps.startrack.data.Profile
import cvapps.startrack.data.Routine
import cvapps.startrack.data.SetDone
import cvapps.startrack.data.Wire
import cvapps.startrack.data.Workout
import cvapps.startrack.ui.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Version 1.4: exercises, plans made from what you own, skipping, and progress. */
class GymTest {
    private val monday = LocalDate.of(2026, 12, 21).toEpochDay().toInt()
    private val mwf = 0b0010101
    private fun plan(days: Int = mwf, gear: Set<Gear> = setOf(Gear.Dumbbells, Gear.Bench), aim: Aim = Aim.Muscle, level: Int = 2, mins: Int = 45) = Maker.make(aim, level, mins, days, gear, monday)
    private fun Routine.show(today: Int = monday, done: Boolean = false, n: Int = 9) = ahead(today, done, n).joinToString(" ") { (d, i) -> "${"MTWTFSS"[(d - monday).mod(7)]}${d - monday}:${sessions[i].name}" }

    @Test fun everyExerciseIsComplete() {
        val all = Moves.all; assertEquals(all.size, all.map { it.id }.toSet().size); assertEquals(all.size, all.map { it.mode to it.name }.toSet().size); assertTrue("${all.size}", all.size >= 120)
        all.forEach { e -> assertTrue(e.id, e.level in 1..3 && e.unit in "restmnc" && e.how.length > 20 && e.motion.isNotEmpty()); e.needs.forEach { n -> n.forEach { c -> assertTrue("${e.id} $c", Gear.entries.any { it.code == c }) } } }
        // Whatever you own, even nothing, there is something easy for every part of the body.
        for (p in Part.entries) if (p != Part.Own) assertTrue("$p", all.any { it.part == p && it.free && it.level == 1 })
        Gear.entries.forEach { g -> assertTrue("$g is used", all.any { e -> e.needs.any { g.code in it } }) }
    }

    /** Every exercise has its picture, and in no pose is a hand or foot out of reach of its body. */
    @Test fun everyExerciseHasAFigure() { val used = Moves.all.map { it.motion }.toSet(); assertEquals(used, Motion.ids)
        for (id in used) { val m = Motion.of(id)!!; assertTrue(id, m.poses.size >= 2); m.poses.forEach { v -> fun far(a: Int, b: Int) = kotlin.math.hypot(v[a] - v[b], v[a + 1] - v[b + 1])
            // From the front the arms begin at the shoulders and the legs at the hips, so hands and feet get a little further from the middle.
            val more = if (m.wide || m.mirror) 9 else 0; assertTrue("$id hands ${far(2, 4)} ${far(2, 8)}", far(2, 4) < 30 + more && (m.one || far(2, 8) < 30 + more)); assertTrue("$id feet ${far(0, 6)} ${far(0, 10)}", far(0, 6) < 49 + more && far(0, 10) < 49 + more); assertTrue("$id on the page", v.take(12).filterIndexed { i, _ -> i % 2 == 0 }.all { it in 0f..100f } && v.take(12).filterIndexed { i, _ -> i % 2 == 1 }.all { it in -7f..95f }) } } }

    /** Every mix of goal, level, length, days and a spread of equipment. */
    @Test fun plansFitTheEquipmentAndTheTime() { var n = 0; val bags = listOf(emptySet(), setOf(Gear.Bands), setOf(Gear.Dumbbells), setOf(Gear.Dumbbells, Gear.Bench, Gear.Bar), setOf(Gear.Kettlebell, Gear.Rope), setOf(Gear.Barbell, Gear.Bench), setOf(Gear.Machines, Gear.Cable, Gear.Treadmill), Gear.entries.toSet()); val off = ArrayList<String>()
        for (aim in Aim.of(Mode.Gym)) for (level in 1..3) for (mins in listOf(20, 30, 45, 60)) for (days in listOf(1, 0b1001, mwf, 0b0110110, 31, 63, 127)) for (gear in bags) { val r = plan(days, gear, aim, level, mins); n++; val tag = "$aim L$level $mins min ${Integer.bitCount(days)}d ${Gear.write(gear)}"
            assertEquals(tag, Integer.bitCount(days), r.sessions.size); assertEquals(tag, r.sessions.size, r.sessions.map { it.name }.toSet().size)
            for (s in r.sessions) { assertTrue("$tag ${s.name} has ${s.items.size}", s.items.size >= 3); assertEquals("$tag ${s.name}", s.items.size, s.items.map { it.ex }.toSet().size)
                s.items.forEach { assertTrue("$tag ${it.ex}", it.e.fits(gear) && it.sets in 1..6) }
                val m = s.mins(aim); if (m > mins * 1.2f + 1 || s.kind != "Mobility" && m < mins * .7f) off += "$tag ${s.name} $m" } }
        println("PLANS $n made, ${off.size} sessions off their length: ${off.take(6)}"); assertTrue(off.take(10).toString(), off.isEmpty()) }

    @Test fun ownedEquipmentIsUsed() {
        val s = plan().sessions; val share = s.flatMap { it.items }.count { !it.e.free } / s.sumOf { it.items.size }.toFloat(); println("GEAR ${s.joinToString(" / ") { x -> x.name + ": " + x.items.joinToString(", ") { it.e.name + " " + it.e.say(it.sets, it.reps) } }}"); assertTrue("$share", share >= .7f)
        assertTrue(plan(gear = emptySet()).sessions.flatMap { it.items }.all { it.e.free })
        assertEquals(listOf("Push", "Pull", "Legs"), s.map { it.name }); assertEquals(listOf("Upper body 1", "Lower body 1", "Upper body 2", "Lower body 2"), plan(0b0011011).sessions.map { it.name })
        // A beginner's full body days use the weights too, and with a bench nobody is sent to press from the floor.
        val f = plan(level = 1, aim = Aim.Fit).sessions; println("GEAR ${f.joinToString(" / ") { x -> x.name + ": " + x.items.joinToString(", ") { it.e.name } }}"); val lift = f.flatMap { it.items }.filter { it.e.part.group != "Core" }; assertTrue(lift.count { !it.e.free } >= lift.size * .75f)
        for (l in 1..3) for (k in 1L..20L) assertTrue(Maker.make(Aim.Muscle, l, 45, mwf, setOf(Gear.Dumbbells, Gear.Bench), monday, k).sessions.flatMap { it.items }.none { it.ex == "dbfloor" })
        // The two upper days are not copies of each other, and making a day again changes it.
        val u = plan(0b0011011).sessions; assertTrue(u[0].items.count { a -> u[2].items.any { it.ex == a.ex } } <= u[0].items.size / 2)
        val p = plan(); assertTrue((1L..5L).any { Maker.again(p, p.sessions[0], it).items.map { i -> i.ex } != p.sessions[0].items.map { i -> i.ex } })
    }

    @Test fun skippingMovesEverythingAlong() { val p = plan()
        assertEquals("M0:Push W2:Pull F4:Legs M7:Push", p.show(n = 8))
        val s = p.skip(monday); assertEquals("W2:Push F4:Pull M7:Legs", s.show(n = 8)); assertEquals("M0:Push W2:Pull F4:Legs M7:Push", s.add(monday).show(n = 8))
        // A future day: what comes before it stays.
        assertEquals("M0:Push F4:Pull M7:Legs", p.skip(monday + 2).show(n = 8))
        // Only this one, to a day that was free. The others keep their days.
        assertEquals("T1:Push W2:Pull F4:Legs M7:Push", p.later(monday).show(n = 8))
        // Left out: the next days stay what they were.
        assertEquals("W2:Pull F4:Legs M7:Push", p.leaveOut(monday).show(n = 8))
        // A week away.
        assertEquals("M7:Push W9:Pull", p.skip(monday, 7).show(n = 10))
        // Skipping twice in a row.
        assertEquals("F4:Push M7:Pull", p.skip(monday).skip(monday + 2).show(n = 8))
    }

    @Test fun missedDaysMoveAlongByThemselves() { val p = plan()
        // Monday came and went. On Tuesday the plan has it on Wednesday without anyone touching it.
        assertEquals("W2:Push F4:Pull M7:Legs", p.show(monday + 1, n = 7)); assertEquals(monday, p.missed(monday + 1) { false }); assertNull(p.missed(monday + 1) { it == monday }); assertNull("a skipped day is not a missed one", p.skip(monday).missed(monday + 1) { false }); assertNull("nothing is missed before the plan was made", p.missed(monday) { false })
        // Finishing it moves the turn on. The day itself is then taken.
        val f = p.finished("s1"); assertEquals("W2:Pull F4:Legs M7:Push", f.show(monday, true, 8)); assertEquals("M0:Push W2:Pull F4:Legs", f.undone("s1").show(n = 7)); assertEquals("out of turn changes nothing", p.next, p.finished("s3").next)
        // An extra day brings the rest forward. Another session now swaps places.
        assertEquals("T1:Push W2:Pull F4:Legs", p.add(monday + 1).show(monday + 1, n = 6)); assertEquals("M0:Legs W2:Pull F4:Push", p.instead(2).show(n = 7))
        // Round and round, whatever happens: three sessions always come in turn.
        val r = java.util.Random(5); var x = p; var turn = 0; for (d in monday until monday + 400) { when (r.nextInt(6)) { 0 -> x = x.skip(d); 1 -> x = x.later(d); 2 -> if (!x.trains(d)) x = x.add(d) }
            val t = x.ahead(d, false, 1).firstOrNull(); if (t != null && r.nextInt(4) > 0) { assertEquals(turn % 3, t.second); x = x.finished(x.sessions[t.second].id); turn++ } }; assertTrue(turn > 100); assertTrue("old marks are dropped", x.off.size + x.extra.size < 70)
    }

    @Test fun plansAndWorkoutsTravel() {
        val p = plan(gear = Gear.entries.toSet()).skip(monday).later(monday + 2).with(plan().sessions[1].copy("Pull | back \"day\"", listOf(Item("pullup", 4, 6), Item(Moves.own("Rope climb", 's'), 3, 20)))); val b = Routine.read(p.write())!!
        assertEquals(p.write(), b.write()); assertEquals(p.show(), b.show()); assertEquals("Rope climb", b.sessions[1].items[1].e.name); assertTrue(b.sessions[1].items[1].e.timed)
        assertNull(Routine.read("")); assertNull(Routine.read("{}")); assertNull(Routine.read("nope")); assertNull(Routine.read(null))
        // An exercise a newer version added is dropped, not a crash.
        assertEquals(1, Routine.read(p.write().replace("\"pullup\"", "\"future\""))!!.sessions[1].items.size)
        val w = Workout("s1", listOf("dbbench" to listOf(SetDone(10, 12.5f), SetDone(9, 12.5f)), "dbrow" to listOf(SetDone(10, 14f)))); assertEquals(w.write(), Workout.read(w.write())!!.write()); assertEquals(3, w.sets); assertEquals(19 * 12.5f + 280, w.volume, .01f)
        // With the activity: in the cloud, and in a backup.
        val m = Move(1, monday, "Push", 42, 250, "g1", w.write()); val c = Wire.move(monday, "g1", Wire.move(m))!!; assertEquals(m.x, c.x); assertEquals(Wire.move(m), Wire.move(c)); assertFalse(org.json.JSONObject(Wire.move(Move(1, monday, "Walk", 30, 90))).has("x"))
        val port = Port.read(Port.write(false, emptyList(), emptyMap(), emptyList(), emptyMap(), mapOf(monday to listOf(m)), Profile(), routine = p)); assertEquals(w.write(), Workout.read(port.moves[0].x)!!.write()); assertEquals(p.write(), port.routine!!.write())
    }

    @Test fun theCoachRaisesTheBarSlowly() { val i = Item("dbbench", 3, 10); fun l(vararg r: Int, kg: Float = 12f) = r.map { SetDone(it, kg) }
        assertEquals(0f, Coach.next(i, null).kg, 0f); assertEquals(14f, Coach.next(i, l(10, 10, 11)).kg, 0f); assertEquals("one set short", 12f, Coach.next(i, l(10, 10)).kg, 0f); assertEquals(12f, Coach.next(i, l(10, 9, 8)).kg, 0f); assertEquals(8f, Coach.next(i, l(10, 10, 10, kg = 7f)).kg, 0f)
        assertEquals(62.5f, Coach.next(Item("bbbench", 3, 8), l(8, 8, 8, kg = 60f)).kg, 0f); assertEquals(85f, Coach.next(Item("bbsquat", 3, 8), l(8, 8, 8, kg = 80f)).kg, 0f)
        assertEquals(13, Coach.next(Item("squat", 3, 12), l(12, 12, 14, kg = 0f)).reps); assertEquals(12, Coach.next(Item("squat", 3, 12), l(12, 10, 9, kg = 0f)).reps); assertEquals(30, Coach.next(Item("squat", 3, 12), l(30, 30, 30, kg = 0f)).reps); assertEquals(35, Coach.next(Item("plank", 2, 30), l(30, 30, kg = 0f)).reps)
        assertEquals("3 \u00d7 10 at 12 kg", Coach.short(i.e, l(10, 10, 10))); assertEquals("12, 10 s", Coach.short(Moves.of("plank")!!, l(12, 10, kg = 0f))); assertEquals("12.5", Coach.kg(12.5f)); assertEquals("60", Coach.kg(60f))
        val w = Workout("s", listOf("dbbench" to l(10, 8, kg = 14f), "squat" to l(12, kg = 0f), "plank" to l(40, kg = 0f))); val old = mapOf("dbbench" to l(10, 10), "squat" to l(15, kg = 0f))
        assertEquals(listOf("dbbench"), Coach.records(w) { old[it] ?: emptyList() }.map { it.first.id }) }

    @Test fun aWorkoutSurvivesAClosedApp() { val s = plan().sessions[0]; var l = Live.begin(s, monday, 1_000_000L); assertEquals(0, l.at); assertFalse(l.over)
        l = l.copy(sets = l.sets.mapIndexed { i, x -> if (i == 1) List(s.items[1].sets) { SetDone(8, 10f) } else x }, at = 1, last = 1_000_000L + 25 * 60_000, restTo = 5, rest = 90); val b = Live.read(l.write())!!
        assertEquals(l.write(), b.write()); assertEquals(25, b.mins(Aim.Muscle)); assertTrue(b.full(1)); assertEquals(2, b.next()); assertEquals(1, b.workout().done.size); assertNull(Live.read("{}")); assertNull(Live.read(null))
        assertEquals(0, l.copy(sets = s.items.mapIndexed { i, x -> if (i == 0) emptyList() else List(x.sets) { SetDone(5, 0f) } }, at = s.items.size - 1).next()); assertNotNull(l.item) }

    /** Version 1.5: a whole exercise ticked off at once. */
    @Test fun aForgottenWorkout() { val s = plan().sessions[0]; val t0 = 5_000_000L; val h = 3_600_000L; val min = 60_000L
        val was = Live.begin(s, monday, t0).let { l -> l.copy(sets = l.sets.mapIndexed { i, x -> if (i == 0) listOf(SetDone(9, 14f)) else x }, last = t0 + 10 * min) }; assertFalse(was.left(t0 + 2 * h)); assertTrue(was.left(t0 + 20 * h))
        val on = was.copy(last = t0 + 24 * h).after(was, monday + 1); assertEquals("the night is no training", 10, on.mins(Aim.Muscle)); assertEquals("it counts for the day they went on", monday + 1, on.day); assertFalse(on.left(t0 + 25 * h))
        val soon = was.copy(last = was.last + 5 * min).after(was, monday); assertEquals(15, soon.mins(Aim.Muscle)); assertEquals(monday, soon.day); assertEquals("another workout is left alone", t0 + 24 * h, Live.begin(s, monday, t0 + 24 * h).after(was, monday).start) }

    @Test fun tickingAnExerciseOff() { val s = plan().sessions[0]; val n = s.items.size; val t0 = 5_000_000L; var l = Live.begin(s, monday, t0); val set = SetDone(9, 14f)
        l = l.tick(0, set, t0 + 1000); assertTrue(l.full(0)); assertEquals("on to the next", 1, l.at); assertEquals("no rest in between", 0L, l.restTo); assertEquals(s.items[0].sets, l.sets[0].size); assertTrue(l.sets[0].all { it.reps == 9 && it.kg == 14f })
        // Ticking one further down leaves you where you are; a full one cannot be ticked twice.
        val far = l.tick(n - 1, set, t0); assertEquals(1, far.at); assertTrue(far.full(n - 1)); assertEquals(far.done, far.tick(n - 1, set, t0).done)
        assertEquals("taken back", 0, l.untick(0).sets[0].size); assertEquals("and open again", 0, far.untick(0).at)
        // Sets done one by one survive a tick that is taken back, also after the app was closed in between.
        var m = Live.begin(s, monday, t0); m = m.copy(sets = m.sets.mapIndexed { i, x -> if (i == 0) listOf(SetDone(10, 12f)) else x }); m = Live.read(m.tick(0, set, t0).write())!!; assertTrue(m.full(0)); m = m.untick(0); assertEquals(1, m.sets[0].size); assertEquals(12f, m.sets[0][0].kg, 0f)
        val byHand = l.copy(sets = l.sets.mapIndexed { i, x -> if (i == 0) List(s.items[0].sets) { SetDone(8, 10f) } else x }); assertEquals("only the last set goes", s.items[0].sets - 1, byHand.untick(0).sets[0].size)
        // Everything ticked within a minute after training: the plan's time counts, not the clock's.
        var a = Live.begin(s, monday, t0); for (i in s.items.indices) a = a.tick(a.at, set, t0 + 20_000); assertTrue(a.over); assertEquals(s.mins(Aim.Muscle), a.mins(Aim.Muscle)); assertEquals("a real clock wins", 40, a.copy(last = t0 + 40 * 60_000).mins(Aim.Muscle))
        assertEquals(s.sets, a.workout().sets); assertEquals(a.workout().write(), Workout.read(a.workout().write())!!.write())
    }

    /** Burned calories only raise the goal when asked for, and never when the goal has training in it already. */
    @Test fun burnedCaloriesAreAChoice() { val p = Profile(); assertFalse("off unless asked for", p.addsBurned); assertTrue(p.copy(eatBurned = true, active = cvapps.startrack.data.Active.Light).addsBurned); assertFalse(p.copy(eatBurned = true, active = cvapps.startrack.data.Active.High).addsBurned)
        assertEquals(p.copy(eatBurned = true), Port.profile(Port.profile(p.copy(eatBurned = true)))); assertEquals("a profile from an older version", false, Port.profile(Port.profile(p.copy(eatBurned = true)).also { it.remove("eat_burned") })!!.eatBurned) }
}
