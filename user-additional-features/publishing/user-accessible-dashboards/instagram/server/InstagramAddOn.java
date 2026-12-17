package pixelstudios.addons.publishing.instagram;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.channel.Channel;
import pixelstudios.addons.publishing.instagram.service.Instagram;
import pixelstudios.addons.publishing.instagram.service.InstagramAccountServiceImpl;
import pixelstudios.addons.publishing.instagram.validation.ReelValidator;
import pixelstudios.addons.publishing.instagram.web.InstagramRoutes;
import pixelstudios.util.Keys;
import pixelstudios.store.Records;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.videos.Captions;
import pixelstudios.videos.Model;
import pixelstudios.config.Config;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Publishing to Instagram: its side of the publishing add-on ({@link Channel}), its caption, its account fields,
 * adding or changing an account (a user ID and a token) and the Connect Instagram guide.
 */
public final class InstagramAddOn implements AddOns.Server, Channel {
    /** Long-lived Instagram tokens last about 60 days; warn from this age on. */
    private static final int IG_WARN_DAYS = 50;
    private static final int IG_LIFETIME_DAYS = 60;

    private final InstagramRoutes routes = new InstagramRoutes(new InstagramAccountServiceImpl());

    @Override public String platform() { return "instagram"; }

    // ------------------------------------------------------------ what a video sends
    @Override public List<String> recordFields() { return List.of("caption"); }

    /** The text that will be sent: the video's own edit, else the project's template. */
    @Override public Map<String, Object> details(Map<String, Object> reel, String accountId) {
        Map<String, Object> project = Records.project(reel);
        Map<String, Object> rec = Model.record(reel, "instagram", accountId);
        return Util.obj(Keys.CAPTION, rec.get(Keys.CAPTION) != null ? Util.str(rec, Keys.CAPTION)
                : Model.fill(project.containsKey(PublishingKeys.CAPTION_TEMPLATE) ? Util.str(project, PublishingKeys.CAPTION_TEMPLATE) : "{title}", reel));
    }

    @Override public String unsuitable(Map<String, Object> reel) {
        if (!Util.truthy(reel, Keys.FINAL)) return "";
        Path f = Captions.postFile(reel);
        double d = f.toString().equals(Config.ud().resolve(Util.str(reel, Keys.FINAL)).toString()) ? Util.num(reel, Keys.FINAL_DURATION) : Util.num(Util.map(reel.get(Keys.CAPTIONED)), Keys.DURATION);
        long size = 0;
        try {
            if (Files.exists(f)) size = Files.size(f);
        } catch (IOException ignored) { /* treat as 0 */ }
        return ReelValidator.unsuitable(Util.str(reel, Keys.FINAL_FORMAT), d, size);
    }

    @Override public List<String> projectFields() { return List.of("caption_template"); }
    @Override public List<String> projectText() { return List.of("caption_template"); }
    @Override public String projectFieldsAfter() { return "prompt_suffix"; }

    // ------------------------------------------------------------ accounts
    @Override public boolean connected(Map<String, Object> a) { return Util.truthy(a, Keys.IG_USER_ID) && Util.truthy(a, PublishingKeys.ACCESS_TOKEN); }

    @Override public void account(Map<String, Object> a, Map<String, Object> out) {
        Channel.super.account(a, out);
        long age = tokenAgeDays(a);
        out.put(Keys.IG_USER_ID, Util.str(a, Keys.IG_USER_ID));
        out.put(Keys.USERNAME, Util.str(a, Keys.USERNAME));
        out.put(PublishingKeys.TOKEN_SAVED, Util.str(a, PublishingKeys.TOKEN_SAVED));
        out.put(PublishingKeys.TOKEN_AGE_DAYS, age);
        out.put(PublishingKeys.TOKEN_LIFETIME_DAYS, (long) IG_LIFETIME_DAYS);
        out.put(PublishingKeys.EXPIRES_SOON, Util.truthy(a, PublishingKeys.ACCESS_TOKEN) && age >= IG_WARN_DAYS);
    }

    /** Days since the Instagram token was pasted in (-1 if unknown). */
    private static long tokenAgeDays(Map<String, Object> ig) {
        try {
            return Duration.between(OffsetDateTime.parse(Util.str(ig, PublishingKeys.TOKEN_SAVED)), OffsetDateTime.now()).toDays();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    @Override public String advice() {
        return "Its sign-in (access token) has expired or was removed. Posting and stats for this account are paused until you reconnect: "
                + "make a new token (⚙ ▾ → How to use → Connect Instagram, steps 3 and 5) and paste it in Dashboards → Instagram.";
    }

    // ------------------------------------------------------------ posting
    @Override public Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status)
            throws Net.PubError {
        return Instagram.upload(accountId, reel, details, status);
    }

    @Override public Map<String, Map<String, Object>> stats(String accountId, Map<String, Map<String, Object>> recs) throws Net.PubError {
        return Instagram.stats(accountId, recs);
    }

    @Override public String idKey() { return "media_id"; }

    @Override public Map<String, Object> test(String accountId) throws Net.PubError { return Instagram.test(accountId); }

    // ------------------------------------------------------------ its routes
    @Override public Response route(Request q) throws Exception { return routes.route(q); }
}
