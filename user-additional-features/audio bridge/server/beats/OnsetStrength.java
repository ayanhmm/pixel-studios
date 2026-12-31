package pixelstudios.addons.audiobridge.beats;

import java.util.Arrays;

/**
 * How much the sound changes, frame by frame (an onset strength envelope): fed one sample at a time, as the sound streams
 * from ffmpeg, so a long song never sits in memory. For each short frame (512 samples, a new one every 128) it groups the
 * frequencies into bands that widen as they go up (as hearing does, so a hi-hat's hiss doesn't outweigh a kick drum), compares
 * the loudness of each band with the frame before and adds up the rises (spectral flux on a log scale). It keeps a second sum
 * for the bands below 200 Hz (kick drums and bass notes), which tells strong beats apart.
 */
public final class OnsetStrength {
    public static final int RATE = 11025, FRAME = 512, HOP = 128;
    private static final double LOW_HZ = 200, COMPRESS = 100;

    private final float[] ring = new float[FRAME];
    private final float[] frame = new float[FRAME];
    private final double[] window = Spectrum.hann(FRAME), re = new double[FRAME], im = new double[FRAME];
    private final double[] mag = new double[FRAME / 2 + 1];
    private final int[] bandOf = bands();
    private final int bandCount = bandOf[bandOf.length - 1] + 1, lowBands = bandOf[(int) Math.ceil(LOW_HZ * FRAME / RATE)];
    private double[] level = new double[bandCount], prev = new double[bandCount];
    private float[] flux = new float[1024], low = new float[1024];
    private int frames, filled, sinceHop;
    private long samples;
    private double energy;
    private boolean first = true;

    /** One sample, from -1 to 1. */
    public void accept(float s) {
        ring[(int) (samples % FRAME)] = s;
        samples++;
        energy += (double) s * s;
        if (filled < FRAME) filled++;
        if (++sinceHop >= HOP && filled == FRAME) { sinceHop = 0; step(); }
    }

    private void step() {
        int start = (int) (samples % FRAME);
        for (int i = 0; i < FRAME; i++) frame[i] = ring[(start + i) % FRAME];
        Spectrum.magnitudes(frame, window, re, im, mag);
        Arrays.fill(level, 0);
        for (int k = 1; k < mag.length; k++) level[bandOf[k]] += mag[k];
        double all = 0, bass = 0;
        for (int b = 0; b < bandCount; b++) {
            level[b] = Math.log1p(COMPRESS * level[b]);
            double rise = first ? 0 : Math.max(0, level[b] - prev[b]);
            all += rise;
            if (b <= lowBands) bass += rise;
        }
        first = false;
        double[] t = prev; prev = level; level = t;
        if (frames == flux.length) { flux = Arrays.copyOf(flux, frames * 2); low = Arrays.copyOf(low, frames * 2); }
        flux[frames] = (float) all;
        low[frames] = (float) bass;
        frames++;
    }

    /** Each frequency's band (bin 0, the steady part, is left out): bands about a sixth of an octave wide, at least one bin. */
    static int[] bands() {
        int[] out = new int[FRAME / 2 + 1];
        int band = 0;
        double edge = 0;
        for (int k = 1; k < out.length; k++) {
            double hz = (double) k * RATE / FRAME;
            if (hz > edge) { if (k > 1) band++; edge = Math.max(hz, hz * Math.pow(2, 1 / 6.0)); }
            out[k] = band;
        }
        return out;
    }

    /** The rises, one a frame. */
    public float[] flux() { return Arrays.copyOf(flux, frames); }
    /** The rises below 200 Hz, one a frame. */
    public float[] low() { return Arrays.copyOf(low, frames); }
    /** Frames a second. */
    public static double fps() { return (double) RATE / HOP; }
    /** The time in seconds a frame stands for (where a sudden sound shows most in it). */
    public static double time(double frame) { return (frame * HOP + FRAME * 0.5) / RATE + DELAY; }
    /** Seconds of sound fed. */
    public double seconds() { return (double) samples / RATE; }
    /** How loud the whole sound was (root mean square, 0 to 1). */
    public double loudness() { return samples == 0 ? 0 : Math.sqrt(energy / samples); }

    /** A sudden sound shows most in the flux a little before the frame's middle reaches it: this many seconds, measured on
     *  made-up drums at 60 to 140 beats a minute (the tests' songs). */
    static final double DELAY = 0.009;
}
