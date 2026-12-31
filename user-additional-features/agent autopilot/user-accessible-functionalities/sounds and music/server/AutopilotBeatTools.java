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
        AutopilotTools.rt("find_beats", "sounds", "Started finding the beats of", "Find a Catalog song's beats (one at a time, up to 10 min; then beat_job until done): {audio, bar?: 3|4|6|7|8, default 4}. Needs the Audio bridge add-on.", "POST", "audio-bridge/find", null, "audio", "string", "The Catalog song's id", true, "bar", "number", "Beats in a bar", false),
        AutopilotTools.rt("beat_job", "sounds", "Read how finding beats is going", "How find_beats is going: {state: idle|working|done|failed|cancelled, progress, error?}.", "GET", "audio-bridge/job", null),
        AutopilotTools.rt("read_beats", "sounds", "Read the beats of", "A song's kept beats {tempo, bar, beats, strong, confidence: clear|check, say} or {none: true}. On check, ask the owner to check them by ear (Catalog → Audios → Edit → Beats).", "GET", "audio-bridge/beats/{audio_id}", null, "audio_id", "string", "The Catalog song's id", true),
        AutopilotTools.rt("video_beat_cuts", "scenes", "Read the song cuts of", "A video's scenes on its song, as its strip shows them: {audio_bridge: {audio, from, to, bar, snap} or null, scenes, song, beats, strong, changed, other_music}.", "GET", "audio-bridge/videos/{video_id}", null, "video_id", "string", "The video's id", true),
        AutopilotTools.rt("suggest_beat_cuts", "scenes", "Asked for cuts on the beat for", "Suggested scene lengths on the video's song (or audio, one not used yet), saved nowhere: {every: 0 (nearest beat)|1|2|4|8 beats, shortest?: s (1.5), keep?: [scene ids]} → {lengths}. No scene is shorter than its voice. Apply with cut_to_beats.", "POST", "audio-bridge/videos/{video_id}/suggest", null, "video_id", "string", "The video's id", true, "every", "number", "Beats a cut: 0, 1, 2, 4 or 8", true, "audio", "string", "A song not used yet", false, "from", "number", "Start in that song (s)", false, "shortest", "number", "Shortest scene in seconds", false, "keep", "array", "Scene ids to keep", false),
        AutopilotTools.rt("cut_to_beats", "scenes", "Cut to the song's beats", "Make a song (beats found) the video's music and end each scene on a beat, never inside its voice unless lengths say so: {audio, from, to?, snap: all|strong|off, keep?, lengths? (from suggest_beat_cuts), replace?}. A 409 names music it would replace: ask the owner first.", "POST", "audio-bridge/videos/{video_id}/cut", "video", "video_id", "string", "The video's id", true, "audio", "string", "The song's id", true, "from", "number", "Start in the song (s)", true, "to", "number", "End in the song (s)", false, "snap", "string", "all, strong or off", false, "keep", "array", "Scene ids to keep", false, "lengths", "object", "Lengths by scene id", false, "replace", "boolean", "Replace other music", false));
}
