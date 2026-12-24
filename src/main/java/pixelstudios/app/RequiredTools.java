package pixelstudios.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        checkFfmpegParts();
    }

    /**
     * (review 2026-12-23) ffmpeg being there isn't enough: it has to be built with the parts the studio uses. Homebrew's
     * ffmpeg often has none of them, and then a build or a voice fails much later with a raw line from ffmpeg
     * ("No such filter: 'drawtext'") that says nothing about what to do. This says it once, at the start, by name.
     * It never stops the studio: everything else works.
     */
    static final Map<String, String> PARTS = new LinkedHashMap<>(Map.of(
            "drawtext", "thumbnails and watermark text",
            "rubberband", "changing a voice's pitch or speed (the voice studio, autotune)"));
    /** Encoders, which are listed separately from filters. */
    static final Map<String, String> ENCODERS = Map.of("libwebp", "saving a see-through picture as WebP");

    /** The parts of this ffmpeg that are missing, as "name (what it is for)"; empty when it has them all. */
    static List<String> missingParts() {
        List<String> missing = new ArrayList<>();
        String filters = Util.run("ffmpeg", "-hide_banner", "-filters").outText();
        String encoders = Util.run("ffmpeg", "-hide_banner", "-encoders").outText();
        for (Map.Entry<String, String> e : PARTS.entrySet())
            if (!named(filters, e.getKey())) missing.add(e.getKey() + " (" + e.getValue() + ")");
        for (Map.Entry<String, String> e : ENCODERS.entrySet())
            if (!named(encoders, e.getKey())) missing.add(e.getKey() + " (" + e.getValue() + ")");
        return missing;
    }

    /** ffmpeg lists one per line as "flags name in->out description": the name is its own word. */
    private static boolean named(String listing, String name) {
        for (String line : listing.lines().toList()) {
            String[] words = line.strip().split("\\s+");
            for (int i = 1; i < words.length; i++) if (words[i].equals(name)) return true;
        }
        return false;
    }

    private static void checkFfmpegParts() {
        List<String> missing;
        try { missing = missingParts(); } catch (RuntimeException e) { return; }   // couldn't ask it: say nothing
        if (missing.isEmpty()) return;
        Log.warn("This ffmpeg was built without: " + String.join(", ", missing)
                + ". Everything else works; those parts fail when you use them."
                + " A build with them:  brew tap homebrew-ffmpeg/ffmpeg && brew install homebrew-ffmpeg/ffmpeg/ffmpeg --with-librubberband --with-libwebp");
    }
}
