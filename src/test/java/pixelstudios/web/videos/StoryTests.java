package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Media;
import testsupport.helpers.Proc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: story. */
final class StoryTests {
    private StoryTests() {}

    private static J item(String rid, J it) { return reel(rid).get("images").byId(it.str("id")); }

    private static J watermark(J wm) { return state().get("watermarks").byId(wm.str("id")); }

    /**
     * A story video's characters and places: pictures uploaded or picked up from an image site, and added to prompts;
     * a watermark made on an image site (white made see-through).
     */
    static void story(Ctx ctx) {
        J p = ok("/api/projects", J.obj("name", "Story", "topic", "t", "site", "kling", "format", "vertical", "prompt_suffix", "anime style"));
        J r = Api.newReel(p.str("id"), "Tale", List.of("she walks in", "she sits"));
        String rid = r.str("id"), base = "/api/reels/" + rid;
        eq(Vid.post(base + "/images", J.obj("kind", "hero", "name", "Mira")), 400);
        eq(Vid.post(base + "/images", J.obj("kind", "character", "name", "")), 400);
        J mira = ok(base + "/images", J.obj("kind", "character", "name", "Mira", "notes", "red scarf, short black hair"));
        J harbour = ok(base + "/images", J.obj("kind", "place", "name", "The harbour"));
        String cid = r.get("clips").get(0).str("id");
        eq(Vid.post(base + "/clips/" + cid, J.obj("image_refs", J.arr("nope"))), 400);
        J c = ok(base + "/clips/" + cid, J.obj("image_refs", J.arr(mira.get("id"), harbour.get("id"))));
        check(c.str("full_prompt").contains("Keep these consistent: The harbour (place); Mira (character): red scarf, short black hair"), c.get("full_prompt"));
        check(!c.has("image_refs") && c.get("images").get("place").is(harbour.get("id")) && c.get("images").get("characters").is(J.arr(mira.get("id"))), c);   // ticks become its Images
        // an uploaded picture
        Path pic = Vid.picture(ctx.tmp().resolve("mira.png"), "color=c=red:s=120x160");
        Http.Res up = Vid.send(base + "/images/" + mira.str("id") + "/image", pic, "mira.png");
        J d = up.status() == 200 ? up.json() : J.obj();
        check(up.status() == 200 && d.str("file").startsWith("user-data/work/reels/") && d.str("file").contains("/images/") && !d.str("file").contains("/story/"), up);
        eq(Http.call("GET", "/" + d.str("file")).status(), 200);
        // a picture made on an image site: the next picture downloaded from it
        eq(Vid.post(base + "/images/" + harbour.str("id") + "/await", J.obj("site", "kling")), 400);   // not an image site
        J w = ok(base + "/images/" + harbour.str("id") + "/await", J.obj("site", "ideogram"));
        check(w.str("prompt").contains("Establishing shot") && w.str("prompt").contains("anime style"), w);
        Api.sleep(1.1);
        Path f = Vid.drop(ctx.data.resolve("downloads/harbour.png"), pic);
        Media.tag(f, "https://ideogram.ai/api/images/x.png", "https://ideogram.ai/g/abc");
        Api.waitFor(() -> item(rid, harbour).opt("image"), "story picture pick-up");
        J h = item(rid, harbour);
        check(!h.has("waiting") && !Files.exists(f), h);
        check(Vid.site("ideogram").dbl("used") >= 1);
        // a watermark made on an image site, white made see-through
        J wm = ok("/api/watermarks", J.obj("name", "Made", "kind", "picture"));
        ok("/api/watermarks/" + wm.str("id") + "/await", J.obj("site", "ideogram", "see_through", true));
        Api.sleep(1.1);
        Path logo = ctx.tmp().resolve("wlogo.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=white:s=100x100", "-vf", "drawbox=x=30:y=30:w=40:h=40:color=red:t=fill", "-frames:v", "1", logo);
        Path f2 = Vid.drop(ctx.data.resolve("downloads/logo.png"), logo);
        Media.tag(f2, "https://ideogram.ai/api/images/y.png");
        Api.waitFor(() -> watermark(wm).opt("image"), "watermark picture pick-up");
        J m = watermark(wm);
        byte[] corner = Proc.run("ffmpeg", "-v", "error", "-i", ctx.data.resolve(m.str("image")), "-vf", "crop=4:4:0:0,format=rgba", "-f", "rawvideo", "-").stdoutBytes();
        check((corner[3] & 0xff) < 40, "white should be see-through");
        // removing an item takes it off the clips
        Api.delete(base + "/images/" + harbour.str("id"));
        J images = Vid.clip(rid, 0).get("images");
        check(!images.has("place") && images.get("characters").is(J.arr(mira.get("id"))), images);
        Api.delete("/api/watermarks/" + wm.str("id"));
        Api.delete(base);
        Api.delete("/api/projects/" + p.str("id"));
    }
}
