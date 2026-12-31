package pixelstudios.scenes.script;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The spoken lines of an edited script, as the fields of its scene (2026-12-31). A line that says the same keeps everything it has (its speed, its own delivery). */
final class SpokenEdit {
    private SpokenEdit() {}

    static void put(Map<String, Object> out, Map<String, Object> clip, List<SceneSaid.Line> next) {
        List<Map<String, Object>> have = new ArrayList<>(Util.maps(clip.get(Keys.LINES)));
        if (next.isEmpty()) {
            out.put(Keys.NARRATION, "");
            if (!have.isEmpty()) out.put(Keys.LINES, null);
            return;
        }
        String own = SceneSaid.feeling(clip, Map.of()), first = next.get(0).feeling();
        if (have.isEmpty() && next.stream().allMatch(l -> l.feeling().equals(first))) {   // said in one way: the scene's narration and its own delivery
            out.put(Keys.NARRATION, SceneSaid.flat(String.join(" ", next.stream().map(l -> l.text() + " " + l.pause()).toList())));
            if (!first.equals(own)) deliver(out, first, null);
            return;
        }
        List<Object> lines = new ArrayList<>();
        List<Map<String, Object>> left = new ArrayList<>(have);
        for (int i = 0; i < next.size(); i++) {
            SceneSaid.Line l = next.get(i);
            Map<String, Object> was = left.stream().filter(x -> ScriptText.bare(Util.str(x, Keys.TEXT)).equals(ScriptText.bare(l.text()))).findFirst()
                    .orElse(have.size() == next.size() && left.contains(have.get(i)) ? have.get(i) : null);
            left.remove(was);
            lines.add(line(clip, was, l, own));
        }
        out.put(Keys.LINES, lines);
    }

    private static Map<String, Object> line(Map<String, Object> clip, Map<String, Object> was, SceneSaid.Line l, String own) {
        Map<String, Object> m = was == null ? new LinkedHashMap<>() : new LinkedHashMap<>(was);
        SceneSaid.Line said = was == null ? new SceneSaid.Line("", own) : SceneSaid.line(clip, was);
        if (!ScriptBlock.all(List.of(said)).equals(ScriptBlock.all(List.of(l)))) {
            m.put(Keys.TEXT, l.text());
            double[] p = {0};
            ScriptBlock.pause(l.pause()).ifPresent(x -> p[0] = x);
            if (p[0] > 0) m.put(Keys.PAUSE_AFTER, p[0]); else if (Util.num(m, Keys.PAUSE_AFTER) > 0) m.remove(Keys.PAUSE_AFTER);
        }
        if (!said.feeling().equals(l.feeling())) deliver(m, l.feeling(), own.isEmpty() ? null : "neutral");
        m.values().removeIf(java.util.Objects::isNull);
        return m;
    }

    /** "(sad 0.6; Whisper it)" as emotion, intensity and direction; none: what a line says when its scene has a delivery it shouldn't follow. */
    private static void deliver(Map<String, Object> m, String feeling, String none) {
        String[] f = ScriptBlock.feeling(feeling);
        m.put(Keys.EMOTION, f == null ? none : f[0]);
        m.put(Keys.INTENSITY, f == null || f[1] == null ? null : (Object) Math.min(1, Double.parseDouble(f[1])));
        m.put(Keys.DIRECTION, f == null || f[2].isEmpty() ? null : f[2]);
    }
}
