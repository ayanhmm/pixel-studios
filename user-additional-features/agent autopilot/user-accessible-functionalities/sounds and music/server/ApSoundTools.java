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
        ApTools.rt("music_moods", "sounds", "Read the music moods", "The music-bed moods (calm, tense, epic, playful, devotional) with their key, tempo and instruments, and the limits: tempo 40–160, length 5–120 s, instruments tanpura, pad, flute, tabla, bass, piano. Needs the voice studio add-on.", "GET", "voice-studio/music/moods", null),
        ApTools.rt("render_music_bed", "sounds", "Tried a music bed", "Make a music bed as a preview, on this Mac: {settings: {mood?, key?, tempo?, length?, instruments?, seed?}} → {url, duration, settings}. What's left out comes from the mood; the same settings (with the seed given back) make the same track. Best as slow drone and pad beds (calm, devotional). Nothing is saved: use save_music_bed.", "POST", "voice-studio/music/render", null, "settings", "object", "The settings", true),
        ApTools.rt("save_music_bed", "sounds", "Saved a music bed", "Save a music bed into Catalog → Audios (kind music): {settings, name (≤ 80), tags?}. Use its id as a video's music: background_music {track: <audio id>, volume 0.03–0.09} in the script JSON. Keep it under the voice.", "POST", "voice-studio/music/save", "audio", "settings", "object", "The settings (as render_music_bed)", true, "name", "string", "The bed's name", true, "tags", "array", "Tags", false),
        ApTools.rt("set_project_sounds", "sounds", "Set the sounds of project", "Components → Audio: the sounds a project uses (audio ids).", "POST", "projects", "project", "id", "string", "The project's id", true, "audios", "array", "Audio ids", true));
    @Override List<ApTools.RouteTool> routes() { return ROUTES; }
}
