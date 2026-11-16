package dev.local.wallrot;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** Optional foreground service: when the Fold is folded or unfolded, put a picture on the screen that just turned on. */
public class FoldWatcher extends Service {
    DisplayManager dm; DisplayManager.DisplayListener listener; String last = ""; long lastRun = 0;
    final Handler h = new Handler(Looper.getMainLooper());
    final Runnable check = this::check;

    @Override public int onStartCommand(Intent i, int f, int id) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("fold", "Fold watcher", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "fold").setSmallIcon(R.drawable.ic).setContentTitle("Wallpaper Rotator")
            .setContentText("Changes the wallpaper when you fold or unfold").setOngoing(true).build();
        startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        if (listener == null) {
            last = Rotator.profile(this);
            dm = getSystemService(DisplayManager.class);
            listener = new DisplayManager.DisplayListener() {
                public void onDisplayAdded(int d) { poke(); } public void onDisplayRemoved(int d) { poke(); } public void onDisplayChanged(int d) { poke(); }
            };
            dm.registerDisplayListener(listener, h);
        }
        return START_STICKY;
    }
    void poke() { h.removeCallbacks(check); h.postDelayed(check, 1500); } // wait until the fold animation settles
    void check() {
        String now = Rotator.profile(this);
        if (now.equals(last)) return;
        last = now;
        if (System.currentTimeMillis() - lastRun < 30000) return;
        lastRun = System.currentTimeMillis();
        final Context app = getApplicationContext();
        new Thread(() -> {
            if (Rotator.prefs(app).getBoolean("pinned", false)) return;
            if (Rotator.prefs(app).getBoolean("perScreen", true)) Rotator.run(app); else Rotator.applyPending(app);
        }).start();
    }
    @Override public void onDestroy() { if (dm != null && listener != null) dm.unregisterDisplayListener(listener); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }

    static void sync(Context c) {
        Intent i = new Intent(c, FoldWatcher.class);
        if (Rotator.prefs(c).getBoolean("foldTrigger", false)) c.startForegroundService(i); else c.stopService(i);
    }
}
