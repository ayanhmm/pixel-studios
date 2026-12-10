package pixelstudios.addons.publishing;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Accounts;
import pixelstudios.connections.Posts;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Model;
import pixelstudios.config.Config;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The publishing add-on: what every platform shares (uploading, scheduling, stats, accounts, sign-in checks). Each
 * platform is an add-on of its own in user-accessible-dashboards/ ({@link Publish.Channel}), with the routes only it has.
 * A request for a platform that isn't installed is nobody's here, so the studio answers {@link AddOns#NO_PUBLISH}.
 */
public final class PublishingAddOn implements AddOns.Server, AddOns.Scheduler {
    @Override public void start() { if (!Config.tool()) Connections.startHealthChecks(); }   // (one tool on its own posts nothing)

    @Override public void postDue(Map<String, Object> reel, String platform, String accountId, OffsetDateTime at, double now) {
        Scheduling.postDue(reel, platform, accountId, at, now);
    }

    @Override public Resp route(Req q) {
        List<String> p = q.parts();
        boolean post = q.method().equals("POST");
        // stats: /publish/<platform>/stats (every account), /publish/<platform>/<account>/stats, /reels/<id>/publish/<platform>/<account>/stats
        if (post && p.size() >= 3 && p.size() <= 4 && p.get(0).equals("publish") && p.get(p.size() - 1).equals("stats")) {
            if (Publish.channel(p.get(1)) == null) return null;
            List<String> ids = null;
            if (q.body().get(Keys.REEL_IDS) instanceof List<?> l) { ids = new ArrayList<>(); for (Object o : l) ids.add(String.valueOf(o)); }
            return Publish.refreshStats(p.get(1), p.size() == 4 ? p.get(2) : null, ids);
        }
        if (p.size() >= 5 && p.get(0).equals("reels") && p.get(2).equals("publish") && Publish.channel(p.get(3)) != null) {
            if (post && p.size() == 6 && p.get(5).equals("stats")) return Publish.refreshStats(p.get(3), p.get(4), List.of(p.get(1)));
            synchronized (Store.LOCK) { return record(q, p); }
        }
        if (q.is("POST", "connections", "check")) {
            if (AddOns.platforms().isEmpty()) return null;
            Map<String, Object> result = Connections.checkAll();
            return Resp.ok(U.obj(Keys.RESULT, result, Keys.ACCOUNTS, Accounts.allOut()));
        }
        if (p.size() >= 3 && p.get(0).equals("accounts") && Publish.channel(p.get(1)) != null) return account(q, p.get(1), p.get(2));
        return null;
    }

    /** /reels/&lt;id&gt;/publish/&lt;platform&gt;/&lt;account&gt;[/upload|/schedule|/forget]. Under the lock. */
    private static Resp record(Req q, List<String> p) {
        Map<String, Object> body = q.body();
        Map<String, Object> reel = Store.REELS.get(p.get(1));
        if (reel == null) return Resp.err(404, "Reel not found");
        String platform = p.get(3), account = p.get(4), action = p.size() > 5 ? p.get(5) : "";
        if (!q.method().equals("POST") || p.size() > 6) return null;
        if (Accounts.get(platform, account) == null) return Resp.err(404, "No such " + Accounts.name(platform) + " account.");
        if (action.equals("upload")) {   // (makes the record only if it goes ahead)
            // (code review 2026-12-08 #28) not while the studio is to post it at a set time: that would post it twice
            Map<String, Object> sched = U.map(U.map(U.map(U.map(reel.get(Keys.PUBLISH)).get(platform)).get(account)).get(Keys.SCHEDULE));
            if (U.str(sched, Keys.MODE).equals("studio"))
                return Resp.err(409, "It's scheduled to post at " + U.str(sched, Keys.AT).replace('T', ' ') + ". Cancel the schedule first to upload it now.");
            return Publish.start(reel, platform, account);
        }
        if (action.equals("schedule")) return Scheduling.schedule(reel, platform, account, body);
        if (!action.isEmpty() && !action.equals("forget")) return null;
        Publish.Channel channel = Publish.channel(platform);
        if (action.isEmpty()) {   // the video's own text and settings for this account
            String bad = channel.recordError(body);
            if (bad != null) return Resp.err(400, bad);
            Map<String, Object> rec = Posts.rec(reel, platform, account);
            for (String k : channel.recordFields()) if (body.containsKey(k)) rec.put(k, body.get(k));
            if (U.truthy(body, Keys.RESET)) channel.recordFields().forEach(rec::remove);   // back to the project's templates
        } else Posts.keepSettings(Posts.rec(reel, platform, account), platform);   // forget: deleted on the platform, so it can be posted again
        StoreSaves.savePublish(reel, platform, account);
        return Resp.ok(Model.reelOut(reel));
    }

    /** /accounts/&lt;platform&gt;/&lt;account&gt;[/test]: rename, test, remove. (Adding and connecting are each platform's own.) */
    private static Resp account(Req q, String platform, String id) {
        Publish.Channel channel = Publish.channel(platform);
        List<String> p = q.parts();
        try {
            if (q.method().equals("POST") && p.size() == 4 && p.get(3).equals("test")) {
                if (Accounts.get(platform, id) == null) return Resp.err(404, "No such account.");
                Map<String, Object> r = channel.test(id);
                return Resp.ok(U.obj(Keys.ACCOUNT, Accounts.out(platform, Accounts.get(platform, id)), Keys.RESULT, r));
            }
            if (q.method().equals("DELETE") && p.size() == 3) {   // remove an account (YouTube: revoke the sign-in at Google first)
                if (Accounts.get(platform, id) == null) return Resp.err(404, "No such account.");
                channel.beforeRemove(id);
                synchronized (Store.LOCK) {
                    Publish.unlinkEverywhere(platform, id);
                    Accounts.delete(platform, id);
                }
                return Resp.ok(U.obj(Keys.OK, true));
            }
        } catch (Net.PubError e) {
            Connections.problem(platform, id, e);
            return Resp.err(400, e.getMessage());
        }
        // rename (no network); a new token or user ID is the platform's own route
        if (q.method().equals("POST") && p.size() == 3 && !q.body().containsKey(Keys.IG_USER_ID) && !U.truthy(q.body(), PublishingKeys.ACCESS_TOKEN)) {
            synchronized (Store.LOCK) {
                Map<String, Object> a = Accounts.get(platform, id);
                if (a == null) return Resp.err(404, "No such account.");
                if (q.body().containsKey(Keys.NAME)) a.put(Keys.NAME, U.str(q.body(), Keys.NAME).strip());
                Accounts.save(platform, a);
                return Resp.ok(U.obj(Keys.ACCOUNT, Accounts.out(platform, a)));
            }
        }
        return null;
    }
}
