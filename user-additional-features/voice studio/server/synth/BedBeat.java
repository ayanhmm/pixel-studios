package pixelstudios.addons.voicestudio.synth;

import pixelstudios.addons.voicestudio.api.BeatPatterns;
import pixelstudios.addons.voicestudio.api.Mood;
import pixelstudios.addons.voicestudio.api.Tune;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.util.Keys;
import java.util.Map;
import java.util.Random;

/**
 * (2026-12-30, owner) The beat played into a bed: the rows' steps (16 a bar, the odd ones late by the swing), each row its own
 * random stream from the seed, the 808 on the chord's root (the mood's chords, or the tune's chord symbols). Added after the
 * reverb, so the drums stay dry and close.
 */
final class BedBeat {
    private BedBeat() {}

    static final double[] STRENGTH = {0, 0.45, 0.72, 1.0};

    static void play(float[] mix, Map<?, ?> beat, Map<?, ?> volumes, Mood m, Tune tune, int key, double tempo, double secs, long seed) {
        int bars = ((Number) beat.get(VoiceStudioKeys.BARS)).intValue();
        double swing = ((Number) beat.get(Keys.SWING)).doubleValue(), step = 60 / tempo / 4;
        Map<?, ?> rows = (Map<?, ?>) beat.get(VoiceStudioKeys.ROWS);
        int n = BeatPatterns.STEPS * bars;
        String hats = String.valueOf(rows.get(BeatPatterns.HAT));
        for (int r = 0; r < BeatPatterns.ROWS.size(); r++) {
            String row = BeatPatterns.ROWS.get(r), p = String.valueOf(rows.get(row));
            double vol = volumes != null && volumes.get(row) instanceof Number v ? v.doubleValue() / 100 : 1;
            if (vol == 0 || p.chars().allMatch(c -> c == '.')) continue;
            Random rnd = new Random(seed * 31 + 5 + r);
            for (int i = 0; ; i++) {
                double at = when(i, step, swing);
                if (at >= secs) break;
                char c = p.charAt(i % n);
                if (c == '.') continue;
                double g = vol * (c == 'r' || c == 't' ? 0.55 : STRENGTH[c - '0']);
                switch (row) {
                    case BeatPatterns.KICK -> BedDrums.kick(mix, at, g);
                    case BeatPatterns.SNARE -> BedDrums.snare(mix, at, g, rnd);
                    case BeatPatterns.CLAP -> BedDrums.clap(mix, at, g, rnd);
                    case BeatPatterns.HAT -> { int k = c == 'r' ? 2 : c == 't' ? 3 : 1; for (int j = 0; j < k; j++) BedDrums.hat(mix, at + j * step / k, g, 0.06, rnd); }
                    case BeatPatterns.OPEN_HAT -> BedDrums.hat(mix, at, g, Math.min(0.35, Math.min(until(hats, i - 1, n, step, swing, secs), until(p, i, n, step, swing, secs)) - at), rnd);
                    case BeatPatterns.BASS_808 -> BedDrums.bass808(mix, at, g, low(root(m, tune, key, tempo, at)), Math.min(1.4, until(p, i, n, step, swing, secs) - at));
                    case BeatPatterns.DHOL -> BedDrums.dhol(mix, at, g, c == '3', rnd);
                    default -> BedDrums.shaker(mix, at, g, rnd);
                }
            }
        }
    }
    /** When step i starts: the odd steps late by the swing (50 puts them a third of a step late, a triplet feel). */
    static double when(int i, double step, double swing) { return i * step + (i % 2 == 1 ? swing / 50 * step / 3 : 0); }
    /** When the next hit on a row after step i comes (or the end). */
    private static double until(String p, int i, int n, double step, double swing, double secs) {
        for (int j = i + 1; j <= i + n; j++) if (p.charAt(j % n) != '.') return Math.min(secs, when(j, step, swing));
        return secs;
    }
    /** The root's pitch class at a time: the tune's chord symbol there, else its key note; or the mood's chord there. */
    static int root(Mood m, Tune tune, int key, double tempo, double at) {
        if (tune != null) {
            if (tune.chords().isEmpty()) return tune.tonic();
            double w = 240 / tempo, len = Math.max(0.5, tune.length() * w), pos = at % len;
            Tune.Chord c = tune.chords().get(tune.chords().size() - 1);
            for (Tune.Chord x : tune.chords()) if (x.start() * w <= pos + 1e-9) c = x;
            return c.bass() >= 0 ? c.bass() : c.root();
        }
        double len = 4 * 60 / tempo * m.chordBars();
        return (key + m.chords()[(int) (at / len) % m.chords().length][0]) % 12;
    }
    /** A pitch class as an 808 note: between 40 and 80 Hz. */
    static double low(int pc) {
        double f = BedInstruments.hz(pc, 0, 1);
        while (f < 40) f *= 2;
        while (f >= 80) f /= 2;
        return f;
    }
}
