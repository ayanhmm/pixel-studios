package pixelstudios.addons.publishing.youtube;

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
        String titleSrc = rec.get("title") != null ? U.str(rec, "title")
                : Model.fill(U.truthy(project, "yt_title_template") ? U.str(project, "yt_title_template") : "{title}", reel);
        String title = YouTube.clean(titleSrc, 100, 0);
        if (title.isEmpty()) title = YouTube.clean(U.str(reel, "title"), 100, 0);
        String desc = YouTube.clean(rec.get("description") != null ? U.str(rec, "description")
                : Model.fill(U.str(project, "yt_description_template"), reel), 0, 5000);
        String privacy = U.truthy(rec, "privacy") ? U.str(rec, "privacy") : U.truthy(project, "yt_privacy") ? U.str(project, "yt_privacy") : "public";
        String category = U.truthy(rec, "category") ? U.str(rec, "category") : U.truthy(project, "yt_category") ? U.str(project, "yt_category") : "22";
        boolean kids = rec.containsKey("made_for_kids") ? U.truthy(rec, "made_for_kids") : U.truthy(project, "yt_made_for_kids");
        boolean synthetic = rec.containsKey("synthetic") ? U.truthy(rec, "synthetic")
                : !project.containsKey("yt_synthetic") || U.truthy(project, "yt_synthetic");
        return U.obj("title", title, "description", desc,
                "tags", rec.get("tags") != null ? U.str(rec, "tags") : U.str(project, "yt_tags"),
                "privacy", privacy, "category", category, "made_for_kids", kids, "synthetic", synthetic);
    }

    /** Lists keep the visibility, shown before uploading. */
    @Override public Map<String, Object> brief(Map<String, Object> details) {
        return details.containsKey("privacy") ? U.obj("privacy", details.get("privacy")) : U.obj();
    }

    /** Whether the video will be a Short or a normal video. */
    @Override public void decorate(Map<String, Object> reel, Map<String, Object> out) {
        String kind = YouTube.kind(reel);
        for (Object rec : U.map(U.map(out.get("publish")).get("youtube")).values()) U.map(rec).put("kind", kind);
        out.put("youtube_kind", kind);
    }

    @Override public String recordError(Map<String, Object> body) {
        return body.get("privacy") != null && !PRIVACY.contains(U.str(body, "privacy")) ? "privacy must be public, unlisted or private" : null;
    }

    // ------------------------------------------------------------ project settings
    @Override public List<String> projectFields() { return List.of("yt_title_template", "yt_description_template", "yt_tags", "yt_privacy", "yt_category", "yt_made_for_kids", "yt_synthetic"); }
    @Override public List<String> projectText() { return List.of("yt_title_template", "yt_description_template", "yt_tags"); }

    @Override public String projectError(Map<String, Object> body) {
        return body.get("yt_privacy") != null && !PRIVACY.contains(U.str(body, "yt_privacy")) ? "yt_privacy must be public, unlisted or private" : null;
    }

    @Override public void importProject(Map<String, Object> in, Map<String, Object> b, BiConsumer<String, String> note) {
        if (in.containsKey("yt_privacy")) { if (PRIVACY.contains(U.str(in, "yt_privacy"))) b.put("yt_privacy", in.get("yt_privacy")); else note.accept("yt_privacy", "yt_privacy must be public, unlisted or private: left out."); }
        if (in.containsKey("yt_category")) b.put("yt_category", String.valueOf(in.get("yt_category")));
        for (String k : List.of("yt_made_for_kids", "yt_synthetic")) if (in.containsKey(k)) { if (in.get(k) instanceof Boolean) b.put(k, in.get(k)); else note.accept(k, k + " must be true or false: left out."); }
    }

    // ------------------------------------------------------------ accounts
    @Override public boolean connected(Map<String, Object> a) { return U.truthy(a, "refresh_token"); }

    @Override public void account(Map<String, Object> a, Map<String, Object> out) {
        Publish.Channel.super.account(a, out);
        out.put("channel_id", U.str(a, "channel_id"));
        out.put("channel_title", U.str(a, "channel_title"));
    }

    @Override public Map<String, Object> state() {
        Map<String, Object> client = YouTubeSignIn.client();
        return U.obj("youtube_client", U.obj("has_client", U.truthy(client, "client_id"), "client_id", U.str(client, "client_id"),
                "redirect_uri", YouTubeSignIn.redirectUri()));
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
        try { YouTube.setThumbnail(accountId, U.str(result, "video_id"), picture); return ""; }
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
                if (id != null && Accounts.get("youtube", id) == null) return Resp.err(404, "No such YouTube channel.");
                try { return Resp.ok(U.obj("auth_url", YouTubeSignIn.authUrl(id, U.str(q.body(), "name").strip()))); }
                catch (Net.PubError e) { return Resp.err(400, e.getMessage()); }
            }
        }
        return null;
    }

    private static Resp saveClient(Map<String, Object> body) {
        String cid = U.str(body, "client_id").strip(), secret = U.str(body, "client_secret").strip();
        if (!cid.endsWith(".apps.googleusercontent.com"))
            return Resp.err(400, "That doesn't look like a Google OAuth client ID (it ends in .apps.googleusercontent.com).");
        Map<String, Object> c = YouTubeSignIn.client();
        boolean changed = !U.str(c, "client_id").equals(cid);
        if (changed) c = new LinkedHashMap<>();
        c.put("client_id", cid);
        if (!secret.isEmpty()) c.put("client_secret", secret);
        if (!U.truthy(c, "client_secret")) return Resp.err(400, "Paste the app's client secret too.");
        YouTubeSignIn.saveClient(c);
        return Resp.ok(U.obj("ok", true, "changed", changed && !Accounts.list("youtube").isEmpty()));
    }

    // ------------------------------------------------------------ back from Google
    /** Google sends the browser back here after YouTube sign-in. */
    @Override public byte[] signInReturn(Map<String, String> q) {
        if (q.containsKey("error")) return page(false, "Google said: " + q.get("error") + ". Nothing was changed.");
        try {
            Map<String, Object> acc = YouTubeSignIn.finishSignIn(q.get("state"), q.getOrDefault("code", ""));
            return page(true, "Signed in to the channel “" + U.str(acc, "channel_title") + "”.");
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
