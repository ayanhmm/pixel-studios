package pixelstudios.addons.publishing.instagram;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.Records;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.publishing.Connections;
import pixelstudios.addons.publishing.Publish;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.videos.Captions;
import pixelstudios.videos.Model;
import pixelstudios.config.Config;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Publishing to Instagram: its side of the publishing add-on ({@link Publish.Channel}), its caption, its account fields,
 * adding or changing an account (a user ID and a token) and the Connect Instagram guide.
 */
public final class InstagramAddOn implements AddOns.Server, Publish.Channel {
    /** Long-lived Instagram tokens last about 60 days; warn from this age on. */
    private static final int IG_WARN_DAYS = 50;
    private static final int IG_LIFETIME_DAYS = 60;
    private static final String GUIDE = "docs/CONNECT-INSTAGRAM.md";

    @Override public String platform() { return "instagram"; }

    // ------------------------------------------------------------ what a video sends
    @Override public List<String> recordFields() { return List.of("caption"); }

    /** The text that will be sent: the video's own edit, else the project's template. */
    @Override public Map<String, Object> details(Map<String, Object> reel, String accountId) {
        Map<String, Object> project = Records.project(reel);
        Map<String, Object> rec = Model.record(reel, "instagram", accountId);
        return U.obj(Keys.CAPTION, rec.get(Keys.CAPTION) != null ? U.str(rec, Keys.CAPTION)
                : Model.fill(project.containsKey(PublishingKeys.CAPTION_TEMPLATE) ? U.str(project, PublishingKeys.CAPTION_TEMPLATE) : "{title}", reel));
    }

    @Override public String unsuitable(Map<String, Object> reel) {
        if (!U.truthy(reel, Keys.FINAL)) return "";
        Path f = Captions.postFile(reel);
        double d = f.toString().equals(Config.UD.resolve(U.str(reel, Keys.FINAL)).toString()) ? U.num(reel, Keys.FINAL_DURATION) : U.num(U.map(reel.get(Keys.CAPTIONED)), Keys.DURATION);
        long size = 0;
        try {
            if (Files.exists(f)) size = Files.size(f);
        } catch (IOException ignored) { /* treat as 0 */ }
        if (U.str(reel, Keys.FINAL_FORMAT).equals("landscape")) return "Landscape (16:9) videos aren't suited to Reels. Use YouTube for this one.";
        if (d < 3 || d > 900) return "Instagram Reels must be 3 seconds to 15 minutes long; this one is " + Model.num(d) + " s.";
        if (size > 300L * 1024 * 1024) return "Instagram Reels must be 300 MB or smaller.";
        return "";
    }

    @Override public List<String> projectFields() { return List.of("caption_template"); }
    @Override public List<String> projectText() { return List.of("caption_template"); }
    @Override public String projectFieldsAfter() { return "prompt_suffix"; }

    // ------------------------------------------------------------ accounts
    @Override public boolean connected(Map<String, Object> a) { return U.truthy(a, Keys.IG_USER_ID) && U.truthy(a, PublishingKeys.ACCESS_TOKEN); }

    @Override public void account(Map<String, Object> a, Map<String, Object> out) {
        Publish.Channel.super.account(a, out);
        long age = tokenAgeDays(a);
        out.put(Keys.IG_USER_ID, U.str(a, Keys.IG_USER_ID));
        out.put(Keys.USERNAME, U.str(a, Keys.USERNAME));
        out.put(PublishingKeys.TOKEN_SAVED, U.str(a, PublishingKeys.TOKEN_SAVED));
        out.put(PublishingKeys.TOKEN_AGE_DAYS, age);
        out.put(PublishingKeys.TOKEN_LIFETIME_DAYS, (long) IG_LIFETIME_DAYS);
        out.put(PublishingKeys.EXPIRES_SOON, U.truthy(a, PublishingKeys.ACCESS_TOKEN) && age >= IG_WARN_DAYS);
    }

