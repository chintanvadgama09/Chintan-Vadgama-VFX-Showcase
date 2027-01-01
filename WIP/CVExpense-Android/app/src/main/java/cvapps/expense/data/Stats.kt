package cvapps.expense.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// A one-to-one port of js/data.js, so the phone and the web app always show the same numbers.

class CatSum(val id: String, val v: Double, val n: Int = 0)
class Rating(val score: Double, val level: Int, val proj: Double, val b: Double, val m: Double, val b0: Double, val m0: Double, val rate: Double) {
    val label get() = t("r.l$level")
    val text get() = "%.1f".format(Locale.US, score)
}
/** How a finished month ended. A budget of 0 means it is left out of the total. */
class MonthLeft(val m: Int, val budget: Double, val out: Double) {
    val counted get() = budget > 0
    val left get() = if (counted) budget - out else 0.0
}
class Agg(
    val t: Int, val m: Int, val dayN: Int, val dim: Int, val daysLeft: Int,
    val monthOut: Double, val monthIn: Double, val prevOutToDate: Double, val prevInToDate: Double, val todayOut: Double,
    val budget: Double, val allowance: Double, val cats: List<CatSum>, val biggest: Txn?, val rating: Rating?, val weekOut: Double,
    /** Every earlier month with entries in it, newest first. */
    val past: List<MonthLeft>,
) {
    /** What is left of this month's budget; below zero when it is used up. */
    val left get() = budget - monthOut
    /** What earlier months left over, minus what they overspent. */
    val carry = past.sumOf { it.left }
    val total get() = if (budget > 0 || past.any { it.counted }) carry + left else 0.0
    val pm get() = m - 1
    val net get() = monthIn - monthOut
}

fun compute(txns: List<Txn>, s: Settings): Agg {
    val t = today(); val m = monthOf(t); val pm = m - 1; val dayN = dateOf(t).dayOfMonth
    var monthOut = 0.0; var monthIn = 0.0; var prevOut = 0.0; var prevIn = 0.0; var todayOut = 0.0; var last30 = 0.0; var before = 0.0
    var weekOut = 0.0; val monday = t - (dow(t) + 6) % 7
    val cat = HashMap<String, Double>(); val catN = HashMap<String, Int>()
    var biggest: Txn? = null; val earlier = HashMap<Int, Double>()
    for (x in txns) {
        val a = x.amount
        if (x.mi < m) earlier[x.mi] = (earlier[x.mi] ?: 0.0) + if (x.income) 0.0 else a
        if (x.mi == m) {
            if (!x.income) {
                monthOut += a; cat[x.category] = (cat[x.category] ?: 0.0) + a; catN[x.category] = (catN[x.category] ?: 0) + 1
                if (x.day < t) before += a
                if (biggest == null || a > biggest.amount) biggest = x
            } else monthIn += a
        } else if (x.mi == pm && x.dom <= dayN) { if (x.income) prevIn += a else prevOut += a }
        if (x.income) continue
        if (x.day == t) todayOut += a
        if (x.day in monday..t) weekOut += a
        if (x.day in (t - 29)..t) last30 += a
    }
    val budget = s.monthlyBudget; val dim = daysIn(m); val daysLeft = dim - dayN + 1
    val allowance = if (budget > 0) max(0.0, (budget - before) / daysLeft) else last30 / 30
    val cats = cat.map { (id, v) -> CatSum(id, v, catN[id] ?: 0) }.sortedByDescending { it.v }
    return Agg(t, m, dayN, dim, daysLeft, monthOut, monthIn, prevOut, prevIn, todayOut, budget, allowance, cats, biggest,
        rating(txns, s, t, monthOut, daysLeft), weekOut, earlier.map { (k, v) -> MonthLeft(k, s.budgets[monthKey(k)] ?: budget, v) }.sortedByDescending { it.m })
}

/** Budgets of earlier months that are not written down yet, so a new budget never changes what those months left over. */
fun unkept(a: Agg, s: Settings): Map<String, Double> = if (a.budget <= 0) emptyMap() else a.past.filter { monthKey(it.m) !in s.budgets }.associate { monthKey(it.m) to a.budget }

/** Months until [goal] is saved, going by what the last six months left over. Null when nothing is being saved. */
fun monthsToGo(goal: Double, a: Agg): Int? {
    if (a.carry >= goal) return 0
    val last = a.past.filter { it.counted }.take(6); if (last.isEmpty()) return null
    val each = last.sumOf { it.left } / last.size
    return if (each <= 0) null else Math.ceil((goal - a.carry) / each).coerceAtMost(999.0).toInt()
}

