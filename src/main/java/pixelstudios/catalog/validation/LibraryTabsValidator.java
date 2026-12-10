package pixelstudios.catalog.validation;

import pixelstudios.util.Keys;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** Whether the owner's Catalog tabs can be kept. */
public final class LibraryTabsValidator {
    private LibraryTabsValidator() {}

    /** Why the tabs sent for this media (audio, images, videos) can't be kept, or null. */
    public static String error(Object v, String media) {
        if (!(v instanceof List)) return "tabs must be a list";
        if (U.list(v).size() > 30) return "at most 30 tabs";
        for (Object o : U.list(v)) {
            Map<String, Object> t = U.map(o);
            if (U.str(t, Keys.NAME).isBlank() || U.str(t, Keys.NAME).length() > 40) return "each tab needs a name of at most 40 characters";
            for (String k : t.keySet()) if (!List.of("id", "name", "tags", "q", "kind", "any").contains(k)) return "a tab has id, name, tags, q, kind and any";
            if (t.get(Keys.TAGS) != null && (!(t.get(Keys.TAGS) instanceof List) || U.list(t.get(Keys.TAGS)).size() > 12)) return "a tab's tags are a list of at most 12";
            if (U.str(t, Keys.Q).length() > 100) return "a tab's search is at most 100 characters";
            if (!U.str(t, Keys.KIND).isEmpty() && !LibraryRigs.TAB_KINDS.get(media).contains(U.str(t, Keys.KIND))) return LibraryRigs.TAB_KINDS.get(media).isEmpty() ? "a videos tab has no kind" : "a tab's kind is " + String.join(", ", LibraryRigs.TAB_KINDS.get(media));
        }
        return null;
    }
}
