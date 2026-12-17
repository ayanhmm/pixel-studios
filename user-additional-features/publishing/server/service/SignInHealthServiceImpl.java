package pixelstudios.addons.publishing.service;

import pixelstudios.util.Log;
import pixelstudios.addons.publishing.api.SignInHealthService;
import pixelstudios.addons.publishing.channel.Channel;
import pixelstudios.util.Keys;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.Map;

/** Sign-in problems, kept in each account's file, and the checks that find them. */
public final class SignInHealthServiceImpl implements SignInHealthService {
    @Override public void problem(String platform, String accountId, Net.PubError e) {
        Channel channel = Channel.of(platform);
        if (e == null || !e.auth || channel == null) return;
        synchronized (Store.LOCK) {
            Map<String, Object> a = Accounts.get(platform, accountId);
            if (a == null) return;
            Map<String, Object> old = Util.map(a.get(Keys.PROBLEM));
            a.put(Keys.PROBLEM, Util.obj(Keys.KIND, "expired", Keys.MESSAGE, channel.advice(), Keys.DETAIL, e.getMessage(),
                    Keys.AT, Util.truthy(old, Keys.AT) ? old.get(Keys.AT) : Util.stamp()));
            Accounts.save(platform, a);
        }
    }

    @Override public void ok(String platform, String accountId) {
        synchronized (Store.LOCK) {
            Map<String, Object> a = Accounts.get(platform, accountId);
            if (a == null || !a.containsKey(Keys.PROBLEM)) return;
            a.remove(Keys.PROBLEM);
            Accounts.save(platform, a);
        }
    }

    @Override public Map<String, Object> problemOf(String platform, String accountId) {
        Map<String, Object> a = Accounts.get(platform, accountId);
        Object p = a == null ? null : a.get(Keys.PROBLEM);
        return p instanceof Map ? Util.map(p) : null;
    }

    @Override public Map<String, Object> checkAll() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) {
            Channel channel = Channel.of(p);
            if (channel == null) continue;
            for (Map<String, Object> a : Accounts.list(p)) {
                String id = Util.str(a, Keys.ID);
                if (!channel.connected(a)) { out.put(id, "not connected"); continue; }
                try {
                    channel.test(id);
                    ok(p, id);
                    out.put(id, "ok");
                } catch (Net.PubError e) {
                    problem(p, id, e);
                    out.put(id, e.auth ? "expired" : "unreachable: " + e.getMessage());
                }
            }
        }
        return out;
    }

    @Override public void startHealthChecks() {
        Util.daemon(() -> {
            Util.sleep(20);
            while (true) {
                try { checkAll(); } catch (RuntimeException e) { Log.warn("connection check: " + e); }
                Util.sleep(6 * 3600);
            }
        });
    }
}
