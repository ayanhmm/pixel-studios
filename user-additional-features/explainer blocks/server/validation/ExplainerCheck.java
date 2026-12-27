package pixelstudios.addons.explainerblocks.validation;

import pixelstudios.util.Json;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** What's wrong with a video's explainers field, in words for the owner (null: nothing). */
public final class ExplainerCheck {
    private ExplainerCheck() {}

    /** The blocks there are (each one's folder in user-accessible-functionalities/; one not installed is still kept). */
    public static final Set<String> BLOCKS = Set.of("quiz", "timeline", "chart", "comic-panels", "map", "manim-clips");
    public static final int MAX_A_SCENE = 3;
    static final Set<String> ITEM_KEYS = Set.of("block", "when", "offset", "length", "place", "look", "layer", "data");
    static final Pattern WHEN = Pattern.compile("[A-Za-z0-9:._-]{1,60}");
    static final Pattern COLOUR = Pattern.compile("#[0-9a-fA-F]{6}");
    static final Pattern FILE_NAME = Pattern.compile("[A-Za-z0-9 _.-]{1,80}");

    public static String fieldError(Object v) {
        if (!(v instanceof Map<?, ?> m)) return "explainers is {scene id: [blocks]}";
        if (m.size() > 500) return "explainers: at most 500 scenes";
        for (Map.Entry<?, ?> e : m.entrySet()) {
            String scene = String.valueOf(e.getKey());
            if (scene.isBlank() || scene.length() > 40) return "explainers: a scene's id is up to 40 characters";
            if (!(e.getValue() instanceof List<?> l)) return "explainers: scene " + scene + " is a list of blocks";
            if (l.size() > MAX_A_SCENE) return "explainers: at most " + MAX_A_SCENE + " blocks a scene (scene " + scene + " has " + l.size() + ")";
            int n = 0;
            for (Object o : l) { n++; String bad = itemError(o); if (bad != null) return "explainers: scene " + scene + ", block " + n + ": " + bad; }
        }
        return null;
    }

    /** One block of a scene. */
    public static String itemError(Object o) {
        if (!(o instanceof Map<?, ?> raw)) return "a block is {block, when, offset, length, place, look, layer, data}";
        @SuppressWarnings("unchecked") Map<String, Object> it = (Map<String, Object>) raw;
        for (String k : it.keySet()) if (!ITEM_KEYS.contains(k)) return "it has no setting “" + k + "” (" + String.join(", ", ITEM_KEYS.stream().sorted().toList()) + ")";
        String block = it.get("block") instanceof String s ? s : "";
        if (!BLOCKS.contains(block)) return (block.isEmpty() ? "it has no block" : "there's no block “" + (block.length() > 30 ? block.substring(0, 30) + "…" : block) + "”") + ": block is one of " + String.join(", ", BLOCKS.stream().sorted().toList());
        String bad = whenError(it);
        if (bad != null) return bad;
        if (it.get("length") != null && !(num(it.get("length")) > 0 && num(it.get("length")) <= 600)) return "length is seconds, more than 0 and up to 600";
        if (it.get("place") != null) {
            if (!(it.get("place") instanceof Map<?, ?> p)) return "place is {x, y, w} in % of the frame";
            for (Object k : p.keySet()) if (!Set.of("x", "y", "w").contains(String.valueOf(k))) return "place is {x, y, w} in % of the frame";
            for (String k : List.of("x", "y")) if (p.get(k) != null && !in(p.get(k), 0, 100)) return "place." + k + " is 0 to 100 (%)";
            if (p.get("w") != null && !in(p.get("w"), 10, 100)) return "place.w is 10 to 100 (% of the frame's width)";
        }
        if (it.get("look") != null) {
            if (!(it.get("look") instanceof Map<?, ?> lk)) return "look is {theme, accent}";
            for (Object k : lk.keySet()) if (!Set.of("theme", "accent").contains(String.valueOf(k))) return "look is {theme, accent}";
            if (lk.get("theme") != null && !Set.of("dark", "light", "none").contains(String.valueOf(lk.get("theme")))) return "look.theme is dark, light or none";
            if (lk.get("accent") != null && !COLOUR.matcher(String.valueOf(lk.get("accent"))).matches()) return "look.accent is a colour like #ffc83d";
        }
        if (it.get("layer") != null) {   // (2026-12-27) its order among the scene's layers (Staging → Layers), or hidden
            if (!(it.get("layer") instanceof Map<?, ?> ly)) return "layer is {z, hide}";
            for (Object k : ly.keySet()) if (!Set.of("z", "hide").contains(String.valueOf(k))) return "layer is {z, hide}";
            if (ly.get("z") != null && !in(ly.get("z"), 0, 99)) return "layer.z is 0 (at the back) to 99";
            if (ly.get("hide") != null && !(ly.get("hide") instanceof Boolean)) return "layer.hide is true or false";
        }
        Object d = it.get("data");
        if (d == null) return "data is the block's own: " + DATA_HELP.get(block);
        if (!(d instanceof Map<?, ?> dm)) return "data is {…}: " + DATA_HELP.get(block);
        if (Json.write(d).length() > 20_000) return "data is too long (20,000 characters at most)";
        @SuppressWarnings("unchecked") Map<String, Object> data = (Map<String, Object>) dm;
        String why = dataError(block, data);
        return why == null ? null : block + ": " + why;
    }

