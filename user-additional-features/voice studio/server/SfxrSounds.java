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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 📝 Sounds written as text in an existing format: sfxr / jsfxr (2026-12-09, Ayan: a code-based sound generator "in a strict
 * format ... like SVG is for pictures ... some already existing format, not something new"). sfxr is Dr. Petter's well-known
 * retro sound-effect maker (public domain), and jsfxr writes a sound as a small JSON object of fixed parameters, which many
 * tools and AI agents already know: {@code {"wave_type": 0, "p_base_freq": 0.3, "p_env_decay": 0.4, …}}. It is a parameter
 * list, not a program: the studio checks every name and number against fixed ranges and renders the sound itself, so
 * nothing pasted can run anything. Best at coins, lasers, explosions, power-ups, hits, jumps and blips (game-style effects);
 * for bells, whooshes and beds the layers maker ({@link SoundRecipes}) is better.
 *
 * <p>The format: {@code wave_type} 0 square, 1 saw, 2 sine, 3 noise; {@code p_env_attack, p_env_sustain, p_env_punch,
 * p_env_decay} (0–1), {@code p_base_freq, p_freq_limit} (0–1), {@code p_freq_ramp, p_freq_dramp} (-1–1), {@code p_vib_strength,
 * p_vib_speed} (0–1), {@code p_arp_mod} (-1–1), {@code p_arp_speed} (0–1), {@code p_duty} (0–1), {@code p_duty_ramp} (-1–1),
 * {@code p_repeat_speed} (0–1), {@code p_pha_offset, p_pha_ramp} (-1–1), {@code p_lpf_freq, p_lpf_resonance} (0–1), {@code
 * p_lpf_ramp} (-1–1), {@code p_hpf_freq} (0–1), {@code p_hpf_ramp} (-1–1), {@code sound_vol} (0–1); {@code oldParams, sample_rate,
 * sample_size} are accepted as jsfxr writes them. Anything left out is the neutral value.
 *
 * <p>Routes (voice studio add-on): {@code GET /api/voice-studio/sfxr/presets} → {presets: [{id, name, about}], parameters: [{name,
 * min, max, neutral}]}; {@code POST /api/voice-studio/sfxr/make {preset, seed?}} → {params} (a random sound of that kind, as
 * sfxr's generators draw them); {@code POST /api/voice-studio/sfxr/render {params}} → {url, duration, params};
 * {@code POST /api/voice-studio/sfxr/save {params, name, tags?}} → {audio} (Catalog → Audios, kind "effect", tagged "sound effect"
 * and "sfxr", the parameters kept as {@code sfxr}).
 */
final class SfxrSounds {
    private SfxrSounds() {}

    static final int OUT = 48000, NATIVE = 44100;
    /** name, min, max, neutral: the format's fixed parameter list. */
    record P(String name, double min, double max, double neutral) {}
    static final List<P> PARAMS = List.of(
        new P("p_env_attack", 0, 1, 0), new P("p_env_sustain", 0, 1, 0.3), new P("p_env_punch", 0, 1, 0), new P("p_env_decay", 0, 1, 0.4),
        new P("p_base_freq", 0, 1, 0.3), new P("p_freq_limit", 0, 1, 0), new P("p_freq_ramp", -1, 1, 0), new P("p_freq_dramp", -1, 1, 0),
        new P("p_vib_strength", 0, 1, 0), new P("p_vib_speed", 0, 1, 0), new P("p_arp_mod", -1, 1, 0), new P("p_arp_speed", 0, 1, 0),
        new P("p_duty", 0, 1, 0), new P("p_duty_ramp", -1, 1, 0), new P("p_repeat_speed", 0, 1, 0),
        new P("p_pha_offset", -1, 1, 0), new P("p_pha_ramp", -1, 1, 0),
        new P("p_lpf_freq", 0, 1, 1), new P("p_lpf_ramp", -1, 1, 0), new P("p_lpf_resonance", 0, 1, 0),
        new P("p_hpf_freq", 0, 1, 0), new P("p_hpf_ramp", -1, 1, 0), new P("sound_vol", 0, 1, 0.5));
    static final List<String> EXTRA = List.of("wave_type", "oldParams", "sample_rate", "sample_size");
    static final List<Integer> RATES = List.of(5512, 11025, 22050, 44100);
    static final List<String> PRESETS = List.of("coin", "laser", "explosion", "powerup", "hit", "jump", "blip");
    static final Map<String, String[]> PRESET_INFO = new LinkedHashMap<>();
    static {
        PRESET_INFO.put(VoiceStudioKeys.COIN, new String[]{"Coin", "A bright pickup: a short rising ping."});
        PRESET_INFO.put(VoiceStudioKeys.LASER, new String[]{"Laser", "A shot: a tone that falls fast."});
        PRESET_INFO.put(VoiceStudioKeys.EXPLOSION, new String[]{"Explosion", "A boom: rumbling noise that fades."});
        PRESET_INFO.put(VoiceStudioKeys.POWERUP, new String[]{"Power-up", "A rising sweep: a reward, a level up."});
        PRESET_INFO.put(Keys.HIT, new String[]{"Hit", "A short hurt or impact."});
        PRESET_INFO.put(VoiceStudioKeys.JUMP, new String[]{"Jump", "A quick rising chirp."});
        PRESET_INFO.put(VoiceStudioKeys.BLIP, new String[]{"Blip", "A tiny menu click."});
    }

    // ------------------------------------------------------------ checking

    /** The parameters checked and filled in (anything left out is neutral). IllegalArgumentException says what is wrong. */
    static Map<String, Object> params(Map<String, Object> in) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : in.keySet())
            if (!EXTRA.contains(k) && PARAMS.stream().noneMatch((p) -> p.name().equals(k))) throw new IllegalArgumentException("“" + k + "” isn't a sfxr parameter (a sound has wave_type and " + PARAMS.stream().map(P::name).reduce((a, b) -> a + ", " + b).orElse("") + ").");
        Object w = in.get(VoiceStudioKeys.WAVE_TYPE);
        if (w != null && !(w instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 3 && n.doubleValue() == Math.rint(n.doubleValue()))) throw new IllegalArgumentException("wave_type is 0 (square), 1 (saw), 2 (sine) or 3 (noise)");
        out.put(VoiceStudioKeys.WAVE_TYPE, w == null ? 0 : ((Number) w).intValue());
        for (P p : PARAMS) {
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

    // ------------------------------------------------------------ routes

    static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(1).equals("sfxr")) return null;
        try {
            if (q.method().equals("GET") && p.get(2).equals("presets")) {
                List<Object> pre = new ArrayList<>(), pars = new ArrayList<>();
                for (String id : PRESETS) pre.add(U.obj(Keys.ID, id, Keys.NAME, PRESET_INFO.get(id)[0], VoiceStudioKeys.ABOUT, PRESET_INFO.get(id)[1]));
                pars.add(U.obj(Keys.NAME, "wave_type", Keys.MIN, 0, Keys.MAX, 3, Keys.NEUTRAL, 0));
                for (P x : PARAMS) pars.add(U.obj(Keys.NAME, x.name(), Keys.MIN, x.min(), Keys.MAX, x.max(), Keys.NEUTRAL, x.neutral()));
                return Resp.ok(U.obj(Keys.PRESETS, pre, Keys.PARAMETERS, pars));
            }
            if (!q.method().equals("POST")) return null;
            switch (p.get(2)) {
                case "make": {
                    String id = U.str(q.body(), Keys.PRESET);
                    if (!PRESETS.contains(id)) throw new IllegalArgumentException("preset is " + String.join(", ", PRESETS));
                    Object sd = q.body().get(VoiceStudioKeys.SEED);
                    if (sd != null && !(sd instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= Integer.MAX_VALUE && n.doubleValue() == Math.rint(n.doubleValue()))) throw new IllegalArgumentException("seed is a whole number, 0 to 2147483647");
                    long seed = sd == null ? new Random().nextInt(Integer.MAX_VALUE) : ((Number) sd).longValue();
                    return Resp.ok(U.obj(Keys.PARAMS, params(generate(id, new Random(seed))), VoiceStudioKeys.SEED, seed));
                }
                case "render": {
                    Map<String, Object> pr = params(U.map(q.body().get(Keys.PARAMS)));
                    Path out = render(pr);
                    return Resp.ok(U.obj(Keys.URL, VoiceStudio.url(out), Keys.DURATION, Probe.duration(out), Keys.PARAMS, pr));
                }
                case "save": {
                    String name = U.str(q.body(), Keys.NAME).strip();
                    if (name.isEmpty() || name.length() > 80) return Resp.err(400, "Give it a name of at most 80 characters.");
                    List<Object> tags = MediaDetails.tags(q.body().get(Keys.TAGS));
                    if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
                    Map<String, Object> pr = params(U.map(q.body().get(Keys.PARAMS)));
                    List<Object> all = new ArrayList<>(List.of("sound effect", "sfxr"));
                    for (Object t : tags) if (!all.contains(t) && all.size() < 12) all.add(t);
                    Path out = render(pr);
                    synchronized (Store.LOCK) {
                        Map<String, Object> a = MediaStore.keepAudio(out, name, "effect", all, "Made in the voice studio from sfxr text (a retro sound effect)");
                        a.put(VoiceStudioKeys.SFXR, pr);
                        MediaStore.saveAudio(a);
                        return Resp.ok(U.obj(Keys.AUDIO, Library.audioOut(a)));
                    }
                }
                default: return null;
            }
        } catch (IllegalArgumentException e) { return Resp.err(400, e.getMessage()); }
        catch (IOException e) { return Resp.err(502, "The sound couldn't be made: " + e.getMessage()); }
    }

    // ------------------------------------------------------------ the generators (sfxr's own recipes for each kind)

    private static double r(Random z) { return z.nextDouble(); }
    private static int rn(Random z, int n) { return z.nextInt(n + 1); }   // 0..n, as sfxr's rnd(n)

    /** A random sound of one kind, drawn as sfxr's generators do (ranges follow the original). */
    static Map<String, Object> generate(String kind, Random z) {
        Map<String, Object> m = new LinkedHashMap<>();
        switch (kind) {
            case "coin": {
                m.put(VoiceStudioKeys.P_BASE_FREQ, 0.4 + r(z) * 0.5); m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, r(z) * 0.1); m.put(VoiceStudioKeys.P_ENV_DECAY, 0.1 + r(z) * 0.4); m.put(VoiceStudioKeys.P_ENV_PUNCH, 0.3 + r(z) * 0.3);
                if (rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_ARP_SPEED, 0.5 + r(z) * 0.2); int num = rn(z, 7) + 1, den = num + rn(z, 7) + 2; m.put(VoiceStudioKeys.P_ARP_MOD, (double) num / den); }
                break;
            }
            case "laser": {
                int wt = rn(z, 2);
                if (wt == 2 && rn(z, 1) == 1) wt = rn(z, 1);
                m.put(VoiceStudioKeys.WAVE_TYPE, wt);
                if (rn(z, 2) == 0) { double b = 0.3 + r(z) * 0.6; m.put(VoiceStudioKeys.P_BASE_FREQ, b); m.put(VoiceStudioKeys.P_FREQ_LIMIT, r(z) * 0.1); m.put(VoiceStudioKeys.P_FREQ_RAMP, -0.35 - r(z) * 0.3); }
                else { double b = 0.5 + r(z) * 0.5; m.put(VoiceStudioKeys.P_BASE_FREQ, b); m.put(VoiceStudioKeys.P_FREQ_LIMIT, Math.max(0.2, b - 0.2 - r(z) * 0.6)); m.put(VoiceStudioKeys.P_FREQ_RAMP, -0.15 - r(z) * 0.2); }
                if (wt == 0 && rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_DUTY, r(z) * 0.5); m.put(VoiceStudioKeys.P_DUTY_RAMP, r(z) * 0.2); } else { m.put(VoiceStudioKeys.P_DUTY, 0.4 + r(z) * 0.5); m.put(VoiceStudioKeys.P_DUTY_RAMP, -r(z) * 0.7); }
                m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, 0.1 + r(z) * 0.2); m.put(VoiceStudioKeys.P_ENV_DECAY, r(z) * 0.4);
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.P_ENV_PUNCH, r(z) * 0.3);
                if (rn(z, 2) == 0) { m.put(VoiceStudioKeys.P_PHA_OFFSET, r(z) * 0.2); m.put(VoiceStudioKeys.P_PHA_RAMP, -r(z) * 0.2); }
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.P_HPF_FREQ, r(z) * 0.3);
                break;
            }
            case "explosion": {
                m.put(VoiceStudioKeys.WAVE_TYPE, 3);
                if (rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_BASE_FREQ, 0.1 + r(z) * 0.4); m.put(VoiceStudioKeys.P_FREQ_RAMP, -0.1 + r(z) * 0.4); } else { m.put(VoiceStudioKeys.P_BASE_FREQ, 0.2 + r(z) * 0.7); m.put(VoiceStudioKeys.P_FREQ_RAMP, -0.2 - r(z) * 0.2); }
                m.put(VoiceStudioKeys.P_BASE_FREQ, Math.pow((Double) m.get(VoiceStudioKeys.P_BASE_FREQ), 2));
                if (rn(z, 4) == 0) m.put(VoiceStudioKeys.P_FREQ_RAMP, 0.0);
                if (rn(z, 2) == 0) m.put(VoiceStudioKeys.P_REPEAT_SPEED, 0.3 + r(z) * 0.5);
                m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, 0.1 + r(z) * 0.3); m.put(VoiceStudioKeys.P_ENV_DECAY, r(z) * 0.5);
                if (rn(z, 1) == 0) { m.put(VoiceStudioKeys.P_PHA_OFFSET, -0.3 + r(z) * 0.9); m.put(VoiceStudioKeys.P_PHA_RAMP, -r(z) * 0.3); }
                m.put(VoiceStudioKeys.P_ENV_PUNCH, 0.2 + r(z) * 0.6);
                if (rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_VIB_STRENGTH, r(z) * 0.7); m.put(VoiceStudioKeys.P_VIB_SPEED, r(z) * 0.6); }
                if (rn(z, 2) == 0) { m.put(VoiceStudioKeys.P_ARP_SPEED, 0.6 + r(z) * 0.3); m.put(VoiceStudioKeys.P_ARP_MOD, 0.8 - r(z) * 1.6); }
                break;
            }
            case "powerup": {
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.WAVE_TYPE, 1); else m.put(VoiceStudioKeys.P_DUTY, r(z) * 0.6);
                if (rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_BASE_FREQ, 0.2 + r(z) * 0.3); m.put(VoiceStudioKeys.P_FREQ_RAMP, 0.1 + r(z) * 0.4); m.put(VoiceStudioKeys.P_REPEAT_SPEED, 0.4 + r(z) * 0.4); }
                else { m.put(VoiceStudioKeys.P_BASE_FREQ, 0.2 + r(z) * 0.3); m.put(VoiceStudioKeys.P_FREQ_RAMP, 0.05 + r(z) * 0.2); if (rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_VIB_STRENGTH, r(z) * 0.7); m.put(VoiceStudioKeys.P_VIB_SPEED, r(z) * 0.6); } }
                m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, r(z) * 0.4); m.put(VoiceStudioKeys.P_ENV_DECAY, 0.1 + r(z) * 0.4);
                break;
            }
            case "hit": {
                int wt = rn(z, 2);
                m.put(VoiceStudioKeys.WAVE_TYPE, wt == 2 ? 3 : wt);
                if ((Integer) m.get(VoiceStudioKeys.WAVE_TYPE) == 0) m.put(VoiceStudioKeys.P_DUTY, r(z) * 0.6);
                m.put(VoiceStudioKeys.P_BASE_FREQ, 0.2 + r(z) * 0.6); m.put(VoiceStudioKeys.P_FREQ_RAMP, -0.3 - r(z) * 0.4);
                m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, r(z) * 0.1); m.put(VoiceStudioKeys.P_ENV_DECAY, 0.1 + r(z) * 0.2);
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.P_HPF_FREQ, r(z) * 0.3);
                break;
            }
            case "jump": {
                m.put(VoiceStudioKeys.WAVE_TYPE, 0); m.put(VoiceStudioKeys.P_DUTY, r(z) * 0.6); m.put(VoiceStudioKeys.P_BASE_FREQ, 0.3 + r(z) * 0.3); m.put(VoiceStudioKeys.P_FREQ_RAMP, 0.1 + r(z) * 0.2);
                m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, 0.1 + r(z) * 0.3); m.put(VoiceStudioKeys.P_ENV_DECAY, 0.1 + r(z) * 0.2);
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.P_HPF_FREQ, r(z) * 0.3);
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.P_LPF_FREQ, 1 - r(z) * 0.6);
                break;
            }
            default: {   // blip
                m.put(VoiceStudioKeys.WAVE_TYPE, rn(z, 1)); if ((Integer) m.get(VoiceStudioKeys.WAVE_TYPE) == 0) m.put(VoiceStudioKeys.P_DUTY, r(z) * 0.6);
                m.put(VoiceStudioKeys.P_BASE_FREQ, 0.2 + r(z) * 0.4); m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, 0.1 + r(z) * 0.1); m.put(VoiceStudioKeys.P_ENV_DECAY, r(z) * 0.2); m.put(VoiceStudioKeys.P_HPF_FREQ, 0.1);
            }
        }
        return m;
    }

    // ------------------------------------------------------------ the synth (sfxr's, at 44.1 kHz with 8x oversampling)



    /** The sound rendered into a new 48 kHz mono WAV in the studio's working folder (16 bit, its peak at -3 dB). */
    static Path render(Map<String, Object> ps) throws IOException {
        float[] x = SfxrSynth.synth(ps);
        int outLen = (int) Math.round((double) x.length * OUT / NATIVE) + 240;   // a short quiet tail
        float[] y = new float[outLen];
        for (int i = 0; i < outLen; i++) {   // 44.1 → 48 kHz, linear
            double pos = i * (double) NATIVE / OUT;
            int a = (int) pos;
            if (a >= x.length - 1) { y[i] = a < x.length ? x[a] : 0; continue; }
            double f = pos - a;
            y[i] = (float) (x[a] + (x[a + 1] - x[a]) * f);
        }
        double peak = 0;
        for (float s : y) peak = Math.max(peak, Math.abs(s));
        double k = peak > 1e-6 ? 0.708 / peak : 0, fin = 0.001 * OUT, fout = Math.min(0.02, outLen / (double) OUT * 0.2) * OUT;
        ByteBuffer bb = ByteBuffer.allocate(44 + y.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes()).putInt(36 + y.length * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(OUT).putInt(OUT * 2).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(y.length * 2);
        for (int i = 0; i < y.length; i++) {
            double g = Math.min(1, i / fin) * Math.min(1, (y.length - i) / fout);
            bb.putShort((short) Math.round(Math.max(-1, Math.min(1, y[i] * k * g)) * 32767));
        }
        Files.createDirectories(VoiceStudio.dir());
        Path out = VoiceStudio.dir().resolve("render-" + U.hex(6) + ".wav");
        Files.write(out, bb.array());
        return out;
    }
}
