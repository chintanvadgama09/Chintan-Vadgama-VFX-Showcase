package cvapps.startrack

import cvapps.startrack.data.Active
import cvapps.startrack.data.Aim
import cvapps.startrack.data.Beat
import cvapps.startrack.data.Care
import cvapps.startrack.data.Dance
import cvapps.startrack.data.Fit
import cvapps.startrack.data.Flow
import cvapps.startrack.data.Focus
import cvapps.startrack.data.Gear
import cvapps.startrack.data.Goal
import cvapps.startrack.data.Hurt
import cvapps.startrack.data.Lang
import cvapps.startrack.data.Live
import cvapps.startrack.data.Maker
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Part
import cvapps.startrack.data.Rhythm
import cvapps.startrack.data.Routine
import cvapps.startrack.data.Spoken
import cvapps.startrack.data.Session
import cvapps.startrack.data.SetDone
import cvapps.startrack.data.Speak
import cvapps.startrack.data.Starter
import cvapps.startrack.data.Tune
import cvapps.startrack.data.Yoga
import cvapps.startrack.ui.Ink
import cvapps.startrack.ui.Motion
import cvapps.startrack.ui.Pen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** Version 1.6: gym, yoga and dance, each made for the body that does it. */
class ModesTest {
    private val monday = 20_808
    private fun fit(age: Int = 30, male: Boolean = true, bmi: Float = 22f, level: Int = 1, cares: Set<Care> = emptySet(), focus: Set<Focus> = emptySet(), active: Active = Active.Light, goal: Goal = Goal.Keep, how: Hurt = Hurt.Sore, told: cvapps.startrack.data.Told = cvapps.startrack.data.Told()) = Fit(age, male, 170f, bmi * 2.89f, active, goal, cares.associateWith { how }, focus, level, told)
    /** People as different as they come. */
    private val people = buildList { for (age in listOf(14, 25, 47, 62, 78)) for (bmi in listOf(17f, 22f, 28f, 36f)) for (level in 1..3) add(fit(age, age % 2 == 0, bmi, level)); for (c in Care.entries) for (level in 1..3) { add(fit(35, false, 24f, level, setOf(c))); add(fit(68, true, 31f, level, setOf(c, Care.Pressure))) }
        for (f in Focus.entries) add(fit(33, false, 23f, 2, focus = setOf(f))); add(fit(83, false, 29f, 1, Care.entries.toSet())); add(fit(40, true, 42f, 1, setOf(Care.Knee, Care.Back, Care.Wrist))) }
    private fun plan(m: Mode, f: Fit, aim: Aim = f.aims.getValue(m), mins: Int = 30, days: Int = 0b0010101, gear: Set<Gear> = emptySet(), styles: String = "WHGL", seed: Long = 3) = Maker.plan(m, aim, mins, days, gear, styles, monday, seed, f)
    private fun Session.show() = "$name (${mins(Aim.Fit)} min, $pace%): " + items.joinToString(", ") { it.e.name + " " + it.e.say(it.sets, it.reps) }

    @Test fun everyPlanSuitsItsPerson() { var n = 0; val off = ArrayList<String>(); val none = ArrayList<String>()
        for (m in Mode.entries) for (f in people) for (aim in Aim.of(m)) for (mins in listOf(10, 20, 30, 45, 60)) { if (m == Mode.Gym && mins == 10) continue; val gear = if (m == Mode.Gym && f.level == 2) setOf(Gear.Dumbbells, Gear.Bench, Gear.Barbell) else emptySet(); val p = plan(m, f, aim, mins, if (mins > 30) 0b0111011 else 0b0010101, gear, listOf("WHGL", "W", "H", "G", "LW")[n % 5]); n++
            val tag = "$m $aim $mins min age ${f.age} bmi ${f.bmi.toInt()} L${f.level} ${Care.write(f.cares)}"; assertEquals(m, p.mode); assertEquals(tag, Integer.bitCount(p.days), p.sessions.size); assertEquals(tag, p.sessions.size, p.sessions.map { it.name }.toSet().size)
            for (s in p.sessions) { if (s.items.size < 3) none += "$tag ${s.name} ${s.items.map { it.ex }}"; s.items.forEach { i -> assertTrue("$tag ${i.ex}", f.ok(i.e) && i.e.mode == m && i.e.level <= f.cap(i.e).coerceAtLeast(1)) }
                val t = s.mins(aim); val want = if (s.kind == "Mobility") minOf(25, mins) else mins; if (t > want * 1.15f + 2 || t < want * .72f - 1) off += "$tag ${s.name} $t" } }
        off.groupBy { it.substringBefore(" age") }.forEach { (k, l) -> println("OFF $k ${l.size}: ${l[0]}") }; println("MODES $n plans, ${off.size} off their length, ${none.size} too small"); assertTrue("small: " + none.take(8).joinToString("\n"), none.isEmpty()); assertTrue("length: ${off.size} " + off.take(14).joinToString("\n"), off.size < n * .002f) }

