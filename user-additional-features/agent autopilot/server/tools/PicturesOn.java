package pixelstudios.addons.autopilot.tools;

import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Pictures pressed onto a 3D thing or a land (2026-12-26; the page's own code: the 3D player's page/pictures-on/): what a model may say about them, the same for every tool that takes them. */
public final class PicturesOn {
    private PicturesOn() {}

    static final List<String> SIDES = List.of("front", "back", "left", "right", "top");
    /** One of them, as a tool's description shows it. */
    public static final String SAYS = "{image: a picture's name or id in Catalog → Images, side: front|back|left|right|top (which side it is seen from), x and y: -50 to 50 (% from that side's middle, right and up), size: 1-200 (% of that side's longer edge), turn: degrees, flip}";

    /** Null when every one is right. */
    public static String problem(List<?> pictures, int most) {
        if (pictures.isEmpty() || pictures.size() > most) return "pictures holds 1 to " + most + ".";
        for (Object one : pictures) {
            if (!(one instanceof Map<?, ?> p) || !(p.get("image") instanceof String s) || s.isBlank()) return "Each of pictures needs image: the name (or id) of a picture in Catalog → Images.";
            if (p.get("side") != null && !SIDES.contains(String.valueOf(p.get("side")))) return "pictures: side is one of " + SIDES + ".";
            for (String k : List.of("x", "y", "size", "turn")) if (p.get(k) != null && !(p.get(k) instanceof Number)) return "pictures: " + k + " is a number.";
            for (Object k : p.keySet()) if (!List.of("image", "side", "x", "y", "size", "turn", "flip").contains(String.valueOf(k))) return "One of pictures has no “" + Util.cut(String.valueOf(k), 30) + "”.";
        }
        return null;
    }
}
