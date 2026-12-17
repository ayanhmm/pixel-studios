package testsupport.helpers;

import java.util.Arrays;

/** What a test says must be true. (Java's own assert is off unless asked for, so the tests use these.) */
public final class Check {
    private Check() {}

    /** check(st == 400, "bad input accepted", d) */
    public static void check(boolean ok, Object... why) {
        if (!ok) throw new AssertionError(text(why));
    }

    /** Same value (numbers by size, lists and objects item by item); says both when not. */
    public static void eq(Object actual, Object expected, Object... why) {
        if (!JsonValue.of(actual).is(expected))
            throw new AssertionError("expected " + cut(JsonValue.of(expected).toString()) + " but got " + cut(JsonValue.of(actual).toString())
                    + (why.length > 0 ? " | " + text(why) : ""));
    }

    public static AssertionError fail(Object... why) { throw new AssertionError(text(why)); }

    private static String text(Object[] why) {
        return cut(String.join(" | ", Arrays.stream(why).map(String::valueOf).toList()));
    }

    private static String cut(String s) { return s.length() > 2000 ? s.substring(0, 2000) + "…" : s; }
}
