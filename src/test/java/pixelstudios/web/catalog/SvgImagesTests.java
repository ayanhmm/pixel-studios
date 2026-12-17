package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.IntStream;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: svg_images. */
final class SvgImagesTests {
    private SvgImagesTests() {}

    private static final String SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\">";

    /**
     * SVG and code images: pasted or uploaded SVG kept as it is but cleaned of anything that could run, tags, rigged
     * characters recognised, served with a no-scripts policy, and usable as a story item's picture.
     */
    static void svgImages(TestContext ctx) {
        String bad = SVG + "<script>alert(1)</script><rect onclick=\"x()\" width=\"5\" height=\"5\" fill=\"url(http://evil.example/x)\"/>"
                + "<a href=\"javascript:alert(2)\"><text>x</text></a><foreignObject><div>x</div></foreignObject></svg>";
        String rig = Fixtures.RIGGED;
        for (JsonValue b : JsonValue.arr(JsonValue.obj("name", "", "svg", rig), JsonValue.obj("name", "x", "svg", "<html></html>"), JsonValue.obj("name", "x", "svg", rig, "tags", JsonValue.arr("a".repeat(31))),
                JsonValue.obj("name", "x", "svg", rig, "tags", IntStream.range(0, 13).mapToObj(String::valueOf).toList())))
            check(Calls.post("/api/images/code", b) == 400, b);
        JsonValue d = ok("/api/images/code", JsonValue.obj("name", "Bad one", "svg", bad, "tags", "Thing,  prop , thing"));
        String text = Text.read(ctx.data.resolve(d.str("file")));
        for (String gone : List.of("<script", "onclick", "javascript:", "evil.example", "foreignObject"))
            check(!text.contains(gone), gone, text);
        check(d.str("kind").equals("svg") && d.get("tags").is(JsonValue.arr("thing", "prop")) && !d.truthy("rig") && d.str("file").startsWith("media/images/library/")
                && d.str("file").endsWith(".svg"), d);
        Http.Res r = Http.call("GET", "/user-data/" + d.str("file"));
        check(r.header("Content-Type").equals("image/svg+xml") && r.header("Content-Security-Policy").contains("default-src 'none'"));
        // (code review 2026-12-08 #2) a processing instruction or CDATA block can't carry a tag through, nor a handler after a "/"
        String pi = SVG + "<?x a=\"><img src=&quot;x&quot;/onerror=document.body.dataset.pwned=1>\"?>"
                + "<style><![CDATA[rect{fill:red} </style><img src=x onerror=alert(3)>]]></style><rect/onload=alert(4) width=\"5\" height=\"5\"/></svg>";
        String t = Text.read(ctx.data.resolve(ok("/api/images/code", JsonValue.obj("name", "PI one", "svg", pi)).str("file")));
        for (String gone : List.of("<?", "<img", "onerror", "onload", "CDATA"))
            check(!t.contains(gone), gone, t);
        check(t.contains("rect{fill:red}") && t.contains("&lt;img") && t.contains("<rect"), t);
        JsonValue c = ok("/api/images/code", JsonValue.obj("name", "Rigged one", "svg", rig, "tags", JsonValue.arr("character", "rigged")));
        check(c.get("rig").is(JsonValue.arr("leg-l", "head", "eyes", "mouth-closed", "mouth-open")), c);
        String kept = Text.read(ctx.data.resolve(c.str("file")));
        check(kept.contains("data-pivot=\"100 146\"") && kept.contains("url(#skin)") && kept.contains("style=\"opacity:0\""), kept);
        ok("/api/images/" + c.str("id"), JsonValue.obj("tags", "character, kid"));
        eq(Calls.image(c.str("id")).get("tags"), JsonValue.arr("character", "kid"));   // the "rigged" tag is given when it's added; the owner may take it off
        // an uploaded .svg file is kept as SVG (never turned into a JPEG)
        Http.Res res = Calls.upload("/api/images/upload?name=Up&tags=place", rig.getBytes(StandardCharsets.UTF_8), "up.svg");
        check(res.status() == 200 && res.json().str("file").endsWith(".svg") && res.json().get("tags").is(JsonValue.arr("place", "rigged")) && res.json().truthy("rig"), res);
        inAStory(ctx, d, c, res.json());
        // the built-in character blocks that move a rigged character
        JsonValue blocks = state().get("templates").get("blocks");
        check(blocks.strs("id").containsAll(List.of("talking", "wave-hello", "walk-in"))
                && List.of("talking", "wave-hello", "walk-in").stream().allMatch(k -> blocks.byId(k).truthy("instruction")));
        check(state().get("templates").get("templates").any(x -> x.str("id").equals("talking-character")));
    }

