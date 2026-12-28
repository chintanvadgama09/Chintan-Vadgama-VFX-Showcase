package cvapps.startrack.cycle

import androidx.compose.runtime.Immutable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

// What the days written down have in common. Everything here is counted, nothing is guessed: a pattern needs two cycles at least, and says in how many it was seen.

/** One sign over the last cycles. [with] of [of] cycles had it. [near] says when it usually comes: days from the first day of a period, minus is before it. */
@Immutable class Trace(val code: String, val days: Int, val with: Int, val of: Int, val phase: Phase?, val near: Int?, val strong: Int) {
    val label get() = Sign.label(code)
    /** "2 days before your period", when it is that clear. */
    val time: String? get() = near?.let { n -> when { n in -1..1 -> "around the first day of your period"; n < 0 -> "about ${-n} days before your period"; n <= 6 -> "around day ${n + 1} of your period"; else -> null } } ?: phase?.let { when (it) { Phase.Menstrual -> "during your period"; Phase.Follicular -> "in the days after your period"; Phase.Ovulation -> "around ovulation"; Phase.Luteal -> "in the two weeks before your period" } }
}

/** Something worth telling a doctor. [level] 1: at the next visit, 2: make an appointment, 3: today. */
@Immutable class Flag(val id: String, val level: Int, val title: String, val text: String, val topic: String)

/** A sentence about this person, not about people in general. */
@Immutable class Insight(val icon: String, val title: String, val text: String, val topic: String? = null)

/** How a sign did in the last seven days against the seven before. Both numbers are its strengths added up. */
@Immutable class Shift(val code: String, val now: Int, val was: Int) { val word: String get() = when { was == 0 -> "New this week"; now == 0 -> "Gone this week"; now * 3 >= was * 4 -> "More than the week before"; now * 4 <= was * 3 -> "Less than the week before"; else -> "" } }
/** What changed, the biggest change first. Nothing can be said when one of the two weeks has fewer than three days written down. */
fun shifts(logs: Map<Int, DayLog>, now: Int): List<Shift> { val a = now - 6..now; val b = now - 13..now - 7; if (a.count { logs[it]?.told == true } < 3 || b.count { logs[it]?.told == true } < 3) return emptyList(); fun sum(r: IntRange, c: String) = r.sumOf { logs[it]?.signs?.get(c) ?: 0 }
    return (a + b).flatMap { logs[it]?.signs?.keys ?: emptySet() }.distinct().map { Shift(it, sum(a, it), sum(b, it)) }.filter { it.word.isNotEmpty() }.sortedByDescending { kotlin.math.abs(it.now - it.was) } }

class Patterns(val s: Story, private val age: Int, private val bump: Bump? = null, /** Days since a birth, or null. */ private val since: Int? = null) {
    private val teen get() = age < 18
    /** The first days of the last cycles that something was written down in, newest first. The one that goes on now is one of them. */
    private val starts: List<Int> = (listOfNotNull(s.start) + s.good.map { it.start }).filter { a -> val e = s.cycles.firstOrNull { it.start == a }?.next ?: (s.now + 1); (a until e).any { s.logs[it]?.told == true } }.take(7)
    private fun end(a: Int) = s.cycles.firstOrNull { it.start == a }?.next ?: (s.now + 1)
    /** How many cycles there is something to go by from. */
    val cycles get() = starts.size

    /** Every sign of the last cycles, the most frequent first. */
    val traces: List<Trace> by lazy { val by = HashMap<String, ArrayList<Int>>(); for (a in starts) for (d in a until end(a)) s.logs[d]?.signs?.keys?.forEach { by.getOrPut(it) { ArrayList() } += d }
        by.map { (code, days) -> val with = starts.filter { a -> days.any { it >= a && it < end(a) } }; val per = days.mapNotNull { s.phase(it) }.groupingBy { it }.eachCount(); val top = per.maxByOrNull { it.value }?.takeIf { it.value >= days.size * .6f }?.key
            // Where it sits seen from the nearest first day of a period: only days that are close to one count.
            val off = days.mapNotNull { d -> s.periods.map { d - it.start }.filter { it in -9..6 }.minByOrNull { abs(it) } }.sorted(); val mid = if (off.isEmpty()) null else off[off.size / 2]
            val near = mid?.takeIf { m -> with.size >= 2 && off.size >= days.size * .6f && off.count { abs(it - m) <= 2 } >= off.size * .6f }
            Trace(code, days.size, with.size, starts.size, if (with.size >= 2) top else null, near, days.count { (s.logs[it]?.signs?.get(code) ?: 0) == 3 }) }.sortedWith(compareByDescending<Trace> { it.with }.thenByDescending { it.days }) }

