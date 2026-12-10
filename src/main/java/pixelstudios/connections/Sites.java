package pixelstudios.connections;

import pixelstudios.store.SiteData;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Images;
import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.U;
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
 * Icons: the owner's own (user-data/catalog/site-icons/), else the site's logo kept with the app (static/site-logos/&lt;id&gt;.png) or with its add-on (logos/).
 */
public final class Sites {
    private Sites() {}

    static final List<String> PERIODS = List.of("hour", "day", "week", "month");
    private static Map<String, Object> defaults;

    static Path settingsPath(String id) { return Layout.dir("site-settings").resolve(id + ".json"); }
    static Path usagePath(String id) { return Layout.dir("site-usage").resolve(id + ".json"); }

    static synchronized Map<String, Object> limitDefaults() {
        if (defaults == null) {
            defaults = StoreFiles.readJson(Config.DEFAULTS.resolve("site-limits.json"), new LinkedHashMap<>());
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
        double now = U.now();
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
    public static void record(String id, int add) {
        if (id == null || id.isEmpty()) return;
        double now = U.now();
        List<Object> times = new ArrayList<>();
        for (Object t : U.list(U.map(Store.SITE_USAGE.get(id)).get("times"))) if (t instanceof Number x && x.doubleValue() > now - 32 * 86400) times.add(t);
        if (add > 0) times.add(Math.floor(now));
        else if (add < 0 && !times.isEmpty()) times.remove(times.size() - 1);
        Map<String, Object> u = U.obj("site", id, "times", times);
        Store.SITE_USAGE.put(id, u);
        StoreFiles.writeJson(usagePath(id), u);
    }

    /** The owner says how many they've used in the current period (made elsewhere, or before the studio counted):
     *  the count is set to n, newest uses taken off or uses added now. Call under the lock. */
    static void setUsed(String id, long n) {
        String per = U.str(limit(id), "per").isEmpty() ? "day" : U.str(limit(id), "per");
        double from = periodStart(per), now = Math.floor(U.now());
        List<Object> old = new ArrayList<>(), in = new ArrayList<>();
        for (Object t : U.list(U.map(Store.SITE_USAGE.get(id)).get("times")))
            if (t instanceof Number x) { if (x.doubleValue() >= from) in.add(t); else if (x.doubleValue() > now - 32 * 86400) old.add(t); }
        while (in.size() > n) in.remove(in.size() - 1);
        while (in.size() < n) in.add(now);
        old.addAll(in);
        Map<String, Object> u = U.obj("site", id, "times", old);
        Store.SITE_USAGE.put(id, u);
        StoreFiles.writeJson(usagePath(id), u);
    }

    /** Uses drop out of a site's count as time passes (an hour, a day, a week, a month), with nothing saved. Every
     *  30 s the counts are looked at; when one changed, the page is told (the change counter goes up), so the
     *  catalog, the limits and an open site pop-up always show what's used now. */
    public static void startClock() {
        U.daemon(() -> {
            String last = "";
            while (true) {
                U.sleep(30);
                try {
                    StringBuilder sig = new StringBuilder();
                    synchronized (Store.LOCK) {
                        for (String id : SiteData.allSites().keySet()) {
                            String per = U.str(limit(id), "per");
                            sig.append(id).append(':').append(used(id, per.isEmpty() ? "day" : per)).append(';');
                        }
                    }
                    String now = sig.toString();
                    if (!last.isEmpty() && !now.equals(last)) StoreChanges.REV.incrementAndGet();
                    last = now;
                } catch (RuntimeException e) { System.err.println("site usage clock: " + e); }
            }
        });
    }

    /** What /state shows for a site: limit, used, icon. */
    public static void addOut(String id, Map<String, Object> o) {
        Map<String, Object> l = limit(id);
        o.put("limit", l);
        o.put("limit_default", limitDefaults().containsKey(id) ? limitDefaults().get(id) : U.obj("count", 0L, "per", "day"));
        o.put("limit_own", !U.map(U.map(Store.SITE_SETTINGS.get(id)).get("limit")).isEmpty());
        o.put("used", used(id, U.str(l, "per").isEmpty() ? "day" : U.str(l, "per")));
        String own = U.str(U.map(Store.SITE_SETTINGS.get(id)), "icon");
        o.put("icon", !own.isEmpty() && Files.isRegularFile(Config.UD.resolve(own)) ? "/user-data/" + own
                : Files.isRegularFile(Config.STATIC.resolve("site-logos").resolve(id + ".png")) ? "/site-logos/" + id + ".png" : AddOns.logo(id));
        o.put("icon_own", !own.isEmpty());
        Object t = U.map(Store.SITE_SETTINGS.get(id)).get("last_test");
        if (t != null) o.put("last_test", t);
    }

    private static final String UA = "PixelStudios/1.0 (local video studio app)";

    /** POST /sites/&lt;id&gt;/test: asks an open API its Test address (settings.txt's 6th part, or the address the owner
     *  gave, else its address; with a 7th part, a JSON body, it's a POST) and keeps what came back: {at, ok, status, ms, type, bytes, address, preview, error?}.
     *  Called outside the studio's lock (a slow answer must not hold it up); only the result is saved under it. */
    public static Resp test(Req q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(0).equals("sites") || !p.get(2).equals("test") || !q.method().equals("POST")) return null;
        Map<String, Object> site;
        synchronized (Store.LOCK) { site = SiteData.allSites().get(p.get(1)); }
        if (site == null) return Resp.err(404, "No such site.");
        if (!"api".equals(U.str(site, "type"))) return Resp.err(400, "Only open APIs have a Test: a website is tried by opening it.");
        String address = U.truthy(site, "test") ? U.str(site, "test") : U.str(site, "url");
        Map<String, Object> out = U.obj("at", U.stamp(), "address", address);
        long t0 = System.nanoTime();
        try {
            String sent = U.str(site, "test_body");   // a JSON body (a GraphQL API): sent as a POST
            Net.Res r = sent.isEmpty() ? Net.request("GET", address, Map.of("Accept", "application/json, */*", "User-Agent", UA), null, 20)
                    : Net.request("POST", address, Map.of("Accept", "application/json", "Content-Type", "application/json", "User-Agent", UA), Net.bytes(sent.getBytes(java.nio.charset.StandardCharsets.UTF_8)), 20);
            String type = r.header("content-type"), text = new String(r.body(), 0, Math.min(r.body().length, 4000), java.nio.charset.StandardCharsets.UTF_8);
            boolean json = type.contains("json"), parsed = true;
            if (json) try { Json.parse(new String(r.body(), java.nio.charset.StandardCharsets.UTF_8)); } catch (RuntimeException e) { parsed = false; }
            out.put("status", (long) r.status());
            out.put("type", type);
            out.put("bytes", (long) r.body().length);
            out.put("preview", text.replaceAll("\\s+", " ").strip().substring(0, Math.min(300, text.replaceAll("\\s+", " ").strip().length())));
            out.put("ok", r.status() >= 200 && r.status() < 300 && parsed);
            if (r.status() >= 300 && r.status() < 400) out.put("error", "It answered with a redirect (" + r.status() + ") to " + r.header("location") + ": use that as its Test address.");
            else if (r.status() >= 400) out.put("error", "It answered " + r.status() + (r.status() == 429 ? " (too many requests: try again later)" : ""));
            else if (!parsed) out.put("error", "It said JSON, but what came back isn't JSON.");
        } catch (Net.PubError e) {
            out.put("ok", false);
            out.put("error", e.getMessage());
        }
        out.put("ms", (System.nanoTime() - t0) / 1_000_000);
        synchronized (Store.LOCK) {
            Map<String, Object> s = new LinkedHashMap<>(U.map(Store.SITE_SETTINGS.get(p.get(1))));
            s.put("last_test", out);
            saveSettings(p.get(1), s);
        }
        return Resp.ok(out);
    }

    private static void saveSettings(String id, Map<String, Object> s) {
        s.put("site", id);
        Store.SITE_SETTINGS.put(id, s);
        StoreFiles.writeJson(settingsPath(id), s);
    }

    /** POST /sites/&lt;id&gt;/limit {count, per} | {reset: true}; POST /sites/&lt;id&gt;/usage {add: 1 | -1};
     *  POST /sites/&lt;id&gt;/icon (raw picture, header X-Filename); DELETE /sites/&lt;id&gt;/icon (back to its logo). */
    public static Resp route(Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.size() != 3 || !parts.get(0).equals("sites")) return null;
        String id = parts.get(1), what = parts.get(2);
        if (!List.of("limit", "usage", "icon").contains(what)) return null;
        if (!SiteData.allSites().containsKey(id)) return Resp.err(404, "No such site.");
        Map<String, Object> body = q.body(), s = new LinkedHashMap<>(U.map(Store.SITE_SETTINGS.get(id)));
        if (what.equals("limit") && q.method().equals("POST")) {
            if (U.truthy(body, "reset")) s.remove("limit");
            else {
                if (!(body.get("count") instanceof Number) || U.num(body, "count") < 0 || U.num(body, "count") > 10000 || U.num(body, "count") != Math.floor(U.num(body, "count")))
                    return Resp.err(400, "count must be a whole number from 0 (no limit) to 10000.");
                if (!PERIODS.contains(U.str(body, "per"))) return Resp.err(400, "per must be one of " + PERIODS + ".");
                s.put("limit", U.obj("count", (long) U.num(body, "count"), "per", U.str(body, "per")));
            }
            saveSettings(id, s);
            return Resp.ok(U.obj("limit", limit(id), "used", used(id, U.str(limit(id), "per"))));
        }
        if (what.equals("usage") && q.method().equals("POST")) {
            if (body.containsKey("set")) {   // {set: n}: how many were used in the current period, as the owner counts them
                if (!(body.get("set") instanceof Number) || U.num(body, "set") < 0 || U.num(body, "set") > 10000 || U.num(body, "set") != Math.floor(U.num(body, "set")))
                    return Resp.err(400, "set must be a whole number from 0 to 10000.");
                synchronized (Store.LOCK) { setUsed(id, (long) U.num(body, "set")); }
                return Resp.ok(U.obj("used", used(id, U.str(limit(id), "per"))));
            }
            int add = (int) U.num(body, "add");
            if (add != 1 && add != -1) return Resp.err(400, "add must be 1 or -1, or send {set: n}.");
            synchronized (Store.LOCK) { record(id, add); }
            return Resp.ok(U.obj("used", used(id, U.str(limit(id), "per"))));
        }
        if (what.equals("icon") && q.method().equals("POST")) {
            if (q.upload() == null || !Images.EXT.contains(FileTypes.ext(Path.of(q.filename())))) return Resp.err(400, "Choose a picture.");
            String saved = Images.saveTo(SiteData.iconsDir(), q.upload(), q.filename(), id, 256);
            Images.delete(U.str(s, "icon"));
            s.put("icon", saved);
            saveSettings(id, s);
            return Resp.ok(U.obj("icon", "/user-data/" + saved));
        }
        if (what.equals("icon") && q.method().equals("DELETE")) {
            Images.delete(U.str(s, "icon"));
            s.remove("icon");
            saveSettings(id, s);
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }
}
