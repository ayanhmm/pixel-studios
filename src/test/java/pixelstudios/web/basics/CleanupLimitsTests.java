package pixelstudios.web.basics;

import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.okRaw;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: cleanup, route_limits. */
final class CleanupLimitsTests {
    private CleanupLimitsTests() {}

    private static J binCard(String name) {
        return testsupport.helpers.Api.get("/api/bin").get("items").find(x -> x.str("kind").equals("card") && x.str("name").equals(name));
    }

    /**
     * 2026-12-01, the design clean-up: behaviour that must hold after shared code replaced repeated code. A deleted card
     * and its own picture go to Recently deleted and come back.
     */
    static void cleanup(Ctx ctx) {
        J p = ok("/api/projects", J.obj("name", "TEST cleanup", "topic", "t", "site", "kling", "format", "vertical"));
        J r = newReel(p.str("id"), "TEST cleanup v", List.of("a"));
        String rid = r.str("id");
        J card = ok("/api/reels/" + rid + "/images", J.obj("kind", "character", "name", "TEST Binned", "notes", "red scarf"));
        String cardId = card.str("id");
        Path pic = ctx.tmp().resolve("binned.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=64x64", "-frames:v", "1", pic);
        Http.Res up = Http.raw("POST", "/api/reels/" + rid + "/images/" + cardId + "/image", Text.bytes(pic), Map.of("X-Filename", "binned.png"));
        eq(up.status(), 200, up);
        String file = reel(rid).get("images").byId(cardId).str("image");
        check(Files.exists(ctx.data.resolve(file)));
        testsupport.helpers.Api.delete("/api/reels/" + rid + "/images/" + cardId);
        check(!Files.exists(ctx.data.resolve(file)) && !reel(rid).get("images").any(x -> x.str("id").equals(cardId)));
        J item = binCard("TEST Binned");
        ok("/api/bin/restore", J.obj("ids", J.arr(item.get("id"))));
        J back = reel(rid).get("images").byId(cardId);
        check(back.str("image").equals(file) && back.str("notes").equals("red scarf") && Files.exists(ctx.data.resolve(file)), back);
        // one set of placement ranges: a template's cast takes what a scene's layers take (and refuses the same)
        J t = ok("/api/templates", J.obj("name", "TEST ranges", "from", "story-card"));
        ok("/api/templates", J.obj("id", t.str("id"), "cast", J.obj("characters", J.arr(J.obj("x", -150, "lift", 60, "size", 150)),
                "things", J.obj("count", 1, "items", J.arr(J.obj("x", 250, "y", -150, "size", 2))))));   // (off screen allowed since 2026-12-01)
        for (J bad : List.of(J.obj("characters", J.arr(J.obj("x", -151))), J.obj("characters", J.arr(J.obj("size", 151))),
                J.obj("things", J.obj("items", J.arr(J.obj("y", 251)))), J.obj("things", J.obj("items", J.arr(J.obj("size", 1))))))
            eq(Http.call("POST", "/api/templates", J.obj("id", t.str("id"), "cast", bad)).status(), 400, bad);
        testsupport.helpers.Api.delete("/api/templates/" + t.str("id"));
        // a card with no picture of its own still comes back
        J bare = ok("/api/reels/" + rid + "/images", J.obj("kind", "thing", "name", "TEST Bare"));
        testsupport.helpers.Api.delete("/api/reels/" + rid + "/images/" + bare.str("id"));
        item = binCard("TEST Bare");
        ok("/api/bin/restore", J.obj("ids", J.arr(item.get("id"))));
        check(reel(rid).get("images").any(x -> x.str("id").equals(bare.str("id"))));
        testsupport.helpers.Api.delete("/api/reels/" + rid);
        testsupport.helpers.Api.delete("/api/projects/" + p.str("id"));
    }

