package cvapps.startrack

import cvapps.startrack.cycle.*
import cvapps.startrack.data.Mode
import cvapps.startrack.data.date
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** How the Cycle section keeps its data: editing periods, two phones, the backup file, the lock on the cloud copy, and when reminders come. */
class HerTest {
    private val day0 = LocalDate.of(2026, 11, 30).toEpochDay().toInt()

    // ── periods ──
    @Test fun begin() { val l = listOf(Period(100, 104), Period(128, 132)); assertEquals(l + Period(156), Period.begin(l, 156)); assertEquals("moved forward", listOf(Period(100, 104), Period(126, 132)), Period.begin(l, 126)); assertEquals("goes on again", listOf(Period(100, 104), Period(128)), Period.begin(l, 133)); assertEquals(listOf(Period(5)), Period.begin(emptyList(), 5)); assertEquals("in between", listOf(Period(90), Period(100, 104)), Period.begin(listOf(Period(100, 104)), 90)) }
    @Test fun finish() { val l = listOf(Period(100, 104), Period(128)); assertEquals(listOf(Period(100, 104), Period(128, 133)), Period.finish(l, 133)); assertEquals("shorter again", listOf(Period(100, 104), Period(128, 130)), Period.finish(Period.finish(l, 133), 130)); assertEquals("too long ago", l, Period.finish(l, 170)); assertEquals(emptyList<Period>(), Period.finish(emptyList(), 5)); assertEquals("same day", listOf(Period(128, 128)), Period.finish(listOf(Period(128)), 128)) }
    @Test fun flow() { val l = listOf(Period(100, 104)); assertEquals(l, Period.flow(l, 103, 140)); assertEquals("a day later", listOf(Period(100, 105)), Period.flow(l, 105, 140)); assertEquals("one dry day", listOf(Period(100, 106)), Period.flow(l, 106, 140)); assertEquals("a new one today", l + Period(128), Period.flow(l, 128, 128)); assertEquals("a new one long ago", l + Period(128, 128), Period.flow(l, 128, 140)); assertEquals("the day before", listOf(Period(98, 104)), Period.flow(l, 98, 140)); val open = listOf(Period(128)); assertEquals(open, Period.flow(open, 135, 135)) }

    // ── two phones ──
    private fun row(k: String, v: String, at: Long) = Row(k, v, at)
    @Test fun merge() { val a = row("d100", """{"m":3}""", 10); val b = row("d100", """{"m":4}""", 20)
        assertEquals("the newer day counts", b, Row.merge(a, b, false, 99)); assertNull(Row.merge(b, a, false, 99)); assertEquals(a, Row.merge(null, a, false, 99)); assertNull("deleted there, never here", Row.merge(null, row("d100", "", 5), false, 99)); assertEquals("deleted later", "", Row.merge(a, row("d100", "", 30), false, 99)!!.v); assertNull("written again after it was deleted there", Row.merge(b, row("d100", "", 15), false, 99)); assertEquals("written there after it was deleted here", b, Row.merge(row("d100", "", 15), b, false, 99)); assertNull(Row.merge(row("d100", "", 25), b, false, 99))
        val p = row("periods", Period.write(listOf(Period(100, 104), Period(128))), 50); val q = row("periods", Period.write(listOf(Period(72, 76), Period(100, 105))), 80); val m = Row.merge(p, q, true, 60)!!; assertEquals(listOf(Period(72, 76), Period(100, 105), Period(128)), Period.read(m.v)); assertTrue("newer than both", m.at > 80); assertEquals("afterwards the newer one", q, Row.merge(p, q, false, 60))
        // The same on both phones after they met, whichever goes first.
        val n = Row.merge(q, p, true, 60)!!; assertEquals(m.v, n.v)
        val v = { l: List<Visit>, at: Long -> row("visits", Visit.write(l), at) }; val x = Visit("a", 5, 600, "Scan"); val y = Visit("b", 6, 600, "Doctor"); assertEquals(setOf("a", "b"), Visit.read(Row.merge(v(listOf(x), 1), v(listOf(y), 2), true, 9)!!.v).map { it.id }.toSet()); assertEquals("New", Visit.read(Row.merge(v(listOf(x), 1), v(listOf(x.copy(title = "New")), 2), true, 9)!!.v).single().title)
        assertEquals(setOf("pa", "sl"), Row.read(Row.merge(row("bag", Row.write(listOf("pa")), 1), row("bag", Row.write(listOf("sl")), 2), true, 9)!!.v)); val same = Bump(500, From.Scan); assertEquals(1, Bump.list(Row.merge(row("bumps", Bump.write(listOf(same)), 1), row("bumps", Bump.write(listOf(same.copy(due = 503))), 2), true, 9)!!.v).size) }

