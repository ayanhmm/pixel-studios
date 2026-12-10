package pixelstudios.addons.voicestudio;

import java.util.Random;
import java.util.List;

/** A tune written in ABC notation, played into a bed: its melody and chords, looped. */
public final class BedTunes {
    private BedTunes() {}

    /** Calls f with the start time (s) of each play of the tune, repeating it to fill secs. */
    private static void eachLoop(AbcNotation.Tune tune, double tempo, double secs, java.util.function.DoubleConsumer f) {
        double len = Math.max(0.5, tune.length() * 240 / tempo);
        for (double off = 0; off < secs; off += len) f.accept(off);
    }
    static void abcMelody(float[] mix, AbcNotation.Tune tune, boolean piano, double tempo, double secs, Random rnd) {
        double w = 240 / tempo;
        eachLoop(tune, tempo, secs, (off) -> {
            for (List<AbcNotation.Note> v : tune.voices())
                for (AbcNotation.Note n : v) {
                    double at = off + n.start() * w, dur = n.dur() * w;
                    if (at >= secs) continue;
                    double g = 1 / Math.sqrt(n.midi().length);
                    for (int midi : n.midi()) {
                        double f = BedInstruments.midiHz(midi);
                        if (f < 30 || f > 4500) continue;
                        if (piano) {
                            double nd = Math.max(dur, 0.15), total = nd + 0.7;
                            BedInstruments.note(mix, at, total, f, 8, 0.06 * g, (h, t) -> Math.pow(h, -1.15) * Math.exp(-t / (1.9 / Math.pow(h, 0.55))) * Math.min(1, t / 0.003) * (t > nd ? Math.exp(-(t - nd) / 0.15) : 1), null);
                        } else {
                            double d = Math.max(dur * 0.98, 0.12), vibStart = 0.3 + rnd.nextDouble() * 0.2, vrate = 5 + rnd.nextDouble() * 0.6;
                            BedInstruments.note(mix, at, d, f, 3, 0.07 * g, (h, t) -> (h == 1 ? 1 : h == 2 ? 0.22 : 0.06) * BedInstruments.sw(t, d, 0.06, 0.12), (h, t) -> 1 + 0.004 * Math.min(1, Math.max(0, (t - vibStart) / 0.5)) * BedInstruments.sin(vrate * t));
                            BedInstruments.breath(mix, at, Math.min(d, secs - at), 0.012 * g, rnd);
                        }
                    }
                }
        });
    }
    /** The pad and the bass follow the tune's chord symbols; with none, they hold its key note and the fifth over it. */
    static void abcChords(float[] mix, AbcNotation.Tune tune, boolean pad, boolean bass, double tempo, double secs) {
        double w = 240 / tempo, total = tune.length() * w;
        List<AbcNotation.Chord> cs = tune.chords();
        eachLoop(tune, tempo, secs, (off) -> {
            if (cs.isEmpty()) { chordSpan(mix, tune.tonic(), new int[]{0, 7}, -1, off, total, pad, bass, secs); return; }
            for (int i = 0; i < cs.size(); i++) {
                AbcNotation.Chord c = cs.get(i);
                double at = off + c.start() * w, end = i + 1 < cs.size() ? off + cs.get(i + 1).start() * w : off + total;
                if (at >= secs) break;
                if (end > at) chordSpan(mix, c.root(), c.tones(), c.bass(), at, end - at, pad, bass, secs);
            }
        });
    }
    private static void chordSpan(float[] mix, int root, int[] tones, int bassPc, double at, double dur, boolean pad, boolean bass, double secs) {
        if (pad) {
            double[] hv = {1, 0.42, 0.18, 0.07};
            double d = dur + 1.2;
            for (int k = 0; k < tones.length; k++) {
                double f = BedInstruments.hz(root, tones[k], k == 0 ? 3 : 4);
                for (int x = 0; x < 2; x++) {
                    final int xx = x;
                    double detune = x == 0 ? 1.0035 : 0.9965, lfo = 0.09 + 0.03 * k;
                    BedInstruments.note(mix, at, d, f * detune, 4, 0.035, (h, t) -> hv[h - 1] * BedInstruments.sw(t, d, 0.7, 1.0) * (0.9 + 0.1 * BedInstruments.sin(lfo * t + 0.2 * xx)), null);
                }
            }
        }
        if (bass) {
            double d = Math.min(dur * 0.95, 3);
            BedInstruments.note(mix, at, d, BedInstruments.hz(bassPc >= 0 ? bassPc : root, 0, 2), 3, 0.09, (h, t) -> (h == 1 ? 1 : h == 2 ? 0.35 : 0.1) * BedInstruments.sw(t, d, 0.015, 0.25) * Math.exp(-t / 1.4), null);
        }
    }
}