    @Test fun someExamples() { fun p(m: Mode, f: Fit, mins: Int = 30, aim: Aim = f.aims.getValue(m)) = plan(m, f, aim, mins).sessions.forEach { println("EX $m ${f.age} bmi ${f.bmi.toInt()} L${f.level} ${Care.write(f.cares)} | " + it.show()) }
        p(Mode.Yoga, fit(29, false, 21f, 1)); p(Mode.Yoga, fit(41, true, 24f, 3), 45, Aim.Power); p(Mode.Yoga, fit(72, false, 27f, 1, setOf(Care.Knee, Care.Pressure)), 20); p(Mode.Dance, fit(26, false, 22f, 2)); p(Mode.Dance, fit(58, false, 31f, 1, setOf(Care.Knee)), 20); p(Mode.Gym, fit(66, false, 27f, 1, setOf(Care.Back)))
        for (m in Mode.entries) fit(66, false, 31f, 1, setOf(Care.Knee, Care.Pressure), setOf(Focus.Belly), Active.Low).why(m).forEach { println("WHY $m ${it.second}") } }

    /** The body decides: what it cannot do is out, and more years, weight or illness never make a plan harder. */
    @Test fun bodiesChangeTheLimits() {
        assertTrue(fit(25, level = 2).jumps); assertTrue(!fit(25, bmi = 29f).jumps); assertTrue("fit and heavy may jump", fit(28, bmi = 31f, level = 3, active = Active.High).jumps); assertTrue(!fit(25, level = 3, cares = setOf(Care.Knee)).jumps); assertTrue(!fit(70, level = 3).jumps)
        assertTrue(fit(70).rest > fit(50).rest && fit(50).rest > fit(25).rest); assertTrue(fit(70).tempo < fit(30).tempo); assertTrue(fit(30, level = 3).hold > fit(30).hold); assertTrue(fit(60).warm > fit(30).warm)
        assertEquals("208 - 0.7 x 40 = 180", 110, fit(40, level = 2).beats!!.first); assertNull("no numbers with heart medicine", fit(40, cares = setOf(Care.Pressure)).beats)
        assertEquals(Aim.Muscle, fit(22, bmi = 17f).aims[Mode.Gym]); assertEquals(Aim.Lean, fit(40, bmi = 29f).aims[Mode.Gym]); assertEquals(Aim.Easy, fit(70).aims[Mode.Dance]); assertEquals(Aim.Calm, fit(focus = setOf(Focus.Calm)).aims[Mode.Yoga])
        val young = plan(Mode.Gym, fit(16, level = 2), Aim.Strong, 45, gear = setOf(Gear.Barbell, Gear.Dumbbells, Gear.Bench)); assertTrue("nobody under eighteen lifts to the limit", young.sessions.flatMap { it.items }.filter { it.e.loaded }.all { it.reps >= 8 }); assertTrue(young.sessions.flatMap { it.items }.none { 'y' in it.e.avoid } || young.fit.isNotEmpty())
        val old = plan(Mode.Gym, fit(71)); assertTrue("balance every time", old.sessions.all { s -> s.items.any { it.e.part == Part.Poise } })
        val belly = plan(Mode.Gym, fit(30, focus = setOf(Focus.Belly)), mins = 45); assertTrue(belly.sessions.all { s -> s.items.any { it.e.part == Part.Core } })
        val chair = plan(Mode.Yoga, fit(60, cares = setOf(Care.Floor))); assertTrue(chair.sessions.flatMap { it.items }.none { 'f' in it.e.avoid } && chair.sessions.all { s -> s.items.any { it.e.chair } }); assertTrue(plan(Mode.Yoga, fit(30)).sessions.flatMap { it.items }.none { it.e.chair })
        for (m in Mode.entries) { val f = fit(30); val s = f.sign(m); assertNull(f.changed(s, m)); assertNull("a kilo changes nothing", fit(30, bmi = 22.4f).changed(s, m)); assertNotNull(fit(30, bmi = 31f).changed(s, m)); assertNotNull(fit(30, cares = setOf(Care.Back)).changed(s, m)); assertNotNull(f.changed("", m)) }
    }

