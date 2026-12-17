package pixelstudios.web.imports;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static pixelstudios.web.imports.ImportTests.by;
import static pixelstudios.web.imports.ImportTests.ids;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: import_gen, video_import, import_fixes. */
final class ImportMoreTests {
    private ImportMoreTests() {}

    private static JsonValue gen(String prompt, String via) { return JsonValue.obj("prompt", prompt, "via", via); }

    /**
     * A video document whose cards are got at Compile (gen on images and videos cards), its scenes naming those cards
     * by name or by the document's own ids before they have files; kept on export and on a second import.
     */
    static void importGen(TestContext ctx) {
        JsonValue banana = JsonValue.obj("prompt", "ripe banana", "via", "wikimedia-commons", "tries", 2, "on_fail", "last", "options", JsonValue.obj("type", "svg"));
        JsonValue doc = JsonValue.obj("title", "Banana market", "images", JsonValue.arr(
                        JsonValue.obj("id", "s-banmkt", "name", "Banana market", "kind", "place", "notes", "a busy fruit market", "gen", gen("fruit market", "wikimedia-commons")),
                        JsonValue.obj("name", "Banana", "kind", "thing", "gen", banana),
                        JsonValue.obj("name", "Bad gen", "kind", "thing", "gen", gen("x", "kling"))),
                "videos", JsonValue.arr(JsonValue.obj("id", "v-sky", "name", "Sky", "gen", gen("clouds", "wikimedia-commons-videos"))),
                "scenes", JsonValue.arr(JsonValue.obj("prompt", "the market", "images", JsonValue.obj("place", "s-banmkt", "things", JsonValue.arr("Banana")), "bg", JsonValue.obj("video", "v-sky")),
                        JsonValue.obj("prompt", "close up", "images", JsonValue.obj("things", JsonValue.arr("banana")), "bg", JsonValue.obj("video", "Sky"))));
        JsonValue c = ok("/api/reels/import", JsonValue.obj("project_id", "cinematic-nature", "doc", doc));
        JsonValue issues = by(c.get("issues"), "id");
        eq(issues.keys().stream().toList(), List.of("images[2].gen"), issues);   // only the bad gen: the scenes find the document's cards while checking
        JsonValue a = ok("/api/reels/import", JsonValue.obj("project_id", "cinematic-nature", "doc", doc, "apply", true));
        JsonValue r = reel(a.get("reel").str("id"));
        String rid = r.str("id");
        JsonValue cards = by(r.get("images"), "name");
        check(cards.get("Banana").get("gen").get("options").is(JsonValue.obj("type", "svg")) && cards.get("Banana market").get("gen").str("prompt").equals("fruit market")
                && !cards.get("Bad gen").has("gen"), cards);
        JsonValue sky = r.get("videos").find(v -> v.str("name").equals("Sky"));
        String skyId = sky.str("id"), bananaId = cards.get("Banana").str("id"), marketId = cards.get("Banana market").str("id");
        check(sky.get("gen").str("via").equals("wikimedia-commons-videos") && sky.get("gen_due").isTrue(), sky);
        eq(r.get("clips").size(), 2);
        JsonValue c0 = r.get("clips").get(0), c1 = r.get("clips").get(1);
        check(c0.get("images").is(JsonValue.obj("place", marketId, "things", JsonValue.arr(bananaId))) && c0.get("bg").is(JsonValue.obj("video", skyId)), c0);
        check(c1.get("images").get("things").is(List.of(bananaId)) && c1.get("bg").is(JsonValue.obj("video", skyId)), c1);
        check(ids(r.get("gen_due")).equals(Set.of(marketId, bananaId, skyId)), r.get("gen_due"));   // Compile makes them first
        // exported: cards with their gen (not what they made), scenes naming cards by name; imported again: the same cards
        Http.Res res = Http.call("GET", "/api/reels/" + rid + "/export");
        eq(res.status(), 200, res);
        JsonValue ex = res.json();
        JsonValue ei = by(ex.get("images"), "name");
        check(ei.get("Banana").get("gen").str("prompt").equals("ripe banana") && !ei.get("Banana").get("gen").has("result"), ei);
        JsonValue first = ex.get("scenes").get(0);
        check(ex.get("videos").get(0).get("gen").str("prompt").equals("clouds") && first.get("images").get("things").is(List.of("Banana"))
                && first.get("bg").str("video").equals("Sky"), first);
        ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", ex, "apply", true));
        JsonValue r2 = reel(rid);
        check(r2.get("videos").strs("id").equals(List.of(skyId)) && r2.get("clips").get(0).get("bg").is(JsonValue.obj("video", skyId)), r2.get("videos"));
        check(r2.get("clips").get(0).get("images").get("things").is(List.of(bananaId)), r2.get("clips").get(0));
        testsupport.helpers.Api.delete("/api/reels/" + rid);
        projectGen();
    }

