package pixelstudios.projects.api;

import java.nio.file.Path;

/** Where projects' files are, for the other features. projects.ProjectFilesImpl answers; {@code app} connects the two when the studio starts. */
public interface ProjectFiles {
    static ProjectFiles get() { return ProjectFilesHolder.instance; }

    static void use(ProjectFiles files) { ProjectFilesHolder.instance = files; }

    /** A project's record. */
    Path file(String id);
}

/** The one instance. Set once at start-up, before any thread that reads it. */
final class ProjectFilesHolder {
    private ProjectFilesHolder() {}

    static ProjectFiles instance;
}
