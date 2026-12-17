package pixelstudios.app;

import java.util.List;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

/** The programs the studio can't run without (2026-12-17, out of {@code Main}): ffmpeg and ffprobe. */
final class RequiredTools {
    private RequiredTools() {}

    static final List<String> NEEDED = List.of("ffmpeg", "ffprobe");

    /** Stops the studio, with the line that says how to install it, when one is missing. */
    static void checkOrExit() {
        for (String tool : NEEDED) {
            if (Util.run(tool, "-version").code() != 0) {
                Log.warn(tool + " not found. Install it with:  brew install ffmpeg");
                System.exit(1);
            }
        }
    }
}
