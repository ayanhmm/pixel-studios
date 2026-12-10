package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: desk_edit, carry, camera_when, scene_elements, element_carry. */
final class SceneDetailTests {
    private SceneDetailTests() {}

    /**
     * 2026-12-01: Edit → Drawing desk: an SVG in Catalog → Images gets a new drawing (POST /images/&lt;id&gt;/svg): a new
     * file, the one before kept in media/images/originals/ (edited {previous, at, times}), its parts read again, its
     * measurements and crop dropped; undo puts the one before back; only library SVGs; bad SVG refused.
     */
    static void deskEdit(Ctx ctx) {
        String start = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 200 400\"><g id=\"ps-head\" data-pivot=\"100 146\"><circle cx=\"100\" cy=\"92\" r=\"46\" fill=\"#e3ad78\"/><g id=\"ps-eyes\"><circle cx=\"83\" cy=\"95\" r=\"5\"/></g>";
        String v1 = start + "</g></svg>";
        String v2 = start + "<g id=\"ps-brows-rest\"><path d=\"M74 80 H92\"/></g><g id=\"ps-brows-angry\" style=\"opacity:0\"><path d=\"M74 76 L92 83\"/></g></g></svg>";
        J im = ok("/api/images/code", J.obj("name", "TEST desk " + "x".repeat(50), "svg", v1, "tags", "character"));
        String image = "/api/images/" + im.str("id");
        ok(image, J.obj("fit", J.obj("x", 0.2, "y", 0.1, "w", 0.6, "h", 0.8, "ar", 0.5, "v", 6)));
        String first = im.str("file");
        J e = ok(image + "/svg", J.obj("svg", v2));
        check(!e.str("file").equals(first) && e.get("rig").contains("brows-angry") && !e.has("fit") && e.get("edited").num("times") == 1, e);
        Path prev = ctx.data.resolve(e.get("edited").str("previous"));
        check(e.get("edited").str("previous").startsWith("media/images/originals/") && prev.getFileName().toString().contains("(before ")
                && Text.count(Text.read(prev), "ps-brows") == 0, prev);
        check(!Files.exists(ctx.data.resolve(first)) && Text.count(Text.read(ctx.data.resolve(e.str("file"))), "ps-brows") == 2);
        J u = ok(image + "/svg", J.obj("undo", true));
        check(!u.get("rig").contains("brows-angry") && u.get("edited").num("times") == 2 && !Text.read(ctx.data.resolve(u.str("file"))).contains("ps-brows"));
        check(Calls.post(image + "/svg", J.obj("svg", "<html>no</html>")) == 400);
        check(Calls.post("/api/images/img-nope/svg", J.obj("svg", v1)) == 404);
        Path pic = Media.rgbaPng(ctx.tmp().resolve("desk.png"), 20, 20, 2, 2, 10, 10);
        Http.Res p = Calls.upload("/api/images/upload?name=TEST%20desk%20png", Text.bytes(pic), "desk.png");
        check(p.status() == 200 && Calls.post("/api/images/" + p.json().str("id") + "/svg", J.obj("svg", v1)) == 400);   // only an SVG
        J nothing = ok("/api/images/code", J.obj("name", "TEST desk fresh", "svg", v1));
        check(Calls.post("/api/images/" + nothing.str("id") + "/svg", J.obj("undo", true)) == 400);   // nothing to go back to
        for (J one : List.of(im, p.json(), nothing)) Api.delete("/api/images/" + one.str("id"));
    }

    /**
     * 2026-12-01: a character's loops across a cut: a scene's images.layers["characters.&lt;n&gt;"].carry is place (the
     * default, left out), any or never; only on characters; kept with the scene (the page draws it).
     */
    static void carry(Ctx ctx) {
        J pr = ok("/api/projects", J.obj("name", "TEST carry p", "topic", "t", "site", "kling", "format", "vertical"));
        J r = Api.newReel(pr.str("id"), "TEST carry v", List.of("a", "b"));
        String rid = r.str("id"), clip = "/api/reels/" + rid + "/clips/" + r.get("clips").get(1).str("id");
        ok(clip, J.obj("images", J.obj("layers", J.obj("characters.0", J.obj("carry", "any"), "characters.1", J.obj("carry", "never", "x", 60)))));
        J ly = reel(rid).get("clips").get(1).get("images").get("layers");
        check(ly.get("characters.0").str("carry").equals("any") && ly.get("characters.1").is(J.obj("carry", "never", "x", 60)), ly);
        for (J bad : J.arr(J.obj("characters.0", J.obj("carry", "always")), J.obj("things.0", J.obj("carry", "any")), J.obj("characters.0", J.obj("carry", 1))))
            check(Calls.post(clip, J.obj("images", J.obj("layers", bad))) == 400, bad);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
    }

