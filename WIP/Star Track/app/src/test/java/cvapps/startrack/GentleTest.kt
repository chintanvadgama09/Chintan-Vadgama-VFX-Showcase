package cvapps.startrack

import cvapps.startrack.cycle.Carry
import cvapps.startrack.cycle.Gentle
import cvapps.startrack.cycle.Lesson
import cvapps.startrack.data.Active
import cvapps.startrack.data.Aim
import cvapps.startrack.data.Care
import cvapps.startrack.data.Coach
import cvapps.startrack.data.Dance
import cvapps.startrack.data.Fit
import cvapps.startrack.data.Focus
import cvapps.startrack.data.Gear
import cvapps.startrack.data.Goal
import cvapps.startrack.data.Hurt
import cvapps.startrack.data.Item
import cvapps.startrack.data.Maker
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Part
import cvapps.startrack.data.Routine
import cvapps.startrack.data.SetDone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Workouts in a pregnancy and after a birth: every plan the app can make then, and every one that has to change because of it. */
class GentleTest {
    private val monday = 20_808
    private fun fit(c: Carry?, level: Int = 2, age: Int = 29, kg: Float = 60f, cares: Map<Care, Hurt> = emptyMap(), focus: Set<Focus> = emptySet(), goal: Goal = Goal.Keep) = Fit(age, false, 162f, kg, Active.Light, goal, cares, focus, level, carry = c)
    private val weeks = listOf(1, 9, 15, 16, 24, 33, 41).map { Carry(it) }; private val after = listOf(0, 20, 42, 83).map { Carry(null, it, feeds = true) }
    private val bags = listOf(emptySet(), setOf(Gear.Bands), setOf(Gear.Dumbbells), setOf(Gear.Dumbbells, Gear.Bench, Gear.Bar), setOf(Gear.Barbell, Gear.Bench, Gear.Kettlebell), Gear.entries.toSet())
    private fun name(c: Carry) = if (c.pregnant) "week ${c.week}" else "day ${c.days}"

    @Test fun listsAreRight() { val all = Moves.all.map { it.id }.toSet(); val four = mapOf("never" to Gentle.never, "flat" to Gentle.flat, "big" to Gentle.big, "healing" to Gentle.healing)
        four.forEach { (n, s) -> assertEquals("$n names something that is not there", emptySet<String>(), s - all) }
        assertEquals("one reason each", emptySet<String>(), (Gentle.never intersect Gentle.flat) + (Gentle.never intersect Gentle.big) + (Gentle.flat intersect Gentle.big))
        // Jumps, and what the plans leave out for a high blood pressure because the breath is held or the head is down.
        val jumps = Moves.all.filter { 'j' in it.avoid }.map { it.id }.toSet(); assertTrue(jumps.size > 8); assertEquals("jumps in a pregnancy", emptySet<String>(), jumps - Gentle.never); assertEquals("jumps after a birth", emptySet<String>(), jumps - Gentle.healing)
        // Poses on the front of the body: only those on hands and knees or hands and feet stay.
        assertEquals("on the belly", emptySet<String>(), Moves.all.filter { it.mode == Mode.Yoga && it.part == Part.Prone }.map { it.id }.toSet() - Gentle.never - setOf("y.balasana", "y.puppy", "y.plank"))
        // From week 16 on nothing in Yoga is done on the back.
        assertEquals("on the back", emptySet<String>(), Moves.all.filter { it.mode == Mode.Yoga && (it.part == Part.Supine || it.part == Part.Invert) }.map { it.id }.toSet() - Gentle.never - Gentle.flat - setOf("y.balasana")) }

    @Test fun whatIsOut() { assertEquals(emptySet<String>(), Gentle.out(null)); assertEquals("", Gentle.mark(null)); assertFalse(Gentle.on(Carry(null, 84))); assertEquals(emptySet<String>(), Gentle.out(Carry(null, 84)))
        assertEquals(listOf("w1", "w1", "w2", "w2", "b0", "b0", "b1", "b1", ""), listOf(Carry(1), Carry(15), Carry(16), Carry(41), Carry(null, 0), Carry(null, 41), Carry(null, 42), Carry(null, 83), Carry(null, 84)).map(Gentle::mark))
        assertTrue(Gentle.out(Carry(15)).size < Gentle.out(Carry(16)).size); assertTrue("bridge" !in Gentle.out(Carry(15)) && "bridge" in Gentle.out(Carry(16)))
        // Every reason is a sentence, and a locked section never says what it is about.
        for (c in weeks + after) for (id in Gentle.out(c)) { val f = fit(c); val s = f.against(Moves.of(id)!!); assertNotNull("$id ${name(c)}", s); val h = Gentle.against(id, Carry(c.week, c.days, hush = true)); assertFalse(h, Regex("pregnan|birth|belly|week", RegexOption.IGNORE_CASE).containsMatchIn(h)) } }

