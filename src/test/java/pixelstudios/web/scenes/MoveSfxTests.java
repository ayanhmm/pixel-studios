package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: move_sfx_elements. */
final class MoveSfxTests {
    private MoveSfxTests() {}

    /** A short tone saved into Connections → Audio as a sound effect. */
    static JsonValue effect(TestContext ctx, String file, int hz, String name) {
        Path tone = ctx.tmp().resolve(file);
        Media.ffmpeg("-f", "lavfi", "-i", "sine=f=" + hz + ":duration=0.2", tone);
        Http.Res r = Calls.upload("/api/audio/upload?kind=effect&name=" + name, Text.bytes(tone), file);
        check(r.status() == 200, r);
        return r.json();
    }

    private static List<String> elementIds(JsonValue spec) { return spec.get("elements").strs("element"); }

    /**
     * 2026-12-01: sounds on a rigged picture's movements (checked, kept); more sound times per scene; background
     * elements: BG elements blocks, a template's and a scene's elements (checked, names made ids, in the spec and the
     * instructions), a block in use can't be deleted.
     */
    static void moveSfxElements(TestContext ctx) {
        JsonValue au = effect(ctx, "step.mp3", 440, "TEST%20step");
        String sound = au.str("id");
        String rig = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><g id=\"ps-leg-l\"><rect width=\"2\" height=\"5\"/></g>"
                + "<g id=\"ps-leg-r\"><rect x=\"4\" width=\"2\" height=\"5\"/></g><g id=\"ps-eyes\"><rect y=\"8\" width=\"3\" height=\"1\"/></g></svg>";
        JsonValue im = ok("/api/images/code", JsonValue.obj("name", "TEST walker", "svg", rig, "tags", "character"));
        String image = "/api/images/" + im.str("id");
        JsonValue snd = JsonValue.arr(JsonValue.obj("audio", sound, "when", "each", "every", 2, "offset", 0.05, "volume", 80), JsonValue.obj("audio", sound, "when", "end"));
        JsonValue x = ok(image, JsonValue.obj("moves", JsonValue.obj("moves", JsonValue.obj("walk", JsonValue.obj("sfx", snd), "blink", JsonValue.obj("sfx", JsonValue.arr(JsonValue.obj("audio", sound, "when", "start")))))));
        eq(x.get("moves").get("moves").get("walk").get("sfx"), snd, x.get("moves"));
        x = ok(image, JsonValue.obj("moves", JsonValue.obj("custom", JsonValue.arr(JsonValue.obj("movement", "m-head-bob", "sfx", JsonValue.arr(JsonValue.obj("audio", sound, "when", "each")))))));
        eq(x.get("moves").get("custom").get(0).get("sfx"), JsonValue.arr(JsonValue.obj("audio", sound, "when", "each")), x.get("moves"));
        for (JsonValue bad : JsonValue.arr(JsonValue.arr(JsonValue.obj("audio", "nope", "when", "start")), JsonValue.arr(JsonValue.obj("audio", sound, "when", "noon")), JsonValue.arr(JsonValue.obj("audio", sound, "when", "each", "every", 0)),
                JsonValue.arr(JsonValue.obj("audio", sound, "when", "each", "every", 1.5)), JsonValue.arr(JsonValue.obj("audio", sound, "when", "start", "offset", 31)),
                JsonValue.arr(JsonValue.obj("audio", sound, "when", "start", "volume", 301)), JsonValue.arr(JsonValue.obj("audio", sound, "when", "start", "loud", 1)),
                Calls.times(JsonValue.obj("audio", sound, "when", "start"), 5), "x"))
            check(Calls.post(image, JsonValue.obj("moves", JsonValue.obj("moves", JsonValue.obj("walk", JsonValue.obj("sfx", bad))))) == 400, bad);
        // sound times: up to 48 a scene (a template's 12 and its pictures' movements')
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST el p", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = Api.newReel(p.str("id"), "TEST el v", List.of("a", "b"));
        String rid = r.str("id"), c0 = r.get("clips").get(0).str("id");
        String times = "/api/reels/" + rid + "/sfx-times";
        ok(times, JsonValue.obj("clips", JsonValue.obj(c0, IntStream.range(0, 48).mapToObj(k -> JsonValue.obj("audio", sound, "at", k * 0.2)).toList())));
        check(Calls.post(times, JsonValue.obj("clips", JsonValue.obj(c0, Calls.times(JsonValue.obj("audio", sound, "at", 1), 49)))) == 400);
        elements(rid, c0, im);
        Api.delete("/api/reels/" + rid);
        Api.delete(image);
    }

