package pixelstudios.addons.audiobridge.beats;

/**
 * Which beat of each bar is the strong one: the place in the bar whose beats carry the most low-frequency energy (a kick
 * drum or a bass note usually lands on the first beat of a bar). Pure.
 */
public final class StrongBeats {
    private StrongBeats() {}

    /** The bar sizes a person may pick (4 unless they say). */
    private static final int[] BARS = {3, 4, 6, 7, 8};

    /** Whether {@code bar} is one of them. */
    public static boolean allowed(int bar) {
        for (int b : BARS) if (b == bar) return true;
        return false;
    }

    /** The place in the bar (0 to bar − 1) of the strong beats, given each beat's low-frequency energy. */
    public static int phase(double[] lowAtBeat, int bar) {
        if (bar < 1 || lowAtBeat.length == 0) return 0;
        double[] sum = new double[bar];
        int[] count = new int[bar];
        for (int i = 0; i < lowAtBeat.length; i++) { sum[i % bar] += lowAtBeat[i]; count[i % bar]++; }
        int best = 0;
        for (int p = 1; p < bar; p++) if (count[p] > 0 && sum[p] / count[p] > sum[best] / Math.max(1, count[best])) best = p;
        return best;
    }

    /** The indexes of the strong beats among {@code beats} beats: every bar-th, starting at {@code phase}. */
    public static int[] indexes(int beats, int bar, int phase) {
        if (beats <= phase || bar < 1) return new int[0];
        int[] out = new int[(beats - phase + bar - 1) / bar];
        for (int i = 0; i < out.length; i++) out[i] = phase + i * bar;
        return out;
    }
}
