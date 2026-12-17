package pixelstudios.ai.api;

import pixelstudios.http.Response;
import java.util.Map;

/** A video's reviews: comments pinned to a time. Called under Store.LOCK; ask for what is missing before changing it. */
public interface ReviewService {
    /** The 404 when there is no such video, or null. */
    Response missingVideo(String reelId);

    /** The 404 when the video has no such review, or null. */
    Response missingReview(String reelId, String reviewId);

    /** The 404 when the review has no such comment, or null. */
    Response missingComment(String reelId, String reviewId, String commentId);

    /** The video's reviews; openOnly: those that wait for the agent. */
    Response list(String reelId, boolean openOnly);

    /** A new review: {text, clip?, at?}. */
    Response add(String reelId, Map<String, Object> body);

    /** Changes a review: {text?, clip?, at?, picked?, resolved?}. */
    Response change(String reelId, String reviewId, Map<String, Object> body);

    Response remove(String reelId, String reviewId);

    /** A new comment on a review: {text, by?}. */
    Response addComment(String reelId, String reviewId, Map<String, Object> body);

    /** Changes a comment: {text?, picked?, resolved?}. */
    Response changeComment(String reelId, String reviewId, String commentId, Map<String, Object> body);

    Response removeComment(String reelId, String reviewId, String commentId);
}
