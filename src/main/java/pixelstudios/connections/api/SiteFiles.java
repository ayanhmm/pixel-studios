package pixelstudios.connections.api;

import java.nio.file.Path;

/** Where sites' files are, for the other features. connections.SiteFilesImpl answers; {@code app} connects the two when the studio starts. */
public interface SiteFiles {
    static SiteFiles get() { return SiteFilesHolder.instance; }

    static void use(SiteFiles files) { SiteFilesHolder.instance = files; }

    /** The record of a site the owner added. */
    Path file(String id);
}

/** The one instance. Set once at start-up, before any thread that reads it. */
final class SiteFilesHolder {
    private SiteFilesHolder() {}

    static SiteFiles instance;
}
