package pixelstudios.catalog.validation;

import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** Whether a movable aspect's positions can be kept. */
public final class AspectPositionsValidator {
    private AspectPositionsValidator() {}

    /** Adds the positions sent, tidied, to clean; gives the problem, or null. */
    public static String clean(Object ps, List<Object> clean) {
        if (ps != null && (!(ps instanceof List) || U.list(ps).size() > 12)) return "positions are a list of at most 12 {id, name, note?}";
        for (Object o : U.list(ps)) {
            Map<String, Object> x = U.map(o);
            if (!U.str(x, "id").matches("[a-z][a-z0-9]{0,15}") || U.str(x, "name").isBlank() || U.str(x, "name").length() > 30 || U.str(x, "note").length() > 120)
                return "Each position has an id (lower-case letters), a name of at most 30 characters and an optional note.";
            clean.add(U.obj("id", U.str(x, "id"), "name", U.str(x, "name").strip(), "note", U.str(x, "note").strip()));
        }
        if (clean.size() == 1) return "Positions come at least in twos (open and closed), or none.";
        return null;
    }
}
