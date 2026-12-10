package pixelstudios.addons.publishing.instagram.validation;

import pixelstudios.videos.Model;

/** Whether a built video can be a Reel. */
public final class ReelValidator {
    private ReelValidator() {}

    /** Why not, or "". format: the built video's shape; seconds and bytes: of the file that would be posted. */
    public static String unsuitable(String format, double seconds, long bytes) {
        if (format.equals("landscape")) return "Landscape (16:9) videos aren't suited to Reels. Use YouTube for this one.";
        if (seconds < 3 || seconds > 900) return "Instagram Reels must be 3 seconds to 15 minutes long; this one is " + Model.num(seconds) + " s.";
        if (bytes > 300L * 1024 * 1024) return "Instagram Reels must be 300 MB or smaller.";
        return "";
    }
}
