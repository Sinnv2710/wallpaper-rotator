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
        root.addView(label("Change every (hours, Wi-Fi only)"));
        EditText hrs = new EditText(this); hrs.setInputType(InputType.TYPE_CLASS_NUMBER); hrs.setText(String.valueOf(p.getInt("hours", 12))); root.addView(hrs);
        root.addView(label("Keep this many wallpapers (older ones are deleted)"));
        EditText keep = new EditText(this); keep.setInputType(InputType.TYPE_CLASS_NUMBER); keep.setText(String.valueOf(p.getInt("keep", 1))); root.addView(keep);
        TextView status = new TextView(this); status.setPadding(0, d, 0, d); status.setText("Last: " + p.getString("last", "never"));
        Button save = new Button(this); save.setText("Save and keep rotating");
        Button now = new Button(this); now.setText("Change wallpaper now");
        Button off = new Button(this); off.setText("Stop rotating");
        Runnable store = () -> p.edit().putString("q", q.getText().toString()).putString("url", link.getText().toString().trim())
            .putString("res2", res.getText().toString().trim().isEmpty() ? "2560x1440" : res.getText().toString().trim())
            .putInt("hours", num(hrs, 12)).putInt("keep", num(keep, 1)).apply();
        save.setOnClickListener(v -> { store.run(); p.edit().putBoolean("on", true).apply(); RotateJob.schedule(this, true); status.setText("Scheduled every " + num(hrs, 12) + " h on Wi-Fi"); });
        off.setOnClickListener(v -> { p.edit().putBoolean("on", false).apply(); getSystemService(JobScheduler.class).cancelAll(); status.setText("Stopped"); });
        now.setOnClickListener(v -> { store.run(); status.setText("Downloading..."); new Thread(() -> { String r = Rotator.run(this); runOnUiThread(() -> status.setText(r)); }).start(); });
        root.addView(save); root.addView(now); root.addView(off); root.addView(status);
        setContentView(sv);
    }
    static int num(EditText e, int def) { try { return Math.max(1, Integer.parseInt(e.getText().toString().trim())); } catch (Exception x) { return def; } }
}
