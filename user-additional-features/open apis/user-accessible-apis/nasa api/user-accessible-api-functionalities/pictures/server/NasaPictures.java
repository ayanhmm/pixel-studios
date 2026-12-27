package pixelstudios.addons.openapis.nasa.pictures;

import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.addons.openapis.nasa.Nasa;
import pixelstudios.addons.openapis.nasa.NasaSettings;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Saving a NASA picture into Catalog → Images (POST /api/nasa/pictures/save). */
final class NasaPictures {
    private NasaPictures() {}

    static final long MAX_BYTES = 25L * 1024 * 1024;
    /** Long side that's enough for a full-screen picture: the smallest copy at least this big is the one downloaded. */
    private static final int ENOUGH = 1900;
    /** The longest side a saved picture keeps (the studio's own size for pictures). */
    private static final int KEPT = 2048;

    static String ext(String url) {
        String u = url.toLowerCase(Locale.ROOT);
        for (String e : List.of(".jpg", ".jpeg", ".png", ".webp", ".gif")) if (u.endsWith(e)) return e.equals(".jpeg") ? ".jpg" : e;
        return "";   // a TIFF original isn't one the studio reads: a ready JPEG copy is used
    }

    private static double side(Map<String, Object> l) { return Math.max(Util.num(l, Keys.WIDTH), Util.num(l, Keys.HEIGHT)); }

    /** The copy to download, and its real size, added to a result: url, width, height, size. */
    static void best(Map<String, Object> item, Map<String, Object> out) {
        Map<String, Object> best = null;
        for (Map<String, Object> l : Nasa.links(item)) {
            if (ext(Util.str(l, OpenApiKeys.HREF)).isEmpty() || Util.num(l, Keys.SIZE) > MAX_BYTES) continue;
            boolean bigger = best == null || side(l) > side(best), enough = best != null && side(best) >= ENOUGH;
            if (enough ? side(l) >= ENOUGH && side(l) < side(best) : bigger) best = l;
        }
        if (best == null) return;
        out.put(Keys.URL, Nasa.file(Util.str(best, OpenApiKeys.HREF)));
        for (String k : List.of(Keys.WIDTH, Keys.HEIGHT, Keys.SIZE)) out.put(k, Util.number(best.get(k)));
    }

    static Response save(Map<String, Object> body) {
        String id = Nasa.id(body.get(Keys.ID));
        if (id.isEmpty()) return Response.err(400, "Pick a result to save.");
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        synchronized (Store.LOCK) {   // saved before: the same picture
            for (Map<String, Object> x : Store.IMAGES.values())
                if (Util.str(x, OpenApiKeys.NASA_ID).equals(id)) return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(x), OpenApiKeys.EXISTING, true));
        }
        Path tmp = null;
        try {
            Map<String, Object> o = Nasa.one(id, "image", NasaPictures::best);   // its details from NASA itself, not from the page
            if (o == null) return Response.err(400, "NASA's library has no picture with that id.");
            Response no = Nasa.refused(o, body);
            if (no != null) return no;
            String src = Util.str(o, Keys.URL);
            if (src.isEmpty()) return Response.err(400, "NASA's library has no file the studio can use for this one.");
            tmp = Files.createTempFile("pixel-nasa-", ext(src));
            HttpResponse<InputStream> r = Net.fetchFile(src, NasaSettings.files(), Map.of("User-Agent", Nasa.UA), Duration.ofSeconds(120));
            if (r.statusCode() != 200) return Response.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            Net.copyCapped(r.body(), tmp, MAX_BYTES, "over " + (MAX_BYTES / 1_000_000) + " MB");
            synchronized (Store.LOCK) {
                Map<String, Object> img = MediaStore.addImage(Util.str(o, Keys.NAME), Images.save(tmp, "x" + ext(src), "library", Util.str(o, Keys.NAME), KEPT), "nasa", tags);
                Nasa.keepSource(img, o);
                MediaStore.saveImageAndIndex(img);
                return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(img), OpenApiKeys.EXISTING, false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Response.saveFailed(e, "NASA's library");
        } finally {
            Util.deleteQuietly(tmp);
        }
    }
}
