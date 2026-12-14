package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.J;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: keys_actions (keys steps, cast actions and sounds on them). */
final class KeysActionsTests {
    private KeysActionsTests() {}

    private static J keys(Object... keys) { return J.obj("part", "arm-r", "kind", "keys", "keys", J.arr(keys)); }

    private static J at(Object at, Object... more) {
        J k = J.obj("at", at);
        for (int i = 0; i < more.length; i += 2) k.put((String) more[i], more[i + 1]);
        return k;
    }

    /**
     * 2026-12-01: jointed characters: keys steps (own keyframes, turn to ±360°, move x/y), a step's phase and delay, part
     * "whole"; cast actions (a movement once at a moment, reactions to another's action); SFX on an action.
     */
    static void keysActions(Ctx ctx) {
        J strike = J.arr(at(0), at(0.35, "deg", -50, "ease", "out"), at(0.5, "deg", -60, "ease", "snap"), at(0.6, "deg", 170, "ease", "out"), at(1));
        J m = ok("/api/movements", J.obj("name", "TEST chop", "steps", J.arr(J.obj("part", "arm-r", "kind", "keys", "keys", strike, "duration", 0.9),
                J.obj("part", "forearm-r", "kind", "keys", "keys", strike, "duration", 0.9, "phase", 0.1),
                J.obj("part", "whole", "kind", "keys", "keys", J.arr(at(0), at(0.5, "y", 3, "x", -2), at(1)), "delay", 0.2),
                J.obj("part", "shin-l", "kind", "swing", "phase", 0.25))));
        J steps = m.get("steps");
        check(steps.get(0).get("keys").is(strike) && steps.get(1).get("phase").is(0.1) && steps.get(2).str("part").equals("whole") && steps.get(3).get("phase").is(0.25), steps);
        String mid = m.str("id");
        // plays once (2026-12-01): on the movement, and a picture's own choice
        check(!m.has("once"));
        m = ok("/api/movements", J.obj("id", mid, "once", true));
        check(m.get("once").isTrue() && m.get("steps").get(0).get("keys").is(strike), m);
        check(!ok("/api/movements", J.obj("id", mid, "once", false)).has("once"));
        check(Calls.post("/api/movements", J.obj("id", mid, "once", "yes")) == 400);
        ok("/api/movements", J.obj("id", mid, "once", true));
        String rig = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><g id=\"ps-arm-r\"><rect width=\"2\" height=\"5\"/></g></svg>";
        J im = ok("/api/images/code", J.obj("name", "TEST once arm", "svg", rig, "tags", "character"));
        String image = "/api/images/" + im.str("id");
        J x = ok(image, J.obj("moves", J.obj("custom", J.arr(J.obj("movement", mid, "once", false)))));
        check(x.get("moves").get("custom").get(0).get("once").isFalse(), x.get("moves"));
        check(Calls.post(image, J.obj("moves", J.obj("custom", J.arr(J.obj("movement", mid, "once", 1))))) == 400);
        Api.delete(image);
        for (J bad : J.arr(J.obj("part", "arm-r", "kind", "keys"), keys(at(0)), keys(at(0.5), at(0.2)), keys(at(0), at(1, "deg", 400)), keys(at(0), at(1, "x", 101)),
                keys(at(0), at(1, "ease", "wobbly")), keys(at(0), at(1, "z", 1)), keys(at(0), at(1.2)), J.obj("part", "arm-r", "kind", "swing", "keys", strike),
                J.obj("part", "arm-r", "kind", "swing", "phase", 1.5), J.obj("part", "arm-r", "kind", "swing", "delay", 31),
                J.obj("part", "arm-r", "kind", "keys", "keys", strike, "duration", 0)))
            check(Calls.post("/api/movements", J.obj("name", "TEST bad keys", "steps", J.arr(bad))) == 400, bad);
        castActions(ctx, mid);
        Api.delete("/api/movements/" + mid);
    }

    private static J act(Object move, String when) { return J.obj("move", move, "when", when); }

    /** Cast actions: checked; reactions to another's action; a sound on an action. */
    private static void castActions(Ctx ctx, String mid) {
        J t = ok("/api/templates", J.obj("name", "TEST duel", "from", "story-card"));
        String tid = t.str("id");
        J acts = J.obj("characters", J.arr(J.obj("actions", J.arr(J.obj("move", mid, "when", "word:2", "offset", 0.1))),
                        J.obj("actions", J.arr(J.obj("move", "m-head-bob", "when", "action:characters.0.0", "offset", 0.3)))),
                "things", J.obj("items", J.arr(J.obj("actions", J.arr(act(mid, "start"))))));
        J x = ok("/api/templates", J.obj("id", tid, "cast", acts));
        eq(x.get("cast").get("characters").get(1).get("actions").get(0).get("when"), "action:characters.0.0", x.get("cast"));
        for (J bad : J.arr(J.arr(act("nope", "start")), J.arr(act("talk", "start")), J.arr(act(mid, "noon")), J.arr(J.obj("move", mid, "when", "start", "offset", 31)),
                J.arr(J.obj("move", mid, "when", "start", "fast", 1)), Calls.times(act(mid, "start"), 7), "x"))
            check(Calls.post("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("actions", bad))))) == 400, bad);
        ok("/api/templates", J.obj("id", tid, "sfx", J.arr()));
        String au = MoveSfxTests.effect(ctx, "clang.mp3", 880, "TEST%20clang").str("id");
        ok("/api/templates", J.obj("id", tid, "sfx", J.arr(J.obj("audio", au, "when", "action:characters.0.0", "offset", 0.45))));
        check(Calls.post("/api/templates", J.obj("id", tid, "sfx", J.arr(J.obj("audio", au, "when", "action:characters")))) == 400);
        // (2026-12-08, owner: "after the previous action of this element", "when some action ... ends") an action after its
        // previous one ends or starts, or when another's action ends; a sound when an action ends; prev: only for actions
        J chain = J.obj("characters", J.arr(J.obj("actions", J.arr(act(mid, "start"), act(mid, "prev:end"), J.obj("move", mid, "when", "prev:start", "offset", 0.2))),
                J.obj("actions", J.arr(act("m-head-bob", "actionend:characters.0.1")))));
        x = ok("/api/templates", J.obj("id", tid, "cast", chain));
        J cast = x.get("cast").get("characters");
        check(cast.get(0).get("actions").strs("when").equals(List.of("start", "prev:end", "prev:start"))
                && cast.get(1).get("actions").get(0).str("when").equals("actionend:characters.0.1"), x.get("cast"));
        ok("/api/templates", J.obj("id", tid, "sfx", J.arr(J.obj("audio", au, "when", "actionend:characters.0.0"))));
        check(Calls.post("/api/templates", J.obj("id", tid, "sfx", J.arr(J.obj("audio", au, "when", "prev:end")))) == 400);   // a sound has no previous action
        for (String bad : List.of("prev:middle", "prev:end:1", "actionend:characters.0"))
            check(Calls.post("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("actions", J.arr(act(mid, bad))))))) == 400, bad);
        Api.delete("/api/templates/" + tid);
    }
}
