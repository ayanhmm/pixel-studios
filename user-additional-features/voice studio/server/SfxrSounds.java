package pixelstudios;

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
        PRESET_INFO.put("coin", new String[]{"Coin", "A bright pickup: a short rising ping."});
        PRESET_INFO.put("laser", new String[]{"Laser", "A shot: a tone that falls fast."});
        PRESET_INFO.put("explosion", new String[]{"Explosion", "A boom: rumbling noise that fades."});
        PRESET_INFO.put("powerup", new String[]{"Power-up", "A rising sweep: a reward, a level up."});
        PRESET_INFO.put("hit", new String[]{"Hit", "A short hurt or impact."});
        PRESET_INFO.put("jump", new String[]{"Jump", "A quick rising chirp."});
        PRESET_INFO.put("blip", new String[]{"Blip", "A tiny menu click."});
    }

    // ------------------------------------------------------------ checking

    /** The parameters checked and filled in (anything left out is neutral). IllegalArgumentException says what is wrong. */
    static Map<String, Object> params(Map<String, Object> in) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : in.keySet())
            if (!EXTRA.contains(k) && PARAMS.stream().noneMatch((p) -> p.name().equals(k))) throw new IllegalArgumentException("“" + k + "” isn't a sfxr parameter (a sound has wave_type and " + PARAMS.stream().map(P::name).reduce((a, b) -> a + ", " + b).orElse("") + ").");
        Object w = in.get("wave_type");
        if (w != null && !(w instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 3 && n.doubleValue() == Math.rint(n.doubleValue()))) throw new IllegalArgumentException("wave_type is 0 (square), 1 (saw), 2 (sine) or 3 (noise)");
        out.put("wave_type", w == null ? 0 : ((Number) w).intValue());
        for (P p : PARAMS) {
            Object v = in.get(p.name());
            if (v != null && !(v instanceof Number n && Double.isFinite(n.doubleValue()) && n.doubleValue() >= p.min() && n.doubleValue() <= p.max()))
                throw new IllegalArgumentException(p.name() + " is " + fmt(p.min()) + " to " + fmt(p.max()));
            out.put(p.name(), v == null ? p.neutral() : Math.round(((Number) v).doubleValue() * 1e6) / 1e6);
        }
        if (in.get("oldParams") != null && !(in.get("oldParams") instanceof Boolean)) throw new IllegalArgumentException("oldParams is true or false");
        if (in.get("sample_rate") != null && !(in.get("sample_rate") instanceof Number n && RATES.contains(n.intValue()))) throw new IllegalArgumentException("sample_rate is " + RATES);
        if (in.get("sample_size") != null && !(in.get("sample_size") instanceof Number n && (n.intValue() == 8 || n.intValue() == 16))) throw new IllegalArgumentException("sample_size is 8 or 16");
        return out;
    }
    private static String fmt(double v) { return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v); }

    // ------------------------------------------------------------ routes

    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(1).equals("sfxr")) return null;
        try {
            if (q.method().equals("GET") && p.get(2).equals("presets")) {
                List<Object> pre = new ArrayList<>(), pars = new ArrayList<>();
                for (String id : PRESETS) pre.add(U.obj("id", id, "name", PRESET_INFO.get(id)[0], "about", PRESET_INFO.get(id)[1]));
                pars.add(U.obj("name", "wave_type", "min", 0, "max", 3, "neutral", 0));
                for (P x : PARAMS) pars.add(U.obj("name", x.name(), "min", x.min(), "max", x.max(), "neutral", x.neutral()));
                return Api.Resp.ok(U.obj("presets", pre, "parameters", pars));
            }
            if (!q.method().equals("POST")) return null;
            switch (p.get(2)) {
                case "make": {
                    String id = U.str(q.body(), "preset");
                    if (!PRESETS.contains(id)) throw new IllegalArgumentException("preset is " + String.join(", ", PRESETS));
                    Object sd = q.body().get("seed");
                    if (sd != null && !(sd instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= Integer.MAX_VALUE && n.doubleValue() == Math.rint(n.doubleValue()))) throw new IllegalArgumentException("seed is a whole number, 0 to 2147483647");
                    long seed = sd == null ? new Random().nextInt(Integer.MAX_VALUE) : ((Number) sd).longValue();
                    return Api.Resp.ok(U.obj("params", params(generate(id, new Random(seed))), "seed", seed));
                }
                case "render": {
                    Map<String, Object> pr = params(U.map(q.body().get("params")));
                    Path out = render(pr);
                    return Api.Resp.ok(U.obj("url", VoiceStudio.url(out), "duration", Media.duration(out), "params", pr));
                }
                case "save": {
                    String name = U.str(q.body(), "name").strip();
                    if (name.isEmpty() || name.length() > 80) return Api.Resp.err(400, "Give it a name of at most 80 characters.");
                    List<Object> tags = MediaDetails.tags(q.body().get("tags"));
                    if (tags == null) return Api.Resp.err(400, MediaDetails.TAGS_ERROR);
                    Map<String, Object> pr = params(U.map(q.body().get("params")));
                    List<Object> all = new ArrayList<>(List.of("sound effect", "sfxr"));
                    for (Object t : tags) if (!all.contains(t) && all.size() < 12) all.add(t);
                    Path out = render(pr);
                    synchronized (Store.LOCK) {
                        Map<String, Object> a = MediaStore.keepAudio(out, name, "effect", all, "Made in the voice studio from sfxr text (a retro sound effect)");
                        a.put("sfxr", pr);
                        MediaStore.saveAudio(a);
                        return Api.Resp.ok(U.obj("audio", Library.audioOut(a)));
                    }
                }
                default: return null;
            }
        } catch (IllegalArgumentException e) { return Api.Resp.err(400, e.getMessage()); }
        catch (IOException e) { return Api.Resp.err(502, "The sound couldn't be made: " + e.getMessage()); }
    }

    // ------------------------------------------------------------ the generators (sfxr's own recipes for each kind)

    private static double r(Random z) { return z.nextDouble(); }
    private static int rn(Random z, int n) { return z.nextInt(n + 1); }   // 0..n, as sfxr's rnd(n)

    /** A random sound of one kind, drawn as sfxr's generators do (ranges follow the original). */
    static Map<String, Object> generate(String kind, Random z) {
        Map<String, Object> m = new LinkedHashMap<>();
        switch (kind) {
            case "coin": {
                m.put("p_base_freq", 0.4 + r(z) * 0.5); m.put("p_env_attack", 0.0); m.put("p_env_sustain", r(z) * 0.1); m.put("p_env_decay", 0.1 + r(z) * 0.4); m.put("p_env_punch", 0.3 + r(z) * 0.3);
                if (rn(z, 1) == 1) { m.put("p_arp_speed", 0.5 + r(z) * 0.2); int num = rn(z, 7) + 1, den = num + rn(z, 7) + 2; m.put("p_arp_mod", (double) num / den); }
                break;
            }
            case "laser": {
                int wt = rn(z, 2);
                if (wt == 2 && rn(z, 1) == 1) wt = rn(z, 1);
                m.put("wave_type", wt);
                if (rn(z, 2) == 0) { double b = 0.3 + r(z) * 0.6; m.put("p_base_freq", b); m.put("p_freq_limit", r(z) * 0.1); m.put("p_freq_ramp", -0.35 - r(z) * 0.3); }
                else { double b = 0.5 + r(z) * 0.5; m.put("p_base_freq", b); m.put("p_freq_limit", Math.max(0.2, b - 0.2 - r(z) * 0.6)); m.put("p_freq_ramp", -0.15 - r(z) * 0.2); }
                if (wt == 0 && rn(z, 1) == 1) { m.put("p_duty", r(z) * 0.5); m.put("p_duty_ramp", r(z) * 0.2); } else { m.put("p_duty", 0.4 + r(z) * 0.5); m.put("p_duty_ramp", -r(z) * 0.7); }
                m.put("p_env_attack", 0.0); m.put("p_env_sustain", 0.1 + r(z) * 0.2); m.put("p_env_decay", r(z) * 0.4);
                if (rn(z, 1) == 1) m.put("p_env_punch", r(z) * 0.3);
                if (rn(z, 2) == 0) { m.put("p_pha_offset", r(z) * 0.2); m.put("p_pha_ramp", -r(z) * 0.2); }
                if (rn(z, 1) == 1) m.put("p_hpf_freq", r(z) * 0.3);
                break;
            }
            case "explosion": {
                m.put("wave_type", 3);
                if (rn(z, 1) == 1) { m.put("p_base_freq", 0.1 + r(z) * 0.4); m.put("p_freq_ramp", -0.1 + r(z) * 0.4); } else { m.put("p_base_freq", 0.2 + r(z) * 0.7); m.put("p_freq_ramp", -0.2 - r(z) * 0.2); }
                m.put("p_base_freq", Math.pow((Double) m.get("p_base_freq"), 2));
                if (rn(z, 4) == 0) m.put("p_freq_ramp", 0.0);
                if (rn(z, 2) == 0) m.put("p_repeat_speed", 0.3 + r(z) * 0.5);
                m.put("p_env_attack", 0.0); m.put("p_env_sustain", 0.1 + r(z) * 0.3); m.put("p_env_decay", r(z) * 0.5);
                if (rn(z, 1) == 0) { m.put("p_pha_offset", -0.3 + r(z) * 0.9); m.put("p_pha_ramp", -r(z) * 0.3); }
                m.put("p_env_punch", 0.2 + r(z) * 0.6);
                if (rn(z, 1) == 1) { m.put("p_vib_strength", r(z) * 0.7); m.put("p_vib_speed", r(z) * 0.6); }
                if (rn(z, 2) == 0) { m.put("p_arp_speed", 0.6 + r(z) * 0.3); m.put("p_arp_mod", 0.8 - r(z) * 1.6); }
                break;
            }
            case "powerup": {
                if (rn(z, 1) == 1) m.put("wave_type", 1); else m.put("p_duty", r(z) * 0.6);
                if (rn(z, 1) == 1) { m.put("p_base_freq", 0.2 + r(z) * 0.3); m.put("p_freq_ramp", 0.1 + r(z) * 0.4); m.put("p_repeat_speed", 0.4 + r(z) * 0.4); }
                else { m.put("p_base_freq", 0.2 + r(z) * 0.3); m.put("p_freq_ramp", 0.05 + r(z) * 0.2); if (rn(z, 1) == 1) { m.put("p_vib_strength", r(z) * 0.7); m.put("p_vib_speed", r(z) * 0.6); } }
                m.put("p_env_attack", 0.0); m.put("p_env_sustain", r(z) * 0.4); m.put("p_env_decay", 0.1 + r(z) * 0.4);
                break;
            }
            case "hit": {
                int wt = rn(z, 2);
                m.put("wave_type", wt == 2 ? 3 : wt);
                if ((Integer) m.get("wave_type") == 0) m.put("p_duty", r(z) * 0.6);
                m.put("p_base_freq", 0.2 + r(z) * 0.6); m.put("p_freq_ramp", -0.3 - r(z) * 0.4);
                m.put("p_env_attack", 0.0); m.put("p_env_sustain", r(z) * 0.1); m.put("p_env_decay", 0.1 + r(z) * 0.2);
                if (rn(z, 1) == 1) m.put("p_hpf_freq", r(z) * 0.3);
                break;
            }
            case "jump": {
                m.put("wave_type", 0); m.put("p_duty", r(z) * 0.6); m.put("p_base_freq", 0.3 + r(z) * 0.3); m.put("p_freq_ramp", 0.1 + r(z) * 0.2);
                m.put("p_env_attack", 0.0); m.put("p_env_sustain", 0.1 + r(z) * 0.3); m.put("p_env_decay", 0.1 + r(z) * 0.2);
                if (rn(z, 1) == 1) m.put("p_hpf_freq", r(z) * 0.3);
                if (rn(z, 1) == 1) m.put("p_lpf_freq", 1 - r(z) * 0.6);
                break;
            }
            default: {   // blip
                m.put("wave_type", rn(z, 1)); if ((Integer) m.get("wave_type") == 0) m.put("p_duty", r(z) * 0.6);
                m.put("p_base_freq", 0.2 + r(z) * 0.4); m.put("p_env_attack", 0.0); m.put("p_env_sustain", 0.1 + r(z) * 0.1); m.put("p_env_decay", r(z) * 0.2); m.put("p_hpf_freq", 0.1);
            }
        }
        return m;
    }

    // ------------------------------------------------------------ the synth (sfxr's, at 44.1 kHz with 8x oversampling)

    private static double v(Map<String, Object> m, String k) { return ((Number) m.get(k)).doubleValue(); }

    /** The sound as float samples at 44.1 kHz (at most about 7 seconds), peak 1. */
    static float[] synth(Map<String, Object> ps) {
        int wave = ((Number) ps.get("wave_type")).intValue();
        Random noiseRnd = new Random(12345);
        double[] noise = new double[32];
        for (int i = 0; i < 32; i++) noise[i] = noiseRnd.nextDouble() * 2 - 1;
        double[] phaserBuf = new double[1024];
        int phaserPos = 0;
        double period = 0, periodMax = 0, periodMult = 0, periodMultSlide, dutyCycle, dutyCycleSlide, arpMult, vibPhase = 0;
        int arpTime = 0, elapsedRepeat = 0;
        boolean enableCut = false, finished = false;
        // the parts that never repeat
        double fltw = Math.pow(v(ps, "p_lpf_freq"), 3) * 0.1;
        boolean lowpass = v(ps, "p_lpf_freq") != 1;
        double fltwD = 1 + v(ps, "p_lpf_ramp") * 0.0001;
        double fltdmp = Math.min(0.8, 5 / (1 + Math.pow(v(ps, "p_lpf_resonance"), 2) * 20) * (0.01 + fltw));
        double flthp = Math.pow(v(ps, "p_hpf_freq"), 2) * 0.1, flthpD = 1 + v(ps, "p_hpf_ramp") * 0.0003;
        double vibSpeed = Math.pow(v(ps, "p_vib_speed"), 2) * 0.01, vibAmp = v(ps, "p_vib_strength") * 0.5;
        int len0 = (int) Math.floor(v(ps, "p_env_attack") * v(ps, "p_env_attack") * 100000), len1 = (int) Math.floor(v(ps, "p_env_sustain") * v(ps, "p_env_sustain") * 100000),
            len2 = (int) Math.floor(v(ps, "p_env_decay") * v(ps, "p_env_decay") * 100000 + 10);
        double punch = v(ps, "p_env_punch");
        double phaserOffset = Math.pow(v(ps, "p_pha_offset"), 2) * 1020, phaserDelta = Math.pow(v(ps, "p_pha_ramp"), 2);
        if (v(ps, "p_pha_offset") < 0) phaserOffset = -phaserOffset;
        if (v(ps, "p_pha_ramp") < 0) phaserDelta = -phaserDelta;
        int phaserInt = (int) Math.floor(Math.abs(phaserOffset));
        int repeatLimit = v(ps, "p_repeat_speed") == 0 ? 0 : (int) Math.floor(Math.pow(1 - v(ps, "p_repeat_speed"), 2) * 20000 + 32);
        double dutyParam = v(ps, "p_duty"), dutyRamp = v(ps, "p_duty_ramp");
        double fltp = 0, fltdp = 0, fltphp = 0;
        int phase = 0, stage = 0, elapsedEnv = 0;
        int[] lens = {len0, len1, len2};
        int envLen = len0;
        double envVol = 0;
        boolean init = true;
        int max = (len0 + len1 + len2 + 200) ;
        float[] out = new float[max];
        int n = 0;
        periodMultSlide = -Math.pow(v(ps, "p_freq_dramp"), 3) * 0.000001;
        dutyCycle = 0.5 - dutyParam * 0.5;
        dutyCycleSlide = -dutyRamp * 0.00005;
        arpMult = 1;
        while (!finished && n < max) {
            if (init || (repeatLimit != 0 && elapsedRepeat >= repeatLimit)) {   // initForRepeat
                init = false;
                elapsedRepeat = 0;
                period = 100 / (v(ps, "p_base_freq") * v(ps, "p_base_freq") + 0.001);
                periodMax = 100 / (v(ps, "p_freq_limit") * v(ps, "p_freq_limit") + 0.001);
                enableCut = v(ps, "p_freq_limit") > 0;
                periodMult = 1 - Math.pow(v(ps, "p_freq_ramp"), 3) * 0.01;
                periodMultSlide = -Math.pow(v(ps, "p_freq_dramp"), 3) * 0.000001;
                dutyCycle = 0.5 - dutyParam * 0.5;
                dutyCycleSlide = -dutyRamp * 0.00005;
                arpMult = v(ps, "p_arp_mod") >= 0 ? 1 - Math.pow(v(ps, "p_arp_mod"), 2) * 0.9 : 1 + Math.pow(v(ps, "p_arp_mod"), 2) * 10;
                arpTime = (int) Math.floor(Math.pow(1 - v(ps, "p_arp_speed"), 2) * 20000 + 32);
                if (v(ps, "p_arp_speed") == 1) arpTime = 0;
            }
            elapsedRepeat++;
            if (arpTime != 0 && elapsedRepeat >= arpTime) { arpTime = 0; period *= arpMult; }
            periodMult += periodMultSlide;
            period *= periodMult;
            if (period > periodMax) { period = periodMax; if (enableCut) finished = true; }
            double pt = period;
            if (vibAmp > 0) { vibPhase += vibSpeed; pt = period * (1 + Math.sin(vibPhase) * vibAmp); }
            int ptI = Math.max(8, (int) Math.floor(pt));
            if (wave == 0) { dutyCycle += dutyCycleSlide; dutyCycle = Math.max(0, Math.min(0.5, dutyCycle)); }
            if (++elapsedEnv > envLen) {
                elapsedEnv = 0;
                stage++;
                if (stage > 2) { finished = true; stage = 3; } else envLen = lens[stage];
            }
            switch (stage) {
                case 0: envVol = len0 == 0 ? 1 : (double) elapsedEnv / len0; break;
                case 1: envVol = 1 + (1 - (double) elapsedEnv / Math.max(1, len1)) * 2 * punch; break;
                case 2: envVol = 1 - (double) elapsedEnv / Math.max(1, len2); break;
                default: envVol = 0;
            }
            phaserOffset += phaserDelta;
            phaserInt = (int) Math.floor(phaserOffset);
            if (phaserInt < 0) phaserInt = -phaserInt; else if (phaserInt > 1023) phaserInt = 1023;
            if (flthpD != 0) { flthp *= flthpD; flthp = Math.max(0.00001, Math.min(0.1, flthp)); }
            double sample = 0;
            for (int si = 0; si < 8; si++) {
                double sub;
                phase++;
                if (phase >= ptI) { phase %= ptI; if (wave == 3) for (int i = 0; i < 32; i++) noise[i] = noiseRnd.nextDouble() * 2 - 1; }
                double fp = (double) phase / ptI;
                switch (wave) {
                    case 0: sub = fp < dutyCycle ? 0.5 : -0.5; break;
                    case 1: sub = 1 - fp * 2; break;
                    case 2: sub = Math.sin(fp * 2 * Math.PI); break;
                    default: sub = noise[(int) Math.floor(phase * 32.0 / ptI) % 32];
                }
                double pp = fltp;
                fltw *= fltwD; fltw = Math.max(0, Math.min(0.1, fltw));
                if (lowpass) { fltdp += (sub - fltp) * fltw; fltdp -= fltdp * fltdmp; } else { fltp = sub; fltdp = 0; }
                fltp += fltdp;
                fltphp += fltp - pp; fltphp -= fltphp * flthp;
                sub = fltphp;
                phaserBuf[phaserPos & 1023] = sub;
                sub += phaserBuf[(phaserPos - phaserInt + 1024) & 1023];
                phaserPos = (phaserPos + 1) & 1023;
                sample += sub * envVol;
            }
            out[n++] = (float) (sample / 8);
        }
        return java.util.Arrays.copyOf(out, Math.max(n, 1));
    }

    /** The sound rendered into a new 48 kHz mono WAV in the studio's working folder (16 bit, its peak at -3 dB). */
    static Path render(Map<String, Object> ps) throws IOException {
        float[] x = synth(ps);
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
