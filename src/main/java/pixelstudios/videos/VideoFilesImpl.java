package pixelstudios.videos;

import pixelstudios.catalog.api.VideoFolders;
import pixelstudios.videos.api.VideoFiles;
import pixelstudios.store.dao.VideoDao;
import java.nio.file.Path;
import java.util.Map;

/** VideoFiles, and the Catalog's VideoFolders, from VideoDao. */
public final class VideoFilesImpl implements VideoFiles, VideoFolders {
    @Override public Path root() { return VideoDao.root(); }

    @Override public Path folder(String name) { return VideoDao.folder(name); }

    @Override public Path dir(Map<String, Object> video) { return VideoDao.dir(video); }

    @Override public Path clipFile(Map<String, Object> video, String clipId) { return VideoDao.clipFile(video, clipId); }

    @Override public Path publishFile(Map<String, Object> video, String platform, String accountId) { return VideoDao.publishFile(video, platform, accountId); }

    @Override public Path downloads(Map<String, Object> video) { return VideoDao.downloads(video); }

    @Override public Path captionFile(String id) { return VideoDao.captionFile(id); }
}
