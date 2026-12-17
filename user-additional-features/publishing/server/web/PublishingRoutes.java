package pixelstudios.addons.publishing.web;

import pixelstudios.addons.publishing.api.AccountService;
import pixelstudios.addons.publishing.api.PostRecordService;
import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.api.ScheduleService;
import pixelstudios.addons.publishing.api.SignInHealthService;
import pixelstudios.addons.publishing.api.StatsService;
import pixelstudios.addons.publishing.channel.Channel;
import pixelstudios.util.Keys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The routes every platform shares. A request for a platform that isn't installed is nobody's here. */
public final class PublishingRoutes {
    private final PostRecordService posts;
    private final ScheduleService schedules;
    private final StatsService stats;
    private final AccountService accounts;
    private final SignInHealthService signIns;

    public PublishingRoutes(PostRecordService posts, ScheduleService schedules, StatsService stats, AccountService accounts, SignInHealthService signIns) {
        this.posts = posts;
        this.schedules = schedules;
        this.stats = stats;
        this.accounts = accounts;
        this.signIns = signIns;
    }

    public Response route(Request q) {
        List<String> p = q.parts();
        boolean post = q.method().equals("POST");
        // stats: /publish/<platform>/stats (every account), /publish/<platform>/<account>/stats, /reels/<id>/publish/<platform>/<account>/stats
        if (post && p.size() >= 3 && p.size() <= 4 && p.get(0).equals("publish") && p.get(p.size() - 1).equals("stats")) {
            if (Channel.of(p.get(1)) == null) return null;
            List<String> ids = null;
            if (q.body().get(Keys.REEL_IDS) instanceof List<?> l) { ids = new ArrayList<>(); for (Object o : l) ids.add(String.valueOf(o)); }
            return stats.refresh(p.get(1), p.size() == 4 ? p.get(2) : null, ids);
        }
        if (p.size() >= 5 && p.get(0).equals("reels") && p.get(2).equals("publish") && Channel.of(p.get(3)) != null) {
            if (post && p.size() == 6 && p.get(5).equals("stats")) return stats.refresh(p.get(3), p.get(4), List.of(p.get(1)));
            synchronized (Store.LOCK) { return record(q, p); }
        }
        if (q.is("POST", "connections", "check")) {
            if (AddOns.platforms().isEmpty()) return null;
            Map<String, Object> result = signIns.checkAll();
            return Response.ok(Util.obj(Keys.RESULT, result, Keys.ACCOUNTS, Accounts.allOut()));
        }
        if (p.size() >= 3 && p.get(0).equals("accounts") && Channel.of(p.get(1)) != null) return account(q, p.get(1), p.get(2));
        return null;
    }

    /** /reels/&lt;id&gt;/publish/&lt;platform&gt;/&lt;account&gt;[/upload|/schedule|/forget]. Under the lock. */
    private Response record(Request q, List<String> p) {
        Map<String, Object> body = q.body();
        Map<String, Object> reel = Store.REELS.get(p.get(1));
        if (reel == null) return Response.err(404, "Reel not found");
        String platform = p.get(3), account = p.get(4), action = p.size() > 5 ? p.get(5) : "";
        if (!q.method().equals("POST") || p.size() > 6) return null;
        if (Accounts.get(platform, account) == null) return Response.err(404, "No such " + Accounts.name(platform) + " account.");
        if (action.equals("upload")) return posts.upload(reel, platform, account);
        if (action.equals("schedule")) return schedules.schedule(reel, platform, account, body);
        if (action.equals("forget")) return posts.forget(reel, platform, account);
        return action.isEmpty() ? posts.edit(reel, platform, account, body) : null;
    }

    /** /accounts/&lt;platform&gt;/&lt;account&gt;[/test]: rename, test, remove. (Adding and connecting are each platform's own.) */
    private Response account(Request q, String platform, String id) {
        List<String> p = q.parts();
        if (q.method().equals("POST") && p.size() == 4 && p.get(3).equals("test")) return accounts.test(platform, id);
        if (q.method().equals("DELETE") && p.size() == 3) return accounts.remove(platform, id);
        // rename (no network); a new token or user ID is the platform's own route
        if (q.method().equals("POST") && p.size() == 3 && !q.body().containsKey(Keys.IG_USER_ID) && !Util.truthy(q.body(), PublishingKeys.ACCESS_TOKEN))
            return accounts.rename(platform, id, q.body());
        return null;
    }
}
