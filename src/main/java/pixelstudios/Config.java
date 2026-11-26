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
        CHUNK = Integer.parseInt(env("PIXEL_STUDIOS_CHUNK", String.valueOf(8 * 1024 * 1024)));
        if (!Files.exists(SETTINGS_TXT)) fail("Missing " + SETTINGS_TXT);
        List<String> lines;
        try { lines = Files.readAllLines(SETTINGS_TXT); } catch (IOException e) { throw new IllegalStateException(e); }
        int n = 0;
        for (String raw : lines) {
            n++;
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int eq = line.indexOf('=');
            if (eq < 0) fail("settings.txt line " + n + ": expected 'name = value'");
            String key = line.substring(0, eq).strip(), val = line.substring(eq + 1).strip();
            if (key.equals("site")) {
                String[] parts = val.split("\\|", -1);
                for (int i = 0; i < parts.length; i++) parts[i] = parts[i].strip();
                if (parts.length < 2 || !parts[1].startsWith("https://"))
                    fail("settings.txt line " + n + ": site = Name | https://address | note | extra download domains | plan");
                Map<String, Object> site = U.obj("id", U.slug(parts[0], "item"), "name", parts[0], "url", parts[1],
                        "note", parts.length > 2 ? parts[2] : "",
                        "domains", U.splitDomains(parts.length > 3 ? parts[3] : ""),
                        "plan", parts.length > 4 && !parts[4].isEmpty() ? parts[4] : "free + paid", "custom", false);
                BUILTIN_SITES.put((String) site.get("id"), site);
            } else {
                VALUES.put(key, val);
            }
        }
        String port = env("PIXEL_STUDIOS_PORT", VALUES.getOrDefault("port", "8765"));
        PORT = Integer.parseInt(port.isEmpty() ? "8765" : port);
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
    public static String redirectUri() { return "http://127.0.0.1:" + PORT; }

    // ------------------------------------------------------------ sites (built-in + the user's own)

    public static Map<String, Map<String, Object>> allSites() {
        Map<String, Map<String, Object>> all = new LinkedHashMap<>(BUILTIN_SITES);
        all.putAll(Store.CUSTOM_SITES);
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
