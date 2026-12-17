package pixelstudios.web.basics;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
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

    private static JsonValue binCard(String name) {
        return testsupport.helpers.Api.get("/api/bin").get("items").find(x -> x.str("kind").equals("card") && x.str("name").equals(name));
    }

    /**
     * 2026-12-01, the design clean-up: behaviour that must hold after shared code replaced repeated code. A deleted card
     * and its own picture go to Recently deleted and come back.
     */
    static void cleanup(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST cleanup", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = newReel(p.str("id"), "TEST cleanup v", List.of("a"));
        String rid = r.str("id");
        JsonValue card = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "TEST Binned", "notes", "red scarf"));
        String cardId = card.str("id");
        Path pic = ctx.tmp().resolve("binned.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=64x64", "-frames:v", "1", pic);
        Http.Res up = Http.raw("POST", "/api/reels/" + rid + "/images/" + cardId + "/image", Text.bytes(pic), Map.of("X-Filename", "binned.png"));
        eq(up.status(), 200, up);
        String file = reel(rid).get("images").byId(cardId).str("image");
        check(Files.exists(ctx.data.resolve(file)));
        testsupport.helpers.Api.delete("/api/reels/" + rid + "/images/" + cardId);
        check(!Files.exists(ctx.data.resolve(file)) && !reel(rid).get("images").any(x -> x.str("id").equals(cardId)));
        JsonValue item = binCard("TEST Binned");
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(item.get("id"))));
        JsonValue back = reel(rid).get("images").byId(cardId);
        check(back.str("image").equals(file) && back.str("notes").equals("red scarf") && Files.exists(ctx.data.resolve(file)), back);
        // one set of placement ranges: a template's cast takes what a scene's layers take (and refuses the same)
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST ranges", "from", "story-card"));
        ok("/api/templates", JsonValue.obj("id", t.str("id"), "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", -150, "lift", 60, "size", 150)),
                "things", JsonValue.obj("count", 1, "items", JsonValue.arr(JsonValue.obj("x", 250, "y", -150, "size", 2))))));   // (off screen allowed since 2026-12-01)
        for (JsonValue bad : List.of(JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", -151))), JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("size", 151))),
                JsonValue.obj("things", JsonValue.obj("items", JsonValue.arr(JsonValue.obj("y", 251)))), JsonValue.obj("things", JsonValue.obj("items", JsonValue.arr(JsonValue.obj("size", 1))))))
            eq(Http.call("POST", "/api/templates", JsonValue.obj("id", t.str("id"), "cast", bad)).status(), 400, bad);
        testsupport.helpers.Api.delete("/api/templates/" + t.str("id"));
        // a card with no picture of its own still comes back
        JsonValue bare = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "thing", "name", "TEST Bare"));
        testsupport.helpers.Api.delete("/api/reels/" + rid + "/images/" + bare.str("id"));
        item = binCard("TEST Bare");
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(item.get("id"))));
        check(reel(rid).get("images").any(x -> x.str("id").equals(bare.str("id"))));
        testsupport.helpers.Api.delete("/api/reels/" + rid);
        testsupport.helpers.Api.delete("/api/projects/" + p.str("id"));
    }

    private static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    /**
     * 2026-12-01: the limits ⤓ Import always had now hold on the normal routes too (video title and script, a scene's
     * prompt and description, a project's name and text settings); a Catalog item is renamed the same way everywhere.
     */
    static void routeLimits(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST limits", "topic", "t", "site", "kling", "format", "vertical"));
        String pid = p.str("id");
        for (JsonValue bad : List.of(JsonValue.obj("name", "x".repeat(81)), JsonValue.obj("topic", "x".repeat(5001)), JsonValue.obj("description", 5), JsonValue.obj("yt_tags", "x".repeat(5001)))) {
            JsonValue body = JsonValue.obj("id", pid);
            for (String k : bad.keys()) body.put(k, bad.get(k));
            eq(post("/api/projects", body), 400, bad);
        }
        eq(post("/api/projects", JsonValue.obj("name", "x".repeat(81), "topic", "t", "site", "kling")), 400);
        eq(ok("/api/projects", JsonValue.obj("id", pid, "name", "x".repeat(80), "topic", "y".repeat(5000))).str("topic"), "y".repeat(5000));
        // a video's title (1 to 200) and script (at most 100,000)
        eq(post("/api/reels", JsonValue.obj("project_id", pid, "title", "x".repeat(201), "prompts", JsonValue.arr("a"))), 400);
        eq(post("/api/reels", JsonValue.obj("project_id", pid, "title", "t", "script", "x".repeat(100_001), "prompts", JsonValue.arr("a"))), 400);
        eq(post("/api/reels", JsonValue.obj("project_id", pid, "title", "t", "prompts", JsonValue.arr("x".repeat(2001)))), 400);
        eq(post("/api/reels", JsonValue.obj("project_id", pid, "title", "t", "scenes", JsonValue.arr(JsonValue.obj("prompt", "x".repeat(2001))))), 400);
        JsonValue r = newReel(pid, "", List.of("a"));   // a new one may be left untitled
        String rid = r.str("id");
        eq(reel(rid).str("title"), "Untitled reel");
        for (JsonValue bad : List.of(JsonValue.obj("title", "x".repeat(201)), JsonValue.obj("title", "  "), JsonValue.obj("title", 7), JsonValue.obj("script", "x".repeat(100_001)), JsonValue.obj("script", 3)))
            eq(post("/api/reels/" + rid, bad), 400, bad);
        eq(ok("/api/reels/" + rid, JsonValue.obj("title", "x".repeat(200), "script", "s".repeat(1000))).str("title"), "x".repeat(200));
        // a scene's prompt (2000) and description (500), added or changed
        for (JsonValue bad : List.of(JsonValue.obj("prompt", "x".repeat(2001)), JsonValue.obj("description", "x".repeat(501))))
            eq(post("/api/reels/" + rid + "/clips", bad), 400, bad);
        String cid = reel(rid).get("clips").get(0).str("id");
        for (JsonValue bad : List.of(JsonValue.obj("prompt", "x".repeat(2001)), JsonValue.obj("description", "x".repeat(501))))
            eq(post("/api/reels/" + rid + "/clips/" + cid, bad), 400, bad);
        ok("/api/reels/" + rid + "/clips/" + cid, JsonValue.obj("prompt", "x".repeat(2000), "description", "d".repeat(500)));
        // Catalog rename, the same for images, audio and videos: only when a name is sent and isn't blank; at most 80
        JsonValue im = ok("/api/images/code", JsonValue.obj("name", "TEST rename", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\"/></svg>"));
        JsonValue au = okRaw("/api/audio/upload?name=TEST%20rename", ctx.tmp().resolve("ov.mp3"));
        JsonValue vd = okRaw("/api/videos/upload?name=TEST%20rename&quality=360", ctx.wide);
        String[] kinds = {"images", "audio", "videos"};
        JsonValue[] made = {im, au, vd};
        for (int k = 0; k < 3; k++) {
            String kind = kinds[k], id = made[k].str("id"), base = "/api/" + kind + "/" + id;
            eq(post(base, JsonValue.obj("name", "n".repeat(81))), 400, kind);
            eq(ok(base, JsonValue.obj("name", "  ")).str("name"), "TEST rename", kind);
            eq(ok(base, JsonValue.obj("description", "kept")).str("name"), "TEST rename", kind);
            eq(ok(base, JsonValue.obj("name", " New name ")).str("name"), "New name", kind);
            eq(post(base, JsonValue.obj("tags", JsonValue.arr("x".repeat(31)))), 400, kind);
            testsupport.helpers.Api.delete(base);   // into Recently deleted, under its new name
            check(!state().get(kind).any(y -> y.str("id").equals(id)), kind);
            check(testsupport.helpers.Api.get("/api/bin").get("items").any(b -> b.get("meta").opt("id").is(id) && b.str("name").equals("New name")), kind);
        }
    }
}
