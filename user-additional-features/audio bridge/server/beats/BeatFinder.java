package pixelstudios.addons.audiobridge.beats;

/**
 * A song's beats from its onset envelope (see {@link OnsetStrength}): the tempo ({@link TempoEstimate}), the beats
 * ({@link BeatTracker}), the strong beat of each bar ({@link StrongBeats}) and how sure it is. Or the same from a rhythm
 * someone already knows (a music bed's), with no listening at all. Pure.
 */
public final class BeatFinder {
    private BeatFinder() {}

    /** Below this repeat strength, or this few beats, there is no steady beat; at or above CLEAR it's clear. */
    static final double NONE = 0.12, CLEAR = 0.3, CONTRAST = 1.6, QUIET = 1e-4;
    /** A sound whose changes stay this small (the 95th centile of the flux) is steady, like a held note: no beats. Made-up
     *  drums give about 9 or more, even very soft; a steady tone stays below 1. */
    static final double FLAT = 2.0;
    static final int FEWEST = 8;

    /** The beats found, in seconds: every beat, the strong ones among them, beats in a bar, tempo; clear: no need to check. */
    public record Beats(double tempo, double[] beats, double[] strong, int bar, boolean clear) {}

    /** The beats of an envelope, or null when there's no steady beat (silence, speech, noise). */
    public static Beats find(float[] flux, float[] low, double loudness, int bar) {
        if (loudness < QUIET || flux.length < 32 || centile(flux, 0.95) < FLAT) return null;
        double fps = OnsetStrength.fps();
        float[] env = envelope(flux, fps);
        if (env == null) return null;
        float[] centred = env.clone();
        double mean = 0;
        for (float v : env) mean += v;
        mean /= env.length;
        for (int i = 0; i < centred.length; i++) centred[i] -= (float) mean;
        TempoEstimate.Result t = TempoEstimate.of(centred, fps);
        if (t.period() <= 0 || t.strength() < NONE) return null;
        int[] frames = trim(BeatTracker.track(env, t.period()), env);
        if (frames.length < FEWEST) return null;
        double atBeats = 0;
        for (int f : frames) atBeats += env[f];
        double contrast = atBeats / frames.length / Math.max(1e-9, mean);
        if (contrast < 1.2) return null;
        double[] times = new double[frames.length], lowAt = new double[frames.length];
        for (int i = 0; i < frames.length; i++) {
            times[i] = round3(Math.max(0, OnsetStrength.time(peak(flux, frames[i]))));
            for (int k = Math.max(0, frames[i] - 2); k <= Math.min(low.length - 1, frames[i] + 2); k++) lowAt[i] = Math.max(lowAt[i], low[k]);
        }
        int b = StrongBeats.allowed(bar) ? bar : 4, phase = StrongBeats.phase(lowAt, b);
        return new Beats(round2(t.tempo()), times, pick(times, StrongBeats.indexes(times.length, b, phase)), b, t.strength() >= CLEAR && contrast >= CONTRAST);
    }

    /** Beats from a rhythm already known: tempo, the first beat (seconds) and beats in a bar, up to {@code duration}. */
    public static Beats fromRhythm(double tempo, double first, int bar, double duration) {
        double step = 60 / tempo, start = first % step;
        int count = (int) Math.min(20000, Math.max(0, Math.ceil((duration - start) / step - 1e-9)));
        double[] beats = new double[count];
        for (int i = 0; i < count; i++) beats[i] = round3(start + i * step);
        int b = StrongBeats.allowed(bar) ? bar : 4, firstIndex = (int) Math.round((first - start) / step);
        return new Beats(round2(tempo), beats, pick(beats, StrongBeats.indexes(beats.length, b, Math.floorMod(firstIndex, b))), b, true);
    }

    /** The envelope the tempo and beats are found on: smoothed, its slow changes taken away, scaled so its spread is 1. */
    static float[] envelope(float[] flux, double fps) {
        int n = flux.length, half = (int) Math.round(fps / 2);
        float[] smooth = new float[n];
        for (int i = 0; i < n; i++) smooth[i] = 0.25f * flux[Math.max(0, i - 1)] + 0.5f * flux[i] + 0.25f * flux[Math.min(n - 1, i + 1)];
        double[] sum = new double[n + 1];
        for (int i = 0; i < n; i++) sum[i + 1] = sum[i] + smooth[i];
        float[] env = new float[n];
        double sq = 0;
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - half), z = Math.min(n, i + half + 1);
            env[i] = (float) Math.max(0, smooth[i] - (sum[z] - sum[a]) / (z - a));
            sq += (double) env[i] * env[i];
        }
        double spread = Math.sqrt(sq / n);
        if (spread <= 1e-9) return null;
        for (int i = 0; i < n; i++) env[i] /= (float) spread;
        return env;
    }

    /** The beats without those at either end that land on next to nothing (a quiet start or end of the song). */
    static int[] trim(int[] frames, float[] env) {
        if (frames.length < 3) return frames;
        float[] at = new float[frames.length];
        for (int i = 0; i < frames.length; i++) at[i] = env[frames[i]];
        float[] sorted = at.clone();
        java.util.Arrays.sort(sorted);
        double floor = 0.2 * sorted[sorted.length / 2];
        int a = 0, z = frames.length;
        while (a < z && at[a] < floor) a++;
        while (z > a && at[z - 1] < floor) z--;
        return java.util.Arrays.copyOfRange(frames, a, z);
    }

    /** The exact frame (between frames) of the sudden sound nearest {@code f}, within two frames. */
    static double peak(float[] flux, int f) {
        int best = f;
        for (int k = Math.max(1, f - 2); k <= Math.min(flux.length - 2, f + 2); k++) if (flux[k] > flux[best]) best = k;
        if (best < 1 || best > flux.length - 2) return best;
        double a = flux[best - 1], b = flux[best], c = flux[best + 1], d = a - 2 * b + c;
        return best + (d == 0 ? 0 : Math.max(-0.5, Math.min(0.5, 0.5 * (a - c) / d)));
    }

    static double centile(float[] v, double q) {
        float[] s = v.clone();
        java.util.Arrays.sort(s);
        return s[Math.min(s.length - 1, (int) (q * s.length))];
    }

    private static double[] pick(double[] times, int[] idx) {
        double[] out = new double[idx.length];
        for (int i = 0; i < idx.length; i++) out[i] = times[idx[i]];
        return out;
    }

    static double round3(double v) { return Math.round(v * 1000) / 1000.0; }
    static double round2(double v) { return Math.round(v * 100) / 100.0; }
}
