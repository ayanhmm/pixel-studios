package pixelstudios;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Per-site extras for the catalog: a <b>limit</b> (how many generations a plan allows, e.g. 6 a day), how many were
 * <b>used</b> in that time, and the site's <b>icon</b>.
 *
 * <p>Limits come from defaults/site-limits.json (estimated from each free plan); the owner's own (for a subscription)
 * are kept in user-data/catalog/site-settings/&lt;id&gt;.json. {count: 0} means no limit. Usage is every video, captioned version
 * or picture that arrived from the site, plus what the owner adds by hand, in user-data/catalog/site-usage/&lt;id&gt;.json.
 * Icons: the owner's own (user-data/catalog/site-icons/), else the site's logo kept with the app (static/site-logos/&lt;id&gt;.png).
 */
final class Sites {
    private Sites() {}

    static final List<String> PERIODS = List.of("hour", "day", "week", "month");
    private static Map<String, Object> defaults;

    static Path settingsPath(String id) { return Layout.dir("site-settings").resolve(id + ".json"); }
    static Path usagePath(String id) { return Layout.dir("site-usage").resolve(id + ".json"); }
    static Path iconsDir() { return Layout.dir("site-icons"); }

    static synchronized Map<String, Object> limitDefaults() {
        if (defaults == null) {
            Map<String, Object> m = null;
            try { m = Json.parse(Files.readString(Config.DEFAULTS.resolve("site-limits.json"))) instanceof Map<?, ?> x ? U.map(x) : null; }
            catch (IOException | RuntimeException ignored) { /* none */ }
            defaults = m == null ? new LinkedHashMap<>() : m;
        }
        return defaults;
    }

    /** The limit that applies: {count, per, note?}; count 0 = none. */
    static Map<String, Object> limit(String id) {
        Map<String, Object> own = U.map(U.map(Store.SITE_SETTINGS.get(id)).get("limit"));
        if (!own.isEmpty()) return own;
        Map<String, Object> d = U.map(limitDefaults().get(id));
        return d.isEmpty() ? U.obj("count", 0L, "per", "day") : d;
    }

    /** When the current period began (epoch seconds): the last hour, today, the last 7 days, this month. */
    static double periodStart(String per) {
        double now = System.currentTimeMillis() / 1000.0;
        ZoneId z = ZoneId.systemDefault();
        return switch (per) {
            case "hour" -> now - 3600;
            case "week" -> now - 7 * 86400;
            case "month" -> LocalDate.now(z).withDayOfMonth(1).atStartOfDay(z).toEpochSecond();
            default -> LocalDate.now(z).atStartOfDay(z).toEpochSecond();
        };
    }

    static long used(String id, String per) {
        double from = periodStart(per);
        long n = 0;
        for (Object t : U.list(U.map(Store.SITE_USAGE.get(id)).get("times"))) if (t instanceof Number x && x.doubleValue() >= from) n++;
        return n;
    }

    /** One more generation from this site (or one fewer). Older than 32 days is forgotten. Call under the lock. */
    static void record(String id, int add) {
        if (id == null || id.isEmpty()) return;
        double now = System.currentTimeMillis() / 1000.0;
        List<Object> times = new ArrayList<>();
        for (Object t : U.list(U.map(Store.SITE_USAGE.get(id)).get("times"))) if (t instanceof Number x && x.doubleValue() > now - 32 * 86400) times.add(t);
        if (add > 0) times.add(Math.floor(now));
        else if (add < 0 && !times.isEmpty()) times.remove(times.size() - 1);
        Map<String, Object> u = U.obj("site", id, "times", times);
        Store.SITE_USAGE.put(id, u);
        Store.writeJson(usagePath(id), u);
    }

    /** The owner says how many they've used in the current period (made elsewhere, or before the studio counted):
     *  the count is set to n, newest uses taken off or uses added now. Call under the lock. */
    static void setUsed(String id, long n) {
        String per = U.str(limit(id), "per").isEmpty() ? "day" : U.str(limit(id), "per");
        double from = periodStart(per), now = Math.floor(System.currentTimeMillis() / 1000.0);
        List<Object> old = new ArrayList<>(), in = new ArrayList<>();
        for (Object t : U.list(U.map(Store.SITE_USAGE.get(id)).get("times")))
            if (t instanceof Number x) { if (x.doubleValue() >= from) in.add(t); else if (x.doubleValue() > now - 32 * 86400) old.add(t); }
        while (in.size() > n) in.remove(in.size() - 1);
        while (in.size() < n) in.add(now);
        old.addAll(in);
        Map<String, Object> u = U.obj("site", id, "times", old);
        Store.SITE_USAGE.put(id, u);
        Store.writeJson(usagePath(id), u);
    }

