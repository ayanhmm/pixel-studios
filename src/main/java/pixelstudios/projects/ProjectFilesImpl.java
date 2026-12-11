package pixelstudios.projects;

import pixelstudios.projects.api.ProjectFiles;
import pixelstudios.store.dao.ProjectDao;
import java.nio.file.Path;

/** ProjectFiles, from ProjectDao. */
public final class ProjectFilesImpl implements ProjectFiles {
    @Override public Path file(String id) { return ProjectDao.file(id); }
}
