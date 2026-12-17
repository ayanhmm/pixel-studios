package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeCommons;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: videos (Catalog → Videos). */
final class VideosTests {
    private VideosTests() {}

    private static List<String> seen() { return List.copyOf(FakeCommons.SEEN); }

    /**
     * Catalog → Videos: uploads and Commons videos kept at the quality asked for (short side), without sound, only the
     * part kept, with a still; Commons' smallest good-enough copy is downloaded; project and video Videos lists; a scene's
     * bg (video, start, motion) checked; export/import by name; delete asks when used, then Recently deleted.
     */
    static void videos(TestContext ctx) {
        byte[] wide = Text.bytes(ctx.wide);
        check(Calls.upload("/api/videos/upload?quality=999", wide, "w.mp4").status() == 400);
        check(Calls.upload("/api/videos/upload?quality=480&length=9999", wide, "w.mp4").status() == 400);
        check(Calls.upload("/api/videos/upload", "not a video".getBytes(StandardCharsets.UTF_8), "w.txt").status() == 400);
        JsonValue v = Api.okRaw("/api/videos/upload?name=Waves&quality=360&start=0.5&length=1.5&tags=sea", ctx.wide);
        check(v.str("id").startsWith("vid-") && v.str("quality").equals("360") && v.num("height") == 360 && v.num("width") == 640, v);
        check(Math.abs(v.dbl("duration") - 1.5) < 0.2 && v.get("tags").is(JsonValue.arr("sea")) && v.str("source").equals("upload") && v.str("poster_url").endsWith(".jpg"), v);
        String vid = v.str("id");
        Path f = ctx.data.resolve(v.str("file"));
        check(Files.isRegularFile(f) && Media.probe(f, "stream=codec_type").equals("video"), Media.probe(f, "stream=codec_type"));   // no sound kept
        check(Calls.getStatus("/" + Text.quote(v.str("url"))) == 200 && Calls.getStatus("/" + Text.quote(v.str("poster_url"))) == 200);
        JsonValue full = Api.okRaw("/api/videos/upload?name=Waves%20full&quality=original", ctx.wide);
        check(full.num("height") == 720 && Math.abs(full.dbl("duration") - 3) < 0.3, full);
        check(state().get("videos").strs("id").containsAll(List.of(vid, full.str("id"))) && state().get("video_qualities").get(0).is("original"));
        ok("/api/videos/" + vid, JsonValue.obj("name", "Sea waves", "tags", "sea, calm"));
        eq(state().get("videos").byId(vid).get("tags"), JsonValue.arr("sea", "calm"));
        JsonValue cv = fromCommons();
        lists(ctx, v, full, cv, f);
    }

    /** Commons videos: searched as videos, saved at a quality (its 360p copy is downloaded, not the 720p original). */
    private static JsonValue fromCommons() {
        JsonValue d = get("/api/commons/search?q=clouds&type=video");
        List<String> names = d.get("results").strs("title");
        check(names.equals(List.of("File:Clouds timelapse.webm")) && d.num("hidden") == 1, d);   // share-alike only when asked
        JsonValue x = d.get("results").get(0);
        check(x.get("duration").is(3.0) && x.get("sizes").is(JsonValue.arr(360, 480, 720)), x);
        String title = x.str("title");
        FakeCommons.SEEN.clear();
        JsonValue cv = ok("/api/videos/commons", JsonValue.obj("title", title, "quality", "360", "length", 2)).get("video");
        check(seen().stream().anyMatch(p -> p.endsWith(".360p.vp9.webm")) && seen().stream().noneMatch(p -> p.endsWith("Clouds_timelapse.webm")), seen());
        check(cv.str("license").equals("cc0") && cv.num("height") == 360 && cv.str("source").equals("commons") && !cv.get("tags").contains("wikimedia commons")
                && Math.abs(cv.dbl("duration") - 2) < 0.2, cv);
        check(ok("/api/videos/commons", JsonValue.obj("title", title, "quality", "360", "length", 2)).get("existing").isTrue());
        FakeCommons.SEEN.clear();
        ok("/api/videos/commons", JsonValue.obj("title", title, "quality", "1080"));   // more than it has: its biggest copy, not the original
        check(seen().stream().anyMatch(p -> p.endsWith(".720p.vp9.webm")), seen());
        check(Calls.post("/api/videos/commons", JsonValue.obj("title", "File:Share sea.webm")) == 400);   // share-alike asks first
        check(Calls.post("/api/videos/commons", JsonValue.obj("title", title, "quality", "4k")) == 400);
        return cv;
    }

