package pixelstudios.addons.autopilot.voices;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: voices and the voice studio (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotVoiceTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("make_scene_voice", "voices", "Made the voice of a scene in", "Make a scene's voice on this Mac's voice model from its narration: {style?, language?, voice?, model?, pick? (a voice card)}. connection_notes (kind audio) says what each voice sounds like.", "POST", "reels/{video_id}/clips/{scene_id}/voice", "video", "video_id", "string", "The video's id", true, "scene_id", "string", "The scene's (clip's) id", true, "fields", "object", "Voice settings (all optional)", false),
        AutopilotTools.rt("retime_scene_voice", "voices", "Timed again the voice of a scene in", "Time a scene voice's words again.", "POST", "reels/{video_id}/clips/{scene_id}/voice/retime", "video", "video_id", "string", "The video's id", true, "scene_id", "string", "The scene's (clip's) id", true),
        AutopilotTools.rt("set_voice_pieces", "voices", "Set the voice pieces of a scene in", "A scene's voice pieces after its voice (≤ 5): {pieces: [{audio, start: after | a moment, offset?, text?}]}.", "POST", "reels/{video_id}/clips/{scene_id}/voice-more", "video", "video_id", "string", "The video's id", true, "scene_id", "string", "The scene's (clip's) id", true, "fields", "object", "{pieces}", true),
        AutopilotTools.rt("speak_voice_piece", "voices", "Spoke a voice piece for", "Speak words on the voice model with the scene's voice card (or pick) and save them as an audio for a voice piece.", "POST", "reels/{video_id}/clips/{scene_id}/voice-more/speak", "video", "video_id", "string", "The video's id", true, "scene_id", "string", "The scene's (clip's) id", true, "text", "string", "The words", true, "pick", "string", "A voice card id", false, "direction", "string", "How to say it (at most 300 characters), for a voice model that takes written directions; others leave it out", false),
        AutopilotTools.rt("dialogue_deliveries", "voices", "Read the dialogue deliveries", "The dialogue deliveries (Catalog → Audio → Dialogue delivery): the ways of saying a line that a scene's or a line's emotion names. Each: {id, name, description (how it is said), speed, pitch, volume, reverb, pause, tags, builtin}.", "GET", "deliveries", null),
        AutopilotTools.rt("save_delivery", "voices", "Saved the dialogue delivery", "Make or change a dialogue delivery in the Catalog: {id? (one of the owner's own; built-in ones can't be changed, copy them under a new name), name, description (≤ 300 characters: the feeling, then pitch, pace and loudness in concrete words, 2–3 short sentences; no age or gender, the voice card says those; for any line, so no particular words), speed 0.5–2, pitch -6–6, volume -12–12 dB, reverb 0–1, pause 0–3 s, tags}. For one project or video only, send emotions {name: {what differs}} with set_project_settings or set_video_settings instead.", "POST", "deliveries", null, "fields", "object", "The delivery", true),
        AutopilotTools.rt("voice_presets", "voices", "Read the voice presets", "The owner's own voice presets (voice studio's Voice and Clean settings).", "GET", "voice-studio/voices", null),
        AutopilotTools.rt("save_voice_preset", "voices", "Saved the voice preset", "Make or change a voice preset {id?, name, clean?, voice?}.", "POST", "voice-studio/voices", null, "fields", "object", "The preset", true),
        AutopilotTools.rt("voice_studio_preview", "voices", "Tried voice effects", "Render a voice-studio plan as a preview: {plan: {pieces: [{audio, from?, to?, gap?, volume?}], clean: {...}, voice: {pitch, speed, echo, ...}}}. Guide: local-models.md.", "POST", "voice-studio/render", null, "fields", "object", "{plan}", true),
        AutopilotTools.rt("voice_studio_save", "voices", "Saved a voice from the voice studio", "Save a voice-studio plan into Catalog → Audios, and optionally as a scene's voice: {plan, name, tags, reel?, clip?}.", "POST", "voice-studio/save", "audio", "fields", "object", "{plan, name, tags, reel?, clip?}", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
