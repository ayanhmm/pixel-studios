package pixelstudios.addons.publishing.service;

import pixelstudios.addons.publishing.api.SignInHealthService;
import pixelstudios.addons.publishing.api.StatsService;
import pixelstudios.addons.publishing.channel.Channel;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Accounts;
import pixelstudios.connections.Posts;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fetching the numbers of posted videos, per account. */
public final class StatsServiceImpl implements StatsService {
    private final SignInHealthService signIns;

    public StatsServiceImpl(SignInHealthService signIns) { this.signIns = signIns; }

    @Override public Response refresh(String platform, String accountId, List<String> reelIds) {
        Channel channel = Channel.of(platform);
        if (channel == null) return Response.err(404, AddOns.NO_PUBLISH);
        String key = channel.idKey();
        int updated = 0;
        String lastError = null;
        boolean authProblem = false;
        for (Map<String, Object> acc : Accounts.list(platform)) {
            String aid = Util.str(acc, Keys.ID);
            if (accountId != null && !accountId.equals(aid)) continue;
            Map<String, Map<String, Object>> recs = new LinkedHashMap<>();
            synchronized (Store.LOCK) {
                for (var e : Store.REELS.entrySet()) {
                    Map<String, Object> rec = Util.map(Util.map(Util.map(e.getValue().get(Keys.PUBLISH)).get(platform)).get(aid));
                    if (Util.truthy(rec, key) && (reelIds == null || reelIds.contains(e.getKey()))) recs.put(e.getKey(), new LinkedHashMap<>(rec));
                }
            }
            if (recs.isEmpty()) continue;
            if (!channel.connected(acc)) { lastError = Accounts.label(platform, aid) + " isn't connected."; continue; }
            Map<String, Map<String, Object>> stats;
            try {
                stats = channel.stats(aid, recs);
                signIns.ok(platform, aid);
            } catch (Net.PubError e) {
                signIns.problem(platform, aid, e);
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
        if (updated == 0) return Response.err(authProblem ? 409 : 400, lastError != null ? lastError : "Nothing posted there yet.");
        return Response.ok(Util.obj(Keys.UPDATED, (long) updated, Keys.ERRORS, lastError == null ? List.of() : List.of(lastError)));
    }
}
