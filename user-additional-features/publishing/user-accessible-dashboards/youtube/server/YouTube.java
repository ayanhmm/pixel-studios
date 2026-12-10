package pixelstudios.addons.publishing.youtube;

import pixelstudios.videos.Captions;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.U;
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
 *  sharing one Google Cloud app ({@link #client()}, user-data/youtube-client.json); resumable chunked uploads; stats.
 *  Its addresses are in this add-on's settings.txt. */
final class YouTube {
    private YouTube() {}



    /** Upload piece size: a multiple of 256 KB (PIXEL_STUDIOS_CHUNK only for tests). */
    private static final int CHUNK = Integer.parseInt(System.getenv().getOrDefault("PIXEL_STUDIOS_CHUNK", String.valueOf(8 * 1024 * 1024)));

    // ------------------------------------------------------------ the Google Cloud app all channels share



    // ------------------------------------------------------------ sign-in









    // ------------------------------------------------------------ upload
    /** Resumable upload: start a session, send the file in pieces, resume after errors. */
    private static Map<String, Object> send(String accountId, Map<String, Object> reel, Map<String, Object> d, Consumer<String> status)
            throws Net.PubError {
        Path path = Captions.postFile(reel);
        long total = path.toFile().length();
        Map<String, Object> meta = U.obj(
                "snippet", U.obj("title", d.get("title"), "description", d.get("description"),
                        "tags", tags(U.str(d, "tags")), "categoryId", d.get("category")),
                "status", U.obj("privacyStatus", d.get("privacy"), "selfDeclaredMadeForKids", d.get("made_for_kids"),
                        "containsSyntheticMedia", d.get("synthetic")));
        if (U.truthy(d, "publish_at")) {   // scheduled on YouTube: private until then, YouTube makes it public at that time
            Map<String, Object> st = U.map(meta.get("status"));
            st.put("privacyStatus", "private");
            st.put("publishAt", U.str(d, "publish_at"));
        }
        status.accept("starting upload");
        Map<String, String> start = new LinkedHashMap<>();
        start.put("Authorization", "Bearer " + YouTubeSignIn.accessToken(accountId));
        start.put("Content-Type", "application/json; charset=UTF-8");
        start.put("X-Upload-Content-Length", String.valueOf(total));
        start.put("X-Upload-Content-Type", "video/mp4");
        Net.Res r = Net.request("POST", Config.get("youtubeUpload") + "?uploadType=resumable&part=" + Net.enc("snippet,status"),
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
                    res = new Net.Res(503, Map.of(), new byte[0]);
                }
                if (res.status() == 200 || res.status() == 201) return U.map(Json.parse(new String(res.body(), StandardCharsets.UTF_8)));
                if (res.status() == 308) {
                    sent = afterRange(res);
                    failures = 0;
                    continue;
                }
                if (res.status() == 404) throw new Net.PubError("The YouTube upload session expired. Upload again.");
                if (res.status() >= 500 && failures < 5) {   // ask where it got to, then carry on from there
                    failures++;
                    U.sleep(Math.pow(2, failures));
                    Net.Res q;
                    try {
                        q = Net.request("PUT", session, Map.of("Authorization", "Bearer " + YouTubeSignIn.accessToken(accountId), "Content-Range", "bytes */" + total),
                                Net.bytes(new byte[0]), 60);
                    } catch (Net.PubError e) {
                        continue;
                    }
                    if (q.status() == 200 || q.status() == 201) return U.map(Json.parse(new String(q.body(), StandardCharsets.UTF_8)));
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
    static void setThumbnail(String accountId, String videoId, Path picture) throws Net.PubError {
        byte[] bytes;
        try { bytes = java.nio.file.Files.readAllBytes(picture); } catch (IOException e) { throw new Net.PubError("Couldn't read the thumbnail: " + e.getMessage()); }
        String type = picture.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png") ? "image/png" : "image/jpeg";
        Net.Res r = Net.request("POST", Config.get("youtubeThumbnail") + "?videoId=" + Net.enc(videoId),
                Map.of("Authorization", "Bearer " + YouTubeSignIn.accessToken(accountId), "Content-Type", type), Net.bytes(bytes), 120);
        YouTubeSignIn.answer(r, "YouTube thumbnail");
    }

    static Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status)
            throws Net.PubError {
        Map<String, Object> video = send(accountId, reel, details, status);
        String vid = U.str(video, "id");
        String kind = kind(reel);
        String tmpl = Config.get(kind.equals("short") ? "youtubeShortsUrl" : "youtubeWatchUrl");
        String privacy = U.str(U.map(video.get("status")), "privacyStatus");
        return U.obj("video_id", vid, "url", tmpl.replace("{id}", vid), "kind", kind,
                "privacy", privacy.isEmpty() ? details.get("privacy") : privacy);
    }

    // ------------------------------------------------------------ stats
    /** views, likes, comments (+ YouTube's own status) for posted videos, 50 per request. */
    static Map<String, Map<String, Object>> stats(String accountId, Map<String, Map<String, Object>> recs) throws Net.PubError {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        Map<String, String> ids = new LinkedHashMap<>();
        recs.forEach((rid, rec) -> ids.put(U.str(rec, "video_id"), rid));
        List<String> keys = new ArrayList<>(ids.keySet());
        for (int i = 0; i < keys.size(); i += 50) {
            List<String> batch = keys.subList(i, Math.min(keys.size(), i + 50));
            Map<String, String> q = new LinkedHashMap<>();
            q.put("part", "statistics,status");
            q.put("id", String.join(",", batch));
            List<String> found = new ArrayList<>();
            for (Map<String, Object> it : U.maps(YouTubeSignIn.api(accountId, "videos", q).get("items"))) {
                Map<String, Object> s = U.map(it.get("statistics")), st = U.map(it.get("status"));
                String id = U.str(it, "id");
                found.add(id);
                String problem = U.truthy(st, "rejectionReason") ? U.str(st, "rejectionReason") : U.str(st, "failureReason");
                out.put(ids.get(id), U.obj("views", count(s, "viewCount"), "likes", count(s, "likeCount"), "comments", count(s, "commentCount"),
                        "privacy", st.get("privacyStatus"), "upload_status", st.get("uploadStatus"), "problem", problem, "fetched", U.stamp()));
            }
            for (String vid : batch) if (!found.contains(vid)) out.put(ids.get(vid), U.obj("problem", "not found on YouTube (deleted?)", "fetched", U.stamp()));
        }
        return out;
    }

    // ------------------------------------------------------------ what YouTube takes
    /** YouTube forbids &lt; and &gt;; titles are at most 100 characters, descriptions 5000 bytes. */
    static String clean(String text, int limitChars, int limitBytes) {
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
    static String kind(Map<String, Object> reel) {
        String fmt = U.truthy(reel, "final_format") ? U.str(reel, "final_format") : "vertical";
        return fmt.equals("vertical") && U.num(reel, "final_duration") <= 180 ? "short" : "video";
    }

    private static Long count(Map<String, Object> s, String k) {
        return s.containsKey(k) ? Long.valueOf(U.str(s, k)) : null;
    }
}
