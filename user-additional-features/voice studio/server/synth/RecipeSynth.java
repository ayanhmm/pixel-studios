package pixelstudios.addons.voicestudio.synth;

import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** A checked sound-effect recipe (validation.RecipeValidator) turned into sound. */
public final class RecipeSynth {
    private RecipeSynth() {}

    private static final int SR = 48000;

    // ------------------------------------------------------------ the sound

    private static double dbl(Map<String, Object> m, String k) { return ((Number) m.get(k)).doubleValue(); }

    /** One layer drawn into its own buffer (its echo tail included), starting at 0. */
    private static float[] layer(Map<String, Object> l, double lengthSec, Random rnd) {
        String src = String.valueOf(l.get(Keys.SOURCE));
        double start = dbl(l, "start"), dur = l.get(VoiceStudioKeys.DUR) != null ? dbl(l, "dur") : lengthSec - start;
        dur = Math.max(0.01, Math.min(dur, lengthSec - start));
        Map<String, Object> echo = l.get(VoiceStudioKeys.ECHO) == null ? null : Util.map(l.get(VoiceStudioKeys.ECHO));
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
        if (l.get(VoiceStudioKeys.FILTER) != null) filter(x, len, Util.map(l.get(VoiceStudioKeys.FILTER)), dur);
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
    public static Path render(Map<String, Object> r) throws IOException {
        double length = dbl(r, "length");
        long seed = ((Number) r.get(VoiceStudioKeys.SEED)).longValue();
        float[] mix = new float[(int) Math.round(length * SR)];
        int idx = 0;
        for (Object o : (List<?>) r.get(Keys.LAYERS)) {
            Map<String, Object> l = Util.map(o);
            float[] x = layer(l, length, new Random(seed * 131 + idx++));
            int count = l.get(VoiceStudioKeys.REPEAT) == null ? 1 : (int) dbl(Util.map(l.get(VoiceStudioKeys.REPEAT)), "count");
            double every = l.get(VoiceStudioKeys.REPEAT) == null ? 0 : dbl(Util.map(l.get(VoiceStudioKeys.REPEAT)), "every");
            for (int k = 0; k < count; k++) {
                int s0 = (int) Math.round((dbl(l, "start") + k * every) * SR);
                for (int i = 0; i < x.length && s0 + i < mix.length; i++) mix[s0 + i] += x[i];
            }
        }
        if (dbl(r, "reverb") > 0) Reverb.reverb(mix, dbl(r, "reverb") / 100);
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
        return StudioFiles.writeRender(bb.array());
    }
}
