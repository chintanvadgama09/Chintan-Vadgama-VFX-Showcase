package cvapps.startrack.data

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Something to eat now, ready to be logged. [own] means it is a meal you ate before, or saved. */
class Idea(val name: String, val items: List<Entry>, val why: String, val own: Boolean = false) {
    val n = items.fold(Nutri.EMPTY) { s, e -> s + e.n }
    val score get() = Suggest.rated(items)
}

/** What the ideas are made from. [often] is how many times a food was eaten in the last two months, [lately] what was eaten today and yesterday, [own] meals from the log and saved ones with a word about each. [fast] means only what is eaten on a vrat day. */
class Plate(val day: Int, val goal: Float, val plan: Plan, val eaten: List<Entry>, val diet: Diet, val avoid: Set<String> = emptySet(), val often: Map<String, Int> = emptyMap(), val lately: Set<String> = emptySet(), val own: List<Pair<String, List<Entry>>> = emptyList(), val fast: Boolean = false)

/** "What should I eat now?" Whole Indian meals that fit what is left of the day: calories first, then protein, salt, added sugar and saturated fat. */
object Suggest {
    /** Below this there is no room for a meal, only for something light. */
    const val LIGHT = 90f

    /** The meal to think about: the one of this hour, or the next one when it is eaten already. */
    fun next(p: Plate, now: Meal): Meal = Meal.entries.firstOrNull { it >= now && had(p, it) < p.goal * it.share * .6f } ?: Meal.entries.last()
    private fun had(p: Plate, m: Meal) = p.eaten.fold(0f) { s, e -> if (e.meal == m) s + e.n[Nu.KCAL] else s }

    /** The part of what is left that [meal] can have, when the meals after it that are not logged yet get theirs. */
    private fun part(p: Plate, meal: Meal) = meal.share / Meal.entries.filter { it == meal || it > meal && p.eaten.none { e -> e.meal == it } }.fold(0f) { s, m -> s + m.share }
    /** The calories [meal] can have. Never much more than such a meal usually gets, so an empty log does not turn dinner into a whole day. */
    fun room(p: Plate, meal: Meal): Float { val left = p.goal - p.eaten.fold(0f) { s, e -> s + e.n[Nu.KCAL] }; val had = had(p, meal)
        return min(min((left + had) * part(p, meal) - had, p.goal * max(meal.share * 1.35f, .14f)), left) }

    fun rated(l: List<Entry>): Float? { var s = 0f; var w = 0f; for (e in l) e.score?.let { val k = max(e.n[Nu.KCAL], 20f); s += it * k; w += k }; return if (w > 0) s / w else null }

    /** One line of [MENU], read. [at] is the food whose number may change, from [from] to [to]. */
    private class Dish(val meals: String, val text: String, val parts: List<Bite>, val holds: Set<String>, val at: Int, val from: Float, val to: Float, val step: Float, val range: String)
    @Volatile private var menu: Pair<List<Food>, List<Dish>>? = null
    private val RANGE = Regex("""(\d*\.?\d+)-(\d*\.?\d+)""")
    private val HOLDS = mapOf('m' to "milk", 'g' to "gluten", 'p' to "peanut", 'n' to "nuts", 's' to "soy", 'e' to "egg", 'f' to "fish", 'x' to "sesame", /** What the library says to leave out in a pregnancy. */ 'b' to "bump")
    private fun menu(): List<Dish> { val all = Catalog.foods; menu?.let { if (it.first === all) return it.second }
        val l = MENU.lines().mapNotNull { s -> val f = s.split('|'); if (f.size < 3) return@mapNotNull null
            val r = RANGE.find(f[1]); val from = r?.groupValues?.get(1)?.toFloat() ?: 0f; val to = r?.groupValues?.get(2)?.toFloat() ?: 0f
            Dish(f[0], f[1], Eaten.read(if (r != null) f[1].replaceRange(r.range, Nutri.trim(from)) else f[1]), f[2].mapNotNull { HOLDS[it] }.toSet(), if (r == null) -1 else f[1].substring(0, r.range.first).count { it == ',' }, from, to, if (from < 1f) .5f else 1f, r?.value ?: "") }
        menu = all to l; return l }

