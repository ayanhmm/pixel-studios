package pixelstudios.voices;

import java.util.Collections;
import pixelstudios.catalog.Deliveries;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * A scene's voice, made on this Mac with any voice model in Connections (role "voice": goonj, Kokoro, or one added
 * later): POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice {model?, voice?, language?, style?}.
 *
 * <p>Two styles, chosen per project or video ({@code voice_style}, or per call):
 * <ul><li><b>plain</b> (the default): the scene's narration in one go, as the model reads it.
 * <li><b>expressive</b> (opt-in): the narration is spoken <b>line by line</b> (its own {@code lines}, or its narration
 * split at line breaks and sentence ends), each line with an <b>emotion</b> from the dialogue deliveries: its speed
 * is sent to the model, and its pitch (semitones), volume (dB) and reverb (0–1) are put on afterwards with ffmpeg;
 * {@code intensity} (0–1) scales how strongly. Lines are joined with pauses: each emotion's pause after it, a line's or
 * scene's {@code pause_after}, and {@code [pause 0.6]} markers inside the text.</ul>
 * Either way the voice becomes one WAV in Catalog → Audios (kind voice, filed under its video), the scene's word timings
 * come from Connections' word-timing model when there is one, and the scene keeps {@code voice: {audio, duration,
 * words?, style, model, voice, made, lines}}. Making it again moves the old one to Recently deleted.
 */
public final class Voice {
    private Voice() {}

    public static final List<String> STYLES = List.of("plain", "expressive");
    static final Pattern PAUSE = Pattern.compile("\\[\\s*pause\\s+([0-9]*\\.?[0-9]+)\\s*s?\\s*]", Pattern.CASE_INSENSITIVE);
    static final int SR = 24000;
    static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    // ------------------------------------------------------------ checking what's sent
    /** The dialogue deliveries that apply (Catalog → Audio → Dialogue delivery, with the project's own values over them; see
     *  Deliveries): {name: {description, speed, pitch, volume, reverb, pause}}. */
    static Map<String, Object> emotions(Map<String, Object> project) { return Deliveries.resolved(project); }

    /** The project as one of its videos speaks: with the deliveries chosen for these (the video's; a sample's) over its own. */
    @SafeVarargs
    static Map<String, Object> withChosen(Map<String, Object> project, Map<String, Object>... over) {
        Map<String, Object> out = project == null ? new LinkedHashMap<>() : new LinkedHashMap<>(project), rows = new LinkedHashMap<>(Util.map(out.get(Keys.EMOTIONS)));
        for (Map<String, Object> o : over) if (o != null) for (Map.Entry<String, Object> e : Util.map(o.get(Keys.EMOTIONS)).entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>(Util.map(rows.get(e.getKey())));
            row.putAll(Util.map(e.getValue()));
            rows.put(e.getKey(), row);
        }
        out.put(Keys.EMOTIONS, rows);
        return out;
    }

    /** A scene's (or a line's) voice fields: emotion, intensity (0–1), speed (0.5–2), pause_after (0–5 s). */
    static String fieldsError(Map<String, Object> m, String where) {
        if (m.get(Keys.EMOTION) != null && !(m.get(Keys.EMOTION) instanceof String s && s.length() <= 30)) return where + "emotion is a word (at most 30 characters)";
        if (m.get(Keys.INTENSITY) != null && !(m.get(Keys.INTENSITY) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 1)) return where + "intensity is 0 to 1";
        if (m.get(Keys.SPEED) != null && !(m.get(Keys.SPEED) instanceof Number n && n.doubleValue() >= 0.5 && n.doubleValue() <= 2)) return where + "speed is 0.5 to 2";
        if (m.get(Keys.PAUSE_AFTER) != null && !(m.get(Keys.PAUSE_AFTER) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 5)) return where + "pause_after is 0 to 5 seconds";
        // (2026-12-29) how to say it, for voice models that take written directions (others leave it out)
        if (m.get(Keys.DIRECTION) != null && !(m.get(Keys.DIRECTION) instanceof String s && s.length() <= VoiceActing.MAX_TEXT)) return where + "direction is text of at most " + VoiceActing.MAX_TEXT + " characters";
        if (m.get(Keys.EMOTION_SAMPLE) != null && !(m.get(Keys.EMOTION_SAMPLE) instanceof String s && s.length() <= 200)) return where + "emotion_sample is the id of a sound in the Library, or of a voice sample in the Catalog";
        return null;
    }

    public static String sceneError(Map<String, Object> body) {
        String bad = fieldsError(body, "");
        if (bad == null) bad = Deliveries.chosenError(body.get(Keys.EMOTIONS));   // its own versions of deliveries
        if (bad != null || body.get(Keys.LINES) == null) return bad;
        if (!(body.get(Keys.LINES) instanceof List<?> ls) || ls.size() > 60) return "lines must be a list of at most 60 {text, emotion?, intensity?, speed?, pause_after?}";
        int n = 0;
        for (Object o : ls) {
            n++;
            if (!(o instanceof Map<?, ?> m) || !(Util.map(m).get(Keys.TEXT) instanceof String t) || t.isBlank() || t.length() > 600) return "line " + n + " needs text (at most 600 characters)";
            bad = fieldsError(Util.map(m), "line " + n + ": ");
            if (bad != null) return bad;
        }
        return null;
    }
}
