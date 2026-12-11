package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.store.dao.CatalogDao;
import java.nio.file.Path;

/** CatalogFiles, from CatalogDao. */
public final class CatalogFilesImpl implements CatalogFiles {
    @Override public Path imageEntryFile(String id) { return CatalogDao.imageEntryFile(id); }

    @Override public Path audioFile(String id) { return CatalogDao.audioFile(id); }

    @Override public Path videoFile(String id) { return CatalogDao.videoFile(id); }

    @Override public Path watermarkFile(String id) { return CatalogDao.watermarkFile(id); }

    @Override public Path audioFiles() { return CatalogDao.audioFiles(); }

    @Override public Path picturesDir() { return CatalogDao.picturesDir(); }

    @Override public Path libraryPictures() { return CatalogDao.libraryPictures(); }
}
