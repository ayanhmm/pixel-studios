package pixelstudios.addons.publishing;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Resp;
import pixelstudios.store.Accounts;
import pixelstudios.connections.Posts;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Model;
import pixelstudios.util.U;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * Scheduled posting. A post record may hold {@code schedule: {at, mode}}. mode "studio": the studio starts the upload at
 * that time (it must be running then; a post more than 15 minutes late is never sent, it's marked missed instead, because
 * posting is public). mode "youtube" (a platform that can, YouTube): the video is uploaded now as private with the
 * platform's own publish time, so it's made public then even when this Mac is off. The clock is the studio's
 * ({@link Posts}), which also marks a due post failed when this add-on isn't there.
 */
final class Scheduling {
    private Scheduling() {}

    private static final long LATE_SECONDS = 15 * 60;

    /** POST /reels/&lt;id&gt;/publish/&lt;platform&gt;/&lt;account&gt;/schedule {at, mode?} or {cancel: true}. Under the lock. */
    static Resp schedule(Map<String, Object> reel, String platform, String account, Map<String, Object> body) {
        Publish.Channel channel = Publish.channel(platform);
        Map<String, Object> rec = Posts.rec(reel, platform, account);
        if (U.truthy(body, PublishingKeys.CANCEL)) {
            Map<String, Object> s = U.map(rec.get(Keys.SCHEDULE));
            if (!U.str(s, Keys.MODE).equals("studio") && !U.str(s, Keys.MODE).isEmpty() && U.truthy(rec, channel.idKey()))
                return Resp.err(400, channel.cantCancel());
            rec.remove(Keys.SCHEDULE);
            StoreSaves.savePublish(reel, platform, account);
            return Resp.ok(Model.reelOut(reel));
        }
        OffsetDateTime at = Posts.parseAt(U.str(body, Keys.AT));
        if (at == null) return Resp.err(400, "at must be a date and time like 2026-12-01T18:30:00+05:30.");
        if (at.toEpochSecond() < U.now() + (Posts.FAST ? 2 : 60)) return Resp.err(400, "Pick a time at least a minute from now.");
        if (at.toEpochSecond() > U.now() + 180L * 24 * 3600) return Resp.err(400, "Pick a time within the next 6 months.");
        String mode = U.truthy(body, Keys.MODE) ? U.str(body, Keys.MODE) : "studio";
        String own = channel.publishAtMode();   // the platform's own scheduling, or null
        if (!mode.equals("studio") && !mode.equals(own))
            return Resp.err(400, "mode must be 'studio'" + (own != null ? " or '" + own + "'" : "") + ".");
        String state = Model.platformState(reel, platform, account);
        if (state.equals("posted") || state.equals("uploading")) return Resp.err(400, "It's already " + state + " there.");
        if (state.equals("not linked")) return Resp.err(400, "This video's project isn't linked to " + Accounts.label(platform, account) + ".");
        rec.put(Keys.SCHEDULE, U.obj(Keys.AT, at.toString(), Keys.MODE, mode, Keys.SET, U.stamp()));
        if (!mode.equals("studio")) {   // upload now, private until then
            Resp r = Publish.start(reel, platform, account);
            if (r.status() != 200) { rec.remove(Keys.SCHEDULE); StoreSaves.savePublish(reel, platform, account); }
            return r;
        }
        if (rec.get(Keys.STATUS) != null && U.str(rec, Keys.STATUS).equals("error")) { rec.put(Keys.STATUS, ""); rec.put(Keys.ERROR, ""); }
        StoreSaves.savePublish(reel, platform, account);
        return Resp.ok(Model.reelOut(reel));
    }

    /** A studio-scheduled post is due: start it, or mark it missed (the studio was closed then). Under the lock. */
    static void postDue(Map<String, Object> reel, String platform, String accountId, OffsetDateTime at, double now) {
        Map<String, Object> rec = Posts.rec(reel, platform, accountId);
        String state = Model.platformState(reel, platform, accountId);
        if (state.equals("posted") || state.equals("uploading")) return;   // (code review 2026-12-08 #28) already there: its record stays as it is
        if (now - at.toEpochSecond() > LATE_SECONDS) {
            rec.put(Keys.STATUS, "error");
            rec.put(Keys.ERROR, "Scheduled for " + Posts.when(at) + ", but Pixel Studios wasn't running then, so nothing was posted. Upload it now or schedule it again.");
            return;
        }
        Resp r = Publish.start(reel, platform, accountId);
        if (r.status() != 200) {
            rec.put(Keys.STATUS, "error");
            rec.put(Keys.ERROR, "Scheduled for " + Posts.when(at) + ", but it couldn't be posted: " + U.str(U.map(r.body()), Keys.ERROR));
        }
    }
}
