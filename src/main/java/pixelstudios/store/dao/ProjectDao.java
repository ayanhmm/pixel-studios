package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import java.nio.file.Path;

/** Where projects are saved. */
public final class ProjectDao {
    private ProjectDao() {}

    public static Path dir() { return Layout.dir("projects"); }

    public static Path file(String id) { return Store.projectPath(id); }

    /** The left menu's folders and order. */
    public static Path layoutFile() { return Store.layoutPath(); }
}
