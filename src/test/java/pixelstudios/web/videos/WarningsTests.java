package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.Fixtures;
import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Steps;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Test group: video_warnings. */
final class WarningsTests {
    private WarningsTests() {}

    private static JsonValue size(int w, int h) { return JsonValue.obj("w", w, "h", h); }

    private static JsonValue design(JsonValue size) {
        return JsonValue.obj("way", "layout", "size", size, "layout", JsonValue.obj("bg", "frame", "dim", 30,
                "title", JsonValue.obj("x", 50, "y", 20, "w", 80, "size", 10, "color", "#ffffff"), "chars", JsonValue.arr()));
    }

    /**
     * (2026-12-15) GET /api/reels/&lt;id&gt;/warnings: the warnings that need no drawing, for the agents' tools. A scene made on a
     * site and not downloaded is Left out (must fix), a character card with no picture file is Missing pictures (must fix),
     * the whole video has a Cover warning until it has a cover and covers, and ?only=video gives the whole video's alone.
     */
    static void videoWarnings(TestContext ctx) {
        JsonValue p = Steps.project("TEST warnings p", "site", "kling");
        String pid = p.str("id");
        JsonValue r = Api.newReel(pid, "TEST warnings v", List.of("one", "two"));
        String rid = r.str("id"), base = "/api/reels/" + rid, c1 = r.get("clips").get(0).str("id"), c2 = r.get("clips").get(1).str("id");
        JsonValue all = Api.get(base + "/warnings");
        check(all.get("warnings").any(w -> w.str("scene_id").equals(c1) && w.str("kind").equals("Left out") && w.truthy("must_fix") && w.str("text").contains("isn't downloaded yet")), all);
        check(all.get("warnings").filter(w -> w.str("kind").equals("Cover")).size() == 2 && all.get("warnings").any(w -> w.str("text").contains("no covers")), all);
        // a scene made here, naming a character card that has no picture
        JsonValue fox = ok(base + "/images", JsonValue.obj("kind", "character", "name", "Fox"));
        ok(base + "/clips/" + c2, JsonValue.obj("maker", "custom", "template", "two-characters", "images", JsonValue.obj("characters", JsonValue.arr(fox.str("id")))));
        JsonValue now = Api.get(base + "/warnings");
        check(now.get("warnings").any(w -> w.str("scene_id").equals(c2) && w.str("kind").equals("Missing pictures") && w.truthy("must_fix") && w.str("text").contains("a picture of Fox")), now);
        check(now.get("must_fix").num() >= 2, now);
        // a cover and covers: the whole video's warnings go
        ok(base, JsonValue.obj("cover", design(size(1080, 1920)), "covers", JsonValue.arr(design(size(1080, 1080)).with("name", "Square"))));
        JsonValue covered = Api.get(base + "/warnings?only=video");
        check(covered.get("warnings").isEmpty(), covered);
        check(Api.get(base + "/warnings").get("warnings").filter(w -> w.str("kind").equals("Cover")).isEmpty());
        ok(base, JsonValue.obj("cover", null));
        JsonValue one = Api.get(base + "/warnings?only=video");
        check(one.get("warnings").size() == 1 && one.get("warnings").get(0).str("text").contains("no cover") && one.get("warnings").get(0).str("scene").equals("Whole video"), one);
        movementOnVariant(base, c1, c2);
        Api.delete(base);
        Api.delete("/api/projects/" + pid);
    }

    /** (2026-12-29, the owner: a warning before Compile) a scene's movement the shown variant has no part for: named, never must fix; only for that variant. */
    private static void movementOnVariant(String base, String c1, String c2) {
        JsonValue hero = ok("/api/images/code", JsonValue.obj("name", "TEST leg hero", "svg", Fixtures.RIGGED, "tags", JsonValue.arr("character")));
        String hid = hero.str("id"), lacking = Fixtures.RIGGED.replace("<g id=\"ps-leg-l\"", "<g id=\"plain\"");
        String vid = ok("/api/images/" + hid + "/variants", JsonValue.obj("name", "Sitting", "svg", lacking)).get("variants").get(0).str("id");
        JsonValue kick = ok("/api/movements", JsonValue.obj("name", "TEST kick", "steps", JsonValue.arr(JsonValue.obj("part", "leg-l", "kind", "swing"))));
        String card = ok(base + "/images", JsonValue.obj("kind", "character", "name", "Hero")).str("id");
        ok(base + "/images/" + card + "/image?from_image=" + hid);
        JsonValue cast = JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("actions", JsonValue.arr(JsonValue.obj("move", kick.str("id"), "when", "start")))));
        JsonValue shown = JsonValue.obj("characters", JsonValue.arr(card), "variants", JsonValue.obj("characters.0", JsonValue.obj("use", vid)));
        ok(base + "/clips/" + c1, JsonValue.obj("maker", "custom", "template", "two-characters", "images", shown, "cast", cast));
        ok(base + "/clips/" + c2, JsonValue.obj("images", JsonValue.obj("characters", JsonValue.arr(card)), "cast", cast));   // carries Sitting on from the scene before
        List<JsonValue> got = cantPlay(base);
        check(got.size() == 2 && got.get(0).str("scene_id").equals(c1) && !got.get(0).truthy("must_fix") && got.get(1).str("scene_id").equals(c2), got);
        String t = got.get(0).str("text");
        check(t.contains("TEST leg hero") && t.contains("Sitting") && t.contains("no left leg") && t.contains("TEST kick") && t.contains("won't play"), t);
        String def = Api.state().get("images").byId(hid).str("variant_id");
        ok(base + "/clips/" + c1, JsonValue.obj("images", JsonValue.obj("characters", JsonValue.arr(card), "variants", JsonValue.obj("characters.0", JsonValue.obj("use", def)))));
        check(cantPlay(base).isEmpty(), cantPlay(base));   // the default has the leg, in both scenes
        ok(base + "/clips/" + c2, JsonValue.obj("images", JsonValue.obj("characters", JsonValue.arr(card), "variants", JsonValue.obj("characters.0", JsonValue.obj("switch", JsonValue.arr(JsonValue.obj("to", vid, "when", "end")))))));
        check(cantPlay(base).size() == 1 && cantPlay(base).get(0).str("text").contains("changes to “Sitting”"), cantPlay(base));
    }

    private static List<JsonValue> cantPlay(String base) { return Api.get(base + "/warnings").get("warnings").filter(w -> w.str("kind").equals("Movement can't play")); }
}
