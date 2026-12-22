package cvapps.startrack

import cvapps.startrack.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class DataTest {
    private fun foods() { if (Catalog.foods.isEmpty()) File("src/main/assets/foods.tsv").useLines { Catalog.fill(it) } }

    @Test fun findsFoodsHoweverTheyAreSpelt() {
        foods(); assertTrue("only ${Catalog.foods.size} foods", Catalog.foods.size > 1900)
        val want = mapOf("parantha" to "paratha", "wada pav" to "vada pav", "chapati" to "chapati", "dahi" to "dahi|curd|yogurt", "poori" to "poori|puri", "panner" to "paneer", "khichri" to "khich", "dhokla" to "dhokla|khaman", "maggi" to "maggi", "kurkure" to "kurkure", "banana" to "banana", "samosa" to "samosa", "rajma" to "rajma|kidney", "chai" to "chai|tea", "biriyani" to "biryani|biriyani", "bhindi" to "bhindi|okra|lady")
        val bad = want.mapNotNull { (q, r) -> val hits = Catalog.search(q, null, emptyList()).take(5); if (hits.any { Regex(r).containsMatchIn(it.key().lowercase()) }) null else "$q -> ${hits.map { it.name }}" }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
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