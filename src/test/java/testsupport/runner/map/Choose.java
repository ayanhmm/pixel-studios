package testsupport.runner.map;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** --changed and --files: the groups that run the changed code, with the reasons printed. */
public final class Choose {
    private Choose() {}

    /** files: those named with --files, or empty to compare against the last passing run. */
    public static List<String> groups(List<String> all, List<String> files, boolean changed) {
        JsonValue stamp = Stamp.read();
        List<String> paths;
        if (!files.isEmpty()) {
            paths = files;
        } else if (stamp == null) {
            System.out.println("No record of a passing run yet (build/test-stamp.json), so everything runs this once; later --changed runs only what changed.");
            return all;
        } else {
            paths = Stamp.changedSince(stamp);
        }
        if (paths.isEmpty()) {
            System.out.println("Nothing changed since the last passing run.");
            return List.of();
        }
        String count = paths.size() + " changed file" + (paths.size() == 1 ? "" : "s");
        String due = changed && stamp != null ? Stamp.fullDue(stamp) : null;
        if (due != null) {
            System.out.println(count + "; the whole suite is due (" + due + "), so everything runs.");
            return all;
        }
        JsonValue m;
        try {
            m = TestMap.load();
        } catch (AssertionError | IllegalArgumentException none) {
            System.out.println("No test map (src/test/test-map/test-map.json), so everything runs. Build it with src/test/run.sh --make-map.");
            return all;
        }
        List<String> problems = TestMap.check(m, all, AppFiles.tracked());
        TestMap.Picked p = TestMap.pick(m, paths, stamp);
        System.out.println(count + ":");
        for (TestMap.Why w : p.why())
            System.out.println("  " + w.path() + "\n      -> " + w.what() + (w.reason().isEmpty() ? "" : "  (" + w.reason() + ")"));
        if (!problems.isEmpty()) {
            System.out.println("The test map is out of date, so everything runs (rebuild it with src/test/run.sh --make-map):\n  "
                    + String.join("\n  ", problems.subList(0, Math.min(10, problems.size()))));
            return all;
        }
        if (p.all()) {
            System.out.println("So everything runs.");
            return all;
        }
        // the unit tests and the layout guard take no time (and any added or moved file can break the guard), so they always run
        List<String> groups = all.stream().filter(g -> p.groups().contains(g) || g.equals("unit") || g.equals("layout_guard")).toList();
        System.out.println("So " + groups.size() + " of " + all.size() + " groups run: " + (groups.isEmpty() ? "(none)" : String.join(" ", groups)));
        if (!p.byHand().isEmpty()) System.out.println("No test reaches " + String.join(", ", p.byHand()) + ": check those by hand.");
        return groups;
    }

    /** Paths as given on the command line, as paths from the app folder. */
    public static List<String> fromAppFolder(List<String> names) {
        List<String> out = new ArrayList<>();
        for (String f : names) {
            Path p = Path.of(f);
            p = (Files.exists(p) ? p.toAbsolutePath() : TestEnvironment.ROOT.resolve(f)).normalize();
            out.add(p.startsWith(TestEnvironment.ROOT) ? TestEnvironment.ROOT.relativize(p).toString().replace('\\', '/') : f);
        }
        return out;
    }
}
