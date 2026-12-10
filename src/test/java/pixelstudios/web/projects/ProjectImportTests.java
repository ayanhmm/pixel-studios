package pixelstudios.web.projects;

import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: project_import. */
final class ProjectImportTests {
    private ProjectImportTests() {}

    private static Http.Res tryImport(J doc) { return Http.call("POST", "/api/projects/import", J.obj("doc", doc)); }

    /** The items of a list by this field, as one object. */
    private static J by(J list, String key) {
        J out = J.obj();
        for (J x : list) out.put(x.str(key), x);
        return out;
    }

    /** A whole new project from JSON: checked (every problem with a fix), then made with its images and videos. */
    static void projectImport(Ctx ctx) {
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\" fill=\"#3a3\"/></svg>";
        J hero = ok("/api/images/code", J.obj("name", "Pimp Hero", "svg", sq, "tags", "character"));
        J doc = J.obj(
                "format", "pixel-studios-project", "version", 1,
                "project", J.obj("name", "Imported project", "site", "kling", "language", "hinglish", "subtitles", "on", "templates", J.arr("Story card", "Nope tpl"),
                        "format", "square", "yt_privacy", "secret", "mood", "x"),
                "images", J.arr(J.obj("name", "Hero", "kind", "character", "picture", "pimp hero"), J.obj("name", "Ghost", "picture", "no such pic")),
                "videos", J.arr(
                        J.obj("title", "First", "scenes", J.arr(J.obj("narration", "Ek", "image_refs", J.arr("Hero"), "images", J.obj("characters", J.arr("Hero"))), "second idea")),
                        J.obj("title", "Parked", "stage", "script", "script", "Just a script", "scenes", J.arr(J.obj("length", -3, "narration", "Do"))),
                        "not a video"));
        eq(tryImport(J.obj("videos", J.arr())).status(), 400);   // no project settings
        eq(tryImport(J.obj("format", "pixel-studios-video", "project", J.obj())).status(), 400);   // a video, not a project
        int before = state().get("projects").size();
        J c = ok("/api/projects/import", J.obj("doc", doc));
        check(c.get("applied").isFalse() && state().get("projects").size() == before, c);
        J issues = by(c.get("issues"), "id");
        for (String want : List.of("project.templates[1]", "project.format", "project.yt_privacy", "project.mood", "project.images[1].picture", "videos[1].scenes[0].length", "videos[2]"))
            check(issues.has(want), want, issues.keys());
        check(issues.keys().stream().noneMatch(k -> k.startsWith("videos[0].")), issues.keys().stream().filter(k -> k.startsWith("videos[0].")).toList());   // the project's own image resolves
        J s = c.get("summary");
        check(s.str("project").equals("Imported project") && s.num("videos") == 2 && s.num("scenes") == 3 && s.num("images_added") == 2, s);
        check(tryImport(J.obj("project", J.obj("name", "", "site", "kling"))).json().truthy("blocked"));
        // a site by name, or a near one to choose
        J near = ok("/api/projects/import", J.obj("doc", J.obj("project", J.obj("name", "X", "site", "Klingg"))));
        eq(by(near.get("issues"), "id").get("project.site").str("chosen"), "kling");
        J a = ok("/api/projects/import", J.obj("doc", doc, "apply", true));
        made(a.get("project").str("id"), hero.str("id"));
        testsupport.helpers.Api.delete("/api/images/" + hero.str("id"));
    }

    /** What the import made, then taken away again. */
    private static void made(String pid, String heroId) {
        J p = state().get("projects").byId(pid);
        check(p.str("name").equals("Imported project") && p.str("site").equals("kling") && p.str("language").equals("hinglish")
                && p.get("subtitles").isTrue() && p.str("format").equals("vertical"), p);
        check((p.get("templates").is(List.of("story-card")) && !p.has("yt_privacy")) || !p.opt("yt_privacy").is("secret"));
        J pimgs = by(p.get("images"), "name");
        check(pimgs.get("Hero").str("library").equals(heroId) && !pimgs.get("Ghost").get("image").truthy(), pimgs);
        List<J> reels = state().get("reels").filter(r -> r.str("project").equals(pid));
        eq(reels.stream().map(r -> r.str("title")).sorted().toList(), List.of("First", "Parked"), reels.stream().map(r -> r.str("title")).toList());
        J first = reel(reels.stream().filter(r -> r.str("title").equals("First")).findFirst().orElseThrow().str("id"));
        J clips = first.get("clips");
        check(clips.strs("prompt").equals(List.of("", "second idea")) && clips.get(0).str("narration").equals("Ek"), clips);
        check(!clips.get(0).has("image_refs") && clips.get(0).get("images").get("characters").is(J.arr(pimgs.get("Hero").get("id"))), clips.get(0));   // a name that's a card names the card (it has the Hero picture)
        J parked = reel(reels.stream().filter(r -> r.str("title").equals("Parked")).findFirst().orElseThrow().str("id"));
        check(parked.str("stage").equals("script") && parked.str("script").equals("Just a script") && !parked.get("clips").get(0).has("length"), parked);
        for (J r : reels) testsupport.helpers.Api.delete("/api/reels/" + r.str("id"));
        testsupport.helpers.Api.delete("/api/projects/" + pid);
    }
}
