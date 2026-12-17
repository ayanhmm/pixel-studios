package testsupport.runner.map;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Builds src/test/test-map/test-map.json (and test-map-methods.json): which test groups to run for which changed file.
 *
 *     src/test/run.sh --make-map                    # re-runs (traced) only the groups whose test code or Java changed since the
 *                                                # saved trace (src/test/test-map/test-trace.tsv), merges them in, writes the map; a full
 *                                                # traced run the first time, every 14 days and after 10 partial rebuilds
 *     src/test/run.sh --make-map --full             # a full traced run now
 *     src/test/run.sh --make-map --partial          # only the stale groups, even when a full run is due (GitHub's map job on a
 *                                                # PR whose number is not a multiple of 5; those PRs do --full)
 *     src/test/run.sh --make-map --trace F          # writes the map from a trace made earlier (--adopt also saves it)
 *     src/test/run.sh --make-map --check            # only says whether the map needs a rebuild (exit 0: up to date, 2: it
 *                                                # does); writes nothing and runs no group (GitHub's map job asks this first)
 *
 * Run it on a copy of the app, like the tests (it takes about as long as a full run, a little more). Rebuild the map
 * after adding a test group or a source file; src/test/run.sh --changed says when the map is out of date.
 *
 * Off a Mac (GitHub's Linux map job, 2026-12-16) the Mac-only groups (Order.MAC_ONLY) cannot run, so they keep the lines
 * of their last trace, keep their old stamp (a Mac rebuild then still sees them as stale) and never count as stale here.
 */
public final class MakeMap {
    private MakeMap() {}

    public static void run(List<String> groups, List<String> args) throws IOException, InterruptedException {
        run(groups, Set.of(), args);
    }

    /** notHere: groups that cannot run on this machine (the Mac-only ones off a Mac); their saved trace is kept as it is. */
    public static void run(List<String> groups, Set<String> notHere, List<String> args) throws IOException, InterruptedException {
        String given = null;
        boolean adopt = false, full = false, check = false, partial = false;
        for (int i = 0; i < args.size(); i++) {
            switch (args.get(i)) {
                case "--trace" -> given = args.get(++i);
                case "--adopt" -> adopt = true;
                case "--full" -> full = true;
                case "--check" -> check = true;
                case "--partial" -> partial = true;
                default -> {
                    System.err.println("Unknown option " + args.get(i));
                    System.exit(1);
                }
            }
        }
        Map<String, String> sources = GroupSources.of(groups), groupHashes = new LinkedHashMap<>();
        sources.forEach((g, s) -> groupHashes.put(g, JavaMethods.hash(s)));
        Map<String, String> javaHashes = SavedTrace.javaHashes(AppFiles.tracked());
        JsonValue stamp = SavedTrace.readStamp();
        if (stamp != null)   // a group that can't run here keeps the hash it was traced with
            for (String g : notHere) {
                JsonValue was = stamp.get("groups").opt(g);
                if (was.isNull()) groupHashes.remove(g);
                else groupHashes.put(g, was.str());
            }
        if (check) {
            List<String> why = whyRebuild(groups, groupHashes, javaHashes, stamp, notHere);
            if (why.isEmpty()) System.out.println("the test map is up to date");
            else System.out.println("the test map needs a rebuild:\n" + String.join("\n", why.stream().map(x -> "  - " + x).toList()));
            System.exit(why.isEmpty() ? 0 : 2);
        }
        double now = System.currentTimeMillis() / 1000.0;
        Map<SavedTrace.Key, TreeSet<Integer>> trace;
        if (given != null) {
            trace = SavedTrace.read(Text.read(Path.of(given).toAbsolutePath()));
            if (adopt) {
                SavedTrace.write(trace);
                SavedTrace.writeStamp(now, 0, groupHashes, javaHashes);
                System.out.println("adopted " + given + " as src/test/test-map/test-trace.tsv");
            }
        } else {
            String why = full ? "--full" : partial ? SavedTrace.missing(stamp) : SavedTrace.due(stamp);
            Path raw = TestEnvironment.ROOT.resolve("build/test-trace.tsv");
            Files.createDirectories(raw.getParent());
            double made;
            long partials;
            if (why != null) {
                System.out.println("full traced run (" + why + ")");
                traced(raw, List.of());
                Map<SavedTrace.Key, TreeSet<Integer>> fresh = SavedTrace.read(Text.read(raw));
                if (!notHere.isEmpty() && Files.isRegularFile(SavedTrace.FILE))   // they were skipped: keep their last lines
                    SavedTrace.read(Text.read(SavedTrace.FILE)).forEach((k, v) -> {
                        if (notHere.contains(k.group())) fresh.put(k, v);
                    });
                trace = fresh;
                made = now;
                partials = 0;
            } else {
                Map<SavedTrace.Key, TreeSet<Integer>> old = SavedTrace.read(Text.read(SavedTrace.FILE));
                Set<String> changed = new TreeSet<>();
                List<String> stale = SavedTrace.stale(old, stamp, groups, groupHashes, javaHashes, changed).stream().filter(g -> !notHere.contains(g)).toList();
                made = stamp.dbl("made_full");
                partials = stamp.num("partials");
                if (!stale.isEmpty()) {
                    System.out.println(stale.size() + " of " + groups.size() + " groups need a new trace: "
                            + String.join(", ", stale.subList(0, Math.min(12, stale.size()))) + (stale.size() > 12 ? " …" : ""));
                    traced(raw, stale);
                    trace = SavedTrace.merge(old, SavedTrace.read(Text.read(raw)), Set.copyOf(stale), changed, groups);
                    partials++;
                } else {
                    System.out.println("the saved trace is up to date: no group to run again");
                    trace = SavedTrace.merge(old, new TreeMap<>(), Set.of(), Set.of(), groups);
                }
            }
            SavedTrace.write(trace);
            SavedTrace.writeStamp(made, partials, groupHashes, javaHashes);
        }
        write(groups, sources, trace);
    }

    /**
     * Why the map needs a rebuild (empty when it is up to date): no saved trace, groups whose test code or traced Java
     * changed, or what TestMap.check finds (a new group, a file with no entry). A full run that is merely due (14 days,
     * 10 partials) is not a reason by itself: the next rebuild does it.
     */
    public static List<String> whyRebuild(List<String> groups, Map<String, String> groupHashes, Map<String, String> javaHashes, JsonValue stamp) {
        return whyRebuild(groups, groupHashes, javaHashes, stamp, Set.of());
    }

    /** The same, leaving out groups that cannot run here (notHere): a rebuild here could not trace them anyway. */
    public static List<String> whyRebuild(List<String> groups, Map<String, String> groupHashes, Map<String, String> javaHashes, JsonValue stamp, Set<String> notHere) {
        List<String> why = new ArrayList<>();
        if (stamp == null || !Files.isRegularFile(SavedTrace.FILE)) why.add("no saved trace yet");
        else {
            List<String> stale = SavedTrace.stale(SavedTrace.read(Text.read(SavedTrace.FILE)), stamp, groups, groupHashes, javaHashes, new TreeSet<>())
                    .stream().filter(g -> !notHere.contains(g)).toList();
            if (!stale.isEmpty()) why.add(stale.size() + " groups need a new trace: " + String.join(", ", stale.subList(0, Math.min(12, stale.size()))) + (stale.size() > 12 ? " …" : ""));
        }
        try {
            for (String x : TestMap.check(TestMap.load(), groups, AppFiles.tracked()))
                if (notHere.stream().noneMatch(g -> x.equals("no map entry names group " + g))) why.add(x);
        } catch (AssertionError | RuntimeException unreadable) {
            why.add("the map can't be read: " + unreadable.getMessage());
        }
        return why;
    }

    /** The whole suite once (or just the groups named), with every test server reporting to the tracer. */
    private static void traced(Path out, List<String> only) throws IOException, InterruptedException {
        int jdwp = Programs.freePort(), control = Programs.freePort();
        ProcessBuilder tracer = Programs.builder("java", "-cp", System.getProperty("java.class.path"), MapTracer.class.getName(), jdwp, control, out).redirectErrorStream(true);
        tracer.environment().remove("JDK_JAVA_OPTIONS");
        Process t = tracer.start();
        BufferedReader said = new BufferedReader(new InputStreamReader(t.getInputStream(), StandardCharsets.UTF_8));
        String first = said.readLine();
        if (first == null || !first.strip().equals("LISTENING")) {
            System.err.println("The tracer did not start:\n" + first);
            System.exit(1);
        }
        long t0 = System.currentTimeMillis();
        ProcessBuilder suite = Programs.builder(TestEnvironment.ROOT.resolve("src/test/run.sh"), only).inheritIO();
        suite.environment().remove("JDK_JAVA_OPTIONS");
        suite.environment().put("PIXEL_STUDIOS_TEST_TRACE", jdwp + "," + control);
        int code = suite.start().waitFor();
        t.waitFor(60, java.util.concurrent.TimeUnit.SECONDS);
        System.out.println("(traced run" + (only.isEmpty() ? "" : " of " + only.size() + " groups") + ": " + (System.currentTimeMillis() - t0) / 1000 + "s)");
        if (code != 0) {
            System.out.println("Some groups failed: fix them, then run this again (the saved trace is untouched).");
            System.exit(1);
        }
    }

    private static void write(List<String> groups, Map<String, String> sources, Map<SavedTrace.Key, TreeSet<Integer>> trace) {
        List<String> files = AppFiles.tracked();   // read now: the saved trace is a file too
        List<String> core = Rules.core(files);
        JavaEntries java = JavaEntries.of(groups, files, trace, core);
        Map<String, JsonValue> entries = new TreeMap<>(java.entries);
        OtherEntries.add(entries, groups, files, sources, java, core);

        JsonValue m = JsonValue.obj("about", "Which test groups run for which changed file. Made by src/test/run.sh --make-map from a traced run of the "
                        + "whole suite; read by src/test/run.sh --changed. Do not edit by hand: rebuild it.",
                "made", LocalDate.now().toString(), "groups", groups, "run_everything", core, "patterns", Rules.patterns());
        List<String> lines = new ArrayList<>(List.of("{"));
        for (String k : m.keys()) lines.add("  " + JsonValue.of(k) + ": " + m.get(k) + ",");
        lines.add("  \"files\": {");
        lines.add(String.join(",\n", entries.entrySet().stream().map(e -> "    " + JsonValue.of(e.getKey()) + ": " + e.getValue()).toList()));
        lines.add("  }");
        lines.add("}");
        Text.write(TestEnvironment.ROOT.resolve("src/test/test-map/test-map.json"), String.join("\n", lines) + "\n");
        Text.write(TestEnvironment.ROOT.resolve("src/test/test-map/test-map-methods.json"),
                "{\n" + String.join(",\n", java.methods.entrySet().stream().map(e -> "  " + JsonValue.of(e.getKey()) + ": " + e.getValue()).toList()) + "\n}\n");
        m.put("files", entries).put("methods", java.methods);
        Map<String, Integer> hows = new TreeMap<>();
        entries.values().forEach(e -> hows.merge(e.str("how"), 1, Integer::sum));
        System.out.println("src/test/test-map/test-map.json: " + entries.size() + " files (" + String.join(", ", hows.entrySet().stream().map(e -> e.getValue() + " " + e.getKey()).toList())
                + "), " + core.size() + " core files run everything; " + java.methods.values().stream().mapToInt(JsonValue::size).sum() + " Java methods mapped.");
        for (String x : TestMap.check(m, groups, files)) System.out.println("  ! " + x);
    }
}
