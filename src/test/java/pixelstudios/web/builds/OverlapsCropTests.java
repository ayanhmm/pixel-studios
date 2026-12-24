package pixelstudios.web.builds;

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
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: overlaps_crop. */
final class OverlapsCropTests {
    private OverlapsCropTests() {}

    private static JsonValue o(Object... pairs) { return JsonValue.obj(pairs); }
    private static JsonValue a(Object... items) { return JsonValue.arr(items); }

    private static JsonValue picture(String name, String viewBox, String inside, String tag) {
        return picture(name, "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"" + viewBox + "\">" + inside + "</svg>", tag);
    }

    private static JsonValue picture(String name, String svg, String tag) {
        return ok("/api/images/code", o("name", name, "svg", svg, "tags", tag));
    }

    private static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    private static JsonValue box(double x, double y, double w, double h) { return o("x", x, "y", y, "w", w, "h", h); }

    /**
     * 2026-12-01: see-through pictures cropped to their drawing (SVG viewBox, PNG pixels; the original kept; rigged,
     * places and backgrounds refused); a rigged picture's reach kept with its fit; the import check's overlaps (move
     * apart, smaller, keep; overlap_ok).
     */
    static void overlapsCrop(TestContext ctx) {
        // an SVG: a new viewBox, the drawing untouched, the original kept
        JsonValue im = picture("TEST crop star",
                "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 100\" width=\"100\" height=\"100\"><rect x=\"30\" y=\"20\" width=\"40\" height=\"60\" fill=\"red\"/></svg>", "thing");
        String crop = "/api/images/" + im.str("id") + "/crop";
        for (JsonValue bad : List.of(o("x", 0.3), o("x", -0.1, "y", 0, "w", 0.5, "h", 0.5), o("x", 0.6, "y", 0, "w", 0.5, "h", 0.5), o("x", 0, "y", 0, "w", 0.01, "h", 0.5)))
            eq(post(crop, bad), 400, bad);
        JsonValue c = ok(crop, box(0.29, 0.19, 0.42, 0.62));
        String svg = Text.read(ctx.data.resolve(c.str("file")));
        check(svg.contains("viewBox=\"29 19 42 62\"") && svg.contains("width=\"42\"") && svg.contains("<rect x=\"30\" y=\"20\""), svg.substring(0, Math.min(200, svg.length())));
        check(c.get("cropped").get("box").is(box(0.29, 0.19, 0.42, 0.62)), c.get("cropped"));
        String original = c.get("cropped").str("original");
        check(original.startsWith("media/images/originals/") && Files.exists(ctx.data.resolve(original)) && !c.has("fit"), c);
        check(Text.read(ctx.data.resolve(original)).contains("viewBox=\"0 0 100 100\""));
        JsonValue c2 = ok(crop, o("x", 0, "y", 0, "w", 1, "h", 0.5));   // again: the first original stays
        check(c2.get("cropped").num("times") == 2 && Text.read(ctx.data.resolve(c2.get("cropped").str("original"))).contains("viewBox=\"0 0 100 100\""), c2);
        // a PNG: cut to the box
        Path pic = Media.rgbaPng(ctx.tmp().resolve("crop.png"), 100, 80, 20, 10, 60, 70);
        Http.Res up = Http.raw("POST", "/api/images/upload?name=TEST%20crop%20png", Text.bytes(pic), Map.of("X-Filename", "crop.png"));
        eq(up.status(), 200, up);
        JsonValue p = up.json();
        JsonValue pc = ok("/api/images/" + p.str("id") + "/crop", box(0.2, 0.125, 0.4, 0.75));
        eq(Media.probe(ctx.data.resolve(pc.str("file")), "stream=width,height"), "40,60");
        // not cropped: rigged (measured instead), places and backgrounds
        JsonValue rig = picture("TEST crop rig", "0 0 200 400", "<g id=\"ps-arm-r\" data-pivot=\"145 162\"><rect x=\"137\" y=\"156\" width=\"17\" height=\"98\"/></g><rect x=\"62\" y=\"148\" width=\"76\" height=\"108\"/>", "character");
        eq(post("/api/images/" + rig.str("id") + "/crop", box(0.2, 0.3, 0.6, 0.6)), 400);
        JsonValue place = picture("TEST crop place", "0 0 90 160", "<rect x=\"10\" y=\"10\" width=\"20\" height=\"20\"/>", "place");
        eq(post("/api/images/" + place.str("id") + "/crop", box(0.1, 0.1, 0.3, 0.2)), 400);
        JsonValue comp = picture("TEST crop hat", "0 0 200 400", "<rect x=\"60\" y=\"20\" width=\"80\" height=\"40\"/>", "component");
        eq(post("/api/images/" + comp.str("id") + "/crop", box(0.3, 0.05, 0.4, 0.1)), 400);
        testsupport.helpers.Api.delete("/api/images/" + comp.str("id"));
        // a rigged picture's reach, kept with its fit (one out of range is dropped)
        String rigPath = "/api/images/" + rig.str("id");
        JsonValue fit = o("x", 0.31, "y", 0.39, "w", 0.46, "h", 0.25, "ar", 0.5, "v", 5);
        JsonValue x = ok(rigPath, o("fit", fit.with("reach", box(0.2, -0.1, 0.9, 0.6))));
        check(x.get("fit").get("reach").is(box(0.2, -0.1, 0.9, 0.6)), x.get("fit"));
        x = ok(rigPath, o("fit", fit.with("reach", o("x", 0, "y", 0, "w", 9, "h", 1))));
        check(!x.get("fit").has("reach"), x.get("fit"));
        JsonValue rig2 = picture("TEST crop rig two", "0 0 200 400", "<g id=\"ps-arm-l\" data-pivot=\"55 162\"><rect x=\"46\" y=\"156\" width=\"17\" height=\"98\"/></g><rect x=\"40\" y=\"148\" width=\"120\" height=\"250\"/>", "character");
        overlaps(rig, rig2);
        for (JsonValue one : List.of(im, p, rig, rig2, place)) testsupport.helpers.Api.delete("/api/images/" + one.str("id"));
    }

