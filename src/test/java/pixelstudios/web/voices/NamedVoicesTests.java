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
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** A project's named voices, a scene's pick, and a cast member's way in and out. Test group: named_voices. */
final class NamedVoicesTests {
    private NamedVoicesTests() {}

    private static JsonValue twoPoints() { return JsonValue.arr(Steps.point(1, 1), Steps.point(2, 2)); }
    /**
     * 2026-11-30 (latest): a project's named voices and a scene's pick (or the scene before's); a cast member's way in,
     * way out and path; how many things a template shows.
     */
    static void namedVoices(TestContext ctx) {
        JsonValue p = Steps.project("TEST voices");
        String pid = p.str("id");
        for (JsonValue bad : List.of(JsonValue.arr(JsonValue.obj("name", "")), JsonValue.arr(JsonValue.obj("name", "A", "model", "lm-nope")), JsonValue.arr(JsonValue.obj("name", "A", "style", "shouty")),
                JsonValue.arr(JsonValue.obj("name", "A", "speed", 5)), JsonValue.arr(JsonValue.obj("name", "A", "default", true), JsonValue.obj("name", "B", "default", true)),
                JsonValue.arr(JsonValue.obj("name", "A", "colour", "red"))))
            eq(post("/api/projects", JsonValue.obj("id", pid, "voices", bad)), 400, bad);
        ok("/api/projects", JsonValue.obj("id", pid, "voices", JsonValue.arr(JsonValue.obj("name", "Narrator", "voice", "hf_alpha", "speed", 1.1, "default", true),
                JsonValue.obj("name", "Kid", "style", "expressive", "language", "hi"))));
        JsonValue vs = projectNow(pid).get("voices");
        check(vs.strs("name").equals(List.of("Narrator", "Kid")) && vs.all(v -> v.str("id").startsWith("pv-")) && vs.get(0).get("default").isTrue(), vs);
        JsonValue r = Api.newReel(pid, "TEST who speaks", List.of("a", "b"));
        String clip0 = "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(0).str("id");
        String clip1 = "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(1).str("id");
        eq(post(clip0, JsonValue.obj("voice_pick", "pv-nope")), 400);
        ok(clip0, JsonValue.obj("voice_pick", vs.get(1).str("id"), "narration", "Hello"));
        JsonValue x = ok(clip1, JsonValue.obj("voice_pick", "same"));
        eq(x.str("voice_pick"), "same");
        check(!ok(clip1, JsonValue.obj("voice_pick", "")).has("voice_pick"));
        Steps.deleteReel(r);
        check(!ok("/api/projects", JsonValue.obj("id", pid, "voices", JsonValue.arr())).has("voices"));
        // a cast member's way in, way out and path; how many things
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST motion", "from", "story-card"));
        String tid = t.str("id");
        Steps.refusedCasts(tid, List.of(Steps.chr(JsonValue.obj("enter", JsonValue.obj("style", "teleport"))), Steps.chr(JsonValue.obj("exit", JsonValue.obj("style", "fade", "at", 99))),
                Steps.chr(JsonValue.obj("path", JsonValue.obj("points", JsonValue.arr(Steps.point(1, 1)), "duration", 2))),
                Steps.chr(JsonValue.obj("path", JsonValue.obj("points", twoPoints(), "duration", 2, "mode", "bounce"))), JsonValue.obj("things", JsonValue.obj("count", 31)),
                Steps.thing(JsonValue.obj("enter", JsonValue.obj("style", "fade", "duration", 20)))));
        JsonValue t2 = ok("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj(
                "characters", JsonValue.arr(JsonValue.obj("enter", JsonValue.obj("style", "from-left", "duration", 1), "exit", JsonValue.obj("style", "fade", "at", 0.5),
                        "path", JsonValue.obj("points", JsonValue.arr(Steps.point(10, 0), Steps.point(90, 0)), "duration", 4, "mode", "pingpong"))),
                "things", JsonValue.obj("count", 2, "items", JsonValue.arr(JsonValue.obj("path", JsonValue.obj("points", JsonValue.arr(Steps.point(20, 30), Steps.point(80, 30)), "duration", 3, "mode", "loop"),
                        "enter", JsonValue.obj("style", "pop")))))));
        check(t2.get("cast").get("characters").get(0).get("path").str("mode").equals("pingpong") && t2.get("cast").get("things").num("count") == 2, t2.get("cast"));
        // movements only while it comes in, goes out or moves across
        String mvid = state().get("movements").find(m -> !m.truthy("action")).str("id");
        Steps.refusedCasts(tid, List.of(Steps.chr(JsonValue.obj("enter", JsonValue.obj("style", "fade", "moves", JsonValue.arr("mv-nope")))), Steps.chr(JsonValue.obj("exit", JsonValue.obj("style", "fade", "moves", "x"))),
                Steps.thing(JsonValue.obj("path", JsonValue.obj("points", twoPoints(), "duration", 2, "moves", times(mvid, 5))))));
        JsonValue t3 = ok("/api/templates", JsonValue.obj("id", tid, "cast", Steps.chr(JsonValue.obj("enter", JsonValue.obj("style", "block", "moves", JsonValue.arr(mvid)), "exit", JsonValue.obj("style", "fade", "moves", JsonValue.arr(mvid)),
                "path", JsonValue.obj("points", JsonValue.arr(Steps.point(10, 0), Steps.point(90, 0)), "duration", 4, "moves", JsonValue.arr(mvid))))));
        JsonValue first = t3.get("cast").get("characters").get(0);
        check(first.get("enter").get("moves").is(List.of(mvid)) && first.get("path").get("moves").is(List.of(mvid)), t3.get("cast"));
        Api.delete("/api/templates/" + tid);
        Steps.deleteProject(p);
    }
}
