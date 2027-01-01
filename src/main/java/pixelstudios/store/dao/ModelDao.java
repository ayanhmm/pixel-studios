package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import java.nio.file.Path;

/** Where the models on this Mac are described, logged and tried. */
public final class ModelDao {
    private ModelDao() {}

    public static Path dir() { return Layout.dir("local-models"); }
    /** (2027-01-01) Each connection's own limits, where he changed them (ai.Limits): user-data/settings/limits.json. */
    public static Path limitsFile() { return Layout.dir("settings.json").getParent().resolve("limits.json"); }
}
