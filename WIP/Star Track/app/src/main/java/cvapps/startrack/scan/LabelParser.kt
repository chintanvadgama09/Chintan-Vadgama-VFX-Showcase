package cvapps.startrack.scan

import cvapps.startrack.data.Nu
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Turns the loose words a text reader finds on a pack into a nutrition table.
 *
 * A text reader returns words, not tables, and its reading order is often wrong on labels. So this works from where the words are:
 *  1. straighten the photo, and learn how lines bend across it (bottles and pouches are curved)
 *  2. find nutrient names, forgiving misread letters
 *  3. follow each name along its line to the numbers on that row
 *  4. group numbers into columns and work out which is "per 100 g", which is "per serve" and which is %RDA
 *  5. hand every plausible reading to [Fusion], which picks the set that adds up
 *
 * No Android classes in here, so it can be tested on a computer with words saved from real photos.
 */

/** One word. ([x0],[y0]) is the middle of its left edge and ([x1],[y1]) the middle of its right edge, so it carries its own tilt. */
class Word(val text: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float, val h: Float, val line: Int)

/** A possible value for one nutrient. Lower [cost] is more believable. */
class Cand(val nu: Nu, val value: Float, val cost: Float, val raw: String, val unitSeen: Boolean = false)

enum class Basis { G100, ML100, SERVE }

class Pass(val cands: List<Cand>, val basis: Basis, val sure100: Boolean, val serving: Float?, val servingMl: Boolean, val pack: Float?, val ingredients: String?, val allergy: List<String>, val text: String,
           /** Where the table is, in the coordinates of the words given: left, top, right, bottom. */
           val area: FloatArray?, val labels: Int, val rda: Map<Nu, Float>, val angle: Float)

/** A list of ingredients read off a pack. [hits] counts the words that belong in one, [items] the things listed, [area] is where it is in the picture and [h] how tall its letters are. */
class Listed(val text: String, val hits: Int, val items: Int, val allergy: List<String>, val area: FloatArray, val h: Float) {
    val score get() = hits * 2 + items
    /** The list, with the pack's allergy note after it when that names something the list does not. */
    fun whole(notes: List<String> = allergy): String { val had = Rater.allergens(text); val more = notes.filter { n -> Rater.allergens(n).any { it !in had } && n !in text }.distinct(); return if (more.isEmpty()) text else "$text\n\nAllergy note: ${more.joinToString(". ")}." }
}

object LabelParser {
    // ── words ──────────────────────────────────────────────────────────────────────────────────────────
    private val VOCAB = listOf(
        "energy", "calories", "calorie", "protein", "proteins", "carbohydrate", "carbohydrates", "carbs", "sugar", "sugars", "added", "total", "fat", "fats", "fatty", "acid", "acids",
        "saturated", "saturates", "unsaturated", "monounsaturated", "polyunsaturated", "mono", "poly", "mufa", "pufa", "trans", "cholesterol", "sodium", "salt", "dietary", "fibre", "fiber", "fibres",
        "potassium", "calcium", "iron", "zinc", "magnesium", "vitamin", "folate", "phosphorus", "caffeine", "omega", "sucrose", "lactose", "fructose", "glucose", "starch", "polyols", "iodine", "taurine", "folic", "niacin", "thiamine", "riboflavin",
        "serve", "serving", "servings", "contribution", "daily", "nutrition", "nutritional", "information", "ingredients", "approximate", "requirement", "average", "allowance", "recommended", "guideline", "calculated",
        "soluble", "insoluble", "which", "from", "content", "value", "values", "contains", "amount", "natural", "refined", "wheat", "flour", "powder", "iodised", "iodized", "flavour", "colour", "milk", "solids", "maltodextrin",
    )
    private val STEM = mapOf("calories" to "energy", "calorie" to "energy", "proteins" to "protein", "carbohydrates" to "carbohydrate", "carbs" to "carbohydrate", "sugars" to "sugar", "fats" to "fat", "acids" to "acid", "saturates" to "saturated",
        "mufa" to "monounsaturated", "pufa" to "polyunsaturated", "sfa" to "saturated", "fiber" to "fibre", "fibres" to "fibre", "serving" to "serve", "servings" to "serve", "nutritional" to "nutrition")
    private val FATLIKE = setOf("fat", "fats", "fal", "fai", "fot", "fet", "far", "tat")
    private val PRE = listOf("total", "added", "saturated", "monounsaturated", "polyunsaturated", "mono", "poly", "trans", "dietary", "nutritional", "nutrition", "carbohydrate", "energy")
    private val OTHER = setOf("phosphorus", "caffeine", "omega", "sucrose", "lactose", "fructose", "glucose", "starch", "polyols", "iodine", "taurine", "folic", "niacin", "thiamine", "riboflavin", "maltodextrin")
    private val FOOT = setOf("requirement", "average", "calculated", "guideline", "recommended", "allowance")

