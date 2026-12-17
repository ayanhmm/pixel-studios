package pixelstudios.web.templates;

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

/** Test groups: template_spec, morphs. */
final class SpecMorphTests {
    private SpecMorphTests() {}

    /** A scene's full instructions for its template (blocks, values, filled instructions), and its own tweaks. */
    static void templateSpec(TestContext ctx) {
        JsonValue all = state().get("templates");
        check(all.get("blocks").all(b -> b.truthy("instruction")), all.get("blocks").filter(b -> !b.truthy("instruction")).stream().map(b -> b.str("id")).toList());
        JsonValue sc = all.get("templates").byId("story-card");
        check(sc.str("instructions").contains("from 100% to 112%") && !sc.str("instructions").contains("{"), sc.get("instructions"));
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Spec", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        check(p.opt("subtitles").isNull());
        JsonValue r = ok("/api/reels", JsonValue.obj("project_id", p.str("id"), "title", "S", "prompts", JsonValue.arr(JsonValue.obj("visual", "a cat", "narration", "Hello cat", "on_screen_text", "CAT"))));
        String rid = r.str("id"), cid = r.get("clips").get(0).str("id");
        check(r.get("setup").get("subtitles").isNull());   // nothing decided unless chosen
        String base = "/api/reels/" + rid + "/clips/" + cid;
        JsonValue spec = get(base + "/template-spec");
        check(spec.get("template").str("id").equals("story-card") && spec.get("frame").is(JsonValue.obj("width", 1080, "height", 1920, "fps", 30)));
        check(spec.get("slots").get("background").get("values").get("to").is(112) && spec.get("scene").str("narration").equals("Hello cat")
                && !spec.get("instructions").contains("Hello cat"));
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("template_settings", JsonValue.obj("background", JsonValue.obj("to", 999))), JsonValue.obj("template_settings", JsonValue.obj("wings", JsonValue.obj())),
                JsonValue.obj("template_settings", JsonValue.obj("camera", JsonValue.obj("to", 5))), JsonValue.obj("template_settings", "x")))
            check(Calls.post(base, bad) == 400, bad);
        ok(base, JsonValue.obj("template_settings", JsonValue.obj("background", JsonValue.obj("to", 130, "duration", 3)), "overrides", JsonValue.obj("camera", "shake")));
        spec = get(base + "/template-spec");
        check(spec.get("slots").get("background").get("values").get("to").is(130)
                && spec.get("instructions").contains("from 100% to 130% of its size over 3 seconds"), spec.get("instructions"));
        check(spec.get("slots").get("camera").str("block").equals("shake") && spec.get("slots").get("camera").get("values").get("strength").is(2));
        ok(base, JsonValue.obj("template_settings", JsonValue.obj()));
        check(!reel(rid).get("clips").get(0).has("template_settings"));
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + p.str("id"));
    }

    /**
     * A scene's pictures' morphs (how each looks: darken, soften, tint, flip, focus…): checked, kept with the pictures,
     * in the export and import; and a Compile's getting-ready progress, reported by the page.
     */
    static void morphs(TestContext ctx) {
        String square = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#36c\"/></svg>";
        JsonValue im = ok("/api/images/code", JsonValue.obj("name", "Morph Pic", "svg", square, "tags", "place"));
        String iid = im.str("id");
        JsonValue r = Api.newReel("cinematic-nature", "Morphs", List.of("a"));
        String rid = r.str("id"), base = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        JsonValue good = JsonValue.obj("place", JsonValue.obj("brightness", -35, "blur", 3, "preset", "readable", "focus_x", 30, "focus_y", 60, "vignette", 40),
                "things.0", JsonValue.obj("flip", true, "tint", "#4a6cf7", "tint_amount", 35));
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("place", JsonValue.obj("brightness", -90)), JsonValue.obj("things.123", JsonValue.obj("blur", 1)), JsonValue.obj("place", JsonValue.obj("sparkle", 1)),
                JsonValue.obj("place", JsonValue.obj("tint", "blue")), JsonValue.obj("place", JsonValue.obj("flip", "yes")), JsonValue.obj("place", "dark"), "x"))
            check(Calls.post(base, JsonValue.obj("images", JsonValue.obj("place", iid, "morphs", bad))) == 400, bad);
        Api.ownFor(base, List.of(iid), List.of());
        ok(base, JsonValue.obj("images", JsonValue.obj("place", iid, "things", JsonValue.arr(iid), "morphs", good.with("characters.0", JsonValue.obj()))));
        JsonValue cl = reel(rid).get("clips").get(0);
        eq(cl.get("images").get("morphs"), good, cl.get("images"));   // empty ones left out
        JsonValue d = get("/api/reels/" + rid + "/export");
        eq(d.get("scenes").get(0).get("images").get("morphs"), good);
        JsonValue c = ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("images", JsonValue.obj("place", "Morph Pic", "morphs", JsonValue.obj("place", JsonValue.obj("blur", 99))))))));
        check(c.get("issues").strs("id").contains("scenes[0].images.morphs"));
        // Compile getting ready (the page makes voices and scenes first): shown by the studio and the Compiling page
        String progress = "/api/reels/" + rid + "/progress";
        check(Calls.post(progress, JsonValue.obj("state", "nope")) == 400);
        ok(progress, JsonValue.obj("state", "preparing", "now", "Rendering scene 1 of 1…", "percent", 40, "steps", JsonValue.arr(JsonValue.obj("label", "Scene 1: scene", "state", "now", "detail", "not made yet"))));
        JsonValue pg = get(progress);
        check(pg.str("state").equals("preparing") && pg.get("percent").is(40) && pg.get("steps").get(0).str("state").equals("now"), pg);
        JsonValue jobs = get("/api/builds").get("jobs");
        check(jobs.truthy() && jobs.get(0).str("video").equals(rid) && jobs.get(0).str("state").equals("preparing"), jobs);
        eq(reel(rid).get("build").get("state"), "preparing");
        ok(progress, JsonValue.obj("state", "cancelled"));
        check(get(progress).str("state").equals("cancelled") && get("/api/builds").get("jobs").is(JsonValue.arr()));
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/images/" + iid);
    }
}
