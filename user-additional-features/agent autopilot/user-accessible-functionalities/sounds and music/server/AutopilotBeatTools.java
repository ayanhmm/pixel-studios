package pixelstudios.addons.autopilot.sounds;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: a song's beats and a video cut to them (2026-12-30, owner's spec, section 8: "find or read beats, suggest or apply cuts").
 * Each tool is one route of the Audio bridge add-on (/api/audio-bridge), called as its pages call it; without the add-on the tools say
 * to contact the app administrator (AutopilotAddOnNeeds). Beats are read and found in the sounds group; cutting a video's scenes to a
 * song changes the video, so those are in the scenes group, and the chat's Revert puts the video back.
 */
final class AutopilotBeatTools {
    private AutopilotBeatTools() {}

    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("find_beats", "sounds", "POST", "audio-bridge/find", null, "audio", "string", true, "bar", "number", false),
        AutopilotTools.rt("beat_job", "sounds", "GET", "audio-bridge/job", null),
        AutopilotTools.rt("read_beats", "sounds", "GET", "audio-bridge/beats/{audio_id}", null, "audio_id", "string", true),
        AutopilotTools.rt("video_beat_cuts", "scenes", "GET", "audio-bridge/videos/{video_id}", null, "video_id", "string", true),
        AutopilotTools.rt("suggest_beat_cuts", "scenes", "POST", "audio-bridge/videos/{video_id}/suggest", null, "video_id", "string", true, "every", "number", true, "audio", "string", false, "from", "number", false, "shortest", "number", false, "keep", "array", false),
        AutopilotTools.rt("cut_to_beats", "scenes", "POST", "audio-bridge/videos/{video_id}/cut", "video", "video_id", "string", true, "audio", "string", true, "from", "number", true, "to", "number", false, "snap", "string", false, "keep", "array", false, "lengths", "object", false, "replace", "boolean", false));
}
