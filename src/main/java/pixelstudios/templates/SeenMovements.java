package pixelstudios.templates;

import pixelstudios.catalog.Movements;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-24, moved here from Auto-pilot 2027-01-02) What a viewer sees as something happening in a scene. Talking, a
 * face, blinking, breathing, sliding in stiffly and a gentle bob or swing don't count; an arm, a leg or the whole body
 * that visibly moves does, and so does a walk, a wave, or a thing that travels (an arrow in flight). Auto-pilot's
 * "Nothing happens" and the studio's Dragging scene alert judge by the same rules.
 */
public final class SeenMovements {
    private SeenMovements() {}

    /** The least turn (degrees) or shift (% of the part) of a movement that a viewer sees. */
    public static final double SEEN_TURN = 12, SEEN_SHIFT = 5;
    /** The least way (% of the frame) a path must go. */
    public static final double SEEN_PATH = 6;
    private static final Set<String> SMALL_PARTS = Set.of("eyes", "mouth", "brows", "head");
    private static final Set<String> ENTERS = Set.of("walk-in", "wave-hello");   // sliding or popping in stiffly isn't acting

    /** Whether a viewer sees this movement; one that isn't in the Catalog can't be judged, so it counts as seen. */
    public static boolean seen(String id) {
        Map<String, Object> m = movement(id);
        if (m == null) return true;
        for (Map<String, Object> s : Util.maps(m.get(Keys.STEPS))) {
            String part = Util.str(s, Keys.PART), kind = Util.str(s, Keys.KIND);
            if (SMALL_PARTS.contains(part)) continue;
            if (kind.equals("spin") || kind.equals("swing") && (part.startsWith("leg") || part.startsWith("wing"))) return true;
            if (!kind.equals("keys")) continue;
            List<Map<String, Object>> keys = Util.maps(s.get(Keys.KEYS));
            for (String turn : List.of("deg", "swing", "twist")) if (range(keys, turn) >= SEEN_TURN) return true;
            for (String shift : List.of("x", "y")) if (range(keys, shift) >= SEEN_SHIFT) return true;
        }
        return false;
    }

    /** Whether a cast member's path goes far enough to be seen. */
    public static boolean travels(Map<String, Object> member) {
        List<Map<String, Object>> way = Util.maps(Util.map(member.get(Keys.PATH)).get("points"));
        return range(way, "x") >= SEEN_PATH || range(way, "y") >= SEEN_PATH;
    }

    /** Whether a way of coming in, by its id or (in a document) its name, is one that moves. */
    public static boolean enters(String block) {
        for (String id : ENTERS) {
            Map<String, Object> b = Templates.block(id);
            if (block.equals(id) || b != null && Util.str(b, Keys.NAME).equalsIgnoreCase(block.strip())) return true;
        }
        return false;
    }

    /** The movement of this id or (in a document) this name, or null. */
    public static Map<String, Object> movement(String ref) {
        Map<String, Object> m = Movements.get(ref);
        return m == null ? named(Movements.list(), ref) : m;
    }

    /** The one of these whose name is this one (any case), or null. */
    public static Map<String, Object> named(List<Object> all, String name) {
        for (Map<String, Object> x : Util.maps(all)) if (!name.isBlank() && Util.str(x, Keys.NAME).equalsIgnoreCase(name.strip())) return x;
        return null;
    }

    private static double range(List<Map<String, Object>> list, String field) {
        double least = Double.MAX_VALUE, most = -Double.MAX_VALUE;
        for (Map<String, Object> x : list) {
            double v = x.get(field) instanceof Number n ? n.doubleValue() : 0;
            least = Math.min(least, v);
            most = Math.max(most, v);
        }
        return list.isEmpty() ? 0 : most - least;
    }
}
