package pixelstudios.addons.autopilot.tools;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Auto-pilot: how a Catalog item matches words and tags (2026-12-12, Ayan: "so many times the autopilot is not even able to
 * find already existing assets and ends up recreating them; let's allow it to search based on tags as a first step").
 * search_catalog, the list of Catalog pictures the writing model gets, and the check before drawing a new picture all use it.
 * Words match whole words of the item (name, description, tags, aliases, variants' names, descriptions and tags), with
 * plurals and a few word endings taken off ("dragons" finds "dragon", "walking" finds "walk"), and words of four letters or
 * more also inside longer words ("village" finds "villager"). Tags match a whole tag the same way.
 */
public final class ApCatalogMatch {
    private ApCatalogMatch() {}

    /** Words of a query or a brief: lower case, two letters or more, endings taken off, each once. */
    public static List<String> words(String text) {
        Set<String> out = new LinkedHashSet<>();
        for (String w : String.valueOf(text).toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) if (w.length() > 1 && !STOP.contains(w)) out.add(stem(w));
        return new ArrayList<>(out);
    }

    private static final Set<String> STOP = Set.of("the", "an", "and", "or", "of", "in", "on", "at", "to", "for", "with", "a", "is", "it", "its", "by", "as", "from", "this", "that", "be", "are", "was", "his", "her", "their");

    /** A word without its plural or a common ending: "dragons" → "dragon", "boxes" → "box", "cities" → "city", "walking" → "walk". */
    public static String stem(String w) {
        w = w.toLowerCase(Locale.ROOT);
        if (w.length() > 4 && w.endsWith("ies")) return w.substring(0, w.length() - 3) + "y";
        if (w.length() > 4 && (w.endsWith("ches") || w.endsWith("shes") || w.endsWith("sses") || w.endsWith("xes"))) return w.substring(0, w.length() - 2);
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us")) return w.substring(0, w.length() - 1);
        if (w.length() > 5 && w.endsWith("ing")) return w.substring(0, w.length() - 3);
        if (w.length() > 4 && w.endsWith("ed")) return w.substring(0, w.length() - 2);
        return w;
    }

    /** An item's tags, its variants' tags included, each as written (lower case). */
    public static List<String> tags(Map<String, Object> x) {
        Set<String> out = new LinkedHashSet<>();
        for (Object t : U.list(x.get(Keys.TAGS))) if (!String.valueOf(t).isBlank()) out.add(String.valueOf(t).trim().toLowerCase(Locale.ROOT));
        for (Map<String, Object> v : U.maps(x.get(Keys.VARIANTS))) for (Object t : U.list(v.get(Keys.TAGS))) if (!String.valueOf(t).isBlank()) out.add(String.valueOf(t).trim().toLowerCase(Locale.ROOT));
        return new ArrayList<>(out);
    }

    /** True when the item has a tag that is the asked one (whole tag, plurals and case not counted). */
    public static boolean hasTag(Map<String, Object> x, String tag) {
        String want = String.join(" ", words(tag));
        if (want.isBlank()) return true;
        for (String t : tags(x)) if (String.join(" ", words(t)).equals(want)) return true;
        return false;
    }

    /** True when the item has every tag asked. */
    public static boolean hasTags(Map<String, Object> x, List<String> tags) {
        for (String t : tags) if (!hasTag(x, t)) return false;
        return true;
    }

    /**
     * How well an item matches the words: a word in its name 3, in its tags 2, anywhere else (description, aliases,
     * variants) 1; a word of 4 letters or more found only inside a longer word counts 1. 0 = no word matches.
     */
    public static int score(Map<String, Object> x, List<String> words) {
        if (words.isEmpty()) return 0;
        Set<String> name = new LinkedHashSet<>(words(U.str(x, Keys.NAME))), tag = new LinkedHashSet<>();
        for (String t : tags(x)) tag.addAll(words(t));
        StringBuilder rest = new StringBuilder(U.str(x, Keys.DESCRIPTION)).append(' ').append(U.str(x, Keys.ALIASES)).append(' ').append(U.str(x, Keys.VARIANT_NAME));
        for (Map<String, Object> v : U.maps(x.get(Keys.VARIANTS))) rest.append(' ').append(U.str(v, Keys.NAME)).append(' ').append(U.str(v, Keys.DESCRIPTION));
        Set<String> other = new LinkedHashSet<>(words(rest.toString()));
        String hay = (U.str(x, Keys.NAME) + " " + String.join(" ", tags(x)) + " " + rest).toLowerCase(Locale.ROOT);
        int n = 0;
        for (String w : words) n += name.contains(w) ? 3 : tag.contains(w) ? 2 : other.contains(w) ? 1 : w.length() >= 4 && hay.contains(w) ? 1 : 0;
        return n;
    }

    /** How many of the words match the item at all. */
    public static int hits(Map<String, Object> x, List<String> words) {
        int n = 0;
        for (String w : words) if (score(x, List.of(w)) > 0) n++;
        return n;
    }
}
