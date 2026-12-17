package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: clip_names_and_duplicate, card_lengths, fit_fields. */
final class ClipsTests {
    private ClipsTests() {}

    /**
     * (2026-12-08, owner) Clips keep their names when moved; Duplicate copies the whole scene (its template's own
     * settings, cast sizes, layers, SFX, elements); the video's JSON export and import keep them; the one-time naming.
     */
    static void clipNamesAndDuplicate(TestContext ctx) {
        String square = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#c63\"/></svg>";
        JsonValue im = ok("/api/images/code", JsonValue.obj("name", "Dup Pic", "svg", square, "tags", "character"));
        JsonValue r = Api.newReel("cinematic-nature", "TEST clips dec8 (delete me)", List.of("one", "two", "three"));
        String rid = r.str("id");
        List<String> ids = r.get("clips").strs("id");
        eq(r.get("clips").strs("name"), List.of("Clip 1", "Clip 2", "Clip 3"), r.get("clips"));
        // moving clips never renames them
        ok("/api/reels/" + rid + "/order", JsonValue.obj("clip_ids", JsonValue.arr(ids.get(2), ids.get(0), ids.get(1))));
        eq(reel(rid).get("clips").strs("name"), List.of("Clip 3", "Clip 1", "Clip 2"));
        JsonValue n4 = ok("/api/reels/" + rid + "/clips", JsonValue.obj("prompt", "four"));
        eq(n4.get("name"), "Clip 4", n4);
        ok("/api/reels/" + rid + "/clips/" + ids.get(0), JsonValue.obj("name", "The hook"));
        ok("/api/reels/" + rid + "/clips/" + ids.get(1), JsonValue.obj("name", ""));   // cleared: a Clip <n> name again, never another clip's
        List<String> names = reel(rid).get("clips").strs("name");
        check(names.contains("The hook") && new HashSet<>(names).size() == 4 && names.stream().allMatch(n -> n != null && !n.isEmpty()), names);
        // duplicate: everything that says what it shows
        String base = "/api/reels/" + rid + "/clips/" + ids.get(0);
        Api.ownFor(base, List.of(im.str("id")), List.of());
        JsonValue card = reel(rid).get("images").find(x -> x.get("name").is("own " + im.str("id")));
        JsonValue cast = JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("size", 72, "x", 30, "lift", 4, "faces", "left")), "things", JsonValue.obj("count", 1));
        ok(base, JsonValue.obj("images", JsonValue.obj("characters", JsonValue.arr(card.str("id")), "layers", JsonValue.obj("characters.0", JsonValue.obj("x", 40, "size", 70)), "morphs", JsonValue.obj("characters.0", JsonValue.obj("blur", 2))),
                "cast", cast, "sfx", JsonValue.arr(), "narration", "Hello there", "on_screen_text", "Big", "description", "note", "voice_pick", "same"));
        JsonValue src = reel(rid).get("clips").byId(ids.get(0));
        JsonValue d = ok(base + "/duplicate");
        JsonValue clips = reel(rid).get("clips");
        int at = clips.strs("id").indexOf(ids.get(0));
        check(clips.get(at + 1).get("id").is(d.get("id")) && d.get("name").is("The hook (copy)"), d.get("name"), clips.strs("id"));
        for (String k : List.of("images", "cast", "sfx", "narration", "on_screen_text", "description", "voice_pick", "template", "prompt"))
            eq(d.opt(k), src.opt(k), k);
        check(d.get("cast").get("characters").get(0).get("size").is(72) && d.get("images").get("layers").get("characters.0").get("size").is(70), d);
        check(!d.truthy("original") && d.get("status").is("new") && !d.truthy("rendered") && !d.truthy("voice"), d);
        check(List.of(404, 405).contains(Http.call("GET", base + "/duplicate").status()));
        // the video's JSON export, imported into a new video, keeps the template-level settings
        JsonValue doc = Api.get("/api/reels/" + rid + "/export");
        JsonValue sc = doc.get("scenes").find(s -> s.opt("name").is("The hook"));
        check(sc.get("cast").is(src.get("cast")) && sc.get("images").get("layers").is(src.get("images").get("layers"))
                && sc.get("images").get("morphs").is(src.get("images").get("morphs")), sc);
        JsonValue r2 = Api.newReel("cinematic-nature", "TEST clips dec8 import (delete me)", List.of("x"));
        JsonValue res = ok("/api/reels/" + r2.str("id") + "/import", JsonValue.obj("doc", doc, "apply", true));
        JsonValue got = reel(r2.str("id")).get("clips");
        JsonValue hook = got.findOrNull(c -> c.opt("name").is("The hook"));
        check(hook.truthy() && hook.get("cast").is(src.get("cast")) && hook.get("images").get("layers").is(src.get("images").get("layers")), res.opt("issues"), hook);
        for (String x : List.of(rid, r2.str("id"))) Api.delete("/api/reels/" + x);
        Api.delete("/api/images/" + im.str("id"));
        // the one-time naming at start: clips saved without a name keep the label they showed (a second studio on its own data)
        Path marker = ctx.data.resolve("work/migrations/clip-names-2026-12-08.done");
        check(Files.isRegularFile(marker), "the start writes its marker");
    }

    /** 2026-12-01: User's instructions and Creation style cards have no length limit (an empty one is still refused). */
    static void cardLengths(TestContext ctx) {
        String text = "Step. ".repeat(5000);   // 30,000 characters
        JsonValue st = ok("/api/styles", JsonValue.obj("header", "TEST long", "title", "TEST long style", "text", text));
        eq(st.str("text").length(), text.strip().length(), st.str("text").length());
        JsonValue ui = ok("/api/instructions", JsonValue.obj("title", "TEST long instruction", "text", text));
        eq(ui.str("text").length(), text.strip().length());
        eq(VideoHelp.post("/api/styles", JsonValue.obj("header", "TEST long", "title", "TEST empty", "text", "  ")), 400);
        eq(VideoHelp.post("/api/instructions", JsonValue.obj("title", "TEST empty", "text", "")), 400);
        Api.delete("/api/styles/" + st.str("id"));
        Api.delete("/api/instructions/" + ui.str("id"));
    }

    /** 2026-12-01: a picture's fit keeps an animation's blank, best and steady part (seg); bad ones are left out. */
    static void fitFields(TestContext ctx) {
        String square = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#c93\"/></svg>";
        JsonValue im = ok("/api/images/code", JsonValue.obj("name", "Fit fields", "svg", square, "tags", "thing"));
        String path = "/api/images/" + im.str("id");
        JsonValue f = ok(path, JsonValue.obj("fit", JsonValue.obj("x", 0.1, "y", 0.1, "w", 0.8, "h", 0.8, "ar", 1, "v", 4, "blank", 0.06, "best", 0.8125, "seg", JsonValue.arr(0.1875, 0.875)))).get("fit");
        check(f.get("blank").is(0.06) && f.get("best").is(0.8125) && f.get("seg").is(List.of(0.1875, 0.875)) && f.get("v").is(4), f);
        f = ok(path, JsonValue.obj("fit", JsonValue.obj("x", 0.1, "y", 0.1, "w", 0.8, "h", 0.8, "ar", 1, "v", 4, "blank", 3, "best", "x", "seg", JsonValue.arr(0.9, 0.2)))).get("fit");
        check(!f.has("blank") && !f.has("best") && !f.has("seg"), f);
        Api.delete(path);
    }
}
