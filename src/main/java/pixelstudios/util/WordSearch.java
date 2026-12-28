package pixelstudios.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Searching by words, in one place (review 2026-12-23). The Catalog's search and the studio's search had the same
 * reading of a search, the same scoring and the same ordering written out twice, which is how two searches of one
 * studio drift apart and start answering differently. They both use this now.
 *
 * <p>What a search may say: plain words, all of which must appear; {@code not}, {@code no} or {@code without} followed
 * by a word, which must not; and {@code -word} or {@code !word}, the same. A word in the item's name counts double.
 */
public record WordSearch(List<String> want, List<String> not) {
    /** The spaces between words, as the page's {@code \\s} reads them. */
    private static final String SPACES = "[\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+";

    /** Reads a search as the owner typed it. */
    public static WordSearch of(String q) {
        List<String> want = new ArrayList<>(), not = new ArrayList<>();
        // (2026-12-28) split where the page's search splits (JavaScript's \s: also no-break and wide spaces), empty parts left out
        List<String> ws = new ArrayList<>();
        for (String w : String.valueOf(q).toLowerCase(Locale.ROOT).split(SPACES)) if (!w.isEmpty()) ws.add(w);
        for (int k = 0; k < ws.size(); k++) {
            String w = ws.get(k);
            if (List.of("not", "no", "without").contains(w) && k + 1 < ws.size()) { not.add(ws.get(++k)); continue; }
            if ((w.startsWith("-") || w.startsWith("!")) && w.length() > 1) { not.add(w.substring(1)); continue; }
            want.add(w);
        }
        return new WordSearch(List.copyOf(want), List.copyOf(not));
    }

    /** Whether everything the search asks for is in this text, and nothing it rules out. Give it lower case. */
    public boolean matches(String lowerText) {
        String t = String.valueOf(lowerText);
        return want.stream().allMatch(t::contains) && not.stream().noneMatch(t::contains);
    }

    /** 0 to 1: a word in the item's name counts double. An empty search scores everything the same. Give it lower case. */
    public double score(String lowerName) {
        if (want.isEmpty()) return 1;
        String n = String.valueOf(lowerName);
        return want.stream().mapToDouble(w -> n.contains(w) ? 1 : 0.5).sum() / want.size();
    }

    /** Best first, then by name, and no more than `most` of them. */
    public static List<Map<String, Object>> bestFirst(List<Map<String, Object>> out, int most) {
        out.sort(Comparator.comparingDouble((Map<String, Object> r) -> -Util.num(r, Keys.SCORE))
                .thenComparing(r -> Util.str(r, Keys.NAME).toLowerCase(Locale.ROOT)));
        return out.size() > most ? new ArrayList<>(out.subList(0, most)) : out;
    }
}
