package pixelstudios.addons.covermaker.validation;

import pixelstudios.addons.covermaker.api.CoverMakerKeys;
import pixelstudios.catalog.Poses;
import pixelstudios.util.Keys;
import pixelstudios.util.Ranges;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/**
 * Whether a cover's layout and size can be kept. Each check says why not, or null.
 *
 * <pre>
 *   layout: {bg: "frame" | "place", dim: 0–80 (% darker), title: {x, y, w (% of the cover; x, y its middle), size (% of the
 *            cover's shorter side), color "#rrggbb", outline "#rrggbb" | "", band "#rrggbb" | "" (a strip behind it), caps: bool, align:
 *            left|center|right}, chars: [{x, y (% : its feet), h (% of the cover's shorter side), flip?: bool, rot?: -180–180 (degrees, clockwise, about its middle), pose?: a Poses id}] (0–3),
 *            bgbox?: {x, y, w, h} (% of the cover: where the background is drawn, cut to fit; default the whole cover),
 *            fit?: "whole" | "fill" (a narrower picture, e.g. a vertical scene: whole with its sides blurred, or filling)}
 *   a template's size?: {w, h} (px, 200–4096; default 1280×720, the YouTube thumbnail). Everything else is in % of it.
 * </pre>
 */
public final class LayoutValidator {
    private LayoutValidator() {}