/** Things you log again and again (same note, category and amount), offered as one-tap entries. */
fun habits(txns: List<Txn>, today: Int): List<Txn> = txns.asSequence().takeWhile { it.day > today - 60 }
    .filter { !it.income && it.day <= today && !it.id.startsWith("r_") }.groupBy { Triple(it.note.trim().lowercase(), it.category, it.amount) }.values
    .filter { it.size >= 3 }.sortedByDescending { it.size }.take(6).map { it.first() }

/**
 * Spend rating, 0–5, higher is better. Projects month-end spend from the recent daily pace (one-off big days
 * capped at 2.5× the typical day), then scores it:
 *   ≤60% of budget → 5 · up to budget → 5..3 · budget..max → 3..1 · past max → 1..0
 */
private fun rating(txns: List<Txn>, s: Settings, t: Int, spent: Double, daysLeft: Int): Rating? {
    val b0 = s.monthlyBudget; val m0 = s.maxLimit
    if (b0 == 0.0 && m0 == 0.0) return null
    val b = if (b0 > 0) b0 else m0 * .8
    val m = if (m0 > b) m0 else b * 1.25
    var first = t
    for (x in txns) if (!x.income && x.day < first) first = x.day
    val span = (t - first + 1).coerceIn(1, 30)
    val per = HashMap<Int, Double>()
    for (x in txns) if (!x.income && x.day in (t - span + 1)..t) per[x.day] = (per[x.day] ?: 0.0) + x.amount
    val vals = per.values.sorted()
    val cap = (if (vals.isEmpty()) 0.0 else vals[vals.size shr 1]) * 2.5
    val rate = vals.sumOf { min(it, cap) } / span
    val proj = max(spent, spent + rate * (daysLeft - 1))
    var sc = if (spent >= m) 0.0 else {
        val r = proj / b
        when {
            r <= .6 -> 5.0
            r <= 1 -> 5 - (r - .6) / .4 * 2
            proj <= m -> 3 - (proj - b) / (m - b) * 2
            else -> max(0.0, 1 - (proj - m) / (.25 * m))
        }
    }
    if (spent > b) sc = min(sc, 2.5)
    val score = Math.round(sc.coerceIn(0.0, 5.0) * 10) / 10.0
    val level = if (score >= 4.5) 5 else if (score >= 3.5) 4 else if (score >= 2.5) 3 else if (score >= 1.5) 2 else 1
    return Rating(score, level, proj, b, m, b0, m0, rate)
}

class Pt(val key: Int, val v: Double, val label: String, val title: String)

/** 7D / 30D by day, 6M / 12M by month. key = epoch day or month index. */
fun series(txns: List<Txn>, range: String): List<Pt> {
    val t = today()
    if (range == "7D" || range == "30D") {
        val n = if (range == "7D") 7 else 30; val from = t - n + 1; val v = DoubleArray(n)
        for (x in txns) if (!x.income && x.day in from..t) v[x.day - from] += x.amount
        return List(n) { i ->
            val d = from + i
            Pt(d, v[i], if (n == 7) Lang.loc.dow2[dow(d)] else dateOf(d).dayOfMonth.toString().padStart(2, '0'), fmtDay(d))
        }
    }
    val n = if (range == "6M") 6 else 12; val from = monthOf(t) - n + 1; val v = DoubleArray(n)
    for (x in txns) if (!x.income && x.mi in from until from + n) v[x.mi - from] += x.amount
    return List(n) { i -> val m = from + i; Pt(m, v[i], (if (n == 6) Lang.loc.mon else Lang.loc.mon1)[m % 12], fmtMonth(m)) }
}

/** Spend in the period just before the one [series] covers. */
fun prevTotal(txns: List<Txn>, range: String): Double {
    val n = if (range == "7D") 7 else 30; val t = today()
    return txns.sumOf { if (!it.income && it.day in (t - 2 * n + 1)..(t - n)) it.amount else 0.0 }
}

/** Running spend by day of month: this month up to today, and all of last month. */
fun pace(txns: List<Txn>, a: Agg): Pair<FloatArray, FloatArray> {
    fun cum(m: Int, n: Int): FloatArray {
        val d = DoubleArray(n)
        for (x in txns) if (!x.income && x.mi == m && x.dom <= n) d[x.dom - 1] += x.amount
        var s = 0.0
        return FloatArray(n) { s += d[it]; s.toFloat() }
    }
    return cum(a.m, a.dayN) to cum(a.pm, daysIn(a.pm))
}

class MonthStats(
    val m: Int, val dim: Int, val perDay: DoubleArray, val cats: List<CatSum>, val methods: List<CatSum>,
    val out: Double, val inc: Double, val elapsed: Int, val maxDay: Double, val maxIdx: Int, val zero: Int, val dow: DoubleArray,
) { val avg get() = if (elapsed > 0) out / elapsed else 0.0 }

