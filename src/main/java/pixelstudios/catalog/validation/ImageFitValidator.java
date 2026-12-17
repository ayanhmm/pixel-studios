package pixelstudios.catalog.validation;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;

/** Whether a picture's fit (where the drawing really is in it) can be kept. */
public final class ImageFitValidator {
    private ImageFitValidator() {}

    /** Why the fit sent can't be kept, or null (null itself takes the fit away). */
    public static String error(Object fit) {
        Map<String, Object> f = Util.map(fit);
        double x = Util.num(f, Keys.X), y = Util.num(f, Keys.Y), w = Util.num(f, Keys.W), h = Util.num(f, Keys.H), ar = Util.num(f, Keys.AR);
        if (fit == null) return null;
        if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > 1.0001 || y + h > 1.0001 || ar <= 0 || ar > 20) return "fit is {x, y, w, h} (parts of 1) and ar (width / height)";
        return null;
    }
}
