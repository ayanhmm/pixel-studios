package pixelstudios.ai;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reviews (2026-12-09, owner: "leave comments pinned to a time on the video or its individual clips: 'hand floats here at
 * 0:12'. Auto-pilot can be told to fix all open comments"). A video's {@code reviews}: each is a note by the owner,
 * on the Final video or on one scene (clip), optionally pinned to a time (seconds into that clip, or into the final video):
 * {id, name (optional, ≤ 60), version ("" = the Final video, or a saved post-production video's id), clip ("" = the whole video), at (null or seconds), text, created, picked, picked_at, resolved, resolved_at,
 * comments: [{id, text, by: owner|agent, created, picked, picked_at, resolved, resolved_at}]}.
 *
 * <p>The flow: the owner writes a review; the agent (Auto-pilot) fixes it and marks it <b>picked</b> (with a comment saying
 * what it did); the owner looks and marks it <b>resolved</b>, so the agent never picks it again. A follow-up comment by the
 * owner (not picked yet) opens the thread for the agent once more, in the same thread. Status: {@code resolved} (green),
 * {@code picked} (yellow: the agent has picked everything up, not resolved) or {@code open} (red: something waits for the
 * agent). Resolving a review resolves its comments; reopening it (resolved false) makes it open again.
 *
 * <p>Routes: GET /reels/&lt;id&gt;/reviews[?open=1]; POST /reels/&lt;id&gt;/reviews {text, clip?, at?}; POST …/reviews/&lt;rid&gt;
 * {text?, clip?, at?, picked?, resolved?}; DELETE …/reviews/&lt;rid&gt;; POST …/reviews/&lt;rid&gt;/comments {text, by?};
 * POST …/comments/&lt;cid&gt; {text?, picked?, resolved?}; DELETE …/comments/&lt;cid&gt;. Called under Store.LOCK ({@code ai.service.ReviewServiceImpl}).
 */
public final class Reviews {
    private Reviews() {}

    public static final int MAX_REVIEWS = 200, MAX_COMMENTS = 100;

    static String status(Map<String, Object> rv) {
        if (Util.truthy(rv, AiKeys.RESOLVED)) return "resolved";
        if (!Util.truthy(rv, Keys.PICKED)) return "open";
        for (Map<String, Object> c : Util.maps(rv.get(Keys.COMMENTS)))
            if (!Util.str(c, Keys.BY).equals("agent") && !Util.truthy(c, Keys.PICKED) && !Util.truthy(c, AiKeys.RESOLVED)) return "open";
        return "picked";
    }

    /** The reviews with their status added, in the order they were made. */
    public static List<Map<String, Object>> list(Map<String, Object> reel, boolean openOnly) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> rv : Util.maps(reel.get(AiKeys.REVIEWS))) {
            Map<String, Object> m = new LinkedHashMap<>(rv);
            m.put(Keys.STATUS, status(rv));
            if (openOnly && !m.get(Keys.STATUS).equals("open")) continue;
            out.add(m);
        }
        return out;
    }

    public static void mark(Map<String, Object> m, String flag, boolean on) {
        m.put(flag, on);
        m.put(flag + "_at", on ? Util.stamp() : "");
    }

    /** picked / resolved from a request: resolving also resolves the thread's comments; reopening makes it wait for the agent again. */
    public static void flags(Map<String, Object> m, Map<String, Object> body) {
        boolean review = m.containsKey(Keys.COMMENTS);
        if (body.containsKey(Keys.PICKED)) {
            boolean on = Util.truthy(body, Keys.PICKED);
            mark(m, "picked", on);
            if (review && on) for (Map<String, Object> c : Util.maps(m.get(Keys.COMMENTS))) if (!Util.truthy(c, Keys.PICKED)) mark(c, "picked", true);   // the agent took up the whole thread
            if (!on) { if (Util.truthy(m, AiKeys.RESOLVED)) mark(m, "resolved", false); }
        }
        if (body.containsKey(AiKeys.RESOLVED)) {
            boolean on = Util.truthy(body, AiKeys.RESOLVED);
            mark(m, "resolved", on);
            if (on) { if (!Util.truthy(m, Keys.PICKED)) mark(m, "picked", true); }
            else if (!body.containsKey(Keys.PICKED)) mark(m, "picked", false);   // not fixed after all: the agent picks it again
            if (review) for (Map<String, Object> c : Util.maps(m.get(Keys.COMMENTS))) {
                if (on) { mark(c, "resolved", true); if (!Util.truthy(c, Keys.PICKED)) mark(c, "picked", true); }
                else if (!Util.str(c, Keys.BY).equals("agent")) { mark(c, "resolved", false); if (!body.containsKey(Keys.PICKED)) mark(c, "picked", false); }
                else mark(c, "resolved", false);
            }
        }
    }

    public static Map<String, Object> with(Map<String, Object> rv) {
        Map<String, Object> m = new LinkedHashMap<>(rv);
        m.put(Keys.STATUS, status(rv));
        return m;
    }
}
