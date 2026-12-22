package cvapps.startrack.data

import android.content.Context
import cvapps.startrack.scan.Rater
import java.util.concurrent.ConcurrentHashMap

/** Something you can eat. [n] is always per 100 g, or per 100 ml when [ml] is set. */
class Food(val id: String, val name: String, val alt: String, val cat: String, val ml: Boolean, val serving: String, val grams: Float, val flags: String, val n: Nutri,
           val brand: String = "", val barcode: String? = null, val ingredients: String? = null, val made: Long = 0) {
    val mine get() = id.startsWith("m"); val packaged get() = id.startsWith("p") || mine
    val u get() = if (ml) "ml" else "g"
    /** The recipe was measured without table salt, so its sodium is too low until you say how salty it was. */
    val unsalted get() = 'S' in flags
    val source get() = when { mine -> "Your database"; id.startsWith("p") -> "Open Food Facts"; id.startsWith("u") -> "USDA FoodData Central"; id.startsWith("e") -> "Typical values"; else -> "Indian Nutrient Databank" + (if ('O' in flags) ", frying oil corrected" else "") + (if ('D' in flags) ", cooking water added" else "") }
    val tags get() = flags.filter { it in "PMGCWHU" }
    val group by lazy(LazyThreadSafetyMode.NONE) { Rater.group("$name $alt", cat, n) }
    /** Null for a masala or a supplement. [salt] is mg per 100 g put on an unsalted recipe: 240 is a normally salted dish. */
    fun rate(avoid: List<String> = emptyList(), salt: Float = 240f) = if (cat in Rater.UNRATED) null else Rater.rate(if (unsalted) n.with(Nu.SODIUM, n[Nu.SODIUM] + salt) else n, ml, tags, grams, avoid, packaged, group)
    val rating by lazy(LazyThreadSafetyMode.NONE) { rate() }
    /** 0 vegetarian, 1 has egg, 2 meat or fish. Null when the name cannot tell: a cake may hold egg, and a pack has its own mark. */
    val kind: Int? by lazy(LazyThreadSafetyMode.NONE) { Kind.of("$name $alt", packaged) }
    fun key() = "$name $alt $brand"
    fun with(id: String = this.id, name: String = this.name, brand: String = this.brand, cat: String = this.cat, ml: Boolean = this.ml, serving: String = this.serving, grams: Float = this.grams, n: Nutri = this.n, flags: String = this.flags, barcode: String? = this.barcode, ingredients: String? = this.ingredients, made: Long = this.made) =
        Food(id, name, alt, cat, ml, serving, grams, flags, n, brand, barcode, ingredients, made)
}

/** Tells vegetarian food from egg, and from meat and fish, by name. It says nothing when in doubt, because a wrong green dot is worse than none. */
object Kind {
    private val MEAT = Regex("""\b(chicken|mutton|fish|prawns?|shrimps?|crab|lobster|keema|kheema|minced?|meat|meatballs?|beef|pork|ham|bacon|sausages?|salami|lamb|murgh?|gosht|goat(?! (milk|cheese))|tuna|salmon|sardines?|mackerel|rohu|hilsa|pomfret|surmai|bangda|squid|oysters?(?! mushroom)|turkey|duck|pepperoni|nihari|haleem|paya|laal maas|anchov(y|ies)|carp|cod|catla|katla|bombil|gelatine?|machh?li|hot dogs?)\b""")
    private val EGG = Regex("""\b(eggs?|eggnog|anda|omelett?e?s?|omlette|frittata|mayonnaise|meringue|quiche|french toast)\b""")
    private val NO_EGG = Regex("""\b(without eggs?|eggless|no egg|veg(etarian)? mayonnaise)\b"""); private val MOCK = Regex("""\b(soya?|mock|vegetarian|vegeterian)\b""")
    private val UNSURE = Regex("""\b(cakes?|pastr\w*|muffins?|brownies?|cookies?|souffl\w*|mousse|pancakes?|custard|puddings?|eclairs?|dough?nuts?|waffles?|trifle|tarts?|pies?|pizza|burger|noodles?|pasta|macaroni|spaghetti|lasagne|batter|ice cream|jelly|marshmallows?|stock|consomme|broth|clear soup|caesar|kebabs?|kababs?|biryani|dressing|sponge|swiss roll|cupcakes?|gateau|icing|tiramisu|croquettes?|cutlets?|wine|spread|roll|dhansak|vindaloo)\b"""); private val PLAIN = Regex("""\b(veg|vegetable|paneer|aloo|potato|dal|rajma|soya?|palak|eggless|mushroom|fruit)\b""")
    fun of(name: String, pack: Boolean): Int? { val s = name.lowercase(); val meat = MEAT.containsMatchIn(s); val egg = EGG.containsMatchIn(s) && !NO_EGG.containsMatchIn(s)
        return when { MOCK.containsMatchIn(s) && (meat || egg) -> null; meat -> 2; egg -> 1; pack -> null; UNSURE.containsMatchIn(s) && !PLAIN.containsMatchIn(s) -> null; else -> 0 } }
    fun fits(k: Int?, d: Diet) = k == null || when (d) { Diet.All -> true; Diet.Egg -> k < 2; Diet.Veg -> k == 0 }
    fun asked(q: String) = q.lowercase().let { MEAT.containsMatchIn(it) || EGG.containsMatchIn(it) }
}

