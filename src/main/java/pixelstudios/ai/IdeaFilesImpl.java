package pixelstudios.ai;

import pixelstudios.ai.api.IdeaFiles;
import pixelstudios.store.dao.IdeaDao;
import java.nio.file.Path;

/** IdeaFiles, from IdeaDao. */
public final class IdeaFilesImpl implements IdeaFiles {
    @Override public Path file(String id) { return IdeaDao.file(id); }
}
