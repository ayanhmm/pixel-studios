package pixelstudios.addons.openapis.openverse.pictures;

import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.addons.openapis.openverse.Openverse;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Transparency;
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
import java.util.Locale;
import java.util.Map;

/**
 * Openverse pictures. GET /api/openverse/images/search?q=&amp;category=photograph|illustration|digitized_artwork
 * &amp;aspect_ratio=tall|wide|square&amp;size=small|medium|large&amp;extension=jpg|png|svg|gif&amp;source=&amp;excluded_source=
 * &amp;license_type=&amp;all=1&amp;page=; POST /api/openverse/images/save {id, tags?, allow?: true} (into Catalog → Images).
 */
final class OpenversePictures {
    private OpenversePictures() {}

    /** One picture result as the page sees it. */
    static Map<String, Object> imageOut(Map<String, Object> x) {
        String lic = Util.str(x, OpenApiKeys.LICENSE);
        return Util.obj(Keys.ID, Util.str(x, Keys.ID), Keys.TITLE, Util.str(x, Keys.TITLE).isBlank() ? "Untitled" : Util.str(x, Keys.TITLE), OpenApiKeys.CREATOR, Util.str(x, OpenApiKeys.CREATOR),
                OpenApiKeys.CREATOR_URL, Util.webUrl(x.get(OpenApiKeys.CREATOR_URL)), OpenApiKeys.LICENSE, lic, OpenApiKeys.LICENSE_VERSION, Util.str(x, OpenApiKeys.LICENSE_VERSION), OpenApiKeys.LICENSE_URL, Util.webUrl(x.get(OpenApiKeys.LICENSE_URL)),
                OpenApiKeys.LANDING, Util.webUrl(x.get(OpenApiKeys.FOREIGN_LANDING_URL)), Keys.URL, Util.str(x, Keys.URL), Keys.THUMB, Util.str(x, Keys.THUMBNAIL).isBlank() ? Util.str(x, Keys.URL) : Util.str(x, Keys.THUMBNAIL),
                Keys.WIDTH, Util.number(x.get(Keys.WIDTH)), Keys.HEIGHT, Util.number(x.get(Keys.HEIGHT)), OpenApiKeys.FILETYPE, Util.str(x, OpenApiKeys.FILETYPE), Keys.CATEGORY, Util.str(x, Keys.CATEGORY), Keys.SOURCE, Util.str(x, Keys.SOURCE),
                OpenApiKeys.ATTRIBUTION, Util.str(x, OpenApiKeys.ATTRIBUTION), Keys.TAGS, Openverse.tagsOf(x), OpenApiKeys.SAFE, Openverse.safe(lic), Keys.WARNING, Openverse.warning(lic));
    }

    static Response imageSearch(Map<String, String> q) {
        String words = q.getOrDefault(Keys.Q, "").strip();
        if (words.isEmpty() || words.length() > 200) return Response.err(400, "Type what to search for.");
        if (Openverse.api().isEmpty()) return Response.err(400, "openverseApi isn't set in its add-on's addresses.json.");
        StringBuilder url = new StringBuilder(Openverse.api()).append("/images/?q=").append(Net.enc(words)).append("&page_size=20&mature=false");
        if (!"1".equals(q.get(Keys.ALL))) url.append("&license=cc0,pdm,by");
        if (List.of("photograph", "illustration", "digitized_artwork").contains(q.getOrDefault(Keys.CATEGORY, ""))) url.append("&category=").append(q.get(Keys.CATEGORY));
        if (List.of("tall", "wide", "square").contains(q.getOrDefault(OpenApiKeys.ASPECT_RATIO, ""))) url.append("&aspect_ratio=").append(q.get(OpenApiKeys.ASPECT_RATIO));
        if (List.of("small", "medium", "large").contains(q.getOrDefault(Keys.SIZE, ""))) url.append("&size=").append(q.get(Keys.SIZE));
        String bad = Openverse.common(q, url);
        if (bad != null) return Response.err(400, bad);
        int page = Openverse.page(q);
        url.append("&page=").append(page);
        try {
            Map<String, Object> d = Openverse.getJson(url.toString());
            List<Object> res = new ArrayList<>();
            for (Map<String, Object> x : Util.maps(d.get(Keys.RESULTS))) res.add(imageOut(x));
            // no background (for props): marked from the file type and the checks kept; transparent=1 looks at the rest and keeps only those
            boolean bare = "1".equals(q.get(Keys.TRANSPARENT));
            Transparency.mark(res, (x) -> new Transparency.Item("openverse:" + Util.str(x, Keys.ID), Util.truthy(x, OpenApiKeys.FILETYPE) ? Util.str(x, OpenApiKeys.FILETYPE) : Util.str(x, Keys.URL).replaceAll("^.*\\.", ""), Util.str(x, Keys.THUMB), Util.str(x, Keys.URL)), bare);
            int left = 0;
            if (bare) { int before = res.size(); res.removeIf((o) -> !Boolean.TRUE.equals(Util.map(o).get(Keys.TRANSPARENT))); left = before - res.size(); }
            return Response.ok(Util.obj(Keys.RESULTS, res, Keys.COUNT, d.get(OpenApiKeys.RESULT_COUNT), OpenApiKeys.PAGE, (long) page, OpenApiKeys.PAGES, d.get(OpenApiKeys.PAGE_COUNT), Keys.HIDDEN, (long) left));
        } catch (Net.PubError | RuntimeException e) {
            return Response.err(502, "Couldn't search Openverse: " + e.getMessage());
        }
    }

