package pixelstudios.config;

import pixelstudios.util.Log;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * (2027-01-02, the owner: "limits written twice … put each once in configs/lists/limits.json; both sides read it") The
 * limits the page and the server both check, such as the most characters in a scene. The file gives each one's number
 * ({@code id, value, unit, about}); the page gets the same numbers from {@code /lists.js} ({@code window.LIMITS}), so both
 * use one value. The server always checks: the page's check is only there to say it sooner.
 *
 * <p>Code keeps, for each id, today's number (used when the file's entry is missing or wrong) and the highest number allowed,
 * which no file can pass. The highest is today's number: the drawing, the saved files and the renders were made and tested
 * for it, so a file may lower a limit and raising one takes a change here. Safety limits (request and download sizes, JSON
 * depth, time limits, picture memory) aren't here: they stay in code and server.json.
 */
public final class Limits {
    private Limits() {}

    /** The list's name: {@code configs/lists/limits.json}. */
    public static final String LIST = "limits";

    /** Today's number and the highest one allowed, by the limit's id (package-visible for the tests). */
    record Known(int today, int highest) {}

    static final Map<String, Known> KNOWN = Collections.unmodifiableMap(new LinkedHashMap<>(Map.of(
            "tags", new Known(12, 12),
            "tag-length", new Known(30, 30),
            "template-elements", new Known(8, 8),
            "component-elements", new Known(40, 40),
            "element-movements", new Known(4, 4),
            "characters", new Known(20, 20),
            "things", new Known(30, 30),
            "crop-versions", new Known(4, 4),
            "own-alerts", new Known(20, 20))));

    private static final Set<String> SAID = ConcurrentHashMap.newKeySet();

    /** The ids code knows, in no order. */
    public static Set<String> ids() { return KNOWN.keySet(); }

    /** A limit's number: the file's, when it is a whole number from 1 to the highest allowed; else today's (and the log says why). */
    public static int value(String id) { return value(id, entries()); }

    /** The same, from the entries given (the tests: a wrong entry). */
    static int value(String id, List<?> entries) {
        Known k = KNOWN.get(id);
        if (k == null) throw new IllegalArgumentException("no limit " + id);
        Object v = entry(id, entries).get("value");
        if (v == null) { say(id + " isn't in the file: " + k.today + " is used"); return k.today; }
        if (v instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue()) && n.doubleValue() >= 1 && n.doubleValue() <= k.highest)
            return n.intValue();
        say(id + ": value " + v + " isn't a whole number from 1 to " + k.highest + ": " + k.today + " is used");
        return k.today;
    }

    /** Every limit with the number in use, for the page ({@code window.LIMITS}). */
    public static Map<String, Integer> all() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String id : KNOWN.keySet().stream().sorted().toList()) out.put(id, value(id));
        return out;
    }

    /** Says at start what is wrong with the file, one line each (nothing when it is whole). */
    public static void logProblems() { for (String p : problems()) say(p); }

    /** What's wrong with the file, for the tests: entries code doesn't know, ids code knows that the file hasn't got, bad fields. */
    public static List<String> problems() { return problems(entries()); }

    static List<String> problems(List<?> entries) {
        List<String> out = new java.util.ArrayList<>();
        Set<String> seen = new java.util.HashSet<>();
        for (Object o : entries) {
            if (!(o instanceof Map<?, ?> m) || !(m.get("id") instanceof String id)) { out.add("an entry without an id"); continue; }
            if (!seen.add(id)) out.add(id + " is in the file twice");
            if (!KNOWN.containsKey(id)) { out.add(id + " is in the file but no code reads it"); continue; }
            Known k = KNOWN.get(id);
            if (!(m.get("value") instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue()) || n.doubleValue() < 1 || n.doubleValue() > k.highest)
                out.add(id + ": value must be a whole number from 1 to " + k.highest);
            for (String f : List.of("unit", "about")) if (!(m.get(f) instanceof String s) || s.isBlank()) out.add(id + ": no " + f);
        }
        for (String id : KNOWN.keySet()) if (!seen.contains(id)) out.add(id + " is read by code but isn't in the file");
        return out;
    }

    private static List<?> entries() {
        return Lists.get(LIST).get(LIST) instanceof List<?> l ? l : List.of();
    }

    private static Map<?, ?> entry(String id, List<?> entries) {
        for (Object o : entries) if (o instanceof Map<?, ?> m && id.equals(m.get("id"))) return m;
        return Map.of();
    }

    private static void say(String problem) { if (SAID.add(problem)) Log.warn("Limits (configs/lists/limits.json): " + problem); }
}
