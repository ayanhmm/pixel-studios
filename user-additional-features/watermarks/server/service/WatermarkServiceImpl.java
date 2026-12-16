package pixelstudios.addons.watermarks.service;

import pixelstudios.addons.watermarks.api.WatermarkKeys;
import pixelstudios.addons.watermarks.api.WatermarkService;
import pixelstudios.addons.watermarks.dao.WatermarkDao;
import pixelstudios.addons.watermarks.validation.WatermarkValidator;
import pixelstudios.util.Keys;
import pixelstudios.store.SiteData;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.Images;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Making, changing and deleting the owner's watermarks, and their pictures. */
public final class WatermarkServiceImpl implements WatermarkService {
    @Override public Resp save(Map<String, Object> body) {
        String id = U.str(body, Keys.ID);
        Map<String, Object> w = id.isEmpty() ? null : Store.WATERMARKS.get(id);
        if (!id.isEmpty() && w == null) return Resp.err(404, "No such watermark.");
        String bad = WatermarkValidator.error(body, w);
        if (bad != null) return Resp.err(400, bad);
        String name = U.str(body, Keys.NAME).strip(), kind = WatermarkValidator.kind(body, w);
        Map<String, Object> next = w == null
                ? U.obj(Keys.ID, U.newId("wm"), Keys.CREATED, U.stamp(), Keys.KIND, kind, Keys.NAME, name, Keys.IMAGE, "", Keys.TEXT, "", Keys.COLOR, "#ffffff", WatermarkKeys.FONT, "arial-bold", Keys.STYLE, "shadow", Keys.FOLDER, "")
                : new LinkedHashMap<>(w);
        if (!name.isEmpty()) next.put(Keys.NAME, name);
        next.put(Keys.KIND, kind);
        if (body.containsKey(Keys.TEXT)) next.put(Keys.TEXT, U.str(body, Keys.TEXT).strip());
        if (body.containsKey(Keys.COLOR)) next.put(Keys.COLOR, U.str(body, Keys.COLOR));
        if (body.containsKey(WatermarkKeys.FONT)) next.put(WatermarkKeys.FONT, U.str(body, WatermarkKeys.FONT));
        if (body.containsKey(Keys.STYLE)) next.put(Keys.STYLE, U.str(body, Keys.STYLE));
        if (body.containsKey(Keys.FOLDER)) next.put(Keys.FOLDER, U.str(body, Keys.FOLDER).strip());
        if (body.containsKey(Keys.PLACE)) next.put(Keys.PLACE, body.get(Keys.PLACE));
        if (body.containsKey(Keys.PLACES)) next.put(Keys.PLACES, body.get(Keys.PLACES) == null ? U.obj() : body.get(Keys.PLACES));
        Store.putWatermark(U.str(next, Keys.ID), next);
        WatermarkDao.save(next);
        return Resp.ok(Brand.out(next));
    }

    @Override public Resp setPicture(Map<String, Object> w, Path upload, String filename) throws IOException {
        if (upload == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(filename)))) return Resp.err(400, "Choose a picture (a PNG with a see-through background works best).");
        String saved = Images.saveTo(Brand.picturesDir(), upload, filename, U.str(w, Keys.NAME), 1080);
        Images.toBin(U.str(w, Keys.IMAGE), "Earlier picture of the watermark “" + U.str(w, Keys.NAME) + "”");   // a new picture replaces the old one (a new file; the old one to Recently deleted: code review 2026-12-08 #7)
        w.put(Keys.IMAGE, saved);
        w.put(Keys.KIND, "picture");
        return saved(w);
    }

    @Override public Resp await(Map<String, Object> w, Map<String, Object> body) {
        String site = U.str(body, Keys.SITE);
        if (!"images".equals(Config.siteKind(SiteData.allSites().get(site)))) return Resp.err(400, "Pick an image site from Connections.");
        w.put(Keys.WAITING, U.obj(Keys.SITE, site, Keys.SINCE, U.now(), WatermarkKeys.SEE_THROUGH, U.truthy(body, WatermarkKeys.SEE_THROUGH)));
        w.put(Keys.KIND, "picture");
        return saved(w);
    }

    @Override public Resp cancel(Map<String, Object> w) {
        w.remove(Keys.WAITING);
        return saved(w);
    }

    @Override public Resp delete(Map<String, Object> w) {
        Store.removeWatermark(U.str(w, Keys.ID));   // into Recently deleted
        WatermarkDao.toBin(w);
        return Resp.ok(U.obj(Keys.OK, true));
    }

    private static Resp saved(Map<String, Object> w) {
        WatermarkDao.save(w);
        return Resp.ok(Brand.out(w));
    }

    @Override public void attachPicture(Map<String, Object> w, Path src) throws IOException {
        Path use = src;
        Path tmp = null;
        if (U.truthy(U.map(w.get(Keys.WAITING)), WatermarkKeys.SEE_THROUGH)) {
            tmp = Files.createTempFile("pixelstudios-wm", ".png");
            U.Run r = U.run(List.of("ffmpeg", "-y", "-v", "error", "-i", src.toString(), "-vf", "format=rgba,colorkey=0xFFFFFF:0.12:0.08", "-frames:v", "1", tmp.toString()), null);
            if (r.code() == 0 && Files.size(tmp) > 0) use = tmp;
        }
        try {
            String saved = Images.saveTo(Brand.picturesDir(), use, use == tmp ? "mark.png" : src.getFileName().toString(), U.str(w, Keys.NAME), 1080);
            Images.toBin(U.str(w, Keys.IMAGE), "Earlier picture of the watermark “" + U.str(w, Keys.NAME) + "”");   // (code review 2026-12-08 #7)
            w.put(Keys.IMAGE, saved);
            w.put(Keys.KIND, "picture");
            w.remove(Keys.WAITING);
            WatermarkDao.save(w);
        } finally {
            if (tmp != null) Files.deleteIfExists(tmp);
        }
    }
}
