package reelstudio;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** YouTube through the YouTube Data API v3: Google sign-in ("Desktop app" OAuth with PKCE), resumable chunked uploads, stats. */
final class YouTube {
    private YouTube() {}

    private record Pending(String verifier, double at) {}

    /** state -> the PKCE verifier of the sign-in that was started here (one at a time). */
    private static final Map<String, Pending> PENDING = new HashMap<>();

    // ------------------------------------------------------------ sign-in
    static String authUrl() throws Net.PubError {
        Map<String, Object> yt = Store.loadConnection("youtube");
        if (!U.truthy(yt, "client_id")) throw new Net.PubError("Add your Google OAuth client ID and secret first.");
        byte[] rnd = new byte[64];
        U.RANDOM.nextBytes(rnd);
        String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(rnd).substring(0, 86);   // PKCE: 43-128 chars
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(sha256(verifier));
        byte[] st = new byte[18];
        U.RANDOM.nextBytes(st);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(st);
        synchronized (PENDING) {
            PENDING.clear();
            PENDING.put(state, new Pending(verifier, U.now()));
        }
        Map<String, String> q = new LinkedHashMap<>();
        q.put("client_id", U.str(yt, "client_id"));
        q.put("redirect_uri", Config.redirectUri());
        q.put("response_type", "code");
        q.put("scope", Config.get("youtubeScopes"));
        q.put("code_challenge", challenge);
        q.put("code_challenge_method", "S256");
        q.put("state", state);
        q.put("access_type", "offline");
        q.put("prompt", "consent");
        return Config.get("googleAuth") + "?" + Net.form(q);
    }

