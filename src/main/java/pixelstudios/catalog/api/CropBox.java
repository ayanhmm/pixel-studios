package pixelstudios.catalog.api;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;

/** The part of a picture to keep, in parts of the picture (0 to 1). */
public record CropBox(double x, double y, double w, double h) {
    public static CropBox of(Map<String, Object> body) {
        return new CropBox(Util.num(body, Keys.X), Util.num(body, Keys.Y), Util.num(body, Keys.W), Util.num(body, Keys.H));
    }
}
