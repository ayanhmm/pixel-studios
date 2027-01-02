package pixelstudios.voices;

import pixelstudios.catalog.Deliveries;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The lines to speak. */
final class VoiceLines {
    // ------------------------------------------------------------ the lines to speak
    /** A piece to speak: its sound as the studio makes it (speed, pitch, volume, reverb), the pause after it, and (2026-12-29)
     *  what a voice model that acts needs instead: its emotion, intensity and direction, its own speed without the emotion's,
     *  and (2026-12-30) its delivery's description as it applies to this scene ("" when no delivery was picked),
     *  and (2027-01-01) the recording its feeling is borrowed from ("" for none), for a voice model that borrows one. */
    record Piece(String text, double speed, double pitch, double volume, double reverb, double pauseAfter,
                 String emotion, double intensity, String direction, double ownSpeed, String described, String emotionSample) {
        Piece(String text, double speed, double pitch, double volume, double reverb, double pauseAfter,
              String emotion, double intensity, String direction, double ownSpeed, String described) { this(text, speed, pitch, volume, reverb, pauseAfter, emotion, intensity, direction, ownSpeed, described, ""); }
        Piece(String text, double speed, double pitch, double volume, double reverb, double pauseAfter) { this(text, speed, pitch, volume, reverb, pauseAfter, "", 1, "", speed, ""); }
        Piece withPause(double p) { return new Piece(text, speed, pitch, volume, reverb, p, emotion, intensity, direction, ownSpeed, described, emotionSample); }
    }

    /** The narration as pieces to speak, each with its sound, and the pause after it. */
    static List<Piece> pieces(Map<String, Object> clip, Map<String, Object> project, boolean expressive) {
        List<Piece> out = new ArrayList<>();
        if (!expressive) {
            String t = Voice.PAUSE.matcher(Util.str(clip, Keys.NARRATION)).replaceAll(" ").replaceAll("\\s+", " ").strip();
            if (!t.isEmpty()) out.add(new Piece(t, 1, 0, 0, 0, 0, "", 1, Util.str(clip, Keys.DIRECTION).strip(), 1, "", Util.str(clip, Keys.EMOTION_SAMPLE).strip()));   // its direction: for models that take one
            return out;
        }
        Map<String, Object> table = Voice.emotions(project);
        List<Map<String, Object>> lines = new ArrayList<>();
        if (!Util.list(clip.get(Keys.LINES)).isEmpty()) for (Object o : Util.list(clip.get(Keys.LINES))) lines.add(Util.map(o));
        else for (String l : splitLines(Util.str(clip, Keys.NARRATION))) lines.add(Util.obj(Keys.TEXT, l));
        for (int i = 0; i < lines.size(); i++) {
            Map<String, Object> l = lines.get(i);
            String emo = Deliveries.readAs(table, Util.str(l, Keys.EMOTION).isBlank() ? Util.str(clip, Keys.EMOTION) : Util.str(l, Keys.EMOTION));   // (2027-01-02) "fear": frightened
            boolean known = table.containsKey(emo);
            Map<String, Object> e = Util.map(known ? table.get(emo) : table.get(Keys.NEUTRAL));
            double k = l.get(Keys.INTENSITY) instanceof Number n ? n.doubleValue() : clip.get(Keys.INTENSITY) instanceof Number n2 ? n2.doubleValue() : 1;
            double baseSpeed = l.get(Keys.SPEED) instanceof Number n ? n.doubleValue() : clip.get(Keys.SPEED) instanceof Number n2 ? n2.doubleValue() : 1;
            double speed = baseSpeed * (1 + (Util.num(e, Keys.SPEED) - 1) * k);
            String dir = Util.str(l, Keys.DIRECTION).isBlank() ? Util.str(clip, Keys.DIRECTION) : Util.str(l, Keys.DIRECTION);   // (2026-12-29) how to say it
            String felt = Util.str(l, Keys.EMOTION_SAMPLE).isBlank() ? Util.str(clip, Keys.EMOTION_SAMPLE) : Util.str(l, Keys.EMOTION_SAMPLE);
            double after = l.get(Keys.PAUSE_AFTER) instanceof Number n ? n.doubleValue()
                    : i == lines.size() - 1 ? (clip.get(Keys.PAUSE_AFTER) instanceof Number n2 ? n2.doubleValue() : 0) : Util.num(e, Keys.PAUSE);
            // [pause 0.6] inside a line: it's spoken in parts, with that pause between them
            Matcher m = Voice.PAUSE.matcher(Util.str(l, Keys.TEXT));
            int at = 0;
            List<String[]> parts = new ArrayList<>();
            while (m.find()) { parts.add(new String[]{Util.str(l, Keys.TEXT).substring(at, m.start()), m.group(1)}); at = m.end(); }
            parts.add(new String[]{Util.str(l, Keys.TEXT).substring(at), null});
            for (int j = 0; j < parts.size(); j++) {
                String t = parts.get(j)[0].replaceAll("\\s+", " ").strip();
                double p = parts.get(j)[1] != null ? Math.min(5, Double.parseDouble(parts.get(j)[1])) : j == parts.size() - 1 ? after : 0;
                if (t.isEmpty()) { if (!out.isEmpty() && p > 0) { Piece q = out.remove(out.size() - 1); out.add(q.withPause(q.pauseAfter() + p)); } continue; }
                out.add(new Piece(t, Math.max(0.5, Math.min(2, speed)), Util.num(e, Keys.PITCH) * k, Util.num(e, Keys.VOLUME) * k, Math.min(1, Util.num(e, Keys.REVERB) * k), p,
                        emo, k, dir.strip(), Math.max(0.5, Math.min(2, baseSpeed)), described(emo, known, e), felt.strip()));
            }
        }
        return out;
    }

