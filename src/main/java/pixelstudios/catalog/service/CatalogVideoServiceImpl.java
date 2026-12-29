package pixelstudios.catalog.service;

import pixelstudios.util.Keys;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.Videos;
import pixelstudios.catalog.api.CatalogVideoService;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.util.FileTypes;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Uploading, changing and deleting the Catalog's videos. */
public final class CatalogVideoServiceImpl implements CatalogVideoService {
    @Override public Response upload(Path upload, String filename, Map<String, String> query) {
        try {
            if (upload == null || !FileTypes.VIDEO_EXT.contains(FileTypes.ext(Path.of(filename)))) return Response.err(400, "Choose a video file (MP4, MOV, WebM or M4V).");
            String quality = Videos.quality(query.get(Keys.QUALITY));
            if (quality == null) return Response.err(400, "quality is original, 1080, 720, 480 or 360.");
            double[] sp = Videos.span(query.get(Keys.START), query.get(Keys.LENGTH));
            if (sp == null) return Response.err(400, "start and length are seconds (length at most " + (long) Videos.MAX_LENGTH + ").");
            String title = query.getOrDefault(Keys.NAME, "").strip();
            if (title.isEmpty()) title = Util.stem(Path.of(filename).getFileName().toString());
            if (title.length() > 80) title = Util.head(title, 80).strip();
            List<Object> tags = MediaDetails.tags(query.get(Keys.TAGS));
            if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
            String bad = MediaDetails.editError(MediaDetails.sentWith(query));
            if (bad != null) return Response.err(400, bad);
            Map<String, Object> made = Videos.convert(upload, title, quality, sp[0], sp[1]);
            synchronized (Store.LOCK) {
                Map<String, Object> v = Videos.add(title, made, "upload", tags);
                MediaDetails.applyEdit(v, MediaDetails.sentWith(query), false);
                Videos.save(v);
                return Response.ok(Videos.out(v));
            }
        } catch (IllegalArgumentException e) {
            return Response.err(400, e.getMessage());
        } catch (IOException e) {
            return Response.err(500, "Couldn't keep it: " + e.getMessage());
        } finally {
            Util.deleteQuietly(upload);
        }
    }

    @Override public Response edit(String id, Map<String, Object> body) {
        Map<String, Object> e = Store.VIDEOS.get(id);
        if (e == null) return missing();
        String bad = MediaDetails.editError(body);
        if (bad != null) return Response.err(400, bad);
        MediaDetails.applyEdit(e, body, true);
        Videos.save(e);
        return Response.ok(Videos.out(e));
    }

    @Override public Response delete(String id, boolean force) {
        Map<String, Object> e = Store.VIDEOS.get(id);
        if (e == null) return missing();
        List<String> users = Videos.usedBy(Util.str(e, Keys.ID));
        if (!users.isEmpty() && !force)
            return Response.err(409, "It's used by " + String.join(", ", users.subList(0, Math.min(3, users.size()))) + (users.size() > 3 ? " and more" : "") + ". Delete it anyway?");
        MediaDetails.toBin(Store::removeVideo, "catalog-video", e, Videos.dir().resolve(Util.str(e, Keys.ID) + ".json"), Bin.ud(Util.str(e, Keys.FILE)), Bin.ud(Util.str(e, Keys.POSTER)));
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response unanswered(String id) { return Store.VIDEOS.get(id) == null ? missing() : null; }

    private static Response missing() { return Response.err(404, "No such video."); }
}