    /** A story item takes one of your images as its picture (an SVG stays an SVG). */
    private static void inAStory(TestContext ctx, JsonValue d, JsonValue c, JsonValue up) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "SVG story", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue rr = ok("/api/reels", JsonValue.obj("project_id", p.str("id"), "title", "S", "prompts", JsonValue.arr(JsonValue.obj("visual", "x", "characters", JsonValue.arr("Meera")))));
        String rid = rr.str("id");
        JsonValue item = reel(rid).get("images").get(0);
        String image = "/api/reels/" + rid + "/images/" + item.str("id") + "/image?from_image=";
        check(Calls.post(image + "nope", JsonValue.obj()) == 400);
        ok(image + c.str("id"), JsonValue.obj());
        String pic = reel(rid).get("images").get(0).str("image");
        check(pic.endsWith(".svg") && Text.read(ctx.data.resolve(pic)).contains("ps-mouth-open"), pic);
        // a scene's own pictures (Clip tab → Pictures in this scene): checked, used by its template check and its spec
        String cid = reel(rid).get("clips").get(0).str("id");
        String base = "/api/reels/" + rid + "/clips/" + cid;
        String cc = c.str("id"), dd = d.str("id"), uu = up.str("id");
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("images", JsonValue.obj("place", "img-nope")), JsonValue.obj("images", JsonValue.obj("characters", "x")), JsonValue.obj("images", JsonValue.obj("sky", cc)),
                JsonValue.obj("images", JsonValue.obj("characters", Calls.times(cc, 21))), JsonValue.obj("images", JsonValue.obj("things", JsonValue.arr("img-nope"))), JsonValue.obj("images", "x")))
            check(Calls.post(base, bad) == 400, bad);
        Api.ownFor(base, List.of(uu, cc, dd), List.of());
        ok(base, JsonValue.obj("template", "Talking character", "images", JsonValue.obj("place", uu, "characters", JsonValue.arr(cc), "things", JsonValue.arr(dd))));
        JsonValue cl = reel(rid).get("clips").get(0);
        check(cl.get("images").is(JsonValue.obj("place", uu, "characters", JsonValue.arr(cc), "things", JsonValue.arr(dd))) && cl.get("template_check").is(JsonValue.arr()), cl);
        JsonValue spec = get(base + "/template-spec").get("scene");
        check(spec.get("characters").get(0).str("name").equals("Rigged one") && spec.get("places").get(0).str("picture").endsWith(".svg")
                && spec.get("things").get(0).str("name").equals("Bad one"), spec);
        sizesAndFit(rid, base, dd);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + p.str("id"));
        for (JsonValue x : List.of(d, c, up)) Api.delete("/api/images/" + x.str("id"));
        check(!Files.exists(ctx.data.resolve(c.str("file"))));
    }

    private static JsonValue firstClip(String rid) { return reel(rid).get("clips").get(0); }

    /** A thing's own size in this scene (50–200 %); all 100 = as the template says, so not kept. And where a drawing is. */
    private static void sizesAndFit(String rid, String base, String dd) {
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("thing_sizes", JsonValue.arr(40)), JsonValue.obj("thing_sizes", Calls.times(100, 31)), JsonValue.obj("thing_sizes", "big"), JsonValue.obj("thing_sizes", JsonValue.arr("x")))) {
            JsonValue images = JsonValue.obj("things", JsonValue.arr(dd));
            for (String k : bad.keys()) images.put(k, bad.get(k));
            check(Calls.post(base, JsonValue.obj("images", images)) == 400, bad);
        }
        check(Calls.post(base, JsonValue.obj("images", JsonValue.obj("things", Calls.times(dd, 31)))) == 400);   // at most 30 things (spread out as best they fit)
        ok(base, JsonValue.obj("images", JsonValue.obj("things", Calls.times(dd, 10), "thing_sizes", JsonValue.arr(100, 80, 80, 80, 120, 90, 90, 90, 90, 90))));
        ok(base, JsonValue.obj("images", JsonValue.obj("things", JsonValue.arr(dd), "thing_sizes", JsonValue.arr(150))));
        eq(firstClip(rid).get("images"), JsonValue.obj("things", JsonValue.arr(dd), "thing_sizes", JsonValue.arr(150)));
        ok(base, JsonValue.obj("images", JsonValue.obj("thing_sizes", JsonValue.arr(100, 100, 100))));
        check(!firstClip(rid).has("images"));
        ok(base, JsonValue.obj("images", JsonValue.obj("thing_sizes", JsonValue.arr(100, 125))));   // with the story's things
        eq(firstClip(rid).get("images"), JsonValue.obj("thing_sizes", JsonValue.arr(100, 125)));
        // where an image's drawing really is (measured by the page), kept with it; checked; null takes it away
        String img = "/api/images/" + dd;
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("x", -0.1, "y", 0, "w", 0.5, "h", 0.5, "ar", 1), JsonValue.obj("x", 0.8, "y", 0, "w", 0.5, "h", 0.5, "ar", 1),
                JsonValue.obj("x", 0, "y", 0, "w", 0, "h", 0.5, "ar", 1), JsonValue.obj("x", 0, "y", 0, "w", 0.5, "h", 0.5, "ar", 0)))
            check(Calls.post(img, JsonValue.obj("fit", bad)) == 400, bad);
        JsonValue fit = JsonValue.obj("x", 0.1, "y", 0.2, "w", 0.6, "h", 0.5, "ar", 1.5, "v", 1);
        ok(img, JsonValue.obj("fit", fit));
        eq(Calls.image(dd).get("fit"), fit);
        ok(img, JsonValue.obj("fit", null));
        check(!Calls.image(dd).has("fit"));
        ok(base, JsonValue.obj("images", JsonValue.obj()));
        check(!firstClip(rid).has("images"));
        ok(base, JsonValue.obj("pictures", JsonValue.obj("thing_sizes", JsonValue.arr(100, 90))));   // the older name still works
        check(firstClip(rid).get("images").is(JsonValue.obj("thing_sizes", JsonValue.arr(100, 90))) && !firstClip(rid).has("pictures"));
        ok(base, JsonValue.obj("images", JsonValue.obj()));
    }
}
