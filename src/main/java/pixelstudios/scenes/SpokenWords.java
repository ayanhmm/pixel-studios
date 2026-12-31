package pixelstudios.scenes;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A scene says one thing (2026-12-31, owner: "always in sync with each other and follow the same source of truth"): its narration
 * and its voice lines have the same words. Changing one of them changes the other; a line that still says the same keeps its
 * delivery, speed and pause. When both are sent and differ, the lines win: they are what the voice speaks.
 */
public final class SpokenWords {
    private SpokenWords() {}

    /** The words alone: no pause marks, single spaces. */
    public static String bare(String s) { return s.replaceAll("(?i)\\[\\s*pause[^\\]]*\\]", " ").replaceAll("\\s+", " ").strip(); }

    /** After a change to a scene (body: what was sent). */
    public static void settle(Map<String, Object> clip, Map<String, Object> body) {
        boolean lines = body.containsKey(Keys.LINES), words = body.containsKey(Keys.NARRATION);
        List<Map<String, Object>> own = Util.maps(clip.get(Keys.LINES));
        if (!lines && !words || own.isEmpty() || CaptionWords.own(clip)) return;
        String said = Util.str(clip, Keys.NARRATION), spoken = joined(own);
        if (bare(said).equals(bare(spoken))) return;
        if (lines) clip.put(Keys.NARRATION, spoken);
        else if (bare(said).isEmpty()) clip.remove(Keys.LINES);
        else clip.put(Keys.LINES, refit(own, said));
    }

    static String joined(List<Map<String, Object>> lines) {
        return String.join(" ", lines.stream().map(l -> Util.str(l, Keys.TEXT).strip()).filter(t -> !t.isEmpty()).toList());
    }

    /** The lines, saying other words: those it starts and ends with stay; each changed sentence takes the line's place and delivery. */
    static List<Object> refit(List<Map<String, Object>> lines, String said) {
        List<String> rest = new ArrayList<>(sentences(said));
        List<Map<String, Object>> mid = new ArrayList<>(lines);
        List<Object> top = new ArrayList<>(), end = new ArrayList<>();
        for (int n; !mid.isEmpty() && (n = same(rest, mid.get(0), true)) > 0; rest = new ArrayList<>(rest.subList(n, rest.size()))) top.add(mid.remove(0));
        for (int n; !mid.isEmpty() && (n = same(rest, mid.get(mid.size() - 1), false)) > 0; rest = new ArrayList<>(rest.subList(0, rest.size() - n))) end.add(0, mid.remove(mid.size() - 1));
        for (int i = 0; i < rest.size(); i++) {
            Map<String, Object> l = mid.isEmpty() ? new LinkedHashMap<>() : new LinkedHashMap<>(mid.get(Math.min(i, mid.size() - 1)));
            l.put(Keys.TEXT, rest.get(i));
            top.add(l);
        }
        top.addAll(end);
        return top;
    }

    /** How many of the sentences, from the start or the end, say exactly this line; 0 when none do. */
    private static int same(List<String> sentences, Map<String, Object> line, boolean start) {
        String want = bare(Util.str(line, Keys.TEXT));
        for (int n = 1; n <= sentences.size(); n++) {
            String has = bare(String.join(" ", start ? sentences.subList(0, n) : sentences.subList(sentences.size() - n, sentences.size())));
            if (has.equals(want)) return n;
            if (has.length() > want.length()) return 0;
        }
        return 0;
    }

    private static List<String> sentences(String text) {
        List<String> out = new ArrayList<>();
        for (String s : text.strip().split("(?<=[.!?।॥])\\s+|\\n+")) {
            if (s.isBlank()) continue;
            if (bare(s).isEmpty() && !out.isEmpty()) out.set(out.size() - 1, out.get(out.size() - 1) + " " + s.strip()); else out.add(s.strip());
        }
        return out;
    }
}
