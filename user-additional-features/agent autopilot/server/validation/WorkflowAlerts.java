package pixelstudios.addons.autopilot.validation;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What's wrong with a workflow (2026-12-19, owner: "an alerts system … which tells what issues the workflow has"), like a
 * video's warnings: each alert names its node and says how to fix it. "must" ones stop Run; "should" ones are notes.
 */
public final class WorkflowAlerts {
    private WorkflowAlerts() {}

    /** What the studio has, to check names against: installed tool groups, each group's mode, models set up, the owner's guides. */
    public record Env(Set<String> groups, Map<String, String> modes, Set<String> models, Set<String> guides) {}

    public static List<Map<String, Object>> check(Map<String, Object> w, Env env) {
        List<Map<String, Object>> out = new ArrayList<>();
        WorkflowGraph g = new WorkflowGraph(w);
        List<String> starts = g.starts();
        if (starts.isEmpty()) add(out, "must", "", "There is no Start node: add one, and link it to the first step.");
        if (starts.size() > 1) add(out, "must", starts.get(1), "There are " + starts.size() + " Start nodes: keep one.");
        // (2026-12-20) a workflow with no step did nothing when run, yet said it was ready
        if (g.nodes.values().stream().noneMatch(n -> Util.str(n, Keys.KIND).equals("step")))
            add(out, "must", starts.isEmpty() ? "" : starts.get(0), "There are no steps yet: press ＋ after Start to add the first one.");
        for (Map<String, Object> l : Util.maps(w.get(AutopilotKeys.LINKS)))
            if (!g.nodes.containsKey(Util.str(l, Keys.FROM)) || !g.nodes.containsKey(Util.str(l, Keys.TO)))
                add(out, "must", g.nodes.containsKey(Util.str(l, Keys.FROM)) ? Util.str(l, Keys.FROM) : "", "A link goes to or from a node that isn't there: delete it.");
        Map<String, Integer> names = new HashMap<>();
        for (Map<String, Object> n : g.nodes.values()) names.merge(Util.str(n, Keys.NAME).toLowerCase(java.util.Locale.ROOT), 1, Integer::sum);
        Set<String> reached = starts.isEmpty() ? Set.of() : g.after(starts.get(0));
        Set<String> loops = g.inLoops();
        Map<String, Integer> used = new HashMap<>();   // node>field → how many inputs read it
        for (Map<String, Object> n : g.nodes.values()) for (Map<String, Object> i : Util.maps(n.get(AutopilotKeys.INPUTS))) used.merge(Util.str(i, Keys.FROM) + ">" + Util.str(i, AutopilotKeys.FIELD), 1, Integer::sum);
        for (Map<String, Object> n : g.nodes.values()) {
            String id = Util.str(n, Keys.ID), kind = Util.str(n, Keys.KIND), nm = g.name(id);
            if (Util.str(n, Keys.NAME).isBlank()) add(out, "must", id, "A " + kind + " node has no name: name it.");
            else if (names.getOrDefault(Util.str(n, Keys.NAME).toLowerCase(java.util.Locale.ROOT), 0) > 1) add(out, "must", id, "Two nodes are called “" + nm + "”: steps read each other's output by name, so rename one.");
            if (!kind.equals("start") && !reached.contains(id)) add(out, "should", id, "Nothing leads to “" + nm + "”: link it from Start or an earlier step, or delete it.");
            if (loops.contains(id)) add(out, "must", id, "“" + nm + "” is in a loop: mark the link that goes back as a send-back (with how many times), or remove it.");
            if (kind.equals("step")) step(out, w, g, n, env, used);
            if (kind.equals("condition")) condition(out, w, g, n);
        }
        for (Map<String, Object> l : g.backs) {
            String other = Util.str(l, Keys.WHEN).equals("yes") ? "no" : "yes";
            if (Util.str(l, AutopilotKeys.AT_LIMIT).equals("go on") && g.out(Util.str(l, Keys.FROM)).stream().noneMatch(o -> Util.str(o, Keys.WHEN).equals(other)))
                add(out, "must", Util.str(l, Keys.FROM), "The send-back from “" + g.name(Util.str(l, Keys.FROM)) + "” goes on after its last time, but the condition's " + other + " way leads nowhere: link it.");
            if (!g.kind(Util.str(l, Keys.FROM)).equals("condition")) add(out, "must", Util.str(l, Keys.FROM), "The send-back from “" + g.name(Util.str(l, Keys.FROM)) + "” starts at a step: only a condition can send back (put one, such as “approved is no”, before it).");
            if (Util.num(l, Keys.MAX) < 1) add(out, "must", Util.str(l, Keys.FROM), "The send-back from “" + g.name(Util.str(l, Keys.FROM)) + "” to “" + g.name(Util.str(l, Keys.TO)) + "” has no limit: say how many times (1–5).");
            if (!g.before(Util.str(l, Keys.FROM)).contains(Util.str(l, Keys.TO))) add(out, "must", Util.str(l, Keys.FROM), "A send-back goes from “" + g.name(Util.str(l, Keys.FROM)) + "” to “" + g.name(Util.str(l, Keys.TO)) + "”, which doesn't come before it.");
        }
        return out;
    }

