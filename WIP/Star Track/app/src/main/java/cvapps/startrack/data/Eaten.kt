package cvapps.startrack.data

import kotlin.math.roundToInt

/** One thing somebody said they ate: [count] times [one] g or ml of [food]. [unit] is the word for one of them, and empty when the amount was given in g or ml.
 * Not [sure] means it is only the closest match. No [food] and no [water] means nothing like it was found. */
class Bite(val said: String, val food: Food?, val count: Float, val one: Float, val unit: String, val meal: Meal? = null, val sure: Boolean = true, val water: Boolean = false) {
    val amount get() = count * one
    val u get() = if (water || food?.ml == true) "ml" else "g"
    val kcal get() = (food?.n?.get(Nu.KCAL) ?: 0f) * amount / 100
    /** What one press of plus adds: a whole roti, but half a bowl. */
    val step get() = if (unit.isEmpty()) (if (count < 100) 10f else 50f) else if (unit in Eaten.HALVES) .5f else 1f
    val label get() = (if (unit.isEmpty()) "" else "${Nutri.trim(count)} ${Eaten.many(unit, count)}, ") + "${if (amount < 20) Nutri.trim((amount * 10).roundToInt() / 10f) else amount.roundToInt().toString()} $u"
    fun with(count: Float = this.count, meal: Meal? = this.meal) = Bite(said, food, count, one, unit, meal, sure, water)
}

/** Reads what somebody says or types they ate, in English, Hindi or Gujarati and in any of the three scripts: "2 roti, dal and a glass of chaas". All of it happens on the phone. */
object Eaten {
    internal val HALVES = setOf("katori", "bowl", "plate", "glass", "cup", "serving", "packet", "bottle", "tumbler")
    private val PLURAL = setOf("bowl", "plate", "cup", "piece", "slice", "spoon", "packet", "scoop", "bottle", "can", "peg", "egg", "banana", "apple", "almond", "date", "biscuit", "serving", "tumbler", "teaspoon", "handful")
    fun many(unit: String, n: Float) = if (n <= 1f) unit else if (unit == "glass") "glasses" else if (unit in PLURAL) unit + "s" else unit

    // ── letters ───────────────────────────────────────────────────────────────────────────────────────────
    private val CONS = "क k ख kh ग g घ gh ङ n च ch छ chh ज j झ jh ञ n ट t ठ th ड d ढ dh ण n त t थ th द d ध dh न n प p फ f ब b भ bh म m य y र r ल l ळ l व v श sh ष sh स s ह h".split(' ').chunked(2).associate { (a, b) -> a[0] to b }
    private val VOW = "अ a आ aa इ i ई ee उ u ऊ oo ऋ ri ऍ e ए e ऐ ai ऑ o ओ o औ au".split(' ').chunked(2).associate { (a, b) -> a[0] to b }
    /** Letters with a dot below that have a code of their own: क़ ख़ ग़ ज़ ड़ ढ़ फ़ य़. */
    private const val DOTTED = "कखगजडढफय"

    /** Hindi and Gujarati letters in Latin ones: "छाछ" is chhaachh and "રોટલી" is rotlee. The two scripts lie 0x180 apart, so one table does for both. */
    fun latin(s: String): String { if (s.none { it in '\u0900'..'\u097F' || it in '\u0A80'..'\u0AFF' }) return s
        val b = StringBuilder(); val c = ArrayList<String>(); val v = ArrayList<String>() // consonants and the vowel after each; "*" is the short a that is not written
        fun flush() { if (c.isEmpty()) return; val n = c.size
            if (n > 1 && v[n - 1] == "*") v[n - 1] = ""
            for (i in n - 2 downTo 1) if (v[i] == "*" && v[i - 1].isNotEmpty() && v[i + 1].isNotEmpty()) v[i] = ""
            for (i in 0 until n) { b.append(c[i]); b.append(if (v[i] == "*") "a" else v[i]) }; c.clear(); v.clear() }
        for (x0 in s) { val x = if (x0 in '\u0A80'..'\u0AFF') x0 - 0x180 else x0
            when {
                x in '\u0958'..'\u095F' -> { c += CONS.getValue(DOTTED[x - '\u0958']); v += "*" }
                CONS[x] != null -> { c += CONS.getValue(x); v += "*" }
                VOW[x] != null -> { c += ""; v += VOW.getValue(x) }
                x in '\u093E'..'\u094C' -> if (v.isNotEmpty()) v[v.size - 1] = VOW[x - 0x38] ?: v.last()
                x == '\u094D' -> if (v.isNotEmpty()) v[v.size - 1] = ""
                x == '\u0901' || x == '\u0902' -> if (v.isNotEmpty()) { v[v.size - 1] = if (v.last() == "*") "a" else v.last(); c += "n"; v += "" }
                x in '\u0966'..'\u096F' -> { flush(); b.append('0' + (x - '\u0966')) }
                x == '\u0964' -> { flush(); b.append(',') }
                x == '\u093C' || x == '\u0903' || x == '\u200C' || x == '\u200D' -> {}
                else -> { flush(); b.append(x) } } }
        flush(); return b.toString() }

    /** One word, with the ways to spell it brought together: chawal, chaval and चावल are one, and so are samosa and samosas. */
    internal fun key(w: String): String { val b = StringBuilder(w.length + 2); var i = 0
        while (i < w.length) { val c = w[i].lowercaseChar(); val x = if (i + 1 < w.length) w[i + 1].lowercaseChar() else ' '; i++
            when { c == 'c' && x == 'h' -> { b.append("ch"); i++ }; c == 'c' && x == 'k' -> { b.append('k'); i++ }; c == 'c' || c == 'q' -> b.append('k'); c == 'x' -> b.append("ks"); else -> b.append(c) } }
        var s = Catalog.norm(b.toString()).replace("ai", "e").replace("ay", "e").replace("au", "o").replace("iy", "i")
        if (s.length > 3 && s.endsWith('s')) { s = s.dropLast(1); if (s.endsWith("oe") || s.endsWith("ce")) s = s.dropLast(1) }
        if (s.length > 3 && s.endsWith("ie")) s = s.dropLast(1) else if (s.length > 2 && s.endsWith('y') && s[s.length - 2] !in "aeiou") s = s.dropLast(1) + "i"
        return s }
    private fun keys(s: String) = s.split(' ').filter { it.isNotEmpty() }.map(::key).toHashSet()
    /** Only long vowels made short. Tells khadhi, ate, from kadhi, the dish. */
    private fun rough(w: String) = w.replace("aa", "a").replace("ee", "i").replace("oo", "u")

    /** Words that mean the same food. The first one stands for all. */
    private val SAME = """potato aloo alu batata bateta batetu bataka batati
rice chawal chaval bhaat bhat raais annam
egg eggs anda ande inda indu eg
milk doodh dudh
curd dahi yogurt yoghurt yogart
tea chai cha chaa tee chay
coffee kofi kaufi coffe
sabzi sabji subzi subji shaak shak saak sabjee sabziyan sabjiyan shaakbhaji
cauliflower gobhi gobi phoolgobhi fulgobi fulavar flower
okra bhindi bhinda bhindo ladyfinger
brinjal baingan ringan ringna eggplant vangi
spinach palak paalak
chole chhole chholey cholay
peas matar mutter mattar muttar vatana matter
carrot gajar
radish mooli muli
onion pyaz pyaaz kanda dungri dungli dungari
tomato tamatar tameta tamata
banana kela kele kelu
mango aam keri ambo
fish machli machhi machhli maachh
peanut moongfali mungfali moongphali sing shingdana groundnut
sugar cheeni chini khand shakkar saakar
roti rotli chapati chapatti chapathi phulka phulke fulka rotiyan rotiya rotliyo rotalee
paratha parantha parotha parathe parathaa
puri poori purian puriyan
dosa dosai dhosa dhosai
idli idly idali
vada wada vadai vade wade
pakora pakoda pakode bhajiya pakodi pakori
samosa samose
chaas chaach chhaas chhachh chhash chhas chhaachh buttermilk mattha
juice joos jus jyoos
chicken murgh murg chikan chiken
mutton matan
bread bred
biscuit biskit biskut
moong mung mag mug
toor tuver arhar tur tuvar
soya soyabean soybean
pickle achar achaar aachar athanu athana aachaar
butter makhan batar
cheese cheez cheej
soup soop
cake kek
khichdi khichri khichadi khichuri khichdee
kachori kachodi
sandwich saindvich sendvich sandvich
cabbage pattagobhi kobi kobij kobich
almond badam
cashew kaju
walnut akhrot
date khajur khajoor
raisin kishmish
rotlo rotla
ladoo laddu ladva laadu
omelette omelet omlet omlette amlet aamlet
curry kari
noodle noodal nudal""".lines().flatMap { l -> val w = l.split(' '); val c = key(w[0]); w.map { key(it) to c } }.toMap()
    /** Small words inside names: "gajar ka halwa", "keri no ras", "roti with ghee". */
    private val DROP = keys("of the a an ka ki ke kee nu ni no na nun wali wala wale vali valu valo with and aur ane in style n")
    /** What a name is looked up by. */
    fun nameKey(s: String) = nameKey(s.split(' ', '/', '-', '&', '(', ')', ',').filter { it.isNotEmpty() })
    private fun nameKey(t: List<String>): String { val b = StringBuilder(); for (w in t) for (x in key(w).split(' ')) { val k = SAME[x] ?: x; if (k.isEmpty() || k in DROP) continue; if (b.isNotEmpty()) b.append(' '); b.append(k) }; return b.toString() }

