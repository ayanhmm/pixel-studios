package pixelstudios.web.templates;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.J;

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
    static void templateSpec(Ctx ctx) {
        J all = state().get("templates");
        check(all.get("blocks").all(b -> b.truthy("instruction")), all.get("blocks").filter(b -> !b.truthy("instruction")).stream().map(b -> b.str("id")).toList());
        J sc = all.get("templates").byId("story-card");
        check(sc.str("instructions").contains("from 100% to 112%") && !sc.str("instructions").contains("{"), sc.get("instructions"));
        J p = ok("/api/projects", J.obj("name", "Spec", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        check(p.opt("subtitles").isNull());
        J r = ok("/api/reels", J.obj("project_id", p.str("id"), "title", "S", "prompts", J.arr(J.obj("visual", "a cat", "narration", "Hello cat", "on_screen_text", "CAT"))));
        String rid = r.str("id"), cid = r.get("clips").get(0).str("id");
        check(r.get("setup").get("subtitles").isNull());   // nothing decided unless chosen
        String base = "/api/reels/" + rid + "/clips/" + cid;
        J spec = get(base + "/template-spec");
        check(spec.get("template").str("id").equals("story-card") && spec.get("frame").is(J.obj("width", 1080, "height", 1920, "fps", 30)));
        check(spec.get("slots").get("background").get("values").get("to").is(112) && spec.get("scene").str("narration").equals("Hello cat")
                && !spec.get("instructions").contains("Hello cat"));
        for (J bad : J.arr(J.obj("template_settings", J.obj("background", J.obj("to", 999))), J.obj("template_settings", J.obj("wings", J.obj())),
                J.obj("template_settings", J.obj("camera", J.obj("to", 5))), J.obj("template_settings", "x")))
            check(Calls.post(base, bad) == 400, bad);
        ok(base, J.obj("template_settings", J.obj("background", J.obj("to", 130, "duration", 3)), "overrides", J.obj("camera", "shake")));
        spec = get(base + "/template-spec");
        check(spec.get("slots").get("background").get("values").get("to").is(130)
                && spec.get("instructions").contains("from 100% to 130% of its size over 3 seconds"), spec.get("instructions"));
        check(spec.get("slots").get("camera").str("block").equals("shake") && spec.get("slots").get("camera").get("values").get("strength").is(2));
        ok(base, J.obj("template_settings", J.obj()));
        check(!reel(rid).get("clips").get(0).has("template_settings"));
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + p.str("id"));
    }

    /**
     * A scene's pictures' morphs (how each looks: darken, soften, tint, flip, focus…): checked, kept with the pictures,
     * in the export and import; and a Compile's getting-ready progress, reported by the page.
     */
    static void morphs(Ctx ctx) {
        String square = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#36c\"/></svg>";
        J im = ok("/api/images/code", J.obj("name", "Morph Pic", "svg", square, "tags", "place"));
        String iid = im.str("id");
        J r = Api.newReel("cinematic-nature", "Morphs", List.of("a"));
        String rid = r.str("id"), base = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        J good = J.obj("place", J.obj("brightness", -35, "blur", 3, "preset", "readable", "focus_x", 30, "focus_y", 60, "vignette", 40),
                "things.0", J.obj("flip", true, "tint", "#4a6cf7", "tint_amount", 35));
        for (J bad : J.arr(J.obj("place", J.obj("brightness", -90)), J.obj("things.123", J.obj("blur", 1)), J.obj("place", J.obj("sparkle", 1)),
                J.obj("place", J.obj("tint", "blue")), J.obj("place", J.obj("flip", "yes")), J.obj("place", "dark"), "x"))
            check(Calls.post(base, J.obj("images", J.obj("place", iid, "morphs", bad))) == 400, bad);
        Api.ownFor(base, List.of(iid), List.of());
        ok(base, J.obj("images", J.obj("place", iid, "things", J.arr(iid), "morphs", good.with("characters.0", J.obj()))));
        J cl = reel(rid).get("clips").get(0);
        eq(cl.get("images").get("morphs"), good, cl.get("images"));   // empty ones left out
        J d = get("/api/reels/" + rid + "/export");
        eq(d.get("scenes").get(0).get("images").get("morphs"), good);
        J c = ok("/api/reels/" + rid + "/import", J.obj("doc", J.obj("scenes", J.arr(J.obj("images", J.obj("place", "Morph Pic", "morphs", J.obj("place", J.obj("blur", 99))))))));
        check(c.get("issues").strs("id").contains("scenes[0].images.morphs"));
        // Compile getting ready (the page makes voices and scenes first): shown by the studio and the Compiling page
        String progress = "/api/reels/" + rid + "/progress";
        check(Calls.post(progress, J.obj("state", "nope")) == 400);
        ok(progress, J.obj("state", "preparing", "now", "Rendering scene 1 of 1…", "percent", 40, "steps", J.arr(J.obj("label", "Scene 1: scene", "state", "now", "detail", "not made yet"))));
        J pg = get(progress);
        check(pg.str("state").equals("preparing") && pg.get("percent").is(40) && pg.get("steps").get(0).str("state").equals("now"), pg);
        J jobs = get("/api/builds").get("jobs");
        check(jobs.truthy() && jobs.get(0).str("video").equals(rid) && jobs.get(0).str("state").equals("preparing"), jobs);
        eq(reel(rid).get("build").get("state"), "preparing");
        ok(progress, J.obj("state", "cancelled"));
        check(get(progress).str("state").equals("cancelled") && get("/api/builds").get("jobs").is(J.arr()));
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/images/" + iid);
    }
}
