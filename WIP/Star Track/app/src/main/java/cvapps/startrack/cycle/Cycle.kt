package cvapps.startrack.cycle

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The maths behind the cycle: what was, where somebody is today, and what is likely to come. No Android in here.
// Sources: FIGO 2018 (what is normal), Bull et al. 2019 (600,000 cycles: how long the parts are), ASRM 2021 and Wilcox 1995 (the fertile days).

/** What the section is used for. The [adult] ones are offered from eighteen on. */
enum class Way(val label: String, val sub: String, val icon: String, val adult: Boolean) {
    Track("Follow my cycle", "Periods, symptoms and moods", "drop", false), Baby("Trying for a baby", "Fertile days and how to prepare", "heart", true), Bump("I am pregnant", "Week by week, until the birth", "baby", true),
    After("After a birth", "Healing, sleep and your mood", "leaf", true), Change("Pre-menopause", "When cycles begin to change", "sun", true)
}

/** Birth control, because hormones decide whether there is an egg to predict. [stops] the egg, [pack] bleeds by the pack. */
enum class Guard(val label: String, val sub: String, val stops: Boolean = false, val pack: Boolean = false) {
    None("None or condoms", "Nothing that changes the cycle"), Copper("Copper-T", "Periods can be longer and heavier"), Pill("Pill, patch or ring", "Also hormone tablets, for example for PCOS", true, true), Other("Injection, implant or hormonal coil", "Bleeding can get rare or stop", true)
}

/** What a doctor has found before. It sharpens hints and margins. */
enum class Known(val code: Char, val label: String) {
    Pmos('p', "PCOS (now called PMOS)"), Endo('e', "Endometriosis"), Fibroids('f', "Fibroids"), Thyroid('t', "Thyroid"), Anaemia('a', "Low iron"), Sugar('s', "Diabetes"), Pressure('b', "High blood pressure");
    companion object { fun read(s: String) = s.mapNotNull { c -> entries.firstOrNull { it.code == c } }.toSet(); fun write(l: Set<Known>) = entries.filter { it in l }.joinToString("") { "${it.code}" } }
}

/** A bleeding from its first to its last day. [end] is 0 while nobody said that it is over. */
@Immutable
data class Period(val start: Int, val end: Int = 0) {
    val open get() = end == 0
    companion object {
        /** Longer than any period should be, so that one that never stops is still written down as it was. */
        const val LONGEST = 30
        /** Bleeding that starts again this soon after the first day is still the same period. */
        const val SAME = 10

        fun write(l: List<Period>): String = JSONArray(l.map { JSONArray(listOf(it.start, it.end)) }).toString()
        fun read(s: String?): List<Period> = runCatching { val a = JSONArray(s ?: "[]"); clean((0 until a.length()).map { i -> a.getJSONArray(i).let { Period(it.getInt(0), it.getInt(1)) } }) }.getOrDefault(emptyList())

        /** In order and none over another. Two that touch become one. */
        fun clean(l: List<Period>): List<Period> { val out = ArrayList<Period>()
            for (x in l.filter { it.start > 0 }.sortedWith(compareBy({ it.start }, { it.open }))) { val p = if (x.open) x else Period(x.start, x.end.coerceIn(x.start, x.start + LONGEST - 1)); val was = out.lastOrNull()
                val one = was != null && (p.start == was.start || if (was.open) p.start - was.start < SAME else p.start <= was.end + 1)
                if (!one) out += p
                // Twice the same first day: the one that says how long it was knows more.
                else if (p.start == was.start) { if (was.open) out[out.size - 1] = p else if (!p.open) out[out.size - 1] = Period(was.start, max(was.end, p.end)) }
                else out[out.size - 1] = Period(was.start, if (p.open) 0 else min(max(was.end, p.end), was.start + LONGEST - 1)) }
            return out }

        /** Periods from days ticked in a calendar. One day missing in between is still the same period. The one that began on [open] goes on. */
        fun of(days: Set<Int>, open: Int = 0): List<Period> { val out = ArrayList<Period>()
            for (d in days.sorted()) { val was = out.lastOrNull(); if (was != null && d <= was.end + 2 && d - was.start < LONGEST) out[out.size - 1] = Period(was.start, d) else out += Period(d, d) }
            return out.map { if (it.start == open) Period(it.start) else it } }

        /** A period begins on [d]. One written down as beginning a few days later starts earlier now, and one that had just ended goes on. */
        fun begin(l: List<Period>, d: Int): List<Period> { val next = l.firstOrNull { it.start in d + 1 until d + SAME }; return clean(if (next != null) l - next + Period(d, next.end) else l + Period(d)) }
        /** The period that began last before [d] ends on [d]. */
        fun finish(l: List<Period>, d: Int): List<Period> { val p = l.lastOrNull { it.start <= d }?.takeIf { d - it.start < LONGEST } ?: return l; return clean(l - p + Period(p.start, d)) }
        /** Bleeding was written down on [d]. It belongs to a period next to it, or begins a new one. That one stays open only if it is recent. */
        fun flow(l: List<Period>, d: Int, now: Int): List<Period> { val p = l.lastOrNull { it.start <= d }
            if (p != null && (if (p.open) d - p.start < LONGEST else d <= p.end)) return l
            if (p != null && !p.open && d <= p.end + 2) return clean(l - p + Period(p.start, d))
            val next = l.firstOrNull { it.start > d }; if (next != null && next.start - d <= 2) return clean(l - next + Period(d, next.end))
            return clean(l + Period(d, if (next == null && d >= now - 3) 0 else d)) }
    }
}