    @Test fun waits() { for (m in Mode.entries) { assertNull(Gentle.wait(null, m)); weeks.forEach { assertNull(Gentle.wait(it, m)) }; assertEquals("$m", m != Mode.Yoga, Gentle.wait(Carry(null, 10), m) != null); assertNull(Gentle.wait(Carry(null, 42), m)) } }
    /** Other pages show these. While the section is locked they say that it is gentler, never why. */
    @Test fun locked() { val secret = Regex("pregnan|birth|baby|belly|week|pelvic|bleed|heal", RegexOption.IGNORE_CASE); for (c in weeks + after) { val shut = Carry(c.week, c.days, c.cut, c.feeds, c.twins, hush = true); for (m in Mode.entries) { val a = Gentle.wait(c, m); val b = Gentle.wait(shut, m); assertEquals(a == null, b == null); if (a != null) assertTrue(a, secret.containsMatchIn(a)); if (b != null) assertFalse(b, secret.containsMatchIn(b)) }
        assertTrue(Gentle.why(c).any { secret.containsMatchIn(it.second) }); assertTrue(Gentle.why(shut).isNotEmpty()); Gentle.why(shut).forEach { assertFalse(it.second, secret.containsMatchIn(it.first + it.second)) } } }

    @Test fun goals() { for (c in weeks + after) for (g in Goal.entries) { val f = fit(c, goal = g, kg = 80f); f.aims.forEach { (m, a) -> assertTrue("$m $a", f.suits(a)) }; for (a in Aim.entries) { val b = Gentle.aim(a); assertEquals(a.mode, b.mode); assertTrue("$a to $b", f.suits(b)) }; assertFalse(f.suits(Aim.Strong)); assertFalse(f.suits(Aim.Lean)); assertFalse(f.suits(Aim.Burn)); assertTrue(f.why(Mode.Gym).isNotEmpty()); assertNull("no heart rate to aim for", f.beats); assertTrue(f.light) }
        val free = fit(null); Aim.entries.forEach { assertTrue(free.suits(it)) } }

    private fun check(r: Routine, f: Fit, tag: String, mins: Int?, off: ArrayList<String>) { val out = Gentle.out(f.carry)
        r.sessions.forEach { s -> s.items.forEach { i -> if (i.ex in out) off += "$tag ${s.name}: ${i.ex}"; if (!f.ok(i.e)) off += "$tag ${s.name}: ${i.ex} does not suit" }
            if (s.items.size < (if (r.mode == Mode.Gym) 3 else 4)) off += "$tag ${s.name}: only ${s.items.size}"; if (s.items.map { it.ex }.let { l -> r.mode != Mode.Dance && l.size != l.toSet().size }) off += "$tag ${s.name}: something twice"
            if (r.mode == Mode.Yoga && s.items.last().e.part != Part.Rest) off += "$tag ${s.name}: ends with ${s.items.last().ex}"
            // A day for stretching is never longer than 25 minutes, for anybody.
            if (mins != null) { val m = s.mins(r.aim); val want = if (s.kind == "Mobility") minOf(25, mins) else mins; if (m < want * .72f - 1 || m > want * 1.2f + 2) off += "$tag ${s.name}: $m min, not $want" } } }

