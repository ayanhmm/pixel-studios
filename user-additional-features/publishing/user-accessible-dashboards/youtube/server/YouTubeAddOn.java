package pixelstudios.addons.publishing.youtube;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.Records;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.publishing.Publish;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.videos.Extras;
import pixelstudios.videos.Model;
import pixelstudios.config.Config;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Publishing to YouTube: its side of the publishing add-on ({@link Publish.Channel}), a video's title and settings, its
 * project settings, the Google app, signing channels in, and the page Google sends the browser back to.
 */
public final class YouTubeAddOn implements AddOns.Server, Publish.Channel {
    private static final List<String> PRIVACY = List.of("public", "unlisted", "private");

    @Override public String platform() { return "youtube"; }

    // ------------------------------------------------------------ what a video sends
    @Override public List<String> recordFields() { return List.of("title", "description", "tags", "privacy", "category", "made_for_kids", "synthetic"); }

    /** The text and settings that will be sent: the video's own edits, else the project's templates. */
    @Override public Map<String, Object> details(Map<String, Object> reel, String accountId) {
        Map<String, Object> project = Records.project(reel);
        Map<String, Object> rec = Model.record(reel, "youtube", accountId);
        String titleSrc = rec.get(Keys.TITLE) != null ? U.str(rec, Keys.TITLE)
                : Model.fill(U.truthy(project, PublishingKeys.YT_TITLE_TEMPLATE) ? U.str(project, PublishingKeys.YT_TITLE_TEMPLATE) : "{title}", reel);
        String title = YouTube.clean(titleSrc, 100, 0);
        if (title.isEmpty()) title = YouTube.clean(U.str(reel, Keys.TITLE), 100, 0);
        String desc = YouTube.clean(rec.get(Keys.DESCRIPTION) != null ? U.str(rec, Keys.DESCRIPTION)
                : Model.fill(U.str(project, PublishingKeys.YT_DESCRIPTION_TEMPLATE), reel), 0, 5000);
        String privacy = U.truthy(rec, PublishingKeys.PRIVACY) ? U.str(rec, PublishingKeys.PRIVACY) : U.truthy(project, PublishingKeys.YT_PRIVACY) ? U.str(project, PublishingKeys.YT_PRIVACY) : "public";
        String category = U.truthy(rec, Keys.CATEGORY) ? U.str(rec, Keys.CATEGORY) : U.truthy(project, PublishingKeys.YT_CATEGORY) ? U.str(project, PublishingKeys.YT_CATEGORY) : "22";
        boolean kids = rec.containsKey(PublishingKeys.MADE_FOR_KIDS) ? U.truthy(rec, PublishingKeys.MADE_FOR_KIDS) : U.truthy(project, PublishingKeys.YT_MADE_FOR_KIDS);
        boolean synthetic = rec.containsKey(PublishingKeys.SYNTHETIC) ? U.truthy(rec, PublishingKeys.SYNTHETIC)
                : !project.containsKey(PublishingKeys.YT_SYNTHETIC) || U.truthy(project, PublishingKeys.YT_SYNTHETIC);
        return U.obj(Keys.TITLE, title, Keys.DESCRIPTION, desc,
                Keys.TAGS, rec.get(Keys.TAGS) != null ? U.str(rec, Keys.TAGS) : U.str(project, PublishingKeys.YT_TAGS),
                PublishingKeys.PRIVACY, privacy, Keys.CATEGORY, category, PublishingKeys.MADE_FOR_KIDS, kids, PublishingKeys.SYNTHETIC, synthetic);
    }

    /** Lists keep the visibility, shown before uploading. */
    @Override public Map<String, Object> brief(Map<String, Object> details) {
        return details.containsKey(PublishingKeys.PRIVACY) ? U.obj(PublishingKeys.PRIVACY, details.get(PublishingKeys.PRIVACY)) : U.obj();
    }

    /** Whether the video will be a Short or a normal video. */
    @Override public void decorate(Map<String, Object> reel, Map<String, Object> out) {
        String kind = YouTube.kind(reel);
        for (Object rec : U.map(U.map(out.get(Keys.PUBLISH)).get(Keys.YOUTUBE)).values()) U.map(rec).put(Keys.KIND, kind);
        out.put(PublishingKeys.YOUTUBE_KIND, kind);
    }

