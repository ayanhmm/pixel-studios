package pixelstudios.connections.api;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;

/** Where a site puts a watermark: a box in % of the picture, with a name. */
public record WatermarkArea(String label, double x, double y, double w, double h) {
    public static WatermarkArea of(Map<String, Object> a) {
        return new WatermarkArea(Util.str(a, Keys.LABEL).strip(), Util.num(a, Keys.X), Util.num(a, Keys.Y), Util.num(a, Keys.W), Util.num(a, Keys.H));
    }

    /** The form it is saved in. */
    public Map<String, Object> saved() {
        return Util.obj(Keys.LABEL, label.isEmpty() ? "watermark" : label, Keys.X, Util.round2(x), Keys.Y, Util.round2(y), Keys.W, Util.round2(w), Keys.H, Util.round2(h));
    }
}
