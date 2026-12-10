package pixelstudios.catalog.api;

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
        for (Object x : U.list(t.get("tags"))) if (!String.valueOf(x).isBlank()) tags.add(String.valueOf(x).strip().toLowerCase(Locale.ROOT));
        return new LibraryTab(U.truthy(t, "id") ? U.str(t, "id") : U.newId("it"), U.str(t, "name").strip(), tags, U.truthy(t, "any"),
                U.str(t, "q"), U.str(t, "kind"));
    }

    /** The form it is saved in: only what it has. */
    public Map<String, Object> saved() {
        Map<String, Object> c = U.obj("id", id, "name", name);
        if (!tags.isEmpty()) c.put("tags", tags);
        if (any) c.put("any", true);
        if (!search.isBlank()) c.put("q", search.strip());
        if (!kind.isEmpty()) c.put("kind", kind);
        return c;
    }
}
