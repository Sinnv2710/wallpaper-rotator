package dev.local.wallrot;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
public class RotateJob extends JobService {
    @Override public boolean onStartJob(JobParameters p) {
        if (Rotator.prefs(this).getBoolean("pinned", false)) return false; // user pinned the current picture
        new Thread(() -> { String r = Rotator.run(this); android.util.Log.w("WR", r); jobFinished(p, r.startsWith("Failed")); }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return true; }
    /** Saved interval in minutes (older versions stored whole hours). */
    static long minutes(Context c) {
        android.content.SharedPreferences p = Rotator.prefs(c);
        return p.contains("mins") ? p.getInt("mins", 720) : Math.max(1, p.getInt("hours", 12)) * 60L;
    }
    /** force=true replaces the job (new interval); force=false only registers it when it is missing. */
    static void schedule(Context c, boolean force) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (!force && js.getPendingJob(1) != null) return;
        long mins = Math.max(JobInfo.getMinPeriodMillis() / 60000L, minutes(c)); // Android never runs periodic jobs more often than every 15 min
        js.schedule(new JobInfo.Builder(1, new ComponentName(c, RotateJob.class))
            .setPeriodic(mins * 60000L)
            .setRequiredNetworkType(Rotator.prefs(c).getBoolean("wifiOnly", false) ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY)
            .setRequiresCharging(Rotator.prefs(c).getBoolean("charging", false))
            .setPersisted(true).build());
    }
}
