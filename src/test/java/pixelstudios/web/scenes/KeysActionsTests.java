package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: keys_actions (keys steps, cast actions and sounds on them). */
final class KeysActionsTests {
    private KeysActionsTests() {}

    private static JsonValue keys(Object... keys) { return JsonValue.obj("part", "arm-r", "kind", "keys", "keys", JsonValue.arr(keys)); }

    private static JsonValue at(Object at, Object... more) {
        JsonValue k = JsonValue.obj("at", at);
        for (int i = 0; i < more.length; i += 2) k.put((String) more[i], more[i + 1]);
        return k;
    }

    /**
     * 2026-12-01: jointed characters: keys steps (own keyframes, turn to ±360°, move x/y), a step's phase and delay, part
     * "whole"; cast actions (a movement once at a moment, reactions to another's action); SFX on an action.
     */
    static void keysActions(TestContext ctx) {
        JsonValue strike = JsonValue.arr(at(0), at(0.35, "deg", -50, "ease", "out"), at(0.5, "deg", -60, "ease", "snap"), at(0.6, "deg", 170, "ease", "out"), at(1));
        JsonValue m = ok("/api/movements", JsonValue.obj("name", "TEST chop", "steps", JsonValue.arr(JsonValue.obj("part", "arm-r", "kind", "keys", "keys", strike, "duration", 0.9),
                JsonValue.obj("part", "forearm-r", "kind", "keys", "keys", strike, "duration", 0.9, "phase", 0.1),
                JsonValue.obj("part", "whole", "kind", "keys", "keys", JsonValue.arr(at(0), at(0.5, "y", 3, "x", -2), at(1)), "delay", 0.2),
                JsonValue.obj("part", "shin-l", "kind", "swing", "phase", 0.25))));
        JsonValue steps = m.get("steps");
        check(steps.get(0).get("keys").is(strike) && steps.get(1).get("phase").is(0.1) && steps.get(2).str("part").equals("whole") && steps.get(3).get("phase").is(0.25), steps);
        String mid = m.str("id");
        // plays once (2026-12-01): on the movement, and a picture's own choice
        check(!m.has("once"));
        m = ok("/api/movements", JsonValue.obj("id", mid, "once", true));
        check(m.get("once").isTrue() && m.get("steps").get(0).get("keys").is(strike), m);
        check(!ok("/api/movements", JsonValue.obj("id", mid, "once", false)).has("once"));
        check(Calls.post("/api/movements", JsonValue.obj("id", mid, "once", "yes")) == 400);
        ok("/api/movements", JsonValue.obj("id", mid, "once", true));
        String rig = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><g id=\"ps-arm-r\"><rect width=\"2\" height=\"5\"/></g></svg>";
        JsonValue im = ok("/api/images/code", JsonValue.obj("name", "TEST once arm", "svg", rig, "tags", "character"));
        String image = "/api/images/" + im.str("id");
        JsonValue x = ok(image, JsonValue.obj("moves", JsonValue.obj("custom", JsonValue.arr(JsonValue.obj("movement", mid, "once", false)))));
        check(x.get("moves").get("custom").get(0).get("once").isFalse(), x.get("moves"));
        check(Calls.post(image, JsonValue.obj("moves", JsonValue.obj("custom", JsonValue.arr(JsonValue.obj("movement", mid, "once", 1))))) == 400);
        Api.delete(image);
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("part", "arm-r", "kind", "keys"), keys(at(0)), keys(at(0.5), at(0.2)), keys(at(0), at(1, "deg", 400)), keys(at(0), at(1, "x", 101)),
                keys(at(0), at(1, "ease", "wobbly")), keys(at(0), at(1, "z", 1)), keys(at(0), at(1.2)), JsonValue.obj("part", "arm-r", "kind", "swing", "keys", strike),
                JsonValue.obj("part", "arm-r", "kind", "swing", "phase", 1.5), JsonValue.obj("part", "arm-r", "kind", "swing", "delay", 31),
                JsonValue.obj("part", "arm-r", "kind", "keys", "keys", strike, "duration", 0)))
            check(Calls.post("/api/movements", JsonValue.obj("name", "TEST bad keys", "steps", JsonValue.arr(bad))) == 400, bad);
        castActions(ctx, mid);
        Api.delete("/api/movements/" + mid);
    }

    private static JsonValue act(Object move, String when) { return JsonValue.obj("move", move, "when", when); }

    /** Cast actions: checked; reactions to another's action; a sound on an action. */
    private static void castActions(TestContext ctx, String mid) {
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST duel", "from", "story-card"));
        String tid = t.str("id");
        JsonValue acts = JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("actions", JsonValue.arr(JsonValue.obj("move", mid, "when", "word:2", "offset", 0.1))),
                        JsonValue.obj("actions", JsonValue.arr(JsonValue.obj("move", "m-head-bob", "when", "action:characters.0.0", "offset", 0.3)))),
                "things", JsonValue.obj("items", JsonValue.arr(JsonValue.obj("actions", JsonValue.arr(act(mid, "start"))))));
        JsonValue x = ok("/api/templates", JsonValue.obj("id", tid, "cast", acts));
        eq(x.get("cast").get("characters").get(1).get("actions").get(0).get("when"), "action:characters.0.0", x.get("cast"));
        for (JsonValue bad : JsonValue.arr(JsonValue.arr(act("nope", "start")), JsonValue.arr(act("talk", "start")), JsonValue.arr(act(mid, "noon")), JsonValue.arr(JsonValue.obj("move", mid, "when", "start", "offset", 31)),
                JsonValue.arr(JsonValue.obj("move", mid, "when", "start", "fast", 1)), Calls.times(act(mid, "start"), 7), "x"))
            check(Calls.post("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("actions", bad))))) == 400, bad);
        ok("/api/templates", JsonValue.obj("id", tid, "sfx", JsonValue.arr()));
        String au = MoveSfxTests.effect(ctx, "clang.mp3", 880, "TEST%20clang").str("id");
        ok("/api/templates", JsonValue.obj("id", tid, "sfx", JsonValue.arr(JsonValue.obj("audio", au, "when", "action:characters.0.0", "offset", 0.45))));
        check(Calls.post("/api/templates", JsonValue.obj("id", tid, "sfx", JsonValue.arr(JsonValue.obj("audio", au, "when", "action:characters")))) == 400);
        // (2026-12-08, owner: "after the previous action of this element", "when some action ... ends") an action after its
        // previous one ends or starts, or when another's action ends; a sound when an action ends; prev: only for actions
        JsonValue chain = JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("actions", JsonValue.arr(act(mid, "start"), act(mid, "prev:end"), JsonValue.obj("move", mid, "when", "prev:start", "offset", 0.2))),
                JsonValue.obj("actions", JsonValue.arr(act("m-head-bob", "actionend:characters.0.1")))));
        x = ok("/api/templates", JsonValue.obj("id", tid, "cast", chain));
        JsonValue cast = x.get("cast").get("characters");
        check(cast.get(0).get("actions").strs("when").equals(List.of("start", "prev:end", "prev:start"))
                && cast.get(1).get("actions").get(0).str("when").equals("actionend:characters.0.1"), x.get("cast"));
        ok("/api/templates", JsonValue.obj("id", tid, "sfx", JsonValue.arr(JsonValue.obj("audio", au, "when", "actionend:characters.0.0"))));
        check(Calls.post("/api/templates", JsonValue.obj("id", tid, "sfx", JsonValue.arr(JsonValue.obj("audio", au, "when", "prev:end")))) == 400);   // a sound has no previous action
        for (String bad : List.of("prev:middle", "prev:end:1", "actionend:characters.0"))
            check(Calls.post("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("actions", JsonValue.arr(act(mid, bad))))))) == 400, bad);
        Api.delete("/api/templates/" + tid);
    }
}
