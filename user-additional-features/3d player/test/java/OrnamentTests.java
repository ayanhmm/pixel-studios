package addontests.player3d;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Env;
import testsupport.helpers.J;
import testsupport.helpers.Media;
import testsupport.helpers.Proc;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Test group: ornaments. */
final class OrnamentTests {
    private OrnamentTests() {}

    private static final Path TESTS = Env.ROOT.resolve("user-additional-features/3d player/test");

    /**
     * 2026-12-11: saved 3D props worn by a character: the converter hangs each on a bone and it goes with that bone; a wrong
     * list is refused; where a prop sat is remembered for the next character.
     */
    static void ornaments(Ctx ctx) {
        Path box = Media.testGlb(ctx);   // (also: is there numpy)
        if (box == null) return;
        Path dir = ctx.tmp().resolve("ornaments");
        Support.mkdirs(dir);
        Proc.must("python3", "-I", TESTS.resolve("python/ornament_body.py"), dir);
        follows(dir.resolve("body.glb"), 13);

        String prop = add("TEST ring (delete me)", dir.resolve("ring.glb"), 0), who = add("TEST wearer (delete me)", box, 20);
        J worn = J.obj("prop", prop, "name", "TEST ring", "at", "wrist", "side", "l", "y", 2.5, "size", 1.5);
        J spec = J.obj("name", "Test", "sliders", J.obj("gender", 1, "age", 30), "ornaments", J.arr(worn));
        for (J bad : new J[] {worn.with("at", "nose"), worn.with("side", "up"), worn.with("size", 900), worn.with("x", "left"), worn.with("prop", "")}) {
            check(Support.status("POST", "/api/3d-characters/build", J.obj("spec", spec.with("ornaments", J.arr(bad)))) == 400, bad);
            check(Support.status("POST", "/api/3d-characters/spec", J.obj("id", who, "spec", spec.with("ornaments", J.arr(bad)))) == 400, bad);
        }
        J saved = ok("/api/3d-characters/spec", J.obj("id", who, "spec", spec));
        check(saved.get("character_spec").get("ornaments").get(0).str("prop").equals(prop), saved);
        J place = Api.get("/api/3d-characters/ornament-places").get("places").get(prop);
        check(place.str("last").equals("wrist-l") && place.get("spots").get("wrist-l").get("size").is(1.5) && place.get("spots").get("wrist-l").get("y").is(2.5), place);
        ok("/api/3d-characters/spec", J.obj("id", who, "spec", spec.with("ornaments", J.arr(J.obj("prop", prop, "at", "head")))));
        place = Api.get("/api/3d-characters/ornament-places").get("places").get(prop);
        check(place.str("last").equals("head") && place.get("spots").get("head").get("size").is(1) && place.get("spots").get("wrist-l").get("size").is(1.5), "each spot is remembered", place);

        if (Files.isDirectory(Env.ROOT.resolve("user-additional-features/3d player/user-accessible-features/3d characters/user-data/makehuman-source"))) real(spec, worn, prop, who, dir);
        else Env.skip("ornaments on a real body (no MakeHuman data in the 3D characters add-on's user-data)");
        Api.delete("/api/images/" + who);
        Api.delete("/api/images/" + prop);
    }

    private static String add(String name, Path glb, int bones) {
        String file = Api.okRaw("/api/3d-player/upload?name=Ornament", glb).str("file");
        return ok("/api/3d-player/models", J.obj("name", name, "file", file, "poster", "data:image/png;base64," + Support.TINY_PNG, "meta", J.obj("bones", bones))).str("id");
    }

    /** A body built from MakeHuman's data, wearing it twice; without ornaments, and with one whose prop is gone. */
    private static void real(J spec, J worn, String prop, String who, Path dir) {
        J two = spec.with("ornaments", J.arr(worn, J.obj("prop", prop, "at", "head")));
        J made = ok("/api/3d-characters/build", J.obj("spec", two));
        check(!made.has("missing_ornaments"), made);
        Path glb = dir.resolve("real.glb");
        try {
            Files.write(glb, Support.get("/user-data/" + made.str("file")).bytes());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        follows(glb, 2);
        J plain = ok("/api/3d-characters/build", J.obj("spec", spec.with("ornaments", J.arr())));
        check(!json("/user-data/" + plain.str("file")).contains("psOrnament"), "no ornaments, no extra parts");
        J gone = ok("/api/3d-characters/build", J.obj("spec", spec.with("ornaments", J.arr(worn.with("prop", "img-gone")))));
        check(gone.get("missing_ornaments").strs().contains("TEST ring") && !json("/user-data/" + gone.str("file")).contains("psOrnament"), gone);
        // a character can't be worn as an ornament
        J self = ok("/api/3d-characters/build", J.obj("spec", spec.with("ornaments", J.arr(worn.with("prop", who)))));
        check(self.has("missing_ornaments"), self);
    }

    private static String json(String path) {
        byte[] raw = Support.get(path).bytes();
        return new String(raw, 20, ByteBuffer.wrap(raw, 12, 4).order(ByteOrder.LITTLE_ENDIAN).getInt(), StandardCharsets.UTF_8);
    }

    private static void follows(Path glb, int count) {
        String node = Support.which("node");
        if (node == null) {
            Env.skip("that ornaments follow their bones (no node)");
            return;
        }
        Proc.Out r = Proc.run(Proc.builder(node, TESTS.resolve("frontend/ornament_follow.mjs"), glb, count), 60);
        check(r.code() == 0, Support.tail(r.all(), 1500));
    }
}
