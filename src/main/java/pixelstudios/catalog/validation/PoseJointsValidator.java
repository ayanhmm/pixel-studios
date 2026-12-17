package pixelstudios.catalog.validation;

import pixelstudios.util.Keys;
import pixelstudios.catalog.Movements;
import pixelstudios.util.Ranges;
import pixelstudios.util.Util;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Whether a pose's joints can be kept. */
public final class PoseJointsValidator {
    private PoseJointsValidator() {}

    private static final int MAX_JOINTS = 40;
    private static final List<String> ANGLES = List.of("deg", "swing", "twist"), MOVES = List.of("x", "y");

    /** type: what the pose is for. Gives the problem, or null. */
    public static String error(Object v, String type) {
        if (!(v instanceof List) || Util.list(v).isEmpty() || Util.list(v).size() > MAX_JOINTS) return "joints is a list of 1 to " + MAX_JOINTS + " {part, deg?, swing?, twist?, x?, y?}";
        Set<String> seen = new HashSet<>();
        for (Object o : Util.list(v)) {
            if (!(o instanceof Map)) return "each joint is {part, deg?, swing?, twist?, x?, y?}";
            Map<String, Object> j = Util.map(o);
            for (String k : j.keySet()) if (!List.of("part", "deg", "swing", "twist", "x", "y").contains(k)) return "a joint has part, deg, swing, twist, x and y";
            if (!Util.str(j, Keys.PART).matches(Movements.PART_RE)) return "a joint names one of the drawing's parts (e.g. arm-l, forearm-r, head; whole = the whole picture)";
            if (!seen.add(Util.str(j, Keys.PART))) return "the part " + Util.str(j, Keys.PART) + " is held twice: one joint per part";
            for (String f : ANGLES) if (j.get(f) != null && (!(j.get(f) instanceof Number) || !Ranges.inRange(j.get(f), -360, 360))) return "a joint's " + f + " is -360 to 360";
            for (String f : MOVES) if (j.get(f) != null && (!(j.get(f) instanceof Number) || !Ranges.inRange(j.get(f), -100, 100))) return "a joint's " + f + " is -100 to 100 (% of the part)";
            if (!type.equals("3d") && (j.get(Keys.SWING) != null || j.get(Keys.TWIST) != null)) return "swing and twist are for 3D objects' poses; a drawn picture's parts only turn (deg) and move (x, y)";
        }
        return null;
    }
}