    /** (2027-01-02) How a line's delivery is put in words for a model that takes them: its description, else "Say it <name>."; none
     *  for no delivery, a name that isn't one (spoken as neutral) and neutral itself. */
    static String described(String emo, boolean known, Map<String, Object> e) {
        if (emo.isBlank() || !known || Keys.NEUTRAL.equals(emo)) return "";
        String d = Util.str(e, Keys.DESCRIPTION).strip();
        return d.isEmpty() ? "Say it " + emo + "." : d;
    }

    /** Narration as lines: its own line breaks, then each sentence (. ! ? । ॥) on its own. */
    static List<String> splitLines(String text) {
        List<String> out = new ArrayList<>();
        for (String para : text.split("\\n+")) {
            List<String> marks = new ArrayList<>();   // [pause 0.6] markers kept whole (their dot isn't a sentence end)
            Matcher pm = Voice.PAUSE.matcher(para);
            StringBuilder sb = new StringBuilder();
            while (pm.find()) { marks.add(pm.group()); pm.appendReplacement(sb, "\u0001" + (marks.size() - 1) + "\u0002"); }
            pm.appendTail(sb);
            Matcher m = Pattern.compile("[^.!?।॥]+(?:[.!?।॥]+|$)").matcher(sb.toString());
            while (m.find()) {
                String s = m.group().strip();
                Matcher back = Pattern.compile("\u0001(\\d+)\u0002").matcher(s);
                StringBuilder r = new StringBuilder();
                while (back.find()) back.appendReplacement(r, Matcher.quoteReplacement(marks.get(Integer.parseInt(back.group(1)))));
                back.appendTail(r);
                s = r.toString();
                if (!s.isEmpty() && !Voice.PAUSE.matcher(s).replaceAll("").isBlank()) out.add(s);
                else if (!s.isEmpty() && !out.isEmpty()) out.set(out.size() - 1, out.get(out.size() - 1) + " " + s);
            }
        }
        return out;
    }

    static String cut(String s, int n) { return s.length() <= n ? s : Util.head(s, n - 1).strip() + "…"; }
}
