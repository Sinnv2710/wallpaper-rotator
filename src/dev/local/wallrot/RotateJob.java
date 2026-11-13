package dev.local.wallrot;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
public class RotateJob extends JobService {
    @Override public boolean onStartJob(JobParameters p) {
        new Thread(() -> { String r = Rotator.run(this); android.util.Log.w("WR", r); jobFinished(p, r.startsWith("Failed")); }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return true; }
    /** force=true replaces the job (new interval); force=false only registers it when it is missing. */
    static void schedule(Context c, boolean force) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (!force && js.getPendingJob(1) != null) return;
        long hours = Math.max(1, Rotator.prefs(c).getInt("hours", 12));
        js.schedule(new JobInfo.Builder(1, new ComponentName(c, RotateJob.class))
            .setPeriodic(hours * 3600000L)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED) // Wi-Fi only
            .setPersisted(true).build());
    }
}
