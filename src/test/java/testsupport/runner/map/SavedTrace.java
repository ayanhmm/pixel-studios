package testsupport.runner.map;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** The saved trace (2026-12-10): which Java lines each group ran, so a rebuild re-runs only the groups whose code changed. */
public final class SavedTrace {
    private SavedTrace() {}

    static final Path FILE = TestEnvironment.ROOT.resolve("src/test/test-map/test-trace.tsv");
    /** What the trace was made from: each group's test code, each Java file. */
    static final Path STAMP = TestEnvironment.ROOT.resolve("src/test/test-map/test-trace-stamp.json");
    /** A full traced run once in a while catches what a partial one cannot (a new call between files). */
    private static final int DAYS = 14, PARTIALS = 10;

    /** A group and a Java file (its bare name). */
    public record Key(String group, String file) implements Comparable<Key> {
        @Override public int compareTo(Key o) {
            int c = group.compareTo(o.group);
            return c != 0 ? c : file.compareTo(o.file);
        }
    }

    /** Reads the tracer's raw lines (group, file, line, …) and the saved form (group, file, 1,2,3). */
    public static Map<Key, TreeSet<Integer>> read(String text) {
        Map<Key, TreeSet<Integer>> out = new TreeMap<>();
        text.lines().forEach(line -> {
            String[] f = line.split("\t", -1);
            if (f.length < 3 || f[0].isEmpty() || f[1].isEmpty()) return;
            for (String n : f[2].split(","))
                if (n.matches("\\d+")) out.computeIfAbsent(new Key(f[0], f[1]), k -> new TreeSet<>()).add(Integer.parseInt(n));
        });
        return out;
    }

    static void write(Map<Key, TreeSet<Integer>> trace) {
        StringBuilder b = new StringBuilder();
        new TreeMap<>(trace).forEach((k, v) -> b.append(k.group()).append('\t').append(k.file()).append('\t')
                .append(String.join(",", v.stream().map(String::valueOf).toList())).append('\n'));
        Text.write(FILE, b.toString());
    }

    public static JsonValue readStamp() {
        try {
            return Text.json(STAMP);
        } catch (AssertionError | IllegalArgumentException none) {
            return null;
        }
    }

    static void writeStamp(double madeFull, long partials, Map<String, String> groups, Map<String, String> java) {
        Text.write(STAMP, JsonValue.obj("made_full", madeFull, "partials", partials, "groups", groups, "java", java).toString() + "\n");
    }

    /** {bare file name: hash} of the studio's Java files (the tests' own are not traced). */
    static Map<String, String> javaHashes(List<String> files) {
        Map<String, String> out = new TreeMap<>();
        for (String p : files) if (p.endsWith(".java") && !p.startsWith("archive/") && !AppFiles.isTestCode(p)) out.put(AppFiles.base(p), AppFiles.hash(p));
        return out;
    }

    /**
     * Groups to run again: new (not in the stamp), its test code changed, or a Java file it ran changed. changed gets the
     * names of the Java files that changed. A group the stamp knows that ran no studio code (test_map) has no trace lines
     * and is not stale for that (2026-12-16: it was, so every check asked for a rebuild).
     */
    public static List<String> stale(Map<Key, TreeSet<Integer>> trace, JsonValue stamp, List<String> groups, Map<String, String> groupHashes,
                              Map<String, String> javaHashes, Set<String> changed) {
        javaHashes.forEach((f, h) -> {
            if (!stamp.get("java").opt(f).is(h)) changed.add(f);
        });
        Map<String, Set<String>> ran = new LinkedHashMap<>();
        trace.keySet().forEach(k -> ran.computeIfAbsent(k.group(), g -> new TreeSet<>()).add(k.file()));
        return groups.stream().filter(g -> !stamp.get("groups").opt(g).is(groupHashes.get(g))
                || ran.containsKey(g) && !Collections.disjoint(ran.get(g), changed)).toList();
    }

    /** The old trace with the re-run groups replaced (and a changed Java file's start-up lines); vanished groups dropped. */
    public static Map<Key, TreeSet<Integer>> merge(Map<Key, TreeSet<Integer>> old, Map<Key, TreeSet<Integer>> now, Set<String> only, Set<String> changed, List<String> groups) {
        Map<Key, TreeSet<Integer>> keep = new TreeMap<>();
        old.forEach((k, v) -> {
            if ((groups.contains(k.group()) && !only.contains(k.group())) || (k.group().startsWith("_") && !changed.contains(k.file()))) keep.put(k, v);
        });
        now.forEach((k, v) -> {
            if (only.contains(k.group()) || (k.group().startsWith("_") && changed.contains(k.file()))) keep.put(k, v);
        });
        return keep;
    }

    /** "no saved trace yet" when there is nothing to rebuild from (a full run is the only way), else null. */
    static String missing(JsonValue stamp) {
        return stamp == null || !Files.isRegularFile(FILE) ? "no saved trace yet" : null;
    }

    /** Why a full traced run is due (null when a partial one will do). */
    static String due(JsonValue stamp) {
        if (missing(stamp) != null) return missing(stamp);
        double days = (System.currentTimeMillis() / 1000.0 - stamp.dbl("made_full")) / 86400;
        if (days >= DAYS) return "the last full traced run was " + Math.round(days) + " days ago (every " + DAYS + " days)";
        if (stamp.num("partials") >= PARTIALS) return stamp.num("partials") + " partial rebuilds since the last full traced run (every " + PARTIALS + ")";
        return null;
    }

}