    /** Every mix of week, goal, level, length, days and equipment there is a plan for. */
    /** Afterwards the old goal is back, but never in place of one that was picked since. */
    @Test fun goalAfter() { for (a in Aim.entries) { assertEquals(a, Gentle.home(a, Gentle.aim(a))); assertEquals(a, Gentle.home(null, a)); for (b in Aim.of(a.mode).filter { it != Gentle.aim(a) }) assertEquals("$a, then $b", b, Gentle.home(a, b)) } }
    @Test fun gym() { val off = ArrayList<String>(); var n = 0
        for (c in weeks + after) for (aim in listOf(Aim.Fit, Aim.Easy, Aim.Muscle).filter { it.mode == Mode.Gym }) for (level in 1..3) for (mins in listOf(20, 30, 45, 60)) for (days in listOf(1, 0b1001, 0b0010101, 0b0110110, 0b0011111, 63, 127)) for (gear in bags) { val f = fit(c, level); val r = Maker.plan(Mode.Gym, aim, mins, days, gear, "", monday, 7L + n, f); n++
            assertEquals(Integer.bitCount(days), r.sessions.size); check(r, f, "${name(c)} $aim L$level $mins min ${Integer.bitCount(days)}d ${gear.size}g", mins, off) }
        println("GYM $n plans, ${off.size} off"); off.take(30).forEach { println("OFF $it") }; assertTrue(off.take(12).joinToString("\n"), off.isEmpty()) }

    @Test fun yoga() { val off = ArrayList<String>(); var n = 0
        for (c in weeks + after) for (aim in Aim.of(Mode.Yoga)) for (level in 1..3) for (mins in listOf(10, 20, 30, 45, 60)) for (days in listOf(1, 0b0010101, 0b0011111, 127)) for (age in listOf(22, 41)) { val f = fit(c, level, age); val r = Maker.plan(Mode.Yoga, aim, mins, days, emptySet(), "", monday, 11L + n, f); n++; check(r, f, "${name(c)} $aim L$level $mins min ${Integer.bitCount(days)}d", mins, off) }
        println("YOGA $n plans, ${off.size} off"); off.take(30).forEach { println("OFF $it") }; assertTrue(off.take(12).joinToString("\n"), off.isEmpty()) }

    @Test fun dance() { val off = ArrayList<String>(); var n = 0
        for (c in weeks + after) for (aim in Aim.of(Mode.Dance)) for (level in 1..3) for (mins in listOf(10, 20, 30, 45)) for (days in listOf(1, 0b0101010, 127)) { val f = fit(c, level); val r = Maker.plan(Mode.Dance, aim, mins, days, emptySet(), "", monday, 3L + n, f); n++; check(r, f, "${name(c)} $aim L$level $mins min ${Integer.bitCount(days)}d", mins, off) }
        println("DANCE $n plans, ${off.size} off"); off.take(30).forEach { println("OFF $it") }; assertTrue(off.take(12).joinToString("\n"), off.isEmpty()) }

    /** A plan from before, taken through a whole pregnancy and out of it again the way Train.suit does it. */
    @Test fun plansMoveAlong() { val off = ArrayList<String>(); var n = 0
        for (m in Mode.entries) for (aim in Aim.of(m)) for (level in 1..3) for (mins in listOf(20, 45)) for (gear in if (m == Mode.Gym) bags else listOf(emptySet())) { val days = 0b0101101; var p = Maker.plan(m, aim, mins, days, gear, "", monday, 5L + n, fit(null, level)); n++; val sign = p.fit
            for (c in listOf(Carry(6), Carry(16), Carry(30), Carry(null, 0), Carry(null, 42))) { val f = fit(c, level); val tag = "$m $aim L$level $mins ${gear.size}g ${name(c)}"
                p = if (!f.suits(p.aim)) Maker.plan(m, Gentle.aim(p.aim), p.mins, p.days, p.gear, p.styles, monday, 9L, f) else Maker.mend(p, f, 13L + n)
                if (Maker.wrong(p, f).isNotEmpty()) off += "$tag: ${Maker.wrong(p, f).map { it.id }}"; check(p, f, tag, if (m == Mode.Gym) null else mins, off); assertEquals(tag, 4, p.sessions.size); assertEquals(tag, days, p.days); assertEquals(tag, mins, p.mins)
                // Plans are synced. Nothing on them may say why they are gentle.
                assertEquals(tag, sign, p.fit); assertNull(tag, f.changed(p.fit, m)) } }
        println("ALONG $n plans, ${off.size} off"); off.take(30).forEach { println("OFF $it") }; assertTrue(off.take(12).joinToString("\n"), off.isEmpty()) }

