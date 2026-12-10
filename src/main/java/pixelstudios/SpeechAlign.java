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

/** Matching the words to the speech. */
final class SpeechAlign {
    /** The words laid over the stretches of speech, by length (a long word takes longer), as if the talking were joined up. */
    static List<Object> overSpeech(String[] ws, List<double[]> speech) {
        double total = 0, wt = 0;
        for (double[] sp : speech) total += sp[1] - sp[0];
        for (String w : ws) wt += VoiceTiming.weight(w);
        List<Object> out = new ArrayList<>();
        double cum = 0;
        for (String w : ws) {
            double a = speechAt(speech, cum / wt * total, true);
            cum += VoiceTiming.weight(w);
            double b = speechAt(speech, cum / wt * total, false);
            out.add(U.obj("word", w, "start", U.round3(a), "end", U.round3(Math.max(b, a + 0.05))));
        }
        return out;
    }
    /** The real time at some seconds into the joined-up talking (a start at a stretch's beginning, an end at one's end). */
    private static double speechAt(List<double[]> speech, double t, boolean start) {
        double acc = 0;
        for (int i = 0; i < speech.size(); i++) {
            double[] sp = speech.get(i);
            double len = sp[1] - sp[0];
            if (start ? t < acc + len : t <= acc + len) return sp[0] + (t - acc);
            acc += len;
        }
        return speech.get(speech.size() - 1)[1];
    }
    /** Where a voice speaks: its stretches between silences (quieter than -35 dB for at least 0.25 s), from ffmpeg. */
    static List<double[]> speech(Path wav, double dur) {
        List<double[]> out = new ArrayList<>();
        try {
            Process p = new ProcessBuilder("ffmpeg", "-hide_banner", "-nostats", "-nostdin", "-i", wav.toString(), "-af", "silencedetect=noise=-35dB:d=0.25", "-f", "null", "-").redirectErrorStream(true).start();
            String log = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            p.waitFor();
            double at = 0;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("silence_(start|end): ([0-9.]+)").matcher(log);
            while (m.find()) {
                double t = Double.parseDouble(m.group(2));
                if (m.group(1).equals("start")) { if (t - at > 0.08) out.add(new double[] {U.round3(at), U.round3(t)}); }
                else at = t;
            }
            if (at < dur && dur - at > 0.08 && (out.isEmpty() || out.get(out.size() - 1)[1] <= at)) {   // talking until the end
                boolean silentToEnd = log.lastIndexOf("silence_start") > log.lastIndexOf("silence_end");
                if (!silentToEnd) out.add(new double[] {U.round3(at), U.round3(dur)});
            }
        } catch (IOException e) {
            return out;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return out;
    }

    /** The time at a share of the heard text: inside the heard word holding it (a start falls at the next word after a gap, an end at the last). */
    static double timeAt(List<Map<String, Object>> hs, double[] fs, double[] fe, double f, boolean start) {
        int m = hs.size();
        for (int j = 0; j < m; j++) {
            boolean in = start ? f < fe[j] || j == m - 1 : f <= fe[j] || j == m - 1;
            if (in && (start || f > fs[j] || j == 0)) {
                double s0 = U.num(hs.get(j), "start"), e0 = U.num(hs.get(j), "end"), span = fe[j] - fs[j];
                return s0 + (e0 - s0) * (span <= 0 ? 0 : Math.max(0, Math.min(1, (f - fs[j]) / span)));
            }
        }
        return U.num(hs.get(m - 1), "end");
    }
    static List<Object> speechOut(List<double[]> sp) { List<Object> o = new ArrayList<>(); for (double[] x : sp) o.add(List.of(x[0], x[1])); return o; }
    static List<double[]> speechIn(Object v) {
        List<double[]> o = new ArrayList<>();
        for (Object x : U.list(v)) { List<Object> l = U.list(x); if (l.size() == 2 && l.get(0) instanceof Number a && l.get(1) instanceof Number b) o.add(new double[] {a.doubleValue(), b.doubleValue()}); }
        return o.isEmpty() ? null : o;
    }

    /** The heard words as {word, start, end}, in order, without empty ones. */
    static List<Object> cleanHeard(List<Object> raw) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> h : U.maps(raw)) {
            String w = U.str(h, "word").strip();
            if (w.isEmpty() || !(h.get("start") instanceof Number) || !(h.get("end") instanceof Number)) continue;
            out.add(U.obj("word", w, "start", U.round3(U.num(h, "start")), "end", U.round3(U.num(h, "end"))));
        }
        return out;
    }
    static String heardText(List<Object> heard) {
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> h : U.maps(heard)) b.append(b.length() == 0 ? "" : " ").append(U.str(h, "word"));
        return b.toString();
    }
    /** Does the voice say something other than the narration? Nothing written while it says something; or, in the same
     *  alphabet, few of the narration's words heard; or a very different number of words. (A model hearing Hinglish
     *  in another script doesn't count as different by itself.) */
    static boolean saysOther(String text, List<Object> heard) {
        List<String> ws = tokens(text), hs = tokens(heardText(heard));
        if (hs.isEmpty()) return false;
        if (ws.isEmpty()) return true;
        double diff = Math.abs(hs.size() - ws.size()) / (double) ws.size();
        boolean sameAlphabet = script(String.join("", ws)) == script(String.join("", hs));
        long found = ws.stream().filter(new java.util.HashSet<>(hs)::contains).count();
        return diff > 0.4 || (sameAlphabet && found < ws.size() * 0.35);
    }
    private static List<String> tokens(String t) {
        List<String> out = new ArrayList<>();
        for (String w : Voice.PAUSE.matcher(t).replaceAll(" ").toLowerCase(java.util.Locale.ROOT).split("\\s+")) { String c = w.replaceAll("[\\p{P}\\p{S}]", ""); if (!c.isEmpty()) out.add(c); }
        return out;
    }
    private static Character.UnicodeScript script(String s) {
        for (int i = 0; i < s.length(); ) { int c = s.codePointAt(i); i += Character.charCount(c); if (Character.isLetter(c)) return Character.UnicodeScript.of(c); }
        return Character.UnicodeScript.COMMON;
    }
}
