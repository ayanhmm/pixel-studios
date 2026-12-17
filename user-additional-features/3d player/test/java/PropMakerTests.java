package addontests.player3d;

import pixelstudios.web.addons.Support;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test groups: prop_maker, sculta_prop_maker. */
final class PropMakerTests {
    private PropMakerTests() {}

    private static JsonValue sizeParam() { return JsonValue.obj("key", "size", "label", "Size", "type", "number", "min", 0.25, "max", 3, "step", 0.05, "def", 1); }

    private static Set<String> recipeIds(String maker) { return Support.set(Support.get("/api/" + maker + "/recipes").json().get("recipes"), "id"); }

    /**
     * 2026-12-09: the 3D player's Prop maker (user-accessible-features/prop maker: our own generator, recipes as data): a
     * nested add-on, its page and recipes served (not its server code), the recipes route, every recipe built for real
     * (node); without its folder there is no route and no script, and the player's page is still there.
     */
    static void propMaker(TestContext ctx) {
        JsonValue st = state();
        Map<String, JsonValue> by = Support.by(st.get("addons"), "id");
        check(by.containsKey("prop-maker") && !by.get("prop-maker").truthy("problem"), by.keySet());
        check(by.get("prop-maker").get("scripts").is(List.of("/addons/prop-maker/page/prop-engine.js")), by.get("prop-maker").get("scripts"));
        check(by.get("3d-player").get("scripts").contains("/addons/3d-player/page/prop-form.js"), by.get("3d-player").get("scripts"));
        check(Support.status("/addons/prop-maker/page/prop-engine.js") == 200);
        for (String bad : List.of("/addons/prop-maker/server/PropMakerAddOn.java", "/addons/prop-maker/user-data/x"))
            Support.notServed(bad, "served it");
        Http.Res body = Support.get("/api/prop-maker/recipes");
        check(body.status() == 200 && Support.set(body.json().get("recipes"), "id").containsAll(Set.of("sword", "shield", "bow", "spear", "mace", "gada", "wheel", "pillar", "throne", "crown", "lamp")), body);
        check(body.json().get("recipes").all(r -> r.truthy("params") && r.truthy("parts")));
        // (2026-12-10) Draw a prop: a drawn recipe is kept in the studio's user data and listed with the others; a broken one is refused
        JsonValue mine = JsonValue.obj("id", "drawn", "name", "My Pot!", "what", "Drawn from scratch.", "params", JsonValue.arr(sizeParam()),
                "materials", JsonValue.obj("m0", JsonValue.obj("color", "#aa0000")), "parts", JsonValue.arr(JsonValue.obj("shape", "box", "size", JsonValue.arr(1, 1, 1), "mat", "m0")));
        JsonValue first = ok("/api/prop-maker/recipes", JsonValue.obj("recipe", mine)).get("recipe"), second = ok("/api/prop-maker/recipes", JsonValue.obj("recipe", mine)).get("recipe");
        check(first.str("id").equals("my-my-pot") && second.str("id").equals("my-my-pot-2"), first.str("id"), second.str("id"));
        check(recipeIds("prop-maker").containsAll(Set.of("my-my-pot", "my-my-pot-2", "sword")));
        for (JsonValue bad : List.of(JsonValue.obj(), mine.with("parts", JsonValue.arr()), mine.with("name", ""), mine.with("name", "../../x".repeat(20)))) {
            Http.Res e = Support.post("/api/prop-maker/recipes", JsonValue.obj("recipe", bad));
            check(e.status() == 400, bad, e);
        }
        Support.nodeTest(TestEnvironment.ROOT.resolve("user-additional-features/3d player/user-accessible-features/prop maker/test/frontend/prop_maker_test.mjs"), 300,
                "the prop maker's generator (no node)");

        PlayerVariant.run(ctx, "props", List.of("prop maker"), (studio, state) -> {
            Set<String> ids = Support.set(state.get("addons"), "id");
            check(ids.containsAll(Set.of("3d-player", "prop-maker")) && !ids.contains("movement-maker") && !ids.contains("sculta-prop-maker"), ids);
            check(studio.call("GET", "/api/prop-maker/recipes", null).status() == 200 && studio.call("GET", "/api/sculta-prop-maker/recipes", null).status() != 200);
        });
    }

