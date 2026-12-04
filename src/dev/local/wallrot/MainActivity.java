package dev.local.wallrot;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.job.JobScheduler;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import java.io.File;
import java.util.*;

/** "Shuffle Deck" UI: four tabs (Now, Mix, Auto, History), dark theme, built in code (no XML, no libraries). */
public class MainActivity extends Activity {
    static final int BG = 0xFF0E0F14, CARD = 0xFF171923, LINE = 0xFF262A38, TX = 0xFFE9EBF3, MUT = 0xFF8D93A8, AC = 0xFF8B7BFF, AC2 = 0xFFFF7AB8, OK = 0xFF4FE3A1;
    static final String[] SUGGEST = {"steam", "cyberpunk 2077", "elden ring", "counter strike", "dota 2", "baldurs gate 3", "hollow knight",
        "the witcher 3", "god of war", "dark souls", "berserk", "vinland saga", "vagabond", "chainsaw man", "jujutsu kaisen", "one piece",
        "japan", "ukiyo-e", "samurai", "mount fuji", "kyoto", "torii", "cherry blossom", "neon", "dark", "minimalist"};
    static final String[][] MOODS = {
        {"Steam games", "steam, cyberpunk 2077, elden ring, the witcher 3, god of war, dark souls, hollow knight", "#66c0f4", "#1b2838"},
        {"Manga action", "berserk, vinland saga, vagabond, chainsaw man, jujutsu kaisen, attack on titan, one piece", "#ff6b6b", "#3a0ca3"},
        {"Japanese style", "japan, ukiyo-e, samurai, mount fuji, kyoto, torii, cherry blossom", "#e63946", "#1d3557"},
        {"Cool", "neon, cyberpunk, dark, minimalist, abstract", "#2de2e6", "#133b8a"},
        {"Quiet nature", "nature, forest, mountain", "#74c69d", "#1b4332"},
        {"Cosmos", "space, galaxy, planets", "#4cc9f0", "#7209b7"}};

    SharedPreferences p;
    FrameLayout body;
    TextView[] navs = new TextView[4];
    TextView status;
    int tab = 0;
    Runnable bgRefresh;
    LinearLayout navBar;
    boolean fullUi = false; // cover screen shows the compact view unless the user asks for all tabs

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    static List<String> terms(String s) { List<String> l = new ArrayList<>(); for (String x : s.split(",")) if (!x.trim().isEmpty()) l.add(x.trim()); return l; }

