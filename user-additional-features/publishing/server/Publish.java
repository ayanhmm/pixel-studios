package pixelstudios.addons.publishing;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Accounts;
import pixelstudios.connections.Posts;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Model;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Uploading a video to one platform account in the background, and fetching stats, per account. */
public final class Publish {
    private Publish() {}

    /** A platform's side of publishing (its add-on in user-accessible-dashboards/): what the studio needs of it
     *  ({@link AddOns.Platform}) and what posting there takes. */
    public interface Channel extends AddOns.Platform {
        /** Whether this account has what it needs to post. */
        boolean connected(Map<String, Object> account);
        Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status)
                throws Net.PubError;
        /** What goes after the video is up (a thumbnail): returns why it didn't, or "". */
        default String afterUpload(String accountId, Map<String, Object> result, Object prepared) { return ""; }
        /** Read before the upload starts, for {@link #afterUpload} (the thumbnail's file). Call outside the lock. */
        default Object prepare(Map<String, Object> reel) { return null; }
        Map<String, Map<String, Object>> stats(String accountId, Map<String, Map<String, Object>> recs) throws Net.PubError;
        /** A record's key for the post's id there. */
        String idKey();
        /** Asks the platform whether the sign-in works (the Test button and the health checks). */
        Map<String, Object> test(String accountId) throws Net.PubError;
        /** Before an account is removed here (best effort). */
        default void beforeRemove(String accountId) {}
        /** What to do about an expired sign-in. */
        String advice();
        /** Why a change to a record's settings can't be taken, or null. */
        default String recordError(Map<String, Object> body) { return null; }
        /** The schedule mode in which the platform itself publishes at the time (the video is uploaded now), or null. */
        default String publishAtMode() { return null; }
        /** Why such a schedule can't be cancelled here once the video is up. */
        default String cantCancel() { return ""; }

