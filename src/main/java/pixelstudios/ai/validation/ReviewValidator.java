package pixelstudios.ai.validation;

import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** Checks of what is sent about a review. Each answers why it can't be kept, or null. */
public final class ReviewValidator {
    private ReviewValidator() {}

    private static final int MAX_TEXT = 2000;

    /** The comment's text; need: it must be sent. */
    public static String text(Map<String, Object> body, boolean need) {
        if (!body.containsKey("text")) return need ? "Write the comment (text)." : null;
        String t = U.str(body, "text").strip();
        if (t.isEmpty() || t.length() > MAX_TEXT) return "The comment is 1–" + MAX_TEXT + " characters.";
        return null;
    }

    /** Where a review of this video is pinned, its name and version, and that nothing else is sent. */
    public static String pinError(Map<String, Object> reel, Map<String, Object> body) {
        if (body.containsKey("clip") && !U.str(body, "clip").isEmpty()
                && U.maps(reel.get("clips")).stream().noneMatch(c -> U.str(c, "id").equals(U.str(body, "clip")))) return "No such scene (clip) in this video.";
        if (body.get("at") != null) {
            try { double at = Double.parseDouble(String.valueOf(body.get("at"))); if (at < 0 || at > 36_000 || Double.isNaN(at)) return "at is a time in seconds (0–36000)."; }
            catch (NumberFormatException e) { return "at is a time in seconds."; }
        }
        for (String k : body.keySet()) if (!List.of("text", "clip", "at", "picked", "resolved", "by", "name", "version").contains(k)) return "A review has name, text, clip, at, version, picked and resolved.";
        if (body.containsKey("name") && U.str(body, "name").strip().length() > 60) return "A review's name is at most 60 characters.";
        if (body.containsKey("version") && !U.str(body, "version").isEmpty() && U.maps(reel.get("post_saves")).stream().noneMatch(x -> U.str(x, "id").equals(U.str(body, "version")))) return "No such version: leave it empty for the Final video, or give a saved post-production video's id.";
        return null;
    }
}
