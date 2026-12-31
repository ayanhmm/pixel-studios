package addontests.audiobridge.unit;

import pixelstudios.addons.audiobridge.cuts.BeatCuts;
import pixelstudios.addons.audiobridge.cuts.SceneTimes;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2026-12-30, owner): cutting a video to a song's beats ({@link BeatCuts}). 20 scenes at 140 beats a minute
 * land within one frame of a beat, cut by snapping or by Suggest cuts, however many scenes come before (the error never
 * adds up), with scenes left alone, and with a template's transitions (the studio joins scenes end to end, so a transition
 * takes no time from the next scene and the cuts are the same). Scenes trimmed in their clip edit keep their length; the
 * moments written on each scene; the beats in a part of the song; off-beat cuts are found.
 */
public final class AudioBridgeCutsTest {
    private AudioBridgeCutsTest() {}

    static final double FRAME = 1.0 / 30;

    public static void run() {
        twentyScenes();
        suggested();
        transitions();
        trimmed();
        marksAndParts();
        voicesFit();
    }

    /** Beats at 140 a minute from 0.11 s. */
    static double[] beats140(double seconds) {
        double gap = 60.0 / 140;
        List<Double> b = new ArrayList<>();
        for (double t = 0.11; t < seconds; t += gap) b.add(t);
        return b.stream().mapToDouble(Double::doubleValue).toArray();
    }

    static double[] secs(long[] frames) { double[] s = new double[frames.length]; for (int i = 0; i < s.length; i++) s[i] = BeatCuts.seconds(frames[i]); return s; }

    /** Every cut (the start of each scene after the first) is within a frame of a beat. */
    static void onBeats(double[] lengths, double[] beats, boolean[] keep, String what) {
        double[] st = BeatCuts.starts(lengths);
        for (int i = 1; i < st.length; i++) {
            if (keep != null && keep[i - 1]) continue;
            double best = Double.MAX_VALUE;
            for (double b : beats) best = Math.min(best, Math.abs(b - st[i]));
            check(best <= FRAME + 1e-9, what, "cut", i, "at", st[i], "is", best, "from a beat");
        }
        check(BeatCuts.offBeat(lengths, beats).isEmpty() || keep != null, what, "off beat", BeatCuts.offBeat(lengths, beats));
    }

    static void twentyScenes() {
        double[] beats = beats140(120);
        Random r = new Random(140);
        double[] own = new double[20];
        for (int i = 0; i < 20; i++) own[i] = 1.5 + r.nextInt(30) / 10.0;
        double[] cut = secs(BeatCuts.snap(own, new boolean[20], beats));
        onBeats(cut, beats, null, "snapped");
        for (int i = 0; i < 20; i++) check(Math.abs(cut[i] - own[i]) <= 60.0 / 140 / 2 + FRAME, "each scene moves at most half a beat", i, own[i], cut[i]);
        for (double l : cut) { check(l >= 0.5, "at least half a second", l); eq(Math.abs(l * 30 - Math.rint(l * 30)) < 0.01, true); }
        // with scenes left alone: they keep their length, and the ones after still land on beats
        boolean[] keep = new boolean[20];
        keep[3] = keep[11] = true;
        double[] kept = secs(BeatCuts.snap(own, keep, beats));
        eq(kept[3], BeatCuts.seconds(BeatCuts.frames(own[3])));
        eq(kept[11], BeatCuts.seconds(BeatCuts.frames(own[11])));
        double[] st = BeatCuts.starts(kept);
        for (int i = 1; i < 20; i++) if (!keep[i - 1]) { double best = 9; for (double b : beats) best = Math.min(best, Math.abs(b - st[i])); check(best <= FRAME + 1e-9, "after a kept scene", i, best); }
    }

    static void suggested() {
        double[] beats = beats140(200);
        double[] own = new double[20];
        java.util.Arrays.fill(own, 3);
        for (int every : new int[] {1, 2, 4, 8}) {
            double[] s = secs(BeatCuts.suggest(own, new boolean[20], beats, every, 1.5));
            onBeats(s, beats, null, "every " + every);
            for (int i = 0; i + 1 < 20; i++) check(s[i] >= 1.5 - FRAME, "at least the shortest", every, i, s[i]);
            double steps = s[1] / (every * 60.0 / 140);
            check(Math.abs(steps - Math.rint(steps)) < 0.1, "a whole number of steps", every, s[1]);
        }
        boolean[] keep = new boolean[20];
        keep[0] = true;
        double[] s = secs(BeatCuts.suggest(own, keep, beats, 2, 1.5));
        eq(s[0], 3.0);
    }

