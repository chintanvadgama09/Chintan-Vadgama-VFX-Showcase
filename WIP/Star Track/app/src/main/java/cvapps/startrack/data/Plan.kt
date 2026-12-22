package cvapps.startrack.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/**
 * Something on the day's plan: a walk, the gym, ten minutes of quiet. An empty [unit] means it is simply done or not done.
 * [days] has one bit per weekday, Monday first. [at] is the reminder time in minutes after midnight, or -1 for none.
 * The plan of the person with the id "steps" is special: its value is the day's step count, which the phone can fill in itself.
 */
@Immutable
class Habit(val id: String, val name: String, val icon: String, val unit: String, val target: Float, val days: Int = 127, val at: Int = -1, val made: Int = 0) {
    val check get() = unit.isEmpty()
    val goal get() = if (check) 1f else target
    val steps get() = id == STEPS
    fun on(d: Int) = days and (1 shl (d.date().dayOfWeek.value - 1)) != 0
    fun done(v: Float) = v >= goal - .001f
    /** What one tap on the plus button adds. */
    val step get() = when { check -> 1f; steps -> 1000f; target >= 400 -> 100f; target >= 40 -> 10f; target >= 10 -> 5f; else -> 1f }
    fun copy(name: String = this.name, icon: String = this.icon, unit: String = this.unit, target: Float = this.target, days: Int = this.days, at: Int = this.at) = Habit(id, name, icon, unit, target, days, at, made)
    /** "Every day", "Weekdays", "Mon, Wed, Fri". */
    val often get() = when (days) { 127 -> "Every day"; 31 -> "Weekdays"; 96 -> "Weekends"; else -> (0..6).filter { days and (1 shl it) != 0 }.joinToString(", ") { listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[it] } }

    companion object {
        const val STEPS = "steps"
        /** Ready-made ones to start from. Each can be changed after it is added. */
        val IDEAS = listOf(Habit(STEPS, "Walk", "steps", "steps", 8000f), Habit("", "Go to the gym", "dumbbell", "", 1f), Habit("", "Run", "run", "min", 20f), Habit("", "Yoga", "calm", "min", 15f),
            Habit("", "Meditate", "calm", "min", 10f), Habit("", "Read", "book", "pages", 20f), Habit("", "Sleep by 11 pm", "bed", "", 1f), Habit("", "Eat fruit", "apple", "servings", 2f),
            Habit("", "Push-ups", "bolt", "reps", 30f), Habit("", "Cycle", "bike", "km", 10f), Habit("", "Stretch", "calm", "", 1f), Habit("", "No sugary drinks", "shield", "", 1f),
            Habit("", "Cook at home", "foods", "", 1f), Habit("", "Morning sunlight", "sun", "min", 15f), Habit("", "Skip screens after 10 pm", "moon", "", 1f))
        val ICONS = listOf("steps", "dumbbell", "run", "bike", "calm", "book", "bed", "apple", "bolt", "sun", "moon", "heart", "leaf", "drop", "foods", "star", "target", "shield", "people", "flame", "trophy", "clock")
        val UNITS = listOf("min", "steps", "km", "pages", "reps", "glasses", "servings", "hours")

        /** 8,000 or 2.5: no ".0", thousands grouped. */
        fun amount(x: Float): String = if (x == Math.floor(x.toDouble()).toFloat() && x < 1e9) "%,d".format(x.toLong()) else "%,.1f".format(x)
        fun write(l: List<Habit>): String = JSONArray(l.map { JSONObject().put("id", it.id).put("n", it.name).put("i", it.icon).put("u", it.unit).put("t", it.target.toDouble()).put("d", it.days).put("a", it.at).put("m", it.made) }).toString()
        fun read(s: String?): List<Habit> = if (s.isNullOrBlank()) emptyList() else runCatching { val a = JSONArray(s); (0 until a.length()).mapNotNull { i -> runCatching { val o = a.getJSONObject(i)
            Habit(o.getString("id"), o.getString("n").take(40), o.optString("i", "check").takeIf { it in ICONS } ?: "target", o.optString("u").take(12), o.optDouble("t", 1.0).toFloat().coerceIn(0f, 1e6f), o.optInt("d", 127).coerceIn(1, 127), o.optInt("a", -1), o.optInt("m")) }.getOrNull()?.takeIf { it.id.isNotEmpty() && it.name.isNotBlank() } }.distinctBy { it.id } }.getOrDefault(emptyList())
    }
}

/**
 * The phone's step counter. Android keeps one number that grows with every step and starts again from zero when the phone restarts.
 * From two readings of it, [split] works out how many steps fall on which day, spread evenly over the time in between.
 */
object Pace {
    class Reading(val count: Long, val at: Long)
    fun split(a: Reading, b: Reading, zone: ZoneId = ZoneId.systemDefault()): Map<Int, Int> {
        if (b.at <= a.at) return emptyMap()
        val steps = if (b.count >= a.count) b.count - a.count else b.count // a restart in between: only what came after it is known
        if (steps <= 0) return emptyMap()
        val first = day(a.at, zone); val last = day(b.at, zone)
        if (first == last) return mapOf(last to steps.toInt())
        val out = LinkedHashMap<Int, Int>(); var given = 0L; val span = (b.at - a.at).toDouble()
        for (d in first until last) { val end = minOf(b.at, d.date().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()); val from = maxOf(a.at, d.date().atStartOfDay(zone).toInstant().toEpochMilli())
            val n = Math.round(steps * (end - from) / span); if (n > 0) out[d] = n.toInt(); given += n }
        out[last] = (steps - given).toInt().coerceAtLeast(0); return out.filterValues { it > 0 }
    }
    fun day(ms: Long, zone: ZoneId = ZoneId.systemDefault()) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay().toInt()
}
