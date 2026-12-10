package pixelstudios.connections.service;

import pixelstudios.config.Config;
import pixelstudios.connections.api.SiteForm;
import pixelstudios.connections.api.SiteService;
import pixelstudios.connections.validation.SiteFormValidator;
import pixelstudios.connections.validation.SiteTimingValidator;
import pixelstudios.connections.validation.WatermarkAreaValidator;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.SiteDao;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The user's own sites, and sites' watermarks. */
public final class SiteServiceImpl implements SiteService {
    @Override public Resp save(Map<String, Object> body) {
        SiteForm form = SiteForm.of(body);
        String refused = SiteFormValidator.error(form);
        if (refused != null) return Resp.err(400, refused);
        String sid = form.id(), kind = SiteFormValidator.kind(form);
        Map<String, Object> site = U.obj("id", sid, "name", form.name(), "url", form.url(), "note", form.note(), "plan", form.plan(),
                "domains", form.domains(), "kind", kind, "type", form.type());   // a website, or an open API (Connections → Open APIs)
        if (Config.BY_MEDIA.contains(kind) && form.mediaSent()) site.put("media", Config.mediaList(form.media()));
        if (!form.test().isEmpty()) site.put("test", form.test());   // an open API's Test address (empty = its address)
        StoreFiles.writeJson(SiteDao.file(sid), site);
        Map<String, Object> mem = new LinkedHashMap<>(site);
        mem.put("custom", true);
        Store.CUSTOM_SITES.put(sid, mem);
        return Resp.ok(mem);
    }

    @Override public Resp saveWatermarks(String sid, Map<String, Object> body) {
        if (!SiteData.allSites().containsKey(sid)) return Resp.err(404, "No such site.");
        if (U.truthy(body, "reset")) return reset(sid);
        if (body.containsKey("shape")) return saveShape(sid, body);   // its watermark in one shape of video only (else the areas above are used for it)
        String badTiming = SiteTimingValidator.error(body);
        if (badTiming != null) return Resp.err(400, badTiming);
        List<Object> areas = new ArrayList<>();
        if (!body.containsKey("areas"))   // only the start/end changed: keep the areas as they are
            areas.addAll(SiteData.siteAreas(sid));
        String badAreas = WatermarkAreaValidator.clean(U.list(body.get("areas")), areas);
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

    /** Back to the defaults: everything the owner set for this site is dropped. */
    private static Resp reset(String sid) {
        Store.SITE_MARKS.remove(sid);
        Store.SITE_TRIMS.remove(sid);
        Store.SITE_SHAPE_MARKS.remove(sid);
        U.deleteQuietly(SiteDao.marksFile(sid));
        StoreChanges.touch(SiteDao.marksFile(sid));
        return Resp.ok(U.obj("areas", U.list(U.map(SiteData.watermarkDefaults().get(sid)).get("areas")), "own", false));
    }

    /** One shape's own areas: {shape, areas}, or {shape, same: true} to drop them. */
    private static Resp saveShape(String sid, Map<String, Object> body) {
        String shape = U.str(body, "shape");
        if (!Config.SHAPES.contains(shape)) return Resp.err(400, "shape must be one of " + Config.SHAPES + ".");
        Map<String, Object> by = new LinkedHashMap<>(Store.SITE_SHAPE_MARKS.getOrDefault(sid, Map.of()));
        if (U.truthy(body, "same")) by.remove(shape);
        else {
            List<Object> got = new ArrayList<>();
            String bad = WatermarkAreaValidator.clean(U.list(body.get("areas")), got);
            if (bad != null) return Resp.err(400, bad);
            by.put(shape, got);
        }
        if (by.isEmpty()) Store.SITE_SHAPE_MARKS.remove(sid); else Store.SITE_SHAPE_MARKS.put(sid, by);
        saveSiteMarks(sid);
        return Resp.ok(U.obj("by_shape", by, "areas", SiteData.siteAreas(sid)));
    }

    @Override public Resp remove(String sid) {
        if (!Store.CUSTOM_SITES.containsKey(sid)) return Resp.err(400, "Only your own sites can be removed here; built-in ones live in settings.txt.");
        for (Map<String, Object> p : Store.PROJECTS.values())
            if (U.str(p, "site").equals(sid)) return Resp.err(400, "A project uses this site. Change or delete that project first.");
        Map<String, Object> gone = Store.CUSTOM_SITES.remove(sid);
        Bin.put("site", U.str(gone, "name"), List.of(SiteDao.file(sid)), U.obj("id", sid));   // (code review 2026-12-08 #7) to Recently deleted
        return Resp.ok(U.obj("ok", true));
    }

    /** user-data/catalog/site-marks/&lt;site&gt;.json: its areas (all shapes), its areas per shape, its timed marks. */
    private static void saveSiteMarks(String sid) {
        Map<String, Object> f = U.obj("site", sid);   // only what the owner set: the rest keeps following the defaults
        if (Store.SITE_MARKS.containsKey(sid)) f.put("areas", Store.SITE_MARKS.get(sid));
        if (Store.SITE_TRIMS.containsKey(sid)) f.put("times", SiteData.siteTimes(sid));
        if (Store.SITE_SHAPE_MARKS.containsKey(sid)) f.put("by_shape", Store.SITE_SHAPE_MARKS.get(sid));
        StoreFiles.writeJson(SiteDao.marksFile(sid), f);
    }
}
