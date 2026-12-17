package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.api.ImageDetailsService;
import pixelstudios.catalog.validation.ImageFitValidator;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Changes to what is kept about a picture, made one part at a time and saved once all of them pass. */
public final class ImageDetailsServiceImpl implements ImageDetailsService {
    @Override public Response edit(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> e = Store.IMAGES.get(id);
        if (e == null) return Response.err(404, "No such picture.");
        String bad0 = MediaDetails.editError(body);
        if (bad0 != null) return Response.err(400, bad0);
        MediaDetails.applyEdit(e, body, false);   // its tags below (marking it rigged reads its drawing)
        if (body.containsKey(Keys.FIT)) {   // where the drawing really is in the picture (measured by the page), so scenes ignore its empty margins
            String bad = ImageFitValidator.error(body.get(Keys.FIT));
            if (body.get(Keys.FIT) == null) e.remove(Keys.FIT);
            else if (bad != null) return Response.err(400, bad);
            else e.put(Keys.FIT, fitOf(Util.map(body.get(Keys.FIT))));
        }
        if (body.containsKey(Keys.TAGS)) {
            String bad = applyTags(e, body.get(Keys.TAGS));
            if (bad != null) return Response.err(400, bad);
        }
        if (body.containsKey(Keys.MOVES)) {   // a rigged picture's Movements (✎ Edit → Movements)
            String bad = LibraryRigs.movesError(body.get(Keys.MOVES), Movements.pictureType(e));
            if (bad != null) return Response.err(400, bad);
            if (body.get(Keys.MOVES) == null || (Util.map(Util.map(body.get(Keys.MOVES)).get(Keys.MOVES)).isEmpty() && Util.list(Util.map(body.get(Keys.MOVES)).get(Keys.CUSTOM)).isEmpty() && Util.map(body.get(Keys.MOVES)).get(Keys.POSE) == null)) e.remove(Keys.MOVES);   // (a pose alone is kept, 2026-12-09)
            else e.put(Keys.MOVES, Util.clean(Util.map(body.get(Keys.MOVES))));
        }
        MediaStore.saveImageAndIndex(e);
        return Response.ok(Library.imageOut(e));
    }

    /** The fit as it's saved, from one that passed ImageFitValidator. */
    private static Map<String, Object> fitOf(Map<String, Object> f) {
        double x = Util.num(f, Keys.X), y = Util.num(f, Keys.Y), w = Util.num(f, Keys.W), h = Util.num(f, Keys.H), ar = Util.num(f, Keys.AR);
        Map<String, Object> fit = Util.obj(Keys.X, Library.r4(x), Keys.Y, Library.r4(y), Keys.W, Library.r4(w), Keys.H, Library.r4(h), Keys.AR, Library.r4(ar), Keys.V, (long) Util.num(f, Keys.V));
        // an animation's: how much of its loop is blank, its fullest moment, its steady part [from, to] (parts
        // of its loop). Kept since 2026-12-01; before, they were dropped, so a blank loop was never flagged.
        for (String k : List.of("blank", "best")) if (f.get(k) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 1) fit.put(k, Library.r4(n.doubleValue()));
        // a rigged picture's reach (2026-12-01): the box round everything it covers while its parts
        // move (a sword swung up), in parts of the picture; it may go past the picture's own box
        Map<String, Object> rc = Util.map(f.get(CatalogKeys.REACH));
        if (!rc.isEmpty()) {
            double rx = Util.num(rc, Keys.X), ry = Util.num(rc, Keys.Y), rw = Util.num(rc, Keys.W), rh = Util.num(rc, Keys.H);
            if (rw > 0 && rh > 0 && rw <= 6 && rh <= 6 && rx >= -3 && ry >= -3 && rx + rw <= 4 && ry + rh <= 4)
                fit.put(CatalogKeys.REACH, Util.obj(Keys.X, Library.r4(rx), Keys.Y, Library.r4(ry), Keys.W, Library.r4(rw), Keys.H, Library.r4(rh)));
        }
        List<Object> seg = Util.list(f.get(CatalogKeys.SEG));
        if (seg.size() == 2 && seg.get(0) instanceof Number a && seg.get(1) instanceof Number b && a.doubleValue() >= 0 && b.doubleValue() <= 1 && a.doubleValue() < b.doubleValue())
            fit.put(CatalogKeys.SEG, new ArrayList<Object>(List.of(Library.r4(a.doubleValue()), Library.r4(b.doubleValue()))));
        return fit;
    }

    /** Puts the tags sent on the picture; why they can't be, or null. */
    private static String applyTags(Map<String, Object> e, Object sent) {
        List<Object> tags = MediaDetails.tags(sent);   // checked by editError
        if (tags.contains("rigged") && !Util.list(e.get(Keys.TAGS)).contains("rigged")) {   // marked rigged by hand: its drawing is read again for named parts
            List<String> rig = List.of();
            if (Util.str(e, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg") && Util.str(e, Keys.LOTTIE).isEmpty())
                try { rig = Images.rigParts(Files.readString(Config.ud().resolve(Util.str(e, Keys.FILE)))); } catch (IOException | RuntimeException x) { rig = List.of(); }
            if (rig.isEmpty()) return "“" + Util.str(e, Keys.NAME) + "” can't be marked rigged: its drawing has no named parts (ps-head, ps-arm-l, ps-tail…), so nothing in it can move. Rig it first (✎ Edit → or Make an SVG → Paste SVG code → 🦴 Make it move), then add the tag.";
            e.put(Keys.RIG, new ArrayList<Object>(rig));
        }
        e.put(Keys.TAGS, tags);
        return null;
    }
}