    // ── the words of a sentence ───────────────────────────────────────────────────────────────────────────
    private val NUM = "a 1 an 1 one 1 two 2 three 3 four 4 five 5 six 6 seven 7 eight 8 nine 9 ten 10 eleven 11 twelve 12 fifteen 15 twenty 20 half .5 quarter .25 couple 2 few 3 double 2 single 1 ek 1 do 2 teen 3 tin 3 char 4 chaar 4 paanch 5 panch 5 paach 5 chhe 6 chhah 6 chha 6 che 6 saat 7 aath 8 nau 9 nav 9 das 10 gyarah 11 barah 12 be 2 tran 3 aadha .5 aadhi .5 aadhe .5 aadhee .5 aadhaa .5 adha .5 adhi .5 adhe .5 addho .5 addhee .5 addhu .5 addhun .5 adadho .5 adadhi .5 adadhu .5 ardho .5 ardhi .5 ardhu .5 ardhee .5 ardhun .5 dedh 1.5 ded 1.5 dodh 1.5 dhai 2.5 dhaee 2.5 dhaaee 2.5 adhai 2.5 adhaee 2.5 adhaaee 2.5 adhee 2.5 tees 30 bees 20 pandrah 15".split(' ').chunked(2).associate { (a, b) -> a to b.toFloat() }
    private val PLUS = "sadhe .5 saadhe .5 sade .5 saade .5 sada .5 saadaa .5 saada .5 sava .25 savaa .25 sawa .25 paune -.25 pona -.25 pauna -.25 ponaa -.25".split(' ').chunked(2).associate { (a, b) -> a to b.toFloat() }
    private val SIZE = "small .7 chhoti .7 choti .7 chota .7 chhota .7 chhotee .7 chhotaa .7 nani .7 nanu .7 nano .7 naanee .7 naanun .7 mini .5 big 1.4 large 1.4 badi 1.4 bada 1.4 bade 1.4 badee 1.4 badaa 1.4 moti 1.4 motu 1.4 moto 1.4 motee 1.4 motaa 1.4 medium 1 full 1 regular 1 bhari 1".split(' ').chunked(2).associate { (a, b) -> a to b.toFloat() }
    private val UNIT = """g g gm gms gram grams graam
kg kg kgs kilo kilos kilogram
ml ml mls
l l ltr litre litres liter liters leetar litar
katori katori katoris katora vatki vatka vatko vadki vaatki wati vati katoree
bowl bowl bowls baul bol
plate plate plates plet
glass glass glasses glaas gilaas gilas
cup cup cups kap kup pyala pyaala pyali pyaali
mug mug mugs
piece piece pieces pcs pc pis pees nang tukda tukdo tukde tukdaa
slice slice slices slais
spoon spoon spoons tbsp tablespoon tablespoons chamach chammach chamcha chamchi chamcho
teaspoon tsp teaspoon teaspoons
handful handful handfuls mutthi muthi muththi
packet packet packets pack packs pkt paket pudi
scoop scoop scoops
bottle bottle bottles botal
can can cans
peg peg pegs""".lines().flatMap { l -> val w = l.split(' '); w.drop(1).map { key(it) to w[0] } }.toMap()
    private val JOIN = keys("and with aur ane plus then also tatha evam n saath sath sathe saathe or followed")
    private val FILL = "i ive we you had have having ate eat eaten eating drank drunk took taken just today yesterday for at my some was were is me mein main maine mene mainne humne ne khaya khayi khaye khaya khaa khaaya khaayi piya piyaa peeya pi liya li lee kiya hai hain tha thi thee the aaj abhi bas sirf only ma maa men mai aje aaje khadhu khadha khadhi khadho khaadhun khaadhee khaadhaa khaadho pidhu pidhi pidho peedhun peedhee peedho lidhu lidhi lidho leedhun hatu hati hata hato chhe chhu to so um uh please log add around about approx almost thodu thodi thodo thoda thodaa little bit time ko liye".split(' ').map(::rough).toHashSet()
    private val OF = keys("of ka ki ke nu ni no na nun worth bhar jetla jetlu")
    /** Words that only describe. They are left out when nothing is found with them. */
    private val ADJ = keys("hot cold warm fresh garam garma garmagaram thanda thandi thandu homemade home made ghar gharnu plain sada saada sadu simple normal regular spicy tikha extra more nice leftover leftovers steamed tasty small big large medium full desi indian special nosugar")
    private val MEAL = mapOf(Meal.Breakfast to "breakfast nashte naste nashtama nastama nashtaman nastaman savarna nashta nasta nashto nasto naashta naasto subah savare savaare savar morning brekfast", Meal.Lunch to "lunch lanch dopahar dophar dopeher bapore bapor bapor brunch afternoon baporna", Meal.Snacks to "snack snacks evening shaam sham sanje saanje saanj", Meal.Dinner to "dinner dinar supper raat raate ratre raatre raatr night").entries.flatMap { (m, w) -> w.split(' ').map { key(it) to m } }.toMap()

    private val SUGAR = Regex("""\b(?:(?:no|without|bina|vagar|zero|less|skip)\s+(?:added\s+)?(?:sugar|cheeni|chini|khand|shakkar|sakar)(?:\s+(?:vali|ni|nu|ki|wali|ka))?|(?:sugar|cheeni|chini|khand)[\s-]*(?:free|less|vagar|vagarni|ke bina)(?:\s+(?:vali|ni|nu|ki|wali|ka))?|sugarless|pheeki|phiki|moli)\b""")
    private val HALF = Regex("""\b([a-z]+|\d+)\s+(?:and|n)\s+(?:a\s+)?half\b"""); private val STUCK = Regex("""(\d)\s*(gms?|grams?|g|kg|mls?|ltr|litres?|liters?|l|pcs?|nos)\b"""); private val TIMES = Regex("""\bx\s*(\d)|(\d)\s*x\b""")
    /** Lower case, one way of writing fractions, and a comma wherever one thing ends. */
    private fun tidy(text: String): String { var s = latin(text).lowercase()
        for ((a, b) in listOf("\u00bd" to " 1/2 ", "\u00bc" to " 1/4 ", "\u00be" to " 3/4 ", "&" to " and ", "\n" to ",", ";" to ",", "+" to ",", "\u2022" to ",", "\u00d7" to " x ", "\u2013" to "-", "\u2019" to "", "'" to "")) s = s.replace(a, b)
        s = SUGAR.replace(s, " nosugar "); s = HALF.replace(s) { m -> number(m.groupValues[1])?.let { Nutri.trim(it + .5f) } ?: m.value }
        s = TIMES.replace(s) { m -> " " + m.groupValues[1] + m.groupValues[2] + " " }; s = STUCK.replace(s) { m -> m.groupValues[1] + " " + m.groupValues[2] }
        s = Regex("""\.(?!\d)""").replace(s, ","); s = Regex("""(?<!\d)[-/]|[-/](?!\d)""").replace(s, " "); return Regex("""[^\p{L}\p{N}.,/\- ]""").replace(s, " ") }
    private fun number(w: String): Float? = NUM[w] ?: when { w.isEmpty() || !w[0].isDigit() && w[0] != '.' -> null
        '/' in w -> w.split('/').mapNotNull { it.toFloatOrNull() }.let { if (it.size == 2 && it[1] > 0) it[0] / it[1] else null }
        '-' in w -> w.split('-').mapNotNull { it.toFloatOrNull() }.let { if (it.size == 2) (it[0] + it[1]) / 2 else it.firstOrNull() } // "2-3 rotis"
        else -> w.toFloatOrNull() }

