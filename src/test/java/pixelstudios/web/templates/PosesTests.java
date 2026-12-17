package pixelstudios.web.templates;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: poses. */
final class PosesTests {
    private PosesTests() {}

    private static JsonValue pose(JsonValue... joints) { return JsonValue.obj("name", "TEST pose", "joints", JsonValue.arr((Object[]) joints)); }

    private static JsonValue joint(String part, Object... more) {
        JsonValue j = JsonValue.obj("part", part);
        for (int i = 0; i < more.length; i += 2) j.put((String) more[i], more[i + 1]);
        return j;
    }

    /**
     * Catalog → Templates → Poses (2026-12-09): ready joint angles (built-in 2D, the 3D player's 3D, your own), picked by a
     * picture (moves.pose, of its own type) or a template's character (pose); in use, not deleted; deleted into Recently deleted.
     */
    static void poses(TestContext ctx) {
        JsonValue got = get("/api/poses").get("poses");
        for (String k : List.of("pose-sit", "pose-run", "pose-point", "pose-pray", "pose-fight")) {
            JsonValue q = got.byId(k);
            check(q.str("type").equals("rigged-2d") && q.truthy("builtin") && q.truthy("joints"), q);
        }
        JsonValue pray = got.byId("p3d-pray");
        check(pray.str("type").equals("3d") && pray.get("joints").any(j -> j.str("part").equals("forearm-l") && j.has("twist")), pray);
        eq(state().get("poses").strs("id"), got.strs("id"));
        for (JsonValue bad : JsonValue.arr(pose(joint("arm-l", "swing", 10)),   // swing is 3D only
                pose(joint("Arm L", "deg", 10)), pose(),
                pose(joint("arm-l", "deg", 10), joint("arm-l", "deg", 5)),
                pose(joint("arm-l", "deg", 400)), pose(joint("whole", "y", 101)),
                pose(joint("arm-l", "bend", 3)), pose(joint("arm-l", "deg", 3)).with("name", "sit"),
                pose(joint("arm-l", "deg", 3)).with("type", "4d"), pose(joint("arm-l", "deg", 3)).with("name", ""),
                JsonValue.obj("id", "pose-sit", "name", "Mine now"), pose(joint("arm-l")).with("steps", JsonValue.arr()))) {
            Http.Res e = Http.call("POST", "/api/poses", bad);
            check(e.status() == 400, bad, e);
        }
        JsonValue mine = ok("/api/poses", JsonValue.obj("name", "TEST salute", "tags", JsonValue.arr("Gesture"),
                "joints", JsonValue.arr(joint("arm-r", "deg", -120), joint("forearm-r", "deg", 70), joint("whole", "y", 2))));
        String mid = mine.str("id");
        check(mid.startsWith("ps-") && mine.str("type").equals("rigged-2d") && !mine.truthy("builtin") && mine.get("tags").is(JsonValue.arr("gesture")), mine);
        check(Calls.post("/api/poses", JsonValue.obj("id", mid, "type", "3d")) == 400);
        JsonValue ed = ok("/api/poses", JsonValue.obj("id", mid, "description", "A hand to the brow."));
        check(ed.str("description").equals("A hand to the brow.") && ed.get("joints").is(mine.get("joints")), ed);
        JsonValue dup = ok("/api/poses", JsonValue.obj("from", "pose-run"));
        check(dup.str("name").equals("Run (mine)") && dup.get("joints").is(got.byId("pose-run").get("joints")), dup);
        JsonValue three = ok("/api/poses", JsonValue.obj("name", "TEST lean 3D", "type", "3d", "joints", JsonValue.arr(joint("spine", "swing", 20, "twist", -10), joint("body", "deg", 30))));
        used(mid, dup.str("id"), three.str("id"));
    }

    private static JsonValue posed(Object pose) { return JsonValue.obj("moves", JsonValue.obj("pose", pose)); }

    /** A picture picks one of its own type; a template's character takes one too. In use: not deleted. */
    private static void used(String mine, String dup, String three) {
        JsonValue rigged = ok("/api/images/code", JsonValue.obj("name", "TEST pose rigged", "svg", Fixtures.RIGGED, "tags", JsonValue.arr("thing")));
        JsonValue plain = ok("/api/images/code", JsonValue.obj("name", "TEST pose plain", "svg", Fixtures.RIGGED.replace("ps-", "q-"), "tags", JsonValue.arr("thing")));
        String image = "/api/images/" + rigged.str("id");
        JsonValue withBob = JsonValue.obj("moves", JsonValue.obj("pose", mine, "custom", JsonValue.arr(JsonValue.obj("movement", "m-head-bob"))));
        JsonValue d = ok(image, withBob);
        check(d.get("moves").get("pose").is(mine), d.opt("moves"));
        d = ok(image, posed("pose-pray"));   // a pose alone is kept
        check(d.get("moves").is(JsonValue.obj("pose", "pose-pray")) && Calls.image(rigged.str("id")).get("moves").is(JsonValue.obj("pose", "pose-pray")), d.opt("moves"));
        ok(image, withBob);
        Object[][] refused = {{rigged, three, "3D objects"}, {rigged, "no-such-pose", "no pose"}, {plain, "pose-sit", "isn't rigged"}, {rigged, 3, "pose is the id"}};
        for (Object[] one : refused) {
            JsonValue img = (JsonValue) one[0];
            Http.Res e = Http.call("POST", "/api/images/" + img.str("id"), posed(one[1]));
            check(e.status() == 400 && e.error().contains((String) one[2]), img.str("name"), one[1], e);
        }
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST posed", "from", "story-card"));
        String tid = t.str("id");
        check(Calls.post("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("pose", "no-such-pose"))))) == 400);
        JsonValue t2 = ok("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("pose", dup, "moves", JsonValue.arr("m-head-bob"))))));
        check(t2.get("cast").get("characters").get(0).get("pose").is(dup), t2.opt("cast"));
        // in use: not deleted; built in: never
        for (String[] one : new String[][] {{mine, "TEST pose rigged"}, {dup, "TEST posed"}, {"pose-sit", "Built-in"}}) {
            Http.Res e = Http.call("DELETE", "/api/poses/" + one[0]);
            check(e.status() == 400 && e.error().contains(one[1]), one[0], e);
        }
        ok(image, JsonValue.obj("moves", null));
        ok("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj()))));
        Api.delete("/api/poses/" + mine);
        check(!state().get("poses").strs("id").contains(mine));
        JsonValue item = Calls.binItem(x -> x.str("kind").equals("pose") && x.get("meta").opt("id").is(mine));
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(item.str("id"))));
        JsonValue back = state().get("poses");
        check(back.findOrNull(q -> q.str("id").equals(mine)).opt("name").is("TEST salute"), back.findOrNull(q -> q.str("id").equals(mine)));
        for (String pid : List.of(mine, dup, three)) Api.delete("/api/poses/" + pid);
        for (JsonValue img : List.of(rigged, plain)) Api.delete("/api/images/" + img.str("id") + "?force=1");
    }
}
