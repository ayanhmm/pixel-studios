package pixelstudios.addons.publishing;

import pixelstudios.util.Keys;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Keeps an eye on every platform sign-in so an expired one is noticed before an upload, not during it.
 *
 * <p>A sign-in problem is stored in the account's file as {@code problem: {kind, message, detail, at}} and shown in the page
 * until the user reconnects (any successful call clears it). Sign-ins are checked 20 s after start and every 6 hours,
 * on demand (POST /api/connections/check), and every failed upload or stats fetch is looked at too.
 */
public final class Connections {
    private Connections() {}

    /** Record that the sign-in failed (only for sign-in errors; network trouble and rejected videos aren't the sign-in's fault). */
    public static void problem(String platform, String accountId, Net.PubError e) {
        Publish.Channel channel = Publish.channel(platform);
        if (e == null || !e.auth || channel == null) return;
        synchronized (Store.LOCK) {
            Map<String, Object> a = Accounts.get(platform, accountId);
            if (a == null) return;
            Map<String, Object> old = U.map(a.get(Keys.PROBLEM));
            a.put(Keys.PROBLEM, U.obj(Keys.KIND, "expired", Keys.MESSAGE, channel.advice(), Keys.DETAIL, e.getMessage(),
                    Keys.AT, U.truthy(old, Keys.AT) ? old.get(Keys.AT) : U.stamp()));
            Accounts.save(platform, a);
        }
    }

    /** The sign-in works (a test, an upload or a stats fetch succeeded): forget any recorded problem. */
    public static void ok(String platform, String accountId) {
        synchronized (Store.LOCK) {
            Map<String, Object> a = Accounts.get(platform, accountId);
            if (a == null || !a.containsKey(Keys.PROBLEM)) return;
            a.remove(Keys.PROBLEM);
            Accounts.save(platform, a);
        }
    }

    static Map<String, Object> problemOf(String platform, String accountId) {
        Map<String, Object> a = Accounts.get(platform, accountId);
        Object p = a == null ? null : a.get(Keys.PROBLEM);
        return p instanceof Map ? U.map(p) : null;
    }

    /** Check every connected account now (network; call outside the lock). Returns account id -> "ok" | "expired" | "unreachable: …". */
    static Map<String, Object> checkAll() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) {
            Publish.Channel channel = Publish.channel(p);
            if (channel == null) continue;
            for (Map<String, Object> a : Accounts.list(p)) {
                String id = U.str(a, Keys.ID);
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

    static void startHealthChecks() {
        U.daemon(() -> {
            U.sleep(20);
            while (true) {
                try { checkAll(); } catch (RuntimeException e) { System.err.println("connection check: " + e); }
                U.sleep(6 * 3600);
            }
        });
    }
}