    fun distance(a: String, b: String, limit: Int): Int {
        if (abs(a.length - b.length) > limit) return limit + 1
        var p = IntArray(b.length + 1) { it }; var c = IntArray(b.length + 1)
        for (i in 1..a.length) {
            c[0] = i; var lo = i
            for (j in 1..b.length) { c[j] = min(min(p[j] + 1, c[j - 1] + 1), p[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1); lo = min(lo, c[j]) }
            if (lo > limit) return limit + 1
            val t = p; p = c; c = t
        }
        return p[b.length]
    }

    /** The nearest known word and how many letters were off, or null. */
    private fun stem(w0: String): Pair<String, Int>? {
        val w = w0.lowercase(); if (w.length < 2) return null
        if (w in FATLIKE) return "fat" to if (w.startsWith("fat")) 0 else 1
        if (w in STEM) return STEM.getValue(w) to 0
        if (w in VOCAB) return w to 0
        if (w == "rda" || w == "gda" || w == "dv" || w == "rdas") return "rda" to 0
        val lim = when (w.length) { in 0..4 -> 0; in 5..6 -> 1; in 7..9 -> 2; else -> 3 }
        if (lim == 0) return null
        var best: String? = null; var d = lim + 1
        for (v in VOCAB) { if (v.length < 5) continue; val k = distance(w, v, min(lim, if (v.length < 7) 1 else lim)); if (k < d && k <= (if (v.length < 7) 1 else lim)) { d = k; best = v } }
        return best?.let { (STEM[it] ?: it) to d }
    }

    private class It(val x0: Float, val x1: Float, val y: Float, val h: Float, val line: Int) {
        var stem: String? = null; var off = 0; var word = ""
        var num = Float.NaN; var raw = ""; var unit: String? = null; var pct = false; var less = false; var soft = false; var glued = false
        val isNum get() = !num.isNaN()
        val cx get() = (x0 + x1) / 2
    }

    private val UNITS = mapOf("g" to "g", "gm" to "g", "gms" to "g", "gram" to "g", "grams" to "g", "mg" to "mg", "rng" to "mg", "mq" to "mg", "m9" to "mg", "mcg" to "ug", "ug" to "ug", "\u00b5g" to "ug", "kcal" to "kcal", "kca" to "kcal", "kcai" to "kcal", "keal" to "kcal", "kcals" to "kcal", "cal" to "kcal", "kj" to "kj", "ml" to "ml", "q" to "g")
    private val NUMISH = Regex("""^[(\[<\u2264~]*[\dOoQDlI|SBZ][\dOoQDlI|SBZ.,]*\s*(kcals?|kca[il]|keal|cal|kj|mcg|mg|rng|mq|gms?|g|q|ml|%)?[)\]*#^,;.\u2020/]*$""", RegexOption.IGNORE_CASE)
    private val ZERO = Regex("""^[(\[<]*[OoQD](?:[.,][OoQD0])?\s*(g|q|9|mg|gm|kcal|%|rng)?[*#^,;.)]*$""")
    private val LEX = Regex("""[<\u2264]?\s?(?:\d+(?:[.,]\d+)*|[.,]\d+)|[A-Za-z\u00b5]+|%""")

    private val PAREN_G = Regex("""^\(\s?[09gqaoO]\s?\)?[*,.;:]?$|^[09gqaoO]\)[*,.;:]?$"""); private val PAREN_MG = Regex("""^\(?\s?[mhrn]{1,2}[gq9]\s?\)[*,.;:]?$""")
    /** Undoes the usual misreadings inside one word. Keeps its length wherever it can, so letters stay where they were seen. */
    private fun fix(w: String): String {
        if (w.any { it == '|' || it == '\u00a6' }) return w.replace('|', ' ').replace('\u00a6', ' ').split(' ').joinToString(" ") { if (it.isEmpty()) it else fix(it) } // table borders
        val t = if (Regex("""^T[\dlI]{2,3}\D{0,2}$""").matches(w)) "7" + w.drop(1) else if (Regex("""^L[.,]?\d""").containsMatchIn(w)) "1" + w.drop(1) else w
        if (PAREN_G.matches(t)) return "(g)"; if (PAREN_MG.matches(t)) return "(mg)"
        if (ZERO.matches(t) && t.length <= 6) return t.replace(Regex("[OoQD]"), "0").replace(Regex("^(\\D*0)9"), "$1g")
        if (t.any { it.isDigit() } && NUMISH.matches(t)) {
            val m = Regex("""(kcals?|kca[il]|keal|cal|kj|mcg|mg|rng|mq|gms?|g|q|ml|%)[)\]*#^,;.\u2020/]*$""", RegexOption.IGNORE_CASE).find(t); val cut = m?.range?.first ?: t.length
            return t.substring(0, cut).map { when (it) { 'O', 'o', 'Q', 'D' -> '0'; 'l', 'I', '|' -> '1'; 'S' -> '5'; 'B' -> '8'; 'Z' -> '2'; else -> it } }.joinToString("") + t.substring(cut)
        }
        // "S0DIUM", "PR0TE1N": digits with letters on both sides. "Sugars35" keeps its number.
        if (t.count { it.isLetter() } >= 4 && t.any { it in "015" }) return Regex("(?<=[A-Za-z])[015](?=[A-Za-z]{2})|^[05](?=[A-Za-z]{4})").replace(t) { when (it.value) { "0" -> "o"; "1" -> "l"; else -> "s" } }
        return t
    }

    private fun number(s0: String): List<Float> {
        val s = s0.trimStart('<', '\u2264', ' ')
        val dots = s.count { it == '.' || it == ',' }
        if (dots >= 2) { // two table cells that touch: "1000.0700.0"
            val last = s.length - 1 - s.lastIndexOfAny(charArrayOf('.', ',')); val first = s.indexOfAny(charArrayOf('.', ','))
            if (dots == 2 && last in 1..2 && first + 1 + last < s.length) { val a = s.substring(0, first + 1 + last).replace(',', '.').toFloatOrNull(); val b = s.substring(first + 1 + last).replace(',', '.').toFloatOrNull(); if (a != null && b != null) return listOf(a, b) }
            return listOfNotNull(s.replace(",", "").toFloatOrNull())
        }
        val c = s.indexOf(',')
        if (c > 0 && s.length - c - 1 == 3 && s[0] != '0') return listOfNotNull(s.replace(",", "").toFloatOrNull())
        return listOfNotNull(s.replace(',', '.').toFloatOrNull())
    }

    private fun lex(w: Word): List<It> {
        val t = fix(w.text); if (t.isEmpty()) return emptyList()
        val out = ArrayList<It>()
        fun at(a: Int, b: Int): It { val fa = a.toFloat() / t.length; val fb = b.toFloat() / t.length
            return It(w.x0 + (w.x1 - w.x0) * fa, w.x0 + (w.x1 - w.x0) * fb, w.y0 + (w.y1 - w.y0) * (fa + fb) / 2, w.h, w.line) }
        for (m in LEX.findAll(t)) {
            val s = m.value.trim(); val a = m.range.first; val b = m.range.last + 1
            if (s == "%") { val p = out.lastOrNull(); if (p != null && p.isNum) p.pct = true else out += at(a, b).also { it.word = "%"; it.stem = "rda" }; continue }
            if (s[0].isDigit() || s[0] in "<\u2264.,") {
                val v = number(s); v.forEachIndexed { i, x -> val span = b - a; out += at(a + span * i / v.size, a + span * (i + 1) / v.size).also { it.num = x; it.raw = if (v.size > 1) x.toString() else s; it.less = s[0] == '<' || s[0] == '\u2264'; it.glued = v.size > 1 } }; continue
            }
            val u = UNITS[s.lowercase()]; val p = out.lastOrNull()
            if (u != null) { if (p != null && p.isNum && p.unit == null) p.unit = u else out += at(a, b).also { it.word = s; it.unit = u }; continue }
            // "TotalFat", "ADDEDSUGARS"
            var rest = s; var from = a
            Regex("""(?<=[a-z])(?=[A-Z])""").split(s).let { parts -> if (parts.size in 2..4 && parts.all { it.length > 2 }) { parts.forEach { p2 -> out += at(from, from + p2.length).also { it.word = p2; stem(p2)?.let { r -> it.stem = r.first; it.off = r.second } }; from += p2.length }; rest = "" } }
            while (rest.isNotEmpty()) {
                val whole = stem(rest); val low = rest.lowercase()
                val pre = if (whole != null && whole.second == 0) null else PRE.firstOrNull { low.startsWith(it) && low.length - it.length >= 3 && stem(low.substring(it.length)) != null }
                val piece = if (pre != null) rest.substring(0, pre.length) else rest; val st = if (pre != null) stem(piece) else whole
                out += at(from, from + piece.length).also { it.word = piece; if (st != null) { it.stem = st.first; it.off = st.second } }
                from += piece.length; rest = rest.substring(piece.length)
            }
        }
        return out
    }

    // ── geometry ───────────────────────────────────────────────────────────────────────────────────────
    private class Ln(val x: Float, val y: Float, val len: Float, val slope: Float)
    private class Field(private val lines: List<Ln>, private val h: Float) {
        fun slope(x: Float, y: Float): Float {
            var s = 0f; var w = 0f
            for (l in lines) { val dx = (x - l.x) / (16 * h); val dy = (y - l.y) / (6 * h); val k = l.len * (exp(-(dx * dx + dy * dy)) + 1e-5f); s += k * l.slope; w += k }
            return if (w > 0) s / w else 0f
        }
        /** Height of a printed line at [x], starting from a point on it. */
        fun follow(x0: Float, y0: Float, x: Float): Float { val a = slope(x0, y0); val m = slope((x0 + x) / 2, y0 + a * (x - x0) / 2); val b = slope(x, y0 + m * (x - x0)); return y0 + (x - x0) * (a + 4 * m + b) / 6 }
    }

    private class Lab(val nu: Nu?, val x0: Float, val x1: Float, val y: Float, val h: Float, val line: Int, val at: Int, val end: Int, val off: Int, val salt: Boolean = false) { var unit: String? = null; val cx get() = (x0 + x1) / 2 }

    /** Reads nutrient names out of one line of items. A null nutrient is a name we know but do not keep; it still owns its number. */
    private fun labels(l: List<It>): List<Lab> {
        val out = ArrayList<Lab>(); var i = 0
        fun put(nu: Nu?, a: Int, b: Int, salt: Boolean = false) { val s = l.subList(a, b + 1); out += Lab(nu, s.minOf { it.x0 }, s.maxOf { it.x1 }, s.map { it.y }.average().toFloat(), s.maxOf { it.h }, l[a].line, a, b, s.sumOf { it.off }, salt)
            for (k in b + 1..min(b + 5, l.size - 1)) { val q = l[k]; if (q.isNum) break; if (q.unit != null) { out.last().unit = q.unit; break }; if (q.stem != null && q.stem != "acid" && q.stem != "fat") break } }
        fun st(k: Int) = l.getOrNull(k)?.stem
        while (i < l.size) {
            val s = l[i].stem; var e = i
            fun eat(vararg w: String) { while (st(e + 1) in w) e++ }
            when (s) {
                "energy" -> if (st(i + 1) == "from") { while (e + 1 < l.size && !l[e + 1].isNum) e++; put(null, i, e) } else put(Nu.KCAL, i, i)
                "protein" -> put(Nu.PROTEIN, i, i)
                "carbohydrate" -> put(Nu.CARB, i, i)
                "added" -> if (st(i + 1) == "sugar") { e = i + 1; put(Nu.ADDED, i, e) }
                "sugar" -> put(Nu.SUGAR, i, i)
                "mono", "monounsaturated", "poly", "polyunsaturated" -> { eat("unsaturated", "saturated", "fat", "fatty", "acid"); put(if (s.startsWith("mono")) Nu.MUFA else Nu.PUFA, i, e) }
                "saturated" -> { eat("fat", "fatty", "acid"); put(Nu.SAT, i, e) }
                "unsaturated" -> { eat("fat", "fatty", "acid"); put(null, i, e) }
                "trans" -> { eat("fat", "fatty", "acid"); put(Nu.TRANS, i, e) }
                "fat" -> put(Nu.FAT, i, i)
                "cholesterol" -> put(Nu.CHOL, i, i)
                "sodium" -> put(Nu.SODIUM, i, i)
                "salt" -> put(Nu.SODIUM, i, i, true)
                "fibre" -> put(if (st(i - 1) == "soluble" || st(i - 1) == "insoluble") null else Nu.FIBRE, i, i)
                "potassium" -> put(Nu.POTASSIUM, i, i)
                "calcium" -> put(Nu.CALCIUM, i, i)
                "iron" -> put(Nu.IRON, i, i)
                "zinc" -> put(Nu.ZINC, i, i)
                "magnesium" -> put(Nu.MAGNESIUM, i, i)
                "vitamin" -> { val n = l.getOrNull(i + 1)?.takeIf { !it.isNum && it.word.length <= 2 }?.word?.uppercase(); if (n != null) { e = i + 1; if (l.getOrNull(e + 1)?.let { it.isNum && it.unit == null && it.num < 13 && it.x0 - l[e].x1 < .3f * it.h } == true) e++ }; put(when (n) { "A" -> Nu.VITA; "C" -> Nu.VITC; "D" -> Nu.VITD; else -> null }, i, e) }
                "folate" -> put(Nu.FOLATE, i, i)
                else -> if (s in OTHER) put(null, i, i)
            }
            i = e + 1
        }
        return out
    }

    private class Col(val n: ArrayList<Pair<Lab, It>> = ArrayList()) {
        var h100 = false; var serve = false; var rda = false
        val cx get() = n.map { it.second.cx }.sorted().let { it[it.size / 2] }
        val top get() = n.minOf { it.second.y }
    }

    private fun conv(nu: Nu, v: Float, unit: String?, salt: Boolean): Float? = when {
        salt -> if (unit == "mg") v * .4f else if (v <= 40) v * 400f else null
        nu == Nu.KCAL -> if (unit == "kj") v / 4.184f else v
        nu.unit == "g" -> if (unit == "mg") v / 1000 else if (unit == "kcal" || unit == "kj") null else v
        nu.unit == "mg" -> if (unit == "g") v * 1000 else if (unit == "ug") v / 1000 else if (unit == "kcal" || unit == "kj") null else v
        else -> if (unit == "mg") v * 1000 else v
    }
    /** More than this per 100 g is not food. */
    private fun top(nu: Nu) = when (nu) { Nu.KCAL -> 910f; Nu.TRANS -> 45f; Nu.CHOL -> 3200f; Nu.SODIUM -> 40000f; Nu.IRON, Nu.ZINC -> 200f; else -> if (nu.unit == "g") 100.5f else 9000f }

    // ── the parser ─────────────────────────────────────────────────────────────────────────────────────
    /** The words turned level, in lines, with the tilt of each part of the page. */
    private class Level(val words: List<Word>, val lines: List<List<Word>>, val h: Float, val field: Field, val ang: Float, private val c: Float, private val s: Float) {
        /** A box on the level page, as a box in the photo's own coordinates: left, top, right, bottom. */
        fun back(a: FloatArray): FloatArray { val xs = ArrayList<Float>(); val ys = ArrayList<Float>(); for (x in listOf(a[0], a[2])) for (y in listOf(a[1], a[3])) { xs += x * c + y * s; ys += -x * s + y * c }; return floatArrayOf(xs.min(), ys.min(), xs.max(), ys.max()) }
    }
    /** Straightens the page. Lines with a [key] word on them get the bigger say in which way is up. */
    private fun level(input: List<Word>, key: Regex): Level? {
        if (input.size < 4) return null
        val raw = input.groupBy { it.line }.values.map { l -> val a = l.minBy { it.x0 + it.y0 * 0f }; val b = l.maxBy { it.x1 }
            val first = l.first(); val last = l.last(); val ang = atan2(last.y1 - first.y0, last.x1 - first.x0); val len = hypot(last.x1 - first.x0, last.y1 - first.y0); Triple(ang, len * if (l.any { key.containsMatchIn(it.text) }) 4f else 1f, (a to b)) }
        val sorted = raw.sortedBy { it.first }; val half = sorted.sumOf { it.second.toDouble() } / 2; var acc = 0.0; var ang = 0f
        for (r in sorted) { acc += r.second; if (acc >= half) { ang = r.first; break } }
        val c = cos(-ang); val s = sin(-ang)
        fun rx(x: Float, y: Float) = x * c - y * s
        fun ry(x: Float, y: Float) = x * s + y * c
        val words = input.map { Word(it.text, rx(it.x0, it.y0), ry(it.x0, it.y0), rx(it.x1, it.y1), ry(it.x1, it.y1), it.h, it.line) }
        val byLine = words.groupBy { it.line }.values.map { l -> l.sortedBy { it.x0 } }.filter { l -> val a = l.first(); val b = l.last(); val d = atan2(b.y1 - a.y0, b.x1 - a.x0); abs(d) < .6f || l.size == 1 && l[0].text.length < 4 }
        if (byLine.isEmpty()) return null
        val h = byLine.flatten().map { it.h }.sorted().let { it[it.size / 2] }.coerceAtLeast(1f)
        val field = Field(byLine.mapNotNull { l -> val a = l.first(); val b = l.last(); val len = b.x1 - a.x0; if (len < 3 * a.h) null else Ln((a.x0 + b.x1) / 2, (a.y0 + b.y1) / 2, len, ((b.y1 - a.y0) / len).coerceIn(-.5f, .5f)) }, h)
        return Level(words, byLine, h, field, ang, c, s)
    }
    private val NUTRIENT = Regex("energy|protein|carb|sugar|fat|sodium|cholest", RegexOption.IGNORE_CASE)

    fun parse(input: List<Word>): Pass? {
        // 1. straighten
        val page = level(input, NUTRIENT) ?: return null; val words = page.words; val byLine = page.lines; val h = page.h; val field = page.field

        // 2. items and nutrient names
        val lines = byLine.map { l -> val r = ArrayList<It>(); l.forEach { w -> r += lex(w) }; r }.filter { it.isNotEmpty() }
        for (l in lines) { // units and percent signs that came as their own word
            var i = 0
            while (i < l.size) {
                val q = l[i]; val p = l.getOrNull(i - 1)
                if (p != null && p.isNum && !q.isNum && q.x0 - p.x1 < 1.6f * h) {
                    if (q.word == "%") { p.pct = true; l.removeAt(i); continue }
                    if (q.unit != null && p.unit == null && !p.pct) { p.unit = q.unit; l.removeAt(i); continue }
                }
                // "0 g" and "7.5 g" often come back as "0 9" and "7.5 9"
                // "35.2g" split at a decimal point that was not seen
                if (p != null && p.isNum && q.isNum && p.unit == null && !p.pct && '.' !in p.raw && p.raw.length <= 2 && q.raw.length == 1 && q.unit == "g" && q.x0 - p.x1 < .7f * h) { p.raw = p.raw + "." + q.raw; p.num = p.raw.toFloatOrNull() ?: p.num; p.unit = "g"; l.removeAt(i); continue }
                if (p != null && p.isNum && q.isNum && q.raw == "9" && p.unit == null && !p.pct && q.x0 - p.x1 < .8f * h && !q.pct) { p.unit = "g"; p.soft = true; l.removeAt(i); continue }
                i++
            }
        }
        val labs = lines.flatMap { labels(it) }
        val rowText = rows(byLine, field, h)
        val all = rowText.joinToString("\n")

        // The small print under the table names every nutrient again ("67 g total fat, 22 g saturated fat..."). Leave it out.
        val main = labs.filter { it.nu != null }
        val midY = main.map { it.y }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
        val foot = lines.filter { l -> val y = l[0].y; (l.any { it.stem in FOOT } || l.any { it.isNum && it.num == 2000f && (it.unit == "kcal") }) && y > midY && labs.none { b -> b.nu != null && b.line == l[0].line && l.any { it.isNum && !it.pct && it.num != 2000f && it.cx > b.x1 && it.unit != null } && l.none { it.stem in FOOT } } }.minOfOrNull { it[0].y }
        val inFoot = { y: Float, x: Float -> foot != null && y > foot - .5f * h }
        val keep = labs.filter { !inFoot(it.y, it.x0) }
        val nums = lines.flatMap { l -> l.filter { it.isNum } }.filter { !inFoot(it.y, it.x0) }

        // 3. paragraph labels: "Energy-492kcal, Protein-4.7g, Carbohydrate-73.4g, of which..."
        val inline = lines.count { l -> val ls = labels(l); var k = 0; ls.forEachIndexed { q, b -> val end = ls.getOrNull(q + 1)?.at ?: l.size; if (b.nu != null && (b.end + 1 until end).any { l[it].isNum && !l[it].pct }) k++ }; k >= 2 }
        val serv = serving(all); val pack = pack(all)
        val cands = ArrayList<Cand>(); val rdaSeen = HashMap<Nu, Float>()
        val has100ml = Regex("""100\s*m[lI1]""", RegexOption.IGNORE_CASE).containsMatchIn(all); val has100 = has100ml || Regex("""[1lI][0Oo]{2}\s*(g|q|9)""", RegexOption.IGNORE_CASE).containsMatchIn(all)
        var basis = if (has100ml) Basis.ML100 else Basis.G100
        /** @param units the numbers in this column carry their unit ("12.5 g")  @param dots they are printed with a decimal */
        fun offer(b: Lab, n: It, extra: Float, units: Boolean = false, dots: Boolean = false) {
            val nu = b.nu ?: return; val unit = n.unit ?: b.unit
            if (n.pct) return
            val base = extra + b.off * .12f + (if (n.soft) .1f else 0f) + (if (b.salt) .7f else 0f) + (if (nu == Nu.KCAL && unit == "kj") .45f else 0f)
            val gram = nu.unit == "g"
            fun put(x: Float?, cost: Float) { val v = conv(nu, x ?: return, unit, b.salt) ?: return; if (v <= top(nu)) cands += Cand(nu, v, base + cost, n.raw, n.unit != null) else if (nu == Nu.KCAL && v < 3900) cands += Cand(nu, v / 4.184f, base + cost + .6f, n.raw) }
            // A "g" is often read as a "9": 73.4g -> 73.49, 24g -> 249, 0g -> 09.
            val tail = n.unit == null && b.unit == null && n.raw.length > 1 && n.raw.endsWith("9") && n.raw[n.raw.length - 2] != '.' && nu != Nu.KCAL
            fun bare(x: String) = x.trimStart('<', '\u2264', ' ')
            val ways = ArrayList<Pair<String, Float>>(); ways += bare(n.raw) to (if (tail && gram && units) .9f else 0f)
            if (tail) ways += bare(n.raw).dropLast(1).trimEnd('.', ',') to (if (gram) (if (units || n.raw == "09") 0f else .35f) else if (units) .8f else 1.3f)
            for ((s, c) in ways) { if (s.isEmpty()) continue
                val v = if (n.glued) n.num else number(s).firstOrNull() ?: continue; val dot = '.' in s || ',' in s
                if (dot || !gram) { put(v, c); continue }
                val over = v > top(nu)
                if (s.length >= 2 && s[0] == '0') { put(v / 10, c + .05f); put(v, c + .7f); continue } // "05" is 0.5
                put(v, c + if (dots && v >= 1) .45f else 0f)
                // a decimal point that was not seen: 12.5 -> 125
                if (s.length >= 2) put(v / 10, c + if (over) .25f else if (dots) .55f else 1.3f)
                if (s.length >= 3) put(v / 100, c + if (over) .4f else 1.4f)
            }
        }

        var area: FloatArray? = null
        if (inline >= 2) {
            val stream = lines.sortedBy { it[0].y }.filter { !inFoot(it[0].y, 0f) }
            // stitch lines so that a name at the end of one finds its number at the start of the next
            val flat = ArrayList<It>(); stream.forEach { flat += it }
            val ls = labels(flat)
            ls.forEachIndexed { q, b -> val end = ls.getOrNull(q + 1)?.at ?: flat.size
                val n = (b.end + 1 until min(end, b.end + 6)).map { flat[it] }.firstOrNull { it.isNum && !it.pct } ?: return@forEachIndexed
                offer(b, n, if (n.unit != null) .05f else .4f) }
        } else {
            // 4. follow each row, then sort the numbers into columns
            fun match(shift: (It) -> Float): List<Triple<Lab, It, Float>> = nums.mapNotNull { n ->
                var best: Lab? = null; var score = 9f; var bdy = 0f
                for (b in keep) { if (b.x1 > n.x0 + .6f * h || n.line == b.line && n.cx < b.cx) continue
                    val dy = (n.y - shift(n) - field.follow(b.cx, b.y, n.cx)) / h; if (abs(dy) > .72f) continue
                    val sc = abs(dy) + .012f * (n.x0 - b.x1) / h; if (sc < score) { score = sc; best = b; bdy = dy } }
                best?.let { Triple(it, n, bdy) } }
            fun columns(m: List<Triple<Lab, It, Float>>): List<Col> { val cols = ArrayList<Col>()
                for ((b, n, _) in m.sortedBy { it.second.y }) {
                    val hit = cols.filter { k -> k.n.none { it.first === b } }.minByOrNull { k -> abs(k.n.last().second.cx - n.cx) }
                    val near = hit?.n?.last()?.second
                    if (near != null && (abs(near.cx - n.cx) < 1.7f * h || min(near.x1, n.x1) - max(near.x0, n.x0) > .4f * min(near.x1 - near.x0, n.x1 - n.x0) || abs(near.x1 - n.x1) < .8f * h || abs(near.x0 - n.x0) < .6f * h)) hit.n += b to n else cols += Col(arrayListOf(b to n))
                }
                return cols }
            var m = match { 0f }; var cols = columns(m)
            // a column that sits a little high or low all the way down (perspective) is shifted back, and rows matched again
            val dyOf = HashMap<It, Float>(); m.forEach { dyOf[it.second] = it.third }
            val shift = HashMap<It, Float>()
            for (k in cols) if (k.n.size >= 4) { val md = k.n.map { dyOf.getValue(it.second) }.sorted()[k.n.size / 2]; if (abs(md) > .12f) nums.filter { abs(it.cx - k.cx) < 3 * h }.forEach { shift[it] = md * h } }
            if (shift.isNotEmpty()) { m = match { shift[it] ?: 0f }; cols = columns(m) }
            m.forEach { dyOf[it.second] = it.third }

            if (cols.isNotEmpty()) {
                val big = cols.maxOf { it.n.size }; val good = cols.filter { it.n.size >= max(2, big / 4) || big < 3 }.sortedBy { it.cx }
                val firstRow = good.minOf { it.top }; val lastRow = good.maxOf { k -> k.n.maxOf { it.second.y } }
                val left = good.first().n.minOf { it.first.x0 }
                fun near(x: Float, skip: (Col) -> Boolean = { false }) = good.filter { !skip(it) && it.n.size >= 2 }.minByOrNull { abs(it.cx - x) }?.takeIf { abs(it.cx - x) < 4.5f * h }
                for (l in lines) for ((i, q) in l.withIndex()) {
                    if (q.y > firstRow + 1.5f * h || q.y < firstRow - 11 * h || q.x1 < left) continue
                    if (q.isNum && q.num == 100f && (q.unit != null || l.getOrNull(i + 1)?.unit != null || l.getOrNull(i - 1)?.word.equals("per", true)) && good.none { k -> k.n.any { it.second === q } }) near(q.cx) { it.n.count { p -> p.second.pct } * 2 > it.n.size }?.h100 = true
                    if (q.stem == "rda" || q.stem == "contribution" || q.stem == "daily") near(q.cx)?.rda = true
                    if (q.stem == "serve" && q.y > firstRow - 5 * h) near(q.cx)?.serve = true
                }
                for (k in good) { if (k.n.count { it.second.pct } * 2 > k.n.size) k.rda = true; if (k.h100 && k.n.none { it.second.pct } && k.n.count { it.second.unit != null } > 0) k.rda = false }
                // %RDA columns often have no % sign. Per-100 g is printed first on Indian packs, so a %RDA column is never the only one.
                val live = good.filter { !it.rda || it.h100 }.ifEmpty { good.filter { k -> k.n.count { it.second.pct } * 2 <= k.n.size } }
                val main100 = live.filter { it.h100 }.maxByOrNull { it.n.size } ?: live.filter { it.n.size * 2 >= (live.maxOfOrNull { k -> k.n.size } ?: 0) }.firstOrNull { !it.serve || !has100 } ?: live.maxByOrNull { it.n.size }
                val servCol = live.filter { it !== main100 && it.n.size >= 2 && (it.serve || it.cx > (main100?.cx ?: 0f)) }.maxByOrNull { it.n.size }
                if (main100 != null) {
                    if (!has100 && main100.serve || !main100.h100 && !has100 && serv != null) basis = Basis.SERVE
                    val plain = main100.n.filter { !it.second.pct }; val units = plain.count { it.second.unit != null } >= 2 && plain.count { it.second.unit != null || it.second.raw.endsWith("9") } >= .5f * plain.size && plain.count { it.first.unit != null } < .4f * plain.size
                    val grams = plain.filter { it.first.nu?.unit == "g" }; val dots = grams.size >= 3 && grams.count { '.' in it.second.raw || ',' in it.second.raw } >= .55f * grams.size
                    for ((b, n) in main100.n) offer(b, n, abs(dyOf[n] ?: 0f) * .5f, units, dots)
                    // rows where only a stray number was found
                    for (k in good) if (k !== main100 && k !== servCol && !k.rda) for ((b, n) in k.n) if (b.nu != null && main100.n.none { it.first.nu == b.nu }) offer(b, n, 1.5f)
                    if (servCol != null && basis != Basis.SERVE) {
                        val pair = main100.n.mapNotNull { (b, n) -> val o = servCol.n.firstOrNull { it.first === b }?.second; if (o != null && !o.pct && n.num > 2 && o.num > 0) o.num / n.num else null }.sorted()
                        val r = if (pair.size >= 3) pair[pair.size / 2] else serv?.first?.div(100)
                        if (r != null && r in .02f..5f && (pair.size < 3 || pair.count { abs(it / r - 1) < .12f } * 2 >= pair.size)) for ((b, o) in servCol.n) {
                            if (o.pct || b.nu == null) continue
                            val v = conv(b.nu, o.num / r, o.unit ?: b.unit, b.salt) ?: continue; if (v > top(b.nu)) continue
                            val direct = main100.n.firstOrNull { it.first === b }?.second
                            if (direct == null || abs(direct.num * r - o.num) > .12f * o.num + .15f) cands += Cand(b.nu, tidy(v), .9f, o.raw)
                        }
                    }
                    good.filter { it.rda && it !== main100 }.forEach { k -> k.n.forEach { (b, n) -> if (b.nu != null) rdaSeen.putIfAbsent(b.nu, n.num) } }
                    val rowsIn = good.flatMap { it.n }; val x0 = rowsIn.minOf { it.first.x0 }; val x1 = rowsIn.maxOf { it.second.x1 }
                    area = floatArrayOf(x0 - 2 * h, firstRow - 6 * h, x1 + 4 * h, max(lastRow, main.maxOf { it.y }) + 5 * h)
                }
            }
        }
        if (area == null && main.size >= 2) area = floatArrayOf(main.minOf { it.x0 } - 2 * h, main.minOf { it.y } - 6 * h, max(main.maxOf { it.x1 }, nums.maxOfOrNull { it.x1 } ?: 0f) + 4 * h, main.maxOf { it.y } + 3 * h)
        // back to the photo's own coordinates
        val box = area?.let { page.back(it) }
        return Pass(cands, basis, has100, serv?.first, serv?.second == true, pack, ingredients(byLine, field, h), allergy(byLine), all, box, main.map { it.nu }.distinct().size, rdaSeen, page.ang * 180 / PI.toFloat())
    }

    fun tidy(v: Float) = if (v >= 100) Math.round(v).toFloat() else Math.round(v * 10) / 10f

    // ── the rest of the pack ───────────────────────────────────────────────────────────────────────────
    /** Lines as text, joined with whatever is printed further along the same row. */
    private fun rows(l: List<List<Word>>, f: Field, h: Float): List<String> {
        val s = l.sortedBy { it[0].y0 }; val used = BooleanArray(s.size); val out = ArrayList<String>()
        for (i in s.indices.sortedBy { s[it][0].x0 }) { if (used[i]) continue; used[i] = true; var end = s[i].last(); val t = StringBuilder(s[i].joinToString(" ") { it.text })
            while (true) { val nx = s.indices.filter { !used[it] && s[it][0].x0 > end.x1 - h && s[it][0].x0 - end.x1 < 14 * h && abs(f.follow(end.x1, end.y1, s[it][0].x0) - s[it][0].y0) < .5f * h }.minByOrNull { s[it][0].x0 } ?: break; used[nx] = true; end = s[nx].last(); t.append("  ").append(s[nx].joinToString(" ") { it.text }) }
            out += t.toString() }
        return out
    }

    private val SERVE = listOf(
        Regex("""serv(?:e|ing)s?\s*(?:size)?[^\d\n%]{0,26}?(\d+(?:[.,]\d+)?)\s*(g|gm|gms|m[lI])\b""", RegexOption.IGNORE_CASE),
        Regex("""per\s*serv\w*\s*\(?\s*(\d+(?:[.,]\d+)?)\s*(g|gm|m[lI])\b""", RegexOption.IGNORE_CASE),
        Regex("""\bper\s+(\d+(?:[.,]\d+)?)\s*(g|gm|m[lI])\b""", RegexOption.IGNORE_CASE))
    fun serving(t: String): Pair<Float, Boolean>? { for (r in SERVE) for (m in r.findAll(t)) { val v = m.groupValues[1].replace(',', '.').toFloatOrNull() ?: continue; if (v in 1f..600f && v != 100f) return v to m.groupValues[2].startsWith("m", true) }; return null }
    fun pack(t: String): Float? { val m = Regex("""net\s*(?:wt|weight|qty|quantity|contents?|vol\w*)?\.?[^\d\n]{0,16}(\d+(?:[.,]\d+)?)\s*(kg|g|gm|gms|m[lI]|l|ltr|litres?)\b""", RegexOption.IGNORE_CASE).find(t) ?: return null
        val v = m.groupValues[1].replace(',', '.').toFloatOrNull() ?: return null; val u = m.groupValues[2].lowercase(); return (if (u == "kg" || u == "l" || u.startsWith("lt") || u.startsWith("lit")) v * 1000 else v).takeIf { it in 2f..20000f } }

    private val STOP = Regex("""^\W*(nutrition|allergen|storage|store in|net (wt|w|q|c)|manufactured|mfd|marketed|best before|directions|lic|customer|packed|mrp|batch|cooking|how to|for feedback|country of)""", RegexOption.IGNORE_CASE)
    private val HOLDS = Regex("""(may\s+contain|contains?)\b.*""", RegexOption.IGNORE_CASE)
    /** "Contains wheat and milk", "May contain soy": the pack's own allergy statements. Lines like "Pack contains 1 serve" name no allergen and are left out. */
    private fun allergy(l: List<List<Word>>): List<String> = l.mapNotNull { x -> HOLDS.find(x.joinToString(" ") { it.text })?.value?.trim('.', ' ', ',')?.takeIf { it.length < 160 && Rater.allergens(it).isNotEmpty() } }

    private fun ingredients(l: List<List<Word>>, f: Field, h: Float): String? {
        val start = l.firstOrNull { x -> x.take(2).any { w -> val t = w.text.lowercase().filter { it.isLetter() }; t.length in 9..14 && distance(t.take(11), "ingredients", 3) <= 3 } } ?: return null
        val x0 = start[0].x0; val sh = start.map { it.h }.average().toFloat(); var y = start[0].y0; var x1 = start.last().x1; val out = StringBuilder(start.joinToString(" ") { it.text })
        val rest = l.filter { it !== start && it[0].y0 > start[0].y0 + .3f * sh }.sortedBy { it[0].y0 }
        for (r in rest) { val a = r[0]; val expect = f.follow(x0, y, a.x0); if (a.y0 - expect > 3.2f * sh) break
            if (a.x0 < x0 - 3 * sh || a.x0 > x0 + 5 * sh || a.y0 < expect - .4f * sh) continue
            val t = r.joinToString(" ") { it.text }; if (STOP.containsMatchIn(t)) break
            out.append(' ').append(t); y = a.y0; x1 = max(x1, r.last().x1); if (out.length > 1400) break }
        return out.toString().replace(Regex("""^\W*\w+\s*[:;.\-]*\s*"""), "").trim().takeIf { it.length > 12 }
    }

    // ── a list of ingredients on its own ───────────────────────────────────────────────────────────────
    private val FOODY = Regex("""\b(oil|salt|sugars?|flours?|wheat|maida|atta|besan|suji|milk|powders?|solids|spices?|condiments?|masala|starch|water|emulsifiers?|acidity|acid|regulators?|flavou?rs?|flavou?ring|colou?rs?|preservatives?|antioxidants?|raising|leavening|agents?|stabili[sz]ers?|thickeners?|humectants?|improvers?|sweeteners?|enhancers?|ins|permitted|extracts?|syrup|gram|dal|rice|corn|maize|oats?|onion|garlic|ginger|chill?i|turmeric|coriander|cumin|pepper|cocoa|butter|ghee|cream|cheese|whey|yeast|egg|soya?|gluten|peanuts?|groundnut|cashews?|almonds?|raisins|sesame|mustard|tomato|potato|lentils?|pulses|juice|pulp|concentrate|puree|iodi[sz]ed|edible|vegetable|refined|palm|palmolein|sunflower|cottonseed|coconut|protein|vitamins?|minerals?|lecithin|citric|sodium|potassium|calcium|carbonate|bicarbonate|invert|glucose|dextrose|maltodextrin|fructose|natural|identical|artificial|substances|carbonated|caffeine|gum)\b""", RegexOption.IGNORE_CASE)
    /** A line of the nutrition table, or what follows a list on the pack: a nutrient's name, or mostly numbers. Lists have commas and brackets. */
    private val ROW = Regex("""^\W*(total|energy|protein|carbohydrate|saturated|trans|cholesterol|dietary|sodium|of which|added sugar|per \d|serving|approx|proprietary)""", RegexOption.IGNORE_CASE)
    private fun tableRow(t: String) = t.none { it in ",()[]" } && (ROW.containsMatchIn(t) || t.count { it.isDigit() } >= t.count { it.isLetter() })
    private fun heading(w: Word): Boolean { val t = w.text.lowercase().filter { it.isLetter() }; return t.length in 9..14 && distance(t.take(11), "ingredients", 3) <= 3 }

    /**
     * Finds the list of ingredients, with or without its heading in view: the paragraph with the most words that belong in one.
     * The table next to it, addresses and cooking steps are paragraphs of their own and score lower.
     */
    fun list(input: List<Word>): Listed? {
        val page = level(input, Regex("ingred|contain|,", RegexOption.IGNORE_CASE)) ?: return null; val h = page.h
        val all = page.lines.sortedBy { it[0].y0 }; val head = all.firstOrNull { l -> l.take(3).any(::heading) }; val used = HashSet<List<Word>>(); val paras = ArrayList<List<List<Word>>>()
        fun low(l: List<Word>) = l.map { it.h }.average().toFloat()
        // paragraphs: each line under the one before it, sharing most of its width, and about as tall
        for (first in listOfNotNull(head) + all) { if (!used.add(first)) continue; val p = arrayListOf(first); var x0 = first[0].x0; var x1 = first.last().x1
            while (true) { val last = p.last(); val lh = low(last)
                val nx = all.filter { l -> l !in used && l[0].y0 > last[0].y0 && !l.take(3).any(::heading) }.mapNotNull { l -> val gap = l[0].y0 - page.field.follow(last[0].x0, last[0].y0, l[0].x0); val both = min(x1, l.last().x1) - max(x0, l[0].x0); val lt = low(l)
                    if (gap in .5f * lh..2.4f * lh && both > .6f * min(x1 - x0, l.last().x1 - l[0].x0) && lt in lh * .62f..lh * 1.6f && l[0].x0 > x0 - 4 * h) l to gap else null }.minByOrNull { it.second }?.first ?: break
                val words = nx.joinToString(" ") { it.text }; if (STOP.containsMatchIn(words) || tableRow(words)) break
                used += nx; p += nx; x0 = min(x0, nx[0].x0); x1 = max(x1, nx.last().x1); if (p.size > 40) break }
            paras += p }
        fun text(p: List<List<Word>>) = tidyList(p.joinToString(" ") { l -> l.joinToString(" ") { it.text } })
        fun count(t: String) = FOODY.findAll(t).map { it.value.lowercase() }.toSet().size
        // A heading that stands alone belongs to what is right under it or beside it.
        fun near(p: List<List<Word>>): Boolean { val a = head ?: return false; if (p[0] === a) return true; val f = p[0][0]; return f.y0 - a[0].y0 in -1.2f * h..3.5f * h && f.x0 > a[0].x0 - 4 * h && f.x0 < a.last().x1 + 8 * h }
        val (best, t) = paras.map { it to text(it) }.filter { it.second.length > 12 }.maxByOrNull { (p, t) -> count(t) * 2 + t.count { it == ',' } + if (near(p)) 6 else 0 } ?: return null
        val hits = count(t); val items = parts(t); if (hits < 2 || items < 2 && hits < 3 || !near(best) && (hits < 4 || items < 3)) return null
        val w = best.flatten(); val lh = w.map { it.h }.sorted().let { it[it.size / 2] }
        return Listed(t, hits, items, allergy(page.lines), page.back(floatArrayOf(w.minOf { it.x0 } - 2 * lh, w.minOf { min(it.y0, it.y1) } - 2 * lh, w.maxOf { it.x1 } + 2 * lh, w.maxOf { max(it.y0, it.y1) } + 2.5f * lh)), lh)
    }
    /** Things listed, not counting what is inside brackets. */
    private fun parts(t: String): Int { var deep = 0; var n = 1; for (ch in t) when (ch) { '(', '[' -> deep++; ')', ']' -> deep = max(0, deep - 1); ',', ';' -> if (deep == 0) n++ }; return max(n, t.count { it == ',' } * 2 / 3 + 1) }

    /** Undoes what line breaks and the reader do to a list: words cut in two, and letters read inside additive numbers. */
    fun tidyList(t0: String): String {
        var t = t0.replace(Regex("""\s+"""), " ").trim()
        Regex("""^(?:\S+\s+){0,2}?\W*(\p{L}{9,14})\W*(?=\s|$)""").find(t)?.let { m -> if (distance(m.groupValues[1].lowercase().take(11), "ingredients", 3) <= 3) t = t.substring(m.range.last + 1).trim() }
        t = t.replace(Regex("""(\p{L}{3,})- (?!and\b|or\b)(\p{Ll}{2,})"""), "$1$2")
        t = t.replace(Regex("""(?<![\p{L}\d])(E|INS)?[0-9OoIlS]{3,4}(?=[\s),;.(\]&]|$)""")) { m -> val pre = m.groupValues[1]; val x = m.value.drop(pre.length); if (x.count { it.isDigit() } < 2) m.value else pre + x.map { when (it) { 'O', 'o' -> '0'; 'I', 'l' -> '1'; 'S' -> '5'; else -> it } }.joinToString("") }
        // "INS 322(i)" comes back as "lNS 3220)": no additive from 200 up has four digits.
        t = t.replace(Regex("""(?<![\p{L}\d])[Il1|]?NS ?(?=\d{3})"""), "INS ").replace(Regex("""(?<=INS |\bE)([2-9]\d\d)0\)"""), "$1(i)").replace(Regex("""\blodi(?=[sz]ed)"""), "Iodi").replace(".,", ",")
        return t.replace(Regex("""\s+([,;.)\]])"""), "$1").trim(' ', ':', '-', ';', ',').take(1600)
    }
}
