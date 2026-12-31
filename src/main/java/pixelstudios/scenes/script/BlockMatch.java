package pixelstudios.scenes.script;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

/** Which scene of an edited script is which of the script before: by what it says, then by where it stands, then by how much is alike (2026-12-31). */
final class BlockMatch {
    private BlockMatch() {}
    private static final double ALIKE = 0.3;

    /** next block to old block; a next block with none is new. */
    static Map<ScriptBlock, ScriptBlock> pairs(List<ScriptBlock> old, List<ScriptBlock> next) {
        Map<ScriptBlock, ScriptBlock> out = new IdentityHashMap<>();
        List<ScriptBlock> left = new ArrayList<>(old);
        pass(out, left, next, (a, b) -> !a.title().isEmpty() && a.title().equals(b.title()) && a.body().equals(b.body()));
        pass(out, left, next, (a, b) -> !a.body().isEmpty() && a.body().equals(b.body()));
        pass(out, left, next, (a, b) -> !a.title().isEmpty() && a.title().equals(b.title()));
        pass(out, left, next, (a, b) -> { SceneSaid x = a.read("", false), y = b.read("", false); return !x.say().isEmpty() && x.say().equals(y.say()) || !x.visual().isEmpty() && x.visual().equals(y.visual()); });
        places(out, left, old, next);
        for (ScriptBlock b : next) {
            if (out.containsKey(b)) continue;
            ScriptBlock best = null;
            for (ScriptBlock a : left) if (alike(a, b) >= ALIKE && (best == null || alike(a, b) > alike(best, b))) best = a;
            if (best != null) { out.put(b, best); left.remove(best); }
        }
        // (2026-12-31) a scene that says nothing yet is the next one written: it is filled, not taken out for a new one
        for (ScriptBlock b : next) if (!out.containsKey(b)) left.stream().filter(a -> a.title().isEmpty() && a.body().isEmpty()).findFirst().ifPresent(a -> { out.put(b, a); left.remove(a); });
        return out;
    }

    private static void pass(Map<ScriptBlock, ScriptBlock> out, List<ScriptBlock> left, List<ScriptBlock> next, BiPredicate<ScriptBlock, ScriptBlock> same) {
        for (ScriptBlock b : next) {
            if (out.containsKey(b)) continue;
            left.stream().filter(a -> same.test(a, b)).findFirst().ifPresent(a -> { out.put(b, a); left.remove(a); });
        }
    }

    /** As many changed scenes between the same two neighbours: the same scenes, in order. */
    private static void places(Map<ScriptBlock, ScriptBlock> out, List<ScriptBlock> left, List<ScriptBlock> old, List<ScriptBlock> next) {
        for (int i = 0; i < next.size(); i++) {
            if (out.containsKey(next.get(i))) continue;
            int end = i;
            while (end < next.size() && !out.containsKey(next.get(end))) end++;
            int from = i == 0 ? 0 : old.indexOf(out.get(next.get(i - 1))) + 1, to = end == next.size() ? old.size() : old.indexOf(out.get(next.get(end)));
            if (to - from == end - i && left.containsAll(old.subList(from, to)))
                for (int k = 0; k < to - from; k++) { out.put(next.get(i + k), old.get(from + k)); left.remove(old.get(from + k)); }
            i = end;
        }
    }

    private static double alike(ScriptBlock a, ScriptBlock b) {
        Set<String> x = words(a), y = words(b), both = new HashSet<>(x), all = new HashSet<>(x);
        both.retainAll(y);
        all.addAll(y);
        return all.isEmpty() ? 0 : both.size() / (double) all.size();
    }
    private static Set<String> words(ScriptBlock b) {
        SceneSaid s = b.read("", false);
        Set<String> out = new HashSet<>(List.of((s.title() + " " + s.visual() + " " + s.text() + " " + s.say()).toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}\\p{M}\\p{N}]+")));
        out.remove("");
        return out;
    }
}
