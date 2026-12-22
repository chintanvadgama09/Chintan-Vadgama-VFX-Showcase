package cvapps.startrack

import cvapps.startrack.data.Catalog
import cvapps.startrack.data.Combo
import cvapps.startrack.data.Diet
import cvapps.startrack.data.Entry
import cvapps.startrack.data.Kind
import cvapps.startrack.data.Meal
import cvapps.startrack.data.Move
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import cvapps.startrack.data.Port
import cvapps.startrack.data.Profile
import cvapps.startrack.data.Qr
import cvapps.startrack.data.Tint
import cvapps.startrack.data.Wire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** Version 1.1: sync, friend codes, colours, veg marks and better picks. */
class NewTest {
    @Before fun load() { if (Catalog.foods.isEmpty()) File("src/main/assets/foods.tsv").useLines { Catalog.fill(it) } }
    private fun entry(g: String, amount: Float = 40f) = Entry(7, 20443, Meal.Lunch, "ASC096", "Dal \"tadka\"; hot", amount, false, Nutri.of(Nu.KCAL to 133.337f, Nu.SODIUM to 0f), 1766300000000, 7.4f, g)

    @Test fun entriesSurviveTheTrip() { val e = entry("abc", 33.3f); val s = Wire.entry(e); val b = Wire.entry(20443, "abc", s)!!
        assertEquals(s, Wire.entry(b)); assertEquals(e.name, b.name); assertEquals(e.amount, b.amount, 0f); assertEquals(e.meal, b.meal); assertEquals(e.score, b.score); assertTrue(b.n.has(Nu.SODIUM)); assertFalse(b.n.has(Nu.IRON))
        val m = Move(1, 20443, "Garba", 45, 260, "x"); assertEquals(Wire.move(m), Wire.move(Wire.move(20443, "x", Wire.move(m))!!)); assertNull(Wire.entry(1, "x", "{broken"))
        val c = Wire.combos(Wire.combos(listOf(Combo("m1", "Lunch", listOf(e, e))))); assertEquals(2, c[0].items.size); assertEquals(266.67f, c[0].kcal, .05f); assertTrue(Wire.combos("nonsense").isEmpty()) }

    @Test fun mergeKeepsWhatIsNewer() {
        val here = mapOf("same" to "1", "old" to "1", "mine" to "new", "gone" to "1", "fresh" to "1"); val there = mapOf("same" to "1", "old" to "2", "mine" to "older", "added" to "1", "deleted" to "1")
        // "mine" was changed here, "fresh" added here and "deleted" removed here, all three not uploaded yet
        val p = Wire.merge(here, there, setOf("emine", "efresh", "edeleted"), "e", false); assertEquals(mapOf("old" to "2", "added" to "1"), p.write); assertEquals(listOf("gone"), p.drop)
        assertTrue("the first meeting must not delete anything", Wire.merge(here, there, emptySet(), "e", true).drop.isEmpty())
        // the letter matters: activity "x" waiting says nothing about food "x"
        assertEquals(listOf("x"), Wire.merge(mapOf("x" to "1"), emptyMap(), setOf("ax"), "e", false).drop) }

    @Test fun twoPhonesEndUpTheSame() { val r = java.util.Random(4); repeat(300) {
        // two phones change one day at random, offline and online, then both sync until quiet
        val cloud = HashMap<String, String>(); class Phone { val rows = HashMap<String, String>(); val wait = LinkedHashSet<String>()
            fun change(n: Int) { val k = "k${r.nextInt(6)}"; if (r.nextInt(4) == 0) rows.remove(k) else rows[k] = "v$n"; wait += "e$k" }
            fun up() { wait.forEach { w -> val k = w.drop(1); rows[k]?.let { cloud[k] = it } ?: cloud.remove(k) }; wait.clear() }
            fun down() { val p = Wire.merge(rows, HashMap(cloud), wait, "e", false); rows += p.write; p.drop.forEach { rows.remove(it) } } }
        val a = Phone(); val b = Phone(); repeat(40) { i -> when (r.nextInt(6)) { 0, 1 -> a.change(i); 2 -> b.change(i); 3 -> { a.up(); a.down() }; 4 -> { b.up(); b.down() }; else -> { a.down(); b.down() } } }
        a.up(); b.up(); a.down(); b.down(); assertEquals(a.rows, b.rows); assertEquals(cloud, a.rows) } }

    @Test fun profileAndDietTravel() { val p = Profile("Asha", false, 1996, 161f, target = 58f, avoid = setOf("peanut"), diet = Diet.Veg, setUp = true); val q = Port.profile(Port.profile(p))!!; assertEquals(p.copy(setUp = false), q); assertTrue("egg" in q.warnAbout && "peanut" in q.warnAbout)
        val b = Port.read(Port.write(false, emptyList(), mapOf(20443 to listOf(entry("abc"))), emptyList(), emptyMap(), emptyMap(), p, listOf(Combo("m1", "Lunch", listOf(entry("")))), setOf("e0"))); assertEquals("abc", b.log[0].gid); assertEquals("Lunch", b.combos[0].name); assertEquals(setOf("e0"), b.stars) }

    @Test fun friendCodes() { for (t in listOf("K7MQ-2XPD", " k7mq 2xpd ", "STARTRACK:K7MQ2XPD", "Let's collect stars together on Star Track. My friend code is K7MQ-2XPD")) assertEquals(t, "K7MQ2XPD", Wire.code(t))
        for (t in listOf("", "hello", "K7MQ-2XP", "K7MQ-2XP0", "STARTRACK:short", "8901058017687")) assertNull(t, Wire.code(t)); repeat(200) { val c = Wire.newCode(); assertEquals(c, Wire.code(Wire.pretty(c))) } }
    /** Written out as a picture; tools outside the app read it back. */
    @Test fun qrPicture() { val m = Qr.make("STARTRACK:K7MQ2XPD"); assertTrue(m[0][0] && !m[1][1] && m[13][8]); File(System.getProperty("java.io.tmpdir"), "startrack-qr.pbm").writeText("P1\n21 21\n" + m.joinToString("\n") { r -> r.joinToString(" ") { if (it) "1" else "0" } } + "\n") }

