package pixelstudios.addons.publishing.youtube;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.channel.Channel;
import pixelstudios.addons.publishing.youtube.service.YouTube;
import pixelstudios.addons.publishing.youtube.service.YouTubeAccountServiceImpl;
import pixelstudios.addons.publishing.youtube.service.YouTubeSignIn;
import pixelstudios.addons.publishing.youtube.validation.YouTubeSettingsValidator;
import pixelstudios.addons.publishing.youtube.web.SignInPage;
import pixelstudios.addons.publishing.youtube.web.YouTubeRoutes;
import pixelstudios.util.Keys;
import pixelstudios.store.Records;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.videos.Extras;
import pixelstudios.videos.Model;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Publishing to YouTube: its side of the publishing add-on ({@link Channel}), a video's title and settings, its
 * project settings, the Google app, signing channels in, and the page Google sends the browser back to.
 */
public final class YouTubeAddOn implements AddOns.Server, Channel {
    private final YouTubeRoutes routes = new YouTubeRoutes(new YouTubeAccountServiceImpl());

    @Override public String platform() { return "youtube"; }

    // ------------------------------------------------------------ what a video sends
    @Override public List<String> recordFields() { return List.of("title", "description", "tags", "privacy", "category", "made_for_kids", "synthetic"); }

    /** The text and settings that will be sent: the video's own edits, else the project's templates. */
    @Override public Map<String, Object> details(Map<String, Object> reel, String accountId) {
        Map<String, Object> project = Records.project(reel);
        Map<String, Object> rec = Model.record(reel, "youtube", accountId);
        String titleSrc = rec.get(Keys.TITLE) != null ? Util.str(rec, Keys.TITLE)
                : Model.fill(Util.truthy(project, PublishingKeys.YT_TITLE_TEMPLATE) ? Util.str(project, PublishingKeys.YT_TITLE_TEMPLATE) : "{title}", reel);
        String title = YouTube.clean(titleSrc, 100, 0);
        if (title.isEmpty()) title = YouTube.clean(Util.str(reel, Keys.TITLE), 100, 0);
        String desc = YouTube.clean(rec.get(Keys.DESCRIPTION) != null ? Util.str(rec, Keys.DESCRIPTION)
                : Model.fill(Util.str(project, PublishingKeys.YT_DESCRIPTION_TEMPLATE), reel), 0, 5000);
        String privacy = Util.truthy(rec, PublishingKeys.PRIVACY) ? Util.str(rec, PublishingKeys.PRIVACY) : Util.truthy(project, PublishingKeys.YT_PRIVACY) ? Util.str(project, PublishingKeys.YT_PRIVACY) : "public";
        String category = Util.truthy(rec, Keys.CATEGORY) ? Util.str(rec, Keys.CATEGORY) : Util.truthy(project, PublishingKeys.YT_CATEGORY) ? Util.str(project, PublishingKeys.YT_CATEGORY) : "22";
        boolean kids = rec.containsKey(PublishingKeys.MADE_FOR_KIDS) ? Util.truthy(rec, PublishingKeys.MADE_FOR_KIDS) : Util.truthy(project, PublishingKeys.YT_MADE_FOR_KIDS);
        boolean synthetic = rec.containsKey(PublishingKeys.SYNTHETIC) ? Util.truthy(rec, PublishingKeys.SYNTHETIC)
                : !project.containsKey(PublishingKeys.YT_SYNTHETIC) || Util.truthy(project, PublishingKeys.YT_SYNTHETIC);
        return Util.obj(Keys.TITLE, title, Keys.DESCRIPTION, desc,
                Keys.TAGS, rec.get(Keys.TAGS) != null ? Util.str(rec, Keys.TAGS) : Util.str(project, PublishingKeys.YT_TAGS),
                PublishingKeys.PRIVACY, privacy, Keys.CATEGORY, category, PublishingKeys.MADE_FOR_KIDS, kids, PublishingKeys.SYNTHETIC, synthetic);
    }

    /** Lists keep the visibility, shown before uploading. */
    @Override public Map<String, Object> brief(Map<String, Object> details) {
        return details.containsKey(PublishingKeys.PRIVACY) ? Util.obj(PublishingKeys.PRIVACY, details.get(PublishingKeys.PRIVACY)) : Util.obj();
    }

    /** Whether the video will be a Short or a normal video. */
    @Override public void decorate(Map<String, Object> reel, Map<String, Object> out) {
        String kind = YouTube.kind(reel);
        for (Object rec : Util.map(Util.map(out.get(Keys.PUBLISH)).get(Keys.YOUTUBE)).values()) Util.map(rec).put(Keys.KIND, kind);
        out.put(PublishingKeys.YOUTUBE_KIND, kind);
    }

    @Override public String recordError(Map<String, Object> body) {
        return YouTubeSettingsValidator.recordError(body);
    }

    // ------------------------------------------------------------ project settings
    @Override public List<String> projectFields() { return List.of("yt_title_template", "yt_description_template", "yt_tags", "yt_privacy", "yt_category", "yt_made_for_kids", "yt_synthetic"); }
    @Override public List<String> projectText() { return List.of("yt_title_template", "yt_description_template", "yt_tags"); }

    @Override public String projectError(Map<String, Object> body) {
        return YouTubeSettingsValidator.projectError(body);
    }

    @Override public void importProject(Map<String, Object> in, Map<String, Object> b, BiConsumer<String, String> note) {
        YouTubeSettingsValidator.importProject(in, b, note);
    }

    // ------------------------------------------------------------ accounts
    @Override public boolean connected(Map<String, Object> a) { return Util.truthy(a, Keys.REFRESH_TOKEN); }

    @Override public void account(Map<String, Object> a, Map<String, Object> out) {
        Channel.super.account(a, out);
        out.put(Keys.CHANNEL_ID, Util.str(a, Keys.CHANNEL_ID));
        out.put(Keys.CHANNEL_TITLE, Util.str(a, Keys.CHANNEL_TITLE));
    }

    @Override public Map<String, Object> state() {
        Map<String, Object> client = YouTubeSignIn.client();
        return Util.obj(PublishingKeys.YOUTUBE_CLIENT, Util.obj(PublishingKeys.HAS_CLIENT, Util.truthy(client, Keys.CLIENT_ID), Keys.CLIENT_ID, Util.str(client, Keys.CLIENT_ID),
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
        try { YouTube.setThumbnail(accountId, Util.str(result, Keys.VIDEO_ID), picture); return ""; }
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
    @Override public Response route(Request q) { return routes.route(q); }

    // ------------------------------------------------------------ back from Google
    /** Google sends the browser back here after YouTube sign-in. */
    @Override public byte[] signInReturn(Map<String, String> q) { return SignInPage.answer(q); }
}
