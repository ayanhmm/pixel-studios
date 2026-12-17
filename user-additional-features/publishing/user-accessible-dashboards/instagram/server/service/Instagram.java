package pixelstudios.addons.publishing.instagram.service;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.publishing.channel.PlatformAnswers;
import pixelstudios.addons.publishing.channel.PublishingHost;
import pixelstudios.addons.publishing.instagram.validation.InstagramAccountValidator;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.videos.Captions;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.io.FileNotFoundException;
import java.net.http.HttpRequest;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Instagram Reels through the official Graph API (Instagram API with Facebook Login), resumable upload. Its addresses
 *  are in this add-on's resources/configs/addresses.json. */
public final class Instagram {
    private Instagram() {}

    static final String METRICS = "views,reach,likes,comments,shares,saved,total_interactions,ig_reels_avg_watch_time";

    record Conn(String userId, String token, String base) {}

    static Conn settings(String accountId) throws Net.PubError {
        Map<String, Object> ig = Accounts.get(Keys.INSTAGRAM, accountId);
        if (ig == null) throw new Net.PubError("That Instagram account isn't in the studio any more.");
        if (!Util.truthy(ig, Keys.IG_USER_ID) || !Util.truthy(ig, PublishingKeys.ACCESS_TOKEN))
            throw new Net.PubError("This Instagram account isn't connected. Open Dashboards → Instagram and connect it.");
        if (!Util.str(ig, Keys.IG_USER_ID).matches("\\d{1,30}"))   // (2026-12-02 #31) it goes into the address
            throw new Net.PubError("This Instagram account's user ID isn't a number. Open Dashboards → Instagram and fix it." + InstagramAccountValidator.WHERE_ID);
        return new Conn(Util.str(ig, Keys.IG_USER_ID), Util.str(ig, PublishingKeys.ACCESS_TOKEN), base());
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
        return PlatformAnswers.jsonOrError(r, "Instagram API", err -> err instanceof Map<?, ?> e && java.util.List.of("190", "102").contains(String.valueOf(e.get(PublishingKeys.CODE))));
    }

    private static Map<String, String> p(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    /** Does this ID + token reach an Instagram professional account? Returns {id, username}; a wrong kind of ID is explained. */
    static Map<String, Object> check(String base, String userId, String token) throws Net.PubError {
        Map<String, Object> me;
        try {
            me = get(base + "/" + userId, p("fields", "username", "access_token", token));
        } catch (Net.PubError e) {
            String m = String.valueOf(e.getMessage());
            if (m.contains("(code 12)") || m.contains("username field is deprecated"))
                throw new Net.PubError("That ID is a Facebook user, not an Instagram account." + InstagramAccountValidator.WHERE_ID);
            if (m.contains("(code 100)") && m.contains("does not exist"))
                throw new Net.PubError("Instagram doesn't know that ID with this token." + InstagramAccountValidator.WHERE_ID + " (" + m + ")");
            throw e;
        }
        if (!Util.truthy(me, Keys.USERNAME))   // a Facebook Page (or other object) answers without a username
            throw new Net.PubError("That ID isn't an Instagram account (it's probably the Facebook Page)." + InstagramAccountValidator.WHERE_ID);
        return me;
    }

    static String base() throws Net.PubError {
        if (InstagramSettings.graph().isEmpty() || InstagramSettings.version().isEmpty())
            throw new Net.PubError("graphApi and graphVersion must be set in the Instagram add-on's resources/configs/addresses.json.");
        return InstagramSettings.graph() + "/" + InstagramSettings.version();
    }

    public static Map<String, Object> test(String accountId) throws Net.PubError {
        Conn c = settings(accountId);
        Map<String, Object> me = check(c.base(), c.userId(), c.token());
        synchronized (Store.LOCK) {
            Map<String, Object> ig = Accounts.get(Keys.INSTAGRAM, accountId);
            if (ig != null) {
                ig.put(Keys.USERNAME, Util.str(me, Keys.USERNAME));
                ig.put(PublishingKeys.CHECKED, Util.stamp());
                Accounts.save("instagram", ig);
            }
        }
        PublishingHost.signIns().ok("instagram", accountId);
        return me;
    }

    /** Publish the video's final.mp4 as a Reel with the resumable upload flow (no public URL needed). */
    public static Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status)
            throws Net.PubError {
        Conn c = settings(accountId);
        Path path = Captions.postFile(reel);
        status.accept("creating container");
        Map<String, Object> created = post(c.base() + "/" + c.userId() + "/media", p("media_type", "REELS", "upload_type", "resumable",
                "caption", Util.str(details, Keys.CAPTION), "access_token", c.token()));
        String cid = Util.str(created, Keys.ID);
        String uploadUrl = Util.truthy(created, PublishingKeys.URI) ? Util.str(created, PublishingKeys.URI)
                : InstagramSettings.upload() + "/" + InstagramSettings.version() + "/" + cid;
        status.accept("uploading video");
        long size = path.toFile().length();
        HttpRequest.BodyPublisher file;
        try { file = HttpRequest.BodyPublishers.ofFile(path); } catch (FileNotFoundException e) { throw new Net.PubError("The video file is missing. Build it again."); }
        answer(Net.request("POST", uploadUrl, Map.of("Authorization", "OAuth " + c.token(), "offset", "0",
                "file_size", String.valueOf(size)), file, 900));
        status.accept("instagram is processing");
        // Meta asks for at most one status check a minute, for no more than 5 minutes; short reels are usually
        // ready within seconds, so check after 10 s, then every 30 s, up to about 5 minutes.
        Util.sleep(10);
        boolean done = false;
        for (int i = 0; i < 10 && !done; i++) {
            Map<String, Object> st = get(c.base() + "/" + cid, p("fields", "status_code,status", "access_token", c.token()));
            String code = Util.str(st, PublishingKeys.STATUS_CODE);
            if (code.equals("FINISHED") || code.equals("PUBLISHED")) done = true;
            else if (code.equals("ERROR") || code.equals("EXPIRED"))
                throw new Net.PubError("Instagram rejected the video: " + (Util.truthy(st, Keys.STATUS) ? Util.str(st, Keys.STATUS) : code));
            else Util.sleep(30);
        }
        if (!done) throw new Net.PubError("Instagram is still processing the video after 5 minutes. Nothing was posted; try again later.");
        status.accept("publishing");
        String mediaId;
        try { mediaId = Util.str(post(c.base() + "/" + c.userId() + "/media_publish", p("creation_id", cid, "access_token", c.token())), Keys.ID); }
        catch (Net.PubError e) {   // (code review 2026-12-08 #47) the answer was lost, not refused: it may have gone up anyway
            if (e.auth || !e.getMessage().startsWith("Network error")) throw e;
            throw new Net.PubError(e.getMessage() + ". It may already be up: look at the account on Instagram before posting it again.");
        }
        String link = "";
        try { link = Util.str(get(c.base() + "/" + mediaId, p("fields", "permalink", "access_token", c.token())), Keys.PERMALINK); }
        catch (Net.PubError ignored) { /* the post is up; the link is a nicety */ }
        return Util.obj(PublishingKeys.MEDIA_ID, mediaId, Keys.PERMALINK, link);
    }

