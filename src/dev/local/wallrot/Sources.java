package dev.local.wallrot;
import android.content.Context;
import java.net.URLEncoder;
import java.util.*;
import java.util.regex.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Wallpaper sources. Each returns {imageUrl, resolution, note} or null when it has nothing for this screen. Plain HTTP only. */
final class Sources {
    static final String[] ALL = {"wallhaven", "foldwallpaper", "wallpapercg", "4kwallpapers"};
    static final String[] NAMES = {"Wallhaven", "foldwallpaper.com", "WallpaperCG", "4KWallpapers"};
    static final String DEFAULT = "wallhaven,foldwallpaper,wallpapercg,4kwallpapers";

    private static final Map<String, Long> COOLDOWN = new HashMap<>();
    /** A source that just failed (403, timeout) sits out for 10 minutes so Shuffle does not wait for it again. */
    static synchronized void failed(String src) { COOLDOWN.put(src, System.currentTimeMillis() + 600_000L); }
    static synchronized boolean cooling(String src) { Long t = COOLDOWN.get(src); return t != null && t > System.currentTimeMillis(); }

    static List<String> enabled(Context c) {
        List<String> l = new ArrayList<>();
        for (String s : Rotator.prefs(c).getString("src", DEFAULT).split(",")) if (Arrays.asList(ALL).contains(s.trim())) l.add(s.trim()); // ignore removed sources
        if (l.isEmpty()) l.add("wallhaven");
        List<String> ready = new ArrayList<>(); for (String s : l) if (!cooling(s)) ready.add(s);
        if (!ready.isEmpty()) l = ready; // all cooling: try them anyway
        Collections.shuffle(l);
        // Sources that can search the chosen topics go first; the others (they ignore topics) only run when those find nothing.
        Collections.sort(l, (x, y) -> Boolean.compare(!topical(x), !topical(y)));
        return l;
    }

    static boolean topical(String src) { return src.equals("wallhaven") || src.equals("wallpapercg"); }

    static String[] pick(String src, String q, boolean cover, int[] sz, String minRes) throws Exception {
        switch (src) {
            case "wallhaven": return wallhaven(q, cover, sz, minRes);
            case "foldwallpaper": return foldwallpaper(cover);
            case "wallpapercg": return wallpapercg(q, cover);
            case "4kwallpapers": return crawl("https://4kwallpapers.com/", cover);
            default: return null;
        }
    }

    /** wallpapercg.com: /search/<topic> lists full-size files as /download/<name>-<W>x<H>-<id>.jpg. Only files whose name contains a topic word are used (the page also shows unrelated sidebar items). */
    static String[] wallpapercg(String q, boolean cover) throws Exception {
        String home = "https://wallpapercg.com";
        List<String> words = new ArrayList<>();
        for (String w : q.toLowerCase().split("[^a-z0-9]+")) if (w.length() >= 3 && !w.equals("the")) words.add(w.endsWith("s") && w.length() > 4 ? w.substring(0, w.length() - 1) : w);
        if (words.isEmpty()) throw new java.io.IOException("No searchable topic");
        String html = Rotator.get(home + "/search/" + URLEncoder.encode(q.trim(), "UTF-8").replace("+", "%20"));
        Pattern dl = Pattern.compile("(/download/([^\"'\\s<>/]+?)-(\\d{3,5})x(\\d{3,5})-\\d+\\.(?:jpg|jpeg|png|webp))");
        List<String[]> good = new ArrayList<>(), shaped = new ArrayList<>(); Set<String> seen = new HashSet<>();
        Matcher m = dl.matcher(html);
        while (m.find()) {
            if (!seen.add(m.group(1))) continue;
            String name = m.group(2);
            if (Rotator.blocked(name.replace('-', ' '))) continue;
            boolean hit = false; for (String w : words) if (name.contains(w)) { hit = true; break; }
            if (!hit) continue;
            int w = Integer.parseInt(m.group(3)), h = Integer.parseInt(m.group(4));
            if (Math.min(w, h) < 1080 || (long) w * h > 25_000_000L || Math.max(w, h) > 6000) continue;
            String[] e = {home + m.group(1), w + "x" + h, (cover && w < h) ? "tall" : ""};
            good.add(e); if ((w < h) == cover) shaped.add(e);
        }
        List<String[]> from = shaped.isEmpty() ? good : shaped;
        if (from.isEmpty()) throw new java.io.IOException("wallpapercg has nothing for '" + q + "'");
        return from.get(new Random().nextInt(from.size()));
    }

