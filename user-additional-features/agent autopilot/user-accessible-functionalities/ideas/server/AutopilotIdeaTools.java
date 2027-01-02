package pixelstudios.addons.autopilot.ideas;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: ideas (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotIdeaTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("search_ideas", "ideas", "GET", "ideas?q", null, "q", "string", true),
        AutopilotTools.rt("open_idea", "ideas", "GET", "ideas/{idea_id}", null, "idea_id", "string", true),
        AutopilotTools.rt("add_idea", "ideas", "POST", "ideas", "idea", "fields", "object", true),
        AutopilotTools.rt("change_idea", "ideas", "POST", "ideas/{idea_id}", "idea", "idea_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("idea_to_video", "ideas", "POST", "ideas/{idea_id}/to-video", "video", "idea_id", "string", true, "fields", "object", false));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
