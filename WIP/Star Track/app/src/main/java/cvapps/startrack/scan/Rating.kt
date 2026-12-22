package cvapps.startrack.scan

import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import kotlin.math.max
import kotlin.math.min

/** One thing worth knowing about a product. [level]: -2 serious, -1 watch it, 1 good. */
class Flag(val title: String, val detail: String, val level: Int, val nu: Nu? = null)
/** One line of the score's working. [points] is how much it moved the score, on the 0-10 scale. */
class Part(val label: String, val points: Float)
class Additive(val code: String, val name: String, val what: String, val limit: Boolean)
/** [base] is what a food with nothing for or against it would get: the parts add up from there to [score]. */
class Rating(val score: Float, val word: String, val line: String, val flags: List<Flag>, val parts: List<Part>, val guessed: Boolean = false, val base: Float = 8f)

/** What sort of food it is. A few numbers count differently for each, as they do in the 2023 Nutri-Score. */
enum class Group {
    Food,
    /** Oils, ghee, butter, nuts, seeds and nut butters: judged by how saturated their fat is, not by how much energy fat has. */
    Fats,
    /** Milk, curd, paneer and cheese: protein always counts, and milk's own sugar is not added sugar. */
    Dairy,
    /** Fruit, vegetables, dal and beans: their own sugar is not added sugar, and they earn points for what they are. */
    Produce,
    /** Mutton, lamb, beef and pork: protein wins at most 2 points back, as red meat is best kept down. */
    RedMeat }

/**
 * The 0-10 rating.
 *
 * Base: the public Nutri-Score method, 2023 version (energy, sugar, saturated fat and sodium cost points; fibre, protein and fruit or veg win
 * some back), per 100 g, turned into a smooth 0-10 scale. Then trans fat, what is in the ingredient list, and a dessert's share of added sugar
 * move it. High / medium marks use the UK traffic-light limits, and daily shares use FSSAI's reference day (2,000 kcal, 67 g fat,
 * 22 g saturated, 50 g added sugar, 2,000 mg sodium). On a [rate] with pack = true, a value the pack leaves out is replaced by a typical one,
 * and the rating says so.
 */
object Rater {
    private val SOLID = listOf(-12f to 10f, -4f to 9.2f, 0f to 8f, 3f to 7f, 7f to 5.6f, 11f to 4.4f, 16f to 3.2f, 21f to 2.2f, 27f to 1.2f, 36f to .2f)
    private val DRINK = listOf(-6f to 9.8f, 0f to 9f, 2f to 7.7f, 5f to 5.8f, 8f to 4.2f, 11f to 2.8f, 14f to 1.8f, 18f to .9f, 25f to .1f)
    private fun curve(t: List<Pair<Float, Float>>, x: Float): Float { if (x <= t.first().first) return t.first().second
        for (i in 1 until t.size) if (x <= t[i].first) { val (a, p) = t[i - 1]; val (b, q) = t[i]; return p + (q - p) * (x - a) / (b - a) }
        return t.last().second }
    /** [ya] at x <= [a], [yb] at x >= [b], a straight line between. */
    private fun ramp(x: Float, a: Float, b: Float, ya: Float, yb: Float) = if (x <= a) ya else if (x >= b) yb else ya + (yb - ya) * (x - a) / (b - a)

