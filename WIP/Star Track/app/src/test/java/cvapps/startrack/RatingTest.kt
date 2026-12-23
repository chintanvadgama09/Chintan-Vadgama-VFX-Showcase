package cvapps.startrack

import cvapps.startrack.data.Catalog
import cvapps.startrack.data.Food
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import cvapps.startrack.scan.Group
import cvapps.startrack.scan.Rater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The rating against foods whose place is not in doubt. Bands: 0 red alert, 1 limit it, 2 okay, 3 good, 4 stellar. */
class RatingTest {
    private fun foods() { if (Catalog.foods.isEmpty()) File("src/main/assets/foods.tsv").useLines { Catalog.fill(it) } }
    private fun f(id: String) = Catalog.byId(id) ?: error("no food $id")
    private fun s(id: String) = f(id).rating!!.score
    private fun band(s: Float) = when { s >= 8 -> 4; s >= 6.5f -> 3; s >= 5 -> 2; s >= 3 -> 1; else -> 0 }

    private val WANT = listOf(
        // fruit, veg, pulses, whole grains
        "u11457" to 4..4, "u9003" to 4..4, "u9040" to 4..4, "u9037" to 4..4, "u16070" to 4..4, "u8120" to 4..4, "u9421" to 3..3, "u9298" to 3..3, "u12104" to 1..2,
        // nuts and seeds: raw beats salted, plain peanut butter beats the sweetened kind
        "u12061" to 4..4, "u12155" to 4..4, "u12014" to 3..4, "u12087" to 3..4, "u16087" to 3..4, "u16398" to 3..4, "u16090" to 2..3, "u12585" to 1..2,
        "p8908010900070" to 3..4, "p8901030980053" to 2..3,
        // eggs, meat, fish
        "u1124" to 4..4, "u1123" to 3..4, "u5064" to 4..4, "u15237" to 3..4, "u17169" to 3..3, "BFP199" to 2..3,
        // milk, curd, paneer, cheese
        "u1151" to 4..4, "u1174" to 3..4, "u1211" to 3..3, "p8901262150088" to 3..3, "u1108" to 2..3, "p8901262260947" to 2..3, "u1116" to 3..4, "u1256" to 4..4, "u1088" to 3..4,
        "p8901262180115" to 2..2, "p8904083300021" to 2..2, "u1026" to 1..2, "u1009" to 1..1, "u1253" to 0..1, "e98" to 1..3,
        // fats: liquid vegetable oils are good, ghee, coconut and palm oil are not, butter less so
        "u4053" to 3..3, "u4583" to 3..3, "u4506" to 3..3, "u4042" to 2..3, "u1003" to 1..1, "p8901262030151" to 1..1, "u4055" to 1..1, "u4047" to 0..1, "u1001" to 0..1,
        // dishes and treats
        "ASC282" to 2..2, "ASC502" to 1..2, "BFP371" to 1..2, "BFP118" to 2..3, "ASC280" to 1..2, "e97" to 1..2, "e140" to 0..1, "e136" to 0..1,
        // packs
        "p8901542016226" to 0..0, "p8901030902369" to 0..1, "p8906009532356" to 2..3, "p8904335602385" to 1..2, "p8901063341500" to 2..3, "p8901063338593" to 3..4)