    @Override public String recordError(Map<String, Object> body) {
        return body.get(PublishingKeys.PRIVACY) != null && !PRIVACY.contains(U.str(body, PublishingKeys.PRIVACY)) ? "privacy must be public, unlisted or private" : null;
    }

    // ------------------------------------------------------------ project settings
    @Override public List<String> projectFields() { return List.of("yt_title_template", "yt_description_template", "yt_tags", "yt_privacy", "yt_category", "yt_made_for_kids", "yt_synthetic"); }
    @Override public List<String> projectText() { return List.of("yt_title_template", "yt_description_template", "yt_tags"); }

    @Override public String projectError(Map<String, Object> body) {
        return body.get(PublishingKeys.YT_PRIVACY) != null && !PRIVACY.contains(U.str(body, PublishingKeys.YT_PRIVACY)) ? "yt_privacy must be public, unlisted or private" : null;
    }

    @Override public void importProject(Map<String, Object> in, Map<String, Object> b, BiConsumer<String, String> note) {
        if (in.containsKey(PublishingKeys.YT_PRIVACY)) { if (PRIVACY.contains(U.str(in, PublishingKeys.YT_PRIVACY))) b.put(PublishingKeys.YT_PRIVACY, in.get(PublishingKeys.YT_PRIVACY)); else note.accept("yt_privacy", "yt_privacy must be public, unlisted or private: left out."); }
        if (in.containsKey(PublishingKeys.YT_CATEGORY)) b.put(PublishingKeys.YT_CATEGORY, String.valueOf(in.get(PublishingKeys.YT_CATEGORY)));
        for (String k : List.of("yt_made_for_kids", "yt_synthetic")) if (in.containsKey(k)) { if (in.get(k) instanceof Boolean) b.put(k, in.get(k)); else note.accept(k, k + " must be true or false: left out."); }
    }

    // ------------------------------------------------------------ accounts
    @Override public boolean connected(Map<String, Object> a) { return U.truthy(a, Keys.REFRESH_TOKEN); }

    @Override public void account(Map<String, Object> a, Map<String, Object> out) {
        Publish.Channel.super.account(a, out);
        out.put(Keys.CHANNEL_ID, U.str(a, Keys.CHANNEL_ID));
        out.put(Keys.CHANNEL_TITLE, U.str(a, Keys.CHANNEL_TITLE));
    }

    @Override public Map<String, Object> state() {
        Map<String, Object> client = YouTubeSignIn.client();
        return U.obj(PublishingKeys.YOUTUBE_CLIENT, U.obj(PublishingKeys.HAS_CLIENT, U.truthy(client, Keys.CLIENT_ID), Keys.CLIENT_ID, U.str(client, Keys.CLIENT_ID),
                PublishingKeys.REDIRECT_URI, YouTubeSignIn.redirectUri()));
    }

    @Override public String advice() {
        return "Its sign-in has expired or was removed. Posting and stats for this channel are paused until you reconnect: press Sign in "
                + "again in Dashboards → YouTube. If this happens every 7 days, your Google Cloud app is still in Testing; publish it "
                + "(⚙ ▾ → How to use → Connect YouTube, step 4).";
    }