/** What somebody told about themself. [cycle] and [bleed] count until there are enough cycles of their own. [own] are signs they made up. */
@Immutable
data class Setup(val way: Way = Way.Track, val cycle: Int = 28, val bleed: Int = 5, val wavy: Boolean = false, val guard: Guard = Guard.None, val known: Set<Known> = emptySet(), val own: List<String> = emptyList(),
                 /** Ask for temperature, fluid and tests too. */ val signs: Boolean = false, /** The day the wish for a baby began, or 0. */ val since: Int = 0, val done: Boolean = false, /** Breastfeeding after a birth. */ val feeds: Boolean = false) {
    fun write(): String = JSONObject().put("way", way.name).put("cycle", cycle).put("bleed", bleed).put("wavy", wavy).put("guard", guard.name).put("known", Known.write(known)).put("own", JSONArray(own)).put("signs", signs).put("since", since).put("done", done).put("feeds", feeds).toString()
    companion object {
        fun read(s: String?): Setup = if (s.isNullOrBlank()) Setup() else runCatching { val o = JSONObject(s); val a = o.optJSONArray("own")
            Setup(Way.entries.firstOrNull { it.name == o.optString("way") } ?: Way.Track, o.optInt("cycle", 28).coerceIn(18, 90), o.optInt("bleed", 5).coerceIn(1, 12), o.optBoolean("wavy"), Guard.entries.firstOrNull { it.name == o.optString("guard") } ?: Guard.None, Known.read(o.optString("known")),
                if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }.filter { it.length in 2..29 && it[0] == '+' }.distinct(), o.optBoolean("signs"), o.optInt("since"), o.optBoolean("done"), o.optBoolean("feeds")) }.getOrDefault(Setup())
    }
}

/** The four parts of a cycle. [topic] is where the library explains it. */
enum class Phase(val label: String, val short: String, val topic: String) { Menstrual("Menstrual phase", "Period", "menstrual"), Follicular("Follicular phase", "Follicular", "follicular"), Ovulation("Ovulation phase", "Ovulation", "ovulation"), Luteal("Luteal phase", "Luteal", "luteal") }

/** How an ovulation is known: only counted back from the period, or seen in the fluid, a test, or the temperature. */
enum class Proof(val label: String) { Guess("Counted from your cycle length"), Mucus("From the fluid you noted"), Test("From your ovulation test"), Temp("Seen in your temperature"); /** Good enough to move the next period by. */ val firm get() = this >= Test }
@Immutable data class Ov(val day: Int, val proof: Proof)

/** One cycle, from the first day of a period to the day before the next. An [odd] one is left out of the averages: most likely a period was not written down, or there was a pregnancy. */
@Immutable class Cycle(val start: Int, val length: Int, val bleed: Int, val ov: Ov?, val odd: Boolean) { val next get() = start + length }

