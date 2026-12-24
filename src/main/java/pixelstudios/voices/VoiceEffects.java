package pixelstudios.voices;

import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A voice card's effects (2026-12-02; split from the voice studio 2026-12-03, when the studio became an add-on): the
 * voice studio's Clean and Voice settings, kept on the card and checked here even when the voice studio isn't installed
 * (then they're kept, not applied: the page warns). {clean?: {trim_silence, denoise: off|light|strong, rumble, gate,
 * deess, compress, normalize}, voice?: {pitch: -12–12, speed: 0.5–2, bass, treble: -10–10, echo: none|room|hall|cave,
 * look: none|radio|telephone|robot, autotune: off|soft|hard, key: auto|C…B, scale: auto|chromatic|major|minor},
 * preset?, eq?: an equaliser's id (2026-12-18, the voice studio's equalisers)}. Also the studio's working folder and its WAV conversion, which the scene's Upload uses too.
 */
public final class VoiceEffects {
    private VoiceEffects() {}

    static final List<String> CLEAN = List.of("trim_silence", "denoise", "rumble", "gate", "deess", "compress", "normalize");
    static final List<String> VOICE = List.of("pitch", "speed", "echo", "look", "bass", "treble", "autotune", "key", "scale");
    // what each setting may be, here and in the voice studio (a list's first value is the studio's default)
    public static final List<String> KEYS = List.of("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B", "auto");
    public static final List<String> DENOISE = List.of("off", "light", "strong");
    public static final List<String> ECHO = List.of("none", "room", "hall", "cave");
    public static final List<String> LOOK = List.of("none", "radio", "telephone", "robot");
    public static final List<String> AUTOTUNE = List.of("off", "soft", "hard");
    public static final List<String> SCALE = List.of("chromatic", "auto", "major", "minor");
    public record Range(double lo, double hi) {}
    public static final Range PITCH = new Range(-12, 12), SPEED = new Range(0.5, 2), BASS = new Range(-10, 10), TREBLE = new Range(-10, 10);

    /** The voice studio's working folder (takes and previews; kept/ holds saved voices' takes). */
    public static Path dir() { return CatalogFiles.get().audioFiles().resolve("voice-studio"); }

    /** A file made 48 kHz mono WAV. */
    public static void toWav(Path in, Path out) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-nostdin", "-i", in.toString(), "-vn", "-ac", "1", "-ar", "48000", "-c:a", "pcm_s16le", out.toString()));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String log = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        if (p.waitFor() != 0) throw new IOException(Util.withToolAdvice("ffmpeg: " + Util.head(log.strip(), 400)));
    }

    /** Why these effects can't be kept, or null. */
    public static String error(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "effects is {clean, voice} (the voice studio's settings)";
        Map<String, Object> m = Util.map(v);
        for (String k : m.keySet()) if (!List.of("clean", "voice", "preset", "eq").contains(k)) return "effects has clean, voice, preset and eq, not " + k;
        if (m.get("eq") != null && !(m.get("eq") instanceof String s && s.matches("[A-Za-z0-9_-]{0,80}"))) return "effects.eq is an equaliser's id";
        for (String k : List.of("clean", "voice")) if (m.get(k) != null && !(m.get(k) instanceof Map)) return "effects." + k + " is an object";
        Map<String, Object> c = Util.map(m.get(Keys.CLEAN)), vo = Util.map(m.get(Keys.VOICE));
        for (String k : c.keySet()) if (!CLEAN.contains(k)) return "effects.clean: no setting " + k;
        for (String k : vo.keySet()) if (!VOICE.contains(k)) return "effects.voice: no setting " + k;
        for (String k : CLEAN) if (!k.equals("denoise") && c.get(k) != null && !(c.get(k) instanceof Boolean)) return "effects: " + k + " is true or false";
        String bad = pick(c, "denoise", DENOISE);
        if (bad == null) bad = range(vo, "pitch", PITCH);
        if (bad == null) bad = range(vo, "speed", SPEED);
        if (bad == null) bad = range(vo, "bass", BASS);
        if (bad == null) bad = range(vo, "treble", TREBLE);
        if (bad == null) bad = pick(vo, "echo", ECHO);
        if (bad == null) bad = pick(vo, "look", LOOK);
        if (bad == null) bad = pick(vo, "autotune", AUTOTUNE);
        if (bad == null) bad = pick(vo, "key", KEYS);
        if (bad == null) bad = pick(vo, "scale", SCALE);
        return bad == null ? null : "effects: " + bad;
    }

    /** Whether they change anything (all at their defaults: nothing to do). */
    public static boolean any(Map<String, Object> fx) {
        Map<String, Object> c = Util.map(fx.get(Keys.CLEAN)), v = Util.map(fx.get(Keys.VOICE));
        for (String k : CLEAN) if (k.equals("denoise") ? c.get(k) != null && !"off".equals(Util.str(c, k)) : Boolean.TRUE.equals(c.get(k))) return true;
        for (String k : List.of("pitch", "bass", "treble")) if (v.get(k) instanceof Number n && n.doubleValue() != 0) return true;
        if (v.get(Keys.SPEED) instanceof Number n && n.doubleValue() != 1) return true;
        for (String k : List.of("echo", "look")) if (v.get(k) != null && !"none".equals(Util.str(v, k))) return true;
        String eq = Util.str(fx, "eq");   // (2026-12-18) an equaliser
        if (!eq.isEmpty() && !"off".equals(eq) && !"flat".equals(eq)) return true;
        return v.get(Keys.AUTOTUNE) != null && !"off".equals(Util.str(v, Keys.AUTOTUNE));
    }

    private static String range(Map<String, Object> m, String k, Range r) {
        if (m.get(k) == null) return null;
        double lo = r.lo(), hi = r.hi();
        return m.get(k) instanceof Number n && n.doubleValue() >= lo && n.doubleValue() <= hi ? null : k + " is " + (lo == Math.rint(lo) ? String.valueOf((long) lo) : String.valueOf(lo)) + " to " + (long) hi;
    }
    private static String pick(Map<String, Object> m, String k, List<String> ok) {
        return m.get(k) == null || ok.contains(String.valueOf(m.get(k))) ? null : k + " is " + String.join(", ", ok);
    }
}
