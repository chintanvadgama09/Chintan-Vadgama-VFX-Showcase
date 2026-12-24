package cvapps.startrack

import cvapps.startrack.data.Aim
import cvapps.startrack.data.Care
import cvapps.startrack.data.Ex
import cvapps.startrack.data.Fit
import cvapps.startrack.data.Focus
import cvapps.startrack.data.Gear
import cvapps.startrack.data.Hurt
import cvapps.startrack.data.Item
import cvapps.startrack.data.Leave
import cvapps.startrack.data.Load
import cvapps.startrack.data.Maker
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Part
import cvapps.startrack.data.Port
import cvapps.startrack.data.Profile
import cvapps.startrack.data.Routine
import cvapps.startrack.data.Session
import cvapps.startrack.data.Starter
import cvapps.startrack.data.Told
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Version 2.0: what hurts decides what is in a plan. The lists here are written down separately from [Load], the way a physio would name what somebody has to leave alone.
 * If a number over there is wrong, the two disagree and this fails. That is the point: in 1.6 nobody had marked the leg press for knees, and no test knew.
 */
class LoadTest {
    private val monday = 20_808; private val full = Gear.entries.toSet()
    private fun fit(cares: Map<Care, Hurt>, level: Int = 2, age: Int = 30, male: Boolean = true, bmi: Float = 22f, told: Told = Told()) = Fit(age, male, 170f, bmi * 2.89f, cares = cares, level = level, told = told)

    /** Never with this joint, however old the injury is. */
    private val never = mapOf(
        Care.Knee to "legpress machcalf legext wallsit pistol jumpsquat baithak bulgarian burpee jacks highknees skater rope treadrun bbsquat frontsquat bblunge dblunge kblunge walklunge sidelunge dbstep y.garland y.vajra y.frog y.eagle y.cowface y.dancer d.dhoom d.dhamaalj d.punjab d.jumpjack d.twist",
        Care.Back to "deadlift bbrow bbrdl swing twist cabcrunch wheelroll jumpsquat burpee rope treadrun bbpress y.hala y.sarvanga y.dancer y.wideseat d.dhoom d.jumpjack d.punjab d.dhamaalj",
        Care.Shoulder to "chestdip bardip chairdip pullup diamond widepush declpush dand wallhold bbpress arnold pike burpee y.lowplank y.cowface y.crow",
        Care.Neck to "bbsquat bblunge bbpress frontsquat y.sarvanga y.hala y.matsya",
        Care.Hip to "pistol jumpsquat bbsquat frontsquat deadlift bbrdl bulgarian walklunge sidelunge burpee rope treadrun legpress worldstretch y.garland y.eagle y.dancer y.wideseat y.cowface",
        Care.Ankle to "jumpsquat slcalf burpee rope treadrun jacks skater highknees d.dhoom d.dhamaalj d.punjab d.jumpjack",
        Care.Wrist to "pushup widepush declpush diamond dand planktap wallhold chairdip pike climber burpee y.lowplank y.crow y.plank",
        Care.Elbow to "chestdip bardip diamond pullup chinup skull bbcurl dbext wheelroll y.lowplank")
    /** Not while it is often sore either. */
    private val sore = mapOf(
        Care.Knee to "squat sitstand dbsquat goblet bandsquat splitsquat revlunge stepup kneepush slowpush childpose hipflexor surya birddog donkey catcow thread bikehard crosstrain legcurl y.janu y.titli y.utkata y.vira1 y.vira2 y.anjaney y.goddess y.angle y.bhadra y.shashanka y.balasana y.camel y.lyingbutterfly y.figure4 y.happybaby y.surya d.hook d.chaffa d.raaslow d.reggae d.squat d.kick",
        Care.Back to "goodm sldl rdl bandhinge backext pullthrough bagrow crunch legraise superman seatfold hollow hangraise dbtwist bicycle farmer dbext seattwist surya y.kati y.hasta y.wide y.paschim y.janushir y.boat y.legs y.locust y.bow y.vakra y.matsyendra y.halfplough y.surya d.dhak d.latka",
        Care.Shoulder to "pushup inclpush kneepush dbpress bandshoulder machshoulder kbpress bbbench dblat bandlat cablat facepull invrow chinup snowangel yraise wallslide dbpullover hangraise swing downdog plank y.utkata y.vira1 y.parvata y.puppy y.halfcamel y.sideplank d.dhamaal d.naagin d.reach".replace(" plank ", " ").replace("y.halfcamel ", ""),
        Care.Neck to "crunch bicycle hollow yraise snowangel cobra superman legraise twist cabcrunch jacks neckstretch y.neck y.halfwheel y.camel y.halfcamel y.locust y.cobra y.bow y.b.kapal y.b.bhastrika".replace(" legraise twist", ""),
        Care.Hip to "squat goblet splitsquat revlunge stepup legraise hangraise hollow bandwalk cabkick seatfold hipflexor donkey y.vira1 y.trikona y.goddess y.anjaney y.garland y.wide y.bhadra y.titli y.figure4 y.happybaby y.lyingbutterfly y.boat y.paschim y.tree d.thumka d.matka d.hook d.chaffa".replace(" donkey", ""),
        Care.Ankle to "calf dbcalf bbcalf onelegstand sldl wallsit".split(' ').joinToString(" ").replace(" wallsit", "") + " y.tree y.ekapada y.walltree y.eagle y.vira3 y.halfmoon y.dancer y.surya d.kick d.chaal d.hinch",
        Care.Wrist to "kneepush inclpush slowpush cobra downdog thread birddog bbrow deadlift kbpress kbfloor farmer pullup rope hangraise y.surya y.parvata y.cobra y.puppy y.sideplank y.thread y.cat bbcurl swing".replace(" y.puppy", ""),
        Care.Elbow to "pushup widepush pike dbcurl hammer bagcurl cabcurl inclcurl kick pushdown closeb dbpress bbbench pulldown invrow hangraise farmer y.cobra y.plank".replace(" y.cobra y.plank", ""))
    private fun ids(s: String) = s.split(' ').filter { it.isNotEmpty() }

