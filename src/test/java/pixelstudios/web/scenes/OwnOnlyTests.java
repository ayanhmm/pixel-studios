package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: own_only, off_screen, cast_hide. */
final class OwnOnlyTests {
    private OwnOnlyTests() {}

    /**
     * 2026-12-01: a scene only uses the video's or its project's own pictures, background videos and ready background
     * elements (or its template's elements). The API refuses others; a JSON import asks (add it to the video, or leave it out).
     */
    static void ownOnly(TestContext ctx) {
        String square = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#c93\"/></svg>";
        JsonValue a = ok("/api/images/code", JsonValue.obj("name", "TEST own A", "svg", square, "tags", "thing"));
        JsonValue b = ok("/api/images/code", JsonValue.obj("name", "TEST own B", "svg", square, "tags", "thing"));
        String aid = a.str("id"), bid = b.str("id");
        JsonValue pr = ok("/api/projects", JsonValue.obj("name", "TEST own p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        JsonValue r = Api.newReel(pr.str("id"), "TEST own v", List.of("a", "b"));
        String rid = r.str("id"), second = r.get("clips").get(1).str("id");
        String base = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        Http.Res d = Http.call("POST", base, JsonValue.obj("images", JsonValue.obj("things", JsonValue.arr(aid))));
        check(d.status() == 400 && d.error().contains("isn't one of this video's or its project's images"), d);
        Api.ownFor(base, List.of(aid), List.of());
        ok(base, JsonValue.obj("images", JsonValue.obj("things", JsonValue.arr(aid))));   // a Catalog picture one of its cards uses: fine
        d = Http.call("POST", base, JsonValue.obj("elements", JsonValue.arr(JsonValue.obj("element", "el-drift", "image", bid))));
        check(d.status() == 400 && d.error().contains("ready elements"), d);
        Api.ownFor(base, List.of(), List.of(JsonValue.obj("element", "el-drift", "image", bid)));
        ok(base, JsonValue.obj("elements", JsonValue.arr(JsonValue.obj("element", "el-drift", "image", bid, "settings", JsonValue.obj("count", 2)))));
        // an import naming one of your images that isn't the video's: asked; "skip" leaves it out, the default adds it
        JsonValue doc = JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("id", second, "images", JsonValue.obj("things", JsonValue.arr("TEST own B")))));
        JsonValue chk = ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", doc));
        List<JsonValue> iss = chk.get("issues").filter(i -> i.str("id").endsWith(".own"));
        check(iss.size() == 1 && iss.get(0).str("chosen").equals("add") && iss.get(0).get("choices").map(c -> c.str("value")).equals(List.of("add", "skip")), chk.get("issues"));
        ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", doc, "apply", true, "choices", JsonValue.obj(iss.get(0).str("id"), "skip")));
        java.util.function.Supplier<JsonValue> c1 = () -> reel(rid).get("clips").byId(second);
        check(!c1.get().opt("images").opt("things").truthy(), c1.get());
        ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", doc, "apply", true));
        JsonValue rr = reel(rid);
        check(c1.get().get("images").get("things").is(JsonValue.arr(bid)) && rr.get("images").any(x -> x.opt("library").is(bid)), c1.get());
        cardNames(rid, base);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
        for (JsonValue x : List.of(a, b)) Api.delete("/api/images/" + x.str("id"));
    }

