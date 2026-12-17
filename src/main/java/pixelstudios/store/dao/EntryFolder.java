package pixelstudios.store.dao;

import java.nio.file.Path;
import pixelstudios.store.Layout;

/**
 * A folder under user-data/ that keeps one JSON file per entry, named by the entry's id (2026-12-17): ideas, Catalog
 * videos, sounds, picture entries, watermarks, captions, a site's own settings and usage. The folder is looked up at
 * every call, so it follows the data folder the studio was started with.
 */
@FunctionalInterface
public interface EntryFolder {
    /** The folder itself. */
    Path dir();

    /** One entry's file: {@code <id>.json} in the folder. */
    default Path file(String id) { return dir().resolve(id + ".json"); }

    /** The folder {@link Layout} keeps under this name (where older names and places are mapped). */
    static EntryFolder at(String name) { return () -> Layout.dir(name); }
}