    /** Saves a picture into Catalog → Images with its licence, creator and credit, tagged openverse. */
    static Response imageSave(Map<String, Object> body) {
        String id = Util.str(body, Keys.ID);
        if (!id.matches("[0-9a-fA-F-]{8,64}")) return Response.err(400, "Pick a result to save.");
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        synchronized (Store.LOCK) {
            for (Map<String, Object> x : Store.IMAGES.values())
                if (Util.str(x, OpenApiKeys.OPENVERSE_ID).equals(id)) return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(x), OpenApiKeys.EXISTING, true));
        }
        Path tmp = null;
        try {
            Map<String, Object> o = imageOut(Openverse.getJson(Openverse.api() + "/images/" + id + "/"));   // its details from Openverse itself
            if (!Util.truthy(o, OpenApiKeys.SAFE) && !Util.truthy(body, Keys.ALLOW))
                return Response.err(400, "Its licence (" + Util.str(o, OpenApiKeys.LICENSE).toUpperCase(Locale.ROOT) + ") has limits: " + Util.str(o, Keys.WARNING) + " Save it anyway only if you've checked it's fine for this use.");
            String src = Util.str(o, Keys.URL);
            if (!src.startsWith("https://") && !src.startsWith("http://")) return Response.err(400, "Openverse has no file for this one.");
            String ft = Util.str(o, OpenApiKeys.FILETYPE).toLowerCase(Locale.ROOT);
            if (ft.isEmpty()) ft = src.replaceFirst("[?#].*", "").replaceFirst(".*\\.", "").toLowerCase(Locale.ROOT);
            boolean svg = ft.equals("svg");
            String ext = svg ? ".svg" : switch (ft) { case "png" -> ".png"; case "jpg", "jpeg" -> ".jpg"; case "webp" -> ".webp"; case "gif" -> ".gif"; default -> ""; };
            if (ext.isEmpty()) return Response.err(400, "It isn't a picture the studio can use (" + ft + ").");
            tmp = Files.createTempFile("pixel-openverse-", ext);
            HttpResponse<InputStream> r = Net.fetchFile(src, Openverse.api(), Map.of("User-Agent", "PixelStudios/1 (local app)"), Duration.ofSeconds(120));   // (code review 2026-12-08 #47) https, no redirect to this Mac
            if (r.statusCode() != 200) return Response.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            long limit = svg ? Images.SVG_MAX : 25L * 1024 * 1024;
            Net.copyCapped(r.body(), tmp, limit, "over " + (limit / 1_000_000) + " MB");
            synchronized (Store.LOCK) {
                String name = Util.str(o, Keys.TITLE).length() > 80 ? Util.str(o, Keys.TITLE).substring(0, 80) : Util.str(o, Keys.TITLE);
                String saved = svg ? Images.saveSvg(CatalogFiles.get().libraryPictures(), Files.readString(tmp), name) : Images.save(tmp, "x" + ext, "library", name, 2048);
                Map<String, Object> img = MediaStore.addImage(name, saved, "openverse", tags);
                for (String k : List.of("license", "license_url", "creator", "landing")) img.put(k, o.get(k));
                img.put(OpenApiKeys.LICENSE_NAME, Util.str(o, OpenApiKeys.LICENSE).toUpperCase(Locale.ROOT) + (Util.str(o, OpenApiKeys.LICENSE_VERSION).isEmpty() ? "" : " " + Util.str(o, OpenApiKeys.LICENSE_VERSION)));
                img.put(Keys.CREDIT, Util.str(o, OpenApiKeys.ATTRIBUTION));
                img.put(OpenApiKeys.OPENVERSE_ID, id);
                if (!Util.truthy(o, OpenApiKeys.SAFE)) img.put(OpenApiKeys.LICENSE_WARNING, Util.str(o, Keys.WARNING));
                MediaStore.saveImageAndIndex(img);
                return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(img), OpenApiKeys.EXISTING, false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Response.saveFailed(e, "Openverse");
        } finally {
            Util.deleteQuietly(tmp);
        }
    }
}
