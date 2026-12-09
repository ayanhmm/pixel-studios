package pixelstudios;

import java.util.List;

/**
 * Auto-pilot: sounds and music (2026-12-09, Ayan: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (ApTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class ApSoundTools extends ApTools.RoutePart {
    static final List<ApTools.RouteTool> ROUTES = List.of(
        ApTools.rt("search_open_sounds", "sounds", "Searched Openverse sounds for", "Search Openverse for music or sound effects.", "GET", "openverse/search?q,category,length,page", null, "q", "string", "Words", true, "category", "string", "music or sound_effect", false, "length", "string", "short, medium or long", false, "page", "string", "Page", false),
        ApTools.rt("save_open_sound", "sounds", "Saved an Openverse sound", "Save an Openverse file into Catalog → Audios: {id, kind?: music|effect|voice, allow?}.", "POST", "openverse/save", "audio", "id", "string", "The Openverse id", true, "fields", "object", "{kind?, allow?}", false),
        ApTools.rt("set_project_sounds", "sounds", "Set the sounds of project", "Components → Audio: the sounds a project uses (audio ids).", "POST", "projects", "project", "id", "string", "The project's id", true, "audios", "array", "Audio ids", true));
    @Override List<ApTools.RouteTool> routes() { return ROUTES; }
}
