package pixelstudios.store.dao;

import pixelstudios.config.Config;
import pixelstudios.store.Bin;
import java.nio.file.Path;

/** Where what was deleted waits, and where it goes back to. */
public final class BinDao {
    private BinDao() {}

    /** One deleted item's folder. */
    public static Path itemDir(String id) { return Bin.dir().resolve(id); }

    public static Path itemFile(String id) { return itemDir(id).resolve("item.json"); }

    /** The deleted item's files, each at the place it had under user-data/. */
    public static Path filesDir(String id) { return itemDir(id).resolve("files"); }

    /** The place under user-data/ a deleted file had. */
    public static Path original(String relative) { return Config.ud().resolve(relative); }

    /** The voice studio's "your voices". */
    public static Path voicePresetsFile() { return SettingsDao.file().getParent().resolve("voice-studio-voices.json"); }
}
