package addontests.player3d;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.TempDirs;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Part of the addons_3d group: uploading a model, looking at it, and the characters builder. */
final class Models3dChecks {
    private Models3dChecks() {}

    private static final String PNG = "data:image/png;base64," + Support.TINY_PNG;

    /** The first four bytes the studio serves there. */
    static String magic(String path) {
        Http.Res r = Support.get(path);
        check(r.status() == 200, path, r.status());
        return new String(Arrays.copyOf(r.bytes(), 4), StandardCharsets.ISO_8859_1);
    }

    static void modelsAndCharacters(Path glb) {
        // upload: only a model, only a real one
        check(Support.raw("/api/3d-player/upload", "hello".getBytes(StandardCharsets.UTF_8), "notes.txt").status() == 400);
        check(Support.raw("/api/3d-player/upload", "not really a model file".getBytes(StandardCharsets.UTF_8), "fake.glb").status() == 400);
        byte[] ext = "{\"asset\":{\"version\":\"2.0\"},\"buffers\":[{\"uri\":\"model.bin\",\"byteLength\":4}]}".getBytes(StandardCharsets.UTF_8);
        Http.Res d = Support.raw("/api/3d-player/upload", ext, "outside.gltf");
        check(d.status() == 400 && d.error().contains("one .glb"), d);
        JsonValue up = Api.okRaw("/api/3d-player/upload?name=Box%20man", glb);
        check(up.str("file").startsWith("media/images/models/box-man-") && up.str("file").endsWith(".glb") && up.num("bytes") == glb.toFile().length(), up);
        eq(magic("/user-data/" + up.str("file")), "glTF");   // served, nothing else in that folder
        // a model is a picture: its poster; one more field, model
        for (JsonValue bad : List.of(JsonValue.obj("name", "", "file", up.str("file"), "poster", PNG), JsonValue.obj("name", "X", "file", "media/images/models/../../../settings.txt", "poster", PNG),
                JsonValue.obj("name", "X", "file", up.str("file"), "poster", "data:image/png;base64,AAAA"), JsonValue.obj("name", "X", "file", up.str("file"), "poster", "nope")))
            check(Support.status("POST", "/api/3d-player/models", bad) == 400, bad);
        JsonValue im = ok("/api/3d-player/models", JsonValue.obj("name", "Box man", "file", up.str("file"), "poster", PNG, "meta", JsonValue.obj("joints", JsonValue.arr("head"), "aspect", 0.6)));
        check(im.str("model").equals(up.str("file")) && im.str("kind").equals("picture") && im.str("url").endsWith(".png") && im.get("tags").contains("3d") && im.get("model_meta").get("aspect").is(0.6), im);
        eq(magic("/" + im.str("url")), "\u0089PNG");
        eq(Api.get("/api/3d-player/models").get("models").strs("id"), List.of(im.str("id")));
        // made again (✎ Edit): the same picture, new files; the old ones are gone
        JsonValue up2 = Api.okRaw("/api/3d-player/upload?name=Box%20man%202", glb);
        JsonValue im2 = ok("/api/3d-player/models", JsonValue.obj("id", im.str("id"), "name", "Renamed", "file", up2.str("file"), "poster", PNG, "rename", true));
        check(im2.str("id").equals(im.str("id")) && im2.str("model").equals(up2.str("file")) && im2.str("name").equals("Renamed") && !im2.str("url").equals(im.str("url")), im2);
        for (String gone : List.of("/user-data/" + up.str("file"), "/" + im.str("url"))) Support.notServed(gone, "still there");
        check(Support.status("POST", "/api/3d-player/models", JsonValue.obj("id", "img-nope", "name", "X", "file", up2.str("file"), "poster", PNG)) == 404);
        // (2026-12-03) another view angle: the same .glb with a new poster keeps the model's file, and the angle is kept
        JsonValue turned = ok("/api/3d-player/models", JsonValue.obj("id", im.str("id"), "name", "Renamed", "file", up2.str("file"), "poster", PNG,
                "meta", JsonValue.obj("view", JsonValue.obj("turn", 35, "tilt", 20, "spin", 8), "aspect", 1.4)));
        check(turned.str("model").equals(up2.str("file")) && turned.get("model_meta").get("view").is(JsonValue.obj("turn", 35, "tilt", 20, "spin", 8)) && !turned.str("url").equals(im2.str("url")), turned);
        preview(turned);
        look(turned.str("id"));
        stage(turned.str("id"));
        eq(magic("/user-data/" + up2.str("file")), "glTF");
        Set<String> ids = Support.set(state().get("movements"), "id");
        check(ids.containsAll(Set.of("m3d-obj-spin", "m3d-obj-bob", "m3d-obj-pulse", "m3d-obj-shake")), ids.stream().filter(i -> i.startsWith("m3d")).sorted().toList());
        Characters3dChecks.characters(glb, im.str("id"), up2.str("file"), PNG);
    }

