package pixelstudios.store.dao;

import java.nio.file.Path;

/** Where ideas are saved. */
public final class IdeaDao {
    private IdeaDao() {}

    public static final EntryFolder IDEAS = EntryFolder.at("ideas");

    public static Path dir() { return IDEAS.dir(); }

    public static Path file(String id) { return IDEAS.file(id); }
}