    static final Map<String, String> DATA_HELP = Map.of(
            "quiz", "{question, options: [2 to 4], answer (0 = the first), think (s), reveal?: {when, offset}}",
            "timeline", "{title?, points: [2 to 8 {date, label, when?}]}",
            "chart", "{kind: bar | line | number, title?, values: [{label, value, when?}], prefix?, suffix?, decimals?, grouping?: indian}",
            "comic-panels", "{panels: [2 to 4 {picture (a card), bubble, caption, bubble_at?: right, when?}], camera}",
            "map", "{outline? (a file in user-data/explainer-blocks/maps), pins: [1 to 8 {label, lat, lon, when?}], route, zoom?}",
            "manim-clips", "{clip (a Catalog video), recipe?, params?, shape?}");

    static String dataError(String block, Map<String, Object> d) {
        switch (block) {
            case "quiz" -> {
                if (!text(d.get("question"), 1, 160)) return "question is text (up to 160 characters)";
                if (!(d.get("options") instanceof List<?> o) || o.size() < 2 || o.size() > 4 || !o.stream().allMatch(x -> text(x, 1, 80))) return "options are 2 to 4 pieces of text (up to 80 characters)";
                if (d.get("answer") != null && !(whole(d.get("answer")) && in(d.get("answer"), 0, ((List<?>) d.get("options")).size() - 1))) return "answer is the right option's number, 0 for the first";
                if (d.get("think") != null && !in(d.get("think"), 1, 10)) return "think is the countdown in seconds, 1 to 10";
                if (d.get("reveal") != null) { if (!(d.get("reveal") instanceof Map<?, ?> r)) return "reveal is {when, offset}"; @SuppressWarnings("unchecked") String w = whenError((Map<String, Object>) r); if (w != null) return "reveal: " + w; }
            }
            case "timeline" -> {
                if (d.get("title") != null && !text(d.get("title"), 0, 80)) return "title is text (up to 80 characters)";
                String bad = parts(d.get("points"), 2, 8, "points", p -> !text(p.get("date"), 0, 24) || !text(p.get("label"), 0, 60) ? "each point is {date (up to 24 characters), label (up to 60)}" : null);
                if (bad != null) return bad;
            }
            case "chart" -> {
                String kind = d.get("kind") == null ? "bar" : String.valueOf(d.get("kind"));
                if (!Set.of("bar", "line", "number").contains(kind)) return "kind is bar, line or number";
                if (d.get("title") != null && !text(d.get("title"), 0, 80)) return "title is text (up to 80 characters)";
                for (String k : List.of("prefix", "suffix")) if (d.get(k) != null && !text(d.get(k), 0, 12)) return k + " is up to 12 characters";
                if (d.get("decimals") != null && !(whole(d.get("decimals")) && in(d.get("decimals"), 0, 3))) return "decimals is 0 to 3";
                if (d.get("grouping") != null && !"indian".equals(d.get("grouping"))) return "grouping is indian, or left out";
                if (d.get("count_time") != null && !in(d.get("count_time"), 0.3, 6)) return "count_time is 0.3 to 6 seconds";
                String bad = parts(d.get("values"), kind.equals("number") ? 1 : 2, 8, "values", p -> !(p.get("value") instanceof Number n && Double.isFinite(n.doubleValue())) ? "each value is {label, value (a number)}"
                        : !text(p.get("label") == null ? "" : p.get("label"), 0, 30) ? "a value's label is up to 30 characters"
                        : p.get("colour") != null && !COLOUR.matcher(String.valueOf(p.get("colour"))).matches() ? "a value's colour is like #ffc83d" : null);
                if (bad != null) return bad;
            }
            case "comic-panels" -> {
                if (d.get("camera") != null && !(d.get("camera") instanceof Boolean)) return "camera is true or false";
                String bad = parts(d.get("panels"), 2, 4, "panels", p -> p.get("picture") != null && !text(p.get("picture"), 1, 80) ? "a panel's picture is a card of the video or its project"
                        : !text(p.get("bubble") == null ? "" : p.get("bubble"), 0, 90) ? "a speech bubble is up to 90 characters"
                        : !text(p.get("caption") == null ? "" : p.get("caption"), 0, 40) ? "a caption is up to 40 characters"
                        : p.get("bubble_at") != null && !Set.of("left", "right").contains(String.valueOf(p.get("bubble_at"))) ? "bubble_at is left or right" : null);
                if (bad != null) return bad;
            }
            case "map" -> {
                if (d.get("outline") != null && !(d.get("outline") instanceof String s && FILE_NAME.matcher(s).matches() && !s.contains(".."))) return "outline is the name of a file in user-data/explainer-blocks/maps (letters, numbers, spaces, - _ .)";
                if (d.get("route") != null && !(d.get("route") instanceof Boolean)) return "route is true or false";
                if (d.get("zoom") != null && !in(d.get("zoom"), 0.2, 5)) return "zoom is 0.2 to 5";
                for (String k : List.of("sea", "land")) if (d.get(k) != null && !COLOUR.matcher(String.valueOf(d.get(k))).matches()) return k + " is a colour like #9fc7e6";
                String bad = parts(d.get("pins"), 1, 8, "pins", p -> !in(p.get("lat"), -85, 85) ? "a pin's lat is -85 to 85" : !in(p.get("lon"), -180, 180) ? "a pin's lon is -180 to 180"
                        : !text(p.get("label") == null ? "" : p.get("label"), 0, 40) ? "a pin's label is up to 40 characters" : null);
                if (bad != null) return bad;
            }
            case "manim-clips" -> {
                if (d.get("clip") != null && !(d.get("clip") instanceof String s && s.length() <= 80)) return "clip is a Catalog video's id";
                if (d.get("shape") != null && !Set.of("wide", "square", "tall").contains(String.valueOf(d.get("shape")))) return "shape is wide, square or tall";
            }
            default -> { return "no such block"; }
        }
        return null;
    }

