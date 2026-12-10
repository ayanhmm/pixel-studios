package pixelstudios.util;

import java.util.Set;
import java.util.Locale;
import java.nio.file.Path;

/** What kind of file a path is. */
public final class FileTypes {
    private FileTypes() {}

    public static final Set<String> VIDEO_EXT = Set.of(".mp4", ".mov", ".webm", ".m4v");
    public static String ext(Path p) {
        String n = p.getFileName() == null ? "" : p.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        return dot < 0 ? "" : n.substring(dot);
    }
}
