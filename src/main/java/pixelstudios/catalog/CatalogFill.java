package pixelstudios.catalog;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/**
 * What a card can take from an item of the Catalog (Add from catalog, 2026-12-15): its name, its description (as the
 * card's notes) and, for a picture, which kind of card it is. Blanks the Catalog doesn't know stay blank. Cards keep
 * no tags of their own, so a picture's tags are only read to tell the kind.
 */
public final class CatalogFill {
    private CatalogFill() {}

    public static final int NAME_MAX = 60, NOTES_MAX = 1000;
    private static final List<String> CHARACTER = List.of("character", "person", "kid", "elder", "animal");
    private static final List<String> PLACE = List.of("place", "background", "building", "city", "village", "nature", "sky", "sea", "indoor", "outdoor");

    /** The item's name as a card's name (at most 60 characters); "" when it has none. */
    public static String name(Map<String, Object> item) {
        return cut(Util.str(item, Keys.NAME).strip(), NAME_MAX);
    }

    /** The item's description as a card's notes (at most 1000 characters); "" when it has none. */
    public static String notes(Map<String, Object> item) {
        return cut(Util.str(item, Keys.DESCRIPTION).strip(), NOTES_MAX);
    }

    /** Whether a picture's tags say what kind of card it is (character, place or thing, or a word for one). */
    public static boolean knowsKind(Map<String, Object> image) {
        return !tagKind(image).isEmpty() || !Util.list(image.get(Keys.RIG)).isEmpty();
    }

    /** (2026-12-19) Whether its tags alone say character, place or thing (a word for one counts), whatever its rig. */
    public static boolean knowsKindFromTags(Map<String, Object> image) {
        return !tagKind(image).isEmpty();
    }

    /** character, place or thing, from a picture's tags (the three words first, then words that mean one of them); a rigged
     *  picture is a character; with nothing to go by, a thing. */
    public static String kind(Map<String, Object> image) {
        String k = tagKind(image);
        if (!k.isEmpty()) return k;
        return Util.list(image.get(Keys.RIG)).isEmpty() ? "thing" : "character";
    }

    private static String tagKind(Map<String, Object> image) {
        List<String> tags = Util.list(image.get(Keys.TAGS)).stream().map(o -> String.valueOf(o).toLowerCase()).toList();
        for (String k : Story.KINDS) if (tags.contains(k)) return k;
        if (tags.stream().anyMatch(CHARACTER::contains)) return "character";
        if (tags.stream().anyMatch(PLACE::contains)) return "place";
        return "";
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max).stripTrailing();
    }
}