    /** Roti, rice and the like, and what comes with every meal: they do not make two meals the same. */
    private val PLAIN = setOf("ASC096", "e298", "e32", "e33", "ASC150", "u20045", "u18075", "u1116", "e53", "e340", "e336", "ASC387", "ASC386", "ASC277", "u1174", "e352", "ASC167")
    private fun mains(l: List<Entry>) = l.map { it.food }.filter { it !in PLAIN }.toSet().ifEmpty { l.map { it.food }.toSet() }

    /** The best ideas for [meal], the best one first and no two alike in a row. */
    fun ideas(p: Plate, meal: Meal, limit: Int = 12): List<Idea> {
        val now = p.eaten.fold(Nutri.EMPTY) { s, e -> s + e.n }; val room = room(p, meal); val part = part(p, meal)
        class Try(val name: String, val items: List<Entry>, val old: String?, val worth: Float) { val main = mains(items); val staple = items.map { it.food }.filter { it in PLAIN }.toSet() }
        // With next to nothing left, only the light things make sense, whatever the meal.
        val all = ArrayList<Try>(); val letters = if (room < LIGHT) "S" else if (room < 260f) "S" + meal.label[0] else meal.label.take(1)
        fun add(name: String, items: List<Entry>, old: String? = null) { if (all.any { it.name == name }) return; val w = worth(p, now, items, room, part, meal) ?: return; val m = mains(items)
            val known = min(.12f, m.sumOf { p.often[it] ?: 0 } * .03f); val again = min(.3f, m.count { it in p.lately } * .16f)
            // A little of a different order every day.
            val luck = ((name.hashCode() * 31 + p.day * 7919).mod(1000) / 1000f - .5f) * .08f
            all += Try(name, items, old, w + known - again + luck) }
        for (d in menu()) { if (letters.none { it in d.meals } || (if (p.fast) 'V' !in d.meals && 'v' !in d.meals else 'v' in d.meals)) continue
            if (d.holds.any { it in p.avoid } || d.parts.any { it.food == null || !Kind.fits(it.food.kind, p.diet) }) continue
            fun items(c: Float) = d.parts.mapIndexed { i, b -> val x = if (i == d.at) b.with(count = c) else b; x.food!!.entry(x.amount, meal, p.day) }
            if (d.at < 0) add(d.text, items(0f)) else { var c = d.from; var best = c; var off = Float.MAX_VALUE
                while (c <= d.to) { val k = items(c).fold(0f) { s, e -> s + e.n[Nu.KCAL] }; val o = if (room > 0 && k <= room * 1.12f) abs(ln(k / room)) else 50f + k; if (o < off) { off = o; best = c }; c += d.step }
                add(d.text.replace(d.range, half(best)), items(best)) } }
        if (!p.fast) p.own.filter { (_, l) -> l.isNotEmpty() && (l[0].meal == meal || l[0].meal.share > .28f && meal.share > .28f) }.distinctBy { (_, l) -> mains(l) }.forEach { (why, l) -> add(names(l), l.map { it.with(id = 0, day = p.day, meal = meal, gid = "") }, why) }
        val out = ArrayList<Idea>(); val chosen = ArrayList<Try>(); val used = ArrayDeque<Char>()
        while (out.size < limit && all.isNotEmpty()) { val last = chosen.takeLast(5)
            // Something you ate before is always among the first three, if there is anything.
            val from = if (out.size == 2 && out.none { it.own }) all.filter { it.old != null }.ifEmpty { all } else all
            val t = from.maxBy { t -> t.worth - last.sumOf { o -> (if (o.main.any { it in t.main }) .3 else 0.0) + (if (o.staple == t.staple) .05 else 0.0) + (if (t.old != null && o.old != null) .12 else 0.0) }.toFloat() }
            all -= t; chosen += t
            val r = reasons(p, now, t.items, t.main, room, meal); val why = t.old ?: (r.firstOrNull { it.first !in used } ?: r[0]).also { used += it.first; if (used.size > 2) used.removeFirst() }.second
            out += Idea(said(t.name), t.items, why, t.old != null) }
        return out }

