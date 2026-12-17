package pixelstudios.addons.covermaker.dao;

import pixelstudios.config.Config;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** The owner's own cover templates: cover-maker/templates/&lt;id&gt;.json in the studio's user-data. */
public final class CoverTemplateDao {
    private CoverTemplateDao() {}

    public static Path dir() { return Config.ud().resolve("cover-maker").resolve("templates"); }
    private static Path file(String id) { return dir().resolve(id + ".json"); }

    /** Every template file, by its id, into the map. */
    public static void readInto(Map<String, Map<String, Object>> into) { StoreLoader.loadDir(dir(), "id", into, "the cover templates"); }

    public static void write(Map<String, Object> template) { StoreFiles.writeJson(file(Util.str(template, Keys.ID)), template); }

    /** Into Recently deleted. */
    public static void delete(String id, String name) {
        Bin.put("cover-template", name, List.of(file(id)), Util.obj(Keys.ID, id));
        StoreChanges.touch(file(id));
    }
}
