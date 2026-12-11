package pixelstudios.videos.api;

import java.nio.file.Path;
import java.util.Map;

/** Where videos' files are, for the other features. videos.VideoFilesImpl answers; {@code app} connects the two when the studio starts. */
public interface VideoFiles {
    static VideoFiles get() { return VideoFilesHolder.instance; }

    static void use(VideoFiles files) { VideoFilesHolder.instance = files; }

    /** The folder holding every video's folder. */
    Path root();

    /** A video's folder, by its folder name. */
    Path folder(String name);

    /** A video's folder. */
    Path dir(Map<String, Object> video);

    /** A scene's record. */
    Path clipFile(Map<String, Object> video, String clipId);

    /** One account's post of a video. */
    Path publishFile(Map<String, Object> video, String platform, String accountId);

    /** A video's downloaded originals, or with null the Inbox they arrive in. */
    Path downloads(Map<String, Object> video);

    /** A caption or hashtag card. */
    Path captionFile(String id);
}

/** The one instance. Set once at start-up, before any thread that reads it. */
final class VideoFilesHolder {
    private VideoFilesHolder() {}

    static VideoFiles instance;
}
