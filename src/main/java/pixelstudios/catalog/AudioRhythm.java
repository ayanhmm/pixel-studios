package pixelstudios.catalog;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-30, owner) A sound's rhythm, kept on its record when someone knows it: {@code rhythm = {tempo, first, bar}}:
 * beats a minute (20 to 300), the first beat's time in seconds and the beats in a bar (2 to 12). A music bed made in the voice
 * studio writes it, and so does a song saved with backing music; any add-on that finds beats may read it instead of
 * listening again. It changes nothing about how the sound plays. Saved with {@code POST /api/audio/<id>} ({@code rhythm: null}
 * takes it away).
 */
public final class AudioRhythm {
    private AudioRhythm() {}

    public static final String TEMPO = "tempo", FIRST = "first", BAR = "bar";
    public static final String ERROR = "rhythm is {\"tempo\": 20 to 300 beats a minute, \"first\": the first beat in seconds (0 to 600), \"bar\": 2 to 12 beats in a bar}";

    /** Why a rhythm can't be saved, or null (null takes it away). */
    public static String error(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map<?, ?> m)) return ERROR;
        if (!(m.get(TEMPO) instanceof Number t) || !Double.isFinite(t.doubleValue()) || t.doubleValue() < 20 || t.doubleValue() > 300) return ERROR;
        if (m.get(FIRST) != null && (!(m.get(FIRST) instanceof Number f) || !Double.isFinite(f.doubleValue()) || f.doubleValue() < 0 || f.doubleValue() > 600)) return ERROR;
        if (m.get(BAR) != null && (!(m.get(BAR) instanceof Number b) || b.doubleValue() != Math.rint(b.doubleValue()) || b.intValue() < 2 || b.intValue() > 12)) return ERROR;
        for (Object k : m.keySet()) if (!List.of(TEMPO, FIRST, BAR).contains(String.valueOf(k))) return ERROR;
        return null;
    }

    /** The rhythm as saved: tempo to two decimals, first to the millisecond, bar 4 when not given. */
    public static Map<String, Object> clean(Map<String, Object> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(TEMPO, Math.round(Util.num(m, TEMPO) * 100) / 100.0);
        out.put(FIRST, Math.round((m.get(FIRST) instanceof Number f ? f.doubleValue() : 0) * 1000) / 1000.0);
        out.put(BAR, m.get(BAR) instanceof Number b ? b.intValue() : 4);
        return out;
    }

    /** Puts body's rhythm on a sound's record (or takes it away); nothing when body doesn't have one. */
    public static void apply(Map<String, Object> audio, Map<String, Object> body) {
        if (!body.containsKey(Keys.RHYTHM)) return;
        Object v = body.get(Keys.RHYTHM);
        if (v == null) audio.remove(Keys.RHYTHM);
        else audio.put(Keys.RHYTHM, clean(Util.map(v)));
    }
}
