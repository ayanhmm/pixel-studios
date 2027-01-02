package pixelstudios.addons.voicestudio.api;

import java.util.List;

/**
 * (2026-12-18, asked by the owner) The equaliser's kinds of band, and its limits (the ready-made equalisers are files: validation.ReadyEqualisers). An equaliser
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
    // (2027-01-02) The ready-made equalisers are cards in resources/configs/catalog/equalisers/ (validation.ReadyEqualisers).
}