    private static byte[] sha256(String s) {
        try { return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.US_ASCII)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static Net.Res googleToken(Map<String, String> form) throws Net.PubError {
        return Net.request("POST", Config.get("googleToken"), Map.of("Content-Type", "application/x-www-form-urlencoded"),
                Net.bytes(Net.form(form).getBytes(StandardCharsets.UTF_8)), 60);
    }

    /** Google sent the browser back with ?state=…&code=…: swap the code for a lasting sign-in. */
    static void finishSignIn(String state, String code) throws Net.PubError {
        Pending p;
        synchronized (PENDING) { p = PENDING.remove(state); }
        if (p == null || U.now() - p.at() > 900) throw new Net.PubError("This sign-in link is old or wasn't started here. Press Connect again.");
        Map<String, Object> yt = Store.loadConnection("youtube");
        Map<String, String> f = new LinkedHashMap<>();
        f.put("client_id", U.str(yt, "client_id"));
        f.put("client_secret", U.str(yt, "client_secret"));
        f.put("code", code);
        f.put("code_verifier", p.verifier());
        f.put("grant_type", "authorization_code");
        f.put("redirect_uri", Config.redirectUri());
        Map<String, Object> tok = Net.jsonOrError(googleToken(f), "Google sign-in");
        if (!U.truthy(tok, "refresh_token")) throw new Net.PubError("Google didn't return a lasting sign-in (no refresh token). Press Connect again.");
        synchronized (Store.LOCK) {
            yt = Store.loadConnection("youtube");
            yt.put("refresh_token", tok.get("refresh_token"));
            yt.put("access_token", U.str(tok, "access_token"));
            yt.put("access_expires", U.now() + U.num(tok, "expires_in") - 60);
            yt.put("connected", U.stamp());
            Store.saveConnection("youtube", yt);
        }
        channel();
    }

    static String accessToken() throws Net.PubError {
        Map<String, Object> yt = Store.loadConnection("youtube");
        if (!U.truthy(yt, "refresh_token")) throw new Net.PubError("YouTube is not connected. Open Dashboards → YouTube and connect it.");
        if (U.truthy(yt, "access_token") && U.num(yt, "access_expires") > U.now()) return U.str(yt, "access_token");
        Map<String, String> f = new LinkedHashMap<>();
        f.put("client_id", U.str(yt, "client_id"));
        f.put("client_secret", U.str(yt, "client_secret"));
        f.put("refresh_token", U.str(yt, "refresh_token"));
        f.put("grant_type", "refresh_token");
        Net.Res r = googleToken(f);
        if (r.status() == 400 && new String(r.body(), StandardCharsets.UTF_8).contains("invalid_grant"))
            throw new Net.PubError("Your YouTube sign-in has expired or was removed. Press Connect again. If this happens every "
                    + "7 days, your Google Cloud app is still in Testing: publish it (README → Connect YouTube).", true);
        Map<String, Object> tok = Net.jsonOrError(r, "Google sign-in");
        synchronized (Store.LOCK) {
            yt = Store.loadConnection("youtube");
            yt.put("access_token", U.str(tok, "access_token"));
            yt.put("access_expires", U.now() + (tok.containsKey("expires_in") ? U.num(tok, "expires_in") : 3600) - 60);
            Store.saveConnection("youtube", yt);
        }
        return U.str(tok, "access_token");
    }

    private static Map<String, Object> api(String path, Map<String, String> params) throws Net.PubError {
        String url = Config.get("youtubeApi").replaceAll("/+$", "") + "/" + path + (params == null ? "" : "?" + Net.form(params));
        return Net.jsonOrError(Net.request("GET", url, Map.of("Authorization", "Bearer " + accessToken()), null, 60), "YouTube API");
    }

    static Map<String, Object> channel() throws Net.PubError {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("part", "snippet");
        q.put("mine", "true");
        List<Map<String, Object>> items = U.maps(api("channels", q).get("items"));
        if (items.isEmpty()) throw new Net.PubError("This Google account has no YouTube channel yet. Create one on YouTube, then connect again.");
        String id = U.str(items.get(0), "id"), title = U.str(U.map(items.get(0).get("snippet")), "title");
        synchronized (Store.LOCK) {
            Map<String, Object> yt = Store.loadConnection("youtube");
            yt.put("channel_id", id);
            yt.put("channel_title", title);
            yt.put("checked", U.stamp());
            Store.saveConnection("youtube", yt);
        }
        Connections.ok("youtube");
        return U.obj("channel_id", id, "channel_title", title);
    }

    static void disconnect() {
        Map<String, Object> yt = Store.loadConnection("youtube");
        if (U.truthy(yt, "refresh_token") && !Config.get("googleRevoke").isEmpty()) {
            try {
                Net.request("POST", Config.get("googleRevoke"), Map.of("Content-Type", "application/x-www-form-urlencoded"),
                        Net.bytes(Net.form(Map.of("token", U.str(yt, "refresh_token"))).getBytes(StandardCharsets.UTF_8)), 30);
            } catch (Net.PubError ignored) { /* still forget it here */ }
        }
        synchronized (Store.LOCK) {
            yt = Store.loadConnection("youtube");
            for (String k : List.of("refresh_token", "access_token", "access_expires", "channel_id", "channel_title", "connected", "checked", "problem")) yt.remove(k);
            Store.saveConnection("youtube", yt);
        }
    }

    // ------------------------------------------------------------ upload
    /** Resumable upload: start a session, send the file in pieces, resume after errors. */
    private static Map<String, Object> send(Map<String, Object> reel, Map<String, Object> d, Consumer<String> status) throws Net.PubError {
        Path path = Config.UD.resolve(U.str(reel, "final"));
        long total = path.toFile().length();
        Map<String, Object> meta = U.obj(
                "snippet", U.obj("title", d.get("title"), "description", d.get("description"),
                        "tags", Model.ytTags(U.str(d, "tags")), "categoryId", d.get("category")),
                "status", U.obj("privacyStatus", d.get("privacy"), "selfDeclaredMadeForKids", d.get("made_for_kids"),
                        "containsSyntheticMedia", d.get("synthetic")));
        status.accept("starting upload");
        Map<String, String> start = new LinkedHashMap<>();
        start.put("Authorization", "Bearer " + accessToken());
        start.put("Content-Type", "application/json; charset=UTF-8");
        start.put("X-Upload-Content-Length", String.valueOf(total));
        start.put("X-Upload-Content-Type", "video/mp4");
        Net.Res r = Net.request("POST", Config.get("youtubeUpload") + "?uploadType=resumable&part=" + Net.enc("snippet,status"),
                start, Net.bytes(Json.write(meta).getBytes(StandardCharsets.UTF_8)), 60);
        if (r.status() != 200 || r.header("location").isEmpty()) {
            Net.jsonOrError(r.status() >= 300 ? r : new Net.Res(500, r.headers(), r.body()), "YouTube upload");
        }
        String session = r.header("location");
        long sent = 0;
        int failures = 0;
        try (RandomAccessFile f = new RandomAccessFile(path.toFile(), "r")) {
            while (true) {
                status.accept("uploading " + (total == 0 ? 0 : sent * 100 / total) + "%");
                byte[] chunk = new byte[(int) Math.min(Config.CHUNK, total - sent)];
                f.seek(sent);
                f.readFully(chunk);
                long end = sent + chunk.length - 1;
                Net.Res res;
                try {
                    res = Net.request("PUT", session, Map.of("Authorization", "Bearer " + accessToken(), "Content-Type", "video/mp4",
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
                        q = Net.request("PUT", session, Map.of("Authorization", "Bearer " + accessToken(), "Content-Range", "bytes */" + total),
                                Net.bytes(new byte[0]), 60);
                    } catch (Net.PubError e) {
                        continue;
                    }
                    if (q.status() == 200 || q.status() == 201) return U.map(Json.parse(new String(q.body(), StandardCharsets.UTF_8)));
                    if (q.status() == 308) sent = afterRange(q);
                    continue;
                }
                Net.jsonOrError(res, "YouTube upload");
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

    static Map<String, Object> upload(Map<String, Object> reel, Map<String, Object> details, Consumer<String> status) throws Net.PubError {
        Map<String, Object> video = send(reel, details, status);
        String vid = U.str(video, "id");
        String kind = Model.youtubeKind(reel);
        String tmpl = Config.get(kind.equals("short") ? "youtubeShortsUrl" : "youtubeWatchUrl");
        String privacy = U.str(U.map(video.get("status")), "privacyStatus");
        return U.obj("video_id", vid, "url", tmpl.replace("{id}", vid), "kind", kind,
                "privacy", privacy.isEmpty() ? details.get("privacy") : privacy);
    }

    // ------------------------------------------------------------ stats
    /** views, likes, comments (+ YouTube's own status) for posted videos, 50 per request. */
    static Map<String, Map<String, Object>> stats(Map<String, Map<String, Object>> recs) throws Net.PubError {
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
            for (Map<String, Object> it : U.maps(api("videos", q).get("items"))) {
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

    private static Long count(Map<String, Object> s, String k) {
        return s.containsKey(k) ? Long.valueOf(U.str(s, k)) : null;
    }
}
