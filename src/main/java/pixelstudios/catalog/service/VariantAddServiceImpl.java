package pixelstudios.catalog.service;

import pixelstudios.util.Keys;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.Transparency;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.api.VariantAddService;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.FileTypes;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** A new variant, from SVG code or a file; the caller has checked that the picture may have variants. */
public final class VariantAddServiceImpl implements VariantAddService {
    @Override public Response draw(String imageId, Map<String, Object> body) throws IOException {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        String bad = Variants.nameError(img, Util.str(body, Keys.NAME), "");
        if (bad == null) bad = Variants.detailsError(body);
        if (bad != null) return Response.err(400, bad);
        if (Variants.list(img).size() >= Variants.MAX) return Response.err(400, "At most " + Variants.MAX + " variants a picture.");
        String saved;
        try { saved = Images.saveSvg(CatalogDao.libraryPictures(), Util.str(body, Keys.SVG), Util.str(img, Keys.NAME) + " " + Util.str(body, Keys.NAME).strip()); }
        catch (IllegalArgumentException x) { return Response.err(400, x.getMessage()); }
        String rb = Variants.rigError(img, saved);
        if (rb != null) { Util.deleteQuietly(Config.ud().resolve(saved)); return Response.err(400, rb); }
        Map<String, Object> nv = Variants.add(img, Util.str(body, Keys.NAME), saved, "drawn");
        Variants.applyDetails(nv, body, "description", "tags");
        Variants.save(img);
        return Response.ok(Library.imageOut(img));
    }

    @Override public Response upload(String imageId, Path upload, String filename, Map<String, String> query) throws IOException {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        if (upload == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(filename)))) return Response.err(400, "Choose a picture.");
        String name = query.getOrDefault(Keys.NAME, "").strip();
        if (name.isEmpty()) name = Util.stem(Path.of(filename).getFileName().toString());
        String bad = Variants.nameError(img, name, "");
        if (bad != null) return Response.err(400, bad);
        if (Variants.list(img).size() >= Variants.MAX) return Response.err(400, "At most " + Variants.MAX + " variants a picture.");
        String saved;
        try { saved = Images.save(upload, filename, "library", Util.str(img, Keys.NAME) + " " + name, 2048); }
        catch (IllegalArgumentException x) { return Response.err(400, x.getMessage()); }
        String rb = Variants.rigError(img, saved);
        if (rb != null) { Util.deleteQuietly(Config.ud().resolve(saved)); return Response.err(400, rb); }
        Map<String, Object> nv = Variants.add(img, name, saved, "upload");
        Map<String, Object> qd = new LinkedHashMap<>();   // ?description= and ?tags= (2026-12-03)
        if (query.containsKey(Keys.DESCRIPTION)) qd.put(Keys.DESCRIPTION, query.get(Keys.DESCRIPTION));
        if (query.containsKey(Keys.TAGS)) qd.put(Keys.TAGS, query.get(Keys.TAGS));
        if (Variants.detailsError(qd) == null) { Variants.applyDetails(nv, qd, "description", "tags"); Variants.save(img); }
        return Response.ok(Library.imageOut(img));
    }

    @Override public Response replace(String imageId, String variantId, Path upload, String filename) throws IOException {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        Map<String, Object> target = VariantServiceImpl.isDefault(img, variantId) ? img : Variants.byId(img, variantId);
        if (upload == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(filename)))) return Response.err(400, "Choose a picture.");
        String was = Util.str(target, Keys.FILE);
        if (Util.truthy(target, Keys.MODEL) || was.toLowerCase(Locale.ROOT).endsWith(".svg") || FileTypes.ext(Path.of(filename)).equals(".svg"))
            return Response.err(400, "Only a photo or a flat picture can be replaced like this: a drawing or a 3D thing is changed in its own maker.");
        String name = Util.str(target, Keys.NAME), saved;
        try { saved = Images.save(upload, filename, "library", target == img ? name : Util.str(img, Keys.NAME) + " " + name, 2048); }
        catch (IllegalArgumentException x) { return Response.err(400, x.getMessage()); }
        target.put(Keys.FILE, saved);
        target.remove(Keys.FIT); target.remove(Keys.CROPPED); target.remove(Keys.TRANSPARENT);
        Transparency.note(target, Config.ud().resolve(saved));
        Variants.save(img);
        Images.toBin(was, "Earlier picture of “" + name + "”");   // after the new record is saved
        return Response.ok(Library.imageOut(img));
    }
}
