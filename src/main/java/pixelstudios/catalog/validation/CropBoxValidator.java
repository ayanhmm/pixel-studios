package pixelstudios.catalog.validation;

import pixelstudios.util.Keys;
import pixelstudios.catalog.api.CropBox;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Whether a picture can be cropped to the box sent. */
public final class CropBoxValidator {
    private CropBoxValidator() {}

    /** picture: the Catalog's entry; the problem, or null. */
    public static String error(Map<String, Object> e, Map<String, Object> body) {
        CropBox box = CropBox.of(body);
        double x = box.x(), y = box.y(), w = box.w(), h = box.h();
        if (!(body.get(Keys.W) instanceof Number) || !(body.get(Keys.H) instanceof Number) || x < 0 || y < 0 || w < 0.02 || h < 0.02 || x + w > 1.0001 || y + h > 1.0001) return "the box is {x, y, w, h} in parts of the picture";
        String file = Util.str(e, Keys.FILE).toLowerCase(Locale.ROOT);
        if (!file.startsWith("media/images/library/")) return "only pictures in Catalog → Images are cropped";
        if (!Util.str(e, Keys.LOTTIE).isEmpty() || !(file.endsWith(".svg") || file.endsWith(".png"))) return "only SVG and PNG pictures are cropped";
        if (!Util.list(e.get(Keys.RIG)).isEmpty()) return "rigged pictures aren't cropped (their parts turn about fixed points): they're measured instead";
        for (Object t : Util.list(e.get(Keys.TAGS))) if (List.of("place", "background").contains(String.valueOf(t))) return "places and backgrounds aren't cropped";
        for (Object t : Util.list(e.get(Keys.TAGS))) if (String.valueOf(t).equals("component")) return "components aren't cropped (they're drawn where they sit on a character: clothes, a hat, a beard)";
        if (Boolean.FALSE.equals(e.get(Keys.TRANSPARENT))) return "it has a background, so it isn't cropped";
        return null;
    }
}