    /** Null when it does not fit at all. */
    private fun worth(p: Plate, now: Nutri, items: List<Entry>, room: Float, part: Float, meal: Meal): Float? {
        val n = items.fold(Nutri.EMPTY) { s, e -> s + e.n }; val k = n[Nu.KCAL]; if (k <= 0f) return null
        if (room < LIGHT) { if (k > 120f) return null } else if (k > room * 1.15f || k < room * (if (meal == Meal.Snacks) .3f else .5f)) return null
        val fit = if (room < LIGHT) 1f - k / 240f else (1f - abs(ln(k / room)) / .7f).coerceIn(0f, 1f)
        val want = ((p.plan.protein - now[Nu.PROTEIN]) * part).coerceIn(5f, 45f)
        var bad = 0f; for (u in listOf(Nu.SODIUM, Nu.ADDED, Nu.SAT)) bad += max(0f, (now[u] + n[u]) / u.day - 1f) * 1.6f + max(0f, n[u] / u.day - .4f) * .8f
        return .28f * fit + .24f * min(1f, n[Nu.PROTEIN] / want) + .38f * (rated(items) ?: 5f) / 10f + .1f * min(1f, n[Nu.FIBRE] / 8f) - bad }

    /** What speaks for it, the best reason first. The letter tells one kind of reason from another. */
    private fun reasons(p: Plate, now: Nutri, items: List<Entry>, main: Set<String>, room: Float, meal: Meal): List<Pair<Char, String>> = buildList {
        val n = items.fold(Nutri.EMPTY) { s, e -> s + e.n }; val left = p.plan.protein - now[Nu.PROTEIN]; val pro = n[Nu.PROTEIN]
        if (left > 10 && pro >= max(6f, min(left * .3f, 18f))) add('p' to if (pro > left * .95f) "All the protein you still need today" else "${pro.roundToInt()} g of the ${left.roundToInt()} g protein you still need")
        if (now[Nu.SODIUM] > Nu.SODIUM.day * .75f && n[Nu.SODIUM] < 500) add('s' to "Easy on salt, which you had a lot of today")
        if (now[Nu.ADDED] > Nu.ADDED.day * .5f && n[Nu.ADDED] < 1) add('a' to "No added sugar, after a sweet day")
        if (n[Nu.FIBRE] >= 7) add('f' to "${n[Nu.FIBRE].roundToInt()} g fibre, out of 30 g a day")
        if (main.any { (p.often[it] ?: 0) >= 4 }) add('o' to "You eat this often")
        if (room >= LIGHT) add('k' to "Fits the ${(room / 10).roundToInt() * 10} kcal for ${if (meal == Meal.Snacks) "a snack" else meal.label.lowercase()}") else add('k' to "Only ${n[Nu.KCAL].roundToInt()} kcal")
        rated(items)?.let { if (it >= 7f) add('r' to "One of the healthier choices") } }

    private fun half(c: Float) = if (c % 1f == 0f) Nutri.trim(c) else (if (c < 1f) "" else c.toInt().toString()) + "\u00bd"
    private fun names(l: List<Entry>) = l.sortedByDescending { it.n[Nu.KCAL] }.map { it.name.substringBefore(',').substringBefore(" (").trim() }.distinct().let { if (it.size > 4) it.take(4) + "more" else it }.joinToString(", ")
    /** "2 roti, dal, salad" to "2 roti, dal and salad". */
    private fun said(s: String) = s.replaceFirstChar { it.uppercase() }.let { val i = it.lastIndexOf(", "); if (i < 0) it else it.substring(0, i) + " and " + it.substring(i + 2) }

    /** Reads every line, for the test. */
    internal fun check(): List<Triple<String, List<Bite>, Set<String>>> = menu().map { Triple("${it.meals}|${it.text}", it.parts, it.holds) }

