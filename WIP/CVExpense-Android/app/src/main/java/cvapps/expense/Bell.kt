package cvapps.expense

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import cvapps.expense.data.Lang
import cvapps.expense.data.Snap
import cvapps.expense.data.money
import cvapps.expense.data.t
import cvapps.expense.data.today
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Two quiet reminders: an evening nudge on days nothing was logged, and lending that is due today.
 * The alarm only reads the few lines saved here, so waking up never starts the database.
 */
object Bell {
    private const val LOG = "cvapps.expense.BELL_LOG"
    private const val DUE = "cvapps.expense.BELL_DUE"
    private const val DUE_HOUR = 10
    private fun prefs(c: Context) = c.getSharedPreferences("bell", Context.MODE_PRIVATE)

    fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    fun hour(c: Context) = prefs(c).getInt("hour", -1)
    fun setHour(c: Context, h: Int) { prefs(c).edit { putInt("hour", h) }; schedule(c) }

    /** Called with every change to the data; does nothing unless something a reminder needs has moved. */
    fun sync(c: Context, sn: Snap) {
        val dues = JSONArray(sn.lend.open.mapNotNull { p -> p.dueDay?.let { JSONObject(mapOf("n" to p.name, "v" to money(kotlin.math.abs(p.balance), sn.cur), "d" to it, "get" to (p.balance > 0))) } }).toString()
        val last = sn.txns.firstOrNull { it.day <= sn.a.t }?.day ?: 0
        val s = prefs(c)
        if (s.getString("dues", null) == dues && s.getInt("last", -1) == last && s.getString("lang", null) == Lang.code) return
        s.edit { putString("dues", dues); putInt("last", last); putString("lang", Lang.code) }
        schedule(c)
    }
    fun clear(c: Context) { prefs(c).edit { remove("dues"); remove("last") }; schedule(c) }

    private fun pending(c: Context, action: String) = PendingIntent.getBroadcast(c, action.hashCode(), Intent(c, BellReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java); val now = LocalDate.now(); val hr = LocalTime.now().hour
        val h = hour(c)
        // "around that time" is enough, so neither alarm needs the exact-alarm permission
        if (h < 0) am.cancel(pending(c, LOG)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at(if (hr < h) now else now.plusDays(1), h), pending(c, LOG))
        val from = now.toEpochDay().toInt() + if (hr < DUE_HOUR) 0 else 1
        val next = dues(c).map { it.getInt("d") }.filter { it >= from }.minOrNull()
        if (next == null) am.cancel(pending(c, DUE)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at(LocalDate.ofEpochDay(next.toLong()), DUE_HOUR), pending(c, DUE))
    }
    private fun dues(c: Context): List<JSONObject> = runCatching { JSONArray(prefs(c).getString("dues", "[]")).let { a -> List(a.length()) { a.getJSONObject(it) } } }.getOrDefault(emptyList())

    fun ring(c: Context, action: String?) {
        Lang.set(prefs(c).getString("lang", "en"))
        val t0 = today()
        when (action) {
            LOG -> if (prefs(c).getInt("last", 0) < t0) show(c, 1, "log", t("bell.log_t"), t("bell.log_b"), "cvapps.expense.ADD_EXPENSE")
            DUE -> dues(c).filter { it.getInt("d") == t0 }.forEachIndexed { i, o ->
                show(c, 100 + i, "due", t(if (o.getBoolean("get")) "bell.due_get" else "bell.due_owe", "n" to o.getString("n"), "v" to o.getString("v")), t("bell.due_b"), "cvapps.expense.LENDING")
            }
        }
        schedule(c)
    }

    @SuppressLint("MissingPermission")
    private fun show(c: Context, id: Int, channel: String, title: String, text: String, open: String) {
        if (!allowed(c)) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(channel, t("bell.ch_$channel"), NotificationManager.IMPORTANCE_DEFAULT))
        val tap = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).setAction(open), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(id, NotificationCompat.Builder(c, channel).setSmallIcon(R.drawable.ic_note).setColor(0xFFFF6A2B.toInt()).setContentTitle(title).setContentText(text).setContentIntent(tap).setAutoCancel(true).build())
    }
}

class BellReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) Bell.schedule(c) else Bell.ring(c, i.action) }
}
