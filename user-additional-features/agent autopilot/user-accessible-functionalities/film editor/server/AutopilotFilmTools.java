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
        AutopilotTools.rt("open_edit", "film", "Opened the edit of", "A video's edit: {doc (tracks, cuts, overlays), scenes, saved, …}. Guide: api.md → film editor.", "GET", "film-editor/reel/{video_id}", null, "video_id", "string", "The video's id", true),
        AutopilotTools.rt("save_edit", "film", "Saved the edit of", "Save a video's edit list {doc}.", "POST", "film-editor/reel/{video_id}", "video", "video_id", "string", "The video's id", true, "doc", "object", "The edit list", true),
        AutopilotTools.rt("render_edit", "film", "Rendered the edit of", "Render a video's edit as a video.", "POST", "film-editor/reel/{video_id}/export", "video", "video_id", "string", "The video's id", true),
        AutopilotTools.rt("use_edit", "film", "Chose which cut to use for", "Use the edited cut (edited: true) or the compiled one as the video's final.", "POST", "film-editor/reel/{video_id}/use", "video", "video_id", "string", "The video's id", true, "edited", "boolean", "Use the edit", true),
        AutopilotTools.rt("save_edit_version", "film", "Saved a version of the edit of", "Save the edit as a version of its own.", "POST", "film-editor/reel/{video_id}/save", "video", "video_id", "string", "The video's id", true, "name", "string", "Its name", false),
        AutopilotTools.rt("edit_progress", "film", "Checked the film editor's progress", "How a film-editor job goes (key: reel:<id> or project:<id>).", "GET", "film-editor/progress/{key}", null, "key", "string", "reel:<id> or project:<id>", true),
        AutopilotTools.rt("film_projects", "film", "Read the film editor's projects", "The film editor's own projects.", "GET", "film-editor/projects", null),
        AutopilotTools.rt("new_film_project", "film", "Made the film project", "A new film editor project {name, ratio: vertical|landscape|square|portrait}.", "POST", "film-editor/projects", "film project", "name", "string", "Its name", true, "ratio", "string", "vertical, landscape, square or portrait", true),
        AutopilotTools.rt("open_film_project", "film", "Opened the film project", "One film editor project.", "GET", "film-editor/projects/{film_project_id}", null, "film_project_id", "string", "Its id (fp-…)", true),
        AutopilotTools.rt("save_film_project", "film", "Saved the film project", "Save a film editor project's doc.", "POST", "film-editor/projects/{film_project_id}", "film project", "film_project_id", "string", "Its id", true, "doc", "object", "The edit list", true),
        AutopilotTools.rt("render_film_project", "film", "Rendered the film project", "Render a film editor project as a video.", "POST", "film-editor/projects/{film_project_id}/export", "film project", "film_project_id", "string", "Its id", true),
        AutopilotTools.rt("film_frame", "film", "Looked at a frame", "One frame of the edit as a picture (to check it).", "POST", "film-editor/frame", null, "fields", "object", "What the guide says it takes", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
