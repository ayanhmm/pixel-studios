package testsupport.runner.map;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The map's other files go to the groups that read them: the groups whose test code names them, the groups that ran a
 * Java method that names them, the add-on's own groups for an add-on's files, page_checks for page files (only the page
 * checks run the page's JavaScript). Start-up data maps to everything; the local model hosts no test runs map to
 * "check by hand".
 */
final class OtherEntries {
    private final List<String> groups, files;
    private final Map<String, String> sources;
    private final JavaEntries java;
    private final Map<String, List<String>> names = new LinkedHashMap<>();
    private final Map<String, Set<String>> addonGroups = new LinkedHashMap<>();

    private OtherEntries(List<String> groups, List<String> files, Map<String, String> sources, JavaEntries java) {
        this.groups = groups;
        this.files = files;
        this.sources = sources;
        this.java = java;
        for (String p : files) names.computeIfAbsent(AppFiles.base(p), k -> new ArrayList<>()).add(p);
        findAddons();
    }

    static void add(Map<String, JsonValue> entries, List<String> groups, List<String> files, Map<String, String> sources, JavaEntries java, List<String> core) {
        OtherEntries o = new OtherEntries(groups, files, sources, java);
        for (String p : files) {
            if (p.endsWith(".java") || core.contains(p)) continue;
            JsonValue e = o.entry(p);
            if (e != null) entries.put(p, e);   // null: a pattern covers it
        }
    }

    /** Each add-on folder (longest first) and the groups that use it. */
    private void findAddons() {
        List<String> folders = files.stream().filter(p -> p.endsWith("/addon.json")).map(p -> p.substring(0, p.lastIndexOf('/')))
                .sorted(Comparator.comparingInt(String::length).reversed()).toList();
        for (String u : folders) {
            JsonValue meta = Text.json(TestEnvironment.ROOT.resolve(u).resolve("addon.json"));
            Set<String> tokens = new LinkedHashSet<>(List.of(AppFiles.base(u)));
            if (meta.truthy("id")) tokens.add(meta.str("id"));
            Set<String> gs = new LinkedHashSet<>();
            for (String g : groups)
                for (String t : tokens)
                    if (sources.get(g).contains("\"" + t + "\"") || sources.get(g).contains("/" + t + "/") || sources.get(g).contains("'" + t + "'")) gs.add(g);
            for (String jp : java.java.values()) {   // its own Java code
                if (!jp.startsWith(u + "/") || !java.entries.containsKey(jp) || !java.entries.get(jp).str("how").equals("traced")) continue;
                for (JsonValue v : java.methods.get(jp).values()) if (v.isList() && v.size() < groups.size() / 3.0) gs.addAll(v.strs());
            }
            addonGroups.put(u, gs);
        }
    }

    private String token(String p) {
        if (names.get(AppFiles.base(p)).size() == 1) return AppFiles.base(p);
        String[] parts = p.split("/");
        return parts.length < 2 ? p : parts[parts.length - 2] + "/" + parts[parts.length - 1];
    }

    private Set<String> fromTests(String token) {
        Set<String> out = new LinkedHashSet<>();
        for (String g : groups) if (sources.get(g).contains(token)) out.add(g);
        return out;
    }

    private JsonValue named(Set<String> gs, String why) { return JsonValue.obj("how", "named", "groups", JavaEntries.inOrder(gs, groups), "why", why); }

    private JsonValue entry(String p) {
        if (Rules.NOT_TESTED.containsKey(p)) return JsonValue.obj("how", "none", "why", Rules.NOT_TESTED.get(p));
        if (Rules.patterns().keys().stream().anyMatch(pat -> TestMap.matches(p, pat))) {
            if (p.startsWith("archive/")) return null;
            Set<String> gs = fromTests(token(p));
            boolean sample = p.startsWith("user-additional-features/locally hosted models/samples/");
            if (!gs.isEmpty() && !sample && p.startsWith("user-additional-features/locally hosted models/user-accessible-models/")) return named(gs, "the groups whose tests read it");
            if (sample) {   // read only when a model is tried, by the code that names the folder
                JavaEntries.Named n = java.naming("LocalModels.samples()", false);
                if (!n.startup() && !n.groups().isEmpty()) {
                    gs.addAll(n.groups());
                    return named(gs, "the groups that run the code that reads the samples");
                }
            }
            return null;
        }
        Set<String> why = new LinkedHashSet<>();
        Set<String> gs = fromTests(token(p));
        if (!gs.isEmpty()) why.add("the tests name it");
        boolean doc = Rules.isDocument(p);
        JavaEntries.Named j = java.naming(AppFiles.base(p), doc);   // the code names a file by its bare name (an add-on's README.md, every addon.json)
        Set<String> read = new LinkedHashSet<>(j.groups());
        if (doc && !j.startup() && p.contains("/")) {   // a document can be read with its whole folder (the agents' docs)
            String[] parts = p.split("/");
            JavaEntries.Named folder = java.naming("\"" + parts[parts.length - 2] + "\"", true);
            if (!folder.startup()) read.addAll(folder.groups());
        }
        if (j.startup()) return JsonValue.obj("how", "everything", "why", "the studio reads it while it starts");
        if (!read.isEmpty()) {
            gs.addAll(read);
            why.add("the groups that run the code that reads it");
        }
        if (p.endsWith(".py") && p.contains("/tools/")) {   // a tool's own helper module
            String stem = AppFiles.base(p).replaceFirst("\\.py$", "");
            for (String q : files) {
                if (q.equals(p) || !q.endsWith(".py") || Text.search("(?m)^\\s*(from|import)\\s+" + Pattern.quote(stem) + "\\b", AppFiles.read(q)) == null) continue;
                gs.addAll(fromTests(token(q)));
                gs.addAll(java.naming(token(q), false).groups());
                why.add("the groups that run " + AppFiles.base(q));
            }
        }
        if (p.startsWith("static/") || p.startsWith("src/test/frontend/") || p.contains("/page/")) {
            gs.add("page_checks");
            why.add("page files: the page checks run them");
            if (p.equals("static/intro.html")) gs.add("rv_intro");
        }
        if (p.endsWith("start.sh") || p.endsWith("addon.json")) {
            gs.addAll(fromTests("start.sh"));
            why.add("the groups that start add-ons on their own");
        }
        String addon = addonGroups.keySet().stream().filter(u -> p.startsWith(u + "/")).findFirst().orElse(null);
        if (addon != null && gs.isEmpty() && !doc) {
            gs.addAll(addonGroups.get(addon));
            why.add("the groups that use the " + AppFiles.base(addon) + " add-on");
        }
        if (!gs.isEmpty()) return named(gs, String.join("; ", why));
        if (doc || (p.matches(".*\\.(png|svg|jpg|ico)") && !p.startsWith("static/"))) return JsonValue.obj("how", "none", "why", "a document or picture no test reads");
        return JsonValue.obj("how", "everything", "why", "no test or code names it, so nothing narrower is safe");
    }
}
