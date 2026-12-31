package pixelstudios.scenes.script;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;

/** What a script says about one scene: its name, what is shown, the big words and the spoken ones. */
record SceneSaid(String id, String name, String visual, String text, String say, List<Line> lines) {
    /** A spoken line; feeling: as the script writes it, "(curious 0.6)" or "(sad 0.6; Whisper it)", or ""; pause: "[pause 0.4]" after it, or "". */
    record Line(String text, String feeling, String pause) {
        Line(String text, String feeling) { this(text, feeling, ""); }
        String written() { return (feeling.isEmpty() ? "" : feeling + " ") + text + (pause.isEmpty() ? "" : " " + pause); }
    }

    static List<SceneSaid> of(Map<String, Object> reel) {
        List<SceneSaid> out = new ArrayList<>();
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) out.add(one(c));
        return out;
    }

    /** (2026-12-31) The lines are what the voice speaks, so they are what the script says; with none, the narration, in the scene's own delivery. */
    static SceneSaid one(Map<String, Object> clip) {
        List<Line> lines = new ArrayList<>();
        for (Map<String, Object> l : Util.maps(clip.get(Keys.LINES))) {
            Line x = line(clip, l);
            if (!x.text().isEmpty()) lines.add(x);
        }
        String say = lines.isEmpty() ? flat(Util.str(clip, Keys.NARRATION)) : ScriptText.bare(String.join(" ", lines.stream().map(Line::text).toList()));
        String own = feeling(clip, Map.of());
        if (lines.isEmpty() && !say.isEmpty() && !own.isEmpty()) lines.add(new Line(say, own));
        return new SceneSaid(Util.str(clip, Keys.ID), flat(Util.str(clip, Keys.NAME)), flat(Util.str(clip, Keys.PROMPT)), flat(Util.str(clip, Keys.ON_SCREEN_TEXT)), say, lines);
    }

    static Line line(Map<String, Object> clip, Map<String, Object> l) {
        double pause = Util.num(l, Keys.PAUSE_AFTER);
        return new Line(flat(Util.str(l, Keys.TEXT)), feeling(clip, l), pause > 0 ? "[pause " + short1(pause) + "]" : "");
    }

    /** How a line is said: its own delivery, else its scene's. */
    static String feeling(Map<String, Object> clip, Map<String, Object> line) {
        String e = first(line, clip, Keys.EMOTION).toLowerCase(java.util.Locale.ROOT), how = flat(first(line, clip, Keys.DIRECTION).replaceAll("[()]", ""));
        if (e.isEmpty() && how.isEmpty()) return "";
        Object k = line.get(Keys.INTENSITY) != null ? line.get(Keys.INTENSITY) : clip.get(Keys.INTENSITY);
        return "(" + (e.isEmpty() ? "neutral" : e) + (k instanceof Number n ? " " + short1(n.doubleValue()) : "") + (how.isEmpty() ? "" : "; " + how) + ")";
    }
    private static String first(Map<String, Object> a, Map<String, Object> b, String key) { String s = Util.str(a, key).strip(); return s.isEmpty() ? Util.str(b, key).strip() : s; }

    boolean empty() { return visual.isEmpty() && text.isEmpty() && say.isEmpty(); }

    /** Its idea is a whole piece of a script, headings and labels and all (Split into clips made it so before 2026-12-31): not a Visual line. */
    boolean cut() { return visual.matches("(?isu)((scene|clip|shot)\\s*\\d+\\b.*|.*\\b(vo|voice\\s?over|visual|on-?\\s?screen)\\s*(\\([^)]*\\))?\\s*:.*)"); }

    /** Its own name, "" for one the studio gave ("Clip 3"). */
    String title() { return name.matches("(?i)(clip|scene)\\s*\\d+.*") ? "" : name; }

    static String flat(String s) { return s.replaceAll("\\s+", " ").strip(); }
    static String short1(double x) { return x == Math.rint(x) ? String.valueOf((long) x) : String.valueOf(Math.round(x * 100) / 100.0); }
}
