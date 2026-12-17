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
        AutopilotTools.rt("list_movements", "movements", "Read the movements", "Every movement (built-in and yours) with its steps.", "GET", "movements", null),
        AutopilotTools.rt("save_movement", "movements", "Saved the movement", "Make or change a movement: {id?, from?, name, description?, tags?, steps: [{name?, part, kind, amount?, speed?, mirror?}], when?} or {id, variants}. Guide: media.md.", "POST", "movements", "movement", "fields", "object", "The movement", true),
        AutopilotTools.rt("list_aspects", "movements", "Read the movable aspects", "The named movable parts drawings may have (Catalog → Templates → Movable aspects).", "GET", "aspects", null),
        AutopilotTools.rt("save_aspect", "movements", "Saved the movable aspect", "Make or change a movable aspect: {id, name, description?, tags, pivot?, positions?}.", "POST", "aspects", "aspect", "fields", "object", "The aspect", true),
        AutopilotTools.rt("set_picture_movements", "movements", "Set the movements of", "A rigged picture's Movements (moves; null clears). Guide: media.md → Rigged pictures.", "POST", "images/{image_id}", "image", "image_id", "string", "The Catalog picture's id", true, "moves", "object", "The movements", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