/** A period that has not come yet: expected on [start], most likely between [from] and [to]. [ov] is the likely day of the egg before it. */
@Immutable class Ahead(val start: Int, val from: Int, val to: Int, val ov: Int)

/** What a calendar shows for a day. [sure] when the ovulation was seen and not only counted. */
@Immutable data class Mark(val period: Boolean = false, val expected: Boolean = false, val fertile: Boolean = false, val ovulation: Boolean = false, val sure: Boolean = false) { val none get() = !period && !expected && !fertile }

/** Everything that follows from the periods and the days written down, as seen on the day [now]. [gaps] are times without cycles, pregnancies mostly. */
class Story(periods: List<Period>, val logs: Map<Int, DayLog>, val setup: Setup, val now: Int, val gaps: List<IntRange> = emptyList()) {
    val periods = Period.clean(periods.filter { it.start <= now })
    val last: Period? = this.periods.lastOrNull()

    // ── how long it bleeds ──
    /** How many days a period usually lasts: the last six, and what was said at the start as long as there are fewer than three. */
    val bleed: Int = this.periods.filter { !it.open }.takeLast(6).map { it.end - it.start + 1 }.let { l -> val told = max(0f, 1.5f - l.size * .5f); ((l.sum() + told * setup.bleed) / (l.size + told)).roundToInt().coerceIn(1, 12) }

    /** The last day of a period. While nobody said that it is over it is as long as usual, or as long as bleeding was written down. */
    fun endOf(p: Period): Int { if (!p.open) return p.end
        var e = p.start + bleed - 1; var d = p.start; var dry = 0
        while (d <= now && d - p.start < Period.LONGEST && dry < 2) { val b = logs[d]?.bleed; if (b != null && b > Bleed.Spot) { e = max(e, d); dry = 0 } else if (d > e) dry++; d++ }
        val after = this.periods.firstOrNull { it.start > p.start }?.start; return if (after != null) min(e, after - 1) else e }
    /** The period that is going on today, if there is one. */
    val on: Period? = last?.takeIf { now <= endOf(it) }
    /** Nobody said that the last period is over, and it should be by now. */
    val ask: Boolean = last != null && last.open && on == null && now - last.start < 60

    // ── when the egg came ──
    // From the period to the egg is what varies. From the egg to the next period it is about two weeks in everybody, and quite steady in each.
    private fun proof(from: Int, to: Int): Ov? { if (setup.guard.stops || to < from + 5) return null; val days = from + 5..to
        // The first day of the last row of positive tests: the egg follows a day to a day and a half later.
        val test = days.lastOrNull { logs[it]?.lh == 2 }?.let { d -> var a = d; while (a - 1 in days && logs[a - 1]?.lh == 2) a--; a + 1 }; val temp = warm(from, to)?.first
        if (temp != null) return Ov(if (test != null && abs(test - temp) <= 3) ((test + temp) / 2f).roundToInt() else temp, Proof.Temp)
        if (test != null) return Ov(test, Proof.Test)
        // The last day of stretchy fluid. It counts once it has dried up again.
        val wet = days.lastOrNull { logs[it]?.mucus == Mucus.Egg } ?: return null
        return if (wet - from >= 7 && (wet + 1..wet + 3).any { d -> logs[d]?.mucus?.let { it < Mucus.Watery } == true }) Ov(wet, Proof.Mucus) else null }

    /** Finds the step in the waking temperature: three readings above the six before them, the third by 0.2 degrees. Gives the day before the first high one, and the highest of the six, which is where the line between low and high is drawn. */
    fun warm(from: Int, to: Int): Pair<Int, Float>? { val l = (from..to).mapNotNull { d -> logs[d]?.temp?.takeIf { it > 0 }?.let { d to it } }
        for (i in 5..l.size - 3) { val old = l.subList(max(0, i - 6), i); val up = l.subList(i, i + 3); val top = old.maxOf { it.second }
            if (up[0].first - old[0].first <= 11 && up[2].first - up[0].first <= 4 && up[0].first - from >= 6 && up.all { it.second > top + .001f } && up[2].second >= top + .195f) return up[0].first - 1 to top }
        return null }

