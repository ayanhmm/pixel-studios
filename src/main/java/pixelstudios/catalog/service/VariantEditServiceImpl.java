package pixelstudios.catalog.service;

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
        if (body.containsKey("svg")) {   // its drawing changed on the desk
            Resp refused = changeDrawing(img, v, U.str(body, "svg"));
            if (refused != null) return refused;
        }
        Variants.applyDetails(isDefault ? img : v, body, isDefault ? "variant_description" : "description", isDefault ? "variant_tags" : "tags");
        if (isDefault) {
            if (body.containsKey("name")) img.put("variant_name", U.str(body, "name").strip());
            if (body.containsKey("moves")) {
                if (body.get("moves") == null) img.remove("moves"); else img.put("moves", U.clean(U.map(body.get("moves"))));
            }
        } else {
            if (body.containsKey("name")) v.put("name", U.str(body, "name").strip());
            if (body.containsKey("moves")) {   // its own movements (null: it plays the image's again)
                Map<String, Object> mv = U.map(body.get("moves"));
                if (body.get("moves") == null || (U.map(mv.get("moves")).isEmpty() && U.list(mv.get("custom")).isEmpty() && mv.get("pose") == null)) v.remove("moves");   // (a pose alone is kept, 2026-12-09)
                else v.put("moves", U.clean(mv));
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
        if (!U.str(target, "file").toLowerCase(Locale.ROOT).endsWith(".svg") || !U.str(target, "file").startsWith("media/images/library/"))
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
        Images.noteRig(target, Config.UD.resolve(U.str(target, "file")));
        if (isDefault) LibraryRigs.syncRig(img);
        Transparency.note(target, Config.UD.resolve(U.str(target, "file")));
        return null;
    }
}
