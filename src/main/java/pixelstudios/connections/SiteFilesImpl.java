package pixelstudios.connections;

import pixelstudios.connections.api.SiteFiles;
import pixelstudios.store.dao.SiteDao;
import java.nio.file.Path;

/** SiteFiles, from SiteDao. */
public final class SiteFilesImpl implements SiteFiles {
    @Override public Path file(String id) { return SiteDao.file(id); }
}
