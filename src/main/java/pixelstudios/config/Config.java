package pixelstudios.config;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The app's folders and settings.txt. Every outside address lives in settings.txt, never in code. */
public final class Config {
    private Config() {}

    public static Path APP, STATIC, DEFAULTS, SETTINGS_TXT, UD;
    public static int PORT;
    /** (2026-12-03, Ayan) One add-on on its own (its start.sh: "voice-studio", "drawing-desk"): its user-data/ keeps only
     *  what that tool uses, so no example projects, captions, guides or instructions, and none of the studio's own jobs. */
    public static String TOOL = "";
    public static boolean tool() { return !TOOL.isEmpty(); }
    private static final Map<String, String> VALUES = new LinkedHashMap<>();
    /** Built-in sites, in file order: id -> site. */
    public static final Map<String, Map<String, Object>> BUILTIN_SITES = new LinkedHashMap<>();

    public static String get(String key) { return VALUES.getOrDefault(key, ""); }

    public static void load() {
        APP = Path.of(env("PIXEL_STUDIOS_APP", appFolder())).toAbsolutePath().normalize();
        STATIC = APP.resolve("static");
        DEFAULTS = APP.resolve("defaults");
        SETTINGS_TXT = Path.of(env("PIXEL_STUDIOS_SETTINGS", APP.resolve("settings.txt").toString()));   // override only for tests
        UD = Path.of(env("PIXEL_STUDIOS_DATA", APP.resolve("user-data").toString())).toAbsolutePath().normalize();
        TOOL = env("PIXEL_STUDIOS_TOOL", "");
        if (!Files.exists(SETTINGS_TXT)) fail("Missing " + SETTINGS_TXT);
        read(SETTINGS_TXT, false);
        // an add-on's own settings.txt (the open APIs' addresses and Connections cards, each publishing platform's addresses),
        // the studio's own lines winning
        for (Path f : AddOnFolders.folders()) if (Files.isRegularFile(f.resolve("settings.txt"))) read(f.resolve("settings.txt"), true);
        String port = env("PIXEL_STUDIOS_PORT", VALUES.getOrDefault(Keys.PORT, "8765"));
        PORT = Integer.parseInt(port.isEmpty() ? "8765" : port);
    }

    private static void read(Path file, boolean addOn) {
        String where = addOn ? APP.relativize(file.toAbsolutePath().normalize()).toString() : "settings.txt";
        List<String> lines;
        try { lines = Files.readAllLines(file); } catch (IOException e) { throw new IllegalStateException(e); }
        int n = 0;
        for (String raw : lines) {
            n++;
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int eq = line.indexOf('=');
            if (eq < 0) fail(where + " line " + n + ": expected 'name = value'");
            String key = line.substring(0, eq).strip(), val = line.substring(eq + 1).strip();
            if (SITE_KEYS.containsKey(key)) {   // a site in Connections: video, clipping, captions, audio, images or scoring (a website or an open API)
                String[] parts = val.split("\\|", -1);
                for (int i = 0; i < parts.length; i++) parts[i] = parts[i].strip();
                if (parts.length < 2 || !parts[1].startsWith("https://"))
                    fail(where + " line " + n + ": " + key + " = Name | https://address | note | extra download domains | plan");
                Map<String, Object> site = U.obj(Keys.ID, U.slug(parts[0], "item"), Keys.NAME, parts[0], Keys.URL, parts[1],
                        Keys.NOTE, parts.length > 2 ? parts[2] : "",
                        Keys.DOMAINS, U.splitDomains(parts.length > 3 ? parts[3] : ""),
                        Keys.PLAN, parts.length > 4 && !parts[4].isEmpty() ? parts[4] : "free + paid", Keys.CUSTOM, false,
                        Keys.KIND, SITE_KEYS.get(key), Keys.TYPE, key.endsWith("api") ? "api" : "website");
                if (KEY_MEDIA.containsKey(key)) site.put(Keys.MEDIA, List.of(KEY_MEDIA.get(key)));   // which media a scorer or remover works on
                if (parts.length > 5 && parts[5].startsWith("https://")) site.put(Keys.TEST, parts[5]);   // an open API's Test address
                if (parts.length > 6 && parts[6].startsWith("{")) site.put(Keys.TEST_BODY, parts[6]);    // and what it sends (JSON: then it's a POST)
                if (addOn) BUILTIN_SITES.putIfAbsent((String) site.get(Keys.ID), site); else BUILTIN_SITES.put((String) site.get(Keys.ID), site);
            } else {
                if (addOn) VALUES.putIfAbsent(key, val); else VALUES.put(key, val);
            }
        }
    }

