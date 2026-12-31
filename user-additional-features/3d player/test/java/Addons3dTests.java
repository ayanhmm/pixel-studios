package addontests.player3d;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test group: addons_3d (its add-ons and ready movements; the models and characters are in Models3dChecks). */
final class Addons3dTests {
    private Addons3dTests() {}

    /**
     * 2026-12-03: the 3D player and 3D characters add-ons: a model is kept as a picture (poster) with its .glb, served,
     * replaced in place, listed; the characters builder bakes a spec into a .glb (cached by its hash) and keeps the spec.
     */
    static void addons3d(TestContext ctx) {
        JsonValue st = state();
        Map<String, JsonValue> by = Support.by(st.get("addons"), "id");
        check(by.keySet().containsAll(Set.of("3d-player", "3d-characters")) && !by.get("3d-player").truthy("problem") && !by.get("3d-characters").truthy("problem"), st.get("addons"));
        // looking at a model is the player's own route (Auto-pilot asks it; it names none of the player's files): a picture that isn't a 3D object is refused
        check(testsupport.helpers.Http.call("POST", "/api/3d-player/look", JsonValue.obj("image_id", "img-nope")).status() == 404, "look at a missing model");
        String p = "/addons/3d-player/page/";
        check(by.get("3d-player").get("scripts").is(List.of(p + "runtime/three-loader.js", p + "runtime/skeleton-names.js", p + "runtime/face-and-keys.js", p + "runtime/wearables.js", p + "runtime/model.js", p + "runtime/orbit.js",
                p + "runtime/scene-driver.js", p + "glb-file.js", p + "pictures-on/cut.js", p + "pictures-on/words.js", p + "pictures-on/land-pictures.js", p + "pictures-on/bake.js", p + "pictures-on/list.js",
                p + "key-moments.js", p + "preview-picture.js", p + "3d-player.js", p + "overview.js", p + "prop-preview.js", p + "prop-form.js",
                p + "prop-draw.js", p + "worlds/world-looks.js", p + "worlds/world-motion.js", p + "worlds/surface-materials.js", p + "worlds/world-surface.js", p + "worlds/world-models.js", p + "worlds/world-3d.js", p + "worlds/world-pictures.js", p + "worlds/world-builder.js",
                p + "worlds/world-viewer.js", p + "worlds/world-light.js", p + "stages/stage-data.js", p + "stages/stage-ground.js", p + "stages/stage-movers.js", p + "stages/stage-rides.js", p + "stages/stage-props.js",
                p + "stages/stage-gestures.js", p + "stages/stage-actors.js", p + "stages/stage-effects.js", p + "stages/stage-lens.js", p + "stages/stage-style.js", p + "stages/stage-play.js", p + "stages/stage-sounds.js")), by.get("3d-player").get("scripts"));
        List<String> served = new ArrayList<>(by.get("3d-player").get("scripts").strs());
        served.addAll(by.get("3d-characters").get("scripts").strs());
        served.addAll(List.of(p + "vendor/three.module.js", p + "vendor/GLTFLoader.js", p + "vendor/BufferGeometryUtils.js"));
        for (String u : served) check(Support.status(u) == 200, u);
        for (String bad : List.of("/addons/3d-player/server/Player3dAddOn.java", "/addons/3d-characters/user-data/makehuman-source/makehuman-master/LICENSE.md"))
            Support.notServed(bad, "served it");   // (its server code and its MakeHuman data are never served)
        Path glb = Media.testGlb(ctx);
        if (glb == null) return;
        ctx.kept.put("glb3d", glb);
        movements();
        Models3dChecks.modelsAndCharacters(glb);
    }

    private static JsonValue nod() { return JsonValue.obj("part", "head", "kind", "nod"); }

