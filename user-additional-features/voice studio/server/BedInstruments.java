package pixelstudios.addons.voicestudio;

import java.util.Random;

/** The music beds' instruments, each made sample by sample. */
public final class BedInstruments {
    private BedInstruments() {}

    /** One sine period in 8192 steps, made with StrictMath so that every machine draws the same wave. */
    static final float[] SINE = new float[8193];
    static float sin(double cycles) {
        double x = (cycles - Math.floor(cycles)) * 8192;
        int i = (int) x;
        float f = (float) (x - i);
        return SINE[i] + (SINE[i + 1] - SINE[i]) * f;
    }
    /** How loud harmonic h is at t seconds into a note (0 and up). */
    interface Amp { double at(int h, double t); }
    /** A note: harmonics 1..n of freq added into mix from start (s) for dur (s), at gain, its loudness by amp, its pitch moved by vib
     *  (a factor at t; null = none). Controls change every BLOCK samples, in between they glide (no clicks). */
    static void note(float[] mix, double start, double dur, double freq, int n, double gain, Amp amp, Amp vib) {
        int s0 = (int) Math.round(start * MusicBeds.SR), len = (int) Math.round(dur * MusicBeds.SR);
        if (s0 < 0 || s0 >= mix.length || len <= 0) return;
        len = Math.min(len, mix.length - s0);
        double[] ph = new double[n + 1], prev = new double[n + 1], next = new double[n + 1];
        for (int h = 1; h <= n; h++) prev[h] = h * freq < MusicBeds.SR * 0.45 ? amp.at(h, 0) * gain : 0;
        double f0 = vib == null ? 1 : vib.at(0, 0);
        for (int b = 0; b * MusicBeds.BLOCK < len; b++) {
            int from = b * MusicBeds.BLOCK, to = Math.min(len, from + MusicBeds.BLOCK);
            double tn = to / (double) MusicBeds.SR, fn = vib == null ? 1 : vib.at(0, tn);
            for (int h = 1; h <= n; h++) next[h] = h * freq < MusicBeds.SR * 0.45 ? amp.at(h, tn) * gain : 0;
            for (int h = 1; h <= n; h++) {
                if (prev[h] == 0 && next[h] == 0) { ph[h] += h * freq * (to - from) * (f0 + fn) / 2 / MusicBeds.SR; continue; }
                double inc0 = h * freq * f0 / MusicBeds.SR, inc1 = h * freq * fn / MusicBeds.SR, p = ph[h];
                int m = to - from;
                for (int i = 0; i < m; i++) {
                    double u = (double) i / m;
                    mix[s0 + from + i] += (float) ((prev[h] + (next[h] - prev[h]) * u) * sin(p));
                    p += inc0 + (inc1 - inc0) * u;
                }
                ph[h] = p;
            }
            double[] t = prev; prev = next; next = t;
            f0 = fn;
        }
    }
    static double hz(int key, int semis, int octave) { return 440.0 * Math.pow(2, (key + semis + (octave - 4) * 12 - 9) / 12.0); }
    static double sw(double t, double dur, double a, double r) { return Math.min(1, t / a) * Math.min(1, Math.max(0, (dur - t) / r)); }   // attack and release, linear
    /** The tanpura: four strings (Pa, Sa, Sa, low Sa) plucked in turn, each with the buzzing overtones that bloom after the pluck. */
    static void tanpura(float[] mix, int key, double tempo, double secs, Random rnd) {
        double gap = 60 / tempo, cycle = gap * 4.4;
        int[] semis = {-5, 0, 0, -12};   // Pa below, Sa, Sa, Sa an octave below
        for (int c = 0; c * cycle < secs; c++)
            for (int s = 0; s < 4; s++) {
                double at = Math.max(0, c * cycle + s * gap + (rnd.nextDouble() - 0.5) * 0.03);   // (a little off the beat, never before the start)
                if (at >= secs) break;
                double f = hz(key, semis[s], 3), soft = 0.85 + 0.3 * rnd.nextDouble();
                double tau = 2.6, bloom = 0.35 + 0.03 * s;
                note(mix, at, 6, f, 18, 0.05 * soft, (h, t) -> {
                    double base = Math.pow(h, -0.9) * Math.exp(-t / (tau / Math.sqrt(h)));
                    double buzz = h < 4 ? 1 : 0.35 + 2.2 * Math.exp(-Math.pow(t - bloom - 0.025 * h, 2) / (2 * 0.22 * 0.22));
                    return base * buzz * Math.min(1, t / 0.006);
                }, null);
            }
    }
    static void pad(float[] mix, MusicBeds.Mood m, int key, double tempo, double secs) {
        double bar = 4 * 60 / tempo, len = bar * m.chordBars();
        double[] hv = {1, 0.42, 0.18, 0.07};
        for (int c = 0; c * len < secs; c++) {
            int[] chord = m.chords()[c % m.chords().length];
            double at = c * len, dur = len + 2.2;
            for (int k = 0; k < chord.length; k++) {
                double f = hz(key, chord[k], k == 0 ? 3 : 4);
                for (int d = 0; d < 2; d++) {
                    final int dd = d;
                    double detune = d == 0 ? 1.0035 : 0.9965, lfo = 0.09 + 0.03 * k;
                    note(mix, at, dur, f * detune, 4, 0.035, (h, t) -> hv[h - 1] * sw(t, dur, 1.8, 2.2) * (0.9 + 0.1 * sin(lfo * t + 0.2 * dd)), null);
                }
            }
        }
    }
    static void bass(float[] mix, MusicBeds.Mood m, int key, double tempo, double secs) {
        double beat = 60 / tempo, bar = 4 * beat, len = bar * m.chordBars();
        for (int c = 0; c * len < secs; c++) {
            int[] chord = m.chords()[c % m.chords().length];
            for (int b = 0; b < m.chordBars() * 2; b++) {
                double at = c * len + b * 2 * beat;
                if (at >= secs) break;
                int semi = b % 2 == 0 ? chord[0] : (chord.length > 2 ? chord[2] : chord[0]);
                double dur = 2 * beat * 0.95;
                note(mix, at, dur, hz(key, semi, 2), 3, 0.09, (h, t) -> (h == 1 ? 1 : h == 2 ? 0.35 : 0.1) * sw(t, dur, 0.015, 0.25) * Math.exp(-t / 1.4), null);
            }
        }
    }
    static void flute(float[] mix, MusicBeds.Mood m, int key, double tempo, double secs, Random rnd) {
        double beat = 60 / tempo, t0 = 8 * beat, len = beat * 4 * m.chordBars();
        int idx = m.scale().length / 2;
        double at = t0;
        while (at < secs - 1) {
            double dur = beat * (rnd.nextInt(3) + 2);
            if (rnd.nextDouble() < 0.28) { at += dur; continue; }   // a rest
            int[] chord = m.chords()[(int) (at / len) % m.chords().length];
            int step = rnd.nextInt(5) - 2;
            idx = Math.max(0, Math.min(m.scale().length - 1, idx + step));
            int semi = m.scale()[idx];
            if (rnd.nextDouble() < 0.5) {   // lean on the chord: the nearest chord tone
                int bestDelta = 99;
                for (int cs : chord) { int d = ((cs - semi) % 12 + 12) % 12; if (d > 6) d -= 12; if (Math.abs(d) < Math.abs(bestDelta)) bestDelta = d; }
                semi += bestDelta;
            }
            double f = hz(key, semi, 5), d2 = Math.min(dur, secs - at), vibStart = 0.3 + rnd.nextDouble() * 0.2, vrate = 5 + rnd.nextDouble() * 0.6;
            note(mix, at, d2, f, 3, 0.07, (h, t) -> (h == 1 ? 1 : h == 2 ? 0.22 : 0.06) * sw(t, d2, 0.14, 0.3), (h, t) -> 1 + 0.004 * Math.min(1, Math.max(0, (t - vibStart) / 0.5)) * sin(vrate * t));
            breath(mix, at, d2, 0.012, rnd);
            at += dur;
        }
    }
    /** Air in a flute note: noise passed through a gentle low-pass, as loud as the note. */
    static void breath(float[] mix, double start, double dur, double gain, Random rnd) {
        int s0 = (int) Math.round(start * MusicBeds.SR), len = Math.min((int) Math.round(dur * MusicBeds.SR), mix.length - s0);
        double lp = 0;
        for (int i = 0; i < len; i++) {
            lp += 0.22 * (rnd.nextDouble() * 2 - 1 - lp);
            mix[s0 + i] += (float) (lp * gain * sw(i / (double) MusicBeds.SR, dur, 0.14, 0.3));
        }
    }
    /** Tuned drum hits: D both drums, g the left (deep, falling), n the right (ringing), t the right's short tap, k a soft left. */
    static void tabla(float[] mix, MusicBeds.Mood m, int key, double tempo, double secs, Random rnd) {
        double step = 60 / tempo / 2, fb = hz(key, 0, 2), fd = hz(key, 0, 4);
        while (fb < 70) fb *= 2;
        while (fb > 110) fb /= 2;
        while (fd < 250) fd *= 2;
        while (fd > 500) fd /= 2;
        String pat = m.tabla();
        double loud = m.id().equals("epic") ? 1.5 : m.id().equals("playful") ? 1.1 : 0.8;
        for (int i = 0; i * step < secs; i++) {
            char c = pat.charAt(i % pat.length());
            if (c == '.') continue;
            double at = i * step, v = (0.85 + 0.3 * rnd.nextDouble()) * loud * (i % pat.length() == 0 ? 1.15 : 1);
            if (c == 'D' || c == 'g') left(mix, at, fb, 0.17 * v);
            if (c == 'k') left(mix, at, fb * 1.1, 0.08 * v);
            if (c == 'D' || c == 'n') right(mix, at, fd, 0.11 * v, 0.28);
            if (c == 't') right(mix, at, fd * 1.5, 0.07 * v, 0.07);
        }
    }
    private static void left(float[] mix, double at, double f, double g) {
        int s0 = (int) Math.round(at * MusicBeds.SR), len = (int) (0.5 * MusicBeds.SR);
        double ph = 0;
        for (int i = 0; i < len && s0 + i < mix.length; i++) {
            double t = i / (double) MusicBeds.SR, fr = f * (1 + 0.7 * Math.exp(-t / 0.05));
            ph += fr / MusicBeds.SR;
            mix[s0 + i] += (float) (g * Math.exp(-t / 0.16) * Math.min(1, t / 0.002) * (sin(ph) + 0.25 * sin(2 * ph)));
        }
    }
    private static void right(float[] mix, double at, double f, double g, double tau) {
        int s0 = (int) Math.round(at * MusicBeds.SR), len = (int) ((tau * 5 + 0.05) * MusicBeds.SR);
        double[] ratio = {1, 2.0, 2.97, 4.1};
        double[] lev = {1, 0.5, 0.28, 0.14};
        double[] ph = new double[4];
        for (int i = 0; i < len && s0 + i < mix.length; i++) {
            double t = i / (double) MusicBeds.SR, e = Math.exp(-t / tau), s = 0;
            for (int k = 0; k < 4; k++) { ph[k] += f * ratio[k] / MusicBeds.SR; s += lev[k] * sin(ph[k]) * Math.exp(-t * k * 6); }
            mix[s0 + i] += (float) (g * e * Math.min(1, t / 0.0015) * s * 0.55);
        }
    }
    static void piano(float[] mix, MusicBeds.Mood m, int key, double tempo, double secs, Random rnd) {
        double beat = 60 / tempo, half = beat / 2, len = beat * 4 * m.chordBars();
        int last = -1;
        for (int i = 0; i * half < secs - 0.5; i++) {
            double at = i * half;
            boolean bar = i % 8 == 0;
            if (!bar && rnd.nextDouble() > m.pianoDensity()) continue;
            int[] chord = m.chords()[(int) (at / len) % m.chords().length];
            int k = bar ? 0 : rnd.nextInt(chord.length);
            if (k == last && chord.length > 1) k = (k + 1) % chord.length;
            last = k;
            int octave = bar && m.id().equals("epic") ? 3 : 4 + (rnd.nextInt(5) == 0 ? 1 : 0);
            double f = hz(key, chord[k], octave), g = (bar ? 0.075 : 0.05) * (0.8 + 0.4 * rnd.nextDouble());
            note(mix, at, 4, f, 8, g, (h, t) -> Math.pow(h, -1.15) * Math.exp(-t / (1.9 / Math.pow(h, 0.55))) * Math.min(1, t / 0.003), null);
        }
    }
    static double midiHz(int m) { return 440 * Math.pow(2, (m - 69) / 12.0); }

    static { for (int i = 0; i <= 8192; i++) SINE[i] = (float) StrictMath.sin(2 * StrictMath.PI * i / 8192); }
}
