package pixelstudios.addons.filmeditor.validation;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import java.util.List;
import java.util.Map;

/** Checks a piece's place on the frame, its crop and its shape (see export.FilmPlacement). */
public final class FilmPlaceCheck {
    private FilmPlaceCheck() {}

    private static final List<String> SHAPES = List.of("rect", "rounded", "circle", "heart", "star", "diamond");

    /** What's wrong with a piece's place, crop and shape, or null. */
    public static String placeError(Map<String, Object> it, String kind) {
        boolean any = it.get(Keys.BOX) != null || it.get(Keys.CROP) != null || it.get(Keys.SHAPE) != null || it.get(FilmEditorKeys.ROUND) != null;
        if (any && !"video".equals(kind)) return "only a piece on a video track has a place, crop or shape";
        if (it.get(Keys.BOX) != null) {
            Map<String, Object> b = U.map(it.get(Keys.BOX));
            if (!(it.get(Keys.BOX) instanceof Map) || !FilmDocCheck.inRange(b.get(Keys.X), -1, 1.98) || !FilmDocCheck.inRange(b.get(Keys.Y), -1, 1.98) || !FilmDocCheck.inRange(b.get(Keys.W), 0.02, 3) || !FilmDocCheck.inRange(b.get(Keys.H), 0.02, 3))
                return "its place (box) is {x, y: -1 to 2, w, h: 0.02 to 3}, fractions of the frame";
        }
        if (it.get(Keys.CROP) != null) {
            Map<String, Object> c = U.map(it.get(Keys.CROP));
            if (!(it.get(Keys.CROP) instanceof Map)) return "its crop is {l, t, r, b}";
            for (String k : List.of("l", "t", "r", "b")) if (c.get(k) != null && !FilmDocCheck.inRange(c.get(k), 0, 0.9)) return "each edge of its crop is 0 to 0.9";
            if (U.num(c, FilmEditorKeys.L) + U.num(c, FilmEditorKeys.R) > 0.95 || U.num(c, FilmEditorKeys.T) + U.num(c, Keys.B) > 0.95) return "its crop leaves at least 5% of it";
        }
        if (it.get(Keys.SHAPE) != null && !SHAPES.contains(U.str(it, Keys.SHAPE))) return "its shape is " + String.join(", ", SHAPES);
        if (it.get(FilmEditorKeys.ROUND) != null && !FilmDocCheck.inRange(it.get(FilmEditorKeys.ROUND), 0, 0.5)) return "its corners (round) are 0 to 0.5";
        return null;
    }
}