/** [upTo] limits the stats to the first N days, for fair month-to-date comparisons. */
fun monthStats(txns: List<Txn>, m: Int, upTo: Int = 31): MonthStats {
    val dim = daysIn(m); val per = DoubleArray(dim); val cats = HashMap<String, Double>(); val methods = HashMap<String, Double>()
    var out = 0.0; var inc = 0.0
    for (x in txns) {
        if (x.mi != m || x.dom > upTo) continue
        if (x.income) { inc += x.amount; continue }
        out += x.amount; per[(x.dom - 1).coerceIn(0, dim - 1)] += x.amount
        cats[x.category] = (cats[x.category] ?: 0.0) + x.amount
        val k = x.method.ifEmpty { "other" }; methods[k] = (methods[k] ?: 0.0) + x.amount
    }
    val t = today(); val cm = monthOf(t)
    val elapsed = if (m < cm) dim else if (m == cm) dateOf(t).dayOfMonth else 0
    var maxDay = 0.0; var maxIdx = -1; var zero = 0
    per.forEachIndexed { i, v -> if (v > maxDay) { maxDay = v; maxIdx = i }; if (i < elapsed && v == 0.0) zero++ }
    val sum = DoubleArray(7); val cnt = IntArray(7); val d0 = dow(firstDay(m))
    for (i in 0 until elapsed) { sum[(d0 + i) % 7] += per[i]; cnt[(d0 + i) % 7]++ }
    return MonthStats(m, dim, per,
        cats.map { CatSum(it.key, it.value) }.sortedByDescending { it.v }, methods.map { CatSum(it.key, it.value) }.sortedByDescending { it.v },
        out, inc, elapsed, maxDay, maxIdx, zero, DoubleArray(7) { if (cnt[it] > 0) sum[it] / cnt[it] else 0.0 })
}

/** In and out totals for [n] months ending at [last], in one pass. */
fun monthTotals(txns: List<Txn>, last: Int, n: Int): Pair<DoubleArray, DoubleArray> {
    val inc = DoubleArray(n); val out = DoubleArray(n); val from = last - n + 1
    for (x in txns) { val i = x.mi - from; if (i in 0 until n) { if (x.income) inc[i] += x.amount else out[i] += x.amount } }
    return inc to out
}

// ── insights for the rotating card ────────────────────────────
data class Insight(val k: String, val t: String, val b: String)
fun insights(sn: Snap): List<Insight> {
    val a = sn.a; val cur = sn.cur; val out = ArrayList<Insight>()
    if (sn.txns.isEmpty()) return listOf(
        Insight(t("i.start_k"), t("i.start_t"), t("i.start_b")), Insight(t("i.tip"), t("i.tip1_t"), t("i.tip1_b")), Insight(t("i.tip"), t("i.tip2_t"), t("i.tip2_b")))
    val r = a.rating
    if (r != null && a.monthOut > 0) out += Insight(t("i.rate_k"), t("i.rate_t", "r" to r.text, "l" to r.label),
        t("i.rate_b", "a" to money(r.proj, cur, true), "b" to money(r.b, cur, true)))
    val c = a.cats.firstOrNull()
    if (c != null && a.monthOut > 0) {
        val v = money(c.v, cur)
        out += Insight(t("i.top_k"), t("i.top_t", "c" to sn.s.cat(c.id).name, "p" to Math.round(c.v / a.monthOut * 100)),
            if (c.n == 1) t("i.top_b1", "v" to v) else t("i.top_b", "v" to v, "n" to c.n))
    }
    if (a.prevOutToDate > 0 && a.monthOut > 0) {
        val ch = change(a.monthOut, a.prevOutToDate) ?: 0.0
        out += Insight(t("i.pace_k"), t(if (ch <= 0) "i.pace_less" else "i.pace_more", "p" to abs(Math.round(ch * 100))), t("i.pace_b", "n" to a.dayN, "m" to fmtMonth(a.pm)))
    }
    if (a.dayN >= 3 && a.monthOut > 0) {
        val proj = a.monthOut / a.dayN * a.dim
        out += Insight(t("i.proj_k"), t("i.proj_t", "v" to money(proj, cur, true)), when {
            a.budget == 0.0 -> t("i.proj_none")
            proj > a.budget -> t("i.proj_over", "v" to money(proj - a.budget, cur))
            else -> t("i.proj_under", "v" to money(a.budget - proj, cur))
        })
    }
    val days = DoubleArray(7)
    for (x in sn.txns) if (!x.income && x.day in (a.t - 89)..a.t) days[dow(x.day)] += x.amount
    val best = days.indices.maxBy { days[it] }
    if (days[best] > 0) out += Insight(t("i.rhythm_k"), t("i.rhythm_t", "d" to Lang.loc.dowPl[best]), t("i.rhythm_b", "v" to money(days[best] / 13, cur), "d" to Lang.loc.dowOne[best]))
    a.biggest?.let { x ->
        out += Insight(t("i.big_k"), t("i.big_t", "v" to money(x.amount, cur), "c" to sn.s.cat(x.category).name), (if (x.note.isNotEmpty()) x.note + ", " else "") + relDay(x.day) + ".")
    }
    if (out.isEmpty()) out += Insight(t("i.quiet_k"), t("i.quiet_t"), t("i.quiet_b"))
    return out
}

