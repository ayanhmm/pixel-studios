package pixelstudios.addons.audiobridge.cuts;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a video's cuts fall on a song's beats: pure arithmetic on seconds, tested on its own. Times are video times (0 =
 * the video's start; a song beat at s is at s − the part's start). A scene's length is a whole number of frames (the
 * studio makes scenes at {@link #FPS} frames a second), and each cut is the beat's time rounded to the nearest frame, so
 * every cut is within half a frame of its beat however many scenes come before it (the error never adds up). The studio
 * joins scenes end to end (a scene's transition happens inside its own length), so a cut is the sum of the lengths before it.
 */
public final class BeatCuts {
    private BeatCuts() {}

    public static final int FPS = 30;
    /** The shortest scene the studio takes (0.5 s), in frames. */
    public static final int SHORTEST = 15;
    /** How far from a beat a cut may be and still be on it: one frame. */
    public static final double ON_BEAT = 1.0 / FPS;

    public static long frames(double seconds) { return Math.round(seconds * FPS); }
    public static double seconds(long frames) { return Math.round(frames * 10000.0 / FPS) / 10000.0; }

    /** Lengths in frames from where each scene ends (video seconds, in order); each at least {@link #SHORTEST}. */
    public static long[] fromEnds(double[] ends) {
        long[] out = new long[ends.length];
        long before = 0;
        for (int i = 0; i < ends.length; i++) {
            long end = Math.max(before + SHORTEST, frames(ends[i]));
            out[i] = end - before;
            before = end;
        }
        return out;
    }

    /** Where each scene starts, from lengths in seconds (each rounded to frames first, as the scene is made). */
    public static double[] starts(double[] lengths) {
        double[] s = new double[lengths.length];
        long at = 0;
        for (int i = 0; i < lengths.length; i++) { s[i] = at / (double) FPS; at += frames(lengths[i]); }
        return s;
    }

    /** The beat nearest t among those at least lo, or -1. */
    static int nearest(double[] beats, double t, double lo) {
        int best = -1;
        for (int i = 0; i < beats.length; i++) if (beats[i] >= lo - 1e-9 && (best < 0 || Math.abs(beats[i] - t) < Math.abs(beats[best] - t))) best = i;
        return best;
    }

    /**
     * Each scene's end moved to the nearest beat (kept scenes keep their length, and the scenes after them move with them).
     * A scene stays at least half a second; one past the last beat keeps its length. Lengths in frames.
     */
    public static long[] snap(double[] lengths, boolean[] keep, double[] beats) { return snap(lengths, keep, beats, new double[lengths.length]); }

    /** The same, with no scene ending before `least` seconds after it starts (as long as its voice needs): it goes to the next beat instead. */
    public static long[] snap(double[] lengths, boolean[] keep, double[] beats, double[] least) {
        double[] ends = new double[lengths.length];
        double start = 0;
        for (int i = 0; i < lengths.length; i++) {
            double end = start + (keep[i] ? lengths[i] : Math.max(lengths[i], least[i]));
            if (!keep[i] && beats.length > 0 && end <= beats[beats.length - 1] + lengths[i] / 2) {
                int b = nearest(beats, end, start + Math.max(SHORTEST / (double) FPS, least[i]));
                if (b >= 0) end = beats[b];
            }
            ends[i] = end;
            start = frames(end) / (double) FPS;
        }
        return fromEnds(ends);
    }

    /**
     * Suggested cuts: every scene not kept ends a whole number of steps of `every` beats after the beat it starts on, the
     * fewest that make it at least `shortest` seconds long. Kept scenes keep their length; scenes after the last beat
     * keep theirs. Lengths in frames.
     */
    public static long[] suggest(double[] lengths, boolean[] keep, double[] beats, int every, double shortest) { return suggest(lengths, keep, beats, every, shortest, new double[lengths.length]); }

    /** The same, with no scene shorter than its own `voice` needs (seconds; 0: no voice). */
    public static long[] suggest(double[] lengths, boolean[] keep, double[] beats, int every, double shortest, double[] voice) {
        double[] ends = new double[lengths.length];
        double start = 0;
        for (int i = 0; i < lengths.length; i++) {
            double least = Math.max(Math.max(shortest, voice[i]), SHORTEST / (double) FPS);
            double end = start + (keep[i] ? lengths[i] : Math.max(lengths[i], voice[i]));
            if (!keep[i]) {
                int from = nearest(beats, start, start - ON_BEAT);   // the beat it starts on, or the next one
                if (from >= 0) {
                    int k = from + every;
                    while (k < beats.length && beats[k] - start < least - 1e-9) k += every;
                    if (k < beats.length) end = beats[k];
                }
            }
            ends[i] = end;
            start = frames(end) / (double) FPS;
        }
        return fromEnds(ends);
    }

    /** The scenes whose end is more than a frame from every beat, among cuts inside the beats (0-based). The video's end isn't a cut. */
    public static List<Integer> offBeat(double[] lengths, double[] beats) {
        List<Integer> out = new ArrayList<>();
        if (beats.length == 0) return out;
        double[] st = starts(lengths);
        for (int i = 0; i + 1 < lengths.length; i++) {
            double end = st[i + 1];
            if (end > beats[beats.length - 1] + ON_BEAT) break;
            int b = nearest(beats, end, Double.NEGATIVE_INFINITY);
            if (Math.abs(beats[b] - end) > ON_BEAT + 1e-9) out.add(i);
        }
        return out;
    }

    /** The beats inside one scene, from its own start (rounded to the millisecond): its named marks. A beat within half a
     *  frame of a cut belongs to the scene that starts there. */
    public static double[] inside(double start, double length, double[] beats) {
        double half = 0.5 / FPS;
        return java.util.Arrays.stream(beats).filter((b) -> b >= start - half && b < start + length - half)
                .map((b) -> Math.max(0, Math.round((b - start) * 1000) / 1000.0)).toArray();
    }

    /** A song's beats as video times: the part's beats from `from` on, up to `to` (0: to the song's end). */
    public static double[] inPart(double[] songBeats, double from, double to) {
        return java.util.Arrays.stream(songBeats).filter((b) -> b >= from - 1e-6 && (to <= 0 || b <= to + 1e-6)).map((b) -> Math.max(0, b - from)).toArray();
    }
}
