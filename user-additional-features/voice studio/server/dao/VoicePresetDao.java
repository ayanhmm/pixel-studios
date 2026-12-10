package pixelstudios.addons.voicestudio.dao;

import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.SettingsDao;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** The owner's own voices, kept in user-data/settings/voice-studio-voices.json (on its own: this folder's user-data/). */
public final class VoicePresetDao {
    private VoicePresetDao() {}

    public static Path file() { return SettingsDao.file().getParent().resolve("voice-studio-voices.json"); }
    public static List<Map<String, Object>> list() { return U.maps(StoreFiles.readJson(file(), U.obj(Keys.VOICES, List.of())).get(Keys.VOICES)); }
    public static void write(List<Map<String, Object>> all) { StoreFiles.writeJson(file(), U.obj(Keys.VOICES, all)); }
}