    private static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    /**
     * 2026-12-01: the limits ⤓ Import always had now hold on the normal routes too (video title and script, a scene's
     * prompt and description, a project's name and text settings); a Catalog item is renamed the same way everywhere.
     */
    static void routeLimits(Ctx ctx) {
        J p = ok("/api/projects", J.obj("name", "TEST limits", "topic", "t", "site", "kling", "format", "vertical"));
        String pid = p.str("id");
        for (J bad : List.of(J.obj("name", "x".repeat(81)), J.obj("topic", "x".repeat(5001)), J.obj("description", 5), J.obj("yt_tags", "x".repeat(5001)))) {
            J body = J.obj("id", pid);
            for (String k : bad.keys()) body.put(k, bad.get(k));
            eq(post("/api/projects", body), 400, bad);
        }
        eq(post("/api/projects", J.obj("name", "x".repeat(81), "topic", "t", "site", "kling")), 400);
        eq(ok("/api/projects", J.obj("id", pid, "name", "x".repeat(80), "topic", "y".repeat(5000))).str("topic"), "y".repeat(5000));
        // a video's title (1 to 200) and script (at most 100,000)
        eq(post("/api/reels", J.obj("project_id", pid, "title", "x".repeat(201), "prompts", J.arr("a"))), 400);
        eq(post("/api/reels", J.obj("project_id", pid, "title", "t", "script", "x".repeat(100_001), "prompts", J.arr("a"))), 400);
        eq(post("/api/reels", J.obj("project_id", pid, "title", "t", "prompts", J.arr("x".repeat(2001)))), 400);
        eq(post("/api/reels", J.obj("project_id", pid, "title", "t", "scenes", J.arr(J.obj("prompt", "x".repeat(2001))))), 400);
        J r = newReel(pid, "", List.of("a"));   // a new one may be left untitled
        String rid = r.str("id");
        eq(reel(rid).str("title"), "Untitled reel");
        for (J bad : List.of(J.obj("title", "x".repeat(201)), J.obj("title", "  "), J.obj("title", 7), J.obj("script", "x".repeat(100_001)), J.obj("script", 3)))
            eq(post("/api/reels/" + rid, bad), 400, bad);
        eq(ok("/api/reels/" + rid, J.obj("title", "x".repeat(200), "script", "s".repeat(1000))).str("title"), "x".repeat(200));
        // a scene's prompt (2000) and description (500), added or changed
        for (J bad : List.of(J.obj("prompt", "x".repeat(2001)), J.obj("description", "x".repeat(501))))
            eq(post("/api/reels/" + rid + "/clips", bad), 400, bad);
        String cid = reel(rid).get("clips").get(0).str("id");
        for (J bad : List.of(J.obj("prompt", "x".repeat(2001)), J.obj("description", "x".repeat(501))))
            eq(post("/api/reels/" + rid + "/clips/" + cid, bad), 400, bad);
        ok("/api/reels/" + rid + "/clips/" + cid, J.obj("prompt", "x".repeat(2000), "description", "d".repeat(500)));
        // Catalog rename, the same for images, audio and videos: only when a name is sent and isn't blank; at most 80
        J im = ok("/api/images/code", J.obj("name", "TEST rename", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\"/></svg>"));
        J au = okRaw("/api/audio/upload?name=TEST%20rename", ctx.tmp().resolve("ov.mp3"));
        J vd = okRaw("/api/videos/upload?name=TEST%20rename&quality=360", ctx.wide);
        String[] kinds = {"images", "audio", "videos"};
        J[] made = {im, au, vd};
        for (int k = 0; k < 3; k++) {
            String kind = kinds[k], id = made[k].str("id"), base = "/api/" + kind + "/" + id;
            eq(post(base, J.obj("name", "n".repeat(81))), 400, kind);
            eq(ok(base, J.obj("name", "  ")).str("name"), "TEST rename", kind);
            eq(ok(base, J.obj("description", "kept")).str("name"), "TEST rename", kind);
            eq(ok(base, J.obj("name", " New name ")).str("name"), "New name", kind);
            eq(post(base, J.obj("tags", J.arr("x".repeat(31)))), 400, kind);
            testsupport.helpers.Api.delete(base);   // into Recently deleted, under its new name
            check(!state().get(kind).any(y -> y.str("id").equals(id)), kind);
            check(testsupport.helpers.Api.get("/api/bin").get("items").any(b -> b.get("meta").opt("id").is(id) && b.str("name").equals("New name")), kind);
        }
    }
}
