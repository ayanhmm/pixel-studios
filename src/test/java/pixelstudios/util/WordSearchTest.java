package pixelstudios.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests: {@link WordSearch} (review 2026-12-23). The Catalog's search and the studio's search both read a search,
 * score it and order it through this, so the two can no longer drift into answering differently. What a search may say,
 * and how it is scored, is pinned here.
 */
public final class WordSearchTest {
    private WordSearchTest() {}

    private static Map<String, Object> hit(String name, double score) {
        return Util.obj(Keys.NAME, name, Keys.SCORE, score);
    }

    public static void run() {
        // ---- reading a search
        eq(WordSearch.of("red boat").want(), List.of("red", "boat"), "plain words are all wanted");
        check(WordSearch.of("red boat").not().isEmpty(), "and nothing is ruled out");
        eq(WordSearch.of("boat not red").not(), List.of("red"), "not rules the next word out");
        eq(WordSearch.of("boat no red").not(), List.of("red"), "so does no");
        eq(WordSearch.of("boat without red").not(), List.of("red"), "so does without");
        eq(WordSearch.of("boat -red").not(), List.of("red"), "so does a minus");
        eq(WordSearch.of("boat !red").not(), List.of("red"), "so does an exclamation mark");
        eq(WordSearch.of("boat -red !blue").not(), List.of("red", "blue"), "more than one");
        eq(WordSearch.of("BOAT Red").want(), List.of("boat", "red"), "case doesn't matter");
        eq(WordSearch.of("  boat   red  ").want(), List.of("boat", "red"), "extra spaces don't either");
        check(WordSearch.of("").want().isEmpty() && WordSearch.of("").not().isEmpty(), "an empty search asks for nothing");
        // a lone "-" or "not" at the end is a word, not a rule: there is nothing after it to rule out
        eq(WordSearch.of("boat not").want(), List.of("boat", "not"), "not with nothing after it is just a word");
        eq(WordSearch.of("boat -").want(), List.of("boat", "-"), "a lone minus is just a word");

        // ---- matching
        WordSearch w = WordSearch.of("red boat");
        check(w.matches("a red boat on the water"), "both words there: a match");
        check(!w.matches("a red car"), "one word missing: no match");
        WordSearch nw = WordSearch.of("boat not red");
        check(nw.matches("a blue boat"), "the wanted word, and not the ruled-out one");
        check(!nw.matches("a red boat"), "the ruled-out word stops it");
        check(WordSearch.of("").matches("anything at all"), "an empty search matches everything");

        // ---- scoring: a word in the name counts double
        WordSearch s = WordSearch.of("red boat");
        eq(s.score("red boat"), 1.0, "both words in the name: the best score");
        eq(s.score("something else"), 0.5, "neither in the name: half");
        eq(s.score("red thing"), 0.75, "one of the two in the name: between");
        eq(WordSearch.of("").score("whatever"), 1.0, "an empty search scores everything the same");

        // ---- order: best first, then by name, and no more than asked for
        List<Map<String, Object>> out = new ArrayList<>(List.of(hit("zebra", 0.5), hit("apple", 1.0), hit("banana", 1.0)));
        List<Map<String, Object>> best = WordSearch.bestFirst(out, 10);
        eq(best.stream().map(r -> Util.str(r, Keys.NAME)).toList(), List.of("apple", "banana", "zebra"), "best first, then by name");
        eq(WordSearch.bestFirst(new ArrayList<>(List.of(hit("a", 1), hit("b", 1), hit("c", 1))), 2).size(), 2, "no more than asked for");
    }
}