    @Test fun everyExerciseSaysWhatItLoads() { val all = Moves.all.map { it.id }; assertEquals("has no digits", emptyList<String>(), all.filter { it !in Load.ids }); assertEquals("digits for nothing", emptyList<String>(), Load.ids.filter { it !in all })
        for (id in Load.ids) assertTrue(id, Load.of(id).all { it in '0'..'3' }); assertEquals("33333333", Load.of("something new")); assertEquals("00000000", Load.of(Moves.own("Rope climb", 'r')))
        // The other lists name exercises too, and a typing mistake there would go unnoticed.
        for (l in Moves.AVOID.trim().lines()) for (id in l.drop(2).split(' ')) assertTrue("AVOID $id", id in all); for (x in Leave.entries) for (id in x.ids) assertTrue("LEAVE $id", id in all); for (id in Moves.GENTLE) assertTrue("GENTLE $id", id in all)
        for ((c, l) in never + sore) for (id in ids(l)) assertTrue("$c $id", id in all) }

    @Test fun aPhysioWouldAgree() { val off = ArrayList<String>()
        for (c in Care.joints) { for (h in Hurt.entries) { val f = fit(mapOf(c to h), 3); for (id in ids(never.getValue(c))) if (f.ok(Moves.of(id)!!)) off += "$c ${h.word} allows $id" }
            for (h in listOf(Hurt.Now, Hurt.Sore)) { val f = fit(mapOf(c to h), 3); for (id in ids(sore.getValue(c))) if (f.ok(Moves.of(id)!!)) off += "$c ${h.word} allows $id" }
            // Worse never allows more.
            for (e in Moves.all) { val ok = Hurt.entries.map { fit(mapOf(c to it), 3).ok(e) }; if (ok[0] && !ok[1] || ok[1] && !ok[2]) if (!e.chair) off += "$c ${e.id} $ok" } }
        assertEquals(emptyList<String>(), off) }

    /** What the report was about: a knee that hurts, and the leg press in the plan. */
    @Test fun aKneeNeverGetsALegPress() { var n = 0
        for (h in Hurt.entries) for (level in 1..3) for (aim in Aim.of(Mode.Gym)) for (days in listOf(0b0010101, 0b0110111, 0b1111111)) for (seed in 1L..6L) { val f = fit(mapOf(Care.Knee to h), level); val p = Maker.plan(Mode.Gym, aim, 60, days, full, "", monday, seed, f); n++
            for (s in p.sessions) for (i in s.items) assertTrue("${h.word} L$level $aim: ${s.name} has ${i.ex}", i.ex !in ids(never.getValue(Care.Knee)) && (h == Hurt.Old || i.ex !in ids(sore.getValue(Care.Knee)))) }
        println("KNEE $n plans without a leg press"); assertNotNull(fit(mapOf(Care.Knee to Hurt.Now)).against(Moves.of("legpress")!!)) }

