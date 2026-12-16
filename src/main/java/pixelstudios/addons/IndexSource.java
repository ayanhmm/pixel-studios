package pixelstudios.addons;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * One kind of thing the studio can search (2026-12-16, owner: "allow the user to choose whatever he wants indexed"): the
 * Catalog's pictures, a project's details, the owner's guides, the drawing desk's ready-made shapes… The studio's own are
 * in {@code search.SearchSources}; an add-on offers its own through {@link AddOns.Indexable}, so the semantic search add-on
 * reads every kind through the studio and never imports another add-on.
 *
 * @param id     the source's id, lower-case letters, digits and - ("images", "readymades")
 * @param label  what the Semantic index tab calls it ("Catalog pictures")
 * @param about  one line on what an item is and where it opens
 * @param fields the parts of an item that can be read, in the order they are read; the first is its name
 * @param items  the items as they are now (hidden ones left out); asked outside any lock the caller holds
 */
public record IndexSource(String id, String label, String about, List<Field> fields, Supplier<List<Item>> items) {
    /**
     * A part of an item that can be read.
     *
     * @param id     the field's id ("name", "description", "tags")
     * @param label  what the tab calls it
     * @param prefix put before its text when it is read ("Tags: "); "" for none
     */
    public record Field(String id, String label, String prefix) {}

    /**
     * One item.
     *
     * @param id     its id within the source (a Catalog id, or "pack/category/shape" for a ready-made shape)
     * @param type   what kind of thing it is, in plain words ("sound effect", "guide"); read first
     * @param name   its name as a result shows it
     * @param values field id → its text ("" or missing: nothing to read)
     * @param tags   its own tags, lower case (a search can ask for items with tags)
     * @param ref    how to fetch it whole (the route and its query), shown with a result; may be empty
     */
    public record Item(String id, String type, String name, Map<String, String> values, List<String> tags, Map<String, Object> ref) {}

    /** The field ids, in order. */
    public List<String> fieldIds() { return fields.stream().map(Field::id).toList(); }

    /** What a search reads of an item with these fields chosen: its kind of thing first ("guide: Story writing. …"),
     *  then each chosen field that has text, in the source's order, with its prefix. */
    public String text(Item it, java.util.Collection<String> chosen) {
        StringBuilder b = new StringBuilder(it.type()).append(':');
        String sep = " ";
        for (Field f : fields) {
            if (!chosen.contains(f.id())) continue;
            String v = it.values().getOrDefault(f.id(), "");
            v = v == null ? "" : v.strip();
            if (v.isEmpty()) continue;
            b.append(sep).append(f.prefix()).append(v);
            sep = ". ";
        }
        return b.toString();
    }
}
