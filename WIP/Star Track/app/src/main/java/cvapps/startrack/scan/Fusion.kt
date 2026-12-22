package cvapps.startrack.scan

import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** The value chosen for one nutrient. [sure] runs 0 to 1; [worked] means it was calculated from the others, not read. */
class Reading(val nu: Nu, val value: Float, val sure: Float, val worked: Boolean = false)

class Label(val values: Map<Nu, Reading>, val basis: Basis, val serving: Float?, val pack: Float?, val ingredients: String?, val allergy: String?, val text: String, val balanced: Boolean) {
    /** Per 100 g or 100 ml. A label that only prints "per serve" is converted when the serving size is known. */
    fun per100(serve: Float? = serving): Nutri { val k = if (basis == Basis.SERVE && serve != null && serve > 0) 100f / serve else 1f; return Nutri.EMPTY.with(values.mapValues { it.value.value * k }) }
}

/**
 * Collects readings from many camera frames and picks the set that agrees with itself.
 *
 * One frame can misread a digit. The same misreading rarely survives several frames, and it almost never still satisfies
 * energy = 4 x protein + 4 x carbohydrate + 9 x fat with sugar below carbohydrate and saturated fat below total fat.
 */
class Fusion {
    private class Slot(val v: Float) { var s = 0f; var n = 0 }
    private val votes = HashMap<Nu, HashMap<Int, Slot>>()
    private val basis = HashMap<Basis, Float>(); private val servings = HashMap<Float, Float>(); private val packs = HashMap<Float, Float>(); private val rda = HashMap<Nu, HashMap<Float, Float>>()
    private var ingredients: String? = null; private var text = ""; private val allergy = HashMap<Boolean, String>()
    var passes = 0; private set

    @Synchronized fun add(p: Pass, weight: Float = 1f) {
        passes++
        p.cands.groupBy { it.nu to Math.round(it.value * 100) }.forEach { (k, l) ->
            val best = l.minBy { it.cost }; val s = votes.getOrPut(k.first) { HashMap() }.getOrPut(k.second) { Slot(best.value) }
            s.s += weight * exp(-1.6f * best.cost); s.n++ }
        if (p.cands.size >= 2) basis.merge(p.basis, weight * (if (p.sure100) 2f else 1f), Float::plus)
        p.serving?.let { servings.merge(it, weight, Float::plus) }; p.pack?.let { packs.merge(it, weight, Float::plus) }
        p.rda.forEach { (n, v) -> rda.getOrPut(n) { HashMap() }.merge(v, weight, Float::plus) }
        p.ingredients?.let { if (it.length > (ingredients?.length ?: 0)) ingredients = it }
        // of the "contains" and the "may contain" lines, the reading that names the most allergens
        p.allergy.forEach { a -> val may = a.startsWith("may", true); val had = allergy[may]; if (had == null || Rater.allergens(a).size > Rater.allergens(had).size) allergy[may] = a }
        if (p.text.length > text.length) text = p.text
    }

    /** Nutrients seen the same way in several frames, for the live checklist. */
    @Synchronized fun locked(): Map<Nu, Float> = votes.mapNotNull { (n, m) -> val t = m.values.sumOf { it.s.toDouble() }.toFloat(); val b = m.values.maxBy { it.s }; if (b.n >= 2 && b.s / t > .5f || b.s > 2.4f) n to b.v else null }.toMap()

    private class Opt(val v: Float, val cost: Float, val share: Float, val n: Int)

