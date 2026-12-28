package cvapps.startrack

import cvapps.startrack.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** "What should I eat now?" against the real food table. */
class SuggestTest {
    @Before fun load() { if (Catalog.foods.isEmpty()) File("src/main/assets/foods.tsv").useLines { Catalog.fill(it) } }

    private fun plan(kcal: Float, protein: Float) = Plan(kcal, protein, kcal * .55f / 4, kcal * .27f / 9, 2500, 1500f, kcal)
    private fun ate(s: String, meal: Meal) = Eaten.read(s).map { it.food!!.entry(it.amount, meal, 100) }
    private fun plate(eaten: List<Entry>, kcal: Float = 2000f, protein: Float = 65f, diet: Diet = Diet.All, avoid: Set<String> = emptySet(), fast: Boolean = false, day: Int = 100, often: Map<String, Int> = emptyMap(), lately: Set<String> = emptySet(), own: List<Pair<String, List<Entry>>> = emptyList()) = Plate(day, kcal, plan(kcal, protein), eaten, diet, avoid, often, lately, own, fast)
    private fun show(l: List<Idea>) = l.joinToString("\n") { "IDEA   ${"%.1f".format(it.score ?: 0f)} ${it.name}  =>  ${it.n[Nu.KCAL].toInt()} kcal, P ${it.n[Nu.PROTEIN].toInt()}, Na ${it.n[Nu.SODIUM].toInt()}, Fi ${it.n[Nu.FIBRE].toInt()}  | ${it.why}" }

    /** Every line of the menu is understood word for word, and says what is in it that people leave out. */
    @Test fun menuIsRead() {
        val must = listOf("bump" to Regex("""\b(sprouts|papaya)\b"""), "gluten" to Regex("""\b(roti|paratha|thepla|bread|upma|daliya|khakhra|puri|dhokla|sandwich|oats|dhokli|besan chilla|handvo|bhel)\b"""), "milk" to Regex("""\b(curd|milk|paneer|chaas|lassi|raita|kadhi|yogurt|kheer|protein shake|tea without|coffee without|khandvi|makhani|pongal|chicken tikka|oats|tomato soup|handvo)\b"""), "peanut" to Regex("""\b(peanuts?|poha|sabudana|samo khichdi|farali chivda|dhokli|bhel)\b"""), "nuts" to Regex("""\b(almonds?|walnuts?|dry fruits|makhana kheer|samo kheer)\b"""), "egg" to Regex("""\begg\b"""), "fish" to Regex("""\b(fish|prawns)\b"""), "soy" to Regex("""\bsoya\b"""))
        val bad = ArrayList<String>(); for ((text, parts, holds) in Suggest.check()) { val s = text.substringAfter('|')
            if (parts.size != s.count { it == ',' } + 1) bad += "$text: ${parts.size} parts"; parts.filter { !it.sure || it.food == null }.forEach { bad += "$text: \"${it.said}\" is ${it.food?.name}" }
            for ((k, r) in must) { val has = r.containsMatchIn(s.replace("jowar roti", "").replace("bajra roti", "").replace("makki roti", "").replace("rajgira roti", "").replace("rajgira puri", "").replace("kuttu puri", "")); if (has && k !in holds) bad += "$text: holds $k"; if (!has && k in holds) bad += "$text: does not hold $k?" } }
        assertTrue(bad.joinToString("\n"), bad.isEmpty()) }

