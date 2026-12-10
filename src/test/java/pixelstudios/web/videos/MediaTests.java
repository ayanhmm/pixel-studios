package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Media;
import testsupport.helpers.Proc;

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

    private static Path video(Ctx ctx, String name, int w, int h, int secs, boolean audio) {
        return Media.makeVideo(ctx.tmp().resolve(name), w, h, secs, audio, 30);
    }

    /** Connections → Captions, Audio and Images; audio mixed in at Build; a captioned version posted instead; clip lengths saved. */
    static void media(Ctx ctx) {
        Map<String, Integer> kinds = new LinkedHashMap<>();
        for (J x : state().get("sites")) kinds.merge(x.str("kind"), 1, Integer::sum);
        check(kinds.getOrDefault("captions", 0) >= 5 && kinds.getOrDefault("audio", 0) >= 5 && kinds.getOrDefault("images", 0) >= 5 && kinds.getOrDefault("scoring", 0) >= 5, kinds);
        check(Set.of("video", "clipping", "captions", "audio", "images", "scoring", "background-removal", "render").containsAll(kinds.keySet())
                && kinds.getOrDefault("background-removal", 0) >= 10 && kinds.getOrDefault("render", 0) >= 10, kinds);   // named as on screen; renderers apart (2026-11-30)
        String capSite = state().get("sites").find(x -> x.get("kind").is("captions")).str("id");
        Http.Res d = Http.call("POST", "/api/projects", J.obj("name", "On a caption site", "topic", "t", "site", capSite));
        check(d.status() == 400 && d.error().contains("finished video"), d);
        eq(ok("/api/sites", J.obj("name", "My Voice Site", "url", "https://voice.example.com", "kind", "audio")).get("kind"), "audio");
        // audio: upload, mixed in at Build (the video keeps its length)
        Path tone = ctx.tmp().resolve("tone.mp3");
        Media.ffmpeg("-f", "lavfi", "-i", "sine=f=440:duration=1.5", tone);
        Http.Res up = Vid.send("/api/audio/upload?kind=music&name=Beep", tone, "tone.mp3");
        J a = up.status() == 200 ? up.json() : J.obj();
        check(up.status() == 200 && a.get("kind").is("music") && 1.3 < a.dbl("duration") && a.dbl("duration") < 1.7 && a.str("url").startsWith("user-data/media/audio/files/"), up);
        eq(Http.call("GET", "/" + a.str("url")).status(), 200);
        eq(Vid.send("/api/audio/upload", new byte[] {'x'}, "notes.txt").status(), 400);
        J p = ok("/api/projects", J.obj("name", "Media", "topic", "t", "site", "kling", "format", "vertical"));
        J r = Api.newReel(p.str("id"), "Media check", List.of("a"));
        String rid = r.str("id"), base = "/api/reels/" + rid;
        J c = Api.importAndWait(r, 0, video(ctx, "m-tall.mp4", 540, 960, 3, false));
        // the clip's length is saved, and its end defaults to it
        check(c.dbl("duration") > 2.9 && Math.abs(c.get("edit").dbl("end") - c.dbl("duration")) < 0.01 && c.get("edit").get("start").is(0), c);
        madeAgain(ctx, p.str("id"));
        eq(Vid.post(base, J.obj("audio", J.obj("tracks", J.arr(J.obj("id", "nope"))))), 400);
        ok(base, J.obj("audio", J.obj("clip_volume", 50, "tracks", J.arr(J.obj("id", a.get("id"), "volume", 80, "start", 0.5, "offset", 0, "loop", true)))));
        J b = Api.built(r);
        J pg = Api.get(base + "/progress");   // Compile's progress: every step done
        check(pg.get("state").is("done") && pg.get("percent").is(100) && pg.get("steps").get(0).get("state").is("done") && pg.get("steps").get(-1).get("state").is("done"), pg);
        Path done = ctx.data.resolve(b.str("final"));
        check(2.9 < b.dbl("final_duration") && b.dbl("final_duration") < 3.2, b.get("final_duration"));
        Media.checkSpec(done, 1080, 1920);
        String loud = Proc.run("ffmpeg", "-v", "info", "-i", done, "-af", "volumedetect", "-f", "null", "-").stderr();
        Matcher m = search("mean_volume: (-?[\\d.]+) dB", loud);
        check(m != null, "no mean volume", loud);
        double mean = Double.parseDouble(m.group(1));
        check(mean > -40, "the music should be heard (mean " + mean + " dB)");
        // images: upload, thumbnail from it, keep a thumbnail
        Path pic = Vid.picture(ctx.tmp().resolve("pic.png"), "color=c=green:s=1600x900");
        up = Vid.send("/api/images/upload?name=Green", pic, "pic.png");
        J im = up.status() == 200 ? up.json() : J.obj();
        check(up.status() == 200 && im.str("file").startsWith("media/images/library/") && im.get("name").is("Green"), up);
        ok(base + "/thumbnail", J.obj("image", im.get("id")));
        J t = reel(rid).get("thumb");
        check(t.get("kind").is("image") && Files.exists(ctx.data.resolve(t.str("file"))) && !t.get("file").is(im.get("file")), t);
        J kept = ok(base + "/thumbnail/keep");
        check(kept.get("source").is("thumbnail") && state().get("images").strs("id").contains(kept.str("id")), kept);
        J pp = ok("/api/projects/" + p.str("id") + "/thumbnail-from", J.obj("image", im.get("id")));
        check(pp.get("yt_thumb").str("image").startsWith("media/images/thumbs/"), pp);
        captions(ctx, r, capSite);
        // cleaning up
        for (J x : state().get("images"))
            if (List.of(im.str("id"), kept.str("id")).contains(x.str("id"))) Api.delete("/api/images/" + x.str("id"));
        eq(Http.call("DELETE", "/api/audio/" + a.str("id")).status(), 400, "a sound a video uses can't be deleted (code review #10)");
        Api.delete(base);
        Api.delete("/api/audio/" + a.str("id"));
        Api.delete("/api/projects/" + p.str("id"));
    }

    /**
     * A clip made again (or downloaded again) at another length: an end that was the old whole length follows the new
     * one; a trim the owner chose stays.
     */
    private static void madeAgain(Ctx ctx, String pid) {
        J r2 = Api.newReel(pid, "Made again", List.of("a"));
        String rid = r2.str("id");
        J c2 = Api.importAndWait(r2, 0, video(ctx, "m-short.mp4", 540, 960, 2, false));
        String cid = c2.str("id"), clip = "/api/reels/" + rid + "/clips/" + cid;
        ok(clip + "/import", J.obj("path", video(ctx, "m-long.mp4", 540, 960, 4, false).toString()));
        Api.waitFor(() -> Api.clip(rid, cid).get("status").is("ready") && Api.clip(rid, cid).dbl("duration") > 3.5, "the longer video");
        J now = Api.clip(rid, cid);
        check(Math.abs(now.get("edit").dbl("end") - now.dbl("duration")) < 0.01, now.get("edit"));
        ok(clip, J.obj("edit", J.obj("start", 0, "end", 1.5)));
        ok(clip + "/import", J.obj("path", ctx.tmp().resolve("m-short.mp4").toString()));
        Api.waitFor(() -> Api.clip(rid, cid).get("status").is("ready") && Api.clip(rid, cid).dbl("duration") < 2.5, "the shorter video");
        eq(Api.clip(rid, cid).get("edit").get("end"), 1.5, Api.clip(rid, cid).get("edit"));
        Api.delete("/api/reels/" + rid);
    }

    /** Captions: wait for it from a caption site, or add the file; it's posted instead until the video is rebuilt. */
    private static void captions(Ctx ctx, J r, String capSite) {
        String rid = r.str("id"), base = "/api/reels/" + rid;
        eq(Vid.post(base + "/captions", J.obj("site", "kling")), 400);
        J w = ok(base + "/captions", J.obj("site", capSite));
        eq(w.get("captioned").get("status"), "waiting");
        Path capfile = video(ctx, "captioned.mp4", 1080, 1920, 3, true);
        Http.Res d = Vid.send(base + "/captions/upload", capfile, "captioned.mp4");
        J cap = d.status() == 200 ? d.json().get("captioned") : J.obj();
        check(d.status() == 200 && cap.get("status").is("ready") && cap.get("use").isTrue() && cap.str("file").startsWith("work/reels/"), d);
        ok(base + "/captions", J.obj("use", false));
        check(reel(rid).get("captioned").get("use").isFalse());
        ok(base + "/captions", J.obj("use", true));
        Api.built(r);
        check(reel(rid).get("captioned").get("stale").isTrue(), "a rebuild makes the captioned version out of date");
        Path capped = ctx.data.resolve(reel(rid).get("captioned").str("file"));
        Api.delete(base + "/captions");
        check(!Files.exists(capped) && !reel(rid).has("captioned"));
    }
}