    /** Two phones that both change things for a while, offline and online, end up with the same. */
    @Test fun phones() { val r = java.util.Random(5); repeat(300) { val a = HashMap<String, Row>(); val b = HashMap<String, Row>(); var t = 100L; repeat(40) { val on = if (r.nextBoolean()) a else b; val k = "d${r.nextInt(6)}"; t++; val v = if (r.nextInt(5) == 0) "" else """{"m":${1 + r.nextInt(5)}}"""; on[k] = Row(k, v, maxOf(t, (on[k]?.at ?: 0) + 1)); if (r.nextInt(6) == 0) { a.values.toList().forEach { x -> Row.merge(b[x.k], x, false, t)?.let { b[x.k] = it } }; b.values.toList().forEach { x -> Row.merge(a[x.k], x, false, t)?.let { a[x.k] = it } } } }
        a.values.toList().forEach { x -> Row.merge(b[x.k], x, false, t)?.let { b[x.k] = it } }; b.values.toList().forEach { x -> Row.merge(a[x.k], x, false, t)?.let { a[x.k] = it } }; for (k in a.keys + b.keys) assertEquals(k, a[k]?.v ?: "", b[k]?.v ?: "") } }

    /** The same with the account between them. A phone that was offline writes its older entries over newer ones. The other phone has to put that right, without the two going on for ever. */
    @Test fun account() { val r = java.util.Random(11); var over = 0; repeat(500) { val cloud = HashMap<String, Row>(); val best = HashMap<String, Row>(); val here = List(2) { HashMap<String, Row>() }; val todo = List(2) { LinkedHashSet<String>() }; val online = booleanArrayOf(true, true); var t = 100L
        fun down(p: Int, k: String) { val c = cloud[k] ?: return; val mine = here[p][k]; val m = Row.merge(mine, c, false, t); if (m != null) here[p][k] = m else if (Row.owed(mine, c)) { todo[p] += k; over++ } }
        fun settle() { var rounds = 0; while ((0..1).any { online[it] && todo[it].isNotEmpty() }) { assertTrue("they never agree", ++rounds < 20); for (p in 0..1) if (online[p] && todo[p].isNotEmpty()) { val l = todo[p].toList(); todo[p].clear(); l.forEach { cloud[it] = here[p].getValue(it) }; for (q in 0..1) if (online[q]) l.forEach { down(q, it) } } } }
        repeat(60) { if (r.nextInt(3) > 0) t++; when (r.nextInt(6)) { 0 -> { val p = r.nextInt(2); online[p] = !online[p]; if (online[p]) { settle(); cloud.keys.toList().forEach { down(p, it) }; settle() } }
            else -> { val p = r.nextInt(2); val k = "d${r.nextInt(5)}"; val x = Row(k, if (r.nextInt(5) == 0) "" else "${r.nextInt(9)}", maxOf(t, (here[p][k]?.at ?: 0) + 1)); here[p][k] = x; todo[p] += k; if (best[k].let { it == null || x.after(it) }) best[k] = x; settle() } } }
        for (p in 0..1) if (!online[p]) { online[p] = true; settle(); cloud.keys.toList().forEach { down(p, it) }; settle() }
        for ((k, b) in best) for (p in 0..1) assertEquals("the newest one counts, on both", b.v, here[p][k]?.v ?: "") }; assertTrue("it has to happen, $over", over > 200) }

