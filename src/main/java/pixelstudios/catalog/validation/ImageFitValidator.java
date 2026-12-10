package pixelstudios.catalog.validation;

import pixelstudios.util.U;
import java.util.Map;

/** Whether a picture's fit (where the drawing really is in it) can be kept. */
public final class ImageFitValidator {
    private ImageFitValidator() {}

    /** Why the fit sent can't be kept, or null (null itself takes the fit away). */
    public static String error(Object fit) {
        Map<String, Object> f = U.map(fit);
        double x = U.num(f, "x"), y = U.num(f, "y"), w = U.num(f, "w"), h = U.num(f, "h"), ar = U.num(f, "ar");
        if (fit == null) return null;
        if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > 1.0001 || y + h > 1.0001 || ar <= 0 || ar > 20) return "fit is {x, y, w, h} (parts of 1) and ar (width / height)";
        return null;
    }
}
