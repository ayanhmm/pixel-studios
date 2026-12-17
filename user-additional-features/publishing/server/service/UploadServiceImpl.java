package pixelstudios.addons.publishing.service;

import pixelstudios.util.Log;
import pixelstudios.videos.api.VideoFiles;
import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.api.SignInHealthService;
import pixelstudios.addons.publishing.api.UploadService;
import pixelstudios.addons.publishing.channel.Channel;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Accounts;
import pixelstudios.connections.Posts;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Model;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.Map;

/** Uploading a video to one platform account in the background. */
public final class UploadServiceImpl implements UploadService {
    private final SignInHealthService signIns;

    public UploadServiceImpl(SignInHealthService signIns) { this.signIns = signIns; }

    @Override public Response start(Map<String, Object> reel, String platform, String accountId) {
        Map<String, Object> acc = Accounts.get(platform, accountId);
        if (acc == null) return Response.err(404, "No such " + Accounts.name(platform) + " account.");
        Channel channel = Channel.of(platform);
        if (channel == null) return Response.err(404, AddOns.NO_PUBLISH);
        String who = Accounts.label(platform, accountId);
        if (!Model.linked(reel, platform).contains(accountId))
            return Response.err(400, "This video's project isn't linked to " + who + ". Link it in Edit project → Publish to, if it should go there.");
        String state = Model.platformState(reel, platform, accountId);
        if (state.equals("posted")) return Response.err(400, "Already on " + who + ".");
        if (state.equals("uploading")) return Response.err(400, "Already uploading to " + who + ".");
        if (!Model.phase(reel).equals("ready")) return Response.err(400, "Build the video first (and rebuild if its clips changed).");
        String why = channel.unsuitable(reel);
        if (!why.isEmpty()) return Response.err(400, why);
        if (!channel.connected(acc))
            return Response.err(400, who + " isn't connected. Open Dashboards → " + Accounts.name(platform) + " and connect it.");
        if (signIns.problemOf(platform, accountId) != null)
            return Response.err(409, who + " needs reconnecting first. " + channel.advice());
        Map<String, Object> rec = Posts.rec(reel, platform, accountId);
        rec.put(Keys.STATUS, "queued");
        rec.put(Keys.ERROR, "");
        StoreSaves.savePublish(reel, platform, accountId);
        String rid = Util.str(reel, Keys.ID);
        Util.daemon(() -> worker(rid, channel, accountId));
        return Response.ok(Model.reelOut(reel));
    }

    private void worker(String rid, Channel channel, String accountId) {
        String platform = channel.platform();
        Map<String, Object> reel, rec;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            if (reel == null) return;
            rec = Posts.rec(reel, platform, accountId);
        }
        Map<String, Object> r = reel;
        try {
            Map<String, Object> details;
            // (review 2026-12-15) inside the try too: a channel that couldn't build its details left the post "queued"
            synchronized (Store.LOCK) {
                details = channel.details(reel, accountId);
                Map<String, Object> sched = Util.map(rec.get(Keys.SCHEDULE));
                if (Util.str(sched, Keys.MODE).equals(channel.publishAtMode())) details.put(PublishingKeys.PUBLISH_AT, Util.str(sched, Keys.AT));   // the platform makes it public then
            }
            // (review 2026-12-11 #6) inside the try: a failure here used to end this thread before the record left "queued",
            // and every retry then said "Already uploading" until a restart. A thumbnail that can't be made doesn't stop the post.
            Object prepared;
            try { prepared = channel.prepare(reel); }
            catch (RuntimeException e) { prepared = null; Log.warn("Upload: the thumbnail couldn't be made: " + e.getMessage()); }
            Map<String, Object> result = channel.upload(accountId, reel, details, s -> {
                synchronized (Store.LOCK) {
                    rec.put(Keys.STATUS, s);
                    save(r, platform, accountId, rid);
                }
            });
            signIns.ok(platform, accountId);
            String after = channel.afterUpload(accountId, result, prepared);   // (YouTube: the thumbnail)
            synchronized (Store.LOCK) {
                rec.put(PublishingKeys.THUMBNAIL_ERROR, after);
                rec.putAll(result);
                rec.put(Keys.STATUS, "posted");
                rec.put(Keys.POSTED_AT, Util.stamp());
                rec.put(Keys.ERROR, "");
                rec.put(Keys.SENT, details);
                save(reel, platform, accountId, rid);
            }
        } catch (Exception e) {
            if (e instanceof Net.PubError pe) signIns.problem(platform, accountId, pe);
            synchronized (Store.LOCK) {
                rec.put(Keys.STATUS, "error");
                rec.put(Keys.ERROR, e instanceof Net.PubError pe && pe.auth
                        ? Accounts.label(platform, accountId) + " sign-in expired: nothing was posted. Reconnect it, then try again. ("
                          + e.getMessage() + ")"
                        : String.valueOf(e.getMessage()));
                // (code review 2026-12-08 #30) "the platform makes it public later" failed: its time is cleared, so a retry
                // doesn't send a time that may have passed
                Map<String, Object> sched = Util.map(rec.get(Keys.SCHEDULE));
                if (channel.publishAtMode() != null && Util.str(sched, Keys.MODE).equals(channel.publishAtMode())) {
                    rec.remove(Keys.SCHEDULE);
                    rec.put(Keys.ERROR, Util.str(rec, Keys.ERROR) + " (Its public time, " + Util.str(sched, Keys.AT).replace('T', ' ') + ", was cleared: upload it again to post it now, or schedule it again.)");
                }
                save(reel, platform, accountId, rid);
            }
        }
    }

    /** (code review 2026-12-08 #29) The post's record, saved where the video is now: in its folder, or, when the video
     *  was deleted while it uploaded, into its copy in Recently deleted (so restoring it brings the post back). Never a
     *  new folder where the deleted video was (that blocked its restore). Under the lock. */
    private static void save(Map<String, Object> reel, String platform, String accountId, String rid) {
        if (Store.REELS.get(rid) == reel) { StoreSaves.savePublish(reel, platform, accountId); return; }
        Path in = Bin.binned(VideoFiles.get().publishFile(reel, platform, accountId));
        if (in != null) StoreFiles.writeJson(in, Util.map(Util.map(Util.map(reel.get(Keys.PUBLISH)).get(platform)).get(accountId)));
    }
}