    /** Shelves whose foods are not rated: a pinch of masala or a scoop of protein is not eaten by the 100 g. */
    val UNRATED = setOf("Spices", "Supplements")
    private val PRODUCE = setOf("Fruit", "Vegetables", "Dal & beans")
    private val RED = Regex("""\b(mutton|lamb|goat|beef|pork|keema|kheema|gosht|bacon|ham|salami|sausages?|pepperoni|nihari|rogan|roghan|boti|laal maas)\b""")
    private val NOT_RED = Regex("""\b(chicken|murgh?|fish|prawns?|soya?|veg|mock)\b""")
    private val NUTS = Regex("""\b(oils?|ghee|vanaspati|margarine|butter|buttery|almonds?|badam|cashews?|kaju|walnuts?|akhrot|pistachios?|pista|peanuts?|groundnuts?|nuts|seeds?|chia|flax|makhana|hazelnuts?|pecans?|macadamia|mayonnaise|mayo|dressing)\b""")
    private val NOT_NUTS = Regex("""chocolate|choco|cookie|biscuit|\bmilk\b|drink|shake|chikki|\bbar\b|ice ?cream|cake|naan|chicken|paneer|masala|curry|paratha|toast|pav|bun\b|sandwich|halwa|ladoo|laddu|burfi|barfi|kulfi|sweet""")
    private val NUT_BUTTER = Regex("""(peanut|almond|cashew) butter""")
    private val DAIRY = Regex("""\b(milk|curd|dahi|yogh?urt|yoghourt|lassi|buttermilk|chaas|chhach|chaach|chhaas|paneer|cheese|mozzarella|cheddar|chhena|chenna|kefir|skyr|quark|ricotta)\b""")
    private val NOT_DAIRY = Regex("""chocolate|choco|cookie|biscuit|cake|ice ?cream|chips|puffs?|balls?|cheeslings|crackers?|straws?|horns?|souffle|toast|macaroni|pasta|pizza|sandwich|burger|naan|paratha|kofta|curry|masala|butter masala|pulao|pancake|soup|sauce|dip|bread|rusk|shake|coffee|tea\b|kheer|halwa|burfi|rabri|kulfi|peda|sweet|badam|kesar|flavou?r|condensed|milkmaid|whitener|coconut|soy|almond|oat""")
    /** Which [Group] a food is in, from its name, its shelf in the food list when it has one, and how much fat it has. */
    fun group(name: String, cat: String?, n: Nutri): Group { val s = name.lowercase(); val fat = n[Nu.FAT]
        return when {
            cat in PRODUCE -> Group.Produce
            cat == "Fats & oils" || cat == "Nuts & seeds" || fat >= 80 || NUT_BUTTER.containsMatchIn(s) || NUTS.containsMatchIn(s) && !NOT_NUTS.containsMatchIn(s) && fat >= 25 && n[Nu.CARB] <= 35 -> Group.Fats
            DAIRY.containsMatchIn(s) && !NOT_DAIRY.containsMatchIn(s) -> Group.Dairy
            RED.containsMatchIn(s) && !NOT_RED.containsMatchIn(s) -> Group.RedMeat
            else -> Group.Food } }