    /** How strong a sign was on each day of the cycle: the average over the cycles, day 1 first. For the picture of a pattern. */
    fun row(code: String): FloatArray { val n = columns; val sum = FloatArray(n); for (a in starts) for (d in a until end(a)) { val i = d - a; if (i < n) sum[i] += (s.logs[d]?.signs?.get(code) ?: 0) / 3f }; for (i in 0 until n) sum[i] = sum[i] / max(1, starts.size); return sum }
    /** Days in the picture of a pattern: always a whole usual cycle, also a long one. One that took much longer than the others does not squeeze them. */
    val columns: Int = max(s.typical.roundToInt(), starts.filter { it != s.start }.maxOfOrNull { end(it) - it } ?: 0).coerceIn(21, max(45, s.typical.roundToInt() + 10))
    /** The average of something from 1 to 5 on each day of the cycle, 0 where nothing was said. */
    fun curve(f: (DayLog) -> Int): FloatArray = FloatArray(columns) { i -> starts.mapNotNull { a -> (a + i).takeIf { it < end(a) }?.let { s.logs[it] }?.let(f)?.takeIf { it > 0 } }.let { if (it.isEmpty()) 0f else it.average().toFloat() } }
    /** The average mood in each phase, only where there are three days to go by. */
    val moods: Map<Phase, Float> by lazy { average { it.mood } }
    fun average(f: (DayLog) -> Int): Map<Phase, Float> { val by = HashMap<Phase, ArrayList<Int>>(); for (a in starts) for (d in a until end(a)) s.logs[d]?.let(f)?.takeIf { it > 0 }?.let { v -> s.phase(d)?.let { by.getOrPut(it) { ArrayList() } += v } }; return by.filter { it.value.size >= 3 }.mapValues { it.value.average().toFloat() } }

    /** Signs that came on this day of the cycle, or the day before or after it, in at least half of the last cycles. */
    fun soon(d: Int): List<Trace> { val x = s.dayOf(d) ?: return emptyList(); val old = starts.filter { it != s.start }; if (old.size < 2) return emptyList()
        // Close to the next period it is better counted from there.
        val left = s.next?.let { it.start - d } ?: 99
        return traces.filter { t -> old.count { a -> val e = end(a); (if (left in 0..9) (e - left - 1..e - left + 1) else (a + x - 2..a + x)).any { it < e && t.code in (s.logs[it]?.signs ?: emptyMap()) } } * 2 >= old.size }.take(3) }

