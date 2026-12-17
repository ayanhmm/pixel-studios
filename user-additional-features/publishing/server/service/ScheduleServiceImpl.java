package pixelstudios.addons.publishing.service;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.api.ScheduleService;
import pixelstudios.addons.publishing.api.UploadService;
import pixelstudios.addons.publishing.channel.Channel;
import pixelstudios.addons.publishing.validation.ScheduleValidator;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.store.Accounts;
import pixelstudios.connections.Posts;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Model;
import pixelstudios.util.Util;
import java.time.OffsetDateTime;
import java.util.Map;

/** Setting, cancelling and sending scheduled posts. */
public final class ScheduleServiceImpl implements ScheduleService {
    private static final long LATE_SECONDS = 15 * 60;

    private final UploadService uploads;

    public ScheduleServiceImpl(UploadService uploads) { this.uploads = uploads; }

    @Override public Response schedule(Map<String, Object> reel, String platform, String account, Map<String, Object> body) {
        Channel channel = Channel.of(platform);
        Map<String, Object> rec = Posts.rec(reel, platform, account);
        if (Util.truthy(body, PublishingKeys.CANCEL)) {
            Map<String, Object> s = Util.map(rec.get(Keys.SCHEDULE));
            if (!Util.str(s, Keys.MODE).equals("studio") && !Util.str(s, Keys.MODE).isEmpty() && Util.truthy(rec, channel.idKey()))
                return Response.err(400, channel.cantCancel());
            rec.remove(Keys.SCHEDULE);
            StoreSaves.savePublish(reel, platform, account);
            return Response.ok(Model.reelOut(reel));
        }
        OffsetDateTime at = Posts.parseAt(Util.str(body, Keys.AT));
        String badTime = ScheduleValidator.timeError(at);
        if (badTime != null) return Response.err(400, badTime);
        String mode = Util.truthy(body, Keys.MODE) ? Util.str(body, Keys.MODE) : "studio";
        String own = channel.publishAtMode();   // the platform's own scheduling, or null
        String badMode = ScheduleValidator.modeError(mode, own);
        if (badMode != null) return Response.err(400, badMode);
        String state = Model.platformState(reel, platform, account);
        if (state.equals("posted") || state.equals("uploading")) return Response.err(400, "It's already " + state + " there.");
        if (state.equals("not linked")) return Response.err(400, "This video's project isn't linked to " + Accounts.label(platform, account) + ".");
        rec.put(Keys.SCHEDULE, Util.obj(Keys.AT, at.toString(), Keys.MODE, mode, Keys.SET, Util.stamp()));
        if (!mode.equals("studio")) {   // upload now, private until then
            Response r = uploads.start(reel, platform, account);
            if (r.status() != 200) { rec.remove(Keys.SCHEDULE); StoreSaves.savePublish(reel, platform, account); }
            return r;
        }
        if (rec.get(Keys.STATUS) != null && Util.str(rec, Keys.STATUS).equals("error")) { rec.put(Keys.STATUS, ""); rec.put(Keys.ERROR, ""); }
        StoreSaves.savePublish(reel, platform, account);
        return Response.ok(Model.reelOut(reel));
    }

    @Override public void postDue(Map<String, Object> reel, String platform, String accountId, OffsetDateTime at, double now) {
        Map<String, Object> rec = Posts.rec(reel, platform, accountId);
        String state = Model.platformState(reel, platform, accountId);
        if (state.equals("posted") || state.equals("uploading")) return;   // (code review 2026-12-08 #28) already there: its record stays as it is
        if (now - at.toEpochSecond() > LATE_SECONDS) {
            rec.put(Keys.STATUS, "error");
            rec.put(Keys.ERROR, "Scheduled for " + Posts.when(at) + ", but Pixel Studios wasn't running then, so nothing was posted. Upload it now or schedule it again.");
            return;
        }
        Response r = uploads.start(reel, platform, accountId);
        if (r.status() != 200) {
            rec.put(Keys.STATUS, "error");
            rec.put(Keys.ERROR, "Scheduled for " + Posts.when(at) + ", but it couldn't be posted: " + Util.str(Util.map(r.body()), Keys.ERROR));
        }
    }
}
