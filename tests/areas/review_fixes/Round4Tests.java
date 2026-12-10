package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Http;
import helpers.J;
import helpers.Proc;
import helpers.Text;

import java.nio.file.Path;
import java.util.List;

import static areas.review_fixes.Shared.post;
import static areas.review_fixes.Shared.projectNow;
import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Api.state;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: round4, round5. */
final class Round4Tests {
    private Round4Tests() {}

    /**
     * No captions (a video's own choice or its project's), a project's common story items, a site's watermark areas per
     * shape of video, and the example captions & hashtags the studio starts with.
     */
    static void round4(Ctx ctx) {
        // examples in Captions & hashtags, marked demo
        List<J> demos = state().get("library").filter(x -> x.truthy("demo"));
        check(demos.size() >= 3 && demos.stream().anyMatch(x -> x.str("kind").equals("hashtags")), demos);
        // no captions
        J p = Shared.project("Cap");
        String pid = p.str("id");
        J r = Api.newReel(pid, "Capless", List.of("a"));
        String rid = r.str("id");
        check(reel(rid).get("captions_off").isFalse());
        eq(post("/api/projects", J.obj("id", pid, "caption_site", "nope")), 400);
        ok("/api/projects", J.obj("id", pid, "caption_site", "none"));
        check(reel(rid).get("captions_off").isFalse());   // made before: keeps captions
        J r2 = Api.newReel(pid, "Capless two", List.of("a"));
        check(reel(r2.str("id")).get("captions_off").isTrue());   // new videos: none
        Shared.deleteReel(r2);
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
        Http.Res up = Shared.send("/api/projects/" + pid + "/images/" + hid + "/image", Text.bytes(pic), "kai.png");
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
        Shared.deleteProject(wide);
        Shared.drop(r, p);
    }

    /** Setting how much of a site's limit is used (uses the studio didn't see). */
    static void round5(Ctx ctx) {
        for (J bad : List.of(J.obj("set", -1), J.obj("set", 1.5), J.obj("set", "3"), J.obj("add", 2)))
            eq(post("/api/sites/pika/usage", bad), 400, bad);
        eq(ok("/api/sites/pika/usage", J.obj("set", 4)).get("used"), 4);
        eq(state().get("sites").byId("pika").get("used"), 4);
        eq(ok("/api/sites/pika/usage", J.obj("set", 1)).get("used"), 1);
        eq(ok("/api/sites/pika/usage", J.obj("add", 1)).get("used"), 2);
        eq(ok("/api/sites/pika/usage", J.obj("set", 0)).get("used"), 0);
        // the guide pictures are served with the app
        for (String f : List.of("how-a-video-is-made", "left-menu", "video-editor", "crop-box", "ai-scripts"))
            eq(Http.call("GET", "/guide/" + f + ".svg").status(), 200, f);
        for (String f : List.of("catalog", "concepts"))
            eq(Http.call("GET", "/icons/" + f + ".svg").status(), 200, f);
    }
}
