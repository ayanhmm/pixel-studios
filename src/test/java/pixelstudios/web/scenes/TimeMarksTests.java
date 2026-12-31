package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Steps;
import testsupport.helpers.TestContext;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group time_marks (2026-12-30, the owner's Audio bridge spec, section 2): a scene's named marks are saved with it
 * (checked, in order), a moment of them is taken wherever a sound's moment is, the video's JSON export and import keep them,
 * and a sound's rhythm is saved on its record and taken away with null.
 */
final class TimeMarksTests {
    private TimeMarksTests() {}

    static void timeMarks(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST marks", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        JsonValue r = ok("/api/reels", JsonValue.obj("project_id", p.str("id"), "title", "Marks", "prompts", JsonValue.arr(JsonValue.obj("visual", "a drum", "narration", "Boom boom", "on_screen_text", "BEAT"))));
        String rid = r.str("id"), base = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        JsonValue marks = JsonValue.obj("beats", JsonValue.obj("label", "The song's beats", "times", JsonValue.arr(1.5, 0.5, 1.0)));
        ok(base, JsonValue.obj("time_marks", marks));
        eq(reel(rid).get("clips").get(0).get("time_marks"), JsonValue.obj("beats", JsonValue.obj("label", "The song's beats", "times", JsonValue.arr(0.5, 1.0, 1.5))));
        // a camera move and a sound timed to a mark
        ok(base, JsonValue.obj("overrides", JsonValue.obj("camera", "shake"), "template_settings", JsonValue.obj("camera", JsonValue.obj("when", "mark:beats:1", "offset", -0.1))));
        check(Calls.post(base, JsonValue.obj("overrides", JsonValue.obj("camera", "shake"), "template_settings", JsonValue.obj("camera", JsonValue.obj("when", "mark:Beats:1")))) == 400);
        // bad marks refused, nothing changed
        for (JsonValue bad : List.of(JsonValue.obj("Beats", JsonValue.obj("times", JsonValue.arr(1))), JsonValue.obj("beats", JsonValue.obj("times", JsonValue.arr(700))), JsonValue.obj("beats", JsonValue.arr(1))))
            check(Calls.post(base, JsonValue.obj("time_marks", bad)) == 400, bad);
        check(reel(rid).get("clips").get(0).get("time_marks").get("beats").get("times").size() == 3);
        // export, then import into a new video: the marks and the moment come with it
        JsonValue doc = Api.get("/api/reels/" + rid + "/export");
        check(doc.get("scenes").get(0).get("time_marks").is(reel(rid).get("clips").get(0).get("time_marks")), doc.get("scenes").get(0));
        JsonValue r2 = ok("/api/reels", JsonValue.obj("project_id", p.str("id"), "title", "Marks 2", "prompts", JsonValue.arr(JsonValue.obj("visual", "x"))));
        ok("/api/reels/" + r2.str("id") + "/import", JsonValue.obj("doc", doc, "apply", true));
        JsonValue got = reel(r2.str("id")).get("clips").get(0);
        check(got.get("time_marks").get("beats").get("times").size() == 3 && got.get("template_settings").get("camera").is("when", "mark:beats:1"), got);
        // taken away with null
        ok(base, JsonValue.obj("time_marks", JsonValue.NULL));
        check(!reel(rid).get("clips").get(0).has("time_marks"));
        // a sound's rhythm: saved on its record (bar 4 when not given), refused when wrong, taken away with null
        JsonValue song = Steps.upload("/api/audio/upload?kind=music&name=TEST%20marks%20song", Steps.sine(ctx.tmp().resolve("marks.mp3"), "sine=f=220:duration=0.5"), "marks.mp3");
        String au = "/api/audio/" + song.str("id");
        eq(ok(au, JsonValue.obj("rhythm", JsonValue.obj("tempo", 90, "first", 0.25))).get("rhythm"), JsonValue.obj("tempo", 90.0, "first", 0.25, "bar", 4));
        check(Calls.post(au, JsonValue.obj("rhythm", JsonValue.obj("tempo", 500))) == 400);
        check(!ok(au, JsonValue.obj("rhythm", JsonValue.NULL)).has("rhythm"));
        Api.delete(au);
        for (String x : List.of(rid, r2.str("id"))) Api.delete("/api/reels/" + x);
        Api.delete("/api/projects/" + p.str("id"));
    }
}