    @Test fun firstWeightsAreCareful() { val all = Gear.entries.toSet(); fun kg(id: String, f: Fit, g: Set<Gear> = all, a: Aim = Aim.Muscle) = Starter.kg(Moves.of(id)!!, g, f, a)
        val man = fit(30); val woman = fit(30, false)
        for (e in Moves.gym.filter { it.loaded }) for (f in people) { val x = Starter.kg(e, all, f, Aim.Strong); assertTrue("${e.id} $x", x >= 0 && x <= f.kg * 1.6f) }
        assertTrue(kg("dbpress", woman) < kg("dbpress", man)); assertTrue(kg("dbpress", fit(70)) < kg("dbpress", man)); assertTrue(kg("dbpress", fit(30, level = 3)) > kg("dbpress", man)); assertTrue("fat lifts nothing", kg("bbsquat", fit(30, bmi = 38f)) < kg("bbsquat", man) * 1.35f)
        println("START man ${listOf("dbbench", "dbpress", "goblet", "bbbench", "bbsquat", "pulldown", "dbcurl", "dblat").joinToString { "$it ${kg(it, man)}" }}"); println("START woman ${listOf("dbbench", "dbpress", "goblet", "bbbench", "bbsquat", "pulldown", "dbcurl", "dblat").joinToString { "$it ${kg(it, woman)}" }}")
        assertEquals(20f, kg("bbpress", man), 5f); assertEquals(0f, kg("pushup", man), 0f) }

    /** The steps of a session last as long as the session says, every set counts once, and a closed app goes on where it was. */
    @Test fun theGuideKeepsTime() { for (m in listOf(Mode.Yoga, Mode.Dance)) for (f in people.filterIndexed { i, _ -> i % 5 == 0 }) for (s in plan(m, f, mins = 30).sessions) { val st = Flow.steps(s, f.breath); val sum = Flow.left(st, 0); assertEquals("${s.show()}", Flow.secs(s), sum, 1f)
            val per = st.filter { it.credit }.groupBy { it.item }; s.items.forEachIndexed { i, x -> assertEquals("${x.ex} sets", x.sets, per[i]!!.size) }; st.forEach { x -> assertTrue("${x.title} ${x.secs}", x.secs in 3f..1900f); x.cues.forEach { assertTrue("${x.title} cue ${it.first} of ${x.secs}", it.first in 0f..x.secs) } }
            val mid = st.indices.first { it > st.size / 2 && st[it].credit && st[it].set == 0 }; val sk = Live.begin(s, 0, 0).let { x -> x.copy(sets = x.sets.mapIndexed { k, y -> if (k == st[mid].item) y + Flow.done(s, st[mid]) else y }) }; assertTrue("skipped ones stay skipped", Flow.resume(st, sk) > mid); var l = Live.begin(s, 0, 0); assertEquals(0, Flow.resume(st, l)); st.forEachIndexed { i, x -> if (x.credit) { l = l.copy(sets = l.sets.mapIndexed { k, y -> if (k == x.item) y + Flow.done(s, x) else y }); val r = Flow.resume(st, l); assertTrue("${x.title}: $r after $i", if (l.over) r == st.size else r > i && st.subList(i + 1, r).none { it.credit }) } }; assertTrue(l.over); assertEquals(s.sets, l.workout().sets) } }

