package reelstudio;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Keeps an eye on the Instagram and YouTube sign-ins so an expired one is noticed before an upload, not during it.
 *
 * <p>A sign-in problem is stored in the connection file as {@code problem: {kind, message, detail, at}} and shown in the page
 * until the user reconnects (any successful call clears it). The sign-ins are checked 20 s after start and every 6 hours,
 * on demand (POST /api/connections/check), and every failed upload or stats fetch is looked at too.
 */
final class Connections {
    private Connections() {}

    /** Long-lived Instagram tokens last about 60 days; warn from this age on. */
    static final int IG_WARN_DAYS = 50;
    static final int IG_LIFETIME_DAYS = 60;

    static String name(String platform) { return platform.equals("instagram") ? "Instagram" : "YouTube"; }

    static String advice(String platform) {
        return platform.equals("instagram")
                ? "Your Instagram sign-in (access token) has expired or was removed. Posting and stats are paused until you reconnect: "
                  + "make a new token (Instructions → How to use → Connect Instagram, steps 3 and 5) and paste it in Dashboards → Instagram."
                : "Your YouTube sign-in has expired or was removed. Posting and stats are paused until you reconnect: press Sign in with "
                  + "Google in Dashboards → YouTube. If this happens every 7 days, your Google Cloud app is still in Testing; publish it "
                  + "(Instructions → How to use → Connect YouTube, step 4).";
    }

    /** Record that the sign-in failed (only for sign-in errors; network trouble and rejected videos aren't the sign-in's fault). */
    static void problem(String platform, Net.PubError e) {
        if (e == null || !e.auth) return;
        synchronized (Store.LOCK) {
            Map<String, Object> c = Store.loadConnection(platform);
            if (c.isEmpty()) return;
            Map<String, Object> old = U.map(c.get("problem"));
            c.put("problem", U.obj("kind", "expired", "message", advice(platform), "detail", e.getMessage(),
                    "at", U.truthy(old, "at") ? old.get("at") : U.stamp()));
            Store.saveConnection(platform, c);
        }
    }

    /** The sign-in works (a test, an upload or a stats fetch succeeded): forget any recorded problem. */
    static void ok(String platform) {
        synchronized (Store.LOCK) {
            Map<String, Object> c = Store.loadConnection(platform);
            if (!c.containsKey("problem")) return;
            c.remove("problem");
            Store.saveConnection(platform, c);
        }
    }

    static Map<String, Object> problemOf(String platform) {
        Object p = Store.loadConnection(platform).get("problem");
        return p instanceof Map ? U.map(p) : null;
    }

    /** Days since the Instagram token was pasted in (-1 if unknown). */
    static long tokenAgeDays(Map<String, Object> ig) {
        try {
            return Duration.between(OffsetDateTime.parse(U.str(ig, "token_saved")), OffsetDateTime.now()).toDays();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    static boolean connected(String platform) {
        Map<String, Object> c = Store.loadConnection(platform);
        return platform.equals("instagram") ? U.truthy(c, "ig_user_id") && U.truthy(c, "access_token") : U.truthy(c, "refresh_token");
    }

    /** Check every connected sign-in now (network; call outside the lock). Returns platform -> "ok" | "expired" | "unreachable: …". */
    static Map<String, Object> checkAll() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) {
            if (!connected(p)) { out.put(p, "not connected"); continue; }
            try {
                if (p.equals("instagram")) Instagram.test(); else YouTube.channel();
                ok(p);
                out.put(p, "ok");
            } catch (Net.PubError e) {
                problem(p, e);
                out.put(p, e.auth ? "expired" : "unreachable: " + e.getMessage());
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
