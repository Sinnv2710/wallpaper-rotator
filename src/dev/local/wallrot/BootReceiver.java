package dev.local.wallrot;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) { if (Rotator.prefs(c).getBoolean("on", false)) RotateJob.schedule(c, false); FoldWatcher.sync(c); }
}
