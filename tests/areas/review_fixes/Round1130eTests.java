package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.J;
import helpers.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static areas.review_fixes.Shared.post;
import static areas.review_fixes.Shared.projectNow;
import static areas.review_fixes.Shared.refused;
import static areas.review_fixes.Shared.times;
import static helpers.Api.ok;
import static helpers.Api.state;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: round_1130e, round_1130f, round_1130g. */
final class Round1130eTests {
    private Round1130eTests() {}

    private static J chr(J one) { return J.obj("characters", J.arr(one)); }
    private static J thing(J one) { return J.obj("things", J.obj("items", J.arr(one))); }
    private static J point(int x, int y) { return J.obj("x", x, "y", y); }
    private static J twoPoints() { return J.arr(point(1, 1), point(2, 2)); }

    private static void refusedCasts(String tid, List<J> casts) {
        for (J bad : casts) eq(post("/api/templates", J.obj("id", tid, "cast", bad)), 400, bad);
    }

    /**
     * 2026-11-30 (latest): a project's named voices and a scene's pick (or the scene before's); a cast member's way in,
     * way out and path; how many things a template shows.
     */
    static void round1130e(Ctx ctx) {
        J p = Shared.project("TEST voices");
        String pid = p.str("id");
        for (J bad : List.of(J.arr(J.obj("name", "")), J.arr(J.obj("name", "A", "model", "lm-nope")), J.arr(J.obj("name", "A", "style", "shouty")),
                J.arr(J.obj("name", "A", "speed", 5)), J.arr(J.obj("name", "A", "default", true), J.obj("name", "B", "default", true)),
                J.arr(J.obj("name", "A", "colour", "red"))))
            eq(post("/api/projects", J.obj("id", pid, "voices", bad)), 400, bad);
        ok("/api/projects", J.obj("id", pid, "voices", J.arr(J.obj("name", "Narrator", "voice", "hf_alpha", "speed", 1.1, "default", true),
                J.obj("name", "Kid", "style", "expressive", "language", "hi"))));
        J vs = projectNow(pid).get("voices");
        check(vs.strs("name").equals(List.of("Narrator", "Kid")) && vs.all(v -> v.str("id").startsWith("pv-")) && vs.get(0).get("default").isTrue(), vs);
        J r = Api.newReel(pid, "TEST who speaks", List.of("a", "b"));
        String clip0 = "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(0).str("id");
        String clip1 = "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(1).str("id");
        eq(post(clip0, J.obj("voice_pick", "pv-nope")), 400);
        ok(clip0, J.obj("voice_pick", vs.get(1).str("id"), "narration", "Hello"));
        J x = ok(clip1, J.obj("voice_pick", "same"));
        eq(x.str("voice_pick"), "same");
        check(!ok(clip1, J.obj("voice_pick", "")).has("voice_pick"));
        Shared.deleteReel(r);
        check(!ok("/api/projects", J.obj("id", pid, "voices", J.arr())).has("voices"));
        // a cast member's way in, way out and path; how many things
        J t = ok("/api/templates", J.obj("name", "TEST motion", "from", "story-card"));
        String tid = t.str("id");
        refusedCasts(tid, List.of(chr(J.obj("enter", J.obj("style", "teleport"))), chr(J.obj("exit", J.obj("style", "fade", "at", 99))),
                chr(J.obj("path", J.obj("points", J.arr(point(1, 1)), "duration", 2))),
                chr(J.obj("path", J.obj("points", twoPoints(), "duration", 2, "mode", "bounce"))), J.obj("things", J.obj("count", 31)),
                thing(J.obj("enter", J.obj("style", "fade", "duration", 20)))));
        J t2 = ok("/api/templates", J.obj("id", tid, "cast", J.obj(
                "characters", J.arr(J.obj("enter", J.obj("style", "from-left", "duration", 1), "exit", J.obj("style", "fade", "at", 0.5),
                        "path", J.obj("points", J.arr(point(10, 0), point(90, 0)), "duration", 4, "mode", "pingpong"))),
                "things", J.obj("count", 2, "items", J.arr(J.obj("path", J.obj("points", J.arr(point(20, 30), point(80, 30)), "duration", 3, "mode", "loop"),
                        "enter", J.obj("style", "pop")))))));
        check(t2.get("cast").get("characters").get(0).get("path").str("mode").equals("pingpong") && t2.get("cast").get("things").num("count") == 2, t2.get("cast"));
        // movements only while it comes in, goes out or moves across
        String mvid = state().get("movements").find(m -> !m.truthy("action")).str("id");
        refusedCasts(tid, List.of(chr(J.obj("enter", J.obj("style", "fade", "moves", J.arr("mv-nope")))), chr(J.obj("exit", J.obj("style", "fade", "moves", "x"))),
                thing(J.obj("path", J.obj("points", twoPoints(), "duration", 2, "moves", times(mvid, 5))))));
        J t3 = ok("/api/templates", J.obj("id", tid, "cast", chr(J.obj("enter", J.obj("style", "block", "moves", J.arr(mvid)), "exit", J.obj("style", "fade", "moves", J.arr(mvid)),
                "path", J.obj("points", J.arr(point(10, 0), point(90, 0)), "duration", 4, "moves", J.arr(mvid))))));
        J first = t3.get("cast").get("characters").get(0);
        check(first.get("enter").get("moves").is(List.of(mvid)) && first.get("path").get("moves").is(List.of(mvid)), t3.get("cast"));
        Api.delete("/api/templates/" + tid);
        Shared.deleteProject(p);
    }

