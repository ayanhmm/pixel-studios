package testsupport.runner.map;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * build/test-stamp.json: a hash of every file (and of every Java method) as it was at the last passing run.
 * --changed compares against it, no git needed.
 */
public final class Stamp {
    private Stamp() {}

    private static final Path FILE = TestEnvironment.ROOT.resolve("build/test-stamp.json");
    /** Mostly the mapped groups, the whole suite once in a while (owner, 2026-12-09). */
    private static final int DAYS = 7, RUNS = 10;

    public static JsonValue read() {
        try {
            return Text.json(FILE);
        } catch (AssertionError | IllegalArgumentException none) {
            return null;
        }
    }

    /** Hashes of these files (and their Java methods), on top of an older stamp. */
    public static JsonValue make(List<String> paths, JsonValue old) {
        JsonValue st = old != null ? old.copy() : JsonValue.obj("files", JsonValue.obj(), "java", JsonValue.obj());
        JsonValue files = st.get("files").copy(), java = st.get("java").copy();
        for (String p : paths) {
            if (AppFiles.there(p)) {
                files.put(p, AppFiles.hash(p));
                if (p.endsWith(".java")) java.put(p, AppFiles.methodHashes(p));
            } else {
                if (files.has(p)) files.remove(p);
                if (java.has(p)) java.remove(p);
            }
        }
        return st.put("files", files).put("java", java);
    }

    /** Keep the stamp, with when the whole suite last passed and how many --changed runs since. */
    public static void save(JsonValue st, boolean wasFull, boolean counted) {
        JsonValue old = read();
        JsonValue before = old == null ? JsonValue.obj() : old;
        st.put("last_full", wasFull ? (Object) (System.currentTimeMillis() / 1000.0) : before.opt("last_full"));
        long runs = before.opt("changed_runs").isNull() ? 0 : before.num("changed_runs");
        st.put("changed_runs", wasFull ? 0 : runs + (counted ? 1 : 0));
        Text.write(FILE, st.toString());
    }

    /** Why the whole suite is due (null when it isn't). */
    public static String fullDue(JsonValue stamp) {
        if (!stamp.truthy("last_full")) return "no full pass on record yet";
        double days = (System.currentTimeMillis() / 1000.0 - stamp.dbl("last_full")) / 86400;
        long runs = stamp.opt("changed_runs").isNull() ? 0 : stamp.num("changed_runs");
        if (days >= DAYS) return "the last full pass was " + Math.round(days) + " days ago (every " + DAYS + " days)";
        if (runs >= RUNS) return runs + " --changed runs since the last full pass (every " + RUNS + " runs)";
        return null;
    }

    /** Files added, changed or deleted since the stamp. */
    public static List<String> changedSince(JsonValue stamp) {
        List<String> now = AppFiles.tracked();
        JsonValue files = stamp.get("files");
        List<String> out = new ArrayList<>(now.stream().filter(p -> !files.opt(p).is(AppFiles.hash(p))).toList());
        Set<String> there = Set.copyOf(now);
        for (String p : files.keys()) if (!there.contains(p)) out.add(p);
        Collections.sort(out);
        return out;
    }
}
