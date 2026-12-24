package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Text.search;

/** Test group: media. */
final class MediaTests {
    private MediaTests() {}

    private static Path video(TestContext ctx, String name, int w, int h, int secs, boolean audio) {
        return Media.makeVideo(ctx.tmp().resolve(name), w, h, secs, audio, 30);
    }

    /** Connections → Captions, Audio and Images; audio mixed in at Build; a captioned version posted instead; clip lengths saved. */
    static void media(TestContext ctx) {
        Map<String, Integer> kinds = new LinkedHashMap<>();
        for (JsonValue x : state().get("sites")) kinds.merge(x.str("kind"), 1, Integer::sum);
        check(kinds.getOrDefault("captions", 0) >= 5 && kinds.getOrDefault("audio", 0) >= 5 && kinds.getOrDefault("images", 0) >= 5 && kinds.getOrDefault("scoring", 0) >= 5, kinds);
        check(Set.of("video", "clipping", "captions", "audio", "images", "scoring", "background-removal", "render").containsAll(kinds.keySet())
                && kinds.getOrDefault("background-removal", 0) >= 10 && kinds.getOrDefault("render", 0) >= 10, kinds);   // named as on screen; renderers apart (2026-11-30)
        String capSite = state().get("sites").find(x -> x.get("kind").is("captions")).str("id");
        Http.Res d = Http.call("POST", "/api/projects", JsonValue.obj("name", "On a caption site", "topic", "t", "site", capSite));
        check(d.status() == 400 && d.error().contains("finished video"), d);
        eq(ok("/api/sites", JsonValue.obj("name", "My Voice Site", "url", "https://voice.example.com", "kind", "audio")).get("kind"), "audio");
        // audio: upload, mixed in at Build (the video keeps its length)
        Path tone = ctx.tmp().resolve("tone.mp3");
        Media.ffmpeg("-f", "lavfi", "-i", "sine=f=440:duration=1.5", tone);
        Http.Res up = VideoHelp.send("/api/audio/upload?kind=music&name=Beep", tone, "tone.mp3");
        JsonValue a = up.status() == 200 ? up.json() : JsonValue.obj();
        check(up.status() == 200 && a.get("kind").is("music") && 1.3 < a.dbl("duration") && a.dbl("duration") < 1.7 && a.str("url").startsWith("user-data/media/audio/files/"), up);
        eq(Http.call("GET", "/" + a.str("url")).status(), 200);
        eq(VideoHelp.send("/api/audio/upload", new byte[] {'x'}, "notes.txt").status(), 400);
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Media", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = Api.newReel(p.str("id"), "Media check", List.of("a"));
        String rid = r.str("id"), base = "/api/reels/" + rid;
        JsonValue c = Api.importAndWait(r, 0, video(ctx, "m-tall.mp4", 540, 960, 3, false));
        // the clip's length is saved, and its end defaults to it
        check(c.dbl("duration") > 2.9 && Math.abs(c.get("edit").dbl("end") - c.dbl("duration")) < 0.01 && c.get("edit").get("start").is(0), c);
        madeAgain(ctx, p.str("id"));
        eq(VideoHelp.post(base, JsonValue.obj("audio", JsonValue.obj("tracks", JsonValue.arr(JsonValue.obj("id", "nope"))))), 400);
        ok(base, JsonValue.obj("audio", JsonValue.obj("clip_volume", 50, "tracks", JsonValue.arr(JsonValue.obj("id", a.get("id"), "volume", 80, "start", 0.5, "offset", 0, "loop", true)))));
        JsonValue b = Api.built(r);
        JsonValue pg = Api.get(base + "/progress");   // Compile's progress: every step done
        check(pg.get("state").is("done") && pg.get("percent").is(100) && pg.get("steps").get(0).get("state").is("done") && pg.get("steps").get(-1).get("state").is("done"), pg);
        Path done = ctx.data.resolve(b.str("final"));
        check(2.9 < b.dbl("final_duration") && b.dbl("final_duration") < 3.2, b.get("final_duration"));
        Media.checkSpec(done, 1080, 1920);
        String loud = Programs.run("ffmpeg", "-v", "info", "-i", done, "-af", "volumedetect", "-f", "null", "-").stderr();
        Matcher m = search("mean_volume: (-?[\\d.]+) dB", loud);
        check(m != null, "no mean volume", loud);
        double mean = Double.parseDouble(m.group(1));
        check(mean > -40, "the music should be heard (mean " + mean + " dB)");
        // images: upload, thumbnail from it, keep a thumbnail
        Path pic = VideoHelp.picture(ctx.tmp().resolve("pic.png"), "color=c=green:s=1600x900");
        up = VideoHelp.send("/api/images/upload?name=Green", pic, "pic.png");
        JsonValue im = up.status() == 200 ? up.json() : JsonValue.obj();
        check(up.status() == 200 && im.str("file").startsWith("media/images/library/") && im.get("name").is("Green"), up);
        ok(base + "/thumbnail", JsonValue.obj("image", im.get("id")));
        JsonValue t = reel(rid).get("thumb");
        check(t.get("kind").is("image") && Files.exists(ctx.data.resolve(t.str("file"))) && !t.get("file").is(im.get("file")), t);
        JsonValue kept = ok(base + "/thumbnail/keep");
        check(kept.get("source").is("thumbnail") && state().get("images").strs("id").contains(kept.str("id")), kept);
        JsonValue pp = ok("/api/projects/" + p.str("id") + "/thumbnail-from", JsonValue.obj("image", im.get("id")));
        check(pp.get("yt_thumb").str("image").startsWith("media/images/thumbs/"), pp);
        captions(ctx, r, capSite);
        // cleaning up
        for (JsonValue x : state().get("images"))
            if (List.of(im.str("id"), kept.str("id")).contains(x.str("id"))) Api.delete("/api/images/" + x.str("id"));
        eq(Http.call("DELETE", "/api/audio/" + a.str("id")).status(), 409, "a sound a video uses isn't deleted without asking (code review #10; 2026-12-24: 409, ?force=1 goes on)");
        Api.delete(base);
        Api.delete("/api/audio/" + a.str("id"));
        Api.delete("/api/projects/" + p.str("id"));
    }

