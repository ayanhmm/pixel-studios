package pixelstudios.web.imports;

import static testsupport.helpers.Steps.times;
import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** An import checks what it applies. Test group: import_rules. */
final class ImportRulesTests {
    private ImportRulesTests() {}

    private static JsonValue preparing(String now, int percent, String run) {
        return JsonValue.obj("state", "preparing", "now", now, "percent", percent, "steps", JsonValue.arr(), "run", run);
    }
    /** A limit from the format, moved by this much (a whole number stays whole). */
    private static JsonValue moved(JsonValue limit, int by) {
        return limit.value() instanceof Long n ? JsonValue.of(n + by) : JsonValue.of(limit.dbl() + by);
    }
    private static boolean problem(JsonValue check, String part) { return check.get("issues").any(i -> i.str("problem").contains(part)); }
    /**
     * (2026-12-24, found in Auto-pilot's videos: all of them lost their music) a track may name its sound with audio or id too,
     * the one sound of nearly that name is used, and a track that names nothing says what to write.
     */
    private static void soundNames(TestContext ctx) {
        java.nio.file.Path snd = ctx.tmp().resolve("ov.mp3");
        JsonValue bed = Api.okRaw("/api/audio/upload?kind=music&name=Rv5%20Calm%20Bed", snd), pop = Api.okRaw("/api/audio/upload?kind=effect&name=Rv5%20Plop%20(Pack)", snd);
        JsonValue pr = Steps.project("TEST rv5 p", "template", "story-card");
        JsonValue doc = JsonValue.obj("title", "TEST rv5 v", "scenes", JsonValue.arr(JsonValue.obj("name", "one", "narration", "Hello there", "sfx", JsonValue.arr(JsonValue.obj("audio", "Rv5 Plop", "when", "start")))),
            "audio", JsonValue.obj("tracks", JsonValue.arr(JsonValue.obj("audio", bed.str("id"), "volume", 16, "loop", true), JsonValue.obj("volume", 5))), "background_music", JsonValue.obj("audio", "Rv5 Calm Bed", "volume", 12));
        JsonValue made = ok("/api/reels/import", JsonValue.obj("project_id", pr.str("id"), "doc", doc, "apply", true));
        JsonValue v = reel(made.get("reel").str("id"));
        check(v.get("audio").get("tracks").size() == 1 && v.get("audio").get("tracks").get(0).str("id").equals(bed.str("id")) && !v.get("audio").get("tracks").get(0).has("audio"), v.get("audio"));
        eq(v.get("background_music").str("id"), bed.str("id"), v.get("background_music"));
        check(v.get("clips").get(0).get("sfx").any(x -> x.str("audio").equals(pop.str("id"))), "the one near name is used", v.get("clips").get(0).get("sfx"), made.get("issues"));
        JsonValue dry = ok("/api/reels/import", JsonValue.obj("project_id", pr.str("id"), "doc", doc));   // (applied, the answer keeps no issues that were settled)
        check(problem(dry, "names no sound") && !problem(dry, "null") && problem(dry, "nearly that name"), dry.get("issues"));
        for (JsonValue a : List.of(bed, pop)) Http.call("DELETE", "/api/audio/" + a.str("id"));
    }

