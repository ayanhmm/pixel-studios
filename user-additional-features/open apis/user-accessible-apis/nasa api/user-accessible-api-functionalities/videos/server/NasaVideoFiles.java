package pixelstudios.addons.openapis.nasa.videos;

import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.addons.openapis.nasa.Nasa;
import pixelstudios.addons.openapis.nasa.NasaSettings;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The copies NASA keeps of a video (mobile, small, medium, large and the original), and how big each is. */
final class NasaVideoFiles {
    private NasaVideoFiles() {}

    /** NASA's name for a copy → its short side in pixels; the original has its own. */
    static final Map<String, Integer> SIDES = new LinkedHashMap<>();
    static { SIDES.put("mobile", 180); SIDES.put("small", 360); SIDES.put("medium", 720); SIDES.put("large", 1080); }
    static final String ORIGINAL = "orig";
    private static final Pattern COPY = Pattern.compile("~([a-z]+)\\.(mp4|mov|m4v|webm|mpg|mpeg|avi)$", Pattern.CASE_INSENSITIVE);

    /** A video's files: the copy's name → its address, and metadata → its facts. */
    static Map<String, String> of(String id) throws Net.PubError {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map<String, Object> i : Util.maps(Util.map(Nasa.getJson(NasaSettings.api() + "/asset/" + Nasa.enc(id)).get(OpenApiKeys.COLLECTION)).get(Keys.ITEMS))) {
            String href = Util.str(i, OpenApiKeys.HREF);
            Matcher m = COPY.matcher(href);
            if (m.find()) out.putIfAbsent(m.group(1).toLowerCase(java.util.Locale.ROOT), Nasa.file(href));
            else if (href.endsWith("/metadata.json")) out.put(OpenApiKeys.METADATA, Nasa.file(href));
        }
        return out;
    }

    /** Which copy to download for a quality: the smallest that's at least it, else the biggest ready one, else the original; "" for none. */
    static String pick(Map<String, String> files, String quality) {
        String biggest = "";
        if (!quality.equals("original")) for (Map.Entry<String, Integer> s : SIDES.entrySet()) {
            if (!files.containsKey(s.getKey())) continue;
            biggest = s.getKey();
            if (s.getValue() >= Integer.parseInt(quality)) return biggest;
        }
        if (files.containsKey(ORIGINAL) && (biggest.isEmpty() || biggest.equals("mobile"))) return ORIGINAL;
        return biggest;
    }

    private static long bytes(String url) {
        try {
            Net.Res r = Net.request("HEAD", url, Map.of("User-Agent", Nasa.UA), null, 20);
            return r.status() == 200 ? Long.parseLong(r.header("content-length")) : 0;
        } catch (Net.PubError | NumberFormatException e) { return 0; }   // not told: shown without a size
    }

    /** "0:31:36" or "30.03 s" in seconds; 0 when it's neither. */
    static double seconds(String t) {
        if (t.matches("\\d+(\\.\\d+)? s")) return Double.parseDouble(t.replace(" s", ""));
        if (!t.matches("\\d+:\\d\\d:\\d\\d")) return 0;
        String[] p = t.split(":");
        return Integer.parseInt(p[0]) * 3600.0 + Integer.parseInt(p[1]) * 60 + Integer.parseInt(p[2]);
    }

    /** GET /api/nasa/videos/sizes?id=: {duration, width, height, sizes: {quality: bytes to download}}. */
    static Response sizes(String asked, List<String> qualities) {
        String id = Nasa.id(asked);
        if (id.isEmpty()) return Response.err(400, "Say which video (id).");
        try {
            Map<String, String> files = of(id);
            CompletableFuture<Map<String, Object>> facts = CompletableFuture.supplyAsync(() -> facts(files.get(OpenApiKeys.METADATA)));
            Map<String, CompletableFuture<Long>> asks = new LinkedHashMap<>();
            for (String q : qualities) {
                String copy = pick(files, q);
                if (!copy.isEmpty()) asks.computeIfAbsent(copy, c -> CompletableFuture.supplyAsync(() -> bytes(files.get(c))));
            }
            Map<String, Object> sizes = new LinkedHashMap<>();
            for (String q : qualities) {
                CompletableFuture<Long> n = asks.get(pick(files, q));
                if (n != null && n.join() > 0) sizes.put(q, n.join());
            }
            Map<String, Object> out = new LinkedHashMap<>(facts.join());
            out.put(OpenApiKeys.SIZES, sizes);
            return Response.ok(out);
        } catch (Net.PubError | RuntimeException e) {
            return Response.err(502, "Couldn't ask NASA's library: " + e.getMessage());
        }
    }

    /** How long it is and its own size, from the facts file NASA keeps beside it; what isn't there is left out. */
    private static Map<String, Object> facts(String url) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (url == null) return out;
        try {
            Map<String, Object> m = Nasa.getJson(url);
            double s = seconds(Util.str(m, "QuickTime:Duration"));
            if (s > 0) out.put(Keys.DURATION, s);
            double w = Util.num(m, "QuickTime:ImageWidth"), h = Util.num(m, "QuickTime:ImageHeight");
            if (w > 0 && h > 0) { out.put(Keys.WIDTH, (long) w); out.put(Keys.HEIGHT, (long) h); }
        } catch (Net.PubError | RuntimeException ignored) { /* shown without them */ }
        return out;
    }
}
