package pixelstudios.addons.voicestudio.validation;

import pixelstudios.addons.voicestudio.api.VoiceLimits;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-30, owner) A voice's backing music: the song played while recording, and, with save on, mixed under the voice.
 * {@code backing = {audio, from?, listen?, count_in?, nudge?, save?, volume?}}: a Catalog audio, where in it to start
 * (seconds), how loud while recording (0 to 100), bars of count-in (0 to 2), the voice moved earlier or later (-500 to 500 ms),
 * whether the song is saved with the voice, and the music's loudness in it (0 to 200). A take recorded with it carries
 * {@code backing_at}: where in the song it started (seconds).
 */
public final class BackingValidator {
    private BackingValidator() {}

    public static final String ERROR = "backing is {audio, from: 0 to 600 s, listen: 0 to 100, count_in: 0 to 2 bars, nudge: -500 to 500 ms, save: true or false, volume: 0 to 200}";
    static final List<String> FIELDS = List.of(Keys.AUDIO, Keys.FROM, VoiceStudioKeys.LISTEN, VoiceStudioKeys.COUNT_IN, VoiceStudioKeys.NUDGE, VoiceStudioKeys.SAVE, Keys.VOLUME);

    /** The plan's backing as kept, or null when it has none. Throws with a plain message when it is wrong. */
    public static Map<String, Object> backing(Map<String, Object> plan) {
        Object v = plan.get(VoiceStudioKeys.BACKING);
        if (v == null) return null;
        if (!(v instanceof Map<?, ?> m) || !(m.get(Keys.AUDIO) instanceof String a) || a.isBlank()) throw new IllegalArgumentException(ERROR);
        for (Object k : m.keySet()) if (!FIELDS.contains(String.valueOf(k))) throw new IllegalArgumentException(ERROR);
        Map<String, Object> b = Util.map(v), out = new LinkedHashMap<>();
        out.put(Keys.AUDIO, a);
        out.put(Keys.FROM, Util.round3(num(b, Keys.FROM, 0, VoiceLimits.MAX_SECONDS, 0)));
        out.put(VoiceStudioKeys.LISTEN, (int) num(b, VoiceStudioKeys.LISTEN, 0, 100, 60));
        out.put(VoiceStudioKeys.COUNT_IN, (int) num(b, VoiceStudioKeys.COUNT_IN, 0, 2, 1));
        out.put(VoiceStudioKeys.NUDGE, (int) num(b, VoiceStudioKeys.NUDGE, -500, 500, 0));
        Object save = b.get(VoiceStudioKeys.SAVE);
        if (save != null && !(save instanceof Boolean)) throw new IllegalArgumentException(ERROR);
        out.put(VoiceStudioKeys.SAVE, Boolean.TRUE.equals(save));
        out.put(Keys.VOLUME, (int) num(b, Keys.VOLUME, 0, 200, 70));
        return out;
    }

    /** With save on: the one take recorded with the music, else why it can't be saved together. */
    public static Map<String, Object> savedTake(Map<String, Object> plan) {
        List<Map<String, Object>> ps = Util.maps(plan.get(Keys.PIECES));
        if (ps.size() != 1 || !(ps.get(0).get(VoiceStudioKeys.BACKING_AT) instanceof Number n) || !Double.isFinite(n.doubleValue()) || Math.abs(n.doubleValue()) > VoiceLimits.MAX_SECONDS)
            throw new IllegalArgumentException("To save the backing music with the voice, keep just one take, recorded with this music.");
        return ps.get(0);
    }

    private static double num(Map<String, Object> m, String k, double lo, double hi, double def) {
        Object v = m.get(k);
        if (v == null) return def;
        if (!(v instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() < lo || n.doubleValue() > hi) throw new IllegalArgumentException(ERROR);
        return n.doubleValue();
    }
}
