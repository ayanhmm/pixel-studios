package pixelstudios.addons.openapis.nasa;

import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the two NASA folders (pictures, videos) share: its search, reading a result, and the addresses of its files.
 *
 * <p>search: q=, page= (from 1), shape=any|tall|wide|square, from= and to= (years), rights=nasa (the default: an item whose
 * own words name another owner is left out) | all (shown and marked; saving one asks first).
 */
public final class Nasa {
    private Nasa() {}

    public static final String UA = "PixelStudios/1.0 (local video studio app)";
    private static final String SITE_NAME = "NASA's library";
    /** Results on a page, and how many of a search NASA shows at all. */
    private static final int ON_PAGE = 30, SHOWN = 10_000;

    /** An id as part of an address (some have spaces). */
    public static String enc(String id) { return Net.enc(id).replace("+", "%20"); }

    /** An item's id as it may be asked for, or "" when it can't be one. */
    public static String id(Object v) {
        String s = v == null ? "" : String.valueOf(v).strip();
        return s.length() > 250 || s.matches("\\.*") || s.chars().anyMatch(c -> c < 32) ? "" : s;
    }

    /**
     * The address of a file NASA names: only its path is taken, always on NASA's own file server (nasaFiles), so an answer
     * can't send the studio anywhere else. NASA writes some with http and with spaces in them.
     */
    public static String file(String href) {
        String path = href.replaceFirst("^[A-Za-z]+://[^/]*", "");
        if (!path.startsWith("/")) return "";
        StringBuilder out = new StringBuilder(NasaSettings.files());
        byte[] b = path.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < b.length; i++) {
            char c = (char) (b[i] & 0xff);
            boolean written = c == '%' && i + 2 < b.length && Character.digit(b[i + 1], 16) >= 0 && Character.digit(b[i + 2], 16) >= 0;
            if (written || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || "/-._~!$&'()*,;=:@".indexOf(c) >= 0) out.append(c);
            else out.append(String.format(Locale.ROOT, "%%%02X", (int) c));
        }
        return out.toString();
    }

    /** HTML in a description (links) as plain text. */
    private static String text(String html) {
        return html.replaceAll("(?s)<[^>]*>", " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replaceAll("[ \\t]+", " ").strip();
    }

    public static Map<String, Object> getJson(String url) throws Net.PubError {
        Net.Res r = Net.request("GET", url, Map.of("Accept", "application/json", "User-Agent", UA), null, 30);
        if (r.status() == 429) throw new Net.PubError("NASA's library says too many searches for now. Try again in a minute.");
        Object v = null;
        try { v = Json.parse(new String(r.body(), StandardCharsets.UTF_8)); } catch (RuntimeException e) { if (r.status() == 200) throw new Net.PubError(SITE_NAME + " sent something unexpected."); }
        Map<String, Object> m = v instanceof Map<?, ?> ? Util.map(v) : Map.of();
        if (r.status() == 404) throw new Net.PubError(SITE_NAME + " doesn't have that one any more.");
        if (r.status() != 200) throw new Net.PubError(SITE_NAME + " answered " + r.status() + (Util.str(m, OpenApiKeys.REASON).isEmpty() ? "." : ": " + Util.cut(Util.str(m, OpenApiKeys.REASON), 200)));
        return m;
    }

    /** One item as the page sees it, or null when it isn't of that medium (image or video). */
    static Map<String, Object> out(Map<String, Object> item, String medium) {
        List<Map<String, Object>> datas = Util.maps(item.get(Keys.DATA));
        if (datas.isEmpty() || !Util.str(datas.get(0), OpenApiKeys.MEDIA_TYPE).equals(medium)) return null;
        Map<String, Object> d = datas.get(0);
        String id = id(d.get(OpenApiKeys.NASA_ID)), name = text(Util.str(d, Keys.TITLE)).replaceAll("\\s+", " ");
        if (id.isEmpty()) return null;
        if (name.isEmpty()) name = id;
        String about = text(Util.str(d, Keys.DESCRIPTION));
        String creator = Util.cut(text(Util.str(d, OpenApiKeys.SECONDARY_CREATOR).isBlank() ? Util.str(d, OpenApiKeys.PHOTOGRAPHER) : Util.str(d, OpenApiKeys.SECONDARY_CREATOR)), 200);
        if (creator.matches("(?i)n/?a|none|unknown|-*")) creator = "";   // written in the field when nobody is named
        String landing = NasaSettings.site() + "/details/" + enc(id), warning = NasaRights.warning(name, about, creator);
        String by = creator.isEmpty() ? (warning.isEmpty() ? "NASA" : "its owner (named on its page)") : creator.toUpperCase(Locale.ROOT).contains("NASA") || !warning.isEmpty() ? creator : "NASA/" + creator;
        Map<String, Object> thumb = Map.of();
        for (Map<String, Object> l : links(item)) if (thumb.isEmpty() || Util.str(l, OpenApiKeys.REL).equals("preview")) thumb = l;
        return Util.obj(Keys.ID, id, Keys.NAME, Util.head(name, 80), Keys.DESCRIPTION, Util.cut(about, 500), OpenApiKeys.DATE, Util.head(Util.str(d, OpenApiKeys.DATE_CREATED), 10),
                Keys.THUMB, file(Util.str(thumb, OpenApiKeys.HREF)), Keys.WIDTH, Util.number(thumb.get(Keys.WIDTH)), Keys.HEIGHT, Util.number(thumb.get(Keys.HEIGHT)),
                OpenApiKeys.LANDING, landing, OpenApiKeys.CREATOR, creator, OpenApiKeys.LICENSE, warning.isEmpty() ? "nasa" : "other",
                OpenApiKeys.LICENSE_NAME, warning.isEmpty() ? "NASA media guidelines" : "Someone else's rights", OpenApiKeys.LICENSE_URL, NasaSettings.guidelines(),
                Keys.CREDIT, "“" + name + "”, credit: " + by + ", from the NASA Image and Video Library (" + landing + ")",
                OpenApiKeys.SAFE, warning.isEmpty(), Keys.WARNING, warning);
    }

    /** A result's pictures: [{href, rel, width?, height?, size?}]. */
    public static List<Map<String, Object>> links(Map<String, Object> item) {
        return Util.maps(item.get(OpenApiKeys.LINKS)).stream().filter(l -> Util.str(l, OpenApiKeys.RENDER).equals("image")).toList();
    }

    /** One result with more of its own facts added by its folder (a picture's best file). */
    public interface More { void add(Map<String, Object> item, Map<String, Object> out); }

    /** One item by its id, asked of NASA itself; null when it has none of that medium. */
    public static Map<String, Object> one(String id, String medium, More more) throws Net.PubError {
        Map<String, Object> d = Util.map(getJson(NasaSettings.api() + "/search?nasa_id=" + enc(id)).get(OpenApiKeys.COLLECTION));
        for (Map<String, Object> item : Util.maps(d.get(Keys.ITEMS))) {
            Map<String, Object> o = out(item, medium);
            if (o == null || !Util.str(o, Keys.ID).equals(id)) continue;
            more.add(item, o);
            return o;
        }
        return null;
    }

    private static String year(Map<String, String> q, String key) {
        String y = q.getOrDefault(key, "").strip();
        return y.isEmpty() || y.matches("(19|20)\\d\\d") ? y : null;
    }

    public static Response search(Map<String, String> q, String medium, More more) {
        String words = q.getOrDefault(Keys.Q, "").strip();
        if (words.isEmpty() || words.length() > 200) return Response.err(400, "Type what to search for.");
        if (NasaSettings.api().isEmpty() || NasaSettings.files().isEmpty()) return Response.err(400, "nasaApi or nasaFiles isn't set in the NASA add-on's addresses.json.");
        String from = year(q, Keys.FROM), to = year(q, Keys.TO);
        if (from == null || to == null) return Response.err(400, "from and to are years, like 1969.");
        String shape = q.getOrDefault(Keys.SHAPE, "any");
        boolean all = "all".equals(q.get(OpenApiKeys.RIGHTS));
        int page = 1;
        try { page = Math.max(1, Math.min(SHOWN / ON_PAGE, Integer.parseInt(q.getOrDefault(OpenApiKeys.PAGE, "1")))); } catch (NumberFormatException ignored) { /* the first */ }
        try {
            Map<String, Object> d = Util.map(getJson(NasaSettings.api() + "/search?q=" + enc(words) + "&media_type=" + medium + "&page_size=" + ON_PAGE + "&page=" + page
                    + (from.isEmpty() ? "" : "&year_start=" + from) + (to.isEmpty() ? "" : "&year_end=" + to)).get(OpenApiKeys.COLLECTION));
            List<Object> res = new ArrayList<>();
            long hidden = 0, count = (long) Util.num(Util.map(d.get(OpenApiKeys.METADATA)), OpenApiKeys.TOTAL_HITS);
            for (Map<String, Object> item : Util.maps(d.get(Keys.ITEMS))) {
                Map<String, Object> o = out(item, medium);
                if (o == null) continue;
                double h = Util.num(o, Keys.HEIGHT), r = h > 0 ? Util.num(o, Keys.WIDTH) / h : 1;
                boolean fits = switch (shape) { case "tall" -> r <= 0.8; case "wide" -> r >= 1.25; case "square" -> r > 0.8 && r < 1.25; default -> true; };
                if (!fits || (!all && !Util.truthy(o, OpenApiKeys.SAFE))) { hidden++; continue; }
                more.add(item, o);
                res.add(o);
            }
            return Response.ok(Util.obj(Keys.RESULTS, res, Keys.HIDDEN, hidden, Keys.COUNT, count, OpenApiKeys.PAGE, (long) page, OpenApiKeys.PAGES, Math.min(SHOWN / ON_PAGE, (count + ON_PAGE - 1) / ON_PAGE)));
        } catch (Net.PubError | RuntimeException e) {
            return Response.err(502, "Couldn't search " + SITE_NAME + ": " + e.getMessage());
        }
    }

    /** What a saved item keeps of where it came from: its credit, whose it is, its page, and what to check. */
    public static void keepSource(Map<String, Object> saved, Map<String, Object> o) {
        for (String k : List.of(OpenApiKeys.LICENSE, OpenApiKeys.LICENSE_NAME, OpenApiKeys.LICENSE_URL, OpenApiKeys.CREATOR, Keys.CREDIT, OpenApiKeys.LANDING, Keys.DESCRIPTION)) saved.put(k, o.get(k));
        saved.put(OpenApiKeys.NASA_ID, o.get(Keys.ID));
        if (!Util.truthy(o, OpenApiKeys.SAFE)) saved.put(OpenApiKeys.LICENSE_WARNING, Util.str(o, Keys.WARNING));
    }

    /** Why an item someone else owns isn't saved without a yes, or null. */
    public static Response refused(Map<String, Object> o, Map<String, Object> body) {
        return Util.truthy(o, OpenApiKeys.SAFE) || Util.truthy(body, Keys.ALLOW) ? null : Response.err(400, Util.str(o, Keys.WARNING) + " Save it anyway only if you may use it.");
    }
}