/** The built-in foods: read once from assets, kept in memory (about 1 MB). */
object Catalog {
    @Volatile var foods: List<Food> = emptyList(); private set
    @Volatile private var keys: Array<String> = emptyArray()
    private var byId: Map<String, Food> = emptyMap()
    val cats = listOf("Main dishes", "Breakfast", "Grains", "Snacks", "Sweets", "Drinks", "Fruit", "Vegetables", "Dal & beans", "Dairy", "Eggs & meat", "Nuts & seeds", "Soups & salads", "Chips & namkeen", "Biscuits", "Noodles & pasta", "Chocolates", "Pickles & chutneys", "Fats & oils", "Drink mixes", "Packaged")

    @Synchronized fun load(ctx: Context) {
        if (foods.isNotEmpty()) return
        ctx.assets.open("foods.tsv").bufferedReader().useLines { fill(it) }
    }
    internal fun fill(lines: Sequence<String>) {
        val out = ArrayList<Food>(2100); val cols = Nu.all.size; lines.forEach { s -> parse(s, cols)?.let { out += it } }
        keys = Array(out.size) { norm(out[it].key()) }; byId = out.associateBy { it.id }; foods = out
    }
    fun parse(s: String, cols: Int = Nu.all.size): Food? { val p = s.split('\t'); if (p.size < 8 + cols) return null
        return Food(p[0], p[1], p[2], p[3], p[4] == "ml", p[5], p[6].toFloatOrNull() ?: 100f, p[7], Nutri(FloatArray(cols) { i -> p[8 + i].toFloatOrNull() ?: Float.NaN }), barcode = if (p[0][0] == 'p') p[0].drop(1) else null) }
    fun byId(id: String) = byId[id]
    fun byBarcode(c: String) = byId["p$c"] ?: byId["p" + c.trimStart('0')]

    /** Spelling of Hindi words in English varies a lot. This maps "paratha", "parantha" and "parotha", or "dahi" and "dahee", close together. */
    fun norm(s: String): String { val b = StringBuilder(s.length); val t = s.lowercase().replace("parantha", "paratha").replace("ee", "i").replace("oo", "u").replace("aa", "a").replace("ph", "f").replace("sh", "s").replace("th", "t").replace("dh", "d").replace("kh", "k").replace("gh", "g").replace("bh", "b").replace("ch", "c").replace('w', 'v').replace('z', 'j')
        var last = ' '; for (c in t) { val d = if (c.isLetterOrDigit()) c else ' '; if (d != last || d.isDigit()) b.append(d); last = d }; return b.trim().toString() }

