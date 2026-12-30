package addontests.audiobridge.unit;

import pixelstudios.addons.audiobridge.beats.OnsetStrength;
import java.util.Random;

/**
 * Made-up songs for the beat finder's tests, made here sample by sample (no files, no samples from anywhere): a kick drum
 * on every beat (louder on the first of each bar), a softer hi-hat between beats, steady noise underneath, all starting
 * after an offset. Also silence, plain noise, and a speech-like sound (bursts of noise at uneven, syllable-like gaps).
 */
final class SyntheticSongs {
    private SyntheticSongs() {}

    static final int RATE = OnsetStrength.RATE;

    /** The samples of a song at {@code bpm}, {@code seconds} long, the first beat at {@code offset}, noise at {@code noise}. */
    static float[] song(double bpm, double seconds, double offset, double noise, long seed) {
        float[] out = new float[(int) (seconds * RATE)];
        Random r = new Random(seed);
        for (int i = 0; i < out.length; i++) out[i] = (float) (noise * (r.nextDouble() * 2 - 1));
        double step = 60 / bpm;
        int n = 0;
        for (double t = offset; t < seconds; t = offset + ++n * step) {
            kick(out, t, n % 4 == 0 ? 0.9 : 0.55);
            hat(out, t + step / 2, 0.12, r);
        }
        return out;
    }

    /** Where the beats of {@link #song} are. */
    static double[] beats(double bpm, double seconds, double offset) {
        int n = (int) Math.ceil((seconds - offset) * bpm / 60 - 1e-9);
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = offset + i * 60 / bpm;
        return out;
    }

    static float[] silence(double seconds) { return new float[(int) (seconds * RATE)]; }

    static float[] noise(double seconds, double level, long seed) {
        float[] out = new float[(int) (seconds * RATE)];
        Random r = new Random(seed);
        for (int i = 0; i < out.length; i++) out[i] = (float) (level * (r.nextDouble() * 2 - 1));
        return out;
    }

    /** Syllable-like bursts at uneven gaps (0.12 to 0.45 s), with pauses between phrases. */
    static float[] speechLike(double seconds, long seed) {
        float[] out = noise(seconds, 0.002, seed);
        Random r = new Random(seed + 1);
        double t = 0.3;
        while (t < seconds - 0.5) {
            int syllables = 3 + r.nextInt(8);
            for (int s = 0; s < syllables && t < seconds - 0.5; s++) {
                double len = 0.08 + r.nextDouble() * 0.15, pitch = 110 + r.nextDouble() * 90;
                for (int i = (int) (t * RATE); i < Math.min(out.length, (int) ((t + len) * RATE)); i++) {
                    double u = (i / (double) RATE - t) / len, env = Math.sin(Math.PI * u);
                    out[i] += (float) (0.3 * env * (Math.sin(2 * Math.PI * pitch * i / RATE) + 0.4 * (r.nextDouble() - 0.5)));
                }
                t += len + 0.04 + r.nextDouble() * 0.25;
            }
            t += 0.3 + r.nextDouble() * 0.6;
        }
        return out;
    }

    /** The onset envelope of some samples. */
    static OnsetStrength listen(float[] samples) {
        OnsetStrength o = new OnsetStrength();
        for (float s : samples) o.accept(s);
        return o;
    }

    private static void kick(float[] out, double t, double gain) {
        int from = (int) Math.round(t * RATE);
        for (int i = 0; i < (int) (0.25 * RATE) && from + i < out.length; i++) {
            double u = i / (double) RATE, f = 50 + 90 * Math.exp(-u * 30);
            out[from + i] += (float) (gain * Math.exp(-u * 14) * Math.sin(2 * Math.PI * f * u));
        }
    }

    private static void hat(float[] out, double t, double gain, Random r) {
        int from = (int) Math.round(t * RATE);
        double last = 0;
        for (int i = 0; i < (int) (0.05 * RATE) && from + i < out.length; i++) {
            double x = r.nextDouble() * 2 - 1;
            out[from + i] += (float) (gain * Math.exp(-i / (double) RATE * 80) * (x - last));
            last = x;
        }
    }
}
