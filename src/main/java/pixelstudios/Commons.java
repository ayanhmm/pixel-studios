package pixelstudios;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Wikimedia Commons (the free media library behind Wikipedia, no account or key): find SVG drawings, photos and other
 * pictures and save one into your images (Catalog → Images) with its licence, author, credit line and source page.
 *
 * <p>Its address is {@code commonsApi} in settings.txt (the MediaWiki API). Searches and downloads are made by the
 * studio (never the page), outside the lock. Only free-to-use licences are offered: CC0, public domain and CC BY by
 * default; CC BY-SA (share-alike) when asked for, marked, and saved only when the owner says so. Anything else (GFDL
 * only, unknown, fair use) is never shown or saved. An SVG is saved as its code (cleaned, see {@link Images#cleanSvg}),
 * never as a picture of it.
 *
 * <p>GET /api/commons/search?q=&amp;type=svg|photo|png|any&amp;shape=any|tall|wide|square&amp;license=&amp;logos=1&amp;offset=
 * and the narrower filters Commons' own search understands: quality=quality|featured, minw=, minh= (pixels), cat= (a
 * category; deep=1 takes its sub-categories too, falling back to the category alone when that's too big), depicts=Q…
 * (a Wikidata item the picture shows), plain=1 (leave out diagrams, maps, charts and logos), not=word,word (leave out).
 * type=video finds videos (each with its duration and the qualities it can be saved at; saved by {@link Videos}).
 * GET /api/commons/depicts?q= finds Wikidata items by name for depicts=. POST /api/commons/save {title, tags?, allow?: true}.
 */
final class Commons {
    private Commons() {}

    static final long MAX_BYTES = 25L * 1024 * 1024;
    private static final String UA = "PixelStudios/1.0 (local video studio app)";
    private static final HttpClient CLIENT = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();
    private static final String META = "LicenseShortName|License|LicenseUrl|Artist|Credit|ObjectName|AttributionRequired|UsageTerms|Restrictions|Categories|ImageDescription";
    static String wikidata() { return Config.get("wikidataApi").replaceAll("/+$", ""); }

    static String api() { return Config.get("commonsApi").replaceAll("/+$", ""); }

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

    static String val(Map<String, Object> meta, String k) { return U.str(U.map(meta.get(k)), "value").strip(); }

    /** HTML from Commons (an author's name with a link) as plain text. */
    static String text(String html) {
        return html.replaceAll("(?s)<[^>]*>", " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replaceAll("\\s+", " ").strip();
    }

    /** One file as the page sees it, or null when its licence isn't offered. */
    static Map<String, Object> out(Map<String, Object> page) {
        List<Map<String, Object>> infos = U.maps(page.get(page.containsKey("videoinfo") ? "videoinfo" : "imageinfo"));
        if (infos.isEmpty()) return null;
        Map<String, Object> ii = infos.get(0), meta = U.map(ii.get("extmetadata"));
        String lic = licence(meta);
        if (lic.isEmpty()) return null;
        String title = U.str(page, "title"), name = val(meta, "ObjectName").isEmpty() ? title.replaceFirst("^File:", "").replaceFirst("\\.[A-Za-z0-9]+$", "") : text(val(meta, "ObjectName"));
        String author = text(val(meta, "Artist")), short_ = val(meta, "LicenseShortName");
        String credit = "“" + name + "”" + (author.isEmpty() ? "" : " by " + author) + ", " + (short_.isEmpty() ? lic.toUpperCase(Locale.ROOT) : short_) + ", via Wikimedia Commons" + (U.str(ii, "descriptionurl").isEmpty() ? "" : " (" + U.str(ii, "descriptionurl") + ")");
        Map<String, Object> o = U.obj("title", title, "name", name.length() > 80 ? name.substring(0, 80) : name, "mime", U.str(ii, "mime"), "width", ii.get("width"), "height", ii.get("height"), "size", ii.get("size"),
                "url", U.str(ii, "url"), "thumb", U.str(ii, "thumburl").isEmpty() ? U.str(ii, "url") : U.str(ii, "thumburl"), "landing", U.str(ii, "descriptionurl"),
                "license", lic, "license_name", short_, "license_url", val(meta, "LicenseUrl"), "creator", author.length() > 200 ? author.substring(0, 200) : author, "credit", credit,
                "categories", java.util.Arrays.stream(val(meta, "Categories").split("\\|")).map(String::strip).filter(c -> !c.isEmpty()).limit(8).toList(),
                "description", cut(text(val(meta, "ImageDescription")), 300),
                "safe", !lic.equals("by-sa") && !logo(title), "warning", (lic.equals("by-sa") ? "Share-alike: what you make with it may have to carry the same licence. Credit the author. " : "")
                        + (logo(title) ? "Looks like a logo: a brand's logo can be a trademark even when the file itself is free. Use it only if it's yours or allowed." : "").strip());
        if (page.containsKey("videoinfo")) {   // a video: how long, and the qualities it can be saved at (its own size and Commons' ready-made copies)
            o.put("duration", ii.get("duration"));
            java.util.TreeSet<Long> q = new java.util.TreeSet<>();
            long own = (long) Math.min(U.num(ii, "width"), U.num(ii, "height"));
            for (Map<String, Object> d : U.maps(ii.get("derivatives"))) q.add((long) Math.min(U.num(d, "width"), U.num(d, "height")));
            if (own > 0) q.add(own);
            o.put("short_side", own);
            o.put("sizes", new ArrayList<>(q));
        }
        return o;
    }

    /** One video's page from Commons (videoinfo with its ready-made copies), or null. */
    static Map<String, Object> videoPage(String title) throws Net.PubError {
        Map<String, Object> d = getJson(videoQuery("&titles=" + Net.enc(title)));
        List<Map<String, Object>> pages = U.maps(U.map(d.get("query")).get("pages"));
        return pages.isEmpty() ? null : pages.get(0);
    }

    private static String videoQuery(String extra) {
        return api() + "?action=query&format=json&formatversion=2&prop=videoinfo&viprop=url%7Cmime%7Csize%7Cextmetadata%7Cderivatives&viurlwidth=320&viextmetadatafilter=" + Net.enc(META) + extra;
    }

    static String cut(String s, int n) { return s.length() > n ? s.substring(0, n - 1) + "…" : s; }

    /** The narrower filters as words for Commons' search (CirrusSearch), or an error message starting with "!". */
    static String filters(Map<String, String> q, boolean deep) {
        StringBuilder f = new StringBuilder();
        String quality = q.getOrDefault("quality", "");
        if (quality.equals("quality")) f.append(" incategory:Quality_images");
        if (quality.equals("featured")) f.append(" incategory:\"Featured_pictures_on_Wikimedia_Commons\"");
        for (String[] k : new String[][]{{"minw", "filew"}, {"minh", "fileh"}}) {
            String v = q.getOrDefault(k[0], "").strip();
            if (v.isEmpty()) continue;
            if (!v.matches("[0-9]{1,5}")) return "!" + k[0] + " must be a number of pixels";
            f.append(" ").append(k[1]).append(":>").append(Math.max(0, Integer.parseInt(v) - 1));
        }
        String cat = q.getOrDefault("cat", "").strip().replace('_', ' ');
        if (!cat.isEmpty()) {
            if (!cat.matches("[\\p{L}\\p{N} ,.'()&-]{1,100}")) return "!That category name has characters Commons' search can't take.";
            f.append(deep ? " deepcat:\"" : " incategory:\"").append(cat.replace(' ', '_')).append('"');
        }
        String dep = q.getOrDefault("depicts", "").strip().toUpperCase(Locale.ROOT);
        if (!dep.isEmpty()) {
            if (!dep.matches("Q[0-9]{1,12}")) return "!depicts must be a Wikidata item like Q146 (find one with depicts lookup)";
            f.append(" haswbstatement:P180=").append(dep);
        }
        if ("1".equals(q.get("plain"))) f.append(" -diagram -map -chart -logo");
        for (String w : q.getOrDefault("not", "").split(",")) {
            w = w.strip();
            if (w.isEmpty()) continue;
            if (!w.matches("[\\p{L}\\p{N}-]{1,30}")) return "!Each word to leave out is one word (letters and numbers)";
            f.append(" -").append(w);
        }
        return f.toString();
    }

    /** Wikidata items by name, for depicts= (a picture that shows this). */
    static Api.Resp depicts(Map<String, String> q) {
        String words = q.getOrDefault("q", "").strip();
        if (words.isEmpty() || words.length() > 100) return Api.Resp.err(400, "Type what the picture should show.");
        if (wikidata().isEmpty()) return Api.Resp.err(400, "wikidataApi isn't set in settings.txt.");
        try {
            Map<String, Object> d = getJson(wikidata() + "?action=wbsearchentities&format=json&language=en&uselang=en&type=item&limit=8&search=" + Net.enc(words));
            List<Object> out = new ArrayList<>();
            for (Map<String, Object> x : U.maps(d.get("search"))) out.add(U.obj("id", U.str(x, "id"), "label", U.str(x, "label"), "description", U.str(x, "description")));
            return Api.Resp.ok(U.obj("results", out));
        } catch (Net.PubError | RuntimeException e) {
            return Api.Resp.err(502, "Couldn't look it up on Wikidata: " + e.getMessage());
        }
    }

    private static Map<String, Object> getJson(String url) throws Net.PubError {
        Net.Res r = Net.request("GET", url, Map.of("Accept", "application/json", "User-Agent", UA), null, 30);
        if (r.status() == 429) throw new Net.PubError("Wikimedia Commons says too many searches for now. Try again in a minute.");
        if (r.status() != 200) throw new Net.PubError("Wikimedia Commons answered " + r.status() + ".");
        Object v = Json.parse(new String(r.body(), StandardCharsets.UTF_8));
        if (!(v instanceof Map<?, ?> m)) throw new Net.PubError("Wikimedia Commons sent something unexpected.");
        return U.map(m);
    }

    private static String query(String extra) {
        return api() + "?action=query&format=json&formatversion=2&prop=imageinfo&iiprop=url%7Cmime%7Csize%7Cextmetadata&iiurlwidth=320&iiextmetadatafilter=" + Net.enc(META) + extra;
    }

    static Api.Resp search(Map<String, String> q) {
        String words = q.getOrDefault("q", "").strip();
        if (words.isEmpty() || words.length() > 200) return Api.Resp.err(400, "Type what to search for.");
        if (api().isEmpty()) return Api.Resp.err(400, "commonsApi isn't set in settings.txt.");
        String type = List.of("svg", "photo", "png", "any", "video").contains(q.getOrDefault("type", "")) ? q.get("type") : "svg";
        String shape = List.of("tall", "wide", "square").contains(q.getOrDefault("shape", "")) ? q.get("shape") : "any";
        // which licences: free (CC0, public domain, CC BY; the default), nocredit (CC0 and public domain), one of cc0 | pd |
        // by | by-sa, or all (the free ones and share-alike); logos=1 also shows files that look like a brand's logo.
        // sa=1 (older pages) = all + logos.
        boolean sa = "1".equals(q.get("sa"));
        String lic = sa ? "all" : q.getOrDefault("license", "free");
        List<String> allowed = switch (lic) { case "nocredit" -> List.of("cc0", "pd"); case "cc0", "pd", "by", "by-sa" -> List.of(lic); case "all" -> List.of("cc0", "pd", "by", "by-sa"); default -> List.of("cc0", "pd", "by"); };
        boolean logos = sa || "1".equals(q.get("logos"));
        String mime = switch (type) { case "svg" -> " filemime:image/svg+xml"; case "photo" -> " filemime:image/jpeg"; case "png" -> " filemime:image/png"; case "video" -> " filetype:video"; default -> " filetype:bitmap|drawing"; };
        boolean video = type.equals("video");
        int offset = 0;
        try { offset = Math.max(0, Math.min(5000, Integer.parseInt(q.getOrDefault("offset", "0")))); } catch (NumberFormatException ignored) { /* 0 */ }
        boolean deep = "1".equals(q.get("deep"));
        String narrow = filters(q, deep), note = "";
        if (narrow.startsWith("!")) return Api.Resp.err(400, narrow.substring(1));
        try {
            Map<String, Object> d;
            try {
                d = getJson((video ? videoQuery("") : query("")) + "&generator=search&gsrnamespace=6&gsrlimit=40&gsroffset=" + offset + "&gsrsearch=" + Net.enc(words + mime + narrow));
                if (deep && (d.containsKey("error") || String.valueOf(d.get("warnings")).toLowerCase(Locale.ROOT).matches("(?s).*(deepcat|deep category).*"))) throw new Net.PubError("deepcat");   // Commons: "Deep category search timed out"
            } catch (Net.PubError e) {
                if (!deep) throw e;
                narrow = filters(q, false);   // too big a tree of categories: the category alone
                note = "That category has too many sub-categories to search them all, so only the category itself was searched.";
                d = getJson((video ? videoQuery("") : query("")) + "&generator=search&gsrnamespace=6&gsrlimit=40&gsroffset=" + offset + "&gsrsearch=" + Net.enc(words + mime + narrow));
            }
            List<Map<String, Object>> pages = new ArrayList<>(U.maps(U.map(d.get("query")).get("pages")));
            pages.sort((a, b) -> Double.compare(U.num(a, "index"), U.num(b, "index")));   // in Commons' order of relevance
            List<Object> res = new ArrayList<>();
            int hidden = 0;
            for (Map<String, Object> p : pages) {
                Map<String, Object> o = out(p);
                if (o == null || !allowed.contains(U.str(o, "license")) || (!logos && logo(U.str(o, "title")))) { hidden++; continue; }
                double w = U.num(o, "width"), h = U.num(o, "height"), r = h > 0 ? w / h : 1;
                if ((shape.equals("tall") && r > 0.8) || (shape.equals("wide") && r < 1.25) || (shape.equals("square") && (r < 0.8 || r > 1.25))) { hidden++; continue; }
                res.add(o);
            }
            // no background (for props): marked from the file type and the checks kept; transparent=1 looks at the rest and keeps only those
            boolean bare = !video && "1".equals(q.get("transparent"));
            if (!video) Transparency.mark(res, (x) -> new Transparency.Item("commons:" + U.str(x, "title"), U.str(x, "mime"), U.str(x, "thumb"), U.str(x, "url")), bare);
            if (bare) {
                int before = res.size();
                res.removeIf((o) -> !Boolean.TRUE.equals(U.map(o).get("transparent")));
                hidden += before - res.size();
                if (before > res.size()) note = (note.isEmpty() ? "" : note + " ") + (before - res.size()) + " with a background (or that couldn't be checked) left out.";
            }
            Object next = U.map(d.get("continue")).get("gsroffset");
            return Api.Resp.ok(U.obj("results", res, "hidden", (long) hidden, "offset", (long) offset, "next", next instanceof Number n ? n.longValue() : null,
                    "searched", (words + mime + narrow).strip(), "note", note));
        } catch (Net.PubError | RuntimeException e) {
            return Api.Resp.err(502, "Couldn't search Wikimedia Commons: " + e.getMessage());
        }
    }

    static Api.Resp save(Map<String, Object> body) {
        String title = U.str(body, "title").strip();
        if (!title.startsWith("File:") || title.length() > 300 || title.contains("|")) return Api.Resp.err(400, "Pick a result to save.");
        List<Object> tags = Library.tags(body.get("tags"));
        if (tags != null && !tags.contains("wikimedia commons")) {   // where it came from, always
            if (tags.size() >= 12) tags.remove(tags.size() - 1);
            tags.add("wikimedia commons");
        }
        if (tags == null) return Api.Resp.err(400, "At most 12 tags, each at most 30 characters.");
        synchronized (Store.LOCK) {   // saved before: the same picture
            for (Map<String, Object> x : Store.IMAGES.values())
                if (U.str(x, "commons_title").equals(title)) return Api.Resp.ok(U.obj("image", Library.imageOut(x), "existing", true));
        }
        Path tmp = null;
        try {
            Map<String, Object> d = getJson(query("&titles=" + Net.enc(title)));   // its details from Commons itself, not from the page
            List<Map<String, Object>> pages = U.maps(U.map(d.get("query")).get("pages"));
            Map<String, Object> o = pages.isEmpty() ? null : out(pages.get(0));
            if (o == null) return Api.Resp.err(400, "Its licence isn't one the studio uses (only CC0, public domain, CC BY and, when you allow it, CC BY-SA).");
            if (!U.truthy(o, "safe") && !U.truthy(body, "allow"))
                return Api.Resp.err(400, "Its licence (" + U.str(o, "license_name") + ") is share-alike: " + U.str(o, "warning") + " Save it anyway only if that's fine for this use.");
            boolean svg = U.str(o, "mime").equals("image/svg+xml");
            String ext = svg ? ".svg" : switch (U.str(o, "mime")) { case "image/png" -> ".png"; case "image/jpeg" -> ".jpg"; case "image/webp" -> ".webp"; case "image/gif" -> ".gif"; default -> ""; };
            if (ext.isEmpty()) return Api.Resp.err(400, "It isn't a picture the studio can use (" + U.str(o, "mime") + ").");
            String src = U.str(o, "url");
            if (!src.startsWith("https://") && !src.startsWith("http://")) return Api.Resp.err(400, "Wikimedia Commons has no file for this one.");
            tmp = Files.createTempFile("pixel-commons-", ext);
            HttpResponse<InputStream> r = CLIENT.send(HttpRequest.newBuilder(URI.create(src)).timeout(Duration.ofSeconds(120)).header("User-Agent", UA).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() != 200) return Api.Resp.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            long limit = svg ? Images.SVG_MAX : MAX_BYTES;
            try (InputStream in = r.body(); var outS = Files.newOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                long n = 0;
                for (int k; (k = in.read(buf)) > 0; ) {
                    n += k;
                    if (n > limit) throw new IOException("over " + (limit / 1_000_000) + " MB");
                    outS.write(buf, 0, k);
                }
            }
            synchronized (Store.LOCK) {
                String saved = svg ? Images.saveSvg(Layout.dir("images").resolve("library"), Files.readString(tmp), U.str(o, "name"))   // its code, cleaned
                        : Images.save(tmp, "x" + ext, "library", U.str(o, "name"), 2048);
                Map<String, Object> img = Library.addImage(U.str(o, "name"), saved, "commons", tags);
                for (String k : List.of("license", "license_name", "license_url", "creator", "credit", "landing")) img.put(k, o.get(k));
                img.put("commons_title", title);
                if (!U.truthy(o, "safe")) img.put("license_warning", U.str(o, "warning"));
                Store.writeJson(Library.imageDir().resolve(U.str(img, "id") + ".json"), img);
                Library.writeIndex();
                return Api.Resp.ok(U.obj("image", Library.imageOut(img), "existing", false));
            }
        } catch (Net.PubError e) {
            return Api.Resp.err(502, "Couldn't reach Wikimedia Commons: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            return Api.Resp.err(400, e.getMessage());
        } catch (IOException | RuntimeException e) {
            return Api.Resp.err(502, "Couldn't save it: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Api.Resp.err(500, "Interrupted");
        } finally {
            if (tmp != null) try { Files.deleteIfExists(tmp); } catch (IOException ignored) { /* best effort */ }
        }
    }
}
