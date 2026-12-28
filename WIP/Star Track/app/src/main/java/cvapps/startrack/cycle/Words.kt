package cvapps.startrack.cycle

import cvapps.startrack.data.date
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

// The short lines on the first page, worked out from the cycle. No Android in here, so they are tested like the maths.

/** What stands in the middle of the ring for a day: a small line, a big one, what it means, and what comes next. */
data class Centre(val top: String, val big: String, val sub: String, val foot: String = "")

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private fun say(d: Int) = d.date().format(DAY)
private fun n(n: Int) = if (n == 1) "1 day" else "$n days"

/** [adult] is false for somebody under eighteen: fertile days are not named then. */
fun centre(s: Story, d: Int, adult: Boolean): Centre { val now = s.now; val k = s.dayOf(d) ?: 0; val m = s.mark(d); val part = s.phase(d)?.label ?: "of your cycle"; val on = s.on
    if (d == now) return when {
        on != null -> Centre("Today", "Day ${now - on.start + 1}", "of your period", "Usually ${n(s.bleed)}")
        s.missed -> Centre("Today", "${n(s.late)} late", "It was due on ${say(s.due!!)}", "Day $k of your cycle")
        s.anyDay || s.late > 0 -> Centre("Today", "Any day now", "Your period can start", "Day $k of your cycle")
        else -> Centre("Today", "Day $k", part, s.next?.let { "Period in ${n(it.start - now)}" } ?: "") }
    val sub = when { m.period -> "Period"; m.expected -> "Period expected"; m.ovulation -> if (m.sure) "Ovulation" else "Ovulation likely"; else -> part }
    val log = s.logs[d]; val told = log?.let { l -> listOf(l.signs.size, if (l.mood > 0) 1 else 0, l.feels.size).sum() } ?: 0
    return Centre(say(d), "Day $k", sub, when { adult && m.fertile -> if (m.ovulation) "Most fertile" else "Fertile day"; d > now -> "In ${n(d - now)}"; told > 0 -> if (told == 1) "1 thing noted" else "$told things noted"; else -> "${n(now - d)} ago" }) }

/** One line of what is coming: from when to when, and how it is known. */
data class Next(val kind: Char, val day: Int, val title: String, val text: String)

/** The dates ahead, the nearest first. */
fun ahead(s: Story, adult: Boolean, visits: List<Visit> = emptyList()): List<Next> = buildList { val now = s.now; fun span(a: Int, b: Int) = if (a == b) say(a) else "${say(a)} to ${say(b)}"
    s.next?.takeIf { s.on == null || it.start > now + 9 }?.let { a -> val hormones = s.setup.guard.pack; add(Next('p', a.start, if (hormones) "Next bleeding" else "Next period", if (hormones) "In the break of your pack, around ${say(a.start)}" else if (s.late > 0) "It was due ${say(s.due!!)}. It can start any day" else "Most likely ${span(a.from, a.to)}")) }
    if (s.eggs) { val o = s.ov; val own = o != null && now <= o.day; val day = if (own) o!!.day else s.ahead.getOrNull(1)?.ov
        if (day != null) { val sure = own && o!!.proof != Proof.Guess
            if (adult) add(Next('f', max(day - 5, now), if (now in day - 5..day) "Fertile now" else "Fertile days", span(max(day - 5, now), day)))
            add(Next('o', day, if (sure) "Ovulation" else "Ovulation, likely", if (own) o!!.proof.label else Proof.Guess.label)) } }
    visits.filter { !it.done && it.day >= now }.take(2).forEach { add(Next('v', it.day, it.title.ifBlank { "Appointment" }, "%d:%02d %s".format(((it.min / 60) + 11) % 12 + 1, it.min % 60, if (it.min < 720) "am" else "pm"))) } }.sortedBy { it.day }