    /** (2026-12-26) 3D scenes: kept on a picture (never on a model), with only what a 3D scene has; drawn again in the same file. */
    private static void stage(String model) {
        String at = "/api/3d-player/stage";
        JsonValue cam = JsonValue.obj("pos", JsonValue.arr(20, 12, 34), "look", JsonValue.arr(20, 8, 16), "fov", 50), world = JsonValue.obj("kit", "blocky-world", "seed", 7);
        JsonValue good = JsonValue.obj("world", world, "cast", JsonValue.arr(JsonValue.obj("id", "c1", "image", model, "x", 20, "z", 24, "steps", JsonValue.arr(JsonValue.obj("do", "talk", "secs", 3)))), "shots", JsonValue.arr(JsonValue.obj("secs", 2, "from", cam)));
        JsonValue pic = Support.raw("/api/images/upload?name=Town&tags=place", java.util.Base64.getDecoder().decode(Support.TINY_PNG), "Town.png").json();
        String id = pic.str("id");
        check(Support.status("POST", at, JsonValue.obj("id", "img-nope", "scene", good)) == 404 && Support.status("POST", at, JsonValue.obj("id", model, "scene", good)) == 400, "only on a picture");
        for (JsonValue bad : List.of(JsonValue.obj(), JsonValue.obj("world", world, "cast", JsonValue.arr(), "shots", JsonValue.arr(JsonValue.obj("secs", 2))),
                JsonValue.obj("world", world, "cast", JsonValue.arr(JsonValue.obj("image", model, "steps", JsonValue.arr(JsonValue.obj("do", "fly")))), "shots", JsonValue.arr()),
                JsonValue.obj("world", world, "cast", JsonValue.arr(), "shots", JsonValue.arr(), "props", JsonValue.arr(JsonValue.obj("name", "no model"))),
                JsonValue.obj("world", world, "cast", JsonValue.arr(JsonValue.obj("image", model, "name", "<b>x</b>")), "shots", JsonValue.arr())))
            check(Support.status("POST", at, JsonValue.obj("id", id, "scene", bad)) == 400, bad);
        check(Support.status("POST", at, JsonValue.obj("id", id, "scene", good, "picture", PNG)) == 400, "a plain picture isn't drawn over");
        JsonValue kept = ok(at, JsonValue.obj("id", id, "scene", good));
        check(kept.get("scene3d").is(good) && state().get("images").find(i -> i.str("id").equals(id)).get("scene3d").is(good), kept);
        // (2026-12-27) kept as a picture, shown with the videos: a search in either list answers it, as the picture it is
        for (String kind : List.of("videos", "images", "images,videos")) {
            List<JsonValue> found = testsupport.helpers.Api.get("/api/library/search?q=town&by=words&kind=" + kind).get("results").filter(r -> r.str("id").equals(id));
            check(found.size() == 1 && found.get(0).str("kind").equals("images") && found.get(0).str("type").equals("3d scene"), kind + ": " + found);
        }
        JsonValue held = JsonValue.obj("world", world, "cast", JsonValue.arr(JsonValue.obj("id", "c1", "image", model, "steps", JsonValue.arr(JsonValue.obj("do", "hold", "prop", "p1"), JsonValue.obj("do", "drop", "prop", "p1")))), "props", JsonValue.arr(JsonValue.obj("id", "p1", "image", model, "x", 20, "z", 25)), "shots", JsonValue.arr());
        check(ok(at, JsonValue.obj("id", id, "scene", held)).get("scene3d").is(held), "things people use are kept");
        JsonValue one = JsonValue.obj("id", "p1", "image", model, "steps", JsonValue.arr(JsonValue.obj("do", "go", "x", 9, "z", 9), JsonValue.obj("do", "spin")));
        JsonValue lively = JsonValue.obj("world", world, "cast", JsonValue.arr(JsonValue.obj("id", "c1", "image", model, "looks", "speaker", "steps", JsonValue.arr(JsonValue.obj("do", "sit"), JsonValue.obj("do", "look", "to", "p1"), JsonValue.obj("do", "ride", "on", "p1", "how", "stand"), JsonValue.obj("do", "off")))), "props", JsonValue.arr(one),
                "effects", JsonValue.arr(JsonValue.obj("kind", "fire", "on", "c1")), "shots", JsonValue.arr(JsonValue.obj("secs", 2, "from", cam, "cut", "fade", "blur", "soft", "round", 90)));
        check(ok(at, JsonValue.obj("id", id, "scene", lively)).get("scene3d").is(lively), "poses, rides, things that move, effects and film style are kept");
        for (JsonValue bad : List.of(JsonValue.obj("world", world, "cast", JsonValue.arr(), "shots", JsonValue.arr(), "effects", JsonValue.arr(JsonValue.obj("kind", "bomb"))),
                JsonValue.obj("world", world, "cast", JsonValue.arr(), "shots", JsonValue.arr(), "props", JsonValue.arr(JsonValue.obj("image", model, "steps", JsonValue.arr(JsonValue.obj("do", "talk")))))))
            check(Support.status("POST", at, JsonValue.obj("id", id, "scene", bad)) == 400, bad);
        // (2026-12-28) sounds: a step's, a thing step's and an effect's, and the scene's switch, kept as sent; anything else refused
        JsonValue heard = JsonValue.obj("world", world, "cast", JsonValue.arr(JsonValue.obj("id", "c1", "image", model, "steps", JsonValue.arr(JsonValue.obj("do", "walk", "x", 9, "z", 9, "sound", JsonValue.obj("audio", "aud-test", "volume", 80)), JsonValue.obj("do", "wave", "sound", "none")))),
                "props", JsonValue.arr(JsonValue.obj("id", "p1", "image", model, "steps", JsonValue.arr(JsonValue.obj("do", "go", "x", 4, "z", 4, "sound", JsonValue.obj("audio", "aud-test"))))), "effects", JsonValue.arr(JsonValue.obj("kind", "fire", "x", 5, "z", 5, "sound", JsonValue.obj("audio", "aud-test"))),
                "shots", JsonValue.arr(JsonValue.obj("secs", 2, "from", cam)), "sounds", true);
        check(ok(at, JsonValue.obj("id", id, "scene", heard)).get("scene3d").is(heard), "sounds are kept");
        for (JsonValue bad : List.of(JsonValue.obj("world", world, "cast", JsonValue.arr(JsonValue.obj("image", model, "steps", JsonValue.arr(JsonValue.obj("do", "wave", "sound", "loud")))), "shots", JsonValue.arr()),
                JsonValue.obj("world", world, "cast", JsonValue.arr(JsonValue.obj("image", model, "steps", JsonValue.arr(JsonValue.obj("do", "wave", "sound", JsonValue.obj("audio", "a", "volume", 900))))), "shots", JsonValue.arr()),
                JsonValue.obj("world", world, "cast", JsonValue.arr(), "shots", JsonValue.arr(), "effects", JsonValue.arr(JsonValue.obj("kind", "fire", "sound", JsonValue.obj("audio", "a b")))),
                JsonValue.obj("world", world, "cast", JsonValue.arr(), "shots", JsonValue.arr(), "sounds", "yes")))
            check(Support.status("POST", at, JsonValue.obj("id", id, "scene", bad)) == 400, bad);
        // (2026-12-30) on a beat: a step's, a thing step's, an effect's, a shot's and a wobble's beat kept as sent; one that isn't a named mark refused
        JsonValue beat = JsonValue.obj("world", world, "cast", JsonValue.arr(JsonValue.obj("id", "c1", "image", model, "steps", JsonValue.arr(JsonValue.obj("do", "wave", "beat", "mark:beats:3")))),
                "props", JsonValue.arr(JsonValue.obj("id", "p1", "image", model, "wobble", JsonValue.obj("how", "gentle", "beat", "mark:strong-beats:last"), "steps", JsonValue.arr(JsonValue.obj("do", "go", "x", 4, "z", 4, "beat", "mark:beats:first")))),
                "effects", JsonValue.arr(JsonValue.obj("kind", "fire", "x", 5, "z", 5, "beat", "mark:beats:2")), "shots", JsonValue.arr(JsonValue.obj("secs", 2, "from", cam), JsonValue.obj("secs", 2, "from", cam, "beat", "mark:beats:4")));
        check(ok(at, JsonValue.obj("id", id, "scene", beat)).get("scene3d").is(beat), "beats are kept");
        for (String bad : List.of("beats:3", "mark:Beats:3", "mark:beats:x", "mark:beats:1234", "<b>"))
            check(Support.status("POST", at, JsonValue.obj("id", id, "scene", JsonValue.obj("world", world, "cast", JsonValue.arr(JsonValue.obj("image", model, "steps", JsonValue.arr(JsonValue.obj("do", "wave", "beat", bad)))), "shots", JsonValue.arr()))) == 400, bad);
        JsonValue again = ok(at, JsonValue.obj("id", id, "scene", good, "picture", PNG));
        check(again.str("url").equals(kept.str("url")) && magicPng("/" + again.str("url")), again);   // the same file: videos' cards point at it
    }

