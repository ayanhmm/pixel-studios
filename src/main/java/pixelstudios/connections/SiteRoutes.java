package pixelstudios.connections;

import pixelstudios.store.SiteData;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The owner's own sites. */
public final class SiteRoutes {
    // ------------------------------------------------------------ the user's own sites (built-in ones live in settings.txt)
    public static final List<String> PLANS = List.of("free", "free + paid", "paid");

    public static Resp sites(Req q) {
        Map<String, Object> body = q.body();
        if (q.is("POST", "sites")) {
            String name = U.str(body, "name").strip(), url = U.str(body, "url").strip();
            if (name.isEmpty() || !url.matches("^https?://[^\\s/]+\\.[^\\s]+$"))
                return Resp.err(400, "A site needs a name and an address starting with https://");
            String sid = U.truthy(body, "id") ? U.str(body, "id") : U.slug(name, "item");
            if (!Store.okId(sid)) return Resp.err(400, "A site's id is letters, digits, - and _ only.");   // (2026-12-02) it names its file
            if (Config.BUILTIN_SITES.containsKey(sid)) return Resp.err(400, "'" + name + "' is already in the built-in catalog. Pick another name.");
            if (!U.truthy(body, "id") && Store.CUSTOM_SITES.containsKey(sid)) return Resp.err(400, "You already have a site called '" + name + "'.");
            String plan = U.truthy(body, "plan") ? U.str(body, "plan") : "free + paid";
            if (!PLANS.contains(plan)) return Resp.err(400, "plan must be one of: " + String.join(", ", PLANS));
            String kind = Config.KINDS.contains(Config.normKind(U.str(body, "kind"))) ? Config.normKind(U.str(body, "kind")) : "video";
            Map<String, Object> site = U.obj("id", sid, "name", name, "url", url, "note", U.str(body, "note").strip(), "plan", plan,
                    "domains", U.splitDomains(U.str(body, "domains")), "kind", kind,
                    "type", "api".equals(U.str(body, "type")) ? "api" : "website");   // a website, or an open API (Connections → Open APIs)
            if (Config.BY_MEDIA.contains(kind) && body.containsKey("media")) {   // a scorer or remover: which media it works on
                List<Object> media = Config.mediaList(body.get("media"));
                if (media == null || media.isEmpty()) return Resp.err(400, "media must be image, video or audio (or a list of them).");
                site.put("media", media);
            }
            String test = U.str(body, "test").strip();   // an open API's Test address (empty = its address)
            if (!test.isEmpty() && !test.matches("^https?://[^\\s/]+\\.[^\\s]+$")) return Resp.err(400, "The Test address must start with https://");
            if (!test.isEmpty()) site.put("test", test);
            StoreFiles.writeJson(Store.customSitePath(sid), site);
            Map<String, Object> mem = new LinkedHashMap<>(site);
            mem.put("custom", true);
            Store.CUSTOM_SITES.put(sid, mem);
            return Resp.ok(mem);
        }
        // ---- where a site puts its watermark: {areas: [{label, x, y, w, h}]} in % of the picture, or {reset: true}
        if (q.method().equals("POST") && q.parts().size() == 3 && q.parts().get(0).equals("sites") && q.parts().get(2).equals("watermarks")) {
            String sid = q.parts().get(1);
            if (!SiteData.allSites().containsKey(sid)) return Resp.err(404, "No such site.");
            if (U.truthy(body, "reset")) {
                Store.SITE_MARKS.remove(sid);
                Store.SITE_TRIMS.remove(sid);
                Store.SITE_SHAPE_MARKS.remove(sid);
                U.deleteQuietly(Store.siteMarksPath(sid));
                StoreChanges.touch(Store.siteMarksPath(sid));
                return Resp.ok(U.obj("areas", U.list(U.map(SiteData.watermarkDefaults().get(sid)).get("areas")), "own", false));
            }
            if (body.containsKey("shape")) {   // its watermark in one shape of video only (else the areas above are used for it)
                String shape = U.str(body, "shape");
                if (!Config.SHAPES.contains(shape)) return Resp.err(400, "shape must be one of " + Config.SHAPES + ".");
                Map<String, Object> by = new LinkedHashMap<>(Store.SITE_SHAPE_MARKS.getOrDefault(sid, Map.of()));
                if (U.truthy(body, "same")) by.remove(shape);
                else {
                    List<Object> got = new ArrayList<>();
                    String bad = cleanAreas(U.list(body.get("areas")), got);
                    if (bad != null) return Resp.err(400, bad);
                    by.put(shape, got);
                }
                if (by.isEmpty()) Store.SITE_SHAPE_MARKS.remove(sid); else Store.SITE_SHAPE_MARKS.put(sid, by);
                saveSiteMarks(sid);
                return Resp.ok(U.obj("by_shape", by, "areas", SiteData.siteAreas(sid)));
            }
            for (String k : List.of("trim_start", "trim_end"))
                if (body.get(k) != null && (!(body.get(k) instanceof Number) || U.num(body, k) < 0 || U.num(body, k) > 15))
                    return Resp.err(400, "Start and end marks are 0 to 15 seconds.");
            String badTimes = Config.timesError(body.get("times"));
            if (badTimes != null) return Resp.err(400, "Timed marks: " + badTimes);
            List<Object> areas = new ArrayList<>();
            if (!body.containsKey("areas"))   // only the start/end changed: keep the areas as they are
                areas.addAll(SiteData.siteAreas(sid));
            String badAreas = cleanAreas(U.list(body.get("areas")), areas);
            if (badAreas != null) return Resp.err(400, badAreas);
            Store.SITE_MARKS.put(sid, areas);
            List<Object> times;
            if (body.get("times") != null) times = SiteData.cleanTimes(U.list(body.get("times")));
            else if (body.get("trim_start") != null || body.get("trim_end") != null) {   // the older form: the first / last seconds
                double[] tr = SiteData.siteTrim(sid);
                times = Config.timesFromTrim(body.get("trim_start") != null ? U.num(body, "trim_start") : tr[0], body.get("trim_end") != null ? U.num(body, "trim_end") : tr[1]);
            } else times = SiteData.siteTimes(sid);
            Store.SITE_TRIMS.put(sid, U.obj("times", times));
            saveSiteMarks(sid);
            double[] tr = SiteData.siteTrim(sid);
            return Resp.ok(U.obj("areas", areas, "own", true, "times", times, "trim_start", tr[0], "trim_end", tr[1]));
        }
        if (q.method().equals("DELETE") && q.parts().size() == 2 && q.parts().get(0).equals("sites")) {
            String sid = q.parts().get(1);
            if (!Store.CUSTOM_SITES.containsKey(sid)) return Resp.err(400, "Only your own sites can be removed here; built-in ones live in settings.txt.");
            for (Map<String, Object> p : Store.PROJECTS.values())
                if (U.str(p, "site").equals(sid)) return Resp.err(400, "A project uses this site. Change or delete that project first.");
            Map<String, Object> gone = Store.CUSTOM_SITES.remove(sid);
            Bin.put("site", U.str(gone, "name"), List.of(Store.customSitePath(sid)), U.obj("id", sid));   // (code review 2026-12-08 #7) to Recently deleted
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }

    /** Checks watermark areas [{label?, x, y, w, h}] (% of the picture) and adds the cleaned ones to out; the problem, or null. */
    static String cleanAreas(List<Object> in, List<Object> out) {
        for (Object o : in) {
            Map<String, Object> a = U.map(o);
            for (String k : List.of("x", "y", "w", "h"))
                if (!(a.get(k) instanceof Number) || U.num(a, k) < 0 || U.num(a, k) > 100) return "Watermark areas need x, y, w and h from 0 to 100 (%).";
            if (U.num(a, "x") + U.num(a, "w") > 100.01 || U.num(a, "y") + U.num(a, "h") > 100.01 || U.num(a, "w") < 1 || U.num(a, "h") < 1)
                return "A watermark area must lie inside the picture.";
            String label = U.str(a, "label").strip();
            if (label.length() > 30) return "Area names are at most 30 characters.";
            out.add(U.obj("label", label.isEmpty() ? "watermark" : label, "x", U.round2(U.num(a, "x")), "y", U.round2(U.num(a, "y")),
                    "w", U.round2(U.num(a, "w")), "h", U.round2(U.num(a, "h"))));
        }
        return out.size() > 6 ? "At most 6 areas per site." : null;
    }

    /** user-data/catalog/site-marks/&lt;site&gt;.json: its areas (all shapes), its areas per shape, its timed marks. */
    static void saveSiteMarks(String sid) {
        Map<String, Object> f = U.obj("site", sid);   // only what the owner set: the rest keeps following the defaults
        if (Store.SITE_MARKS.containsKey(sid)) f.put("areas", Store.SITE_MARKS.get(sid));
        if (Store.SITE_TRIMS.containsKey(sid)) f.put("times", SiteData.siteTimes(sid));
        if (Store.SITE_SHAPE_MARKS.containsKey(sid)) f.put("by_shape", Store.SITE_SHAPE_MARKS.get(sid));
        StoreFiles.writeJson(Store.siteMarksPath(sid), f);
    }
}
