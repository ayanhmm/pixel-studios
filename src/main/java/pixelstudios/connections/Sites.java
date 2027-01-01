package pixelstudios.connections;

import pixelstudios.util.Log;
import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.SiteDao;
import pixelstudios.store.SiteData;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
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
 * <p>Limits come from each built-in site's config file ("limits", estimated from each free plan); the owner's own (for a subscription)
 * are kept in user-data/catalog/site-settings/&lt;id&gt;.json. {count: 0} means no limit. Usage is every video, captioned version
 * or picture that arrived from the site, plus what the owner adds by hand, in user-data/catalog/site-usage/&lt;id&gt;.json.
 * Icons: the owner's own (user-data/catalog/site-icons/), else the site's logo kept with the app (static/site-logos/&lt;id&gt;.png) or with its add-on (logos/).
 */
public final class Sites {
    private Sites() {}

    public static final List<String> PERIODS = List.of("hour", "day", "week", "month");

    static Path settingsPath(String id) { return SiteDao.settingsFile(id); }
    static Path usagePath(String id) { return SiteDao.usageFile(id); }

    /** The limit that applies: {count, per, note?}; count 0 = none. */
    public static Map<String, Object> limit(String id) {
        Map<String, Object> own = SiteSettings.limit(id);
        if (!own.isEmpty()) return own;
        Map<String, Object> d = Util.map(Config.siteLimits().get(id));
        return d.isEmpty() ? Util.obj(Keys.COUNT, 0L, ConnectionKeys.PER, "day") : d;
    }

    /** When the current period began (epoch seconds): the last hour, today, the last 7 days, this month. */
    static double periodStart(String per) {
        double now = Util.now();
        ZoneId z = ZoneId.systemDefault();
        return switch (per) {
            case "hour" -> now - 3600;
            case "week" -> now - 7 * 86400;
            case "month" -> LocalDate.now(z).withDayOfMonth(1).atStartOfDay(z).toEpochSecond();
            default -> LocalDate.now(z).atStartOfDay(z).toEpochSecond();
        };
    }

    public static long used(String id, String per) {
        double from = periodStart(per);
        long n = 0;
        for (Object t : Util.list(Util.map(Store.SITE_USAGE.get(id)).get(Keys.TIMES))) if (t instanceof Number x && x.doubleValue() >= from) n++;
        return n;
    }

    /** One more generation from this site (or one fewer). Older than 32 days is forgotten. Call under the lock. */
    public static void record(String id, int add) {
        if (id == null || id.isEmpty()) return;
        double now = Util.now();
        List<Object> times = new ArrayList<>();
        for (Object t : Util.list(Util.map(Store.SITE_USAGE.get(id)).get(Keys.TIMES))) if (t instanceof Number x && x.doubleValue() > now - 32 * 86400) times.add(t);
        if (add > 0) times.add(Math.floor(now));
        else if (add < 0 && !times.isEmpty()) times.remove(times.size() - 1);
        Map<String, Object> u = Util.obj(Keys.SITE, id, Keys.TIMES, times);
        Store.putSiteUsage(id, u);
        StoreFiles.writeJson(usagePath(id), u);
    }

    /** The owner says how many they've used in the current period (made elsewhere, or before the studio counted):
     *  the count is set to n, newest uses taken off or uses added now. Call under the lock. */
    public static void setUsed(String id, long n) {
        String per = Util.str(limit(id), ConnectionKeys.PER).isEmpty() ? "day" : Util.str(limit(id), ConnectionKeys.PER);
        double from = periodStart(per), now = Math.floor(Util.now());
        List<Object> old = new ArrayList<>(), in = new ArrayList<>();
        for (Object t : Util.list(Util.map(Store.SITE_USAGE.get(id)).get(Keys.TIMES)))
            if (t instanceof Number x) { if (x.doubleValue() >= from) in.add(t); else if (x.doubleValue() > now - 32 * 86400) old.add(t); }
        while (in.size() > n) in.remove(in.size() - 1);
        while (in.size() < n) in.add(now);
        old.addAll(in);
        Map<String, Object> u = Util.obj(Keys.SITE, id, Keys.TIMES, old);
        Store.putSiteUsage(id, u);
        StoreFiles.writeJson(usagePath(id), u);
    }

    /** Uses drop out of a site's count as time passes (an hour, a day, a week, a month), with nothing saved. Every
     *  30 s the counts are looked at; when one changed, the page is told (the change counter goes up), so the
     *  catalog, the limits and an open site pop-up always show what's used now. */
    public static void startClock() {
        Util.daemon(() -> {
            String last = "";
            while (true) {
                Util.sleep(30);
                try {
                    StringBuilder sig = new StringBuilder();
                    synchronized (Store.LOCK) {
                        for (String id : SiteData.allSites().keySet()) {
                            String per = Util.str(limit(id), ConnectionKeys.PER);
                            sig.append(id).append(':').append(used(id, per.isEmpty() ? "day" : per)).append(';');
                        }
                    }
                    String now = sig.toString();
                    if (!last.isEmpty() && !now.equals(last)) StoreChanges.bump();
                    last = now;
                } catch (RuntimeException e) { Log.warn("site usage clock: " + e); }
            }
        });
    }

    /** What /state shows for a site: limit, used, icon. */
    public static void addOut(String id, Map<String, Object> o) {
        Map<String, Object> l = limit(id);
        o.put(ConnectionKeys.LIMIT, l);
        o.put(ConnectionKeys.LIMIT_DEFAULT, Config.siteLimits().containsKey(id) ? Config.siteLimits().get(id) : Util.obj(Keys.COUNT, 0L, ConnectionKeys.PER, "day"));
        o.put(ConnectionKeys.LIMIT_OWN, !SiteSettings.limit(id).isEmpty());
        o.put(Keys.USED, used(id, Util.str(l, ConnectionKeys.PER).isEmpty() ? "day" : Util.str(l, ConnectionKeys.PER)));
        String own = SiteSettings.icon(id);
        o.put(Keys.ICON, !own.isEmpty() && Files.isRegularFile(Config.ud().resolve(own)) ? "/user-data/" + own
                : Files.isRegularFile(Config.staticDir().resolve("site-logos").resolve(id + ".png")) ? "/site-logos/" + id + ".png" : Util.truthy(o, Keys.LOCAL) ? Util.str(o, Keys.ICON) : AddOns.logo(id));   // a model on this computer brings its own
        o.put(ConnectionKeys.ICON_OWN, !own.isEmpty());
        if (!Util.truthy(o, Keys.LOCAL)) UsageNotes.addOut(o, SiteSettings.usageNotes(id), Config.siteUsageNotes().getOrDefault(id, ""));   // a model on this computer brings its own
        Object t = SiteSettings.lastTest(id);
        if (t != null) o.put(Keys.LAST_TEST, t);
    }

    /** Writes the owner's own settings of a site. */
    public static void saveSettings(String id, Map<String, Object> s) {
        s.put(Keys.SITE, id);
        Store.putSiteSettings(id, s);
        StoreFiles.writeJson(settingsPath(id), s);
    }

}