    private class Pts(val label: String, val v: Float)
    private fun sodium(salt: Float) = (salt / 90).let { if (it > 10) 10 + min(9f, (it - 10) * .25f) else it }
    /** @param n per 100 g or 100 ml  @param tags ingredient letters, see [tags]  @param serve grams or ml in one serving, for the daily shares  @param pack a packaged product, whose numbers may have gaps */
    fun rate(n: Nutri, drink: Boolean, tags: String = "", serve: Float? = null, avoid: List<String> = emptyList(), pack: Boolean = false, group: Group = Group.Food): Rating? {
        if (!n.has(Nu.KCAL) && listOf(Nu.SUGAR, Nu.SAT, Nu.SODIUM, Nu.FAT).count { n.has(it) } < 2) return null
        val fat = n[Nu.FAT]; val carb = n[Nu.CARB]; val kcal = n[Nu.KCAL]; val u = if (drink) "100 ml" else "100 g"
        // A pack that leaves out its salt must not score better for it, nor one with 0 mg on a fried or baked savoury snack. Typical amounts stand in.
        val gaps = ArrayList<String>(); fun or(x: Nu, name: String, gone: Boolean, usual: Float) = if (pack && gone) { gaps += name; usual } else n[x]
        val sat = or(Nu.SAT, "saturated fat", !n.has(Nu.SAT) && fat > 1 || n[Nu.SAT] == 0f && fat > 10, fat * .46f)
        val sweet = or(Nu.SUGAR, "sugar", !n.has(Nu.SUGAR) && !n.has(Nu.ADDED) && carb > 2, carb * if (drink) .99f else .26f)
        val salt = or(Nu.SODIUM, "sodium", !n.has(Nu.SODIUM) && fat <= 80 || n[Nu.SODIUM] == 0f && !drink && fat > 10 && carb > 25 && sweet <= 20,
            when { drink -> 14f; group == Group.Produce && sweet > 20 -> 20f; 'G' in tags -> 1000f; sweet > 20 -> 180f; fat > 10 && (carb > 25 || 'P' in tags) -> 640f; else -> 160f })
        // Sugar that is in the food itself (fruit, milk) counts for a third of what added sugar does. Without an added sugar line,
        // fruit and veg have none, and milk has its own up to what milk, curd or milk powder holds.
        val added: Float? = when { n.has(Nu.ADDED) -> n[Nu.ADDED]; group == Group.Produce && !pack -> 0f
            group == Group.Dairy -> max(0f, sweet - if (drink) 5.5f else if (kcal > 300) 40f else 6.5f); else -> null }
        val sugar = if (added != null) added + .35f * max(0f, sweet - added) else sweet
        val kj = kcal * 4.184f; val pure = group == Group.Fats && fat >= 80
        val neg = when {
            drink -> listOf(Pts("Energy", min(10f, kj / 30) * (if (n[Nu.PROTEIN] >= 2.5f) .25f else 1f)), Pts("Sugar", min(12f, sugar / 1.35f)), Pts("Saturated fat", min(10f, sat)), Pts("Sodium", min(10f, salt / 90)))
            // Energy from saturated fat, and the share of the fat that is saturated. An oil's energy is no news, so pure fats pay none for it.
            group == Group.Fats -> listOf(Pts("Energy", if (pure) 0f else min(10f, kj / 335) * .3f), Pts("Sugar", min(15f, sugar / 3.4f)),
                Pts("Saturated fat", min(10f, sat * 37 / 120) * (if (pure) .7f else 1f) + ramp(if (fat > 0) sat / fat * 100 else 0f, 10f, 70f, 0f, 10f)), Pts("Sodium", sodium(salt)))
            else -> listOf(Pts("Energy", min(10f, kj / 335)), Pts("Sugar", min(15f, sugar / 3.4f)), Pts("Saturated fat", min(10f, sat)), Pts("Sodium", sodium(salt)))
        }
        val cost = neg.sumOf { it.v.toDouble() }.toFloat()
        // Nutri-Score 2023 steps, made smooth: fibre wins 1 point at 3 g up to 5 at 7.4 g; protein 1 point for each 2.4 g up to 5, then 1 for each 2 g up to 7.
        val fibre = ((n[Nu.FIBRE] - 1.9f) / 1.1f).coerceIn(0f, 5f)
        val p = n[Nu.PROTEIN]; var protein = if (drink) min(4f, p) else if (p <= 12) p / 2.4f else min(7f, 5 + (p - 12) / 2)
        if (group == Group.RedMeat) protein = min(2f, protein)
        // Protein does not make up for a food that is bad on the other counts, except in milk, curd and cheese.
        protein *= when (group) { Group.Dairy -> 1f; Group.Fats -> ramp(cost, 7f, 11f, 1f, 0f); else -> ramp(cost, 9f, 13f, 1f, .25f) }
        val fruit = if (group == Group.Produce) 5f else 0f
        val curve = if (drink) DRINK else SOLID
        var score = curve(curve, cost - fibre - protein - fruit)

        // what each part did to the score, scaled so the lines add up from [base] to the score shown
        val parts = ArrayList<Part>(); val win = fibre + protein + fruit; val clean = curve(curve, -win); val lost = clean - score; val start = curve(curve, 0f)
        if (cost > 0) neg.filter { it.v > .15f }.forEach { parts += Part(it.label, -lost * it.v / cost) }
        if (win > .2f) listOf("Fibre" to fibre, "Protein" to protein, "Fruit, veg or pulses" to fruit).filter { it.second > .2f }.forEach { (l, x) -> parts += Part(l, (clean - start) * x / win) }
        val soft = if (score < 3) .6f else 1f
        fun off(label: String, by: Float) { val b = min(by * soft, score); if (b > .02f) { score -= b; parts += Part(label, -b) } }
        if (n[Nu.TRANS] > .15f) off("Trans fat", min(2f, n[Nu.TRANS] * 1.3f))
        if ('P' in tags && fat < 80) off("Palm oil", .3f)
        if ('M' in tags) off("Refined flour", .3f)
        if ('H' in tags) off("Syrups", .25f)
        if ('W' in tags) off("Sweeteners", if (drink) 2.4f else .4f)
        if ('C' in tags) off("Synthetic colours", .4f)
        if ('G' in tags) off("Flavour enhancers", .2f)
        if ('U' in tags && !drink) off("Ultra-processed", .3f)
        // Most of its energy from added sugar: a dessert, however light it is per 100 g (kheer, jelly, fruit in syrup).
        // It takes the score down as far as "Limit it" and no further: sugar per 100 g has already counted.
        val share = if (!drink && kcal > 0 && added != null) added * 4 / kcal else 0f
        if (share > .2f && score > 3) off("Mostly sugar", min(score - 3, ramp(share, .2f, .6f, 0f, 2f)))
        score = (Math.round(score.coerceIn(0f, 10f) * 10) / 10f)

        // ── flags ──
        val f = ArrayList<Flag>()
        fun day(x: Nu): String { val s = serve ?: return ""; val p = Math.round(n[x] * s / 100 / x.day * 100); return if (p < 1) "" else " One serving uses $p% of a day's limit." }
        fun amt(x: Nu) = "${fmt(n[x])} ${x.unit} per $u."
        fun mark(x: Nu, name: String, mid: Float, hi: Float) { if (!n.has(x)) return
            if (n[x] > hi) f += Flag("High $name", amt(x) + day(x), -2, x) else if (n[x] > mid) f += Flag("Medium $name", amt(x) + day(x), -1, x) }
        if (n[Nu.TRANS] >= .2f) f += Flag("Contains trans fat", amt(Nu.TRANS) + " Best kept as close to zero as you can.", -2, Nu.TRANS)
        mark(Nu.SODIUM, "sodium", if (drink) 120f else 200f, if (drink) 300f else 600f)
        mark(Nu.SAT, "saturated fat", if (drink) .75f else 1.5f, if (drink) 2.5f else 5f)
        if (n.has(Nu.ADDED) && n[Nu.ADDED] > .5f) mark(Nu.ADDED, "added sugar", if (drink) 2.5f else 3f, if (drink) 5f else 10f)
        else if (!n.has(Nu.ADDED)) mark(Nu.SUGAR, "sugar", if (drink) 2.5f else 5f, if (drink) 11.25f else 22.5f)
        if (fat < 80) mark(Nu.FAT, "total fat", if (drink) 1.5f else 8f, if (drink) 8.75f else 17.5f)
        if (!drink && kcal > 480 && group != Group.Fats) f += Flag("Energy dense", "${fmt(n[Nu.KCAL])} kcal per $u. Small portions add up fast.", -1, Nu.KCAL)
        if ('M' in tags) f += Flag("Refined flour (maida)", "Little fibre, and it raises blood sugar quickly.", -1)
        if ('P' in tags) f += Flag("Palm oil", "About half of it is saturated fat.", -1)
        if ('H' in tags) f += Flag("Sugar under other names", "Invert syrup, glucose syrup or maltodextrin is in the ingredients.", -1)
        if ('W' in tags) f += Flag("Sweeteners", "Contains non-sugar sweeteners. WHO advises against using them for weight control.", -1)
        if ('C' in tags) f += Flag("Synthetic colours", "Some of these need a warning label in Europe for effects on children's attention.", -1)
        if ('G' in tags) f += Flag("Flavour enhancers", "MSG or its relatives. Fine for most people, and a sign of heavy processing.", -1)
        if ('U' in tags) f += Flag("Ultra-processed", "Made with ingredients you would not find in a kitchen.", -1)
        val pk = n[Nu.PROTEIN] * 4 / max(1f, n[Nu.KCAL])
        if (n[Nu.PROTEIN] >= 10 && pk > .12f || drink && n[Nu.PROTEIN] >= 3) f += Flag("Good protein", amt(Nu.PROTEIN), 1, Nu.PROTEIN)
        if (n[Nu.FIBRE] >= 6) f += Flag("High fibre", amt(Nu.FIBRE), 1, Nu.FIBRE) else if (n[Nu.FIBRE] >= 3) f += Flag("Source of fibre", amt(Nu.FIBRE), 1, Nu.FIBRE)
        if (n.has(Nu.SODIUM) && n[Nu.SODIUM] <= 120 && !drink) f += Flag("Low sodium", amt(Nu.SODIUM), 1, Nu.SODIUM)
        if (n.has(Nu.ADDED) && n[Nu.ADDED] < .5f && 'W' !in tags) f += Flag("No added sugar", if (n[Nu.SUGAR] > 1) "Its ${fmt(n[Nu.SUGAR])} g of sugar is its own." else "None listed on the label.", 1, Nu.ADDED)
        if (n.has(Nu.SAT) && n[Nu.SAT] <= 1.5f && !drink && fat > 0) f += Flag("Low saturated fat", amt(Nu.SAT), 1, Nu.SAT)
        if (gaps.isNotEmpty()) f += Flag("Not all of it is on the label", gaps.joinToString(" and ").replaceFirstChar { it.uppercase() } + (if (gaps.size > 1) " are" else " is") + " missing or cannot be right. The score uses a typical amount instead.", -1)
        avoid.forEach { f.add(0, Flag("Contains $it", "You asked to be warned about this.", -2)) }
        return Rating(score, word(score), line(score), f.sortedBy { it.level }, parts.sortedBy { it.points }, gaps.isNotEmpty(), start)
    }

