package pixelstudios.addons.voicestudio.synth;

/** The small reverb the music beds and the sound recipes share. */
final class Reverb {
    private Reverb() {}

    /** A small hall: four combs side by side and two allpasses, mixed in at wet (0–1). */
    static void reverb(float[] x, double wet) {
        int[] cd = {2381, 2851, 3217, 3539};
        double[] cf = {0.82, 0.8, 0.79, 0.77};
        float[][] cb = new float[4][];
        for (int i = 0; i < 4; i++) cb[i] = new float[cd[i]];
        int[] ci = new int[4];
        double[] damp = new double[4];
        int[] ad = {241, 83};
        float[][] ab = {new float[ad[0]], new float[ad[1]]};
        int[] ai = new int[2];
        for (int n = 0; n < x.length; n++) {
            double in = x[n], sum = 0;
            for (int i = 0; i < 4; i++) {
                double y = cb[i][ci[i]];
                damp[i] += 0.55 * (y - damp[i]);
                cb[i][ci[i]] = (float) (in * 0.25 + damp[i] * cf[i]);
                if (++ci[i] == cd[i]) ci[i] = 0;
                sum += y;
            }
            for (int i = 0; i < 2; i++) {   // allpass: smears the echoes
                double v = ab[i][ai[i]], y = -sum * 0.5 + v;
                ab[i][ai[i]] = (float) (sum + v * 0.5);
                sum = y;
                if (++ai[i] == ad[i]) ai[i] = 0;
            }
            x[n] = (float) (in * (1 - wet * 0.5) + sum * wet);
        }
    }
}
