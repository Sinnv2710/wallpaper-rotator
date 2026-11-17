package dev.local.wallrot;
import android.content.Context;
import java.net.URLEncoder;
import java.util.*;
import java.util.regex.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Wallpaper sources. Each returns {imageUrl, resolution, note} or null when it has nothing for this screen. Plain HTTP only. */
final class Sources {
    static final String[] ALL = {"wallhaven", "foldwallpaper"};
    static final String[] NAMES = {"Wallhaven", "foldwallpaper.com"};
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
            default: return null;
        }
    }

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
