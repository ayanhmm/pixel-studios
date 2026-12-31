package pixelstudios.addons.voicestudio.validation;

import pixelstudios.addons.voicestudio.api.BeatPatterns;
import pixelstudios.addons.voicestudio.api.Mood;
import pixelstudios.addons.voicestudio.api.Moods;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.util.Keys;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-30, owner) A music bed's beat and its volumes. {@code beat: {bars: 1–4, swing: 0–50, rows: {kick, snare, clap, hat,
 * open_hat, bass808, dhol, shaker}}}, each row 16 steps a bar of {@code . 1 2 3} ({@code r t} hi-hat rolls on the closed hi-hat
 * only); rows left out are silent; {@code beat: null} is no beat. Left out, a mood that starts with a beat gets its ready beat and
 * the others none, so old settings make the same track as before. {@code volumes: {instrument or row: 0–200}} in percent, 0 is
 * muted; 100 is left out.
 */
public final class BeatSettingsValidator {
    private BeatSettingsValidator() {}

    public static final String BEAT_ERROR = "beat is {bars: 1 to 4, swing: 0 to 50, rows: {" + String.join(", ", BeatPatterns.ROWS) + "}}, or null for no beat";

    /** The beat checked, or the mood's ready beat when left out; null for none. */
    public static Map<String, Object> beat(Map<String, Object> in, Mood mood) {
        if (!in.containsKey(VoiceStudioKeys.BEAT)) return mood.beat() == null ? null : ready(BeatPatterns.PATTERNS.get(mood.beat()));
        Object v = in.get(VoiceStudioKeys.BEAT);
        if (v == null) return null;
        if (!(v instanceof Map<?, ?> b)) throw new IllegalArgumentException(BEAT_ERROR);
        for (Object k : b.keySet()) if (!List.of(VoiceStudioKeys.BARS, Keys.SWING, VoiceStudioKeys.ROWS).contains(String.valueOf(k))) throw new IllegalArgumentException(BEAT_ERROR + ", not “" + k + "”");
        int bars = whole(b.get(VoiceStudioKeys.BARS), 1, BeatPatterns.MAX_BARS, 1, "beat bars is 1 to 4");
        int swing = whole(b.get(Keys.SWING), 0, BeatPatterns.MAX_SWING, 0, "beat swing is 0 to 50 (percent)");
        Map<String, Object> rows = new LinkedHashMap<>();
        Object r = b.get(VoiceStudioKeys.ROWS);
        if (r != null && !(r instanceof Map<?, ?>)) throw new IllegalArgumentException(BEAT_ERROR);
        Map<?, ?> given = r == null ? Map.of() : (Map<?, ?>) r;
        for (Object k : given.keySet()) if (!BeatPatterns.ROWS.contains(String.valueOf(k))) throw new IllegalArgumentException("a beat row is one of " + String.join(", ", BeatPatterns.ROWS) + ", not “" + k + "”");
        int steps = BeatPatterns.STEPS * bars;
        for (String row : BeatPatterns.ROWS) {
            Object o = given.get(row);
            String s = o == null ? ".".repeat(steps) : String.valueOf(o);
            String ok = row.equals(BeatPatterns.HAT) ? "[.123rt]" : "[.123]";
            if (!(o == null || o instanceof String) || s.length() != steps || !s.matches(ok + "*"))
                throw new IllegalArgumentException("the beat's " + row + " row is " + steps + " steps (16 a bar) of . 1 2 3" + (row.equals(BeatPatterns.HAT) ? " r t" : ""));
            rows.put(row, s);
        }
        return out(bars, swing, rows);
    }

    /** A ready pattern as beat settings. */
    public static Map<String, Object> ready(BeatPatterns.Pattern p) { return out(p.bars(), p.swing(), new LinkedHashMap<>(p.rows())); }

    private static Map<String, Object> out(int bars, int swing, Map<String, ?> rows) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put(VoiceStudioKeys.BARS, bars);
        o.put(Keys.SWING, swing);
        o.put(VoiceStudioKeys.ROWS, new LinkedHashMap<String, Object>(rows));
        return o;
    }

    /** The volumes checked: only the ones that aren't 100; null when none. */
    public static Map<String, Object> volumes(Object v) {
        if (v == null) return null;
        List<String> names = new ArrayList<>(Moods.INSTRUMENTS);
        names.addAll(BeatPatterns.ROWS);
        String err = "volumes is {an instrument or a beat row: 0 to 200 (percent; 0 is muted)}: " + String.join(", ", names);
        if (!(v instanceof Map<?, ?> m)) throw new IllegalArgumentException(err);
        Map<String, Object> out = new LinkedHashMap<>();
        for (String n : names) {
            if (!m.containsKey(n)) continue;
            int x = whole(m.get(n), 0, 200, 100, err);
            if (x != 100) out.put(n, x);
        }
        for (Object k : m.keySet()) if (!names.contains(String.valueOf(k))) throw new IllegalArgumentException(err);
        return out.isEmpty() ? null : out;
    }

    private static int whole(Object o, int lo, int hi, int dflt, String err) {
        if (o == null) return dflt;
        if (!(o instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue()) || n.doubleValue() < lo || n.doubleValue() > hi) throw new IllegalArgumentException(err);
        return n.intValue();
    }
}
