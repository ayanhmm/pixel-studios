package pixelstudios.ai;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reviews (2026-12-09, Ayan: "leave comments pinned to a time on the video or its individual clips: 'hand floats here at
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
 * POST …/comments/&lt;cid&gt; {text?, picked?, resolved?}; DELETE …/comments/&lt;cid&gt;. Called under Store.LOCK.
 */
public final class Reviews {
    private Reviews() {}

    static final int MAX_REVIEWS = 200, MAX_COMMENTS = 100, MAX_TEXT = 2000;

    static String status(Map<String, Object> rv) {
        if (U.truthy(rv, "resolved")) return "resolved";
        if (!U.truthy(rv, "picked")) return "open";
        for (Map<String, Object> c : U.maps(rv.get("comments")))
            if (!U.str(c, "by").equals("agent") && !U.truthy(c, "picked") && !U.truthy(c, "resolved")) return "open";
        return "picked";
    }

    /** The reviews with their status added, in the order they were made. */
    static List<Map<String, Object>> list(Map<String, Object> reel, boolean openOnly) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> rv : U.maps(reel.get("reviews"))) {
            Map<String, Object> m = new LinkedHashMap<>(rv);
            m.put("status", status(rv));
            if (openOnly && !m.get("status").equals("open")) continue;
            out.add(m);
        }
        return out;
    }

    private static String text(Map<String, Object> body, boolean need) {
        if (!body.containsKey("text")) return need ? "Write the comment (text)." : null;
        String t = U.str(body, "text").strip();
        if (t.isEmpty() || t.length() > MAX_TEXT) return "The comment is 1–" + MAX_TEXT + " characters.";
        return null;
    }

    private static String pinError(Map<String, Object> reel, Map<String, Object> body) {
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

    private static void mark(Map<String, Object> m, String flag, boolean on) {
        m.put(flag, on);
        m.put(flag + "_at", on ? U.stamp() : "");
    }

    public static Resp route(Req q) throws IOException {
        List<String> p = q.parts();
        if (p.size() < 3 || !p.get(0).equals("reels") || !p.get(2).equals("reviews")) return null;
        Map<String, Object> reel = Store.REELS.get(p.get(1));
        if (reel == null) return Resp.err(404, "No such video.");
        Map<String, Object> body = q.body();
        List<Object> all = new ArrayList<>(U.list(reel.get("reviews")));
        if (p.size() == 3 && q.method().equals("GET")) return Resp.ok(U.obj("reviews", list(reel, "1".equals(q.query().get("open")) || "true".equals(q.query().get("open")))));
        if (p.size() == 3 && q.method().equals("POST")) {
            if (all.size() >= MAX_REVIEWS) return Resp.err(400, "At most " + MAX_REVIEWS + " reviews on a video: resolve and delete some.");
            String bad = text(body, true);
            if (bad == null) bad = pinError(reel, body);
            if (bad != null) return Resp.err(400, bad);
            Map<String, Object> rv = U.obj("id", U.newId("rv"), "name", U.str(body, "name").strip(), "version", U.str(body, "version"), "clip", U.str(body, "clip"), "at", body.get("at") == null ? null : Double.valueOf(String.valueOf(body.get("at"))),
                    "text", U.str(body, "text").strip(), "created", U.stamp(), "picked", false, "picked_at", "", "resolved", false, "resolved_at", "", "comments", new ArrayList<>());
            all.add(rv);
            reel.put("reviews", all); StoreSaves.saveReel(reel);
            return Resp.ok(U.obj("review", with(rv), "reviews", list(reel, false)));
        }
        if (p.size() < 4) return Resp.err(404, "No such review route.");
        Map<String, Object> rv = null;
        for (Object o : all) if (U.str(U.map(o), "id").equals(p.get(3))) rv = U.map(o);
        if (rv == null) return Resp.err(404, "No such review.");
        if (p.size() == 4 && q.method().equals("DELETE")) {
            all.remove(rv); reel.put("reviews", all); StoreSaves.saveReel(reel);
            return Resp.ok(U.obj("reviews", list(reel, false)));
        }
        if (p.size() == 4 && q.method().equals("POST")) {
            String bad = text(body, false);
            if (bad == null) bad = pinError(reel, body);
            if (bad != null) return Resp.err(400, bad);
            if (body.containsKey("text")) rv.put("text", U.str(body, "text").strip());
            if (body.containsKey("clip")) rv.put("clip", U.str(body, "clip"));
            if (body.containsKey("name")) rv.put("name", U.str(body, "name").strip());
            if (body.containsKey("version")) rv.put("version", U.str(body, "version"));
            if (body.containsKey("at")) rv.put("at", body.get("at") == null ? null : Double.valueOf(String.valueOf(body.get("at"))));
            flags(rv, body);
            reel.put("reviews", all); StoreSaves.saveReel(reel);
            return Resp.ok(U.obj("review", with(rv), "reviews", list(reel, false)));
        }
        List<Object> comments = new ArrayList<>(U.list(rv.get("comments")));
        if (p.size() == 5 && p.get(4).equals("comments") && q.method().equals("POST")) {
            if (comments.size() >= MAX_COMMENTS) return Resp.err(400, "At most " + MAX_COMMENTS + " comments on a review.");
            String bad = text(body, true);
            if (bad != null) return Resp.err(400, bad);
            String by = U.str(body, "by").equals("owner") ? "owner" : "agent";   // the page says owner; any other caller (Auto-pilot) is the agent
            // an agent's reply is already picked up (it is the agent's own); the owner's follow-up waits for the agent
            Map<String, Object> c = U.obj("id", U.newId("rc"), "text", U.str(body, "text").strip(), "by", by, "created", U.stamp(),
                    "picked", by.equals("agent"), "picked_at", by.equals("agent") ? U.stamp() : "", "resolved", false, "resolved_at", "");
            comments.add(c); rv.put("comments", comments);
            if (by.equals("owner") && U.truthy(rv, "resolved")) { mark(rv, "resolved", false); }   // a new word from the owner reopens it
            reel.put("reviews", all); StoreSaves.saveReel(reel);
            return Resp.ok(U.obj("review", with(rv), "reviews", list(reel, false)));
        }
        if (p.size() == 6 && p.get(4).equals("comments")) {
            Map<String, Object> c = null;
            for (Object o : comments) if (U.str(U.map(o), "id").equals(p.get(5))) c = U.map(o);
            if (c == null) return Resp.err(404, "No such comment.");
            if (q.method().equals("DELETE")) { comments.remove(c); rv.put("comments", comments); }
            else if (q.method().equals("POST")) {
                String bad = text(body, false);
                if (bad != null) return Resp.err(400, bad);
                if (body.containsKey("text")) c.put("text", U.str(body, "text").strip());
                flags(c, body);
            } else return Resp.err(404, "No such review route.");
            reel.put("reviews", all); StoreSaves.saveReel(reel);
            return Resp.ok(U.obj("review", with(rv), "reviews", list(reel, false)));
        }
        return Resp.err(404, "No such review route.");
    }

    /** picked / resolved from a request: resolving also resolves the thread's comments; reopening makes it wait for the agent again. */
    private static void flags(Map<String, Object> m, Map<String, Object> body) {
        boolean review = m.containsKey("comments");
        if (body.containsKey("picked")) {
            boolean on = U.truthy(body, "picked");
            mark(m, "picked", on);
            if (review && on) for (Map<String, Object> c : U.maps(m.get("comments"))) if (!U.truthy(c, "picked")) mark(c, "picked", true);   // the agent took up the whole thread
            if (!on) { if (U.truthy(m, "resolved")) mark(m, "resolved", false); }
        }
        if (body.containsKey("resolved")) {
            boolean on = U.truthy(body, "resolved");
            mark(m, "resolved", on);
            if (on) { if (!U.truthy(m, "picked")) mark(m, "picked", true); }
            else if (!body.containsKey("picked")) mark(m, "picked", false);   // not fixed after all: the agent picks it again
            if (review) for (Map<String, Object> c : U.maps(m.get("comments"))) {
                if (on) { mark(c, "resolved", true); if (!U.truthy(c, "picked")) mark(c, "picked", true); }
                else if (!U.str(c, "by").equals("agent")) { mark(c, "resolved", false); if (!body.containsKey("picked")) mark(c, "picked", false); }
                else mark(c, "resolved", false);
            }
        }
    }

    private static Map<String, Object> with(Map<String, Object> rv) {
        Map<String, Object> m = new LinkedHashMap<>(rv);
        m.put("status", status(rv));
        return m;
    }
}
