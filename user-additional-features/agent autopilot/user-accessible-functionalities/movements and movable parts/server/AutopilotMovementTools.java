package pixelstudios.addons.autopilot.movements;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: movements and movable parts (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotMovementTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("list_movements", "movements", "GET", "movements", null),
        AutopilotTools.rt("save_movement", "movements", "POST", "movements", "movement", "fields", "object", true),
        AutopilotTools.rt("list_aspects", "movements", "GET", "aspects", null),
        AutopilotTools.rt("save_aspect", "movements", "POST", "aspects", "aspect", "fields", "object", true),
        AutopilotTools.rt("set_picture_movements", "movements", "POST", "images/{image_id}", "image", "image_id", "string", true, "moves", "object", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