    fun word(s: Float) = when { s >= 8 -> "Stellar"; s >= 6.5f -> "Good"; s >= 5 -> "Okay"; s >= 3 -> "Limit it"; else -> "Red alert" }
    private fun line(s: Float) = when { s >= 8 -> "Eat it as often as you like."; s >= 6.5f -> "A solid everyday choice."; s >= 5 -> "Fine now and then, watch the portion."; s >= 3 -> "An occasional treat, not a habit."; else -> "Keep this one rare and small." }
    fun fmt(v: Float): String = if (v >= 1000) "%,d".format(Math.round(v)) else if (v >= 100 || v == Math.floor(v.toDouble()).toFloat()) Math.round(v).toString() else if (v >= 1) "%.1f".format(v).removeSuffix(".0") else "%.2f".format(v).trimEnd('0').trimEnd('.').ifEmpty { "0" }

    // ── ingredients ────────────────────────────────────────────────────────────────────────────────────
    private val TAG = listOf(
        'P' to Regex("palm|palmolein"), 'M' to Regex("maida|refined wheat flour|refined flour"), 'G' to Regex("""\b6(2[0-9]|3[0-5])\b|glutamate|flavou?r enhancer"""),
        'C' to Regex("""\b1(02|10|22|24|27|29|32|33|43|55)\b|tartrazine|sunset yellow|synthetic (food )?colou?r"""), 'W' to Regex("""\b9(50|51|52|54|55|60|61|65|67|68)\b|sucralose|aspartame|acesulfame|steviol|stevia|maltitol|non-?caloric sweetener"""),
        'H' to Regex("invert|glucose syrup|corn syrup|liquid glucose|dextrose|maltodextrin|fructose syrup"))
    /** Letters for what is in the ingredient list: P palm oil, M maida, G flavour enhancer, C synthetic colour, W sweetener, H syrups, U ultra-processed. */
    fun tags(ingredients: String?): String { val t = ingredients?.lowercase()?.replace(Regex("\\s+"), " ") ?: return ""; val s = TAG.filter { it.second.containsMatchIn(t) }.map { it.first }.joinToString("")
        val markers = listOf("emulsifier", "flavour", "flavor", "colour (", "stabili", "humectant", "raising agent", "hydrolysed", "isolate", "thickener", "modified starch", "artificial", "nature identical", "anticaking", "acidity regulator").count { it in t }
        return if (s.any { it in "GCWH" } && markers >= 1 || markers >= 2) s + "U" else s }