    @Test fun looks() {
        fun run(t: String, p: Plate, m: Meal) { println("IDEA == $t, room ${Suggest.room(p, m).toInt()}"); println(show(Suggest.ideas(p, m).take(6))) }
        run("breakfast, nothing yet", plate(emptyList()), Meal.Breakfast)
        val b = ate("1 plate poha, tea", Meal.Breakfast); run("lunch after poha", plate(b), Meal.Lunch); run("lunch, veg, no milk", plate(b, diet = Diet.Veg, avoid = setOf("milk")), Meal.Lunch); run("snack after poha", plate(b + ate("3 roti, dal, sabzi, salad", Meal.Lunch)), Meal.Snacks)
        run("dinner after a salty day", plate(b + ate("1 plate pav bhaji, 1 packet chips, 1 packet maggi", Meal.Lunch), 2200f), Meal.Dinner); run("dinner 1400 kcal", plate(b + ate("1 roti, dal, sabzi, salad", Meal.Lunch), 1400f, 55f, Diet.Veg), Meal.Dinner)
        run("lunch with what I ate before", plate(b, own = listOf("You had this on Monday, 14 Dec" to ate("2 roti, undhiyu, 1 glass chaas", Meal.Lunch), "One of your saved meals" to ate("1 plate pav bhaji", Meal.Dinner))), Meal.Lunch); run("breakfast 1200, no milk", plate(emptyList(), 1200f, 50f, Diet.Veg, setOf("milk")), Meal.Breakfast); run("nothing left", plate(b + ate("1 plate chole bhature, 1 plate biryani, 2 gulab jamun", Meal.Lunch)), Meal.Dinner); run("empty log at dinner, 2800", plate(emptyList(), 2800f, 110f), Meal.Dinner)
        for (m in Meal.entries) run("vrat $m", plate(emptyList(), diet = Diet.Veg, fast = true), m) }

    /** Whatever the day was like: never over what is left by much, never what somebody leaves out, and always something for a normal day. */
    @Test fun ideasFit() { val days = listOf(emptyList(), ate("1 plate poha, tea", Meal.Breakfast), ate("1 plate poha, tea", Meal.Breakfast) + ate("3 roti, dal, sabzi, salad", Meal.Lunch), ate("1 plate pav bhaji, 1 packet chips", Meal.Lunch), ate("1 plate chole bhature, 1 plate biryani", Meal.Lunch))
        for (kcal in listOf(1200f, 1600f, 2000f, 2600f, 3200f)) for (diet in Diet.entries) for (avoid in listOf(emptySet(), setOf("milk"), setOf("gluten"), setOf("peanut", "nuts"))) for (fast in listOf(false, true)) for ((i, e) in days.withIndex()) for (m in Meal.entries) {
            val p = plate(e, kcal, kcal / 30, diet, avoid, fast); val room = Suggest.room(p, m); val l = Suggest.ideas(p, m); val at = "$kcal $diet $avoid fast=$fast day $i $m room $room"
            for (x in l) { val k = x.n[Nu.KCAL]; assertTrue("$at: ${x.name} $k", k <= maxOf(room * 1.15f, 120f) + 1); x.items.forEach { y -> assertTrue("$at: ${x.name}", Kind.fits(Catalog.byId(y.food)!!.kind, diet)) } }
            assertEquals(at, l.size, l.map { it.name }.toSet().size)
            if (room >= 150 && !fast && kcal <= 2600) assertTrue("$at: only ${l.size}", l.size >= 3); if (room >= 150 && fast && avoid.isEmpty() && kcal <= 2600) assertTrue("$at: only ${l.size}", l.size >= 2) } }

    /** Something eaten yesterday steps back, something eaten often comes forward, and your own meals are among the ideas. */
    @Test fun itKnowsYou() { val b = ate("1 plate poha, tea", Meal.Breakfast); val first = Suggest.ideas(plate(b), Meal.Lunch); val top = first[0].items.map { it.food }.toSet()
        val after = Suggest.ideas(plate(b, lately = top), Meal.Lunch); assertTrue(after[0].name != first[0].name)
        val mine = ate("2 roti, undhiyu, 1 glass chaas", Meal.Lunch); val with = Suggest.ideas(plate(b, own = listOf("You had this on Monday" to mine)), Meal.Lunch); assertTrue(show(with), with.take(3).any { it.own && it.why == "You had this on Monday" })
        assertEquals(Meal.Snacks, Suggest.next(plate(b + ate("3 roti, dal, sabzi, salad", Meal.Lunch)), Meal.Lunch)); assertEquals(Meal.Lunch, Suggest.next(plate(b), Meal.Lunch)) }
}