    /**
     * 2026-12-09: the 3D player's Sculta prop maker (GPL-3.0, optional, its own folder): listed, its page, Sculta's files
     * and licence served (not its server code), recipes route, every recipe made with the real wasm (node); the GPL note
     * and the licence are in its folder; nothing outside it mentions Sculta's files; without the folder there's no engine.
     */
    static void scultaPropMaker(TestContext ctx) {
        JsonValue st = state();
        Map<String, JsonValue> by = Support.by(st.get("addons"), "id");
        check(by.containsKey("sculta-prop-maker") && !by.get("sculta-prop-maker").truthy("problem"), by.keySet());
        check(by.get("sculta-prop-maker").get("scripts").is(List.of("/addons/sculta-prop-maker/page/sculta-engine.js")), by.get("sculta-prop-maker").get("scripts"));
        for (String u : List.of("/addons/sculta-prop-maker/page/sculta-engine.js", "/addons/sculta-prop-maker/sculta/edge.js", "/addons/sculta-prop-maker/sculta/sculta.wasm", "/addons/sculta-prop-maker/sculta/LICENSE"))
            check(Support.status(u) == 200, u);
        Support.notServed("/addons/sculta-prop-maker/server/ScultaPropMakerAddOn.java", "served its server code");
        Http.Res body = Support.get("/api/sculta-prop-maker/recipes");
        check(body.status() == 200 && Support.set(body.json().get("recipes"), "id").containsAll(Set.of("goblet", "cogwheel", "arch-window", "trident", "vase")), body);
        JsonValue mine = JsonValue.obj("id", "drawn", "name", "My Cup", "params", JsonValue.arr(sizeParam()), "script", JsonValue.arr("s1 = box({size},{size},{size})"));
        check(ok("/api/sculta-prop-maker/recipes", JsonValue.obj("recipe", mine)).get("recipe").str("id").equals("my-my-cup"));
        check(recipeIds("sculta-prop-maker").contains("my-my-cup"));
        Http.Res e = Support.post("/api/sculta-prop-maker/recipes", JsonValue.obj("recipe", mine.with("script", JsonValue.arr())));
        check(e.status() == 400, e);
        Path features = TestEnvironment.ROOT.resolve("user-additional-features/3d player/user-accessible-features");
        Path folder = features.resolve("sculta prop maker");
        check(Text.read(folder.resolve("sculta/LICENSE")).contains("GNU GENERAL PUBLIC LICENSE") && Text.read(folder.resolve("README.md")).contains("GPL"));
        // the licence stays contained: no other file of the studio reads Sculta's files (the one place is its own folder)
        for (Path f : studioCode(features)) {
            String code = Support.lenient(f);
            check(!code.contains("sculta/edge") && !code.contains("sculta.wasm"), "Sculta's files are used outside its folder: " + f);
        }
        Support.nodeTest(folder.resolve("test/frontend/sculta_prop_maker_test.mjs"), 600, "the Sculta prop maker's recipes (no node)");

        PlayerVariant.run(ctx, "sculta", List.of("sculta prop maker"), (studio, state) -> {
            Set<String> ids = Support.set(state.get("addons"), "id");
            check(ids.containsAll(Set.of("3d-player", "sculta-prop-maker")) && !ids.contains("movement-maker") && !ids.contains("prop-maker"), ids);
            check(studio.call("GET", "/api/sculta-prop-maker/recipes", null).status() == 200 && studio.call("GET", "/api/prop-maker/recipes", null).status() != 200);
        });
    }

    /** The studio's source, page and add-on code (not Sculta's own folder). */
    private static List<Path> studioCode(Path features) {
        List<Path> out = new ArrayList<>(Support.filesUnder(TestEnvironment.ROOT.resolve("src")).stream().filter(f -> f.toString().endsWith(".java")).toList());
        out.addAll(Support.filesIn(TestEnvironment.ROOT.resolve("static"), ".js"));
        for (Path addon : Support.filesIn(TestEnvironment.ROOT.resolve("user-additional-features"), "")) {
            out.addAll(Support.filesIn(addon.resolve("page"), ".js"));
            out.addAll(Support.filesIn(addon.resolve("server"), ".java"));
        }
        out.addAll(Support.filesIn(features.resolve("movement maker/page"), ".js"));
        out.addAll(Support.filesIn(features.resolve("prop maker/page"), ".js"));
        return out;
    }
}
