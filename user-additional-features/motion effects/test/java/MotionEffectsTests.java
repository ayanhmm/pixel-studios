package addontests.motioneffects;

import pixelstudios.web.addons.SideStudio;
import pixelstudios.web.addons.Support;
import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Ctx;
import testsupport.helpers.Env;
import testsupport.helpers.J;
import testsupport.helpers.TempDirs;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import testsupport.helpers.Api;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test group: motion_effects. */
final class MotionEffectsTests {
    private MotionEffectsTests() {}

    static final List<String> EFFECTS = List.of("letter-by-letter", "drawn-lines", "morph", "motion-paths");

    /**
     * 2026-12-15: the Motion effects add-on (user-additional-features/motion effects): the add-on and its four effects
     * load with their page scripts served, big text and captions blocks carry the effects' fx_ settings under the
     * add-on's name, a template keeps them and refuses a wrong choice, a cast path takes curve and turn, and the
     * effects themselves (timing, shapes, scene output, same output as before when off) run for real in node.
     * 2026-12-15 (review): not on blocks that draw nothing for them, turn needs the smooth curve, and a setting of an
     * effect that isn't installed is kept only as a plain value.
     */
    static void motionEffects(Ctx ctx) {
        J st = state();
        Map<String, J> by = Support.by(st.get("addons"), "id");
        check(by.containsKey("motion-effects") && !by.get("motion-effects").truthy("problem"), by.keySet());
        for (String id : EFFECTS) check(by.containsKey(id) && !by.get(id).truthy("problem"), id);
        J scripts = by.get("motion-effects").get("scripts");
        check(scripts.strs().size() == 5 && scripts.strs().stream().allMatch(u -> u.startsWith("/addons/motion-effects/")), scripts);
        for (String id : EFFECTS) for (String u : by.get(id).get("scripts").strs()) check(Support.status(u) == 200, u);
        for (String u : scripts.strs()) check(Support.status(u) == 200, u);

        // the effects' settings on big text and captions blocks, under the add-on's name
        J blocks = st.get("templates").get("blocks");
        J big = blocks.find(b -> b.str("id").equals("gold-fade")).get("settings");
        J letters = big.find(s -> s.str("key").equals("fx_letters"));
        check(letters.str("addon").equals("Letter by letter") && letters.get("options").contains("Rise"), letters);
        for (String k : List.of("fx_letter_gap", "fx_line", "fx_line_colour", "fx_shape", "fx_shape_to", "fx_morph_time", "fx_path", "fx_path_turn"))
            check(big.any(s -> s.str("key").equals(k)), k);
        List<String> keys = big.strs("key").stream().filter(k -> k.startsWith("fx_")).toList();
        check(keys.indexOf("fx_letters") < keys.indexOf("fx_line") && keys.indexOf("fx_line") < keys.indexOf("fx_shape") && keys.indexOf("fx_shape") < keys.indexOf("fx_path"), keys);   // in the effects' order
        J cap = blocks.find(b -> b.str("id").equals("word-highlight")).get("settings");
        check(cap.any(s -> s.str("key").equals("fx_letters")) && cap.any(s -> s.str("key").equals("fx_line")) && !cap.any(s -> s.str("key").equals("fx_shape")), cap);
        check(!blocks.find(b -> b.str("id").equals("push-in")).get("settings").any(s -> s.str("key").startsWith("fx_")));
        // (2026-12-15) not on blocks that draw nothing for them: no text, no captions; karaoke captions keep their own
        // letter colouring (no letters effect, but lines)
        for (String id : List.of("no-text", "no-captions"))
            check(!blocks.find(b -> b.str("id").equals(id)).get("settings").any(s -> s.str("key").startsWith("fx_")), id);
        J kar = blocks.find(b -> b.str("id").equals("karaoke-bar")).get("settings");
        check(!kar.any(s -> s.str("key").equals("fx_letters")) && kar.any(s -> s.str("key").equals("fx_line")), kar);

        // a template keeps them, refuses a wrong choice, and still refuses unknown settings
        J t = ok("/api/templates", J.obj("from", "story-card", "name", "TEST motion effects",
                "settings", J.obj("big_text", J.obj("fx_letters", "Rise", "fx_line", "Box", "fx_shape", "Blob", "fx_shape_to", "Heart"),
                        "captions", J.obj("fx_letters", "Pop"))));
        String tid = t.str("id");
        check(t.get("settings").get("big_text").str("fx_letters").equals("Rise") && t.get("settings").get("captions").str("fx_letters").equals("Pop"), t.get("settings"));
        for (J bad : J.arr(J.obj("big_text", J.obj("fx_letters", "Explode")), J.obj("big_text", J.obj("fx_letter_gap", 9)),
                J.obj("captions", J.obj("fx_shape", "Blob")), J.obj("big_text", J.obj("wings", 2)), J.obj("big_text", J.obj("fx_letters", "constructor"))))
            check(Calls.post("/api/templates", J.obj("id", tid, "settings", bad)) == 400, bad);
        // (2026-12-15) a block that draws nothing for an effect refuses its settings (no text, karaoke letters)
        for (J bad : J.arr(J.obj("slots", J.obj("big_text", "no-text"), "settings", J.obj("big_text", J.obj("fx_letters", "Rise"))),
                J.obj("slots", J.obj("captions", "karaoke-bar"), "settings", J.obj("captions", J.obj("fx_letters", "Pop")))))
            check(Calls.post("/api/templates", bad.with("id", tid)) == 400, bad);
        check(Calls.post("/api/templates", J.obj("id", tid, "slots", J.obj("captions", "karaoke-bar"), "settings", J.obj("captions", J.obj("fx_line", "Underline")))) == 200);

        // a cast path's smooth curve and turn
        J pts = J.arr(J.obj("x", 10, "y", 20), J.obj("x", 50, "y", 60), J.obj("x", 90, "y", 20));
        J t2 = ok("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("path", J.obj("points", pts, "duration", 4, "curve", "smooth", "turn", true))))));
        J path = t2.get("cast").get("characters").get(0).get("path");
        check(path.str("curve").equals("smooth") && path.truthy("turn"), path);
        // (2026-12-15) it turns along the curve, so turn needs the smooth curve
        check(Calls.post("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("path", J.obj("points", pts, "duration", 4, "turn", true)))))) == 400);
        for (J bad : J.arr(J.arr("curve", "wiggly"), J.arr("turn", "yes")))
            check(Calls.post("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("path", J.obj("points", pts, "duration", 4).with(bad.get(0).str(), bad.get(1).str())))))) == 400, bad);
        testsupport.helpers.Api.delete("/api/templates/" + tid);

        Support.nodeTest(Env.ROOT.resolve("user-additional-features/motion effects/test/frontend/motion_effects.mjs"), 120,
                "the motion effects' timing, shapes and scene output (no node)");
        onlyLetters(ctx);
    }

    /** The studio with the add-on and only its Letter by letter folder: the others drop out cleanly, and a template's
     *  settings for an effect that isn't there are kept as they are. */
    static void onlyLetters(Ctx ctx) {
        Path base = ctx.tmp().resolve("motion-effects-letters"), addons = base.resolve("addons"), app = base.resolve("app"), data = base.resolve("data");
        Path real = Env.ROOT.resolve("user-additional-features").resolve("motion effects"), mine = addons.resolve("motion effects");
        Support.copyTree(real, mine, p -> p.getFileName().toString().equals("user-accessible-functionalities"));
        Support.copyTree(real.resolve("user-accessible-functionalities/letter by letter"), mine.resolve("user-accessible-functionalities/letter by letter"), p -> false);
        Support.mkdirs(data);
        int port = SideStudio.quietPort();
        Map<String, String> env = SideStudio.env(ctx, data, port, addons);
        SideStudio.build(app, env);
        try (SideStudio s = SideStudio.start(app.resolve("build/classes").toString(), env, base.resolve("server.log"), port, "motion effects (letters only) server start")) {
            J st = s.state();
            java.util.Set<String> ids = Support.set(st.get("addons"), "id");
            check(ids.containsAll(List.of("motion-effects", "letter-by-letter")) && List.of("drawn-lines", "morph", "motion-paths").stream().noneMatch(ids::contains), ids);
            J big = st.get("templates").get("blocks").find(b -> b.str("id").equals("gold-fade")).get("settings");
            check(big.any(x -> x.str("key").equals("fx_letters")) && !big.any(x -> x.str("key").equals("fx_shape")), big);
            check(s.call("POST", "/api/templates", J.obj("from", "story-card", "name", "Letters", "settings", J.obj("big_text", J.obj("fx_letters", "Explode")))).status() == 400);
            Api.Other ok = s.call("POST", "/api/templates", J.obj("from", "story-card", "name", "Letters",
                    "settings", J.obj("big_text", J.obj("fx_letters", "Rise", "fx_shape", "Blob"))));
            check(ok.status() == 200 && ok.json().get("settings").get("big_text").str("fx_shape").equals("Blob"), ok.text());
            // (2026-12-15) kept only as a plain value: a number, yes/no or a short text; never an object, a list or a long text
            Api.Other plain = s.call("POST", "/api/templates", J.obj("id", ok.json().str("id"),
                    "settings", J.obj("big_text", J.obj("fx_letters", "Rise", "fx_shape_time", 1.2, "fx_shape_turn", true))));
            check(plain.status() == 200 && plain.json().get("settings").get("big_text").truthy("fx_shape_turn"), plain.text());
            for (Object bad : List.of(J.obj("constructor", 1), J.arr(1, 2), "x".repeat(201)))
                check(s.call("POST", "/api/templates", J.obj("id", ok.json().str("id"), "settings", J.obj("big_text", J.obj("fx_shape", bad)))).status() == 400, bad);
        }
        String log = Support.lenient(base.resolve("server.log"));
        check(!log.contains("Exception"), Support.tail(log, 1500));
        TempDirs.remove(app);
    }
}
