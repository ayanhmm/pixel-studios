package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: brand. */
final class BrandTests {
    private BrandTests() {}

    private static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    /** Your own watermark (a picture or text) stamped at Build, per project, per video or per clip; one crop for a whole video. */
    static void brand(TestContext ctx) {
        eq(post("/api/watermarks", JsonValue.obj("name", "", "kind", "text")), 400);
        eq(post("/api/watermarks", JsonValue.obj("name", "Handle", "kind", "text", "text", "")), 400);
        JsonValue tm = ok("/api/watermarks", JsonValue.obj("name", "Handle", "kind", "text", "text", "@pixel.studios", "color", "#ff3366"));
        JsonValue pm = ok("/api/watermarks", JsonValue.obj("name", "Logo", "kind", "picture"));
        String tmId = tm.str("id"), pmId = pm.str("id");
        Path logo = ctx.tmp().resolve("logo.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red@0.9:s=200x100,format=rgba", "-frames:v", "1", logo);
        Http.Res up = PublishingHelp.send("/api/watermarks/" + pmId + "/image", logo, "logo.png");
        JsonValue d = up.status() == 200 ? up.json() : JsonValue.obj();
        check(up.status() == 200 && d.str("image").startsWith("branding/watermarks/pictures/") && d.str("image").endsWith(".png"), up);   // apart from the image catalog
        JsonValue stt = state();
        JsonValue marks = stt.get("watermarks");
        check(marks.strs("id").containsAll(List.of(tmId, pmId)) && marks.byId(pmId).str("file").startsWith("user-data/branding/watermarks/pictures/"), marks);
        if (TestEnvironment.macOnly("the Mac's own fonts offered for text watermarks"))
            check(stt.get("watermark_fonts").any(f -> f.get("id").is("arial-bold")), stt.get("watermark_fonts"));
        eq(Http.call("GET", "/" + marks.byId(pmId).str("file")).status(), 200);   // the picture is shown in the studio
        // fonts, styles, a default place for every shape and its own place for one; folders
        for (JsonValue bad : List.of(JsonValue.obj("font", "nope"), JsonValue.obj("style", "glow"), JsonValue.obj("places", JsonValue.obj("round", JsonValue.obj("x", 1))), JsonValue.obj("place", JsonValue.obj("x", 150)))) {
            JsonValue body = JsonValue.obj("id", tmId);
            for (String k : bad.keys()) body.put(k, bad.get(k));
            eq(post("/api/watermarks", body), 400, bad);
        }
        ok("/api/watermarks", JsonValue.obj("id", tmId, "font", "impact", "style", "outline", "place", JsonValue.obj("x", 50, "y", 10, "size", 5, "opacity", 100),
                "places", JsonValue.obj("landscape", JsonValue.obj("x", 20, "y", 20, "size", 8, "opacity", 90))));
        ok("/api/watermarks/folders", JsonValue.obj("name", "Logos"));
        eq(post("/api/watermarks/folders", JsonValue.obj("name", "Logos")), 400);
        ok("/api/watermarks", JsonValue.obj("id", pmId, "folder", "Logos"));
        ok("/api/watermarks/folders", JsonValue.obj("name", "Brand", "from", "Logos"));
        stt = state();
        check(stt.get("watermark_folders").is(List.of("Brand")) && stt.get("watermarks").byId(pmId).get("folder").is("Brand"), stt.get("watermark_folders"));
        Api.delete("/api/watermarks/folders/Brand");
        eq(state().get("watermarks").byId(pmId).get("folder"), "");
        eq(post("/api/projects", JsonValue.obj("name", "B bad", "topic", "t", "site", "kling", "brand", JsonValue.obj("mark", "nope"))), 400);
        eq(post("/api/projects", JsonValue.obj("name", "B bad", "topic", "t", "site", "kling", "brand", JsonValue.obj("mark", pmId, "opacity", 150))), 400);
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Branded", "topic", "t", "site", "kling", "format", "vertical",
                "brand", JsonValue.obj("mark", pmId, "x", 85, "y", 90, "size", 20, "opacity", 100)));
        JsonValue r = Api.newReel(p.str("id"), "Brand check", List.of("a"));
        String base = "/api/reels/" + r.str("id");
        Api.importAndWait(r, 0, Media.makeVideo(ctx.tmp().resolve("b-tall.mp4"), 540, 960, 2, true, 30));
        JsonValue b = Api.built(r);
        Path done = ctx.data.resolve(b.str("final"));
        Media.checkSpec(done, 1080, 1920);
        byte[] stamped = Media.region(done, 860, 1680, 60, 40);   // inside the logo (centre 85% / 90% of 1080x1920, 216 px wide)
        // the video's own watermark setting: none
        JsonValue rr = ok(base, JsonValue.obj("brand", JsonValue.obj("off", true)));
        check(rr.get("final_stale").isTrue(), rr);
        Api.built(r);
        byte[] plain = Media.region(done, 860, 1680, 60, 40);
        check(!Arrays.equals(stamped, plain), "the picture watermark should change those pixels");
        // a clip's own (text) watermark wins over the video's
        String cid = reel(r.str("id")).get("clips").get(0).str("id");
        eq(post(base + "/clips/" + cid, JsonValue.obj("brand", JsonValue.obj("mark", "nope"))), 400);
        ok(base + "/clips/" + cid, JsonValue.obj("brand", JsonValue.obj("mark", tmId, "x", 50, "y", 50, "size", 6, "opacity", 100)));
        Api.built(r);
        byte[] texted = Media.region(done, 440, 920, 200, 80);
        ok(base + "/clips/" + cid, JsonValue.obj("brand", null));
        check(!reel(r.str("id")).get("clips").get(0).has("brand"));
        Api.built(r);
        check(!Arrays.equals(texted, Media.region(done, 440, 920, 200, 80)), "the text watermark should show in the middle");
        // several watermarks on one video; one left without a place uses its own (the text's: top middle for this shape)
        eq(post(base, JsonValue.obj("brand", JsonValue.obj("marks", Collections.nCopies(7, JsonValue.obj("mark", pmId))))), 400);
        JsonValue placed = JsonValue.obj("mark", pmId, "x", 85, "y", 90, "size", 20, "opacity", 100);
        ok(base, JsonValue.obj("brand", JsonValue.obj("marks", JsonValue.arr(placed, JsonValue.obj("mark", tmId)))));
        Api.built(r);
        check(!Arrays.equals(Media.region(done, 860, 1680, 60, 40), plain), "the picture should be there");
        byte[] top = Media.region(done, 440, 150, 200, 80);
        ok(base, JsonValue.obj("brand", JsonValue.obj("marks", JsonValue.arr(placed))));
        Api.built(r);
        check(!Arrays.equals(top, Media.region(done, 440, 150, 200, 80)), "the text should sit at its own place (top middle)");
        // a clip's own name
        eq(post(base + "/clips/" + cid, JsonValue.obj("name", "x".repeat(61))), 400);
        eq(ok(base + "/clips/" + cid, JsonValue.obj("name", "  Hook shot ")).get("name"), "Hook shot");
        // one crop for every clip of the video: wins over the project's, loses to a clip's own
        eq(post(base, JsonValue.obj("crop", JsonValue.obj("top", 95))), 400);
        eq(ok(base, JsonValue.obj("crop", JsonValue.obj("top", 10, "bottom", 10, "left", 0, "right", 0))).get("crop").get("top"), 10);
        Api.built(r);
        check(!ok(base, JsonValue.obj("crop", null)).has("crop"));
        // exporting a clip uses the same settings; a deleted watermark is simply left off
        ok(base, JsonValue.obj("brand", null));
        JsonValue ec = ok(base + "/export", JsonValue.obj("what", "clip:" + cid, "quiet", true));
        Media.checkSpec(ctx.data.resolve(ec.str("file")), 1080, 1920);
        Api.delete("/api/watermarks/" + pmId);
        check(!Files.exists(ctx.data.resolve(d.str("image"))));
        Api.built(r);
        Api.delete("/api/watermarks/" + tmId);
        Api.delete(base);
        Api.delete("/api/projects/" + p.str("id"));
    }
}
