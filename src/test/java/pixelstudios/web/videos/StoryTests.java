package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;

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

    private static JsonValue item(String rid, JsonValue it) { return reel(rid).get("images").byId(it.str("id")); }

    private static JsonValue watermark(JsonValue wm) { return state().get("watermarks").byId(wm.str("id")); }

    /**
     * A story video's characters and places: pictures uploaded or picked up from an image site, and added to prompts;
     * a watermark made on an image site (white made see-through).
     */
    static void story(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Story", "topic", "t", "site", "kling", "format", "vertical", "prompt_suffix", "anime style"));
        JsonValue r = Api.newReel(p.str("id"), "Tale", List.of("she walks in", "she sits"));
        String rid = r.str("id"), base = "/api/reels/" + rid;
        eq(VideoHelp.post(base + "/images", JsonValue.obj("kind", "hero", "name", "Mira")), 400);
        eq(VideoHelp.post(base + "/images", JsonValue.obj("kind", "character", "name", "")), 400);
        JsonValue mira = ok(base + "/images", JsonValue.obj("kind", "character", "name", "Mira", "notes", "red scarf, short black hair"));
        JsonValue harbour = ok(base + "/images", JsonValue.obj("kind", "place", "name", "The harbour"));
        String cid = r.get("clips").get(0).str("id");
        eq(VideoHelp.post(base + "/clips/" + cid, JsonValue.obj("image_refs", JsonValue.arr("nope"))), 400);
        JsonValue c = ok(base + "/clips/" + cid, JsonValue.obj("image_refs", JsonValue.arr(mira.get("id"), harbour.get("id"))));
        check(c.str("full_prompt").contains("Keep these consistent: The harbour (place); Mira (character): red scarf, short black hair"), c.get("full_prompt"));
        check(!c.has("image_refs") && c.get("images").get("place").is(harbour.get("id")) && c.get("images").get("characters").is(JsonValue.arr(mira.get("id"))), c);   // ticks become its Images
        // an uploaded picture
        Path pic = VideoHelp.picture(ctx.tmp().resolve("mira.png"), "color=c=red:s=120x160");
        Http.Res up = VideoHelp.send(base + "/images/" + mira.str("id") + "/image", pic, "mira.png");
        JsonValue d = up.status() == 200 ? up.json() : JsonValue.obj();
        check(up.status() == 200 && d.str("file").startsWith("user-data/work/reels/") && d.str("file").contains("/images/") && !d.str("file").contains("/story/"), up);
        eq(Http.call("GET", "/" + d.str("file")).status(), 200);
        // a picture made on an image site: the next picture downloaded from it
        eq(VideoHelp.post(base + "/images/" + harbour.str("id") + "/await", JsonValue.obj("site", "kling")), 400);   // not an image site
        JsonValue w = ok(base + "/images/" + harbour.str("id") + "/await", JsonValue.obj("site", "ideogram"));
        check(w.str("prompt").contains("Establishing shot") && w.str("prompt").contains("anime style"), w);
        Api.sleep(1.1);
        Path f = VideoHelp.drop(ctx.data.resolve("downloads/harbour.png"), pic);
        Media.tag(f, "https://ideogram.ai/api/images/x.png", "https://ideogram.ai/g/abc");
        Api.waitFor(() -> item(rid, harbour).opt("image"), "story picture pick-up");
        JsonValue h = item(rid, harbour);
        check(!h.has("waiting") && !Files.exists(f), h);
        check(VideoHelp.site("ideogram").dbl("used") >= 1);
        // a watermark made on an image site, white made see-through
        JsonValue wm = ok("/api/watermarks", JsonValue.obj("name", "Made", "kind", "picture"));
        ok("/api/watermarks/" + wm.str("id") + "/await", JsonValue.obj("site", "ideogram", "see_through", true));
        Api.sleep(1.1);
        Path logo = ctx.tmp().resolve("wlogo.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=white:s=100x100", "-vf", "drawbox=x=30:y=30:w=40:h=40:color=red:t=fill", "-frames:v", "1", logo);
        Path f2 = VideoHelp.drop(ctx.data.resolve("downloads/logo.png"), logo);
        Media.tag(f2, "https://ideogram.ai/api/images/y.png");
        Api.waitFor(() -> watermark(wm).opt("image"), "watermark picture pick-up");
        JsonValue m = watermark(wm);
        byte[] corner = Programs.run("ffmpeg", "-v", "error", "-i", ctx.data.resolve(m.str("image")), "-vf", "crop=4:4:0:0,format=rgba", "-f", "rawvideo", "-").stdoutBytes();
        check((corner[3] & 0xff) < 40, "white should be see-through");
        // removing an item takes it off the clips
        Api.delete(base + "/images/" + harbour.str("id"));
        JsonValue images = VideoHelp.clip(rid, 0).get("images");
        check(!images.has("place") && images.get("characters").is(JsonValue.arr(mira.get("id"))), images);
        Api.delete("/api/watermarks/" + wm.str("id"));
        Api.delete(base);
        Api.delete("/api/projects/" + p.str("id"));
    }
}
