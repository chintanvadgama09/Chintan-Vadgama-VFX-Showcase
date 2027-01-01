package cvapps.expense

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import com.google.firebase.firestore.Source
import cvapps.expense.data.Act
import cvapps.expense.data.Cloud
import cvapps.expense.data.Snap
import cvapps.expense.data.Trip
import cvapps.expense.data.await
import cvapps.expense.data.t
import cvapps.expense.data.tell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Looks about every half hour whether friends did something on a shared trip, and tells you. The phone decides the exact
 * moment and waits longer when it saves battery. What you have seen in the app never comes again as a notification.
 */
object Alerts {
    private const val JOB = 41
    private const val EVERY = 30 * 60_000L
    private fun prefs(c: Context) = c.getSharedPreferences("alerts", Context.MODE_PRIVATE)
    private fun jobs(c: Context) = c.getSystemService(JobScheduler::class.java)

    /** Called with every change to the data. */
    fun sync(c: Context, sn: Snap) {
        val shared = sn.trips.filter { it.shared }
        if (Hub.visible) see(c, shared)
        if (!Hub.alerts || !sn.cloud || !Bell.allowed(c)) { jobs(c).cancel(JOB); return }
        // just after starting, the shared trips may not have arrived yet, so an empty list never switches it off
        if (prefs(c).getBoolean("wait", false) != sn.s.waits.isNotEmpty()) prefs(c).edit { putBoolean("wait", sn.s.waits.isNotEmpty()) }
        if ((shared.isNotEmpty() || sn.s.waits.isNotEmpty()) && jobs(c).getPendingJob(JOB) == null)
            jobs(c).schedule(JobInfo.Builder(JOB, ComponentName(c, TripJob::class.java)).setPeriodic(EVERY).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
    }
    fun clear(c: Context) { jobs(c).cancel(JOB); prefs(c).edit { clear() } }
    /** The trip is open: its notification has done its job. */
    fun opened(c: Context, trip: String) = c.getSystemService(NotificationManager::class.java).cancel("trip", trip.hashCode())

    private fun see(c: Context, trips: List<Trip>) {
        val s = prefs(c)
        for (x in trips) { val ids = x.log.joinToString(",") { it.id }; if (s.getString("t:${x.id}", null) != ids) s.edit { putString("t:${x.id}", ids) } }
    }

    /** What is worth a notification. Requests only reach those who can answer them. */
    private fun matters(x: Trip, a: Act) = when (a.k) {
        "add", "edit", "del", "pay", "unpay", "join", "leave", "done", "open", "owner" -> true
        "ask" -> x.boss && x.asks.any { it.uid == a.on }
        "in" -> a.on == x.my
        "admin", "unadmin" -> a.on == x.me && x.me.isNotEmpty()
        else -> false
    }

    suspend fun check(c: Context) {
        if (Hub.visible || !Hub.alerts || !Bell.allowed(c)) return
        val u = Cloud.user(c) ?: run { clear(c); return }
        val q = Cloud.db(c).collection("trips").whereArrayContains("uids", u.uid).get(Source.SERVER).await()
        val trips = q.documents.mapNotNull { Trip.from(it.data ?: emptyMap(), it.id, u.uid) }; val s = prefs(c)
        if (Hub.visible) return // opened in the meantime
        for (x in trips) {
            val seen = s.getString("t:${x.id}", null)?.split(',')?.toHashSet()
            val new = x.log.filter { a -> a.uid != u.uid && matters(x, a) && if (seen != null) a.id !in seen else a.k == "in" && System.currentTimeMillis() - a.at < 2 * 86400000L }
            if (new.isNotEmpty()) show(c, x, new)
        }
        see(c, trips)
        val here = trips.mapTo(HashSet()) { "t:${it.id}" }; val gone = s.all.keys.filter { it.startsWith("t:") && it !in here }
        if (gone.isNotEmpty()) s.edit { gone.forEach(::remove) }
        if (trips.isEmpty() && !s.getBoolean("wait", false)) jobs(c).cancel(JOB)
    }

    @SuppressLint("MissingPermission")
    private fun show(c: Context, x: Trip, new: List<Act>) {
        val nm = c.getSystemService(NotificationManager::class.java); val id = x.id.hashCode(); val lines = new.map { x.tell(it) }
        nm.createNotificationChannel(NotificationChannel("trip", t("bell.ch_trip"), NotificationManager.IMPORTANCE_DEFAULT))
        val tap = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).setAction("cvapps.expense.TRIP").putExtra("trip", x.id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(c, "trip").setSmallIcon(R.drawable.ic_note).setColor(0xFFFF6A2B.toInt()).setContentTitle(x.name).setContentText(lines[0]).setContentIntent(tap).setAutoCancel(true)
        if (lines.size == 1) b.setStyle(NotificationCompat.BigTextStyle().bigText(lines[0]))
        else b.setNumber(lines.size).setStyle(NotificationCompat.InboxStyle().also { st -> lines.take(6).forEach(st::addLine); if (lines.size > 6) st.setSummaryText("+${lines.size - 6}") })
        nm.notify("trip", id, b.build())
    }
}

class TripJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(p: JobParameters): Boolean {
        job = Hub.scope.launch {
            // no connection or a slow one: the next round looks again, nothing is lost
            runCatching { withContext(Dispatchers.IO) { withTimeoutOrNull(40_000) { Alerts.check(this@TripJob) } } }
            jobFinished(p, false)
        }
        return true
    }
    override fun onStopJob(p: JobParameters): Boolean { job?.cancel(); return false }
}
