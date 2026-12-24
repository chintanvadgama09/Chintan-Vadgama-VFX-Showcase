package cvapps.startrack.data

import androidx.compose.runtime.Immutable
import kotlin.math.min

/** What a competition can count. Day counts ([days]) add one for each day the thing was done. */
enum class Gauge(val label: String, val unit: String, val icon: String, val days: Boolean, val perDay: Float) {
    Steps("Steps", "steps", "steps", false, 8000f), Water("Water", "L", "drop", false, 2.5f), Minutes("Active minutes", "min", "run", false, 30f), Burned("Calories burned", "kcal", "flame", false, 250f),
    Stars("Daily stars", "stars", "star", false, 3f), Logged("Days logged", "days", "diary", true, 1f), OnTarget("Days on calorie target", "days", "target", true, 1f), Protein("Days protein goal met", "days", "bolt", true, 1f),
    Sugar("Days under the sugar limit", "days", "cookie", true, 1f), Salt("Days under the salt limit", "days", "shield", true, 1f), Plan("Plan goals done", "goals", "check", false, 3f), Own("Your own", "", "sparkle", false, 1f);
    /** One line on how it is counted, for the person choosing. */
    val how get() = when (this) { Steps -> "From your Walk goal, counted by the phone or typed in"; Water -> "Litres drunk"; Minutes -> "Minutes of logged activity"; Burned -> "From logged activity"; Stars -> "Up to three a day"; Logged -> "A day counts with 3 or more things logged"
        OnTarget -> "Within 10% of your own calorie goal"; Protein -> "Your own protein goal"; Sugar -> "Added sugar under 50 g, with 3 or more things logged"; Salt -> "Sodium under 2,000 mg, with 3 or more things logged"; Plan -> "Goals ticked off on your plan"; Own -> "Counts one goal of your plan, like Gym or Push-ups" }
}

/** One thing a competition counts, and the total to reach. Travels as one short string. */
@Immutable
class Metric(val g: Gauge, val target: Float, val name: String = "", val unit: String = "") {
    val title get() = if (g == Gauge.Own) name.ifBlank { "Your own" } else g.label
    val u get() = if (g == Gauge.Own) unit.ifBlank { "times" } else g.unit
    fun encode() = "${g.ordinal}|${Nutri.trim(target)}|${name.take(30).replace('|', '/')}|${unit.take(12).replace('|', '/')}"
    companion object { fun decode(s: String): Metric? = runCatching { val p = s.split('|'); Metric(Gauge.entries[p[0].toInt()], p[1].toFloat().coerceIn(0f, 1e9f), p.getOrElse(2) { "" }, p.getOrElse(3) { "" }) }.getOrNull() }
}

/** Somebody's standing: totals for each metric, their own targets, and the day each target was reached (0 not yet). */
@Immutable
class Player(val uid: String, val name: String, val hue: Int, val v: List<Float>, val goal: List<Float> = emptyList(), val hit: List<Int> = emptyList(), val today: List<Float> = emptyList(), val day: Int = 0)

/**
 * A friendly competition. [mode] 0: the most wins. 1: a race to the same target, first one there wins. 2: everyone has a target of their own, and the best share of it wins.
 * Only the people in [people] can see it, and each of them writes nothing but their own totals.
 */
@Immutable
class Comp(val id: String, val owner: String, val name: String, val start: Int, val end: Int, val mode: Int, val metrics: List<Metric>, val people: List<String>, val players: List<Player>, val nameOf: Map<String, String> = emptyMap()) {
    val days get() = end - start + 1
    fun target(p: Player?, i: Int) = if (mode == 2) p?.goal?.getOrNull(i)?.takeIf { it > 0 } ?: metrics[i].target else metrics[i].target
    fun over(now: Int) = now > end
    fun soon(now: Int) = now < start
    /** The last totals are in: every phone has reported since the end, or a whole day has gone by. Before that the winner could still change. */
    fun settled(now: Int) = over(now) && (now > end + 1 || players.all { it.day > end })
    fun player(uid: String?) = players.firstOrNull { it.uid == uid }
    /** Invited, not answered yet. */
    val waiting get() = people.filter { u -> players.none { it.uid == u } }
    companion object { val MODES = listOf("Most wins", "First to the target", "Everyone's own target") }
}

object Score {
    /** How far along [p] is in metric [i]: a share of the target, or of the leader's total when there is no target. */
    fun part(c: Comp, p: Player, i: Int): Float { val v = p.v.getOrElse(i) { 0f }
        return if (c.mode == 0) { val top = c.players.maxOf { it.v.getOrElse(i) { 0f } }; if (top > 0) v / top else 0f } else { val t = c.target(p, i); if (t > 0) v / t else 0f } }
    /** One number to rank by: the average share over all metrics. A race counts no further than the finish line. */
    fun overall(c: Comp, p: Player) = if (c.metrics.isEmpty()) 0f else c.metrics.indices.map { part(c, p, it).let { x -> if (c.mode == 1) min(x, 1f) else x } }.average().toFloat()
    /** The day the last target was reached, or never. */
    private fun finish(c: Comp, p: Player) = if (c.metrics.indices.all { p.hit.getOrElse(it) { 0 } > 0 }) c.metrics.indices.maxOf { p.hit[it] } else Int.MAX_VALUE
    /** Best first. In a race, whoever crossed every finish line first is ahead of anyone who did it later. */
    fun table(c: Comp): List<Player> = c.players.sortedWith(compareByDescending<Player> { overall(c, it) }.thenBy { if (c.mode == 1) finish(c, it) else 0 }.thenByDescending { it.v.sum() }.thenBy { it.name })
    /** 1 for the first place, with ties sharing a place. */
    fun place(c: Comp, p: Player): Int { val t = table(c); val s = overall(c, p); val f = finish(c, p); return 1 + t.count { overall(c, it) > s + 1e-6f || c.mode == 1 && overall(c, it) >= s - 1e-6f && finish(c, it) < f } }

    /** Totals over the days of [c] so far, from one value per day. Also the day each target was first reached. */
    fun tally(c: Comp, now: Int, goal: List<Float>, value: (Int, Int) -> Float): Triple<List<Float>, List<Int>, List<Float>> {
        val last = min(now, c.end); val v = FloatArray(c.metrics.size); val hit = IntArray(c.metrics.size); val today = FloatArray(c.metrics.size)
        for (i in c.metrics.indices) { val t = if (c.mode == 2) goal.getOrNull(i)?.takeIf { it > 0 } ?: c.metrics[i].target else c.metrics[i].target
            for (d in c.start..last) { val x = value(i, d); v[i] += x; if (d == now) today[i] = x; if (hit[i] == 0 && t > 0 && v[i] >= t - 1e-4f) hit[i] = d } }
        return Triple(v.map { Nutri.trim(it).toFloat() }, hit.toList(), today.map { Nutri.trim(it).toFloat() })
    }
}
