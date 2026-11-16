package dev.local.wallrot;
import android.app.Activity;
import android.app.job.JobScheduler;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.WindowInsets;
import android.widget.*;
import java.util.*;
public class MainActivity extends Activity {
    static final String[] SUGGEST = {
        "anime", "video game", "cyberpunk", "genshin impact", "elden ring", "league of legends",
        "valorant", "studio ghibli", "one piece", "naruto", "demon slayer", "jujutsu kaisen",
        "attack on titan", "mecha", "fantasy", "pixel art", "minimalist", "space", "landscape",
        "city night", "cars", "samurai", "dragon", "nature"};
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    TextView label(String t) { TextView v = new TextView(this); v.setText(t); v.setPadding(0, dp(10), 0, 0); return v; }
    static List<String> terms(String s) { List<String> l = new ArrayList<>(); for (String x : s.split(",")) if (!x.trim().isEmpty()) l.add(x.trim()); return l; }
    Runnable bgRefresh;
 @Override protected void onResume() { super.onResume(); new Thread(() -> { Rotator.applyPending(getApplicationContext()); }).start(); if (bgRefresh != null) bgRefresh.run(); }
 @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences p = Rotator.prefs(this);
        if (p.getBoolean("on", false)) RotateJob.schedule(this, false); // self-heal after a force stop
        int d = dp(16);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(d, d, d, d);
        ScrollView sv = new ScrollView(this); sv.addView(root);
        // Android 15 draws the app under the status bar and action bar: push the content below them.
        TypedValue tv = new TypedValue(); getTheme().resolveAttribute(android.R.attr.actionBarSize, tv, true);
        int bar = TypedValue.complexToDimensionPixelSize(tv.data, getResources().getDisplayMetrics());
        sv.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets s = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            root.setPadding(d + s.left, bar + s.top + d, d + s.right, d + s.bottom);
            return WindowInsets.CONSUMED;
        });

        TextView title = new TextView(this); title.setText("Wallpaper Rotator"); title.setTextSize(22); root.addView(title);
        root.addView(label("Topics (comma separated, safe-for-work only). Tap a suggestion to add or remove it."));
        EditText q = new EditText(this); q.setText(p.getString("q", "anime,video game")); root.addView(q);
        GridLayout grid = new GridLayout(this); grid.setColumnCount(4); root.addView(grid);
        for (String s : SUGGEST) {
            Button bt = new Button(this); bt.setText(s); bt.setAllCaps(false); bt.setTextSize(12); bt.setMinHeight(0); bt.setMinimumHeight(dp(40));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0; lp.setMargins(dp(2), dp(2), dp(2), dp(2)); bt.setLayoutParams(lp);
            bt.setOnClickListener(v -> {
                List<String> l = terms(q.getText().toString());
                boolean had = false; for (Iterator<String> it = l.iterator(); it.hasNext();) if (it.next().equalsIgnoreCase(s)) { it.remove(); had = true; }
                if (!had) l.add(s);
                q.setText(android.text.TextUtils.join(", ", l));
            });
            grid.addView(bt);
        }
        root.addView(label("Or paste a wallhaven.cc link (a search page or one wallpaper). Overrides the topics; leave empty to use topics."));
        EditText link = new EditText(this); link.setHint("https://wallhaven.cc/search?q=..."); link.setSingleLine(true); link.setText(p.getString("url", "")); root.addView(link);
        root.addView(label("Minimum resolution for topics (2560x1440 = 2K, 3840x2160 = 4K; your inner screen is 2184x1968)"));
        EditText res = new EditText(this); res.setSingleLine(true); res.setText(p.getString("res2", "2560x1440")); root.addView(res);
        root.addView(label("Sources (tap to turn on or off; a random enabled one is used each time)"));
        for (int si = 0; si < Sources.ALL.length; si++) {
            final String id = Sources.ALL[si], nm = Sources.NAMES[si];
            Button sb = new Button(this); sb.setAllCaps(false);
            Runnable sl = () -> sb.setText(nm + ": " + (Arrays.asList(p.getString("src", Sources.DEFAULT).split(",")).contains(id) ? "ON" : "off"));
            sl.run(); root.addView(sb);
            sb.setOnClickListener(v -> {
                List<String> l = new ArrayList<>(terms(p.getString("src", Sources.DEFAULT)));
                if (!l.remove(id)) l.add(id);
                if (l.isEmpty()) l.add("wallhaven");
                p.edit().putString("src", android.text.TextUtils.join(",", l)).apply(); sl.run();
            });
        }
        root.addView(label("Change every (Wi-Fi or mobile data, minimum 15 minutes)"));
        boolean inMin = p.getBoolean("inMin", false);
        long m0 = RotateJob.minutes(this);
        EditText hrs = new EditText(this); hrs.setInputType(InputType.TYPE_CLASS_NUMBER); hrs.setText(String.valueOf(inMin ? m0 : Math.max(1, m0 / 60))); root.addView(hrs);
        Button unit = new Button(this); unit.setAllCaps(false); unit.setText(inMin ? "Unit: minutes (tap for hours)" : "Unit: hours (tap for minutes)"); root.addView(unit);
        unit.setOnClickListener(v -> {
            boolean toMin = !p.getBoolean("inMin", false);
            long cur = RotateJob.minutes(this); // convert the number shown so the interval stays the same
            p.edit().putBoolean("inMin", toMin).apply();
            hrs.setText(String.valueOf(toMin ? cur : Math.max(1, cur / 60)));
            unit.setText(toMin ? "Unit: minutes (tap for hours)" : "Unit: hours (tap for minutes)");
        });
        root.addView(label("Keep this many wallpapers (older ones are deleted)"));
        EditText keep = new EditText(this); keep.setInputType(InputType.TYPE_CLASS_NUMBER); keep.setText(String.valueOf(p.getInt("keep", 1))); root.addView(keep);
        TextView status = new TextView(this); status.setPadding(0, d, 0, d); status.setText("Last: " + p.getString("last", "never"));
        root.addView(label("Picture mode, per screen (Samsung keeps one wallpaper per screen)"));
        final String cur = Rotator.profile(this);
        for (String pf : new String[]{"u", "f"}) {
            Button mb = new Button(this); mb.setAllCaps(false);
            final String k = "mode_" + pf; final String nm = pf.equals("u") ? "Unfolded (inner)" : "Folded (cover)";
            Runnable lab = () -> mb.setText(nm + (pf.equals(cur) ? " [this screen]" : "") + ": " + (p.getString(k, "fit").equals("fit")
                ? "Fit, whole picture with blurred edges" : "Fill, crops to the screen") + ". Tap to switch");
            lab.run(); root.addView(mb);
            mb.setOnClickListener(v -> { p.edit().putString(k, p.getString(k, "fit").equals("fit") ? "fill" : "fit").apply(); lab.run(); });
        }
        TextView scr = new TextView(this); int[] z = Rotator.screen(this);
        scr.setText("This screen: " + z[0] + "x" + z[1] + ". The other screen gets the same picture the next time you open the app on it."); root.addView(scr);
        Button save = new Button(this); save.setText("Save and keep rotating");
        Button now = new Button(this); now.setText("Change wallpaper now");
        Button off = new Button(this); off.setText("Stop rotating");
        Runnable store = () -> p.edit().putString("q", q.getText().toString()).putString("url", link.getText().toString().trim())
            .putString("res2", res.getText().toString().trim().isEmpty() ? "2560x1440" : res.getText().toString().trim())
            .putInt("mins", intervalMin(p, hrs)).putInt("keep", num(keep, 1)).apply();
        Runnable resched = () -> { if (p.getBoolean("on", false)) RotateJob.schedule(this, true); };
        save.setOnClickListener(v -> { store.run(); p.edit().putBoolean("on", true).apply(); RotateJob.schedule(this, true); long mm = Math.max(15, RotateJob.minutes(this)); status.setText("Scheduled every " + (mm % 60 == 0 ? (mm / 60) + " h" : mm + " min") + " (Wi-Fi or mobile data)" + (RotateJob.minutes(this) < 15 ? " (Android minimum is 15 min)" : "") + ". Next run after " + new java.text.SimpleDateFormat("EEE HH:mm", java.util.Locale.US).format(new Date(System.currentTimeMillis() + mm * 60000L)) + " (Android may delay it)"); });
        off.setOnClickListener(v -> { p.edit().putBoolean("on", false).apply(); getSystemService(JobScheduler.class).cancelAll(); status.setText("Stopped"); });
        now.setOnClickListener(v -> { store.run(); resched.run(); status.setText("Downloading..."); final android.content.Context app = getApplicationContext(); new Thread(() -> { String r = Rotator.run(app); runOnUiThread(() -> { if (!isDestroyed()) status.setText(r); }); }).start(); });
        Button bg = new Button(this); bg.setAllCaps(false);
        Runnable bgLabel = () -> bg.setText(getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())
            ? "Background run allowed (works in Battery Saver)" : "Allow background run (needed in Battery Saver)");
        bgLabel.run();
        bg.setOnClickListener(v -> { try { startActivity(new android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + getPackageName()))); } catch (Exception e) { startActivity(new android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } });
        root.addView(save); root.addView(now); root.addView(off); root.addView(bg); root.addView(status);
        bgRefresh = bgLabel;
        setContentView(sv);
    }
    static int intervalMin(SharedPreferences p, EditText e) { long v = num(e, 12); return (int) Math.min(100000, p.getBoolean("inMin", false) ? v : v * 60); }
    static int num(EditText e, int def) { try { return Math.max(1, Integer.parseInt(e.getText().toString().trim())); } catch (Exception x) { return def; } }
}