    // ── everyday names ────────────────────────────────────────────────────────────────────────────────────
    /** The food meant by an everyday word: how much one is, how many there are when no number is said, and what one is called. */
    private class Daily(val food: Food, val one: Float, val n: Float, val unit: String)
    private class Names(val of: List<Food>, val daily: Map<String, List<Daily>>, val by: Map<String, Food>, /** Names with "with" or "and" in them. */ val joined: Set<String>, /** The same words in another order. */ val loose: Map<String, Food>, /** Without spaces: "vadapav", "milk shake". */ val tight: Map<String, String>)
    @Volatile private var made: Names? = null
    private val CONNECT = Regex("""\b(with|and|aur|&)\b""")
    private fun names(): Names { val all = Catalog.foods; made?.let { if (it.of === all) return it }
        val daily = HashMap<String, List<Daily>>(); val by = HashMap<String, Food>(40000); val joined = HashSet<String>(); val loose = HashMap<String, Food>(); val tight = HashMap<String, String>(40000)
        for (l in DAILY.lines()) { val f = l.split('|'); if (f.size < 5) continue; val d = f[0].split('/').mapNotNull { Catalog.byId(it) }.map { Daily(it, f[1].toFloat(), f[2].toFloat(), f[3]) }; if (d.isNotEmpty()) for (x in f[4].split(',')) nameKey(x.trim()).let { k -> daily.putIfAbsent(k, d); tight.putIfAbsent(k.replace(" ", ""), k); if (CONNECT.containsMatchIn(x)) { joined += k; joined += k.replace(" ", "") } } }
        fun rank(f: Food) = when (f.id[0]) { 'e' -> 0; 'u' -> 1; 'p' -> 3; else -> 2 }
        for (f in all.sortedBy(::rank)) { val heads = listOf(f.name.substringBefore(',').substringBefore('('), f.name) + (if (f.packaged) emptyList() else f.alt.split(','))
            for (h in heads) { val k = nameKey(h.trim()); if (k.isEmpty() || k.length > 60) continue; if (by.putIfAbsent(k, f) == null) { tight.putIfAbsent(k.replace(" ", ""), k); if (CONNECT.containsMatchIn(h.lowercase())) { joined += k; joined += k.replace(" ", "") }; val w = k.split(' '); if (!f.packaged && w.size in 2..4) loose.putIfAbsent(w.sorted().joinToString(" "), f) } } }
        return Names(all, daily, by, joined, loose, tight).also { made = it } }
    /** Gets the names ready ahead of the first sentence. */
    fun warm() { names() }

    private class Hit(val said: List<String>, val food: Food?, val daily: Daily?, val sure: Boolean, val water: Boolean = false)
    private val WATER = setOf("water", "pani", "paani", "jal").map(::key).toSet()

    /** Everything one sentence is looked up with. */
    private class Finder(val n: Names, val mine: List<Food>, val learned: Map<String, String>, val diet: Diet) {
        private val own = HashMap<String, Food>().also { m -> mine.forEach { f -> m.putIfAbsent(nameKey(f.name), f); if (f.brand.isNotEmpty()) m.putIfAbsent(nameKey("${f.brand} ${f.name}"), f) } }
        private fun food(id: String) = mine.firstOrNull { it.id == id } ?: Catalog.byId(id)
        private fun pick(l: List<Daily>) = l.firstOrNull { Kind.fits(it.food.kind, diet) } ?: l[0]
        /** The food with exactly this name. */
        fun exact(t: List<String>): Hit? { val k = nameKey(t); if (k.isEmpty()) return null; if (k in WATER) return Hit(t, null, null, true, true)
            learned[k]?.let(::food)?.let { f -> return Hit(t, f, n.daily[k]?.firstOrNull { it.food.id == f.id }, true) }
            own[k]?.let { return Hit(t, it, null, true) }; n.daily[k]?.let { val d = pick(it); return Hit(t, d.food, d, true) }; n.by[k]?.let { return Hit(t, it, null, true) }
            if (t.size > 1) n.loose[k.split(' ').sorted().joinToString(" ")]?.let { return Hit(t, it, null, true) }
            val x = n.tight[k.replace(" ", "")] ?: return null; n.daily[x]?.let { val d = pick(it); return Hit(t, d.food, d, true) }; return n.by[x]?.let { Hit(t, it, null, true) } }
        /** "Cheese sandwich" is one thing made with cheese, not cheese and a sandwich. */
        private fun made(t: List<String>): Hit? { if (t.size !in 2..3) return null; val k = t.map { nameKey(listOf(it)) }; if (k.last() !in DISH || k.dropLast(1).any { it !in WITHIN }) return null
            return near(t, .3f, true) ?: exact(t.takeLast(1))?.let { Hit(t, it.food, it.daily, false) } }
        /** The fewest names that make up all of [t], two or more of them: "dal chawal sabzi" is two. */
        fun split(t: List<String>): List<Hit>? { if (t.size < 2) return null; val best = arrayOfNulls<List<Hit>>(t.size + 1); best[0] = emptyList()
            for (j in 1..t.size) for (i in maxOf(0, j - 5) until j) { val b = best[i] ?: continue; if (j - i == t.size || best[j].let { it != null && it.size <= b.size + 1 }) continue; val h = exact(t.subList(i, j)) ?: made(t.subList(i, j)) ?: continue; best[j] = b + h }
            return best[t.size]?.takeIf { it.size > 1 } }
        private fun everyday(h: Hit) = h.daily != null || h.water || learned.containsKey(nameKey(h.said)) || h.food?.mine == true
        /** How much of a food's name was said, 1 is all of it, less what was said but is not in the name. */
        private fun cover(f: Food, k: Set<String>): Float { val a = nameKey(f.key()).split(' ').toSet(); return part(f, k) - k.count { it !in a } / k.size.toFloat() }
        private fun part(f: Food, k: Set<String>) = (listOf(f.name.substringBefore(',')) + f.alt.split(',') + if (f.brand.isEmpty()) emptyList() else listOf("${f.brand} ${f.name}")).maxOf { h -> val w = nameKey(h.trim()).split(' ').filter { it.isNotEmpty() }; if (w.isEmpty()) 0f else w.count { it in k } / w.size.toFloat() }
        /** [all]: every word said has to be in the name. */
        private fun near(t: List<String>, least: Float, all: Boolean = false): Hit? { for (q in listOf(t.joinToString(" "), nameKey(t)).distinct()) { val k = nameKey(t).split(' ').toSet()
                val b = Catalog.search(q, null, mine, 24, diet).filter { f -> !all || nameKey(f.key()).split(' ').let { a -> k.all { it in a } } }.map { it to cover(it, k) + (if (it.packaged) 0f else .15f) }.maxByOrNull { it.second }; if (b != null && b.second >= least) return Hit(t, b.first, null, false) }; return null }
        /** The foods in a run of words that has no comma in it. */
        fun all(t0: List<String>, counted: Boolean): List<Hit> { val t = t0.filter { rough(it) !in FILL }.ifEmpty { return emptyList() }
            (exact(t) ?: made(t))?.let { h -> val parts = if (counted && h.food?.serving?.contains('+') == true) split(t) else null; return parts ?: listOf(h) } // "3 idli sambar" is three idlis, not three plates
            val s = split(t); if (s != null && s.all(::everyday)) return s
            near(t, .65f, true)?.let { return listOf(it) }; if (s != null) return s; near(t, .35f)?.let { return listOf(it) }
            val less = t.filter { key(it) !in ADJ }; if (less.isNotEmpty() && less.size < t.size) return all(less, counted).map { Hit(if (it.said.size == less.size) t else it.said, it.food, it.daily, it.sure, it.water) }
            // Part of it is known: "jeera masala wali dal" is at least a dal. The rest is only there to be shown.
            for (len in t.size - 1 downTo 1) for (i in t.size - len downTo 0) exact(t.subList(i, i + len))?.let { h -> if (h.daily != null || len > 1) return listOf(Hit(t, h.food, h.daily, false, h.water)) }
            if (t.any { SAME[key(it)] == SABZI }) n.daily[SABZI]?.let { return listOf(Hit(t, it[0].food, it[0], false)) }
            return listOf(near(t, -.5f) ?: near(t.takeLast(1), .3f)?.let { Hit(t, it.food, null, false) } ?: Hit(t, null, null, false)) }
    }
    private val SABZI = key("sabzi")
    private val DISH = "sandwich cake roll soup juice shake milkshake smoothie salad pizza burger paratha dosa pasta noodle raita pulao uttapam omelette toast halwa kheer barfi ladoo cutlet tikki pakora samosa kachori momo fries curry kofta idli upma biryani manchurian sabzi maggi".split(' ').map(::nameKey).toSet()
    private val WITHIN = "cheese fruit tomato onion corn mushroom egg chicken paneer banana mango apple chocolate vegetable veg garlic potato spinach beetroot carrot coconut pineapple strawberry orange lemon cucumber soya tofu moong oats ragi peas capsicum cabbage cauliflower mutton fish keema mix masala".split(' ').map(::nameKey).toSet()