    @Test fun songsAndSalutations() { val s = plan(Mode.Dance, fit(26, false, 22f, 2), mins = 45).sessions[0]; val songs = Dance.songs(s.items); assertEquals(Rhythm.Warm, songs.first().rhythm); assertEquals(Rhythm.Cool, songs.last().rhythm); assertTrue(songs.count { it.teaches } >= 5); songs.forEach { x -> assertTrue(x.items.count() in 1..8); assertEquals(1, x.items.map { Dance.rhythm(s.items[it].ex) }.toSet().size) }
        for (r in Rhythm.entries) assertTrue("$r", Dance.all.count { Dance.rhythm(it.id) == r && it.level == 1 } >= 3); for (f in people) for (r in Rhythm.entries) if (Dance.all.count { Dance.rhythm(it.id) == r && f.ok(it) } < 3) println("DANCE few $r for ${f.age} ${Care.write(f.cares)}")
        Yoga.FLOWS.forEach { (id, l) -> assertEquals(id, l.size, Motion.of(Moves.of(id)!!.motion)!!.poses.size) }; assertEquals(12, Yoga.FLOWS.getValue("y.surya").size); Yoga.all.filter { it.part == Part.Breath }.forEach { assertTrue(it.id, it.id in Yoga.PATTERN) }
        val x = Flow.steps(Session("a", "A", "", listOf(cvapps.startrack.data.Item("y.surya", 1, 2)))); assertEquals(listOf(1, 2), x.filter { it.kind == Flow.Kind.Go }.map { it.side }); val (p, u, n) = x[1].phase(Flow.MOVE * 5 + 1f)!!; assertEquals("Eight points", p.label); assertEquals(5, n); assertEquals(1f / Flow.MOVE, u, .01f) }

    @Test fun easierDaysAndFeedback() { for (m in Mode.entries) for (f in people.filterIndexed { i, _ -> i % 4 == 0 }) for (s in plan(m, f, mins = 30).sessions) { val e = Maker.softer(s, f); assertEquals(s.id, e.id); assertTrue("${s.show()} -> ${e.show()}", e.items.size >= 3); if (m != Mode.Gym) assertTrue("${e.items.map { it.ex }}", e.items.none { 'm' in it.e.avoid || 'j' in it.e.avoid }); assertTrue("${f.age} ${s.show()} -> ${e.show()}", Flow.secs(e) <= Flow.secs(s) * 1.1f + 60 || m == Mode.Gym)
            for (feel in -1..1) { val (n, say) = Tune.after(s, feel); assertTrue(say.length > 10); assertEquals(s.items.size, n.items.size); val a = s.mins(Aim.Fit); val b = n.mins(Aim.Fit); if (feel > 0) assertTrue("$m $a $b", if (m == Mode.Dance) n.pace > s.pace else b >= a); if (feel < 0) assertTrue("$m $a $b", if (m == Mode.Dance) n.pace < s.pace else b <= a) } } }

    /** Plans of every kind survive the trip through settings, cloud and backup, and an old plan is a gym plan. */
    @Test fun plansOfEveryModeTravel() { for (m in Mode.entries) { val p = plan(m, fit(61, false, 31f, 2)); val b = Routine.read(p.write())!!; assertEquals(p.write(), b.write()); assertEquals(m, b.mode); assertEquals(p.fit, b.fit); assertEquals(p.sessions.map { it.pace }, b.sessions.map { it.pace }); assertEquals(p.sessions.map { it.mins(p.aim) }, b.sessions.map { it.mins(b.aim) }) }
        // All three plans in one string: the followed one first, the others waiting.
        val l = Mode.entries.map { plan(it, fit()) }; val back = Routine.all(Routine.write(l[1], listOf(l[0], l[2]))); assertEquals(listOf(Mode.Yoga, Mode.Gym, Mode.Dance), back.map { it.mode }); assertEquals(l[2].write(), back[2].write()); assertEquals(l[1].write(), Routine.read(Routine.write(l[1], listOf(l[0])))!!.write()); assertTrue(Routine.all(null).isEmpty())
        val me = cvapps.startrack.data.Profile(cares = mapOf(Care.Knee to Hurt.Now, Care.Pressure to Hurt.Sore), focus = setOf(Focus.Calm), periodDays = true); assertEquals(me, cvapps.startrack.data.Port.profile(cvapps.startrack.data.Port.profile(me)))
        val b = cvapps.startrack.data.Port.read(cvapps.startrack.data.Port.write(false, emptyList(), emptyMap(), emptyList(), emptyMap(), emptyMap(), me, routine = l[0], waiting = listOf(l[2]))); assertEquals(l[0].write(), b.routine!!.write()); assertEquals(listOf(Mode.Dance), b.waiting.map { it.mode })
        val old = """{"a":"Muscle","l":2,"m":45,"d":21,"g":"DN","i":1,"o":[],"e":[],"t":20800,"s":[{"id":"s1","n":"Push","k":"Push","x":[["dbbench",3,8]]}]}"""; val r = Routine.read(old)!!; assertEquals(Mode.Gym, r.mode); assertEquals("", r.fit); assertEquals(100, r.sessions[0].slow); assertNotNull(fit().changed(r.fit, Mode.Gym)) }