    /**
     * A clip made again (or downloaded again) at another length: an end that was the old whole length follows the new
     * one; a trim the owner chose stays.
     */
    private static void madeAgain(TestContext ctx, String pid) {
        JsonValue r2 = Api.newReel(pid, "Made again", List.of("a"));
        String rid = r2.str("id");
        JsonValue c2 = Api.importAndWait(r2, 0, video(ctx, "m-short.mp4", 540, 960, 2, false));
        String cid = c2.str("id"), clip = "/api/reels/" + rid + "/clips/" + cid;
        ok(clip + "/import", JsonValue.obj("path", video(ctx, "m-long.mp4", 540, 960, 4, false).toString()));
        Api.waitFor(() -> Api.clip(rid, cid).get("status").is("ready") && Api.clip(rid, cid).dbl("duration") > 3.5, "the longer video");
        JsonValue now = Api.clip(rid, cid);
        check(Math.abs(now.get("edit").dbl("end") - now.dbl("duration")) < 0.01, now.get("edit"));
        ok(clip, JsonValue.obj("edit", JsonValue.obj("start", 0, "end", 1.5)));
        ok(clip + "/import", JsonValue.obj("path", ctx.tmp().resolve("m-short.mp4").toString()));
        Api.waitFor(() -> Api.clip(rid, cid).get("status").is("ready") && Api.clip(rid, cid).dbl("duration") < 2.5, "the shorter video");
        eq(Api.clip(rid, cid).get("edit").get("end"), 1.5, Api.clip(rid, cid).get("edit"));
        Api.delete("/api/reels/" + rid);
    }

    /** Captions: wait for it from a caption site, or add the file; it's posted instead until the video is rebuilt. */
    private static void captions(TestContext ctx, JsonValue r, String capSite) {
        String rid = r.str("id"), base = "/api/reels/" + rid;
        eq(VideoHelp.post(base + "/captions", JsonValue.obj("site", "kling")), 400);
        JsonValue w = ok(base + "/captions", JsonValue.obj("site", capSite));
        eq(w.get("captioned").get("status"), "waiting");
        Path capfile = video(ctx, "captioned.mp4", 1080, 1920, 3, true);
        Http.Res d = VideoHelp.send(base + "/captions/upload", capfile, "captioned.mp4");
        JsonValue cap = d.status() == 200 ? d.json().get("captioned") : JsonValue.obj();
        check(d.status() == 200 && cap.get("status").is("ready") && cap.get("use").isTrue() && cap.str("file").startsWith("work/reels/"), d);
        ok(base + "/captions", JsonValue.obj("use", false));
        check(reel(rid).get("captioned").get("use").isFalse());
        ok(base + "/captions", JsonValue.obj("use", true));
        Api.built(r);
        check(reel(rid).get("captioned").get("stale").isTrue(), "a rebuild makes the captioned version out of date");
        Path capped = ctx.data.resolve(reel(rid).get("captioned").str("file"));
        Api.delete(base + "/captions");
        check(!Files.exists(capped) && !reel(rid).has("captioned"));
    }
}
