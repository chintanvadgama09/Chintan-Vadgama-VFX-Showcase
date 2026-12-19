package cvapps.simplestickies;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Lets Android pick a cheap moment to sync; it waits for a connection by itself. Never scheduled when signed out. */
public class SyncJob extends JobService {
    private static final int SOON = 1, PERIODIC = 2;

    /** A few seconds after the last edit. Scheduling again replaces the previous one, so typing syncs once. */
    static void scheduleSoon(Context c) {
        schedule(c, base(c, SOON).setMinimumLatency(6000));
    }

    /** Picks up edits from other phones, so widgets stay current without opening the app. */
    static void schedulePeriodic(Context c) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (s == null || s.getPendingJob(PERIODIC) != null) return;
        schedule(c, base(c, PERIODIC).setPeriodic(3 * 60 * 60 * 1000L).setRequiresBatteryNotLow(true));
    }

    static void cancelAll(Context c) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (s == null) return;
        s.cancel(SOON);
        s.cancel(PERIODIC);
    }

    private static JobInfo.Builder base(Context c, int id) {
        return new JobInfo.Builder(id, new ComponentName(c, SyncJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true); // an edit made offline still syncs after a restart
    }

    private static void schedule(Context c, JobInfo.Builder b) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (s != null) s.schedule(b.build());
    }

    @Override
    public boolean onStartJob(JobParameters p) {
        Sync.get(this).sync(retry -> jobFinished(p, retry && p.getJobId() == SOON));
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        return p.getJobId() == SOON;
    }
}
