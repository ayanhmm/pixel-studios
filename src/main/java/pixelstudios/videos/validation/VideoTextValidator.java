package pixelstudios.videos.validation;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;

/** Checks of a video's title and script (moved here from projects.validation, so videos no longer asks projects). */
public final class VideoTextValidator {
    private VideoTextValidator() {}

    public static final int MAX_TITLE = 200, MAX_SCRIPT = 100_000;

    /** A video's title (1 to 200 characters; a new one's may be left blank: "Untitled reel") and script (at most 100,000), as far as they're sent: the problem, or null. */
    public static String reelTextError(Map<String, Object> body, boolean isNew) {
        if (body.containsKey(Keys.TITLE) && !(isNew && (body.get(Keys.TITLE) == null || "".equals(Util.str(body, Keys.TITLE).strip())))
                && (!(body.get(Keys.TITLE) instanceof String t) || t.isBlank() || t.length() > MAX_TITLE)) return "The title must be text of 1 to 200 characters";
        if (body.get(Keys.SCRIPT) != null && !(body.get(Keys.SCRIPT) instanceof String)) return "The script must be text";
        if (Util.str(body, Keys.SCRIPT).length() > MAX_SCRIPT) return "The script is over 100,000 characters";
        return null;
    }
}
