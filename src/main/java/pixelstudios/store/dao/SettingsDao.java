package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import java.nio.file.Path;

/** Where the studio's settings are saved. */
public final class SettingsDao {
    private SettingsDao() {}

    public static Path file() { return Store.settingsPath(); }

    /** The studio's log files (user-data/logs/studio.log and the older ones beside it). */
    public static Path logsDir() { return Layout.dir("logs"); }
}
