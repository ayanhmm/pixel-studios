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
        AutopilotTools.rt("save_template", "templates", "Saved the template", "Make a template ({from?, name, note?, slots: {layout, background, character, things, big_text, captions, camera, transition, sound}, settings?}) or change one of yours ({id, …}: also cast, needs_own, instructions_own, sfx, elements, video_style (a whole look for its scenes; none = no style) and video_style_settings: ids and settings in studio_resources, preview: {place: a picture's id (a 3D scene plays), text, narration} = what its own preview shows; scenes never use it). Guide: templates.md.", "POST", "templates", "template", "fields", "object", "The template", true),
        AutopilotTools.rt("save_block", "templates", "Saved the block", "Make a block as a copy of another with its own values ({from, name, note?, values?}), change one of yours ({id, …}), or give it a movement of its own ({id, custom: {keyframes, duration, …}}). Guide: templates.md.", "POST", "templates/blocks", "block", "fields", "object", "The block", true),
        AutopilotTools.rt("tag_template", "templates", "Tagged", "Your own tags on a template or block.", "POST", "templates/tags", null, "id", "string", "Template or block id", true, "tags", "array", "Tags (≤ 12)", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
