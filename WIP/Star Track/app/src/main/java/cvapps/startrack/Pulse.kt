package cvapps.startrack

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Steps
import cvapps.startrack.data.Sync

/**
 * About once an hour, when Android allows it: reads the step counter, and while signed in gives friends and competitions a moment to
 * bring news (a request, a new friend, an invite, a result), which then shows as a notification. Only runs when one of those is on.
 */
class Pulse : JobService() {
    private val ui = Handler(Looper.getMainLooper())
    override fun onStartJob(p: JobParameters): Boolean {
        Hub.start(applicationContext)
        Hub.whenReady { Steps.sample(applicationContext) { if (!cloud(this)) jobFinished(p, false) }; Sync.wake() }
        if (cloud(this)) ui.postDelayed({ jobFinished(p, false) }, 25_000)
        return true
    }
    override fun onStopJob(p: JobParameters) = true

    companion object {
        private const val ID = 7
        private fun cloud(ctx: Context) = ctx.getSharedPreferences("startrack", Context.MODE_PRIVATE).getBoolean("cloud", false)
        /** Starts or stops the hourly check, as needed. */
        fun plan(ctx: Context) { val js = ctx.getSystemService(JobScheduler::class.java) ?: return; val sp = ctx.getSharedPreferences("startrack", Context.MODE_PRIVATE)
            val want = sp.getBoolean("steps.auto", false) || sp.getBoolean("cloud", false)
            if (!want) { js.cancel(ID); return }; if (js.getPendingJob(ID) != null) return
            runCatching { js.schedule(JobInfo.Builder(ID, ComponentName(ctx, Pulse::class.java)).setPeriodic(60 * 60_000L, 20 * 60_000L).setPersisted(true).build()) } }
    }
}
