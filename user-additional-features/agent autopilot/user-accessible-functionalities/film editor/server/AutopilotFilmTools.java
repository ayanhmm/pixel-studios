package pixelstudios.addons.autopilot.filmeditor;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: film editor (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotFilmTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("open_edit", "film", "GET", "film-editor/reel/{video_id}", null, "video_id", "string", true),
        AutopilotTools.rt("save_edit", "film", "POST", "film-editor/reel/{video_id}", "video", "video_id", "string", true, "doc", "object", true),
        AutopilotTools.rt("render_edit", "film", "POST", "film-editor/reel/{video_id}/export", "video", "video_id", "string", true),
        AutopilotTools.rt("use_edit", "film", "POST", "film-editor/reel/{video_id}/use", "video", "video_id", "string", true, "edited", "boolean", true),
        AutopilotTools.rt("save_edit_version", "film", "POST", "film-editor/reel/{video_id}/save", "video", "video_id", "string", true, "name", "string", false),
        AutopilotTools.rt("edit_progress", "film", "GET", "film-editor/progress/{key}", null, "key", "string", true),
        AutopilotTools.rt("film_projects", "film", "GET", "film-editor/projects", null),
        AutopilotTools.rt("new_film_project", "film", "POST", "film-editor/projects", "film project", "name", "string", true, "ratio", "string", true),
        AutopilotTools.rt("open_film_project", "film", "GET", "film-editor/projects/{film_project_id}", null, "film_project_id", "string", true),
        AutopilotTools.rt("save_film_project", "film", "POST", "film-editor/projects/{film_project_id}", "film project", "film_project_id", "string", true, "doc", "object", true),
        AutopilotTools.rt("render_film_project", "film", "POST", "film-editor/projects/{film_project_id}/export", "film project", "film_project_id", "string", true),
        AutopilotTools.rt("film_frame", "film", "POST", "film-editor/frame", null, "fields", "object", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
