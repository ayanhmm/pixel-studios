package pixelstudios.addons.autopilot.instructions;

import pixelstudios.addons.autopilot.tools.ApTools;
import java.util.List;

/**
 * Auto-pilot: changing instructions, styles and guides (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (ApTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class ApInstructionTools extends ApTools.RoutePart {
    static final List<ApTools.RouteTool> ROUTES = List.of(
        ApTools.rt("save_instruction", "instructions", "Saved the instruction", "Add or change a User's instruction card: {id?, title, text, group?, topic?, project?, on?}.", "POST", "instructions", "instruction", "fields", "object", "The card", true),
        ApTools.rt("save_style", "instructions", "Saved the Creation style", "Add or change a Creation style card: {id?, header, title, text, by}.", "POST", "styles", "style", "fields", "object", "The card", true),
        ApTools.rt("save_guide", "instructions", "Saved the guide", "Add or change one of your guides: {id?, title, text, group?, when?}.", "POST", "guides", "guide", "fields", "object", "The guide", true));
    @Override public List<ApTools.RouteTool> routes() { return ROUTES; }
}
