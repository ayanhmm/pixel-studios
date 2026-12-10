package pixelstudios.catalog.service;

import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.api.ImageDetailsService;
import pixelstudios.catalog.validation.ImageFitValidator;
import pixelstudios.config.Config;
import pixelstudios.http.Resp;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Changes to what is kept about a picture, made one part at a time and saved once all of them pass. */
public final class ImageDetailsServiceImpl implements ImageDetailsService {
    @Override public Resp edit(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> e = Store.IMAGES.get(id);
        if (e == null) return Resp.err(404, "No such picture.");
        String bad0 = MediaDetails.editError(body);
        if (bad0 != null) return Resp.err(400, bad0);
        MediaDetails.applyEdit(e, body, false);   // its tags below (marking it rigged reads its drawing)
        if (body.containsKey("fit")) {   // where the drawing really is in the picture (measured by the page), so scenes ignore its empty margins
            String bad = ImageFitValidator.error(body.get("fit"));
            if (body.get("fit") == null) e.remove("fit");
            else if (bad != null) return Resp.err(400, bad);
            else e.put("fit", fitOf(U.map(body.get("fit"))));
        }
        if (body.containsKey("tags")) {
            String bad = applyTags(e, body.get("tags"));
            if (bad != null) return Resp.err(400, bad);
        }
        if (body.containsKey("moves")) {   // a rigged picture's Movements (✎ Edit → Movements)
            String bad = LibraryRigs.movesError(body.get("moves"), Movements.pictureType(e));
            if (bad != null) return Resp.err(400, bad);
            if (body.get("moves") == null || (U.map(U.map(body.get("moves")).get("moves")).isEmpty() && U.list(U.map(body.get("moves")).get("custom")).isEmpty() && U.map(body.get("moves")).get("pose") == null)) e.remove("moves");   // (a pose alone is kept, 2026-12-09)
            else e.put("moves", U.clean(U.map(body.get("moves"))));
        }
        MediaStore.saveImageAndIndex(e);
        return Resp.ok(Library.imageOut(e));
    }

    /** The fit as it's saved, from one that passed ImageFitValidator. */
    private static Map<String, Object> fitOf(Map<String, Object> f) {
        double x = U.num(f, "x"), y = U.num(f, "y"), w = U.num(f, "w"), h = U.num(f, "h"), ar = U.num(f, "ar");
        Map<String, Object> fit = U.obj("x", Library.r4(x), "y", Library.r4(y), "w", Library.r4(w), "h", Library.r4(h), "ar", Library.r4(ar), "v", (long) U.num(f, "v"));
        // an animation's: how much of its loop is blank, its fullest moment, its steady part [from, to] (parts
        // of its loop). Kept since 2026-12-01; before, they were dropped, so a blank loop was never flagged.
        for (String k : List.of("blank", "best")) if (f.get(k) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 1) fit.put(k, Library.r4(n.doubleValue()));
        // a rigged picture's reach (2026-12-01): the box round everything it covers while its parts
        // move (a sword swung up), in parts of the picture; it may go past the picture's own box
        Map<String, Object> rc = U.map(f.get("reach"));
        if (!rc.isEmpty()) {
            double rx = U.num(rc, "x"), ry = U.num(rc, "y"), rw = U.num(rc, "w"), rh = U.num(rc, "h");
            if (rw > 0 && rh > 0 && rw <= 6 && rh <= 6 && rx >= -3 && ry >= -3 && rx + rw <= 4 && ry + rh <= 4)
                fit.put("reach", U.obj("x", Library.r4(rx), "y", Library.r4(ry), "w", Library.r4(rw), "h", Library.r4(rh)));
        }
        List<Object> seg = U.list(f.get("seg"));
        if (seg.size() == 2 && seg.get(0) instanceof Number a && seg.get(1) instanceof Number b && a.doubleValue() >= 0 && b.doubleValue() <= 1 && a.doubleValue() < b.doubleValue())
            fit.put("seg", new ArrayList<Object>(List.of(Library.r4(a.doubleValue()), Library.r4(b.doubleValue()))));
        return fit;
    }

    /** Puts the tags sent on the picture; why they can't be, or null. */
    private static String applyTags(Map<String, Object> e, Object sent) {
        List<Object> tags = MediaDetails.tags(sent);   // checked by editError
        if (tags.contains("rigged") && !U.list(e.get("tags")).contains("rigged")) {   // marked rigged by hand: its drawing is read again for named parts
            List<String> rig = List.of();
            if (U.str(e, "file").toLowerCase(Locale.ROOT).endsWith(".svg") && U.str(e, "lottie").isEmpty())
                try { rig = Images.rigParts(Files.readString(Config.UD.resolve(U.str(e, "file")))); } catch (IOException | RuntimeException x) { rig = List.of(); }
            if (rig.isEmpty()) return "“" + U.str(e, "name") + "” can't be marked rigged: its drawing has no named parts (ps-head, ps-arm-l, ps-tail…), so nothing in it can move. Rig it first (✎ Edit → or Make an SVG → Paste SVG code → 🦴 Make it move), then add the tag.";
            e.put("rig", new ArrayList<Object>(rig));
        }
        e.put("tags", tags);
        return null;
    }
}
