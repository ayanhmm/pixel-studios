package pixelstudios.web.videos;

import testsupport.helpers.Api;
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
        Api.delete(base);
        Api.delete("/api/projects/" + pid);
    }
}