    /**
     * 2026-12-01: a moving camera (push, pull, pan, zoom-on-face, shake) can start at a moment of the scene:
     * settings camera.when (like a sound's) + offset; "" = at its seconds. The page notes when the moment wasn't there.
     */
    static void cameraWhen(Ctx ctx) {
        J p = ok("/api/projects", J.obj("name", "TEST camwhen", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        J r = ok("/api/reels", J.obj("project_id", p.str("id"), "title", "CW", "prompts", J.arr(J.obj("visual", "a cat", "narration", "Hello cat", "on_screen_text", "CAT"))));
        String rid = r.str("id"), cid = r.get("clips").get(0).str("id");
        String base = "/api/reels/" + rid + "/clips/" + cid;
        J shake = J.obj("camera", "shake");
        ok(base, J.obj("overrides", shake, "template_settings", J.obj("camera", J.obj("when", "word:1", "offset", 0.25))));
        eq(reel(rid).get("clips").get(0).get("template_settings").get("camera"), J.obj("when", "word:1", "offset", 0.25));
        ok(base, J.obj("overrides", shake, "template_settings", J.obj("camera", J.obj("when", "action:characters.0.0"))));
        ok(base, J.obj("overrides", J.obj("camera", "push-in"), "template_settings", J.obj("camera", J.obj("when", ""))));
        for (J bad : J.arr(J.obj("camera", J.obj("when", "word:seven")), J.obj("camera", J.obj("offset", 99)), J.obj("camera", J.obj("offset", "1"))))
            check(Calls.post(base, J.obj("overrides", shake, "template_settings", bad)) == 400, bad);
        check(Calls.post(base, J.obj("overrides", J.obj("camera", "camera-still"), "template_settings", J.obj("camera", J.obj("when", "start")))) == 400);   // a still camera has no start
        // the page's note (a moment that wasn't there): kept on the scene, "" clears it
        String times = "/api/reels/" + rid + "/sfx-times";
        ok(times, J.obj("clips", J.obj(), "camera_notes", J.obj(cid, "The camera's moment “word:7” isn't in this scene")));
        check(reel(rid).get("clips").get(0).str("camera_note").contains("word:7"));
        ok(times, J.obj("clips", J.obj(), "camera_notes", J.obj(cid, "")));
        check(!reel(rid).get("clips").get(0).has("camera_note"));
        check(Calls.post(times, J.obj("clips", J.obj(), "camera_notes", J.obj(cid, 5))) == 400);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + p.str("id"));
    }

    /**
     * 2026-12-01: a scene picture's moving elements: parts named e1-wing-l… are its rig; its moves can belong to an
     * element, and its timeline gives them a from, a to (or none: till the end) and an after.
     */
    static void sceneElements(Ctx ctx) {
        String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 540 960\"><rect width=\"540\" height=\"960\" fill=\"#7ab\"/>"
                + "<g data-el=\"e1\" data-name=\"Crow\"><g id=\"ps-e1\"><g id=\"ps-e1-wing-l\"><path d=\"M1 1h9v9z\"/></g><g id=\"ps-e1-tail\"><path d=\"M1 1h5v5z\"/></g></g></g></svg>";
        J d = ok("/api/images/code", J.obj("name", "TEST scene elements", "svg", svg, "tags", "place"));
        eq(d.get("rig"), J.arr("e1", "e1-wing-l", "e1-tail"), d.opt("rig"));
        String mv = ok("/api/movements", J.obj("name", "TEST flap el", "steps", J.arr(J.obj("part", "wing-l", "kind", "swing")))).str("id");
        J good = J.obj("custom", J.arr(J.obj("movement", mv, "element", "e1", "speed", 1.2),
                J.obj("movement", mv, "element", "e1", "from", 1, "to", 4),
                J.obj("movement", mv, "element", "e1", "from", 0, "after", 1)));
        String image = "/api/images/" + d.str("id");
        J x = ok(image, J.obj("moves", good));
        eq(x.get("moves").get("custom").get(2), J.obj("movement", mv, "element", "e1", "from", 0, "after", 1), x.get("moves"));
        for (J bad : J.arr(J.obj("custom", J.arr(J.obj("movement", mv, "element", "elephant"))), J.obj("custom", J.arr(J.obj("movement", mv, "from", 3, "to", 2))),
                J.obj("custom", J.arr(J.obj("movement", mv, "to", 2))), J.obj("custom", J.arr(J.obj("movement", mv, "from", 0, "after", 1.5))),
                J.obj("moves", J.obj("idle", J.obj("element", "e1")))))
            check(Calls.post(image, J.obj("moves", bad)) == 400, bad);
        Api.delete(image);
        Api.delete("/api/movements/" + mv);
    }

    /**
     * 2026-12-01: a scene's background element can say how it goes on across a cut: carry place (default, left out),
     * any or never; kept with the scene (the page draws it).
     */
    static void elementCarry(Ctx ctx) {
        J pr = ok("/api/projects", J.obj("name", "TEST elcarry p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        J r = Api.newReel(pr.str("id"), "TEST elcarry v", List.of("a", "b"));
        String rid = r.str("id"), clip = "/api/reels/" + rid + "/clips/" + r.get("clips").get(1).str("id");
        Api.ownFor(clip, List.of(), List.of(J.obj("element", "el-drift")));
        ok(clip, J.obj("elements", J.arr(J.obj("element", "el-drift", "carry", "any"), J.obj("element", "el-drift", "carry", "never"))));
        J els = reel(rid).get("clips").get(1).get("elements");
        eq(els.map(e -> e.opt("carry")), Arrays.asList("any", "never"), els);
        check(Calls.post(clip, J.obj("elements", J.arr(J.obj("element", "el-drift", "carry", "always")))) == 400);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
    }
}
