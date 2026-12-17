package pixelstudios.addons.voicestudio.validation;

import pixelstudios.addons.voicestudio.api.RecipeFormat;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 🔊 Sound effects from recipes (2026-12-09, asked by the owner: "can we have an option to add code pieces or something in the
 * voice studio to create sound effects?"; he chose recipes over pasted code): a sound effect is a short list of layers,
 * plain settings the studio checks and then renders itself, so nothing anyone pastes ever runs. Like the music beds it is
 * Java only, no samples, no AI model; the same recipe always gives the same sound (noise is drawn from the recipe's seed).
 *
 * <p>A recipe: {@code {length: 0.1–10 s, reverb?: 0–60 %, seed?: whole number, layers: [layer] (1–8)}}. A layer:
 * <ul>
 * <li>{@code source}: sine | triangle | square | saw | noise-white | noise-pink | noise-brown; {@code freq} (20–12000 Hz) and
 *     {@code freq_end} (it glides there, for whooshes, drops and zaps), {@code harmonics} (1–8, a sine only), {@code
 *     wobble_rate} (0.1–30 Hz) and {@code wobble_depth} (0–50 %) of the pitch;</li>
 * <li>{@code start} and {@code dur} (seconds; the layer lasts to the end by default), its shape: {@code attack}, {@code hold},
 *     {@code decay} (time for the sound to fall to a third), {@code release} (fade out at its end), {@code gain} (0–100 %);</li>
 * <li>{@code filter: {type: low | high | band, freq, freq_end?, q?}} (sweeps from freq to freq_end), {@code echo: {delay,
 *     feedback}} and {@code repeat: {count, every}} (the layer again, count times, every so many seconds).</li>
 * </ul>
 */
public final class RecipeValidator {
    private RecipeValidator() {}

    private static final List<String> LAYER_KEYS = List.of("source", "freq", "freq_end", "harmonics", "wobble_rate", "wobble_depth", "start", "dur", "attack", "hold", "decay", "release", "gain", "filter", "echo", "repeat");

    // ------------------------------------------------------------ checking

    private static double num(Map<String, Object> m, String k, double lo, double hi, double dflt) { return Values.num(m, k, lo, hi, dflt); }
    private static void only(Map<String, Object> m, List<String> ok, String what) {
        for (String k : m.keySet()) if (!ok.contains(k)) throw new IllegalArgumentException(what + " has " + String.join(", ", ok) + ", not “" + k + "”.");
    }
    private static Map<String, Object> group(Map<String, Object> l, String k) {
        if (l.get(k) == null) return null;
        if (!(l.get(k) instanceof Map<?, ?> m)) throw new IllegalArgumentException(k + " is a group of settings");
        return Util.map(m);
    }

    /** The recipe checked and filled in (a seed left out is drawn). IllegalArgumentException says what is wrong, naming the layer. */
    public static Map<String, Object> recipe(Map<String, Object> in) {
        only(in, List.of("length", "reverb", "seed", "layers"), "A recipe");
        double length = num(in, "length", 0.1, 10, 2), reverb = num(in, "reverb", 0, 60, 0);
        long seed;
        if (in.get(VoiceStudioKeys.SEED) == null) seed = new Random().nextInt(Integer.MAX_VALUE);
        else {
            if (!(in.get(VoiceStudioKeys.SEED) instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > Integer.MAX_VALUE || n.doubleValue() != Math.rint(n.doubleValue())) throw new IllegalArgumentException("seed is a whole number, 0 to 2147483647");
            seed = n.longValue();
        }
        if (!(in.get(Keys.LAYERS) instanceof List<?> ls) || ls.isEmpty() || ls.size() > RecipeFormat.MAX_LAYERS) throw new IllegalArgumentException("A recipe has 1 to " + RecipeFormat.MAX_LAYERS + " layers.");
        List<Object> layers = new ArrayList<>();
        int n = 0;
        for (Object o : ls) {
            n++;
            if (!(o instanceof Map<?, ?> m)) throw new IllegalArgumentException("layer " + n + " is a group of settings");
            try { layers.add(layer(Util.map(m), length)); }
            catch (IllegalArgumentException e) { throw new IllegalArgumentException("layer " + n + ": " + e.getMessage()); }
        }
        return Util.obj(Keys.LENGTH, round(length), Keys.REVERB, round(reverb), VoiceStudioKeys.SEED, seed, Keys.LAYERS, layers);
    }

    private static double round(double v) { return Math.round(v * 1000) / 1000.0; }

    private static Map<String, Object> layer(Map<String, Object> l, double length) {
        only(l, LAYER_KEYS, "A layer");
        String src = l.get(Keys.SOURCE) == null ? "sine" : String.valueOf(l.get(Keys.SOURCE));
        if (!RecipeFormat.SOURCES.contains(src)) throw new IllegalArgumentException("source is " + String.join(", ", RecipeFormat.SOURCES));
        Map<String, Object> o = Util.obj(Keys.SOURCE, src);
        o.put(VoiceStudioKeys.FREQ, round(num(l, "freq", 20, 12000, 440)));
        if (l.get(VoiceStudioKeys.FREQ_END) != null) o.put(VoiceStudioKeys.FREQ_END, round(num(l, "freq_end", 20, 12000, 440)));
        o.put(VoiceStudioKeys.HARMONICS, (long) num(l, "harmonics", 1, 8, 1));
        if (l.get(VoiceStudioKeys.WOBBLE_RATE) != null) o.put(VoiceStudioKeys.WOBBLE_RATE, round(num(l, "wobble_rate", 0.1, 30, 5)));
        o.put(VoiceStudioKeys.WOBBLE_DEPTH, round(num(l, "wobble_depth", 0, 50, 0)));
        double start = num(l, "start", 0, length, 0);
        o.put(Keys.START, round(start));
        if (l.get(VoiceStudioKeys.DUR) != null) o.put(VoiceStudioKeys.DUR, round(num(l, "dur", 0.01, 10, length - start)));
        o.put(VoiceStudioKeys.ATTACK, round(num(l, "attack", 0, 5, 0.005)));
        o.put(Keys.HOLD, round(num(l, "hold", 0, 10, 0)));
        o.put(VoiceStudioKeys.DECAY, round(num(l, "decay", 0.01, 10, 0.3)));
        o.put(VoiceStudioKeys.RELEASE, round(num(l, "release", 0, 5, 0.02)));
        o.put(VoiceStudioKeys.GAIN, round(num(l, "gain", 0, 100, 80)));
        Map<String, Object> f = group(l, "filter");
        if (f != null) {
            only(f, List.of("type", "freq", "freq_end", "q"), "A filter");
            String t = String.valueOf(f.get(Keys.TYPE));
            if (!RecipeFormat.FILTERS.contains(t)) throw new IllegalArgumentException("filter type is " + String.join(", ", RecipeFormat.FILTERS));
            Map<String, Object> g = Util.obj(Keys.TYPE, t, VoiceStudioKeys.FREQ, round(num(f, "freq", 20, 16000, 1000)));
            if (f.get(VoiceStudioKeys.FREQ_END) != null) g.put(VoiceStudioKeys.FREQ_END, round(num(f, "freq_end", 20, 16000, 1000)));
            g.put(Keys.Q, round(num(f, "q", 0.3, 12, 0.8)));
            o.put(VoiceStudioKeys.FILTER, g);
        }
        Map<String, Object> e = group(l, "echo");
        if (e != null) {
            only(e, List.of("delay", "feedback"), "An echo");
            o.put(VoiceStudioKeys.ECHO, Util.obj(Keys.DELAY, round(num(e, "delay", 0.02, 1, 0.2)), VoiceStudioKeys.FEEDBACK, round(num(e, "feedback", 0, 0.85, 0.4))));
        }
        Map<String, Object> r = group(l, "repeat");
        if (r != null) {
            only(r, List.of("count", "every"), "A repeat");
            o.put(VoiceStudioKeys.REPEAT, Util.obj(Keys.COUNT, (long) num(r, "count", 2, 8, 2), Keys.EVERY, round(num(r, "every", 0.02, 5, 0.3))));
        }
        return o;
    }
}
