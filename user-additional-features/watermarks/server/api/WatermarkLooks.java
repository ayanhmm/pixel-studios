package pixelstudios.addons.watermarks.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What a watermark can look like and be placed on. */
public final class WatermarkLooks {
    private WatermarkLooks() {}

    /** A text watermark's styles. */
    public static final List<String> STYLES = List.of("shadow", "outline", "box", "plain");
    /** Video shapes a watermark can have its own place for, with their width / height. */
    public static final Map<String, Double> SHAPES = Collections.unmodifiableMap(new LinkedHashMap<>(Map.of(
            "vertical", 9 / 16.0, "pin", 2 / 3.0, "portrait", 4 / 5.0, "square", 1.0, "classic", 4 / 3.0, "landscape", 16 / 9.0)));
}
