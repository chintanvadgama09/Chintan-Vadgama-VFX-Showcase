package cvapps.startrack.data

import androidx.compose.runtime.Immutable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One day, as the game sees it. Plain numbers, so the whole game can be unit tested. [meals] has a bit for each meal with something in it. */
class Facts(val foods: Int = 0, val meals: Int = 0, val distinct: Int = 0, val kcal: Float = 0f, val goalKcal: Float = 2000f, val protein: Float = 0f, val goalProtein: Float = 60f, val fibre: Float = 0f,
            val added: Float = 0f, val sodium: Float = 0f, val stars: Int = 0, val water: Int = 0, val goalWater: Int = 2500, val moveMins: Int = 0, val moves: Int = 0, val weighed: Boolean = false,
            val best: Float = 0f, val planned: Int = 0, val planDone: Int = 0, val steps: Int = 0, val planOn: Boolean = false, val stepsOn: Boolean = false, /** A day without food on purpose. */ val fasted: Boolean = false)

/**
 * The game: XP, levels, three quests a day, streak shields and badges. Everything is worked out again from the diary itself,
 * so it is the same on every phone, needs nothing of its own in the cloud, and cannot be lost.
 */
object Game {
    class Quest(val title: String, val icon: String, val ok: (Facts) -> Boolean, val part: (Facts) -> Float, val needs: Int = 0)
    private fun r(a: Float, b: Float) = if (b > 0) (a / b).coerceIn(0f, 1f) else 0f
    private fun three(f: Facts) = r(f.foods.toFloat(), 3f)
    val QUESTS = listOf(
        Quest("Log breakfast", "sunrise", { it.meals and 1 != 0 }, { if (it.meals and 1 != 0) 1f else 0f }),
        Quest("Log all four meals", "diary", { it.meals == 15 }, { Integer.bitCount(it.meals) / 4f }),
        Quest("Reach your protein goal", "bolt", { it.protein >= it.goalProtein }, { r(it.protein, it.goalProtein) }),
        Quest("Eat something rated 7 or more", "star", { it.best >= 7f }, { if (it.best >= 7f) 1f else 0f }),
        Quest("Drink your water goal", "drop", { it.water >= it.goalWater }, { r(it.water.toFloat(), it.goalWater.toFloat()) }),
        Quest("Move for 20 minutes", "run", { it.moveMins >= 20 }, { r(it.moveMins.toFloat(), 20f) }),
        Quest("Keep added sugar under 25 g", "cookie", { it.foods >= 3 && it.added <= 25f }, { if (it.added > 25f) 0f else three(it) }),
        Quest("Stay under the salt limit", "shield", { it.foods >= 3 && it.sodium <= Nu.SODIUM.day }, { if (it.sodium > Nu.SODIUM.day) 0f else three(it) }),
        Quest("Eat 25 g of fibre", "leaf", { it.fibre >= 25f }, { r(it.fibre, 25f) }),
        Quest("Finish today's plan", "check", { it.planned > 0 && it.planDone >= it.planned }, { r(it.planDone.toFloat(), it.planned.toFloat()) }, 1),
        Quest("Weigh in", "scale", { it.weighed }, { if (it.weighed) 1f else 0f }),
        Quest("Land within 10% of your calorie goal", "target", { it.foods >= 3 && abs(it.kcal - it.goalKcal) <= it.goalKcal * .1f }, { if (it.kcal > it.goalKcal * 1.1f) 0f else min(three(it), r(it.kcal, it.goalKcal * .9f)) }),
        Quest("Log 5 different foods", "foods", { it.distinct >= 5 }, { r(it.distinct.toFloat(), 5f) }),
        Quest("Walk 6,000 steps", "steps", { it.steps >= 6000 }, { r(it.steps.toFloat(), 6000f) }, 2))
    const val QUEST_XP = 25; const val CHEST_XP = 25

    /** The three quests of a day. The same on every phone, and they do not change while the day goes on: plans and step counting only count from the day after they start. */
    fun quests(day: Int, planOn: Boolean, stepsOn: Boolean): List<Int> {
        val ok = QUESTS.indices.filter { when (QUESTS[it].needs) { 1 -> planOn; 2 -> stepsOn; else -> true } }
        return ok.shuffled(java.util.Random(day * 2654435761L + 977)).take(3)
    }

    fun need(level: Int) = 50 * level * (level - 1)
    fun level(xp: Int): Int { var l = 1; while (l < 99 && xp >= need(l + 1)) l++; return l }
    /** XP for one day. Rewards turning up and looking after yourself, never eating less. */
    fun xp(f: Facts, quests: Int, streak: Int): Int {
        var x = min(f.foods, 6) * 5 + f.stars * 15 + (if (f.weighed) 10 else 0) + min(f.moves, 2) * 10 + min(f.planDone, 8) * 10
        if (f.planned >= 2 && f.planDone >= f.planned) x += 20
        x += quests * QUEST_XP + if (quests == 3) CHEST_XP else 0
        if (f.foods > 0) x += min(streak, 30)
        return x
    }

