package pixelstudios.catalog.api;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One of the owner's tabs beside "All …" in the Catalog: what it shows is chosen by tags, a search and a kind. */
public record LibraryTab(String id, String name, List<Object> tags, boolean any, String search, String kind) {
    /** From a tab as sent; one without an id gets a new one. */
    public static LibraryTab of(Map<String, Object> t) {
        List<Object> tags = new ArrayList<>();
        for (Object x : U.list(t.get(Keys.TAGS))) if (!String.valueOf(x).isBlank()) tags.add(String.valueOf(x).strip().toLowerCase(Locale.ROOT));
        return new LibraryTab(U.truthy(t, Keys.ID) ? U.str(t, Keys.ID) : U.newId("it"), U.str(t, Keys.NAME).strip(), tags, U.truthy(t, CatalogKeys.ANY),
                U.str(t, Keys.Q), U.str(t, Keys.KIND));
    }

    /** The form it is saved in: only what it has. */
    public Map<String, Object> saved() {
        Map<String, Object> c = U.obj(Keys.ID, id, Keys.NAME, name);
        if (!tags.isEmpty()) c.put(Keys.TAGS, tags);
        if (any) c.put(CatalogKeys.ANY, true);
        if (!search.isBlank()) c.put(Keys.Q, search.strip());
        if (!kind.isEmpty()) c.put(Keys.KIND, kind);
        return c;
    }
}
