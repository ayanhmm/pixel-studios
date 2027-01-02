package pixelstudios.addons.autopilot.deleting;

import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: deleting (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. Everything goes to Recently deleted (never deleted for good).
 */
public final class AutopilotDeleteTools extends AutopilotTools.RoutePart {
    static final AutopilotTools.Tool VIDEO = AutopilotTools.tool("delete_video", "deleting", AutopilotTools.schema("video_id", "string", true));
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        del("delete_scene", "reels/{video_id}/clips/{scene_id}", "video", "video_id", "scene_id"),
        del("delete_video_card", "reels/{video_id}/images/{card_id}", "video", "video_id", "card_id"),
        del("delete_project_card", "projects/{project_id}/images/{card_id}", "project", "project_id", "card_id"),
        del("delete_video_video_card", "reels/{video_id}/videos/{card_id}", "video", "video_id", "card_id"),
        del("delete_picture", "images/{image_id}", "image", "image_id"),
        del("delete_variant", "images/{image_id}/variants/{variant_id}", "image", "image_id", "variant_id"),
        del("delete_audio", "audio/{audio_id}", "audio", "audio_id"),
        del("delete_delivery", "deliveries/{delivery_id}", null, "delivery_id"),
        del("delete_voice_sample", "voice-samples/{sample_id}", null, "sample_id"),
        del("delete_template", "templates/{template_id}", "template", "template_id"),
        del("delete_block", "templates/blocks/{block_id}", "block", "block_id"),
        del("delete_movement", "movements/{movement_id}", "movement", "movement_id"),
        del("delete_aspect", "aspects/{aspect_id}", "aspect", "aspect_id"),
        del("delete_watermark", "watermarks/{watermark_id}", "watermark", "watermark_id"),
        del("delete_idea", "ideas/{idea_id}", "idea", "idea_id"),
        del("delete_film_project", "film-editor/projects/{film_project_id}", "film project", "film_project_id"),
        del("delete_edit_version", "film-editor/reel/{video_id}/saves/{save_id}", "video", "video_id", "save_id"));
    /** A delete route: its name, path, what it deletes, and its ids (each a required text). Its words: the words file. */
    private static AutopilotTools.RouteTool del(String name, String path, String kind, String... ids) {
        List<Object> props = new ArrayList<>();
        for (String id : ids) props.addAll(List.of(id, "string", true));
        return AutopilotTools.rt(name, "deleting", "DELETE", path, kind, props.toArray());
    }
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
    @Override public List<AutopilotTools.Tool> tools() { List<AutopilotTools.Tool> l = new ArrayList<>(List.of(VIDEO)); l.addAll(super.tools()); return l; }

    @Override public String summary(String name, Map<String, Object> a) { return name.equals("delete_video") ? "Moved video " + Util.str(a, Keys.VIDEO_ID) + " to Recently deleted" : super.summary(name, a); }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        if (!name.equals("delete_video")) return super.run(ctx, name, a);
        String rid = Util.str(a, Keys.VIDEO_ID);
        Response g = AutopilotTools.api("GET", null, "reels", rid);
        if (g.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(g));
        Response r = AutopilotTools.api("DELETE", null, "reels", rid);
        return r.status() == 200 ? new AutopilotTools.Out("Moved to Recently deleted.", false, Util.obj(Keys.KIND, "video", Keys.ID, rid, Keys.NAME, Util.str(Util.map(g.body()), Keys.TITLE), Keys.ACTION, "deleted"), null) : AutopilotTools.Out.err(AutopilotTools.bad(r));
    }
}
