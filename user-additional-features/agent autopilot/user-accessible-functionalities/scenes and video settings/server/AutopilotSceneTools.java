package pixelstudios.addons.autopilot.scenes;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: scenes and video settings (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotSceneTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("set_video_settings", "scenes", "Changed the settings of", "Change a video's settings: title, script, stage, crop, brand (watermarks), language, voice, subtitles, template, music_mood, maker, camera (null = the project's). Guide: api.md (POST /reels/<rid>).", "POST", "reels/{video_id}", "video", "video_id", "string", "The video's id", true, "fields", "object", "The fields to change", true),
        AutopilotTools.rt("add_scene", "scenes", "Added a scene to", "Add a scene (clip) at the end of a video.", "POST", "reels/{video_id}/clips", "video", "video_id", "string", "The video's id", true, "prompt", "string", "What the scene shows", true),
        AutopilotTools.rt("change_scene", "scenes", "Changed a scene of", "Change one scene: prompt, name, description, narration, on_screen_text, camera, length, maker, crop, brand, template, cast, images (place, characters, things take the video's card ids, s-…; a card's name or a Catalog picture's id or name is turned into its card id; with layers, morphs, variants), sfx, elements, bg, voice_pick… (null takes a field away). Guides: video-json.md, templates.md.", "POST", "reels/{video_id}/clips/{scene_id}", "video", "video_id", "string", "The video's id", true, "scene_id", "string", "The scene's (clip's) id", true, "fields", "object", "The scene's fields to change", true),
        AutopilotTools.rt("duplicate_scene", "scenes", "Copied a scene of", "A copy of a scene right after it.", "POST", "reels/{video_id}/clips/{scene_id}/duplicate", "video", "video_id", "string", "The video's id", true, "scene_id", "string", "The scene's (clip's) id", true),
        AutopilotTools.rt("reorder_scenes", "scenes", "Reordered the scenes of", "Put a video's scenes in a new order (list every scene id once).", "POST", "reels/{video_id}/order", "video", "video_id", "string", "The video's id", true, "clip_ids", "array", "Every scene id, in the new order", true),
        AutopilotTools.rt("scene_template_spec", "scenes", "Read what this scene's template draws:", "Exactly what a scene's template will draw: frame, needs, notes, cast, slots and the scene's pictures. Read before changing a scene's cast or template settings.", "GET", "reels/{video_id}/clips/{scene_id}/template-spec", null, "video_id", "string", "The video's id", true, "scene_id", "string", "The scene's (clip's) id", true),
        AutopilotTools.rt("video_warnings", "scenes", "Read the warnings of", "A video's warnings that need no drawing, all of them, as the studio computes them: Left out and Missing pictures (MUST FIX: the video would come out without something), Not the video's own, Voice, Camera, and the whole video's Cover (no cover, no covers). The save and edit tools already add the lines for what they changed; use this after a build or when a long list was cut. only: \"video\" = only the whole video's.", "GET", "reels/{video_id}/warnings?only", null, "video_id", "string", "The video's id", true, "only", "string", "video: only the whole video's warnings", false),
        AutopilotTools.rt("move_card_to_project", "scenes", "Moved a card into its project:", "Move one of a video's own cards (images, videos or elements) into its project so every video can use it.", "POST", "reels/{video_id}/to-project", "video", "video_id", "string", "The video's id", true, "fields", "object", "{kind: images|videos|elements, id or index, clash?: use|both}", true),
        AutopilotTools.rt("set_project_settings", "scenes", "Changed the project", "Change a project's settings: name, topic, description, clip_length, format, voice, template, brand (watermarks), styles (Creation style picks), audios… Send its id.", "POST", "projects", "project", "id", "string", "The project's id", true, "fields", "object", "The fields to change", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
