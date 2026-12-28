package cvapps.startrack

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cvapps.startrack.cycle.Nudge
import cvapps.startrack.data.Db
import cvapps.startrack.data.Fast
import cvapps.startrack.data.Habit
import cvapps.startrack.data.Routine
import cvapps.startrack.data.Vrat
import cvapps.startrack.data.Vrats
import cvapps.startrack.data.date
import cvapps.startrack.data.today
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Reminders. Android wakes this up at the time asked, it checks whether there is anything to remind about, and plans the next one. */
class Remind : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val what = i.getStringExtra("what")
        if (what != null) { val wait = goAsync(); Thread { runCatching { check(ctx, what) }; plan(ctx, what); wait.finish() }.start() } else { plan(ctx); Pulse.plan(ctx) } // phone restarted, clock changed, app updated
    }

    private fun check(ctx: Context, what: String) {
        if (what.startsWith("her:")) { Nudge.check(ctx, what); return } // the Cycle section has its own
        val db = Db.open(ctx); val sp = ctx.getSharedPreferences("startrack", Context.MODE_PRIVATE); val t = today()
        when {
            what == "weigh" -> if (db.weight().none { it.first == t }) show(ctx, 1, "Time to weigh in", "Same time, same scale. It takes five seconds.", "weigh")
            what == "log" -> if (db.log(t).size < 3) { val run = streak(db, t)
                if (run >= 2 && db.log(t).isEmpty()) show(ctx, 2, "Your $run-day streak ends at midnight", "Log one thing to keep it going.", "add")
                else show(ctx, 2, "How did you eat today?", "Log dinner and close the day.", "add") }
            what == "drink" -> { val h = LocalTime.now().hour; val had = db.waterOn(t) ?: 0; if (h in 8..21 && had < sp.getInt("w.water", 2500)) show(ctx, 3, "Water break", if (had > 0) "You are at ${"%.1f".format(had / 1000f)} L so far." else "Nothing logged yet today.", "water") }
            what == "gym" -> if (!Nudge.rests(ctx, t)) { val p = Routine.read(sp.getString("gym", null)); val s = p?.ahead(t, db.moves(t).any { it.x.isNotEmpty() }, 1)?.firstOrNull()?.let { p.sessions[it.second] }
                if (s != null) show(ctx, 4, "${s.name} today", "${s.count.replaceFirstChar { it.uppercase() }}, about ${s.mins(p.aim)} minutes. Not today? Skip it and the plan moves along.", "gym") }
            what == "fast" -> Fast.read(sp.getString("fast", null))?.let { if (System.currentTimeMillis() >= it.until - 60_000 && Fast.broke(it, db.log(t - 1) + db.log(t)) == null) show(ctx, 5, "${it.hours} hours without food", "You reached your goal. Start again with something light, and some water.", "fast") }
            // Once before Navratri is enough: not on each of its nine evenings.
            what == "vrat" -> { val mine = Vrat.read(sp.getString("vrats", null)); val h = Vrats.on(t + 1, mine); if (h != null && db.goalOn(t + 1, Fast.VRAT) != 2f && !(h.kind == Vrat.Navratri && Vrats.on(t, mine)?.kind == Vrat.Navratri)) show(ctx, 6, "${h.name.substringBefore(", day")} ${if (h.kind == Vrat.Navratri) "starts" else "is"} tomorrow", "Is there fruit, curd and sabudana at home? Food ideas switch to vrat food by themselves.", "vrat") }
            what == "week" -> { val m = t - (t.date().dayOfWeek.value - 1) - 7; val n = (m..m + 6).count { db.log(it).isNotEmpty() }; if (n >= 2) show(ctx, 7, "Your week is ready", "$n days logged. See what went well, your workouts, and the best and worst food.", "week") }
            what.startsWith("h:") -> { val id = what.drop(2); val h = Habit.read(sp.getString("habits", null)).firstOrNull { it.id == id } ?: return
                if (h.on(t) && !h.done(db.goalOn(t, h.id) ?: 0f)) show(ctx, 100 + (h.id.hashCode() and 0x3ff), h.name, if (h.check) "On your plan for today. Tap to tick it off." else "On your plan: ${Habit.amount(h.target)} ${h.unit}.", "goals") }
        }
    }
    /** Days in a row with something logged, up to yesterday. */
    private fun streak(db: Db, t: Int): Int { val days = db.days(); var d = t - 1; var n = 0; while (d in days) { n++; d-- }; return n }

    companion object {
        private fun intent(ctx: Context, what: String, id: Int) = PendingIntent.getBroadcast(ctx, id, Intent(ctx, Remind::class.java).putExtra("what", what), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        /** Whether Android still has this alarm. A restart loses them all, and so do the many phones that stop an app when it is swiped away. */
        private fun there(ctx: Context, id: Int) = PendingIntent.getBroadcast(ctx, id, Intent(ctx, Remind::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) != null

        /**
         * [fired] is the reminder that just went off. A water reminder still to come keeps its time: opening the app must not push it back for ever.
         * Android may be an hour late with an alarm. One that is due and still on its way is left alone, because planning it anew would lose it for today.
         */
        fun plan(ctx: Context, fired: String? = null) {
            val sp = ctx.getSharedPreferences("startrack", Context.MODE_PRIVATE); val am = ctx.getSystemService(AlarmManager::class.java); val now = LocalDateTime.now(); val t = System.currentTimeMillis(); val e = sp.edit()
            fun daily(k: String, at: Int) = now.toLocalDate().atTime(at / 60, at % 60).let { if (it.isAfter(if (fired == k) now.plusSeconds(20) else now)) it else it.plusDays(1) }
            fun late(next: Long) = t - next in 0..75 * 60_000L
            fun coming(k: String, id: Int, at: Int) = fired != k && sp.getInt("$k.of", -1) == at && late(sp.getLong("$k.next", 0)) && there(ctx, id)
            fun set(k: String, at: Int, next: LocalDateTime, pi: PendingIntent) { val ms = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); e.putLong("$k.next", ms).putInt("$k.of", at); am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi) }
            listOf(Triple("weigh", 11, 450), Triple("log", 12, 1230), Triple("drink", 13, 120), Triple("gym", 14, 1080), Triple("vrat", 16, 1140), Triple("week", 17, 540)).forEach { (k, id, def) ->
                val on = sp.getBoolean("$k.on", false); val at = sp.getInt("$k.at", def); if (on && coming(k, id, at)) return@forEach // asked first: the next line makes one
                val pi = intent(ctx, k, id); if (!on) { am.cancel(pi); e.remove("$k.next"); return@forEach }
                val kept = sp.getLong("drink.next", 0).takeIf { k == "drink" && fired != "drink" && it > t && it <= t + at * 60_000L && sp.getInt("drink.of", 0) == at }?.let { java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime() }
                val next = kept ?: if (k == "drink") { val n = now.plusMinutes(at.toLong().coerceAtLeast(30)); if (n.hour >= 22 || n.hour < 8) (if (n.hour >= 22) n.toLocalDate().plusDays(1) else n.toLocalDate()).atTime(9, 0) else n } else if (k == "week") daily(k, at).let { it.plusDays((8L - it.dayOfWeek.value) % 7) } else daily(k, at)
                set(k, at, next, pi)
            }
            // The end of the fast that is going on.
            intent(ctx, "fast", 15).let { pi -> val f = Fast.read(sp.getString("fast", null)); if (f != null && f.until > t) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, f.until, pi) else if (f == null || fired == "fast" || !late(f.until)) am.cancel(pi) }
            // One alarm for each goal of the plan that asks for one. Those from goals since removed are cancelled.
            val habits = Habit.read(sp.getString("habits", null)).filter { it.at >= 0 }; val before = sp.getStringSet("h.alarms", emptySet())!!
            (before - habits.map { it.id }.toSet()).forEach { am.cancel(intent(ctx, "h:$it", 2000 + (it.hashCode() and 0x3ff))); e.remove("h:$it.next").remove("h:$it.of") }
            habits.forEach { h -> val k = "h:${h.id}"; val id = 2000 + (h.id.hashCode() and 0x3ff); if (!coming(k, id, h.at)) set(k, h.at, daily(k, h.at), intent(ctx, k, id)) }
            e.putStringSet("h.alarms", habits.map { it.id }.toSet()).apply()
            runCatching { Nudge.plan(ctx, fired) }
        }
        /** Notifications can be shown: allowed when asked, and not switched off in the phone's settings. */
        fun allowed(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

        private fun show(ctx: Context, id: Int, title: String, text: String, open: String, channel: String = "remind") {
            if (!allowed(ctx)) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(if (channel == "remind") NotificationChannel("remind", "Reminders", NotificationManager.IMPORTANCE_DEFAULT) else NotificationChannel("friends", "Friends and competitions", NotificationManager.IMPORTANCE_DEFAULT))
            val pi = PendingIntent.getActivity(ctx, 20 + id, Intent(ctx, MainActivity::class.java).putExtra("open", open).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            nm.notify(id, Notification.Builder(ctx, channel).setSmallIcon(R.drawable.ic_note).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setColor(0xFF6B8F00.toInt()).setAutoCancel(true).setContentIntent(pi).build())
        }
        /** News from friends and competitions while the app is in the background. [key] keeps one notification per thing. */
        fun tell(ctx: Context, key: String, title: String, text: String, open: String) = show(ctx, 3000 + (key.hashCode() and 0xfff), title, text, open, "friends")
        /** What the notifications said is on screen now. */
        fun read(ctx: Context) { runCatching { ctx.getSystemService(NotificationManager::class.java).run { activeNotifications.filter { it.notification.channelId == "friends" }.forEach { cancel(it.id) } } } }
    }
}