    /** (2026-12-26) a preview picture of its own, beside the poster: set, changed, taken off; only a real picture, only for a model. */
    private static void preview(JsonValue model) {
        String id = model.str("id"), at = "/api/3d-player/preview";
        JsonValue first = ok(at, JsonValue.obj("id", id, "picture", PNG));
        check(first.str("preview_url").contains("-preview-") && first.str("url").equals(model.str("url")), first);   // the poster scenes use stays
        check(magicPng("/" + first.str("preview_url")), first);
        JsonValue second = ok(at, JsonValue.obj("id", id, "picture", PNG));
        check(!second.str("preview_url").equals(first.str("preview_url")), second);
        Support.notServed("/" + first.str("preview_url"), "the earlier preview is still there");
        for (String bad : List.of("nope", "data:image/png;base64,AAAA")) check(Support.status("POST", at, JsonValue.obj("id", id, "picture", bad)) == 400, bad);
        check(Support.status("POST", at, JsonValue.obj("id", "img-nope", "picture", PNG)) == 404);
        JsonValue off = ok(at, JsonValue.obj("id", id, "picture", ""));
        check(off.str("url").equals(model.str("url")) && !off.toString().contains("-preview-"), off);
        Support.notServed("/" + second.str("preview_url"), "the preview taken off is still there");
    }

