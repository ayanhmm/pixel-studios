package pixelstudios.addons.publishing.youtube.service;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.videos.Captions;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** YouTube through the YouTube Data API v3: Google sign-in ("Desktop app" OAuth with PKCE) once per channel, all channels
 *  sharing one Google Cloud app ({@link YouTubeSignIn#client()}, user-data/youtube-client.json); resumable chunked uploads; stats.
 *  Its addresses are in this add-on's resources/configs/addresses.json. */
public final class YouTube {
    private YouTube() {}

    /** Upload piece size: a multiple of 256 KB (PIXEL_STUDIOS_CHUNK only for tests). */
    private static final int CHUNK = Integer.parseInt(System.getenv().getOrDefault(PublishingKeys.PIXEL_STUDIOS_CHUNK, String.valueOf(8 * 1024 * 1024)));

    // ------------------------------------------------------------ upload
    /** Resumable upload: start a session, send the file in pieces, resume after errors. */
    private static Map<String, Object> send(String accountId, Map<String, Object> reel, Map<String, Object> d, Consumer<String> status)
            throws Net.PubError {
        Path path = Captions.postFile(reel);
        long total = path.toFile().length();
        Map<String, Object> meta = Util.obj(
                PublishingKeys.SNIPPET, Util.obj(Keys.TITLE, d.get(Keys.TITLE), Keys.DESCRIPTION, d.get(Keys.DESCRIPTION),
                        Keys.TAGS, tags(Util.str(d, Keys.TAGS)), PublishingKeys.CATEGORY_ID, d.get(Keys.CATEGORY)),
                Keys.STATUS, Util.obj(PublishingKeys.PRIVACY_STATUS, d.get(PublishingKeys.PRIVACY), PublishingKeys.SELF_DECLARED_MADE_FOR_KIDS, d.get(PublishingKeys.MADE_FOR_KIDS),
                        PublishingKeys.CONTAINS_SYNTHETIC_MEDIA, d.get(PublishingKeys.SYNTHETIC)));
        if (Util.truthy(d, PublishingKeys.PUBLISH_AT)) {   // scheduled on YouTube: private until then, YouTube makes it public at that time
            Map<String, Object> st = Util.map(meta.get(Keys.STATUS));
            st.put(PublishingKeys.PRIVACY_STATUS, "private");
            st.put(PublishingKeys.PUBLISH_AT_2, Util.str(d, PublishingKeys.PUBLISH_AT));
        }
        status.accept("starting upload");
        Map<String, String> start = new LinkedHashMap<>();
        start.put(Keys.AUTHORIZATION, "Bearer " + YouTubeSignIn.accessToken(accountId));
        start.put("Content-Type", "application/json; charset=UTF-8");
        start.put("X-Upload-Content-Length", String.valueOf(total));
        start.put("X-Upload-Content-Type", "video/mp4");
        Net.Res r = Net.request("POST", YouTubeSettings.uploadUrl() + "?uploadType=resumable&part=" + Net.enc("snippet,status"),
                start, Net.bytes(Json.write(meta).getBytes(StandardCharsets.UTF_8)), 60);
        if (r.status() != 200 || r.header("location").isEmpty()) {
            YouTubeSignIn.answer(r.status() >= 300 ? r : new Net.Res(500, r.headers(), r.body()), "YouTube upload");
        }
        String session = r.header("location");
        long sent = 0;
        int failures = 0;
        try (RandomAccessFile f = new RandomAccessFile(path.toFile(), "r")) {
            while (true) {
                status.accept("uploading " + (total == 0 ? 0 : sent * 100 / total) + "%");
                byte[] chunk = new byte[(int) Math.min(CHUNK, total - sent)];
                f.seek(sent);
                f.readFully(chunk);
                long end = sent + chunk.length - 1;
                Net.Res res;
                try {
                    res = Net.request("PUT", session, Map.of("Authorization", "Bearer " + YouTubeSignIn.accessToken(accountId), "Content-Type", "video/mp4",
                            "Content-Range", "bytes " + sent + "-" + end + "/" + total), Net.bytes(chunk), 300);
                } catch (Net.PubError e) {
                    // (review 2026-12-11 #7) an expired or revoked sign-in (from accessToken) is said as one, so the channel is
                    // marked "reconnect"; only a dropped connection counts as a failure to retry
                    if (e.auth) throw e;
                    res = new Net.Res(503, Map.of(), new byte[0]);
                }
                if (res.status() == 200 || res.status() == 201) return Util.map(Json.parse(new String(res.body(), StandardCharsets.UTF_8)));
                if (res.status() == 308) {
                    sent = afterRange(res);
                    failures = 0;
                    continue;
                }
                if (res.status() == 404) throw new Net.PubError("The YouTube upload session expired. Upload again.");
                if (res.status() >= 500 && failures < 5) {   // ask where it got to, then carry on from there
                    failures++;
                    Util.sleep(Math.pow(2, failures));
                    Net.Res q;
                    try {
                        q = Net.request("PUT", session, Map.of("Authorization", "Bearer " + YouTubeSignIn.accessToken(accountId), "Content-Range", "bytes */" + total),
                                Net.bytes(new byte[0]), 60);
                    } catch (Net.PubError e) {
                        if (e.auth) throw e;   // (review 2026-12-11 #7) as above
                        continue;
                    }
                    if (q.status() == 200 || q.status() == 201) return Util.map(Json.parse(new String(q.body(), StandardCharsets.UTF_8)));
                    if (q.status() == 308) sent = afterRange(q);
                    continue;
                }
                YouTubeSignIn.answer(res, "YouTube upload");
                throw new Net.PubError("YouTube upload failed (" + res.status() + ")");
            }
        } catch (IOException e) {
            throw new Net.PubError("Couldn't read the video file: " + e.getMessage());
        }
    }

    /** "Range: bytes=0-999" -> 1000; no Range header -> 0 (nothing arrived yet). */
    private static long afterRange(Net.Res r) {
        String range = r.header("range");
        if (range.isEmpty()) return 0;
        return Long.parseLong(range.substring(range.indexOf('-') + 1).strip()) + 1;
    }

    /** Send a custom thumbnail for an uploaded video (YouTube allows it for verified channels). */
    public static void setThumbnail(String accountId, String videoId, Path picture) throws Net.PubError {
        byte[] bytes;
        try { bytes = java.nio.file.Files.readAllBytes(picture); } catch (IOException e) { throw new Net.PubError("Couldn't read the thumbnail: " + e.getMessage()); }
        String type = picture.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png") ? "image/png" : "image/jpeg";
        Net.Res r = Net.request("POST", YouTubeSettings.thumbnailUrl() + "?videoId=" + Net.enc(videoId),
                Map.of("Authorization", "Bearer " + YouTubeSignIn.accessToken(accountId), "Content-Type", type), Net.bytes(bytes), 120);
        YouTubeSignIn.answer(r, "YouTube thumbnail");
    }

    public static Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status)
            throws Net.PubError {
        Map<String, Object> video = send(accountId, reel, details, status);
        String vid = Util.str(video, Keys.ID);
        String kind = kind(reel);
        String tmpl = kind.equals("short") ? YouTubeSettings.shortsPage() : YouTubeSettings.watchPage();
        String privacy = Util.str(Util.map(video.get(Keys.STATUS)), PublishingKeys.PRIVACY_STATUS);
        return Util.obj(Keys.VIDEO_ID, vid, Keys.URL, tmpl.replace("{id}", vid), Keys.KIND, kind,
                PublishingKeys.PRIVACY, privacy.isEmpty() ? details.get(PublishingKeys.PRIVACY) : privacy);
    }

    // ------------------------------------------------------------ stats
    /** views, likes, comments (+ YouTube's own status) for posted videos, 50 per request. */
    public static Map<String, Map<String, Object>> stats(String accountId, Map<String, Map<String, Object>> recs) throws Net.PubError {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        Map<String, String> ids = new LinkedHashMap<>();
        recs.forEach((rid, rec) -> ids.put(Util.str(rec, Keys.VIDEO_ID), rid));
        List<String> keys = new ArrayList<>(ids.keySet());
        for (int i = 0; i < keys.size(); i += 50) {
            List<String> batch = keys.subList(i, Math.min(keys.size(), i + 50));
            Map<String, String> q = new LinkedHashMap<>();
            q.put(Keys.PART, "statistics,status");
            q.put(Keys.ID, String.join(",", batch));
            List<String> found = new ArrayList<>();
            for (Map<String, Object> it : Util.maps(YouTubeSignIn.api(accountId, "videos", q).get(Keys.ITEMS))) {
                Map<String, Object> s = Util.map(it.get(PublishingKeys.STATISTICS)), st = Util.map(it.get(Keys.STATUS));
                String id = Util.str(it, Keys.ID);
                found.add(id);
                String problem = Util.truthy(st, PublishingKeys.REJECTION_REASON) ? Util.str(st, PublishingKeys.REJECTION_REASON) : Util.str(st, PublishingKeys.FAILURE_REASON);
                out.put(ids.get(id), Util.obj(Keys.VIEWS, count(s, "viewCount"), Keys.LIKES, count(s, "likeCount"), Keys.COMMENTS, count(s, "commentCount"),
                        PublishingKeys.PRIVACY, st.get(PublishingKeys.PRIVACY_STATUS), PublishingKeys.UPLOAD_STATUS, st.get(PublishingKeys.UPLOAD_STATUS_2), Keys.PROBLEM, problem, PublishingKeys.FETCHED, Util.stamp()));
            }
            for (String vid : batch) if (!found.contains(vid)) out.put(ids.get(vid), Util.obj(Keys.PROBLEM, "not found on YouTube (deleted?)", PublishingKeys.FETCHED, Util.stamp()));
        }
        return out;
    }

    // ------------------------------------------------------------ what YouTube takes
    /** YouTube forbids &lt; and &gt;; titles are at most 100 characters, descriptions 5000 bytes. */
    public static String clean(String text, int limitChars, int limitBytes) {
        String t = (text == null ? "" : text).replaceAll("[<>]", "");
        if (limitChars > 0 && t.codePointCount(0, t.length()) > limitChars) t = t.substring(0, t.offsetByCodePoints(0, limitChars));
        if (limitBytes > 0) while (t.getBytes(StandardCharsets.UTF_8).length > limitBytes) t = t.substring(0, t.length() - 1);
        return t;
    }

    /** Comma-separated tags, kept within YouTube's 500-character total (a tag with spaces counts 2 extra). */
    private static List<Object> tags(String text) {
        List<Object> out = new ArrayList<>();
        int total = 0;
        for (String raw : (text == null ? "" : text).replaceAll("[<>]", "").split(",")) {
            String t = raw.strip();
            if (t.isEmpty()) continue;
            int cost = t.length() + (t.contains(" ") ? 2 : 0) + (out.isEmpty() ? 0 : 1);
            if (total + cost > 500) break;
            out.add(t);
            total += cost;
        }
        return out;
    }

    /** YouTube files a square/vertical video of up to 3 minutes as a Short; anything else is a normal video. */
    public static String kind(Map<String, Object> reel) {
        String fmt = Util.truthy(reel, Keys.FINAL_FORMAT) ? Util.str(reel, Keys.FINAL_FORMAT) : "vertical";
        return fmt.equals("vertical") && Util.num(reel, Keys.FINAL_DURATION) <= 180 ? "short" : "video";
    }

    private static Long count(Map<String, Object> s, String k) {
        return s.containsKey(k) ? Long.valueOf(Util.str(s, k)) : null;
    }
}
