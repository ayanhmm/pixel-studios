package pixelstudios.addons.autopilot.scenes;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: scenes and video settings (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotSceneTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("set_video_settings", "scenes", "POST", "reels/{video_id}", "video", "video_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("add_scene", "scenes", "POST", "reels/{video_id}/clips", "video", "video_id", "string", true, "prompt", "string", true),
        AutopilotTools.rt("change_scene", "scenes", "POST", "reels/{video_id}/clips/{scene_id}", "video", "video_id", "string", true, "scene_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("duplicate_scene", "scenes", "POST", "reels/{video_id}/clips/{scene_id}/duplicate", "video", "video_id", "string", true, "scene_id", "string", true),
        AutopilotTools.rt("reorder_scenes", "scenes", "POST", "reels/{video_id}/order", "video", "video_id", "string", true, "clip_ids", "array", true),
        AutopilotTools.rt("scene_template_spec", "scenes", "GET", "reels/{video_id}/clips/{scene_id}/template-spec", null, "video_id", "string", true, "scene_id", "string", true),
        AutopilotTools.rt("video_warnings", "scenes", "GET", "reels/{video_id}/warnings?only", null, "video_id", "string", true, "only", "string", false),
        AutopilotTools.rt("trim_scene_ends", "scenes", "POST", "reels/{video_id}/trim-ends", "video", "video_id", "string", true, "scenes", "array", true),
        AutopilotTools.rt("move_card_to_project", "scenes", "POST", "reels/{video_id}/to-project", "video", "video_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("set_project_settings", "scenes", "POST", "projects", "project", "id", "string", true, "fields", "object", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
