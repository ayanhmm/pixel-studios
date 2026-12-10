package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import java.nio.file.Path;

/** Folders under user-data/ that belong to an add-on. */
public final class AddOnDao {
    private AddOnDao() {}

    public static Path dir(String name) { return Layout.dir(name); }
}
