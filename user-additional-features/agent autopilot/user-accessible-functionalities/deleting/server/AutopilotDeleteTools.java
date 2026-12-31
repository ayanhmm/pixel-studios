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
    static final AutopilotTools.Tool VIDEO = new AutopilotTools.Tool("delete_video", "deleting", "Move a video to Recently deleted (it can be restored there).", AutopilotTools.schema("video_id", "string", "The video", true));
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        del("delete_scene", "a scene of", "Move a scene to Recently deleted.", "reels/{video_id}/clips/{scene_id}", "video", "video_id", "The video's id", "scene_id", "The scene's id"),
        del("delete_video_card", "a card of", "Take a character, place or thing card off a video.", "reels/{video_id}/images/{card_id}", "video", "video_id", "The video's id", "card_id", "The card's id"),
        del("delete_project_card", "a card of project", "Take a card off a project.", "projects/{project_id}/images/{card_id}", "project", "project_id", "The project's id", "card_id", "The card's id"),
        del("delete_video_video_card", "a video card of", "Take a moving-background (video) card off a video.", "reels/{video_id}/videos/{card_id}", "video", "video_id", "The video's id", "card_id", "The card's id (v-…)"),
        del("delete_picture", "the picture", "Move a Catalog picture to Recently deleted (refused while something uses it).", "images/{image_id}", "image", "image_id", "The picture's id"),
        del("delete_variant", "a variant of", "Delete one variant of a Catalog picture.", "images/{image_id}/variants/{variant_id}", "image", "image_id", "The picture's id", "variant_id", "The variant's id"),
        del("delete_audio", "the audio", "Move a Catalog audio to Recently deleted (refused while something uses it).", "audio/{audio_id}", "audio", "audio_id", "The audio's id"),
        del("delete_delivery", "the dialogue delivery", "Move one of your dialogue deliveries to Recently deleted (refused while a project, video or scene uses it).", "deliveries/{delivery_id}", null, "delivery_id", "The delivery's id"),
        del("delete_voice_sample", "the voice sample", "Move a voice sample to Recently deleted (refused while a voice card uses it).", "voice-samples/{sample_id}", null, "sample_id", "The voice sample's id (vs-…)"),
        del("delete_template", "the template", "Move one of your templates to Recently deleted.", "templates/{template_id}", "template", "template_id", "The template's id"),
        del("delete_block", "the block", "Move one of your blocks to Recently deleted.", "templates/blocks/{block_id}", "block", "block_id", "The block's id"),
        del("delete_movement", "the movement", "Move one of your movements to Recently deleted.", "movements/{movement_id}", "movement", "movement_id", "The movement's id"),
        del("delete_aspect", "the movable aspect", "Move a movable aspect to Recently deleted.", "aspects/{aspect_id}", "aspect", "aspect_id", "The aspect's id"),
        del("delete_watermark", "the watermark", "Move a watermark to Recently deleted.", "watermarks/{watermark_id}", "watermark", "watermark_id", "The watermark's id"),
        del("delete_idea", "the idea", "Move an idea to Recently deleted.", "ideas/{idea_id}", "idea", "idea_id", "The idea's id"),
        del("delete_film_project", "the film project", "Move a film editor project to Recently deleted.", "film-editor/projects/{film_project_id}", "film project", "film_project_id", "Its id"),
        del("delete_edit_version", "a saved version of", "Delete a saved version of a video's edit.", "film-editor/reel/{video_id}/saves/{save_id}", "video", "video_id", "The video's id", "save_id", "The version's id"));
    private static AutopilotTools.RouteTool del(String name, String label, String desc, String path, String kind, String... ids) {
        List<Object> props = new ArrayList<>();
        for (int i = 0; i + 1 < ids.length; i += 2) props.addAll(List.of(ids[i], "string", ids[i + 1], true));
        return AutopilotTools.rt(name, "deleting", "Deleted " + label, desc, "DELETE", path, kind, props.toArray());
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
