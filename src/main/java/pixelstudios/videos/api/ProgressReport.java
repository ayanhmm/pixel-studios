package pixelstudios.videos.api;

import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** What the page says about a video it is getting ready to build (POST /api/reels/&lt;id&gt;/progress).
 *  state: preparing, beat (still there), cancelled or failed; run: which page's try this is. */
public record ProgressReport(String state, String run, String now, double percent, List<Object> steps, String error) {
    public static ProgressReport of(Map<String, Object> body) {
        return new ProgressReport(U.str(body, "state"), U.str(body, "run"), U.str(body, "now"), U.num(body, "percent"), U.list(body.get("steps")),
                U.truthy(body, "error") ? U.str(body, "error") : "Stopped");
    }
}
