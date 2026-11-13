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
                String api = "https://wallhaven.cc/api/v1/search?q=" + URLEncoder.encode(q, "UTF-8")
                    + "&categories=111&purity=100&sorting=random&atleast=" + minRes;
                pick = pickRandom(new JSONObject(get(api)).getJSONArray("data"));
                if (pick == null) return "No results for: " + q + " (min " + minRes + ")";
            }
            String url = pick[0];
            File dir = new File(c.getFilesDir(), "wp"); dir.mkdirs();
            File f = new File(dir, System.currentTimeMillis() + url.substring(url.lastIndexOf('.')));
            try {
                try (InputStream in = open(url); OutputStream out = new FileOutputStream(f)) {
                    byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n);
                }
                try (InputStream in = new FileInputStream(f)) {
                    WallpaperManager.getInstance(c).setStream(in, null, true, WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
                }
            } catch (Throwable t) { f.delete(); throw t; } // never leave a half-downloaded file behind
            int removed = prune(dir, Math.max(1, p.getInt("keep", 1)));
            String s = "Set " + label + " wallpaper " + pick[1] + " (" + (f.length() / 1024) + " KB), removed " + removed + " old";
            p.edit().putString("last", s + " @ " + new Date()).apply();
            return s;
        } catch (Throwable t) {
            String s = "Failed: " + t;
            prefs(c).edit().putString("last", s + " @ " + new Date()).apply();
            return s;
        }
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
    static int prune(File dir, int keep) {
        File[] fs = dir.listFiles(); if (fs == null) return 0;
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        int n = 0; for (int i = keep; i < fs.length; i++) if (fs[i].delete()) n++;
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
