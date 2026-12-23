package pixelstudios.addons.voicestudio.validation;

import pixelstudios.addons.voicestudio.api.Equalisers;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** (2026-12-18) Whether an equaliser can be used or kept. What is wrong is an IllegalArgumentException saying what. */
public final class EqualiserValidator {
    private EqualiserValidator() {}

    /** The equaliser {bands, gain} with only its known fields, each band checked; throws when one is wrong. */
    public static Map<String, Object> eq(Object v) {
        if (!(v instanceof Map)) throw new IllegalArgumentException("An equaliser is {bands, gain}.");
        Map<String, Object> m = Util.map(v);
        for (String k : m.keySet()) if (!List.of("id", "name", "about", "bands", "gain", "built_in").contains(k)) throw new IllegalArgumentException("An equaliser has bands and gain, not " + k);
        if (m.get(VoiceStudioKeys.BANDS) != null && !(m.get(VoiceStudioKeys.BANDS) instanceof List)) throw new IllegalArgumentException("bands is a list");
        List<Map<String, Object>> in = Util.maps(m.get(VoiceStudioKeys.BANDS));
        if (in.size() > Equalisers.MAX_BANDS) throw new IllegalArgumentException("An equaliser has at most " + Equalisers.MAX_BANDS + " bands.");
        List<Object> bands = new ArrayList<>();
        for (Map<String, Object> b : in) bands.add(band(b));
        return new LinkedHashMap<>(Util.obj(VoiceStudioKeys.BANDS, bands, VoiceStudioKeys.GAIN, Values.num(m, "gain", -Equalisers.MAX_OUTPUT, Equalisers.MAX_OUTPUT, 0)));
    }

    private static Map<String, Object> band(Map<String, Object> b) {
        for (String k : b.keySet()) if (!List.of("type", "freq", "gain", "q", "slope", "on").contains(k)) throw new IllegalArgumentException("A band has type, freq, gain, q, slope and on, not " + k);
        if (b.get(Keys.TYPE) == null) throw new IllegalArgumentException("A band needs its type: " + String.join(", ", Equalisers.TYPES));
        String type = Values.pick(b, "type", Equalisers.TYPES);
        if (b.get(VoiceStudioKeys.FREQ) == null) throw new IllegalArgumentException("A band needs its freq (Hz).");
        Map<String, Object> out = new LinkedHashMap<>(Util.obj(Keys.TYPE, type, VoiceStudioKeys.FREQ, Values.num(b, "freq", Equalisers.MIN_FREQ, Equalisers.MAX_FREQ, 1000)));
        if (Equalisers.WITH_GAIN.contains(type)) out.put(VoiceStudioKeys.GAIN, Values.num(b, "gain", -Equalisers.MAX_GAIN, Equalisers.MAX_GAIN, 0));
        if (Equalisers.WITH_Q.contains(type)) out.put(Keys.Q, Values.num(b, "q", Equalisers.MIN_Q, Equalisers.MAX_Q, type.equals("notch") ? 10 : 1));
        if (type.endsWith("_cut")) {
            Object s = b.get(VoiceStudioKeys.SLOPE) == null ? 12 : b.get(VoiceStudioKeys.SLOPE);
            if (!(s instanceof Number n) || !Equalisers.SLOPES.contains(n.intValue()) || n.doubleValue() != n.intValue()) throw new IllegalArgumentException("slope is 12 or 24 (dB an octave)");
            out.put(VoiceStudioKeys.SLOPE, ((Number) s).intValue());
        }
        if (b.get(Keys.ON) != null) {
            if (!(b.get(Keys.ON) instanceof Boolean on)) throw new IllegalArgumentException("on is true or false");
            if (!on) out.put(Keys.ON, false);
        }
        return out;
    }

    /** Why an equaliser can't have this name, or null. */
    public static String nameError(String name) {
        return name.isEmpty() || name.length() > Equalisers.MAX_NAME ? "Give the equaliser a name of 1 to " + Equalisers.MAX_NAME + " characters." : null;
    }

    /** What an equaliser of the owner's may be called by: eq- and six hex digits. */
    public static boolean isOwnId(String id) { return id.matches("eq-" + Util.ID_TAIL); }
}
