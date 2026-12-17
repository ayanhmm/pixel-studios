package pixelstudios.addons.publishing.service;

import pixelstudios.addons.publishing.api.PostRecordService;
import pixelstudios.addons.publishing.api.UploadService;
import pixelstudios.addons.publishing.channel.Channel;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.connections.Posts;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Model;
import pixelstudios.util.Util;
import java.util.Map;

/** Uploading, editing and forgetting a video's post for one account. */
public final class PostRecordServiceImpl implements PostRecordService {
    private final UploadService uploads;

    public PostRecordServiceImpl(UploadService uploads) { this.uploads = uploads; }

    @Override public Response upload(Map<String, Object> reel, String platform, String account) {
        // (code review 2026-12-08 #28) not while the studio is to post it at a set time: that would post it twice
        Map<String, Object> sched = Util.map(Util.map(Util.map(Util.map(reel.get(Keys.PUBLISH)).get(platform)).get(account)).get(Keys.SCHEDULE));
        if (Util.str(sched, Keys.MODE).equals("studio"))
            return Response.err(409, "It's scheduled to post at " + Util.str(sched, Keys.AT).replace('T', ' ') + ". Cancel the schedule first to upload it now.");
        return uploads.start(reel, platform, account);
    }

    @Override public Response edit(Map<String, Object> reel, String platform, String account, Map<String, Object> body) {
        Channel channel = Channel.of(platform);
        String bad = channel.recordError(body);
        if (bad != null) return Response.err(400, bad);
        Map<String, Object> rec = Posts.rec(reel, platform, account);
        for (String k : channel.recordFields()) if (body.containsKey(k)) rec.put(k, body.get(k));
        if (Util.truthy(body, Keys.RESET)) channel.recordFields().forEach(rec::remove);   // back to the project's templates
        return saved(reel, platform, account);
    }

    @Override public Response forget(Map<String, Object> reel, String platform, String account) {
        Posts.keepSettings(Posts.rec(reel, platform, account), platform);
        return saved(reel, platform, account);
    }

    private static Response saved(Map<String, Object> reel, String platform, String account) {
        StoreSaves.savePublish(reel, platform, account);
        return Response.ok(Model.reelOut(reel));
    }
}