    @Test fun theVoiceKnowsThreeLanguages() { assertEquals("ત્રિકોણાસન", Speak.gujarati("त्रिकोणासन")); assertEquals("સૂર્ય નમસ્કાર", Speak.gujarati("सूर्य नमस्कार")); assertEquals("ગરુડાસન", Speak.gujarati("गरुड़ासन"))
        for (e in Yoga.all + Dance.all) { val s = Spoken.of(e); assertTrue(e.id, s.hi.any { it in '\u0900'..'\u097F' }); assertTrue(e.id + s.gu, s.gu.none { it in '\u0900'..'\u097F' }); assertTrue(e.id, e.aka.isNotEmpty() && e.how.length > 40 && e.serves.all { c -> Focus.entries.any { it.code == c } }) }
        for (e in Moves.all) assertTrue(e.id, e.avoid.all { c -> c in "jovymq" || Care.entries.any { it.code == c } }); assertEquals("each pose has its own name", Yoga.all.size + Dance.all.size, (Yoga.all + Dance.all).map { it.hi }.toSet().size)
        for (l in Lang.entries) for (w in Speak.NIDRA) assertTrue(w.of(l).length > 10); println("VOICE ${Speak.set(cvapps.startrack.data.Item("dbrow", 3, 10), 0, 12.5f, 10).let { "${it.en} | ${it.hi} | ${it.gu}" }}") }

    /** Every rhythm fills its loop, lands on the beat, is loud enough for the small speaker of a phone, and two pieces next to each other join without a crack. */
    @Test fun theBeatIsOnTheBeat() { val rate = Beat.RATE
        for (r in Rhythm.entries) { val t = Beat.of(r); assertEquals(32.0, t.loop, 0.0); assertTrue("$r", t.hits.all { it.at in 0.0..<32.0 }); for (bar in 0 until 8) assertTrue("$r starts every bar", t.hits.any { it.at == bar * 4.0 })
            val bpm = r.bpm.toFloat(); val n = (Beat.per(bpm) * 32).toInt(); val a = FloatArray(n); Beat.mix(t, bpm, 0, 0, a, n, 1f); assertTrue(a.none { it.isNaN() }); val rms = kotlin.math.sqrt(a.sumOf { (it * it).toDouble() } / n); val top = a.maxOf { kotlin.math.abs(it) }
            // What a phone can play: everything above about 250 Hz.
            var low = 0f; var high = 0.0; for (x in a) { low += (x - low) * .048f; high += ((x - low) * (x - low)).toDouble() }; val heard = kotlin.math.sqrt(high / n) / rms
            println("SOUND $r rms ${"%.2f".format(rms)} top ${"%.2f".format(top)} heard ${"%.2f".format(heard)}"); assertTrue("$r $rms", rms in .06..1.2); assertTrue("$r top $top", top < 5f); assertTrue("$r on a phone $heard", heard > .3)
            // The same in small pieces, from the middle and through the end of the loop.
            val from = n - 5000L; val whole = FloatArray(9 * 1024); Beat.mix(t, bpm, from, 0, whole, whole.size, 1f); for (k in 0 until 9) { val b = FloatArray(1024); Beat.mix(t, bpm, from + k * 1024, 0, b, 1024, 1f); for (i in b.indices) assertEquals(whole[k * 1024 + i], b[i], 1e-5f) } }
        val c = FloatArray(rate * 4); Beat.mix(Beat.of(Rhythm.Bolly), 120f, -2L * rate, -2L * rate, c, c.size, 1f); for (b in 0 until 4) assertTrue("four clicks before the first beat", (b * rate / 2 until b * rate / 2 + 300).any { kotlin.math.abs(c[it]) > .2f }); assertTrue(c.slice(rate / 4 until rate / 2 - 10).all { kotlin.math.abs(it) < .05f })
        for (x in Beat.Chime.entries) { val s = x.sound; assertTrue("$x", s.size > 1000 && s.none { it.isNaN() } && s.maxOf { kotlin.math.abs(it) } > .5f && kotlin.math.abs(s.last()) < .05f) } }

