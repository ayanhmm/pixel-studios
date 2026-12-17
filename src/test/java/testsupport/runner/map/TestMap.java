package testsupport.runner.map;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * The test map: which test groups to run for which changed files (used by src/test/run.sh --changed / --files, written by
 * src/test/run.sh --make-map).
 *
 * src/test/test-map/test-map.json says, for every studio file, which groups run its code, built from what each group actually ran
 * (a traced run of the whole suite) and, for files that are not Java, from who reads them. Java files are mapped down to
 * each method.
 */
public final class TestMap {
    private TestMap() {}

    /** pick() answers this when everything has to run; in the method map it means "runs while the studio starts". */
    public static final String ALL = "ALL";

    /** The map, with the method map under "methods". */
    public static JsonValue load() {
        JsonValue m = Text.json(TestEnvironment.ROOT.resolve("src/test/test-map/test-map.json"));
        try {
            m.put("methods", Text.json(TestEnvironment.ROOT.resolve("src/test/test-map/test-map-methods.json")));
        } catch (AssertionError | IllegalArgumentException none) {
            m.put("methods", JsonValue.obj());
        }
        return m;
    }

    /** A glob as Python's fnmatch reads it: * matches anything, folders included. */
    public static boolean matches(String path, String glob) {
        StringBuilder re = new StringBuilder();
        for (char c : glob.toCharArray()) re.append(c == '*' ? ".*" : c == '?' ? "." : Pattern.quote(String.valueOf(c)));
        return path.matches(re.toString());
    }

    /** The map's entry for a path: its own line, else the first pattern that matches it; NULL when there is none. */
    public static JsonValue entryFor(JsonValue m, String path) {
        if (m.get("files").has(path)) return m.get("files").get(path);
        JsonValue patterns = m.opt("patterns");
        if (!patterns.isNull())
            for (String pat : patterns.keys())
                if (matches(path, pat)) return patterns.get(pat);
        return JsonValue.NULL;
    }

    public record Why(String path, String what, String reason) {}

    /** The groups to run (all = true: everything), why, and the files no test reaches. */
    public record Picked(boolean all, Set<String> groups, List<Why> why, List<String> byHand) {}

    public static Picked pick(JsonValue m, List<String> paths, JsonValue stamp) {
        Set<String> picked = new LinkedHashSet<>();
        List<Why> why = new ArrayList<>();
        List<String> byHand = new ArrayList<>();
        boolean every = false;
        for (String p : paths) {
            if (m.get("run_everything").contains(p)) {
                every = true;
                why.add(new Why(p, "everything", "the test runner, the map or run.sh"));
                continue;
            }
            JsonValue e = entryFor(m, p);
            if (e.isNull()) {
                every = true;
                why.add(new Why(p, "everything", "not in the test map (a new file?)"));
                continue;
            }
            List<String> groups = e.has("groups") ? e.get("groups").strs() : List.of();
            String how = e.str("how");
            boolean comparable = AppFiles.there(p) && stamp != null && stamp.get("java").has(p) && m.get("methods").has(p);
            if (how.equals("everything")) {
                every = true;
                why.add(new Why(p, "everything", e.has("why") ? e.str("why") : "start-up code or data"));
                continue;
            }
            if (how.equals("smoke")) {   // a shared core file: the smoke set, plus the groups that run its changed methods
                picked.addAll(groups);
                Set<String> extra = new LinkedHashSet<>();
                String note = "";
                if (comparable) {
                    for (String k : changedMethods(stamp.get("java").get(p), AppFiles.methodHashes(p))) {
                        JsonValue g = m.get("methods").get(p).opt(k);
                        if (g.isList()) extra.addAll(g.strs());
                    }
                    long more = extra.stream().filter(g -> !groups.contains(g)).count();
                    if (more > 0) note = ", plus " + more + " groups that run its changed methods";
                    picked.addAll(extra);
                }
                why.add(new Why(p, "the smoke set" + note, "a shared core file; the whole suite catches the rest once in a while"));
                continue;
            }
            if (how.equals("none")) {
                byHand.add(p);
                why.add(new Why(p, "nothing", (e.has("why") ? e.str("why") : "no test reaches it") + ": check it by hand"));
                continue;
            }
            if (p.endsWith(".java") && comparable) {
                Set<String> diff = changedMethods(stamp.get("java").get(p), AppFiles.methodHashes(p));
                if (diff.isEmpty()) {
                    why.add(new Why(p, "nothing", "only comments, blank space or imports changed"));
                    continue;
                }
                JsonValue per = m.get("methods").get(p);
                for (String k : diff) {
                    JsonValue g = per.opt(k);
                    if (g.is(ALL)) {
                        every = true;
                        why.add(new Why(p, "everything", k + " runs while the studio starts"));
                    } else if (g.truthy()) {
                        picked.addAll(g.strs());
                        why.add(new Why(p, String.join(", ", g.strs()), "the groups that run " + k));
                    } else {
                        picked.addAll(groups);
                        why.add(new Why(p, groups.isEmpty() ? "nothing" : String.join(", ", groups), k + " is new or no test ran it, so every group that runs this file"));
                    }
                }
                continue;
            }
            picked.addAll(groups);
            why.add(new Why(p, groups.isEmpty() ? "nothing" : String.join(", ", groups), e.has("why") ? e.str("why") : ""));
        }
        return new Picked(every, picked, why, byHand);
    }

    private static Set<String> changedMethods(JsonValue old, JsonValue now) {
        Set<String> keys = new TreeSet<>(old.keys());
        keys.addAll(now.keys());
        keys.removeIf(k -> old.opt(k).equals(now.opt(k)));
        return keys;
    }

    /** What is wrong with the map: groups that no entry names, files no entry covers, groups it does not know. */
    public static List<String> check(JsonValue m, List<String> groups, List<String> files) {
        Set<String> named = new LinkedHashSet<>();
        List<JsonValue> entries = new ArrayList<>(m.get("files").values());
        if (m.has("patterns")) entries.addAll(m.get("patterns").values());
        for (JsonValue e : entries) if (e.has("groups")) named.addAll(e.get("groups").strs());
        if (m.has("methods"))
            for (JsonValue per : m.get("methods").values())
                for (JsonValue g : per.values()) if (g.isList()) named.addAll(g.strs());
        List<String> problems = new ArrayList<>();
        JsonValue known = m.has("groups") ? m.get("groups") : JsonValue.arr();
        for (String g : groups) if (!known.contains(g)) problems.add("group " + g + " is not in the map (a new group? run src/test/run.sh --make-map)");
        for (String g : groups)   // test_map runs no studio code: the map files themselves run everything
            if (known.contains(g) && !named.contains(g) && !g.equals("test_map")) problems.add("no map entry names group " + g);
        for (String p : files) if (!m.get("run_everything").contains(p) && entryFor(m, p).isNull()) problems.add(p + " has no map entry");
        return problems;
    }
}
