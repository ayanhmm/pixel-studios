package pixelstudios.util;


/** Is a number in its range? */
public final class Ranges {
    private Ranges() {}

    public static boolean inRange(Object v, double lo, double hi) { return v == null || (v instanceof Number n && n.doubleValue() >= lo && n.doubleValue() <= hi); }
}
