package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.J;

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
    static void faces(Ctx ctx) {
        J pr = ok("/api/projects", J.obj("name", "TEST faces p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        J t = ok("/api/templates", J.obj("name", "TEST faces tpl", "from", "two-characters"));
        String tid = t.str("id");
        Http.Res d = Http.call("POST", "/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj(), J.obj("flip", true)))));
        check(d.status() == 400 && d.error().contains("faces"), d);
        for (J bad : J.arr(J.obj("characters", J.arr(J.obj("faces", "up"))), J.obj("characters", J.arr(J.obj("talks", "yes"))), J.obj("characters", J.arr(J.obj("lipsync", "off"))),
                J.obj("things", J.obj("items", J.arr(J.obj("flip", true)))), J.obj("things", J.obj("items", J.arr(J.obj("faces", "back"))))))
            check(Calls.post("/api/templates", J.obj("id", tid, "cast", bad)) == 400, bad);
        J t2 = ok("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("faces", "right", "talks", false, "lipsync", false), J.obj("faces", "left", "talks", true)),
                "things", J.obj("items", J.arr(J.obj("faces", "as drawn"))))));
        eq(t2.get("cast").get("characters").get(1), J.obj("faces", "left", "talks", true), t2.get("cast"));
        eq(t2.get("cast").get("characters").get(0).get("lipsync"), J.of(false), t2.get("cast"));   // (2026-12-11) lip sync turned off for one
        J r = Api.newReel(pr.str("id"), "TEST faces v", List.of("a"));
        String rid = r.str("id");
        J a = ok("/api/reels/" + rid + "/images", J.obj("kind", "character", "name", "A", "notes", ""));
        J b = ok("/api/reels/" + rid + "/images", J.obj("kind", "character", "name", "B", "notes", ""));
        String cid = r.get("clips").get(0).str("id"), clip = "/api/reels/" + rid + "/clips/" + cid;
        J both = J.arr(a.str("id"), b.str("id"));
        ok(clip, J.obj("images", J.obj("characters", both, "layers", J.obj("characters.1", J.obj("faces", "as drawn", "talks", true), "characters.0", J.obj("talks", false, "lipsync", false)))));
        for (J bad : J.arr(J.obj("characters.0", J.obj("faces", "north")), J.obj("things.0", J.obj("talks", true)), J.obj("things.0", J.obj("lipsync", false)), J.obj("characters.0", J.obj("lipsync", "no"))))
            check(Calls.post(clip, J.obj("images", J.obj("characters", both, "layers", bad))) == 400, bad);
        // a picture says which way it's drawn looking
        J im = ok("/api/images/code", J.obj("name", "TEST faces pic", "svg", Fixtures.RIGGED, "tags", J.arr("character")));
        String image = "/api/images/" + im.str("id");
        check(Calls.post(image, J.obj("drawn_facing", "up")) == 400);
        eq(ok(image, J.obj("drawn_facing", "left")).get("drawn_facing"), "left");
        check(!ok(image, J.obj("drawn_facing", "")).has("drawn_facing"));
        // an old document's flip: a note, left out (the rest of its cast kept)
        String imp = "/api/reels/" + rid + "/import";
        J chk = ok(imp, J.obj("doc", J.obj("scenes", J.arr(J.obj("id", cid, "cast", J.obj("characters", J.arr(J.obj("x", 30), J.obj("flip", true))))))));
        check(chk.get("issues").any(i -> i.str("id").endsWith("characters[1].flip")), chk.get("issues"));
        ok(imp, J.obj("doc", J.obj("scenes", J.arr(J.obj("id", cid, "cast", J.obj("characters", J.arr(J.obj("x", 30), J.obj("flip", true, "faces", "left")))))), "apply", true));
        eq(reel(rid).get("clips").get(0).get("cast").get("characters"), J.arr(J.obj("x", 30), J.obj("faces", "left")), reel(rid).get("clips").get(0).opt("cast"));
        Api.delete(image);
        Api.delete("/api/templates/" + tid);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
    }
}
