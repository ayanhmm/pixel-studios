package pixelstudios.catalog.service;

import pixelstudios.util.Keys;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.api.VariantAddService;
import pixelstudios.config.Config;
import pixelstudios.http.Resp;
import pixelstudios.store.Store;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.FileTypes;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** A new variant, from SVG code or a file; the caller has checked that the picture may have variants. */
public final class VariantAddServiceImpl implements VariantAddService {
    @Override public Resp draw(String imageId, Map<String, Object> body) throws IOException {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        String bad = Variants.nameError(img, U.str(body, Keys.NAME), "");
        if (bad == null) bad = Variants.detailsError(body);
        if (bad != null) return Resp.err(400, bad);
        if (Variants.list(img).size() >= Variants.MAX) return Resp.err(400, "At most " + Variants.MAX + " variants a picture.");
        String saved;
        try { saved = Images.saveSvg(CatalogDao.libraryPictures(), U.str(body, Keys.SVG), U.str(img, Keys.NAME) + " " + U.str(body, Keys.NAME).strip()); }
        catch (IllegalArgumentException x) { return Resp.err(400, x.getMessage()); }
        String rb = Variants.rigError(img, saved);
        if (rb != null) { U.deleteQuietly(Config.ud().resolve(saved)); return Resp.err(400, rb); }
        Map<String, Object> nv = Variants.add(img, U.str(body, Keys.NAME), saved, "drawn");
        Variants.applyDetails(nv, body, "description", "tags");
        Variants.save(img);
        return Resp.ok(Library.imageOut(img));
    }

    @Override public Resp upload(String imageId, Path upload, String filename, Map<String, String> query) throws IOException {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        if (upload == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(filename)))) return Resp.err(400, "Choose a picture.");
        String name = query.getOrDefault(Keys.NAME, "").strip();
        if (name.isEmpty()) name = U.stem(Path.of(filename).getFileName().toString());
        String bad = Variants.nameError(img, name, "");
        if (bad != null) return Resp.err(400, bad);
        if (Variants.list(img).size() >= Variants.MAX) return Resp.err(400, "At most " + Variants.MAX + " variants a picture.");
        String saved;
        try { saved = Images.save(upload, filename, "library", U.str(img, Keys.NAME) + " " + name, 2048); }
        catch (IllegalArgumentException x) { return Resp.err(400, x.getMessage()); }
        String rb = Variants.rigError(img, saved);
        if (rb != null) { U.deleteQuietly(Config.ud().resolve(saved)); return Resp.err(400, rb); }
        Map<String, Object> nv = Variants.add(img, name, saved, "upload");
        Map<String, Object> qd = new LinkedHashMap<>();   // ?description= and ?tags= (2026-12-03)
        if (query.containsKey(Keys.DESCRIPTION)) qd.put(Keys.DESCRIPTION, query.get(Keys.DESCRIPTION));
        if (query.containsKey(Keys.TAGS)) qd.put(Keys.TAGS, query.get(Keys.TAGS));
        if (Variants.detailsError(qd) == null) { Variants.applyDetails(nv, qd, "description", "tags"); Variants.save(img); }
        return Resp.ok(Library.imageOut(img));
    }
}
