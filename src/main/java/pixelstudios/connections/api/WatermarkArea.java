package pixelstudios.connections.api;

import pixelstudios.util.U;
import java.util.Map;

/** Where a site puts a watermark: a box in % of the picture, with a name. */
public record WatermarkArea(String label, double x, double y, double w, double h) {
    public static WatermarkArea of(Map<String, Object> a) {
        return new WatermarkArea(U.str(a, "label").strip(), U.num(a, "x"), U.num(a, "y"), U.num(a, "w"), U.num(a, "h"));
    }

    /** The form it is saved in. */
    public Map<String, Object> saved() {
        return U.obj("label", label.isEmpty() ? "watermark" : label, "x", U.round2(x), "y", U.round2(y), "w", U.round2(w), "h", U.round2(h));
    }
}
