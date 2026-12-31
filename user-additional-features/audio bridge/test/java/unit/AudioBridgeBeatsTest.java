package addontests.audiobridge.unit;

import pixelstudios.addons.audiobridge.beats.BeatFinder;
import pixelstudios.addons.audiobridge.beats.OnsetStrength;
import pixelstudios.addons.audiobridge.beats.StrongBeats;
import pixelstudios.addons.audiobridge.validation.BeatsValidator;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2026-12-30, owner): the Audio bridge's beat finder on made-up songs ({@link SyntheticSongs}). At 60, 90, 120
 * and 140 beats a minute, with noise and the first beat late, at least 95% of the real beats are found within 40 ms and at
 * least 95% of the beats found are real ones; the tempo is right and the strong beat is the first of the bar. Silence,
 * plain noise and a speech-like sound give no beats. Beats from a known rhythm, and the checks on beats sent by hand.
 */
public final class AudioBridgeBeatsTest {
    private AudioBridgeBeatsTest() {}

    static final double WITHIN = 0.040, SECONDS = 40;

    public static void run() {
        found();
        none();
        fromRhythm();
        strongBeats();
        validator();
    }

    static void found() {
        for (double bpm : new double[] {60, 90, 120, 140}) for (double noise : new double[] {0.05, 0.2}) {
            double offset = 0.37 + bpm / 1000;
            OnsetStrength o = SyntheticSongs.listen(SyntheticSongs.song(bpm, SECONDS, offset, noise, (long) bpm));
            BeatFinder.Beats b = BeatFinder.find(o.flux(), o.low(), o.loudness(), 4);
            check(b != null, "beats at", bpm);
            double[] truth = SyntheticSongs.beats(bpm, SECONDS, offset);
            double recall = share(truth, b.beats()), precision = share(b.beats(), truth);
            check(recall >= 0.95, bpm, "bpm: real beats found", recall);
            check(precision >= 0.95, bpm, "bpm: beats found that are real", precision);
            check(Math.abs(b.tempo() - bpm) < 1, bpm, "bpm: tempo", b.tempo());
            check(b.strong().length > 0 && Math.abs(b.strong()[0] - offset) <= WITHIN, bpm, "bpm: the first strong beat", b.strong().length > 0 ? b.strong()[0] : -1);
            eq(b.bar(), 4);
            check(b.clear(), bpm, "bpm: a clear beat");
        }
    }

    static void none() {
        OnsetStrength quiet = SyntheticSongs.listen(SyntheticSongs.silence(20));
        check(BeatFinder.find(quiet.flux(), quiet.low(), quiet.loudness(), 4) == null, "silence has no beat");
        for (long seed = 1; seed <= 3; seed++) {
            OnsetStrength hiss = SyntheticSongs.listen(SyntheticSongs.noise(30, 0.3, seed));
            check(BeatFinder.find(hiss.flux(), hiss.low(), hiss.loudness(), 4) == null, "noise has no beat", seed);
            OnsetStrength talk = SyntheticSongs.listen(SyntheticSongs.speechLike(40, seed));
            check(BeatFinder.find(talk.flux(), talk.low(), talk.loudness(), 4) == null, "speech-like bursts have no beat", seed);
        }
    }

    static void fromRhythm() {
        BeatFinder.Beats b = BeatFinder.fromRhythm(120, 1.25, 4, 10);
        eq(b.beats()[0], 0.25);
        eq(b.beats().length, 20);   // 0.25, 0.75 … 9.75
        eq(b.strong()[0], 1.25);    // the rhythm's first beat starts the bar
        eq(b.strong()[1], 3.25);
        check(b.clear());
        BeatFinder.Beats waltz = BeatFinder.fromRhythm(90, 0, 3, 8);
        eq(waltz.bar(), 3);
        eq(waltz.strong()[1], 2.0);
    }

    static void strongBeats() {
        eq(StrongBeats.phase(new double[] {1, 5, 1, 1, 1, 6, 1, 1}, 4), 1);
        eq(StrongBeats.indexes(10, 4, 1).length, 3);   // 1, 5, 9
        check(StrongBeats.allowed(7) && !StrongBeats.allowed(5));
    }

    static void validator() {
        Map<String, Object> good = BeatsValidator.clean(Util.obj("beats", List.of(0.5, 1.0, 1.5, 2.0), "strong", List.of(0.5), "bar", 4L), 3);
        check(good != null);
        eq(good.get("tempo"), 120.0);
        check(BeatsValidator.clean(Util.obj("beats", List.of(1.0, 0.5)), 3) == null, "out of order");
        check(BeatsValidator.clean(Util.obj("beats", List.of(0.5, 0.55)), 3) == null, "too close");
        check(BeatsValidator.clean(Util.obj("beats", List.of(0.5, 4.0)), 3) == null, "past the end");
        check(BeatsValidator.clean(Util.obj("beats", List.of(0.5), "strong", List.of(0.7)), 3) == null, "a strong beat that isn't a beat");
        check(BeatsValidator.clean(Util.obj("beats", List.of(0.5), "bar", 5L), 3) == null, "bar 5");
        check(BeatsValidator.clean(Util.obj("beats", List.of(0.5), "more", 1L), 3) == null, "a key it doesn't know");
    }

    /** The share of {@code these} with one of {@code those} within 40 ms. */
    static double share(double[] these, double[] those) {
        int hit = 0;
        for (double t : these) for (double u : those) if (Math.abs(t - u) <= WITHIN) { hit++; break; }
        return these.length == 0 ? 0 : (double) hit / these.length;
    }
}