    // ── putting it together ───────────────────────────────────────────────────────────────────────────────
    private class Q(val n: Float?, val size: Float, val unit: String?)
    private sealed interface Bit { class Num(val q: Q) : Bit; class Run(val w: MutableList<String>) : Bit; class Mark(val m: Meal) : Bit; data object Stop : Bit }

    /** A number, a size and a unit from [at] on, "half a small bowl of", and where it ends. */
    private fun quantity(t: List<String>, at: Int, named: (Int) -> Boolean): Pair<Q, Int>? { var i = at; var n: Float? = null; fun w(k: Int) = t.getOrNull(k) ?: ""
        PLUS[w(i)]?.let { p -> val x = number(w(i + 1)); if (x != null) { n = x + p; i += 2 } else if (w(i).startsWith("sav") || w(i).startsWith("saw")) { n = 1.25f; i++ } else if (p < 0) { n = .75f; i++ } }
        if (n == null) number(w(i))?.let { n = it; i++; if (it >= 1 && '/' in w(i)) number(w(i))?.let { x -> n = it + x; i++ } }
        if (n != null) { while (w(i) == "a" || w(i) == "an") i++; if (w(i) == "dozen" || w(i) == "darjan") { n = n!! * 12; i++ } } else if (w(i) == "dozen") { n = 12f; i++ }
        var size = 1f; val from = i; while (SIZE[w(i)] != null) size *= SIZE.getValue(w(i++))
        val u = if (w(i).isEmpty() || i > at && named(i)) null else UNIT[key(w(i))]; if (u != null) i++ else if (n == null) return null else if (i > from && (w(i).isEmpty() || key(w(i)) in JOIN)) { i = from; size = 1f }
        if (u != null) while (w(i).isNotEmpty() && key(w(i)) in OF) i++
        return Q(n, size, u) to i }

    /** Cuts a stretch without commas into numbers, names, meals and stops. */
    private fun cut(chunk: String, f: Finder): List<Bit> { val t = chunk.split(' ').filter { it.isNotEmpty() && it.any(Char::isLetterOrDigit) }; val out = ArrayList<Bit>(); var i = 0
        fun word(w: String) { val r = out.lastOrNull(); if (r is Bit.Run) r.w += w else out += Bit.Run(mutableListOf(w)) }
        /** A name that holds a number, a unit or an "and" itself: chicken 65, half fry, cup cake, aloo paratha with curd. */
        fun whole(at: Int): Int { for (j in minOf(t.size, at + 6) downTo at + 2) { val s = t.subList(at, j); val inside = s.any { key(it) in JOIN && it != "n" }; if (inside && key(s.last()) in JOIN) continue; val odd = s.first().let { number(it) != null && it != "a" && it != "an" || SIZE[it] != null || UNIT[key(it)] != null } || s.last().let { it[0].isDigit() || UNIT[key(it)] != null }; if (!inside && !odd) continue
                val k = nameKey(s); if (inside) { if (k in f.n.joined || k.replace(" ", "") in f.n.joined) return j } else if (k.contains(' ') && (k in f.n.daily || k in f.n.by || k in f.learned || k.replace(" ", "") in f.n.tight)) return j }; return 0 }
        while (i < t.size) { val j = whole(i); if (j > 0) { word(t.subList(i, j).joinToString(" ")); i = j; continue }
            val k = key(t[i]); MEAL[k]?.let { out += Bit.Mark(it); i++ } ?: run {
                val q = quantity(t, i) { whole(it) > 0 }; if (q != null) { out += Bit.Num(q.first); i = q.second } else { if (k in JOIN) out += Bit.Stop else word(t[i]); i++ } } }
        return out }

    /** What [text] says was eaten, in the order it was said. [learned] is what a name stood for the last time somebody corrected it. */
    fun read(text: String, mine: List<Food> = emptyList(), learned: Map<String, String> = emptyMap(), diet: Diet = Diet.All): List<Bite> {
        val f = Finder(names(), mine, learned, diet); val out = ArrayList<Bite>(); var open = 0; var next: Meal? = null
        for (chunk in tidy(text).split(',')) { val from = out.size; val seg = ArrayList<Bit>()
            fun done() { if (seg.isEmpty()) return; bites(seg, f, next, out); seg.clear() }
            for (b in cut(chunk, f)) when (b) { is Bit.Stop -> done()
                // "poha for breakfast" is about what came before, "breakfast: poha" about what comes after.
                is Bit.Mark -> { done(); if (next == null && out.size > from) { for (i in open until out.size) out[i] = out[i].with(meal = b.m) } else next = b.m; open = out.size }
                else -> seg += b }
            done() }
        return out }

    private fun bites(seg: List<Bit>, f: Finder, meal: Meal?, out: MutableList<Bite>) {
        val runs = seg.count { it is Bit.Run }; if (runs == 0) return; val after = seg.first() is Bit.Run && seg.last() is Bit.Num && seg.size - runs >= runs // "roti 2, dal 1 katori"
        val list = ArrayList<Pair<Hit, Q?>>(); var q: Q? = null; val lead = seg.first() is Bit.Num
        seg.forEachIndexed { i, b -> if (b is Bit.Run) { val x = if (after) null else q; q = null; f.all(b.w.flatMap { it.split(' ') }, x?.n != null && x.unit == null).forEachIndexed { k, h -> list += h to if (k == 0) x else null } }
            else if (b is Bit.Num) { val l = list.lastOrNull(); val free = l != null && l.second == null
                // "poori 4 aloo sabzi" is four pooris, but "dal 2 roti" is two rotis: only things that come in pieces take a number after them.
                val back = after || seg.getOrNull(i + 1) !is Bit.Run || !lead && free && b.q.unit == null && l!!.first.let { h -> (h.daily?.unit ?: h.food?.let(::own)?.unit ?: "serving").let { it.isNotEmpty() && it !in HALVES } }
                if (!back) q = b.q else if (free) list[list.lastIndex] = l!!.first to b.q } }
        for ((h, x) in list) out += bite(h, x, meal) }