    GradientDrawable shape(int color, int radiusDp) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radiusDp)); return g; }
    GradientDrawable grad(String a, String b) { GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Color.parseColor(a), Color.parseColor(b)}); g.setCornerRadius(dp(14)); return g; }
    TextView text(String t, int sp, int color) { TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(color); return v; }
    LinearLayout card(String title) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(14), dp(12), dp(14), dp(12));
        c.setBackground(shape(CARD, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(6), 0, dp(6)); c.setLayoutParams(lp);
        if (title != null) { TextView h = text(title.toUpperCase(Locale.US), 11, MUT); h.setLetterSpacing(0.08f); h.setPadding(0, 0, 0, dp(8)); c.addView(h); }
        return c;
    }
    Button button(String t, boolean primary) {
        Button b = new Button(this); b.setAllCaps(false); b.setText(t); b.setTextColor(Color.WHITE); b.setTypeface(null, primary ? Typeface.BOLD : Typeface.NORMAL);
        b.setBackground(primary ? grad("#8b7bff", "#ff7ab8") : shape(0xFF1F2230, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1f); lp.setMargins(dp(3), dp(4), dp(3), dp(4)); b.setLayoutParams(lp);
        return b;
    }
    TextView chip(String t, boolean on) {
        TextView c = text(t, 12, Color.WHITE); c.setPadding(dp(11), dp(6), dp(11), dp(6)); c.setBackground(shape(on ? AC : 0xFF1F2230, 20)); return c;
    }
    Switch toggle(String label, String key, boolean def, boolean invert, LinearLayout parent, Runnable after) {
        Switch s = new Switch(this); s.setText(label); s.setTextColor(TX); s.setTextSize(14); s.setPadding(0, dp(8), 0, dp(8));
        s.setChecked(invert ? !p.getBoolean(key, def) : p.getBoolean(key, def));
        s.setOnCheckedChangeListener((v, on) -> { p.edit().putBoolean(key, invert ? !on : on).apply(); if (after != null) after.run(); });
        parent.addView(s); return s;
    }
    EditText field(String hint, String val, boolean number) {
        EditText e = new EditText(this); e.setHint(hint); e.setText(val); e.setTextColor(TX); e.setHintTextColor(MUT); e.setSingleLine(true);
        if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER);
        return e;
    }
    ImageView preview(File f, int wDp, int hDp) {
        ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(wDp), dp(hDp)));
        android.graphics.Bitmap b = f != null && f.exists() ? Rotator.thumb(f, 420) : null;
        if (b != null) iv.setImageBitmap(b); else iv.setBackground(grad("#1b1f4a", "#5b4bff"));
        iv.setClipToOutline(true); iv.setBackground(iv.getBackground() == null ? shape(CARD, 12) : iv.getBackground());
        return iv;
    }
    void rescheduleIfOn() { if (p.getBoolean("on", false)) RotateJob.schedule(this, true); }

    @Override protected void onResume() { super.onResume(); new Thread(() -> Rotator.applyPending(getApplicationContext())).start(); if (bgRefresh != null) bgRefresh.run(); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getActionBar() != null) getActionBar().hide();
        p = Rotator.prefs(this);
        if (p.getBoolean("on", false)) RotateJob.schedule(this, false); // self-heal after a force stop
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(BG);
        body = new FrameLayout(this); root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout nav = new LinearLayout(this); navBar = nav; nav.setBackgroundColor(0xFF11131A); nav.setPadding(0, dp(6), 0, dp(6));
        String[] names = {"Now", "Mix", "Auto", "History"};
        for (int i = 0; i < 4; i++) {
            final int idx = i; TextView t = text(names[i], 13, MUT); t.setGravity(Gravity.CENTER); t.setPadding(0, dp(12), 0, dp(12));
            t.setOnClickListener(v -> show(idx)); nav.addView(t, new LinearLayout.LayoutParams(0, -2, 1f)); navs[i] = t;
        }
        root.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets s = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(s.left, s.top, s.right, s.bottom); return WindowInsets.CONSUMED;
        });
        setContentView(root);
        show(0);
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration c) { super.onConfigurationChanged(c); fullUi = false; show(tab); }

    void show(int i) {
        tab = i; bgRefresh = null; body.removeAllViews();
        boolean compact = Rotator.profile(this).equals("f") && !fullUi;
        navBar.setVisibility(compact ? View.GONE : View.VISIBLE);
        if (compact) { buildCover(); return; }
        for (int k = 0; k < 4; k++) { navs[k].setTextColor(k == i ? AC2 : MUT); navs[k].setTypeface(null, k == i ? Typeface.BOLD : Typeface.NORMAL); }
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setPadding(dp(16), dp(12), dp(16), dp(24));
        String[][] heads = {{"Now", "Both screens at a glance"}, {"Mix", "Pick a mood, not keywords"}, {"Auto", "When and how it changes"}, {"History", "Tap a picture for options"}};
        TextView h = text(heads[i][0], 24, TX); h.setTypeface(null, Typeface.BOLD); col.addView(h);
        TextView sub = text(heads[i][1], 12, MUT); sub.setPadding(0, 0, 0, dp(8)); col.addView(sub);
        status = text("", 12, OK); status.setPadding(0, dp(8), 0, 0);
        if (i == 0) buildNow(col); else if (i == 1) buildMix(col); else if (i == 2) buildAuto(col); else buildHistory(col);
        ScrollView sv = new ScrollView(this); sv.addView(col); body.addView(sv);
    }

    // ---------- Now ----------
    void buildNow(LinearLayout col) {
        LinearLayout live = card("Live on your Fold");
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER); row.setOrientation(LinearLayout.HORIZONTAL);
        for (String pf : new String[]{"u", "f"}) {
            LinearLayout one = new LinearLayout(this); one.setOrientation(LinearLayout.VERTICAL); one.setGravity(Gravity.CENTER_HORIZONTAL); one.setPadding(dp(6), 0, dp(6), 0);
            one.addView(preview(new File(getFilesDir(), "thumb_" + pf + ".jpg"), pf.equals("u") ? 150 : 74, 165));
            one.addView(text(pf.equals("u") ? "Inner" : "Cover", 11, MUT)); row.addView(one);
        }
        live.addView(row);
        live.addView(text("The other screen updates the next time the app opens on it.", 11, MUT));
        col.addView(live);
        buildDeck(col);
        LinearLayout btns = new LinearLayout(this);
        Button shuffle = button("Shuffle now", true);
        Button pin = button(p.getBoolean("pinned", false) ? "Unpin" : "Pin this", false);
        btns.addView(shuffle); btns.addView(pin); col.addView(btns);
        shuffle.setOnClickListener(v -> { status.setText("Downloading..."); final android.content.Context app = getApplicationContext();
            new Thread(() -> { String r = Rotator.run(app); runOnUiThread(() -> { if (!isDestroyed()) { status.setText(r); if (tab == 0) { int y = body.getChildAt(0).getScrollY(); show(0); status.setText(r); } } }); }).start(); });
        pin.setOnClickListener(v -> { boolean on = !p.getBoolean("pinned", false); p.edit().putBoolean("pinned", on).apply(); pin.setText(on ? "Unpin" : "Pin this"); status.setText(on ? "Pinned: scheduled changes are paused" : "Unpinned: rotating again"); });
        LinearLayout stats = new LinearLayout(this);
        long m = RotateJob.minutes(this);
        for (String[] s : new String[][]{{m % 60 == 0 ? (m / 60) + " h" : m + " min", "every"}, {p.getBoolean("wifiOnly", false) ? "Wi-Fi" : "Wi-Fi + data", "network"}, {"" + Rotator.history(this).size(), "stored"}}) {
            LinearLayout c = card(null); c.addView(text(s[0], 15, TX)); c.addView(text(s[1], 11, MUT));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f); lp.setMargins(dp(3), dp(6), dp(3), dp(6)); c.setLayoutParams(lp); stats.addView(c);
        }
        col.addView(stats);
        col.addView(status); status.setText("Last: " + p.getString("last", "never"));
    }

    // ---------- Deck (Now) ----------
    float downX; boolean touching; volatile boolean refilling;
    void buildDeck(LinearLayout col) {
        List<File> q = Rotator.queue(this);
        LinearLayout dc = card("Up next: swipe right to use, left to skip");
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER); row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            ImageView iv = preview(i < q.size() ? q.get(i) : null, i == 0 ? 112 : 92, i == 0 ? 168 : 138);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) iv.getLayoutParams(); lp.setMargins(dp(5), 0, dp(5), 0);
            iv.setAlpha(i == 0 ? 1f : 0.7f); row.addView(iv);
        }
        dc.addView(row);
        if (q.isEmpty()) dc.addView(text("Filling the deck...", 11, MUT));
        row.setOnTouchListener((v, ev) -> {
            if (Rotator.queue(this).isEmpty()) return true;
            View front = ((LinearLayout) v).getChildAt(0);
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    touching = true; downX = ev.getX(); v.getParent().requestDisallowInterceptTouchEvent(true); return true; // the ScrollView must not steal a sideways drag
                case android.view.MotionEvent.ACTION_MOVE: {
                    float dx = ev.getX() - downX; front.setTranslationX(dx); front.setRotation(dx / dp(20)); front.setAlpha(1f - Math.min(0.5f, Math.abs(dx) / dp(400)));
                    return true; }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL: {
                    touching = false;
                    float dx = ev.getX() - downX; boolean go = ev.getActionMasked() == android.view.MotionEvent.ACTION_UP && Math.abs(dx) > dp(50);
                    if (!go) { front.animate().translationX(0).rotation(0).alpha(1f).setDuration(150).start(); return true; }
                    final boolean right = dx > 0;
                    front.animate().translationX(right ? dp(500) : -dp(500)).alpha(0f).setDuration(150).withEndAction(() -> { if (right) useNext(); else skipNext(); }).start();
                    return true; }
            }
            return true;
        });
        LinearLayout bt = new LinearLayout(this);
        Button skip = button("Skip", false), use = button("Use this", false);
        bt.addView(skip); bt.addView(use); dc.addView(bt);
        skip.setOnClickListener(v -> skipNext()); use.setOnClickListener(v -> useNext());
        col.addView(dc);
        if (q.size() < 3) refillDeck();
    }
    /** Top the deck up in the background; redraw only when something arrived and no finger is on the deck. */
    void refillDeck() {
        if (refilling) return; refilling = true;
        final int before = Rotator.queue(this).size(); final android.content.Context app = getApplicationContext();
        new Thread(() -> { Rotator.refillQueue(app); refilling = false;
            if (Rotator.queue(app).size() > before) runOnUiThread(() -> { if (tab == 0 && !isDestroyed() && !touching) show(0); }); }).start();
    }
    void useNext() {
        final android.content.Context app = getApplicationContext();
        if (status != null) status.setText("Setting...");
        new Thread(() -> { String r = Rotator.run(app); runOnUiThread(() -> { if (!isDestroyed()) { show(tab); if (status != null) status.setText(r); } }); }).start();
    }
    void skipNext() {
        Rotator.skipNext(getApplicationContext());
        show(tab);
        refillDeck();
    }

    // ---------- Cover screen: one big preview, three buttons ----------
    void buildCover() {
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setPadding(dp(12), dp(10), dp(12), dp(10));
        File cur = new File(getFilesDir(), "thumb_f.jpg");
        ImageView big = preview(cur, 100, 100); big.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        col.addView(big);
        TextView st = text(p.getString("last", ""), 10, MUT); st.setMaxLines(2); st.setPadding(0, dp(4), 0, dp(2)); col.addView(st);
        Button shuffle = button("Shuffle", true); ((LinearLayout.LayoutParams) shuffle.getLayoutParams()).width = -1; ((LinearLayout.LayoutParams) shuffle.getLayoutParams()).weight = 0; col.addView(shuffle);
        LinearLayout row = new LinearLayout(this); Button keep = button("Keep", false), skip = button("Skip", false); row.addView(keep); row.addView(skip); col.addView(row);
        Button more = button("All settings", false); ((LinearLayout.LayoutParams) more.getLayoutParams()).width = -1; ((LinearLayout.LayoutParams) more.getLayoutParams()).weight = 0; more.setTextSize(12); col.addView(more);
        shuffle.setOnClickListener(v -> { st.setText("Setting..."); useNext(); });
        skip.setOnClickListener(v -> { st.setText("Setting..."); final String old = p.getString("lastfile", ""); final android.content.Context app = getApplicationContext();
            new Thread(() -> { String r = Rotator.run(app); File of = new File(old);
                if (!old.isEmpty() && !Rotator.favs(app).contains(of.getName()) && !of.getPath().equals(p.getString("lastfile", ""))) of.delete();
                runOnUiThread(() -> { if (!isDestroyed()) show(tab); }); }).start(); });
        keep.setOnClickListener(v -> { String lf = p.getString("lastfile", ""); if (lf.isEmpty()) return;
            String n = new File(lf).getName(); if (!Rotator.favs(this).contains(n)) Rotator.toggleFav(this, n); keep.setText("Kept ★"); });
        more.setOnClickListener(v -> { fullUi = true; show(tab); });
        body.addView(col, new FrameLayout.LayoutParams(-1, -1));
    }

    // ---------- Mix ----------
    void buildMix(LinearLayout col) {
        EditText q = field("topics, comma separated", p.getString("q_draft", p.getString("q", Rotator.DEFAULT_TOPICS)), false);
        GridLayout moods = new GridLayout(this); moods.setColumnCount(3);
        for (String[] mo : MOODS) {
            TextView t = text(mo[0], 12, Color.WHITE); t.setTypeface(null, Typeface.BOLD); t.setGravity(Gravity.CENTER); t.setBackground(grad(mo[2], mo[3]));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0; lp.height = dp(64); lp.setMargins(dp(3), dp(3), dp(3), dp(3)); t.setLayoutParams(lp);
            t.setOnClickListener(v -> { q.setText(mo[1]); p.edit().putString("url", "").apply(); status.setText("Preview ready: " + mo[0] + ". Tap Save topics to use it."); });
            moods.addView(t);
        }
        col.addView(moods);
        LinearLayout tc = card("Fine tune topics");
        Button saveTopics = button("Save topics", true); ((LinearLayout.LayoutParams) saveTopics.getLayoutParams()).width = -1; ((LinearLayout.LayoutParams) saveTopics.getLayoutParams()).weight = 0;
        saveTopics.setOnClickListener(v -> { p.edit().putString("q", q.getText().toString()).remove("q_draft").apply(); Rotator.clearQueue(getApplicationContext()); status.setText("Topics saved. Shuffle now uses this selection."); });
        tc.addView(saveTopics);
        q.setMaxLines(3); q.setVerticalScrollBarEnabled(true); q.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        Button choose = button("Choose topics (checklist)", false); ((LinearLayout.LayoutParams) choose.getLayoutParams()).width = -1; ((LinearLayout.LayoutParams) choose.getLayoutParams()).weight = 0;
        choose.setOnClickListener(v -> {
            ArrayList<String> choices = new ArrayList<>(); for (String s : SUGGEST) if (!choices.contains(s)) choices.add(s);
            for (String s : terms(q.getText().toString())) if (!choices.contains(s)) choices.add(s);
            boolean[] checked = new boolean[choices.size()]; List<String> selected = terms(q.getText().toString());
            for (int i = 0; i < choices.size(); i++) for (String s : selected) if (choices.get(i).equalsIgnoreCase(s)) checked[i] = true;
            new AlertDialog.Builder(this).setTitle("Fine tune topics").setMultiChoiceItems(choices.toArray(new String[0]), checked, (d, which, on) -> checked[which] = on)
                .setNeutralButton("Add new", (d, w) -> { EditText add = field("new topic", "", false); new AlertDialog.Builder(this).setTitle("Add topic").setView(add).setPositiveButton("Add", (x, y) -> { String n = add.getText().toString().trim(); if (!n.isEmpty()) { List<String> l = terms(q.getText().toString()); l.add(n); q.setText(android.text.TextUtils.join(", ", l)); } }).setNegativeButton("Cancel", null).show(); })
                .setPositiveButton("Apply", (d, w) -> { ArrayList<String> l = new ArrayList<>(); for (int i = 0; i < choices.size(); i++) if (checked[i]) l.add(choices.get(i)); q.setText(android.text.TextUtils.join(", ", l)); }).setNegativeButton("Cancel", null).show();
        });
        tc.addView(choose);
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) { } public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            public void afterTextChanged(android.text.Editable s) { p.edit().putString("q_draft", s.toString()).apply(); }
        });
        tc.addView(q);
        GridLayout grid = new GridLayout(this); grid.setColumnCount(3);
        for (String s : SUGGEST) {
            TextView ch = chip(s, false);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(); lp.setMargins(dp(3), dp(3), dp(3), dp(3)); ch.setLayoutParams(lp);
            ch.setOnClickListener(v -> {
                List<String> l = terms(q.getText().toString()); boolean had = false;
                for (Iterator<String> it = l.iterator(); it.hasNext();) if (it.next().equalsIgnoreCase(s)) { it.remove(); had = true; }
                if (!had) l.add(s);
                q.setText(android.text.TextUtils.join(", ", l));
            });
            grid.addView(ch);
        }
        tc.addView(grid); col.addView(tc);
        LinearLayout sc = card("Sources (a random enabled one is used each time)");
        for (int si = 0; si < Sources.ALL.length; si++) {
            final String id = Sources.ALL[si], nm = Sources.NAMES[si];
            Switch s = new Switch(this); s.setText(nm); s.setTextColor(TX); s.setPadding(0, dp(8), 0, dp(8));
            s.setChecked(Arrays.asList(p.getString("src", Sources.DEFAULT).split(",")).contains(id));
            s.setOnCheckedChangeListener((v, on) -> {
                List<String> l = new ArrayList<>(terms(p.getString("src", Sources.DEFAULT)));
                l.remove(id); if (on) l.add(id); if (l.isEmpty()) { l.add("wallhaven"); }
                p.edit().putString("src", android.text.TextUtils.join(",", l)).apply(); Rotator.clearQueue(getApplicationContext());
            });
            sc.addView(s);
        }
        col.addView(sc);
        LinearLayout lc = card("Or a wallhaven.cc link (overrides topics, leave empty to use topics)");
        EditText link = field("https://wallhaven.cc/search?q=...", p.getString("url_draft", p.getString("url", "")), false);
        link.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) { } public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            public void afterTextChanged(android.text.Editable s) { p.edit().putString("url_draft", s.toString().trim()).apply(); }
        });
        Button saveLink = button("Save link", true); ((LinearLayout.LayoutParams) saveLink.getLayoutParams()).width = -1; saveLink.getLayoutParams().height = -2;
        saveLink.setOnClickListener(v -> { p.edit().putString("url", link.getText().toString().trim()).remove("url_draft").apply(); Rotator.clearQueue(getApplicationContext()); status.setText("Link saved."); });
        lc.addView(link); lc.addView(saveLink);
        lc.addView(text("Minimum resolution for topics (2560x1440 = 2K, 3840x2160 = 4K)", 11, MUT));
        EditText res = field("2560x1440", p.getString("res2", "2560x1440"), false);
        res.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) { } public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            public void afterTextChanged(android.text.Editable s) { p.edit().putString("res2", s.toString().trim().isEmpty() ? "2560x1440" : s.toString().trim()).apply(); }
        });
        lc.addView(res); col.addView(lc);
        col.addView(status);
    }

    // ---------- Auto ----------
    void buildAuto(LinearLayout col) {
        LinearLayout ic = card("Change every");
        boolean inMin = p.getBoolean("inMin", false); long m0 = RotateJob.minutes(this);
        EditText hrs = field("12", String.valueOf(inMin ? m0 : Math.max(1, m0 / 60)), true);
        Button unit = button(inMin ? "Unit: minutes (tap for hours)" : "Unit: hours (tap for minutes)", false);
        ((LinearLayout.LayoutParams) unit.getLayoutParams()).width = -1;
        ic.addView(hrs); ic.addView(unit);
        unit.setOnClickListener(v -> {
            boolean toMin = !p.getBoolean("inMin", false); long cur = RotateJob.minutes(this);
            p.edit().putBoolean("inMin", toMin).apply();
            hrs.setText(String.valueOf(toMin ? cur : Math.max(1, cur / 60)));
            unit.setText(toMin ? "Unit: minutes (tap for hours)" : "Unit: hours (tap for minutes)");
        });
        col.addView(ic);
        LinearLayout rc = card("Rules");
        toggle("Use mobile data", "wifiOnly", false, true, rc, this::rescheduleIfOn);
        toggle("Only when charging", "charging", false, false, rc, this::rescheduleIfOn);
        toggle("Change when I fold or unfold (keeps a small notification)", "foldTrigger", false, false, rc, () -> {
            if (p.getBoolean("foldTrigger", false) && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
            FoldWatcher.sync(this);
        });
        toggle("A new picture for each screen", "perScreen", true, false, rc, null);
        col.addView(rc);
        LinearLayout sc = card("How the picture fits each screen");
        for (String pf : new String[]{"f", "u"}) {
            final String k = "mode_" + pf; final String nm = pf.equals("u") ? "Inner screen" : "Cover screen";
            Button mb = button("", false); ((LinearLayout.LayoutParams) mb.getLayoutParams()).width = -1; ((LinearLayout.LayoutParams) mb.getLayoutParams()).weight = 0;
            Runnable lab = () -> mb.setText(nm + ": " + (p.getString(k, k.equals("mode_f") ? "fill" : "fit").equals("fit") ? "Fit, whole picture with blurred edges" : "Fill, crops to the screen") + " (tap to switch)");
            lab.run(); mb.getLayoutParams().height = -2; mb.setMinHeight(dp(52)); mb.setPadding(dp(10), dp(8), dp(10), dp(8)); sc.addView(mb);
            mb.setOnClickListener(v -> { p.edit().putString(k, p.getString(k, k.equals("mode_f") ? "fill" : "fit").equals("fit") ? "fill" : "fit").apply(); lab.run(); });
        }
        sc.addView(text("The cover screen asks for tall pictures first and now defaults to Fill, so no blurred bars there.", 11, MUT));
        col.addView(sc);
        LinearLayout kc = card("Keep this many pictures (starred ones stay forever)");
        EditText keep = field("5", String.valueOf(p.getInt("keep", 5)), true); kc.addView(keep); col.addView(kc);
        LinearLayout btns = new LinearLayout(this);
        Button save = button("Save and keep rotating", true), off = button("Stop rotating", false);
        btns.addView(save); btns.addView(off); col.addView(btns);
        save.setOnClickListener(v -> {
            long val = 12; try { val = Math.max(1, Long.parseLong(hrs.getText().toString().trim())); } catch (Exception ignored) { }
            int mins = (int) Math.min(100000, p.getBoolean("inMin", false) ? val : val * 60);
            int kp = 5; try { kp = Math.max(1, Integer.parseInt(keep.getText().toString().trim())); } catch (Exception ignored) { }
            p.edit().putInt("mins", mins).putInt("keep", kp).putBoolean("on", true).apply(); RotateJob.schedule(this, true);
            long mm = Math.max(15, RotateJob.minutes(this));
            status.setText("Scheduled every " + (mm % 60 == 0 ? (mm / 60) + " h" : mm + " min") + (p.getBoolean("wifiOnly", false) ? " on Wi-Fi" : " (Wi-Fi or mobile data)") + (mins < 15 ? " (Android minimum is 15 min)" : "")
                + ". Next run after " + new java.text.SimpleDateFormat("EEE HH:mm", Locale.US).format(new Date(System.currentTimeMillis() + mm * 60000L)) + " (Android may delay it)");
        });
        off.setOnClickListener(v -> { p.edit().putBoolean("on", false).apply(); getSystemService(JobScheduler.class).cancelAll(); status.setText("Stopped"); });
        Button bg = button("", false); ((LinearLayout.LayoutParams) bg.getLayoutParams()).width = -1; ((LinearLayout.LayoutParams) bg.getLayoutParams()).weight = 0;
        Runnable bgLabel = () -> bg.setText(getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())
            ? "Background run allowed (works in Battery Saver)" : "Allow background run (needed in Battery Saver)");
        bgLabel.run();
        bg.setOnClickListener(v -> { try { startActivity(new android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + getPackageName()))); } catch (Exception e) { startActivity(new android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } });
        col.addView(bg); bgRefresh = bgLabel; col.addView(status);
    }

    // ---------- History ----------
    void buildHistory(LinearLayout col) {
        List<File> files = Rotator.history(this); Set<String> fav = Rotator.favs(this);
        if (files.isEmpty()) { col.addView(text("Nothing yet. Tap Shuffle now on the Now tab.", 13, MUT)); return; }
        GridLayout grid = new GridLayout(this); grid.setColumnCount(3);
        int cell = (getResources().getDisplayMetrics().widthPixels - dp(32) - dp(24)) / 3;
        for (File f : files) {
            FrameLayout fl = new FrameLayout(this);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(); lp.width = cell; lp.height = cell * 16 / 9; lp.setMargins(dp(4), dp(4), dp(4), dp(4)); fl.setLayoutParams(lp);
            ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            android.graphics.Bitmap bm = Rotator.thumb(f, 360); if (bm != null) iv.setImageBitmap(bm);
            iv.setBackground(shape(CARD, 10)); iv.setClipToOutline(true); fl.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            if (fav.contains(f.getName())) { TextView st = text("★", 16, 0xFFFFD56B); st.setPadding(dp(4), dp(2), dp(4), dp(2)); fl.addView(st, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END)); }
            fl.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("This picture")
                .setItems(new String[]{"Set on this screen", fav.contains(f.getName()) ? "Remove star" : "Star (keep forever)", "Delete"}, (d, which) -> {
                    if (which == 0) { final android.content.Context app = getApplicationContext(); new Thread(() -> { try { Rotator.applyFile(app, f, Rotator.profile(app)); } catch (Throwable t) { } runOnUiThread(() -> Toast.makeText(this, "Set", Toast.LENGTH_SHORT).show()); }).start(); }
                    else if (which == 1) { Rotator.toggleFav(this, f.getName()); show(3); }
                    else { Set<String> s = Rotator.favs(this); s.remove(f.getName()); p.edit().putStringSet("fav", s).apply(); f.delete(); show(3); }
                }).show());
            grid.addView(fl);
        }
        col.addView(grid);
    }
}