    /**
     * 2026-11-30 (Ayan's 4 points): any number of characters and things; Creation style (styles under headers, a
     * project's picks, what agents read); a scene's layers (place, size, turn, see-through, front/back, hidden).
     */
    static void round1130f(Ctx ctx) {
        // any number of characters and things (up to 20 and 30)
        J t = ok("/api/templates", J.obj("name", "TEST crowd", "from", "story-card"));
        String tid = t.str("id");
        List<J> seven = new ArrayList<>();
        for (int i = 0; i < 7; i++) seven.add(J.obj());
        J t2 = ok("/api/templates", J.obj("id", tid, "cast", J.obj("characters", seven, "things", J.obj("count", 25, "items", times(J.obj("x", 10), 25))),
                "needs_own", J.obj("characters", 7)));
        check(t2.get("cast").get("characters").size() == 7 && t2.get("cast").get("things").num("count") == 25, t2.get("cast"));
        eq(post("/api/templates", J.obj("id", tid, "needs_own", J.obj("characters", 21))), 400);
        Api.delete("/api/templates/" + tid);
        // creation style: headers, cards, samples, a project's picks
        J st = state();
        check(st.get("style_headers").contains("Visual style") && st.get("styles").isList(), st.opt("style_headers"));
        J sm = Api.get("/api/styles/samples").get("samples");
        check(sm.size() >= 12 && sm.get(0).keys().containsAll(Set.of("header", "title", "text", "have")), sm.get(0));
        refused("/api/styles", List.of(J.obj("header", "Visual style", "title", "", "text", "x"), J.obj("header", "Visual style", "title", "A", "text", ""),
                J.obj("header", "", "title", "A", "text", "x")));
        J a = ok("/api/styles", J.obj("header", "Visual style", "title", "TEST cel", "text", "Flat cel colours, crisp outlines."));
        J b = ok("/api/styles", J.obj("header", "Narration & tone", "title", "TEST warm", "text", "Like a grandparent telling a story."));
        String aid = a.str("id");
        check(aid.startsWith("cs-") && a.str("by").equals("you"), a);
        J h = ok("/api/styles/headers", J.obj("name", "TEST lettering")).get("headers");
        check(h.get(-1).is("TEST lettering") && post("/api/styles/headers", J.obj("name", "TEST lettering")) == 400);
        eq(post("/api/styles/headers/rename", J.obj("from", "Visual style", "to", "x")), 400);   // built in
        J lt = ok("/api/styles", J.obj("header", "TEST lettering", "title", "TEST brush", "text", "Brush lettering."));
        eq(post("/api/styles/headers/remove", J.obj("name", "TEST lettering")), 400);   // not while it has styles
        J p = Shared.project("TEST styled");
        String pid = p.str("id");
        for (Object bad : List.of(J.obj("Visual style", "cs-nope"), J.obj("Visual style", b.str("id")), "x"))
            eq(post("/api/projects", J.obj("id", pid, "styles", bad)), 400, bad);
        ok("/api/projects", J.obj("id", pid, "styles", J.obj("Visual style", aid, "Narration & tone", b.str("id"), "TEST lettering", lt.str("id"))));
        String txt = Api.get("/api/instructions?project=" + pid).str("enabled_text");
        check(txt.contains("## Creation style") && txt.contains("Visual style: TEST cel") && txt.contains("Flat cel colours"), txt);
        String lib = Text.read(ctx.data.resolve("work").resolve("creation-styles.md"));
        check(lib.contains("TEST cel") && lib.contains("## Narration & tone"), lib.substring(0, Math.min(300, lib.length())));
        ok("/api/styles/headers/rename", J.obj("from", "TEST lettering", "to", "TEST letters"));   // a header renamed: the project's pick follows
        J pr = projectNow(pid);
        check(pr.get("styles").opt("TEST letters").is(lt.str("id")) && !pr.get("styles").has("TEST lettering"), pr.get("styles"));
        eq(post("/api/styles/" + aid, J.obj("header", "Colour & light")), 400);   // picked under Visual style: can't move
        ok("/api/styles/" + aid, J.obj("text", "Flat cel colours, thick outlines."));
        check(Api.get("/api/instructions?project=" + pid).str("enabled_text").contains("thick outlines"));
        Api.delete("/api/styles/" + aid);   // deleted: the project's pick goes too
        pr = projectNow(pid);
        check(!pr.get("styles").has("Visual style"), pr.get("styles"));
        for (J x : List.of(b, lt)) Api.delete("/api/styles/" + x.str("id"));
        check(!projectNow(pid).has("styles"));
        ok("/api/styles/headers/remove", J.obj("name", "TEST letters"));
        // a scene's layers, and more characters than its template shows
        J r = Api.newReel(pid, "TEST layers", List.of("a"));
        String base = "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(0).str("id");
        for (J bad : List.of(layers("characters.0", J.obj("rotate", 200)), layers("things.0", J.obj("opacity", 0)), layers("sky", J.obj()),
                layers("characters.0", J.obj("spin", 1)), layers("characters.0", J.obj("y", 90)), layers("things.0", J.obj("hide", "yes")),
                layers("things.0", J.obj("z", 120)), J.obj("layers", "x")))
            eq(post(base, J.obj("images", bad)), 400, bad);
        J lay = J.obj("characters.0", J.obj("x", 30, "y", 5, "size", 70, "rotate", -10, "opacity", 80, "z", 2), "things.12", J.obj("hide", true, "z", 1), "things.1", J.obj());
        J x = ok(base, J.obj("images", J.obj("layers", lay)));
        eq(x.get("images").get("layers"), J.obj("characters.0", lay.get("characters.0"), "things.12", lay.get("things.12")), x.get("images"));   // empty ones left out
        ok(base, J.obj("images", J.obj("morphs", J.obj("characters.11", J.obj("flip", true)))));   // morphs for more than 3 characters / 10 things too
        Shared.drop(r, p);
    }

