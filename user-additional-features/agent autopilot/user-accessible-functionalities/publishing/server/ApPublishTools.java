package pixelstudios.addons.autopilot.publishing;

import pixelstudios.addons.autopilot.tools.ApTools;
import java.util.List;

/**
 * Auto-pilot: publishing (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (ApTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class ApPublishTools extends ApTools.RoutePart {
    static final List<ApTools.RouteTool> ROUTES = List.of(
        ApTools.rt("set_instagram_caption", "publishing", "Set the Instagram caption of", "A video's Instagram caption for one account.", "POST", "reels/{video_id}/publish/instagram/{account_id}", "video", "video_id", "string", "The video's id", true, "account_id", "string", "The account", true, "caption", "string", "The caption", true),
        ApTools.rt("set_youtube_details", "publishing", "Set the YouTube details of", "A video's YouTube details: {title?, description?, tags?, privacy?, category?, made_for_kids?, synthetic?}.", "POST", "reels/{video_id}/publish/youtube/{account_id}", "video", "video_id", "string", "The video's id", true, "account_id", "string", "The account", true, "fields", "object", "The details", true),
        ApTools.rt("post_video", "publishing", "Posted", "Upload a built video to a linked account (platform: instagram or youtube).", "POST", "reels/{video_id}/publish/{platform}/{account_id}/upload", "video", "video_id", "string", "The video's id", true, "platform", "string", "instagram or youtube", true, "account_id", "string", "The account", true),
        ApTools.rt("mark_posted", "publishing", "Marked as posted", "Mark a video as posted there by hand {posted, url?}.", "POST", "reels/{video_id}/publish/{platform}/{account_id}/mark", "video", "video_id", "string", "The video's id", true, "platform", "string", "instagram or youtube", true, "account_id", "string", "The account", true, "posted", "boolean", "Posted or not", true, "url", "string", "Its address", false),
        ApTools.rt("fetch_stats", "publishing", "Fetched the numbers for", "Fetch the numbers for everything posted on a platform.", "POST", "publish/{platform}/stats", null, "platform", "string", "instagram or youtube", true),
        ApTools.rt("save_caption", "publishing", "Saved the caption card", "Captions & hashtags: {id?, kind: caption|hashtags, name, text, tags?}.", "POST", "library", null, "fields", "object", "The card", true));
    @Override public List<ApTools.RouteTool> routes() { return ROUTES; }
}