    /** What can be said about this person, the most useful first. */
    val insights: List<Insight> by lazy { buildList {
        traces.filter { it.with >= 2 && it.time != null }.take(4).forEach { t -> add(Insight("pattern", t.label, "In ${t.with} of your last ${t.of} cycles, mostly ${t.time}.", Sign.entries.firstOrNull { it.code == t.code }?.let { topic(it) })) }
        val m = moods; if (m.size >= 2) { val hi = m.maxBy { it.value }; val lo = m.minBy { it.value }; if (hi.value - lo.value >= .6f) add(Insight("mood", "Your mood follows your cycle", "It is best ${during(hi.key)} (${one(hi.value)} of 5) and lowest ${during(lo.key)} (${one(lo.value)} of 5).", if (lo.key == Phase.Luteal) "pms" else "mood")) }
        val e = average { it.energy }; if (e.size >= 2) { val hi = e.maxBy { it.value }; val lo = e.minBy { it.value }; if (hi.value - lo.value >= .4f) add(Insight("bolt", "When you have energy", "Most ${during(hi.key)}, least ${during(lo.key)}. Plan the hard things for the good days.", "training")) }
        val z = average { it.sleep }; if (z.size >= 2) { val hi = z.maxBy { it.value }; val lo = z.minBy { it.value }; if (hi.value - lo.value >= .4f) add(Insight("bed", "How you sleep", "Best ${during(hi.key)}, worst ${during(lo.key)}.", "sleep")) }
        val g = s.good; if (g.size >= 5) { val new = g.take(2).map { it.length }.average(); val old = g.drop(2).take(4).map { it.length }.average(); if (abs(new - old) >= 3) add(Insight("calendar", if (new > old) "Your cycles got longer" else "Your cycles got shorter", "The last two took ${new.roundToInt()} days on average, the ones before ${old.roundToInt()}.", "irregular")) }
        if (g.any { it.ov?.proof?.firm == true } && s.luteal != 14) add(Insight("egg", "From the egg to your period", "It takes about ${s.luteal} days for you. Your forecast already uses that.", "luteal")) } }

