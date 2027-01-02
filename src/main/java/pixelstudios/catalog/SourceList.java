package pixelstudios.catalog;

import pixelstudios.config.Lists;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2027-01-02, the owner: "each library's own config holds its id, name, other names it was saved under, the tag its items get…
 * the studio reads library names and tags from there, on the page and on the server") Where a Catalog item came from:
 * {@code configs/lists/sources.json}, with each online library's entry added from its own folder
 * ({@code resources/configs/lists/sources.json}), so a new library needs no change here. The page reads the same list
 * (core/lists.js). An item saves its source by id, so an id never changes; when a library's folder is taken away, its items keep
 * their saved source, name, credit and licence, and only show the source as saved.
 */
public final class SourceList {
    private SourceList() {}

    public static final String LIST = "sources";
    public static final String TAG = "tag", ALSO = "also", LIBRARY_TAG_IN = "library_tag_in", OLDER_SAVES_TAGGED = "older_saves_tagged";
    private static final Set<String> SAID = new HashSet<>();

    /** The entries that have an id and a tag, in order (one named twice: the first). */
    static List<Map<String, Object>> entries() { return entries(Lists.get(LIST)); }

    /** The same for a list given (the tests join a made-up library's to the studio's). */
    static List<Map<String, Object>> entries(Map<String, Object> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Map<String, Object> s : Util.maps(list.get(LIST))) {
            String id = Util.str(s, Keys.ID), tag = Util.str(s, TAG);
            if (id.isBlank() || tag.isBlank() || !ids.add(id)) { say("an entry \"" + id + "\" is left out (no id, no tag, or there twice)"); continue; }
            out.add(s);
        }
        return out;
    }

    private static volatile Object generalOf;
    private static volatile Map<String, String> general = Map.of();

    /** Every saved source and other name → its source tag, as written (lower case). Made once for the list that is read (the
     *  config files are read once, at start), as a filter asks it for each item. */
    public static Map<String, String> general() {
        Map<String, Object> now = Lists.get(LIST);
        if (now != generalOf) { general = Map.copyOf(general(now)); generalOf = now; }
        return general;
    }

    /** The same for a list given. */
    public static Map<String, String> general(Map<String, Object> list) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map<String, Object> s : entries(list)) {
            String tag = Util.str(s, TAG);
            out.putIfAbsent(Util.str(s, Keys.ID), tag);
            for (Object a : Util.list(s.get(ALSO))) out.putIfAbsent(String.valueOf(a), tag);
        }
        return out;
    }

    /** The source tags the online libraries give (in any Catalog part): they find nothing, so they don't count as describing tags. */
    public static Set<String> libraryTags() { return libraryTags(Lists.get(LIST)); }

    /** The same for a list given. */
    public static Set<String> libraryTags(Map<String, Object> list) {
        Set<String> out = new LinkedHashSet<>();
        for (Map<String, Object> s : entries(list)) if (!Util.list(s.get(LIBRARY_TAG_IN)).isEmpty()) out.add(Util.str(s, TAG));
        return out;
    }

    /** Saved source → the tag older saves of that library added to an item's own tags (now its source). */
    public static Map<String, String> olderSaveTags() { return olderSaveTags(Lists.get(LIST)); }

    /** The same for a list given. */
    public static Map<String, String> olderSaveTags(Map<String, Object> list) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map<String, Object> s : entries(list)) if (Util.truthy(s, OLDER_SAVES_TAGGED)) out.put(Util.str(s, Keys.ID), Util.str(s, TAG));
        return out;
    }

    private static synchronized void say(String problem) { if (SAID.add(problem)) Log.warn("Sources (configs/lists/sources.json): " + problem); }
}
