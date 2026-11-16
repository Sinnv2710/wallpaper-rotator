package dev.local.wallrot;
import android.content.Context;
import java.net.URLEncoder;
import java.util.*;
import java.util.regex.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Wallpaper sources. Each returns {imageUrl, resolution, note} or null when it has nothing for this screen. Plain HTTP only. */
final class Sources {
    static final String[] ALL = {"wallhaven", "foldwallpaper", "konachan"};
    static final String[] NAMES = {"Wallhaven", "foldwallpaper.com", "Konachan"};
    static final String DEFAULT = "wallhaven,foldwallpaper";

    static List<String> enabled(Context c) {
        List<String> l = new ArrayList<>();
        for (String s : Rotator.prefs(c).getString("src", DEFAULT).split(",")) if (Arrays.asList(ALL).contains(s.trim())) l.add(s.trim()); // ignore removed sources
        if (l.isEmpty()) l.add("wallhaven");
        Collections.shuffle(l);
        return l;
    }

    static String[] pick(String src, String q, boolean cover, int[] sz, String minRes) throws Exception {
        switch (src) {
            case "wallhaven": return wallhaven(q, cover, sz, minRes);
            case "foldwallpaper": return foldwallpaper(cover);
            case "konachan": return konachan(q, cover);
            default: return null;
        }
    }

    static String[] wallhaven(String q, boolean cover, int[] sz, String minRes) throws Exception {
        String base = "https://wallhaven.cc/api/v1/search?q=" + URLEncoder.encode(q, "UTF-8") + "&categories=111&purity=100&sorting=random";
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

    static String tag(String q) { return q.trim().toLowerCase().replaceAll("\\s+", "_"); }

    /** Booru entries have no ratio filter in the API: keep tall ones (height/width >= 1.9) for the cover when there are any. */
    static String[] fromBooru(List<String[]> items, boolean cover) {
        List<String[]> ok = new ArrayList<>(), tall = new ArrayList<>(), semi = new ArrayList<>();
        for (String[] it : items) {
            long w = Long.parseLong(it[1]), h = Long.parseLong(it[2]);
            if (w * h > 25_000_000L || w > 8000 || h > 8000) continue;
            ok.add(it); if (h >= w * 1.9) tall.add(it); else if (h >= w * 1.5) semi.add(it);
        }
        List<String[]> from = cover ? (!tall.isEmpty() ? tall : !semi.isEmpty() ? semi : ok) : ok;
        if (from.isEmpty()) return null;
        String[] it = from.get(new Random().nextInt(from.size()));
        return new String[]{it[0], it[1] + "x" + it[2], cover && from != ok ? "tall" : ""};
    }

    static String[] konachan(String q, boolean cover) throws Exception {
        JSONArray a = new JSONArray("[]");
        for (String t : new String[]{tag(q) + " ", ""}) { // booru tags are not topics: fall back when empty
            a = new JSONArray(Rotator.get("https://konachan.net/post.json?limit=100&tags=" + URLEncoder.encode(t + "rating:safe order:random" + (cover ? " height:>=2000" : ""), "UTF-8")));
            if (a.length() > 0) break;
        }
        List<String[]> items = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i);
            if (o.optString("file_url").startsWith("http")) items.add(new String[]{o.getString("file_url"), "" + o.optLong("width"), "" + o.optLong("height")}); }
        return fromBooru(items, cover);
    }
}