    static String[] crawl(String home, boolean cover) throws Exception {
        String html = Rotator.get(home); LinkedHashSet<String> urls = new LinkedHashSet<>();
        Matcher m = Pattern.compile("https?://[^\\\"'\\s]+\\.(?:jpg|jpeg|png|webp)", Pattern.CASE_INSENSITIVE).matcher(html);
        while (m.find()) addImage(urls, m.group());
        Matcher srcs = Pattern.compile("(?:src|data-src)=[\\\"']([^\\\"']+)[\\\"']", Pattern.CASE_INSENSITIVE).matcher(html);
        while (srcs.find()) { String u = srcs.group(1); if (u.startsWith("//")) u = "https:" + u; else if (u.startsWith("/")) u = home.replaceAll("/+$", "") + u; addImage(urls, u); }
        Matcher links = Pattern.compile("href=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE).matcher(html);
        int pages = 0;
        while (links.find() && pages++ < 12) {
            String href = links.group(1); if (href.startsWith("/")) href = home.replaceAll("/+$", "") + href;
            if (!href.startsWith(home) || href.contains("/search/") || href.contains("/recent/") || href.contains("/thumb")) continue;
            try { Matcher d = Pattern.compile("https?://[^\\\"'\\s]+\\.(?:jpg|jpeg|png|webp)", Pattern.CASE_INSENSITIVE).matcher(Rotator.get(href)); while (d.find()) addImage(urls, d.group()); } catch (Exception ignored) { }
        }
        if (urls.isEmpty()) throw new java.io.IOException("No full-size images found");
        ArrayList<String> candidates = new ArrayList<>(urls); Collections.shuffle(candidates);
        return new String[]{candidates.get(0), "?", ""};
    }
    static void addImage(Set<String> urls, String u) { if (!u.contains("thumb") && !u.contains("ts_1x") && !u.contains("/media/ts_")) urls.add(u); }

    static String[] wallhaven(String q, boolean cover, int[] sz, String minRes) throws Exception {
        String base = "https://wallhaven.cc/api/v1/search?q=" + URLEncoder.encode(q + Rotator.EXCLUDE, "UTF-8") + "&categories=" + (Rotator.manga(q) ? "110" : "100") + "&purity=100&sorting=random";
        String[] p = null;
        if (cover) {
            p = Rotator.pickRandom(new JSONObject(Rotator.get(base + "&ratios=9x21&atleast=" + sz[0] + "x" + sz[1])).getJSONArray("data"));
            if (p == null) p = Rotator.pickRandom(new JSONObject(Rotator.get(base + "&ratios=9x21,9x18")).getJSONArray("data"));
            if (p != null) return new String[]{p[0], p[1], "tall"};
        }
        p = Rotator.pickRandom(new JSONObject(Rotator.get(base + "&atleast=" + minRes)).getJSONArray("data"));
        return p == null ? null : new String[]{p[0], p[1], ""};
    }

    /** foldwallpaper.com: pictures made per screen. Topics are ignored (the site is browsed by series). */
    static String[] foldwallpaper(boolean cover) throws Exception {
        String want = cover ? "-cover-" : "-main-";
        Pattern re = Pattern.compile("https://img\\.foldwallpaper\\.com/media/[^\"'\\s)]+?@\\d+\\.webp");
        Set<String> found = new TreeSet<>();
        for (String page : new String[]{"devices/galaxy-z-fold-8/" + (cover ? "cover/" : "main/"), "series/amoled-dark/", "series/minimal-abstract/"}) {
            try {
                Matcher m = re.matcher(Rotator.get("https://foldwallpaper.com/" + page));
                while (m.find()) if (m.group().contains(want)) found.add(m.group().replaceAll("@\\d+\\.webp$", ""));
            } catch (Exception ignored) { }
        }
        if (found.isEmpty()) return null;
        List<String> l = new ArrayList<>(found);
        String base = l.get(new Random().nextInt(l.size())), url = base + "@1440.webp";
        try { Rotator.open(base + "@2560.webp").close(); url = base + "@2560.webp"; } catch (Exception ignored) { } // not every picture has the big size
        return new String[]{url, cover ? "cover-size" : "inner-size", cover ? "tall" : ""};
    }
}