    // ── the backup file ──
    private val full = listOf(Row("d20443", DayLog(Bleed.Heavy, mapOf("cr" to 3, "+Itchy eyes" to 1), 2, setOf(Feel.Calm), note = "Zeile \"eins\"\nzwei, ગુજરાતી").write(), 5), Row("d20444", "", 6), Row("setup", Setup(Way.Baby, 31, done = true).write(), 7), Row("periods", Period.write(listOf(Period(20440, 20444))), 7), Row("records", Record.write(listOf(Record("r1", 20400, Kind.Hb, 11.4f), Record("r2", 20401, Kind.Pressure, 118f, 76f, note = "At home"))), 8), Row("tablets", Tablet.write(listOf(Tablet("t", "Iron", 540, true))), 8), Row("bag", Row.write(setOf("pa")), 8), Row("-own", Own(lock = true).write(), 9), Row("-vault", "secret", 9))
    @Test fun file() { val o = Row.file(full)!!; val s = o.toString(); assertFalse("nothing private to this phone", "secret" in s || "lock" in s); assertTrue("2025-12-21" in s); val back = Row.file(JSONObject(s), 1); assertEquals(full.filter { !it.local && it.v.isNotEmpty() }.associate { it.k to JSONish(it.v) }, back.associate { it.k to JSONish(it.v) }); assertNull(Row.file(listOf(Row("-own", "{}", 1), Row("d1", "", 1))))
        val a = All(full); assertEquals(2, a.records.size); assertEquals(Way.Baby, a.setup.way); assertTrue(a.own.lock); assertEquals(1, a.logs.size)
        // Nonsense from a changed file is left out and breaks nothing.
        val bad = JSONObject("""{"days":{"never":{"m":1},"2026-01-05":{"m":77,"s":{"zz":3}},"2026-01-06":5},"periods":"x","setup":[1],"other":{"a":1},"bumps":[{"no":1}],"tablets":[7]}"""); assertEquals(listOf("setup"), Row.file(bad, 1).map { it.k }) }
    private fun JSONish(s: String) = s.toCharArray().sorted().joinToString("")
    /** The whole way through the app's own backup file, together with the diary. */
    @Test fun port() { val s = cvapps.startrack.data.Port.write(false, emptyList(), emptyMap(), emptyList(), emptyMap(), emptyMap(), cvapps.startrack.data.Profile(male = false), her = Row.file(full)); val b = cvapps.startrack.data.Port.read(s); assertEquals(6, Row.file(b.her!!, 1).size); assertNull(cvapps.startrack.data.Port.read(cvapps.startrack.data.Port.write(false, emptyList(), emptyMap(), emptyList(), emptyMap(), emptyMap(), cvapps.startrack.data.Profile())).her) }

    // ── the lock on the copy in the cloud ──
    @Test fun vault() { val salt = Vault.salt(); val a = Vault.of("meri billi 7", salt); val s = "d20443\n17\n{\"n\":\"ગુજરાતી\"}"; val x = a.lock(s); assertEquals(s, a.open(x)); assertNotEquals("never twice the same", x, a.lock(s)); assertFalse("20443" in x); assertEquals(a.name("d20443"), Vault.of("meri billi 7", salt).name("d20443")); assertNotEquals(a.name("d20443"), a.name("d20444")); assertEquals(20, a.name("periods").length)
        assertNull("wrong password", Vault.of("meri billi 8", salt).open(x)); assertNull("other salt", Vault.of("meri billi 7", Vault.salt()).open(x)); assertNull("changed on the way", a.open(x.dropLast(6) + (if (x[x.length - 6] == 'A') 'B' else 'A') + x.takeLast(5))); assertNull(a.open("")); assertNull(a.open("not base64 at all"))
        assertEquals(s, Vault.load(a.save())!!.open(x)); assertNull(Vault.load(null)); assertNull(Vault.load("AAAA")) }

