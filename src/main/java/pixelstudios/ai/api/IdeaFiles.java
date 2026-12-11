package pixelstudios.ai.api;

import java.nio.file.Path;

/** Where ideas' files are, for the other features. ai.IdeaFilesImpl answers; {@code app} connects the two when the studio starts. */
public interface IdeaFiles {
    static IdeaFiles get() { return IdeaFilesHolder.instance; }

    static void use(IdeaFiles files) { IdeaFilesHolder.instance = files; }

    /** An idea's record. */
    Path file(String id);
}

/** The one instance. Set once at start-up, before any thread that reads it. */
final class IdeaFilesHolder {
    private IdeaFilesHolder() {}

    static IdeaFiles instance;
}
