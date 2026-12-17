package pixelstudios.addons.autopilot.watermarks;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: watermarks (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotWatermarkTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("save_watermark", "watermarks", "Saved the watermark", "Make or change a watermark: {id?, name, kind: text|picture, text?, color?, font?, style?, folder?, place?, places?}. Put it on a project or video with its brand setting.", "POST", "watermarks", "watermark", "fields", "object", "The watermark", true),
        AutopilotTools.rt("watermark_folder", "watermarks", "Saved the watermark folder", "Add a watermark folder {name}, or rename {name, from}.", "POST", "watermarks/folders", null, "name", "string", "Its name", true, "from", "string", "The old name, to rename", false),
        AutopilotTools.rt("watermark_from_picture", "watermarks", "Gave a watermark a picture", "Use a Catalog picture as a picture watermark's image.", "POST", "watermarks/{watermark_id}/image?@from_image", "watermark", "watermark_id", "string", "The watermark's id", true, "from_image", "string", "The Catalog picture's id", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
