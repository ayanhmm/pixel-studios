package pixelstudios.addons.devtests.validation;

import pixelstudios.addons.devtests.api.TestStudioKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What a test case may hold, and the plain sentence that says what is wrong with one. */
public final class TestCaseValidator {
    private TestCaseValidator() {}

    public static final int MOST_STEPS = 12;
    private static final int LINE = 600, TEXT = 4000;

    /** The fields of a case, tidied, from a request's body: only the ones it names. */
    public static Map<String, Object> fields(Map<String, Object> body) {
        Map<String, Object> out = Util.obj();
        if (body.containsKey(Keys.NAME)) out.put(Keys.NAME, Util.str(body, Keys.NAME).replaceAll("\\s+", " ").strip());
        for (String k : List.of(Keys.DESCRIPTION, TestStudioKeys.START, TestStudioKeys.EXPECT, TestStudioKeys.CLEAN_UP)) if (body.containsKey(k)) out.put(k, Util.str(body, k).strip());
        if (body.containsKey(TestStudioKeys.STEPS)) out.put(TestStudioKeys.STEPS, lines(body.get(TestStudioKeys.STEPS)));
        if (body.containsKey(TestStudioKeys.COVERS)) out.put(TestStudioKeys.COVERS, lines(body.get(TestStudioKeys.COVERS)));
        if (body.containsKey(TestStudioKeys.FOLDERS)) out.put(TestStudioKeys.FOLDERS, new ArrayList<Object>(lines(body.get(TestStudioKeys.FOLDERS)).stream().map(x -> path(String.valueOf(x))).filter(x -> !x.isEmpty()).distinct().toList()));
        return out;
    }

    /** What is wrong with a whole case, or null. */
    public static String error(Map<String, Object> c) {
        String name = Util.str(c, Keys.NAME);
        if (name.isEmpty()) return "Give the test case a name.";
        if (name.length() > 140) return "The name is too long: 140 letters at most.";
        List<Object> steps = Util.list(c.get(TestStudioKeys.STEPS));
        if (steps.isEmpty()) return "Write at least one step: what to do, one thing on each line.";
        if (steps.size() > MOST_STEPS) return "A test case has " + MOST_STEPS + " steps at most: split it into two.";
        for (Object s : steps) if (String.valueOf(s).length() > LINE) return "One step is too long: " + LINE + " letters at most.";
        if (Util.str(c, TestStudioKeys.EXPECT).isEmpty()) return "Say what you should see at the end, so anyone can tell a pass from a fail.";
        for (String k : List.of(Keys.DESCRIPTION, TestStudioKeys.START, TestStudioKeys.EXPECT, TestStudioKeys.CLEAN_UP)) if (Util.str(c, k).length() > TEXT) return "One of its texts is too long: " + TEXT + " letters at most.";
        for (Object f : Util.list(c.get(TestStudioKeys.FOLDERS))) { String bad = folderError(String.valueOf(f)); if (bad != null) return bad; }
        return null;
    }

    /** A folder's path as it is kept: "Workshop/Drawing desk", with no empty parts. */
    public static String path(String text) {
        return String.join("/", java.util.Arrays.stream(text.split("[/›]")).map(x -> x.replaceAll("\\s+", " ").strip()).filter(x -> !x.isEmpty()).toList());
    }

    public static String folderError(String path) {
        if (path.isEmpty()) return "Give the folder a name.";
        String[] bits = path.split("/");
        if (bits.length > 4) return "Folders go four deep at most.";
        for (String b : bits) if (b.length() > 60) return "A folder's name is 60 letters at most.";
        return null;
    }

    /** What is wrong with a result, or null. */
    public static String resultError(String result, String reason) {
        if (!List.of(TestStudioKeys.PASS, TestStudioKeys.FAIL, TestStudioKeys.BLOCKED).contains(result)) return "The result is pass, fail or blocked.";
        if (reason.isEmpty() && !result.equals(TestStudioKeys.PASS)) return result.equals(TestStudioKeys.FAIL) ? "Say in one line what went wrong." : "Say in one line what stopped it.";
        return reason.length() > LINE ? "Keep the reason to " + LINE + " letters." : null;
    }

    private static List<Object> lines(Object o) {
        List<Object> out = new ArrayList<>();
        for (Object x : o instanceof String s ? java.util.Arrays.asList((Object[]) s.split("\\R")) : Util.list(o)) { String t = String.valueOf(x).strip(); if (!t.isEmpty()) out.add(t); }
        return out;
    }
}