    /** BG elements blocks: built in, with settings and instructions; your own copy; on templates and scenes. */
    private static void elements(String rid, String c0, JsonValue im) {
        JsonValue all = state().get("templates");
        List<JsonValue> els = all.get("blocks").filter(b -> b.str("kind").equals("bg_element"));
        List<String> ids = els.stream().map(b -> b.str("id")).toList();
        check(ids.containsAll(List.of("el-fly", "el-drift", "el-twinkle", "el-shine", "el-fall", "el-rise", "el-float", "el-sway", "el-spin", "el-flicker")), ids);
        check(els.stream().allMatch(b -> b.truthy("builtin") && b.truthy("instruction") && b.truthy("settings")));
        JsonValue mine = ok("/api/templates/blocks", JsonValue.obj("from", "el-fly", "name", "TEST crows", "values", JsonValue.obj("count", 5, "direction", "right to left")));
        check(mine.str("kind").equals("bg_element") && mine.get("settings").find(s -> s.str("key").equals("count")).get("default").is(5), mine);
        String mid = mine.str("id");
        check(Calls.post("/api/templates/blocks", JsonValue.obj("from", "el-fly", "name", "TEST bad", "values", JsonValue.obj("count", 99))) == 400);
        check(state().get("templates").get("blocks").any(b -> b.str("id").equals(mid)));
        // a template's elements: checked, names made ids, in its instructions
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST elements", "from", "story-card"));
        String tid = t.str("id"), iid = im.str("id");
        for (JsonValue bad : JsonValue.arr("x", JsonValue.arr(JsonValue.obj("element", "nope")), JsonValue.arr(JsonValue.obj("element", "slow-zoom-in")), JsonValue.arr(JsonValue.obj("element", "el-fly", "image", "nope")),
                JsonValue.arr(JsonValue.obj("element", "el-fly", "settings", JsonValue.obj("count", 0))), JsonValue.arr(JsonValue.obj("element", "el-fly", "settings", JsonValue.obj("wings", 2))),
                JsonValue.arr(JsonValue.obj("element", "el-fly", "colour", "x")), Calls.times(JsonValue.obj("element", "el-fly"), 9)))
            check(Calls.post("/api/templates", JsonValue.obj("id", tid, "elements", bad)) == 400, bad);
        JsonValue x = ok("/api/templates", JsonValue.obj("id", tid, "elements", JsonValue.arr(JsonValue.obj("element", "Twinkling", "image", iid, "settings", JsonValue.obj("count", 20)), JsonValue.obj("element", mid))));
        eq(x.get("elements"), JsonValue.arr(JsonValue.obj("element", "el-twinkle", "image", iid, "settings", JsonValue.obj("count", 20)), JsonValue.obj("element", mid)), x.get("elements"));
        String text = x.str("instructions");
        check(text.contains("20 cop(ies)") && text.contains("TEST walker") && text.contains("No picture is set yet"), text.substring(Math.max(0, text.length() - 400)));
        // in use: the block can't be deleted
        check(Calls.deleteStatus("/api/templates/blocks/" + mid) == 400);
        // a scene's own (its template pop-up): checked, kept, in its spec; null = the template's, [] = none
        String base = "/api/reels/" + rid + "/clips/" + c0;
        ok(base, JsonValue.obj("template", tid));
        JsonValue spec = get(base + "/template-spec");
        check(elementIds(spec).equals(List.of("el-twinkle", mid)) && spec.get("elements").get(0).get("picture").str("name").equals("TEST walker"), spec.opt("elements"));
        check(spec.get("elements").get(0).get("values").get("count").is(20) && spec.get("instructions").contains("Background element"), spec.get("elements").get(0));
        check(Calls.post(base, JsonValue.obj("elements", JsonValue.arr(JsonValue.obj("element", "nope")))) == 400);
        Api.ownFor(base, List.of(), List.of(JsonValue.obj("element", "el-shine")));
        JsonValue shine = JsonValue.arr(JsonValue.obj("element", "el-shine", "settings", JsonValue.obj("glow", "#ff0000")));
        JsonValue c = ok(base, JsonValue.obj("elements", shine));
        eq(c.get("elements"), shine, c.opt("elements"));
        eq(elementIds(get(base + "/template-spec")), List.of("el-shine"));
        eq(ok(base, JsonValue.obj("elements", JsonValue.arr())).get("elements"), JsonValue.arr());
        check(!get(base + "/template-spec").has("elements"));
        check(!ok(base, JsonValue.obj("elements", null)).has("elements"));
        // cleaning up: the template off, then the block can go
        ok("/api/templates", JsonValue.obj("id", tid, "elements", null));
        check(!state().get("templates").get("templates").byId(tid).has("elements"));
        ok(base, JsonValue.obj("template", ""));
        Api.delete("/api/templates/" + tid);
        Api.delete("/api/templates/blocks/" + mid);
    }
}
