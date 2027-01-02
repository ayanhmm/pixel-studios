package pixelstudios.addons.autopilot.publishing;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: publishing (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotPublishTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("set_instagram_caption", "publishing", "POST", "reels/{video_id}/publish/instagram/{account_id}", "video", "video_id", "string", true, "account_id", "string", true, "caption", "string", true),
        AutopilotTools.rt("set_youtube_details", "publishing", "POST", "reels/{video_id}/publish/youtube/{account_id}", "video", "video_id", "string", true, "account_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("post_video", "publishing", "POST", "reels/{video_id}/publish/{platform}/{account_id}/upload", "video", "video_id", "string", true, "platform", "string", true, "account_id", "string", true),
        AutopilotTools.rt("mark_posted", "publishing", "POST", "reels/{video_id}/publish/{platform}/{account_id}/mark", "video", "video_id", "string", true, "platform", "string", true, "account_id", "string", true, "posted", "boolean", true, "url", "string", false),
        AutopilotTools.rt("fetch_stats", "publishing", "POST", "publish/{platform}/stats", null, "platform", "string", true),
        AutopilotTools.rt("save_caption", "publishing", "POST", "library", null, "fields", "object", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