    /** The lighter version of a session on a period day or a tired day, also in a pregnancy. */
    @Test fun softer() { for (c in listOf(null) + weeks + after) for (m in Mode.entries) for (aim in Aim.of(m).filter { fit(c).suits(it) }) for (gear in listOf(emptySet(), Gear.entries.toSet())) { val f = fit(c); val r = Maker.plan(m, aim, 30, 0b0010101, gear, "", monday, 21, f)
        for (s in r.sessions) { val x = Maker.softer(s, f); val tag = "${c?.let(::name)} $m $aim ${s.name}"; assertTrue("$tag ${x.items.size}", x.items.size >= 3); assertEquals(s.id, x.id); assertTrue("$tag ${x.mins(aim)} of ${s.mins(aim)}", x.mins(aim) <= s.mins(aim) + 1)
            x.items.forEach { i -> assertTrue("$tag ${i.ex}", f.ok(i.e) && 'm' !in i.e.avoid) }; if (m == Mode.Yoga) assertEquals(tag, Part.Rest, x.items.last().e.part) } } }

    @Test fun coachHolds() { val i = Item("dbsquat", 3, 10); val well = List(3) { SetDone(12, 10f) }; val up = Coach.next(i, well); val same = Coach.next(i, well, hold = true); assertTrue("$up", up.kg > 10f || up.reps > 12); assertTrue("$same", same.kg <= 10f && same.reps <= 12)
        val push = Item("inclpush", 3, 10); val more = Coach.next(push, List(3) { SetDone(15, 0f) }); val stay = Coach.next(push, List(3) { SetDone(15, 0f) }, hold = true); assertTrue("${more.reps} ${stay.reps}", stay.reps <= 15) }

    /** The four short classes: they suit whoever they are for, and take as long as they say. */
    @Test fun lessons() { val off = ArrayList<String>(); val hurts = listOf(emptyMap(), mapOf(Care.Knee to Hurt.Now), mapOf(Care.Back to Hurt.Sore), mapOf(Care.Wrist to Hurt.Now), mapOf(Care.Neck to Hurt.Sore, Care.Hip to Hurt.Sore), mapOf(Care.Pressure to Hurt.Now), mapOf(Care.Floor to Hurt.Now), mapOf(Care.Heart to Hurt.Now, Care.Dizzy to Hurt.Now))
        for (l in Lesson.entries) { l.all.forEach { assertNotNull("$l $it", Moves.of(it)) }
            for (c in when (l) { Lesson.Bump -> weeks; Lesson.After -> after; else -> listOf(null) }) for (age in listOf(15, 30, 52)) for (h in hurts) { val f = fit(c, 1, age, cares = h); val s = l.make(f); val m = s.mins(Aim.Calm); val tag = "$l ${c?.let(::name)} $age ${h.keys}"
                if (s.items.size < 5) off += "$tag: only ${s.items.size}"; if (s.items.last().e.part != Part.Rest) off += "$tag ends with ${s.items.last().ex}"; s.items.forEach { if (!f.ok(it.e)) off += "$tag: ${it.ex}" }; if (m !in 7..22) off += "$tag: $m min"
                if (age == 30 && h.isEmpty() && (c == null || c.week == 24 || c.days == 42)) println("LESSON $l $m min: ${s.items.joinToString(" ") { "${it.ex.drop(2)} ${it.reps}" }}") } }
        // Nothing that lands in the diary may say what a class was for.
        Lesson.entries.forEach { l -> assertFalse(l.diary, Regex("cramp|pregnan|birth|period|menop|baby|years", RegexOption.IGNORE_CASE).containsMatchIn(l.diary)) }
        assertTrue(off.take(12).joinToString("\n"), off.isEmpty()) }

    /** For everybody else nothing is different: no list, no mark, no word. */
    @Test fun nobodyElse() { for (male in listOf(true, false)) for (m in Mode.entries) { val f = Fit(34, male, 174f, 76f, level = 2); assertFalse(f.tender); assertFalse(f.why(m).any { it.first == "baby" }); assertNull(f.wait(m)); val g = Fit(34, male, 174f, 76f, level = 2, carry = Carry(null, 200)); assertFalse(g.tender)
        for (aim in Aim.of(m)) { val a = Maker.plan(m, aim, 40, 0b0101010, setOf(Gear.Dumbbells), "", monday, 77, f); val b = Maker.plan(m, aim, 40, 0b0101010, setOf(Gear.Dumbbells), "", monday, 77, g); assertEquals(a.write(), b.write()); if (m == Mode.Yoga) a.sessions.forEach { assertTrue(it.items.last().ex, it.items.last().ex in setOf("y.shava", "y.nidra")) } } }
        assertTrue(Dance.all.isNotEmpty()) }
}
