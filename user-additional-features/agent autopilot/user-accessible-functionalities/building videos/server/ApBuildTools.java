package pixelstudios.addons.autopilot.building;

import pixelstudios.addons.autopilot.tools.ApCtx;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.util.Keys;
import pixelstudios.http.Resp;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: building videos (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's ApTools.
 * build_video is a page job (an open Auto-pilot page makes the scenes; the studio opens a hidden one itself when none is
 * open, ApPageRunner); the rest are routes.
 */
public final class ApBuildTools extends ApTools.RoutePart {
    static final ApTools.Tool BUILD = new ApTools.Tool("build_video", "building", "Make the video's scenes on this Mac (voices, generated cards) and compile it. An Auto-pilot page does it (the studio opens a hidden one itself when none is open); the build then waits its turn in the build queue. Check build_status after.", ApTools.schema("video_id", "string", "The video", true));
    static final List<ApTools.RouteTool> ROUTES = List.of(
        ApTools.rt("save_video_copy", "building", "Saved a copy of", "Save a copy of a built video ({what: final | a format id | clip:<scene id>, speed?: 1–3, quiet?}).", "POST", "reels/{video_id}/export", null,
            "video_id", "string", "The video's id", true, "fields", "object", "{what, speed?, quiet?}", true),
        ApTools.rt("render_scene", "building", "Rendered a scene of", "Render one scene on a local renderer (a scene whose maker is a local model).", "POST", "reels/{video_id}/clips/{scene_id}/render", "video",
            "video_id", "string", "The video's id", true, "scene_id", "string", "The scene's id", true, "fields", "object", "Options (optional)", false),
        ApTools.rt("cancel_build", "building", "Cancelled the build of", "Cancel a video's build at any stage.", "DELETE", "builds/{video_id}", null, "video_id", "string", "The video's id", true));
    @Override public List<ApTools.RouteTool> routes() { return ROUTES; }
    @Override public List<ApTools.Tool> tools() { List<ApTools.Tool> l = new ArrayList<>(List.of(BUILD)); l.addAll(super.tools()); return l; }

    @Override public String summary(String name, Map<String, Object> a) { return name.equals("build_video") ? "Asked to build video " + U.str(a, Keys.VIDEO_ID) : super.summary(name, a); }

    @Override public ApTools.Out run(ApCtx ctx, String name, Map<String, Object> a) throws IOException {
        if (!name.equals("build_video")) return super.run(ctx, name, a);
        String rid = U.str(a, Keys.VIDEO_ID);
        Resp r = ApTools.api("GET", null, "reels", rid);
        if (r.status() != 200) return ApTools.Out.err(ApTools.bad(r));
        return new ApTools.Out("Asked for. An Auto-pilot page makes the scenes (voices, generated cards) and compiles the video; "
                + "when none is open the studio opens a hidden one by itself. Check build_status in a while.", false, null,
                U.obj(Keys.KIND, "build", Keys.VIDEO, rid, Keys.TITLE, U.str(U.map(r.body()), Keys.TITLE)));
    }
}