    /** A template's transition happens inside its own scene: the same lengths give the same cuts. */
    static void transitions() {
        double[] beats = beats140(120);
        List<Object> plain = new ArrayList<>(), withTransitions = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            plain.add(Util.obj("id", "c" + i, "name", "Scene " + i, "length", 2.0 + (i % 3) * 0.7));
            withTransitions.add(Util.obj("id", "c" + i, "name", "Scene " + i, "length", 2.0 + (i % 3) * 0.7, "template_blocks", Util.obj("transition", "fade")));
        }
        double[] a = SceneTimes.lengths(SceneTimes.of(Util.obj("clips", plain))), b = SceneTimes.lengths(SceneTimes.of(Util.obj("clips", withTransitions)));
        eq(java.util.Arrays.toString(a), java.util.Arrays.toString(b));
        double[] ca = secs(BeatCuts.snap(a, new boolean[20], beats)), cb = secs(BeatCuts.snap(b, new boolean[20], beats));
        eq(java.util.Arrays.toString(ca), java.util.Arrays.toString(cb));
        onBeats(cb, beats, null, "with transitions");
    }

    /** A scene trimmed in its clip edit is fixed; one left out at Compile isn't counted; lengths from the voice and words. */
    static void trimmed() {
        List<Object> clips = List.of(
                Util.obj("id", "a", "status", "ready", "duration", 6.0, "edit", Util.obj("start", 1.0, "end", 4.0)),
                Util.obj("id", "b", "edit", Util.obj("skip", true), "length", 3.0),
                Util.obj("id", "c", "voice", Util.obj("duration", 2.2)),
                Util.obj("id", "d", "narration", "one two three four five"),
                Util.obj("id", "e"));
        List<SceneTimes.Scene> s = SceneTimes.of(Util.obj("clips", new ArrayList<>(clips)));
        eq(s.size(), 4);
        check(s.get(0).fixed(), "trimmed in its clip edit", s.get(0));
        eq(s.get(1).length(), 3.0);   // 2.2 + 0.15 + 0.65
        eq(s.get(1).voice(), 2.2);
        eq(s.get(2).length(), 3.2);   // five words: 5/2.5 + 1.2
        eq(s.get(3).length(), 5.0);
    }

    static void marksAndParts() {
        double[] song = {0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5};
        double[] part = BeatCuts.inPart(song, 1.0, 3.0);
        eq(java.util.Arrays.toString(part), "[0.0, 0.5, 1.0, 1.5, 2.0]");
        // a beat within half a frame of a cut belongs to the scene that starts there
        eq(java.util.Arrays.toString(BeatCuts.inside(1.0, 1.0, new double[] {0.999, 1.5, 1.999})), "[0.0, 0.5]");
        eq(java.util.Arrays.toString(BeatCuts.inside(2.0, 1.0, new double[] {0.999, 1.5, 1.999})), "[0.0]");
        eq(BeatCuts.offBeat(new double[] {1.0, 1.2, 1.0}, new double[] {0, 1, 2, 3}), List.of(1));
        check(Map.of().isEmpty());
    }

    /** (2026-12-31) No scene ends before its voice does: it goes to the next beat after it, by snapping and by Suggest cuts. */
    static void voicesFit() {
        double[] beats = new double[60];
        for (int i = 0; i < beats.length; i++) beats[i] = i;
        double[] own = {2.4, 4.4, 1.2, 3.0}, voice = {2.35, 4.2, 0, 3.05};
        double[] cut = secs(BeatCuts.snap(own, new boolean[4], beats, voice));
        eq(cut[0], 3.0);   // 2 is nearest, but the voice needs 2.35
        eq(cut[1], 5.0);
        eq(cut[2], 1.0);   // no voice: the nearest
        eq(cut[3], 4.0);
        double[] fast = secs(BeatCuts.suggest(own, new boolean[4], beats, 1, 0.5, voice));
        for (int i = 0; i < 4; i++) check(fast[i] >= voice[i], "its voice fits", i, fast[i]);
        eq(fast[2], 1.0);
        eq(secs(BeatCuts.snap(own, new boolean[]{true, false, false, false}, beats, voice))[0], 2.4);   // left alone
    }
}