    // ------------------------------------------------------------ posting
    @Override public Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status)
            throws Net.PubError {
        return YouTube.upload(accountId, reel, details, status);
    }

    /** The picture to send with it. */
    @Override public Object prepare(Map<String, Object> reel) { return Extras.thumbFor(reel); }

    /** The thumbnail goes after the video; a refusal doesn't undo the post. */
    @Override public String afterUpload(String accountId, Map<String, Object> result, Object thumb) {
        if (!(thumb instanceof Path picture)) return "";
        try { YouTube.setThumbnail(accountId, U.str(result, Keys.VIDEO_ID), picture); return ""; }
        catch (Net.PubError e) { return "The video is up, but YouTube didn't take the thumbnail: " + e.getMessage(); }
    }

    @Override public Map<String, Map<String, Object>> stats(String accountId, Map<String, Map<String, Object>> recs) throws Net.PubError {
        return YouTube.stats(accountId, recs);
    }

    @Override public String idKey() { return "video_id"; }

    @Override public Map<String, Object> test(String accountId) throws Net.PubError { return YouTubeSignIn.channel(accountId); }

    @Override public void beforeRemove(String accountId) { YouTubeSignIn.revoke(accountId); }

    @Override public String publishAtMode() { return "youtube"; }

    @Override public String cantCancel() { return "It's already on YouTube, set to go public at that time. Change or cancel that in YouTube Studio."; }

    // ------------------------------------------------------------ its routes
    @Override public Resp route(Req q) {
        List<String> p = q.parts();
        if (q.is("POST", "youtube", "client")) { synchronized (Store.LOCK) { return saveClient(q.body()); } }
        // add a YouTube channel (or sign an existing one in again): returns Google's sign-in address
        if (q.is("POST", "accounts", "youtube") || (q.method().equals("POST") && p.size() == 4
                && p.get(0).equals("accounts") && p.get(1).equals("youtube") && p.get(3).equals("signin"))) {
            String id = p.size() == 4 ? p.get(2) : null;
            synchronized (Store.LOCK) {
                if (id != null && Accounts.get(Keys.YOUTUBE, id) == null) return Resp.err(404, "No such YouTube channel.");
                try { return Resp.ok(U.obj(PublishingKeys.AUTH_URL, YouTubeSignIn.authUrl(id, U.str(q.body(), Keys.NAME).strip()))); }
                catch (Net.PubError e) { return Resp.err(400, e.getMessage()); }
            }
        }
        return null;
    }

    private static Resp saveClient(Map<String, Object> body) {
        String cid = U.str(body, Keys.CLIENT_ID).strip(), secret = U.str(body, Keys.CLIENT_SECRET).strip();
        if (!cid.endsWith(".apps.googleusercontent.com"))
            return Resp.err(400, "That doesn't look like a Google OAuth client ID (it ends in .apps.googleusercontent.com).");
        Map<String, Object> c = YouTubeSignIn.client();
        boolean changed = !U.str(c, Keys.CLIENT_ID).equals(cid);
        if (changed) c = new LinkedHashMap<>();
        c.put(Keys.CLIENT_ID, cid);
        if (!secret.isEmpty()) c.put(Keys.CLIENT_SECRET, secret);
        if (!U.truthy(c, Keys.CLIENT_SECRET)) return Resp.err(400, "Paste the app's client secret too.");
        YouTubeSignIn.saveClient(c);
        return Resp.ok(U.obj(Keys.OK, true, Keys.CHANGED, changed && !Accounts.list("youtube").isEmpty()));
    }

    // ------------------------------------------------------------ back from Google
    /** Google sends the browser back here after YouTube sign-in. */
    @Override public byte[] signInReturn(Map<String, String> q) {
        if (q.containsKey(Keys.ERROR)) return page(false, "Google said: " + q.get(Keys.ERROR) + ". Nothing was changed.");
        try {
            Map<String, Object> acc = YouTubeSignIn.finishSignIn(q.get(Keys.STATE), q.getOrDefault(PublishingKeys.CODE, ""));
            return page(true, "Signed in to the channel “" + U.str(acc, Keys.CHANNEL_TITLE) + "”.");
        } catch (Net.PubError e) {
            return page(false, e.getMessage());
        }
    }

    private static byte[] page(boolean ok, String message) {
        String msg = message.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        String home = Config.siteUrl() + "dash-youtube";   // back to the studio's own address (the sign-in returns to 127.0.0.1)
        String back = ok ? "<script>setTimeout(() => location.href = '" + home + "', 1500)</script>" : "";
        return ("<!doctype html><meta charset=utf-8><title>YouTube sign-in</title>"
                + "<body style='font:15px -apple-system,sans-serif;background:#111316;color:#e8eaed;padding:40px'>"
                + "<h2 style='color:" + (ok ? "#4fbf7a" : "#e5604f") + "'>" + (ok ? "YouTube connected" : "YouTube sign-in failed") + "</h2>"
                + "<p>" + msg + "</p><p><a style='color:#6aa8ff' href='" + home + "'>Back to Pixel Studios</a></p>" + back)
                .getBytes(StandardCharsets.UTF_8);
    }
}
