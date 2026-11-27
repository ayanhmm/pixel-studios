package pixelstudios;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Uploading a video to one Instagram account or YouTube channel in the background, and fetching stats, per account. */
final class Publish {
    private Publish() {}

    interface Uploader {
        Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status)
                throws Net.PubError;
    }

    interface StatsFetcher {
        Map<String, Map<String, Object>> fetch(String accountId, Map<String, Map<String, Object>> recs) throws Net.PubError;
    }

    static Uploader uploader(String platform) { return platform.equals("instagram") ? Instagram::upload : YouTube::upload; }

    static StatsFetcher stats(String platform) { return platform.equals("instagram") ? Instagram::stats : YouTube::stats; }

    static String idKey(String platform) { return platform.equals("instagram") ? "media_id" : "video_id"; }

    /** The video's record for one account (created empty if there's none yet). */
    static Map<String, Object> rec(Map<String, Object> reel, String platform, String accountId) {
        Map<String, Object> pub = U.map(reel.get("publish"));
        Map<String, Object> byAcc = U.map(pub.get(platform));
        pub.put(platform, byAcc);
        reel.put("publish", pub);
        Map<String, Object> r = U.map(byAcc.get(accountId));
        byAcc.put(accountId, r);
        return r;
    }

    /** Checks, then starts the upload in the background. Call under the lock. */
    static Api.Resp start(Map<String, Object> reel, String platform, String accountId) {
        Map<String, Object> acc = Accounts.get(platform, accountId);
        if (acc == null) return Api.Resp.err(404, "No such " + Connections.name(platform) + " account.");
        String who = Connections.label(platform, accountId);
        if (!Model.linked(reel, platform).contains(accountId))
            return Api.Resp.err(400, "This video's project isn't linked to " + who + ". Link it in Edit project → Publish to, if it should go there.");
        String state = Model.platformState(reel, platform, accountId);
        if (state.equals("posted")) return Api.Resp.err(400, "Already on " + who + ".");
        if (state.equals("uploading")) return Api.Resp.err(400, "Already uploading to " + who + ".");
        if (!Model.phase(reel).equals("ready")) return Api.Resp.err(400, "Build the video first (and rebuild if its clips changed).");
        String why = Model.unsuitable(reel, platform);
        if (!why.isEmpty()) return Api.Resp.err(400, why);
        if (!Accounts.connected(platform, acc))
            return Api.Resp.err(400, who + " isn't connected. Open Dashboards → " + Connections.name(platform) + " and connect it.");
        if (Connections.problemOf(platform, accountId) != null)
            return Api.Resp.err(409, who + " needs reconnecting first. " + Connections.advice(platform));
        Map<String, Object> rec = rec(reel, platform, accountId);
        rec.put("status", "queued");
        rec.put("error", "");
        Store.savePublish(reel, platform, accountId);
        String rid = U.str(reel, "id");
        U.daemon(() -> worker(rid, platform, accountId));
        return Api.Resp.ok(Model.reelOut(reel));
    }

    private static void worker(String rid, String platform, String accountId) {
        Map<String, Object> reel, details, rec;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            if (reel == null) return;
            details = Model.publishDetails(reel, platform, accountId);
            rec = rec(reel, platform, accountId);
            Map<String, Object> sched = U.map(rec.get("schedule"));
            if (U.str(sched, "mode").equals("youtube")) details.put("publish_at", U.str(sched, "at"));   // YouTube makes it public then
        }
        Path thumb = platform.equals("youtube") ? Extras.thumbFor(reel) : null;
        Map<String, Object> r = reel;
        try {
            Map<String, Object> result = uploader(platform).upload(accountId, reel, details, s -> {
                synchronized (Store.LOCK) {
                    rec.put("status", s);
                    Store.savePublish(r, platform, accountId);
                }
            });
            Connections.ok(platform, accountId);
            String thumbError = "";
            if (thumb != null) {   // the thumbnail goes after the video; a refusal doesn't undo the post
                try { YouTube.setThumbnail(accountId, U.str(result, "video_id"), thumb); }
                catch (Net.PubError te) { thumbError = "The video is up, but YouTube didn't take the thumbnail: " + te.getMessage(); }
            }
            synchronized (Store.LOCK) {
                rec.put("thumbnail_error", thumbError);
                rec.putAll(result);
                rec.put("status", "posted");
                rec.put("posted_at", U.stamp());
                rec.put("error", "");
                rec.put("sent", details);
                Store.savePublish(reel, platform, accountId);
            }
        } catch (Exception e) {
            if (e instanceof Net.PubError pe) Connections.problem(platform, accountId, pe);
            synchronized (Store.LOCK) {
                rec.put("status", "error");
                rec.put("error", e instanceof Net.PubError pe && pe.auth
                        ? Connections.label(platform, accountId) + " sign-in expired: nothing was posted. Reconnect it, then try again. ("
                          + e.getMessage() + ")"
                        : String.valueOf(e.getMessage()));
                Store.savePublish(reel, platform, accountId);
            }
        }
    }

    /** Fetch stats for posted videos: one account (or all accounts when accountId is null), optionally only some videos.
     *  Network calls happen outside the lock. */
    static Api.Resp refreshStats(String platform, String accountId, List<String> reelIds) {
        String key = idKey(platform);
        int updated = 0;
        String lastError = null;
        boolean authProblem = false;
        for (Map<String, Object> acc : Accounts.list(platform)) {
            String aid = U.str(acc, "id");
            if (accountId != null && !accountId.equals(aid)) continue;
            Map<String, Map<String, Object>> recs = new LinkedHashMap<>();
            synchronized (Store.LOCK) {
                for (var e : Store.REELS.entrySet()) {
                    Map<String, Object> rec = U.map(U.map(U.map(e.getValue().get("publish")).get(platform)).get(aid));
                    if (U.truthy(rec, key) && (reelIds == null || reelIds.contains(e.getKey()))) recs.put(e.getKey(), new LinkedHashMap<>(rec));
                }
            }
            if (recs.isEmpty()) continue;
            if (!Accounts.connected(platform, acc)) { lastError = Connections.label(platform, aid) + " isn't connected."; continue; }
            Map<String, Map<String, Object>> stats;
            try {
                stats = stats(platform).fetch(aid, recs);
                Connections.ok(platform, aid);
            } catch (Net.PubError e) {
                Connections.problem(platform, aid, e);
                authProblem |= e.auth;
                lastError = e.auth ? Connections.label(platform, aid) + " needs reconnecting. " + Connections.advice(platform) : e.getMessage();
                continue;
            }
            synchronized (Store.LOCK) {
                for (var e : stats.entrySet()) {
                    Map<String, Object> reel = Store.REELS.get(e.getKey());
                    if (reel == null) continue;
                    rec(reel, platform, aid).put("stats", e.getValue());
                    Store.savePublish(reel, platform, aid);
                }
            }
            updated += stats.size();
        }
        if (updated == 0) return Api.Resp.err(authProblem ? 409 : 400, lastError != null ? lastError : "Nothing posted there yet.");
        return Api.Resp.ok(U.obj("updated", (long) updated, "errors", lastError == null ? List.of() : List.of(lastError)));
    }

    /** Videos left half-uploaded when the studio was closed: mark them so the user checks before retrying. */
    static void markInterrupted() {
        synchronized (Store.LOCK) {
            for (Map<String, Object> reel : Store.REELS.values())
                for (String p : Store.PLATFORMS)
                    for (var e : U.map(U.map(reel.get("publish")).get(p)).entrySet()) {
                        Map<String, Object> rec = U.map(e.getValue());
                        if (Model.isUploading(U.str(rec, "status"))) {
                            rec.put("status", "error");
                            rec.put("error", "Pixel Studios was closed while uploading. Check " + Connections.label(p, e.getKey()) + " before trying again.");
                            Store.savePublish(reel, p, e.getKey());
                        }
                    }
        }
    }
}
