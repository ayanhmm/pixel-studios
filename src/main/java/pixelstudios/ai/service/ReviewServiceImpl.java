package pixelstudios.ai.service;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.ai.Reviews;
import pixelstudios.ai.api.ReviewService;
import pixelstudios.ai.validation.ReviewValidator;
import pixelstudios.http.Resp;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Adding, changing and removing a video's reviews and their comments. */
public final class ReviewServiceImpl implements ReviewService {
    private static Map<String, Object> reel(String reelId) { return Store.REELS.get(reelId); }

    /** A copy of the video's list of reviews; the reviews in it are the video's own. */
    private static List<Object> all(Map<String, Object> reel) { return new ArrayList<>(U.list(reel.get(AiKeys.REVIEWS))); }

    private static Map<String, Object> byId(List<Object> list, String id) {
        Map<String, Object> found = null;
        for (Object o : list) if (U.str(U.map(o), Keys.ID).equals(id)) found = U.map(o);
        return found;
    }

    @Override public Resp missingVideo(String reelId) {
        return reel(reelId) == null ? Resp.err(404, "No such video.") : null;
    }

    @Override public Resp missingReview(String reelId, String reviewId) {
        return byId(all(reel(reelId)), reviewId) == null ? Resp.err(404, "No such review.") : null;
    }

    @Override public Resp missingComment(String reelId, String reviewId, String commentId) {
        Map<String, Object> rv = byId(all(reel(reelId)), reviewId);
        return byId(new ArrayList<>(U.list(rv.get(Keys.COMMENTS))), commentId) == null ? Resp.err(404, "No such comment.") : null;
    }

    @Override public Resp list(String reelId, boolean openOnly) {
        return Resp.ok(U.obj(AiKeys.REVIEWS, Reviews.list(reel(reelId), openOnly)));
    }

    @Override public Resp add(String reelId, Map<String, Object> body) {
        Map<String, Object> reel = reel(reelId);
        List<Object> all = all(reel);
        if (all.size() >= Reviews.MAX_REVIEWS) return Resp.err(400, "At most " + Reviews.MAX_REVIEWS + " reviews on a video: resolve and delete some.");
        String bad = ReviewValidator.text(body, true);
        if (bad == null) bad = ReviewValidator.pinError(reel, body);
        if (bad != null) return Resp.err(400, bad);
        Map<String, Object> rv = U.obj(Keys.ID, U.newId("rv"), Keys.NAME, U.str(body, Keys.NAME).strip(), Keys.VERSION, U.str(body, Keys.VERSION), Keys.CLIP, U.str(body, Keys.CLIP), Keys.AT, body.get(Keys.AT) == null ? null : Double.valueOf(String.valueOf(body.get(Keys.AT))),
                Keys.TEXT, U.str(body, Keys.TEXT).strip(), Keys.CREATED, U.stamp(), Keys.PICKED, false, AiKeys.PICKED_AT, "", AiKeys.RESOLVED, false, AiKeys.RESOLVED_AT, "", Keys.COMMENTS, new ArrayList<>());
        all.add(rv);
        return saved(reel, all, rv);
    }

    @Override public Resp remove(String reelId, String reviewId) {
        Map<String, Object> reel = reel(reelId);
        List<Object> all = all(reel);
        all.remove(byId(all, reviewId)); reel.put(AiKeys.REVIEWS, all); StoreSaves.saveReel(reel);
        return Resp.ok(U.obj(AiKeys.REVIEWS, Reviews.list(reel, false)));
    }

