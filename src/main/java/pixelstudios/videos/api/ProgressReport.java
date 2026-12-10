package pixelstudios.videos.api;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** What the page says about a video it is getting ready to build (POST /api/reels/&lt;id&gt;/progress).
 *  state: preparing, beat (still there), cancelled or failed; run: which page's try this is. */
public record ProgressReport(String state, String run, String now, double percent, List<Object> steps, String error) {
    public static ProgressReport of(Map<String, Object> body) {
        return new ProgressReport(U.str(body, Keys.STATE), U.str(body, VideoKeys.RUN), U.str(body, Keys.NOW), U.num(body, Keys.PERCENT), U.list(body.get(Keys.STEPS)),
                U.truthy(body, Keys.ERROR) ? U.str(body, Keys.ERROR) : "Stopped");
    }
}
