package pixelstudios.addons.autopilot.sounds;

import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: sounds and music (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotSoundTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = java.util.stream.Stream.concat(java.util.stream.Stream.of(
        AutopilotTools.rt("search_open_sounds", "sounds", "GET", "openverse/search?q,category,length,page", null, "q", "string", true, "category", "string", false, "length", "string", false, "page", "string", false),
        AutopilotTools.rt("save_open_sound", "sounds", "POST", "openverse/save", "audio", "id", "string", true, "fields", "object", false),
        AutopilotTools.rt("music_moods", "sounds", "GET", "voice-studio/music/moods", null),
        AutopilotTools.rt("render_music_bed", "sounds", "POST", "voice-studio/music/render", null, "settings", "object", true),
        AutopilotTools.rt("save_music_bed", "sounds", "POST", "voice-studio/music/save", "audio", "settings", "object", true, "name", "string", true, "tags", "array", false),
        AutopilotTools.rt("sfx_starters", "sounds", "GET", "voice-studio/sfx/starters", null),
        AutopilotTools.rt("render_sound_effect", "sounds", "POST", "voice-studio/sfx/render", null, "recipe", "object", true),
        AutopilotTools.rt("save_sound_effect", "sounds", "POST", "voice-studio/sfx/save", "audio", "recipe", "object", true, "name", "string", true, "tags", "array", false),
        AutopilotTools.rt("check_abc_tune", "sounds", "POST", "voice-studio/music/abc", null, "abc", "string", true),
        AutopilotTools.rt("sfxr_presets", "sounds", "GET", "voice-studio/sfxr/presets", null),
        AutopilotTools.rt("make_sfxr_sound", "sounds", "POST", "voice-studio/sfxr/make", null, "preset", "string", true, "seed", "number", false),
        AutopilotTools.rt("render_sfxr_sound", "sounds", "POST", "voice-studio/sfxr/render", null, "params", "object", true),
        AutopilotTools.rt("save_sfxr_sound", "sounds", "POST", "voice-studio/sfxr/save", "audio", "params", "object", true, "name", "string", true, "tags", "array", false),
        AutopilotTools.rt("suggest_sound_effects", "sounds", "POST", "audio/suggest", null, "words", "array", true, "sfx", "objects", false),
        AutopilotTools.rt("change_audio", "sounds", "POST", "audio/{audio_id}", "audio", "audio_id", "string", true, "fields", "object", true),
        // (2026-12-18) the voice studio's equaliser: list, try, keep one of your own, and save an audio through one
        AutopilotTools.rt("equalisers", "sounds", "GET", "voice-studio/eq", null),
        AutopilotTools.rt("try_equaliser", "sounds", "POST", "voice-studio/eq/render", null, "audio", "string", true, "eq", "string", true, "from", "number", false, "length", "number", false),
        AutopilotTools.rt("suggest_equaliser", "sounds", "POST", "voice-studio/eq/suggest", null, "video", "string", false, "audio", "string", false),
        AutopilotTools.rt("equalise_audio", "sounds", "POST", "voice-studio/eq/save", "audio", "audio", "string", true, "eq", "string", true, "name", "string", true, "tags", "array", false),
        AutopilotTools.rt("save_equaliser", "sounds", "POST", "voice-studio/eq/presets", null, "id", "string", false, "name", "string", true, "bands", "objects", true, "gain", "number", false),
        AutopilotTools.rt("set_project_sounds", "sounds", "POST", "projects", "project", "id", "string", true, "audios", "array", true)), AutopilotBeatTools.ROUTES.stream()).toList();   // (2026-12-30) and the Audio bridge's beats and cuts
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }

    // (2026-12-21) sound_check: a video's whole sound and what's missing (AutopilotSoundCheck); not a route
    @Override public List<AutopilotTools.Tool> tools() { List<AutopilotTools.Tool> t = new ArrayList<>(super.tools()); t.add(AutopilotSoundCheck.TOOL); return t; }
    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        return name.equals("sound_check") ? AutopilotSoundCheck.run(a) : super.run(ctx, name, a);
    }
    @Override public String summary(String name, Map<String, Object> a) {
        return name.equals("sound_check") ? "Checked the sound of " + pixelstudios.util.Util.str(a, "video_id") : super.summary(name, a);
    }
}
