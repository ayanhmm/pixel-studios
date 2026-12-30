package pixelstudios.addons.audiobridge.validation;

import pixelstudios.addons.audiobridge.api.AudioBridgeKeys;
import pixelstudios.addons.audiobridge.beats.StrongBeats;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Checks beats sent from the beat tool before they are kept: {@code {beats: [seconds…], strong: [seconds…], bar, tempo?}}.
 * Every beat from 0 to the sound's length, in order, at least 0.1 s apart, at most 6,000 of them; each strong beat one of
 * the beats; bar 3, 4, 6, 7 or 8. The tempo, when not sent, is worked out from the beats.
 */
public final class BeatsValidator {
    private BeatsValidator() {}

    public static final String ERROR = "beats is {beats: times in seconds, in order, at least 0.1 s apart, within the sound; strong: some of those times; bar: 3, 4, 6, 7 or 8}";
    static final double CLOSEST = 0.1;
    static final int MOST = 6000;

    /** The beats as kept (times to the millisecond), or null when they can't be kept. */
    public static Map<String, Object> clean(Map<String, Object> body, double length) {
        for (Object k : body.keySet()) if (!List.of(AudioBridgeKeys.BEATS, AudioBridgeKeys.STRONG, AudioBridgeKeys.BAR, AudioBridgeKeys.TEMPO).contains(String.valueOf(k))) return null;
        List<Double> beats = times(body.get(AudioBridgeKeys.BEATS), length);
        if (beats == null || beats.size() > MOST) return null;
        for (int i = 1; i < beats.size(); i++) if (beats.get(i) - beats.get(i - 1) < CLOSEST - 1e-9) return null;
        List<Double> strong = times(body.get(AudioBridgeKeys.STRONG) == null ? List.of() : body.get(AudioBridgeKeys.STRONG), length);
        if (strong == null) return null;
        for (double s : strong) if (!beats.contains(s)) return null;
        Object bar = body.getOrDefault(AudioBridgeKeys.BAR, 4L);
        if (!(bar instanceof Number b) || b.doubleValue() != Math.rint(b.doubleValue()) || !StrongBeats.allowed(b.intValue())) return null;
        Object tempo = body.get(AudioBridgeKeys.TEMPO);
        if (tempo != null && (!(tempo instanceof Number t) || !Double.isFinite(t.doubleValue()) || t.doubleValue() < 20 || t.doubleValue() > 300)) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(AudioBridgeKeys.TEMPO, tempo instanceof Number t ? Util.round2(t.doubleValue()) : tempoOf(beats));
        out.put(AudioBridgeKeys.BAR, ((Number) bar).intValue());
        out.put(AudioBridgeKeys.BEATS, new ArrayList<Object>(beats));
        out.put(AudioBridgeKeys.STRONG, new ArrayList<Object>(strong));
        return out;
    }

    /** The middle gap between beats as a tempo (0 with fewer than two beats). */
    public static double tempoOf(List<Double> beats) {
        if (beats.size() < 2) return 0;
        double[] gaps = new double[beats.size() - 1];
        for (int i = 1; i < beats.size(); i++) gaps[i - 1] = beats.get(i) - beats.get(i - 1);
        java.util.Arrays.sort(gaps);
        return Math.max(20, Math.min(300, Util.round2(60 / gaps[gaps.length / 2])));
    }

    private static List<Double> times(Object v, double length) {
        if (!(v instanceof List<?> l)) return null;
        List<Double> out = new ArrayList<>();
        double last = -1;
        for (Object o : l) {
            if (!(o instanceof Number n) || !Double.isFinite(n.doubleValue())) return null;
            double t = Util.round3(n.doubleValue());
            if (t < 0 || t > length + 0.001 || t <= last) return null;
            out.add(t);
            last = t;
        }
        return out;
    }
}
