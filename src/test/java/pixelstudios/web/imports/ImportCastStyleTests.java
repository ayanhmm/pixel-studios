package pixelstudios.web.imports;

import static testsupport.helpers.Steps.times;
import static testsupport.helpers.Steps.projectNow;
import static testsupport.helpers.Steps.ids;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.List;
import testsupport.helpers.Steps;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** Importing a larger cast, layers and a creation style. Test group: import_cast_and_style. */
final class ImportCastStyleTests {
    private ImportCastStyleTests() {}

    private static JsonValue picks(String c0, String first, String c1, String second) {
        return JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("id", c0, "voice_pick", first), JsonValue.obj("id", c1, "voice_pick", second)));
    }
    /**
     * 2026-11-30 (round 9): importing a scene with more than 3 characters and its layers; a project's creation style in
     * the project format (a style of yours by title, or a new one made from {title, text}).
     */
    static void importCastAndStyle(TestContext ctx) {
        JsonValue man = ok("/api/images/code", JsonValue.obj("name", "TEST imp man", "tags", "character",
                "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 20\"><rect width=\"10\" height=\"20\" fill=\"#a3242a\"/></svg>"));
        JsonValue p = Steps.project("TEST imp crowd");
        JsonValue r = Api.newReel(p.str("id"), "TEST imp crowd", List.of("a"));
        String imp = "/api/reels/" + r.str("id") + "/import";
        JsonValue doc = JsonValue.obj("scenes", JsonValue.arr(
                JsonValue.obj("narration", "Chalo", "images", JsonValue.obj("characters", times(man.str("name"), 6), "layers", JsonValue.obj("characters.5", JsonValue.obj("x", 20, "rotate", -8)))),
                JsonValue.obj("narration", "Bad", "images", JsonValue.obj("characters", JsonValue.arr(man.str("name")), "layers", JsonValue.obj("characters.0", JsonValue.obj("rotate", 999))))));
        JsonValue c = ok(imp, JsonValue.obj("doc", doc));
        List<String> by = ids(c.get("issues"));
        check(by.stream().noneMatch(k -> k.endsWith("images.characters.max")), by.stream().sorted().toList());   // 6 is fine now (up to 20)
        check(by.stream().anyMatch(k -> k.endsWith("images.layers")), by.stream().sorted().toList());   // the bad layers are noted
        ok(imp, JsonValue.obj("doc", doc, "apply", true));
        JsonValue cl = reel(r.str("id")).get("clips");
        check(cl.get(0).get("images").get("characters").size() == 6
                && cl.get(0).get("images").get("layers").is(JsonValue.obj("characters.5", JsonValue.obj("x", 20, "rotate", -8))), cl.get(0).opt("images"));
        check(!cl.get(1).opt("images").has("layers"), cl.get(1));
        // a scene's voice pick by the voice's name; a project's voices in the project format
        ok("/api/projects", JsonValue.obj("id", p.str("id"), "voices", JsonValue.arr(JsonValue.obj("name", "Narrator", "default", true), JsonValue.obj("name", "Dadaji", "speed", 0.9))));
        JsonValue dad = projectNow(p.str("id")).get("voices").find(v -> v.str("name").equals("Dadaji"));
        String c0 = cl.get(0).str("id"), c1 = cl.get(1).str("id");
        c = ok(imp, JsonValue.obj("doc", picks(c0, "dadaji", c1, "Nobody")));
        check(c.get("issues").any(x -> x.str("id").endsWith("voice_pick")), c.get("issues"));
        ok(imp, JsonValue.obj("doc", picks(c0, "dadaji", c1, "same"), "apply", true));
        cl = reel(r.str("id")).get("clips");
        check(cl.get(0).str("voice_pick").equals(dad.str("id")) && cl.get(1).str("voice_pick").equals("same"),
                cl.get(0).opt("voice_pick"), cl.get(1).opt("voice_pick"));
        Steps.drop(r, p);
        JsonValue pv = ok("/api/projects/import", JsonValue.obj("doc", JsonValue.obj("project", JsonValue.obj("name", "TEST imp voices", "site", "kling", "voices", JsonValue.arr(JsonValue.obj("name", "Narrator", "default", true))),
                "videos", JsonValue.arr(JsonValue.obj("title", "V", "scenes", JsonValue.arr(JsonValue.obj("narration", "Hi", "voice_pick", "Narrator"))))), "apply", true));
        JsonValue pr = projectNow(pv.get("project").str("id"));
        String video = pv.get("summary").get("video_ids").get(0).str();
        JsonValue v0 = reel(video).get("clips").get(0);
        check(pr.get("voices").get(0).str("name").equals("Narrator") && v0.str("voice_pick").equals(pr.get("voices").get(0).str("id")),
                pr.opt("voices"), v0.opt("voice_pick"));
        Api.delete("/api/reels/" + video);
        Steps.deleteProject(pr);
        // a project's creation style in the project format
        JsonValue mine = ok("/api/styles", JsonValue.obj("header", "Visual style", "title", "TEST imp flat", "text", "Flat colours."));
        JsonValue pdoc = JsonValue.obj("format", "pixel-studios-project", "project", JsonValue.obj("name", "TEST imp styled", "site", "kling", "styles", JsonValue.obj(
                "Visual style", "test imp flat", "Narration & tone", JsonValue.obj("title", "TEST imp warm", "text", "Warm and slow."), "Colour & light", "TEST nope")));
        c = ok("/api/projects/import", JsonValue.obj("doc", pdoc));
        by = ids(c.get("issues"));
        check(by.contains("project.styles.Colour & light") && by.contains("project.styles.Narration & tone.new") && c.get("summary").num("styles") == 2,
                by.stream().sorted().toList(), c.get("summary"));
        JsonValue a = ok("/api/projects/import", JsonValue.obj("doc", pdoc, "apply", true));
        pr = projectNow(a.get("project").str("id"));
        JsonValue warm = state().get("styles").find(x -> x.str("title").equals("TEST imp warm"));
        check(pr.get("styles").is(JsonValue.obj("Visual style", mine.str("id"), "Narration & tone", warm.str("id"))) && warm.str("by").equals("import"), pr.opt("styles"), warm);
        check(Api.get("/api/instructions?project=" + pr.str("id")).str("enabled_text").contains("TEST imp warm"));
        Steps.deleteProject(pr);
        for (JsonValue x : List.of(mine, warm)) Api.delete("/api/styles/" + x.str("id"));
        Api.delete("/api/images/" + man.str("id"));
    }
}
