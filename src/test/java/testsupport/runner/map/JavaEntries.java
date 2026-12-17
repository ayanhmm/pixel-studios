package testsupport.runner.map;

import testsupport.helpers.JsonValue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** The map's Java part: every method each group ran. A method that runs while the studio starts (or stops) maps to everything. */
final class JavaEntries {
    /** path → its map entry. */
    final Map<String, JsonValue> entries = new LinkedHashMap<>();
    /** path → {method key: ALL or the groups}. */
    final Map<String, JsonValue> methods = new TreeMap<>();
    /** Bare file name → path. */
    final Map<String, String> java = new LinkedHashMap<>();
    private final List<Text> texts = new ArrayList<>();

    /** One method's code without comments. */
    private record Text(String path, String key, String code) {}

    static JavaEntries of(List<String> groups, List<String> files, Map<SavedTrace.Key, TreeSet<Integer>> trace, List<String> core) {
        JavaEntries out = new JavaEntries();
        for (String p : files)   // not the old tests: files go by bare name, so a copy there would hide the studio's own
            if (p.endsWith(".java") && !core.contains(p) && !p.startsWith("archive/")) out.java.put(AppFiles.base(p), p);
        Map<String, Map<String, JavaMethods.Part>> parts = new LinkedHashMap<>();
        for (String p : out.java.values()) parts.put(p, JavaMethods.of(AppFiles.read(p)));

        Map<String, Map<String, Set<String>>> ran = new LinkedHashMap<>();   // path → key → groups
        Map<String, Set<String>> startup = new LinkedHashMap<>();            // path → keys that run at start-up
        new TreeMap<>(trace).forEach((k, lines) -> {
            String p = out.java.get(k.file());
            if (p == null || k.group().equals("_ready")) return;   // _ready: the runner's "up yet?" requests during start-up
            for (int line : lines) {
                String key = JavaMethods.at(parts.get(p), line);
                Set<String> slot = ran.computeIfAbsent(p, x -> new TreeMap<>()).computeIfAbsent(key, x -> new LinkedHashSet<>());
                if (k.group().startsWith("_")) startup.computeIfAbsent(p, x -> new TreeSet<>()).add(key);
                else slot.add(k.group());
            }
        });

        for (String p : out.java.values()) {
            if (Rules.NOT_TESTED.containsKey(p)) {
                out.entries.put(p, JsonValue.obj("how", "none", "why", Rules.NOT_TESTED.get(p)));
                continue;
            }
            JsonValue per = JsonValue.obj();
            Set<String> all = new LinkedHashSet<>();
            ran.getOrDefault(p, Map.of()).forEach((key, gs) -> {
                if (startup.getOrDefault(p, Set.of()).contains(key)) {
                    per.put(key, TestMap.ALL);
                } else {
                    List<String> sorted = inOrder(gs, groups);
                    per.put(key, sorted);
                    all.addAll(sorted);
                }
            });
            out.methods.put(p, per);   // core files too: other files' "who reads it"
            List<String> gs = inOrder(all, groups);
            if (Rules.isCoreJava(p))
                out.entries.put(p, JsonValue.obj("how", "smoke", "groups", Rules.SMOKE.stream().filter(groups::contains).toList(), "why", "a shared core file: the smoke set"));
            else if (!gs.isEmpty())
                out.entries.put(p, JsonValue.obj("how", "traced", "groups", gs));
            else
                out.entries.put(p, JsonValue.obj("how", "everything", "why", "only runs while the studio starts, or no test runs it"));
        }
        for (String p : out.java.values()) {
            List<String> code = JavaMethods.blank(AppFiles.read(p), true).lines().toList();
            parts.get(p).forEach((key, part) -> {
                if (!key.equals(JavaMethods.BODY)) out.texts.add(new Text(p, key, String.join("\n", code.subList(part.first() - 1, Math.min(part.last(), code.size())))));
            });
        }
        return out;
    }

    static List<String> inOrder(Set<String> gs, List<String> groups) {
        return gs.stream().filter(groups::contains).sorted(Comparator.comparingInt(groups::indexOf)).toList();
    }

    /** Who names something: the groups, and whether a start-up method does. */
    record Named(boolean startup, Set<String> groups) {}

    /**
     * The groups that run the methods naming this; everything if one runs at start-up (for documents: only if nothing
     * else names it, since a start-up method that names a document mostly just builds its path).
     */
    Named naming(String token, boolean document) {
        Set<String> out = new LinkedHashSet<>();
        boolean startup = false;
        for (Text t : texts) {
            if (!t.code().contains(token)) continue;
            JsonValue v = methods.containsKey(t.path()) ? methods.get(t.path()).opt(t.key()) : JsonValue.NULL;
            if (v.is(TestMap.ALL)) startup = true;
            else if (v.isList()) out.addAll(v.strs());
        }
        boolean all = startup && !(document && !out.isEmpty());
        return new Named(all, all ? Set.of() : out);
    }
}
