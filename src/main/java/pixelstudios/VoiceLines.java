package pixelstudios;

import pixelstudios.util.U;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The lines to speak. */
final class VoiceLines {
    // ------------------------------------------------------------ the lines to speak
    record Piece(String text, double speed, double pitch, double volume, double reverb, double pauseAfter) {}

    /** The narration as pieces to speak, each with its sound, and the pause after it. */
    static List<Piece> pieces(Map<String, Object> clip, Map<String, Object> project, boolean expressive) {
        List<Piece> out = new ArrayList<>();
        if (!expressive) {
            String t = Voice.PAUSE.matcher(U.str(clip, "narration")).replaceAll(" ").replaceAll("\\s+", " ").strip();
            if (!t.isEmpty()) out.add(new Piece(t, 1, 0, 0, 0, 0));
            return out;
        }
        Map<String, Object> table = Voice.emotions(project);
        List<Map<String, Object>> lines = new ArrayList<>();
        if (!U.list(clip.get("lines")).isEmpty()) for (Object o : U.list(clip.get("lines"))) lines.add(U.map(o));
        else for (String l : splitLines(U.str(clip, "narration"))) lines.add(U.obj("text", l));
        for (int i = 0; i < lines.size(); i++) {
            Map<String, Object> l = lines.get(i);
            String emo = U.str(l, "emotion").isBlank() ? U.str(clip, "emotion") : U.str(l, "emotion");
            Map<String, Object> e = U.map(table.getOrDefault(emo.toLowerCase(Locale.ROOT).strip(), table.get("neutral")));
            double k = l.get("intensity") instanceof Number n ? n.doubleValue() : clip.get("intensity") instanceof Number n2 ? n2.doubleValue() : 1;
            double baseSpeed = l.get("speed") instanceof Number n ? n.doubleValue() : clip.get("speed") instanceof Number n2 ? n2.doubleValue() : 1;
            double speed = baseSpeed * (1 + (U.num(e, "speed") - 1) * k);
            double after = l.get("pause_after") instanceof Number n ? n.doubleValue()
                    : i == lines.size() - 1 ? (clip.get("pause_after") instanceof Number n2 ? n2.doubleValue() : 0) : U.num(e, "pause");
            // [pause 0.6] inside a line: it's spoken in parts, with that pause between them
            Matcher m = Voice.PAUSE.matcher(U.str(l, "text"));
            int at = 0;
            List<String[]> parts = new ArrayList<>();
            while (m.find()) { parts.add(new String[]{U.str(l, "text").substring(at, m.start()), m.group(1)}); at = m.end(); }
            parts.add(new String[]{U.str(l, "text").substring(at), null});
            for (int j = 0; j < parts.size(); j++) {
                String t = parts.get(j)[0].replaceAll("\\s+", " ").strip();
                double p = parts.get(j)[1] != null ? Math.min(5, Double.parseDouble(parts.get(j)[1])) : j == parts.size() - 1 ? after : 0;
                if (t.isEmpty()) { if (!out.isEmpty() && p > 0) { Piece q = out.remove(out.size() - 1); out.add(new Piece(q.text(), q.speed(), q.pitch(), q.volume(), q.reverb(), q.pauseAfter() + p)); } continue; }
                out.add(new Piece(t, Math.max(0.5, Math.min(2, speed)), U.num(e, "pitch") * k, U.num(e, "volume") * k, Math.min(1, U.num(e, "reverb") * k), p));
            }
        }
        return out;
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

    static String cut(String s, int n) { return s.length() <= n ? s : U.head(s, n - 1).strip() + "…"; }
}
