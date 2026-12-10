package pixelstudios.store.dao;

import pixelstudios.store.Store;
import java.nio.file.Path;

/** Where the studio's settings are saved. */
public final class SettingsDao {
    private SettingsDao() {}

    public static Path file() { return Store.settingsPath(); }
}
