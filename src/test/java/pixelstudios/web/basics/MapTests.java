package pixelstudios.web.basics;

import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.runner.Order;
import testsupport.runner.map.AppFiles;
import testsupport.runner.map.MakeMap;
import testsupport.runner.map.SavedTrace;
import testsupport.runner.map.SavedTrace.Key;
import testsupport.runner.map.TestMap;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: test_map. */
final class MapTests {
    private MapTests() {}

    /** The test map (src/test/test-map/test-map.json, which --changed picks groups from) names every group and covers every file. */
    static void testMap(TestContext ctx) {
        if (System.getenv("PIXEL_STUDIOS_TEST_TRACE") != null) return;   // the map is being rebuilt right now
        List<String> problems = TestMap.check(TestMap.load(), Order.GROUPS, AppFiles.tracked());
        String stale = "the test map is out of date (rebuild it with src/test/run.sh --make-map):\n  "
                + String.join("\n  ", problems.subList(0, Math.min(20, problems.size())))
                + (problems.size() > 20 ? "\n  … and " + (problems.size() - 20) + " more" : "");
        // the map is the Mac's (it traces the whole suite, Mac-only parts too): off a Mac a stale map is a warning, not a failure
        if (TestEnvironment.MAC) check(problems.isEmpty(), stale);
        else if (!problems.isEmpty()) TestEnvironment.warn(stale + "\n  (on a PR, GitHub's map job rebuilds it; otherwise rebuild it on the Mac)");
        // the saved trace (2026-12-10): a rebuild re-runs only stale groups and merges them into the saved lines
        Map<Key, TreeSet<Integer>> old = SavedTrace.read("a\tX.java\t5\t1\na\tX.java\t6\t1\n_s\tX.java\t9\t1\n_s\tY.java\t3\t1\nb\tY.java\t3,4\t1\n");
        check(old.equals(Map.of(new Key("a", "X.java"), lines(5, 6), new Key("_s", "X.java"), lines(9), new Key("_s", "Y.java"), lines(3),
                new Key("b", "Y.java"), lines(3, 4))), old);
        JsonValue stamp = JsonValue.obj("groups", JsonValue.obj("a", "h1", "b", "h2"), "java", JsonValue.obj("X.java", "x1", "Y.java", "y1"));
        Map<String, String> same = Map.of("a", "h1", "b", "h2"), java = Map.of("X.java", "x1", "Y.java", "y1");
        Set<String> changed = new LinkedHashSet<>();
        eq(SavedTrace.stale(old, stamp, List.of("a", "b"), same, java, changed), List.of());
        eq(changed.stream().toList(), List.of());
        changed = new LinkedHashSet<>();
        eq(SavedTrace.stale(old, stamp, List.of("a", "b"), same, Map.of("X.java", "x2", "Y.java", "y1"), changed), List.of("a"));   // a ran X
        eq(changed.stream().toList(), List.of("X.java"));
        // changed test code; a new group
        eq(SavedTrace.stale(old, stamp, List.of("a", "b", "c"), Map.of("a", "hX", "b", "h2", "c", "h3"), java, new LinkedHashSet<>()), List.of("a", "c"));
        // a known group that runs no studio code (like test_map) has no trace lines, and is not stale for that
        JsonValue withQuiet = JsonValue.obj("groups", JsonValue.obj("a", "h1", "b", "h2", "q", "hq"), "java", JsonValue.obj("X.java", "x1", "Y.java", "y1"));
        eq(SavedTrace.stale(old, withQuiet, List.of("a", "b", "q"), Map.of("a", "h1", "b", "h2", "q", "hq"), java, new LinkedHashSet<>()), List.of());
        Map<Key, TreeSet<Integer>> now = SavedTrace.read("a\tX.java\t7\t1\n_s\tX.java\t11\t1\n_s\tY.java\t99\t1\nb\tY.java\t77\t1\n");
        Map<Key, TreeSet<Integer>> merged = SavedTrace.merge(old, now, Set.of("a"), Set.of("X.java"), List.of("a", "b"));
        check(merged.equals(Map.of(new Key("a", "X.java"), lines(7), new Key("_s", "X.java"), lines(11), new Key("_s", "Y.java"), lines(3),
                new Key("b", "Y.java"), lines(3, 4))), merged);   // b and Y's start-up lines kept
        check(!SavedTrace.merge(old, Map.of(), Set.of(), Set.of(), List.of("a")).containsKey(new Key("b", "Y.java")), "a removed group is kept");
        // --make-map --check (2026-12-16, GitHub's map job): no saved trace means a rebuild; a stale group is named
        List<String> why = MakeMap.whyRebuild(Order.GROUPS, Map.of(), Map.of(), null);
        check(!why.isEmpty() && why.get(0).equals("no saved trace yet"), why);
        JsonValue saved = SavedTrace.readStamp();
        if (saved != null) {
            Map<String, String> groups = new java.util.LinkedHashMap<>();
            for (String g : Order.GROUPS) groups.put(g, saved.get("groups").opt(g).isNull() ? "new" : saved.get("groups").str(g));
            String first = Order.GROUPS.get(0);
            groups.put(first, "changed");
            check(MakeMap.whyRebuild(Order.GROUPS, groups, Map.of(), saved).stream().anyMatch(w -> w.contains("need a new trace: " + first)), "a changed group is named");
            // a group that can't run here (a Mac-only one on GitHub's Linux job) is never stale here: its old lines stay
            check(MakeMap.whyRebuild(Order.GROUPS, groups, Map.of(), saved, Set.of(first)).stream().noneMatch(w -> w.contains(first)), "a Mac-only group is left to the Mac");
        }
    }

    private static TreeSet<Integer> lines(Integer... n) { return new TreeSet<>(List.of(n)); }
}
