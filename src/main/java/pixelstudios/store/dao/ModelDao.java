package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import java.nio.file.Path;

/** Where the models on this Mac are described, logged and tried. */
public final class ModelDao {
    private ModelDao() {}

    public static Path dir() { return Layout.dir("local-models"); }
}