    private val ADD = listOf(
        Additive("621", "MSG", "Flavour enhancer", true), Additive("627", "Disodium guanylate", "Flavour enhancer", true), Additive("631", "Disodium inosinate", "Flavour enhancer, can come from meat or fish", true), Additive("635", "Disodium ribonucleotides", "Flavour enhancer", true),
        Additive("102", "Tartrazine", "Yellow colour", true), Additive("110", "Sunset yellow", "Orange colour", true), Additive("122", "Carmoisine", "Red colour", true), Additive("124", "Ponceau 4R", "Red colour", true), Additive("129", "Allura red", "Red colour", true), Additive("133", "Brilliant blue", "Blue colour", true), Additive("120", "Cochineal", "Red colour made from insects", true),
        Additive("150", "Caramel colour", "Brown colour", true), Additive("100", "Turmeric extract", "Yellow colour", false), Additive("160", "Carotenes or paprika", "Natural orange colour", false), Additive("171", "Titanium dioxide", "White colour, banned in EU food", true),
        Additive("200", "Sorbic acid", "Preservative", false), Additive("202", "Potassium sorbate", "Preservative", false), Additive("211", "Sodium benzoate", "Preservative", true), Additive("220", "Sulphur dioxide", "Preservative, can trigger asthma", true), Additive("223", "Metabisulphite", "Preservative, can trigger asthma", true), Additive("250", "Sodium nitrite", "Preservative in cured meat", true), Additive("282", "Calcium propionate", "Bread preservative", false),
        Additive("319", "TBHQ", "Keeps oil from going rancid", true), Additive("320", "BHA", "Keeps oil from going rancid", true), Additive("321", "BHT", "Keeps oil from going rancid", true), Additive("322", "Lecithin", "Emulsifier", false), Additive("330", "Citric acid", "Sourness", false), Additive("331", "Sodium citrate", "Acidity control", false), Additive("338", "Phosphoric acid", "Sourness in colas", true), Additive("296", "Malic acid", "Sourness", false), Additive("300", "Vitamin C", "Antioxidant", false),
        Additive("407", "Carrageenan", "Thickener from seaweed", true), Additive("412", "Guar gum", "Thickener", false), Additive("415", "Xanthan gum", "Thickener", false), Additive("440", "Pectin", "Thickener from fruit", false), Additive("451", "Triphosphates", "Holds moisture, adds phosphate", true), Additive("471", "Mono- and diglycerides", "Emulsifier", false), Additive("472", "DATEM", "Dough emulsifier", false), Additive("481", "Sodium stearoyl lactylate", "Dough emulsifier", false),
        Additive("500", "Baking soda", "Raising agent", false), Additive("501", "Potassium carbonate", "Acidity control", false), Additive("503", "Ammonium bicarbonate", "Raising agent", false), Additive("508", "Potassium chloride", "Thickener", false), Additive("551", "Silica", "Keeps powder flowing", false),
        Additive("950", "Acesulfame K", "Sweetener", true), Additive("951", "Aspartame", "Sweetener", true), Additive("955", "Sucralose", "Sweetener", true), Additive("960", "Stevia", "Sweetener from a plant", false), Additive("965", "Maltitol", "Sweetener, can upset the stomach", true), Additive("1101", "Protease", "Flour enzyme", false), Additive("1422", "Modified starch", "Thickener", false), Additive("1442", "Modified starch", "Thickener", false))
    fun additives(ingredients: String?): List<Additive> { val t = ingredients ?: return emptyList(); val seen = Regex("""(?<![\d.])(\d{3,4})(?=\s*[a-e]?\b|\s*\()(?!\s*(g|mg|ml|kcal|%))""", RegexOption.IGNORE_CASE).findAll(t).map { it.groupValues[1] }.toSet(); return ADD.filter { it.code in seen }.sortedByDescending { it.limit } }

    val ALLERGENS = linkedMapOf("milk" to "milk|whey|casein|butter|ghee|cream|cheese|curd", "gluten" to "wheat|maida|gluten|barley|semolina|suji|rye|\\boats?\\b", "soy" to "soy|soya", "peanut" to "peanut|groundnut", "nuts" to "cashew|almond|pista|walnut|hazelnut|\\bnuts?\\b", "egg" to "\\begg", "fish" to "\\bfish|prawn|crustacean|shrimp", "sesame" to "sesame|\\btil\\b", "mustard" to "mustard", "gelatin" to "gelatin", "meat" to "\\b(chicken|mutton|beef|pork|meat|bacon|lard|animal fat)\\b")
    fun allergens(t: String?): List<String> { val s = t?.lowercase() ?: return emptyList(); return ALLERGENS.filter { (_, r) -> Regex(r).containsMatchIn(s) }.keys.toList() }
}
