package pixelstudios.addons.autopilot.validation;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A workflow's nodes and links as a graph (2026-12-19): what leads where, what always comes before, loops. */
public final class WorkflowGraph {
    public final Map<String, Map<String, Object>> nodes = new LinkedHashMap<>();
    /** Forward links (not send-backs). */
    public final List<Map<String, Object>> links = new ArrayList<>();
    public final List<Map<String, Object>> backs = new ArrayList<>();

    public WorkflowGraph(Map<String, Object> w) {
        for (Map<String, Object> n : Util.maps(w.get(AutopilotKeys.NODES))) nodes.put(Util.str(n, Keys.ID), n);
        for (Map<String, Object> l : Util.maps(w.get(AutopilotKeys.LINKS)))
            if (nodes.containsKey(Util.str(l, Keys.FROM)) && nodes.containsKey(Util.str(l, Keys.TO))) (Util.truthy(l, AutopilotKeys.BACK) ? backs : links).add(l);
    }

    public String kind(String id) { return Util.str(nodes.get(id), Keys.KIND); }

    public String name(String id) { Map<String, Object> n = nodes.get(id); return n == null ? id : Util.str(n, Keys.NAME).isBlank() ? id : Util.str(n, Keys.NAME); }

    public List<String> starts() { List<String> out = new ArrayList<>(); for (String id : nodes.keySet()) if (kind(id).equals("start")) out.add(id); return out; }

    public List<Map<String, Object>> out(String id) { List<Map<String, Object>> o = new ArrayList<>(); for (Map<String, Object> l : links) if (Util.str(l, Keys.FROM).equals(id)) o.add(l); return o; }

    public List<Map<String, Object>> in(String id) { List<Map<String, Object>> o = new ArrayList<>(); for (Map<String, Object> l : links) if (Util.str(l, Keys.TO).equals(id)) o.add(l); return o; }

    /** Nodes reachable from id by forward links (id not included unless in a loop). */
    public Set<String> after(String id) {
        Set<String> seen = new LinkedHashSet<>();
        Deque<String> todo = new ArrayDeque<>();
        for (Map<String, Object> l : out(id)) todo.add(Util.str(l, Keys.TO));
        while (!todo.isEmpty()) { String n = todo.pop(); if (seen.add(n)) for (Map<String, Object> l : out(n)) todo.add(Util.str(l, Keys.TO)); }
        return seen;
    }

    /** Nodes from which id is reached by forward links: they run (or are skipped) before it. */
    public Set<String> before(String id) {
        Set<String> seen = new LinkedHashSet<>();
        Deque<String> todo = new ArrayDeque<>();
        for (Map<String, Object> l : in(id)) todo.add(Util.str(l, Keys.FROM));
        while (!todo.isEmpty()) { String n = todo.pop(); if (seen.add(n)) for (Map<String, Object> l : in(n)) todo.add(Util.str(l, Keys.FROM)); }
        return seen;
    }

    /** The nodes in a loop of forward links (a loop that isn't marked as a send-back). */
    public Set<String> inLoops() {
        Set<String> out = new LinkedHashSet<>();
        for (String id : nodes.keySet()) if (after(id).contains(id)) out.add(id);
        return out;
    }

    /** The fields a node outputs (a start node: the workflow's inputs). */
    public static List<String> fields(Map<String, Object> w, Map<String, Object> n) {
        List<String> out = new ArrayList<>();
        List<Map<String, Object>> f = Util.str(n, Keys.KIND).equals("start") ? Util.maps(w.get(AutopilotKeys.INPUTS)) : Util.maps(n.get(Keys.OUTPUT));
        for (Map<String, Object> x : f) out.add(Util.str(x, Keys.NAME));
        return out;
    }
}
