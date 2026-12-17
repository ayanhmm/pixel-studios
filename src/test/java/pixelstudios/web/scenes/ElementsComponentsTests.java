package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: elements_components (Components → Elements, and elements in video and project documents). */
final class ElementsComponentsTests {
    private ElementsComponentsTests() {}

    private static JsonValue fly(Object... extra) {
        JsonValue o = JsonValue.obj("name", "A", "element", "el-fly");
        for (int i = 0; i < extra.length; i += 2) o.put((String) extra[i], extra[i + 1]);
        return JsonValue.arr(o);
    }

    /**
     * 2026-12-01: Components → Elements for a project and a video (named, checked, kept, in use keeps the block); a
     * rigged element's movements; elements in video documents (the video's own and a scene's, by name, back again) and in
     * project documents.
     */
    static void elementsComponents(TestContext ctx) {
        String rig = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 20 10\"><g id=\"ps-wing-l\"><rect width=\"8\" height=\"3\"/></g>"
                + "<g id=\"ps-wing-r\"><rect x=\"12\" width=\"8\" height=\"3\"/></g><rect x=\"8\" width=\"4\" height=\"6\"/></svg>";
        JsonValue bird = ok("/api/images/code", JsonValue.obj("name", "TEST el bird", "svg", rig, "tags", "thing"));
        JsonValue star = ok("/api/images/code", JsonValue.obj("name", "TEST el star", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\"/></svg>"));
        String birdId = bird.str("id"), starId = star.str("id");
        JsonValue crows = JsonValue.obj("name", "Crows", "element", "el-fly", "image", birdId, "settings", JsonValue.obj("count", 5), "moves", JsonValue.arr(JsonValue.obj("movement", "m-wing-flap", "speed", 1.5)));
        // a project's: checked (a name; moves: a movement from the catalog, speed and amount in range, at most 4)
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST el comp", "topic", "t", "site", "kling", "format", "vertical"));
        String pid = p.str("id");
        for (JsonValue bad : JsonValue.arr(JsonValue.arr(JsonValue.obj("element", "el-fly")), JsonValue.arr(JsonValue.obj("name", "", "element", "el-fly")), JsonValue.arr(JsonValue.obj("name", "x".repeat(81), "element", "el-fly")),
                JsonValue.arr(JsonValue.obj("name", "A", "element", "nope")), fly("moves", JsonValue.arr(JsonValue.obj("movement", "nope"))), fly("moves", JsonValue.arr(JsonValue.obj("movement", "m-wing-flap", "speed", 9))),
                fly("moves", JsonValue.arr(JsonValue.obj("movement", "m-wing-flap", "fast", 1))), fly("moves", Calls.times(JsonValue.obj("movement", "m-wing-flap"), 5)), fly("moves", "x"),
                Calls.times(JsonValue.obj("name", "A", "element", "el-fly"), 41), "x"))
            check(Calls.post("/api/projects", JsonValue.obj("id", pid, "elements", bad)) == 400, bad);
        ok("/api/projects", JsonValue.obj("id", pid, "elements", JsonValue.arr(crows, JsonValue.obj("name", "Stars", "element", "Twinkling", "image", starId))));
        JsonValue pj = Calls.projectOf(pid);
        eq(pj.get("elements"), JsonValue.arr(crows, JsonValue.obj("name", "Stars", "element", "el-twinkle", "image", starId)), pj.get("elements"));
        // a video's own; a block in use (by a project's or a video's elements) can't be deleted
        JsonValue r = Api.newReel(pid, "TEST el comp v", List.of("a", "b"));
        String rid = r.str("id");
        JsonValue mine = ok("/api/templates/blocks", JsonValue.obj("from", "el-drift", "name", "TEST el clouds"));
        String mid = mine.str("id");
        ok("/api/reels/" + rid, JsonValue.obj("elements", JsonValue.arr(JsonValue.obj("name", "Clouds", "element", mid, "image", starId, "moves", JsonValue.arr(JsonValue.obj("movement", "m-wing-flap", "amount", 1))))));
        JsonValue clouds = JsonValue.obj("name", "Clouds", "element", mid, "image", starId, "moves", JsonValue.arr(JsonValue.obj("movement", "m-wing-flap")));
        eq(reel(rid).get("elements"), JsonValue.arr(clouds), reel(rid).get("elements"));   // 1 = as built: left out
        check(Calls.deleteStatus("/api/templates/blocks/" + mid) == 400);
        check(Calls.post("/api/reels/" + rid, JsonValue.obj("elements", JsonValue.arr(JsonValue.obj("element", "el-fly")))) == 400);   // a name is needed here
        // a scene's own elements with moves: in its spec, by name, with the movement
        List<String> clips = reel(rid).get("clips").strs("id");
        check(clips.size() == 2, clips);
        String c0 = clips.get(0), c1 = clips.get(1);
        String base = "/api/reels/" + rid + "/clips/" + c0;
        ok(base, JsonValue.obj("template", "story-card", "elements", JsonValue.arr(JsonValue.obj("element", "el-fly", "image", birdId, "moves", JsonValue.arr(JsonValue.obj("movement", "m-wing-flap", "speed", 2))))));
        JsonValue spec = get(base + "/template-spec");
        eq(spec.get("elements").get(0).get("moves"), JsonValue.arr(JsonValue.obj("movement", "m-wing-flap", "name", "Wing flap", "speed", 2)), spec.get("elements").get(0));
        check(spec.get("elements").get(0).get("instruction").contains("Wing flap"), spec.get("elements").get(0).get("instruction"));
        check(Calls.post(base, JsonValue.obj("elements", JsonValue.arr(JsonValue.obj("element", "el-fly", "moves", JsonValue.arr(JsonValue.obj("movement", "nope")))))) == 400);
        String[] made = documents(pid, rid, c0, c1, mid, bird, star);   // the second video and the project the project document made
        // cleaning up
        for (String x : List.of(rid, made[0])) Api.delete("/api/reels/" + x);
        ok("/api/projects", JsonValue.obj("id", pid, "elements", JsonValue.arr()));
        check(!Calls.projectOf(pid).has("elements"));
        Api.delete("/api/templates/blocks/" + mid);
        for (String x : List.of(pid, made[1])) Api.delete("/api/projects/" + x);
        for (JsonValue im : List.of(bird, star)) Api.delete("/api/images/" + im.str("id"));
    }