    // ── the cycles so far ──
    private val lengths = this.periods.zipWithNext { a, b -> b.start - a.start }
    private val middle = lengths.filter { it in 15..120 }.sorted().let { if (it.size >= 3) it[it.size / 2] else setup.cycle }
    /** Somebody whose cycles are known to be long or changing: a long one is real then, and no forgotten period. */
    private val loose = setup.way == Way.Change || Known.Pmos in setup.known
    /** The cycles that are over, oldest first. */
    val cycles: List<Cycle> = this.periods.zipWithNext { a, b -> val n = b.start - a.start; val odd = n < 15 || n > (if (loose) 120f else max(middle * 1.7f, 45f)) || gaps.any { it.first < b.start && it.last >= a.start }
        Cycle(a.start, n, endOf(a) - a.start + 1, if (odd) null else proof(a.start, b.start - 1)?.takeIf { b.start - it.day in 7..19 }, odd) }
    /** The ones that count, newest first, a year at most. */
    val good: List<Cycle> = cycles.filter { !it.odd }.takeLast(12).reversed()

    // ── what to expect ──
    private val weights = good.indices.map { Math.pow(.85, it.toDouble()).toFloat() }
    /** What somebody said about themself still counts until there are three cycles, less with each one. */
    private val told = max(0f, 1.5f - good.size * .5f)
    /** The length to expect. Newer cycles count more. */
    val typical: Float = (good.indices.sumOf { (weights[it] * good[it].length).toDouble() }.toFloat() + told * setup.cycle) / (weights.sum() + told)
    private val spread = sqrt((good.indices.sumOf { val x = good[it].length - typical; (weights[it] * x * x).toDouble() }.toFloat() + 2 * (if (setup.wavy || loose) 25f else 5f)) / (weights.sum() + 2))
    /** Days either way in which about eight of ten periods start. */
    val margin: Int = (1.28f * spread).roundToInt().coerceIn(1, 14)
    /** Days from the egg to the next period: two weeks, and more and more this person's own number once the egg was seen in some cycles. */
    val luteal: Int = good.filter { it.ov?.proof?.firm == true }.take(6).map { (it.next - it.ov!!.day).coerceIn(9, 17) }.let { l -> ((l.sum() + 28f) / (l.size + 2)).roundToInt() }

    val average: Int? = good.take(8).map { it.length }.let { l -> if (l.isEmpty()) null else l.average().roundToInt() }
    val shortest: Int? = good.take(8).minOfOrNull { it.length }; val longest: Int? = good.take(8).maxOfOrNull { it.length }
    /** Longest minus shortest of the last cycles, or null when there are too few to say. */
    val vary: Int? = if (good.size < 3) null else longest!! - shortest!!
    /** Whether the cycle keeps its own rhythm, by FIGO's 7 to 9 days between the shortest and the longest. */
    val rhythm: String get() = when (vary) { null -> "Too early to say"; in 0..9 -> "Regular"; in 10..20 -> "Varies"; else -> "Irregular" }

    // ── today ──
    /** The first day of the cycle that goes on now. Null during a pregnancy, until the first period after it, and when the last one is too long ago. */
    val start: Int? = last?.start?.takeIf { s -> setup.way != Way.Bump && now - s < max(120, (typical * 2.5f).toInt()) && gaps.none { it.last >= s } }
    /** Which day of the cycle today is, counted from 1. */
    val day: Int? = start?.let { now - it + 1 }
    /** The egg seen in this cycle. Null while it is only counted. */
    val seen: Ov? = start?.let { proof(it, now) }
    private val firm = seen?.proof?.firm == true
    /** When the next period is due by the count, whether it came by then or not. */
    val due: Int? = start?.let { s -> if (firm) seen!!.day + luteal else s + typical.roundToInt() }
    private val near = if (firm) min(margin, 3) else margin
    /** Days the period is late. 0 when it is not. */
    val late: Int = if (due != null && now > due) now - due else 0
    /** It can start any day now. */
    val anyDay: Boolean = due != null && on == null && now in due - near..due + near
    /** Later than is usual for this person. */
    val missed: Boolean = late > max(near, 5)
    /** The first day whose part of the cycle nobody can know: the period should have come by then, so the egg came later than counted, or none did. */
    private val lost: Int = if (missed) due!! + max(near, 5) + 1 else Int.MAX_VALUE