    /** Numbers for posted reels. Likes/comments need only the posting permissions; views, reach, shares and saves need
     *  'instagram_manage_insights' on the token as well. recs: reel id -> record; returns reel id -> stats. */
    public static Map<String, Map<String, Object>> stats(String accountId, Map<String, Map<String, Object>> recs) throws Net.PubError {
        Conn c = settings(accountId);
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        for (var e : recs.entrySet()) {
            String media = Util.str(e.getValue(), PublishingKeys.MEDIA_ID);
            Map<String, Object> basic;
            try { basic = get(c.base() + "/" + media, p("fields", "like_count,comments_count,permalink", "access_token", c.token())); }
            catch (Net.PubError ex) {   // (code review 2026-12-08 #31) one post's problem (deleted there) is that post's, as on YouTube
                if (ex.auth) throw ex;   // a sign-in problem stops them all, as before
                String m = String.valueOf(ex.getMessage());
                out.put(e.getKey(), Util.obj(Keys.PROBLEM, m.contains("does not exist") || m.contains("code 100") ? "not found on Instagram (deleted?)" : m, PublishingKeys.FETCHED, Util.stamp()));
                continue;
            }
            Map<String, Object> st = Util.obj(Keys.LIKES, basic.get(PublishingKeys.LIKE_COUNT), Keys.COMMENTS, basic.get(PublishingKeys.COMMENTS_COUNT), PublishingKeys.FETCHED, Util.stamp());
            try {
                Map<String, Object> ins = get(c.base() + "/" + media + "/insights", p("metric", METRICS, "access_token", c.token()));
                for (Map<String, Object> m : Util.maps(ins.get(Keys.DATA))) {
                    var vals = Util.maps(m.get(Keys.VALUES));
                    st.put(Util.str(m, Keys.NAME), !vals.isEmpty() ? vals.get(0).get(Keys.VALUE) : Util.map(m.get(PublishingKeys.TOTAL_VALUE)).get(Keys.VALUE));
                }
            } catch (Net.PubError ex) {
                st.put(PublishingKeys.INSIGHTS_ERROR, ex.getMessage());
            }
            out.put(e.getKey(), st);
        }
        return out;
    }
}