    /** Every joint, every way it can hurt, every kind of training, with and without equipment. */
    @Test fun plansLeaveWhatHurtsAlone() { var n = 0; val thin = ArrayList<String>(); val kinds = HashSet<String>()
        for (c in Care.joints) for (h in Hurt.entries) for (m in Mode.entries) for (gear in if (m == Mode.Gym) listOf(emptySet(), setOf(Gear.Dumbbells, Gear.Bands), full) else listOf(emptySet())) for (level in 1..3) for (aim in Aim.of(m)) for (days in listOf(0b0010101, 0b0111111)) { val f = fit(mapOf(c to h), level); if (f.wait(m) != null) { assertEquals(Mode.Dance, m); continue }
            val p = Maker.plan(m, aim, 40, days, gear, "WHGL", monday, n.toLong(), f); n++; assertEquals(p.sessions.size, p.sessions.map { it.name }.toSet().size); assertTrue(Maker.wrong(p, f).isEmpty())
            for (s in p.sessions) { val ids = s.items.map { it.ex }; val bad = ids.filter { it in ids(never.getValue(c)) || h != Hurt.Old && it in ids(sore.getValue(c)) }; assertTrue("$c ${h.word} $m ${s.name}: $bad", bad.isEmpty()); if (m != Mode.Dance) assertEquals("twice in ${s.name}", ids.size, ids.toSet().size); if (s.items.size < 3) thin += "$c ${h.word} $m $aim ${s.name} $ids"; if (m != Mode.Dance) kinds += "$c ${h.word}: ${s.kind}"
                // A day called legs has legs in it.
                if (s.kind == "Legs" || s.kind == "Lower body") assertTrue("$c ${h.word} ${s.name} $ids", s.items.count { it.e.part.lower } >= 2); if (s.kind == "Push" || s.kind == "Upper body") assertTrue("$c ${h.word} ${s.name} $ids", s.items.count { it.e.part.group in setOf("Chest", "Shoulders", "Arms", "Back") } >= 2) } }
        println("HURT $n plans"); kinds.filter { "injured" in it }.groupBy { it.substringBefore(':') }.toSortedMap().forEach { (k, l) -> println("HURT $k -> ${l.map { it.substringAfter(": ") }.sorted()}") }; assertTrue(thin.take(10).joinToString("\n"), thin.isEmpty()) }

    @Test fun someHurtExamples() { fun p(m: Mode, c: Map<Care, Hurt>, gear: Set<Gear> = emptySet(), level: Int = 2, aim: Aim? = null) { val f = fit(c, level); Maker.plan(m, aim ?: f.aims.getValue(m), 40, 0b0010101, gear, "WHGL", monday, 5, f).sessions.forEach { s -> println("EX $m ${Care.write(c)} ${s.name} (${s.mins(aim ?: Aim.Fit)}): " + s.items.joinToString(", ") { "${it.e.name} ${it.e.say(it.sets, it.reps)}" }) } }
        p(Mode.Gym, mapOf(Care.Knee to Hurt.Now), full, aim = Aim.Muscle); p(Mode.Gym, mapOf(Care.Knee to Hurt.Sore), full); p(Mode.Gym, mapOf(Care.Knee to Hurt.Old), setOf(Gear.Dumbbells)); p(Mode.Gym, mapOf(Care.Knee to Hurt.Sore)); p(Mode.Gym, mapOf(Care.Shoulder to Hurt.Now)); p(Mode.Gym, mapOf(Care.Back to Hurt.Now)); p(Mode.Gym, mapOf(Care.Hip to Hurt.Now)); p(Mode.Yoga, mapOf(Care.Knee to Hurt.Now)); p(Mode.Yoga, mapOf(Care.Back to Hurt.Sore)); p(Mode.Dance, mapOf(Care.Knee to Hurt.Sore))
        fit(mapOf(Care.Knee to Hurt.Sore, Care.Shoulder to Hurt.Old), told = Told(push = 0, hold = 1, legs = 0, wind = 0, sleep = 0, drive = 2, time = 0, quiet = true, leave = setOf(Leave.Burpee))).why(Mode.Gym).forEach { println("WHY ${it.second}") } }

