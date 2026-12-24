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
    val source get() = when { mine -> "Your database"; id.startsWith("p") -> "Open Food Facts"; id.startsWith("u") -> "USDA FoodData Central"; 'E' in flags -> "Typical values"; else -> "Indian Nutrient Databank" + (if ('O' in flags) ", frying oil corrected" else "") + (if ('D' in flags) ", cooking water added" else "") }
    val tags get() = flags.filter { it in "PMGCWHU" }
    val group by lazy(LazyThreadSafetyMode.NONE) { Rater.group("$name $alt", cat, n) }
    /** Null for a masala or a supplement. [salt] is mg per 100 g put on an unsalted recipe: 240 is a normally salted dish. */
    fun rate(avoid: List<String> = emptyList(), salt: Float = 240f) = if (cat in Rater.UNRATED) null else Rater.rate(if (unsalted) n.with(Nu.SODIUM, n[Nu.SODIUM] + salt) else n, ml, tags, grams, avoid, packaged, group)
    val rating by lazy(LazyThreadSafetyMode.NONE) { rate() }
    /** 0 vegetarian, 1 has egg, 2 meat or fish. Null when the name cannot tell: a cake may hold egg, and a pack has its own mark. */
    val kind: Int? by lazy(LazyThreadSafetyMode.NONE) { Kind.of("$name $alt", packaged) }
    fun key() = "$name $alt $brand"
    /** [amount] g or ml of it, eaten. A recipe that was measured without table salt gets the normal amount, unless [salt] says otherwise, in mg of sodium per 100 g. */
    fun entry(amount: Float, meal: Meal, day: Int, salt: Float = if (unsalted) 240f else 0f): Entry { val k = amount / 100; var x = n * k; if (salt > 0) x = x.with(Nu.SODIUM, x[Nu.SODIUM] + salt * k)
        return Entry(0, day, meal, id, name, amount, ml, x, System.currentTimeMillis(), (if (unsalted) rate(salt = salt) else rating)?.score) }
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

/** The built-in foods: read once from assets, kept in memory (about 8 MB for 15,000 of them). */
object Catalog {
    @Volatile var foods: List<Food> = emptyList(); private set
    @Volatile private var keys: Array<String> = emptyArray()
    /** "|milk|dud|": the name up to its first comma, then each of the other names. */
    @Volatile private var heads: Array<String> = emptyArray()
    private var byId: Map<String, Food> = emptyMap()
    /** Barcode without leading zeros, to its product. Several barcodes can lead to one product. */
    private var byCode: Map<String, Food> = emptyMap()
    val cats = listOf("Main dishes", "Breakfast", "Grains", "Snacks", "Sweets", "Drinks", "Fruit", "Vegetables", "Dal & beans", "Dairy", "Eggs & meat", "Nuts & seeds", "Soups & salads", "Chips & namkeen", "Biscuits", "Noodles & pasta", "Chocolates", "Pickles & chutneys", "Fats & oils", "Drink mixes", "Spices", "Supplements", "Packaged")

    @Synchronized fun load(ctx: Context) {
        if (foods.isNotEmpty()) return
        ctx.assets.open("foods.tsv").bufferedReader().useLines { fill(it) }
    }
    /** Lines are foods, or "=barcode, tab, barcode": the first is the same product as the second. Foods with flag B are only found by their barcode. */
    internal fun fill(lines: Sequence<String>) {
        val all = ArrayList<Food>(16000); val same = ArrayList<String>(2000); val cols = Nu.all.size; val words = HashMap<String, String>()
        lines.forEach { s -> if (s.startsWith('=')) same += s else parse(s, cols, words)?.let { all += it } }
        val ids = HashMap<String, Food>(all.size * 2); val codes = HashMap<String, Food>(all.size * 2)
        for (f in all) { ids[f.id] = f; f.barcode?.let { codes[it.trimStart('0')] = f } }
        for (s in same) { val i = s.indexOf('\t'); if (i > 0) ids["p" + s.substring(i + 1)]?.let { codes[s.substring(1, i).trimStart('0')] = it } }
        val out = all.filter { 'B' !in it.flags }
        keys = Array(out.size) { norm(out[it].key()) }; heads = Array(out.size) { head(out[it]) }; vocab = null; byId = ids; byCode = codes; foods = out
    }
    /** [words] keeps one copy of texts that repeat, such as the category. */
    fun parse(s: String, cols: Int = Nu.all.size, words: HashMap<String, String> = HashMap()): Food? {
        val p = arrayOfNulls<String>(8); val n = FloatArray(cols) { Float.NaN }; var from = 0; var k = 0
        while (from <= s.length) { var to = s.indexOf('\t', from); if (to < 0) to = s.length
            if (k < 8) p[k] = s.substring(from, to) else if (k - 8 < cols && to > from) n[k - 8] = s.substring(from, to).toFloatOrNull() ?: Float.NaN
            k++; from = to + 1 }
        if (k < 8 + cols) return null
        fun one(i: Int) = words.getOrPut(p[i]!!) { p[i]!! }
        return Food(p[0]!!, p[1]!!, one(2), one(3), p[4] == "ml", one(5), p[6]!!.toFloatOrNull() ?: 100f, one(7), Nutri(n), barcode = if (p[0]!!.startsWith('p')) p[0]!!.drop(1) else null) }
    fun byId(id: String) = byId[id] ?: if (id.startsWith('p')) byBarcode(id.drop(1)) else null
    fun byBarcode(c: String) = byCode[c.trimStart('0')]

