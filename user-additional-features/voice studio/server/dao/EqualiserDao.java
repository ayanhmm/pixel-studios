package pixelstudios.addons.voicestudio.dao;

import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** (2026-12-18) The owner's own equalisers, kept in user-data/settings/voice-studio-eq.json (on its own: this folder's user-data/). */
public final class EqualiserDao {
    private EqualiserDao() {}

    public static Path file() { return UserData.settingsFolder().resolve("voice-studio-eq.json"); }
    public static List<Map<String, Object>> list() { return Util.maps(StoreFiles.readJson(file(), Util.obj(VoiceStudioKeys.EQUALISERS, List.of())).get(VoiceStudioKeys.EQUALISERS)); }
    public static void write(List<Map<String, Object>> all) { StoreFiles.writeJson(file(), Util.obj(VoiceStudioKeys.EQUALISERS, all)); }
}
