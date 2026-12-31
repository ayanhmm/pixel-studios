package pixelstudios.web.scenes;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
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
                JsonValue.obj("visual", "a hill at dawn", "narration", "He climbs.", "emotion", "calm", "intensity", 0.5, "on_screen_text", "UP"), JsonValue.obj("visual", "a lake", "narration", "She swims.")))).str("id");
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

        fromTheScript(base, rid, one, two);

        // a document's scenes win over its script; the script brings its notes
        ok(base + "/import", JsonValue.obj("doc", JsonValue.obj("script", "By hand.", "scenes", JsonValue.arr(JsonValue.obj("narration", "New one."))), "apply", true));
        check(script(rid).contains("VO: New one.") && script(rid).contains("# Notes\nBy hand."), script(rid));
        Api.delete(base);
        Api.delete("/api/projects/" + pid);
    }

    /** (2026-12-31) The link is two-way: the script edited by hand changes its scenes. */
    private static void fromTheScript(String base, String rid, String one, String two) {
        String s = script(rid);
        ok(base, JsonValue.obj("script", s.replace("(calm 0.5) He climbs.", "(sad 0.7; Whisper it) He falls. [pause 0.4]").replace("On-screen: UP", "On-screen: DOWN").replace("The lake", "The sea").replace("a lake", "a sea").replace("keep", "kept")));
        JsonValue a = reel(rid).get("clips").get(0), b = reel(rid).get("clips").get(1);
        eq(a.str("narration"), "He falls. [pause 0.4]");
        eq(a.str("emotion") + a.str("direction") + a.str("on_screen_text") + b.str("prompt") + b.str("name"), "sadWhisper itDOWNa seaThe sea");
        check(script(rid).endsWith("# Notes\nkept") && script(rid).contains("VO: (sad 0.7; Whisper it) He falls. [pause 0.4]"), script(rid));
        ok(base, JsonValue.obj("script", s));   // Undo
        check(script(rid).contains("(calm 0.5) He climbs.") && clip(rid, 0).equals(one), script(rid));

        // lines: the narration and the voice lines say the same, whichever is changed
        ok(base + "/clips/" + two, JsonValue.obj("lines", JsonValue.arr(JsonValue.obj("text", "She swims.", "speed", 1.2), JsonValue.obj("text", "She dives.", "emotion", "happy"))));
        eq(reel(rid).get("clips").get(1).str("narration"), "She swims. She dives.");
        check(script(rid).contains("VO: She swims.\nVO: (happy) She dives."), script(rid));
        ok(base, JsonValue.obj("script", script(rid).replace("(happy) She dives.", "(happy) She floats.")));
        JsonValue lines = reel(rid).get("clips").get(1).get("lines");
        check(lines.get(0).toString().contains("1.2") && lines.get(1).str("text").equals("She floats.") && reel(rid).get("clips").get(1).str("narration").equals("She swims. She floats."), lines);

        // a new heading is a new scene, a moved block a moved scene; one taken out goes only when asked for
        String[] cut = script(rid).split("(?=Scene 2)|(?=# Notes)");
        ok(base, JsonValue.obj("script", cut[1] + "Scene 9: The end\nVO: Goodbye.\n\n" + cut[0] + cut[2]));
        check(clip(rid, 0).equals(two) && clip(rid, 2).equals(one) && reel(rid).get("clips").get(1).str("narration").equals("Goodbye.") && script(rid).contains("Scene 2: The end"), script(rid));
        String less = script(rid).replaceAll("(?s)Scene 2: The end.*?(?=Scene 3)", "");
        eq(ok(base + "/script-check", JsonValue.obj("script", less)).get("removes").get(0).str("name"), "scene 2 (The end)");
        eq(Http.call("POST", base, JsonValue.obj("script", less)).status(), 409);
        eq(reel(rid).get("clips").size(), 3);
        ok(base, JsonValue.obj("script", less, "remove_scenes", true));
        eq(reel(rid).get("clips").size(), 2);
        ok(base, JsonValue.obj("script", ""));   // its scenes stay: only the notes go
        check(script(rid).startsWith("Scene 1: The lake") && !script(rid).contains("# Notes"), script(rid));

        // Split into clips: each block's lines go where they belong
        String none = ok("/api/reels", JsonValue.obj("project_id", reel(rid).str("project_id"), "title", "Split", "script", "Scene 1: A\nVisual: a door\nVO: Knock.\n\nScene 2: B\nVO: Who is it?\n\n# Notes\nx")).str("id"), was = script(none);
        ok("/api/reels/" + none + "/script-split", JsonValue.obj("parts", JsonValue.arr("Scene 1: A\nVisual: a door\nVO: Knock.", "Scene 2: B\nVO: Who is it?"), "how", "add"));
        JsonValue door = reel(none).get("clips").get(0);
        eq(door.str("name") + door.str("prompt") + door.str("narration") + script(none), "Aa doorKnock." + was);
        Api.delete("/api/reels/" + none);
    }

    private static String script(String rid) { return reel(rid).str("script"); }
    private static String clip(String rid, int i) { return reel(rid).get("clips").get(i).str("id"); }
}
