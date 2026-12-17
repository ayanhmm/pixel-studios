package pixelstudios.addons.autopilot.reviews;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: reviews (2026-12-09, owner: "Review mode: leave comments pinned to a time on the video or its clips. Auto-pilot
 * can be told to fix all open comments ... once the agent fixes something it marks 'picked by agent', and once the user
 * approves, he marks 'resolved', so the agent will not pick that issue on the next pass").
 * One of Auto-pilot's groups of tools. The agent reads the open reviews, fixes each with the other tools (change_scene,
 * update_video, drawings…), then calls pick_review with a note saying what it did. It never marks a review resolved:
 * that is the owner's. An owner's follow-up comment in the same thread opens it for the agent again.
 */
public final class AutopilotReviewTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("list_reviews", "reviews", "Read the reviews of", "The owner's review comments on a video: each {id, clip (a scene's id, \"\" = the whole video), at (seconds into that scene, or into the final video; null = no time), text, status, comments: [{id, text, by owner|agent, picked, resolved}]}. status open = the agent has not picked it up (or the owner added a new comment) - these are the ones to fix; picked = the agent did it, waiting for the owner; resolved = done, never touch. By default only the open ones.", "GET", "reels/{video_id}/reviews?open", null, "video_id", "string", "The video's id", true, "open", "string", "1 for only the open ones (the default), 0 for every review", false));

    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }

    static final AutopilotTools.Tool PICK = new AutopilotTools.Tool("pick_review", "reviews",
        "Mark a review (or a comment in it) as picked by the agent, after you fixed it, with a note saying what you did and where (it is added to the thread as your comment, so the owner can check it). Only the owner marks a review resolved: never try to. If the owner then adds another comment in the thread, it is open again: fix it the same way.",
        AutopilotTools.schema("video_id", "string", "The video's id", true, "review_id", "string", "The review's id", true, "note", "string", "What you changed, in a sentence or two (≤ 500)", true));
    static final AutopilotTools.Tool COMMENT = new AutopilotTools.Tool("comment_on_review", "reviews",
        "Add your comment to a review's thread (a question to the owner, or what you found), without marking it picked.",
        AutopilotTools.schema("video_id", "string", "The video's id", true, "review_id", "string", "The review's id", true, "text", "string", "Your comment (≤ 500)", true));

    @Override public List<AutopilotTools.Tool> tools() { List<AutopilotTools.Tool> l = new java.util.ArrayList<>(super.tools()); l.add(PICK); l.add(COMMENT); return l; }

    @Override public String summary(String name, Map<String, Object> a) {
        return switch (name) {
            case "pick_review" -> "Marked a review as picked by the agent";
            case "comment_on_review" -> "Commented on a review";
            default -> super.summary(name, a);
        };
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        if (!name.equals("pick_review") && !name.equals("comment_on_review")) {
            if (name.equals("list_reviews") && "0".equals(Util.str(a, Keys.OPEN))) a.put(Keys.OPEN, "");
            else if (name.equals("list_reviews")) a.put(Keys.OPEN, "1");
            return super.run(ctx, name, a);
        }
        String vid = Util.str(a, Keys.VIDEO_ID), rid = Util.str(a, AutopilotKeys.REVIEW_ID), text = Util.str(a, name.equals("pick_review") ? "note" : "text").strip();
        if (text.isEmpty() || text.length() > 500) return AutopilotTools.Out.err("Write it in 1–500 characters.");
        Response c = AutopilotTools.api("POST", Util.obj(Keys.TEXT, text, Keys.BY, "agent"), "reels", vid, "reviews", rid, "comments");
        if (c.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(c));
        if (name.equals("comment_on_review")) return AutopilotTools.Out.ok("Commented.");
        Response p = AutopilotTools.api("POST", Util.obj(Keys.PICKED, true), "reels", vid, "reviews", rid);
        if (p.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(p));
        return AutopilotTools.Out.ok("Marked as picked by the agent, with your note in its thread. The owner marks it resolved when they are happy.");
    }
}
