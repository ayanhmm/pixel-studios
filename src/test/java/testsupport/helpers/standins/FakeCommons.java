package testsupport.helpers.standins;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A stand-in for Wikimedia Commons' API: an SVG under CC0 (with a script to be cleaned out), a PNG under CC BY,
 * an SVG under CC BY-SA, one under GFDL only (never offered) and a wide JPEG; and their files.
 */
public final class FakeCommons extends StandIn {
    public static volatile byte[] PNG = new byte[0];
    public static volatile byte[] VIDEO = new byte[0];
    /** Every address asked for. */
    public static final List<String> SEEN = Collections.synchronizedList(new ArrayList<>());
    /** Answer "too many searches" (429) to this many searches first. */
    public static volatile int BUSY = 0;
    /** When set, a result's file is said to be on this host name (the same stand-in, but not the address the studio has for
     *  the API), as a hostile answer would point at some other server. */
    public static volatile String FILE_HOST = null;
    /** When true, a result's file is at /files/hop-…, which sends the studio on to /files/behind-… on localhost. */
    public static volatile boolean REDIRECT = false;

    public record F(String license, String shortName, String mime, int w, int h, String file) {}
    public static final Map<String, F> FILES = new LinkedHashMap<>();
    /** Title → {license, short name}. */
    public static final Map<String, String[]> VIDEOS = new LinkedHashMap<>();
    static {
        FILES.put("File:Moon drawing.svg", new F("cc0", "CC0", "image/svg+xml", 200, 300, "moon.svg"));
        FILES.put("File:Red rocket.png", new F("cc-by-4.0", "CC BY 4.0", "image/png", 300, 400, "rocket.png"));
        FILES.put("File:Share tree.svg", new F("cc-by-sa-4.0", "CC BY-SA 4.0", "image/svg+xml", 200, 300, "tree.svg"));
        FILES.put("File:Gfdl thing.svg", new F("", "GFDL", "image/svg+xml", 200, 300, "gfdl.svg"));
        FILES.put("File:Wide sea.jpg", new F("pd", "Public domain", "image/jpeg", 800, 300, "sea.jpg"));
        FILES.put("File:Brand logo.svg", new F("pd", "Public domain", "image/svg+xml", 200, 300, "logo.svg"));
        VIDEOS.put("File:Clouds timelapse.webm", new String[] {"cc0", "CC0"});
        VIDEOS.put("File:Share sea.webm", new String[] {"cc-by-sa-4.0", "CC BY-SA 4.0"});
    }

    private static String site() { return "http://127.0.0.1:" + TestEnvironment.CM_PORT; }

    private static JsonValue value(String v) { return JsonValue.obj("value", v); }

    private static JsonValue size(String src, String type, int w, int h) { return JsonValue.obj("src", src, "type", type, "width", w, "height", h); }

    /** A video: its own size, how long, and Commons' ready-made smaller copies. */
    private static JsonValue videoPage(int i, String title) {
        String[] v = VIDEOS.get(title);
        String f = title.split(":", 2)[1].replace(" ", "_"), base = site() + "/files/" + f;
        JsonValue info = JsonValue.obj("url", base, "thumburl", base + ".jpg", "descriptionurl", site() + "/wiki/" + f,
                "mime", "video/webm", "width", 1280, "height", 720, "size", 9_000_000, "duration", 3.0,
                "extmetadata", JsonValue.obj("LicenseShortName", value(v[1]), "License", value(v[0]), "Artist", value("Ana")),
                "derivatives", JsonValue.arr(size(base + ".360p.vp9.webm", "video/webm; codecs=\"vp9, opus\"", 640, 360),
                        size(base + ".720p.vp9.webm", "video/webm; codecs=\"vp9, opus\"", 1280, 720),
                        size(base + ".480p.mpeg4.mov", "video/quicktime; codecs=\"mp4v\"", 854, 480)));
        return JsonValue.obj("pageid", 100 + i, "ns", 6, "title", title, "index", i, "videoinfo", JsonValue.arr(info));
    }