    @Override public Resp change(String reelId, String reviewId, Map<String, Object> body) {
        Map<String, Object> reel = reel(reelId);
        List<Object> all = all(reel);
        Map<String, Object> rv = byId(all, reviewId);
        String bad = ReviewValidator.text(body, false);
        if (bad == null) bad = ReviewValidator.pinError(reel, body);
        if (bad != null) return Resp.err(400, bad);
        if (body.containsKey(Keys.TEXT)) rv.put(Keys.TEXT, U.str(body, Keys.TEXT).strip());
        if (body.containsKey(Keys.CLIP)) rv.put(Keys.CLIP, U.str(body, Keys.CLIP));
        if (body.containsKey(Keys.NAME)) rv.put(Keys.NAME, U.str(body, Keys.NAME).strip());
        if (body.containsKey(Keys.VERSION)) rv.put(Keys.VERSION, U.str(body, Keys.VERSION));
        if (body.containsKey(Keys.AT)) rv.put(Keys.AT, body.get(Keys.AT) == null ? null : Double.valueOf(String.valueOf(body.get(Keys.AT))));
        Reviews.flags(rv, body);
        return saved(reel, all, rv);
    }

    @Override public Resp addComment(String reelId, String reviewId, Map<String, Object> body) {
        Map<String, Object> reel = reel(reelId);
        List<Object> all = all(reel);
        Map<String, Object> rv = byId(all, reviewId);
        List<Object> comments = new ArrayList<>(U.list(rv.get(Keys.COMMENTS)));
        if (comments.size() >= Reviews.MAX_COMMENTS) return Resp.err(400, "At most " + Reviews.MAX_COMMENTS + " comments on a review.");
        String bad = ReviewValidator.text(body, true);
        if (bad != null) return Resp.err(400, bad);
        String by = U.str(body, Keys.BY).equals("owner") ? "owner" : "agent";   // the page says owner; any other caller (Auto-pilot) is the agent
        // an agent's reply is already picked up (it is the agent's own); the owner's follow-up waits for the agent
        Map<String, Object> c = U.obj(Keys.ID, U.newId("rc"), Keys.TEXT, U.str(body, Keys.TEXT).strip(), Keys.BY, by, Keys.CREATED, U.stamp(),
                Keys.PICKED, by.equals("agent"), AiKeys.PICKED_AT, by.equals("agent") ? U.stamp() : "", AiKeys.RESOLVED, false, AiKeys.RESOLVED_AT, "");
        comments.add(c); rv.put(Keys.COMMENTS, comments);
        if (by.equals("owner") && U.truthy(rv, AiKeys.RESOLVED)) { Reviews.mark(rv, "resolved", false); }   // a new word from the owner reopens it
        return saved(reel, all, rv);
    }

    @Override public Resp removeComment(String reelId, String reviewId, String commentId) {
        Map<String, Object> reel = reel(reelId);
        List<Object> all = all(reel);
        Map<String, Object> rv = byId(all, reviewId);
        List<Object> comments = new ArrayList<>(U.list(rv.get(Keys.COMMENTS)));
        comments.remove(byId(comments, commentId)); rv.put(Keys.COMMENTS, comments);
        return saved(reel, all, rv);
    }

    @Override public Resp changeComment(String reelId, String reviewId, String commentId, Map<String, Object> body) {
        Map<String, Object> reel = reel(reelId);
        List<Object> all = all(reel);
        Map<String, Object> rv = byId(all, reviewId);
        Map<String, Object> c = byId(new ArrayList<>(U.list(rv.get(Keys.COMMENTS))), commentId);
        String bad = ReviewValidator.text(body, false);
        if (bad != null) return Resp.err(400, bad);
        if (body.containsKey(Keys.TEXT)) c.put(Keys.TEXT, U.str(body, Keys.TEXT).strip());
        Reviews.flags(c, body);
        return saved(reel, all, rv);
    }

    /** Saves the video with its reviews, and answers with the one changed and the whole list. */
    private static Resp saved(Map<String, Object> reel, List<Object> all, Map<String, Object> rv) {
        reel.put(AiKeys.REVIEWS, all); StoreSaves.saveReel(reel);
        return Resp.ok(U.obj(AiKeys.REVIEW, Reviews.with(rv), AiKeys.REVIEWS, Reviews.list(reel, false)));
    }
}
