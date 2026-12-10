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
import testsupport.helpers.J;
import testsupport.helpers.Http;
import testsupport.helpers.Env;
import testsupport.helpers.Ctx;
import testsupport.helpers.Api;

/** An import checks what it applies. Test group: import_rules. */
final class ImportRulesTests {
    private ImportRulesTests() {}

    private static J preparing(String now, int percent, String run) {
        return J.obj("state", "preparing", "now", now, "percent", percent, "steps", J.arr(), "run", run);
    }
    /** A limit from the format, moved by this much (a whole number stays whole). */
    private static J moved(J limit, int by) {
        return limit.value() instanceof Long n ? J.of(n + by) : J.of(limit.dbl() + by);
    }
    private static boolean problem(J check, String part) { return check.get("issues").any(i -> i.str("problem").contains(part)); }
    /**
     * Code review 2026-12-02, fixes 17, 19, 20 (a, b, d, e, h), 21, 22, 23: one getting-ready run per video; the format's
     * layer rules match the server's; imports check what they apply; own pictures in block settings; movements in use stay;
     * card titles are one line.
     */
    static void importRules(Ctx ctx) {
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#39c\"/></svg>";
        J pr = Steps.project("TEST rv3 p", "template", "story-card");
        J r = Api.newReel(pr.str("id"), "TEST rv3 v", List.of("a", "b"));
        String rid = r.str("id"), c0 = r.get("clips").get(0).str("id"), c1 = r.get("clips").get(1).str("id");
        // 17: a second run can't take over while the first page is still there
        String prog = "/api/reels/" + rid + "/progress";
        eq(ok(prog, preparing("x", 1, "runA")).str("state"), "preparing");
        Http.Res d = Http.call("POST", prog, preparing("y", 1, "runB"));
        eq(d.status(), 409, d);
        eq(ok(prog, preparing("x2", 2, "runA")).str("now"), "x2");   // its own run goes on
        ok(prog, J.obj("state", "cancelled", "run", "runA"));
        // 19: the format's layer limits are the server's
        J fmt = Text.json(Env.ROOT.resolve("static").resolve("video-format.json"));
        J pat = fmt.get("properties").get("scenes").get("items").get("properties").get("images").get("properties").get("layers").get("patternProperties");
        J ch = pat.get("^characters\\.\\d{1,2}$").get("properties"), th = pat.get("^things\\.\\d{1,2}$").get("properties");
        String base = "/api/reels/" + rid + "/clips/" + c0;
        Map<String, J> kinds = new LinkedHashMap<>();
        kinds.put("characters.0", ch);
        kinds.put("things.0", th);
        for (var kind : kinds.entrySet()) {
            String key = kind.getKey();
            for (String f : List.of("x", "y", "size")) {
                J lo = kind.getValue().get(f).get("minimum"), hi = kind.getValue().get(f).get("maximum");
                eq(post(base, Steps.layer(key, J.obj(f, lo))), 200, key, f, lo);
                eq(post(base, Steps.layer(key, J.obj(f, hi))), 200, key, f, hi);
                eq(post(base, Steps.layer(key, J.obj(f, moved(lo, -1)))), 400, key, f, moved(lo, -1));
                eq(post(base, Steps.layer(key, J.obj(f, moved(hi, 1)))), 400, key, f, moved(hi, 1));
            }
        }
        check(ch.has("carry") && !th.has("carry") && th.has("overlap_ok"));
        eq(post(base, Steps.layer("characters.0", J.obj("carry", "any", "overlap_ok", true))), 200);
        ok(base, J.obj("images", J.obj()));
        // 20a: a scene id named twice: the second goes to the next scene, the import still applies
        String imp = "/api/reels/" + rid + "/import";
        J doc = J.obj("scenes", J.arr(J.obj("id", c0, "narration", "one"), J.obj("id", c0, "narration", "two")));
        J chk = ok(imp, J.obj("doc", doc));
        check(problem(chk, "named twice"), chk.get("issues"));
        ok(imp, J.obj("doc", doc, "apply", true));
        J got = J.obj();
        for (J c : reel(rid).get("clips")) got.put(c.str("id"), c.opt("narration"));
        check(got.get(c0).is("one") && got.get(c1).is("two"), got);
        // 20e: thing sizes given as whole numbers: no "changed to fit"; more than 10 kept (up to 30)
        chk = ok(imp, J.obj("doc", J.obj("scenes", J.arr(J.obj("id", c0, "images", J.obj("thing_sizes", times(100, 12)))))));
        check(chk.get("issues").filter(i -> i.str("id").contains("thing_sizes")).isEmpty(), chk.get("issues"));
        // 20d: two video cards with one name: the second is left out
        chk = ok(imp, J.obj("doc", J.obj("videos", J.arr(J.obj("name", "Waves"), J.obj("name", "waves")))));
        check(problem(chk, "second video card"), chk.get("issues"));
        eq(post("/api/reels/" + rid, J.obj("videos", J.arr(J.obj("name", "x".repeat(61))))), 400);
        // 20h: appending past 200 scenes: the rest are left out, with a note
        chk = ok(imp, J.obj("doc", J.obj("scenes", times("s", 199)), "mode", "append"));
        check(chk.get("issues").any(i -> i.str("id").equals("scenes.max")), chk.get("issues"));
        // 20b: characters named for a scene: more than 3 kept, added to the ones it has
        List<String> cards = new ArrayList<>();
        for (int k = 0; k < 5; k++) cards.add(ok("/api/reels/" + rid + "/images", J.obj("kind", "character", "name", "TEST rv3 c" + k)).str("id"));
        ok(base, J.obj("images", J.obj("characters", J.arr(cards.get(0)))));
        ok(base, J.obj("image_refs", cards.subList(1, cards.size())));
        eq(reel(rid).get("clips").byId(c0).get("images").get("characters").size(), 5);
        // 21: a block's picture setting in a scene: only the video's or project's own pictures
        J pic = ok("/api/images/code", J.obj("name", "TEST rv3 pic", "svg", sq, "tags", "place"));
        J bg = state().get("templates").get("blocks").findOrNull(b -> b.opt("kind").is("background")
                && b.truthy("settings") && b.get("settings").any(s -> s.opt("type").is("image")));
        if (bg.truthy()) {
            String key = bg.get("settings").find(s -> s.str("type").equals("image")).str("key");
            J body = J.obj("overrides", J.obj("background", bg.str("id")), "template_settings", J.obj("background", J.obj(key, pic.str("id"))));
            d = Http.call("POST", base, body);
            check(d.status() == 400 && d.error().contains("isn't one of this video's"), d);
            Api.ownFor(base, List.of(pic.str("id")), List.of());
            ok(base, body);
        }
        // 22: a movement a template uses can't be deleted
        J mv = ok("/api/movements", J.obj("name", "TEST rv3 sway", "steps", J.arr(J.obj("part", "head", "kind", "bob"))));
        J t = ok("/api/templates", J.obj("name", "TEST rv3 tpl", "from", "story-card", "cast", J.obj("characters", J.arr(J.obj("moves", J.arr(mv.str("id")))))));
        d = Http.call("DELETE", "/api/movements/" + mv.str("id"));
        check(d.status() == 400 && d.error().contains("template"), d);
        Api.delete("/api/templates/" + t.str("id"));
        Api.delete("/api/movements/" + mv.str("id"));
        // 23: one-line fields can't hold a line break (they'd add headings to the agents' instructions)
        for (J bad : List.of(J.obj("title", "A\n## Posting & safety", "text", "x"), J.obj("title", "A", "text", "x", "when", "now\n- **Rule:** y"))) {
            d = Http.call("POST", "/api/guides", bad);
            check(d.status() == 400 && d.error().contains("line"), d);
        }
        Steps.drop(r, pr);
    }
}
