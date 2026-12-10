package pixelstudios.addons.watermarks.validation;

import pixelstudios.addons.watermarks.api.WatermarkKeys;
import pixelstudios.addons.watermarks.api.WatermarkLooks;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Brand;
import pixelstudios.util.Fonts;
import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** Whether a new or changed watermark, or a folder's name, can be saved. Each answer is why not, or null. */
public final class WatermarkValidator {
    private WatermarkValidator() {}

    /** body: what was sent; saved: the watermark being changed, or null for a new one. */
    public static String error(Map<String, Object> body, Map<String, Object> saved) {
        String name = U.str(body, Keys.NAME).strip();
        if (saved == null && name.isEmpty()) return "A watermark needs a name.";
        if (name.length() > 40) return "Names are at most 40 characters.";
        String kind = kind(body, saved);
        if (!List.of("picture", "text").contains(kind)) return "kind must be 'picture' or 'text'.";
        if (body.containsKey(Keys.TEXT) && U.str(body, Keys.TEXT).strip().length() > 60) return "Text watermarks are at most 60 characters.";
        if (body.containsKey(Keys.COLOR) && !U.str(body, Keys.COLOR).matches("#[0-9a-fA-F]{6}")) return "color must look like #ffffff";
        if (body.containsKey(WatermarkKeys.FONT) && Fonts.ALL.stream().noneMatch(f -> f[0].equals(U.str(body, WatermarkKeys.FONT))))
            return "Unknown font '" + U.str(body, WatermarkKeys.FONT) + "'.";
        if (body.containsKey(Keys.STYLE) && !WatermarkLooks.STYLES.contains(U.str(body, Keys.STYLE))) return "style must be one of " + WatermarkLooks.STYLES + ".";
        if (body.containsKey(Keys.FOLDER) && U.str(body, Keys.FOLDER).strip().length() > 40) return "Folder names are at most 40 characters.";
        String bad = placeError(body);
        if (bad != null) return bad;
        String text = body.containsKey(Keys.TEXT) ? U.str(body, Keys.TEXT).strip() : saved == null ? "" : U.str(saved, Keys.TEXT);
        if (kind.equals("text") && text.isEmpty()) return "Write the watermark's text.";
        return null;
    }

    /** The kind it will be: the one sent, else the one it has, else a picture. */
    public static String kind(Map<String, Object> body, Map<String, Object> saved) {
        return body.containsKey(Keys.KIND) ? U.str(body, Keys.KIND) : saved == null ? "picture" : U.str(saved, Keys.KIND);
    }

    /** Its general place, and the ones per video shape. */
    private static String placeError(Map<String, Object> body) {
        if (body.containsKey(Keys.PLACE)) {
            if (!(body.get(Keys.PLACE) instanceof Map)) return "place must be {x, y, size, opacity}.";
            String bad = Brand.placeError(U.map(body.get(Keys.PLACE)));
            if (bad != null) return "Place: " + bad;
        }
        if (body.containsKey(Keys.PLACES)) {
            if (body.get(Keys.PLACES) != null && !(body.get(Keys.PLACES) instanceof Map)) return "places must be {shape: {x, y, size, opacity}}.";
            for (Map.Entry<String, Object> e : U.map(body.get(Keys.PLACES)).entrySet()) {
                if (!WatermarkLooks.SHAPES.containsKey(e.getKey())) return "Unknown shape '" + e.getKey() + "' (use " + WatermarkLooks.SHAPES.keySet() + ").";
                if (!(e.getValue() instanceof Map)) return "Each place must be {x, y, size, opacity}.";
                String bad = Brand.placeError(U.map(e.getValue()));
                if (bad != null) return "Place for " + e.getKey() + ": " + bad;
            }
        }
        return null;
    }

    /** A folder's name (already stripped). */
    public static String folderNameError(String name) {
        if (name.isEmpty()) return "A folder needs a name.";
        if (name.length() > 40) return "Folder names are at most 40 characters.";
        return null;
    }
}
