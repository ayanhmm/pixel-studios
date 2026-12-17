package pixelstudios.web.templates;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Part of the templates group: templates on projects, videos and scenes, and in AI Scripts. */
final class TemplateUse {
    private TemplateUse() {}

    /**
     * Projects pick templates and a default; a video adds more and its own sound; a scene picks one and changes parts.
     * Removes the template and block given when done.
     */
    static void onProjectsAndScenes(JsonValue mine, JsonValue fast) {
        String mineId = mine.str("id");
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Tp", "topic", "t", "site", "kling", "format", "vertical"));
        String pid = p.str("id");
        check(Calls.post("/api/projects", JsonValue.obj("id", pid, "templates", JsonValue.arr("nope"))) == 400);
        check(Calls.post("/api/projects", JsonValue.obj("id", pid, "template", "nope")) == 400);
        JsonValue pr = ok("/api/projects", JsonValue.obj("id", pid, "templates", JsonValue.arr("caption-punch"), "template", "Story card"));
        check(pr.str("template").equals("story-card") && pr.get("templates").is(JsonValue.arr("story-card", "caption-punch")), pr);
        JsonValue hero = ok("/api/projects/" + pid + "/images", JsonValue.obj("kind", "character", "name", "Kai"));
        JsonValue r = ok("/api/reels", JsonValue.obj("project_id", pid, "title", "T", "prompts", JsonValue.arr(JsonValue.obj("visual", "Kai at the river", "characters", JsonValue.arr("Kai")),
                JsonValue.obj("visual", "a title", "template", "caption-punch"))));
        String rid = r.str("id");
        check(r.get("clips").size() == 2, r.get("clips"));
        JsonValue c0 = r.get("clips").get(0), c1 = r.get("clips").get(1);
        check(c0.str("template_effective").equals("story-card") && c0.str("sound_effective").equals("soft-devotional"));
        check(c0.get("template_check").contains("needs a place") && c0.get("template_check").contains("Kai has no picture yet"), c0.get("template_check"));
        check(c1.str("template_effective").equals("caption-punch") && c1.get("template_check").is(JsonValue.arr("needs on-screen text")), c1.get("template_check"));
        check(Calls.post("/api/reels/" + rid, JsonValue.obj("sound", "slide-in-left")) == 400);   // not a sound block
        JsonValue rv = ok("/api/reels/" + rid, JsonValue.obj("templates", JsonValue.arr("Quick story"), "sound", "epic", "template", "dramatic-moment"));
        check(rv.get("templates").is(JsonValue.arr(mineId)) && rv.str("sound").equals("epic") && rv.get("clips").get(0).str("sound_effective").equals("epic")
                && rv.get("clips").get(0).str("template_effective").equals("dramatic-moment"));
        String base = "/api/reels/" + rid + "/clips/" + c0.str("id");
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("template", "nope"), JsonValue.obj("overrides", JsonValue.obj("camera", "slow-zoom-in")), JsonValue.obj("overrides", JsonValue.obj("wings", "x")), JsonValue.obj("overrides", "x")))
            check(Calls.post(base, bad) == 400, bad);
        JsonValue c = ok(base, JsonValue.obj("template", "two-characters", "overrides", JsonValue.obj("camera", "Zoom on face", "layout", "one-centre")));
        check(c.str("template").equals("two-characters") && c.get("overrides").is(JsonValue.obj("camera", "zoom-on-face", "layout", "one-centre")));
        eq(c.get("template_check"), JsonValue.arr("needs a place", "Kai has no picture yet"), c.get("template_check"));   // its layout is one-centre now: 1 character is right
        c = ok(base, JsonValue.obj("overrides", JsonValue.obj()));
        check(!c.has("overrides") && c.get("template_check").contains("needs 2 characters, has 1"), c.get("template_check"));
        JsonValue made = fromScript(pid);
        // in use: can't be removed; afterwards it can
        check(Calls.deleteStatus("/api/templates/" + mineId) == 400);
        for (String x : List.of(made.str("id"), rid)) Api.delete("/api/reels/" + x);
        Api.delete("/api/projects/" + pid + "/images/" + hero.str("id"));
        Api.delete("/api/projects/" + pid);
        Api.delete("/api/templates/" + mineId);
        Api.delete("/api/templates/blocks/" + fast.str("id"));
        check(!state().get("templates").get("templates").any(t -> t.str("id").equals(mineId)));
    }

    /** A script names templates and parts by name. */
    private static JsonValue fromScript(String pid) {
        JsonValue s1 = ok("/api/agent-scripts", JsonValue.obj("title", "Tpl script", "project", pid, "template", "Caption punch",
                "prompts", JsonValue.arr(JsonValue.obj("visual", "x", "template", "Two characters", "overrides", JsonValue.obj("camera", "Shake", "wings", "x", "sound", "nope")),
                        JsonValue.obj("visual", "y", "template", "made up"))));
        check(s1.str("template").equals("caption-punch") && s1.get("prompts").get(0).str("template").equals("two-characters")
                && s1.get("prompts").get(0).get("overrides").is(JsonValue.obj("camera", "shake")), s1);
        check(s1.get("prompts").get(1).is("y"));
        JsonValue made = ok("/api/agent-scripts/" + s1.str("name") + "/create", JsonValue.obj("project_id", pid));
        check(reel(made.str("id")).get("clips").get(0).get("overrides").is(JsonValue.obj("camera", "shake")) && reel(made.str("id")).str("template").equals("caption-punch"));
        return made;
    }
}