    // ── worth a talk ──
    /** What is outside of what is usual. Rules after FIGO, the NHS and ICMR, on the careful side. */
    val flags: List<Flag> by lazy { val out = ArrayList<Flag>(); fun flag(id: String, level: Int, title: String, text: String, topic: String) { out += Flag(id, level, title, text, topic) }
        val now = s.now; fun log(d: Int) = s.logs[d] ?: DayLog.NONE
        fun lately(days: Int, f: (DayLog) -> Boolean) = (now - days + 1..now).count { f(log(it)) }
        val pregnant = bump?.going == true; val week = bump?.week(now) ?: 0; val fever = lately(2) { it.has(Sign.Fever) || it.temp >= 38f } > 0
        if (pregnant) {
            if (lately(2) { it.bleed != null } > 0) flag("bump.blood", 3, "Bleeding in pregnancy", "It is often harmless, but it always has to be looked at. Call your doctor or hospital today. If it is a lot, or you have strong pain, go now.", "bumpdanger")
            if (fever) flag("bump.fever", 3, "Fever in pregnancy", "Call your doctor today. Paracetamol is the safe choice against fever, ibuprofen is not.", "bumpdanger")
            if (week >= 20 && lately(2) { (it.signs[Sign.Head.code] ?: 0) == 3 || (it.signs[Sign.Migraine.code] ?: 0) >= 2 || it.has(Sign.Head) && it.has(Sign.Swollen) } > 0) flag("bump.pressure", 3, "Have your blood pressure checked today", "A bad headache or sudden swelling after week 20 can be a sign of pre-eclampsia. Call your doctor or hospital, also at night.", "preeclampsia")
            if (lately(2) { (it.signs[Sign.Vomit.code] ?: 0) == 3 } > 0) flag("bump.vomit", 2, "You vomit a lot", "If nothing stays down for a day, or you hardly pee, you need fluids from a doctor today.", "sickness")
            if (week >= 28 && lately(3) { it.has(Sign.Itch) || (it.signs[Sign.DrySkin.code] ?: 0) == 3 } > 0) flag("bump.itch", 2, "Strong itching late in pregnancy", "Most of the time it is only the skin. A blood test rules out a problem with the liver, so tell your doctor within a day or two.", "bumpdanger")
            if (lately(3) { it.has(Sign.Burn) } > 0) flag("bump.burn", 2, "Burning when you pee", "In pregnancy this should be treated soon. Your doctor will test your urine.", "uti")
            if (week in 20..36 && lately(1) { (it.signs[Sign.Tight.code] ?: 0) == 3 } > 0) flag("bump.tight", 3, "Your belly goes tight often", "If it comes regularly before week 37, call your hospital now, also when it does not hurt.", "labour") }
        else {
            if (lately(3) { it.has(Sign.Burn) } > 0) flag("burn", if (fever) 3 else 2, "Burning when you pee", if (fever) "Together with fever it can have reached the kidneys. See a doctor today." else "Drink plenty. If it is not better within two days, or you see blood, see a doctor.", "uti")
            else if (fever && (since ?: 99) <= 42) flag("after.fever", 3, "Fever after a birth", "In the first six weeks a fever can be an infection that needs treatment today. Call your doctor or hospital now.", "afterdanger")
            else if (fever && lately(3) { it.has(Sign.Smell) || it.has(Sign.Discharge) || it.has(Sign.OneSide) } > 0) flag("pid", 3, "Fever together with pain or discharge", "This can be an infection of the womb or the tubes. See a doctor today.", "discharge")
            else if (lately(4) { it.has(Sign.Discharge) || it.has(Sign.Smell) } > 0 && lately(4) { it.has(Sign.Itch) || it.has(Sign.Smell) } > 0) flag("discharge", 2, "Discharge that itches or smells", "Usually easy to treat once a doctor has seen what it is. Do not wash inside, it makes it worse.", "discharge") }

        // Many low days, whatever the cycle does.
        val low = lately(14) { it.mood in 1..2 }; val said = lately(14) { it.mood > 0 }
        if (low >= 7 && low * 10 >= said * 6) flag("low", 2, "Many low days", if (since != null && since in 14..400) "Feeling low for more than two weeks after a birth is common, and it can be treated well. Please tell your doctor. Tele-MANAS listens day and night: 14416." else if (pregnant) "One in ten feels very low during pregnancy, and there is good help. Please tell your doctor. Tele-MANAS listens day and night: 14416." else "You noted $low low days in the last two weeks. You do not have to get through this alone. Talk to somebody you trust or a doctor. Tele-MANAS listens day and night: 14416.", if (since != null && since < 400) "blues" else "lowmood")

        if (!pregnant && since == null) { val g = s.good; val n = g.size; val avg = s.average ?: 28; val hormones = s.setup.guard != Guard.None && s.setup.guard != Guard.Copper; val change = s.setup.way == Way.Change
            val gone = s.last?.let { now - it.start } ?: 0
            // A bleeding after a whole year without one.
            val again = s.periods.zipWithNext { a, b -> b.start - s.endOf(a) to b.start }.lastOrNull(); val late = (now - 60..now).any { d -> log(d).bleed != null && s.periods.lastOrNull { it.start < d - 20 }?.let { p -> d - s.endOf(p) >= 365 } == true && s.periods.none { it.start in d - 20..d } }
            if (age >= 40 && !hormones && (again != null && again.first >= 365 && now - again.second < 120 || late)) flag("after.year", 2, "Bleeding after a year without", "After twelve months without a period every bleeding should be looked at within two weeks. Mostly it is harmless, but it has to be checked.", "afterbleed")
            if (!hormones && !change && s.last != null && gone in 91..400) flag("none", 2, "No period for ${gone / 30} months", if (teen) "After three months without one a doctor should have a look. Stress, much sport, eating little or hormones can be behind it." else "Take a pregnancy test if that is possible, and see a doctor. Stress, losing weight, the thyroid or PCOS can be behind it.", "late")
            if (n >= 3 && !hormones) { val lo = 21; val hi = if (teen) 45 else 38
                if (avg < lo) flag("short", if (change) 1 else 2, "Your cycles are short", "They take $avg days on average. ${if (teen) "21 to 45" else "24 to 38"} is usual at your age.", "irregular") else if (avg > hi && !change) flag("long", 2, "Your cycles are long", "They take $avg days on average. ${if (teen) "21 to 45" else "24 to 38"} is usual at your age.${if (Known.Pmos in s.setup.known) " With PCOS this is common, but your doctor should know if there are more than three months between two." else ""}", "irregular")
                else if ((s.vary ?: 0) > 20 && !teen && !change) flag("vary", 2, "Your cycles vary a lot", "There are ${s.vary} days between your shortest and your longest. Up to 9 is usual, more than 20 is worth a visit.", "irregular") }
            val last = s.periods.filter { !it.open }.takeLast(3); if (last.count { it.end - it.start + 1 > 8 } >= 2) flag("lasts", 2, "Your periods last long", "Two of the last three went on for more than 8 days. That can cost a lot of iron, and it can be treated.", "heavy")
            val heavy = s.periods.takeLast(3).count { p -> (p.start..s.endOf(p)).count { log(it).bleed == Bleed.Heavy } >= 3 }; if (heavy >= 2) flag("heavy", 2, "You bleed heavily", "Three heavy days or more in $heavy of your last periods. ${if (lately(30) { it.has(Sign.Tired) || it.has(Sign.Dizzy) || it.has(Sign.Breath) } >= 5) "Together with tiredness or dizziness your iron could be low. A simple blood test shows it." else "There is good treatment, nobody has to live with it."}", "heavy")
            val pain = (listOfNotNull(s.start) + g.map { it.start }).take(3).count { a -> (a - 2 until minOf(end(a), a + 8)).count { (log(it).signs[Sign.Cramps.code] ?: 0) == 3 } >= 2 }; if (pain >= 2) flag("pain", 2, "Strong cramps again and again", "In $pain of your last cycles they were strong for two days or more. Period pain that keeps you from your day is not something you have to accept. Endometriosis or fibroids can be behind it.", "endo")
            if (!hormones && g.take(4).count { c -> val o = s.egg(c.start)?.day; (c.start + c.bleed + 2 until c.next - 3).count { d -> log(d).bleed != null && (o == null || abs(d - o) > 2) } >= 1 } >= 2) flag("between", 2, "Bleeding between your periods", "It happened in at least two of your last cycles. Mostly the reason is harmless, but a doctor should look for it.", "between")
            // Low in the week before the period, clearly better in the week after: more than PMS, when it is this strong.
            val swing = g.take(4).count { c -> val b = (c.next - 7 until c.next).map { log(it).mood }.filter { it > 0 }; val a = (c.start + 4..c.start + 11).map { log(it).mood }.filter { it > 0 }; b.size >= 3 && a.size >= 3 && b.average() <= 2.2 && a.average() - b.average() >= 1.3 }
            if (swing >= 2) flag("pmdd", 2, "The week before your period is very hard", "In $swing cycles your mood fell a lot before the period and came back after it. That can be PMDD, a strong form of PMS that doctors can treat well. Take these notes along.", "pmdd") }
        out.sortedByDescending { it.level } }