    private static JsonValue page(int i, String title) {
        F f = FILES.get(title);
        JsonValue meta = JsonValue.obj("LicenseShortName", value(f.shortName()), "LicenseUrl", value("https://creativecommons.org/"), "Artist", value("<a href=\"//x\">Ana <b>Painter</b></a>"));
        if (!f.license().isEmpty()) meta.put("License", value(f.license()));
        if (title.equals("File:Brand logo.svg")) meta.put("Restrictions", value("trademarked"));   // marked as a trademark on Commons
        String file = (FILE_HOST == null ? site() : "http://" + FILE_HOST + ":" + TestEnvironment.CM_PORT) + "/files/" + (REDIRECT ? "hop-" : "") + f.file();
        return JsonValue.obj("pageid", i, "ns", 6, "title", title, "index", i, "imageinfo", JsonValue.arr(JsonValue.obj("url", file, "thumburl", file,
                "descriptionurl", site() + "/wiki/" + f.file(), "mime", f.mime(), "width", f.w(), "height", f.h(), "size", 1000, "extmetadata", meta)));
    }

    @Override public synchronized void handle(Request r) {
        SEEN.add(r.full());
        var q = r.query();
        String p = r.path();
        if (p.startsWith("/wikidata")) {   // Wikidata's search by name (for depicts=)
            r.send(JsonValue.obj("search", JsonValue.arr(JsonValue.obj("id", "Q146", "label", "house cat", "description", "domesticated feline"))));
            return;
        }
        boolean api = p.startsWith("/w/api.php");
        if (api && q.containsKey("gsrsearch") && BUSY > 0) {
            BUSY--;
            r.send(JsonValue.obj("error", "too many requests"), 429);
            return;
        }
        if (api && q.containsKey("gsrsearch")) {
            String want = q.get("gsrsearch");
            if (want.contains("filetype:video")) {
                if (!"videoinfo".equals(q.get("prop"))) throw new AssertionError("video search without videoinfo: " + q);
                List<JsonValue> pages = new ArrayList<>();
                for (String t : VIDEOS.keySet()) pages.add(videoPage(pages.size() + 1, t));
                r.send(JsonValue.obj("batchcomplete", true, "query", JsonValue.obj("pages", pages)));
                return;
            }
            if (want.contains("deepcat:")) {   // a tree of categories too big to search: Commons warns (as it really does)
                r.send(JsonValue.obj("batchcomplete", true, "warnings", JsonValue.obj("search", JsonValue.obj("warnings", "Deep category search timed out. Most likely the category has too many subcategories")),
                        "query", JsonValue.obj("pages", JsonValue.arr())));
                return;
            }
            List<JsonValue> pages = new ArrayList<>();
            for (String t : FILES.keySet())
                if ((!want.contains("svg+xml") || t.endsWith(".svg")) && (!want.contains("image/png") || t.endsWith(".png"))) pages.add(page(pages.size() + 1, t));
            r.send(JsonValue.obj("batchcomplete", true, "continue", JsonValue.obj("gsroffset", 40), "query", JsonValue.obj("pages", pages)));
            return;
        }
        if (api && q.containsKey("titles")) {
            String t = q.get("titles");
            if (VIDEOS.containsKey(t)) r.send(JsonValue.obj("query", JsonValue.obj("pages", JsonValue.arr(videoPage(1, t)))));
            else r.send(JsonValue.obj("query", JsonValue.obj("pages", JsonValue.arr(FILES.containsKey(t) ? page(1, t) : JsonValue.obj("title", t, "missing", true)))));
            return;
        }
        if (p.startsWith("/files/hop-")) {
            r.redirect("http://localhost:" + TestEnvironment.CM_PORT + "/files/behind-" + p.substring("/files/hop-".length()));
            return;
        }
        if (p.startsWith("/files/") && r.full().contains(".webm")) {
            r.bytes(VIDEO, null);
            return;
        }
        if (p.startsWith("/files/")) {
            String f = p.substring(p.lastIndexOf('/') + 1);
            r.bytes(f.endsWith(".png") || f.endsWith(".jpg") ? PNG
                    : "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><script>alert(1)</script><circle cx=\"5\" cy=\"5\" r=\"4\" fill=\"#eee\" onclick=\"x()\"/></svg>".getBytes(StandardCharsets.UTF_8), null);
            return;
        }
        r.send(JsonValue.obj("error", "not found"), 404);
    }
}
