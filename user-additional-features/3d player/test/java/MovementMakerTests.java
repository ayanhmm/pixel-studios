package addontests.player3d;

import pixelstudios.web.addons.Support;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test group: movement_maker. */
final class MovementMakerTests {
    private MovementMakerTests() {}

    /**
     * 2026-12-09: the 3D player's Movement maker (user-accessible-features/movement maker, BoneDry in the page): a nested
     * add-on, its files served (not its server code), eight built-in clip movements, the importer and the maker run for
     * real (node), and without its folder there are no clips and no scripts.
     */
    static void movementMaker(TestContext ctx) {
        JsonValue st = state();
        Map<String, JsonValue> by = Support.by(st.get("addons"), "id");
        check(by.containsKey("movement-maker") && !by.get("movement-maker").truthy("problem"), by.keySet());
        JsonValue scripts = by.get("movement-maker").get("scripts");
        check(scripts.is(List.of("clip-retarget.js", "bonedry-web.js", "gesture-poses.js", "gesture-kinds.js", "pose-yourself.js", "movement-maker.js").stream().map(n -> "/addons/movement-maker/page/" + n).toList()), scripts);
        List<String> served = new ArrayList<>(scripts.strs());
        served.addAll(List.of("/addons/movement-maker/wasm/bonedry.wasm", "/addons/movement-maker/clips/starter-clips.json"));
        for (String u : served) check(Support.status(u) == 200, u);
        for (String bad : List.of("/addons/movement-maker/server/MovementMakerAddOn.java", "/addons/movement-maker/user-data/x"))
            Support.notServed(bad, "served it");
        Map<String, JsonValue> mv = Support.by(st.get("movements"), "id");
        List<String> clipIds = List.of("run", "jump", "dodge-roll", "crouch-walk", "sword-swing", "hit-react", "idle-breathe", "gentle-walk").stream().map(n -> "m3d-clip-" + n).toList();
        check(mv.keySet().containsAll(clipIds) && clipIds.stream().allMatch(i -> mv.get(i).truthy("builtin") && mv.get(i).str("type").equals("3d") && mv.get(i).get("tags").contains("clip")),
                clipIds.stream().filter(i -> !mv.containsKey(i)).sorted().toList());
        check(List.of("m3d-clip-jump", "m3d-clip-dodge-roll", "m3d-clip-sword-swing", "m3d-clip-hit-react").stream().allMatch(i -> mv.get(i).truthy("once"))
                && List.of("m3d-clip-run", "m3d-clip-crouch-walk", "m3d-clip-idle-breathe", "m3d-clip-gentle-walk").stream().noneMatch(i -> mv.get(i).truthy("once")));
        check(Support.status("DELETE", "/api/movements/m3d-clip-run", null) == 400);
        Support.nodeTest(TestEnvironment.ROOT.resolve("user-additional-features/3d player/user-accessible-features/movement maker/test/frontend/movement_maker_test.mjs"), 180,
                "the movement maker's importer and generators (no node)");
        Support.nodeTest(TestEnvironment.ROOT.resolve("user-additional-features/3d player/user-accessible-features/movement maker/test/frontend/gestures_test.mjs"), 60,
                "the movement maker's own kinds: raise a hand to pose it yourself (no node)");

        PlayerVariant.run(ctx, "alone", List.of(), (studio, state) -> {
            Set<String> ids = Support.set(state.get("addons"), "id");
            check(ids.contains("3d-player") && List.of("movement-maker", "prop-maker", "sculta-prop-maker").stream().noneMatch(ids::contains), ids);
            check(!state.get("movements").any(m -> m.str("id").startsWith("m3d-clip-")) && state.get("movements").any(m -> m.str("id").equals("m3d-walk-right")));
            JsonValue playerScripts = state.get("addons").find(a -> a.str("id").equals("3d-player")).get("scripts");
            check(!playerScripts.any(x -> x.str().contains("movement")), playerScripts);
        });
    }
}
