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
        AutopilotTools.rt("make_scene_voice", "voices", "POST", "reels/{video_id}/clips/{scene_id}/voice", "video", "video_id", "string", true, "scene_id", "string", true, "fields", "object", false),
        AutopilotTools.rt("retime_scene_voice", "voices", "POST", "reels/{video_id}/clips/{scene_id}/voice/retime", "video", "video_id", "string", true, "scene_id", "string", true),
        AutopilotTools.rt("set_voice_pieces", "voices", "POST", "reels/{video_id}/clips/{scene_id}/voice-more", "video", "video_id", "string", true, "scene_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("speak_voice_piece", "voices", "POST", "reels/{video_id}/clips/{scene_id}/voice-more/speak", "video", "video_id", "string", true, "scene_id", "string", true, "text", "string", true, "pick", "string", false, "direction", "string", false),
        AutopilotTools.rt("dialogue_deliveries", "voices", "GET", "deliveries", null),
        AutopilotTools.rt("save_delivery", "voices", "POST", "deliveries", null, "fields", "object", true),
        AutopilotTools.rt("voice_presets", "voices", "GET", "voice-studio/voices", null),
        AutopilotTools.rt("save_voice_preset", "voices", "POST", "voice-studio/voices", null, "fields", "object", true),
        AutopilotTools.rt("voice_samples", "voices", "GET", "voice-samples", null),
        AutopilotTools.rt("save_voice_sample", "voices", "POST", "voice-samples", null, "fields", "object", true),
        AutopilotTools.rt("voice_studio_preview", "voices", "POST", "voice-studio/render", null, "fields", "object", true),
        AutopilotTools.rt("voice_studio_save", "voices", "POST", "voice-studio/save", "audio", "fields", "object", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
