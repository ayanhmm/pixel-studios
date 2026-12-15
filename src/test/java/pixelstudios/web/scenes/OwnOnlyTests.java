package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;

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
    static void ownOnly(Ctx ctx) {
        String square = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#c93\"/></svg>";
        J a = ok("/api/images/code", J.obj("name", "TEST own A", "svg", square, "tags", "thing"));
        J b = ok("/api/images/code", J.obj("name", "TEST own B", "svg", square, "tags", "thing"));
        String aid = a.str("id"), bid = b.str("id");
        J pr = ok("/api/projects", J.obj("name", "TEST own p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        J r = Api.newReel(pr.str("id"), "TEST own v", List.of("a", "b"));
        String rid = r.str("id"), second = r.get("clips").get(1).str("id");
        String base = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        Http.Res d = Http.call("POST", base, J.obj("images", J.obj("things", J.arr(aid))));
        check(d.status() == 400 && d.error().contains("isn't one of this video's or its project's images"), d);
        Api.ownFor(base, List.of(aid), List.of());
        ok(base, J.obj("images", J.obj("things", J.arr(aid))));   // a Catalog picture one of its cards uses: fine
        d = Http.call("POST", base, J.obj("elements", J.arr(J.obj("element", "el-drift", "image", bid))));
        check(d.status() == 400 && d.error().contains("ready elements"), d);
        Api.ownFor(base, List.of(), List.of(J.obj("element", "el-drift", "image", bid)));
        ok(base, J.obj("elements", J.arr(J.obj("element", "el-drift", "image", bid, "settings", J.obj("count", 2)))));
        // an import naming one of your images that isn't the video's: asked; "skip" leaves it out, the default adds it
        J doc = J.obj("scenes", J.arr(J.obj("id", second, "images", J.obj("things", J.arr("TEST own B")))));
        J chk = ok("/api/reels/" + rid + "/import", J.obj("doc", doc));
        List<J> iss = chk.get("issues").filter(i -> i.str("id").endsWith(".own"));
        check(iss.size() == 1 && iss.get(0).str("chosen").equals("add") && iss.get(0).get("choices").map(c -> c.str("value")).equals(List.of("add", "skip")), chk.get("issues"));
        ok("/api/reels/" + rid + "/import", J.obj("doc", doc, "apply", true, "choices", J.obj(iss.get(0).str("id"), "skip")));
        java.util.function.Supplier<J> c1 = () -> reel(rid).get("clips").byId(second);
        check(!c1.get().opt("images").opt("things").truthy(), c1.get());
        ok("/api/reels/" + rid + "/import", J.obj("doc", doc, "apply", true));
        J rr = reel(rid);
        check(c1.get().get("images").get("things").is(J.arr(bid)) && rr.get("images").any(x -> x.opt("library").is(bid)), c1.get());
        cardNames(rid, base);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
        for (J x : List.of(a, b)) Api.delete("/api/images/" + x.str("id"));
    }

    /**
     * 2026-12-15 (a model passed names where a scene's images take card ids and retried ten times): a card's name is read as
     * its id; a name shared by two cards is refused with both ids; a Catalog id with a card of the same name says "Use s-…".
     */
    private static void cardNames(String rid, String base) {
        String catalogId = ok("/api/images/code", J.obj("name", "TEST own C", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\"/></svg>", "tags", "thing")).str("id");
        J forest = ok("/api/reels/" + rid + "/images", J.obj("kind", "place", "name", "TEST Forest path"));
        J saved = ok(base, J.obj("images", J.obj("place", "test forest PATH", "things", J.arr())));   // by name, any case
        eq(saved.get("images").str("place"), forest.str("id"));
        J twin1 = ok("/api/reels/" + rid + "/images", J.obj("kind", "character", "name", "TEST Twin"));
        J twin2 = ok("/api/reels/" + rid + "/images", J.obj("kind", "character", "name", "TEST Twin"));
        Http.Res d = Http.call("POST", base, J.obj("images", J.obj("characters", J.arr("TEST Twin"))));
        check(d.status() == 400 && d.error().contains(twin1.str("id")) && d.error().contains(twin2.str("id")), d);
        J same = ok("/api/reels/" + rid + "/images", J.obj("kind", "thing", "name", "TEST own C"));
        d = Http.call("POST", base, J.obj("images", J.obj("things", J.arr(catalogId))));
        check(d.status() == 400 && d.error().contains("Use " + same.str("id")), "the error names the card to use", d);
        d = Http.call("POST", base, J.obj("images", J.obj("things", J.arr("TEST nothing like it"))));
        check(d.status() == 400 && !d.error().contains("Use "), d);
        Api.delete("/api/images/" + catalogId);
    }

    /**
     * 2026-12-01: paths, cast places and layers may be fully off screen (x -150–250 %, a thing's y and path y too), so
     * a picture as wide as the frame can come in from, and go out to, fully outside.
     */
    static void offScreen(Ctx ctx) {
        J pr = ok("/api/projects", J.obj("name", "TEST off p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        J r = Api.newReel(pr.str("id"), "TEST off v", List.of("a"));
        String rid = r.str("id"), base = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        J cast = J.obj("characters", J.arr(J.obj("x", -120, "path", J.obj("points", J.arr(J.obj("x", -100, "y", 0), J.obj("x", 230, "y", 0)), "duration", 4))),
                "things", J.obj("count", 1, "items", J.arr(J.obj("x", 240, "y", -140))));
        ok(base, J.obj("cast", cast));
        eq(reel(rid).get("clips").get(0).get("cast").get("characters").get(0).get("path").get("points").get(0).get("x"), -100);
        for (J bad : J.arr(J.obj("characters", J.arr(J.obj("path", J.obj("points", J.arr(J.obj("x", -160, "y", 0), J.obj("x", 50, "y", 0)), "duration", 4)))),
                J.obj("characters", J.arr(J.obj("x", 260)))))
            check(Calls.post(base, J.obj("cast", bad)) == 400, bad);
        ok(base, J.obj("images", J.obj("layers", J.obj("characters.0", J.obj("x", -130), "things.0", J.obj("x", 245, "y", 200)))));
        check(Calls.post(base, J.obj("images", J.obj("layers", J.obj("characters.0", J.obj("x", -151))))) == 400);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
    }

    /**
     * 2026-12-01: a cast member (character or thing) can hide parts of its picture (its Visibility tab): hide = [part
     * names]; kept by templates, a scene's own cast and imports; bad ones refused.
     */
    static void castHide(Ctx ctx) {
        J t = ok("/api/templates", J.obj("name", "TEST hide", "from", "story-card"));
        String tid = t.str("id");
        J legs = J.arr("leg-l", "leg-r", "shin-l", "shin-r");
        J cast = J.obj("characters", J.arr(J.obj("hide", legs)), "things", J.obj("count", 1, "items", J.arr(J.obj("hide", J.arr("tail")))));
        ok("/api/templates", J.obj("id", tid, "cast", cast));
        J got = state().get("templates").get("templates").byId(tid).get("cast");
        check(got.get("characters").get(0).get("hide").is(legs) && got.get("things").get("items").get(0).get("hide").is(J.arr("tail")), got);
        for (J bad : J.arr(J.obj("characters", J.arr(J.obj("hide", "leg-l"))), J.obj("characters", J.arr(J.obj("hide", J.arr("Leg L")))),
                J.obj("things", J.obj("items", J.arr(J.obj("hide", Calls.times("x", 41)))))))
            check(Calls.post("/api/templates", J.obj("id", tid, "cast", bad)) == 400, bad);
        J pr = ok("/api/projects", J.obj("name", "TEST hide p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        J r = Api.newReel(pr.str("id"), "TEST hide v", List.of("a"));
        String rid = r.str("id"), cid = r.get("clips").get(0).str("id");
        ok("/api/reels/" + rid + "/import", J.obj("doc", J.obj("scenes", J.arr(J.obj("id", cid, "template", "story-card",
                "cast", J.obj("characters", J.arr(J.obj("hide", J.arr("leg-l"))))))), "apply", true));
        eq(reel(rid).get("clips").get(0).get("cast").get("characters").get(0).get("hide"), J.arr("leg-l"), reel(rid).get("clips").get(0).opt("cast"));
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
        Api.delete("/api/templates/" + tid);
    }
}
