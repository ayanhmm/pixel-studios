package pixelstudios.addons.autopilot.tools;

import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Pictures pressed onto a 3D thing or a land (2026-12-26; the page's own code: the 3D player's page/pictures-on/): what a model may say about them, the same for every tool that takes them. */
public final class PicturesOn {
    private PicturesOn() {}

    static final List<String> SIDES = List.of("front", "back", "left", "right", "top"), FONTS = List.of("plain", "poster", "round", "classic", "hand");
    /** One of them, as a tool's description shows it. */
    public static final String SAYS = "{image: a picture's name or id in Catalog → Images (or, for text, words: {text: up to 60 letters on 3 lines, font: plain|poster|round|classic|hand, colour: #rrggbb, back: #rrggbb for a board behind it, left out for none}), side: front|back|left|right|top (which side it is seen from), x and y: -50 to 50 (% from that side's middle, right and up), size: 1-200 (% of that side's longer edge), turn: degrees, flip}";

    /** What a maker's tool says of the pictures it can put on the thing it makes. */
    public static final String ON_IT = "Text or pictures on it, up to 8: [" + SAYS + "]";

    /** Null when a thing about to be made asks for no pictures, or for right ones. */
    public static String onNew(Map<String, Object> a) { return a.get("pictures") == null ? null : problem(Util.list(a.get("pictures")), 8); }

    /** Null when these are words that can be put on something: {text, font?, colour?, back?}. */
    public static String wordsProblem(Object words) {
        if (!(words instanceof Map<?, ?> w) || !(w.get("text") instanceof String t) || t.isBlank() || t.length() > 60 || t.split("\n", -1).length > 3) return "words is {text, font, colour, back}: its text has 1 to 60 letters, on at most 3 lines.";
        if (t.matches("(?s).*[<>`].*")) return "The words can't have < > or `.";
        if (w.get("font") != null && !FONTS.contains(String.valueOf(w.get("font")))) return "words: font is one of " + FONTS + ".";
        for (String k : List.of("colour", "back")) if (w.get(k) != null && !String.valueOf(w.get(k)).matches("|#[0-9a-fA-F]{6}")) return "words: " + k + " is a colour, #rrggbb.";
        for (Object k : w.keySet()) if (!List.of("text", "font", "colour", "back").contains(String.valueOf(k))) return "words has no “" + Util.cut(String.valueOf(k), 30) + "”.";
        return null;
    }

    /** Null when every one is right. */
    public static String problem(List<?> pictures, int most) {
        if (pictures.isEmpty() || pictures.size() > most) return "pictures holds 1 to " + most + ".";
        for (Object one : pictures) {
            if (!(one instanceof Map<?, ?> p) || (p.get("words") == null && (!(p.get("image") instanceof String s) || s.isBlank()))) return "Each of pictures needs image: the name (or id) of a picture in Catalog → Images, or words.";
            String bad = p.get("words") == null ? null : wordsProblem(p.get("words"));
            if (bad != null) return bad;
            if (p.get("side") != null && !SIDES.contains(String.valueOf(p.get("side")))) return "pictures: side is one of " + SIDES + ".";
            for (String k : List.of("x", "y", "size", "turn")) if (p.get(k) != null && !(p.get(k) instanceof Number)) return "pictures: " + k + " is a number.";
            for (Object k : p.keySet()) if (!List.of("image", "words", "side", "x", "y", "size", "turn", "flip").contains(String.valueOf(k))) return "One of pictures has no “" + Util.cut(String.valueOf(k), 30) + "”.";
        }
        return null;
    }
}
