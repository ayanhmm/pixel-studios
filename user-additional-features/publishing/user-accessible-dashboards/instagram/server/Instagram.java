package pixelstudios.addons.publishing.instagram;

import pixelstudios.addons.publishing.Connections;
import pixelstudios.addons.publishing.Publish;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.videos.Captions;
import pixelstudios.config.Config;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.io.FileNotFoundException;
import java.net.http.HttpRequest;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Instagram Reels through the official Graph API (Instagram API with Facebook Login), resumable upload. Its addresses
 *  are in this add-on's settings.txt. */
final class Instagram {
    private Instagram() {}

    static final String METRICS = "views,reach,likes,comments,shares,saved,total_interactions,ig_reels_avg_watch_time";

    record Conn(String userId, String token, String base) {}

    static Conn settings(String accountId) throws Net.PubError {
        Map<String, Object> ig = Accounts.get("instagram", accountId);
        if (ig == null) throw new Net.PubError("That Instagram account isn't in the studio any more.");
        if (!U.truthy(ig, "ig_user_id") || !U.truthy(ig, "access_token"))
            throw new Net.PubError("This Instagram account isn't connected. Open Dashboards → Instagram and connect it.");
        if (!U.str(ig, "ig_user_id").matches("\\d{1,30}"))   // (2026-12-02 #31) it goes into the address
            throw new Net.PubError("This Instagram account's user ID isn't a number. Open Dashboards → Instagram and fix it." + WHERE_ID);
        return new Conn(U.str(ig, "ig_user_id"), U.str(ig, "access_token"), base());
    }

    private static Map<String, Object> get(String url, Map<String, String> params) throws Net.PubError {
        return answer(Net.request("GET", url + (url.contains("?") ? "&" : "?") + Net.form(params), null, null, 60));
    }

    private static Map<String, Object> post(String url, Map<String, String> params) throws Net.PubError {
        return answer(Net.request("POST", url, Map.of("Content-Type", "application/x-www-form-urlencoded"),
                Net.bytes(Net.form(params).getBytes(java.nio.charset.StandardCharsets.UTF_8)), 60));
    }

    /** Meta's code 190 (a bad or expired token) or 102 (the session) means the sign-in is the problem. */
    private static Map<String, Object> answer(Net.Res r) throws Net.PubError {
        return Publish.jsonOrError(r, "Instagram API", err -> err instanceof Map<?, ?> e && java.util.List.of("190", "102").contains(String.valueOf(e.get("code"))));
    }

