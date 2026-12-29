package pixelstudios.ai.service;

import pixelstudios.ai.CutoutClean;
import pixelstudios.ai.CutoutVersions;
import pixelstudios.ai.api.AiKeys;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.Variants;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Map;

/** {@code POST /images/<id>/cutout/clean}: a cut-out variant's clean-up looked at, saved, or undone (2026-12-29). The
 *  cleaning itself runs outside the lock; what was asked is checked again under it before anything is written. */
final class CutoutCleanups {
    private CutoutCleanups() {}

    static final int PREVIEW = 1000;

    static Response answer(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> parent, v;
        Path original, from;
        synchronized (Store.LOCK) {
            parent = Store.IMAGES.get(id);
            if (parent == null) return Response.err(404, "No such picture.");
            v = variantOf(parent, Util.str(body, Keys.VARIANT));
            if (v == null) return Response.err(404, "No such cut-out among its variants.");
            if (!Util.truthy(v, Keys.CUTOUT_BY) && !Util.truthy(v, Keys.UNCLEANED)) return Response.err(400, "Only a cut-out (a variant without its background) can be cleaned up.");
            if (Util.truthy(body, AiKeys.UNDO)) { CutoutVersions.undo(parent, v); return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(parent), Keys.VARIANT, Util.str(v, Keys.ID))); }
            original = v == parent && !Util.truthy(v, Keys.CUT_FROM) ? null : CutoutVersions.originalOf(parent, v);
            from = CutoutVersions.uncleanedOf(v);
        }
        if (original == null) return Response.err(409, "The original picture is no longer there, so this cut-out can't be compared with it to clean it up.");
        if (!Files.isRegularFile(from)) return Response.err(409, "The cut-out's own file is missing.");
        int strength = Util.str(body, AiKeys.STRENGTH).isEmpty() ? CutoutClean.STRENGTH : (int) Math.max(0, Math.min(100, Math.round(Util.num(body, AiKeys.STRENGTH))));
        boolean preview = Util.truthy(body, Keys.PREVIEW);
        int max = body.get(Keys.MAX) instanceof Number n ? Math.max(0, n.intValue()) : PREVIEW;
        CutoutVersions.Cleaned c;
        try { c = CutoutVersions.run(original, from, strength, preview ? max : 0); }
        catch (IllegalArgumentException e) { return Response.err(422, e.getMessage()); }
        Map<String, Object> said = said(c, "");
        if (preview) {
            said.put(Keys.URL, "data:image/png;base64," + Base64.getEncoder().encodeToString(c.png()));
            return Response.ok(said);
        }
        Path t = CutoutVersions.temp(c.png());
        try {
            synchronized (Store.LOCK) {
                if (Store.IMAGES.get(id) != parent || variantOf(parent, Util.str(body, Keys.VARIANT)) != v) return Response.err(409, "The picture or its cut-out changed meanwhile, so nothing was saved.");
                CutoutVersions.keep(parent, v, t, original, strength, c.result(), false);
                return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(parent), Keys.VARIANT, Util.str(v, Keys.ID), Keys.CLEANED, said));
            }
        } catch (IllegalArgumentException e) {
            return Response.err(400, e.getMessage());
        } finally {
            Util.deleteQuietly(t);
        }
    }

    /** A clean-up finished by hand: the page's PNG, the cut-out's shape, kept into the same variant (marked edited). */
    static Response brushed(String id, Path upload, String vid, String strength) throws IOException {
        if (upload == null || !Files.isRegularFile(upload)) return Response.err(400, "Send the picture as a PNG.");
        java.awt.image.BufferedImage drawn;
        try { drawn = javax.imageio.ImageIO.read(upload.toFile()); } catch (IOException e) { drawn = null; }
        if (drawn == null || !drawn.getColorModel().hasAlpha()) return Response.err(400, "Send the picture as a PNG with its see-through parts.");
        if (Math.max(drawn.getWidth(), drawn.getHeight()) > 4096) return Response.err(400, "The picture is too big (at most 4096 on its longest side).");
        int s = strength.isBlank() ? CutoutClean.STRENGTH : Math.max(0, Math.min(100, (int) Math.round(num(strength))));
        Map<String, Object> parent, v;
        Path was;
        synchronized (Store.LOCK) {
            parent = Store.IMAGES.get(id);
            if (parent == null) return Response.err(404, "No such picture.");
            v = variantOf(parent, vid);
            if (v == null) return Response.err(404, "No such cut-out among its variants.");
            if (!Util.truthy(v, Keys.CUTOUT_BY) && !Util.truthy(v, Keys.UNCLEANED)) return Response.err(400, "Only a cut-out (a variant without its background) can be cleaned up.");
            was = CutoutVersions.uncleanedOf(v);
        }
        java.awt.image.BufferedImage old;
        try { old = javax.imageio.ImageIO.read(was.toFile()); } catch (IOException e) { old = null; }
        if (old != null) {
            double a = (double) old.getWidth() / old.getHeight(), b = (double) drawn.getWidth() / drawn.getHeight();
            if (Math.abs(a - b) > 0.02 * a) return Response.err(400, "That isn't the shape of this cut-out.");
        }
        synchronized (Store.LOCK) {
            if (Store.IMAGES.get(id) != parent || variantOf(parent, vid) != v) return Response.err(409, "The picture or its cut-out changed meanwhile, so nothing was saved.");
            CutoutVersions.keep(parent, v, upload, CutoutVersions.originalOf(parent, v), s, null, true);
            return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(parent), Keys.VARIANT, Util.str(v, Keys.ID)));
        }
    }

    private static double num(String t) {
        try { return Double.parseDouble(t.trim()); } catch (NumberFormatException e) { return CutoutClean.STRENGTH; }
    }

    /** A variant by id (the default's own id is the picture itself), or null. */
    static Map<String, Object> variantOf(Map<String, Object> parent, String vid) {
        if (vid.isEmpty()) return null;
        if (vid.equals(Util.str(parent, Keys.VARIANT_ID))) return parent;
        return Variants.byId(parent, vid);
    }

    /** What the clean-up did, for the page: {opened, specks, edges, skipped?}; why: the reason it couldn't be done. */
    static Map<String, Object> said(CutoutVersions.Cleaned c, String why) {
        if (c == null) return Util.obj(Keys.SKIPPED, why.isEmpty() ? "It wasn't cleaned up." : why);
        CutoutClean.Result r = c.result();
        Map<String, Object> o = Util.obj(AiKeys.OPENED, r.opened(), AiKeys.SPECKS, r.specks(), AiKeys.EDGES, r.edges());
        if (!r.skipped().isEmpty()) o.put(Keys.SKIPPED, r.skipped());
        return o;
    }
}
