package pixelstudios.scenes.script;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What a script says about one scene: its name, what is shown, the big words and the spoken ones. */
record SceneSaid(String id, String name, String visual, String text, String say, List<Line> lines) {
    /** A spoken line; feeling: as the script writes it, "(curious 0.6)", or "". */
    record Line(String text, String feeling) {}

    static List<SceneSaid> of(Map<String, Object> reel) {
        List<SceneSaid> out = new ArrayList<>();
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) out.add(one(c));
        return out;
    }

    private static SceneSaid one(Map<String, Object> clip) {
        List<Line> lines = new ArrayList<>();
        for (Map<String, Object> l : Util.maps(clip.get(Keys.LINES))) {
            String text = flat(Util.str(l, Keys.TEXT)), feeling = Util.str(l, Keys.EMOTION).strip();
            if (!text.isEmpty()) lines.add(new Line(text, feeling.isEmpty() ? "" : "(" + feeling + (l.get(Keys.INTENSITY) instanceof Number n ? " " + short1(n.doubleValue()) : "") + ")"));
        }
        String say = flat(Util.str(clip, Keys.NARRATION));
        String all = ScriptText.bare(String.join(" ", lines.stream().map(Line::text).toList()));
        if (say.isEmpty()) say = all;
        else if (!all.equals(ScriptText.bare(say))) lines.clear();   // older lines: the narration is what it says now
        return new SceneSaid(Util.str(clip, Keys.ID), flat(Util.str(clip, Keys.NAME)), flat(Util.str(clip, Keys.PROMPT)), flat(Util.str(clip, Keys.ON_SCREEN_TEXT)), say, lines);
    }

    boolean empty() { return visual.isEmpty() && text.isEmpty() && say.isEmpty(); }

    /** Its own name, "" for one the studio gave ("Clip 3"). */
    String title() { return name.matches("(?i)(clip|scene)\\s*\\d+.*") ? "" : name; }

    static String flat(String s) { return s.replaceAll("\\s+", " ").strip(); }
    private static String short1(double x) { return x == Math.rint(x) ? String.valueOf((long) x) : String.valueOf(Math.round(x * 100) / 100.0); }
}
