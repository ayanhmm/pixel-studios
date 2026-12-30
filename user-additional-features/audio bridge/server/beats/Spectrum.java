package pixelstudios.addons.audiobridge.beats;

/**
 * A small in-place fast Fourier transform (radix 2), written for the beat finder: it needs only the size of each frequency
 * in one short frame of sound. Pure: no files, no state between calls.
 */
public final class Spectrum {
    private Spectrum() {}

    /**
     * The magnitude of each frequency of {@code frame} (its length a power of two), after a Hann window: {@code out[k]} for k
     * from 0 to n/2. {@code re} and {@code im} are scratch arrays of the frame's length.
     */
    public static void magnitudes(float[] frame, double[] window, double[] re, double[] im, double[] out) {
        int n = frame.length;
        for (int i = 0; i < n; i++) { re[i] = frame[i] * window[i]; im[i] = 0; }
        transform(re, im);
        for (int k = 0; k <= n / 2; k++) out[k] = Math.hypot(re[k], im[k]);
    }

    /** A Hann window of length n. */
    public static double[] hann(int n) {
        double[] w = new double[n];
        for (int i = 0; i < n; i++) w[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n);
        return w;
    }

    /** The transform itself, in place. */
    static void transform(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {   // bit-reversed order
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len, wr = Math.cos(ang), wi = Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = a + len / 2;
                    double xr = re[b] * cr - im[b] * ci, xi = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - xr; im[b] = im[a] - xi;
                    re[a] += xr; im[a] += xi;
                    double t = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr; cr = t;
                }
            }
        }
    }
}
