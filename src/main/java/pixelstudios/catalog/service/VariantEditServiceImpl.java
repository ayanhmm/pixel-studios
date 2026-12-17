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
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/** A change to a variant; the default one's is kept on the picture itself. The caller has checked that it exists. */
public final class VariantEditServiceImpl implements VariantEditService {
    @Override public Response edit(String imageId, String vid, Map<String, Object> body) throws IOException {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        boolean isDefault = VariantServiceImpl.isDefault(img, vid);
        Map<String, Object> v = isDefault ? null : Variants.byId(img, vid);
        String bad = VariantEditValidator.error(img, v, vid, body);
        if (bad != null) return Response.err(400, bad);
        if (body.containsKey(Keys.SVG)) {   // its drawing changed on the desk
            Response refused = changeDrawing(img, v, Util.str(body, Keys.SVG));
            if (refused != null) return refused;
        }
        Variants.applyDetails(isDefault ? img : v, body, isDefault ? "variant_description" : "description", isDefault ? "variant_tags" : "tags");
        if (isDefault) {
            if (body.containsKey(Keys.NAME)) img.put(Keys.VARIANT_NAME, Util.str(body, Keys.NAME).strip());
            if (body.containsKey(Keys.MOVES)) {
                if (body.get(Keys.MOVES) == null) img.remove(Keys.MOVES); else img.put(Keys.MOVES, Util.clean(Util.map(body.get(Keys.MOVES))));
            }
        } else {
            if (body.containsKey(Keys.NAME)) v.put(Keys.NAME, Util.str(body, Keys.NAME).strip());
            if (body.containsKey(Keys.MOVES)) {   // its own movements (null: it plays the image's again)
                Map<String, Object> mv = Util.map(body.get(Keys.MOVES));
                if (body.get(Keys.MOVES) == null || (Util.map(mv.get(Keys.MOVES)).isEmpty() && Util.list(mv.get(Keys.CUSTOM)).isEmpty() && mv.get(Keys.POSE) == null)) v.remove(Keys.MOVES);   // (a pose alone is kept, 2026-12-09)
                else v.put(Keys.MOVES, Util.clean(mv));
            }
        }
        Variants.defaultId(img);
        Variants.save(img);
        return Response.ok(Library.imageOut(img));
    }

    /** v: the variant, or null for the default one. The refusal, or null once the drawing is replaced. */
    private static Response changeDrawing(Map<String, Object> img, Map<String, Object> v, String svg) throws IOException {
        boolean isDefault = v == null;
        Map<String, Object> target = isDefault ? img : v;
        if (!Util.str(target, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg") || !Util.str(target, Keys.FILE).startsWith("media/images/library/"))
            return Response.err(400, "Only an SVG variant can be changed on the drawing desk.");
        if (!isDefault) {   // checked before it replaces the old drawing
            Path tmp = Files.createTempFile(CatalogDao.libraryPictures(), "variant-check-", ".svg");
            try {
                Files.writeString(tmp, svg);
                String rb = Variants.rigError(img, UserData.relative(tmp));
                if (rb != null) return Response.err(400, rb);
            } finally { Util.deleteQuietly(tmp); }
        }
        try { Images.replaceSvg(target, svg); }
        catch (IllegalArgumentException x) { return Response.err(400, x.getMessage()); }
        Images.noteRig(target, Config.ud().resolve(Util.str(target, Keys.FILE)));
        if (isDefault) LibraryRigs.syncRig(img);
        Transparency.note(target, Config.ud().resolve(Util.str(target, Keys.FILE)));
        return null;
    }
}
