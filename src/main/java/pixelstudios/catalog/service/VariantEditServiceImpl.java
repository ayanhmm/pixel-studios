package pixelstudios.catalog.service;

import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.Transparency;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.api.VariantEditService;
import pixelstudios.catalog.validation.VariantEditValidator;
import pixelstudios.config.Config;
import pixelstudios.http.Resp;
import pixelstudios.store.Store;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/** A change to a variant; the default one's is kept on the picture itself. The caller has checked that it exists. */
public final class VariantEditServiceImpl implements VariantEditService {
    @Override public Resp edit(String imageId, String vid, Map<String, Object> body) throws IOException {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        boolean isDefault = VariantServiceImpl.isDefault(img, vid);
        Map<String, Object> v = isDefault ? null : Variants.byId(img, vid);
        String bad = VariantEditValidator.error(img, v, vid, body);
        if (bad != null) return Resp.err(400, bad);
        if (body.containsKey(Keys.SVG)) {   // its drawing changed on the desk
            Resp refused = changeDrawing(img, v, U.str(body, Keys.SVG));
            if (refused != null) return refused;
        }
        Variants.applyDetails(isDefault ? img : v, body, isDefault ? "variant_description" : "description", isDefault ? "variant_tags" : "tags");
        if (isDefault) {
            if (body.containsKey(Keys.NAME)) img.put(Keys.VARIANT_NAME, U.str(body, Keys.NAME).strip());
            if (body.containsKey(Keys.MOVES)) {
                if (body.get(Keys.MOVES) == null) img.remove(Keys.MOVES); else img.put(Keys.MOVES, U.clean(U.map(body.get(Keys.MOVES))));
            }
        } else {
            if (body.containsKey(Keys.NAME)) v.put(Keys.NAME, U.str(body, Keys.NAME).strip());
            if (body.containsKey(Keys.MOVES)) {   // its own movements (null: it plays the image's again)
                Map<String, Object> mv = U.map(body.get(Keys.MOVES));
                if (body.get(Keys.MOVES) == null || (U.map(mv.get(Keys.MOVES)).isEmpty() && U.list(mv.get(Keys.CUSTOM)).isEmpty() && mv.get(Keys.POSE) == null)) v.remove(Keys.MOVES);   // (a pose alone is kept, 2026-12-09)
                else v.put(Keys.MOVES, U.clean(mv));
            }
        }
        Variants.defaultId(img);
        Variants.save(img);
        return Resp.ok(Library.imageOut(img));
    }

    /** v: the variant, or null for the default one. The refusal, or null once the drawing is replaced. */
    private static Resp changeDrawing(Map<String, Object> img, Map<String, Object> v, String svg) throws IOException {
        boolean isDefault = v == null;
        Map<String, Object> target = isDefault ? img : v;
        if (!U.str(target, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg") || !U.str(target, Keys.FILE).startsWith("media/images/library/"))
            return Resp.err(400, "Only an SVG variant can be changed on the drawing desk.");
        if (!isDefault) {   // checked before it replaces the old drawing
            Path tmp = Files.createTempFile(CatalogDao.libraryPictures(), "variant-check-", ".svg");
            try {
                Files.writeString(tmp, svg);
                String rb = Variants.rigError(img, UserData.relative(tmp));
                if (rb != null) return Resp.err(400, rb);
            } finally { U.deleteQuietly(tmp); }
        }
        try { Images.replaceSvg(target, svg); }
        catch (IllegalArgumentException x) { return Resp.err(400, x.getMessage()); }
        Images.noteRig(target, Config.ud().resolve(U.str(target, Keys.FILE)));
        if (isDefault) LibraryRigs.syncRig(img);
        Transparency.note(target, Config.ud().resolve(U.str(target, Keys.FILE)));
        return null;
    }
}
