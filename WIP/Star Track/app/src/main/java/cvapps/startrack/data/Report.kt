package cvapps.startrack.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import cvapps.startrack.cycle.Carry
import cvapps.startrack.cycle.Gentle
import cvapps.startrack.cycle.Her
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** One day of a week, as the report sees it. Plain numbers, so the report can be unit tested. */
class WeekDay(val foods: Int = 0, val n: Nutri = Nutri.EMPTY, val goal: Float = 2000f, val stars: Int = 0, val water: Int = 0, val mins: Int = 0, val workouts: Int = 0, val steps: Int = 0, /** Minutes asleep. */ val sleep: Float = 0f, /** Hours without food, when a fast was kept. */ val fast: Float = 0f, /** What was done, by name. */ val did: List<String> = emptyList())
/** A rated food of the week: its average rating, and how often it was eaten. */
class WeekFood(val id: String, val name: String, val score: Float, val times: Int)

private fun f0(v: Float) = "%,d".format(Locale.ENGLISH, v.roundToInt())
private fun f1(v: Float) = "%.1f".format(Locale.ENGLISH, v)
private fun many(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"

/**
 * One week, Monday to Sunday: what went well, one thing to try next, and the best and the worst food. It only says what the diary really shows, stays quiet
 * about what was not logged, and never praises eating too little or losing weight too fast.
 */
class Report(val monday: Int, val days: List<WeekDay>, val plan: Plan, val aim: Goal = Goal.Keep, val diet: Diet = Diet.All, val foods: List<WeekFood> = emptyList(), /** The food most of a nutrient came from. */ private val most: Map<Nu, String> = emptyMap(),
             /** The last weigh-in before the week, and the last one in it: day and kg. */ val from: Pair<Int, Float>? = null, val to: Pair<Int, Float>? = null, /** Training days a week the plan asks for, 0 without a plan. */ val perWeek: Int = 0, private val before: Report? = null, /** A pregnancy or the time after a birth: eating less is no goal then. */ her: Carry? = null) {
    class Line(val icon: String, val title: String, val text: String)
    class Fact(val v: String, val unit: String, val label: String)

    private val n = days.size; val over = n == 7
    private val soft = her?.gentle == true; private val carries = her?.pregnant == true; /** The first weeks after a birth. */ private val heals = (her?.days ?: 999) < Gentle.REST
    private val ate = days.filter { it.foods > 0 }; /** Days with enough in the diary to judge what was eaten. */ private val whole = days.filter { it.foods >= 3 }
    /** "Most days" is four of a whole week, and fewer while it is still going on. */
    private val most4 = (4 * n + 6) / 7; private val some3 = (3 * n + 6) / 7
    private fun avg(l: List<WeekDay>, f: (WeekDay) -> Float) = if (l.isEmpty()) 0f else l.map(f).average().toFloat()

    val logged = ate.size; val stars = days.sumOf { it.stars }; val workouts = days.sumOf { it.workouts }; val mins = days.sumOf { it.mins }
    private val kcal = avg(whole) { it.n[Nu.KCAL] }; private val aimed = avg(whole) { it.goal }
    private val walked = days.filter { it.steps > 0 }; val steps = avg(walked) { it.steps.toFloat() }; private val nights = days.filter { it.sleep > 60f }; val sleep = avg(nights) { it.sleep }
    val rated = foods.sumOf { it.times }; /** What the food was rated on average. */ val rating: Float? = if (rated == 0) null else foods.sumOf { it.score.toDouble() * it.times }.toFloat() / rated
    val best = foods.filter { it.score >= 5f }.maxWithOrNull(compareBy({ (it.score * 10).roundToInt() }, { it.times })); val worst = foods.filter { it.score < 5f }.minWithOrNull(compareBy({ (it.score * 10).roundToInt() }, { -it.times }))
    val empty = ate.isEmpty() && mins == 0 && to == null

    /** Kilograms since the weigh-in before, and the days in between. */
    val change = if (from != null && to != null) to.second - from.second else null; val gap = if (from != null && to != null) to.first - from.first else 0
    /** The same as a pace per week. Two weigh-ins close together say more about the last dinner than about the week. */
    private val pace = change?.takeIf { gap >= 4 }?.let { it / gap * 7 }
    private val limit = maxOf(1f, (from?.second ?: 70f) * .01f); private val tooFast = pace != null && !heals && pace < if (carries) -.5f else -limit - .05f
    private val tooLittle = whole.size >= maxOf(3, some3) && kcal < aimed * .7f
    /** Something that is not good for you comes before any praise. */
    val careful = tooFast || tooLittle

    val good: List<Line> = buildList {
        fun say(icon: String, title: String, text: String) { add(Line(icon, title, text)) }
        if (pace != null && !careful && !soft) when (aim) {
            Goal.Lose -> if (pace <= -.15f) say("scale", "${f1(-change!!)} kg down", "At a healthy pace towards your goal."); Goal.Gain -> if (pace in .1f..(.7f)) say("scale", "${f1(change!!)} kg up", "At a good pace towards your goal.")
            Goal.Keep -> if (abs(pace) < .4f) say("scale", "Weight held steady", "Just as you wanted it.") }
        if (perWeek > 0 && workouts >= perWeek) say("dumbbell", "Every workout done", "$workouts of $perWeek, ${many(mins, "minute")} in all.") else if (mins >= 150) say("run", "Plenty of movement", "$mins active minutes. The WHO recommends 150 a week.")
        val on = whole.count { abs(it.n[Nu.KCAL] - it.goal) <= it.goal * .1f }; if (on >= most4) say("target", "On your calorie goal", "Within 10% of it on ${many(on, "day")}.")
        val pr = whole.count { it.n[Nu.PROTEIN] >= plan.protein * .95f }; if (pr >= most4) say("bolt", "Enough protein", "Goal reached on ${many(pr, "day")}, ${f0(avg(whole) { it.n[Nu.PROTEIN] })} g a day on average.")
        if (rating != null && before?.rating != null && rated >= 8 && before.rated >= 8 && rating - before.rating >= .3f) say("star", "Better food than the week before", "Rated ${f1(rating)} on average, up from ${f1(before.rating)}.")
        if (whole.size >= most4) { val ok = CAPS.filter { u -> whole.all { it.n[u] <= u.day } }
            if (ok.size == 3) say("shield", "Salt, sugar and fat in check", "Under the limits on every day you logged in full.") else if (Nu.SODIUM in ok) say("shield", "Salt under the limit", "On every day you logged in full.") else if (Nu.ADDED in ok && avg(whole) { it.n[Nu.ADDED] } <= 25f) say("cookie", "Little added sugar", "${f0(avg(whole) { it.n[Nu.ADDED] })} g a day on average.") }
        if (n >= 3 && logged == n) say("flame", "Logged every day", "That is what makes the rest of this true.") else if (logged >= 5) say("diary", "Logged $logged of $n days", "Enough to see how you really eat.")
        if (walked.size >= most4 && steps >= 8000) say("steps", "A lot of walking", "${f0((steps / 100f).roundToInt() * 100f)} steps a day on average.")
        if (nights.size >= most4 && sleep >= 420f) say("bed", "Slept enough", "${Fast.say(sleep / 60)} a night on average.")
        if (whole.size >= most4 && avg(whole) { it.n[Nu.FIBRE] } >= 25f) say("leaf", "Plenty of fibre", "${f0(avg(whole) { it.n[Nu.FIBRE] })} g a day on average.")
        val wet = days.count { it.water >= plan.water }; if (wet >= most4) say("drop", "Enough water", "Goal reached on ${many(wet, "day")}.")
        val fasts = days.filter { it.fast >= 12f }; if (fasts.size >= 2 && !soft) say("moon", "${fasts.size} fasts kept", "The longest took ${Fast.say(fasts.maxOf { it.fast })}.")
    }.take(4)

    /** One thing to try, the one that matters most. Never a list. */
    val next: Line = run {
        val over = CAPS.map { u -> Triple(u, whole.count { it.n[u] > u.day }, avg(whole) { it.n[u] } / u.day) }.filter { it.second >= some3 }.maxWithOrNull(compareBy({ it.second }, { it.third }))
        val pr = avg(whole) { it.n[Nu.PROTEIN] }; val fibre = avg(whole) { it.n[Nu.FIBRE] }; val wet = days.filter { it.water > 0 }; val few = whole.size >= some3
        when {
            logged < most4 -> Line("mic", "Log a little more often", (if (logged == 0) "No food is in the diary yet." else "There is food in the diary on ${many(logged, "day")} of $n.") + " Saying it takes ten seconds: \u201c2 roti, dal and chaas\u201d.")
            tooFast && soft -> Line("scale", "Eat enough", "You lost ${f1(-change!!)} kg in $gap days, and now is no time for that. Eat up to your calorie goal. If food does not stay down, or it goes on, tell your doctor.")
            tooFast -> Line("scale", "Go a little slower", "You lost ${f1(-change!!)} kg in $gap days. More than about ${f1(limit)} kg a week costs muscle as well. Eat up to your calorie goal.")
            tooLittle -> Line("foods", "Eat enough", "${f0(kcal)} kcal a day is far below your goal of ${f0(aimed)}. If meals are missing from the diary, add them. If not, eat more.")
            over != null -> Line("warn", when (over.first) { Nu.SODIUM -> "Less salt"; Nu.ADDED -> "Less added sugar"; else -> "Less saturated fat" }, "Over the limit on ${many(over.second, "day")}." + (most[over.first]?.let { " The most came from $it." } ?: ""))
            few && pr < plan.protein * .75f -> Line("bolt", "More protein", "${f0(pr)} g a day, and your goal is ${f0(plan.protein)} g. " + when (diet) { Diet.Veg -> "Dal, curd, paneer or soya chunks with every meal get you there."; Diet.Egg -> "Dal, curd, paneer or eggs with every meal get you there."; Diet.All -> "Dal, curd, eggs, fish or chicken with every meal get you there." })
            aim != Goal.Gain && !soft && whole.count { it.n[Nu.KCAL] > it.goal * 1.1f } >= most4 -> Line("target", "A little less on most days", "Over your calorie goal on ${many(whole.count { it.n[Nu.KCAL] > it.goal * 1.1f }, "day")}. \u201cWhat to eat?\u201d on Home shows what still fits.")
            aim == Goal.Gain && whole.count { it.n[Nu.KCAL] < it.goal * .9f } >= most4 -> Line("target", "A little more on most days", "Under your calorie goal on ${many(whole.count { it.n[Nu.KCAL] < it.goal * .9f }, "day")}. Nuts, milk, bananas and ghee add a lot without filling you up.")
            perWeek > 0 && workouts < perWeek && !heals -> Line("dumbbell", "One more workout", (if (workouts == 0) "None of $perWeek done." else "$workouts of $perWeek done.") + " A short one counts as well.")
            nights.size >= some3 && sleep < 390f -> Line("bed", "Sleep more", "${Fast.say(sleep / 60)} a night on average. Half an hour more makes you less hungry, and stronger.")
            few && fibre < 18f -> Line("leaf", "More fibre", "${f0(fibre)} g a day of 30 g. Rajma, chana, guava, oats and vegetables have the most.")
            perWeek == 0 && mins < 60 && !heals -> Line("run", "Move a little more", (if (mins == 0) "No activity is logged." else "Only $mins active minutes.") + " Twenty minutes of walking on most days is a good start.")
            wet.size >= some3 && avg(wet) { it.water.toFloat() } < plan.water * .6f -> Line("drop", "Drink more water", "${f1(avg(wet) { it.water.toFloat() } / 1000)} L a day of ${f1(plan.water / 1000f)} L.")
            else -> Line("check", "Nothing to fix", "Do the same again.")
        } }

    val title = when { empty -> "Nothing logged"; careful -> "A week to look at"; over && good.size >= 4 -> "A great week"; over && good.size >= 2 -> "A good week"; over -> if (good.isEmpty()) "A quiet week" else "A start"; good.size >= 3 -> "Great so far"; good.isNotEmpty() -> "Good so far"; else -> "Just begun" }

    /** Four numbers for the picture. The weight is only among them when asked for. */
    fun facts(kg: Boolean): List<Fact> = buildList {
        add(Fact("$logged", "/ $n", "days logged")); add(Fact("$stars", "/ ${n * 3}", "stars"))
        if (kg && to != null) add(Fact(if (change == null) f1(to.second) else (if (change > .04f) "+" else if (change < -.04f) "\u2212" else "") + f1(abs(change)), "kg", if (change == null) "weight" else "in ${many(gap, "day")}"))
        if (workouts > 0) add(Fact("$workouts", "", if (workouts == 1) "workout" else "workouts")) else if (mins > 0) add(Fact("$mins", "min", "active"))
        if (rating != null) add(Fact(f1(rating), "/ 10", "food rating")); if (steps >= 1000) add(Fact(f1(steps / 1000), "k", "steps a day")); if (sleep > 0) add(Fact(f1(sleep / 60), "h", "of sleep"))
    }.take(4)

    companion object { val CAPS = listOf(Nu.SODIUM, Nu.ADDED, Nu.SAT) }
}

/** Puts the weeks together from the diary. */
object Weekly {
    private val D = DateTimeFormatter.ofPattern("d", Locale.ENGLISH); private val DM = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    fun monday(d: Int) = d - (d.date().dayOfWeek.value - 1)
    /** "14 to 20 Dec", "28 Dec to 3 Jan". */
    fun range(m: Int): String { val a = m.date(); val b = (m + 6).date(); return (if (a.month == b.month) D else DM).format(a) + " to " + DM.format(b) }

    fun of(monday: Int, back: Boolean = true): Report { val to = min(monday + 6, Hub.now); val all = (monday..to).flatMap { Hub.entries(it) }
        val days = (monday..to).map { d -> val mv = Hub.moves[d] ?: emptyList(); val g = Hub.goals[d]; WeekDay(Hub.entries(d).size, Hub.total(d), Hub.goal(d), Hub.earned(d).count, Hub.water[d] ?: 0, mv.sumOf { it.mins }, mv.count { it.x.isNotEmpty() }, Hub.steps(d), g?.get(Health.SLEEP) ?: 0f, g?.get(Fast.DONE) ?: 0f, mv.map { it.name }) }
        // Tea, a squeeze of lemon and the like are rated too, but nobody wants to read that their best food was black coffee.
        val foods = all.filter { it.score != null && it.n[Nu.KCAL] >= 40 }.groupBy { it.name }.map { (k, l) -> WeekFood(l.last().food, k, l.map { it.score!! }.average().toFloat(), l.size) }
        val most = Report.CAPS.mapNotNull { u -> all.groupBy { it.name }.mapValues { (_, l) -> l.fold(0f) { s, e -> s + e.n[u] } }.maxByOrNull { it.value }?.let { u to it.key } }.toMap()
        val w = Hub.weights; val now = w.lastOrNull { it.first in monday..to }; val was = now?.let { w.lastOrNull { x -> x.first in monday - 21 until monday } ?: w.firstOrNull { x -> x.first in monday until now.first } }
        // A plan made in the middle of the week is not held against that week.
        return Report(monday, days, Hub.plan, Hub.profile.goal, Hub.profile.diet, foods, most, was, now, Train.plan?.takeIf { it.made <= monday }?.perWeek ?: 0, if (back) of(monday - 7, false) else null, if (Hub.profile.male) null else Her.carry) }

    private fun any(m: Int) = (m..m + 6).any { Hub.entries(it).isNotEmpty() || !Hub.moves[it].isNullOrEmpty() }
    /** The week to open first: the last whole one, or the one going on when there is nothing before it. */
    fun latest(now: Int = Hub.now) = monday(now).let { if (any(it - 7)) it - 7 else it }

    /** The last week whose report was opened. */
    private var seen by mutableIntStateOf(Int.MIN_VALUE); private var read = false
    fun looked(now: Int = Hub.now) { seen = monday(now) - 7; read = true; Hub.mark("week.seen", seen) }
    /** On Monday, and for two more days, a word on Home that the week is there to look at. */
    fun ready(now: Int = Hub.now): Boolean { if (!read) { read = true; seen = Hub.mark("week.seen") }; val m = monday(now) - 7; return now - m in 7..9 && seen < m && (m..m + 6).count { Hub.entries(it).isNotEmpty() } >= 2 }
}