    @Synchronized fun solve(): Label? {
        if (votes.isEmpty()) return null
        val base = basis.maxByOrNull { it.value }?.key ?: Basis.G100; val serve = servings.maxByOrNull { it.value }?.key
        fun opts(n: Nu): List<Opt> {
            val m = votes[n]?.values ?: return emptyList(); val total = m.sumOf { it.s.toDouble() }.toFloat()
            val pct = rda[n]?.maxByOrNull { it.value }?.key
            // In thin fonts a 7 is often read as a 1, hardly ever the other way round. One sighting of the 7 counts for more.
            val s7 = m.associateWith { a -> val k = key(a.v); a.s + if ('7' in k) .6f * m.filter { it !== a && '1' in key(it.v) && it.v < a.v && key(it.v).length == k.length && key(it.v).replace('7', '1') == k.replace('7', '1') }.sumOf { it.s.toDouble() }.toFloat() else 0f }
            val hi = s7.values.max()
            return m.sortedByDescending { s7.getValue(it) }.take(6).map { s ->
                var c = min(3.5f, ln(hi / max(s7.getValue(s), 1e-6f)))
                // the printed %RDA is a second, independent record of the same number
                if (pct != null && serve != null && base != Basis.SERVE && n in DAY) { val unit = n.day / serve; val whole = pct == Math.round(pct).toFloat(); val off = abs(pct * unit - s.v) / max(s.v, .01f); val tenth = if (whole && pct >= 5) abs(pct / 10 * unit - s.v) / max(s.v, .01f) else 9f
                    // an exact match is hard to get by accident, as long as the percentage has enough digits to mean something
                    if (s.v > 0) { if (off < .035f && (pct >= 9 || !whole) || tenth < .035f) c -= 2.4f else if (off < .25f || abs(pct * unit - s.v) < .55f * unit) c -= .9f } }
                Opt(s.v, c, s.s / total, s.n) }
        }
        fun orNone(l: List<Opt>) = l.ifEmpty { listOf(null) }
        val ks = opts(Nu.KCAL); val ps = opts(Nu.PROTEIN); val cs = opts(Nu.CARB); val fs = opts(Nu.FAT)
        // A first digit lost at the edge of a cell: "23.4" seen as "3.4". Only the energy sum can tell, so it costs a lot to believe.
        fun lost(l: List<Opt>) = l + l.take(2).filter { it.v < 10 && it.v != 0f }.flatMap { o -> (1..9).map { d -> Opt(o.v + 10 * d, o.cost + 1.5f, 0f, 1) } }
        val floor = opts(Nu.SUGAR).minByOrNull { it.cost }?.v ?: 0f; val satFloor = opts(Nu.SAT).minByOrNull { it.cost }?.v ?: 0f
        val fib = opts(Nu.FIBRE).minByOrNull { it.cost }?.v ?: 0f
        var best: List<Opt?>? = null; var score = Float.MAX_VALUE; var fit = false
        for (k in orNone(ks)) for (p in orNone(ps)) for (c in orNone(lost(cs))) for (f in orNone(lost(fs))) {
            var s = (k?.cost ?: 0f) + (p?.cost ?: 0f) + (c?.cost ?: 0f) + (f?.cost ?: 0f); var ok = false
            if ((p?.v ?: 0f) + (c?.v ?: 0f) + (f?.v ?: 0f) > 102f && base != Basis.SERVE) s += 5f
            if (c != null && floor > c.v + .4f) s += 1.2f
            if (f != null && satFloor > f.v + .3f) s += 1.2f
            if (k != null && p != null && c != null && f != null) { val e = gap(k.v, p.v, c.v, f.v, fib); ok = e < .07f; s += if (ok) e else min(4f, .6f + (e - .07f) * 12f) }
            else if (k != null) { val part = 4 * (p?.v ?: 0f) + 4 * (c?.v ?: 0f) + 9 * (f?.v ?: 0f); if (part > k.v * 1.1f + 8) s += 2.5f }
            if (s < score) { score = s; best = listOf(k, p, c, f); fit = ok }
        }
        val out = LinkedHashMap<Nu, Reading>(); val core = listOf(Nu.KCAL, Nu.PROTEIN, Nu.CARB, Nu.FAT)
        fun sure(o: Opt, bonus: Float) = (.28f + .44f * o.share + .07f * min(o.n - 1, 3) + bonus).coerceIn(.05f, .99f)
        core.forEachIndexed { i, n -> best?.get(i)?.let { out[n] = Reading(n, it.v, sure(it, if (fit) .24f else -.15f)) } }
        fun under(n: Nu, cap: Float?, slack: Float) {
            val o = opts(n); if (o.isEmpty()) return
            val pick = o.minBy { it.cost + (if (cap != null && it.v > cap + slack) 4f else 0f) - (if (n == Nu.ADDED && it.v == cap) .9f else 0f) }; val bad = cap != null && pick.v > cap + slack
            out[n] = Reading(n, pick.v, sure(pick, if (bad) -.4f else .12f))
        }
        val carb = out[Nu.CARB]?.value; val fat = out[Nu.FAT]?.value
        under(Nu.SUGAR, carb, .4f); under(Nu.ADDED, out[Nu.SUGAR]?.value ?: carb, .4f); under(Nu.SAT, fat, .3f)
        under(Nu.TRANS, fat?.let { f -> f - (out[Nu.SAT]?.value ?: 0f) + .5f }, .3f)
        under(Nu.MUFA, fat, .3f); under(Nu.PUFA, fat, .3f)
        under(Nu.FIBRE, carb, 2f)
        for (n in listOf(Nu.CHOL, Nu.SODIUM) + Nu.micros) under(n, null, 0f)

        // One of the four big ones missing: the other three say what it must be.
        val have = core.filter { it in out }
        if (have.size == 3 && have.all { out.getValue(it).sure > .45f }) {
            val v = { n: Nu -> out.getValue(n).value }
            val (n, x) = when (core.first { it !in out }) {
                Nu.KCAL -> Nu.KCAL to 4 * v(Nu.PROTEIN) + 4 * v(Nu.CARB) + 9 * v(Nu.FAT)
                Nu.PROTEIN -> Nu.PROTEIN to (v(Nu.KCAL) - 4 * v(Nu.CARB) - 9 * v(Nu.FAT)) / 4
                Nu.CARB -> Nu.CARB to (v(Nu.KCAL) - 4 * v(Nu.PROTEIN) - 9 * v(Nu.FAT)) / 4
                else -> Nu.FAT to (v(Nu.KCAL) - 4 * v(Nu.PROTEIN) - 4 * v(Nu.CARB)) / 9
            }
            if (x >= -1.5f && (n == Nu.KCAL || x <= 100)) out[n] = Reading(n, LabelParser.tidy(max(0f, x)), .35f, worked = true)
        }
        return Label(out, base, serve, packs.maxByOrNull { it.value }?.key, ingredients, listOfNotNull(allergy[false], allergy[true]).joinToString(". ").ifEmpty { null }, text, fit)
    }

    private fun key(v: Float) = Nutri.trim(v)

    companion object {
        private val DAY = setOf(Nu.KCAL, Nu.FAT, Nu.SAT, Nu.TRANS, Nu.ADDED, Nu.SODIUM)
        /** How far the printed energy is from the energy the nutrients add up to, as a fraction. Fibre may or may not be counted. */
        fun gap(k: Float, p: Float, c: Float, f: Float, fibre: Float = 0f): Float {
            val e = 4 * p + 4 * c + 9 * f; val d = min(abs(e - k), min(abs(e + 2 * fibre - k), abs(e - 4 * fibre - k)))
            return if (d < 6) 0f else d / max(max(k, e), 25f)
        }
    }
}