    /** A list of the block's parts, each a map that may have its own moment (when, offset). */
    static String parts(Object v, int min, int max, String name, java.util.function.Function<Map<String, Object>, String> each) {
        if (!(v instanceof List<?> l) || l.size() < min || l.size() > max) return name + " is a list of " + min + " to " + max;
        for (Object o : l) {
            if (!(o instanceof Map<?, ?> m)) return name + ": each one is {…}";
            @SuppressWarnings("unchecked") Map<String, Object> p = (Map<String, Object>) m;
            String w = whenError(p); if (w != null) return name + ": " + w;
            String bad = each.apply(p); if (bad != null) return bad;
        }
        return null;
    }
    static String whenError(Map<String, Object> m) {
        if (m.get("when") != null && !(m.get("when") instanceof String s && WHEN.matcher(s).matches())) return "when is a moment of the scene (start, word:3, quiz:0:reveal…)";
        if (m.get("offset") != null && !in(m.get("offset"), -60, 600)) return "offset is seconds, -60 to 600";
        return null;
    }
    static double num(Object o) { return o instanceof Number n ? n.doubleValue() : Double.NaN; }
    static boolean in(Object o, double a, double b) { double v = num(o); return Double.isFinite(v) && v >= a && v <= b; }
    static boolean whole(Object o) { double v = num(o); return Double.isFinite(v) && v == Math.rint(v); }
    static boolean text(Object o, int min, int max) { return o instanceof String s && s.strip().length() >= min && s.length() <= max; }
}
