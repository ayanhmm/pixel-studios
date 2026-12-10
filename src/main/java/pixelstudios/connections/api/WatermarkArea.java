package pixelstudios.connections.api;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.Map;

/** Where a site puts a watermark: a box in % of the picture, with a name. */
public record WatermarkArea(String label, double x, double y, double w, double h) {
    public static WatermarkArea of(Map<String, Object> a) {
        return new WatermarkArea(U.str(a, Keys.LABEL).strip(), U.num(a, Keys.X), U.num(a, Keys.Y), U.num(a, Keys.W), U.num(a, Keys.H));
    }

    /** The form it is saved in. */
    public Map<String, Object> saved() {
        return U.obj(Keys.LABEL, label.isEmpty() ? "watermark" : label, Keys.X, U.round2(x), Keys.Y, U.round2(y), Keys.W, U.round2(w), Keys.H, U.round2(h));
    }
}
