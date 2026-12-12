package pixelstudios.util;

import java.util.Set;
import java.util.Locale;
import java.nio.file.Path;

/** What kind of file a path is. */
public final class FileTypes {
    private FileTypes() {}

    public static final Set<String> VIDEO_EXT = Set.of(".mp4", ".mov", ".webm", ".m4v");
    /** Sound files the Catalog takes. */
    public static final Set<String> AUDIO_EXT = Set.of(".mp3", ".m4a", ".wav", ".aac", ".ogg", ".flac");
    /** Picture files the Catalog takes. */
    public static final Set<String> IMAGE_EXT = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp", ".heic", ".heif", ".tif", ".tiff", ".bmp", ".svg");
    public static String ext(Path p) {
        String n = p.getFileName() == null ? "" : p.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        return dot < 0 ? "" : n.substring(dot);
    }
}
