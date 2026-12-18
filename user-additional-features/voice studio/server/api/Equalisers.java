package pixelstudios.addons.voicestudio.api;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-18, asked by the owner) The equaliser's kinds of band, its limits and its ready-made equalisers. An equaliser
 * is {bands: [{type, freq, gain?, q?, slope?, on?}] (0 to 8), gain?: the output, -12 to 12 dB}. Each kind of band is the
 * one the page draws with the browser's own filters and ffmpeg plays back the same way (EqualiserFilters):
 * low_cut and high_cut (12 or 24 dB an octave), low_shelf and high_shelf (gain), bell (gain and q) and notch (q).
 * The ready-made ones follow common advice for voices (a cut below 80 Hz, less of the "mud" near 300 Hz, more presence
 * near 3 kHz and air near 10 kHz) and for music under a voice (room made near 2.5 kHz).
 */
public final class Equalisers {
    private Equalisers() {}

    public static final List<String> TYPES = List.of("low_cut", "low_shelf", "bell", "notch", "high_shelf", "high_cut");
    /** The kinds that have a gain, and those that have a q (how narrow). */
    public static final List<String> WITH_GAIN = List.of("low_shelf", "bell", "high_shelf"), WITH_Q = List.of("bell", "notch");
    public static final List<Integer> SLOPES = List.of(12, 24);
    public static final int MAX_BANDS = 8, MAX_OWN = 40, MAX_NAME = 40;
    public static final double MIN_FREQ = 20, MAX_FREQ = 20000, MAX_GAIN = 18, MIN_Q = 0.1, MAX_Q = 10, MAX_OUTPUT = 12;
    /** A preview plays at most this many seconds. */
    public static final double MAX_PREVIEW = 60;

    private static Map<String, Object> band(String type, double freq, double gain, double q) {
        Map<String, Object> b = new LinkedHashMap<>(Util.obj(Keys.TYPE, type, VoiceStudioKeys.FREQ, freq));
        if (WITH_GAIN.contains(type)) b.put(VoiceStudioKeys.GAIN, gain);
        if (WITH_Q.contains(type)) b.put(Keys.Q, q);
        if (type.endsWith("_cut")) b.put(VoiceStudioKeys.SLOPE, 12);
        return b;
    }
    private static Map<String, Object> eq(String id, String name, String about, double gain, List<Object> bands) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(Util.obj(Keys.ID, id, Keys.NAME, name, VoiceStudioKeys.ABOUT, about, VoiceStudioKeys.BANDS, bands, VoiceStudioKeys.GAIN, gain)));
    }

    /** The ready-made equalisers, by id (their ids never change: videos and voice cards keep them). */
    public static final Map<String, Map<String, Object>> READY = Collections.unmodifiableMap(ready());

    private static Map<String, Map<String, Object>> ready() {
        Map<String, Map<String, Object>> m = new LinkedHashMap<>();
        for (Map<String, Object> e : List.of(
                eq("flat", "Flat", "No change.", 0, List.of()),
                eq("voice_clarity", "Voice clarity", "A clearer voice: rumble cut, less mud, more presence and air.", 0,
                        List.of(band("low_cut", 80, 0, 0), band("bell", 250, -2, 1), band("bell", 3000, 3, 1), band("high_shelf", 10000, 2, 0))),
                eq("warm_narrator", "Warm narrator", "A fuller, softer voice for calm narration.", 0,
                        List.of(band("low_cut", 70, 0, 0), band("low_shelf", 180, 2.5, 0), band("bell", 3500, 1, 1), band("high_shelf", 9000, -2, 0))),
                eq("podcast", "Podcast", "A close, even voice: cut low, less boxiness, more presence.", 0,
                        List.of(band("low_cut", 90, 0, 0), band("bell", 400, -3, 1.2), band("bell", 2500, 2.5, 0.9), band("high_shelf", 8000, 1.5, 0))),
                eq("remove_mud", "Remove mud", "Less of the boomy, boxy sound near 300 Hz.", 0, List.of(band("bell", 300, -4, 1.4))),
                eq("under_voice", "Under a voice", "For music under a voice: room made where the voice is clearest.", 0,
                        List.of(band("low_cut", 40, 0, 0), band("bell", 2500, -5, 0.8), band("high_shelf", 9000, -2, 0))),
                eq("bass_boost", "Bass boost", "More low end.", -2, List.of(band("low_shelf", 110, 6, 0))),
                eq("brighten", "Brighten", "More sparkle on top.", -1, List.of(band("high_shelf", 6000, 4, 0))),
                eq("remove_hum", "Remove hum", "Narrow cuts at 50, 100 and 150 Hz for mains hum.", 0,
                        List.of(band("notch", 50, 0, 10), band("notch", 100, 0, 10), band("notch", 150, 0, 10)))))
            m.put(Util.str(e, Keys.ID), e);
        return m;
    }
}