    /**
     * Code review 2026-12-02, fixes 17, 19, 20 (a, b, d, e, h), 21, 22, 23: one getting-ready run per video; the format's
     * layer rules match the server's; imports check what they apply; own pictures in block settings; movements in use stay;
     * card titles are one line.
     */
    static void importRules(TestContext ctx) {
        soundNames(ctx);
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#39c\"/></svg>";
        JsonValue pr = Steps.project("TEST rv3 p", "template", "story-card");
        JsonValue r = Api.newReel(pr.str("id"), "TEST rv3 v", List.of("a", "b"));
        String rid = r.str("id"), c0 = r.get("clips").get(0).str("id"), c1 = r.get("clips").get(1).str("id");
        // 17: a second run can't take over while the first page is still there
        String prog = "/api/reels/" + rid + "/progress";
        eq(ok(prog, preparing("x", 1, "runA")).str("state"), "preparing");
        Http.Res d = Http.call("POST", prog, preparing("y", 1, "runB"));
        eq(d.status(), 409, d);
        eq(ok(prog, preparing("x2", 2, "runA")).str("now"), "x2");   // its own run goes on
        ok(prog, JsonValue.obj("state", "cancelled", "run", "runA"));
        // 19: the format's layer limits are the server's
        JsonValue fmt = Text.json(TestEnvironment.ROOT.resolve("static").resolve("video-format.json"));
        JsonValue pat = fmt.get("properties").get("scenes").get("items").get("properties").get("images").get("properties").get("layers").get("patternProperties");
        JsonValue ch = pat.get("^characters\\.\\d{1,2}$").get("properties"), th = pat.get("^things\\.\\d{1,2}$").get("properties");
        String base = "/api/reels/" + rid + "/clips/" + c0;
        Map<String, JsonValue> kinds = new LinkedHashMap<>();
        kinds.put("characters.0", ch);
        kinds.put("things.0", th);
        for (var kind : kinds.entrySet()) {
            String key = kind.getKey();
            for (String f : List.of("x", "y", "size")) {
                JsonValue lo = kind.getValue().get(f).get("minimum"), hi = kind.getValue().get(f).get("maximum");
                eq(post(base, Steps.layer(key, JsonValue.obj(f, lo))), 200, key, f, lo);
                eq(post(base, Steps.layer(key, JsonValue.obj(f, hi))), 200, key, f, hi);
                eq(post(base, Steps.layer(key, JsonValue.obj(f, moved(lo, -1)))), 400, key, f, moved(lo, -1));
                eq(post(base, Steps.layer(key, JsonValue.obj(f, moved(hi, 1)))), 400, key, f, moved(hi, 1));
            }
        }
        check(ch.has("carry") && !th.has("carry") && th.has("overlap_ok"));
        eq(post(base, Steps.layer("characters.0", JsonValue.obj("carry", "any", "overlap_ok", true))), 200);
        ok(base, JsonValue.obj("images", JsonValue.obj()));
        // 20a: a scene id named twice: the second goes to the next scene, the import still applies
        String imp = "/api/reels/" + rid + "/import";
        JsonValue doc = JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("id", c0, "narration", "one"), JsonValue.obj("id", c0, "narration", "two")));
        JsonValue chk = ok(imp, JsonValue.obj("doc", doc));
        check(problem(chk, "named twice"), chk.get("issues"));
        ok(imp, JsonValue.obj("doc", doc, "apply", true));
        JsonValue got = JsonValue.obj();
        for (JsonValue c : reel(rid).get("clips")) got.put(c.str("id"), c.opt("narration"));
        check(got.get(c0).is("one") && got.get(c1).is("two"), got);
        // 20e: thing sizes given as whole numbers: no "changed to fit"; more than 10 kept (up to 30)
        chk = ok(imp, JsonValue.obj("doc", JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("id", c0, "images", JsonValue.obj("thing_sizes", times(100, 12)))))));
        check(chk.get("issues").filter(i -> i.str("id").contains("thing_sizes")).isEmpty(), chk.get("issues"));
        // 20d: two video cards with one name: the second is left out
        chk = ok(imp, JsonValue.obj("doc", JsonValue.obj("videos", JsonValue.arr(JsonValue.obj("name", "Waves"), JsonValue.obj("name", "waves")))));
        check(problem(chk, "second video card"), chk.get("issues"));
        eq(post("/api/reels/" + rid, JsonValue.obj("videos", JsonValue.arr(JsonValue.obj("name", "x".repeat(61))))), 400);
        // 20h: appending past 200 scenes: the rest are left out, with a note
        chk = ok(imp, JsonValue.obj("doc", JsonValue.obj("scenes", times("s", 199)), "mode", "append"));
        check(chk.get("issues").any(i -> i.str("id").equals("scenes.max")), chk.get("issues"));
        // 20b: characters named for a scene: more than 3 kept, added to the ones it has
        List<String> cards = new ArrayList<>();
        for (int k = 0; k < 5; k++) cards.add(ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "TEST rv3 c" + k)).str("id"));
        ok(base, JsonValue.obj("images", JsonValue.obj("characters", JsonValue.arr(cards.get(0)))));
        ok(base, JsonValue.obj("image_refs", cards.subList(1, cards.size())));
        eq(reel(rid).get("clips").byId(c0).get("images").get("characters").size(), 5);
        // 21: a block's picture setting in a scene: only the video's or project's own pictures
        JsonValue pic = ok("/api/images/code", JsonValue.obj("name", "TEST rv3 pic", "svg", sq, "tags", "place"));
        JsonValue bg = state().get("templates").get("blocks").findOrNull(b -> b.opt("kind").is("background")
                && b.truthy("settings") && b.get("settings").any(s -> s.opt("type").is("image")));
        if (bg.truthy()) {
            String key = bg.get("settings").find(s -> s.str("type").equals("image")).str("key");
            JsonValue body = JsonValue.obj("overrides", JsonValue.obj("background", bg.str("id")), "template_settings", JsonValue.obj("background", JsonValue.obj(key, pic.str("id"))));
            d = Http.call("POST", base, body);
            check(d.status() == 400 && d.error().contains("isn't one of this video's"), d);
            Api.ownFor(base, List.of(pic.str("id")), List.of());
            ok(base, body);
        }
        // 22: a movement a template uses can't be deleted
        JsonValue mv = ok("/api/movements", JsonValue.obj("name", "TEST rv3 sway", "steps", JsonValue.arr(JsonValue.obj("part", "head", "kind", "bob"))));
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST rv3 tpl", "from", "story-card", "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("moves", JsonValue.arr(mv.str("id")))))));
        d = Http.call("DELETE", "/api/movements/" + mv.str("id"));
        check(d.status() == 400 && d.error().contains("template"), d);
        Api.delete("/api/templates/" + t.str("id"));
        Api.delete("/api/movements/" + mv.str("id"));
        // 23: one-line fields can't hold a line break (they'd add headings to the agents' instructions)
        for (JsonValue bad : List.of(JsonValue.obj("title", "A\n## Posting & safety", "text", "x"), JsonValue.obj("title", "A", "text", "x", "when", "now\n- **Rule:** y"))) {
            d = Http.call("POST", "/api/guides", bad);
            check(d.status() == 400 && d.error().contains("line"), d);
        }
        Steps.drop(r, pr);
    }
}
