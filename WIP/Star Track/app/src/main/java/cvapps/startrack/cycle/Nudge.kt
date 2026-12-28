package cvapps.startrack.cycle

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import cvapps.startrack.MainActivity
import cvapps.startrack.R
import cvapps.startrack.Remind
import cvapps.startrack.data.Db
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import cvapps.startrack.data.today
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** When the section's reminders come. No Android in here, so it can be tested. [what] is the name of an alarm, for example "her:soon" or "her:tab:x1". */
object When {
    const val PRE = "her:"
    private val DM = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    /** The next time of every reminder that is wanted, after [now]. */
    fun next(a: All, age: Int, now: LocalDateTime): Map<String, LocalDateTime> { val t = now.toLocalDate().toEpochDay().toInt(); val s = a.story(t); val out = LinkedHashMap<String, LocalDateTime>(); val bump = a.bumps.lastOrNull { it.going }?.takeIf { a.setup.way == Way.Bump }
        fun at(d: Int, min: Int) = d.date().atTime(min / 60, min % 60)
        fun ring(r: Ring, days: Sequence<Int>) { if (a.own.on(r)) days.map { at(it, a.own.at(r)) }.firstOrNull { it.isAfter(now) }?.let { out[PRE + r.code] = it } }
        if (a.setup.done) {
            ring(Ring.Daily, generateSequence(t) { it + 1 })
            if (bump == null) ring(Ring.Soon, s.ahead.asSequence().map { it.start - 2 })
            if (s.eggs && age >= 18 && a.setup.way != Way.After) ring(Ring.Egg, (listOfNotNull(s.ov?.day) + s.ahead.drop(1).map { it.ov }).asSequence().map { it - 5 })
            // Seven days after a period starts the breasts are softest. Without periods, and while one is missing, the first of the month is as good as any day.
            if (age >= 18) ring(Ring.Breast, if (s.start != null && !s.missed && bump == null) (listOf(s.start) + s.ahead.map { it.start }).asSequence().map { it + 7 } else generateSequence(now.toLocalDate().withDayOfMonth(1)) { it.plusMonths(1) }.map { it.toEpochDay().toInt() })
            if (bump != null) ring(Ring.Week, generateSequence(t) { it + 1 }.filter { bump.age(it) % 7 == 0 }.takeWhile { it < bump.due + 15 })
            if (a.own.on(Ring.Visit)) a.visits.filter { !it.done }.forEach { v -> val eve = at(v.day - 1, a.own.at(Ring.Visit)); (if (eve.isAfter(now)) eve else at(v.day, v.min).minusHours(2)).takeIf { it.isAfter(now) }?.let { out[PRE + "vis:" + v.id] = it } }
        }
        a.tablets.filter { it.on }.forEach { x -> generateSequence(t) { it + 1 }.take(120).filter { x.due(it) }.map { at(it, x.min) }.firstOrNull { it.isAfter(now) }?.let { out[PRE + "tab:" + x.id] = it } }
        return out }

    class Say(val title: String, val text: String, val open: String, /** A tablet that can be ticked off right away. */ val tablet: String? = null)
    /** What [what] says on day [t], or null when there is nothing to say any more. Without permission to speak openly it only says that there is something. */
    fun say(a: All, age: Int, what: String, t: Int): Say? { val s = a.story(t); val k = what.removePrefix(PRE); val bump = a.bumps.lastOrNull { it.going }?.takeIf { a.setup.way == Way.Bump }; val log = a.logs[t] ?: DayLog.NONE
        val x: Say = when {
            k == Ring.Soon.code -> { val n = s.next ?: return null; val left = n.start - t; if (s.on != null || s.late > 0 || left !in 0..4) return null; Say(if (left == 0) "Your period is likely today" else "Your period is likely in $left ${if (left == 1) "day" else "days"}", "Most likely between ${n.from.date().format(DM)} and ${n.to.date().format(DM)}. Put what you need in your bag.", "cycle") }
            k == Ring.Egg.code -> if (s.fertile?.let { t in it } != true || age < 18) return null else Say("Your fertile days begin", "They last until about ${s.fertile!!.last.date().format(DM)}, by your calendar.", "cycle")
            k == Ring.Daily.code -> if (log.told) return null else Say("How was your day?", "Mood, signs, a line in your journal. It takes a few taps.", "cycle:log")
            k == Ring.Breast.code -> Say("Time for your breast check", "Five minutes, once a month. The library shows how.", "cycle:breast")
            k == Ring.Week.code -> { val b = bump ?: return null; Say("Week ${b.week(t)} begins", "See what your baby is up to now.", "cycle:week") }
            k.startsWith("vis:") -> { val v = a.visits.firstOrNull { it.id == k.drop(4) && !it.done } ?: return null; if (v.day !in t..t + 1) return null; Say("${if (v.day == t) "Today" else "Tomorrow"}: ${v.title}", "At ${"%d:%02d".format(v.min / 60, v.min % 60)}." + (if (v.note.isBlank()) "" else " " + v.note.take(160)), "cycle:visits") }
            k.startsWith("tab:") -> { val m = a.tablets.firstOrNull { it.id == k.drop(4) && it.on } ?: return null; if (m.id in log.took || !m.due(t)) return null; Say(m.name, "Time to take it. Tap Done when you have.", "cycle:tablets", m.id) }
            else -> return null }
        return if (a.own.plain) x else Say("Star Track", if (x.tablet != null) "Your daily reminder. Tap Done when you have." else if (k == Ring.Daily.code) "How was your day? A few taps are enough." else "There is a reminder for you. Tap to see it.", x.open, x.tablet) }
}