    private fun bite(h: Hit, q: Q?, meal: Meal?): Bite { val said = h.said.joinToString(" "); val f = h.food; val d = h.daily; val n = q?.n; val u = q?.unit
        if (u == "g" || u == "ml" || u == "kg" || u == "l") return Bite(said, f, (n ?: 1f) * (if (u == "kg" || u == "l") 1000f else 1f), 1f, "", meal, h.sure, h.water)
        if (h.water) return Bite(said, null, n ?: 1f, when (u) { "bottle" -> 500f; "cup" -> 150f; "mug" -> 300f; "katori" -> 150f; else -> 250f } * (q?.size ?: 1f), if (u == null || u == "piece") "glass" else u, meal, true, true)
        if (f == null) return Bite(said, null, n ?: 1f, 100f, "serving", meal, false)
        val own = if (d != null) Own(d.one, d.n, d.unit) else own(f); val (one, name) = weigh(f, own, u)
        // "2 idli" is two of them. No number is the usual helping, but one when a unit was named: "a bowl of dal", "slice of bread".
        val count = n ?: if (u == null || u == "piece" && own.n > 1) own.n else 1f
        return if (name.isEmpty()) Bite(said, f, count * one * (q?.size ?: 1f), 1f, "", meal, h.sure) else Bite(said, f, count, one * (q?.size ?: 1f), name, meal, h.sure) }

    /** One of a food, how many make a helping, and the word for one. */
    private class Own(val one: Float, val n: Float, val unit: String)
    private val LEAD = Regex("""^(\d+)\s+(.+)$"""); private val MOST = mapOf("bowl" to 250f, "katori" to 200f, "plate" to 300f, "glass" to 300f, "cup" to 240f)
    /** Reads it off the serving: "6 pieces", "bowl", "samosa", "100 g". */
    private fun own(f: Food): Own { val s = f.serving.lowercase().trim(); val g = f.grams.coerceAtLeast(1f)
        if (s == "100 g" || s.isEmpty()) return Own(100f, 1f, ""); if (f.packaged && !f.mine && f.grams == 100f) return Own(if (f.ml || f.cat == "Drinks") 200f else 30f, 1f, "serving") // the pack did not say
         if ('+' in s || s[0] == '1' && s.startsWith("1/") || s.startsWith("half") || s.startsWith("quarter")) return Own(g, 1f, "serving")
        LEAD.find(s)?.let { m -> val k = m.groupValues[1].toFloat(); if (k in 1f..30f) { val w = m.groupValues[2].split(' ').last().let { if (it.length > 3 && it.endsWith("s") && !it.endsWith("ss")) it.dropLast(1) else it }; return Own(g / k, k, if (w.length < 3) "serving" else UNIT[key(w)] ?: w) } }
        val u = s.split(' ').firstNotNullOfOrNull { UNIT[key(it)] }; if (u != null && u != "g" && u != "ml") return Own(if (f.id[0] in 'A'..'Z' && (u == "bowl" || u == "plate")) g.coerceIn(120f, MOST.getValue(u)) else if (f.id[0] in 'A'..'Z') minOf(g, MOST[u] ?: g) else g, 1f, u) // bowls in the recipe table run from 50 to 600 g
        return Own(g, 1f, if (s in ODD || s.length > 12) "serving" else s) }
    private val ODD = setOf("serving", "medium", "large", "small", "fruit", "portion", "dish", "jar", "half", "thali", "full meal", "regular", "full plate", "small pack", "full thali")
    /** How much one [u] of it is. */
    private fun weigh(f: Food, o: Own, u: String?): Pair<Float, String> { if (u == null || u == "piece" || u == o.unit) return o.one to o.unit.ifEmpty { "" }; val whole = o.one * o.n; val dish = o.unit in HALVES
        return when (u) { "katori" -> 150f to u; "bowl" -> (if (o.unit == "katori" && o.one <= 60) o.one * 1.4f else 200f) to u
            // Pieces come as a plate too: a plate of idli is two, a plate of momos six.
            "plate" -> (if (!dish && o.unit.isNotEmpty() && o.one < 130) (if (o.n > 1) whole else o.one * 2) else if (f.serving.contains("plate")) whole.coerceIn(100f, 450f) else if (o.one > 280) o.one else 250f) to u
            "glass" -> 250f to u; "cup" -> (if (f.cat == "Drinks" || f.ml) 150f else 150f) to u; "mug" -> 300f to "mug"; "slice" -> (if (dish || o.unit.isEmpty()) 30f else o.one) to u
            "spoon" -> (if (o.unit == "teaspoon") o.one else 15f) to u; "teaspoon" -> 5f to u; "handful" -> 30f to u; "scoop" -> 60f to u; "can" -> 330f to u; "peg" -> 30f to u
            "bottle" -> (if (f.ml || f.cat == "Drinks") 300f else whole) to u; "packet" -> (if (f.packaged) maxOf(f.grams, 50f) else whole) to u; else -> o.one to o.unit } }

    /** Other foods [b] could have been. */
    fun others(b: Bite, mine: List<Food>, diet: Diet, limit: Int = 5): List<Food> { val k = nameKey(b.said); return (listOf(b.said, k) + k.split(' ').takeLast(1)).flatMap { Catalog.search(it, null, mine, 8, diet) }.distinctBy { it.id }.filter { it.id != b.food?.id }.take(limit) }
    /** The same helping of another food, for when the first guess was wrong. */
    fun swap(b: Bite, f: Food): Bite { val o = own(f); val same = b.unit.isEmpty() || b.unit in HALVES && b.unit != "serving"; return if (same) Bite(b.said, f, b.count, b.one, b.unit, b.meal) else Bite(b.said, f, if (b.food == null) o.n else b.count, if (o.unit.isEmpty()) 100f else o.one, o.unit.ifEmpty { "serving" }, b.meal) }

    /** What the page shows as examples, in every language it can listen to. */
    val TRY = mapOf(Lang.En to listOf("2 roti, dal and a glass of chaas", "Breakfast poha and tea, lunch rajma chawal", "200 g paneer, 10 almonds and a banana"),
        Lang.Hi to listOf("दो रोटी, एक कटोरी दाल और एक गिलास छाछ", "नाश्ते में पोहा और चाय", "आधी प्लेट बिरयानी और रायता"), Lang.Gu to listOf("બે રોટલી, દાળ ભાત, શાક અને છાશ", "સવારે ચા અને બે ખાખરા", "રાત્રે ખીચડી કઢી અને પાપડ"))

