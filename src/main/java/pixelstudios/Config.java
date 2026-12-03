package pixelstudios;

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

    public static final List<String> KEYS = List.of("graphApi", "graphUpload", "graphVersion", "googleAuth", "googleToken",
            "googleRevoke", "youtubeScopes", "youtubeApi", "youtubeUpload", "youtubeWatchUrl", "youtubeShortsUrl");

    public static Path APP, STATIC, DEFAULTS, SETTINGS_TXT, UD;
    public static int PORT;
    /** (2026-12-03, Ayan) One add-on on its own (its start.sh: "voice-studio", "drawing-desk"): its user-data/ keeps only
     *  what that tool uses, so no example projects, captions, guides or instructions, and none of the studio's own jobs. */
    public static String TOOL = "";
    public static boolean tool() { return !TOOL.isEmpty(); }
    /** YouTube upload piece size: a multiple of 256 KB (PIXEL_STUDIOS_CHUNK only for tests). */
    public static int CHUNK;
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
        CHUNK = Integer.parseInt(env("PIXEL_STUDIOS_CHUNK", String.valueOf(8 * 1024 * 1024)));
        if (!Files.exists(SETTINGS_TXT)) fail("Missing " + SETTINGS_TXT);
        read(SETTINGS_TXT, false);
        // an add-on's own settings.txt (the open APIs' addresses and Connections cards), the studio's own lines winning
        for (Path f : AddOns.folders()) if (Files.isRegularFile(f.resolve("settings.txt"))) read(f.resolve("settings.txt"), true);
        String port = env("PIXEL_STUDIOS_PORT", VALUES.getOrDefault("port", "8765"));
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
                Map<String, Object> site = U.obj("id", U.slug(parts[0], "item"), "name", parts[0], "url", parts[1],
                        "note", parts.length > 2 ? parts[2] : "",
                        "domains", U.splitDomains(parts.length > 3 ? parts[3] : ""),
                        "plan", parts.length > 4 && !parts[4].isEmpty() ? parts[4] : "free + paid", "custom", false,
                        "kind", SITE_KEYS.get(key), "type", key.endsWith("api") ? "api" : "website");
                if (KEY_MEDIA.containsKey(key)) site.put("media", List.of(KEY_MEDIA.get(key)));   // which media a scorer or remover works on
                if (parts.length > 5 && parts[5].startsWith("https://")) site.put("test", parts[5]);   // an open API's Test address
                if (parts.length > 6 && parts[6].startsWith("{")) site.put("test_body", parts[6]);    // and what it sends (JSON: then it's a POST)
                if (addOn) BUILTIN_SITES.putIfAbsent((String) site.get("id"), site); else BUILTIN_SITES.put((String) site.get("id"), site);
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

    /** Where Google sends the browser back after YouTube sign-in (a "Desktop app" loopback address). */
    public static String redirectUri() { return "http://127.0.0.1:" + PORT; }   // Google sign-in comes back to the loopback address

    /** The name the studio is opened at (settings.txt "host"): any name ending in .localhost is this Mac, no setup needed. */
    public static String host() { String h = VALUES.getOrDefault("host", "pixelstudios.localhost").strip(); return h.isEmpty() ? "pixelstudios.localhost" : h; }
    public static String siteUrl() { return "http://" + host() + ":" + PORT + "/"; }

    /** Connections' sections, as the screen names them: video (AI sites that make video), clipping (cut long videos into
     *  shorts), captions, audio, images, scoring (rates a generation against what it was meant to show; not used yet). */
    public static final java.util.List<String> KINDS = java.util.List.of("video", "clipping", "captions", "audio", "images", "scoring", "background-removal", "render");   // render (2026-11-30): renderers (a scene described → a video), apart from generators   // background-removal: cuts a picture's subject out (a prop without a background)
    /** settings.txt line names → the section each fills: "…site" lines are websites, "…api" lines open APIs. The older
     *  names (site, clipsite, capsite, scoresite) still work. */
    /** The kinds of media a scorer or background remover works on (Connections → Video / Image / Audio based). */
    public static final List<String> MEDIA = List.of("image", "video", "audio");
    static final Map<String, String> KEY_MEDIA = new LinkedHashMap<>();
    public static final Map<String, String> SITE_KEYS = new LinkedHashMap<>();
    static {
        Map<String, String> word = new LinkedHashMap<>();
        for (String k : KINDS) word.put(k, k);
        word.put("caption", "captions"); word.put("image", "images");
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
        Object m = site.get("media");
        for (Object o : m instanceof List<?> l ? l : m == null || "".equals(m) ? List.of() : List.of(m)) { String v = String.valueOf(o).strip(); if (MEDIA.contains(v) && !out.contains(v)) out.add(v); }
        if (!out.isEmpty()) return out;
        String note = U.str(site, "note"), head = note.contains(":") ? note.substring(0, note.indexOf(':')).toLowerCase(java.util.Locale.ROOT) : "";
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
    public static String siteKind(Map<String, Object> site) { if (site == null) return ""; String k = normKind(U.str(site, "kind")); return KINDS.contains(k) ? k : "video"; }

    // ------------------------------------------------------------ sites (built-in + the user's own)

    private static Map<String, Object> markDefaults;
    /** Where each built-in site puts its watermark, from defaults/watermarks.json ({site id: {areas, note, sources}}). */
    public static synchronized Map<String, Object> watermarkDefaults() {
        if (markDefaults == null) {
            markDefaults = Store.readJson(DEFAULTS.resolve("watermarks.json"), new LinkedHashMap<>());
        }
        return markDefaults;
    }

    /** Where this site puts its watermark: the owner's areas, else the researched default. */
    public static List<Object> siteAreas(String siteId) {
        return Store.SITE_MARKS.containsKey(siteId) ? Store.SITE_MARKS.get(siteId) : U.list(U.map(watermarkDefaults().get(siteId)).get("areas"));
    }

    public static final List<String> SHAPES = List.of("vertical", "landscape", "square", "portrait", "pin", "classic");

    /** Where it puts its watermark in that shape of video: the owner's areas for the shape, else its areas for every shape. */
    public static List<Object> siteAreas(String siteId, String shape) {
        Object by = U.map(Store.SITE_SHAPE_MARKS.get(siteId)).get(shape);
        return by instanceof List<?> ? U.list(by) : siteAreas(siteId);
    }

    /** The smallest crop that cuts every area away: each area goes by its nearest edge (at most 40% per edge). */
    public static Map<String, Object> cropFromAreas(List<Object> areas) {
        double[] cut = new double[4];   // top, bottom, left, right
        for (Object o : areas) {
            Map<String, Object> a = U.map(o);
            double x = U.num(a, "x"), y = U.num(a, "y"), w = U.num(a, "w"), h = U.num(a, "h");
            double[] need = {y + h, 100 - y, x + w, 100 - x};
            int best = 0;
            for (int i = 1; i < 4; i++) if (need[i] < need[best]) best = i;
            cut[best] = Math.max(cut[best], Math.min(40, Math.ceil(need[best] * 2) / 2));
        }
        return U.obj("top", cut[0], "bottom", cut[1], "left", cut[2], "right", cut[3], "lock", false);
    }

    /** One timed mark: {from, to, end} in seconds; end = counted back from the end (from 2 to 0 = the last 2 s). */
    static Map<String, Object> time(double from, double to, boolean end) { return U.obj("from", from, "to", to, "end", end); }

    /** From an older {start, end} trim: the first and last seconds. */
    static List<Object> timesFromTrim(double start, double end) {
        List<Object> out = new java.util.ArrayList<>();
        if (start > 0) out.add(time(0, start, false));
        if (end > 0) out.add(time(end, 0, true));
        return out;
    }

    /** The parts of this site's videos with a mark on the whole picture: the owner's, else the researched default. */
    public static List<Object> siteTimes(String siteId) {
        Map<String, Object> own = Store.SITE_TRIMS.get(siteId);
        if (own != null) return own.containsKey("times") ? U.list(own.get("times")) : timesFromTrim(U.num(own, "start"), U.num(own, "end"));
        Map<String, Object> d = U.map(watermarkDefaults().get(siteId));
        return d.containsKey("times") ? U.list(d.get("times")) : timesFromTrim(U.num(d, "trim_start"), U.num(d, "trim_end"));
    }

    /** A project's timed marks (cut from each new clip): its own, else from its older trim, else its site's. */
    public static List<Object> projectTimes(Map<String, Object> p) {
        if (p.get("times") instanceof List<?> l) return U.list(l);
        if (p.get("trim") instanceof Map<?, ?> t) return timesFromTrim(U.num(U.map(t), "start"), U.num(U.map(t), "end"));
        return siteTimes(U.str(p, "site"));
    }

    /** Why a list of timed marks can't be used, or null. */
    public static String timesError(Object o) {
        if (o == null) return null;
        List<Map<String, Object>> ts = U.maps(o);
        if (!(o instanceof List) || ts.size() > 8) return "timed marks must be a list of at most 8";
        for (Map<String, Object> t : ts) {
            double a = U.num(t, "from"), b = U.num(t, "to");
            if (a < 0 || b < 0 || a > 600 || b > 600) return "times are 0 to 600 seconds";
            if (U.truthy(t, "end") ? a < b + 0.1 : b < a + 0.1) return U.truthy(t, "end")
                    ? "counted from the end, “from” is the larger number (from 2 to 0 = the last 2 s)" : "each mark needs an end at least 0.1 s after its start";
        }
        return null;
    }

    /** Seconds to cut from the start and end of this site's videos: the owner's, else the researched default. */
    public static double[] siteTrim(String siteId) {
        double st = 0, en = 0;
        for (Object o : siteTimes(siteId)) {
            Map<String, Object> t = U.map(o);
            if (!U.truthy(t, "end") && U.num(t, "from") <= 0.05) st = Math.max(st, U.num(t, "to"));
            if (U.truthy(t, "end") && U.num(t, "to") <= 0.05) en = Math.max(en, U.num(t, "from"));
        }
        return new double[]{st, en};
    }

    public static Map<String, Map<String, Object>> allSites() {
        Map<String, Map<String, Object>> all = new LinkedHashMap<>(BUILTIN_SITES);
        all.putAll(Store.CUSTOM_SITES);
        all.putAll(LocalModels.asSites());   // models on this Mac, as sites of their role's kind (a project can use a local renderer)
        return all;
    }

    /** Domains a download from this site can come from: the site's own plus any listed extras. */
    public static Set<String> siteDomains(Map<String, Object> site) {
        Set<String> out = new LinkedHashSet<>();
        String own = "";
        try { own = U.baseDomain(URI.create(U.str(site, "url")).getHost()); } catch (Exception ignored) { /* bad address */ }
        if (!own.isEmpty()) out.add(own);
        for (Object d : U.list(site.get("domains"))) if (d != null && !d.toString().isEmpty()) out.add(d.toString());
        return out;
    }

    public static List<String> sortedDomains(Map<String, Object> site) {
        List<String> l = new ArrayList<>(siteDomains(site));
        l.sort(null);
        return l;
    }
}
