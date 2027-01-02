package pixelstudios.addons.autopilot.templates;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: templates and blocks (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotTemplateTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("save_template", "templates", "POST", "templates", "template", "fields", "object", true),
        AutopilotTools.rt("save_block", "templates", "POST", "templates/blocks", "block", "fields", "object", true),
        AutopilotTools.rt("tag_template", "templates", "POST", "templates/tags", null, "id", "string", true, "tags", "array", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
