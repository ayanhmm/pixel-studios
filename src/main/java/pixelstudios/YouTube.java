package pixelstudios;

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

/** YouTube through the YouTube Data API v3: Google sign-in ("Desktop app" OAuth with PKCE) once per channel, all channels
 *  sharing one Google Cloud app (Accounts.client()); resumable chunked uploads; stats. */
final class YouTube {
    private YouTube() {}

    /** A sign-in started here: its PKCE verifier, and the channel it re-signs (null = add a new channel). */
    private record Pending(String verifier, double at, String accountId, String name) {}

    private static final Map<String, Pending> PENDING = new HashMap<>();

    // ------------------------------------------------------------ sign-in
    static String authUrl(String accountId, String name) throws Net.PubError {
        Map<String, Object> client = Accounts.client();
        if (!U.truthy(client, "client_id")) throw new Net.PubError("Add your Google Cloud app's client ID and secret first (Dashboards → YouTube).");
        byte[] rnd = new byte[64];
        U.RANDOM.nextBytes(rnd);
        String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(rnd).substring(0, 86);   // PKCE: 43-128 chars
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(sha256(verifier));
        byte[] st = new byte[18];
        U.RANDOM.nextBytes(st);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(st);
        synchronized (PENDING) {
            PENDING.entrySet().removeIf(e -> U.now() - e.getValue().at() > 900);   // forget old, unfinished sign-ins
            PENDING.put(state, new Pending(verifier, U.now(), accountId, name == null ? "" : name));
        }
        Map<String, String> q = new LinkedHashMap<>();
        q.put("client_id", U.str(client, "client_id"));
        q.put("redirect_uri", Config.redirectUri());
        q.put("response_type", "code");
        q.put("scope", Config.get("youtubeScopes"));
        q.put("code_challenge", challenge);
        q.put("code_challenge_method", "S256");
        q.put("state", state);
        q.put("access_type", "offline");
        q.put("prompt", "consent select_account");   // pick the channel each time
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

    /** Google sent the browser back with ?state=…&code=…: swap the code for a lasting sign-in. Returns the channel's account.
     *  Signing in to a channel that's already here updates that account instead of adding a copy. */
    /**
     * Back from Google. Nothing is saved until Google has given a lasting sign-in AND said which channel it is:
     * a new channel is added only then; a channel already here is updated instead of added twice; and signing a
     * channel's card in again with a different channel is refused (that would quietly swap one channel for another).
     */
    static Map<String, Object> finishSignIn(String state, String code) throws Net.PubError {
        Pending p;
        synchronized (PENDING) { p = PENDING.remove(state); }
        if (p == null || U.now() - p.at() > 900) throw new Net.PubError("This sign-in link is old or wasn't started here. Press Sign in again.");
        Map<String, Object> client = Accounts.client();
        Map<String, String> f = new LinkedHashMap<>();
        f.put("client_id", U.str(client, "client_id"));
        f.put("client_secret", U.str(client, "client_secret"));
        f.put("code", code);
        f.put("code_verifier", p.verifier());
        f.put("grant_type", "authorization_code");
        f.put("redirect_uri", Config.redirectUri());
        Map<String, Object> tok = Net.jsonOrError(googleToken(f), "Google sign-in");
        if (!U.truthy(tok, "refresh_token")) throw new Net.PubError("Google didn't return a lasting sign-in (no refresh token). Press Sign in again.");
        // which channel is this? (asked with the new token before anything is saved)
        Map<String, String> q = new LinkedHashMap<>();
        q.put("part", "snippet");
        q.put("mine", "true");
        String url = Config.get("youtubeApi").replaceAll("/+$", "") + "/channels?" + Net.form(q);
        List<Map<String, Object>> items = U.maps(Net.jsonOrError(Net.request("GET", url,
                Map.of("Authorization", "Bearer " + U.str(tok, "access_token")), null, 60), "YouTube API").get("items"));
        if (items.isEmpty()) throw new Net.PubError("This Google account has no YouTube channel yet. Create one on YouTube, then sign in again.");
        String channelId = U.str(items.get(0), "id"), title = U.str(U.map(items.get(0).get("snippet")), "title");
        synchronized (Store.LOCK) {
            Map<String, Object> acc = p.accountId() == null ? null : Accounts.get("youtube", p.accountId());
            if (acc != null && U.truthy(acc, "channel_id") && !U.str(acc, "channel_id").equals(channelId))
                throw new Net.PubError("You signed in to “" + title + "”, but this card is for “" + U.str(acc, "channel_title")
                        + "”. Nothing was changed. Sign in again and pick “" + U.str(acc, "channel_title") + "”, or use ＋ Add channel for “" + title + "”.");
            if (acc == null) for (Map<String, Object> a : Accounts.list("youtube")) if (U.str(a, "channel_id").equals(channelId)) acc = a;
            boolean isNew = acc == null;
            if (isNew) acc = U.obj("id", Accounts.newId("youtube"), "name", p.name(), "created", U.stamp());
            acc.put("refresh_token", tok.get("refresh_token"));
            acc.put("access_token", U.str(tok, "access_token"));
            acc.put("access_expires", U.now() + U.num(tok, "expires_in") - 60);
            acc.put("channel_id", channelId);
            acc.put("channel_title", title);
            acc.put("connected", U.stamp());
            acc.put("checked", U.stamp());
            acc.remove("problem");
            Accounts.save("youtube", acc);
            if (isNew) Accounts.linkToUnlinkedProjects("youtube", U.str(acc, "id"));
            return acc;
        }
    }

    static String accessToken(String accountId) throws Net.PubError {
        Map<String, Object> yt = Accounts.get("youtube", accountId);
        if (yt == null) throw new Net.PubError("That YouTube channel isn't in the studio any more.");
        if (!U.truthy(yt, "refresh_token")) throw new Net.PubError("This YouTube channel isn't signed in. Open Dashboards → YouTube and sign in.");
        if (U.truthy(yt, "access_token") && U.num(yt, "access_expires") > U.now()) return U.str(yt, "access_token");
        Map<String, Object> client = Accounts.client();
        Map<String, String> f = new LinkedHashMap<>();
        f.put("client_id", U.str(client, "client_id"));
        f.put("client_secret", U.str(client, "client_secret"));
        f.put("refresh_token", U.str(yt, "refresh_token"));
        f.put("grant_type", "refresh_token");
        Net.Res r = googleToken(f);
        if (r.status() == 400 && new String(r.body(), StandardCharsets.UTF_8).contains("invalid_grant"))
            throw new Net.PubError("The YouTube sign-in for “" + U.str(yt, "channel_title") + "” has expired or was removed. Sign in again. "
                    + "If this happens every 7 days, your Google Cloud app is still in Testing: publish it (README → Connect YouTube).", true);
        Map<String, Object> tok = Net.jsonOrError(r, "Google sign-in");
        synchronized (Store.LOCK) {
            yt = Accounts.get("youtube", accountId);
            if (yt != null) {
                yt.put("access_token", U.str(tok, "access_token"));
                yt.put("access_expires", U.now() + (tok.containsKey("expires_in") ? U.num(tok, "expires_in") : 3600) - 60);
                Accounts.save("youtube", yt);
            }
        }
        return U.str(tok, "access_token");
    }

    private static Map<String, Object> api(String accountId, String path, Map<String, String> params) throws Net.PubError {
        String url = Config.get("youtubeApi").replaceAll("/+$", "") + "/" + path + (params == null ? "" : "?" + Net.form(params));
        return Net.jsonOrError(Net.request("GET", url, Map.of("Authorization", "Bearer " + accessToken(accountId)), null, 60), "YouTube API");
    }

    static Map<String, Object> channel(String accountId) throws Net.PubError {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("part", "snippet");
        q.put("mine", "true");
        List<Map<String, Object>> items = U.maps(api(accountId, "channels", q).get("items"));
        if (items.isEmpty()) throw new Net.PubError("This Google account has no YouTube channel yet. Create one on YouTube, then sign in again.");
        String id = U.str(items.get(0), "id"), title = U.str(U.map(items.get(0).get("snippet")), "title");
        synchronized (Store.LOCK) {
            Map<String, Object> yt = Accounts.get("youtube", accountId);
            if (yt != null) {
                yt.put("channel_id", id);
                yt.put("channel_title", title);
                yt.put("checked", U.stamp());
                Accounts.save("youtube", yt);
            }
        }
        Connections.ok("youtube", accountId);
        return U.obj("channel_id", id, "channel_title", title);
    }

    /** Revoke the channel's sign-in at Google (best effort). The caller removes the account. */
    static void revoke(String accountId) {
        Map<String, Object> yt = Accounts.get("youtube", accountId);
        if (yt == null || !U.truthy(yt, "refresh_token") || Config.get("googleRevoke").isEmpty()) return;
        try {
            Net.request("POST", Config.get("googleRevoke"), Map.of("Content-Type", "application/x-www-form-urlencoded"),
                    Net.bytes(Net.form(Map.of("token", U.str(yt, "refresh_token"))).getBytes(StandardCharsets.UTF_8)), 30);
        } catch (Net.PubError ignored) { /* still forget it here */ }
    }

    // ------------------------------------------------------------ upload
    /** Resumable upload: start a session, send the file in pieces, resume after errors. */
    private static Map<String, Object> send(String accountId, Map<String, Object> reel, Map<String, Object> d, Consumer<String> status)
            throws Net.PubError {
        Path path = Library.postFile(reel);
        long total = path.toFile().length();
        Map<String, Object> meta = U.obj(
                "snippet", U.obj("title", d.get("title"), "description", d.get("description"),
                        "tags", Model.ytTags(U.str(d, "tags")), "categoryId", d.get("category")),
                "status", U.obj("privacyStatus", d.get("privacy"), "selfDeclaredMadeForKids", d.get("made_for_kids"),
                        "containsSyntheticMedia", d.get("synthetic")));
        if (U.truthy(d, "publish_at")) {   // scheduled on YouTube: private until then, YouTube makes it public at that time
            Map<String, Object> st = U.map(meta.get("status"));
            st.put("privacyStatus", "private");
            st.put("publishAt", U.str(d, "publish_at"));
        }
        status.accept("starting upload");
        Map<String, String> start = new LinkedHashMap<>();
        start.put("Authorization", "Bearer " + accessToken(accountId));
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
                    res = Net.request("PUT", session, Map.of("Authorization", "Bearer " + accessToken(accountId), "Content-Type", "video/mp4",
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
                        q = Net.request("PUT", session, Map.of("Authorization", "Bearer " + accessToken(accountId), "Content-Range", "bytes */" + total),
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

    /** Send a custom thumbnail for an uploaded video (YouTube allows it for verified channels). */
    static void setThumbnail(String accountId, String videoId, Path picture) throws Net.PubError {
        byte[] bytes;
        try { bytes = java.nio.file.Files.readAllBytes(picture); } catch (IOException e) { throw new Net.PubError("Couldn't read the thumbnail: " + e.getMessage()); }
        String type = picture.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png") ? "image/png" : "image/jpeg";
        Net.Res r = Net.request("POST", Config.get("youtubeThumbnail") + "?videoId=" + Net.enc(videoId),
                Map.of("Authorization", "Bearer " + accessToken(accountId), "Content-Type", type), Net.bytes(bytes), 120);
        Net.jsonOrError(r, "YouTube thumbnail");
    }

    static Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status)
            throws Net.PubError {
        Map<String, Object> video = send(accountId, reel, details, status);
        String vid = U.str(video, "id");
        String kind = Model.youtubeKind(reel);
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
            for (Map<String, Object> it : U.maps(api(accountId, "videos", q).get("items"))) {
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
