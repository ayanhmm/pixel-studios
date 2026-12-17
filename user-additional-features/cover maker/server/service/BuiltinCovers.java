package pixelstudios.addons.covermaker.service;

import pixelstudios.addons.covermaker.api.CoverMakerKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** The cover templates every studio has. */
final class BuiltinCovers {
    private BuiltinCovers() {}

    private static Map<String, Object> title(double x, double y, double w, double size, String color, String outline, String band, boolean caps, String align) {
        return Util.obj(Keys.X, x, Keys.Y, y, Keys.W, w, Keys.SIZE, size, Keys.COLOR, color, CoverMakerKeys.OUTLINE, outline, CoverMakerKeys.BAND, band, Keys.CAPS, caps, CoverMakerKeys.ALIGN, align);
    }
    private static Map<String, Object> ch(double x, double y, double h, boolean flip) {
        Map<String, Object> c = Util.obj(Keys.X, x, Keys.Y, y, Keys.H, h);
        if (flip) c.put(Keys.FLIP, true);
        return c;
    }
    private static Map<String, Object> tpl(String id, String name, String description, Map<String, Object> layout) {
        return Util.obj(Keys.ID, id, Keys.NAME, name, Keys.DESCRIPTION, description, Keys.BUILTIN, true, Keys.LAYOUT, layout);
    }
    static final List<Map<String, Object>> ALL = List.of(
        tpl("cv-big-title", "Big title", "A frame of the video, darkened a little, with the title big across the lower half.",
            Util.obj(Keys.BG, "frame", Keys.DIM, 30, Keys.TITLE, title(50, 70, 90, 15, "#ffffff", "#000000", "", true, "center"), CoverMakerKeys.CHARS, List.of())),
        tpl("cv-hero", "Hero and title", "The first character big on the right, the title on the left.",
            Util.obj(Keys.BG, "frame", Keys.DIM, 40, Keys.TITLE, title(31, 50, 56, 13, "#ffe14d", "#000000", "", true, "left"), CoverMakerKeys.CHARS, List.of(ch(76, 100, 92, false)))),
        tpl("cv-face-off", "Face-off", "Two characters facing each other, the title on a band across the top.",
            Util.obj(Keys.BG, "place", Keys.DIM, 20, Keys.TITLE, title(50, 14, 100, 11, "#ffffff", "", "#c0262d", true, "center"), CoverMakerKeys.CHARS, List.of(ch(24, 100, 80, false), ch(76, 100, 80, true)))),
        tpl("cv-band", "Bottom band", "A frame of the video, one character on the left, the title on a dark band at the bottom.",
            Util.obj(Keys.BG, "frame", Keys.DIM, 0, Keys.TITLE, title(58, 84, 80, 10, "#ffffff", "", "#111111", false, "center"), CoverMakerKeys.CHARS, List.of(ch(18, 100, 75, false)))),
        tpl("cv-trio", "The whole cast", "Up to three characters side by side over the scene's place, the title above them.",
            Util.obj(Keys.BG, "place", Keys.DIM, 15, Keys.TITLE, title(50, 18, 92, 12, "#ffffff", "#1a1a1a", "", true, "center"), CoverMakerKeys.CHARS, List.of(ch(20, 100, 66, false), ch(50, 100, 72, false), ch(80, 100, 66, true)))));

    static boolean has(String id) { return ALL.stream().anyMatch(b -> Util.str(b, Keys.ID).equals(id)); }
}
