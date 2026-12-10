package pixelstudios.web.templates;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.J;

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
    static void onProjectsAndScenes(J mine, J fast) {
        String mineId = mine.str("id");
        J p = ok("/api/projects", J.obj("name", "Tp", "topic", "t", "site", "kling", "format", "vertical"));
        String pid = p.str("id");
        check(Calls.post("/api/projects", J.obj("id", pid, "templates", J.arr("nope"))) == 400);
        check(Calls.post("/api/projects", J.obj("id", pid, "template", "nope")) == 400);
        J pr = ok("/api/projects", J.obj("id", pid, "templates", J.arr("caption-punch"), "template", "Story card"));
        check(pr.str("template").equals("story-card") && pr.get("templates").is(J.arr("story-card", "caption-punch")), pr);
        J hero = ok("/api/projects/" + pid + "/images", J.obj("kind", "character", "name", "Kai"));
        J r = ok("/api/reels", J.obj("project_id", pid, "title", "T", "prompts", J.arr(J.obj("visual", "Kai at the river", "characters", J.arr("Kai")),
                J.obj("visual", "a title", "template", "caption-punch"))));
        String rid = r.str("id");
        check(r.get("clips").size() == 2, r.get("clips"));
        J c0 = r.get("clips").get(0), c1 = r.get("clips").get(1);
        check(c0.str("template_effective").equals("story-card") && c0.str("sound_effective").equals("soft-devotional"));
        check(c0.get("template_check").contains("needs a place") && c0.get("template_check").contains("Kai has no picture yet"), c0.get("template_check"));
        check(c1.str("template_effective").equals("caption-punch") && c1.get("template_check").is(J.arr("needs on-screen text")), c1.get("template_check"));
        check(Calls.post("/api/reels/" + rid, J.obj("sound", "slide-in-left")) == 400);   // not a sound block
        J rv = ok("/api/reels/" + rid, J.obj("templates", J.arr("Quick story"), "sound", "epic", "template", "dramatic-moment"));
        check(rv.get("templates").is(J.arr(mineId)) && rv.str("sound").equals("epic") && rv.get("clips").get(0).str("sound_effective").equals("epic")
                && rv.get("clips").get(0).str("template_effective").equals("dramatic-moment"));
        String base = "/api/reels/" + rid + "/clips/" + c0.str("id");
        for (J bad : J.arr(J.obj("template", "nope"), J.obj("overrides", J.obj("camera", "slow-zoom-in")), J.obj("overrides", J.obj("wings", "x")), J.obj("overrides", "x")))
            check(Calls.post(base, bad) == 400, bad);
        J c = ok(base, J.obj("template", "two-characters", "overrides", J.obj("camera", "Zoom on face", "layout", "one-centre")));
        check(c.str("template").equals("two-characters") && c.get("overrides").is(J.obj("camera", "zoom-on-face", "layout", "one-centre")));
        eq(c.get("template_check"), J.arr("needs a place", "Kai has no picture yet"), c.get("template_check"));   // its layout is one-centre now: 1 character is right
        c = ok(base, J.obj("overrides", J.obj()));
        check(!c.has("overrides") && c.get("template_check").contains("needs 2 characters, has 1"), c.get("template_check"));
        J made = fromScript(pid);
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
    private static J fromScript(String pid) {
        J s1 = ok("/api/agent-scripts", J.obj("title", "Tpl script", "project", pid, "template", "Caption punch",
                "prompts", J.arr(J.obj("visual", "x", "template", "Two characters", "overrides", J.obj("camera", "Shake", "wings", "x", "sound", "nope")),
                        J.obj("visual", "y", "template", "made up"))));
        check(s1.str("template").equals("caption-punch") && s1.get("prompts").get(0).str("template").equals("two-characters")
                && s1.get("prompts").get(0).get("overrides").is(J.obj("camera", "shake")), s1);
        check(s1.get("prompts").get(1).is("y"));
        J made = ok("/api/agent-scripts/" + s1.str("name") + "/create", J.obj("project_id", pid));
        check(reel(made.str("id")).get("clips").get(0).get("overrides").is(J.obj("camera", "shake")) && reel(made.str("id")).str("template").equals("caption-punch"));
        return made;
    }
}
