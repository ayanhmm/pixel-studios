package pixelstudios.web.scenes;

import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: script_follows. A scene changed anywhere changes its lines in the video's script (2026-12-27). */
final class ScriptFollowsTests {
    private ScriptFollowsTests() {}

    static void scriptFollows(TestContext ctx) {
        String pid = ok("/api/projects", JsonValue.obj("name", "Follows", "site", "kling")).str("id");
        String script = "Scene 1 (Hook): The hill\nVisual: a hill at dawn\nOn-screen: UP\nVO: (calm 0.5) He climbs.\n\nScene 2: The lake\nVisual: a lake\nVO: She swims.\n\n# Notes\nkeep";
        String rid = ok("/api/reels", JsonValue.obj("project_id", pid, "title", "Follows", "script", script, "prompts", JsonValue.arr(
                JsonValue.obj("visual", "a hill at dawn", "narration", "He climbs.", "on_screen_text", "UP"), JsonValue.obj("visual", "a lake", "narration", "She swims.")))).str("id");
        eq(script(rid), script);
        String base = "/api/reels/" + rid, one = clip(rid, 0), two = clip(rid, 1);

        ok(base + "/clips/" + one, JsonValue.obj("crop", null, "length", 4));   // nothing a script says
        eq(script(rid), script);
        ok(base + "/clips/" + one, JsonValue.obj("narration", "He runs up.", "on_screen_text", "FASTER"));
        String changed = script.replace("He climbs.", "He runs up.").replace("UP\n", "FASTER\n");
        eq(script(rid), changed);
        ok(base + "/clips/" + one, JsonValue.obj("narration", "He climbs.", "on_screen_text", "UP"));   // Undo
        eq(script(rid), script);

        ok(base + "/order", JsonValue.obj("clip_ids", JsonValue.arr(two, one)));
        check(script(rid).startsWith("Scene 1: The lake") && script(rid).contains("Scene 2 (Hook): The hill") && script(rid).endsWith("# Notes\nkeep"), script(rid));
        ok(base + "/order", JsonValue.obj("clip_ids", JsonValue.arr(one, two)));
        eq(script(rid), script);

        String copy = ok(base + "/clips/" + two + "/duplicate", JsonValue.obj()).str("id");
        check(script(rid).contains("Scene 3") && script(rid).indexOf("She swims.") != script(rid).lastIndexOf("She swims."), script(rid));
        Api.delete(base + "/clips/" + copy);
        eq(script(rid), script);

        // a script written by hand stays as written, until a scene changes or it is asked for
        ok(base, JsonValue.obj("script", "Scene 1: A\nVO: old words\n\nScene 2: B\nVO: She swims."));
        ok(base + "/clips/" + two, JsonValue.obj("narration", "She dives."));
        check(script(rid).contains("VO: old words") && script(rid).contains("VO: She dives."), script(rid));
        ok(base + "/script-from-scenes", JsonValue.obj());
        check(script(rid).contains("VO: He climbs.") && script(rid).contains("Visual: a lake") && !script(rid).contains("old words"), script(rid));

        // a document's own script wins over its scenes
        ok(base + "/import", JsonValue.obj("doc", JsonValue.obj("script", "By hand.", "scenes", JsonValue.arr(JsonValue.obj("narration", "New one."))), "apply", true));
        eq(script(rid), "By hand.");
        Api.delete(base);
        Api.delete("/api/projects/" + pid);
    }

    private static String script(String rid) { return reel(rid).str("script"); }
    private static String clip(String rid, int i) { return reel(rid).get("clips").get(i).str("id"); }
}
