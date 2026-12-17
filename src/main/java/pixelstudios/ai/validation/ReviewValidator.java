package pixelstudios.ai.validation;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Checks of what is sent about a review. Each answers why it can't be kept, or null. */
public final class ReviewValidator {
    private ReviewValidator() {}

    private static final int MAX_TEXT = 2000;

    /** The comment's text; need: it must be sent. */
    public static String text(Map<String, Object> body, boolean need) {
        if (!body.containsKey(Keys.TEXT)) return need ? "Write the comment (text)." : null;
        String t = Util.str(body, Keys.TEXT).strip();
        if (t.isEmpty() || t.length() > MAX_TEXT) return "The comment is 1–" + MAX_TEXT + " characters.";
        return null;
    }

    /** Where a review of this video is pinned, its name and version, and that nothing else is sent. */
    public static String pinError(Map<String, Object> reel, Map<String, Object> body) {
        if (body.containsKey(Keys.CLIP) && !Util.str(body, Keys.CLIP).isEmpty()
                && Util.maps(reel.get(Keys.CLIPS)).stream().noneMatch(c -> Util.str(c, Keys.ID).equals(Util.str(body, Keys.CLIP)))) return "No such scene (clip) in this video.";
        if (body.get(Keys.AT) != null) {
            try { double at = Double.parseDouble(String.valueOf(body.get(Keys.AT))); if (at < 0 || at > 36_000 || Double.isNaN(at)) return "at is a time in seconds (0–36000)."; }
            catch (NumberFormatException e) { return "at is a time in seconds."; }
        }
        for (String k : body.keySet()) if (!List.of("text", "clip", "at", "picked", "resolved", "by", "name", "version").contains(k)) return "A review has name, text, clip, at, version, picked and resolved.";
        if (body.containsKey(Keys.NAME) && Util.str(body, Keys.NAME).strip().length() > 60) return "A review's name is at most 60 characters.";
        if (body.containsKey(Keys.VERSION) && !Util.str(body, Keys.VERSION).isEmpty() && Util.maps(reel.get(Keys.POST_SAVES)).stream().noneMatch(x -> Util.str(x, Keys.ID).equals(Util.str(body, Keys.VERSION)))) return "No such version: leave it empty for the Final video, or give a saved post-production video's id.";
        return null;
    }
}
