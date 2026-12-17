package pixelstudios.catalog.validation;

import pixelstudios.util.Keys;
import pixelstudios.catalog.Movements;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Whether what is sent for a movement can be kept. Each gives the problem, or null. */
public final class MovementValidator {
    private MovementValidator() {}

    /** A built-in one: only its ways for kinds of picture (variants) can be set. */
    public static String builtinError(Map<String, Object> body) {
        for (String k : body.keySet()) if (!List.of("id", "variants").contains(k)) return "Built-in movements can't be changed, only given ways for kinds of picture (variants): duplicate it (send from) to change the rest.";
        return Movements.variantsError(body.get(Keys.VARIANTS));
    }

    /** id: the movement being named, which may keep its own name. */
    public static String nameError(String name, String id) {
        if (name.isEmpty() || name.length() > 40) return "Give the movement a name of at most 40 characters.";
        for (Map<String, Object> o : Movements.MINE.values()) if (!Util.str(o, Keys.ID).equals(id) && Util.str(o, Keys.NAME).equalsIgnoreCase(name)) return "There's already a movement called “" + name + "”.";
        for (Map<String, Object> o : Movements.builtins()) if (Util.str(o, Keys.NAME).equalsIgnoreCase(name)) return "“" + name + "” is a built-in movement's name: pick another.";
        return null;
    }

    /** mine: the owner's movement being changed, or null for a new one. */
    public static String typeError(String type, Map<String, Object> mine) {
        if (!Movements.TYPES.contains(type)) return "type is one of " + Movements.TYPES + " (what the movement is for)";
        if (mine != null && !type.equals(Movements.typeOf(mine))) return "A movement's type can't change: make a new one.";
        return null;
    }

    public static String descriptionError(String desc) {
        return desc.length() > 300 ? "The description is at most 300 characters." : null;
    }

    public static String whenError(String when) {
        return Movements.WHEN.contains(when) ? null : "when is always, talking or still";
    }

    public static String onceError(Object once) {
        return once != null && !(once instanceof Boolean) ? "once is true or false" : null;
    }
}