    /** Days since the Instagram token was pasted in (-1 if unknown). */
    private static long tokenAgeDays(Map<String, Object> ig) {
        try {
            return Duration.between(OffsetDateTime.parse(U.str(ig, PublishingKeys.TOKEN_SAVED)), OffsetDateTime.now()).toDays();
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
    @Override public Resp route(Req q) throws Exception {
        if (q.is("GET", "docs", "instagram")) return guide();
        List<String> p = q.parts();
        // add an Instagram account, or change one's user ID / token (then test it)
        if (q.method().equals("POST") && p.size() >= 2 && p.size() <= 3 && p.get(0).equals("accounts") && p.get(1).equals("instagram")
                && (p.size() == 2 || q.body().containsKey(Keys.IG_USER_ID) || U.truthy(q.body(), PublishingKeys.ACCESS_TOKEN)))
            return saveAccount(p.size() > 2 ? p.get(2) : null, q.body());
        return null;
    }

    private static Resp guide() throws IOException {
        Path f = AddOns.folder("publishing-instagram").resolve(GUIDE);
        boolean exists = Files.exists(f);
        return Resp.ok(U.obj(Keys.NAME, GUIDE, Keys.TEXT, exists ? Files.readString(f) : "",
                Keys.UPDATED, exists ? U.stamp(Files.getLastModifiedTime(f).toMillis()) : U.stamp()));
    }

    private static Resp saveAccount(String id, Map<String, Object> body) {
        String aid;
        Map<String, Object> newIg = null;
        synchronized (Store.LOCK) {
            Map<String, Object> ig = id == null ? null : Accounts.get(Keys.INSTAGRAM, id);
            if (id != null && ig == null) return Resp.err(404, "No such Instagram account.");
            boolean isNew = ig == null;
            if (isNew) ig = U.obj(Keys.ID, Accounts.newId("instagram"), Keys.NAME, U.str(body, Keys.NAME).strip(), Keys.CREATED, U.stamp());
            if (body.containsKey(Keys.IG_USER_ID)) {
                String uid = U.str(body, Keys.IG_USER_ID).strip();
                // (2026-12-02 #31) digits only: it goes into the Graph API's address
                if (!uid.matches("\\d{1,30}")) return Resp.err(400, "An Instagram user ID is a number (it usually starts with 1784)." + Instagram.WHERE_ID);
                ig.put(Keys.IG_USER_ID, uid);
            }
            if (U.truthy(body, PublishingKeys.ACCESS_TOKEN)) {
                String tok = U.str(body, PublishingKeys.ACCESS_TOKEN).strip();
                if (!tok.equals(U.str(ig, PublishingKeys.ACCESS_TOKEN))) ig.put(PublishingKeys.TOKEN_SAVED, U.stamp());   // for the "expires soon" warning
                ig.put(PublishingKeys.ACCESS_TOKEN, tok);
            }
            if (body.containsKey(Keys.NAME)) ig.put(Keys.NAME, U.str(body, Keys.NAME).strip());
            if (!U.truthy(ig, Keys.IG_USER_ID) || !U.truthy(ig, PublishingKeys.ACCESS_TOKEN))
                return Resp.err(400, "An Instagram account needs its user ID (a number) and an access token.");
            for (Map<String, Object> other : Accounts.list("instagram"))
                if (!U.str(other, Keys.ID).equals(U.str(ig, Keys.ID)) && U.str(other, Keys.IG_USER_ID).equals(U.str(ig, Keys.IG_USER_ID)))
                    return Resp.err(400, "That Instagram account is already here (" + U.str(Accounts.out("instagram", other), Keys.LABEL) + "). Edit it instead.");
            aid = U.str(ig, Keys.ID);
            if (isNew) newIg = ig;   // a new account is saved only once its ID and token work (below)
            else Accounts.save("instagram", ig);
        }
        if (newIg != null) {
            Map<String, Object> me;
            try {
                me = Instagram.check(Instagram.base(), U.str(newIg, Keys.IG_USER_ID), U.str(newIg, PublishingKeys.ACCESS_TOKEN));
            } catch (Net.PubError e) {
                return Resp.err(400, e.getMessage() + " (Nothing was saved: fix it and press Add & test again.)");
            }
            synchronized (Store.LOCK) {
                newIg.put(Keys.USERNAME, U.str(me, Keys.USERNAME));
                newIg.put(PublishingKeys.CHECKED, U.stamp());
                Accounts.save("instagram", newIg);
                Publish.linkToUnlinkedProjects("instagram", aid);
            }
            return Resp.ok(U.obj(Keys.ACCOUNT, Accounts.out("instagram", Accounts.get(Keys.INSTAGRAM, aid)), Keys.USERNAME, me.get(Keys.USERNAME)));
        }
        Map<String, Object> me;
        try {
            me = Instagram.test(aid);
        } catch (Net.PubError e) {
            Connections.problem("instagram", aid, e);
            return Resp.err(400, e.getMessage() + " (The account was saved; fix the token and press Save & test again.)");
        }
        return Resp.ok(U.obj(Keys.ACCOUNT, Accounts.out("instagram", Accounts.get(Keys.INSTAGRAM, aid)), Keys.USERNAME, me.get(Keys.USERNAME)));
    }
}
