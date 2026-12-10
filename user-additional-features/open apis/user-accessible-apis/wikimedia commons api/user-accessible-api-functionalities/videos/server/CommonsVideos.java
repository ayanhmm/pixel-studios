package pixelstudios.addons.openapis.commons.videos;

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
        List<Map<String, Object>> pages = U.maps(U.map(d.get("query")).get("pages"));
        return pages.isEmpty() ? null : pages.get(0);
    }

    /** The Commons copy to download for a quality: the smallest WebM or MP4 copy whose short side is at least it,
     *  else the biggest there is, else the original. */
    static String pick(Map<String, Object> info, String quality) {
        String orig = U.str(info, "url");
        if (quality.equals("original")) return orig;
        int want = Integer.parseInt(quality);
        Map<String, Object> best = null, biggest = null;
        for (Map<String, Object> d : U.maps(info.get("derivatives"))) {
            String type = U.str(d, "type");
            if (!type.startsWith("video/webm") && !type.startsWith("video/mp4")) continue;
            double s = Math.min(U.num(d, "width"), U.num(d, "height"));
            if (biggest == null || s > Math.min(U.num(biggest, "width"), U.num(biggest, "height"))) biggest = d;
            if (s >= want - 8 && (best == null || s < Math.min(U.num(best, "width"), U.num(best, "height")))) best = d;
        }
        double origShort = Math.min(U.num(info, "width"), U.num(info, "height"));
        if (best != null) return U.str(best, "src");
        if (biggest != null && origShort > 0 && Math.min(U.num(biggest, "width"), U.num(biggest, "height")) >= origShort - 8) return U.str(biggest, "src");
        return orig;   // the original is smaller than the quality anyway
    }

    static Resp save(Map<String, Object> body) {
        String title = U.str(body, "title").strip();
        if (!title.startsWith("File:") || title.length() > 300 || title.contains("|")) return Resp.err(400, "Pick a result to save.");
        String quality = Videos.quality(U.str(body, "quality"));
        if (quality == null) return Resp.err(400, "quality is original, 1080, 720, 480 or 360.");
        double[] sp = Videos.span(body.get("start"), body.get("length"));
        if (sp == null) return Resp.err(400, "start and length are seconds (length at most " + (long) Videos.MAX_LENGTH + ").");
        List<Object> tags = MediaDetails.tags(body.get("tags"));
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        synchronized (Store.LOCK) {   // saved before at this quality and part: the same video
            for (Map<String, Object> x : Store.VIDEOS.values())
                if (U.str(x, "commons_title").equals(title) && U.str(x, "quality").equals(quality) && U.num(x, "from") == sp[0] && U.num(x, "length_asked") == sp[1])
                    return Resp.ok(U.obj("video", Videos.out(x), "existing", true));
        }
        Path tmp = null;
        try {
            Map<String, Object> page = videoPage(title);   // its details from Commons itself, not from the page
            Map<String, Object> o = page == null ? null : Commons.out(page);
            if (o == null) return Resp.err(400, "Its licence isn't one the studio uses (only CC0, public domain, CC BY and, when you allow it, CC BY-SA).");
            if (!U.truthy(o, "safe") && !U.truthy(body, "allow"))
                return Resp.err(400, "Its licence (" + U.str(o, "license_name") + ") is share-alike: " + U.str(o, "warning") + " Save it anyway only if that's fine for this use.");
            Map<String, Object> info = U.maps(page.get("videoinfo")).isEmpty() ? U.obj() : U.maps(page.get("videoinfo")).get(0);
            String mime = U.str(info, "mime");
            if (!mime.startsWith("video/") && !mime.equals("application/ogg")) return Resp.err(400, "It isn't a video (" + mime + ").");
            String src = pick(info, quality);
            if (!src.startsWith("https://") && !src.startsWith("http://")) return Resp.err(400, "Wikimedia Commons has no file for this one.");
            tmp = Files.createTempFile("pixel-commons-video-", ".bin");
            HttpResponse<InputStream> r = Net.fetchFile(src, Commons.api(), Map.of("User-Agent", Videos.UA), Duration.ofMinutes(10));   // (code review 2026-12-08 #47) https, no redirect to this Mac
            if (r.statusCode() != 200) return Resp.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            Net.copyCapped(r.body(), tmp, Videos.MAX_DOWNLOAD, "it's over " + (Videos.MAX_DOWNLOAD / 1_000_000) + " MB: pick a lower quality");
            Map<String, Object> made = Videos.convert(tmp, U.str(o, "name"), quality, sp[0], sp[1]);
            synchronized (Store.LOCK) {
                Map<String, Object> v = Videos.add(U.str(o, "name"), made, "commons", tags);
                for (String k : List.of("license", "license_name", "license_url", "creator", "credit", "landing")) v.put(k, o.get(k));
                v.put("commons_title", title);
                v.put("from", sp[0]);
                v.put("length_asked", sp[1]);
                if (!U.truthy(o, "safe")) v.put("license_warning", U.str(o, "warning"));
                Videos.save(v);
                return Resp.ok(U.obj("video", Videos.out(v), "existing", false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Resp.saveFailed(e, "Wikimedia Commons");
        } finally {
            U.deleteQuietly(tmp);
        }
    }
}
