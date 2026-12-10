package pixelstudios.addons.openapis.commons.pictures;

import pixelstudios.http.Resp;
import pixelstudios.addons.openapis.commons.Commons;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Saving a Wikimedia Commons picture or SVG drawing into Catalog → Images (POST /api/commons/save), and Wikidata's names. */
final class CommonsPictures {
    private CommonsPictures() {}

    static final long MAX_BYTES = 25L * 1024 * 1024;
    static String wikidata() { return Config.get("wikidataApi").replaceAll("/+$", ""); }

    /** Wikidata items by name, for depicts= (a picture that shows this). */
    static Resp depicts(Map<String, String> q) {
        String words = q.getOrDefault("q", "").strip();
        if (words.isEmpty() || words.length() > 100) return Resp.err(400, "Type what the picture should show.");
        if (wikidata().isEmpty()) return Resp.err(400, "wikidataApi isn't set in settings.txt.");
        try {
            Map<String, Object> d = Commons.getJson(wikidata() + "?action=wbsearchentities&format=json&language=en&uselang=en&type=item&limit=8&search=" + Net.enc(words));
            List<Object> out = new ArrayList<>();
            for (Map<String, Object> x : U.maps(d.get("search"))) out.add(U.obj("id", U.str(x, "id"), "label", U.str(x, "label"), "description", U.str(x, "description")));
            return Resp.ok(U.obj("results", out));
        } catch (Net.PubError | RuntimeException e) {
            return Resp.err(502, "Couldn't look it up on Wikidata: " + e.getMessage());
        }
    }

    static Resp save(Map<String, Object> body) {
        String title = U.str(body, "title").strip();
        if (!title.startsWith("File:") || title.length() > 300 || title.contains("|")) return Resp.err(400, "Pick a result to save.");
        List<Object> tags = MediaDetails.tags(body.get("tags"));
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        synchronized (Store.LOCK) {   // saved before: the same picture
            for (Map<String, Object> x : Store.IMAGES.values())
                if (U.str(x, "commons_title").equals(title)) return Resp.ok(U.obj("image", Library.imageOut(x), "existing", true));
        }
        Path tmp = null;
        try {
            Map<String, Object> d = Commons.getJson(Commons.query("&titles=" + Net.enc(title)));   // its details from Commons itself, not from the page
            List<Map<String, Object>> pages = U.maps(U.map(d.get("query")).get("pages"));
            Map<String, Object> o = pages.isEmpty() ? null : Commons.out(pages.get(0));
            if (o == null) return Resp.err(400, "Its licence isn't one the studio uses (only CC0, public domain, CC BY and, when you allow it, CC BY-SA).");
            if (!U.truthy(o, "safe") && !U.truthy(body, "allow"))
                return Resp.err(400, "Its licence (" + U.str(o, "license_name") + ") is share-alike: " + U.str(o, "warning") + " Save it anyway only if that's fine for this use.");
            boolean svg = U.str(o, "mime").equals("image/svg+xml");
            String ext = svg ? ".svg" : switch (U.str(o, "mime")) { case "image/png" -> ".png"; case "image/jpeg" -> ".jpg"; case "image/webp" -> ".webp"; case "image/gif" -> ".gif"; default -> ""; };
            if (ext.isEmpty()) return Resp.err(400, "It isn't a picture the studio can use (" + U.str(o, "mime") + ").");
            String src = U.str(o, "url");
            if (!src.startsWith("https://") && !src.startsWith("http://")) return Resp.err(400, "Wikimedia Commons has no file for this one.");
            tmp = Files.createTempFile("pixel-commons-", ext);
            HttpResponse<InputStream> r = Net.fetchFile(src, Commons.api(), Map.of("User-Agent", Commons.UA), Duration.ofSeconds(120));   // (code review 2026-12-08 #47) https, no redirect to this Mac
            if (r.statusCode() != 200) return Resp.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            long limit = svg ? Images.SVG_MAX : MAX_BYTES;
            Net.copyCapped(r.body(), tmp, limit, "over " + (limit / 1_000_000) + " MB");
            synchronized (Store.LOCK) {
                String saved = svg ? Images.saveSvg(Layout.dir("images").resolve("library"), Files.readString(tmp), U.str(o, "name"))   // its code, cleaned
                        : Images.save(tmp, "x" + ext, "library", U.str(o, "name"), 2048);
                Map<String, Object> img = MediaStore.addImage(U.str(o, "name"), saved, "commons", tags);
                for (String k : List.of("license", "license_name", "license_url", "creator", "credit", "landing")) img.put(k, o.get(k));
                img.put("commons_title", title);
                if (!U.truthy(o, "safe")) img.put("license_warning", U.str(o, "warning"));
                MediaStore.saveImageAndIndex(img);
                return Resp.ok(U.obj("image", Library.imageOut(img), "existing", false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Resp.saveFailed(e, "Wikimedia Commons");
        } finally {
            U.deleteQuietly(tmp);
        }
    }
}