    @Immutable class Day(val xp: Int, val quests: List<Int>, val done: List<Boolean>, val parts: List<Float>, val shield: Boolean)
    @Immutable class Badge(val id: String, val title: String, val text: String, val icon: String, val have: Float, val need: Float) { val got get() = have >= need; val part get() = (have / need).coerceIn(0f, 1f) }
    @Immutable class Status(val xp: Int, val level: Int, val into: Int, val span: Int, val streak: Int, val shields: Int, val best: Int, val alive: Int, val days: Map<Int, Day>, val badges: List<Badge>, val quests: Int, val perfect: Int, val today: Int) {
        /** Today has nothing yet and a streak is running: it ends at midnight unless something is logged or a shield covers it. */
        val atRisk get() = streak > 0 && alive < today
        val badgesGot get() = badges.count { it.got }
        /** Earned is earned: a badge in [ever] stays, even when what it counted is gone, or not loaded yet. */
        fun with(ever: Set<String>) = if (badges.none { !it.got && it.id in ever }) this else Status(xp, level, into, span, streak, shields, best, alive, days, badges.map { if (!it.got && it.id in ever) Badge(it.id, it.title, it.text, it.icon, it.need, it.need) else it }, quests, perfect, today)
        /** Badges to celebrate, where [seen] is every one that ever was. Null is the very first look: old progress is simply taken as seen. */
        fun fresh(seen: Set<String>?) = if (seen == null) emptyList() else badges.filter { it.got && it.id !in seen }
    }
    class Extra(val mine: Int = 0, val friends: Int = 0, val wins: Int = 0, val workouts: Int = 0)

    /** Plays the diary through from [first] to [today]. [facts] gives null for a day with nothing in it. */
    fun play(first: Int, today: Int, facts: (Int) -> Facts?, extra: Extra = Extra()): Status {
        var streak = 0; var shields = 0; var best = 0; var alive = -1; var xp = 0; var quests = 0; var perfect = 0; var waterRun = 0; var waterBest = 0; var planDays = 0; var steps = 0; var weighIns = 0; var logged = 0
        val days = HashMap<Int, Day>()
        for (d in min(first, today)..today) {
            val f = facts(d) ?: if (d == today) Facts() else null
            var shield = false
            if (f != null && f.foods > 0) { streak++; logged++; if (streak % 7 == 0 && shields < 2) shields++; best = max(best, streak); alive = d }
            else if (f != null && f.fasted && streak > 0 && alive == d - 1) alive = d // fasting neither breaks a streak nor adds to it
            else if (d < today) { if (streak > 0 && shields > 0 && alive == d - 1) { shields--; shield = true; alive = d } else streak = 0 }
            if (f == null) { waterRun = 0; if (shield) days[d] = Day(0, emptyList(), emptyList(), emptyList(), true); continue }
            val q = quests(d, f.planOn, f.stepsOn); val done = q.map { QUESTS[it].ok(f) }; val n = done.count { it }
            val x = xp(f, n, streak); xp += x; quests += n; if (f.stars == 3) perfect++
            if (f.water >= f.goalWater && f.goalWater > 0) { waterRun++; waterBest = max(waterBest, waterRun) } else if (d < today) waterRun = 0
            if (f.planned > 0 && f.planDone >= f.planned) planDays++; steps = max(steps, f.steps); if (f.weighed) weighIns++
            days[d] = Day(x, q, done, q.map { QUESTS[it].part(f) }, shield)
        }
        val lv = level(xp)
        val badges = listOf(
            Badge("first", "First bite", "Log your first food", "foods", logged.toFloat(), 1f),
            Badge("week", "One week", "Log 7 days in a row", "flame", best.toFloat(), 7f),
            Badge("month", "Habit formed", "Log 30 days in a row", "flame", best.toFloat(), 30f),
            Badge("hundred", "Centurion", "Log on 100 days", "diary", logged.toFloat(), 100f),
            Badge("perfect", "Three stars", "Earn all three stars in one day", "star", perfect.toFloat(), 1f),
            Badge("starlight", "Starlight", "Earn all three stars on 10 days", "sparkle", perfect.toFloat(), 10f),
            Badge("water", "Well watered", "Meet your water goal 7 days in a row", "drop", waterBest.toFloat(), 7f),
            Badge("planner", "Planner", "Finish your plan on 7 days", "check", planDays.toFloat(), 7f),
            Badge("tenk", "Ten thousand", "Walk 10,000 steps in a day", "steps", steps.toFloat(), 10000f),
            Badge("reader", "Label reader", "Keep 10 foods in your database", "scan", extra.mine.toFloat(), 10f),
            Badge("quests", "Quest hunter", "Complete 30 quests", "target", quests.toFloat(), 30f),
            Badge("scale", "On the scale", "Weigh in on 10 days", "scale", weighIns.toFloat(), 10f),
            Badge("friend", "Better together", "Make a friend on Star Track", "people", extra.friends.toFloat(), 1f),
            Badge("champion", "Champion", "Win a competition", "trophy", extra.wins.toFloat(), 1f),
            Badge("workout", "Warmed up", "Finish your first workout", "dumbbell", extra.workouts.toFloat(), 1f),
            Badge("iron", "Iron habit", "Finish 25 workouts", "barbell", extra.workouts.toFloat(), 25f),
            Badge("ten", "Level 10", "Reach level 10", "medal", lv.toFloat(), 10f),
            Badge("twentyfive", "Level 25", "Reach level 25", "crown", lv.toFloat(), 25f))
        return Status(xp, lv, xp - need(lv), need(lv + 1) - need(lv), streak, shields, best, alive, days, badges, quests, perfect, today)
    }
}
