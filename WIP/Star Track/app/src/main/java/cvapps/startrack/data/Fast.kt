package cvapps.startrack.data

import androidx.compose.runtime.Immutable
import cvapps.startrack.cycle.Carry
import cvapps.startrack.cycle.Gentle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** A fast that is going on: since when, in Unix time, and for how many hours. */
@Immutable
class Fast(val from: Long, val hours: Int) {
    val until get() = from + hours * HOUR
    /** Hours gone by. */
    fun gone(now: Long) = (now - from).coerceAtLeast(0) / HOUR.toFloat()
    fun write() = "$from|$hours"

    companion object {
        const val HOUR = 3_600_000L
        /** Kept next to the goals of the day, under names of their own: how many hours the fast that ended on that day had, and whether the day is a vrat (1) or one that is not kept this time (2). */
        const val DONE = "fast"; const val VRAT = "vrat"
        val HOURS = listOf(12, 14, 16, 18, 20)
        fun read(s: String?): Fast? = runCatching { s!!.split('|').let { Fast(it[0].toLong(), it[1].toInt().coerceIn(1, 24)) } }.getOrNull()

        /** The longest fast the app offers. For somebody still growing, or who weighs too little already, it is no longer than a night without food. */
        fun most(age: Int, bmi: Float?) = if (age < 18 || bmi != null && bmi < 18.5f) 12 else HOURS.last()
        fun why(age: Int, bmi: Float?): String? = if (age < 18) "You are still growing, so this stops at 12 hours: a normal night without food." else if (bmi != null && bmi < 18.5f) "You weigh little for your height, so this stops at 12 hours: a normal night without food." else null

        /** Why there is no fasting at all for now, or null. */
        fun off(c: Carry?): String? = when { c == null || !c.gentle -> null; c.hush -> "Your body needs food at regular times right now, so the timer waits. It comes back by itself."
            c.pregnant -> "Not in a pregnancy. The baby needs food at regular times, and long gaps make sickness and dizziness worse. The timer comes back by itself."
            c.feeds -> "Not while you breastfeed. Milk takes a lot of food and water, and long gaps leave you drained. The timer comes back by itself."
            else -> "Not in the first weeks after a birth. Healing takes food at regular times. The timer comes back by itself." }

        /** What goes on in the body, without promising anything. */
        fun stage(h: Float) = when { h < 4 -> "Your body is still busy with the last meal"; h < 12 -> "Your body lives off the sugar it stored"; else -> "The stored sugar runs low, and your body turns more to fat" }
        /** "13 h 20 min". */
        fun say(h: Float): String { val m = (h * 60).roundToInt(); return if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${m % 60} min" }

        fun dayOf(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay().toInt()
        fun minuteOf(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalTime().let { it.hour * 60 + it.minute }
        /** The last time before [now] that a clock showed [minute]. */
        fun last(minute: Int, now: Long): Long { val z = ZoneId.systemDefault(); val d = Instant.ofEpochMilli(now).atZone(z).toLocalDate(); fun on(x: LocalDate) = x.atTime(minute / 60, minute % 60).atZone(z).toInstant().toEpochMilli()
            return on(d).let { if (it <= now) it else on(d.minusDays(1)) } }

        private fun real(e: Entry) = e.n[Nu.KCAL] >= 25f
        /** The last food that was logged when it was eaten, to start counting from: some minutes to some hours ago. */
        fun lastFood(l: List<Entry>, now: Long): Entry? = l.filter { real(it) && dayOf(it.at) == it.day && now - it.at in 10 * 60_000L..14 * HOUR }.maxByOrNull { it.at }
        /** Food logged since the fast began, which may have ended it. Dinner logged a little late does not count. */
        fun broke(f: Fast, l: List<Entry>): Entry? = l.filter { real(it) && it.at > f.from && (it.day > dayOf(f.from) || it.day == dayOf(f.from) && it.at > f.from + 4 * HOUR) }.minByOrNull { it.at }
    }
}
