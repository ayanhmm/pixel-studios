package pixelstudios.addons.openapis.commons;

import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.catalog.Transparency;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the two Wikimedia Commons folders (pictures, videos) share: its address ({@code commonsApi}, in this folder's
 * its config file), the search with its licences and filters, and reading a result. The studio itself has none of it.
 *
 * <p>GET /api/commons/search?q=&amp;type=svg|photo|png|any|video&amp;shape=any|tall|wide|square&amp;license=&amp;logos=1&amp;offset=
 * and the narrower filters Commons' own search understands: quality=quality|featured, minw=, minh= (pixels), cat= (a
 * category; deep=1 takes its sub-categories too, falling back to the category alone when that's too big), depicts=Q…
 * (a Wikidata item the picture shows), plain=1 (leave out diagrams, maps, charts and logos), not=word,word (leave out).
 * Only free-to-use licences are offered: CC0, public domain and CC BY by default; CC BY-SA when asked for and marked.
 */
public final class Commons {
    private Commons() {}

    public static final String UA = "PixelStudios/1.0 (local video studio app)";
    private static final String META = "LicenseShortName|License|LicenseUrl|Artist|Credit|ObjectName|AttributionRequired|UsageTerms|Restrictions|Categories|ImageDescription";
    public static String api() { return CommonsSettings.api(); }

    /** A licence as a short code: cc0, pd, by, by-sa, or "" when it isn't one the studio offers. */
    static String licence(Map<String, Object> meta) {
        String code = val(meta, "License").toLowerCase(Locale.ROOT), name = val(meta, "LicenseShortName").toLowerCase(Locale.ROOT);
        String l = code.isEmpty() ? name : code;
        if (val(meta, "Restrictions").toLowerCase(Locale.ROOT).contains("trademark")) return "";   // a logo or brand: free as a file, not free to use
        if (l.contains("cc0") || l.contains("cc-zero")) return "cc0";
        if (l.equals("pd") || l.startsWith("pd-") || l.contains("public domain") || l.contains("cc-pd") || l.equals("pdm")) return "pd";
        if (l.contains("nc") || l.contains("nd")) return "";   // non-commercial or no changes: not free to use
        if (l.contains("cc-by-sa") || l.contains("cc by-sa")) return "by-sa";
        if (l.contains("cc-by") || l.contains("cc by")) return "by";
        return "";
    }

    /** A file whose name says it's a logo (Commons doesn't always mark trademarks). */
    static boolean logo(String title) { return title.toLowerCase(Locale.ROOT).matches(".*\\blogos?\\b.*"); }

    static String val(Map<String, Object> meta, String k) { return Util.str(Util.map(meta.get(k)), Keys.VALUE).strip(); }

