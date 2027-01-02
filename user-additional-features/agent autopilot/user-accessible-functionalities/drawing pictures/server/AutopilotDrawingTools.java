package pixelstudios.addons.autopilot.drawing;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: drawing pictures (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotDrawingTools extends AutopilotTools.RoutePart {
    /** compose_from_shapes' pieces, field by field: colours as short texts, which every model can fill in. */
    private static final java.util.Map<String, Object> PIECES = AutopilotTools.listOf("pack", "string", true, "category", "string", true, "shape", "string", true,
            "colors", "array", false,
            "move", java.util.Map.of("type", "object", "properties", java.util.Map.of("x", java.util.Map.of("type", "number"), "y", java.util.Map.of("type", "number"), "scale", java.util.Map.of("type", "number"))), false);

    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("read_drawing", "drawing", "SVG", "images/{image_id}", null, "image_id", "string", true, "variant", "string", false),
        AutopilotTools.rt("drawing_shapes", "drawing", "GET", "drawing-desk/packs/index?pack", null, "pack", "string", false),
        AutopilotTools.rt("get_shapes", "drawing", "GET", "drawing-desk/shapes?pack,category,names", null, "pack", "string", true, "category", "string", true, "names", "string", true),
        AutopilotTools.rt("compose_from_shapes", "drawing", "POST", "drawing-desk/compose", "image", "name", "string", true, "kind", "string", true, "pieces", PIECES, true, "skin", "string", false, "jointed", "boolean", false, "description", "string", true, "tags", "array", true, "aliases", "array", false, "image_id", "string", false, "new_anyway", "boolean", false),
        AutopilotTools.rt("draw_picture", "drawing", "POST", "images/code", "image", "name", "string", true, "svg", "string", true, "description", "string", true, "tags", "array", true, "aliases", "array", false, "new_anyway", "boolean", false),
        AutopilotTools.rt("change_drawing", "drawing", "POST", "images/{image_id}/svg", "image", "image_id", "string", true, "svg", "string", false, "undo", "boolean", false),
        AutopilotTools.rt("crop_picture", "drawing", "POST", "images/{image_id}/crop", "image", "image_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("add_variant", "drawing", "POST", "images/{image_id}/variants", "image", "image_id", "string", true, "name", "string", true, "svg", "string", true),
        AutopilotTools.rt("change_variant", "drawing", "POST", "images/{image_id}/variants/{variant_id}", "image", "image_id", "string", true, "variant_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("default_variant", "drawing", "POST", "images/{image_id}/variants/{variant_id}/default", "image", "image_id", "string", true, "variant_id", "string", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