    /** Food | g or ml of one | how many when no number is said | what one is called | everyday names. Two foods with a slash: the first that fits the diet. */
    internal const val DAILY = """ASC096|36|2|roti|roti, wheat roti, gehu ki roti, sada roti, tawa roti
e298|40|2|roti|ghee roti, roti with ghee, butter roti, ghee chopdi roti
e299|30|2|roti|roti without oil, sukhi roti, dry roti
e28|60|1|roti|tandoori roti, tandoor roti
e32|80|1|rotla|rotlo, bajra rotlo, bajra roti, bajri rotlo, bajri roti, bajre roti
e33|60|1|roti|jowar roti, jowar rotlo, jowar bhakri, juvar rotlo, juvar roti
ASC150|85|1|roti|makki roti, makai roti, makai rotlo, corn roti
e70|60|1|bhakri|bhakri, biscuit bhakri, wheat bhakri
ASC097|60|1|paratha|paratha, plain paratha, sada paratha
ASC097|80|1|paratha|lachha paratha, laccha paratha
ASC098|95|1|paratha|aloo paratha, aloo stuffed paratha
BFP110|90|1|paratha|methi paratha
OSR104|36|2|thepla|thepla, methi thepla, dhebra, dudhi thepla
ASC107|25|3|puri|puri, plain puri
e101|300|1|plate|puri bhaji, puri sabzi, aloo puri, puri aloo
ASC142|90|1|naan|naan, plain naan, nan
ASC143|60|2|bhatura|bhatura, bhature
e31|100|1|kulcha|kulcha
e339|45|2|pav|pav, pao, ladi pav, bun, paav
u18069|28|2|slice|bread, white bread, bread slice, toast, double roti, bread toast, milk bread
u18075|28|2|slice|brown bread, wheat bread, atta bread, whole wheat bread
u28397|26|2|slice|multigrain bread
OSR102|15|1|khakhra|khakhra, khakhara, methi khakhra
u20045|150|1|katori|rice, white rice, steamed rice, plain rice, boiled rice, sada rice, cooked rice, ubla rice, sadam
u20037|150|1|katori|brown rice
e296|180|1|katori|jeera rice, zeera rice
ASC115|200|1|plate|pulao, pulav, veg pulao, vegetable pulao, pilaf, veg pulav
BFP136|200|1|plate|matar pulao, peas pulao
e81/ASC123|300|1|plate|biryani, biriyani, briyani, biriani
ASC123|250|1|plate|veg biryani, vegetable biryani, paneer biryani
e81|300|1|plate|chicken biryani, chicken dum biryani
ASC122|300|1|plate|mutton biryani
ASC129|250|1|plate|fried rice, veg fried rice, chinese rice
e131|250|1|plate|chicken fried rice
e19|250|1|plate|egg fried rice, egg rice
e18|250|1|plate|schezwan rice, schezwan fried rice, szechwan rice
e204|200|1|bowl|masala rice, tomato rice, veg rice, vagharela rice, tadka rice, vaghareli rice
e346|250|1|bowl|khichdi, dal khichdi, moong khichdi, moong dal khichdi, sadi khichdi
e201|250|1|bowl|masala khichdi, vaghareli khichdi, vagareli khichdi
OSR099|150|1|katori|sabudana khichdi, sago khichdi
e13|350|1|plate|dal chawal, dal rice, dal bhaat, varan bhaat
e11|350|1|plate|rajma chawal, rajma rice
ASC126|200|1|bowl|curd rice, dahi chawal, dahi bhaat
ASC124|200|1|plate|lemon rice
ASC127|200|1|plate|tamarind rice, puliyogare, pulihora, puliyodarai
e40|250|1|bowl|pongal, ven pongal
e161|300|1|bowl|sambar rice, sambar sadam
BFP045|150|1|plate|poha, pauna, pauva, paua, pauna batata, batata pauna, pohe, pauva, batata poha, bateta pauva, kanda poha, kande pohe, veg poha, pauaa, poua
BFP039|150|1|plate|upma, rava upma, sooji upma, suji upma, uppittu, uppma
BFP040|150|1|plate|sevai, semiya upma, vermicelli upma, namkeen sevai
e12|150|1|katori|dal, dal fry, dal tadka, yellow dal, tadka dal, toor dal, varan, pappu, daal, dar
e67|150|1|katori|gujarati dal, khatti meethi dal, khatti mithi dal, mithi dal
OSR139|150|1|katori|dal makhani, kali dal, maa ki dal, black dal
ASC151|150|1|katori|moong dal, yellow moong dal, moong ni dal
ASC157|150|1|katori|masoor dal
OSR142|150|1|katori|chana dal
ASC152|150|1|katori|urad dal, adad dal, adad ni dal
ASC156|150|1|katori|moong, sabut moong, whole moong, green moong, moong sabzi, hara moong
OSR144|150|1|katori|panchmel dal, mixed dal, mix dal
e68|150|1|katori|gujarati kadhi, kadhi, kadi
ASC168|200|1|bowl|punjabi kadhi, kadhi pakora, pakora kadhi, kadhi pakoda
ASC167|150|1|katori|sambar, sambhar, saambar, sambaar
BFP176|150|1|katori|rasam, charu, saaru
ASC165|150|1|katori|rajma, rajmah, rajma masala, rajma curry, kidney beans curry
ASC162|150|1|katori|chole, chana masala, chole masala, kabuli chana, chickpea curry, chickpeas, chhole masala, white chana
ASC161|150|1|katori|kala chana, black chana, chana, chana sabzi, desi chana, chana curry, kale chane
ASC163|150|1|katori|lobia, chawli, chola, chori, black eyed peas
e335|150|1|katori|sabzi, mix veg, mixed veg, mixed vegetable, vegetable, vegetables, veg curry, vegetable curry, mix sabzi, veg sabzi, vegetable sabzi, bhaji, mixed sabzi, veggies, subji bhaji, veg, dry sabzi, green sabzi, lili sabzi, lauki sabzi, dudhi sabzi, turai sabzi, turiya sabzi, tinda sabzi, parwal sabzi, parval sabzi, gilki sabzi, guvar sabzi, gavar sabzi, kaddu, kaddu sabzi, kolu sabzi, capsicum sabzi, veg kolhapuri, veg kadai, veg handi
BFP239|150|1|katori|aloo sabzi, aloo curry, aloo rassa, aloo, rasawala bateta, aloo rasawala, aloo gravy, potato curry
ASC178|120|1|katori|sukhi aloo sabzi, jeera aloo, sukhe aloo, aloo fry, aloo sukhi sabzi, dry aloo
ASC171|150|1|katori|aloo gobi, gobi sabzi, aloo gobi sabzi, gobi aloo
ASC190|150|1|katori|aloo matar, matar aloo, aloo matar sabzi
ASC175|120|1|katori|aloo methi, methi aloo, methi sabzi
BFP257|150|1|katori|aloo palak, palak aloo, palak sabzi, palak, palak bhaji
ASC173|120|1|katori|cabbage sabzi, cabbage, patta gobi sabzi, patta gobi, cabbage matar
e196|120|1|katori|bhindi, bhindi sabzi, bhindi fry, bhindi masala
ASC177|150|1|katori|baingan bharta, bharta, baingan bhartha, olo, ringan olo
e184|150|1|katori|baingan sabzi, bharela ringan, baingan, bharwa baingan, brinjal curry, baingan masala
ASC179|120|1|katori|beans, french beans, fansi, fansi sabzi, beans sabzi, beans poriyal
BFP264|120|1|katori|arbi, arbi sabzi, arvi, arvi sabzi
BFP604|100|1|katori|karela, karela sabzi, bharwa karela, bitter gourd sabzi
e197|120|1|katori|tindora sabzi, tindora, tendli sabzi, ghiloda sabzi
ASC217|150|1|katori|saag, sarson saag, sarson ka saag
ASC214|180|1|katori|dum aloo, aloo dum
e96|200|1|katori|malai kofta, kofta
ASC192|150|1|katori|matar mushroom, mushroom sabzi, mushroom masala, mushroom curry
e341|150|1|katori|soya chunks, soya sabzi, soya bari, nutrela, soya chunks sabzi, soya chunk curry, soya
e66|150|1|katori|sev tameta, sev tamatar, sev tomato sabzi
e58|200|1|katori|undhiyu, undhiyo, oondhiyu
ASC191|180|1|katori|matar paneer, paneer matar
ASC215|180|1|katori|palak paneer, saag paneer, paneer palak
e97|180|1|katori|paneer butter masala, paneer makhani, butter paneer, paneer butter, paneer makhanwala, paneer masala
ASC226|180|1|katori|kadai paneer, karahi paneer, kadhai paneer, paneer kadai
ASC221|180|1|katori|shahi paneer
ASC195|180|1|katori|paneer sabzi, paneer curry, paneer gravy, paneer lababdar, paneer handi
e99|150|1|katori|paneer bhurji, bhurji paneer
e98|25|6|piece|paneer tikka
e333|100|1||paneer, raw paneer, cottage cheese, paneer cubes
u16426|100|1||tofu
u11043|50|1|katori|sprouts, moong sprouts, ankurit moong, fangavela moong, sprouted moong
ASC222|180|1|katori|paneer pasanda
u1129|50|1|egg|egg, boiled egg, ubla egg, uble egg, hard boiled egg, bafela egg, bafelu egg, full boiled egg, half boiled egg
u1124|33|2|piece|egg white, egg whites, egg safedi, white of egg
ASC061|118|1|omelette|omelette, plain omelette, masala omelette
ASC061|59|2|egg|egg omelette, eggs omelette
ASC057|52|1|egg|fried egg, half fry, egg fry, sunny side up, bullseye, egg half fry
ASC059|70|2|egg|egg bhurji, scrambled egg, bhurji
BFP240|180|1|katori|egg curry, egg masala, egg gravy
e103|180|1|plate|bread omelette, omelette bread, bread egg
ASC240|180|1|katori|chicken, chicken curry, chicken gravy, chicken masala, chicken sabzi, murgh curry
ASC242|180|1|katori|butter chicken, chicken makhani, murgh makhani
e86|25|6|piece|chicken tikka
e306|150|1|piece|grilled chicken, tawa chicken, roast chicken piece
u5064|100|1||chicken breast, boiled chicken, boneless chicken
u5073|44|2|piece|chicken leg, chicken drumstick, leg piece, drumstick chicken
e275|120|1|piece|fried chicken, kfc chicken, kfc, crispy chicken
ASC246|180|1|katori|fish, fish curry, fish gravy
e94|120|1|piece|fish fry, fried fish, tawa fish
u15151|85|1|serving|prawns, prawn, jhinga, shrimp
e342|180|1|katori|mutton, mutton curry, gosht, mutton masala, mutton gravy
ASC229|150|1|katori|keema, kheema, keema curry, mutton keema, keema matar
ASC144|40|2|idli|idli, rice idli, plain idli
e43|280|1|plate|idli sambar
BFP436|35|2|vada|medu vada, vada, mendu vada, udid vada
BFP148|80|1|dosa|dosa, plain dosa, sada dosa, paper dosa
ASC146|200|1|dosa|masala dosa
ASC147|100|1|dosa|rava dosa, sooji dosa, suji dosa
ASC148|120|1|uttapam|uttapam, uthappam, onion uttapam, uttappa
BFP153|65|2|appam|appam, aappam
ASC386|30|1|serving|coconut chutney, nariyal chutney, nariyal ki chutney, kopra chutney
ASC387|15|1|spoon|chutney, green chutney, coriander chutney, pudina chutney, lili chutney, hari chutney, mint chutney
ASC361|75|1|samosa|samosa, aloo samosa
ASC365|45|1|kachori|kachori
ASC354|20|5|piece|pakora, veg pakora, bhajiya, pakoras, mixed pakora, mix pakora
ASC352|20|5|piece|onion pakora, kanda bhaji, pyaz pakora
ASC351|20|5|piece|aloo pakora, batata bhaji, bateta bhajiya
ASC474|40|3|piece|dhokla, khaman, khaman dhokla, nylon khaman, khaman dhokhla, dhokhla
e61|17|6|piece|khandvi
e190|20|6|piece|muthiya, muthia, dudhi muthiya, methi muthiya
e72|100|1|slice|handvo, handva
OSR114|150|1|plate|bhel, bhel puri, bhelpuri
e3|25|6|piece|pani puri, golgappa, puchka, gol gappa, pakodi puri
e6|250|1|plate|aloo tikki, tikki, aloo tikki chaat, chaat
e4|180|1|plate|sev puri
e5|200|1|plate|dahi puri
ASC279|60|2|vada|dahi vada, dahi bhalla, dahi vade, dahi bhalle, dahi wada
e104|180|1|sandwich|sandwich, veg sandwich, grilled sandwich, bombay sandwich, vegetable sandwich
e105|150|1|burger|burger, veg burger, aloo tikki burger
e106|170|1|burger|chicken burger
e107|80|2|slice|pizza, veg pizza, cheese pizza, margherita pizza, margherita
u21138|117|1|serving|french fries, fries, finger chips
e14|25|6|piece|momos, momo, veg momos, steamed momos
e16|27|6|piece|chicken momos, chicken momo
e300|150|1|bowl|sprouts chaat, sprout chaat, sprouts salad
e301|150|1|bowl|chana chaat, chickpea chaat
e302|200|1|bowl|fruit chaat
OSR145|250|1|bowl|dal dhokli, varan phal
e171|100|1|katori|poriyal, thoran, cabbage poriyal
OSR002|300|1|glass|sattu, sattu drink, sattu sharbat
ASC283|150|1|katori|makhana kheer
e356|150|1|katori|samo kheer, moraiyo kheer, sama kheer
e17|250|1|plate|noodles, chowmein, chow mein, hakka noodles, veg noodles, chaumin
ASC135|250|1|plate|chicken noodles, chicken chowmein, chicken hakka noodles
ASC028|58|2|piece|chicken sandwich
ASC024|51|2|piece|egg sandwich
e109|280|1|packet|maggi, maggie, instant noodles, megi, maggi noodles, magi
e267|250|1|plate|pasta, red sauce pasta, macaroni
OSR111|180|1|katori|manchurian, veg manchurian, gobi manchurian
ASC366|55|2|cutlet|cutlet, veg cutlet, vegetable cutlet, aloo cutlet
ASC027|58|2|piece|cheese sandwich, cheese toast sandwich
ASC383|40|2|roll|spring roll, spring rolls
e329|200|1|roll|frankie, roll, kathi roll, veg roll, veg frankie, wrap
OSR112|400|1|plate|pav bhaji, pao bhaji
e0|150|1|piece|vada pav, wada pav, batata vada pav
e183|55|2|piece|batata vada, aloo bonda, bateta vada
e9|400|1|plate|chole bhature, chana bhatura, chole bhatura
e140|30|1|packet|chips, wafers, wafer, potato chips, aloo chips, potato wafers, lays, lays chips, vefar
e137|30|1|handful|namkeen, farsan, chivda, chevdo, mixture, chevda, chewda, nasto namkeen
e136|30|1|handful|bhujia, sev, aloo bhujia, aloo sev
e60|30|1|handful|gathiya, ganthiya, gathia
e138|15|3|piece|chakli, chakri, murukku
e134|30|1|handful|roasted chana, bhuna chana, chana jor, shekela chana, bhuna hua chana
u16087|28|1|handful|peanuts, peanut, sing dana
u16090|28|1|handful|roasted peanuts, masala peanuts, khari sing, salted peanuts
e135|20|1|bowl|makhana, fox nuts, roasted makhana, phool makhana
u19034|24|1|bowl|popcorn, pop corn
e336|10|1|papad|papad, roasted papad, papadum, sheka papad, bhuna papad
e337|13|1|papad|fried papad, talela papad, tala papad
p8901719134845|6|4|biscuit|parle g, glucose biscuit, parle ji, parle g biscuit
p8901063162914|6|4|biscuit|biscuit, marie biscuit, marie, marie gold, merigold, tea biscuit, chai biscuit
p8901063092617|8|3|biscuit|good day, good day biscuit, butter biscuit
p8901063139213|11|2|biscuit|bourbon, bourbon biscuit, cream biscuit, chocolate biscuit
p7622202253614|10|3|biscuit|oreo, oreo biscuit
e319|13|2|piece|khari, khari biscuit
e347|45|1|piece|gulab jamun, gulab jaman, jamun gulab
e348|50|1|piece|rasgulla, rasagola, rosogolla
e349|70|1|piece|rasmalai, ras malai
e111|30|2|piece|jalebi, jalebee
ASC343|35|1|ladoo|ladoo, besan ladoo
e119|40|1|ladoo|motichoor ladoo, boondi ladoo
ASC335|30|1|piece|barfi, burfi, barfee, mithai, sweet, sweets, meetha
e118|15|2|piece|kaju katli, kaju barfi, kaju katri
ASC293|120|1|katori|halwa, sooji halwa, suji halwa, rava halwa, halva
e194|120|1|katori|sheera, shiro, shira, sheero
ASC295|120|1|katori|gajar halwa, carrot halwa, gajar ka halwa
ASC282|150|1|katori|kheer, rice kheer, chawal ki kheer, doodh pak, khir
e351|100|1|katori|shrikhand, matho
e55|150|1|katori|aam ras, aamras, keri ras, ras
e350|65|1|scoop|ice cream, icecream, vanilla ice cream, aaiskreem
u19120|40|1|piece|chocolate, choklet, chocolate bar
p7622202315152|25|1|piece|5 star, five star, 5star
p8901233029856|13|1|serving|dairy milk, cadbury, dairy milk chocolate
ASC425|60|1|slice|fruit cake, christmas cake, plum cake
ASC420|45|1|piece|cupcake, cup cake, muffin, chocolate muffin
ASC420|60|1|piece|cake, chocolate cake, pastry
e117|25|1|piece|peda, penda, pedha
e127|30|1|piece|sukhdi, gol papdi, golpapdi
e79|100|1|piece|puran poli, vedmi, puranpoli
e67/e12|150|1|katori|gujarati daal
u1174|200|1|glass|milk, plain milk, cow milk, toned milk, white milk, gai milk
u1211|200|1|glass|full cream milk, buffalo milk, bhains milk
u1151|200|1|glass|skimmed milk, skim milk, fat free milk
e289|220|1|glass|bournvita, bournvita milk, horlicks, boost, complan, chocolate milk, bonvita, horlicks milk
e290|200|1|glass|haldi milk, turmeric milk, golden milk, haldar milk
u1116|150|1|katori|curd, plain curd, fresh curd
u1256|150|1|cup|greek yogurt, hung curd
e53|250|1|glass|chaas, masala chaas, salted chaas, plain chaas, chhachh, majjiga, moru
ASC021|250|1|glass|lassi, sweet lassi, meethi lassi, punjabi lassi
ASC022|250|1|glass|salted lassi, namkeen lassi, khari lassi
ASC277|100|1|katori|raita, boondi raita, rayta
ASC273|150|1|katori|cucumber raita, kheera raita, kakdi raita
u1003|5|1|teaspoon|ghee, desi ghee, gee
u1001|5|1|teaspoon|butter, amul butter
u1253|20|1|slice|cheese, cheese slice, cheese cube
u1050|15|1|spoon|malai, cream, fresh cream
u19335|4|1|teaspoon|sugar
u19296|10|1|spoon|honey, shahad, madh, shehad
u19297|15|1|spoon|jam
u16398|16|1|spoon|peanut butter
e49|150|1|cup|tea, masala tea, milk tea, adrak tea, ginger tea, doodh tea, elaichi tea, cutting tea, kadak tea, dudh tea, normal tea, tea with milk, hot tea
e50|150|1|cup|tea nosugar, nosugar tea, masala tea nosugar, milk tea nosugar
u14355|150|1|cup|black tea, kali tea
u14278|150|1|cup|green tea, green tea bag
e344|150|1|cup|lemon tea, nimbu tea, limbu tea
e345|150|1|cup|coffee, milk coffee, hot coffee, nescafe, coffee with milk, instant coffee
e292|150|1|cup|coffee nosugar, nosugar coffee, cappuccino, capuccino
u14209|150|1|cup|black coffee, americano, espresso
e48|150|1|cup|filter coffee, filtar coffee, kaapi, south indian coffee
BFP013|250|1|glass|cold coffee, iced coffee, frappe
u12119|240|1|glass|coconut water, nariyal pani, nariyel pani, tender coconut water, nariyal water
e52|250|1|glass|nimbu pani, limbu pani, lemon water, lemonade, shikanji, limbu sharbat, nimbu sharbat, lime water, nimbu water
e51|250|1|glass|sugarcane juice, ganne ka ras, sherdi no ras, ganna juice, sherdi ras
u9206|250|1|glass|juice, orange juice, fruit juice, mosambi juice, santra juice, fresh juice
u9016|250|1|glass|apple juice
p8901764012914|250|1|glass|cold drink, soft drink, coke, cola, coca cola, pepsi, thums up, thumbs up, thumsup, cold drinks
p8901764112270|250|1|glass|diet coke, coke zero, zero coke
ASC017|250|1|glass|mango shake, mango milkshake, mango milk shake
ASC016|250|1|glass|banana shake, banana milkshake, milkshake, shake, banana milk shake
e130|300|1|glass|protein shake, whey shake
u14058|30|1|scoop|whey, protein powder, whey protein, protein
e288|250|1|glass|aam panna, aam ka panna
e141|250|1|bowl|tomato soup, soup
e146|250|1|bowl|veg soup, vegetable soup, clear soup
u9040|118|1|banana|banana
u9003|180|1|apple|apple, seb, safarjan, sebfal
u9176|200|1|mango|mango, alphonso, hapus, kesar mango
u9200|131|1|orange|orange, santra, narangi, kinnow
u9159|130|1|piece|mosambi, sweet lime, musambi
u9226|145|1|katori|papaya, papita, papaiya, papaiyu
u9139|100|1|guava|guava, amrud, amrood, jamfal, peru, jaamfal
u9286|100|1|katori|pomegranate, anar, dadam, anaar, daadam
u9326|150|1|katori|watermelon, tarbuj, tarbooz, tarbuch
u9181|150|1|katori|muskmelon, kharbuja, kharbooja, teti, sakkar teti
u9132|100|1|katori|grapes, angoor, draksh, angur
u9313|100|1|chikoo|chikoo, chiku, sapota
u9321|155|1|piece|sitafal, sitaphal, custard apple, sharifa
u9421|10|2|date|dates, date, khajur
u12061|1.2|10|almond|almonds, almond, soaked almonds, badam
u12087|1.5|10|piece|cashews, cashew, kaju
u12155|4|2|piece|walnuts, walnut
u12151|.7|15|piece|pistachio, pista, pistachios
u9094|8.5|2|piece|anjeer, dried figs, fig, figs
u9298|10|1|spoon|raisins, raisin, kismis
e343|30|1|handful|dry fruits, dry fruit, mixed nuts, nuts, mewa, sukha mewa, trail mix, suka meva
ASC265|150|1|katori|fruit salad, fruits, fruit, mixed fruit, mixed fruits, phal, fal, fruit bowl
e340|100|1|katori|salad, kachumber, green salad, kachumbar, cucumber salad, onion salad, tomato salad, veg salad
u11205|100|1|piece|cucumber, kakdi, kheera, kakadi, kaakdi
u11282|40|1|piece|onion, raw onion
u11529|100|1|tomato|tomato
u11124|61|1|carrot|carrot
u11081|80|1|piece|beetroot, beet, chukandar
u11365|130|1|potato|boiled potato, bafela bateta, uble aloo
u11510|150|1|piece|sweet potato, shakarkand, shakkariya, shakariya
u11168|100|1|cob|corn, sweet corn, makai, bhutta, makka, boiled corn
ASC507|10|1|spoon|pickle, mango pickle, lemon pickle, aam pickle, keri pickle
ASC050|200|1|bowl|oats, oats with milk, oatmeal, porridge, ots, oats porridge, milk oats, masala oats
BFP577|200|1|bowl|daliya, dalia, namkeen daliya, fada, broken wheat
ASC051|200|1|bowl|corn flakes, corn flakes with milk, cornflakes, cereal, kellogs, kelloggs, chocos
BFP046|110|1|chilla|moong chilla, moong dal chilla, moong dal cheela, moong cheela, moong pudla
BFP047|110|1|chilla|paneer chilla, paneer cheela
ASC461|50|2|chilla|chilla, cheela, besan chilla, besan cheela, pudla, puda, besan puda, besan pudla, chila
ASC046|30|1|slice|garlic toast
e77|50|2|piece|sabudana vada, sago vada
e355|30|1|handful|farali chevdo, farali chivda, vrat namkeen, farali namkeen
e210|25|3|puri|rajgira puri
e211|25|3|puri|kuttu puri, singhara puri, kuttu ki puri, farali puri
e209|200|1|bowl|samo, moraiyo, sama rice, samak rice, vrat ke chawal, samo khichdi, vrat rice, moriyo
e352|150|1|katori|vrat aloo, farali aloo, farali bateta, sendha namak aloo, vrat wale aloo
e353|60|1|roti|rajgira roti, vrat roti, farali roti, rajgira paratha
u14003|330|1|bottle|beer
u14096|150|1|glass|wine, red wine
u14037|30|1|peg|whisky, whiskey, rum, vodka, gin, daru, alcohol
e200|700|1|thali|gujarati thali, thali, veg thali
e221|700|1|thali|punjabi thali"""
}