    /** HTML from Commons (an author's name with a link) as plain text. */
    static String text(String html) {
        return html.replaceAll("(?s)<[^>]*>", " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replaceAll("\\s+", " ").strip();
    }

    /** One file as the page sees it, or null when its licence isn't offered. */
    public static Map<String, Object> out(Map<String, Object> page) {
        List<Map<String, Object>> infos = Util.maps(page.get(page.containsKey(OpenApiKeys.VIDEOINFO) ? "videoinfo" : "imageinfo"));
        if (infos.isEmpty()) return null;
        Map<String, Object> ii = infos.get(0), meta = Util.map(ii.get(OpenApiKeys.EXTMETADATA));
        String lic = licence(meta);
        if (lic.isEmpty()) return null;
        String title = Util.str(page, Keys.TITLE), name = val(meta, "ObjectName").isEmpty() ? title.replaceFirst("^File:", "").replaceFirst("\\.[A-Za-z0-9]+$", "") : text(val(meta, "ObjectName"));
        String author = text(val(meta, "Artist")), short_ = val(meta, "LicenseShortName");
        String credit = "“" + name + "”" + (author.isEmpty() ? "" : " by " + author) + ", " + (short_.isEmpty() ? lic.toUpperCase(Locale.ROOT) : short_) + ", via Wikimedia Commons" + (Util.str(ii, OpenApiKeys.DESCRIPTIONURL).isEmpty() ? "" : " (" + Util.str(ii, OpenApiKeys.DESCRIPTIONURL) + ")");
        Map<String, Object> o = Util.obj(Keys.TITLE, title, Keys.NAME, Util.head(name, 80), Keys.MIME, Util.str(ii, Keys.MIME), Keys.WIDTH, Util.number(ii.get(Keys.WIDTH)), Keys.HEIGHT, Util.number(ii.get(Keys.HEIGHT)), Keys.SIZE, Util.number(ii.get(Keys.SIZE)),
                Keys.URL, Util.str(ii, Keys.URL), Keys.THUMB, Util.str(ii, OpenApiKeys.THUMBURL).isEmpty() ? Util.str(ii, Keys.URL) : Util.str(ii, OpenApiKeys.THUMBURL), OpenApiKeys.LANDING, Util.webUrl(ii.get(OpenApiKeys.DESCRIPTIONURL)),
                OpenApiKeys.LICENSE, lic, OpenApiKeys.LICENSE_NAME, short_, OpenApiKeys.LICENSE_URL, Util.webUrl(val(meta, "LicenseUrl")), OpenApiKeys.CREATOR, author.length() > 200 ? author.substring(0, 200) : author, Keys.CREDIT, credit,
                Keys.CATEGORIES, java.util.Arrays.stream(val(meta, "Categories").split("\\|")).map(String::strip).filter(c -> !c.isEmpty()).limit(8).toList(),
                Keys.DESCRIPTION, Util.cut(text(val(meta, "ImageDescription")), 300),
                OpenApiKeys.SAFE, !lic.equals("by-sa") && !logo(title), Keys.WARNING, (lic.equals("by-sa") ? "Share-alike: what you make with it may have to carry the same licence. Credit the author. " : "")
                        + (logo(title) ? "Looks like a logo: a brand's logo can be a trademark even when the file itself is free. Use it only if it's yours or allowed." : "").strip());
        if (page.containsKey(OpenApiKeys.VIDEOINFO)) {   // a video: how long, and the qualities it can be saved at (its own size and Commons' ready-made copies)
            o.put(Keys.DURATION, ii.get(Keys.DURATION));
            java.util.TreeSet<Long> q = new java.util.TreeSet<>();
            long own = (long) Math.min(Util.num(ii, Keys.WIDTH), Util.num(ii, Keys.HEIGHT));
            for (Map<String, Object> d : Util.maps(ii.get(OpenApiKeys.DERIVATIVES))) q.add((long) Math.min(Util.num(d, Keys.WIDTH), Util.num(d, Keys.HEIGHT)));
            if (own > 0) q.add(own);
            o.put(OpenApiKeys.SHORT_SIDE, own);
            o.put(OpenApiKeys.SIZES, new ArrayList<>(q));
        }
        return o;
    }

    /** One video's page from Commons (videoinfo with its ready-made copies), or null. */
    public static String videoQuery(String extra) {
        return api() + "?action=query&format=json&formatversion=2&prop=videoinfo&viprop=url%7Cmime%7Csize%7Cextmetadata%7Cderivatives&viurlwidth=320&viextmetadatafilter=" + Net.enc(META) + extra;
    }


    /** The narrower filters as words for Commons' search (CirrusSearch), or an error message starting with "!". */
    static String filters(Map<String, String> q, boolean deep) {
        StringBuilder f = new StringBuilder();
        String quality = q.getOrDefault(Keys.QUALITY, "");
        if (quality.equals("quality")) f.append(" incategory:Quality_images");
        if (quality.equals("featured")) f.append(" incategory:\"Featured_pictures_on_Wikimedia_Commons\"");
        for (String[] k : new String[][]{{"minw", "filew"}, {"minh", "fileh"}}) {
            String v = q.getOrDefault(k[0], "").strip();
            if (v.isEmpty()) continue;
            if (!v.matches("[0-9]{1,5}")) return "!" + k[0] + " must be a number of pixels";
            f.append(" ").append(k[1]).append(":>").append(Math.max(0, Integer.parseInt(v) - 1));
        }
        String cat = q.getOrDefault(OpenApiKeys.CAT, "").strip().replace('_', ' ');
        if (!cat.isEmpty()) {
            if (!cat.matches("[\\p{L}\\p{M}\\p{N} ,.'()&-]{1,100}")) return "!That category name has characters Commons' search can't take.";
            f.append(deep ? " deepcat:\"" : " incategory:\"").append(cat.replace(' ', '_')).append('"');
        }
        String dep = q.getOrDefault(OpenApiKeys.DEPICTS, "").strip().toUpperCase(Locale.ROOT);
        if (!dep.isEmpty()) {
            if (!dep.matches("Q[0-9]{1,12}")) return "!depicts must be a Wikidata item like Q146 (find one with depicts lookup)";
            f.append(" haswbstatement:P180=").append(dep);
        }
        if ("1".equals(q.get(OpenApiKeys.PLAIN))) f.append(" -diagram -map -chart -logo");
        for (String w : q.getOrDefault(OpenApiKeys.NOT, "").split(",")) {
            w = w.strip();
            if (w.isEmpty()) continue;
            if (!w.matches("[\\p{L}\\p{M}\\p{N}-]{1,30}")) return "!Each word to leave out is one word (letters and numbers)";
            f.append(" -").append(w);
        }
        return f.toString();
    }

    public static Map<String, Object> getJson(String url) throws Net.PubError {
        Net.Res r = Net.request("GET", url, Map.of("Accept", "application/json", "User-Agent", UA), null, 30);
        if (r.status() == 429) throw new Net.PubError("Wikimedia Commons says too many searches for now. Try again in a minute.");
        if (r.status() != 200) throw new Net.PubError("Wikimedia Commons answered " + r.status() + ".");
        Object v = Json.parse(new String(r.body(), StandardCharsets.UTF_8));
        if (!(v instanceof Map<?, ?> m)) throw new Net.PubError("Wikimedia Commons sent something unexpected.");
        return Util.map(m);
    }

    public static String query(String extra) {
        return api() + "?action=query&format=json&formatversion=2&prop=imageinfo&iiprop=url%7Cmime%7Csize%7Cextmetadata&iiurlwidth=320&iiextmetadatafilter=" + Net.enc(META) + extra;
    }

    public static Response search(Map<String, String> q) {
        String words = q.getOrDefault(Keys.Q, "").strip();
        if (words.isEmpty() || words.length() > 200) return Response.err(400, "Type what to search for.");
        if (api().isEmpty()) return Response.err(400, "commonsApi isn't set in the Wikimedia Commons add-on's addresses.json.");
        String type = List.of("svg", "photo", "png", "any", "video").contains(q.getOrDefault(Keys.TYPE, "")) ? q.get(Keys.TYPE) : "svg";
        String shape = List.of("tall", "wide", "square").contains(q.getOrDefault(Keys.SHAPE, "")) ? q.get(Keys.SHAPE) : "any";
        // which licences: free (CC0, public domain, CC BY; the default), nocredit (CC0 and public domain), one of cc0 | pd |
        // by | by-sa, or all (the free ones and share-alike); logos=1 also shows files that look like a brand's logo.
        // sa=1 (older pages) = all + logos.
        boolean sa = "1".equals(q.get(OpenApiKeys.SA));
        String lic = sa ? "all" : q.getOrDefault(OpenApiKeys.LICENSE, "free");
        List<String> allowed = switch (lic) { case "nocredit" -> List.of("cc0", "pd"); case "cc0", "pd", "by", "by-sa" -> List.of(lic); case "all" -> List.of("cc0", "pd", "by", "by-sa"); default -> List.of("cc0", "pd", "by"); };
        boolean logos = sa || "1".equals(q.get(OpenApiKeys.LOGOS));
        String mime = switch (type) { case "svg" -> " filemime:image/svg+xml"; case "photo" -> " filemime:image/jpeg"; case "png" -> " filemime:image/png"; case "video" -> " filetype:video"; default -> " filetype:bitmap|drawing"; };
        boolean video = type.equals("video");
        int offset = 0;
        try { offset = Math.max(0, Math.min(5000, Integer.parseInt(q.getOrDefault(Keys.OFFSET, "0")))); } catch (NumberFormatException ignored) { /* 0 */ }
        boolean deep = "1".equals(q.get(OpenApiKeys.DEEP));
        String narrow = filters(q, deep), note = "";
        if (narrow.startsWith("!")) return Response.err(400, narrow.substring(1));
        try {
            Map<String, Object> d;
            try {
                d = getJson((video ? videoQuery("") : query("")) + "&generator=search&gsrnamespace=6&gsrlimit=40&gsroffset=" + offset + "&gsrsearch=" + Net.enc(words + mime + narrow));
                if (deep && (d.containsKey(Keys.ERROR) || String.valueOf(d.get(OpenApiKeys.WARNINGS)).toLowerCase(Locale.ROOT).matches("(?s).*(deepcat|deep category).*"))) throw new Net.PubError("deepcat");   // Commons: "Deep category search timed out"
            } catch (Net.PubError e) {
                if (!deep) throw e;
                narrow = filters(q, false);   // too big a tree of categories: the category alone
                note = "That category has too many sub-categories to search them all, so only the category itself was searched.";
                d = getJson((video ? videoQuery("") : query("")) + "&generator=search&gsrnamespace=6&gsrlimit=40&gsroffset=" + offset + "&gsrsearch=" + Net.enc(words + mime + narrow));
            }
            List<Map<String, Object>> pages = new ArrayList<>(Util.maps(Util.map(d.get(Keys.QUERY)).get(OpenApiKeys.PAGES)));
            pages.sort((a, b) -> Double.compare(Util.num(a, Keys.INDEX), Util.num(b, Keys.INDEX)));   // in Commons' order of relevance
            List<Object> res = new ArrayList<>();
            int hidden = 0;
            for (Map<String, Object> p : pages) {
                Map<String, Object> o = out(p);
                if (o == null || !allowed.contains(Util.str(o, OpenApiKeys.LICENSE)) || (!logos && logo(Util.str(o, Keys.TITLE)))) { hidden++; continue; }
                double w = Util.num(o, Keys.WIDTH), h = Util.num(o, Keys.HEIGHT), r = h > 0 ? w / h : 1;
                if ((shape.equals("tall") && r > 0.8) || (shape.equals("wide") && r < 1.25) || (shape.equals("square") && (r < 0.8 || r > 1.25))) { hidden++; continue; }
                res.add(o);
            }
            // no background (for props): marked from the file type and the checks kept; transparent=1 looks at the rest and keeps only those
            boolean bare = !video && "1".equals(q.get(Keys.TRANSPARENT));
            if (!video) Transparency.mark(res, (x) -> new Transparency.Item("commons:" + Util.str(x, Keys.TITLE), Util.str(x, Keys.MIME), Util.str(x, Keys.THUMB), Util.str(x, Keys.URL)), bare);
            if (bare) {
                int before = res.size();
                res.removeIf((o) -> !Boolean.TRUE.equals(Util.map(o).get(Keys.TRANSPARENT)));
                hidden += before - res.size();
                if (before > res.size()) note = (note.isEmpty() ? "" : note + " ") + (before - res.size()) + " with a background (or that couldn't be checked) left out.";
            }
            Object next = Util.map(d.get(OpenApiKeys.CONTINUE)).get(OpenApiKeys.GSROFFSET);
            return Response.ok(Util.obj(Keys.RESULTS, res, Keys.HIDDEN, (long) hidden, Keys.OFFSET, (long) offset, OpenApiKeys.NEXT, next instanceof Number n ? n.longValue() : null,
                    OpenApiKeys.SEARCHED, (words + mime + narrow).strip(), Keys.NOTE, note));
        } catch (Net.PubError | RuntimeException e) {
            return Response.err(502, "Couldn't search Wikimedia Commons: " + e.getMessage());
        }
    }
}
