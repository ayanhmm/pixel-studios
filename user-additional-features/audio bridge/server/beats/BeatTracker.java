package pixelstudios.addons.audiobridge.beats;

import java.util.ArrayList;
import java.util.List;

/**
 * Beats by dynamic programming, as in Ellis (2007): the best chain of frames where the envelope is strong and each gap is
 * close to the beat length. A gap a beat long costs nothing; longer or shorter gaps cost more the further they stray (on a
 * log scale). Pure.
 */
public final class BeatTracker {
    private BeatTracker() {}

    /** How much a gap that strays from the beat length costs (Ellis's "tightness"). */
    public static final double TIGHTNESS = 100;

    /** The beat frames of {@code env} (normalised, zero or above) for a beat length of {@code period} frames, in order. */
    public static int[] track(float[] env, double period) {
        int n = env.length;
        if (n == 0 || period < 2) return new int[0];
        double[] score = new double[n];
        int[] from = new int[n];
        int lo = (int) Math.round(period / 2), hi = (int) Math.round(period * 2);
        for (int t = 0; t < n; t++) {
            double best = 0;
            int at = -1;
            for (int back = lo; back <= hi && t - back >= 0; back++) {
                double stray = Math.log(back / period), s = score[t - back] - TIGHTNESS * stray * stray;
                if (at < 0 || s > best) { best = s; at = t - back; }
            }
            score[t] = env[t] + (at < 0 ? 0 : Math.max(0, best));
            from[t] = at < 0 || best <= 0 ? -1 : at;
        }
        int end = n - 1;   // the last beat: the best score in the last beat length
        for (int t = n - 1; t >= Math.max(0, n - (int) Math.ceil(period)); t--) if (score[t] > score[end]) end = t;
        List<Integer> back = new ArrayList<>();
        for (int t = end; t >= 0; t = from[t]) back.add(t);
        int[] out = new int[back.size()];
        for (int i = 0; i < out.length; i++) out[i] = back.get(out.length - 1 - i);
        return out;
    }
}
