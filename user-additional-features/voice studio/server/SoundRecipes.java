package pixelstudios;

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
        if (in.get("seed") == null) seed = new Random().nextInt(Integer.MAX_VALUE);
        else {
            if (!(in.get("seed") instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > Integer.MAX_VALUE || n.doubleValue() != Math.rint(n.doubleValue())) throw new IllegalArgumentException("seed is a whole number, 0 to 2147483647");
            seed = n.longValue();
        }
        if (!(in.get("layers") instanceof List<?> ls) || ls.isEmpty() || ls.size() > MAX_LAYERS) throw new IllegalArgumentException("A recipe has 1 to " + MAX_LAYERS + " layers.");
        List<Object> layers = new ArrayList<>();
        int n = 0;
        for (Object o : ls) {
            n++;
            if (!(o instanceof Map<?, ?> m)) throw new IllegalArgumentException("layer " + n + " is a group of settings");
            try { layers.add(layer(U.map(m), length)); }
            catch (IllegalArgumentException e) { throw new IllegalArgumentException("layer " + n + ": " + e.getMessage()); }
        }
        return U.obj("length", round(length), "reverb", round(reverb), "seed", seed, "layers", layers);
    }

    private static double round(double v) { return Math.round(v * 1000) / 1000.0; }

    private static Map<String, Object> layer(Map<String, Object> l, double length) {
        only(l, LAYER_KEYS, "A layer");
        String src = l.get("source") == null ? "sine" : String.valueOf(l.get("source"));
        if (!SOURCES.contains(src)) throw new IllegalArgumentException("source is " + String.join(", ", SOURCES));
        Map<String, Object> o = U.obj("source", src);
        o.put("freq", round(num(l, "freq", 20, 12000, 440)));
        if (l.get("freq_end") != null) o.put("freq_end", round(num(l, "freq_end", 20, 12000, 440)));
        o.put("harmonics", (long) num(l, "harmonics", 1, 8, 1));
        if (l.get("wobble_rate") != null) o.put("wobble_rate", round(num(l, "wobble_rate", 0.1, 30, 5)));
        o.put("wobble_depth", round(num(l, "wobble_depth", 0, 50, 0)));
        double start = num(l, "start", 0, length, 0);
        o.put("start", round(start));
        if (l.get("dur") != null) o.put("dur", round(num(l, "dur", 0.01, 10, length - start)));
        o.put("attack", round(num(l, "attack", 0, 5, 0.005)));
        o.put("hold", round(num(l, "hold", 0, 10, 0)));
        o.put("decay", round(num(l, "decay", 0.01, 10, 0.3)));
        o.put("release", round(num(l, "release", 0, 5, 0.02)));
        o.put("gain", round(num(l, "gain", 0, 100, 80)));
        Map<String, Object> f = group(l, "filter");
        if (f != null) {
            only(f, List.of("type", "freq", "freq_end", "q"), "A filter");
            String t = String.valueOf(f.get("type"));
            if (!FILTERS.contains(t)) throw new IllegalArgumentException("filter type is " + String.join(", ", FILTERS));
            Map<String, Object> g = U.obj("type", t, "freq", round(num(f, "freq", 20, 16000, 1000)));
            if (f.get("freq_end") != null) g.put("freq_end", round(num(f, "freq_end", 20, 16000, 1000)));
            g.put("q", round(num(f, "q", 0.3, 12, 0.8)));
            o.put("filter", g);
        }
        Map<String, Object> e = group(l, "echo");
        if (e != null) {
            only(e, List.of("delay", "feedback"), "An echo");
            o.put("echo", U.obj("delay", round(num(e, "delay", 0.02, 1, 0.2)), "feedback", round(num(e, "feedback", 0, 0.85, 0.4))));
        }
        Map<String, Object> r = group(l, "repeat");
        if (r != null) {
            only(r, List.of("count", "every"), "A repeat");
            o.put("repeat", U.obj("count", (long) num(r, "count", 2, 8, 2), "every", round(num(r, "every", 0.02, 5, 0.3))));
        }
        return o;
    }

    // ------------------------------------------------------------ routes

    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(1).equals("sfx")) return null;
        try {
            if (q.method().equals("GET") && p.get(2).equals("starters")) return Api.Resp.ok(catalog());
            if (!q.method().equals("POST")) return null;
            switch (p.get(2)) {
                case "render": {
                    Map<String, Object> r = recipe(U.map(q.body().get("recipe")));
                    Path out = render(r);
                    return Api.Resp.ok(U.obj("url", VoiceStudio.url(out), "duration", Media.duration(out), "recipe", r));
                }
                case "save": {
                    String name = U.str(q.body(), "name").strip();
                    if (name.isEmpty() || name.length() > 80) return Api.Resp.err(400, "Give it a name of at most 80 characters.");
                    List<Object> tags = MediaDetails.tags(q.body().get("tags"));
                    if (tags == null) return Api.Resp.err(400, MediaDetails.TAGS_ERROR);
                    Map<String, Object> r = recipe(U.map(q.body().get("recipe")));
                    List<Object> all = new ArrayList<>(List.of("sound effect", "made from a recipe"));
                    for (Object t : tags) if (!all.contains(t) && all.size() < 12) all.add(t);
                    Path out = render(r);
                    synchronized (Store.LOCK) {
                        Map<String, Object> a = MediaStore.keepAudio(out, name, "effect", all, "Made in the voice studio from a recipe of " + ((List<?>) r.get("layers")).size() + " layers");
                        a.put("recipe", r);
                        MediaStore.saveAudio(a);
                        return Api.Resp.ok(U.obj("audio", Library.audioOut(a)));
                    }
                }
                default: return null;
            }
        } catch (IllegalArgumentException e) { return Api.Resp.err(400, e.getMessage()); }
        catch (IOException e) { return Api.Resp.err(502, "The sound couldn't be made: " + e.getMessage()); }
    }

    static Map<String, Object> catalog() {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> s : STARTERS) out.add(U.obj("id", s.get("id"), "name", s.get("name"), "about", s.get("about"), "recipe", recipe(U.map(s.get("recipe")))));
        return U.obj("starters", out, "sources", new ArrayList<Object>(SOURCES), "filters", new ArrayList<Object>(FILTERS),
                "limits", U.obj("length", List.of(0.1, 10), "layers", MAX_LAYERS));
    }

    // ------------------------------------------------------------ the sound

    private static Map<String, Object> L(Object... kv) { return U.obj(kv); }
    private static Map<String, Object> R(double length, double reverb, Object... layers) { return U.obj("length", length, "reverb", reverb, "seed", 1, "layers", List.of(layers)); }
    private static Map<String, Object> starter(String id, String name, String about, Map<String, Object> recipe) { return U.obj("id", id, "name", name, "about", about, "recipe", recipe); }

    /** Ready recipes to start from (each is a copy: change it freely). */
    static final List<Map<String, Object>> STARTERS = List.of(
        starter("bell", "Bell", "A struck bell: three tones that ring at different lengths, and a tiny click.",
            R(3.5, 20, L("freq", 880, "decay", 1.6, "gain", 60), L("freq", 2428, "decay", 0.9, "gain", 30), L("freq", 4752, "decay", 0.4, "gain", 15),
                L("source", "noise-white", "decay", 0.01, "attack", 0.001, "gain", 25, "filter", L("type", "high", "freq", 3000)))),
        starter("whoosh", "Whoosh", "Air rushing past: noise swelling up and fading, its filter sweeping upward.",
            R(1.6, 15, L("source", "noise-white", "attack", 0.5, "hold", 0.1, "decay", 0.4, "release", 0.3, "gain", 70, "filter", L("type", "band", "freq", 300, "freq_end", 4000, "q", 1.2)))),
        starter("drum", "Drum hit", "A low drum: a tone that drops fast, and a short thump of noise.",
            R(1.0, 8, L("freq", 160, "freq_end", 45, "harmonics", 2, "attack", 0.001, "decay", 0.18, "gain", 90),
                L("source", "noise-white", "attack", 0.001, "decay", 0.02, "gain", 30, "filter", L("type", "low", "freq", 3000)))),
        starter("impact", "Impact", "A heavy hit: rumbling low noise, a deep falling tone and a sharp crack.",
            R(2.5, 25, L("source", "noise-brown", "attack", 0.002, "decay", 0.5, "gain", 80, "filter", L("type", "low", "freq", 400, "freq_end", 120)),
                L("freq", 70, "freq_end", 35, "attack", 0.002, "decay", 0.5, "gain", 80),
                L("source", "noise-white", "attack", 0.001, "decay", 0.04, "gain", 25, "filter", L("type", "high", "freq", 1500)))),
        starter("zap", "Laser zap", "A quick falling zap: a bright buzzing tone that drops in pitch.",
            R(0.5, 0, L("source", "square", "freq", 2200, "freq_end", 180, "attack", 0.001, "decay", 0.15, "gain", 50, "filter", L("type", "low", "freq", 6000)))),
        starter("ding", "Coin ding", "Two bright notes one after the other: a pickup, a reward.",
            R(1.4, 10, L("freq", 1318, "decay", 0.35, "gain", 60), L("freq", 1975, "start", 0.08, "decay", 0.6, "gain", 60))),
        starter("wind", "Wind bed", "A slow wind: two layers of soft noise swelling and fading, their filters drifting.",
            R(8, 20, L("source", "noise-pink", "attack", 2, "hold", 3, "decay", 3, "release", 2, "gain", 70, "filter", L("type", "band", "freq", 250, "freq_end", 900, "q", 0.7)),
                L("source", "noise-pink", "start", 1, "attack", 2, "hold", 3, "decay", 3, "release", 2, "gain", 40, "filter", L("type", "band", "freq", 900, "freq_end", 400, "q", 0.7)))),
        starter("heartbeat", "Heartbeat", "Lub-dub, lub-dub: two low thumps, twice.",
            R(2.2, 5, L("freq", 60, "harmonics", 2, "attack", 0.004, "decay", 0.1, "gain", 90, "release", 0.05, "dur", 0.3, "repeat", L("count", 2, "every", 1.1)),
                L("freq", 50, "harmonics", 2, "start", 0.28, "attack", 0.004, "decay", 0.1, "gain", 70, "release", 0.05, "dur", 0.3, "repeat", L("count", 2, "every", 1.1)))));

    private static double dbl(Map<String, Object> m, String k) { return ((Number) m.get(k)).doubleValue(); }

    /** One layer drawn into its own buffer (its echo tail included), starting at 0. */
    private static float[] layer(Map<String, Object> l, double lengthSec, Random rnd) {
        String src = String.valueOf(l.get("source"));
        double start = dbl(l, "start"), dur = l.get("dur") != null ? dbl(l, "dur") : lengthSec - start;
        dur = Math.max(0.01, Math.min(dur, lengthSec - start));
        Map<String, Object> echo = l.get("echo") == null ? null : U.map(l.get("echo"));
        double tail = 0;
        if (echo != null && dbl(echo, "feedback") > 0) tail = Math.min(3, dbl(echo, "delay") * Math.ceil(Math.log(0.01) / Math.log(dbl(echo, "feedback"))));
        int len = (int) Math.round(dur * SR), total = len + (int) Math.round(tail * SR);
        float[] x = new float[total];
        double f0 = dbl(l, "freq"), f1 = l.get("freq_end") != null ? dbl(l, "freq_end") : f0, wr = l.get("wobble_rate") != null ? dbl(l, "wobble_rate") : 0, wd = dbl(l, "wobble_depth") / 100;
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
        if (l.get("filter") != null) filter(x, len, U.map(l.get("filter")), dur);
        if (echo != null && dbl(echo, "feedback") > 0) {
            int d = Math.max(1, (int) Math.round(dbl(echo, "delay") * SR));
            double fb = dbl(echo, "feedback");
            for (int i = d; i < total; i++) x[i] += (float) (x[i - d] * fb);
        }
        return x;
    }

    /** A swept low-, high- or band-pass (a biquad whose cutoff is recomputed every 32 samples, gliding from freq to freq_end). */
    private static void filter(float[] x, int len, Map<String, Object> f, double dur) {
        String type = String.valueOf(f.get("type"));
        double c0 = dbl(f, "freq"), c1 = f.get("freq_end") != null ? dbl(f, "freq_end") : c0, q = dbl(f, "q");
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
        long seed = ((Number) r.get("seed")).longValue();
        float[] mix = new float[(int) Math.round(length * SR)];
        int idx = 0;
        for (Object o : (List<?>) r.get("layers")) {
            Map<String, Object> l = U.map(o);
            float[] x = layer(l, length, new Random(seed * 131 + idx++));
            int count = l.get("repeat") == null ? 1 : (int) dbl(U.map(l.get("repeat")), "count");
            double every = l.get("repeat") == null ? 0 : dbl(U.map(l.get("repeat")), "every");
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