// ── sample data ───────────────────────────────────────────────
fun sampleData(cur: String): Pair<List<Txn>, Double> {
    val rate = currency(cur).rate; val t = today(); val out = ArrayList<Txn>()
    var seed = 7L
    fun rnd(): Double { seed = seed * 16807 % 2147483647; return (seed - 1) / 2147483646.0 }
    fun pick(vararg a: String) = a[floor(rnd() * a.size).toInt()]
    fun amt(a: Double, b: Double): Double { val v = (a + rnd() * (b - a)) * rate; return if (v >= 50) Math.round(v).toDouble() else Math.round(v * 100) / 100.0 }
    var n = 0
    val stamp = System.currentTimeMillis().toString(36)
    fun add(d: Int, income: Boolean, cat: String, a: Double, note: String, method: String) {
        out += Txn("s$stamp${(n++).toString(36)}", income, a, cat, str(d), method, note, d * 86400000L + n * 1000)
    }
    for (i in 0 until 120) {
        val d = t - i; val dom = dateOf(d).dayOfMonth; val w = dow(d)
        if (dom == 1) { add(d, true, "salary", amt(85000.0, 85000.0), "Monthly salary", "bank"); add(d, false, "home", amt(22000.0, 22000.0), "Rent", "bank") }
        if (dom == 5) add(d, false, "bills", amt(1400.0, 3200.0), "Electricity", "upi")
        if (dom == 8) add(d, false, "subs", amt(649.0, 649.0), "Streaming", "card")
        if (dom == 12) add(d, false, "subs", amt(119.0, 119.0), "Music", "card")
        if (dom == 15) add(d, false, "bills", amt(999.0, 999.0), "Internet", "upi")
        if (dom == 20 && rnd() < .6) add(d, true, "freelance", amt(12000.0, 30000.0), "Client project", "bank")
        if (rnd() < .85) add(d, false, "food", amt(120.0, 650.0), pick("Lunch", "Coffee", "Dinner out", "Food delivery", "Chai & snacks", "Breakfast"), "upi")
        if (rnd() < .35) add(d, false, "transport", amt(60.0, 420.0), pick("Cab", "Metro", "Auto", "Bus pass"), "upi")
        if ((w == 0 || w == 6) && rnd() < .55) add(d, false, "fun", amt(300.0, 1500.0), pick("Movie", "Bowling", "Concert", "Game night"), "card")
        if (w == 6) add(d, false, "groceries", amt(1200.0, 3500.0), "Weekly groceries", pick("upi", "card"))
        if (rnd() < .1) add(d, false, "shopping", amt(800.0, 4500.0), pick("Shoes", "T-shirt", "Headphones", "Online order", "Books"), "card")
        if (rnd() < .08) add(d, false, "fuel", amt(1500.0, 2500.0), "Petrol", "card")
        if (rnd() < .05) add(d, false, "health", amt(300.0, 1800.0), pick("Pharmacy", "Doctor visit"), "upi")
        if (rnd() < .06) add(d, false, "care", amt(200.0, 900.0), pick("Haircut", "Skincare"), "cash")
    }
    return out to Math.round(60000 * rate).toDouble()
}

/** A finished-looking trip to play with. */
fun sampleTrip(cur: String, id: String): Trip {
    val t = today(); val now = System.currentTimeMillis(); val rate = currency(cur).rate
    val who = listOf(t("ln.me"), "Asha", "Ravi", "Zoya").mapIndexed { i, n -> Mate("m$i", n, "", now + i) }; val all = who.map { it.id }; var n = 0
    fun c(day: Int, by: Int, a: Double, cat: String, note: String, ids: List<String> = all): Cost { val v = Math.round(a * rate).toDouble().coerceAtLeast(1.0); return Cost("c${n++}", false, v, note, cat, str(day), "m$by", "", evenSplit(v, ids, cur), true, now - (t - day) * 86400000L + n) }
    val items = listOf(c(t - 4, 0, 6400.0, "travel", "Hotel"), c(t - 4, 1, 1850.0, "food", "Beach dinner"), c(t - 3, 2, 1200.0, "transport", "Scooters", all.drop(1)), c(t - 3, 0, 960.0, "food", "Lunch"), c(t - 2, 3, 2400.0, "fun", "Boat ride"), c(t - 2, 1, 480.0, "food", "Ice cream"))
    return Trip(id, "Goa", 0, cur, false, "", "", emptyList(), who, items, "m0", false, now)
}
