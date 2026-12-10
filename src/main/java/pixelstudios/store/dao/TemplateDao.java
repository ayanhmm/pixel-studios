package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import java.nio.file.Path;

/** Where the owner's scene templates and their blocks are saved. */
public final class TemplateDao {
    private TemplateDao() {}

    public static Path dir() { return Layout.dir("templates"); }

    public static Path blockFile(String kind, String id) { return dir().resolve("blocks").resolve(kind).resolve(id + ".json"); }

    public static Path templateFile(String id) { return dir().resolve("templates").resolve(id + ".json"); }

    public static Path tagsFile() { return dir().resolve("tags.json"); }
}
