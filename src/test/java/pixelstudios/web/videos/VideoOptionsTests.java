package pixelstudios.web.videos;

import static testsupport.helpers.Steps.projectNow;
import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.List;
import java.nio.file.Path;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.Proc;
import testsupport.helpers.J;
import testsupport.helpers.Http;
import testsupport.helpers.Ctx;
import testsupport.helpers.Api;

/** No captions, story items and watermark areas; a video's own voice cards and layout. Test groups: video_options, video_voice_and_layout. */
final class VideoOptionsTests {
    private VideoOptionsTests() {}

    /**
     * 2026-12-02 (owner's eight): a project's word-timing model; a video's own voice cards; a template's motion on top
     * and a scene's own (none kept); the big text and captions in Layers; the Custom layout.
     */
    static void videoVoiceAndLayout(Ctx ctx) {
        J pr = Steps.project("TEST dec2 p", "template", "story-card");
        String pid = pr.str("id");
        // word timing: "" (the first), "none", or a word-timing model
        eq(ok("/api/projects", J.obj("id", pid, "timing_model", "none")).str("timing_model"), "none");
        Http.Res d = Http.call("POST", "/api/projects", J.obj("id", pid, "timing_model", "no-such-model"));
        check(d.status() == 400 && d.error().contains("timing_model"), d);
        ok("/api/projects", J.obj("id", pid, "timing_model", ""));
        J r = Api.newReel(pid, "TEST dec2 v", List.of("one", "two"));
        String rid = r.str("id"), c0 = r.get("clips").get(0).str("id");
        String base = "/api/reels/" + rid + "/clips/" + c0;
        // a video's own voices: its scenes can pick them
        J v = ok("/api/reels/" + rid, J.obj("voices", J.arr(J.obj("name", "Kid", "default", true))));
        String vid = v.get("voices").get(0).str("id");
        eq(ok(base, J.obj("voice_pick", vid)).str("voice_pick"), vid);
        d = Http.call("POST", base, J.obj("voice_pick", "pv-nope"));
        check(d.status() == 400 && d.error().contains("video's or project's"), d);
        ok(base, J.obj("voice_pick", ""));
        // a template's motion on top; a bad one refused
        J t = ok("/api/templates", J.obj("name", "TEST dec2 tpl", "from", "story-card", "bg_motion", J.arr("snow", "rain")));
        String tid = t.str("id");
        eq(t.get("bg_motion"), List.of("snow", "rain"), t);
        d = Http.call("POST", "/api/templates", J.obj("id", tid, "bg_motion", J.arr("lava")));
        check(d.status() == 400 && d.error().contains("bg_motion"), d);
        check(!ok("/api/templates", J.obj("id", tid, "bg_motion", J.arr())).has("bg_motion"));
        // a scene's own "no motion" is kept (over its template's)
        J got = ok(base, J.obj("bg", J.obj("motion", J.arr())));
        eq(reel(rid).get("clips").byId(c0).get("bg"), J.obj("motion", J.arr()), got);
        // the big text and captions in Layers: their order or hidden, nothing else
        ok(base, J.obj("images", J.obj("layers", J.obj("text", J.obj("z", 2), "captions", J.obj("hide", true)))));
        d = Http.call("POST", base, Steps.layer("text", J.obj("size", 5)));
        check(d.status() == 400 && d.error().contains("only x, y"), d);
        eq(ok("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("z", 5)), "layers", J.obj("text", J.obj("z", 1))))).get("cast").get("layers"),
                J.obj("text", J.obj("z", 1)));
        d = Http.call("POST", "/api/templates", J.obj("id", tid, "cast", J.obj("layers", J.obj("title", J.obj("z", 1)))));
        check(d.status() == 400 && d.error().contains("text and captions"), d);
        // the Custom layout: as many characters as the cast has
        J blk = state().get("templates").get("blocks").byId("custom-cast");
        check(blk.str("kind").equals("layout") && blk.str("motion").equals("custom"));
        J t2 = ok("/api/templates", J.obj("id", tid, "slots", J.obj("layout", "custom-cast"), "cast", J.obj("characters", J.arr(J.obj(), J.obj(), J.obj("x", 80)))));
        eq(t2.get("needs").get("characters"), 3, t2.get("needs"));
        Api.delete("/api/templates/" + tid);
        Steps.drop(r, pr);
    }
    /**
     * No captions (a video's own choice or its project's), a project's common story items, a site's watermark areas per
     * shape of video, and the example captions & hashtags the studio starts with.
     */
    static void videoOptions(Ctx ctx) {
        // examples in Captions & hashtags, marked demo
        List<J> demos = state().get("library").filter(x -> x.truthy("demo"));
        check(demos.size() >= 3 && demos.stream().anyMatch(x -> x.str("kind").equals("hashtags")), demos);
        // no captions
        J p = Steps.project("Cap");
        String pid = p.str("id");
        J r = Api.newReel(pid, "Capless", List.of("a"));
        String rid = r.str("id");
        check(reel(rid).get("captions_off").isFalse());
        eq(post("/api/projects", J.obj("id", pid, "caption_site", "nope")), 400);
        ok("/api/projects", J.obj("id", pid, "caption_site", "none"));
        check(reel(rid).get("captions_off").isFalse());   // made before: keeps captions
        J r2 = Api.newReel(pid, "Capless two", List.of("a"));
        check(reel(r2.str("id")).get("captions_off").isTrue());   // new videos: none
        Steps.deleteReel(r2);
        eq(post("/api/reels/" + rid, J.obj("captions", "maybe")), 400);
        ok("/api/reels/" + rid, J.obj("captions", "site"));
        check(reel(rid).get("captions_off").isFalse());
        ok("/api/reels/" + rid, J.obj("captions", "none"));
        check(reel(rid).get("captions_off").isTrue() && reel(rid).str("captions").equals("none"));
        ok("/api/reels/" + rid, J.obj("captions", null));
        check(reel(rid).get("captions_off").isFalse() && !reel(rid).has("captions"));   // back to what it had
        // a project's common characters, places and things, used by its story videos
        J hero = ok("/api/projects/" + pid + "/images", J.obj("kind", "character", "name", "Kai", "notes", "blue jacket"));
        String hid = hero.str("id");
        check(projectNow(pid).get("images").any(x -> x.str("id").equals(hid)));
        String cid = r.get("clips").get(0).str("id");
        J c = ok("/api/reels/" + rid + "/clips/" + cid, J.obj("image_refs", J.arr(hid)));
        check(c.str("full_prompt").contains("Kai (character): blue jacket"), c.str("full_prompt"));
        Path pic = ctx.tmp().resolve("kai.png");
        Proc.must("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=green:s=80x80", "-frames:v", "1", pic);
        Http.Res up = Steps.send("/api/projects/" + pid + "/images/" + hid + "/image", Text.bytes(pic), "kai.png");
        check(up.status() == 200 && up.json().str("file").startsWith("user-data/media/images/project-images/"), up);
        eq(Http.call("GET", "/" + up.json().str("file")).status(), 200);
        J w = ok("/api/projects/" + pid + "/images/" + hid + "/await", J.obj("site", "ideogram"));
        check(w.str("prompt").contains("Character reference sheet"));
        ok("/api/projects/" + pid + "/images/" + hid + "/cancel");
        Api.delete("/api/projects/" + pid + "/images/" + hid);
        J old = ok("/api/projects/" + pid + "/story", J.obj("kind", "thing", "name", "Old route"));   // the older address still works
        Api.delete("/api/projects/" + pid + "/images/" + old.str("id"));
        check(!reel(rid).get("clips").get(0).has("images") || !reel(rid).get("clips").get(0).get("images").truthy("characters"));
        // a site's watermark areas for one shape of video
        eq(post("/api/sites/kling/watermarks", J.obj("shape", "round", "areas", J.arr())), 400);
        eq(post("/api/sites/kling/watermarks", J.obj("shape", "landscape", "areas", J.arr(J.obj("x", 90, "y", 0, "w", 20, "h", 5)))), 400);
        J base = state().get("sites").byId("kling").get("watermarks");
        ok("/api/sites/kling/watermarks", J.obj("shape", "landscape", "areas", J.arr(J.obj("label", "logo", "x", 80, "y", 2, "w", 15, "h", 6))));
        J k = state().get("sites").byId("kling");
        check(k.get("watermarks_by_shape").get("landscape").get(0).num("x") == 80 && k.get("watermarks").is(base) && !k.truthy("watermarks_own")
                && k.has("watermarks_own"), k);
        J wide = ok("/api/projects", J.obj("name", "Wide", "topic", "t", "site", "kling", "format", "landscape"));
        check(wide.get("crop").dbl("top") > 0, wide.get("crop"));   // the landscape areas (at the top) are cut away
        ok("/api/sites/kling/watermarks", J.obj("shape", "landscape", "same", true));
        check(!state().get("sites").byId("kling").get("watermarks_by_shape").truthy());
        Steps.deleteProject(wide);
        Steps.drop(r, p);
    }
}