        @Override default void account(Map<String, Object> account, Map<String, Object> out) {
            out.put(PublishingKeys.CONNECTED, connected(account));
            out.put(PublishingKeys.CHECKED, U.str(account, PublishingKeys.CHECKED));
            out.put(Keys.PROBLEM, account.get(Keys.PROBLEM));
        }
    }

    /** That platform's side, or null when its add-on isn't installed. */
    static Channel channel(String platform) { return AddOns.platform(platform) instanceof Channel c ? c : null; }

    /** Checks, then starts the upload in the background. Call under the lock. */
    static Resp start(Map<String, Object> reel, String platform, String accountId) {
        Map<String, Object> acc = Accounts.get(platform, accountId);
        if (acc == null) return Resp.err(404, "No such " + Accounts.name(platform) + " account.");
        Channel channel = channel(platform);
        if (channel == null) return Resp.err(404, AddOns.NO_PUBLISH);
        String who = Accounts.label(platform, accountId);
        if (!Model.linked(reel, platform).contains(accountId))
            return Resp.err(400, "This video's project isn't linked to " + who + ". Link it in Edit project → Publish to, if it should go there.");
        String state = Model.platformState(reel, platform, accountId);
        if (state.equals("posted")) return Resp.err(400, "Already on " + who + ".");
        if (state.equals("uploading")) return Resp.err(400, "Already uploading to " + who + ".");
        if (!Model.phase(reel).equals("ready")) return Resp.err(400, "Build the video first (and rebuild if its clips changed).");
        String why = channel.unsuitable(reel);
        if (!why.isEmpty()) return Resp.err(400, why);
        if (!channel.connected(acc))
            return Resp.err(400, who + " isn't connected. Open Dashboards → " + Accounts.name(platform) + " and connect it.");
        if (Connections.problemOf(platform, accountId) != null)
            return Resp.err(409, who + " needs reconnecting first. " + channel.advice());
        Map<String, Object> rec = Posts.rec(reel, platform, accountId);
        rec.put(Keys.STATUS, "queued");
        rec.put(Keys.ERROR, "");
        StoreSaves.savePublish(reel, platform, accountId);
        String rid = U.str(reel, Keys.ID);
        U.daemon(() -> worker(rid, channel, accountId));
        return Resp.ok(Model.reelOut(reel));
    }

    private static void worker(String rid, Channel channel, String accountId) {
        String platform = channel.platform();
        Map<String, Object> reel, details, rec;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            if (reel == null) return;
            details = channel.details(reel, accountId);
            rec = Posts.rec(reel, platform, accountId);
            Map<String, Object> sched = U.map(rec.get(Keys.SCHEDULE));
            if (U.str(sched, Keys.MODE).equals(channel.publishAtMode())) details.put(PublishingKeys.PUBLISH_AT, U.str(sched, Keys.AT));   // the platform makes it public then
        }
        Object prepared = channel.prepare(reel);
        Map<String, Object> r = reel;
        try {
            Map<String, Object> result = channel.upload(accountId, reel, details, s -> {
                synchronized (Store.LOCK) {
                    rec.put(Keys.STATUS, s);
                    save(r, platform, accountId, rid);
                }
            });
            Connections.ok(platform, accountId);
            String after = channel.afterUpload(accountId, result, prepared);   // (YouTube: the thumbnail)
            synchronized (Store.LOCK) {
                rec.put(PublishingKeys.THUMBNAIL_ERROR, after);
                rec.putAll(result);
                rec.put(Keys.STATUS, "posted");
                rec.put(Keys.POSTED_AT, U.stamp());
                rec.put(Keys.ERROR, "");
                rec.put(Keys.SENT, details);
                save(reel, platform, accountId, rid);
            }
        } catch (Exception e) {
            if (e instanceof Net.PubError pe) Connections.problem(platform, accountId, pe);
            synchronized (Store.LOCK) {
                rec.put(Keys.STATUS, "error");
                rec.put(Keys.ERROR, e instanceof Net.PubError pe && pe.auth
                        ? Accounts.label(platform, accountId) + " sign-in expired: nothing was posted. Reconnect it, then try again. ("
                          + e.getMessage() + ")"
                        : String.valueOf(e.getMessage()));
                // (code review 2026-12-08 #30) "the platform makes it public later" failed: its time is cleared, so a retry
                // doesn't send a time that may have passed
                Map<String, Object> sched = U.map(rec.get(Keys.SCHEDULE));
                if (channel.publishAtMode() != null && U.str(sched, Keys.MODE).equals(channel.publishAtMode())) {
                    rec.remove(Keys.SCHEDULE);
                    rec.put(Keys.ERROR, U.str(rec, Keys.ERROR) + " (Its public time, " + U.str(sched, Keys.AT).replace('T', ' ') + ", was cleared: upload it again to post it now, or schedule it again.)");
                }
                save(reel, platform, accountId, rid);
            }
        }
    }

    /** (code review 2026-12-08 #29) The post's record, saved where the video is now: in its folder, or, when the video
     *  was deleted while it uploaded, into its copy in Recently deleted (so restoring it brings the post back). Never a
     *  new folder where the deleted video was (that blocked its restore). Under the lock. */
    static void save(Map<String, Object> reel, String platform, String accountId, String rid) {
        if (Store.REELS.get(rid) == reel) { StoreSaves.savePublish(reel, platform, accountId); return; }
        Path in = Bin.binned(VideoDao.publishFile(reel, platform, accountId));
        if (in != null) StoreFiles.writeJson(in, U.map(U.map(U.map(reel.get(Keys.PUBLISH)).get(platform)).get(accountId)));
    }

    /** Fetch stats for posted videos: one account (or all accounts when accountId is null), optionally only some videos.
     *  Network calls happen outside the lock. */
    static Resp refreshStats(String platform, String accountId, List<String> reelIds) {
        Channel channel = channel(platform);
        if (channel == null) return Resp.err(404, AddOns.NO_PUBLISH);
        String key = channel.idKey();
        int updated = 0;
        String lastError = null;
        boolean authProblem = false;
        for (Map<String, Object> acc : Accounts.list(platform)) {
            String aid = U.str(acc, Keys.ID);
            if (accountId != null && !accountId.equals(aid)) continue;
            Map<String, Map<String, Object>> recs = new LinkedHashMap<>();
            synchronized (Store.LOCK) {
                for (var e : Store.REELS.entrySet()) {
                    Map<String, Object> rec = U.map(U.map(U.map(e.getValue().get(Keys.PUBLISH)).get(platform)).get(aid));
                    if (U.truthy(rec, key) && (reelIds == null || reelIds.contains(e.getKey()))) recs.put(e.getKey(), new LinkedHashMap<>(rec));
                }
            }
            if (recs.isEmpty()) continue;
            if (!channel.connected(acc)) { lastError = Accounts.label(platform, aid) + " isn't connected."; continue; }
            Map<String, Map<String, Object>> stats;
            try {
                stats = channel.stats(aid, recs);
                Connections.ok(platform, aid);
            } catch (Net.PubError e) {
                Connections.problem(platform, aid, e);
                authProblem |= e.auth;
                lastError = e.auth ? Accounts.label(platform, aid) + " needs reconnecting. " + channel.advice() : e.getMessage();
                continue;
            }
            synchronized (Store.LOCK) {
                for (var e : stats.entrySet()) {
                    Map<String, Object> reel = Store.REELS.get(e.getKey());
                    if (reel == null) continue;
                    Posts.rec(reel, platform, aid).put(Keys.STATS, e.getValue());
                    StoreSaves.savePublish(reel, platform, aid);
                }
            }
            updated += stats.size();
        }
        if (updated == 0) return Resp.err(authProblem ? 409 : 400, lastError != null ? lastError : "Nothing posted there yet.");
        return Resp.ok(U.obj(Keys.UPDATED, (long) updated, Keys.ERRORS, lastError == null ? List.of() : List.of(lastError)));
    }

    // ------------------------------------------------------------ which projects an account is linked to
    /** A new account is linked to every project that isn't linked to any account of that platform yet. Call under the lock. */
    public static void linkToUnlinkedProjects(String platform, String id) {
        for (Map<String, Object> p : Store.PROJECTS.values()) {
            Map<String, Object> links = U.map(p.get(Keys.ACCOUNTS));
            if (U.list(links.get(platform)).isEmpty()) {
                List<Object> l = new ArrayList<>(List.of(id));
                links.put(platform, l);
                p.put(Keys.ACCOUNTS, links);
                StoreSaves.saveProject(p);
            }
        }
    }

    /** Remove an account from every project's links. Call under the lock. */
    static void unlinkEverywhere(String platform, String id) {
        for (Map<String, Object> p : Store.PROJECTS.values()) {
            Map<String, Object> links = U.map(p.get(Keys.ACCOUNTS));
            List<Object> l = U.list(links.get(platform));
            if (l.remove(id)) {
                p.put(Keys.ACCOUNTS, links);
                StoreSaves.saveProject(p);
            }
        }
    }

    // ------------------------------------------------------------ the platforms' answers
    /** The JSON answer, or a PubError saying what went wrong (with the platform's own error code when it gives one).
     *  The sign-in is the problem on HTTP 401, or when signedOut says so of the answer's "error". */
    public static Map<String, Object> jsonOrError(Net.Res r, String who, Predicate<Object> signedOut) throws Net.PubError {
        String text = new String(r.body(), StandardCharsets.UTF_8);
        Map<String, Object> obj = new LinkedHashMap<>();
        try {
            Object v = Json.parse(text.isBlank() ? "{}" : text);
            if (v instanceof Map) obj = U.map(v);
        } catch (IllegalArgumentException ignored) { /* not JSON */ }
        if (r.status() >= 200 && r.status() < 300) return obj;
        Object err = obj.get(Keys.ERROR);
        String msg;
        boolean auth = r.status() == 401 || signedOut.test(err);
        if (err instanceof Map<?, ?>) {
            Map<String, Object> e = U.map(err);
            msg = U.truthy(e, Keys.MESSAGE) ? U.str(e, Keys.MESSAGE) : Json.write(e);
            Object code = e.get(PublishingKeys.CODE);
            if (code != null && !(code instanceof Number n && n.longValue() == r.status())) msg = "(code " + code + ") " + msg;   // e.g. 190 = bad token
        } else if (U.truthy(obj, PublishingKeys.ERROR_DESCRIPTION)) {
            msg = U.str(obj, PublishingKeys.ERROR_DESCRIPTION);
        } else if (err != null) {
            msg = err.toString();
        } else {
            msg = text.length() > 300 ? text.substring(0, 300) : text;
        }
        throw new Net.PubError(who + " " + r.status() + ": " + msg, auth);
    }
}