    private static List<JsonValue> overlapIssues(String rid, JsonValue doc) {
        return ok("/api/reels/" + rid + "/import", o("doc", doc)).get("issues").filter(i -> i.str("id").contains(".overlap["));
    }

    private static JsonValue fitted(int v) { return o("x", 0.1, "y", 0.05, "w", 0.8, "h", 0.95, "ar", 0.5, "v", v); }

    private static JsonValue two(JsonValue first, JsonValue second) { return o("characters", a(first, second)); }

    /** the import check: two characters standing in each other */
    private static void overlaps(JsonValue rig, JsonValue rig2) {
        String rigPath = "/api/images/" + rig.str("id");
        for (JsonValue one : List.of(rig, rig2)) ok("/api/images/" + one.str("id"), o("fit", fitted(5)));
        JsonValue t = ok("/api/templates", o("name", "TEST overlap tpl", "from", "story-card"));
        String tid = t.str("id");
        ok("/api/templates", o("id", tid, "cast", two(o("x", 44, "size", 55), o("x", 56, "size", 55))));
        JsonValue pr = ok("/api/projects", o("name", "TEST overlap p", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = newReel(pr.str("id"), "TEST overlap v", List.of("a"));
        String rid = r.str("id"), cid = r.get("clips").get(0).str("id");
        JsonValue scene = o("id", cid, "template", tid, "images", o("characters", a(rig.get("id"), rig2.get("id"))));
        JsonValue doc = o("scenes", a(scene));
        JsonValue chk = ok("/api/reels/" + rid + "/import", o("doc", doc));
        List<JsonValue> ov = chk.get("issues").filter(i -> i.str("id").contains(".overlap["));
        check(ov.size() == 1 && ov.get(0).str("problem").contains("characters.0 (TEST crop rig) overlaps characters.1 (TEST crop rig two)")
                && ov.get(0).str("chosen").equals("apart"), chk.get("issues"));
        eq(ov.get(0).get("choices").map(ch -> ch.str("value")), List.of("apart", "smaller", "keep"));
        // a rigged picture's reach (a swung sword) isn't counted: only the body as it stands
        ok(rigPath, o("fit", fitted(6).with("reach", o("x", -1, "y", 0, "w", 3, "h", 1))));
        JsonValue far = o("scenes", a(scene.with("cast", two(o("x", 30, "size", 42), o("x", 70, "size", 42)))));
        check(overlapIssues(rid, far).isEmpty());
        newVideoOverlaps(pr.str("id"), tid, rig, rig2);
        ok(rigPath, o("fit", fitted(6)));
        ok("/api/reels/" + rid + "/import", o("doc", doc, "apply", true));
        JsonValue ly = reel(rid).get("clips").get(0).get("images").get("layers");
        check(ly.get("characters.0").dbl("x") < 44 && ly.get("characters.1").dbl("x") > 56, ly);
        check(overlapIssues(rid, o("scenes", a(o("id", cid)))).isEmpty());   // apart now
        JsonValue noLayers = o("scenes", a(scene.with("images", scene.get("images").with("layers", o()))));
        ok("/api/reels/" + rid + "/import", o("doc", noLayers, "apply", true, "choices", o(ov.get(0).str("id"), "smaller")));
        ly = reel(rid).get("clips").get(0).get("images").get("layers");
        check(ly.get("characters.0").dbl("size") < 55 && ly.get("characters.1").dbl("size") < 55 && !ly.get("characters.0").has("x"), ly);
        // (2026-12-24) a person and a thing: only the thing shrinks, the person keeps their size
        JsonValue held = o("scenes", a(scene.with("images", o("characters", a(rig.get("id")), "things", a(rig2.get("id")), "layers", o()))
                .with("cast", o("characters", a(o("x", 50, "size", 55)), "things", o("items", a(o("x", 55, "y", 70, "size", 40)))))));
        List<JsonValue> h = overlapIssues(rid, held);
        eq(h.size(), 1, h);
        ok("/api/reels/" + rid + "/import", o("doc", held, "apply", true, "choices", o(h.get(0).str("id"), "smaller")));
        ly = reel(rid).get("clips").get(0).get("images").get("layers");
        check(ly.get("things.0").dbl("size") < 40 && !ly.has("characters.0"), ly);
        // meant: overlap_ok on the cast member (or a layer) leaves it out
        ok("/api/templates", o("id", tid, "cast", two(o("x", 44, "size", 55, "overlap_ok", true), o("x", 56, "size", 55))));
        JsonValue doc2 = o("scenes", a(o("id", cid, "images", o("characters", a(rig.get("id"), rig2.get("id")), "layers", o()))));
        check(overlapIssues(rid, doc2).isEmpty());
        eq(post("/api/templates", o("id", tid, "cast", o("characters", a(o("overlap_ok", "yes"))))), 400);
        eq(post("/api/reels/" + rid + "/clips/" + cid, o("images", o("layers", o("characters.0", o("overlap_ok", 1))))), 400);
        testsupport.helpers.Api.delete("/api/reels/" + rid);
        testsupport.helpers.Api.delete("/api/projects/" + pr.str("id"));
        testsupport.helpers.Api.delete("/api/templates/" + tid);
    }

    /** a check of a document that adds its own images (a new video) measures the pictures they'll have, as the import does */
    private static void newVideoOverlaps(String projectId, String tid, JsonValue rig, JsonValue rig2) {
        JsonValue r2 = newReel(projectId, "TEST overlap new", List.of("a"));
        String r2id = r2.str("id");
        JsonValue scene = o("id", r2.get("clips").get(0).get("id"), "template", tid, "images", o("characters", a("TEST Fighter A", "TEST Fighter B")));
        JsonValue images = a(o("name", "TEST Fighter A", "picture", rig.get("id")), o("name", "TEST Fighter B", "picture", rig2.get("id")));
        JsonValue nd = o("images", images, "scenes", a(scene));
        List<JsonValue> o2 = overlapIssues(r2id, nd);
        check(o2.size() == 1 && o2.get(0).str("chosen").equals("apart"), o2);
        // no room to move them apart inside the frame: smaller is the default, and apart leaves them where they are
        JsonValue big = nd.with("scenes", a(scene.with("cast", two(o("x", 12, "size", 80), o("x", 30, "size", 80)))));
        List<JsonValue> o3 = overlapIssues(r2id, big);
        check(o3.size() == 1 && o3.get(0).str("chosen").equals("smaller"), o3);
        ok("/api/reels/" + r2id + "/import", o("doc", big, "apply", true, "choices", o(o3.get(0).str("id"), "apart")));
        JsonValue clip = reel(r2id).get("clips").get(0);
        check(!(clip.truthy("images") && clip.get("images").truthy("layers")), clip.opt("images"));
        JsonValue meant = nd.with("scenes", a(scene.with("cast", two(o("x", 44, "size", 55), o("x", 56, "size", 55, "overlap_ok", true)))));
        ok("/api/reels/" + r2id + "/import", o("doc", meant, "apply", true));
        check(reel(r2id).get("clips").get(0).get("cast").get("characters").get(1).get("overlap_ok").isTrue());   // kept with the scene's cast
        testsupport.helpers.Api.delete("/api/reels/" + r2id);
    }
}
