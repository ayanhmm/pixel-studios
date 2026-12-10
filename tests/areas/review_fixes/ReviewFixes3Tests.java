package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Env;
import helpers.Http;
import helpers.J;
import helpers.Text;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static areas.review_fixes.Shared.post;
import static areas.review_fixes.Shared.times;
import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Api.state;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: review_fixes_3, review_fixes_4, studio_requests_dec2. */
final class ReviewFixes3Tests {
    private ReviewFixes3Tests() {}

    private static J preparing(String now, int percent, String run) {
        return J.obj("state", "preparing", "now", now, "percent", percent, "steps", J.arr(), "run", run);
    }

    /** A limit from the format, moved by this much (a whole number stays whole). */
    private static J moved(J limit, int by) {
        return limit.value() instanceof Long n ? J.of(n + by) : J.of(limit.dbl() + by);
    }

    private static J layer(String key, J value) { return J.obj("images", J.obj("layers", J.obj(key, value))); }

    private static boolean problem(J check, String part) { return check.get("issues").any(i -> i.str("problem").contains(part)); }

    /**
     * Code review 2026-12-02, fixes 17, 19, 20 (a, b, d, e, h), 21, 22, 23: one getting-ready run per video; the format's
     * layer rules match the server's; imports check what they apply; own pictures in block settings; movements in use stay;
     * card titles are one line.
     */
    static void reviewFixes3(Ctx ctx) {
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#39c\"/></svg>";
        J pr = Shared.project("TEST rv3 p", "template", "story-card");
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
                eq(post(base, layer(key, J.obj(f, lo))), 200, key, f, lo);
                eq(post(base, layer(key, J.obj(f, hi))), 200, key, f, hi);
                eq(post(base, layer(key, J.obj(f, moved(lo, -1)))), 400, key, f, moved(lo, -1));
                eq(post(base, layer(key, J.obj(f, moved(hi, 1)))), 400, key, f, moved(hi, 1));
            }
        }
        check(ch.has("carry") && !th.has("carry") && th.has("overlap_ok"));
        eq(post(base, layer("characters.0", J.obj("carry", "any", "overlap_ok", true))), 200);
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
        Shared.drop(r, pr);
    }

    /** Code review 2026-12-02 #33: very deep JSON is refused, not a crash. */
    static void reviewFixes4(Ctx ctx) {
        String deep = "[".repeat(5000) + "]".repeat(5000);
        Http.Res d = Http.raw("POST", "/api/settings", deep.getBytes(StandardCharsets.UTF_8), Map.of("Content-Type", "application/json"));
        check(d.status() == 400 && d.json().opt("error").is("Bad JSON"), d);
        check(Api.get("/api/watcher").num("scans") >= 0);
    }

    /**
     * 2026-12-02 (Ayan's eight): a project's word-timing model; a video's own voice cards; a template's motion on top
     * and a scene's own (none kept); the big text and captions in Layers; the Custom layout.
     */
    static void studioRequestsDec2(Ctx ctx) {
        J pr = Shared.project("TEST dec2 p", "template", "story-card");
        String pid = pr.str("id");
        // word timing: "" (the first), "none", or a word-timing model
        eq(ok("/api/projects", J.obj("id", pid, "timing_model", "none")).str("timing_model"), "none");
        Http.Res d = Http.call("POST", "/api/projects", J.obj("id", pid, "timing_model", "no-such-model"));
        check(d.status() == 400 && d.error().contains("timing_model"), d);
        ok("/api/projects", J.obj("id", pid, "timing_model", ""));
        J r = Api.newReel(pid, "TEST dec2 v", List.of("one", "two"));
        String rid = r.str("id"), c0 = r.get("clips").get(0).str("id");
        String base = "/api/reels/" + rid + "/clips/" + c0;
        // a video's own voices: its scenes can pick them
        J v = ok("/api/reels/" + rid, J.obj("voices", J.arr(J.obj("name", "Kid", "default", true))));
        String vid = v.get("voices").get(0).str("id");
        eq(ok(base, J.obj("voice_pick", vid)).str("voice_pick"), vid);
        d = Http.call("POST", base, J.obj("voice_pick", "pv-nope"));
        check(d.status() == 400 && d.error().contains("video's or project's"), d);
        ok(base, J.obj("voice_pick", ""));
        // a template's motion on top; a bad one refused
        J t = ok("/api/templates", J.obj("name", "TEST dec2 tpl", "from", "story-card", "bg_motion", J.arr("snow", "rain")));
        String tid = t.str("id");
        eq(t.get("bg_motion"), List.of("snow", "rain"), t);
        d = Http.call("POST", "/api/templates", J.obj("id", tid, "bg_motion", J.arr("lava")));
        check(d.status() == 400 && d.error().contains("bg_motion"), d);
        check(!ok("/api/templates", J.obj("id", tid, "bg_motion", J.arr())).has("bg_motion"));
        // a scene's own "no motion" is kept (over its template's)
        J got = ok(base, J.obj("bg", J.obj("motion", J.arr())));
        eq(reel(rid).get("clips").byId(c0).get("bg"), J.obj("motion", J.arr()), got);
        // the big text and captions in Layers: their order or hidden, nothing else
        ok(base, J.obj("images", J.obj("layers", J.obj("text", J.obj("z", 2), "captions", J.obj("hide", true)))));
        d = Http.call("POST", base, layer("text", J.obj("size", 5)));
        check(d.status() == 400 && d.error().contains("only x, y"), d);
        eq(ok("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("z", 5)), "layers", J.obj("text", J.obj("z", 1))))).get("cast").get("layers"),
                J.obj("text", J.obj("z", 1)));
        d = Http.call("POST", "/api/templates", J.obj("id", tid, "cast", J.obj("layers", J.obj("title", J.obj("z", 1)))));
        check(d.status() == 400 && d.error().contains("text and captions"), d);
        // the Custom layout: as many characters as the cast has
        J blk = state().get("templates").get("blocks").byId("custom-cast");
        check(blk.str("kind").equals("layout") && blk.str("motion").equals("custom"));
        J t2 = ok("/api/templates", J.obj("id", tid, "slots", J.obj("layout", "custom-cast"), "cast", J.obj("characters", J.arr(J.obj(), J.obj(), J.obj("x", 80)))));
        eq(t2.get("needs").get("characters"), 3, t2.get("needs"));
        Api.delete("/api/templates/" + tid);
        Shared.drop(r, pr);
    }
}
