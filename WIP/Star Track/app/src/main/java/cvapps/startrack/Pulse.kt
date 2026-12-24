package cvapps.startrack

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import cvapps.startrack.data.Friends
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Steps
import cvapps.startrack.data.Sync

/**
 * What goes on in the background. About once an hour, when Android allows it, the full round: it reads the step counter, and while signed in brings the diary and competitions up to date.
 * With friends on there is also a quick look every quarter of an hour, so that a request or a cheer shows up as a notification soon. Each of them only runs while it has something to do.
 */
class Pulse : JobService() {
    private val ui = Handler(Looper.getMainLooper())
    override fun onStartJob(p: JobParameters): Boolean {
        var over = false; val end = { ui.post { if (!over) { over = true; jobFinished(p, false) } }; Unit }
        if (p.jobId == NEWS) { if (Hub.front) return false // news shows inside the open app
            if (Hub.awake) { Hub.tick(); Friends.refresh(end) } else Hub.io.execute { runCatching { Friends.peek(applicationContext, end) }.onFailure { end() } }
            ui.postDelayed(end, 25_000); return true }
        Hub.start(applicationContext); Hub.tick()
        Hub.whenReady { Steps.sample(applicationContext) { if (!cloud(this)) end() }; Sync.wake() }
        if (cloud(this)) ui.postDelayed(end, 25_000)
        return true
    }
    override fun onStopJob(p: JobParameters) = true

    companion object {
        private const val ROUND = 7; private const val NEWS = 8
        private fun cloud(ctx: Context) = ctx.getSharedPreferences("startrack", Context.MODE_PRIVATE).getBoolean("cloud", false)
        /** Starts or stops both, as needed. A quarter of an hour is the shortest Android allows. */
        fun plan(ctx: Context) { val js = ctx.getSystemService(JobScheduler::class.java) ?: return; val sp = ctx.getSharedPreferences("startrack", Context.MODE_PRIVATE); val cloud = cloud(ctx)
            fun set(id: Int, want: Boolean, how: JobInfo.Builder.() -> Unit) { if (!want) js.cancel(id) else if (js.getPendingJob(id) == null) runCatching { js.schedule(JobInfo.Builder(id, ComponentName(ctx, Pulse::class.java)).setPersisted(true).apply(how).build()) } }
            set(ROUND, sp.getBoolean("steps.auto", false) || cloud) { setPeriodic(60 * 60_000L, 20 * 60_000L) }
            set(NEWS, cloud && sp.getBoolean("friends.on", false)) { setPeriodic(15 * 60_000L, 5 * 60_000L); setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY) } }
    }
}
