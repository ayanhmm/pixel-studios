package pixelstudios.voices;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;

import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: a line's words over the part of the voice that speaks, and a video's voices keeping their ids (2026-12-24). */
public final class WordTimingTest {
    private WordTimingTest() {}

    public static void run() {
        littleHeard();
        enoughHeard();
        voicesKeepIds();
    }

    private static Object word(String w, double start, double end) { return Util.obj(Keys.WORD, w, Keys.START, start, Keys.END, end); }
    private static List<Object> align(List<Object> heard, List<double[]> speech) {
        return VoiceTiming.align(List.of(new VoiceLines.Piece("one two three four", 1, 0, 100, 0, 0)), List.<double[]>of(new double[] {0, 4.2}), heard, speech);
    }
    private static double end(List<Object> words) { return Util.num(Util.map(words.get(words.size() - 1)), Keys.END); }

    /** Whisper heard only the first second of a 4 s line: its words go over all of it that speaks. */
    static void littleHeard() {
        List<double[]> speech = List.<double[]>of(new double[] {0.2, 1.5}, new double[] {1.9, 4.0});
        List<Object> two = align(List.of(word("x", 0.2, 0.7), word("y", 0.7, 1.2)), speech);
        check(two.size() == 4 && Math.abs(end(two) - 4.0) < 0.01 && Util.num(Util.map(two.get(0)), Keys.START) == 0.2, two);
        List<Object> four = align(List.of(word("a", 0.2, 0.4), word("b", 0.4, 0.6), word("c", 0.6, 0.9), word("d", 0.9, 1.2)), speech);   // as many words, still squeezed
        check(Math.abs(end(four) - 4.0) < 0.01, four);
    }

    /** Heard well, or no sound measured: as before. */
    static void enoughHeard() {
        List<Object> heard = List.of(word("a", 0.3, 0.9), word("b", 1, 1.8), word("c", 2, 2.9), word("d", 3, 3.8));
        List<Object> got = align(heard, List.<double[]>of(new double[] {0.2, 4.0}));
        eq(Util.num(Util.map(got.get(3)), Keys.START), 3.0);
        eq(end(align(List.of(word("x", 0.2, 1.2)), List.of())), 1.2);
    }

    /** A document imported again: the same voice keeps its id, a changed one gets a new one. */
    static void voicesKeepIds() {
        Map<String, Object> had = Util.obj(Keys.ID, "pv-1", Keys.NAME, "Narrator", Keys.VOICE, "en_sameer", Keys.SPEED, 1L);
        eq(id(ProjectVoices.cleanVoices(List.of(Util.obj(Keys.NAME, "Narrator ", Keys.VOICE, "en_sameer", Keys.SPEED, 1.0)), List.of(had))), "pv-1");
        check(!id(ProjectVoices.cleanVoices(List.of(Util.obj(Keys.NAME, "Narrator", Keys.VOICE, "en_sameer", Keys.SPEED, 1.2)), List.of(had))).equals("pv-1"), "a faster voice is another voice");
        check(!id(ProjectVoices.cleanVoices(List.of(Util.obj(Keys.NAME, "Narrator")), null)).isEmpty(), "a new voice has an id");
    }
    private static String id(List<Object> voices) { return Util.str(Util.map(voices.get(0)), Keys.ID); }
}