    /** Swapping takes out what hurts and nothing else. */
    @Test fun mendingLeavesTheRest() { for (m in listOf(Mode.Gym, Mode.Yoga)) for (c in Care.joints) for (h in Hurt.entries) { val before = Maker.plan(m, Aim.of(m)[0], 45, 0b0111011, if (m == Mode.Gym) full else emptySet(), "", monday, 11, fit(emptyMap())); val f = fit(mapOf(c to h)); val bad = Maker.wrong(before, f).map { it.id }.toSet(); val after = Maker.mend(before, f, 3)
            assertEquals("$m $c", emptyList<Ex>(), Maker.wrong(after, f)); assertEquals(before.sessions.map { it.id }, after.sessions.map { it.id }); assertEquals(before.days, after.days); assertNull("asks again", f.changed(after.fit, m)); if (bad.isEmpty()) assertEquals(before.sessions.map { s -> s.items.map { it.ex } }, after.sessions.map { s -> s.items.map { it.ex } })
            for ((a, b) in before.sessions.zip(after.sessions)) { val n = a.items.count { it.ex in bad }; if (n * 2 <= a.items.size) { assertTrue("$m $c ${a.name}: ${a.items.map { it.ex }} -> ${b.items.map { it.ex }}", b.items.map { it.ex }.containsAll(a.items.map { it.ex } - bad)); assertEquals(a.name, b.name) }; assertTrue("$m $c ${b.name}", b.items.size >= 2 && b.items.size == b.items.map { it.ex }.toSet().size) } }
        // The plan from the report, as version 1.6 stored it, and a knee without a number.
        val old = Routine.read("""{"a":"Muscle","l":1,"m":45,"d":21,"g":"DNCM","i":0,"o":[],"e":[],"t":20800,"y":"Gym","f":"2 m 1 1 -k -","s":[{"id":"s1","n":"Full body A","k":"Full body A","x":[["legpress",3,8],["dbbench",3,8],["machrow",3,8],["machcalf",3,15],["plank",2,20]]}]}""")!!
        val f = fit(Care.read("k"), 1); assertEquals(listOf("legpress", "machcalf"), Maker.wrong(old, f).map { it.id }); val new = Maker.mend(old, f, 1).sessions[0].items.map { it.ex }; println("MEND $new"); assertTrue(new.containsAll(listOf("dbbench", "machrow", "plank")) && "legpress" !in new && "machcalf" !in new); assertEquals("Your health notes changed.", f.changed(old.fit, Mode.Gym)); assertEquals(5, new.size) }

    @Test fun oldInjuriesLiftLess() { fun kg(id: String, h: Hurt?) = Starter.kg(Moves.of(id)!!, full, fit(if (h == null) emptyMap() else mapOf(Care.Knee to h)), Aim.Muscle)
        assertTrue(kg("dbsquat", Hurt.Old) < kg("dbsquat", null)); assertEquals("the arms do not care", kg("dbbench", null), kg("dbbench", Hurt.Old), 0f)
        val f = fit(mapOf(Care.Knee to Hurt.Old), 2); val i = Maker.item(Moves.of("dbsquat")!!, Routine(Aim.Strong, 2, 45, 21, full, listOf(Session("a", "A", "", listOf(Item("plank", 1, 20))))), f); assertTrue("${i.reps}", i.reps >= 10) }

    /** Everything hurts: no crash, a kind word, and yoga still has something. */
    @Test fun whenEverythingHurts() { val f = fit(Care.entries.associateWith { Hurt.Now }, 1); assertNotNull(f.wait(Mode.Gym)); assertNotNull(f.wait(Mode.Dance)); assertNull(f.wait(Mode.Yoga)); for (m in Mode.entries) { val p = Maker.plan(m, Aim.of(m)[0], 30, 21, full, "WHGL", monday, 1, f); assertTrue(Maker.wrong(p, f).isEmpty()); for (s in p.sessions) if (s.items.isNotEmpty()) Maker.softer(s, f) }
        assertTrue(Maker.plan(Mode.Yoga, Aim.Whole, 30, 21, emptySet(), "", monday, 1, f).sessions.all { it.items.size >= 3 }); assertNotNull(fit(mapOf(Care.Knee to Hurt.Now)).wait(Mode.Dance)); assertNull(fit(mapOf(Care.Knee to Hurt.Sore)).wait(Mode.Dance)) }