    private static final String COLOR = "#[0-9a-fA-F]{6}";
    static final String ID = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}";

    public static String layoutError(Object v) { return layoutError(v, false); }
    static String layoutError(Object v, boolean videoSlots) {
        if (!(v instanceof Map)) return "layout is {bg, dim, title, chars, bgbox?, fit?}";
        Map<String, Object> l = Util.map(v);
        for (String k : l.keySet()) if (!List.of("bg", "dim", "title", "chars", "bgbox", "fit").contains(k)) return "layout has bg, dim, title, chars, bgbox and fit";
        if (!List.of("frame", "place").contains(Util.str(l, Keys.BG))) return "bg is frame (a frame of the video) or place (a scene's place)";
        if (!Ranges.inRange(l.get(Keys.DIM), 0, 80)) return "dim is 0 to 80 (% darker)";
        if (!(l.get(Keys.TITLE) instanceof Map)) return "title is {x, y, w, size, color, outline, band, caps, align}";
        Map<String, Object> t = Util.map(l.get(Keys.TITLE));
        for (String k : t.keySet()) if (!List.of("x", "y", "w", "size", "color", "outline", "band", "caps", "align").contains(k)) return "title has x, y, w, size, color, outline, band, caps and align";
        for (String k : List.of("x", "y")) if (!(t.get(k) instanceof Number) || !Ranges.inRange(t.get(k), 0, 100)) return "the title's " + k + " is 0 to 100 (% of the cover)";
        if (!(t.get(Keys.W) instanceof Number) || !Ranges.inRange(t.get(Keys.W), 10, 100)) return "the title's w is 10 to 100 (% of the cover's width)";
        if (!(t.get(Keys.SIZE) instanceof Number) || !Ranges.inRange(t.get(Keys.SIZE), 3, 30)) return "the title's size is 3 to 30 (% of the cover's shorter side)";
        if (!Util.str(t, Keys.COLOR).matches(COLOR)) return "the title's color is #rrggbb";
        for (String k : List.of("outline", "band")) if (t.get(k) != null && !Util.str(t, k).isEmpty() && !Util.str(t, k).matches(COLOR)) return "the title's " + k + " is #rrggbb or \"\" (none)";
        if (t.get(Keys.CAPS) != null && !(t.get(Keys.CAPS) instanceof Boolean)) return "the title's caps is true or false";
        if (t.get(CoverMakerKeys.ALIGN) != null && !List.of("left", "center", "right").contains(Util.str(t, CoverMakerKeys.ALIGN))) return "the title's align is left, center or right";
        if (l.get(Keys.FIT) != null && !List.of("whole", "fill").contains(Util.str(l, Keys.FIT))) return "fit is whole (a narrower picture whole, its sides blurred) or fill (cut to fit)";
        if (l.get(CoverMakerKeys.BGBOX) != null) {
            if (!(l.get(CoverMakerKeys.BGBOX) instanceof Map)) return "bgbox is {x, y, w, h} (% of the cover)";
            Map<String, Object> b = Util.map(l.get(CoverMakerKeys.BGBOX));
            for (String k : b.keySet()) if (!List.of("x", "y", "w", "h").contains(k)) return "bgbox has x, y, w and h";
            for (String k : List.of("x", "y")) if (!(b.get(k) instanceof Number) || !Ranges.inRange(b.get(k), -100, 100)) return "the background's " + k + " is -100 to 100 (% of the cover: its top left corner)";
            for (String k : List.of("w", "h")) if (!(b.get(k) instanceof Number) || !Ranges.inRange(b.get(k), 10, 300)) return "the background's " + k + " is 10 to 300 (% of the cover)";
        }
        if (!(l.get(CoverMakerKeys.CHARS) instanceof List) || Util.list(l.get(CoverMakerKeys.CHARS)).size() > 3) return "chars is a list of 0 to 3 {x, y, h, flip?, rot?, pose?}";
        for (Object o : Util.list(l.get(CoverMakerKeys.CHARS))) {
            if (!(o instanceof Map)) return "each of chars is {x, y, h, flip?, rot?, pose?}";
            Map<String, Object> c = Util.map(o);
            for (String k : c.keySet()) if (!(videoSlots ? List.of("x", "y", "h", "flip", "rot", "turn", "tilt", "pose", "pic", "variant") : List.of("x", "y", "h", "flip", "rot", "turn", "tilt", "pose")).contains(k))
                return videoSlots ? "a character has x, y, h, flip, rot, turn, tilt, pose, pic and variant" : "a character has x, y, h, flip, rot, turn, tilt and pose (a template keeps no picture or variant: characters differ per video)";
            if (c.get(Keys.POSE) != null) { if (!(c.get(Keys.POSE) instanceof String) || Util.str(c, Keys.POSE).isEmpty()) return "a character's pose is a pose's id (Catalog → Templates → Poses)"; String badP = Poses.pickError(c.get(Keys.POSE), null); if (badP != null) return "a character's pose: " + badP; }
            for (String k : List.of("pic", "variant")) if (c.get(k) != null && !(c.get(k) instanceof String s0 && s0.matches(ID))) return "a character's " + k + " is an id (" + (k.equals("pic") ? "one of the video's pictures" : "one of that picture's variants, or default") + ")";
            for (String k : List.of("x", "y")) if (!(c.get(k) instanceof Number) || !Ranges.inRange(c.get(k), 0, 100)) return "a character's " + k + " is 0 to 100 (% of the cover; y: where its feet are)";
            if (!(c.get(Keys.H) instanceof Number) || !Ranges.inRange(c.get(Keys.H), 10, 150)) return "a character's h is 10 to 150 (% of the cover's shorter side)";
            if (c.get(Keys.FLIP) != null && !(c.get(Keys.FLIP) instanceof Boolean)) return "a character's flip is true or false";
            if (c.get(CoverMakerKeys.ROT) != null && (!(c.get(CoverMakerKeys.ROT) instanceof Number) || !Ranges.inRange(c.get(CoverMakerKeys.ROT), -180, 180))) return "a character's rot is -180 to 180 (degrees it is turned, clockwise, about its middle)";
            if (c.get(CoverMakerKeys.TURN) != null && (!(c.get(CoverMakerKeys.TURN) instanceof Number) || !Ranges.inRange(c.get(CoverMakerKeys.TURN), -180, 180))) return "a character's turn is -180 to 180 (degrees a 3D one is turned round)";
            if (c.get(CoverMakerKeys.TILT) != null && (!(c.get(CoverMakerKeys.TILT) instanceof Number) || !Ranges.inRange(c.get(CoverMakerKeys.TILT), -90, 90))) return "a character's tilt is -90 to 90 (degrees a 3D one is tipped towards the front)";
        }
        return null;
    }

    /** A cover's size {w, h, preset?}: whole pixels 200–4096; preset is the name of the list entry it came from. */
    public static String sizeError(Object v) {
        if (!(v instanceof Map)) return "size is {w, h} (pixels)";
        Map<String, Object> z = Util.map(v);
        for (String k : z.keySet()) if (!List.of("w", "h", "preset").contains(k)) return "size has w, h and preset";
        for (String k : List.of("w", "h")) if (!(z.get(k) instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue()) || !Ranges.inRange(n, 200, 4096)) return "the cover's " + (k.equals("w") ? "width" : "height") + " is a whole number of pixels, 200 to 4096";
        if (z.get(Keys.PRESET) != null && !(z.get(Keys.PRESET) instanceof String p0 && p0.matches("[a-z0-9-]{1,40}"))) return "size.preset is the id of a size in the list (e.g. yt-thumb)";
        return null;
    }
}