    private static Map<String, String> p(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    static final String WHERE_ID = " Use the Instagram account's own ID: in Graph API Explorer run "
            + "me/accounts?fields=instagram_business_account{id,username} and copy instagram_business_account → id "
            + "(it usually starts with 1784). The Facebook Page's ID or your Facebook user ID won't work.";

    /** Does this ID + token reach an Instagram professional account? Returns {id, username}; a wrong kind of ID is explained. */
    static Map<String, Object> check(String base, String userId, String token) throws Net.PubError {
        Map<String, Object> me;
        try {
            me = get(base + "/" + userId, p("fields", "username", "access_token", token));
        } catch (Net.PubError e) {
            String m = String.valueOf(e.getMessage());
            if (m.contains("(code 12)") || m.contains("username field is deprecated"))
                throw new Net.PubError("That ID is a Facebook user, not an Instagram account." + WHERE_ID);
            if (m.contains("(code 100)") && m.contains("does not exist"))
                throw new Net.PubError("Instagram doesn't know that ID with this token." + WHERE_ID + " (" + m + ")");
            throw e;
        }
        if (!U.truthy(me, "username"))   // a Facebook Page (or other object) answers without a username
            throw new Net.PubError("That ID isn't an Instagram account (it's probably the Facebook Page)." + WHERE_ID);
        return me;
    }

    static String base() throws Net.PubError {
        if (Config.get("graphApi").isEmpty() || Config.get("graphVersion").isEmpty())
            throw new Net.PubError("graphApi and graphVersion must be set in the Instagram add-on's settings.txt.");
        return Config.get("graphApi").replaceAll("/+$", "") + "/" + Config.get("graphVersion");
    }

    static Map<String, Object> test(String accountId) throws Net.PubError {
        Conn c = settings(accountId);
        Map<String, Object> me = check(c.base(), c.userId(), c.token());
        synchronized (Store.LOCK) {
            Map<String, Object> ig = Accounts.get("instagram", accountId);
            if (ig != null) {
                ig.put("username", U.str(me, "username"));
                ig.put("checked", U.stamp());
                Accounts.save("instagram", ig);
            }
        }
        Connections.ok("instagram", accountId);
        return me;
    }

    /** Publish the video's final.mp4 as a Reel with the resumable upload flow (no public URL needed). */
    static Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status)
            throws Net.PubError {
        Conn c = settings(accountId);
        Path path = Captions.postFile(reel);
        status.accept("creating container");
        Map<String, Object> created = post(c.base() + "/" + c.userId() + "/media", p("media_type", "REELS", "upload_type", "resumable",
                "caption", U.str(details, "caption"), "access_token", c.token()));
        String cid = U.str(created, "id");
        String uploadUrl = U.truthy(created, "uri") ? U.str(created, "uri")
                : Config.get("graphUpload").replaceAll("/+$", "") + "/" + Config.get("graphVersion") + "/" + cid;
        status.accept("uploading video");
        long size = path.toFile().length();
        HttpRequest.BodyPublisher file;
        try { file = HttpRequest.BodyPublishers.ofFile(path); } catch (FileNotFoundException e) { throw new Net.PubError("The video file is missing. Build it again."); }
        answer(Net.request("POST", uploadUrl, Map.of("Authorization", "OAuth " + c.token(), "offset", "0",
                "file_size", String.valueOf(size)), file, 900));
        status.accept("instagram is processing");
        // Meta asks for at most one status check a minute, for no more than 5 minutes; short reels are usually
        // ready within seconds, so check after 10 s, then every 30 s, up to about 5 minutes.
        U.sleep(10);
        boolean done = false;
        for (int i = 0; i < 10 && !done; i++) {
            Map<String, Object> st = get(c.base() + "/" + cid, p("fields", "status_code,status", "access_token", c.token()));
            String code = U.str(st, "status_code");
            if (code.equals("FINISHED") || code.equals("PUBLISHED")) done = true;
            else if (code.equals("ERROR") || code.equals("EXPIRED"))
                throw new Net.PubError("Instagram rejected the video: " + (U.truthy(st, "status") ? U.str(st, "status") : code));
            else U.sleep(30);
        }
        if (!done) throw new Net.PubError("Instagram is still processing the video after 5 minutes. Nothing was posted; try again later.");
        status.accept("publishing");
        String mediaId;
        try { mediaId = U.str(post(c.base() + "/" + c.userId() + "/media_publish", p("creation_id", cid, "access_token", c.token())), "id"); }
        catch (Net.PubError e) {   // (code review 2026-12-08 #47) the answer was lost, not refused: it may have gone up anyway
            if (e.auth || !e.getMessage().startsWith("Network error")) throw e;
            throw new Net.PubError(e.getMessage() + ". It may already be up: look at the account on Instagram before posting it again.");
        }
        String link = "";
        try { link = U.str(get(c.base() + "/" + mediaId, p("fields", "permalink", "access_token", c.token())), "permalink"); }
        catch (Net.PubError ignored) { /* the post is up; the link is a nicety */ }
        return U.obj("media_id", mediaId, "permalink", link);
    }

    /** Numbers for posted reels. Likes/comments need only the posting permissions; views, reach, shares and saves need
     *  'instagram_manage_insights' on the token as well. recs: reel id -> record; returns reel id -> stats. */
    static Map<String, Map<String, Object>> stats(String accountId, Map<String, Map<String, Object>> recs) throws Net.PubError {
        Conn c = settings(accountId);
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        for (var e : recs.entrySet()) {
            String media = U.str(e.getValue(), "media_id");
            Map<String, Object> basic;
            try { basic = get(c.base() + "/" + media, p("fields", "like_count,comments_count,permalink", "access_token", c.token())); }
            catch (Net.PubError ex) {   // (code review 2026-12-08 #31) one post's problem (deleted there) is that post's, as on YouTube
                if (ex.auth) throw ex;   // a sign-in problem stops them all, as before
                String m = String.valueOf(ex.getMessage());
                out.put(e.getKey(), U.obj("problem", m.contains("does not exist") || m.contains("code 100") ? "not found on Instagram (deleted?)" : m, "fetched", U.stamp()));
                continue;
            }
            Map<String, Object> st = U.obj("likes", basic.get("like_count"), "comments", basic.get("comments_count"), "fetched", U.stamp());
            try {
                Map<String, Object> ins = get(c.base() + "/" + media + "/insights", p("metric", METRICS, "access_token", c.token()));
                for (Map<String, Object> m : U.maps(ins.get("data"))) {
                    var vals = U.maps(m.get("values"));
                    st.put(U.str(m, "name"), !vals.isEmpty() ? vals.get(0).get("value") : U.map(m.get("total_value")).get("value"));
                }
            } catch (Net.PubError ex) {
                st.put("insights_error", ex.getMessage());
            }
            out.put(e.getKey(), st);
        }
        return out;
    }
}