    /** For which meals (Breakfast, Lunch, Snacks, Dinner; V also on a vrat day, v only then) | what, as you would say it, where "1-4" is changed to fit | what is in it that somebody may leave out: Milk, Gluten, Peanut, Nuts, Soy, Egg, Fish. */
    private const val MENU = """B|1 plate poha, curd|mp
B|1 plate poha, sprouts chaat|pb
B|1 plate upma, 1 glass chaas|gm
BD|2-5 idli, sambar, coconut chutney|
BD|1-4 dosa, sambar, coconut chutney|
B|1-3 uttapam, sambar|
BD|1-3 besan chilla, curd|gm
BD|1-2 moong chilla, green chutney|
B|1 paneer chilla, green chutney|m
B|2-5 thepla, curd|gm
B|1-2 methi paratha, curd|gm
B|1-2 aloo paratha, curd|gm
B|1 bowl oats, banana, 10 almonds|gmn
B|1 bowl daliya, 1 glass milk|gm
B|2-3 boiled egg, 2 slice brown bread|ge
B|2-3 egg omelette, 2 slice brown bread|ge
B|2 egg bhurji, 1-3 roti|ge
B|paneer bhurji, 1-3 roti|gm
B|1 cup greek yogurt, banana, 1 handful dry fruits|mn
B|2 slice brown bread, 1 spoon peanut butter, banana|gp
B|2 khakhra, 1 glass milk, banana|gm
B|1 bowl pongal, sambar|m
B|sprouts chaat, 1 glass milk|mb
B|3-5 piece dhokla, 1 glass milk|gm
BS|1 glass protein shake, banana|m
B|1 sandwich, 1 glass milk|gm
LD|1-4 roti, dal, sabzi, salad|g
LD|1-4 roti, moong dal, aloo palak, curd|gm
LD|1-4 roti, bhindi, dal, 1 glass chaas|gm
LD|1-4 roti, aloo gobi, dal, curd|gm
LD|1-4 roti, cabbage sabzi, dal, salad|g
LD|1-4 roti, palak paneer, salad|gm
LD|1-4 roti, matar paneer, salad|gm
LD|1-4 roti, paneer bhurji, salad|gm
LD|1-4 roti, kadai paneer, salad|gm
LD|1-4 roti, soya chunks sabzi, curd|gms
LD|1-4 roti, chole, salad, 1 glass chaas|gm
LD|1-4 roti, kala chana, curd|gm
LD|1-4 roti, lobia, salad|g
LD|1-4 roti, mushroom sabzi, dal|g
LD|1-4 roti, moong, kadhi, salad|gm
LD|1-4 roti, baingan bharta, dal, salad|g
LD|1-4 roti, dal makhani, salad|gm
LD|1-3 bajra roti, baingan bharta, 1 glass chaas|m
LD|1-3 bajra roti, sev tamatar, 1 glass chaas|m
LD|1-4 jowar roti, dal, sabzi, salad|
LD|1-2 makki roti, sarson saag, 1 glass chaas|m
L|undhiyu, 1-4 roti, 1 glass chaas|gm
LD|.5-2 katori rice, rajma, salad, curd|m
LD|.5-2 katori rice, dal, sabzi, salad|
L|.5-2 katori rice, sambar, beans poriyal, curd|m
LD|.5-2 katori rice, kadhi, bhindi|m
LD|.5-2 katori rice, chole, salad|
L|1 plate veg pulao, raita, salad|m
L|1 plate veg biryani, raita|m
L|1 bowl curd rice, beans poriyal|m
L|1 bowl sambar rice, salad, papad|
LD|1 bowl khichdi, kadhi, salad|m
LD|1 bowl khichdi, curd, papad|m
LD|1 bowl masala khichdi, 1 glass chaas|m
LD|1 bowl dal dhokli, salad|gp
D|1 bowl daliya, curd|gm
D|1 bowl vegetable soup, 2 slice brown bread, 100 g paneer|gm
D|1 bowl tomato soup, 6 piece paneer tikka|m
LD|1-4 roti, egg curry, salad|ge
LD|.5-2 katori rice, egg curry, salad|e
LD|1-4 roti, 2 egg bhurji, salad|ge
LD|1-4 roti, chicken curry, salad|g
LD|.5-2 katori rice, chicken curry, salad|
LD|1-4 roti, 1 piece grilled chicken, salad, curd|gm
LD|1-4 roti, 6 piece chicken tikka, salad|gm
LD|.5-2 katori rice, fish curry, salad|f
LD|1-4 roti, keema, salad|g
LD|.5-2 katori rice, prawns, sabzi|f
S|1 handful roasted chana|
S|1 cup green tea, 1 handful roasted chana|
S|sprouts chaat|b
S|chana chaat|
SV|1 bowl makhana|
SV|1 apple, 10 almonds|n
SV|1 guava|
SV|1 orange|
SV|1 katori papaya|b
SV|1 katori watermelon|
SV|1 katori pomegranate|
SV|1 banana, 1 glass milk|m
SV|1 katori curd, 1 banana|m
S|fruit chaat|
S|1 glass chaas|m
S|1-2 boiled egg|e
S|2-4 piece dhokla|g
S|1 boiled corn|
S|1 cup tea without sugar, 2 khakhra|gm
S|1 cup coffee without sugar, 2 walnuts|mn
SV|1 glass coconut water, 2 dates|
SV|1 handful dry fruits|n
SV|1 handful peanuts|p
SV|1 cup greek yogurt, 1 spoon honey|m
SV|1 glass milk, 2 dates|m
S|1 bowl tomato soup|m
S|1 bowl vegetable soup|
S|1 plate bhel|gp
SV|1 sweet potato|
S|6 piece paneer tikka|m
SV|100 g paneer, 1 cucumber|m
S|1 cucumber, 1 carrot|
SV|1 cucumber|
S|1 bowl popcorn|
S|1 glass salted lassi|m
S|6 piece khandvi|m
S|1 slice handvo, green chutney|gm
S|2 slice brown bread, 1 spoon peanut butter|gp
S|6 piece chicken tikka|m
BLDv|1-2 katori sabudana khichdi, curd|mp
BSv|2-4 sabudana vada, curd|mp
LDv|2-6 rajgira puri, vrat aloo, curd|m
LDv|1-4 rajgira roti, vrat aloo, curd|m
LDv|1-2 bowl samo khichdi, curd|mp
LDv|2-6 kuttu puri, vrat aloo, curd|m
LDv|100 g paneer, vrat aloo, curd|m
LDv|1-2 sweet potato, curd, 1 handful peanuts|mp
BDv|makhana kheer, 1 banana|mn
BLDv|fruit salad, 1 glass milk, 10 almonds|mn
Bv|1 banana, 1 glass milk, 1 handful dry fruits|mn
Sv|1 handful farali chivda, 1 glass milk|mp
Sv|samo kheer|mn
B|1 plate poha|p
B|1 plate upma|g
B|1-4 idli, sambar|
B|1-3 besan chilla, green chutney|g
B|sprouts chaat|b
B|1 banana, 10 almonds|n
B|2 slice brown bread, 1 spoon peanut butter|gp
B|1 cup tea without sugar, 2-4 khakhra|gm
B|1 plate poha, 1 glass milk, banana, 10 almonds|mpn
B|2-5 idli, 2 medu vada, sambar, coconut chutney|
B|1-3 aloo paratha, curd, 1 glass milk|gm
B|3 egg omelette, 4 slice brown bread, 1 glass milk|gme
B|1 bowl oats, banana, 1 handful dry fruits, 1 glass milk|gmn
B|2-6 thepla, curd, banana|gm
LD|2-4 roti, dal, bhindi, 1 katori rice, curd|gm
LD|2-4 roti, gujarati dal, sabzi, 1 katori rice, 1 glass chaas|gm
LD|2-4 roti, rajma, 1 katori rice, curd, salad|gm
LD|2-4 roti, moong, kadhi, 1 katori rice, salad|gm
LD|2-4 roti, palak paneer, dal, 1 katori rice, salad|gm
LD|2-4 roti, soya chunks sabzi, dal, 1 katori rice, salad|gs
LD|2-4 roti, chole, 1 katori rice, curd, salad|gm
LD|2-4 roti, chicken curry, 1 katori rice, salad|g
LD|2-4 roti, egg curry, dal, 1 katori rice, salad|ge
LD|2-4 roti, fish curry, 1 katori rice, salad|gf"""
}
