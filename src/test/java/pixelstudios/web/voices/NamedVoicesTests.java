package pixelstudios.web.voices;

import static testsupport.helpers.Steps.times;
import static testsupport.helpers.Steps.projectNow;
import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.ok;
import java.util.List;
import testsupport.helpers.Steps;
import testsupport.helpers.J;
import testsupport.helpers.Ctx;
import testsupport.helpers.Api;

/** A project's named voices, a scene's pick, and a cast member's way in and out. Test group: named_voices. */
final class NamedVoicesTests {
    private NamedVoicesTests() {}

    private static J twoPoints() { return J.arr(Steps.point(1, 1), Steps.point(2, 2)); }
    /**
     * 2026-11-30 (latest): a project's named voices and a scene's pick (or the scene before's); a cast member's way in,
     * way out and path; how many things a template shows.
     */
    static void namedVoices(Ctx ctx) {
        J p = Steps.project("TEST voices");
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
        Steps.deleteReel(r);
        check(!ok("/api/projects", J.obj("id", pid, "voices", J.arr())).has("voices"));
        // a cast member's way in, way out and path; how many things
        J t = ok("/api/templates", J.obj("name", "TEST motion", "from", "story-card"));
        String tid = t.str("id");
        Steps.refusedCasts(tid, List.of(Steps.chr(J.obj("enter", J.obj("style", "teleport"))), Steps.chr(J.obj("exit", J.obj("style", "fade", "at", 99))),
                Steps.chr(J.obj("path", J.obj("points", J.arr(Steps.point(1, 1)), "duration", 2))),
                Steps.chr(J.obj("path", J.obj("points", twoPoints(), "duration", 2, "mode", "bounce"))), J.obj("things", J.obj("count", 31)),
                Steps.thing(J.obj("enter", J.obj("style", "fade", "duration", 20)))));
        J t2 = ok("/api/templates", J.obj("id", tid, "cast", J.obj(
                "characters", J.arr(J.obj("enter", J.obj("style", "from-left", "duration", 1), "exit", J.obj("style", "fade", "at", 0.5),
                        "path", J.obj("points", J.arr(Steps.point(10, 0), Steps.point(90, 0)), "duration", 4, "mode", "pingpong"))),
                "things", J.obj("count", 2, "items", J.arr(J.obj("path", J.obj("points", J.arr(Steps.point(20, 30), Steps.point(80, 30)), "duration", 3, "mode", "loop"),
                        "enter", J.obj("style", "pop")))))));
        check(t2.get("cast").get("characters").get(0).get("path").str("mode").equals("pingpong") && t2.get("cast").get("things").num("count") == 2, t2.get("cast"));
        // movements only while it comes in, goes out or moves across
        String mvid = state().get("movements").find(m -> !m.truthy("action")).str("id");
        Steps.refusedCasts(tid, List.of(Steps.chr(J.obj("enter", J.obj("style", "fade", "moves", J.arr("mv-nope")))), Steps.chr(J.obj("exit", J.obj("style", "fade", "moves", "x"))),
                Steps.thing(J.obj("path", J.obj("points", twoPoints(), "duration", 2, "moves", times(mvid, 5))))));
        J t3 = ok("/api/templates", J.obj("id", tid, "cast", Steps.chr(J.obj("enter", J.obj("style", "block", "moves", J.arr(mvid)), "exit", J.obj("style", "fade", "moves", J.arr(mvid)),
                "path", J.obj("points", J.arr(Steps.point(10, 0), Steps.point(90, 0)), "duration", 4, "moves", J.arr(mvid))))));
        J first = t3.get("cast").get("characters").get(0);
        check(first.get("enter").get("moves").is(List.of(mvid)) && first.get("path").get("moves").is(List.of(mvid)), t3.get("cast"));
        Api.delete("/api/templates/" + tid);
        Steps.deleteProject(p);
    }
}
