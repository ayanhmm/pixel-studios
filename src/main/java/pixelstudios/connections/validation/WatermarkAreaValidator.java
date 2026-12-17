package pixelstudios.connections.validation;

import pixelstudios.connections.api.WatermarkArea;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Whether watermark areas can be kept. */
public final class WatermarkAreaValidator {
    private WatermarkAreaValidator() {}

    /** Checks areas [{label?, x, y, w, h}] (% of the picture) and adds the cleaned ones to out; the problem, or null. */
    public static String clean(List<Object> in, List<Object> out) {
        for (Object o : in) {
            Map<String, Object> a = Util.map(o);
            for (String k : List.of("x", "y", "w", "h"))
                if (!(a.get(k) instanceof Number) || Util.num(a, k) < 0 || Util.num(a, k) > 100) return "Watermark areas need x, y, w and h from 0 to 100 (%).";
            WatermarkArea area = WatermarkArea.of(a);
            if (area.x() + area.w() > 100.01 || area.y() + area.h() > 100.01 || area.w() < 1 || area.h() < 1)
                return "A watermark area must lie inside the picture.";
            if (area.label().length() > 30) return "Area names are at most 30 characters.";
            out.add(area.saved());
        }
        return out.size() > 6 ? "At most 6 areas per site." : null;
    }
}