    // ── every pose on one sheet, to look at ──
    private class Svg : Pen { val o = StringBuilder(); private fun f(x: Float) = "%.1f".format(Locale.ENGLISH, x); private fun c(i: Ink) = when (i) { Ink.Near -> "#141810"; Ink.Far -> "#a5ac9c"; Ink.Prop -> "#4b6b00"; Ink.Room -> "#d6dacc" }; private fun pts(p: FloatArray) = p.toList().chunked(2).joinToString(" ") { "${f(it[0])},${f(it[1])}" }
        override fun line(p: FloatArray, ink: Ink, w: Float) { o.append("<polyline points='${pts(p)}' fill='none' stroke='${c(ink)}' stroke-width='${f(w)}' stroke-linecap='round' stroke-linejoin='round'/>") }
        override fun shape(p: FloatArray, ink: Ink, w: Float) { o.append("<polygon points='${pts(p)}' fill='${c(ink)}' stroke='${c(ink)}' stroke-width='${f(w)}' stroke-linejoin='round'/>") }
        override fun dot(x: Float, y: Float, r: Float, ink: Ink) { o.append("<circle cx='${f(x)}' cy='${f(y)}' r='${f(r)}' fill='${c(ink)}'/>") }
        override fun ring(x: Float, y: Float, r: Float, ink: Ink, w: Float) { o.append("<circle cx='${f(x)}' cy='${f(y)}' r='${f(r)}' fill='none' stroke='${c(ink)}' stroke-width='${f(w)}'/>") }
        override fun box(l: Float, t: Float, r: Float, b: Float, ink: Ink, round: Float) { o.append("<rect x='${f(l)}' y='${f(t)}' width='${f(r - l)}' height='${f(b - t)}' rx='${f(round)}' fill='${c(ink)}'/>") } }
    @Test fun aSheetOfFigures() { val dir = File(System.getProperty("user.home"), ".startrack-build/figures").apply { mkdirs() }; val gym = Moves.gym.map { it.motion }.toSet(); val cols = 14
        for ((name, ids) in listOf("gym" to Motion.ids.filter { it in gym }, "yoga" to Motion.ids.filter { it !in gym && !it.startsWith("d.") }, "dance" to Motion.ids.filter { it.startsWith("d.") })) {
            val cells = ids.flatMap { id -> val m = Motion.of(id)!!; val n = if (m.dance) minOf(m.poses.size, 6) else m.poses.size; (0 until n).map { k -> val s = Svg(); m.draw(s, if (m.dance) k / m.poses.size.toFloat() else k / (m.poses.size - 1f)); "$id ${k + 1}" to s.o.toString() } }
            cells.chunked(cols * 7).forEachIndexed { page, l -> File(dir, "$name${page + 1}.html").writeText("<body style='margin:0;background:#fafaf7'><svg xmlns='http://www.w3.org/2000/svg' width='${cols * 112}' height='${(l.size + cols - 1) / cols * 124}'>" + l.withIndex().joinToString("") { (i, c) -> "<g transform='translate(${i % cols * 112 + 6},${i / cols * 124 + 20})'><text x='0' y='-7' font-family='Arial' font-size='11' fill='#7838c8'>${c.first}</text>${c.second}</g>" } + "</svg>") }; println("SHEET $name ${cells.size} poses") }
        for (id in Motion.ids) { val m = Motion.of(id)!!; for (k in 0..40) { val v = m.at(k / 40f); assertTrue("$id has no gaps", v.none { it.isNaN() || it.isInfinite() }) }; if (m.dance) assertTrue("$id goes round evenly", m.round in 1f..32f && 32f % m.round == 0f) } }
}