    companion object {
        private fun one(v: Float) = "%.1f".format(java.util.Locale.ENGLISH, v)
        fun during(p: Phase) = when (p) { Phase.Menstrual -> "during your period"; Phase.Follicular -> "after your period"; Phase.Ovulation -> "around ovulation"; Phase.Luteal -> "before your period" }
        /** Where the library says more about a sign. */
        fun topic(s: Sign) = when (s) { Sign.Cramps -> "cramps"; Sign.Back, Sign.Legs -> "cramps"; Sign.Head, Sign.Migraine -> "headache"; Sign.Breasts -> "breasts"; Sign.OneSide -> "ovpain"; Sign.Sex -> "painsex"; Sign.Burn -> "uti"; Sign.Bloat, Sign.Gas -> "bloating"; Sign.Tired, Sign.Breath, Sign.Dizzy -> "tired"; Sign.Nausea, Sign.Vomit, Sign.Loose, Sign.Hard -> "tummy"; Sign.Crave, Sign.Hungry, Sign.NoHunger -> "cravings"; Sign.Acid -> "heartburn"; Sign.Swollen -> "bloating"; Sign.Hot, Sign.Sweat -> "flushes"; Sign.Sleep -> "sleep"; Sign.Fog -> "fog"; Sign.Heart -> "flushes"; Sign.Dry, Sign.Libido -> "dryness"; Sign.Leak -> "pelvic"; Sign.Joints -> "joints"
            Sign.Pimples, Sign.DrySkin -> "acne"; Sign.HairFall -> "hair"; Sign.NewHair -> "pmos"; Sign.Discharge, Sign.Itch, Sign.Smell -> "discharge"; Sign.Fever -> "fever"; Sign.Tight -> "labour" }
    }
}
