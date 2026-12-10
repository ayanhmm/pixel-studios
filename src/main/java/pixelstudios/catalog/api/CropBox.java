package pixelstudios.catalog.api;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.Map;

/** The part of a picture to keep, in parts of the picture (0 to 1). */
public record CropBox(double x, double y, double w, double h) {
    public static CropBox of(Map<String, Object> body) {
        return new CropBox(U.num(body, Keys.X), U.num(body, Keys.Y), U.num(body, Keys.W), U.num(body, Keys.H));
    }
}
