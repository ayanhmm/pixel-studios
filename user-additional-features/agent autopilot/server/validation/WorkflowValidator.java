package pixelstudios.addons.autopilot.validation;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A workflow as the page or Auto-pilot sends it, cleaned (2026-12-19): only known fields, in their types and sizes. A field
 * that is wrong in shape is refused with what to change; a workflow that is well-formed but not ready (a step with no
 * instruction, a link to a node that isn't there) is kept, and its alerts say what to fix (WorkflowAlerts).
 */
public final class WorkflowValidator {
    private WorkflowValidator() {}

    public static final List<String> KINDS = List.of("start", "step", "condition");
    public static final List<String> TYPES = List.of("text", "number", "boolean", "list", "id");
    public static final List<String> OPS = List.of("is", "is_not", "contains", "more_than", "less_than", "is_empty", "not_empty");
    static final int MOST_NODES = 60, MOST_LINKS = 200;

    /** The fields of a new or changed workflow, on top of what it was (was may be empty). */
    public static Map<String, Object> clean(Map<String, Object> b, Map<String, Object> was) {
        Map<String, Object> w = new LinkedHashMap<>(was);
        if (b.containsKey(Keys.NAME) || !w.containsKey(Keys.NAME)) {
            String name = Util.str(b, Keys.NAME).strip().replaceAll("\\s+", " ");
            if (name.isEmpty()) throw new IllegalArgumentException("Give the workflow a name.");
            w.put(Keys.NAME, Util.cut(name, 80));
        }
        if (b.containsKey(Keys.DESCRIPTION)) w.put(Keys.DESCRIPTION, text(b, Keys.DESCRIPTION, 2000));
        if (b.containsKey(Keys.TAGS)) {
            Set<String> tags = new LinkedHashSet<>();
            for (Object t : Util.list(b.get(Keys.TAGS))) { String s = String.valueOf(t).strip().toLowerCase(java.util.Locale.ROOT); if (!s.isEmpty() && tags.size() < 20) tags.add(Util.cut(s, 40)); }
            w.put(Keys.TAGS, new ArrayList<Object>(tags));
        }
        if (b.containsKey(AutopilotKeys.INPUTS)) w.put(AutopilotKeys.INPUTS, fields(Util.list(b.get(AutopilotKeys.INPUTS)), "inputs"));
        if (b.containsKey(AutopilotKeys.NODES)) w.put(AutopilotKeys.NODES, nodes(Util.list(b.get(AutopilotKeys.NODES))));
        if (b.containsKey(AutopilotKeys.LINKS)) w.put(AutopilotKeys.LINKS, links(Util.list(b.get(AutopilotKeys.LINKS))));
        if (!(w.get(AutopilotKeys.NODES) instanceof List<?>)) w.put(AutopilotKeys.NODES, new ArrayList<>(List.of(Util.obj(Keys.ID, "n1", Keys.KIND, "start", Keys.NAME, "Start", Keys.X, 60L, Keys.Y, 160L))));
        if (!(w.get(AutopilotKeys.LINKS) instanceof List<?>)) w.put(AutopilotKeys.LINKS, new ArrayList<>());
        if (!(w.get(AutopilotKeys.INPUTS) instanceof List<?>)) w.put(AutopilotKeys.INPUTS, new ArrayList<>());
        if (!(w.get(Keys.TAGS) instanceof List<?>)) w.put(Keys.TAGS, new ArrayList<>());
        if (!w.containsKey(Keys.DESCRIPTION)) w.put(Keys.DESCRIPTION, "");
        return w;
    }

    private static String text(Map<String, Object> m, String k, int most) {
        String s = Util.str(m, k).strip();
        if (s.length() > most) throw new IllegalArgumentException(k + " is too long (over " + most + " characters).");
        return s;
    }

    /** Output fields (and a workflow's inputs): {name, type, required, description}. */
    static List<Object> fields(List<Object> in, String what) {
        if (in.size() > 20) throw new IllegalArgumentException(what + ": at most 20 fields.");
        List<Object> out = new ArrayList<>();
        for (Object o : in) {
            if (!(o instanceof Map<?, ?>)) throw new IllegalArgumentException(what + ": each field is an object {name, type, required, description}.");
            Map<String, Object> f = Util.map(o);
            String name = Util.str(f, Keys.NAME).strip();
            if (!name.matches("[a-z][a-z0-9_]{0,39}")) throw new IllegalArgumentException(what + ": a field's name is small letters, digits and _ (starting with a letter), not “" + Util.cut(name, 40) + "”.");
            String type = Util.str(f, Keys.TYPE).isBlank() ? "text" : Util.str(f, Keys.TYPE);
            if (type.equals("yes/no")) type = "boolean";
            if (!TYPES.contains(type)) throw new IllegalArgumentException(what + ": a field's type is one of " + TYPES + ", not “" + Util.cut(type, 20) + "”.");
            out.add(Util.obj(Keys.NAME, name, Keys.TYPE, type, AutopilotKeys.REQUIRED, !Boolean.FALSE.equals(f.get(AutopilotKeys.REQUIRED)), Keys.DESCRIPTION, text(f, Keys.DESCRIPTION, 300)));
        }
        return out;
    }

    static List<Object> nodes(List<Object> in) {
        if (in.size() > MOST_NODES) throw new IllegalArgumentException("A workflow has at most " + MOST_NODES + " nodes.");
        List<Object> out = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        for (Object o : in) {
            if (!(o instanceof Map<?, ?>)) throw new IllegalArgumentException("Each node is an object.");
            Map<String, Object> n = Util.map(o);
            String id = Util.str(n, Keys.ID).strip(), kind = Util.str(n, Keys.KIND).strip();
            if (!id.matches("n[a-z0-9]{1,12}")) throw new IllegalArgumentException("A node's id is n and up to 12 small letters or digits (n1, n2a7), not “" + Util.cut(id, 20) + "”.");
            if (!ids.add(id)) throw new IllegalArgumentException("Two nodes have the id " + id + ".");
            if (!KINDS.contains(kind)) throw new IllegalArgumentException("Node " + id + ": its kind is start, step or condition.");
            Map<String, Object> c = Util.obj(Keys.ID, id, Keys.KIND, kind, Keys.NAME, Util.cut(Util.str(n, Keys.NAME).strip().replaceAll("\\s+", " "), 60),
                    Keys.X, (long) Math.max(0, Math.min(20_000, Util.num(n, Keys.X))), Keys.Y, (long) Math.max(0, Math.min(20_000, Util.num(n, Keys.Y))));
            if (kind.equals("step")) step(n, c);
            if (kind.equals("condition")) {
                c.put(Keys.FROM, Util.cut(Util.str(n, Keys.FROM).strip(), 20));
                c.put(AutopilotKeys.FIELD, Util.cut(Util.str(n, AutopilotKeys.FIELD).strip(), 40));
                String op = Util.str(n, AutopilotKeys.OP).isBlank() ? "is" : Util.str(n, AutopilotKeys.OP);
                if (!OPS.contains(op)) throw new IllegalArgumentException("Node " + id + ": the comparison is one of " + OPS + ".");
                c.put(AutopilotKeys.OP, op);
                c.put(Keys.VALUE, Util.cut(Util.str(n, Keys.VALUE), 200));
            }
            out.add(c);
        }
        return out;
    }

    private static void step(Map<String, Object> n, Map<String, Object> c) {
        String id = Util.str(c, Keys.ID);
        c.put(AutopilotKeys.INSTRUCTION, text(n, AutopilotKeys.INSTRUCTION, 8000));
        // (2026-12-20, owner: "add a prompts tab - to allow user to also add step wise prompts") optional, in order; a workflow
        // saved before this has none, and an empty one is left out so older files stay as they were
        List<Object> prompts = new ArrayList<>();
        for (Object o : Util.list(n.get(AutopilotKeys.PROMPTS))) {
            String s = String.valueOf(o == null ? "" : o).strip();
            if (s.length() > 4000) throw new IllegalArgumentException("Node " + id + ": a prompt is too long (over 4000 characters).");
            if (!s.isEmpty()) prompts.add(s);
        }
        if (prompts.size() > 20) throw new IllegalArgumentException("Node " + id + ": at most 20 prompts.");
        if (!prompts.isEmpty()) c.put(AutopilotKeys.PROMPTS, prompts);
        c.put(AutopilotKeys.GROUPS, ids(n.get(AutopilotKeys.GROUPS), "[a-z0-9]{2,20}", 30, "Node " + id + ": tool groups"));
        List<Object> models = new ArrayList<>();
        for (Object m : Util.list(n.get(Keys.MODELS))) { String s = String.valueOf(m).strip(); if (s.matches("[^/\\s]{1,60}/\\S{1,120}") && !models.contains(s)) models.add(s); }
        if (models.size() > 5) throw new IllegalArgumentException("Node " + id + ": at most 5 models.");
        c.put(Keys.MODELS, models);
        c.put(Keys.GUIDES, ids(n.get(Keys.GUIDES), "gd-[a-z0-9]{4,16}", 5, "Node " + id + ": guides"));
        List<Object> inputs = new ArrayList<>();
        for (Object o : Util.list(n.get(AutopilotKeys.INPUTS))) {
            Map<String, Object> i = Util.map(o);
            String from = Util.str(i, Keys.FROM).strip(), field = Util.str(i, AutopilotKeys.FIELD).strip();
            if (from.isEmpty()) continue;
            if (!field.equals("*") && !field.matches("[a-z][a-z0-9_]{0,39}")) throw new IllegalArgumentException("Node " + id + ": an input's field is a field's name, or * for the whole output.");
            inputs.add(Util.obj(Keys.FROM, Util.cut(from, 20), AutopilotKeys.FIELD, field, AutopilotKeys.OPTIONAL, Util.truthy(i, AutopilotKeys.OPTIONAL)));
        }
        if (inputs.size() > 20) throw new IllegalArgumentException("Node " + id + ": at most 20 inputs.");
        c.put(AutopilotKeys.INPUTS, inputs);
        c.put(Keys.OUTPUT, fields(Util.list(n.get(Keys.OUTPUT)), "Node " + id + ": output"));
        List<Object> groups = Util.list(c.get(AutopilotKeys.GROUPS));
        // (the owner's default) a step that may build or delete waits for the owner's OK, unless it was turned off on purpose
        boolean risky = groups.contains("building") || groups.contains("deleting");
        c.put(AutopilotKeys.PAUSE_BEFORE, n.get(AutopilotKeys.PAUSE_BEFORE) instanceof Boolean p ? p : risky);
        // (2026-12-27) fresh eyes, and one input read line by line; left out when not set, so older files stay as they were
        if (Util.truthy(n, AutopilotKeys.FRESH)) c.put(AutopilotKeys.FRESH, true);
        String oneByOne = Util.str(n, AutopilotKeys.ONE_BY_ONE).strip();
        if (!oneByOne.isEmpty() && !oneByOne.matches("[a-z][a-z0-9_]{0,39}")) throw new IllegalArgumentException("Node " + id + ": one_by_one is the name of one of the step's input fields.");
        if (!oneByOne.isEmpty()) c.put(AutopilotKeys.ONE_BY_ONE, oneByOne);
        long steps = (long) Util.num(n, AutopilotKeys.MAX_STEPS);
        if (steps != 0 && (steps < 1 || steps > 200)) throw new IllegalArgumentException("Node " + id + ": its step limit is 1–200.");
        if (steps > 0) c.put(AutopilotKeys.MAX_STEPS, steps);
    }

    private static List<Object> ids(Object in, String pattern, int most, String what) {
        List<Object> out = new ArrayList<>();
        for (Object o : Util.list(in)) {
            String s = String.valueOf(o).strip();
            if (!s.matches(pattern)) throw new IllegalArgumentException(what + ": “" + Util.cut(s, 30) + "” isn't one.");
            if (!out.contains(s)) out.add(s);
        }
        if (out.size() > most) throw new IllegalArgumentException(what + ": at most " + most + ".");
        return out;
    }

    static List<Object> links(List<Object> in) {
        if (in.size() > MOST_LINKS) throw new IllegalArgumentException("A workflow has at most " + MOST_LINKS + " links.");
        List<Object> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Object o : in) {
            Map<String, Object> l = Util.map(o);
            String from = Util.cut(Util.str(l, Keys.FROM).strip(), 20), to = Util.cut(Util.str(l, Keys.TO).strip(), 20), when = Util.str(l, Keys.WHEN);
            if (from.isEmpty() || to.isEmpty()) throw new IllegalArgumentException("Each link has a from and a to node.");
            if (from.equals(to)) throw new IllegalArgumentException("A link can't go from a node to itself (" + from + ").");
            if (!List.of("", "yes", "no").contains(when)) throw new IllegalArgumentException("A link's when is yes, no or empty.");
            if (!seen.add(from + ">" + to)) continue;
            Map<String, Object> c = Util.obj(Keys.FROM, from, Keys.TO, to);
            if (!when.isEmpty()) c.put(Keys.WHEN, when);
            if (Util.truthy(l, AutopilotKeys.BACK)) {
                long max = (long) Util.num(l, Keys.MAX);
                if (max < 0 || max > 5) throw new IllegalArgumentException("A send-back link is taken at most 1–5 times.");
                c.put(AutopilotKeys.BACK, true);
                c.put(Keys.MAX, max);
                String limit = Util.str(l, AutopilotKeys.AT_LIMIT).strip();
                if (!List.of("", "stop", "go on").contains(limit)) throw new IllegalArgumentException("A send-back's at_limit is stop (the run stops at a gate) or go on (it carries on with the last try).");
                if (limit.equals("go on")) c.put(AutopilotKeys.AT_LIMIT, limit);
            }
            out.add(c);
        }
        return out;
    }

    /** A run's inputs, checked against the workflow's inputs (the same check as a step's output). */
    public static Map<String, Object> runInputs(Map<String, Object> w, Map<String, Object> given) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map<String, Object> f : Util.maps(w.get(AutopilotKeys.INPUTS))) if (given.containsKey(Util.str(f, Keys.NAME))) out.put(Util.str(f, Keys.NAME), given.get(Util.str(f, Keys.NAME)));
        List<String> bad = WorkflowOutputs.problems(Util.maps(w.get(AutopilotKeys.INPUTS)), out);
        if (!bad.isEmpty()) throw new IllegalArgumentException("The run's inputs: " + String.join("; ", bad));
        return out;
    }
}