    // ── records ──
    @Test fun records() { assertEquals("11.4 g/dL", Record("a", 1, Kind.Hb, 11.4f).said); assertEquals("118/76 mmHg", Record("a", 1, Kind.Pressure, 118f, 76f).said); assertEquals("", Record("a", 1, Kind.Scan).said); assertEquals(false, Record("a", 1, Kind.Hb, 11.4f).word(false)!!.second); assertEquals(true, Record("a", 1, Kind.Hb, 11.4f).word(true)!!.second); assertEquals(false, Record("a", 1, Kind.Pressure, 118f, 92f).word(false)!!.second); assertEquals(false, Record("a", 1, Kind.Sugar, 95f).word(true)!!.second); assertEquals(true, Record("a", 1, Kind.Sugar, 95f).word(false)!!.second); assertNull(Record("a", 1, Kind.Tsh, 4f).word(false)) }

    // ── reminders ──
    private fun all(vararg r: Row) = All(r.toList())
    private fun rows(own: Own, setup: Setup = Setup(done = true), vararg more: Row) = All(listOf(Row("-own", own.write(), 1), Row("setup", setup.write(), 1), Row("periods", Period.write((0..5).map { Period(day0 - 140 + it * 28, day0 - 136 + it * 28) }), 1)) + more)
    @Test fun rings() { val now = LocalDateTime.of(2026, 12, 10, 12, 0); val t = now.toLocalDate().toEpochDay().toInt(); var own = Own(); Ring.entries.forEach { own = own.with(it, true) }; val a = rows(own); assertEquals("a period began on the last of November", day0, a.story(t).start)
        val n = When.next(a, 28, now); assertEquals(LocalDateTime.of(2026, 12, 26, 9, 0), n["her:soon"]); assertEquals("ovulation on the 14th, fertile from the 9th, so the next one", LocalDate.of(2027, 1, 6), n["her:egg"]!!.toLocalDate()); assertEquals(LocalDateTime.of(2026, 12, 10, 21, 0), n["her:day"]); assertEquals(LocalDateTime.of(2027, 1, 4, 10, 0), n["her:breast"]); assertNull(n["her:week"])
        assertNull("not under eighteen", When.next(a, 16, now)["her:egg"]); assertTrue("nothing before the first questions", When.next(rows(own, Setup()), 28, now).isEmpty()); assertTrue("nothing unless asked", When.next(rows(Own()), 28, now).isEmpty())
        assertEquals(LocalDateTime.of(2026, 12, 11, 21, 0), When.next(a, 28, LocalDateTime.of(2026, 12, 10, 21, 0))["her:day"])
        val p = rows(own, Setup(Way.Bump, done = true), Row("bumps", Bump.write(listOf(Bump(t + 100))), 1), Row("visits", Visit.write(listOf(Visit("v", t + 5, 630, "Scan"), Visit("w", t + 1, 60 * 18, "Tonight"), Visit("x", t - 3, 600, "Past"), Visit("y", t + 9, 600, "Done", done = true))), 1), Row("tablets", Tablet.write(listOf(Tablet("i", "Iron", 13 * 60, true), Tablet("c", "Calcium", 8 * 60, true), Tablet("o", "Off", 700))), 1)); val m = When.next(p, 28, now)
        assertNull(m["her:soon"]); assertNull(m["her:egg"]); assertEquals(0, Bump(t + 100).age(m["her:week"]!!.toLocalDate().toEpochDay().toInt()) % 7); assertTrue(m["her:week"]!!.toLocalDate().toEpochDay() - t in 0..7); assertEquals(LocalDateTime.of(2026, 12, 14, 18, 0), m["her:vis:v"]); assertEquals("the evening before is still to come", LocalDateTime.of(2026, 12, 10, 18, 0), m["her:vis:w"]); assertNull(m["her:vis:x"]); assertNull(m["her:vis:y"]); assertEquals(LocalDateTime.of(2026, 12, 10, 13, 0), m["her:tab:i"]); assertEquals(LocalDateTime.of(2026, 12, 11, 8, 0), m["her:tab:c"]); assertNull(m["her:tab:o"]); assertEquals(LocalDateTime.of(2027, 1, 1, 10, 0), m["her:breast"])
        // The pill with a break of seven days: nothing in the break.
        val pill = Tablet("p", "Pill", 480, true, 21, 7, t - 21); assertFalse(pill.due(t)); assertEquals(LocalDate.of(2026, 12, 17), When.next(rows(Own(), Setup(done = true), Row("tablets", Tablet.write(listOf(pill)), 1)), 28, now)["her:tab:p"]!!.toLocalDate()) }

