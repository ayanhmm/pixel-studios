package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: editing, cuts. */
final class EditingTests {
    private EditingTests() {}

    /** Basic editing before joining: trim, speed, mute, leave out; sites' start/end marks trimmed off new clips by default. */
    static void editing(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Edit test", "topic", "t", "site", "capcut", "format", "vertical"));
        JsonValue r = Api.newReel(p.str("id"), "Edit check", List.of("a", "b", "c"));
        String base = "/api/reels/" + r.str("id");
        Path src = Media.makeVideo(ctx.tmp().resolve("e-tall.mp4"), 540, 960, 4, true, 30);
        List<JsonValue> cs = new ArrayList<>();
        for (int i = 0; i < 3; i++) cs.add(Api.importAndWait(r, i, src));
        // CapCut puts an end card on its videos: its default end trim (2 s) is set on new clips
        JsonValue e0 = cs.get(0).get("edit");
        check(e0.get("start").is(0) && Math.abs(e0.dbl("end") - 2.0) < 0.15 && e0.truthy("from_site"), cs.get(0).opt("edit"));
        String first = base + "/clips/" + cs.get(0).str("id");
        for (JsonValue bad : List.of(JsonValue.obj("speed", 3), JsonValue.obj("start", -1), JsonValue.obj("start", 2, "end", 2.1), JsonValue.obj("end", "x")))
            eq(VideoHelp.post(first, JsonValue.obj("edit", bad)), 400, bad);
        ok(first, JsonValue.obj("edit", JsonValue.obj("start", 0.5, "end", 3.5, "speed", 2)));   // 3 s at double speed = 1.5 s
        ok(base + "/clips/" + cs.get(1).str("id"), JsonValue.obj("edit", JsonValue.obj("start", 0, "end", 0, "mute", true)));      // whole clip, no sound = 4 s
        ok(base + "/clips/" + cs.get(2).str("id"), JsonValue.obj("edit", JsonValue.obj("skip", true)));                            // left out
        JsonValue b = Api.built(r);
        check(5.2 < b.dbl("final_duration") && b.dbl("final_duration") < 5.9, b.get("final_duration"));
        Media.checkSpec(ctx.data.resolve(b.str("final")), 1080, 1920);
        for (JsonValue c : cs) ok(base + "/clips/" + c.str("id"), JsonValue.obj("edit", JsonValue.obj("skip", true)));
        Http.Res d = Http.call("POST", base + "/build");
        check(d.status() == 400 && d.error().contains("left out"), d);
        JsonValue reset = ok(first, JsonValue.obj("edit", null)).get("edit");   // no edit = the whole clip, its end saved
        check(reset.get("start").is(0) && Math.abs(reset.dbl("end") - cs.get(0).dbl("duration")) < 0.01, reset);
        // a site's start/end marks are set in Connections (with its watermark areas)
        ok("/api/sites/kling/watermarks", JsonValue.obj("trim_start", 1.5, "trim_end", 0));
        JsonValue k = VideoHelp.site("kling");
        check(k.get("trim_start").is(1.5) && k.get("trim_end").is(0) && k.truthy("trim_own") && k.truthy("watermarks"), k);
        eq(VideoHelp.post("/api/sites/kling/watermarks", JsonValue.obj("trim_start", 40)), 400);
        ok("/api/sites/kling/watermarks", JsonValue.obj("reset", true));
        eq(VideoHelp.site("kling").get("trim_start"), 0);
        Api.delete(base);
        Api.delete("/api/projects/" + p.str("id"));
    }

    private static JsonValue span(double from, double to) { return JsonValue.obj("from", from, "to", to); }

    /** Cutting parts out of the middle of a clip, and sites' timed marks (several ranges) set on new clips. */
    static void cuts(TestContext ctx) {
        for (JsonValue bad : List.of(JsonValue.arr(span(1, 0.5)), JsonValue.arr(JsonValue.obj("from", 0, "to", 1, "end", true)), JsonValue.arr(span(-1, 1))))
            eq(VideoHelp.post("/api/sites/kling/watermarks", JsonValue.obj("times", bad)), 400, bad);
        // Kling, for this test: a logo for the first 0.5 s, a flash at 1.5–2 s, and an end card in the last 1 s
        ok("/api/sites/kling/watermarks", JsonValue.obj("times", JsonValue.arr(JsonValue.obj("from", 0, "to", 0.5), JsonValue.obj("from", 1.5, "to", 2), JsonValue.obj("from", 1, "to", 0, "end", true))));
        JsonValue k = VideoHelp.site("kling");
        check(k.get("times").size() == 3 && k.get("trim_start").is(0.5) && k.get("trim_end").is(1), k);
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Cuts", "topic", "t", "site", "kling", "format", "vertical"));
        eq(p.get("times").size(), 3, p.opt("times"));
        JsonValue r = Api.newReel(p.str("id"), "Cut check", List.of("a", "b"));
        String base = "/api/reels/" + r.str("id");
        JsonValue c = Api.importAndWait(r, 0, Media.makeVideo(ctx.tmp().resolve("c4.mp4"), 540, 960, 4, true, 30));
        JsonValue e = c.get("edit");
        check(e.get("start").is(0.5) && Math.abs(e.dbl("end") - 3.0) < 0.05 && e.get("cuts").is(JsonValue.arr(span(1.5, 2.0))), e);   // 0.5–3.0 without 1.5–2.0 = 2 s
        eq(VideoHelp.post(base + "/clips/" + c.str("id"), JsonValue.obj("edit", JsonValue.obj("start", 0, "end", 4, "cuts", JsonValue.arr(span(2, 1))))), 400);
        JsonValue c2 = Api.importAndWait(r, 1, Media.makeVideo(ctx.tmp().resolve("c4b.mp4"), 540, 960, 4, true, 30));
        ok(base + "/clips/" + c2.str("id"), JsonValue.obj("edit", JsonValue.obj("start", 0, "end", 4, "cuts", JsonValue.arr(JsonValue.obj("from", 1, "to", 2), JsonValue.obj("from", 3, "to", 3.5)))));   // 4 − 1 − 0.5 = 2.5 s
        JsonValue b = Api.built(r);
        check(4.3 < b.dbl("final_duration") && b.dbl("final_duration") < 4.8, b.get("final_duration"));   // 2 + 2.5 s
        Media.checkSpec(ctx.data.resolve(b.str("final")), 1080, 1920);
        // a project's own timed marks win over its site's
        ok("/api/projects", JsonValue.obj("id", p.get("id"), "times", JsonValue.arr(JsonValue.obj("from", 0, "to", 1))));
        JsonValue c3 = Api.newReel(p.str("id"), "Own marks", List.of("a"));
        JsonValue e3 = Api.importAndWait(c3, 0, Media.makeVideo(ctx.tmp().resolve("c4c.mp4"), 540, 960, 4, true, 30)).get("edit");
        check(e3.get("start").is(1) && Math.abs(e3.dbl("end") - 4) < 0.05 && !e3.truthy("cuts"), e3);
        ok("/api/sites/kling/watermarks", JsonValue.obj("reset", true));
        for (JsonValue x : List.of(r, c3)) Api.delete("/api/reels/" + x.str("id"));
        Api.delete("/api/projects/" + p.str("id"));
    }
}
