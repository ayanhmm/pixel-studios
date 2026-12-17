package pixelstudios.web.imports;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: import. */
final class ImportTests {
    private ImportTests() {}

    /** The items of a list by this field, as one object. */
    static JsonValue by(JsonValue list, String key) {
        JsonValue out = JsonValue.obj();
        for (JsonValue x : list) out.put(x.str(key), x);
        return out;
    }

    static Set<String> ids(JsonValue list) { return list.strs("id").stream().collect(Collectors.toSet()); }

    private static JsonValue export(String rid) { return testsupport.helpers.Api.get("/api/reels/" + rid + "/export"); }

    /**
     * A whole video as JSON: export it, check a document (every problem listed, with fixes to choose), import it, and
     * the progress of a build.
     */
    static void importGroup(TestContext ctx) {
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#c33\"/></svg>";
        JsonValue mira = ok("/api/images/code", JsonValue.obj("name", "Imp Mira", "svg", sq, "tags", "character"));
        JsonValue ball = ok("/api/images/code", JsonValue.obj("name", "Imp Ball", "svg", sq, "tags", "thing"));
        JsonValue r = newReel("cinematic-nature", "Import me", List.of("first idea", "second idea", "third idea"));
        String rid = r.str("id");
        JsonValue d = export(rid);
        check(d.str("format").equals("pixel-studios-video") && d.num("version") == 1 && d.get("scenes").size() == 3
                && d.get("scenes").get(0).str("prompt").equals("first idea"), d);
        List<Object> things = new ArrayList<>(List.of("Imp Ball", "imp-ball", "Missing pic"));
        for (int i = 0; i < 29; i++) things.add("Imp Ball");
        JsonValue doc = JsonValue.obj(
                "format", "pixel-studios-video", "version", 1, "title", "Imported", "script", "Hello there.",
                "setup", JsonValue.obj("language", "hinglish", "subtitles", "on", "template", "Story crd", "colour", "red"),
                "templates", JsonValue.arr("Talking character", "No such template"),
                "images", JsonValue.arr(JsonValue.obj("name", "Mira", "kind", "character", "notes", "red scarf", "picture", "imp mira"),
                        JsonValue.obj("name", "Ghost", "kind", "ghost", "picture", "Nothing like it")),
                "background_music", JsonValue.obj("track", "No such song", "volume", 10),
                "scenes", JsonValue.arr(
                        JsonValue.obj("id", r.get("clips").get(1).get("id"), "prompt", "second, changed", "narration", "Namaste", "image_refs", JsonValue.arr("Mira", "Stranger"), "length", 9999),
                        JsonValue.obj("narration", "A ball", "images", JsonValue.obj("things", things), "sparkle", true),
                        "a new scene, just its idea",
                        7),
                "wat", 1);
        String path = "/api/reels/" + rid + "/import";
        Http.Res bad = Http.call("POST", path, JsonValue.obj("doc", "{not json"));
        check(bad.status() == 400 && bad.error().contains("JSON"), bad);
        eq(Http.call("POST", path, JsonValue.obj("doc", JsonValue.arr(1, 2))).status(), 400);
        JsonValue c = ok(path, JsonValue.obj("doc", doc));
        check(c.get("applied").isFalse() && reel(rid).str("title").equals("Import me"));   // a check changes nothing
        JsonValue issues = by(c.get("issues"), "id");
        for (String want : List.of("unknown:wat", "setup.colour", "setup.template", "templates[1]", "images[1].kind", "images[1].picture", "background_music",
                "scenes[0].length", "scenes[0].image_refs[1]", "scenes[1].sparkle", "scenes[1].images.things[2]", "scenes[1].images.things.max", "scenes[3]"))
            check(issues.has(want), want, issues.keys().stream().sorted().toList());
        eq(issues.get("setup.template").str("chosen"), "use:story-card", issues.get("setup.template"));
        check(issues.get("images[1].picture").str("chosen").equals("none") && issues.get("scenes[0].image_refs[1]").str("chosen").equals("add"));
        JsonValue s = c.get("summary");
        check(s.num("scenes_updated") == 3 && s.num("scenes_new") == 0 && s.get("settings").contains("language") && s.get("settings").contains("subtitles"), s);
        // import, choosing to leave the stranger out
        JsonValue a = ok(path, JsonValue.obj("doc", doc, "apply", true, "choices", JsonValue.obj("scenes[0].image_refs[1]", "skip")));
        List<JsonValue> notApplied = a.get("issues").filter(x -> x.str("id").startsWith("apply:"));
        check(a.get("applied").truthy() && notApplied.isEmpty(), notApplied);
        imported(rid, mira.str("id"), ball.str("id"));
        // add after, and remove the scenes a document doesn't have
        ok(path, JsonValue.obj("doc", JsonValue.obj("scenes", JsonValue.arr("extra one")), "apply", true, "mode", "append"));
        List<String> prompts = reel(rid).get("clips").strs("prompt");
        check(prompts.get(prompts.size() - 1).equals("extra one") && reel(rid).get("clips").size() == 4, prompts);
        String keep = reel(rid).get("clips").get(0).str("id");
        ok(path, JsonValue.obj("doc", JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("id", keep))), "apply", true, "remove_extra", true));
        eq(reel(rid).get("clips").strs("id"), List.of(keep));
        // an export imported again gives the same video back
        JsonValue d2 = export(rid);
        JsonValue again = ok(path, JsonValue.obj("doc", d2.toString()));
        check(again.get("issues").filter(x -> !x.str("id").equals("unknown:project")).isEmpty(), again.get("issues"));
        // progress: nothing yet, then a build that can't start says why
        eq(testsupport.helpers.Api.get("/api/reels/" + rid + "/progress").str("state"), "idle");
        eq(Http.call("POST", "/api/reels/" + rid + "/build").status(), 400);
        JsonValue p = testsupport.helpers.Api.get("/api/reels/" + rid + "/progress");
        check(p.str("state").equals("failed") && p.str("error").contains("No ready clips") && p.get("steps").get(0).str("state").equals("left out"), p);
        testsupport.helpers.Api.delete("/api/reels/" + rid);
        for (JsonValue im : List.of(mira, ball)) testsupport.helpers.Api.delete("/api/images/" + im.str("id"));
    }

    private static void imported(String rid, String mira, String ball) {
        JsonValue full = reel(rid);
        check(full.str("title").equals("Imported") && full.str("language").equals("hinglish") && full.get("subtitles").isTrue() && full.str("template").equals("story-card"), full);
        check(full.get("templates").is(List.of("talking-character")) && !full.has("background_music"), full);
        JsonValue names = by(full.get("images"), "name");
        check(names.get("Mira").str("library").equals(mira) && names.get("Mira").str("notes").equals("red scarf") && names.get("Ghost").str("kind").equals("thing")
                && !names.get("Ghost").get("image").truthy(), names);
        check(names.has("Imp Ball") && names.get("Imp Ball").str("library").equals(ball));   // a picture a scene uses joins the video's images
        JsonValue cl = full.get("clips");
        JsonValue c0 = cl.get(0);
        check(c0.str("prompt").equals("second, changed") && c0.str("narration").equals("Namaste") && c0.get("images").get("characters").is(JsonValue.arr(names.get("Mira").get("id")))
                && !c0.has("image_refs") && !c0.has("length"), c0);
        JsonValue thirty = JsonValue.arr();
        for (int i = 0; i < 30; i++) thirty.add(ball);
        eq(cl.get(1).get("images").get("things"), thirty, cl.get(1).get("images"));
        check(cl.get(2).str("prompt").equals("a new scene, just its idea") && cl.size() == 3, cl.strs("prompt"));
    }
}