    /** Without her permission a reminder does not say what it is about. */
    @Test fun discreet() { val t = LocalDate.of(2026, 12, 26).toEpochDay().toInt(); val a = rows(Own().with(Ring.Soon, true), Setup(done = true), Row("tablets", Tablet.write(listOf(Tablet("i", "Iron", 540, true))), 1)); for (w in listOf("her:soon", "her:day", "her:breast", "her:tab:i")) { val s = When.say(a, 28, w, t)!!; assertEquals("Star Track", s.title); assertFalse(w, listOf("period", "breast", "fertile", "iron", "pregnan", "sign", "mood").any { it in s.text.lowercase() }) }
        val b = rows(Own(plain = true)); assertEquals("Your period is likely in 2 days", When.say(b, 28, "her:soon", t)!!.title); assertTrue(When.say(b, 28, "her:soon", t)!!.text, "Sun 27 Dec" in When.say(b, 28, "her:soon", t)!!.text || "Sat 26 Dec" in When.say(b, 28, "her:soon", t)!!.text); assertNull("too early", When.say(b, 28, "her:soon", t - 9)); assertNull(When.say(b, 16, "her:egg", day0 + 9)); assertNotNull(When.say(b, 28, "her:egg", day0 + 9)); assertNull("said something today", When.say(rows(Own(plain = true), Setup(done = true), Row("d$t", DayLog(mood = 3).write(), 1)), 28, "her:day", t)); assertNull("taken already", When.say(rows(Own(), Setup(done = true), Row("tablets", Tablet.write(listOf(Tablet("i", "Iron", 540, true))), 1), Row("d$t", DayLog(took = setOf("i")).write(), 1)), 28, "her:tab:i", t)); assertNull(When.say(b, 28, "her:nonsense", t)); assertEquals(day0, day0.date().toEpochDay().toInt()) }
    /** A period that stays away: no date is announced that has passed, and the monthly check does not move away day after day. */
    @Test fun missing() { val a = rows(Own(plain = true).with(Ring.Soon, true).with(Ring.Breast, true)); val s0 = a.story(day0); val due = s0.next!!.start; assertEquals("Your period is likely today", When.say(a, 28, "her:soon", due)!!.title); assertEquals("Your period is likely in 1 day", When.say(a, 28, "her:soon", due - 1)!!.title)
        for (t in due + 1..due + 120) assertNull("late", When.say(a, 28, "her:soon", t))
        for (t in due + 12..due + 120) { val x = When.next(a, 28, t.date().atTime(23, 59)); val d = x["her:breast"]!!; assertEquals(1, d.dayOfMonth); assertTrue(d.isAfter(t.date().atTime(23, 59))); assertTrue(d.isBefore(t.date().atTime(23, 59).plusDays(32))) } }
    @Test fun own() { val o = Own(true, true, false, mapOf(Ring.Daily to (true to 1300), Ring.Soon to (false to 480))); assertEquals(o, Own.read(o.write())); assertEquals(Own(), Own.read("nonsense")); val s = Own(hold = 6, plan = "2", news = true, alone = true, free = setOf(Mode.Gym, Mode.Dance)); assertEquals(s, Own.read(s.write())); assertEquals(1260, Own().at(Ring.Daily)); assertFalse(Own().on(Ring.Daily)) }

    // ── what it means for food and training ──
    @Test fun carry() { assertEquals(0, Carry(8).kcal); assertEquals(350, Carry(20).kcal); assertEquals(600, Carry(20, twins = true).kcal); assertEquals(600, Carry(null, 60, feeds = true).kcal); assertEquals(520, Carry(null, 240, feeds = true).kcal); assertEquals(0, Carry(null, 60).kcal); assertTrue(Carry(null, 60).gentle); assertFalse(Carry(null, 100).gentle); assertTrue(Carry(null, 100, feeds = true).gentle) }
}
