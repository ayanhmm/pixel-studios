package pixelstudios.catalog.api;

import java.nio.file.Path;

/** Where the Catalog's files are, for the other features. catalog.CatalogFilesImpl answers; {@code app} connects the two when the studio starts. */
public interface CatalogFiles {
    static CatalogFiles get() { return CatalogFilesHolder.instance; }

    static void use(CatalogFiles files) { CatalogFilesHolder.instance = files; }

    /** A picture's entry. */
    Path imageEntryFile(String id);

    /** A sound's entry. */
    Path audioFile(String id);

    /** A Catalog video's entry. */
    Path videoFile(String id);

    /** A watermark's entry. */
    Path watermarkFile(String id);

    /** The sound files themselves. */
    Path audioFiles();

    /** Every picture file is somewhere under this. */
    Path picturesDir();

    /** The pictures of Catalog → Images. */
    Path libraryPictures();
}

/** The one instance. Set once at start-up, before any thread that reads it. */
final class CatalogFilesHolder {
    private CatalogFilesHolder() {}

    static CatalogFiles instance;
}
