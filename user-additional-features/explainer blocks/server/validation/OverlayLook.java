package pixelstudios.addons.explainerblocks.validation;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An overlay's look (2026-12-28, the owner: every part's colour and size can be changed): {theme, accent, colours: {part:
 * "#rrggbb"}, sizes: {part: number}}. The parts of each overlay are the ones its page code lists (colours and sizes in
 * user-accessible-functionalities/&lt;block&gt;/page/); test/frontend/explainer_blocks.mjs holds the two lists to each other.
 */
final class OverlayLook {
    private OverlayLook() {}

    private static final Set<String> KEYS = Set.of("theme", "accent", "colours", "sizes");
    /** What an overlay with a panel of its own has besides its parts. */
    private static final List<String> PANEL_COLOURS = List.of("panel"), PANEL_SIZES = List.of("solid", "corners", "padding");
    private static final Set<String> NO_PANEL = Set.of("comic-panels", "map", "manim-clips");

    /** (a name ending in _: one for each of up to 8, bar_1 to bar_8) */
    static final Map<String, List<String>> COLOURS = Map.of(
            "quiz", List.of("question", "options", "option_back", "edges", "letters", "letter_text", "right", "right_text", "countdown", "track", "count"),
            "timeline", List.of("title", "dates", "line", "points", "ring", "labels"),
            "chart", List.of("title", "number", "bars", "bar_", "line", "points", "values", "labels", "axis"),
            "comic-panels", List.of("gap", "edges", "empty", "bubble", "bubble_text", "caption", "caption_text"),
            "map", List.of("sea", "land", "coast", "grid", "route", "pins", "pin_", "pin_edge", "label", "label_text"),
            "manim-clips", List.of("back", "edges"));
    static final Map<String, List<String>> SIZES = Map.of(
            "quiz", List.of("question", "options", "option_height", "gap", "edges", "letters", "countdown"),
            "timeline", List.of("title", "dates", "labels", "line", "points", "shown"),
            "chart", List.of("title", "number", "height", "values", "labels", "gap", "axis", "line", "points"),
            "comic-panels", List.of("height", "corners", "gap", "edges", "bubble", "caption"),
            "map", List.of("height", "corners", "pins", "labels", "route", "coast", "grid"),
            "manim-clips", List.of("height", "corners", "edges"));

    /** What's wrong with a look, or null. */
    static String error(String block, Object v) {
        if (v == null) return null;
        if (!(v instanceof Map<?, ?> look)) return "look is {theme, accent, colours, sizes}";
        for (Object k : look.keySet()) if (!KEYS.contains(String.valueOf(k))) return "look is {theme, accent, colours, sizes}";
        if (look.get("theme") != null && !Set.of("dark", "light", "none").contains(String.valueOf(look.get("theme")))) return "look.theme is dark, light or none";
        if (look.get("accent") != null && !colour(look.get("accent"))) return "look.accent is a colour like #ffc83d";
        String bad = parts(look.get("colours"), "look.colours", names(block, COLOURS, PANEL_COLOURS));
        if (bad == null) bad = parts(look.get("sizes"), "look.sizes", names(block, SIZES, PANEL_SIZES));
        if (bad != null) return bad;
        if (look.get("colours") instanceof Map<?, ?> m) for (Map.Entry<?, ?> e : m.entrySet()) if (!colour(e.getValue())) return "look.colours." + e.getKey() + " is a colour like #ffc83d";
        if (look.get("sizes") instanceof Map<?, ?> m) for (Map.Entry<?, ?> e : m.entrySet()) if (!ExplainerCheck.in(e.getValue(), 0, 500)) return "look.sizes." + e.getKey() + " is a number, 0 to 500 (100 = its usual size)";
        return null;
    }

    private static Set<String> names(String block, Map<String, List<String>> of, List<String> panel) {
        Set<String> out = new HashSet<>(NO_PANEL.contains(block) ? List.of() : panel);
        for (String k : of.getOrDefault(block, List.of())) if (k.endsWith("_")) for (int n = 1; n <= 8; n++) out.add(k + n); else out.add(k);
        return out;
    }
    private static String parts(Object v, String name, Set<String> known) {
        if (v == null) return null;
        if (!(v instanceof Map<?, ?> m)) return name + " is {part: value}";
        for (Object k : m.keySet()) if (!known.contains(String.valueOf(k))) return name + " has no “" + (String.valueOf(k).length() > 30 ? "…" : k) + "” (" + String.join(", ", known.stream().sorted().toList()) + ")";
        return null;
    }
    private static boolean colour(Object v) { return ExplainerCheck.COLOUR.matcher(String.valueOf(v)).matches(); }
}
