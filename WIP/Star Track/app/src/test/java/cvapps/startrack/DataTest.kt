package cvapps.startrack

import cvapps.startrack.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class DataTest {
    private fun foods() { if (Catalog.foods.isEmpty()) File("src/main/assets/foods.tsv").useLines { Catalog.fill(it) } }

    @Test fun findsFoodsHoweverTheyAreSpelt() {
        foods(); assertTrue("only ${Catalog.foods.size} foods", Catalog.foods.size > 12000)
        val want = mapOf("parantha" to "paratha", "wada pav" to "vada pav", "chapati" to "chapati", "dahi" to "dahi|curd|yogurt", "poori" to "poori|puri", "panner" to "paneer", "khichri" to "khich", "dhokla" to "dhokla|khaman", "maggi" to "maggi", "kurkure" to "kurkure", "banana" to "banana", "samosa" to "samosa", "rajma" to "rajma|kidney", "chai" to "chai|tea", "biriyani" to "biryani|biriyani", "bhindi" to "bhindi|okra|lady")
        val bad = want.mapNotNull { (q, r) -> val hits = Catalog.search(q, null, emptyList()).take(5); if (hits.any { Regex(r).containsMatchIn(it.key().lowercase()) }) null else "$q -> ${hits.map { it.name }}" }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
    @Test fun plainFoodsComeBeforeTheirBrands() { foods()
        val bad = listOf("milk", "banana", "rice", "egg", "curd", "paneer", "chapati", "dal", "apple", "samosa", "idli", "tea", "almonds", "ghee").filter { Catalog.search(it, null, emptyList()).first().packaged }; assertTrue(bad.toString(), bad.isEmpty())
        for ((q, r) in mapOf("milk" to "^milk,", "coffee" to "coffee$|coffee,|^coffee with milk", "egg" to "^egg,", "oats" to "^oats, dry", "ghee" to "^ghee$", "rice" to "^(white|brown|basmati).*rice", "paneer" to "^paneer", "bread" to "bread$", "thali" to "thali$")) assertTrue("$q -> ${Catalog.search(q, null, emptyList()).take(3).map { it.name }}", Regex(r).containsMatchIn(Catalog.search(q, null, emptyList()).first().name.lowercase()))
        for (q in listOf("amul butter", "parle g", "good day", "lays", "bingo", "horlicks", "bournvita", "thums up", "haldiram bhujia", "kissan jam", "aashirvaad atta", "dairy milk", "yippee", "frooti")) assertTrue(q, Catalog.search(q, null, emptyList()).any { it.packaged }) }
    @Test fun barcodesLeadToAFood() { foods()
        val lines = File("src/main/assets/foods.tsv").readLines(); val same = lines.filter { it.startsWith("=") }.map { it.drop(1).split('\t') }; assertTrue("${same.size}", same.size > 500)
        same.forEach { (a, b) -> assertTrue(a, Catalog.byBarcode(a) != null && Catalog.byBarcode(a) === Catalog.byId("p$b") && Catalog.byId("p$a") === Catalog.byBarcode(b)) }
        val only = lines.filter { it.startsWith("p") && 'B' in it.split('\t')[7] }.map { it.substringBefore('\t') }; assertTrue(only.isNotEmpty()); only.forEach { id -> assertTrue(id, Catalog.byId(id) != null && Catalog.byBarcode(id.drop(1).padStart(14, '0')) === Catalog.byId(id)) }
        val shown = Catalog.foods.map { it.id }.toSet(); assertTrue(only.none { it in shown }); assertNull(Catalog.byBarcode("0000000000000")) }
    @Test fun spellingRulesAreTheSameInOnePass() { foods()
        fun old(s: String): String { val b = StringBuilder(s.length); val t = s.lowercase().replace("'", "").replace("parantha", "paratha").replace("panner", "paneer").replace("ee", "i").replace("oo", "u").replace("aa", "a").replace("ph", "f").replace("sh", "s").replace("th", "t").replace("dh", "d").replace("kh", "k").replace("gh", "g").replace("bh", "b").replace("ch", "c").replace('w', 'v').replace('z', 'j')
            var last = ' '; for (c in t) { val d = if (c.isLetterOrDigit()) c else ' '; if (d != last || d.isDigit()) b.append(d); last = d }; return b.trim().toString() }
        val off = Catalog.foods.filter { old(it.key()) != Catalog.norm(it.key()) }; assertTrue(off.take(8).joinToString { "${it.key()}: ${old(it.key())} / ${Catalog.norm(it.key())}" }, off.isEmpty()) }
    @Test fun loadsFast() { val f = File("src/main/assets/foods.tsv"); repeat(3) { f.useLines { Catalog.fill(it) } }; val t = System.nanoTime(); f.useLines { Catalog.fill(it) }; val load = (System.nanoTime() - t) / 1e6; Catalog.search("dal makhni xyz", null, emptyList()); val u = System.nanoTime(); repeat(10) { Catalog.search("chokolate biskit", null, emptyList()) }; val typo = (System.nanoTime() - u) / 10e6; println("load $load ms, search with typos $typo ms"); assertTrue("$load", load < 600); assertTrue("$typo", typo < 60) }
    @Test fun searchIsFast() { foods(); repeat(20) { Catalog.search("dal makhani", null, emptyList()) }; val t = System.nanoTime(); repeat(50) { Catalog.search("dal makhani", null, emptyList()) }; val ms = (System.nanoTime() - t) / 50e6; println("search $ms ms"); assertTrue("$ms ms", ms < 20) }
    @Test fun everyFoodIsSane() { foods(); val bad = Catalog.foods.filter { f -> val n = f.n; !n.has(Nu.KCAL) || n[Nu.KCAL] > 920 || n[Nu.SAT] > n[Nu.FAT] + 1.5f || n[Nu.PROTEIN] + n[Nu.FAT] + n[Nu.CARB] > 108 || f.grams <= 0 || f.name.isBlank() }; assertTrue(bad.take(10).joinToString { "${it.id} ${it.name}" }, bad.isEmpty()); assertEquals(Catalog.foods.size, Catalog.foods.map { it.id }.toSet().size) }

    private val f = Food("mx1", "Test \"noodles\", masala", "", "Noodles & pasta", false, "pack", 70f, "MP", Nutri.of(Nu.KCAL to 384f, Nu.PROTEIN to 8.2f, Nu.SODIUM to 1000f, Nu.TRANS to 0f), "Brand", "8901058017687", "Maida, palm oil", 5)
    @Test fun backupComesBackTheSame() {
        val e = Entry(3, 20000, Meal.Snacks, "mx1", "Test", 70f, false, f.n * .7f, 123456, 1.5f)
        val b = Port.read(Port.write(false, listOf(f), mapOf(20000 to listOf(e)), listOf(20000 to 71.4f), mapOf(20000 to 1500), mapOf(20000 to listOf(Move(1, 20000, "Walk", 30, 90))), Profile("A", false, 1999, 165f, Goal.Lose, Active.Mid, 60f, 0, setOf("milk"), setUp = true)))
        val g = b.foods.single(); assertEquals(f.name, g.name); assertEquals(f.id, g.id); assertEquals(1000f, g.n[Nu.SODIUM], .01f); assertTrue(g.n.has(Nu.TRANS)); assertFalse(g.n.has(Nu.SUGAR)); assertEquals(f.barcode, g.barcode); assertEquals(70f, g.grams, 0f)
        val l = b.log.single(); assertEquals(20000, l.day); assertEquals(Meal.Snacks, l.meal); assertEquals(268.8f, l.n[Nu.KCAL], .1f); assertEquals(1.5f, l.score!!, 0f)
        assertEquals(71.4f, b.weights.single().second, .01f); assertEquals(1500, b.water.single().second); assertEquals("Walk", b.moves.single().name); assertEquals(Goal.Lose, b.profile!!.goal); assertEquals(setOf("milk"), b.profile!!.avoid)
    }
    @Test fun csvBothWaysAndFromSomeoneElsesSheet() {
        val g = Port.read(Port.csv(listOf(f))).foods.single(); assertEquals(f.name, g.name); assertEquals(8.2f, g.n[Nu.PROTEIN], .01f); assertEquals("8901058017687", g.barcode)
        val h = Port.read("\uFEFFProduct Name,Energy (kcal),Protein (g),Carbohydrates (g),Total Fat (g),Saturated Fat (g),Sodium (mg)\r\nMathri,520,8,50,32,14,650\r\n,1,1,1,1,1,1\r\n").foods.single(); assertEquals("Mathri", h.name); assertEquals(32f, h.n[Nu.FAT], 0f); assertEquals(14f, h.n[Nu.SAT], 0f); assertEquals(650f, h.n[Nu.SODIUM], 0f); assertFalse(h.n.has(Nu.SUGAR))
        assertTrue(runCatching { Port.read("hello there") }.isFailure); assertTrue(runCatching { Port.read("{\"a\":1}") }.isFailure)
    }
}