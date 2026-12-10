package pixelstudios.addons.openapis.commons.videos;

import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Resp;
import pixelstudios.addons.openapis.commons.Commons;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.store.Store;
import pixelstudios.catalog.Videos;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Saving a Wikimedia Commons video into Catalog → Videos (POST /api/videos/commons). */
final class CommonsVideos {
    private CommonsVideos() {}

    static Map<String, Object> videoPage(String title) throws Net.PubError {
        Map<String, Object> d = Commons.getJson(Commons.videoQuery("&titles=" + Net.enc(title)));
        List<Map<String, Object>> pages = U.maps(U.map(d.get(Keys.QUERY)).get(OpenApiKeys.PAGES));
        return pages.isEmpty() ? null : pages.get(0);
    }

    /** The Commons copy to download for a quality: the smallest WebM or MP4 copy whose short side is at least it,
     *  else the biggest there is, else the original. */
    static String pick(Map<String, Object> info, String quality) {
        String orig = U.str(info, Keys.URL);
        if (quality.equals("original")) return orig;
        int want = Integer.parseInt(quality);
        Map<String, Object> best = null, biggest = null;
        for (Map<String, Object> d : U.maps(info.get(OpenApiKeys.DERIVATIVES))) {
            String type = U.str(d, Keys.TYPE);
            if (!type.startsWith("video/webm") && !type.startsWith("video/mp4")) continue;
            double s = Math.min(U.num(d, Keys.WIDTH), U.num(d, Keys.HEIGHT));
            if (biggest == null || s > Math.min(U.num(biggest, Keys.WIDTH), U.num(biggest, Keys.HEIGHT))) biggest = d;
            if (s >= want - 8 && (best == null || s < Math.min(U.num(best, Keys.WIDTH), U.num(best, Keys.HEIGHT)))) best = d;
        }
        double origShort = Math.min(U.num(info, Keys.WIDTH), U.num(info, Keys.HEIGHT));
        if (best != null) return U.str(best, Keys.SRC);
        if (biggest != null && origShort > 0 && Math.min(U.num(biggest, Keys.WIDTH), U.num(biggest, Keys.HEIGHT)) >= origShort - 8) return U.str(biggest, Keys.SRC);
        return orig;   // the original is smaller than the quality anyway
    }

    static Resp save(Map<String, Object> body) {
        String title = U.str(body, Keys.TITLE).strip();
        if (!title.startsWith("File:") || title.length() > 300 || title.contains("|")) return Resp.err(400, "Pick a result to save.");
        String quality = Videos.quality(U.str(body, Keys.QUALITY));
        if (quality == null) return Resp.err(400, "quality is original, 1080, 720, 480 or 360.");
        double[] sp = Videos.span(body.get(Keys.START), body.get(Keys.LENGTH));
        if (sp == null) return Resp.err(400, "start and length are seconds (length at most " + (long) Videos.MAX_LENGTH + ").");
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        synchronized (Store.LOCK) {   // saved before at this quality and part: the same video
            for (Map<String, Object> x : Store.VIDEOS.values())
                if (U.str(x, OpenApiKeys.COMMONS_TITLE).equals(title) && U.str(x, Keys.QUALITY).equals(quality) && U.num(x, Keys.FROM) == sp[0] && U.num(x, OpenApiKeys.LENGTH_ASKED) == sp[1])
                    return Resp.ok(U.obj(Keys.VIDEO, Videos.out(x), OpenApiKeys.EXISTING, true));
        }
        Path tmp = null;
        try {
            Map<String, Object> page = videoPage(title);   // its details from Commons itself, not from the page
            Map<String, Object> o = page == null ? null : Commons.out(page);
            if (o == null) return Resp.err(400, "Its licence isn't one the studio uses (only CC0, public domain, CC BY and, when you allow it, CC BY-SA).");
            if (!U.truthy(o, OpenApiKeys.SAFE) && !U.truthy(body, Keys.ALLOW))
                return Resp.err(400, "Its licence (" + U.str(o, OpenApiKeys.LICENSE_NAME) + ") is share-alike: " + U.str(o, Keys.WARNING) + " Save it anyway only if that's fine for this use.");
            Map<String, Object> info = U.maps(page.get(OpenApiKeys.VIDEOINFO)).isEmpty() ? U.obj() : U.maps(page.get(OpenApiKeys.VIDEOINFO)).get(0);
            String mime = U.str(info, Keys.MIME);
            if (!mime.startsWith("video/") && !mime.equals("application/ogg")) return Resp.err(400, "It isn't a video (" + mime + ").");
            String src = pick(info, quality);
            if (!src.startsWith("https://") && !src.startsWith("http://")) return Resp.err(400, "Wikimedia Commons has no file for this one.");
            tmp = Files.createTempFile("pixel-commons-video-", ".bin");
            HttpResponse<InputStream> r = Net.fetchFile(src, Commons.api(), Map.of("User-Agent", Videos.UA), Duration.ofMinutes(10));   // (code review 2026-12-08 #47) https, no redirect to this Mac
            if (r.statusCode() != 200) return Resp.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            Net.copyCapped(r.body(), tmp, Videos.MAX_DOWNLOAD, "it's over " + (Videos.MAX_DOWNLOAD / 1_000_000) + " MB: pick a lower quality");
            Map<String, Object> made = Videos.convert(tmp, U.str(o, Keys.NAME), quality, sp[0], sp[1]);
            synchronized (Store.LOCK) {
                Map<String, Object> v = Videos.add(U.str(o, Keys.NAME), made, "commons", tags);
                for (String k : List.of("license", "license_name", "license_url", "creator", "credit", "landing")) v.put(k, o.get(k));
                v.put(OpenApiKeys.COMMONS_TITLE, title);
                v.put(Keys.FROM, sp[0]);
                v.put(OpenApiKeys.LENGTH_ASKED, sp[1]);
                if (!U.truthy(o, OpenApiKeys.SAFE)) v.put(OpenApiKeys.LICENSE_WARNING, U.str(o, Keys.WARNING));
                Videos.save(v);
                return Resp.ok(U.obj(Keys.VIDEO, Videos.out(v), OpenApiKeys.EXISTING, false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Resp.saveFailed(e, "Wikimedia Commons");
        } finally {
            U.deleteQuietly(tmp);
        }
    }
}
