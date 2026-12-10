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

/**
 * A scene's voice, made on this Mac with any voice model in Connections (role "voice": goonj, Kokoro, or one added
 * later): POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice {model?, voice?, language?, style?}.
 *
 * <p>Two styles, chosen per project or video ({@code voice_style}, or per call):
 * <ul><li><b>plain</b> (the default): the scene's narration in one go, as the model reads it.
 * <li><b>expressive</b> (opt-in): the narration is spoken <b>line by line</b> (its own {@code lines}, or its narration
 * split at line breaks and sentence ends), each line with an <b>emotion</b> from the project's emotion table: its speed
 * is sent to the model, and its pitch (semitones), volume (dB) and reverb (0–1) are put on afterwards with ffmpeg;
 * {@code intensity} (0–1) scales how strongly. Lines are joined with pauses: each emotion's pause after it, a line's or
 * scene's {@code pause_after}, and {@code [pause 0.6]} markers inside the text.</ul>
 * Either way the voice becomes one WAV in Catalog → Audios (kind voice, filed under its video), the scene's word timings
 * come from Connections' word-timing model when there is one, and the scene keeps {@code voice: {audio, duration,
 * words?, style, model, voice, made, lines}}. Making it again moves the old one to Recently deleted.
 */
final class Voice {
    private Voice() {}

    static final List<String> STYLES = List.of("plain", "expressive");
    /** The emotion table every project starts with: speed (× the model's normal), pitch (semitones), volume (dB),
     *  reverb (0–1) and pause (seconds after a line). A project's own table changes or adds rows. */
    static final Map<String, Object> DEFAULT_EMOTIONS = new LinkedHashMap<>();
    static {
        Object[][] rows = {
            {"neutral", 1.0, 0.0, 0.0, 0.0, 0.25}, {"happy", 1.06, 1.0, 1.0, 0.0, 0.25}, {"excited", 1.12, 2.0, 2.0, 0.0, 0.2},
            {"curious", 1.0, 1.0, 0.0, 0.0, 0.35}, {"calm", 0.92, -0.5, -1.0, 0.1, 0.45}, {"sad", 0.86, -1.5, -2.0, 0.1, 0.6},
            {"serious", 0.95, -1.0, 0.0, 0.0, 0.4}, {"dramatic", 0.9, -1.0, 1.0, 0.25, 0.7}, {"whisper", 0.92, 0.0, -6.0, 0.05, 0.35},
            {"angry", 1.08, -0.5, 3.0, 0.0, 0.2}};
        for (Object[] r : rows) DEFAULT_EMOTIONS.put((String) r[0], U.obj("speed", r[1], "pitch", r[2], "volume", r[3], "reverb", r[4], "pause", r[5]));
    }
    private static final double[][] LIMITS = {{0.5, 2}, {-6, 6}, {-12, 12}, {0, 1}, {0, 3}};
    private static final List<String> COLS = List.of("speed", "pitch", "volume", "reverb", "pause");
    static final Pattern PAUSE = Pattern.compile("\\[\\s*pause\\s+([0-9]*\\.?[0-9]+)\\s*s?\\s*]", Pattern.CASE_INSENSITIVE);
    static final int SR = 24000;
    static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    // ------------------------------------------------------------ checking what's sent
    /** A project's emotion table: {name: {speed, pitch, volume, reverb, pause}} (null = the default table). */
    static String emotionsError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map<?, ?> m)) return "emotions must be {name: {speed, pitch, volume, reverb, pause}}";
        if (m.size() > 30) return "at most 30 emotions";
        for (Map.Entry<?, ?> e : m.entrySet()) {
            String name = String.valueOf(e.getKey());
            if (!name.matches("[a-z][a-z0-9 _-]{0,29}")) return "emotion names are lower-case words (at most 30 characters): '" + name + "'";
            if (!(e.getValue() instanceof Map<?, ?> row)) return "emotion '" + name + "' must be {speed, pitch, volume, reverb, pause}";
            for (int i = 0; i < COLS.size(); i++) {
                Object x = U.map(row).get(COLS.get(i));
                if (x == null) continue;
                if (!(x instanceof Number n) || n.doubleValue() < LIMITS[i][0] || n.doubleValue() > LIMITS[i][1])
                    return "emotion '" + name + "': " + COLS.get(i) + " is " + LIMITS[i][0] + " to " + LIMITS[i][1];
            }
        }
        return null;
    }

    static Map<String, Object> cleanEmotions(Object v) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : U.map(v).entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>(), d = U.map(DEFAULT_EMOTIONS.getOrDefault(e.getKey(), DEFAULT_EMOTIONS.get("neutral")));
            for (String c : COLS) row.put(c, U.map(e.getValue()).get(c) instanceof Number n ? n.doubleValue() : d.get(c));
            out.put(e.getKey(), row);
        }
        return out;
    }

    /** The table that applies: the defaults, with the project's own rows over them. */
    static Map<String, Object> emotions(Map<String, Object> project) {
        Map<String, Object> out = new LinkedHashMap<>(DEFAULT_EMOTIONS);
        if (project != null) out.putAll(U.map(project.get("emotions")));
        return out;
    }

    /** A scene's (or a line's) voice fields: emotion, intensity (0–1), speed (0.5–2), pause_after (0–5 s). */
    static String fieldsError(Map<String, Object> m, String where) {
        if (m.get("emotion") != null && !(m.get("emotion") instanceof String s && s.length() <= 30)) return where + "emotion is a word (at most 30 characters)";
        if (m.get("intensity") != null && !(m.get("intensity") instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 1)) return where + "intensity is 0 to 1";
        if (m.get("speed") != null && !(m.get("speed") instanceof Number n && n.doubleValue() >= 0.5 && n.doubleValue() <= 2)) return where + "speed is 0.5 to 2";
        if (m.get("pause_after") != null && !(m.get("pause_after") instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 5)) return where + "pause_after is 0 to 5 seconds";
        return null;
    }

    static String sceneError(Map<String, Object> body) {
        String bad = fieldsError(body, "");
        if (bad != null || body.get("lines") == null) return bad;
        if (!(body.get("lines") instanceof List<?> ls) || ls.size() > 60) return "lines must be a list of at most 60 {text, emotion?, intensity?, speed?, pause_after?}";
        int n = 0;
        for (Object o : ls) {
            n++;
            if (!(o instanceof Map<?, ?> m) || !(U.map(m).get("text") instanceof String t) || t.isBlank() || t.length() > 600) return "line " + n + " needs text (at most 600 characters)";
            bad = fieldsError(U.map(m), "line " + n + ": ");
            if (bad != null) return bad;
        }
        return null;
    }
}