    private static void step(List<Map<String, Object>> out, Map<String, Object> w, WorkflowGraph g, Map<String, Object> n, Env env, Map<String, Integer> used) {
        String id = Util.str(n, Keys.ID), nm = g.name(id);
        if (Util.str(n, AutopilotKeys.INSTRUCTION).isBlank() && Util.list(n.get(AutopilotKeys.PROMPTS)).isEmpty())
            add(out, "must", id, "“" + nm + "” has no instruction: say what this step must do (or add its prompts).");
        List<Object> groups = Util.list(n.get(AutopilotKeys.GROUPS));
        boolean fresh = Util.truthy(n, AutopilotKeys.FRESH);
        if (groups.isEmpty() && !fresh) add(out, "must", id, "“" + nm + "” has no tools: pick the tool groups it may use (Reading the studio at least).");
        if (fresh && !groups.isEmpty()) add(out, "should", id, "“" + nm + "” reads with fresh eyes but has tools: it could look up what it shouldn't know. Untick its tool groups.");
        String oneByOne = Util.str(n, AutopilotKeys.ONE_BY_ONE);
        if (!oneByOne.isEmpty() && Util.maps(n.get(AutopilotKeys.INPUTS)).stream().noneMatch(i -> Util.str(i, AutopilotKeys.FIELD).equals(oneByOne)))
            add(out, "must", id, "“" + nm + "” reads " + oneByOne + " line by line, but that isn't one of its inputs: add it as an input, or choose another.");
        for (Object o : groups) {
            String gr = String.valueOf(o);
            if (!env.groups().contains(gr)) add(out, "should", id, "“" + nm + "” uses the tool group " + gr + ", which isn't installed in this studio (contact the app administrator).");
            else if ("never".equals(env.modes().get(gr))) add(out, "should", id, "“" + nm + "” uses the tool group " + gr + ", which is set to Never in Auto-pilot's Permissions: it can't use those tools.");
        }
        if ((groups.contains("building") || groups.contains("deleting")) && !Util.truthy(n, AutopilotKeys.PAUSE_BEFORE))
            add(out, "should", id, "“" + nm + "” can build or delete but doesn't wait for your OK first: turn on Pause before it.");
        for (Object m : Util.list(n.get(Keys.MODELS))) if (!env.models().contains(String.valueOf(m))) add(out, "should", id, "“" + nm + "” prefers the model " + m + ", which isn't set up (Connections → AI agents): the usual models are used.");
        for (Object gd : Util.list(n.get(Keys.GUIDES))) if (!env.guides().contains(String.valueOf(gd))) add(out, "should", id, "“" + nm + "” is given the guide " + gd + ", which doesn't exist any more.");
        List<Map<String, Object>> schema = Util.maps(n.get(Keys.OUTPUT));
        if (schema.isEmpty()) add(out, "should", id, "“" + nm + "” has no output: add the fields it hands to the next steps (ids, a yes/no, a short note).");
        List<String> seen = new ArrayList<>();
        for (Map<String, Object> f : schema) if (seen.contains(Util.str(f, Keys.NAME))) add(out, "must", id, "“" + nm + "” has two output fields called " + Util.str(f, Keys.NAME) + "."); else seen.add(Util.str(f, Keys.NAME));
        boolean anyAfter = !g.out(id).isEmpty() || g.backs.stream().anyMatch(l -> Util.str(l, Keys.TO).equals(id));
        for (Map<String, Object> f : schema) if (anyAfter && used.getOrDefault(id + ">" + Util.str(f, Keys.NAME), 0) == 0 && used.getOrDefault(id + ">*", 0) == 0 && !readByCondition(g, id, Util.str(f, Keys.NAME)))
            add(out, "should", id, "Nothing reads “" + nm + "”'s output " + Util.str(f, Keys.NAME) + ": a later step can take it as an input, or drop the field.");
        java.util.Set<String> before = g.before(id);
        for (Map<String, Object> i : Util.maps(n.get(AutopilotKeys.INPUTS))) {
            String from = Util.str(i, Keys.FROM), field = Util.str(i, AutopilotKeys.FIELD);
            if (!g.nodes.containsKey(from)) { add(out, "must", id, "“" + nm + "” takes an input from a node that isn't there: remove it."); continue; }
            if (!before.contains(from) && !Util.truthy(i, AutopilotKeys.OPTIONAL))
                add(out, "must", id, "“" + nm + "” needs " + g.name(from) + "." + field + ", but “" + g.name(from) + "” doesn't always run before it: link it earlier, or mark the input optional (for a send-back).");
            if (!field.equals("*") && !WorkflowGraph.fields(w, g.nodes.get(from)).contains(field))
                add(out, "must", id, "“" + nm + "” reads " + g.name(from) + "." + field + ", but “" + g.name(from) + "” has no such output field.");
        }
    }

