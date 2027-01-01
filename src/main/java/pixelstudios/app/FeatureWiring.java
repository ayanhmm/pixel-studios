package pixelstudios.app;

import pixelstudios.ai.IdeaFilesImpl;
import pixelstudios.ai.api.IdeaFiles;
import pixelstudios.ai.api.IdeaStore;
import pixelstudios.ai.JsonIdeaStore;
import pixelstudios.catalog.CatalogFilesImpl;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.catalog.api.VideoFolders;
import pixelstudios.connections.SiteFilesImpl;
import pixelstudios.connections.api.SiteFiles;
import pixelstudios.projects.ProjectFilesImpl;
import pixelstudios.projects.api.ProjectFiles;
import pixelstudios.videos.VideoFilesImpl;
import pixelstudios.videos.api.VideoFiles;

/** Connects each feature's api to the feature, for what other features ask about its files. The unit tests use it too. */
public final class FeatureWiring {
    private FeatureWiring() {}

    public static void files() {
        CatalogFiles.use(new CatalogFilesImpl());
        VideoFilesImpl videos = new VideoFilesImpl();
        VideoFiles.use(videos);
        VideoFolders.use(videos);   // the Catalog asks through its own api, so it never depends on videos
        ProjectFiles.use(new ProjectFilesImpl());
        IdeaFiles.use(new IdeaFilesImpl());
        IdeaStore.use(new JsonIdeaStore());   // (2027-01-02) the ideas, behind the storage layer
        SiteFiles.use(new SiteFilesImpl());
    }
}
