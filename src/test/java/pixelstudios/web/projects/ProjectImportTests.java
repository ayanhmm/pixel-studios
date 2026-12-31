package pixelstudios.web.projects;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: project_import. */
final class ProjectImportTests {
    private ProjectImportTests() {}

    private static Http.Res tryImport(JsonValue doc) { return Http.call("POST", "/api/projects/import", JsonValue.obj("doc", doc)); }

    /** The items of a list by this field, as one object. */
    private static JsonValue by(JsonValue list, String key) {
        JsonValue out = JsonValue.obj();
        for (JsonValue x : list) out.put(x.str(key), x);
        return out;
    }

    /** A whole new project from JSON: checked (every problem with a fix), then made with its images and videos. */
    static void projectImport(TestContext ctx) {
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\" fill=\"#3a3\"/></svg>";
        JsonValue hero = ok("/api/images/code", JsonValue.obj("name", "Pimp Hero", "svg", sq, "tags", "character"));
        JsonValue doc = JsonValue.obj(
                "format", "pixel-studios-project", "version", 1,
                "project", JsonValue.obj("name", "Imported project", "site", "kling", "language", "hinglish", "subtitles", "on", "templates", JsonValue.arr("Story card", "Nope tpl"),
                        "format", "square", "yt_privacy", "secret", "mood", "x"),
                "images", JsonValue.arr(JsonValue.obj("name", "Hero", "kind", "character", "picture", "pimp hero"), JsonValue.obj("name", "Ghost", "picture", "no such pic")),
                "videos", JsonValue.arr(
                        JsonValue.obj("title", "First", "scenes", JsonValue.arr(JsonValue.obj("narration", "Ek", "image_refs", JsonValue.arr("Hero"), "images", JsonValue.obj("characters", JsonValue.arr("Hero"))), "second idea")),
                        JsonValue.obj("title", "Parked", "stage", "script", "script", "Just a script", "scenes", JsonValue.arr(JsonValue.obj("length", -3, "narration", "Do"))),
                        "not a video"));
        eq(tryImport(JsonValue.obj("videos", JsonValue.arr())).status(), 400);   // no project settings
        eq(tryImport(JsonValue.obj("format", "pixel-studios-video", "project", JsonValue.obj())).status(), 400);   // a video, not a project
        int before = state().get("projects").size();
        JsonValue c = ok("/api/projects/import", JsonValue.obj("doc", doc));
        check(c.get("applied").isFalse() && state().get("projects").size() == before, c);
        JsonValue issues = by(c.get("issues"), "id");
        for (String want : List.of("project.templates[1]", "project.format", "project.yt_privacy", "project.mood", "project.images[1].picture", "videos[1].scenes[0].length", "videos[2]"))
            check(issues.has(want), want, issues.keys());
        check(issues.keys().stream().noneMatch(k -> k.startsWith("videos[0].")), issues.keys().stream().filter(k -> k.startsWith("videos[0].")).toList());   // the project's own image resolves
        JsonValue s = c.get("summary");
        check(s.str("project").equals("Imported project") && s.num("videos") == 2 && s.num("scenes") == 3 && s.num("images_added") == 2, s);
        check(tryImport(JsonValue.obj("project", JsonValue.obj("name", "", "site", "kling"))).json().truthy("blocked"));
        // a site by name, or a near one to choose
        JsonValue near = ok("/api/projects/import", JsonValue.obj("doc", JsonValue.obj("project", JsonValue.obj("name", "X", "site", "Klingg"))));
        eq(by(near.get("issues"), "id").get("project.site").str("chosen"), "kling");
        JsonValue a = ok("/api/projects/import", JsonValue.obj("doc", doc, "apply", true));
        made(a.get("project").str("id"), hero.str("id"));
        testsupport.helpers.Api.delete("/api/images/" + hero.str("id"));
    }

    /** What the import made, then taken away again. */
    private static void made(String pid, String heroId) {
        JsonValue p = state().get("projects").byId(pid);
        check(p.str("name").equals("Imported project") && p.str("site").equals("kling") && p.str("language").equals("hinglish")
                && p.get("subtitles").isTrue() && p.str("format").equals("vertical"), p);
        check((p.get("templates").is(List.of("story-card")) && !p.has("yt_privacy")) || !p.opt("yt_privacy").is("secret"));
        JsonValue pimgs = by(p.get("images"), "name");
        check(pimgs.get("Hero").str("library").equals(heroId) && !pimgs.get("Ghost").get("image").truthy(), pimgs);
        List<JsonValue> reels = state().get("reels").filter(r -> r.str("project").equals(pid));
        eq(reels.stream().map(r -> r.str("title")).sorted().toList(), List.of("First", "Parked"), reels.stream().map(r -> r.str("title")).toList());
        JsonValue first = reel(reels.stream().filter(r -> r.str("title").equals("First")).findFirst().orElseThrow().str("id"));
        JsonValue clips = first.get("clips");
        check(clips.strs("prompt").equals(List.of("", "second idea")) && clips.get(0).str("narration").equals("Ek"), clips);
        check(!clips.get(0).has("image_refs") && clips.get(0).get("images").get("characters").is(JsonValue.arr(pimgs.get("Hero").get("id"))), clips.get(0));   // a name that's a card names the card (it has the Hero picture)
        JsonValue parked = reel(reels.stream().filter(r -> r.str("title").equals("Parked")).findFirst().orElseThrow().str("id"));
        check(parked.str("stage").equals("script") && parked.str("script").equals("Scene 1\nVO: Do\n\n# Notes\nJust a script") && !parked.get("clips").get(0).has("length"), parked);
        for (JsonValue r : reels) testsupport.helpers.Api.delete("/api/reels/" + r.str("id"));
        testsupport.helpers.Api.delete("/api/projects/" + pid);
    }
}