    /** A project's and a video's Videos lists; a scene's background; export and import; deleting. */
    private static void lists(TestContext ctx, JsonValue v, JsonValue full, JsonValue cv, Path f) {
        String vid = v.str("id"), cvId = cv.str("id"), fullId = full.str("id");
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Bg project", "topic", "t", "site", "kling", "format", "vertical", "videos", JsonValue.arr(vid)));
        check(p.get("videos").strs("video").equals(List.of(vid)) && p.get("videos").get(0).str("id").startsWith("v-"), p.get("videos"));   // a list of ids becomes video cards
        check(Calls.post("/api/projects", JsonValue.obj("id", p.str("id"), "videos", JsonValue.arr("vid-nope"))) == 400);
        JsonValue r = newReel(p.str("id"), "Bg video", List.of("a", "b"));
        String rid = r.str("id");
        ok("/api/reels/" + rid, JsonValue.obj("videos", JsonValue.arr(cvId)));
        eq(reel(rid).get("videos").strs("video"), List.of(cvId));
        String c0 = r.get("clips").get(0).str("id"), c1 = r.get("clips").get(1).str("id");
        String clip0 = "/api/reels/" + rid + "/clips/" + c0, clip1 = "/api/reels/" + rid + "/clips/" + c1;
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("video", "vid-nope"), JsonValue.obj("motion", "spin"), JsonValue.obj("motion", JsonValue.arr("snow", "spin")),
                JsonValue.obj("motion", JsonValue.arr("snow", "rain", "fog", "stars", "dust", "rays", "glow")), JsonValue.obj("start", -1), JsonValue.obj("colour", 1), "x"))
            check(Calls.post(clip0, JsonValue.obj("bg", bad)) == 400, bad);
        JsonValue c = ok(clip0, JsonValue.obj("bg", JsonValue.obj("video", vid, "start", 0.25)));
        check(c.get("bg").is(JsonValue.obj("video", vid, "start", 0.25)), c);
        eq(ok(clip1, JsonValue.obj("bg", JsonValue.obj("motion", "particles"))).get("bg"), JsonValue.obj("motion", JsonValue.arr("particles")));   // one, or several at once
        eq(ok(clip1, JsonValue.obj("bg", JsonValue.obj("motion", JsonValue.arr("snow", "fireflies", "parallax", "snow")))).get("bg"), JsonValue.obj("motion", JsonValue.arr("snow", "fireflies", "parallax")));
        check(!ok(clip1, JsonValue.obj("bg", JsonValue.obj())).has("bg"));
        // export names them; import takes names
        JsonValue ex = get("/api/reels/" + rid + "/export");
        // cards; two saved at two qualities share a name: by id
        check(ex.get("videos").strs("video").equals(List.of(cvId)) && ex.get("scenes").get(0).get("bg").str("video").equals("Sea waves"), ex.get("videos"));
        JsonValue doc = JsonValue.obj("videos", JsonValue.arr("Sea waves", "No such video"), "scenes", JsonValue.arr(JsonValue.obj("id", c0, "bg", JsonValue.obj("video", "Waves full", "start", 1)),
                JsonValue.obj("id", c1, "bg", JsonValue.obj("motion", "clouds"))));
        JsonValue imp = ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", doc, "apply", true));
        check(imp.get("issues").any(i -> i.get("where").contains("No such video")), imp.get("issues"));
        JsonValue rr = reel(rid);
        // (2026-12-01) a scene only uses the video's or project's own videos: "Waves full" was asked about and added (the default)
        check(imp.get("issues").any(i -> i.str("id").equals("scenes[0].bg.video.own") && i.get("chosen").is("add")), imp.get("issues"));
        check(rr.get("videos").strs("video").equals(List.of(vid, fullId)) && rr.get("clips").get(0).get("bg").is(JsonValue.obj("video", fullId, "start", 1))
                && rr.get("clips").get(1).get("bg").is(JsonValue.obj("motion", JsonValue.arr("clouds"))), rr.get("clips"));
        // deleting a video that's used asks first; then it goes to Recently deleted and can come back
        Http.Res d = Http.call("DELETE", "/api/videos/" + vid);
        check(d.status() == 409 && d.error().contains("Bg project"), d);
        Api.delete("/api/videos/" + vid + "?force=1");
        check(!state().get("videos").strs("id").contains(vid) && !Files.exists(f));
        JsonValue item = Calls.binItem(x -> x.get("meta").opt("id").is(vid));
        eq(item.get("kind"), "catalog-video");
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(item.str("id"))));
        check(state().get("videos").strs("id").contains(vid) && Files.isRegularFile(f));
    }
}