    private static void movements() {
        // (2026-12-03) the 3D player brings ready movements to the catalog; they can't be changed or have their names taken
        Map<String, JsonValue> mv = Support.by(state().get("movements"), "id");
        check(mv.keySet().containsAll(Set.of("m3d-walk-right", "m3d-run-left", "m3d-bow", "m3d-fist", "m3d-wink")) && mv.get("m3d-walk-right").truthy("builtin"), mv.keySet());
        check(mv.get("m3d-walk-right").get("steps").any(s -> s.str("part").equals("body")) && mv.get("m3d-bow").truthy("once"));
        // (2026-12-03) gestures, faces and body moves; only the three named ones move the chest, seat or pelvis (the player plays those
        // on a character built grown up and on nobody else)
        check(mv.keySet().containsAll(Set.of("m3d-nod-yes", "m3d-shake-no", "m3d-smile", "m3d-explain", "m3d-namaste", "m3d-clap", "m3d-salute", "m3d-kick", "m3d-kneel", "m3d-dance",
                "m3d-pec-bounce", "m3d-pelvic", "m3d-walk-pretty")), mv.keySet().stream().filter(i -> i.startsWith("m3d")).sorted().toList());
        Pattern soft = Pattern.compile("^(breast-[lr]|seat-[lr]|pelvis)$");
        Set<String> softOnes = mv.entrySet().stream().filter(e -> !e.getValue().opt("steps").isNull() && e.getValue().get("steps").any(s -> soft.matcher(s.str("part")).find()))
                .map(Map.Entry::getKey).collect(Collectors.toSet());
        check(softOnes.equals(Set.of("m3d-pec-bounce", "m3d-pelvic", "m3d-walk-pretty")), softOnes);
        check(state().get("aspects").strs("id").containsAll(Set.of("breast-l", "seat-r", "pelvis")));
        Path runtime = TestEnvironment.ROOT.resolve("user-additional-features/3d player/page/runtime");
        check(Support.filesIn(runtime, ".js").stream().map(Text::read).collect(Collectors.joining()).contains("&& !grown) continue;"));   // (the drawing loop: needs a screen to run)
        playerRules();
        // (2026-12-04) a movement may have 24 steps, so every built-in one can be duplicated to change
        for (JsonValue m : mv.values().stream().filter(m -> m.str("id").startsWith("m3d-")).toList()) {
            JsonValue copy = ok("/api/movements", JsonValue.obj("from", m.str("id"), "name", "TEST copy", "type", "3d", "steps", m.get("steps"), "when", m.get("when")));
            Api.delete("/api/movements/" + copy.str("id"));
        }
        check(Support.status("POST", "/api/movements", JsonValue.obj("name", "TEST long", "steps", Collections.nCopies(25, nod()))) == 400);
        check(Support.status("DELETE", "/api/movements/m3d-bow", null) == 400);
        check(Support.status("POST", "/api/movements", JsonValue.obj("name", "Bow", "steps", JsonValue.arr(nod()))) == 400);
        JsonValue keyed = JsonValue.obj("name", "TEST 3d swing", "steps", JsonValue.arr(JsonValue.obj("part", "index-l", "kind", "keys", "keys", JsonValue.arr(JsonValue.obj("at", 0, "swing", -20), JsonValue.obj("at", 1, "twist", 15)))));
        JsonValue own = ok("/api/movements", keyed);   // keys may carry swing and twist
        check(own.get("steps").get(0).get("keys").get(0).get("swing").is(-20), own);
        check(Support.status("POST", "/api/movements", JsonValue.obj("name", "TEST bad", "steps", JsonValue.arr(JsonValue.obj("part", "head", "kind", "keys", "keys", JsonValue.arr(JsonValue.obj("at", 0, "swing", 900), JsonValue.obj("at", 1)))))) == 400);
        Api.delete("/api/movements/" + own.str("id"));
    }

    /** The player's rules run for real: who is grown up, walking in, sounds. */
    private static void playerRules() {
        String node = Support.which("node");
        if (node == null) {
            TestEnvironment.skip("the 3D player's rules (no node)");
            return;
        }
        try {
            Path f = Files.createTempFile("ps-movements-", ".json");
            try {
                Files.writeString(f, state().get("movements").toString(), StandardCharsets.UTF_8);
                Programs.Out r = Programs.run(Programs.builder(node, TestEnvironment.ROOT.resolve("user-additional-features/3d player/test/frontend/p3_plan.js"), f), 60);
                check(r.code() == 0, Support.tail(r.stderr(), 1500));
                Programs.Out heard = Programs.run(Programs.builder(node, TestEnvironment.ROOT.resolve("user-additional-features/3d player/test/frontend/st3_sounds.js")), 60);   // (2026-12-28) a 3D scene's sounds
                check(heard.code() == 0, Support.tail(heard.stderr(), 1500));
                Programs.Out beats = Programs.run(Programs.builder(node, TestEnvironment.ROOT.resolve("user-additional-features/3d player/test/frontend/st3_beats.js")), 60);   // (2026-12-30) on a beat in 3D
                check(beats.code() == 0, Support.tail(beats.stderr(), 1500));
            } finally {
                Files.deleteIfExists(f);
            }
        } catch (IOException e) {
            throw new AssertionError("no temporary file: " + e);
        }
    }
}