    /** a project document's common cards keep their gen too, and its videos' scenes name them */
    private static void projectGen() {
        JsonValue pdoc = JsonValue.obj("format", "pixel-studios-project", "version", 1, "project", JsonValue.obj("name", "Gen import project", "site", "kling"),
                "images", JsonValue.arr(JsonValue.obj("name", "Lab", "kind", "place", "gen", gen("laboratory", "wikimedia-commons")), JsonValue.obj("name", "Bad", "kind", "thing", "gen", gen("x", "kling"))),
                "videos", JsonValue.arr(JsonValue.obj("title", "One", "scenes", JsonValue.arr(JsonValue.obj("prompt", "in the lab", "images", JsonValue.obj("place", "Lab"))))));
        JsonValue pc = ok("/api/projects/import", JsonValue.obj("doc", pdoc));
        check(ids(pc.get("issues")).contains("project.images[1].gen"), pc.get("issues"));
        JsonValue pa = ok("/api/projects/import", JsonValue.obj("doc", pdoc, "apply", true));
        JsonValue pj = state().get("projects").byId(pa.get("project").str("id"));
        JsonValue lab = pj.get("images").find(x -> x.str("name").equals("Lab"));
        check(lab.get("gen").str("prompt").equals("laboratory") && !pj.get("images").find(x -> x.str("name").equals("Bad")).has("gen"), pj.get("images"));
        JsonValue one = reel(state().get("reels").find(x -> x.str("project").equals(pj.str("id"))).str("id"));
        check(one.get("clips").get(0).get("images").str("place").equals(lab.str("id")) && one.get("gen_due").strs("id").equals(List.of(lab.str("id"))),
                one.get("clips").get(0), one.get("gen_due"));
    }

    /** New video → Import from JSON: a whole video in a project from one document, checked against the project first. */
    static void videoImport(TestContext ctx) {
        JsonValue doc = JsonValue.obj("title", "Imported video", "setup", JsonValue.obj("language", "hi", "template", "Story crd"), "images", JsonValue.arr(JsonValue.obj("name", "Moon", "kind", "place")),
                "scenes", JsonValue.arr(JsonValue.obj("narration", "Ek", "image_refs", JsonValue.arr("Moon")), "second idea", JsonValue.obj("length", 9999)), "stage", "script");
        eq(Http.call("POST", "/api/reels/import", JsonValue.obj("project_id", "nope", "doc", doc)).status(), 400);
        eq(Http.call("POST", "/api/reels/import", JsonValue.obj("project_id", "cinematic-nature", "doc", JsonValue.obj("format", "pixel-studios-project", "project", JsonValue.obj()))).status(), 400);
        int before = state().get("reels").size();
        JsonValue c = ok("/api/reels/import", JsonValue.obj("project_id", "cinematic-nature", "doc", doc));
        check(c.get("applied").isFalse() && state().get("reels").size() == before, c);
        JsonValue s = c.get("summary");
        check(s.str("video").equals("Imported video") && s.num("scenes_new") == 3 && s.num("images_added") == 1, s);
        JsonValue issues = by(c.get("issues"), "id");
        check(issues.get("setup.template").str("chosen").equals("use:story-card") && issues.has("scenes[2].length") && !issues.has("unknown:stage"),
                issues.keys().stream().sorted().toList());
        JsonValue a = ok("/api/reels/import", JsonValue.obj("project_id", "cinematic-nature", "doc", doc, "apply", true));
        JsonValue r = reel(a.get("reel").str("id"));
        check(r.str("title").equals("Imported video") && r.str("project").equals("cinematic-nature") && r.str("stage").equals("script")
                && r.str("language").equals("hi") && r.str("template").equals("story-card"), r);
        JsonValue clips = r.get("clips");
        check(clips.strs("prompt").equals(List.of("", "second idea", "")) && clips.get(0).get("images").toString().contains(r.get("images").get(0).str("id"))
                && !clips.get(0).has("image_refs"), clips);
        eq(a.get("issues"), JsonValue.arr());
        testsupport.helpers.Api.delete("/api/reels/" + r.str("id"));
    }

    /** 2026-12-01: a video card with no name and no video is left out with a note (was a 500). */
    static void importFixes(TestContext ctx) {
        JsonValue doc = JsonValue.obj("title", "Fix card", "videos", JsonValue.arr(JsonValue.obj("notes", "nameless"), JsonValue.obj("name", "Kept card")), "scenes", JsonValue.arr(JsonValue.obj("narration", "Hi")));
        JsonValue c = ok("/api/reels/import", JsonValue.obj("project_id", "cinematic-nature", "doc", doc));
        boolean said = false;
        for (String k : List.of("notes", "issues"))
            if (c.has(k))
                said |= c.get(k).any(x -> x.toString().contains("needs a name"));
        check(said, c);
        JsonValue a = ok("/api/reels/import", JsonValue.obj("project_id", "cinematic-nature", "doc", doc, "apply", true));
        JsonValue r = a.truthy("reel") ? a.get("reel") : a;
        JsonValue full = testsupport.helpers.Api.get("/api/reels/" + r.str("id"));
        List<String> names = full.has("videos") ? full.get("videos").strs("name") : List.of();
        check(names.stream().collect(Collectors.toList()).equals(List.of("Kept card")), names);
        testsupport.helpers.Api.delete("/api/reels/" + r.str("id"));
    }
}
