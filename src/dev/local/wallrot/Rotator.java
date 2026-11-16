package dev.local.wallrot;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
final class Rotator {
    static final String UA = "WallpaperRotator/1.0";
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("p", 0); }

    /** Download one wallpaper, apply it, delete older ones. Blocking: call off the main thread. Returns a status line. */
    static String run(Context c) {
        try {
            SharedPreferences p = prefs(c);
            String label; String[] pick;
            String link = p.getString("url", "").trim();
            String minRes = p.getString("res2", "2560x1440").trim();
            if (!link.isEmpty()) {
                pick = fromLink(link); label = "your link";
            } else {
                List<String> terms = new ArrayList<>();
                for (String q : p.getString("q", "anime,video game").split(",")) if (!q.trim().isEmpty()) terms.add(q.trim());
                if (terms.isEmpty()) terms.add("anime");
                String q = terms.get(new Random().nextInt(terms.size()));
                label = "'" + q + "'";
                pick = null; String used = "", errs = "";
                boolean cover = profile(c).equals("f"); int[] sz = screen(c);
                for (String src : Sources.enabled(c)) {
                    try { pick = Sources.pick(src, q, cover, sz, minRes); } catch (Exception e) { pick = null; errs += " " + src + ":" + e; }
                    if (pick != null) { used = src; break; }
                }
                if (pick == null) return "No results for: " + q + " (sources: " + p.getString("src", Sources.DEFAULT) + ")" + errs;
                label += " from " + used + (pick.length > 2 && pick[2].equals("tall") ? " (tall)" : "");
            }
            String url = pick[0];
            File dir = new File(c.getFilesDir(), "wp"); dir.mkdirs();
            File f = new File(dir, System.currentTimeMillis() + url.substring(url.lastIndexOf('.')));
            try {
                try (InputStream in = open(url); OutputStream out = new FileOutputStream(f)) {
                    byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n);
                }
                String prof = profile(c);
                applyFile(c, f, prof);
                p.edit().putString("lastfile", f.getPath()).putString("appliedProf", prof).apply();
            } catch (Throwable t) { f.delete(); throw t; } // never leave a half-downloaded file behind
            int removed = prune(dir, Math.max(1, p.getInt("keep", 5)), favs(c));
            String s = "Set " + label + " wallpaper " + pick[1] + " (" + (f.length() / 1024) + " KB), removed " + removed + " old";
            p.edit().putString("last", s + " @ " + new Date()).apply();
            return s;
        } catch (Throwable t) {
            String s = "Failed: " + t;
            prefs(c).edit().putString("last", s + " @ " + new Date()).apply();
            return s;
        }
    }

    /** "u" = unfolded (inner, near-square screen), "f" = folded (cover screen). Samsung keeps one wallpaper per screen. */
    static String profile(Context c) {
        android.graphics.Rect r = c.getSystemService(android.view.WindowManager.class).getMaximumWindowMetrics().getBounds();
        return (double) Math.min(r.width(), r.height()) / Math.max(r.width(), r.height()) > 0.7 ? "u" : "f";
    }
    /** Screen size (narrow x tall) of the screen that is active right now. */
    static int[] screen(Context c) {
        android.graphics.Rect r = c.getSystemService(android.view.WindowManager.class).getMaximumWindowMetrics().getBounds();
        return new int[]{Math.min(r.width(), r.height()), Math.max(r.width(), r.height())};
    }
    static String mode(Context c, String prof) { return prefs(c).getString("mode_" + prof, "fit"); }

    /** Apply a downloaded picture to the screen that is active now, using that screen's own mode. */
    static void applyFile(Context c, File f, String prof) throws IOException {
        int[] sz = screen(c);
        File fitted = mode(c, prof).equals("fit") ? fit(c, f, sz[0], sz[1]) : null;
        try (InputStream in = new FileInputStream(fitted != null ? fitted : f)) {
            android.graphics.Rect hint = fitted != null ? new android.graphics.Rect(0, 0, sz[0], sz[1]) : null;
            WallpaperManager.getInstance(c).setStream(in, hint, true, WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
        } finally { if (fitted != null) fitted.delete(); }
        saveThumb(c, f, prof);
    }

    /** Small preview of what the given screen ("u" or "f") shows now, for the Now tab. */
    static void saveThumb(Context c, File f, String prof) {
        try {
            android.graphics.Bitmap b = thumb(f, 420);
            if (b == null) return;
            try (OutputStream os = new FileOutputStream(new File(c.getFilesDir(), "thumb_" + prof + ".jpg"))) { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, os); }
            b.recycle();
        } catch (Throwable ignored) { }
    }
    static android.graphics.Bitmap thumb(File f, int maxPx) {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true; android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
        if (o.outWidth <= 0) return null;
        o.inJustDecodeBounds = false; o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= maxPx) o.inSampleSize *= 2;
        return android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
    }
    static Set<String> favs(Context c) { return new HashSet<>(prefs(c).getStringSet("fav", new HashSet<>())); }
    static void toggleFav(Context c, String name) {
        Set<String> s = favs(c); if (!s.remove(name)) s.add(name);
        prefs(c).edit().putStringSet("fav", s).apply();
    }
    /** Pictures kept on disk, newest first. */
    static List<File> history(Context c) {
        File[] fs = new File(c.getFilesDir(), "wp").listFiles(); if (fs == null) return new ArrayList<>();
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return new ArrayList<>(Arrays.asList(fs));
    }

    /** If the other screen has not got the latest picture yet, apply it now (called when the app opens on that screen). */
    static boolean applyPending(Context c) {
        try {
            SharedPreferences p = prefs(c);
            String last = p.getString("lastfile", ""), done = p.getString("appliedProf", "");
            String now = profile(c);
            if (last.isEmpty() || done.isEmpty() || done.equals(now) || p.getString("doneFor", "").contains(now + last)) return false;
            File f = new File(last); if (!f.exists()) return false;
            applyFile(c, f, now);
            p.edit().putString("doneFor", p.getString("doneFor", "") + now + last).apply();
            return true;
        } catch (Throwable t) { return false; }
    }

    /**
     * "Fit" mode: show the WHOLE picture on a canvas that has exactly the screen's aspect ratio.
     * The empty space is filled with a blurred, darkened copy of the same picture. Returns null when the
     * picture already matches the screen (within 3%), so it can be used as is.
     */
    static File fit(Context c, File src, int tw, int th) throws IOException {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true; android.graphics.BitmapFactory.decodeFile(src.getPath(), o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        double ia = (double) o.outWidth / o.outHeight, ta = (double) tw / th;
        if (Math.abs(ia / ta - 1) < 0.03) return null;
        o.inJustDecodeBounds = false; o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 4096) o.inSampleSize *= 2;
        android.graphics.Bitmap img = android.graphics.BitmapFactory.decodeFile(src.getPath(), o);
        if (img == null) return null;
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(tw, th, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(out);
        android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        // background: the picture scaled to cover the canvas (cropped), blurred by shrinking then enlarging
        double cover = Math.max((double) tw / img.getWidth(), (double) th / img.getHeight());
        int bw = (int) Math.ceil(img.getWidth() * cover), bh = (int) Math.ceil(img.getHeight() * cover);
        android.graphics.Bitmap tiny = android.graphics.Bitmap.createScaledBitmap(img, Math.max(1, bw / 40), Math.max(1, bh / 40), true);
        cv.drawBitmap(tiny, null, new android.graphics.Rect((tw - bw) / 2, (th - bh) / 2, (tw - bw) / 2 + bw, (th - bh) / 2 + bh), pt);
        tiny.recycle();
        cv.drawColor(0x66000000);
        // foreground: the whole picture, scaled to fit
        double fitS = Math.min((double) tw / img.getWidth(), (double) th / img.getHeight());
        int fw = (int) Math.round(img.getWidth() * fitS), fh = (int) Math.round(img.getHeight() * fitS);
        int l = (tw - fw) / 2, t = (th - fh) / 2;
        cv.drawBitmap(img, null, new android.graphics.Rect(l, t, l + fw, t + fh), pt);
        img.recycle();
        File dst = new File(src.getParentFile(), "fit.jpg");
        try (OutputStream os = new FileOutputStream(dst)) { out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, os); }
        out.recycle();
        return dst;
    }

    /** Random pick, skipping oversized files: more than ~25 megapixels, a side over 8000 px, or a file over 15 MB. */
    static String[] pickRandom(JSONArray data) throws Exception {
        List<JSONObject> ok = new ArrayList<>(), all = new ArrayList<>();
        for (int i = 0; i < data.length(); i++) {
            JSONObject o = data.getJSONObject(i); all.add(o);
            long w = o.optLong("dimension_x", 0), h = o.optLong("dimension_y", 0);
            if (w * h <= 25_000_000L && w <= 8000 && h <= 8000 && o.optLong("file_size", 0) <= 15L * 1024 * 1024) ok.add(o);
        }
        List<JSONObject> from = ok.isEmpty() ? all : ok;
        if (from.isEmpty()) return null;
        JSONObject o = from.get(new Random().nextInt(from.size()));
        return new String[]{o.getString("path"), o.optString("resolution", "?")};
    }

    /** A wallhaven.cc web link: /w/<id> is that wallpaper; a search page picks a random result. Always safe-for-work. */
    static String[] fromLink(String link) throws Exception {
        java.net.URI u = new java.net.URI(link);
        String host = u.getHost() == null ? "" : u.getHost();
        if (!host.equals("wallhaven.cc") && !host.endsWith(".wallhaven.cc")) throw new IOException("Only wallhaven.cc links are supported");
        String path = u.getPath() == null ? "" : u.getPath();
        if (path.startsWith("/w/")) {
            String id = path.substring(3).replaceAll("[^A-Za-z0-9]", "");
            JSONObject o = new JSONObject(get("https://wallhaven.cc/api/v1/w/" + id)).getJSONObject("data");
            return new String[]{o.getString("path"), o.optString("resolution", "?")};
        }
        StringBuilder b = new StringBuilder();
        boolean sorting = false;
        String qs = u.getRawQuery() == null ? "" : u.getRawQuery();
        for (String kv : qs.split("&")) {
            if (kv.isEmpty()) continue;
            String k = kv.split("=")[0];
            if (k.equals("purity") || k.equals("apikey") || k.equals("page")) continue;
            if (k.equals("sorting")) sorting = true;
            b.append(kv).append('&');
        }
        if (!sorting) b.append("sorting=random&");
        String[] r = pickRandom(new JSONObject(get("https://wallhaven.cc/api/v1/search?" + b + "purity=100")).getJSONArray("data"));
        if (r == null) throw new IOException("No results for that link");
        return r;
    }

    /** Keep the newest `keep` files, delete the rest. */
    static int prune(File dir, int keep, Set<String> fav) {
        File[] fs = dir.listFiles(); if (fs == null) return 0;
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        int n = 0; for (int i = keep; i < fs.length; i++) if (!fav.contains(fs[i].getName()) && fs[i].delete()) n++;
        return n;
    }
    static InputStream open(String u) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setRequestProperty("User-Agent", UA); h.setConnectTimeout(15000); h.setReadTimeout(30000);
        if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
        return h.getInputStream();
    }
    static String get(String u) throws IOException {
        try (InputStream in = open(u); ByteArrayOutputStream o = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n);
            return o.toString("UTF-8");
        }
    }
}
