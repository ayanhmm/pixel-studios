package pixelstudios.addons.voicestudio.validation;

import pixelstudios.addons.voicestudio.api.SfxrFormat;
import pixelstudios.addons.voicestudio.api.SfxrFormat.Param;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 📝 Sounds written as text in an existing format: sfxr / jsfxr (2026-12-09, owner: a code-based sound generator "in a strict
 * format ... like SVG is for pictures ... some already existing format, not something new"). sfxr is Dr. Petter's well-known
 * retro sound-effect maker (public domain), and jsfxr writes a sound as a small JSON object of fixed parameters, which many
 * tools and AI agents already know: {@code {"wave_type": 0, "p_base_freq": 0.3, "p_env_decay": 0.4, …}}. It is a parameter
 * list, not a program: the studio checks every name and number against fixed ranges and renders the sound itself, so
 * nothing pasted can run anything. Best at coins, lasers, explosions, power-ups, hits, jumps and blips (game-style effects);
 * for bells, whooshes and beds the layers maker ({@link RecipeValidator}) is better.
 *
 * <p>The format: {@code wave_type} 0 square, 1 saw, 2 sine, 3 noise; {@code p_env_attack, p_env_sustain, p_env_punch,
 * p_env_decay} (0–1), {@code p_base_freq, p_freq_limit} (0–1), {@code p_freq_ramp, p_freq_dramp} (-1–1), {@code p_vib_strength,
 * p_vib_speed} (0–1), {@code p_arp_mod} (-1–1), {@code p_arp_speed} (0–1), {@code p_duty} (0–1), {@code p_duty_ramp} (-1–1),
 * {@code p_repeat_speed} (0–1), {@code p_pha_offset, p_pha_ramp} (-1–1), {@code p_lpf_freq, p_lpf_resonance} (0–1), {@code
 * p_lpf_ramp} (-1–1), {@code p_hpf_freq} (0–1), {@code p_hpf_ramp} (-1–1), {@code sound_vol} (0–1); {@code oldParams, sample_rate,
 * sample_size} are accepted as jsfxr writes them. Anything left out is the neutral value.
 */
public final class SfxrValidator {
    private SfxrValidator() {}

    private static final List<String> EXTRA = List.of("wave_type", "oldParams", "sample_rate", "sample_size");
    private static final List<Integer> RATES = List.of(5512, 11025, 22050, 44100);

    // ------------------------------------------------------------ checking

    /** The parameters checked and filled in (anything left out is neutral). IllegalArgumentException says what is wrong. */
    public static Map<String, Object> params(Map<String, Object> in) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : in.keySet())
            if (!EXTRA.contains(k) && SfxrFormat.PARAMS.stream().noneMatch((p) -> p.name().equals(k))) throw new IllegalArgumentException("“" + k + "” isn't a sfxr parameter (a sound has wave_type and " + SfxrFormat.PARAMS.stream().map(Param::name).reduce((a, b) -> a + ", " + b).orElse("") + ").");
        Object w = in.get(VoiceStudioKeys.WAVE_TYPE);
        if (w != null && !(w instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 3 && n.doubleValue() == Math.rint(n.doubleValue()))) throw new IllegalArgumentException("wave_type is 0 (square), 1 (saw), 2 (sine) or 3 (noise)");
        out.put(VoiceStudioKeys.WAVE_TYPE, w == null ? 0 : ((Number) w).intValue());
        for (Param p : SfxrFormat.PARAMS) {
            Object v = in.get(p.name());
            if (v != null && !(v instanceof Number n && Double.isFinite(n.doubleValue()) && n.doubleValue() >= p.min() && n.doubleValue() <= p.max()))
                throw new IllegalArgumentException(p.name() + " is " + fmt(p.min()) + " to " + fmt(p.max()));
            out.put(p.name(), v == null ? p.neutral() : Math.round(((Number) v).doubleValue() * 1e6) / 1e6);
        }
        if (in.get(VoiceStudioKeys.OLD_PARAMS) != null && !(in.get(VoiceStudioKeys.OLD_PARAMS) instanceof Boolean)) throw new IllegalArgumentException("oldParams is true or false");
        if (in.get(VoiceStudioKeys.SAMPLE_RATE) != null && !(in.get(VoiceStudioKeys.SAMPLE_RATE) instanceof Number n && RATES.contains(n.intValue()))) throw new IllegalArgumentException("sample_rate is " + RATES);
        if (in.get(VoiceStudioKeys.SAMPLE_SIZE) != null && !(in.get(VoiceStudioKeys.SAMPLE_SIZE) instanceof Number n && (n.intValue() == 8 || n.intValue() == 16))) throw new IllegalArgumentException("sample_size is 8 or 16");
        return out;
    }
    private static String fmt(double v) { return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v); }

    /** The kind of sound asked for, one of the format's. */
    public static String preset(String id) {
        if (!SfxrFormat.PRESETS.contains(id)) throw new IllegalArgumentException("preset is " + String.join(", ", SfxrFormat.PRESETS));
        return id;
    }

    /** The seed asked for, or null when none was. */
    public static Long seed(Object sd) {
        if (sd != null && !(sd instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= Integer.MAX_VALUE && n.doubleValue() == Math.rint(n.doubleValue()))) throw new IllegalArgumentException("seed is a whole number, 0 to 2147483647");
        return sd == null ? null : ((Number) sd).longValue();
    }
}
