package pixelstudios.addons.autopilot.instructions;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: changing instructions, styles and guides (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotInstructionTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("save_instruction", "instructions", "POST", "instructions", "instruction", "fields", "object", true),
        AutopilotTools.rt("save_style", "instructions", "POST", "styles", "style", "fields", "object", true),
        AutopilotTools.rt("save_guide", "instructions", "POST", "guides", "guide", "fields", "object", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
