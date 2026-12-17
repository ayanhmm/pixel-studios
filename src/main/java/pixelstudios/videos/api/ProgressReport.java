package pixelstudios.videos.api;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** What the page says about a video it is getting ready to build (POST /api/reels/&lt;id&gt;/progress).
 *  state: preparing, beat (still there), cancelled or failed; run: which page's try this is. */
public record ProgressReport(String state, String run, String now, double percent, List<Object> steps, String error) {
    public static ProgressReport of(Map<String, Object> body) {
        return new ProgressReport(Util.str(body, Keys.STATE), Util.str(body, VideoKeys.RUN), Util.str(body, Keys.NOW), Util.num(body, Keys.PERCENT), Util.list(body.get(Keys.STEPS)),
                Util.truthy(body, Keys.ERROR) ? Util.str(body, Keys.ERROR) : "Stopped");
    }
}
