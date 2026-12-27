package pixelstudios.scenes.script;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** A script after its scenes changed: was and now are the scenes before and after. */
final class ScriptWriter {
    /** all: every scene written again, not only what changed. */
    static String write(String script, List<SceneSaid> was, List<SceneSaid> now, boolean all) {
        if (script.isBlank()) return now.stream().allMatch(SceneSaid::empty) ? script : fresh(now, false, List.of());
        ScriptText t = new ScriptText(script);
        if (t.blocks.isEmpty()) {   // its sources and credits, at the end, aren't spoken: they stay
            int notes = ScriptText.notes(t.head);
            String said = String.join("\n", t.head.subList(0, notes)), end = script.substring(Math.min(script.length(), said.length()));
            return all ? fresh(now, false, t.head.subList(notes, t.head.size())) : PlainScript.write(said, was, now) + end;
        }
        Map<String, ScriptBlock> of = match(t, was);
        if (all && now.stream().anyMatch(s -> !of.containsKey(s.id()))) return fresh(now, t.brackets, t.tail);
        Map<String, SceneSaid> old = byId(was), left = byId(now);
        String before = t.text();
        boolean moved = moves(t, script, was, now, of);
        for (SceneSaid s : now) if (old.containsKey(s.id()) && of.containsKey(s.id())) of.get(s.id()).follow(old.get(s.id()), s, all);
        if (moved) arrange(t, script, was, now, of, left);
        String after = t.text();
        return after.equals(before) ? script : after;
    }

    private static Map<String, SceneSaid> byId(List<SceneSaid> list) { Map<String, SceneSaid> m = new HashMap<>(); for (SceneSaid s : list) m.put(s.id(), s); return m; }

    /** Every scene as a script of its own. */
    private static String fresh(List<SceneSaid> now, boolean brackets, List<String> tail) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < now.size(); i++) out.add(String.join("\n", ScriptBlock.of(now.get(i), i + 1, brackets).lines));
        return String.join("\n\n", out) + (tail.isEmpty() ? "" : "\n\n" + String.join("\n", tail));
    }

    /** Which block is which scene's: in order when there are as many, else by its words. */
    private static Map<String, ScriptBlock> match(ScriptText t, List<SceneSaid> was) {
        Map<String, ScriptBlock> of = new HashMap<>();
        if (t.blocks.size() == was.size()) { for (int i = 0; i < was.size(); i++) of.put(was.get(i).id(), t.blocks.get(i)); return of; }
        for (SceneSaid s : was) {
            List<ScriptBlock> hits = t.blocks.stream().filter(b -> b.says(s) && !of.containsValue(b)).toList();
            if (hits.size() == 1) of.put(s.id(), hits.get(0));
        }
        return of;
    }

    /** A new scene cut from the script (Split into clips) is in it already; a copy of another scene isn't. */
    private static boolean inIt(String script, SceneSaid s, List<SceneSaid> was) {
        if (!s.say().isEmpty()) return SceneSaid.flat(script).contains(s.say()) && was.stream().noneMatch(w -> w.say().equals(s.say()));
        return !s.visual().isEmpty() && SceneSaid.flat(script).contains(s.visual()) && was.stream().noneMatch(w -> w.visual().equals(s.visual()));
    }

    /** A scene that is only a piece of the script (its idea is the block itself) leaves the script as it is when it goes. */
    private static boolean cutFrom(ScriptBlock b, SceneSaid s) { return s.say().isEmpty() && s.text().isEmpty() && !s.visual().isEmpty() && s.visual().contains(SceneSaid.flat(b.lines.get(0))); }

    private static boolean moves(ScriptText t, String script, List<SceneSaid> was, List<SceneSaid> now, Map<String, ScriptBlock> of) {
        List<String> a = new ArrayList<>(was.stream().map(SceneSaid::id).toList()), b = new ArrayList<>(now.stream().map(SceneSaid::id).toList());
        Map<String, SceneSaid> old = byId(was), left = byId(now);
        a.removeIf(id -> !left.containsKey(id) && (!of.containsKey(id) || cutFrom(of.get(id), old.get(id))));
        b.removeIf(id -> !old.containsKey(id) && inIt(script, left.get(id), was));
        return !a.equals(b);
    }

    private static void arrange(ScriptText t, String script, List<SceneSaid> was, List<SceneSaid> now, Map<String, ScriptBlock> of, Map<String, SceneSaid> left) {
        Map<String, SceneSaid> old = byId(was);
        Map<ScriptBlock, SceneSaid> whose = new IdentityHashMap<>();
        for (var e : of.entrySet()) whose.put(e.getValue(), old.get(e.getKey()));
        List<ScriptBlock> first = new ArrayList<>();   // blocks no scene has stay after the block they followed
        Map<ScriptBlock, List<ScriptBlock>> after = new IdentityHashMap<>();
        ScriptBlock at = null;
        for (ScriptBlock b : t.blocks) {
            SceneSaid s = whose.get(b);
            if (s != null && left.containsKey(s.id())) at = b;
            else if (s == null || cutFrom(b, s)) (at == null ? first : after.computeIfAbsent(at, k -> new ArrayList<>())).add(b);
        }
        List<ScriptBlock> out = new ArrayList<>(first);
        for (SceneSaid s : now) {
            ScriptBlock b = of.get(s.id());
            if (b == null && !old.containsKey(s.id()) && !inIt(script, s, was)) b = ScriptBlock.of(s, out.size() + 1, t.brackets);
            if (b == null) continue;
            out.add(b);
            out.addAll(Objects.requireNonNullElse(after.get(b), List.of()));
        }
        t.blocks.clear();
        t.blocks.addAll(out);
        t.tidy();
    }
}
