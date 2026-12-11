package pixelstudios.app;

import pixelstudios.ai.IdeaFilesImpl;
import pixelstudios.ai.api.IdeaFiles;
import pixelstudios.catalog.CatalogFilesImpl;
import pixelstudios.catalog.api.CatalogFiles;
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
        VideoFiles.use(new VideoFilesImpl());
        ProjectFiles.use(new ProjectFilesImpl());
        IdeaFiles.use(new IdeaFilesImpl());
        SiteFiles.use(new SiteFilesImpl());
    }
}