    @Test fun everyAccentIsReadable() { var low = 99f; val cards = mapOf(true to listOf(0xFF181A17.toInt(), 0xFF0C0D0B.toInt()), false to listOf(0xFFFFFFFF.toInt(), 0xFFF0F2EB.toInt()))
        for (id in (0..9) + (Tint.OWN..Tint.OWN + 359)) for (dark in listOf(true, false)) { val l = Tint.look(id, dark); val c = listOf(Tint.contrast(l.fill, l.ink)) + cards.getValue(dark).map { Tint.contrast(l.text, it) } + Tint.contrast(l.text, l.soft); assertTrue("accent $id dark=$dark $c", c.min() >= 4.5f); low = minOf(low, c.min()) }
        println("ACCENT lowest contrast $low"); for (h in 0..359 step 7) { val d = Math.floorMod(Tint.hueOf(Tint.rgb(.75f, .12f, h)) - h + 180, 360) - 180; assertTrue("hue $h off by $d", d in -3..3) } }

    @Test fun vegMarks() { fun k(s: String, p: Boolean = false) = Kind.of(s, p)
        for (s in listOf("Chicken curry", "Pea keema curry", "Fish tikka", "Prawn sandwich", "Rohu, raw")) assertEquals(s, 2, k(s)); for (s in listOf("Boiled egg", "Egg biryani", "Bread omelette", "Plain Omelette")) assertEquals(s, 1, k(s))
        for (s in listOf("Dal tadka", "Eggplant, raw", "Paneer bhurji", "Goat milk", "Oyster mushroom", "Vegetable biryani", "Vanilla ice cream without egg and fruit")) assertEquals(s, 0, k(s)); for (s in listOf("Sponge cake", "Vegetarian egg kofta curry", "Soya keema", "Biryani")) assertNull(s, k(s)); assertNull("a pack has its own mark", k("Kurkure masala munch", true))
        val n = Catalog.foods.groupingBy { it.kind }.eachCount(); println("KINDS $n"); val v = Catalog.search("biryani", null, emptyList(), diet = Diet.Veg); assertTrue(v.isNotEmpty() && v.none { (it.kind ?: 0) > 0 }); assertTrue(Catalog.search("chicken curry", null, emptyList(), diet = Diet.Veg).any { it.kind == 2 }) }

    /** A pack that leaves out its salt or its saturated fat must never look better for it. */
    @Test fun gapsDoNotHelp() { val full = arrayOf(Nu.KCAL to 560f, Nu.PROTEIN to 10f, Nu.CARB to 42f, Nu.SUGAR to 3f, Nu.FAT to 39f, Nu.SAT to 17f, Nu.SODIUM to 750f); fun s(vararg gone: Nu, pack: Boolean = true) = cvapps.startrack.scan.Rater.rate(Nutri.of(*full.filter { it.first !in gone }.toTypedArray()), false, pack = pack)!!
        val all = s(); assertFalse(all.guessed); assertTrue(all.score < 3); for (g in listOf(arrayOf(Nu.SODIUM), arrayOf(Nu.SAT), arrayOf(Nu.SAT, Nu.SODIUM), arrayOf(Nu.SAT, Nu.SODIUM, Nu.SUGAR))) { val r = s(*g); assertTrue("${g.toList().map { it.key }} ${r.score}", r.guessed && r.score < 3.5f && r.flags.any { "label" in it.title }) }
        assertFalse(s(Nu.SODIUM, pack = false).guessed); val f = Catalog.foods.first { "Punch Farsan" in it.name }; println("GAPS ${f.name} ${f.rating!!.score}, ${Catalog.foods.count { it.rating?.guessed == true }} foods have a gap"); assertTrue(f.rating!!.score < 4)
        val cola = cvapps.startrack.scan.Rater.rate(Nutri.of(Nu.KCAL to 42f, Nu.CARB to 10.6f), true, pack = true)!!; assertTrue("cola without its sugar listed ${cola.score}", cola.score < 4.5f); assertFalse(Catalog.foods.filter { it.packaged && (it.rating?.score ?: 9f) < 4 }.any { f -> Catalog.better(f, f.rating!!.score, Diet.All).any { it.rating!!.guessed } }) }

    @Test fun betterPicks() { val t = System.nanoTime(); var some = 0; val packs = Catalog.foods.filter { it.packaged && (it.rating?.score ?: 9f) < 4 }.take(300); for (f in packs) { val s = f.rating!!.score; val b = Catalog.better(f, s, Diet.Veg); if (b.isNotEmpty()) some++; b.forEach { assertTrue(it.rating!!.score >= s + 1.5f && it.kind != 2 && it.kind != 1) } }
        println("BETTER ${some}/${packs.size} have a pick, ${(System.nanoTime() - t) / 1_000_000 / packs.size.coerceAtLeast(1)} ms each"); val m = Catalog.foods.first { it.name.contains("Maggi", true) && it.cat == "Noodles & pasta" }; println("BETTER than ${m.name} (${m.rating?.score}): " + Catalog.better(m, m.rating!!.score, Diet.All).joinToString { "${it.name} ${it.rating!!.score}" }); assertTrue(some > packs.size / 2) }
}