    /**
     * 2026-12-15 (a model passed names where a scene's images take card ids and retried ten times): a card's name is read as
     * its id; a name shared by two cards is refused with both ids; a Catalog id with a card of the same name says "Use s-…".
     */
    private static void cardNames(String rid, String base) {
        String catalogId = ok("/api/images/code", JsonValue.obj("name", "TEST own C", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\"/></svg>", "tags", "thing")).str("id");
        JsonValue forest = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "place", "name", "TEST Forest path"));
        JsonValue saved = ok(base, JsonValue.obj("images", JsonValue.obj("place", "test forest PATH", "things", JsonValue.arr())));   // by name, any case
        eq(saved.get("images").str("place"), forest.str("id"));
        JsonValue twin1 = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "TEST Twin"));
        JsonValue twin2 = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "TEST Twin"));
        Http.Res d = Http.call("POST", base, JsonValue.obj("images", JsonValue.obj("characters", JsonValue.arr("TEST Twin"))));
        check(d.status() == 400 && d.error().contains(twin1.str("id")) && d.error().contains(twin2.str("id")), d);
        JsonValue same = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "thing", "name", "TEST own C"));
        d = Http.call("POST", base, JsonValue.obj("images", JsonValue.obj("things", JsonValue.arr(catalogId))));
        check(d.status() == 400 && d.error().contains("Use " + same.str("id")), "the error names the card to use", d);
        d = Http.call("POST", base, JsonValue.obj("images", JsonValue.obj("things", JsonValue.arr("TEST nothing like it"))));
        check(d.status() == 400 && !d.error().contains("Use "), d);
        Api.delete("/api/images/" + catalogId);
    }

    /**
     * 2026-12-01: paths, cast places and layers may be fully off screen (x -150–250 %, a thing's y and path y too), so
     * a picture as wide as the frame can come in from, and go out to, fully outside.
     */
    static void offScreen(TestContext ctx) {
        JsonValue pr = ok("/api/projects", JsonValue.obj("name", "TEST off p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        JsonValue r = Api.newReel(pr.str("id"), "TEST off v", List.of("a"));
        String rid = r.str("id"), base = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        JsonValue cast = JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", -120, "path", JsonValue.obj("points", JsonValue.arr(JsonValue.obj("x", -100, "y", 0), JsonValue.obj("x", 230, "y", 0)), "duration", 4))),
                "things", JsonValue.obj("count", 1, "items", JsonValue.arr(JsonValue.obj("x", 240, "y", -140))));
        ok(base, JsonValue.obj("cast", cast));
        eq(reel(rid).get("clips").get(0).get("cast").get("characters").get(0).get("path").get("points").get(0).get("x"), -100);
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("path", JsonValue.obj("points", JsonValue.arr(JsonValue.obj("x", -160, "y", 0), JsonValue.obj("x", 50, "y", 0)), "duration", 4)))),
                JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", 260)))))
            check(Calls.post(base, JsonValue.obj("cast", bad)) == 400, bad);
        ok(base, JsonValue.obj("images", JsonValue.obj("layers", JsonValue.obj("characters.0", JsonValue.obj("x", -130), "things.0", JsonValue.obj("x", 245, "y", 200)))));
        check(Calls.post(base, JsonValue.obj("images", JsonValue.obj("layers", JsonValue.obj("characters.0", JsonValue.obj("x", -151))))) == 400);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
    }

    /**
     * 2026-12-01: a cast member (character or thing) can hide parts of its picture (its Visibility tab): hide = [part
     * names]; kept by templates, a scene's own cast and imports; bad ones refused.
     */
    static void castHide(TestContext ctx) {
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST hide", "from", "story-card"));
        String tid = t.str("id");
        JsonValue legs = JsonValue.arr("leg-l", "leg-r", "shin-l", "shin-r");
        JsonValue cast = JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("hide", legs)), "things", JsonValue.obj("count", 1, "items", JsonValue.arr(JsonValue.obj("hide", JsonValue.arr("tail")))));
        ok("/api/templates", JsonValue.obj("id", tid, "cast", cast));
        JsonValue got = state().get("templates").get("templates").byId(tid).get("cast");
        check(got.get("characters").get(0).get("hide").is(legs) && got.get("things").get("items").get(0).get("hide").is(JsonValue.arr("tail")), got);
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("hide", "leg-l"))), JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("hide", JsonValue.arr("Leg L")))),
                JsonValue.obj("things", JsonValue.obj("items", JsonValue.arr(JsonValue.obj("hide", Calls.times("x", 41)))))))
            check(Calls.post("/api/templates", JsonValue.obj("id", tid, "cast", bad)) == 400, bad);
        JsonValue pr = ok("/api/projects", JsonValue.obj("name", "TEST hide p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        JsonValue r = Api.newReel(pr.str("id"), "TEST hide v", List.of("a"));
        String rid = r.str("id"), cid = r.get("clips").get(0).str("id");
        ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("id", cid, "template", "story-card",
                "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("hide", JsonValue.arr("leg-l"))))))), "apply", true));
        eq(reel(rid).get("clips").get(0).get("cast").get("characters").get(0).get("hide"), JsonValue.arr("leg-l"), reel(rid).get("clips").get(0).opt("cast"));
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
        Api.delete("/api/templates/" + tid);
    }
}
