package pixelstudios.store;

import pixelstudios.util.Keys;
import java.util.ArrayList;
import pixelstudios.util.U;
import pixelstudios.config.Config;
import java.util.function.Supplier;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.nio.file.Path;

/** A site's watermark areas and timed marks (the owner's, else the researched default), and every site there is. */
public final class SiteData {
    private SiteData() {}

    /** The models on this Mac, as sites; the studio sets this when it starts. */
    public static Supplier<Map<String, Map<String, Object>>> localSites = Map::of;

    private static Map<String, Object> markDefaults;
    /** Where each built-in site puts its watermark, from defaults/watermarks.json ({site id: {areas, note, sources}}). */
    public static synchronized Map<String, Object> watermarkDefaults() {
        if (markDefaults == null) {
            markDefaults = StoreFiles.readJson(Config.DEFAULTS.resolve("watermarks.json"), new LinkedHashMap<>());
        }
        return markDefaults;
    }
    /** Where this site puts its watermark: the owner's areas, else the researched default. */
    public static List<Object> siteAreas(String siteId) {
        return Store.SITE_MARKS.containsKey(siteId) ? Store.SITE_MARKS.get(siteId) : U.list(U.map(watermarkDefaults().get(siteId)).get(Keys.AREAS));
    }
    /** Where it puts its watermark in that shape of video: the owner's areas for the shape, else its areas for every shape. */
    public static List<Object> siteAreas(String siteId, String shape) {
        Object by = U.map(Store.SITE_SHAPE_MARKS.get(siteId)).get(shape);
        return by instanceof List<?> ? U.list(by) : siteAreas(siteId);
    }
    /** The parts of this site's videos with a mark on the whole picture: the owner's, else the researched default. */
    public static List<Object> siteTimes(String siteId) {
        Map<String, Object> own = Store.SITE_TRIMS.get(siteId);
        if (own != null) return own.containsKey(Keys.TIMES) ? U.list(own.get(Keys.TIMES)) : Config.timesFromTrim(U.num(own, Keys.START), U.num(own, Keys.END));
        Map<String, Object> d = U.map(watermarkDefaults().get(siteId));
        return d.containsKey(Keys.TIMES) ? U.list(d.get(Keys.TIMES)) : Config.timesFromTrim(U.num(d, Keys.TRIM_START), U.num(d, Keys.TRIM_END));
    }
    /** A project's timed marks (cut from each new clip): its own, else from its older trim, else its site's. */
    public static List<Object> projectTimes(Map<String, Object> p) {
        if (p.get(Keys.TIMES) instanceof List<?> l) return U.list(l);
        if (p.get(Keys.TRIM) instanceof Map<?, ?> t) return Config.timesFromTrim(U.num(U.map(t), Keys.START), U.num(U.map(t), Keys.END));
        return siteTimes(U.str(p, Keys.SITE));
    }
    /** Seconds to cut from the start and end of this site's videos: the owner's, else the researched default. */
    public static double[] siteTrim(String siteId) {
        double st = 0, en = 0;
        for (Object o : siteTimes(siteId)) {
            Map<String, Object> t = U.map(o);
            if (!U.truthy(t, Keys.END) && U.num(t, Keys.FROM) <= 0.05) st = Math.max(st, U.num(t, Keys.TO));
            if (U.truthy(t, Keys.END) && U.num(t, Keys.TO) <= 0.05) en = Math.max(en, U.num(t, Keys.FROM));
        }
        return new double[]{st, en};
    }
    public static Map<String, Map<String, Object>> allSites() {
        Map<String, Map<String, Object>> all = new LinkedHashMap<>(Config.BUILTIN_SITES);
        all.putAll(Store.CUSTOM_SITES);
        all.putAll(localSites.get());   // models on this Mac, as sites of their role's kind (a project can use a local renderer)
        return all;
    }
    public static Path iconsDir() { return Layout.dir("site-icons"); }

    public static List<Object> cleanTimes(List<Object> in) {
        List<Object> out = new ArrayList<>();
        for (Object o : in) { Map<String, Object> t = U.map(o); out.add(Config.time(U.round2(U.num(t, Keys.FROM)), U.round2(U.num(t, Keys.TO)), U.truthy(t, Keys.END))); }
        return out;
    }
}