    /**
     * Video documents: the video's elements and a scene's, by name; back into another video, ids again. Also a project
     * document's elements and the formats. Gives back the second video's id and that project's.
     */
    private static String[] documents(String pid, String rid, String c0, String c1, String mid, JsonValue bird, JsonValue star) {
        String birdId = bird.str("id"), starId = star.str("id");
        JsonValue doc = get("/api/reels/" + rid + "/export");
        eq(doc.get("elements"), JsonValue.arr(JsonValue.obj("name", "Clouds", "element", "TEST el clouds", "image", "TEST el star", "moves", JsonValue.arr(JsonValue.obj("movement", "Wing flap")))), doc.get("elements"));
        JsonValue s0 = doc.get("scenes").byId(c0);
        eq(s0.get("elements"), JsonValue.arr(JsonValue.obj("element", "Flying across", "image", "TEST el bird", "moves", JsonValue.arr(JsonValue.obj("movement", "Wing flap", "speed", 2)))), s0.opt("elements"));
        check(!doc.get("scenes").byId(c1).has("elements"));
        JsonValue r2 = Api.newReel(pid, "TEST el comp v2", List.of("a", "b"));
        String rid2 = r2.str("id");
        JsonValue all = doc.get("elements").copy().add(JsonValue.obj("name", "Bad", "element", "nope")).add(JsonValue.obj("name", "No pic", "element", "el-shine", "picture", "nothing like this"));
        JsonValue doc2 = JsonValue.obj("elements", all, "scenes", JsonValue.arr(JsonValue.obj("narration", "one", "template", "story-card", "elements", s0.get("elements")),
                JsonValue.obj("narration", "two", "elements", JsonValue.arr(JsonValue.obj("element", "el-fall", "moves", JsonValue.arr(JsonValue.obj("movement", "nope")))))));
        JsonValue chk = ok("/api/reels/" + rid2 + "/import", JsonValue.obj("doc", doc2));
        check(chk.get("applied").isFalse() && chk.get("issues").any(x -> {
            JsonValue text = x.has("problem") ? x.get("problem") : x.has("text") ? x.get("text") : JsonValue.of("");
            return text.contains("no BG elements action “nope”") || x.toString().contains("nope");
        }), chk.get("issues"));
        ok("/api/reels/" + rid2 + "/import", JsonValue.obj("doc", doc2, "apply", true));
        JsonValue v2 = reel(rid2);
        // (2026-12-01) scene 2's element wasn't one of the video's or project's ready ones: added to the video's (the default)
        eq(v2.get("elements"), JsonValue.arr(JsonValue.obj("name", "Clouds", "element", mid, "image", starId, "moves", JsonValue.arr(JsonValue.obj("movement", "m-wing-flap"))),
                JsonValue.obj("name", "No pic", "element", "el-shine"), JsonValue.obj("name", "Falling", "element", "el-fall")), v2.get("elements"));
        eq(v2.get("clips").get(0).get("elements"), JsonValue.arr(JsonValue.obj("element", "el-fly", "image", birdId, "moves", JsonValue.arr(JsonValue.obj("movement", "m-wing-flap", "speed", 2)))),
                v2.get("clips").get(0).opt("elements"));
        eq(v2.get("clips").get(1).get("elements"), JsonValue.arr(JsonValue.obj("element", "el-fall")), v2.get("clips").get(1).opt("elements"));   // the unknown movement left out, the element kept
        // a project document's elements
        JsonValue pa = ok("/api/projects/import", JsonValue.obj("doc", JsonValue.obj("project", JsonValue.obj("name", "TEST el pdoc", "site", "kling", "elements", JsonValue.arr(
                JsonValue.obj("name", "Crows", "element", "Flying across", "image", "TEST el bird", "moves", JsonValue.arr(JsonValue.obj("movement", "Wing flap"))),
                JsonValue.obj("name", "Bad", "element", "nope")))), "apply", true));
        JsonValue pj2 = state().get("projects").byId(pa.get("project").str("id"));
        eq(pj2.get("elements"), JsonValue.arr(JsonValue.obj("name", "Crows", "element", "el-fly", "image", birdId, "moves", JsonValue.arr(JsonValue.obj("movement", "m-wing-flap")))), pj2.opt("elements"));
        // the formats say so
        JsonValue vf = get("/video-format.json");
        check(vf.get("properties").has("elements") && vf.get("properties").get("scenes").get("items").get("properties").has("elements"), vf.get("properties").keys());
        JsonValue pf = get("/project-format.json");
        check(pf.get("properties").get("project").get("properties").has("elements"));
        return new String[] {rid2, pj2.str("id")};
    }
}