    private val cache = ConcurrentHashMap<String, List<Food>>()
    private fun score(key: String, q: String, words: List<String>): Int { var s = if (key == q) 100 else if (key.startsWith(q)) 60 else 0
        for (w in words) { val i = key.indexOf(w); if (i < 0) return -1; s += if (i == 0) 24 else if (key[i - 1] == ' ') 14 else if (w.length > 3 && key.indexOf(" $w") >= 0) 14 else if (w.length < 3) return -1 else 2; val e = i + w.length; if (e == key.length || key[e] == ' ') s += 7 }
        return s * 4 - key.length / 3 }
    // ── better picks ──
    private val SHELF = listOf("Noodles & pasta" to "noodle|maggi|pasta|macaroni|ramen|vermicelli", "Chips & namkeen" to "chip|namkeen|bhujia|kurkure|nacho|mixture|sev|crisps|puff", "Biscuits" to "biscuit|cookie|cracker|rusk|parle", "Chocolates" to "chocolate|wafer|kitkat|candy", "Drinks" to "juice|cola|drink|lassi|soda|shake", "Breakfast" to "oats|muesli|flakes|granola", "Pickles & chutneys" to "ketchup|sauce|pickle|chutney|achar").map { (c, r) -> c to Regex(r) }
    fun shelf(f: Food) = if (f.cat != "Packaged") f.cat else f.name.lowercase().let { n -> SHELF.firstOrNull { it.second.containsMatchIn(n) }?.first }
    /** Foods from the same shelf with a clearly better score. Those sharing words with [f] come first. */
    fun better(f: Food, score: Float, diet: Diet, limit: Int = 3): List<Food> { val cat = shelf(f); if (score >= 6 || cat == null) return emptyList(); val need = maxOf(score + 1.5f, 5f)
        val words = norm(f.name).split(" ").filter { it.length > 3 }.toSet()
        return foods.asSequence().filter { it.cat == cat && it.ml == f.ml && it.id != f.id && it.n.has(Nu.KCAL) && Kind.fits(it.kind, diet) && (it.rating?.score ?: 0f) >= need && it.rating?.guessed == false }.map { x -> x to norm(x.name).split(" ").count { it in words } }
            .sortedWith(compareByDescending<Pair<Food, Int>> { it.second }.thenByDescending { it.first.packaged == f.packaged }.thenByDescending { it.first.rating!!.score }).map { it.first }.distinctBy { norm(it.name).split(" ").take(2) }.take(limit).toList() }

    /** With a [diet], what it rules out is left out, unless you typed the word for it yourself. */
    fun search(query: String, cat: String?, mine: List<Food>, limit: Int = 60, diet: Diet = Diet.All): List<Food> = if (diet == Diet.All || Kind.asked(query)) find(query, cat, mine, limit) else find(query, cat, mine, limit * 2).filter { it.mine || Kind.fits(it.kind, diet) }.take(limit)
    private fun find(query: String, cat: String?, mine: List<Food>, limit: Int): List<Food> {
        val q = norm(query); val words = q.split(' ').filter { it.isNotEmpty() }
        val pool = foods; val k = keys
        if (words.isEmpty()) return if (cat == null) emptyList() else mine.filter { it.cat == cat } + pool.filter { it.cat == cat }
        val hit = ArrayList<Pair<Int, Food>>()
        mine.forEach { f -> if (cat == null || f.cat == cat) { val s = score(norm(f.key()), q, words); if (s >= 0) hit += s + 60 to f } }
        for (i in pool.indices) { if (cat != null && pool[i].cat != cat) continue; val s = score(k[i], q, words); if (s >= 0) hit += s to pool[i] }
        if (hit.size < 4 && q.length >= 4) for (i in pool.indices) if (words.all { w -> k[i].split(' ').any { x -> cvapps.startrack.scan.LabelParser.distance(w, if (x.length > w.length + 1) x.take(w.length) else x, 1) <= 1 } }) pool[i].let { f -> if (hit.none { it.second === f }) hit += -50 to f }
        return hit.sortedByDescending { it.first }.take(limit).map { it.second }
    }
}
