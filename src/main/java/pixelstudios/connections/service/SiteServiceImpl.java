package pixelstudios.connections.service;

import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.util.Keys;
import pixelstudios.config.Config;
import pixelstudios.config.Site;
import pixelstudios.connections.api.SiteForm;
import pixelstudios.connections.api.SiteService;
import pixelstudios.connections.validation.SiteFormValidator;
import pixelstudios.connections.validation.SiteTimingValidator;
import pixelstudios.connections.validation.WatermarkAreaValidator;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.SiteDao;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The user's own sites, and sites' watermarks. */
public final class SiteServiceImpl implements SiteService {
    @Override public Response save(Map<String, Object> body) {
        SiteForm form = SiteForm.of(body);
        String refused = SiteFormValidator.error(form);
        if (refused != null) return Response.err(400, refused);
        String sid = form.id(), kind = SiteFormValidator.kind(form);
        List<Object> media = Config.BY_MEDIA.contains(kind) && form.mediaSent() ? Config.mediaList(form.media()) : null;
        // a website, or an open API (Connections → Open APIs) with its Test address (empty = its address)
        Map<String, Object> site = new Site(sid, form.name(), form.url(), form.note(), form.plan(), form.domains(), kind, form.type(), media, form.test(), "").saved();
        StoreFiles.writeJson(SiteDao.file(sid), site);
        Map<String, Object> mem = new LinkedHashMap<>(site);
        mem.put(Keys.CUSTOM, true);
        Store.putCustomSite(sid, mem);
        return Response.ok(mem);
    }

    @Override public Response saveWatermarks(String sid, Map<String, Object> body) {
        if (!SiteData.allSites().containsKey(sid)) return Response.err(404, "No such site.");
        if (Util.truthy(body, Keys.RESET)) return reset(sid);
        if (body.containsKey(Keys.SHAPE)) return saveShape(sid, body);   // its watermark in one shape of video only (else the areas above are used for it)
        String badTiming = SiteTimingValidator.error(body);
        if (badTiming != null) return Response.err(400, badTiming);
        List<Object> areas = new ArrayList<>();
        if (!body.containsKey(Keys.AREAS))   // only the start/end changed: keep the areas as they are
            areas.addAll(SiteData.siteAreas(sid));
        String badAreas = WatermarkAreaValidator.clean(Util.list(body.get(Keys.AREAS)), areas);
        if (badAreas != null) return Response.err(400, badAreas);
        Store.putSiteMarks(sid, areas);
        List<Object> times;
        if (body.get(Keys.TIMES) != null) times = SiteData.cleanTimes(Util.list(body.get(Keys.TIMES)));
        else if (body.get(Keys.TRIM_START) != null || body.get(Keys.TRIM_END) != null) {   // the older form: the first / last seconds
            double[] tr = SiteData.siteTrim(sid);
            times = Config.timesFromTrim(body.get(Keys.TRIM_START) != null ? Util.num(body, Keys.TRIM_START) : tr[0], body.get(Keys.TRIM_END) != null ? Util.num(body, Keys.TRIM_END) : tr[1]);
        } else times = SiteData.siteTimes(sid);
        Store.putSiteTrim(sid, Util.obj(Keys.TIMES, times));
        saveSiteMarks(sid);
        double[] tr = SiteData.siteTrim(sid);
        return Response.ok(Util.obj(Keys.AREAS, areas, ConnectionKeys.OWN, true, Keys.TIMES, times, Keys.TRIM_START, tr[0], Keys.TRIM_END, tr[1]));
    }

    /** Back to the defaults: everything the owner set for this site is dropped. */
    private static Response reset(String sid) {
        Store.removeSiteMarks(sid);
        Store.removeSiteTrim(sid);
        Store.removeSiteShapeMarks(sid);
        Util.deleteQuietly(SiteDao.marksFile(sid));
        StoreChanges.touch(SiteDao.marksFile(sid));
        return Response.ok(Util.obj(Keys.AREAS, Util.list(Util.map(SiteData.watermarkDefaults().get(sid)).get(Keys.AREAS)), ConnectionKeys.OWN, false));
    }

    /** One shape's own areas: {shape, areas}, or {shape, same: true} to drop them. */
    private static Response saveShape(String sid, Map<String, Object> body) {
        String shape = Util.str(body, Keys.SHAPE);
        if (!Config.SHAPES.contains(shape)) return Response.err(400, "shape must be one of " + Config.SHAPES + ".");
        Map<String, Object> by = new LinkedHashMap<>(Store.SITE_SHAPE_MARKS.getOrDefault(sid, Map.of()));
        if (Util.truthy(body, Keys.SAME)) by.remove(shape);
        else {
            List<Object> got = new ArrayList<>();
            String bad = WatermarkAreaValidator.clean(Util.list(body.get(Keys.AREAS)), got);
            if (bad != null) return Response.err(400, bad);
            by.put(shape, got);
        }
        if (by.isEmpty()) Store.removeSiteShapeMarks(sid); else Store.putSiteShapeMarks(sid, by);
        saveSiteMarks(sid);
        return Response.ok(Util.obj(Keys.BY_SHAPE, by, Keys.AREAS, SiteData.siteAreas(sid)));
    }

    @Override public Response remove(String sid) {
        if (!Store.CUSTOM_SITES.containsKey(sid)) return Response.err(400, "Only your own sites can be removed here; built-in ones are config files in src/main/resources/configs/sites.");
        for (Map<String, Object> p : Store.PROJECTS.values())
            if (Util.str(p, Keys.SITE).equals(sid)) return Response.err(400, "A project uses this site. Change or delete that project first.");
        Map<String, Object> gone = Store.removeCustomSite(sid);
        Bin.put(Keys.SITE, Util.str(gone, Keys.NAME), List.of(SiteDao.file(sid)), Util.obj(Keys.ID, sid));   // (code review 2026-12-08 #7) to Recently deleted
        return Response.ok(Util.obj(Keys.OK, true));
    }

    /** user-data/catalog/site-marks/&lt;site&gt;.json: its areas (all shapes), its areas per shape, its timed marks. */
    private static void saveSiteMarks(String sid) {
        Map<String, Object> f = Util.obj(Keys.SITE, sid);   // only what the owner set: the rest keeps following the defaults
        if (Store.SITE_MARKS.containsKey(sid)) f.put(Keys.AREAS, Store.SITE_MARKS.get(sid));
        if (Store.SITE_TRIMS.containsKey(sid)) f.put(Keys.TIMES, SiteData.siteTimes(sid));
        if (Store.SITE_SHAPE_MARKS.containsKey(sid)) f.put(Keys.BY_SHAPE, Store.SITE_SHAPE_MARKS.get(sid));
        StoreFiles.writeJson(SiteDao.marksFile(sid), f);
    }
}
