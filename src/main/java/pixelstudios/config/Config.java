package pixelstudios.config;

import pixelstudios.util.Log;
import java.util.Collections;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The app's folders and its config files. Every outside web address lives in a config file, never in code. */
public final class Config {
    private Config() {}

    /** The studio's shipped config files, inside the app folder. */
    private static final String CONFIGS = "src/main/resources/configs";

    private static Path app, statics, data;
    /** Built-in files in src/main/resources/: lists of choices, and the examples copied in on the first start. */
    private static Path options, seed;
    private static int port;
    /** (2026-12-03, owner) One add-on on its own (its start.sh: "voice-studio", "drawing-desk"): its user-data/ keeps only
     *  what that tool uses, so no example projects, captions, guides or instructions, and none of the studio's own jobs. */
    private static String toolName = "";
    public static boolean tool() { return !toolName.isEmpty(); }
    /** The one tool's name, or "" for the whole studio. */
    public static String toolName() { return toolName; }

    /** The app's folder. */
    public static Path app() { return app; }
    /** The page's files. */
    public static Path staticDir() { return statics; }
    /** user-data/. */
    public static Path ud() { return data; }
    public static Path options() { return options; }
    public static Path seed() { return seed; }
    public static int port() { return port; }

    /** Another path for user-data/: the studio gives its true path when it starts; the unit tests use a folder of their own. */
    public static void useData(Path folder) { data = folder; }
    /** For the unit tests, which don't load the config files. */
    public static void useApp(Path folder) { app = folder; }
    private static ConfigRegistry registry;
    private static final Map<String, Map<String, Object>> builtinSites = new LinkedHashMap<>();
    /** Built-in sites, in order (the studio's, then each add-on's): id -> site. Read-only; load() fills it. */
    public static final Map<String, Map<String, Object>> BUILTIN_SITES = Collections.unmodifiableMap(builtinSites);

    /** How much the log keeps (server.json "log_level": debug, info, warn or error), or "" when not set. */
    public static String logLevel() { return get(AddressConfigReader.LOG_LEVEL); }

    /** A name from server.json or an addresses.json; "" when nothing sets it. */
    public static String get(String key) { return registry == null ? "" : registry.value(key); }

    /** Each built-in site's default limit ({count, per, note}), by site id; only the sites that have one. */
    public static Map<String, Object> siteLimits() { return registry == null ? Map.of() : registry.limits(); }

    /** Where each built-in site puts its watermark ({areas, note, times, times_note}), by site id. */
    public static Map<String, Object> siteWatermarks() { return registry == null ? Map.of() : registry.watermarks(); }

    /** What each built-in site is good for and how to use it, in the words of its config file ("usageNotes"), by site id. */
    public static Map<String, String> siteUsageNotes() { return registry == null ? Map.of() : registry.usageNotes(); }
    /** (2027-01-02) A built-in site id → its config's "logo", a short name that connections.Logos finds the picture of. */
    public static Map<String, String> siteLogos() { return registry == null ? Map.of() : registry.logos(); }

    /** The AI providers this add-on's providers.json offers, in its order. */
    public static List<Provider> providers(Path addOnFolder) { return registry == null ? List.of() : registry.providers(addOnFolder); }

    /** (2027-01-01) Every shared list by name (lists/<name>.json, the studio's with the add-ons' added): see {@link Lists}. Without the
     *  config files loaded (unit tests), the studio's own files alone. */
    /** (2027-01-01) Where config entries come from (today the JSON files under the configs folders): ask it for an entry
     *  rather than opening a file under configs/. Without the config files loaded (unit tests), the studio's own files. */
    public static ConfigSource source() {
        if (registry != null) return registry.source();
        Path shipped = app == null ? Path.of(CONFIGS) : app.resolve(CONFIGS);
        return new JsonConfigSource(shipped, List.of(), app == null ? null : AddOnFolders.dir());
    }

    /**
     * (2027-01-02) One config file as a JSON object, read through {@link #source()} (so the owner's copy in user-data/configs/
     * wins), or dflt when it's missing, can't be read, isn't valid JSON or isn't an object: what the readers that fall back
     * to their defaults did before. name has no ".json" ("features/feature-flags"). The map is a fresh copy.
     */
    public static Map<String, Object> map(String owner, String name, Map<String, Object> dflt) {
        try {
            Object v = source().one(owner, name).map(ConfigEntry::value).orElse(null);
            if (v instanceof Map<?, ?>) return new LinkedHashMap<>(Util.map(v));
        } catch (RuntimeException e) { Log.warn(name + ".json can't be read: " + e.getMessage()); }
        return dflt;
    }

