package pixelstudios.addons.voicestudio.render;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * (2026-12-26, the owner: "suggest an equaliser") How a voice's sound is spread from low to high: the share of its energy in eight bands, in dB of the whole,
 * over the moments somebody speaks. Compared with {@link #CLEAR}, it says how far a voice is from clear recorded speech.
 */
public final class SpeechBalance {
    private SpeechBalance() {}

    static final int RATE = 48000, SIZE = 4096;
    /** The bands' edges in Hz: rumble, low, boxy, body, clarity, presence, crispness, air. */
    static final double[] EDGES = {20, 80, 200, 500, 1000, 2000, 5000, 9000, 16000};
    /** Clear recorded speech: the long-term average spectrum of speech (Byrne and others, 1994, men and women together) with what recordings add for small
     *  speakers: 4 dB of presence, 3 of crispness, 2 of air, 1 less boxiness. */
    static final double[] CLEAR = {-32, -8.5, -4, -5.8, -12, -12.8, -18.7, -21.6};
    /** How much each band counts. */
    static final double[] WEIGHT = {0, 0.6, 1, 1, 1, 1.5, 1, 0.4};

    /** The energy in each band, dB of the whole; null when nobody speaks in it. filters: an equaliser's ("" for none). */
    public static double[] of(Path in, String filters) throws IOException, InterruptedException {
        float[] x = Ffmpeg.samples(List.of("-i", in.toString(), "-vn", "-af", "aresample=" + RATE + (filters.isEmpty() ? "" : "," + filters), "-ac", "1"));
        double loudest = 0;
        for (int at = 0; at + SIZE <= x.length; at += SIZE / 2) loudest = Math.max(loudest, energy(x, at));
        if (loudest < 1e-7) return null;
        double[] power = new double[SIZE / 2], re = new double[SIZE], im = new double[SIZE];
        for (int at = 0; at + SIZE <= x.length; at += SIZE / 2) {
            if (energy(x, at) < loudest * 1e-3) continue;   // a pause
            for (int i = 0; i < SIZE; i++) { re[i] = x[at + i] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / SIZE)); im[i] = 0; }
            fft(re, im);
            for (int i = 0; i < power.length; i++) power[i] += re[i] * re[i] + im[i] * im[i];
        }
        double[] bands = new double[EDGES.length - 1];
        double all = 1e-20;
        for (int i = 1; i < power.length; i++) {
            double f = (double) i * RATE / SIZE;
            all += power[i];
            for (int b = 0; b < bands.length; b++) if (f >= EDGES[b] && f < EDGES[b + 1]) bands[b] += power[i];
        }
        for (int b = 0; b < bands.length; b++) bands[b] = 10 * Math.log10(bands[b] / all + 1e-9);
        return bands;
    }

    /** How far these bands are from clear speech: the weighted average difference in dB (0 is the same). Rumble counts only when there is too much of it. */
    public static double off(double[] bands) {
        double sum = 0, weights = 0;
        for (int b = 0; b < bands.length; b++) {
            double d = Math.max(-10, Math.min(10, bands[b] - CLEAR[b]));
            sum += WEIGHT[b] * d * d; weights += WEIGHT[b];
        }
        double rumble = Math.max(0, bands[0] + 20) / 4;
        return Math.sqrt(sum / weights) + rumble;
    }

    /** What changed most, in words: "more presence (+3.1 dB), less boxiness (-0.7 dB)". */
    public static String change(double[] before, double[] after) {
        String[][] words = {{"more rumble", "less rumble"}, {"more low end", "less low end"}, {"more boxiness", "less boxiness"}, {"more body", "less body"},
                {"more clarity", "less clarity"}, {"more presence", "less presence"}, {"crisper", "softer on s sounds"}, {"more air", "less air"}};
        StringBuilder out = new StringBuilder();
        boolean[] said = new boolean[before.length];
        for (int n = 0; n < 3; n++) {
            int best = -1;
            for (int b = 1; b < before.length; b++) if (!said[b] && (best < 0 || Math.abs(after[b] - before[b]) * (0.3 + WEIGHT[b]) > Math.abs(after[best] - before[best]) * (0.3 + WEIGHT[best]))) best = b;
            said[best] = true;
            double d = after[best] - before[best];
            if (Math.abs(d) >= 0.4) out.append(out.isEmpty() ? "" : ", ").append(words[best][d > 0 ? 0 : 1]).append(String.format(Locale.ROOT, " (%+.1f dB)", d));
        }
        return out.toString();
    }

    private static double energy(float[] x, int at) { double e = 0; for (int i = at; i < at + SIZE; i++) e += x[i] * x[i]; return e / SIZE; }

    /** A fast Fourier transform in place (its length is a power of two). */
    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= n; len <<= 1) for (int k = 0; k < len / 2; k++) {
            double a = -2 * Math.PI * k / len, wr = Math.cos(a), wi = Math.sin(a);
            for (int i = k; i < n; i += len) {
                int o = i + len / 2;
                double xr = re[o] * wr - im[o] * wi, xi = re[o] * wi + im[o] * wr;
                re[o] = re[i] - xr; im[o] = im[i] - xi; re[i] += xr; im[i] += xi;
            }
        }
    }

    /** Raw little-endian floats as numbers. */
    static float[] floats(byte[] raw) {
        float[] out = new float[raw.length / 4];
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(out);
        return out;
    }
}