    private static boolean readByCondition(WorkflowGraph g, String id, String field) {
        for (Map<String, Object> n : g.nodes.values()) if (Util.str(n, Keys.KIND).equals("condition") && Util.str(n, Keys.FROM).equals(id) && Util.str(n, AutopilotKeys.FIELD).equals(field)) return true;
        return false;
    }

    private static void condition(List<Map<String, Object>> out, Map<String, Object> w, WorkflowGraph g, Map<String, Object> n) {
        String id = Util.str(n, Keys.ID), nm = g.name(id), from = Util.str(n, Keys.FROM);
        if (from.isEmpty() || !g.nodes.containsKey(from)) add(out, "must", id, "The condition “" + nm + "” doesn't say which step's output it reads.");
        else {
            if (!g.before(id).contains(from)) add(out, "must", id, "The condition “" + nm + "” reads “" + g.name(from) + "”, which doesn't come before it.");
            if (!WorkflowGraph.fields(w, g.nodes.get(from)).contains(Util.str(n, AutopilotKeys.FIELD))) add(out, "must", id, "The condition “" + nm + "” reads a field “" + g.name(from) + "” doesn't output: pick one of " + WorkflowGraph.fields(w, g.nodes.get(from)) + ".");
        }
        boolean yes = false, no = false;
        for (Map<String, Object> l : Util.maps(w.get(AutopilotKeys.LINKS))) if (Util.str(l, Keys.FROM).equals(id)) {
            if (Util.str(l, Keys.WHEN).equals("yes")) yes = true;
            else if (Util.str(l, Keys.WHEN).equals("no")) no = true;
            else add(out, "must", id, "A link from the condition “" + nm + "” isn't marked yes or no: click it to choose.");
        }
        if (!yes) add(out, "must", id, "The condition “" + nm + "” has no yes link: link where to go when it's true.");
        if (!no) add(out, "should", id, "The condition “" + nm + "” has no no link: when it's false the run ends there.");
    }

    private static void add(List<Map<String, Object>> out, String level, String node, String text) {
        out.add(Util.obj(AutopilotKeys.LEVEL, level, AutopilotKeys.NODE, node, Keys.TEXT, text));
    }

    public static boolean blocking(List<Map<String, Object>> alerts) { return alerts.stream().anyMatch(a -> Util.str(a, AutopilotKeys.LEVEL).equals("must")); }
}
