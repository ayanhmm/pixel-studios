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
 * (which embedder, the scores, the limits the owner chose) and a folder per embedder ({@link IndexFiles}), since numbers
 * from two embedders can't be compared. Before 2026-12-29 each embedder had one index-&lt;embedder&gt;.json, converted once.
 * Written at once; not versioned, so they never count as a change of the studio's own.
 */
public final class IndexDao {
    private IndexDao() {}

    /** user-data/semantic-index/. */
    public static Path dir() { return AddOnDao.dir("semantic-index"); }

    public static Map<String, Object> settings() { return StoreFiles.readJson(dir().resolve("settings.json"), Util.obj()); }

    public static void saveSettings(Map<String, Object> s) throws IOException { StoreFiles.writeFileNow(dir().resolve("settings.json"), Json.pretty(s)); }

    /** The old single file of that embedder's index (before 2026-12-29), or null when there is none: read once, to
     *  convert it ({@code service.IndexStore}). */
    public static Map<String, Object> legacyIndex(String provider) { return legacyIndex(dir(), provider); }

    /** The same, in another folder (the tests'). */
    public static Map<String, Object> legacyIndex(Path dir, String provider) { return StoreFiles.readJson(IndexFiles.legacy(dir, provider)); }

    /** Removes the old file, once its items are in the new files and were read back. */
    public static void dropLegacy(Path dir, String provider) throws IOException { Files.deleteIfExists(IndexFiles.legacy(dir, provider)); }

    /** The add-on's limits (resources/configs/semantic-index.json; the owner's own copy in
     *  user-data/configs/addons/semantic search/ wins), or {} when neither can be read. */
    public static Map<String, Object> limits() {
        try {
            Path shipped = pixelstudios.addons.AddOns.folder("semantic-search").resolve("resources").resolve("configs").resolve("semantic-index.json");
            Path mine = pixelstudios.config.Config.ud() == null ? null : pixelstudios.config.Config.ud().resolve("configs").resolve("addons").resolve("semantic search").resolve("semantic-index.json");
            Path use = mine != null && Files.isRegularFile(mine) ? mine : shipped;
            if (Files.isRegularFile(use)) return Util.map(Json.parse(Files.readString(use)));
        } catch (IOException | RuntimeException e) { /* the defaults */ }
        return Util.obj();
    }
}
