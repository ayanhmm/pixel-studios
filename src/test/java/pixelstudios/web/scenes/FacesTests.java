package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: faces (which way each picture looks). */
final class FacesTests {
    private FacesTests() {}

    /**
     * 2026-12-03 (owner, through the script session): no picture is turned by its place in the cast. faces (left |
     * right | as drawn) on cast members and a scene's layers, talks on characters, drawn_facing on pictures; an old
     * document's flip is a note and left out.
     */
    static void faces(TestContext ctx) {
        JsonValue pr = ok("/api/projects", JsonValue.obj("name", "TEST faces p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST faces tpl", "from", "two-characters"));
        String tid = t.str("id");
        Http.Res d = Http.call("POST", "/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj(), JsonValue.obj("flip", true)))));
        check(d.status() == 400 && d.error().contains("faces"), d);
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("faces", "up"))), JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("talks", "yes"))), JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("lipsync", "off"))),
                JsonValue.obj("things", JsonValue.obj("items", JsonValue.arr(JsonValue.obj("flip", true)))), JsonValue.obj("things", JsonValue.obj("items", JsonValue.arr(JsonValue.obj("faces", "back"))))))
            check(Calls.post("/api/templates", JsonValue.obj("id", tid, "cast", bad)) == 400, bad);
        JsonValue t2 = ok("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("faces", "right", "talks", false, "lipsync", false), JsonValue.obj("faces", "left", "talks", true)),
                "things", JsonValue.obj("items", JsonValue.arr(JsonValue.obj("faces", "as drawn"))))));
        eq(t2.get("cast").get("characters").get(1), JsonValue.obj("faces", "left", "talks", true), t2.get("cast"));
        eq(t2.get("cast").get("characters").get(0).get("lipsync"), JsonValue.of(false), t2.get("cast"));   // (2026-12-11) lip sync turned off for one
        JsonValue r = Api.newReel(pr.str("id"), "TEST faces v", List.of("a"));
        String rid = r.str("id");
        JsonValue a = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "A", "notes", ""));
        JsonValue b = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "B", "notes", ""));
        String cid = r.get("clips").get(0).str("id"), clip = "/api/reels/" + rid + "/clips/" + cid;
        JsonValue both = JsonValue.arr(a.str("id"), b.str("id"));
        ok(clip, JsonValue.obj("images", JsonValue.obj("characters", both, "layers", JsonValue.obj("characters.1", JsonValue.obj("faces", "as drawn", "talks", true), "characters.0", JsonValue.obj("talks", false, "lipsync", false)))));
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("characters.0", JsonValue.obj("faces", "north")), JsonValue.obj("things.0", JsonValue.obj("talks", true)), JsonValue.obj("things.0", JsonValue.obj("lipsync", false)), JsonValue.obj("characters.0", JsonValue.obj("lipsync", "no"))))
            check(Calls.post(clip, JsonValue.obj("images", JsonValue.obj("characters", both, "layers", bad))) == 400, bad);
        // a picture says which way it's drawn looking
        JsonValue im = ok("/api/images/code", JsonValue.obj("name", "TEST faces pic", "svg", Fixtures.RIGGED, "tags", JsonValue.arr("character")));
        String image = "/api/images/" + im.str("id");
        check(Calls.post(image, JsonValue.obj("drawn_facing", "up")) == 400);
        eq(ok(image, JsonValue.obj("drawn_facing", "left")).get("drawn_facing"), "left");
        check(!ok(image, JsonValue.obj("drawn_facing", "")).has("drawn_facing"));
        // an old document's flip: a note, left out (the rest of its cast kept)
        String imp = "/api/reels/" + rid + "/import";
        JsonValue chk = ok(imp, JsonValue.obj("doc", JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("id", cid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", 30), JsonValue.obj("flip", true))))))));
        check(chk.get("issues").any(i -> i.str("id").endsWith("characters[1].flip")), chk.get("issues"));
        ok(imp, JsonValue.obj("doc", JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("id", cid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", 30), JsonValue.obj("flip", true, "faces", "left")))))), "apply", true));
        eq(reel(rid).get("clips").get(0).get("cast").get("characters"), JsonValue.arr(JsonValue.obj("x", 30), JsonValue.obj("faces", "left")), reel(rid).get("clips").get(0).opt("cast"));
        Api.delete(image);
        Api.delete("/api/templates/" + tid);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
    }
}