    /** An add-on's name as a config owner: its folder under user-additional-features/ ("agent autopilot"). */
    public static String owner(Path addOnFolder) {
        return AddOnFolders.dir().toAbsolutePath().normalize().relativize(addOnFolder.toAbsolutePath().normalize()).toString().replace('\\', '/');
    }

    /** Whether an owner names a folder inside user-additional-features/, never one outside it. */
    static boolean safeOwner(String owner) {
        if (owner.isEmpty() || owner.startsWith("/") || owner.contains("\\")) return false;
        for (String part : owner.split("/")) if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        return true;
    }

    private static volatile Path listsRead;
    private static volatile Map<String, Map<String, Object>> listsWithoutLoad = Map.of();

    /** The shared lists. Before the config files are loaded (the unit tests), the studio's and the add-ons' lists read from the
     *  app folder, once for each app folder used (the studio reads them once, at start). */
    public static Map<String, Map<String, Object>> lists() {
        if (registry != null) return registry.lists();
        if (app == null) return Map.of();
        if (!app.equals(listsRead)) { listsWithoutLoad = Collections.unmodifiableMap(Lists.readAll(app.resolve(CONFIGS))); listsRead = app; }
        return listsWithoutLoad;
    }

    private static volatile Path cardsRead;
    private static volatile Map<String, List<Map<String, Object>>> cardsWithoutLoad = Map.of();
    /** (2027-01-02) The built-in Catalog cards of one kind ("movements", "poses"…), the studio's then the add-ons', in their order,
     *  each marked builtin: {@link CardFiles}. Without the config files loaded (unit tests), read now the same way. */
    public static List<Map<String, Object>> builtinCards(String kind) {
        if (registry != null) return registry.cards().getOrDefault(kind, List.of());
        if (app == null) return List.of();
        if (!app.equals(cardsRead)) { cardsWithoutLoad = Collections.unmodifiableMap(CardFiles.readAll(app.resolve(CONFIGS)).cards()); cardsRead = app; }
        return cardsWithoutLoad.getOrDefault(kind, List.of());
    }

    public static void load() {
        app = Path.of(env("PIXEL_STUDIOS_APP", appFolder())).toAbsolutePath().normalize();
        statics = app.resolve("static");
        options = app.resolve(CONFIGS + "/options");
        seed = app.resolve("src/main/resources/seed");
        data = Path.of(env("PIXEL_STUDIOS_DATA", app.resolve("user-data").toString())).toAbsolutePath().normalize();
        toolName = env("PIXEL_STUDIOS_TOOL", "");
        List<Path> overrides = new ArrayList<>(List.of(data.resolve("configs")));
        String forTests = env("PIXEL_STUDIOS_CONFIGS", "");   // only for tests: wins over everything
        if (!forTests.isEmpty()) overrides.add(Path.of(forTests).toAbsolutePath().normalize());
        try {
            registry = ConfigRegistry.load(app.resolve(CONFIGS), overrides);
        } catch (ConfigException e) {
            fail(e.getMessage());
        }
        builtinSites.clear();
        builtinSites.putAll(registry.sites());
        String asked = env("PIXEL_STUDIOS_PORT", get(Keys.PORT));
        port = Integer.parseInt(asked.isEmpty() ? "8765" : asked);
    }

