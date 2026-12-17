package pixelstudios.catalog.validation;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Whether a movable aspect's positions can be kept. */
public final class AspectPositionsValidator {
    private AspectPositionsValidator() {}

    /** Adds the positions sent, tidied, to clean; gives the problem, or null. */
    public static String clean(Object ps, List<Object> clean) {
        if (ps != null && (!(ps instanceof List) || Util.list(ps).size() > 20)) return "positions are a list of at most 20 {id, name, note?}";
        for (Object o : Util.list(ps)) {
            Map<String, Object> x = Util.map(o);
            if (!Util.str(x, Keys.ID).matches("[a-z][a-z0-9]{0,15}") || Util.str(x, Keys.NAME).isBlank() || Util.str(x, Keys.NAME).length() > 30 || Util.str(x, Keys.NOTE).length() > 120)
                return "Each position has an id (lower-case letters), a name of at most 30 characters and an optional note.";
            clean.add(Util.obj(Keys.ID, Util.str(x, Keys.ID), Keys.NAME, Util.str(x, Keys.NAME).strip(), Keys.NOTE, Util.str(x, Keys.NOTE).strip()));
        }
        if (clean.size() == 1) return "Positions come at least in twos (open and closed), or none.";
        return null;
    }
}
