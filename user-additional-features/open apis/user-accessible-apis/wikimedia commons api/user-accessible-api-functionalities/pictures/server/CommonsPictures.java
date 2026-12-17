package pixelstudios.addons.openapis.commons.pictures;

import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.addons.openapis.commons.CommonsSettings;
import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.addons.openapis.commons.Commons;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Store;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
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
    static String wikidata() { return CommonsSettings.wikidataApi(); }

    /** Wikidata items by name, for depicts= (a picture that shows this). */
    static Response depicts(Map<String, String> q) {
        String words = q.getOrDefault(Keys.Q, "").strip();
        if (words.isEmpty() || words.length() > 100) return Response.err(400, "Type what the picture should show.");
        if (wikidata().isEmpty()) return Response.err(400, "wikidataApi isn't set in its add-on's addresses.json.");
        try {
            Map<String, Object> d = Commons.getJson(wikidata() + "?action=wbsearchentities&format=json&language=en&uselang=en&type=item&limit=8&search=" + Net.enc(words));
            List<Object> out = new ArrayList<>();
            for (Map<String, Object> x : Util.maps(d.get(OpenApiKeys.SEARCH))) out.add(Util.obj(Keys.ID, Util.str(x, Keys.ID), Keys.LABEL, Util.str(x, Keys.LABEL), Keys.DESCRIPTION, Util.str(x, Keys.DESCRIPTION)));
            return Response.ok(Util.obj(Keys.RESULTS, out));
        } catch (Net.PubError | RuntimeException e) {
            return Response.err(502, "Couldn't look it up on Wikidata: " + e.getMessage());
        }
    }

    static Response save(Map<String, Object> body) {
        String title = Util.str(body, Keys.TITLE).strip();
        if (!title.startsWith("File:") || title.length() > 300 || title.contains("|")) return Response.err(400, "Pick a result to save.");
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        synchronized (Store.LOCK) {   // saved before: the same picture
            for (Map<String, Object> x : Store.IMAGES.values())
                if (Util.str(x, OpenApiKeys.COMMONS_TITLE).equals(title)) return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(x), OpenApiKeys.EXISTING, true));
        }
        Path tmp = null;
        try {
            Map<String, Object> d = Commons.getJson(Commons.query("&titles=" + Net.enc(title)));   // its details from Commons itself, not from the page
            List<Map<String, Object>> pages = Util.maps(Util.map(d.get(Keys.QUERY)).get(OpenApiKeys.PAGES));
            Map<String, Object> o = pages.isEmpty() ? null : Commons.out(pages.get(0));
            if (o == null) return Response.err(400, "Its licence isn't one the studio uses (only CC0, public domain, CC BY and, when you allow it, CC BY-SA).");
            if (!Util.truthy(o, OpenApiKeys.SAFE) && !Util.truthy(body, Keys.ALLOW))
                return Response.err(400, "Its licence (" + Util.str(o, OpenApiKeys.LICENSE_NAME) + ") is share-alike: " + Util.str(o, Keys.WARNING) + " Save it anyway only if that's fine for this use.");
            boolean svg = Util.str(o, Keys.MIME).equals("image/svg+xml");
            String ext = svg ? ".svg" : switch (Util.str(o, Keys.MIME)) { case "image/png" -> ".png"; case "image/jpeg" -> ".jpg"; case "image/webp" -> ".webp"; case "image/gif" -> ".gif"; default -> ""; };
            if (ext.isEmpty()) return Response.err(400, "It isn't a picture the studio can use (" + Util.str(o, Keys.MIME) + ").");
            String src = Util.str(o, Keys.URL);
            if (!src.startsWith("https://") && !src.startsWith("http://")) return Response.err(400, "Wikimedia Commons has no file for this one.");
            tmp = Files.createTempFile("pixel-commons-", ext);
            HttpResponse<InputStream> r = Net.fetchFile(src, Commons.api(), Map.of("User-Agent", Commons.UA), Duration.ofSeconds(120));   // (code review 2026-12-08 #47) https, no redirect to this Mac
            if (r.statusCode() != 200) return Response.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            long limit = svg ? Images.SVG_MAX : MAX_BYTES;
            Net.copyCapped(r.body(), tmp, limit, "over " + (limit / 1_000_000) + " MB");
            synchronized (Store.LOCK) {
                String saved = svg ? Images.saveSvg(CatalogFiles.get().libraryPictures(), Files.readString(tmp), Util.str(o, Keys.NAME))   // its code, cleaned
                        : Images.save(tmp, "x" + ext, "library", Util.str(o, Keys.NAME), 2048);
                Map<String, Object> img = MediaStore.addImage(Util.str(o, Keys.NAME), saved, "commons", tags);
                for (String k : List.of("license", "license_name", "license_url", "creator", "credit", "landing")) img.put(k, o.get(k));
                img.put(OpenApiKeys.COMMONS_TITLE, title);
                if (!Util.truthy(o, OpenApiKeys.SAFE)) img.put(OpenApiKeys.LICENSE_WARNING, Util.str(o, Keys.WARNING));
                MediaStore.saveImageAndIndex(img);
                return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(img), OpenApiKeys.EXISTING, false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Response.saveFailed(e, "Wikimedia Commons");
        } finally {
            Util.deleteQuietly(tmp);
        }
    }
}