    /** The app folder (the one holding src/main/resources/configs): found from where the compiled code lives
     *  (…/build/classes), so the studio starts correctly from any working folder; else the working folder. */
    private static String appFolder() {
        try {
            Path code = Path.of(Config.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            for (Path p = code; p != null; p = p.getParent()) if (Files.isDirectory(p.resolve(CONFIGS))) return p.toString();
        } catch (Exception ignored) { /* fall back below */ }
        return System.getProperty("user.dir");
    }

    private static String env(String k, String dflt) {
        String v = System.getenv(k);
        return v == null || v.isEmpty() ? dflt : v;
    }

    private static void fail(String msg) {
        Log.warn(msg);
        System.exit(1);
    }

    /** The name the studio is opened at (server.json "host"): any name ending in .localhost is this Mac, no setup needed. */
    public static String host() { String h = get(Keys.HOST).strip(); return h.isEmpty() ? "pixelstudios.localhost" : h; }
    public static String siteUrl() { return "http://" + host() + ":" + port + "/"; }

    /** Connections' sections, as the screen names them: video (AI sites that make video), clipping (cut long videos into
     *  shorts), captions, audio, images, scoring (rates a generation against what it was meant to show; not used yet). */
    public static final java.util.List<String> KINDS = java.util.List.of("video", "clipping", "captions", "audio", "images", "scoring", "background-removal", "render");   // render (2026-11-30): renderers (a scene described → a video), apart from generators   // background-removal: cuts a picture's subject out (a prop without a background)
    /** The kinds of media a scorer or background remover works on (Connections → Video / Image / Audio based). */
    public static final List<String> MEDIA = List.of("image", "video", "audio");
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
        String note = Util.str(site, Keys.NOTE), head = note.contains(":") ? note.substring(0, note.indexOf(':')).toLowerCase(java.util.Locale.ROOT) : "";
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
    public static String siteKind(Map<String, Object> site) { if (site == null) return ""; String k = normKind(Util.str(site, Keys.KIND)); return KINDS.contains(k) ? k : "video"; }

    // ------------------------------------------------------------ sites (built-in + the user's own)



    public static final List<String> SHAPES = List.of("vertical", "landscape", "square", "portrait", "pin", "classic");


    /** The smallest crop that cuts every area away: each area goes by its nearest edge (at most 40% per edge). */
    public static Map<String, Object> cropFromAreas(List<Object> areas) {
        double[] cut = new double[4];   // top, bottom, left, right
        for (Object o : areas) {
            Map<String, Object> a = Util.map(o);
            double x = Util.num(a, Keys.X), y = Util.num(a, Keys.Y), w = Util.num(a, Keys.W), h = Util.num(a, Keys.H);
            double[] need = {y + h, 100 - y, x + w, 100 - x};
            int best = 0;
            for (int i = 1; i < 4; i++) if (need[i] < need[best]) best = i;
            cut[best] = Math.max(cut[best], Math.min(40, Math.ceil(need[best] * 2) / 2));
        }
        return Util.obj(Keys.TOP, cut[0], Keys.BOTTOM, cut[1], Keys.LEFT, cut[2], Keys.RIGHT, cut[3], Keys.LOCK, false);
    }

    /** One timed mark: {from, to, end} in seconds; end = counted back from the end (from 2 to 0 = the last 2 s). */
    public static Map<String, Object> time(double from, double to, boolean end) { return Util.obj(Keys.FROM, from, Keys.TO, to, Keys.END, end); }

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
        List<Map<String, Object>> ts = Util.maps(o);
        if (!(o instanceof List) || ts.size() > 8) return "timed marks must be a list of at most 8";
        for (Map<String, Object> t : ts) {
            double a = Util.num(t, Keys.FROM), b = Util.num(t, Keys.TO);
            if (a < 0 || b < 0 || a > 600 || b > 600) return "times are 0 to 600 seconds";
            if (Util.truthy(t, Keys.END) ? a < b + 0.1 : b < a + 0.1) return Util.truthy(t, Keys.END)
                    ? "counted from the end, “from” is the larger number (from 2 to 0 = the last 2 s)" : "each mark needs an end at least 0.1 s after its start";
        }
        return null;
    }



    /** Domains a download from this site can come from: the site's own plus any listed extras. */
    public static Set<String> siteDomains(Map<String, Object> site) {
        Set<String> out = new LinkedHashSet<>();
        String own = "";
        try { own = Util.baseDomain(URI.create(Util.str(site, Keys.URL)).getHost()); } catch (Exception ignored) { /* bad address */ }
        if (!own.isEmpty()) out.add(own);
        for (Object d : Util.list(site.get(Keys.DOMAINS))) if (d != null && !d.toString().isEmpty()) out.add(d.toString());
        return out;
    }

    public static List<String> sortedDomains(Map<String, Object> site) {
        List<String> l = new ArrayList<>(siteDomains(site));
        l.sort(null);
        return l;
    }
}
