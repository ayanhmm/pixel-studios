package pixelstudios.addons.openapis.nasa.videos;

import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.addons.openapis.nasa.Nasa;
import pixelstudios.addons.openapis.nasa.NasaSettings;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.Videos;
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
import java.util.Map;

/** Saving a NASA video into Catalog → Videos (POST /api/nasa/videos/save). */
final class NasaVideos {
    private NasaVideos() {}

    static Response save(Map<String, Object> body) {
        String id = Nasa.id(body.get(Keys.ID));
        if (id.isEmpty()) return Response.err(400, "Pick a result to save.");
        String quality = Videos.quality(Util.str(body, Keys.QUALITY));
        if (quality == null) return Response.err(400, "quality is original, 1080, 720, 480 or 360.");
        double[] sp = Videos.span(body.get(Keys.START), body.get(Keys.LENGTH));
        if (sp == null) return Response.err(400, "start and length are seconds (length at most " + (long) Videos.MAX_LENGTH + ").");
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        synchronized (Store.LOCK) {   // saved before at this quality and part: the same video
            for (Map<String, Object> x : Store.VIDEOS.values())
                if (Util.str(x, OpenApiKeys.NASA_ID).equals(id) && Util.str(x, Keys.QUALITY).equals(quality) && Util.num(x, Keys.FROM) == sp[0] && Util.num(x, OpenApiKeys.LENGTH_ASKED) == sp[1])
                    return Response.ok(Util.obj(Keys.VIDEO, Videos.out(x), OpenApiKeys.EXISTING, true));
        }
        Path tmp = null;
        try {
            Map<String, Object> o = Nasa.one(id, "video", (item, out) -> { });   // its details from NASA itself, not from the page
            if (o == null) return Response.err(400, "NASA's library has no video with that id.");
            Response no = Nasa.refused(o, body);
            if (no != null) return no;
            Map<String, String> files = NasaVideoFiles.of(id);
            String copy = NasaVideoFiles.pick(files, quality);
            if (copy.isEmpty()) return Response.err(400, "NASA's library has no file the studio can read for this one.");
            HttpResponse<InputStream> r = Net.fetchFile(files.get(copy), NasaSettings.files(), Map.of("User-Agent", Nasa.UA), Duration.ofMinutes(10));
            if (r.statusCode() != 200) return Response.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            String tooBig = "It's over " + (Videos.MAX_DOWNLOAD / 1_000_000) + " MB at that quality, the most the studio downloads: pick a lower one.";
            if (r.headers().firstValueAsLong("content-length").orElse(0) > Videos.MAX_DOWNLOAD) { r.body().close(); return Response.err(400, tooBig); }   // told before a byte of it comes
            tmp = Files.createTempFile("pixel-nasa-video-", ".bin");
            Net.copyCapped(r.body(), tmp, Videos.MAX_DOWNLOAD, tooBig);
            Map<String, Object> made = Videos.convert(tmp, Util.str(o, Keys.NAME), quality, sp[0], sp[1]);
            synchronized (Store.LOCK) {
                Map<String, Object> v = Videos.add(Util.str(o, Keys.NAME), made, "nasa", tags);
                Nasa.keepSource(v, o);
                v.put(Keys.FROM, sp[0]);
                v.put(OpenApiKeys.LENGTH_ASKED, sp[1]);
                Videos.save(v);
                return Response.ok(Util.obj(Keys.VIDEO, Videos.out(v), OpenApiKeys.EXISTING, false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Response.saveFailed(e, "NASA's library");
        } finally {
            Util.deleteQuietly(tmp);
        }
    }
}
