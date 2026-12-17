package addontests.player3d;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Part of the addons_3d group: the characters builder and a 3D character's variants. */
final class Characters3dChecks {
    private Characters3dChecks() {}

    static void characters(Path glb, String image, String model, String png) {
        // the characters builder: the sliders, then a body baked from a spec (the same spec twice: the same file). It needs
        // MakeHuman's data (downloaded once into the add-on's user-data, which a scratch copy leaves out): skipped, said, without it
        JsonValue spec = JsonValue.obj("name", "Test", "sliders", JsonValue.obj("gender", 1, "age", 30, "height", 0.6), "colors", JsonValue.obj("skin", "#c68642"), "pieces", JsonValue.arr(JsonValue.obj("piece", "crown", "color", "#e8b923")));
        if (Files.isDirectory(TestEnvironment.ROOT.resolve("user-additional-features/3d player/user-accessible-features/3d characters/user-data/makehuman-source"))) build(spec);
        else TestEnvironment.skip("the 3D characters builder (no MakeHuman data in user-additional-features/3d player/user-accessible-features/3d characters/user-data/makehuman-source)");
        JsonValue sp = ok("/api/3d-characters/spec", JsonValue.obj("id", image, "spec", spec));
        check(sp.get("character_spec").get("sliders").get("age").is(30) && sp.get("tags").contains("3d character"), sp);
        check(Support.status("POST", "/api/3d-characters/spec", JsonValue.obj("id", "img-nope", "spec", spec)) == 404);
        eq(sp.str("source"), "3d characters", sp);   // (2026-12-03) a built character says where it came from
        variants(glb, image, model, png, spec);
    }

    private static void build(JsonValue spec) {
        JsonValue cat = Api.get("/api/3d-characters/catalog");
        check(cat.get("details").size() > 150 && cat.get("pieces").contains("belt") && cat.get("pieces").contains("crown") && !cat.get("details").any(d -> d.str("group").equals("genitals")), cat.get("details").size());
        check(Support.status("POST", "/api/3d-characters/build", JsonValue.obj()) == 400);
        JsonValue b1 = ok("/api/3d-characters/build", JsonValue.obj("spec", spec));
        check(b1.str("file").startsWith("media/images/models/previews/") && b1.num("bytes") > 500_000, b1);
        eq(Models3dChecks.magic("/user-data/" + b1.str("file")), "glTF");
        byte[] raw = Support.get("/user-data/" + b1.str("file")).bytes();
        int length = ByteBuffer.wrap(raw, 12, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        JsonValue gl = JsonValue.parse(new String(raw, 20, length, StandardCharsets.UTF_8));
        JsonValue mesh = gl.get("meshes").get(0);
        List<String> names = mesh.get("extras").get("targetNames").strs();
        if (names.size() > 6) {   // the packs' data is there: every face shape by itself, kept sparse
            check(names.containsAll(Set.of("blink", "mouthOpen", "f-eye-closure-l", "f-eyebrows-up-r", "f-mouth-pursing")) && names.size() >= 38, names);
            check(gl.get("accessors").get(mesh.get("primitives").get(0).get("targets").get(0).get("POSITION").intValue()).has("sparse"));
        }
        eq(ok("/api/3d-characters/build", JsonValue.obj("spec", spec)).str("file"), b1.str("file"));
        check(!ok("/api/3d-characters/build", JsonValue.obj("spec", spec.with("sliders", spec.get("sliders").with("gender", 0)))).str("file").equals(b1.str("file")));
    }

    /** A variant of a 3D character: its own model and spec; as the default it takes them along; deleted, its model goes. */
    private static void variants(Path glb, String image, String model, String png, JsonValue spec) {
        JsonValue up3 = Api.okRaw("/api/3d-player/upload?name=Armoured", glb);
        String third = up3.str("file");
        JsonValue vim = ok("/api/3d-player/models", JsonValue.obj("id", image, "variant", "new", "name", "Armoured", "file", third, "poster", png));
        JsonValue v = vim.get("variants").find(x -> x.str("name").equals("Armoured"));
        check(v.str("model").equals(third) && vim.str("model").equals(model), vim);
        String vid = v.str("id");
        vim = ok("/api/3d-characters/spec", JsonValue.obj("id", image, "variant", vid, "spec", spec.with("name", "Armoured")));
        v = vim.get("variants").find(x -> x.str("id").equals(vid));
        check(v.get("character_spec").str("name").equals("Armoured") && v.str("source").equals("3d characters"), v);
        check(Support.status("POST", "/api/3d-player/models", JsonValue.obj("id", image, "variant", "v-nope", "name", "X", "file", third, "poster", png)) == 404);
        JsonValue swapped = ok("/api/images/" + image + "/variants/" + vid + "/default");
        check(swapped.str("model").equals(third) && swapped.get("character_spec").str("name").equals("Armoured"), swapped);
        JsonValue other = swapped.get("variants").get(0);
        check(other.str("model").equals(model) && other.get("character_spec").str("name").equals("Test"), other);
        JsonValue back = ok("/api/images/" + image + "/variants/" + other.str("id") + "/default");
        eq(back.str("model"), model, back);
        JsonValue arm = back.get("variants").get(0);
        Api.delete("/api/images/" + image + "/variants/" + arm.str("id"));
        Support.notServed("/user-data/" + third, "a deleted variant's model is still there");
        Api.delete("/api/images/" + image);
        Support.notServed("/user-data/" + model, "the deleted picture's model is still there");   // its .glb goes with it
        JsonValue x = Api.get("/api/bin").get("items").find(i -> i.get("meta").opt("id").is(image));
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(x.str("id"))));
        eq(Models3dChecks.magic("/user-data/" + model), "glTF");   // and comes back with it
        Api.delete("/api/images/" + image);
    }
}
