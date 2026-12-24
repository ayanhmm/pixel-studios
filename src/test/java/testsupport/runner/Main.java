package testsupport.runner;

import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Group;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TempDirs;
import testsupport.runner.map.Choose;
import testsupport.runner.map.AppFiles;
import testsupport.runner.map.MakeMap;
import testsupport.runner.map.Stamp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Black-box tests for Pixel Studios's HTTP API.
 *
 * They start the studio on a throwaway data folder and port, with stand-in Instagram and Google/YouTube servers that
 * behave the way Meta's and Google's docs describe, and check every feature through the API and the files.
 *
 *     src/test/run.sh                     # every group
 *     src/test/run.sh basics projects     # only some groups
 *     src/test/run.sh --changed           # only the groups that run what changed since the last passing run
 *     src/test/run.sh --files a.java b.js # only the groups that run these files
 *     src/test/run.sh --changed --list    # only say which groups would run
 *     src/test/run.sh --full              # the whole suite (what --changed does by itself every 7 days or 10 runs)
 *     src/test/run.sh --keep basics       # keep the temporary folder
 *     src/test/run.sh --make-map          # rebuild the test map (runner/map/MakeMap.java)
 *     src/test/run.sh --make-map --check  # only say whether it needs a rebuild (exit 0 up to date, 2 stale)
 *     src/test/run.sh --make-map --partial  # only the stale groups, never a full traced run unless there is no trace
 *
 * Needs: Java 21+, ffmpeg/ffprobe (on a Mac also its own sips, plutil and xattr; elsewhere Java stands in for them). Never touches user-data/ or real accounts.
 */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--make-map")) {
            MakeMap.run(Order.GROUPS, TestEnvironment.MAC ? java.util.Set.of() : Order.MAC_ONLY.keySet(), List.of(args).subList(1, args.length));
            return;
        }
        boolean keep = false, changed = false, wholeSuite = false, listOnly = false, takingFiles = false;
        List<String> named = new ArrayList<>(), files = new ArrayList<>();
        for (String a : args) {
            if (a.equals("--files")) { takingFiles = true; continue; }
            if (a.startsWith("--")) takingFiles = false;
            switch (a) {
                case "--keep" -> keep = true;
                case "--changed" -> changed = true;
                case "--full" -> wholeSuite = true;
                case "--list" -> listOnly = true;
                default -> {
                    if (a.startsWith("--")) exit("Unknown option " + a);
                    (takingFiles ? files : named).add(a);
                }
            }
        }
        files = Choose.fromAppFolder(files);
        Map<String, Group> all = Registry.all();
        // (2026-12-24) two groups were registered but never listed, so a full run left them out without a word
        List<String> forgotten = all.keySet().stream().filter(g -> !Order.GROUPS.contains(g)).sorted().toList();
        if (!forgotten.isEmpty()) exit("Test groups missing from Order.GROUPS (a full run would leave them out): " + String.join(" ", forgotten));
        boolean full = wholeSuite || !(changed || !files.isEmpty() || !named.isEmpty());
        // what this run tests, if it passes
        JsonValue before = full || changed ? Stamp.make(AppFiles.tracked(), null) : null;
        if (!files.isEmpty() && !wholeSuite) before = Stamp.make(files, Stamp.read());
        List<String> groups = wholeSuite ? Order.GROUPS : changed || !files.isEmpty() ? Choose.groups(Order.GROUPS, files, changed)
                : named.isEmpty() ? Order.GROUPS : named;
        if (listOnly || groups.isEmpty()) {
            if (groups.isEmpty() && before != null && !listOnly) Stamp.save(before, false, false);
            return;
        }
        List<String> missing = groups.stream().filter(g -> !all.containsKey(g)).toList();
        if (!missing.isEmpty()) exit("No such test group: " + String.join(" ", missing));

        TempDirs.sweepOld();
        List<String> passed = new ArrayList<>(), failed = new ArrayList<>();
        try (TestStudio studio = TestStudio.start(groups.contains("migration"))) {
            TestContext ctx = studio.ctx;
            try {
                for (String g : groups) {
                    if (!TestEnvironment.MAC && Order.MAC_ONLY.containsKey(g)) {
                        TestEnvironment.running = g;
                        TestEnvironment.skip("the whole group (" + Order.MAC_ONLY.get(g) + ")");
                        System.out.println("  SKIP  " + g + "  (Mac only)");
                        continue;
                    }
                    long t0 = System.currentTimeMillis();
                    int had = TestEnvironment.SKIPPED.size();
                    TestEnvironment.running = g;
                    TracerSignal.tell("GROUP " + g);
                    try {
                        all.get(g).run(ctx);
                        passed.add(g);
                        int left = TestEnvironment.SKIPPED.size() - had;
                        System.out.printf("  PASS  %s  (%.1fs%s)%n", g, (System.currentTimeMillis() - t0) / 1000.0,
                                left > 0 ? ", " + left + " part" + (left > 1 ? "s" : "") + " skipped" : "");
                    } catch (Throwable e) {   // a failed check, or anything else: the other groups still run
                        failed.add(g);
                        System.out.println("  FAIL  " + g);
                        trace(e).lines().forEach(l -> System.out.println("        " + l));
                    }
                }
            } finally {
                studio.finish(keep || !failed.isEmpty(), !failed.isEmpty());
            }
        }
        if (before != null && failed.isEmpty()) Stamp.save(before, passed.containsAll(Order.GROUPS), changed);   // --changed compares against this
        int skipped = TestEnvironment.SKIPPED.size();
        System.out.println("\njava: " + passed.size() + " passed, " + failed.size() + " failed"
                + (skipped > 0 ? ", " + skipped + " part" + (skipped > 1 ? "s" : "") + " skipped:\n" + String.join("\n", TestEnvironment.SKIPPED.stream().map(x -> "  - " + x).toList()) : ""));
        if (!TestEnvironment.WARNINGS.isEmpty()) System.out.println("warnings:\n" + String.join("\n", TestEnvironment.WARNINGS.stream().map(x -> "  - " + x.replace("\n", "\n    ")).toList()));
        System.exit(failed.isEmpty() ? 0 : 1);
    }

    /** What went wrong and the test lines that led there. */
    private static String trace(Throwable e) {
        StringBuilder b = new StringBuilder(String.valueOf(e));
        for (StackTraceElement s : e.getStackTrace())
            if (s.getClassName().startsWith("pixelstudios.web.") || s.getClassName().startsWith("addontests.") || s.getClassName().startsWith("testsupport.helpers.")) b.append("\n  at ").append(s.getFileName()).append(':').append(s.getLineNumber());
        if (e.getCause() != null) b.append("\nbecause: ").append(trace(e.getCause()));
        return b.toString();
    }

    private static void exit(String why) {
        System.err.println(why);
        System.exit(1);
    }
}