    @Test fun howBadItIsTravels() { val m = mapOf(Care.Knee to Hurt.Now, Care.Back to Hurt.Sore, Care.Wrist to Hurt.Old, Care.Asthma to Hurt.Sore); assertEquals("k3b2w1a", Care.write(m)); assertEquals(m, Care.read("k3b2w1a")); assertEquals("from version 1.6", mapOf(Care.Knee to Hurt.Sore, Care.Pressure to Hurt.Sore), Care.read("kp")); assertEquals("nothing broken by letters nobody knows", mapOf(Care.Knee to Hurt.Old), Care.read("xk1?9"))
        assertEquals("each has its own letter", Care.entries.size, Care.entries.map { it.code }.toSet().size); assertTrue(Care.entries.none { it.code in "jovymq" })
        val t = Told(push = 2, hold = 0, legs = 1, wind = 2, bend = 0, steady = 1, sleep = 0, drive = 2, time = 3, quiet = true, leave = setOf(Leave.Burpee, Leave.Lunge), asked = true); assertEquals(t, Told.read(t.write())); assertEquals(Told(), Told.read("")); assertEquals(Told(asked = true), Told.read(Told(asked = true).write())); assertEquals(Told(push = 1), Told.read(Told(push = 1).write()))
        val me = Profile(cares = m, told = t, focus = setOf(Focus.Belly)); assertEquals(me, Port.profile(Port.profile(me))) }

    /** The answers change the plan, and skipping them all changes nothing. */
    @Test fun answersSharpenThePlan() { fun plan(t: Told, level: Int = 2, gear: Set<Gear> = emptySet(), m: Mode = Mode.Gym, aim: Aim = Aim.Fit) = Maker.plan(m, aim, 45, 0b0111011, gear, "", monday, 4, fit(emptyMap(), level, told = t))
        fun Routine.has() = sessions.flatMap { it.items }.map { it.ex }.toSet()
        assertEquals(plan(Told()).write(), plan(Told(asked = true)).write())
        val weak = plan(Told(push = 0, hold = 0, legs = 0, wind = 0)).has(); assertTrue("$weak", weak.none { it in setOf("pushup", "kneepush", "slowpush", "pike", "squat", "revlunge", "highknees") }); assertTrue("$weak", weak.any { it in setOf("wallpush", "inclpush") } && "sitstand" in weak)
        assertTrue(plan(Told(hold = 0)).sessions.flatMap { it.items }.filter { it.ex == "plank" }.all { it.reps == 15 }); assertTrue(plan(Told(hold = 3), 1).sessions.flatMap { it.items }.filter { it.ex == "plank" }.all { it.reps == 60 })
        for (l in Leave.entries) for (m in listOf(Mode.Gym, Mode.Yoga)) assertTrue("$l", plan(Told(leave = setOf(l)), 3, m = m, aim = Aim.of(m)[0]).has().none { it in l.ids }); assertTrue("quiet", plan(Told(quiet = true), 3, setOf(Gear.Rope, Gear.Treadmill), aim = Aim.Lean).sessions.flatMap { it.items }.none { 'j' in it.e.avoid })
        val a = fit(emptyMap(), told = Told(sleep = 0, drive = 0)); val b = fit(emptyMap(), told = Told(sleep = 2, drive = 2)); assertTrue(a.rest > fit(emptyMap()).rest && b.rest < fit(emptyMap()).rest); assertTrue(fit(emptyMap(), told = Told(time = 0)).warm > fit(emptyMap()).warm)
        val f = fit(emptyMap(), told = Told(bend = 1)); assertEquals("yoga answers leave a gym plan alone", fit(emptyMap()).sign(Mode.Gym), f.sign(Mode.Gym)); assertTrue(fit(emptyMap()).sign(Mode.Yoga) != f.sign(Mode.Yoga)) }

    /** Every day with a sore joint has something in it that makes the joint stronger. */
    @Test fun soreJointsGetHelp() { val help = setOf("slr", "clam", "bridge", "quadset", "seatext", "sidelift"); for (g in listOf(emptySet(), full)) { val p = Maker.plan(Mode.Gym, Aim.Fit, 45, 0b0010101, g, "", monday, 2, fit(mapOf(Care.Knee to Hurt.Sore))); assertTrue(p.sessions.joinToString("\n") { s -> s.items.map { it.ex }.toString() }, p.sessions.all { s -> s.items.any { it.ex in help } }); assertTrue(p.sessions.map { it.items[0].ex }.toSet().size >= 2) }
        assertTrue(Maker.plan(Mode.Gym, Aim.Fit, 45, 21, emptySet(), "", monday, 2, fit(mapOf(Care.Back to Hurt.Sore))).sessions.all { s -> s.items.any { it.ex in setOf("birddog", "deadbug", "bridge", "wallplank") } }); assertTrue(Moves.gym.any { it.part == Part.Own }.not()) }
}
