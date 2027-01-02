package pixelstudios.catalog;

import pixelstudios.config.Lists;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2027-01-02, the owner: "the card folders (UI_GROUPS, ST_LOOK, GD_GROUPS and their Java copies) become one shared list") The
 * built-in folders of the card libraries under Concepts, each library's in order: {@code configs/lists/card-folders.json}, read by
 * the page (instructions/card-library.js, with each folder's picture and colour) and here. A card saves its folder by name, so a
 * name never changes. A folder without a name, or named twice, is left out and said once in the log.
 */
public final class CardFolders {
    private CardFolders() {}

    public static final String LIST = "card-folders";
    /** The libraries that have built-in folders (their keys in the list). */
    public static final List<String> LIBRARIES = List.of("instructions", "guides", "styles");
    private static final Set<String> SAID = new HashSet<>();

    /** One library's built-in folders, in order (empty when the list hasn't got it). */
    public static List<String> names(String library) {
        Set<String> out = new LinkedHashSet<>();
        for (Map<String, Object> f : Util.maps(Lists.get(LIST).get(library))) {
            String n = Util.str(f, Keys.NAME).strip();
            if (n.isEmpty() || n.length() > 40 || !out.add(n)) say(library + ": a folder \"" + n + "\" is left out (no name, over 40 characters, or there twice)");
        }
        return new ArrayList<>(out);
    }

    private static synchronized void say(String problem) { if (SAID.add(problem)) Log.warn("Card folders (configs/lists/card-folders.json): " + problem); }
}