    /** The folder holding settings.txt: found from where the compiled code lives (…/build/classes), so the studio
     *  starts correctly from any working folder; else the working folder. */
    private static String appFolder() {
        try {
            Path code = Path.of(Config.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            for (Path p = code; p != null; p = p.getParent()) if (Files.exists(p.resolve("settings.txt"))) return p.toString();
        } catch (Exception ignored) { /* fall back below */ }
        return System.getProperty("user.dir");
    }

    private static String env(String k, String dflt) {
        String v = System.getenv(k);
        return v == null || v.isEmpty() ? dflt : v;
    }

    private static void fail(String msg) {
        System.err.println(msg);
        System.exit(1);
    }

    /** The name the studio is opened at (settings.txt "host"): any name ending in .localhost is this Mac, no setup needed. */
    public static String host() { String h = VALUES.getOrDefault(Keys.HOST, "pixelstudios.localhost").strip(); return h.isEmpty() ? "pixelstudios.localhost" : h; }
    public static String siteUrl() { return "http://" + host() + ":" + PORT + "/"; }

    /** Connections' sections, as the screen names them: video (AI sites that make video), clipping (cut long videos into
     *  shorts), captions, audio, images, scoring (rates a generation against what it was meant to show; not used yet). */
    public static final java.util.List<String> KINDS = java.util.List.of("video", "clipping", "captions", "audio", "images", "scoring", "background-removal", "render");   // render (2026-11-30): renderers (a scene described → a video), apart from generators   // background-removal: cuts a picture's subject out (a prop without a background)
    /** The kinds of media a scorer or background remover works on (Connections → Video / Image / Audio based). */
    public static final List<String> MEDIA = List.of("image", "video", "audio");
    static final Map<String, String> KEY_MEDIA = new LinkedHashMap<>();
    /** settings.txt line names → the section each fills: "…site" lines are websites, "…api" lines open APIs. The older
     *  names (site, clipsite, capsite, scoresite) still work. */
    public static final Map<String, String> SITE_KEYS = new LinkedHashMap<>();
    static {
        Map<String, String> word = new LinkedHashMap<>();
        for (String k : KINDS) word.put(k, k);
        word.put(Keys.CAPTION, "captions"); word.put(Keys.IMAGE, "images");
        for (var e : word.entrySet()) { SITE_KEYS.put(e.getKey() + "site", e.getValue()); SITE_KEYS.put(e.getKey() + "api", e.getValue()); }
        SITE_KEYS.putAll(Map.of("site", "video", "clipsite", "clipping", "capsite", "captions", "scoresite", "scoring", "scoreapi", "scoring",
                "removalsite", "background-removal", "removalapi", "background-removal"));
        for (String m : MEDIA) for (String t : List.of("site", "api")) {   // imagescoringsite, videoremovalapi…: scoring and background removal for one kind of media
            SITE_KEYS.put(m + "scoring" + t, "scoring");
            SITE_KEYS.put(m + "removal" + t, "background-removal");
            KEY_MEDIA.put(m + "scoring" + t, m);
            KEY_MEDIA.put(m + "removal" + t, m);
        }
    }

    /** Kinds of connection that work on one kind of media, so they're listed under each (scoring, background removal). */
    public static final List<String> BY_MEDIA = List.of("scoring", "background-removal");

    /** What a scoring or background-removal connection works on: its own "media" (a list or one name), else read from
     *  the start of its note ("Images:", "Video:", "Audio:", "Images, Video, Audio:"), else pictures. Others: none. */
    public static List<String> siteMedia(Map<String, Object> site) {
        if (site == null || !BY_MEDIA.contains(siteKind(site))) return List.of();
        List<String> out = new ArrayList<>();
        Object m = site.get(Keys.MEDIA);
        for (Object o : m instanceof List<?> l ? l : m == null || "".equals(m) ? List.of() : List.of(m)) { String v = String.valueOf(o).strip(); if (MEDIA.contains(v) && !out.contains(v)) out.add(v); }
        if (!out.isEmpty()) return out;
        String note = U.str(site, Keys.NOTE), head = note.contains(":") ? note.substring(0, note.indexOf(':')).toLowerCase(java.util.Locale.ROOT) : "";
        if (head.length() < 40) {
            if (head.contains("image")) out.add("image");
            if (head.contains("video")) out.add("video");
            if (head.contains("audio")) out.add("audio");
        }
        return out.isEmpty() ? List.of("image") : out;
    }

    /** A "media" value as given (a list or one name), checked; null when bad. */
    public static List<Object> mediaList(Object v) {
        List<Object> out = new ArrayList<>();
        for (Object o : v instanceof List<?> l ? l : v == null || "".equals(v) ? List.of() : List.of(v)) { String s = String.valueOf(o).strip(); if (!MEDIA.contains(s)) return null; if (!out.contains(s)) out.add(s); }
        return out;
    }
    /** A kind as it's named now (older records said generation, caption and image). */
    public static String normKind(String k) { return switch (k) { case "generation" -> "video"; case "caption" -> "captions"; case "image" -> "images"; default -> k; }; }
    public static String siteKind(Map<String, Object> site) { if (site == null) return ""; String k = normKind(U.str(site, Keys.KIND)); return KINDS.contains(k) ? k : "video"; }

    // ------------------------------------------------------------ sites (built-in + the user's own)



    public static final List<String> SHAPES = List.of("vertical", "landscape", "square", "portrait", "pin", "classic");


    /** The smallest crop that cuts every area away: each area goes by its nearest edge (at most 40% per edge). */
    public static Map<String, Object> cropFromAreas(List<Object> areas) {
        double[] cut = new double[4];   // top, bottom, left, right
        for (Object o : areas) {
            Map<String, Object> a = U.map(o);
            double x = U.num(a, Keys.X), y = U.num(a, Keys.Y), w = U.num(a, Keys.W), h = U.num(a, Keys.H);
            double[] need = {y + h, 100 - y, x + w, 100 - x};
            int best = 0;
            for (int i = 1; i < 4; i++) if (need[i] < need[best]) best = i;
            cut[best] = Math.max(cut[best], Math.min(40, Math.ceil(need[best] * 2) / 2));
        }
        return U.obj(Keys.TOP, cut[0], Keys.BOTTOM, cut[1], Keys.LEFT, cut[2], Keys.RIGHT, cut[3], Keys.LOCK, false);
    }

    /** One timed mark: {from, to, end} in seconds; end = counted back from the end (from 2 to 0 = the last 2 s). */
    public static Map<String, Object> time(double from, double to, boolean end) { return U.obj(Keys.FROM, from, Keys.TO, to, Keys.END, end); }

    /** From an older {start, end} trim: the first and last seconds. */
    public static List<Object> timesFromTrim(double start, double end) {
        List<Object> out = new java.util.ArrayList<>();
        if (start > 0) out.add(time(0, start, false));
        if (end > 0) out.add(time(end, 0, true));
        return out;
    }



    /** Why a list of timed marks can't be used, or null. */
    public static String timesError(Object o) {
        if (o == null) return null;
        List<Map<String, Object>> ts = U.maps(o);
        if (!(o instanceof List) || ts.size() > 8) return "timed marks must be a list of at most 8";
        for (Map<String, Object> t : ts) {
            double a = U.num(t, Keys.FROM), b = U.num(t, Keys.TO);
            if (a < 0 || b < 0 || a > 600 || b > 600) return "times are 0 to 600 seconds";
            if (U.truthy(t, Keys.END) ? a < b + 0.1 : b < a + 0.1) return U.truthy(t, Keys.END)
                    ? "counted from the end, “from” is the larger number (from 2 to 0 = the last 2 s)" : "each mark needs an end at least 0.1 s after its start";
        }
        return null;
    }



    /** Domains a download from this site can come from: the site's own plus any listed extras. */
    public static Set<String> siteDomains(Map<String, Object> site) {
        Set<String> out = new LinkedHashSet<>();
        String own = "";
        try { own = U.baseDomain(URI.create(U.str(site, Keys.URL)).getHost()); } catch (Exception ignored) { /* bad address */ }
        if (!own.isEmpty()) out.add(own);
        for (Object d : U.list(site.get(Keys.DOMAINS))) if (d != null && !d.toString().isEmpty()) out.add(d.toString());
        return out;
    }

    public static List<String> sortedDomains(Map<String, Object> site) {
        List<String> l = new ArrayList<>(siteDomains(site));
        l.sort(null);
        return l;
    }
}
