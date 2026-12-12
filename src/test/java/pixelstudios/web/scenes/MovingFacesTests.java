package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.J;

import java.util.List;
import java.util.stream.IntStream;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: moving_faces. (In the Python suite it never ran: another test had the same name.) */
final class MovingFacesTests {
    private MovingFacesTests() {}

    private static J positions(int n) { return J.of(IntStream.range(0, n).mapToObj(k -> J.obj("id", "p" + k, "name", "P" + k)).toList()); }

    /**
     * 2026-12-01: faces that change. Movable aspects: eyes, brows and mouth have expression positions (the first is
     * the rest); a movement's show step shows one (validated); built-in face movements (Laugh, Angry…); a character can
     * have its own movement of show steps and play it as an action.
     */
    static void movingFaces(Ctx ctx) {
        J asp = get("/api/aspects").get("aspects");
        J mouth = asp.byId("mouth"), eyes = asp.byId("eyes"), brows = asp.byId("brows");
        List<String> m0 = mouth.get("positions").strs("id");
        check(m0.subList(0, 2).equals(List.of("closed", "open")) && m0.contains("laugh"), mouth);
        check(eyes.get("positions").get(0).str("id").equals("open") && eyes.get("positions").strs("id").containsAll(List.of("wide", "narrow", "happy", "closed")));
        check(brows.get("positions").strs("id").equals(List.of("rest", "raised", "angry", "worried")) && brows.get("tags").contains("character"));
        J mine = ok("/api/aspects", J.obj("id", "test-visor", "name", "TEST visor", "tags", "character", "positions", positions(20)));
        check(mine.get("positions").size() == 20);
        check(Calls.post("/api/aspects", J.obj("id", "test-visor", "positions", positions(21))) == 400);
        Api.delete("/api/aspects/test-visor");
        J mv = get("/api/movements").get("movements");
        for (String k : List.of("m-face-laugh", "m-face-smile", "m-face-angry", "m-face-shout", "m-face-surprised", "m-face-worried", "m-face-wince"))
            check(mv.byId(k).get("steps").any(st -> st.str("kind").equals("show")), mv.byId(k));
        check(mv.byId("m-face-laugh").get("steps").contains(J.obj("part", "mouth", "kind", "show", "position", "laugh", "duration", 2)));
        // a show step names its position; position only with show
        J m = ok("/api/movements", J.obj("name", "TEST grin", "steps", J.arr(J.obj("part", "mouth", "kind", "show", "position", "grin", "duration", 1.2),
                J.obj("part", "brows", "kind", "show", "position", "raised"))));
        eq(m.get("steps").get(0).get("position"), "grin");
        for (J bad : J.arr(J.arr(J.obj("part", "mouth", "kind", "show")), J.arr(J.obj("part", "mouth", "kind", "show", "position", "Big Grin")),
                J.arr(J.obj("part", "head", "kind", "bob", "position", "up")), J.arr(J.obj("part", "mouth", "kind", "show", "position", "grin", "duration", 40))))
            check(Calls.post("/api/movements", J.obj("name", "TEST bad face", "steps", bad)) == 400, bad);
        // played as an action and as a cast member's own movement
        J t = ok("/api/templates", J.obj("name", "TEST faces tpl", "from", "story-card"));
        J t2 = ok("/api/templates", J.obj("id", t.str("id"), "cast", J.obj("characters", J.arr(J.obj("x", 50, "moves", J.arr(m.str("id")),
                "actions", J.arr(J.obj("move", "m-face-laugh", "when", "start", "offset", 1)))))));
        if (t2.has("template")) t2 = t2.get("template");
        eq(t2.get("cast").get("characters").get(0).get("actions").strs("move"), List.of("m-face-laugh"), t2.opt("cast"));
        Api.delete("/api/templates/" + t.str("id"));
        Api.delete("/api/movements/" + m.str("id"));
    }
}
