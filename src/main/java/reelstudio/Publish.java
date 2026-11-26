package reelstudio;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Uploading to a platform in the background, and fetching stats, for both Instagram and YouTube. */
final class Publish {
    private Publish() {}

    interface Uploader {
        Map<String, Object> upload(Map<String, Object> reel, Map<String, Object> details, java.util.function.Consumer<String> status)
                throws Net.PubError;
    }

    interface StatsFetcher {
        Map<String, Map<String, Object>> fetch(Map<String, Map<String, Object>> recs) throws Net.PubError;
    }

    static Uploader uploader(String platform) {
        return platform.equals("instagram") ? Instagram::upload : YouTube::upload;
    }

    static StatsFetcher stats(String platform) {
        return platform.equals("instagram") ? Instagram::stats : YouTube::stats;
    }

    static String idKey(String platform) { return platform.equals("instagram") ? "media_id" : "video_id"; }

    static Map<String, Object> rec(Map<String, Object> reel, String platform) { return U.map(U.map(reel.get("publish")).get(platform)); }

    /** Checks, then starts the upload in the background. Call under the lock. */
    static Api.Resp start(Map<String, Object> reel, String platform) {
        String state = Model.platformState(reel, platform);
        String name = platform.equals("instagram") ? "Instagram" : "Youtube";
        if (state.equals("posted")) return Api.Resp.err(400, "Already on " + name + ".");
        if (state.equals("uploading")) return Api.Resp.err(400, "Already uploading.");
        if (!Model.phase(reel).equals("ready")) return Api.Resp.err(400, "Build the video first (and rebuild if its clips changed).");
        String why = Model.unsuitable(reel, platform);
        if (!why.isEmpty()) return Api.Resp.err(400, why);
        if (platform.equals("instagram")) {
            try { Instagram.settings(); } catch (Net.PubError e) { return Api.Resp.err(400, e.getMessage()); }
        } else if (!U.truthy(Store.loadConnection("youtube"), "refresh_token")) {
            return Api.Resp.err(400, "YouTube is not connected. Open Dashboards → YouTube and connect it.");
        }
        if (Connections.problemOf(platform) != null)
            return Api.Resp.err(409, Connections.name(platform) + " needs reconnecting first. " + Connections.advice(platform));
        Map<String, Object> rec = rec(reel, platform);
        rec.put("status", "queued");
        rec.put("error", "");
        Store.savePublish(reel, platform);
        String rid = U.str(reel, "id");
        U.daemon(() -> worker(rid, platform));
        return Api.Resp.ok(Model.reelOut(reel));
    }

    private static void worker(String rid, String platform) {
        Map<String, Object> reel, details, rec;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            if (reel == null) return;
            details = Model.publishDetails(reel, platform);
            rec = rec(reel, platform);
        }
        Map<String, Object> r = reel;
        try {
            Map<String, Object> result = uploader(platform).upload(reel, details, s -> {
                synchronized (Store.LOCK) {
                    rec.put("status", s);
                    Store.savePublish(r, platform);
                }
            });
            Connections.ok(platform);
            synchronized (Store.LOCK) {
                rec.putAll(result);
                rec.put("status", "posted");
                rec.put("posted_at", U.stamp());
                rec.put("error", "");
                rec.put("sent", details);
                Store.savePublish(reel, platform);
            }
        } catch (Exception e) {
            if (e instanceof Net.PubError pe) Connections.problem(platform, pe);
            synchronized (Store.LOCK) {
                rec.put("status", "error");
                rec.put("error", e instanceof Net.PubError pe && pe.auth
                        ? Connections.name(platform) + " sign-in expired: nothing was posted. Reconnect it, then try again. (" + e.getMessage() + ")"
                        : String.valueOf(e.getMessage()));
                Store.savePublish(reel, platform);
            }
        }
    }

    /** Fetch stats for posted videos (all of them, or just these ids). Network calls happen outside the lock. */
    static Api.Resp refreshStats(String platform, List<String> reelIds) {
        String key = idKey(platform);
        Map<String, Map<String, Object>> recs = new LinkedHashMap<>();
        synchronized (Store.LOCK) {
            for (var e : Store.REELS.entrySet()) {
                Map<String, Object> rec = rec(e.getValue(), platform);
                if (U.truthy(rec, key) && (reelIds == null || reelIds.contains(e.getKey()))) recs.put(e.getKey(), new LinkedHashMap<>(rec));
            }
        }
        if (recs.isEmpty()) return Api.Resp.err(400, "Nothing posted there yet.");
        Map<String, Map<String, Object>> stats;
        try {
            stats = stats(platform).fetch(recs);
            Connections.ok(platform);
        } catch (Net.PubError e) {
            Connections.problem(platform, e);
            return Api.Resp.err(e.auth ? 409 : 400, e.auth ? Connections.advice(platform) : e.getMessage());
        }
        synchronized (Store.LOCK) {
            for (var e : stats.entrySet()) {
                Map<String, Object> reel = Store.REELS.get(e.getKey());
                if (reel == null) continue;
                rec(reel, platform).put("stats", e.getValue());
                Store.savePublish(reel, platform);
            }
        }
        return Api.Resp.ok(U.obj("updated", (long) stats.size()));
    }

    /** Videos left half-uploaded when the studio was closed: mark them so the user checks before retrying. */
    static void markInterrupted() {
        synchronized (Store.LOCK) {
            for (Map<String, Object> reel : Store.REELS.values())
                for (String p : Store.PLATFORMS) {
                    Map<String, Object> rec = rec(reel, p);
                    if (Model.isUploading(U.str(rec, "status"))) {
                        rec.put("status", "error");
                        rec.put("error", "Reel Studio was closed while uploading. Check " + (p.equals("instagram") ? "Instagram" : "Youtube")
                                + " before trying again.");
                        Store.savePublish(reel, p);
                    }
                }
        }
    }
}
