package pixelstudios.addons.voicestudio.synth;

import java.util.Random;

/**
 * (2026-12-30, owner) The beat's drums, each made sample by sample from sine waves and noise on this Mac: no recordings. The
 * kick and the 808 are falling sine waves, the snare a tone with noise, the clap three quick bursts of noise, the hi-hats
 * bright noise, the dhol a deep and a slapped head, the shaker a short hiss.
 */
final class BedDrums {
    private BedDrums() {}

    private static int start(float[] b, double at) { return (int) Math.round(at * BedSynth.SR); }
    private static double t(int i) { return i / (double) BedSynth.SR; }

    static void kick(float[] b, double at, double g) {
        int s0 = start(b, at), len = (int) (0.45 * BedSynth.SR);
        double ph = 0;
        for (int i = 0; i < len && s0 + i < b.length; i++) {
            double t = t(i), f = 48 + 110 * Math.exp(-t / 0.045);
            ph += f / BedSynth.SR;
            b[s0 + i] += (float) (g * 0.42 * Math.exp(-t / 0.22) * Math.min(1, t / 0.0015) * BedInstruments.sin(ph) + g * 0.08 * Math.exp(-t / 0.004));
        }
    }
    static void snare(float[] b, double at, double g, Random rnd) {
        int s0 = start(b, at), len = (int) (0.3 * BedSynth.SR);
        double ph = 0, prev = 0;
        for (int i = 0; i < len && s0 + i < b.length; i++) {
            double t = t(i), x = rnd.nextDouble() * 2 - 1, hp = x - prev;
            prev = x;
            ph += (185 + 40 * Math.exp(-t / 0.02)) / BedSynth.SR;
            b[s0 + i] += (float) (g * (0.14 * Math.exp(-t / 0.06) * BedInstruments.sin(ph) + 0.13 * Math.exp(-t / 0.11) * hp) * Math.min(1, t / 0.001));
        }
    }
    static void clap(float[] b, double at, double g, Random rnd) {
        int s0 = start(b, at), len = (int) (0.32 * BedSynth.SR);
        double lp = 0, prev = 0;
        for (int i = 0; i < len && s0 + i < b.length; i++) {
            double t = t(i), x = rnd.nextDouble() * 2 - 1;
            lp += 0.45 * (x - lp);
            double band = lp - prev;
            prev = lp;
            double e = t < 0.03 ? Math.exp(-(t % 0.01) / 0.003) : Math.exp(-(t - 0.03) / 0.09);
            b[s0 + i] += (float) (g * 0.3 * e * band);
        }
    }
    /** A hi-hat: open rings for the time given (cut by the next closed one), closed is short. */
    static void hat(float[] b, double at, double g, double ring, Random rnd) {
        int s0 = start(b, at), len = (int) (ring * BedSynth.SR);
        double prev = 0, prev2 = 0;
        for (int i = 0; i < len && s0 + i < b.length; i++) {
            double t = t(i), x = rnd.nextDouble() * 2 - 1, hp = x - 2 * prev + prev2;
            prev2 = prev;
            prev = x;
            double tau = ring > 0.1 ? ring / 3 : 0.022;
            b[s0 + i] += (float) (g * 0.05 * Math.exp(-t / tau) * Math.min(1, t / 0.0008) * Math.min(1, (len - i) / 96.0) * hp);
        }
    }
    /** The 808: a long low sine wave at the chord's root, sliding a little into the note, held until the next one. */
    static void bass808(float[] b, double at, double g, double f, double dur) {
        int s0 = start(b, at), len = (int) (dur * BedSynth.SR);
        double ph = 0;
        for (int i = 0; i < len && s0 + i < b.length; i++) {
            double t = t(i), fr = f * (1 + 0.35 * Math.exp(-t / 0.03));
            ph += fr / BedSynth.SR;
            double s = BedInstruments.sin(ph) + 0.18 * BedInstruments.sin(2 * ph);
            b[s0 + i] += (float) (g * 0.36 * Math.tanh(1.6 * s) * Math.exp(-t / 0.9) * Math.min(1, t / 0.003) * Math.min(1, (len - i) / 1920.0));
        }
    }
    /** The dhol: the deep head (falling) and, when strong, the slapped thin head. */
    static void dhol(float[] b, double at, double g, boolean slap, Random rnd) {
        int s0 = start(b, at), len = (int) (0.5 * BedSynth.SR);
        double ph = 0, ph2 = 0;
        for (int i = 0; i < len && s0 + i < b.length; i++) {
            double t = t(i);
            ph += (82 * (1 + 0.5 * Math.exp(-t / 0.04))) / BedSynth.SR;
            ph2 += 410 / BedSynth.SR;
            double s = 0.3 * Math.exp(-t / 0.18) * BedInstruments.sin(ph);
            if (slap) s += Math.exp(-t / 0.05) * (0.1 * BedInstruments.sin(ph2) + 0.06 * (rnd.nextDouble() * 2 - 1));
            b[s0 + i] += (float) (g * s * Math.min(1, t / 0.0015));
        }
    }
    static void shaker(float[] b, double at, double g, Random rnd) {
        int s0 = start(b, at), len = (int) (0.12 * BedSynth.SR);
        double prev = 0;
        for (int i = 0; i < len && s0 + i < b.length; i++) {
            double t = t(i), x = rnd.nextDouble() * 2 - 1, hp = x - prev;
            prev = x;
            b[s0 + i] += (float) (g * 0.05 * Math.min(1, t / 0.015) * Math.exp(-Math.max(0, t - 0.015) / 0.035) * hp);
        }
    }
}
