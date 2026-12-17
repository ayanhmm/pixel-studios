package pixelstudios.store.dao;

import pixelstudios.config.Config;
import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import java.nio.file.Path;
import java.util.Map;

/** Where videos, their scenes and what is made from them are saved. */
public final class VideoDao {
    private VideoDao() {}

    /** The caption and hashtag library, one entry per caption. */
    public static final EntryFolder CAPTIONS = EntryFolder.at("library");

    /** The folder holding every video's folder. */
    public static Path root() { return Layout.dir("reels"); }

    /** A video's folder, by its folder name. */
    public static Path folder(String name) { return root().resolve(name); }

    public static Path dir(Map<String, Object> video) { return Store.reelDir(video); }

    public static Path clipFile(Map<String, Object> video, String clipId) { return Store.clipPath(video, clipId); }

    public static Path publishFile(Map<String, Object> video, String platform, String accountId) {
        return Store.publishPath(video, platform, accountId);
    }

    /** A video's downloaded originals, or with null the Inbox they arrive in. */
    public static Path downloads(Map<String, Object> video) { return Store.downloadsDir(video); }

    public static Path exportsDir() { return Layout.dir("exports"); }

    /** The folder holding each site's downloaded originals. */
    public static Path downloadsRoot() { return Config.ud().resolve("downloads"); }

    /** The build queue. */
    public static Path buildsDir() { return Layout.dir("builds"); }

    /** Pictures made as videos' thumbnails. */
    public static Path thumbs() { return Layout.dir("images").resolve("thumbs"); }

    /** The caption and hashtag library. */
    public static Path captionsDir() { return CAPTIONS.dir(); }

    public static Path captionFile(String id) { return CAPTIONS.file(id); }
}
