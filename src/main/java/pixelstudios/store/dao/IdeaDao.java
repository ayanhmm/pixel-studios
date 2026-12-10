package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import java.nio.file.Path;

/** Where ideas are saved. */
public final class IdeaDao {
    private IdeaDao() {}

    public static Path dir() { return Layout.dir("ideas"); }

    public static Path file(String id) { return dir().resolve(id + ".json"); }
}