    private static J layers(String key, J value) { return J.obj("layers", J.obj(key, value)); }

    /**
     * 2026-11-30 (Ayan's 3 points): each cast member's own turn, see-through and order (the template's Layers), a thing's
     * own block settings, more ways in and out, how they speed up, facing the way it goes.
     */
    static void round1130g(Ctx ctx) {
        J t = ok("/api/templates", J.obj("name", "TEST each", "from", "story-card"));
        String tid = t.str("id");
        refusedCasts(tid, List.of(chr(J.obj("rotate", 200)), chr(J.obj("opacity", 0)), chr(J.obj("z", "front")), thing(J.obj("settings", J.obj("size", 50))),
                thing(J.obj("settings", "x")), chr(J.obj("enter", J.obj("style", "teleport"))), chr(J.obj("enter", J.obj("style", "bounce", "ease", "wobbly"))),
                chr(J.obj("path", J.obj("points", J.arr(point(1, 1), point(9, 1)), "duration", 2, "face", "yes")))));
        J cast = J.obj(
                "characters", J.arr(J.obj("x", 30, "lift", 5, "rotate", -12, "opacity", 80, "z", 3, "enter", J.obj("style", "bounce", "ease", "springy"),
                        "exit", J.obj("style", "fall", "at", 0.5, "duration", 0.8, "ease", "snappy"),
                        "path", J.obj("points", J.arr(point(10, 0), point(90, 0), point(40, 0)), "duration", 4, "mode", "pingpong", "ease", "linear", "face", true))),
                "things", J.obj("count", 2, "items", J.arr(J.obj("rotate", 15, "z", 1,
                        "settings", J.obj("enter", "fade", "backing", "card", "backing_colour", "#ffeeaa", "amount", 6),
                        "enter", J.obj("style", "wipe"), "exit", J.obj("style", "pop-out")))));
        J t2 = ok("/api/templates", J.obj("id", tid, "cast", cast));
        eq(t2.get("cast"), cast, t2.get("cast"));
        Api.delete("/api/templates/" + tid);
    }
}
