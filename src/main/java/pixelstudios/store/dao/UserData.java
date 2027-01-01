package pixelstudios.store.dao;

import pixelstudios.store.Store;
import java.nio.file.Path;

/** The user-data folder itself, and paths written the way they are saved: from that folder. */
public final class UserData {
    private UserData() {}

    public static Path root() { return Store.ud(); }

    /** The folder the studio's settings are in; an add-on keeps its own settings file beside them. */
    public static Path settingsFolder() { return Store.settingsPath().getParent(); }

    /** (2027-01-01) A folder of the studio's own work beside the waiting lines (work/<name>), e.g. the voice pieces of Make all voices. */
    public static Path workFolder(String name) { return pixelstudios.store.Layout.dir("queues").getParent().resolve(name); }

    /** A file's path as it is saved in records and given to the page, e.g. media/images/library/cat.png. */
    public static String relative(Path file) { return Store.udRel(file); }
}