    private static boolean magicPng(String path) {
        return magic(path).endsWith("PNG");
    }

    /** (2026-12-10) agents look at a model from any angle: look.html is served, and look.mjs saves the picture (Chrome and node). */
    private static void look(String id) {
        check(Support.status("/addons/3d-player/page/look.html") == 200);
        String node = Support.which("node");
        if (node == null || !TestEnvironment.chromeThere()) {
            TestEnvironment.skip("looking at a model from an angle (no Google Chrome or node)");
            return;
        }
        Path folder = TempDirs.make("ps-look-");
        Path shot = folder.resolve("look.png");
        Programs.Out r = runLook(node, id, "front,top,45:-30", shot);
        byte[] png = Files.exists(shot) ? Text.bytes(shot) : new byte[0];
        check(r.code() == 0 && png.length > 2000 && new String(Arrays.copyOf(png, 4), StandardCharsets.ISO_8859_1).equals("\u0089PNG"), Support.tail(r.all(), 800));
        r = runLook(node, id, "sideways", shot);
        check(r.code() == 1 && r.stderr().contains("isn't a view"), r.code(), r.all());
        try {
            Files.deleteIfExists(shot);
        } catch (IOException ignored) {
            // the folder goes at the end anyway
        }
        TempDirs.remove(folder);
    }

    private static Programs.Out runLook(String node, String id, String views, Path shot) {
        ProcessBuilder b = Programs.builder(node, TestEnvironment.ROOT.resolve("user-additional-features/3d player/tools/look.mjs"), id, views, shot);
        b.environment().put("PIXEL_STUDIOS_PORT", String.valueOf(TestEnvironment.PORT));
        b.environment().put("PIXEL_STUDIOS_CHROME", TestEnvironment.CHROME);   // the Chrome the tests found (Linux CI too)
        return Programs.run(b, 150);
    }
}