    /** The next periods. One that is late is expected from today on. */
    val ahead: List<Ahead> = if (start == null || due == null) emptyList() else { val first = max(due, now); (0..13).map { k -> val at = first + (k * typical).roundToInt(); val m = min(14, (near * sqrt(k + 1f)).roundToInt()); Ahead(at, max(at - m, now), at + m, (if (k == 0) due else at) - luteal) } }
    val next: Ahead? get() = ahead.firstOrNull()

    /** Whether there is an egg to expect at all. */
    val eggs = !setup.guard.stops && setup.way != Way.Bump
    /** The day of the egg in this cycle, seen or counted. */
    val ov: Ov? = if (!eggs || start == null || due == null) null else seen ?: Ov(max(due - luteal, start + 5), Proof.Guess)
    /** The six fertile days that end with the egg: of this cycle, or of the next once they are over. */
    val fertile: IntRange? = (if (ov == null) null else if (now <= ov.day) ov.day else ahead.getOrNull(1)?.ov)?.let { it - 5..it }

    // ── any day ──
    /** The first day of the cycle that [d] is in, past or to come. */
    fun begin(d: Int): Int? = if (start != null && d >= start) (if (d > now) ahead.lastOrNull { it.start <= d }?.start else null) ?: start else periods.lastOrNull { it.start <= d }?.start?.takeIf { s -> d - s < (cycles.firstOrNull { it.start == s }?.length ?: 60) }
    /** The cycle day of [d], counted from 1. */
    fun dayOf(d: Int): Int? = begin(d)?.let { d - it + 1 }
    /** The egg of the cycle that [d] is in. */
    fun egg(d: Int): Ov? { if (!eggs && d >= (start ?: Int.MAX_VALUE)) return null; val s = begin(d) ?: return null; if (s == start) return ov
        cycles.firstOrNull { it.start == s }?.let { c -> return if (c.odd || setup.guard.stops) null else c.ov ?: Ov(max(c.next - luteal, s + 5), Proof.Guess) }
        val i = ahead.indexOfFirst { it.start == s }; return if (i < 0) null else ahead.getOrNull(i + 1)?.let { Ov(it.ov, Proof.Guess) } }
    fun mark(d: Int): Mark { val p = periods.lastOrNull { it.start <= d }; val during = p != null && d <= endOf(p); if (during && (!p.open || d <= now)) return Mark(period = true)
        if (during || d >= now && ahead.any { d in it.start until it.start + bleed }) return Mark(expected = true)
        val o = egg(d) ?: return Mark(); return Mark(fertile = d in o.day - 5..o.day, ovulation = d == o.day, sure = o.proof != Proof.Guess) }
    fun phase(d: Int): Phase? { val m = mark(d); if (m.period || m.expected && d > now) return Phase.Menstrual; if (d in lost..now) return null; val s = begin(d) ?: return null
        val o = egg(d)?.day ?: return null; return if (d < o - 1) Phase.Follicular else if (d <= o + 1 && d - s > 2) Phase.Ovulation else Phase.Luteal }
    val phase: Phase? get() = phase(now)

    /** How likely a pregnancy is from sex on [d]: 0 low, 1 possible, 2 high, 3 the best days. After Wilcox: from one in ten five days before the egg to one in three on its day. */
    fun chance(d: Int): Int? { val o = egg(d) ?: return null; val x = d - o.day; val c = when (x) { in -2..0 -> 3; in -4..-3 -> 2; -5, 1 -> 1; else -> if (o.proof == Proof.Guess && x in -5 - margin..margin) 1 else 0 }
        // While a period is missing the egg may still be on its way, so no day of that time is called safe.
        return if (missed && d >= lost) max(c, 1) else c }

    /** Whole months since the last period ended, for the time around the menopause. */
    val quiet: Int get() = last?.let { ((now - endOf(it)) / 30.44f).toInt().coerceAtLeast(0) } ?: 0
}