    @Test fun knownFoodsLandInTheirBand() {
        foods(); val bad = WANT.mapNotNull { (id, b) -> val x = f(id); val s = x.rating!!.score; if (band(s) in b) null else "${x.id} ${x.name} $s, wanted band $b" }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun orderWithinAKind() {
        foods()
        assertTrue("milk by fat", s("u1151") > s("u1174") && s("u1174") > s("u1211") && s("u1211") > s("u1108"))
        assertTrue("milk, paneer, cheese", s("u1211") > s("p8901262180115") && s("p8901262180115") > s("u1009") && s("u1009") > s("u1253"))
        assertTrue("peanut butter", s("p8908010900070") > s("p8901030980053") + 2); assertTrue(s("u16087") > s("u16090")); assertTrue(s("u12087") > s("u12585"))
        for (o in listOf("u4583", "u4506", "u4053")) for (h in listOf("u1003", "u4047", "u4055", "u1001")) assertTrue("${f(o).name} ${s(o)} against ${f(h).name} ${s(h)}", s(o) > s(h) + 2)
    }

    @Test fun shelvesInOrder() {
        foods(); fun median(c: String, plain: Boolean = false) = Catalog.foods.filter { it.cat == c && !(plain && it.packaged) }.mapNotNull { it.rating?.score }.sorted().let { it[it.size / 2] }
        for (c in listOf("Fruit", "Vegetables", "Dal & beans")) assertTrue("$c ${median(c, true)}", median(c, true) >= 8.5f)
        for (c in listOf("Biscuits", "Chips & namkeen", "Chocolates", "Noodles & pasta")) assertTrue("$c ${median(c)}", median(c) < 3f)
        assertTrue("Sweets ${median("Sweets")}", median("Sweets") < 4f)
        val good = Catalog.foods.filter { it.cat in setOf("Sweets", "Biscuits", "Chocolates", "Chips & namkeen") && (it.rating?.score ?: 0f) >= 6.5f }
        val treats = Catalog.foods.count { it.cat in setOf("Sweets", "Biscuits", "Chocolates", "Chips & namkeen") }
        println("TREATS rated good: ${good.size} of $treats: " + good.take(40).joinToString { "${it.name} ${it.rating!!.score}" }); assertTrue("${good.size} of $treats", good.size < treats * .02)
        assertTrue(Catalog.foods.filter { it.cat in Rater.UNRATED }.all { it.rating == null })
    }

    @Test fun groupsSugarAndSalt() {
        val milk = Nutri.of(Nu.KCAL to 62f, Nu.PROTEIN to 3.2f, Nu.CARB to 4.8f, Nu.SUGAR to 4.8f, Nu.FAT to 3.4f, Nu.SAT to 2.1f, Nu.SODIUM to 44f)
        assertEquals(Group.Dairy, Rater.group("Toned milk", null, milk)); assertEquals(Group.Food, Rater.group("Chocolate milk", null, milk))
        assertEquals(Group.Fats, Rater.group("Mustard oil", null, Nutri.of(Nu.KCAL to 900f, Nu.FAT to 100f))); assertEquals(Group.Fats, Rater.group("Peanut butter", null, Nutri.of(Nu.FAT to 50f, Nu.CARB to 20f)))
        assertEquals(Group.RedMeat, Rater.group("Mutton keema", null, milk)); assertEquals(Group.Food, Rater.group("Soya keema", null, milk)); assertEquals(Group.Food, Rater.group("Chicken keema", null, milk))
        assertEquals(Group.Produce, Rater.group("Apple", "Fruit", milk))
        // milk's own sugar is not added sugar; the same sugar in another drink is
        val plain = Rater.rate(milk, true, group = Group.Dairy)!!; val other = Rater.rate(milk, true)!!; println("MILK ${plain.score} as milk, ${other.score} as any drink"); assertTrue(plain.score > other.score + .5f)
        assertEquals(plain.score, plain.base + plain.parts.sumOf { it.points.toDouble() }.toFloat(), .15f)
        // a fried snack with 0 mg of sodium on its label does not score better for it
        val chips = arrayOf(Nu.KCAL to 540f, Nu.PROTEIN to 7f, Nu.CARB to 55f, Nu.SUGAR to 2f, Nu.FAT to 32f, Nu.SAT to 14f)
        val zero = Rater.rate(Nutri.of(*chips, Nu.SODIUM to 0f), false, pack = true)!!; val real = Rater.rate(Nutri.of(*chips, Nu.SODIUM to 650f), false, pack = true)!!
        assertTrue(zero.guessed); assertTrue("${zero.score} ${real.score}", zero.score <= real.score + .1f)
        // a light dessert that is mostly sugar is no everyday food
        val jelly = Rater.rate(Nutri.of(Nu.KCAL to 70f, Nu.PROTEIN to 1f, Nu.CARB to 16f, Nu.SUGAR to 15f, Nu.ADDED to 14f, Nu.FAT to 0f, Nu.SODIUM to 20f), false)!!
        assertTrue("jelly ${jelly.score}", jelly.score < 5); assertTrue(jelly.parts.any { it.label == "Mostly sugar" })
        // a recipe measured without salt gets a normal pinch unless you say otherwise
        val dal = Food("x1", "Dal", "", "Main dishes", false, "bowl", 150f, "S", Nutri.of(Nu.KCAL to 105f, Nu.PROTEIN to 5.6f, Nu.CARB to 13f, Nu.SUGAR to 1f, Nu.FIBRE to 3.2f, Nu.FAT to 3.6f, Nu.SAT to 1.2f, Nu.SODIUM to 8f))
        assertTrue(dal.rate(salt = 0f)!!.score > dal.rating!!.score); assertTrue(dal.rating!!.score > dal.rate(salt = 400f)!!.score)
    }
}