/** Sets the section's alarms and shows its reminders. What it needs to remember is in a file of its own that Android's cloud backup leaves alone. */
internal object Nudge {
    private fun intent(ctx: Context, what: String, id: Int) = PendingIntent.getBroadcast(ctx, id, Intent(ctx, Remind::class.java).putExtra("what", what), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun id(what: String) = 8000 + (what.hashCode() and 0xfff)
    private fun there(ctx: Context, id: Int) = PendingIntent.getBroadcast(ctx, id, Intent(ctx, Remind::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) != null
    private fun main(ctx: Context) = ctx.getSharedPreferences("startrack", Context.MODE_PRIVATE)
    private fun age(ctx: Context) = java.time.LocalDate.now().year - main(ctx).getInt("born", 1998)

    fun plan(ctx: Context, fired: String? = null) { val sp = ctx.getSharedPreferences("cycle", Context.MODE_PRIVATE); val old = sp.getStringSet("set", emptySet())!!; if (old.isEmpty() && !HerDb.there(ctx)) return
        val am = ctx.getSystemService(AlarmManager::class.java); val t = System.currentTimeMillis(); val e = sp.edit(); val want = if (main(ctx).getBoolean("male", true) || !HerDb.there(ctx)) emptyMap() else When.next(All(HerDb.open(ctx).all()), age(ctx), LocalDateTime.now())
        (old - want.keys).forEach { am.cancel(intent(ctx, it, id(it))); e.remove(it) }
        want.forEach { (k, at) -> val id = id(k); val was = sp.getLong(k, 0)
            // One that is due and still on its way is left alone: Android may be late, and planning it anew would lose it.
            if (k == fired || t - was !in 0..75 * 60_000L || k !in old || !there(ctx, id)) { val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, intent(ctx, k, id)); e.putLong(k, ms) } }
        e.putStringSet("set", want.keys.toSet()).apply() }

    fun check(ctx: Context, what: String) { if (what.startsWith(DONE)) { took(ctx, what.removePrefix(DONE)); return }
        if (main(ctx).getBoolean("male", true)) return; val a = All(HerDb.open(ctx).all()); val s = When.say(a, age(ctx), what, today()) ?: return; if (Remind.allowed(ctx)) show(ctx, id(what), s, a.own.lock) }

    /** In the first weeks after a birth no reminder asks for a workout. */
    fun rests(ctx: Context, t: Int): Boolean = !main(ctx).getBoolean("male", true) && HerDb.there(ctx) && All(HerDb.open(ctx).all()).let { a -> a.setup.way == Way.After && a.bumps.lastOrNull { it.end == End.Born }?.let { t - it.over in 0 until Gentle.REST } == true }

    private const val DONE = "her:done:"
    private fun show(ctx: Context, id: Int, s: When.Say, lock: Boolean) { val nm = ctx.getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("mine", "Personal reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).putExtra("open", s.open).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = Notification.Builder(ctx, "mine").setSmallIcon(R.drawable.ic_note).setContentTitle(s.title).setContentText(s.text).setStyle(Notification.BigTextStyle().bigText(s.text)).setColor(0xFFC2416B.toInt()).setAutoCancel(true).setContentIntent(open).setVisibility(if (lock) Notification.VISIBILITY_SECRET else Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(ctx, "mine").setSmallIcon(R.drawable.ic_note).setContentTitle("Star Track").setContentText("A reminder for you").build())
        if (s.tablet != null) b.addAction(Notification.Action.Builder(null, "Done", intent(ctx, DONE + s.tablet, id + 0x1000)).build())
        nm.notify(id, b.build()) }

    /** "Done" was tapped on a reminder for a tablet. The app may not even run. */
    private fun took(ctx: Context, tablet: String) { ctx.getSystemService(NotificationManager::class.java).cancel(id(When.PRE + "tab:" + tablet)); val t = today()
        if (Hub.awake && Her.ready) { android.os.Handler(android.os.Looper.getMainLooper()).post { Her.put(t, Her.day(t).let { it.copy(took = it.took + tablet) }) }; return }
        val db = HerDb.open(ctx); val r = db.row("d$t"); val l = DayLog.read(r?.v).let { it.copy(took = it.took + tablet) }; db.put(Row("d$t", l.write(), maxOf(System.currentTimeMillis(), (r?.at ?: 0) + 1))); if (db.row("-vault") != null) db.queue("d$t") }
}
