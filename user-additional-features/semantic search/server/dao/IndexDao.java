package pixelstudios.addons.semantic.dao;

import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.AddOnDao;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * The semantic index's files, in user-data/semantic-index/ (apart from the models in user-data/models/): settings.json
 * (which embedder, the scores) and one index-&lt;embedder&gt;.json per embedder, since numbers from two embedders can't be
 * compared. Written whole at once; not versioned, so they never count as a change of the studio's own.
 */
public final class IndexDao {
    private IndexDao() {}

    private static Path dir() { return AddOnDao.dir("semantic-index"); }

    public static Map<String, Object> settings() { return StoreFiles.readJson(dir().resolve("settings.json"), Util.obj()); }

    public static void saveSettings(Map<String, Object> s) throws IOException { StoreFiles.writeFileNow(dir().resolve("settings.json"), Json.pretty(s)); }

    /** The index read with that embedder, or null when there is none yet. */
    public static Map<String, Object> index(String provider) { return StoreFiles.readJson(file(provider)); }

    public static void saveIndex(String provider, Map<String, Object> index) throws IOException { StoreFiles.writeFileNow(file(provider), Json.write(index)); }

    public static void dropIndex(String provider) throws IOException { Files.deleteIfExists(file(provider)); }

    private static Path file(String provider) { return dir().resolve("index-" + provider.replaceAll("[^A-Za-z0-9_-]", "_") + ".json"); }
}