    /** Spelling of Hindi words in English varies a lot. This maps "paratha", "parantha" and "parotha", or "dahi" and "dahee", close together. */
    fun norm(s: String): String { val t = s.lowercase().replace("'", "").replace("\u2019", "").replace("parantha", "paratha").replace("panner", "paneer"); val b = StringBuilder(t.length); var last = ' '; var i = 0
        while (i < t.length) { var c = t[i]; val x = if (i + 1 < t.length) t[i + 1] else ' '; i++
            if (x == c && (c == 'e' || c == 'o' || c == 'a')) { i++; c = when (c) { 'e' -> 'i'; 'o' -> 'u'; else -> 'a' } }
            else if (x == 'h') when (c) { 'p' -> { c = 'f'; i++ }; 's', 't', 'd', 'k', 'g', 'b', 'c' -> i++ }
            if (c == 'w') c = 'v' else if (c == 'z') c = 'j' else if (!c.isLetterOrDigit()) c = ' '
            if (c != last || c.isDigit()) b.append(c); last = c }
        return b.trim().toString() }
    /** Every word in the names, once. Made the first time a search finds almost nothing, to look for spelling slips. */
    @Volatile private var vocab: List<String>? = null
    private fun vocab() = vocab ?: HashSet<String>(20000).also { v -> for (k in keys) { var a = 0; while (a < k.length) { var e = k.indexOf(' ', a); if (e < 0) e = k.length; if (e > a) v += k.substring(a, e); a = e + 1 } } }.toList().also { vocab = it }
    private fun hasWord(key: String, w: String): Boolean { var i = key.indexOf(w); while (i >= 0) { if ((i == 0 || key[i - 1] == ' ') && (i + w.length == key.length || key[i + w.length] == ' ')) return true; i = key.indexOf(w, i + 1) }; return false }

    private val cache = ConcurrentHashMap<String, List<Food>>()
    private fun score(key: String, q: String, words: List<String>): Int { var s = if (key == q) 100 else if (key.startsWith(q)) (if (key[q.length] == ' ') 60 else 30) else 0
        for (w in words) { val i = key.indexOf(w); if (i < 0) return -1; s += if (i == 0) 24 else if (key[i - 1] == ' ') 14 else if (w.length > 3 && key.indexOf(" $w") >= 0) 14 else if (w.length < 3) return -1 else 2; val e = i + w.length; if (e == key.length || key[e] == ' ') s += 7 }
        return s * 4 - key.length / 3 }
    /** "Milk" should bring milk first, and then the brands of it. */
    private const val PLAIN = 120
    private fun head(f: Food) = buildString { append('|').append(norm(f.name.substringBefore(','))).append('|'); if (f.alt.isNotEmpty()) f.alt.split(',').forEach { append(norm(it)).append('|') } }
    /** The last word says what a thing is: black coffee is a coffee, coffee drops are not. So "coffee" brings coffees first. */
    private fun whole(h: String, q: String): Int { val end = h.indexOf('|', 1); return when { end == q.length + 1 && h.startsWith(q, 1) -> 420; h.contains("|$q|") -> 340; end > q.length + 1 && h.startsWith(q, end - q.length) && h[end - q.length - 1] == ' ' -> 300; else -> 0 } }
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
        val pool = foods; val k = keys; val h = heads; if (k.size != pool.size || h.size != pool.size) return emptyList()
        if (words.isEmpty()) return if (cat == null) emptyList() else mine.filter { it.cat == cat } + pool.filter { it.cat == cat }
        val hit = ArrayList<Pair<Int, Food>>()
        mine.forEach { f -> if (cat == null || f.cat == cat) { val s = score(norm(f.key()), q, words); if (s >= 0) hit += s + 60 to f } }
        for (i in pool.indices) { if (cat != null && pool[i].cat != cat) continue; val s = score(k[i], q, words); if (s >= 0) hit += s + (if (pool[i].packaged) -i / 1500 else if (pool[i].id[0] == 'u') PLAIN + 60 else PLAIN) + whole(h[i], q) to pool[i] }
        if (hit.size < 4 && q.length >= 4) {
            val near = words.map { w -> vocab().filter { x -> x.length >= w.length - 1 && cvapps.startrack.scan.LabelParser.distance(w, if (x.length > w.length + 1) x.take(w.length) else x, 1) <= 1 } }
            if (near.none { it.isEmpty() }) for (i in pool.indices) if ((cat == null || pool[i].cat == cat) && near.all { l -> l.any { hasWord(k[i], it) } }) pool[i].let { f -> if (hit.none { it.second === f }) hit += -50 to f }
        }
        return hit.sortedByDescending { it.first }.take(limit).map { it.second }
    }
}
