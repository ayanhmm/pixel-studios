package pixelstudios.addons.voicestudio;

import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 🔊 Sound effects from recipes (2026-12-09, asked by Ayan: "can we have an option to add code pieces or something in the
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
 * Routes (in the voice studio add-on): {@code GET /api/voice-studio/sfx/starters} → {starters: [{id, name, about, recipe}],
 * sources, filters, limits}; {@code POST /api/voice-studio/sfx/render {recipe}} → {url, duration, recipe} (a preview);
 * {@code POST /api/voice-studio/sfx/save {recipe, name, tags?}} → {audio} (Catalog → Audios, kind "effect", tagged "sound
 * effect", the recipe kept as {@code recipe} to change it later).
 */
final class SoundRecipes {
    private SoundRecipes() {}

    static final int SR = 48000, MAX_LAYERS = 8;
    static final List<String> SOURCES = List.of("sine", "triangle", "square", "saw", "noise-white", "noise-pink", "noise-brown");
    static final List<String> FILTERS = List.of("low", "high", "band");
    static final List<String> LAYER_KEYS = List.of("source", "freq", "freq_end", "harmonics", "wobble_rate", "wobble_depth", "start", "dur", "attack", "hold", "decay", "release", "gain", "filter", "echo", "repeat");

    // ------------------------------------------------------------ checking

    private static double num(Map<String, Object> m, String k, double lo, double hi, double dflt) { return VoiceStudio.num(m, k, lo, hi, dflt); }
    private static void only(Map<String, Object> m, List<String> ok, String what) {
        for (String k : m.keySet()) if (!ok.contains(k)) throw new IllegalArgumentException(what + " has " + String.join(", ", ok) + ", not “" + k + "”.");
    }
    private static Map<String, Object> group(Map<String, Object> l, String k) {
        if (l.get(k) == null) return null;
        if (!(l.get(k) instanceof Map<?, ?> m)) throw new IllegalArgumentException(k + " is a group of settings");
        return U.map(m);
    }

    /** The recipe checked and filled in (a seed left out is drawn). IllegalArgumentException says what is wrong, naming the layer. */
    static Map<String, Object> recipe(Map<String, Object> in) {
        only(in, List.of("length", "reverb", "seed", "layers"), "A recipe");
        double length = num(in, "length", 0.1, 10, 2), reverb = num(in, "reverb", 0, 60, 0);
        long seed;
        if (in.get(VoiceStudioKeys.SEED) == null) seed = new Random().nextInt(Integer.MAX_VALUE);
        else {
            if (!(in.get(VoiceStudioKeys.SEED) instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > Integer.MAX_VALUE || n.doubleValue() != Math.rint(n.doubleValue())) throw new IllegalArgumentException("seed is a whole number, 0 to 2147483647");
            seed = n.longValue();
        }
        if (!(in.get(Keys.LAYERS) instanceof List<?> ls) || ls.isEmpty() || ls.size() > MAX_LAYERS) throw new IllegalArgumentException("A recipe has 1 to " + MAX_LAYERS + " layers.");
        List<Object> layers = new ArrayList<>();
        int n = 0;
        for (Object o : ls) {
            n++;
            if (!(o instanceof Map<?, ?> m)) throw new IllegalArgumentException("layer " + n + " is a group of settings");
            try { layers.add(layer(U.map(m), length)); }
            catch (IllegalArgumentException e) { throw new IllegalArgumentException("layer " + n + ": " + e.getMessage()); }
        }
        return U.obj(Keys.LENGTH, round(length), Keys.REVERB, round(reverb), VoiceStudioKeys.SEED, seed, Keys.LAYERS, layers);
    }

    private static double round(double v) { return Math.round(v * 1000) / 1000.0; }

    private static Map<String, Object> layer(Map<String, Object> l, double length) {
        only(l, LAYER_KEYS, "A layer");
        String src = l.get(Keys.SOURCE) == null ? "sine" : String.valueOf(l.get(Keys.SOURCE));
        if (!SOURCES.contains(src)) throw new IllegalArgumentException("source is " + String.join(", ", SOURCES));
        Map<String, Object> o = U.obj(Keys.SOURCE, src);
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
            if (!FILTERS.contains(t)) throw new IllegalArgumentException("filter type is " + String.join(", ", FILTERS));
            Map<String, Object> g = U.obj(Keys.TYPE, t, VoiceStudioKeys.FREQ, round(num(f, "freq", 20, 16000, 1000)));
            if (f.get(VoiceStudioKeys.FREQ_END) != null) g.put(VoiceStudioKeys.FREQ_END, round(num(f, "freq_end", 20, 16000, 1000)));
            g.put(Keys.Q, round(num(f, "q", 0.3, 12, 0.8)));
            o.put(VoiceStudioKeys.FILTER, g);
        }
        Map<String, Object> e = group(l, "echo");
        if (e != null) {
            only(e, List.of("delay", "feedback"), "An echo");
            o.put(VoiceStudioKeys.ECHO, U.obj(Keys.DELAY, round(num(e, "delay", 0.02, 1, 0.2)), VoiceStudioKeys.FEEDBACK, round(num(e, "feedback", 0, 0.85, 0.4))));
        }
        Map<String, Object> r = group(l, "repeat");
        if (r != null) {
            only(r, List.of("count", "every"), "A repeat");
            o.put(VoiceStudioKeys.REPEAT, U.obj(Keys.COUNT, (long) num(r, "count", 2, 8, 2), Keys.EVERY, round(num(r, "every", 0.02, 5, 0.3))));
        }
        return o;
    }

    // ------------------------------------------------------------ routes

    static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(1).equals("sfx")) return null;
        try {
            if (q.method().equals("GET") && p.get(2).equals("starters")) return Resp.ok(catalog());
            if (!q.method().equals("POST")) return null;
            switch (p.get(2)) {
                case "render": {
                    Map<String, Object> r = recipe(U.map(q.body().get(Keys.RECIPE)));
                    Path out = render(r);
                    return Resp.ok(U.obj(Keys.URL, VoiceStudio.url(out), Keys.DURATION, Probe.duration(out), Keys.RECIPE, r));
                }
                case "save": {
                    String name = U.str(q.body(), Keys.NAME).strip();
                    if (name.isEmpty() || name.length() > 80) return Resp.err(400, "Give it a name of at most 80 characters.");
                    List<Object> tags = MediaDetails.tags(q.body().get(Keys.TAGS));
                    if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
                    Map<String, Object> r = recipe(U.map(q.body().get(Keys.RECIPE)));
                    List<Object> all = new ArrayList<>(List.of("sound effect", "made from a recipe"));
                    for (Object t : tags) if (!all.contains(t) && all.size() < 12) all.add(t);
                    Path out = render(r);
                    synchronized (Store.LOCK) {
                        Map<String, Object> a = MediaStore.keepAudio(out, name, "effect", all, "Made in the voice studio from a recipe of " + ((List<?>) r.get(Keys.LAYERS)).size() + " layers");
                        a.put(Keys.RECIPE, r);
                        MediaStore.saveAudio(a);
                        return Resp.ok(U.obj(Keys.AUDIO, Library.audioOut(a)));
                    }
                }
                default: return null;
            }
        } catch (IllegalArgumentException e) { return Resp.err(400, e.getMessage()); }
        catch (IOException e) { return Resp.err(502, "The sound couldn't be made: " + e.getMessage()); }
    }

    static Map<String, Object> catalog() {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> s : SoundStarters.STARTERS) out.add(U.obj(Keys.ID, s.get(Keys.ID), Keys.NAME, s.get(Keys.NAME), VoiceStudioKeys.ABOUT, s.get(VoiceStudioKeys.ABOUT), Keys.RECIPE, recipe(U.map(s.get(Keys.RECIPE)))));
        return U.obj(VoiceStudioKeys.STARTERS, out, VoiceStudioKeys.SOURCES, new ArrayList<Object>(SOURCES), VoiceStudioKeys.FILTERS, new ArrayList<Object>(FILTERS),
                VoiceStudioKeys.LIMITS, U.obj(Keys.LENGTH, List.of(0.1, 10), Keys.LAYERS, MAX_LAYERS));
    }

    // ------------------------------------------------------------ the sound



    private static double dbl(Map<String, Object> m, String k) { return ((Number) m.get(k)).doubleValue(); }

    /** One layer drawn into its own buffer (its echo tail included), starting at 0. */
    private static float[] layer(Map<String, Object> l, double lengthSec, Random rnd) {
        String src = String.valueOf(l.get(Keys.SOURCE));
        double start = dbl(l, "start"), dur = l.get(VoiceStudioKeys.DUR) != null ? dbl(l, "dur") : lengthSec - start;
        dur = Math.max(0.01, Math.min(dur, lengthSec - start));
        Map<String, Object> echo = l.get(VoiceStudioKeys.ECHO) == null ? null : U.map(l.get(VoiceStudioKeys.ECHO));
        double tail = 0;
        if (echo != null && dbl(echo, "feedback") > 0) tail = Math.min(3, dbl(echo, "delay") * Math.ceil(Math.log(0.01) / Math.log(dbl(echo, "feedback"))));
        int len = (int) Math.round(dur * SR), total = len + (int) Math.round(tail * SR);
        float[] x = new float[total];
        double f0 = dbl(l, "freq"), f1 = l.get(VoiceStudioKeys.FREQ_END) != null ? dbl(l, "freq_end") : f0, wr = l.get(VoiceStudioKeys.WOBBLE_RATE) != null ? dbl(l, "wobble_rate") : 0, wd = dbl(l, "wobble_depth") / 100;
        double atk = dbl(l, "attack"), hold = dbl(l, "hold"), dec = dbl(l, "decay"), rel = dbl(l, "release"), gain = dbl(l, "gain") / 100;
        int harm = (int) dbl(l, "harmonics");
        double hsum = 0;
        for (int h = 1; h <= harm; h++) hsum += 1.0 / h;
        double ph = 0, b0 = 0, b1 = 0, b2 = 0, b3 = 0, b4 = 0, b5 = 0, b6 = 0, brown = 0, ratio = Math.log(f1 / f0);
        for (int i = 0; i < len; i++) {
            double t = i / (double) SR, f = f0 * Math.exp(ratio * t / dur);
            if (wd > 0 && wr > 0) f *= 1 + wd * Math.sin(2 * Math.PI * wr * t);
            ph += f / SR;
            double s;
            switch (src) {
                case "sine": { s = 0; for (int h = 1; h <= harm; h++) s += Math.sin(2 * Math.PI * ph * h) / h; s /= hsum; break; }
                case "triangle": s = 2 * Math.abs(2 * (ph - Math.floor(ph + 0.5))) - 1; break;
                case "square": s = ph - Math.floor(ph) < 0.5 ? 1 : -1; break;
                case "saw": s = 2 * (ph - Math.floor(ph)) - 1; break;
                case "noise-white": s = rnd.nextDouble() * 2 - 1; break;
                case "noise-pink": {   // Paul Kellet's pink filter
                    double w = rnd.nextDouble() * 2 - 1;
                    b0 = 0.99886 * b0 + w * 0.0555179; b1 = 0.99332 * b1 + w * 0.0750759; b2 = 0.96900 * b2 + w * 0.1538520;
                    b3 = 0.86650 * b3 + w * 0.3104856; b4 = 0.55000 * b4 + w * 0.5329522; b5 = -0.7616 * b5 - w * 0.0168980;
                    s = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362) * 0.11; b6 = w * 0.115926; break;
                }
                default: { brown = (brown + 0.02 * (rnd.nextDouble() * 2 - 1)) / 1.02; s = brown * 3.5; }
            }
            double e = t < atk ? t / atk : t < atk + hold ? 1 : Math.exp(-(t - atk - hold) / dec);
            if (rel > 0) e *= Math.min(1, (dur - t) / rel);
            x[i] = (float) (s * e * gain);
        }
        if (l.get(VoiceStudioKeys.FILTER) != null) filter(x, len, U.map(l.get(VoiceStudioKeys.FILTER)), dur);
        if (echo != null && dbl(echo, "feedback") > 0) {
            int d = Math.max(1, (int) Math.round(dbl(echo, "delay") * SR));
            double fb = dbl(echo, "feedback");
            for (int i = d; i < total; i++) x[i] += (float) (x[i - d] * fb);
        }
        return x;
    }

    /** A swept low-, high- or band-pass (a biquad whose cutoff is recomputed every 32 samples, gliding from freq to freq_end). */
    private static void filter(float[] x, int len, Map<String, Object> f, double dur) {
        String type = String.valueOf(f.get(Keys.TYPE));
        double c0 = dbl(f, "freq"), c1 = f.get(VoiceStudioKeys.FREQ_END) != null ? dbl(f, "freq_end") : c0, q = dbl(f, "q");
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0, a0 = 1, a1 = 0, a2 = 0, b0 = 1, b1 = 0, b2 = 0;
        for (int i = 0; i < len; i++) {
            if (i % 32 == 0) {
                double fc = Math.min(c0 * Math.exp(Math.log(c1 / c0) * (i / (double) SR) / dur), SR * 0.45), w = 2 * Math.PI * fc / SR, cw = Math.cos(w), al = Math.sin(w) / (2 * q);
                switch (type) {
                    case "low": b0 = (1 - cw) / 2; b1 = 1 - cw; b2 = (1 - cw) / 2; break;
                    case "high": b0 = (1 + cw) / 2; b1 = -(1 + cw); b2 = (1 + cw) / 2; break;
                    default: b0 = al; b1 = 0; b2 = -al;
                }
                a0 = 1 + al; a1 = -2 * cw; a2 = 1 - al;
            }
            double in = x[i], y = (b0 * in + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0;
            x2 = x1; x1 = in; y2 = y1; y1 = y;
            x[i] = (float) y;
        }
    }

    /** The recipe rendered into a new 48 kHz mono WAV in the studio's working folder (16 bit, its peak at -3 dB). */
    static Path render(Map<String, Object> r) throws IOException {
        double length = dbl(r, "length");
        long seed = ((Number) r.get(VoiceStudioKeys.SEED)).longValue();
        float[] mix = new float[(int) Math.round(length * SR)];
        int idx = 0;
        for (Object o : (List<?>) r.get(Keys.LAYERS)) {
            Map<String, Object> l = U.map(o);
            float[] x = layer(l, length, new Random(seed * 131 + idx++));
            int count = l.get(VoiceStudioKeys.REPEAT) == null ? 1 : (int) dbl(U.map(l.get(VoiceStudioKeys.REPEAT)), "count");
            double every = l.get(VoiceStudioKeys.REPEAT) == null ? 0 : dbl(U.map(l.get(VoiceStudioKeys.REPEAT)), "every");
            for (int k = 0; k < count; k++) {
                int s0 = (int) Math.round((dbl(l, "start") + k * every) * SR);
                for (int i = 0; i < x.length && s0 + i < mix.length; i++) mix[s0 + i] += x[i];
            }
        }
        if (dbl(r, "reverb") > 0) MusicBeds.reverb(mix, dbl(r, "reverb") / 100);
        double peak = 0;
        for (float v : mix) peak = Math.max(peak, Math.abs(v));
        double k = peak > 1e-6 ? 0.708 / peak : 0, fin = 0.002 * SR, fout = Math.min(0.05, length * 0.1) * SR;
        ByteBuffer bb = ByteBuffer.allocate(44 + mix.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes()).putInt(36 + mix.length * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(SR).putInt(SR * 2).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(mix.length * 2);
        for (int i = 0; i < mix.length; i++) {
            double g = Math.min(1, i / fin) * Math.min(1, (mix.length - i) / fout);
            bb.putShort((short) Math.round(Math.max(-1, Math.min(1, mix[i] * k * g)) * 32767));
        }
        Files.createDirectories(VoiceStudio.dir());
        Path out = VoiceStudio.dir().resolve("render-" + U.hex(6) + ".wav");
        Files.write(out, bb.array());
        return out;
    }
}