    /** Uses drop out of a site's count as time passes (an hour, a day, a week, a month), with nothing saved. Every
     *  30 s the counts are looked at; when one changed, the page is told (the change counter goes up), so the
     *  catalog, the limits and an open site pop-up always show what's used now. */
    static void startClock() {
        U.daemon(() -> {
            String last = "";
            while (true) {
                U.sleep(30);
                try {
                    StringBuilder sig = new StringBuilder();
                    synchronized (Store.LOCK) {
                        for (String id : Config.allSites().keySet()) {
                            String per = U.str(limit(id), "per");
                            sig.append(id).append(':').append(used(id, per.isEmpty() ? "day" : per)).append(';');
                        }
                    }
                    String now = sig.toString();
                    if (!last.isEmpty() && !now.equals(last)) Store.REV.incrementAndGet();
                    last = now;
                } catch (RuntimeException e) { System.err.println("site usage clock: " + e); }
            }
        });
    }

    /** What /state shows for a site: limit, used, icon. */
    static void addOut(String id, Map<String, Object> o) {
        Map<String, Object> l = limit(id);
        o.put("limit", l);
        o.put("limit_default", limitDefaults().containsKey(id) ? limitDefaults().get(id) : U.obj("count", 0L, "per", "day"));
        o.put("limit_own", !U.map(U.map(Store.SITE_SETTINGS.get(id)).get("limit")).isEmpty());
        o.put("used", used(id, U.str(l, "per").isEmpty() ? "day" : U.str(l, "per")));
        String own = U.str(U.map(Store.SITE_SETTINGS.get(id)), "icon");
        o.put("icon", !own.isEmpty() && Files.isRegularFile(Config.UD.resolve(own)) ? "/user-data/" + own
                : Files.isRegularFile(Config.STATIC.resolve("site-logos").resolve(id + ".png")) ? "/site-logos/" + id + ".png" : "");
        o.put("icon_own", !own.isEmpty());
    }

    private static void saveSettings(String id, Map<String, Object> s) {
        s.put("site", id);
        Store.SITE_SETTINGS.put(id, s);
        Store.writeJson(settingsPath(id), s);
    }

    /** POST /sites/&lt;id&gt;/limit {count, per} | {reset: true}; POST /sites/&lt;id&gt;/usage {add: 1 | -1};
     *  POST /sites/&lt;id&gt;/icon (raw picture, header X-Filename); DELETE /sites/&lt;id&gt;/icon (back to its logo). */
    static Api.Resp route(Api.Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.size() != 3 || !parts.get(0).equals("sites")) return null;
        String id = parts.get(1), what = parts.get(2);
        if (!List.of("limit", "usage", "icon").contains(what)) return null;
        if (!Config.allSites().containsKey(id)) return Api.Resp.err(404, "No such site.");
        Map<String, Object> body = q.body(), s = new LinkedHashMap<>(U.map(Store.SITE_SETTINGS.get(id)));
        if (what.equals("limit") && q.method().equals("POST")) {
            if (U.truthy(body, "reset")) s.remove("limit");
            else {
                if (!(body.get("count") instanceof Number) || U.num(body, "count") < 0 || U.num(body, "count") > 10000 || U.num(body, "count") != Math.floor(U.num(body, "count")))
                    return Api.Resp.err(400, "count must be a whole number from 0 (no limit) to 10000.");
                if (!PERIODS.contains(U.str(body, "per"))) return Api.Resp.err(400, "per must be one of " + PERIODS + ".");
                s.put("limit", U.obj("count", (long) U.num(body, "count"), "per", U.str(body, "per")));
            }
            saveSettings(id, s);
            return Api.Resp.ok(U.obj("limit", limit(id), "used", used(id, U.str(limit(id), "per"))));
        }
        if (what.equals("usage") && q.method().equals("POST")) {
            if (body.containsKey("set")) {   // {set: n}: how many were used in the current period, as the owner counts them
                if (!(body.get("set") instanceof Number) || U.num(body, "set") < 0 || U.num(body, "set") > 10000 || U.num(body, "set") != Math.floor(U.num(body, "set")))
                    return Api.Resp.err(400, "set must be a whole number from 0 to 10000.");
                synchronized (Store.LOCK) { setUsed(id, (long) U.num(body, "set")); }
                return Api.Resp.ok(U.obj("used", used(id, U.str(limit(id), "per"))));
            }
            int add = (int) U.num(body, "add");
            if (add != 1 && add != -1) return Api.Resp.err(400, "add must be 1 or -1, or send {set: n}.");
            synchronized (Store.LOCK) { record(id, add); }
            return Api.Resp.ok(U.obj("used", used(id, U.str(limit(id), "per"))));
        }
        if (what.equals("icon") && q.method().equals("POST")) {
            if (q.upload() == null || !Images.EXT.contains(Main.ext(Path.of(q.filename())))) return Api.Resp.err(400, "Choose a picture.");
            String saved = Images.saveTo(iconsDir(), q.upload(), q.filename(), id, 256);
            Images.delete(U.str(s, "icon"));
            s.put("icon", saved);
            saveSettings(id, s);
            return Api.Resp.ok(U.obj("icon", "/user-data/" + saved));
        }
        if (what.equals("icon") && q.method().equals("DELETE")) {
            Images.delete(U.str(s, "icon"));
            s.remove("icon");
            saveSettings(id, s);
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }
}
