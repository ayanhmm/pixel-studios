package pixelstudios.catalog.api;

import java.nio.file.Path;
import java.util.Map;

/**
 * Where videos keep their pictures, as the Catalog needs to know it. Owned by the Catalog and answered by videos
 * (videos.VideoFilesImpl); {@code app} connects the two when the studio starts, so the Catalog never depends on videos.
 */
public interface VideoFolders {
    static VideoFolders get() { return VideoFoldersHolder.instance; }

    static void use(VideoFolders folders) { VideoFoldersHolder.instance = folders; }

    /** The folder holding every video's folder. */
    Path root();

    /** A video's folder. */
    Path dir(Map<String, Object> video);
}

/** The one instance. Set once at start-up, before any thread that reads it. */
final class VideoFoldersHolder {
    private VideoFoldersHolder() {}

    static VideoFolders instance;
}
