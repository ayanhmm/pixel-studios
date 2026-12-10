package pixelstudios.catalog;

import pixelstudios.util.FileTypes;
import pixelstudios.store.Layout;
import pixelstudios.config.Config;
import java.nio.file.Path;

/**
 * Saved animation files (images/lottie/): kept in the studio itself, so a saved animation plays, is served and is
 * deleted whether or not the open API it came from is installed (2026-12-03).
 */
public final class SavedAnimations {
    private SavedAnimations() {}

    public static Path dir() { return Layout.dir("images").resolve("lottie"); }

    /** Animation files are served only from images/lottie/, and only as .json. */
    public static boolean served(Path p) {
        Path a = p.toAbsolutePath().normalize();
        return a.startsWith(dir().toAbsolutePath().normalize()) && FileTypes.ext(a).equals(".json");
    }

    /** A saved animation file (a path inside user-data/), or null when it isn't one. */
    public static Path owned(String udPath) {
        if (udPath == null || udPath.isEmpty()) return null;
        Path p = Config.UD.resolve(udPath).toAbsolutePath().normalize();
        return served(p) ? p : null;
    }
}
