package pixelstudios.addons.autopilot.building;

import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.AutopilotWarnings;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.SceneMusic;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: building videos (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's AutopilotTools.
 * build_video is a page job (an open Auto-pilot page makes the scenes; the studio opens a hidden one itself when none is
 * open, AutopilotPageRunner); the rest are routes.
 */
public final class AutopilotBuildTools extends AutopilotTools.RoutePart {
    static final AutopilotTools.Tool BUILD = new AutopilotTools.Tool("build_video", "building", "Make the video's scenes on this Mac (voices, generated cards) and compile it. An Auto-pilot page does it (the studio opens a hidden one itself when none is open); the build then waits its turn in the build queue. Check build_status after. It first reads the video's warnings (as video_warnings lists them) and isn't started while one is MUST FIX (a scene left out, a missing picture) or it has a voice but no music under it: put those right first, or pass anyway: true when the owner wants it built as it is.", AutopilotTools.schema("video_id", "string", "The video", true, "anyway", "boolean", "true only when the owner wants it built despite its warnings", false));
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("save_video_copy", "building", "Saved a copy of", "Save a copy of a built video ({what: final | a format id | clip:<scene id>, speed?: 1–3, quiet?}).", "POST", "reels/{video_id}/export", null,
            "video_id", "string", "The video's id", true, "fields", "object", "{what, speed?, quiet?}", true),
        AutopilotTools.rt("render_scene", "building", "Rendered a scene of", "Render one scene on a local renderer (a scene whose maker is a local model).", "POST", "reels/{video_id}/clips/{scene_id}/render", "video",
            "video_id", "string", "The video's id", true, "scene_id", "string", "The scene's id", true, "fields", "object", "Options (optional)", false),
        AutopilotTools.rt("picture_queues", "building", "Looked at the picture queues", "Card pictures waiting in each connection's line (on this Mac one at a time, online at once), and the failed ones with why.", "GET", "queues", null),   // (2026-12-29)
        // (2027-01-01) Make all voices: the voices go in each connection's line at its limits; ask for them all at once, never one by one
        AutopilotTools.rt("voices_plan", "building", "Looked at the voices still to make in", "Which scenes of a video still need a voice (missing or out of date), per connection: lines, rough time, cost where the service charges.", "GET", "reels/{video_id}/voices/plan", null,
            "video_id", "string", "The video's id", true),
        AutopilotTools.rt("make_all_voices", "building", "Put in line the voices of", "Put every missing or out-of-date voice of a video in its connection's line (this Mac's models one at a time, online ones at their limits, waiting out a daily limit). Use this, never one voice at a time. Check voices_progress after.", "POST", "reels/{video_id}/voices/queue", null,
            "video_id", "string", "The video's id", true),
        AutopilotTools.rt("voices_progress", "building", "Looked at the voices being made for", "How far a video's voices in line are: made, waiting, failed with why, and when a line carries on after a daily limit.", "GET", "reels/{video_id}/voices/progress", null,
            "video_id", "string", "The video's id", true),
        AutopilotTools.rt("cancel_build", "building", "Cancelled the build of", "Cancel a video's build at any stage.", "DELETE", "builds/{video_id}", null, "video_id", "string", "The video's id", true));
    static final String ANYWAY = "anyway";
    static final String NO_MUSIC = "Not started: people speak in this video but nothing plays under them, so every pause between scenes is dead air. Give it background music that fits the story: "
            + "search_catalog {kind: \"audio\", tags: [\"music\"]} or pick_best_match {source: \"audio\"}, then set_video_settings {fields: {background_music: {id, volume: 8 to 15}, auto_ducking: \"on\"}} "
            + "(or music_moods, render_music_bed and save_music_bed to make some). Then build again. Only if the owner wants no music, or none can be had, pass anyway: true.";

    /** (2026-12-24, found in the owner's videos: every one Auto-pilot made was built without music, its pauses silent) a video with words and no music: not its own, not a sound track, not its project's. */
    static boolean silentUnderVoice(String rid) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null || Util.maps(reel.get(Keys.CLIPS)).stream().noneMatch(c -> !Util.str(c, Keys.NARRATION).isBlank() || !Util.list(c.get(Keys.LINES)).isEmpty())) return false;
            if (Store.AUDIO.containsKey(Util.str(Util.map(reel.get(Keys.BACKGROUND_MUSIC)), Keys.ID))) return false;
            if (!SceneMusic.said(reel).isEmpty()) return false;   // (2026-12-28) its Audio cards play their tracks
            Map<String, Object> mix = AudioMix.audioFor(Records.project(reel), reel);
            return mix == null || Util.maps(mix.get(Keys.TRACKS)).isEmpty();
        }
    }
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
    @Override public List<AutopilotTools.Tool> tools() { List<AutopilotTools.Tool> l = new ArrayList<>(List.of(BUILD, AutopilotBuiltVideoCheck.TOOL)); l.addAll(super.tools()); return l; }

    @Override public String summary(String name, Map<String, Object> a) {
        if (name.equals("check_built_video")) return "Measured the compiled video " + Util.str(a, Keys.VIDEO_ID);
        return name.equals("build_video") ? "Asked to build video " + Util.str(a, Keys.VIDEO_ID) : super.summary(name, a);
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        if (name.equals("check_built_video")) return AutopilotBuiltVideoCheck.run(ctx, Util.str(a, Keys.VIDEO_ID).strip(), Util.truthy(a, AutopilotBuiltVideoCheck.LOOK));   // (2026-12-17)
        if (!name.equals("build_video")) return super.run(ctx, name, a);
        String rid = Util.str(a, Keys.VIDEO_ID);
        Response r = AutopilotTools.api("GET", null, "reels", rid);
        if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
        // (2026-12-12) read before building, not after; (2026-12-15) the studio's own warnings: only a MUST FIX one (a scene
        // left out, a missing picture) holds the build, never a note such as a scene file Compile makes again
        List<Map<String, Object>> ws = AutopilotWarnings.fetch(rid);
        if (AutopilotWarnings.holdsBuild(ws) > 0 && !Util.truthy(a, ANYWAY))
            return AutopilotTools.Out.err("Not started:" + AutopilotWarnings.all(ws) + "\n\nFix the MUST FIX ones (the video would be made without them), then build again. Only if the owner wants it built as it is, pass anyway: true.");
        if (!Util.truthy(a, ANYWAY) && silentUnderVoice(rid)) return AutopilotTools.Out.err(NO_MUSIC);
        String warn = AutopilotWarnings.all(ws);
        return new AutopilotTools.Out("Asked for. An Auto-pilot page makes the scenes (voices, generated cards) and compiles the video; "
                + "when none is open the studio opens a hidden one by itself. Check build_status in a while." + warn, false, null,
                Util.obj(Keys.KIND, "build", Keys.VIDEO, rid, Keys.TITLE, Util.str(Util.map(r.body()), Keys.TITLE)));
    }
}
