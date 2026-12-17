package addontests.autopilot;

import pixelstudios.addons.autopilot.tools.AutopilotDocumentFixes;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/**
 * Part of the autopilot group (2026-12-15): the cover in create_video (a cover without size {w, h} is refused with the exact
 * shape instead of being made with no cover, and the shape given works), and the video's warnings that come back after a
 * save or an edit: MUST FIX for what is left out, only the scenes that changed.
 */
final class AutopilotWarningsTests {
    private AutopilotWarningsTests() {}

    private static JsonValue create(String draft, Object... more) {
        return AutopilotChats.use("create_video", JsonValue.obj("draft_id", draft, "project_id", "cinematic-nature"));
    }

    private static String cid;

    private static String draft(String title, JsonValue doc) {
        AutopilotChats.local(AutopilotMaking.write(title), AutopilotChats.say(doc.toString()), AutopilotChats.say(doc.toString()), AutopilotChats.say("Drafted."));
        JsonValue c = cid == null ? AutopilotChats.chat("write " + title) : AutopilotChats.message(cid, "write " + title);
        cid = c.str("id");
        String w = AutopilotChats.lastOf(c, "write_video_document").str("detail");
        return w.split("Draft ", -1)[1].split(":", -1)[0];
    }

    static void warnings() {
        cid = null;
        JsonValue shape = JsonValue.parse("{" + AutopilotDocumentFixes.COVER_EXAMPLE + "}");
        JsonValue scenes = JsonValue.arr(JsonValue.obj("prompt", "a hill at dawn"), JsonValue.obj("prompt", "a river"));
        // a cover with no size is left out by the import: it must be refused, and the refusal shows the shape
        JsonValue noSize = shape.get("cover").without("size");
        String bad = draft("AP no size", JsonValue.obj("title", "AP no size", "cover", noSize, "covers", shape.get("covers"), "scenes", scenes));
        AutopilotChats.local(create(bad), AutopilotChats.say("Not made."));
        JsonValue c = AutopilotChats.message(cid, "make it");
        JsonValue step = AutopilotChats.lastOf(c, "create_video");
        String why = step.str("detail");
        check(!step.truthy("ok") && why.contains("Exact shape") && why.contains("\"size\": {\"w\": 1080, \"h\": 1920}") && why.contains("covers"), Support.head(why, 600));
        check(Api.get("/api/state").get("reels").filter(r -> r.str("title").equals("AP no size")).isEmpty(), "nothing was made");
        // the shape it gives is kept: the made video has cover and covers, and the answer carries the video's warnings
        String good = draft("AP shaped", JsonValue.obj("title", "AP shaped", "cover", shape.get("cover"), "covers", shape.get("covers"), "scenes", scenes));
        AutopilotChats.local(create(good), AutopilotChats.say("Made."));
        c = AutopilotChats.message(cid, "make the shaped one");
        step = AutopilotChats.lastOf(c, "create_video");
        check(step.truthy("ok") && step.str("detail").contains("Made video "), step);
        String rid = step.str("detail").split("Made video ", -1)[1].split(" ", -1)[0];
        JsonValue made = Api.get("/api/reels/" + rid);
        check(made.truthy("cover") && made.get("cover").get("size").num("w") == 1080 && made.get("covers").size() == 1, made.opt("cover"));
        String sent = step.str("detail");
        check(sent.contains("Warnings for this video") && sent.contains("MUST FIX") && sent.contains("Clip 1"), "the answer after create_video carries the warnings");
        check(!sent.contains("It has no cover"), "no cover warning when it has one");
        // an edit of one scene: its warnings come back, the other scene's don't
        String scene2 = made.get("clips").get(1).str("id");
        AutopilotChats.local(AutopilotChats.use("change_scene", JsonValue.obj("video_id", rid, "scene_id", scene2, "fields", JsonValue.obj("narration", "The river runs."))), AutopilotChats.say("Changed."));
        c = AutopilotChats.message(cid, "change the second scene");
        String edit = AutopilotChats.lastOf(c, "change_scene").str("detail");
        check(edit.contains("Clip 2 (") && !edit.contains("Clip 1 ("), Support.head(edit, 900));
        ok("/api/reels/" + rid, JsonValue.obj("cover", null));
        AutopilotChats.local(AutopilotChats.use("change_scene", JsonValue.obj("video_id", rid, "scene_id", scene2, "fields", JsonValue.obj("narration", "The river sings."))), AutopilotChats.say("Changed."));
        c = AutopilotChats.message(cid, "change it again");
        edit = AutopilotChats.lastOf(c, "change_scene").str("detail");
        check(edit.contains("Whole video (Cover): It has no cover"), "the whole video's warning comes with every edit: " + Support.head(edit, 900));
        Api.delete("/api/reels/" + rid);
    }
}
