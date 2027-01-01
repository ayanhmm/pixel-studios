package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: ideas. */
final class IdeasTests {
    private IdeasTests() {}

    /** (2026-12-26) an idea has tags: from text with commas, kept when something else changes, changed, taken off. */
    private static void ideaTags() {
        JsonValue idea = ok("/api/ideas", JsonValue.obj("title", "Lamps", "tags", "festival, lamps"));
        String at = "/api/ideas/" + idea.str("id");
        check(idea.get("tags").is(JsonValue.arr("festival", "lamps")), idea);
        check(ok(at, JsonValue.obj("title", "Many lamps")).get("tags").is(JsonValue.arr("festival", "lamps")));
        check(ok(at, JsonValue.obj("tags", "diwali")).get("tags").is(JsonValue.arr("diwali")));
        check(!ok(at, JsonValue.obj("tags", "")).toString().contains("diwali"));
        Api.delete(at);
    }

    /** (2027-01-02, the storage layer) an edit that is refused changes nothing: not in the answer, not in memory, not in its
     *  file, not in the next edit. Before, a new colour sent with notes that were too long was refused, but the colour had
     *  already changed in memory and was saved with the next edit. */
    private static void refusedEditLeavesNothing(TestContext ctx) {
        JsonValue idea = ok("/api/ideas", JsonValue.obj("title", "Tides", "color", "#112233"));
        String at = "/api/ideas/" + idea.str("id");
        check(Calls.post(at, JsonValue.obj("color", "#445566", "html", "x".repeat(300_001))) == 400);
        eq(Api.get(at).str("color"), "#112233", "a refused edit changed the idea in memory");
        check(Calls.post(at, JsonValue.obj("color", "#445566", "project_id", "no-such-project")) == 400);
        eq(ok(at, JsonValue.obj("title", "Tides and moon")).str("color"), "#112233", "a refused edit was saved with the next one");
        eq(Text.json(ctx.data.resolve("work/ideas/" + idea.str("id") + ".json")).str("color"), "#112233");
        Api.delete(at);
    }

    static void ideas(TestContext ctx) {
        Path tmp = ctx.tmp();
        Path photo = PicturesTests.makeImage(tmp.resolve("mood.jpg"), 2400, 1600);
        Path sketch = PicturesTests.makeImage(tmp.resolve("sketch.png"), 500, 500);
        check(Calls.post("/api/ideas", JsonValue.obj("title", "", "text", "  ")) == 400);
        JsonValue a = ok("/api/ideas", JsonValue.obj("title", "Octopus facts", "text", "They have three hearts.\nhttps://example.com/octopus", "color", "#d6609a"));
        check(a.str("id").matches("i-[0-9a-f]{16}") && a.get("pinned").isFalse() && a.get("images").is(JsonValue.arr())
                && Files.exists(ctx.data.resolve("work/ideas/" + a.str("id") + ".json")));
        formattedNotes();
        ideaTags();
        refusedEditLeavesNothing(ctx);
        // an idea that starts as pictures only
        JsonValue b = ok("/api/ideas", JsonValue.obj("expect_pictures", true, "project_id", "cinematic-nature"));
        String bid = b.str("id"), images = "/api/ideas/" + bid + "/images";
        Http.Res r = Calls.upload(images, Text.bytes(photo), "mood.jpg");
        check(r.status() == 200 && r.json().get("images").size() == 1);
        r = Calls.upload(images, Text.bytes(sketch), "sketch.png");
        b = r.json();
        JsonValue pics = b.get("images");
        check(pics.map(p -> p.str("file").substring(p.str("file").lastIndexOf('.') + 1)).equals(List.of("jpg", "png"))
                && pics.all(p -> p.str("file").startsWith("media/images/ideas/")));
        String pic0 = pics.get(0).str("id"), pic1 = pics.get(1).str("id");
        Path file0 = ctx.data.resolve(pics.get(0).str("file"));
        check(Media.imageSize(file0).stream().mapToInt(x -> x).max().getAsInt() == 1600);
        eq(Media.imageSize(ctx.data.resolve(pics.get(1).str("file"))), List.of(500, 500), "small pictures must not be enlarged");
        Http.Res body = Http.call("GET", "/user-data/" + pics.get(1).str("file"));
        check(body.status() == 200 && PicturesTests.startsWith(body, 0x89, 'P', 'N', 'G'));
        check(Calls.upload(images, "nope".getBytes(StandardCharsets.UTF_8), "x.jpg").status() == 400);
        b = ok(images + "/" + pic0, JsonValue.obj("caption", "colour mood"));
        eq(b.get("images").get(0).get("caption"), "colour mood");
        b = Api.delete(images + "/" + pic0);
        check(b.get("images").size() == 1 && !Files.exists(file0));
        // (code review 2026-12-08 #6) it went to Recently deleted, and restoring it puts it back in the idea (caption and all)
        JsonValue it = Calls.binItem(x -> x.str("kind").equals("idea-picture") && x.get("meta").get("idea").is(bid));
        check(it.get("files").is(JsonValue.arr(pics.get(0).str("file"))) && it.get("meta").get("picture").str("caption").equals("colour mood") && it.str("name").contains("colour mood"), it);
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(it.str("id"))));
        JsonValue back = state().get("ideas").byId(bid);
        check(back.get("images").strs("id").equals(List.of(pic1, pic0)) && back.get("images").get(1).str("caption").equals("colour mood") && Files.exists(file0), back.get("images"));
        b = Api.delete(images + "/" + pic0);   // and off again, for what follows
        check(b.get("images").size() == 1 && !Files.exists(file0));
        toVideo(ctx, a, b);
    }

    /** Formatted notes: the plain copy is worked out when only html is sent; plain text replaces formatting. */
    private static void formattedNotes() {
        JsonValue h = ok("/api/ideas", JsonValue.obj("title", "Fonts", "html", "<div><span style=\"font-family: Georgia\">Big</span> <b>idea</b></div><ul><li>one</li><li>two &amp; three</li></ul>"));
        check(h.str("html").startsWith("<div>") && h.str("text").equals("Big idea\n• one\n• two & three"), h.str("text"));
        String one = "/api/ideas/" + h.str("id");
        JsonValue h2 = ok(one, JsonValue.obj("html", "<script>evil()</script><style>p{}</style>safe <b>text</b>"));
        check(h2.str("text").equals("safe text"), h2.str("text"));
        h = ok(one, JsonValue.obj("text", "just words"));
        check(!h.has("html") && h.str("text").equals("just words"));
        Api.delete(one);
        check(Calls.post("/api/ideas", JsonValue.obj("title", "x", "html", "a".repeat(300_001))) == 400);
        check(Calls.post("/api/ideas", JsonValue.obj("title", "x", "color", "pink")) == 400);
        check(Calls.post("/api/ideas", JsonValue.obj("title", "x", "project_id", "nope")) == 400);
    }

    private static void toVideo(TestContext ctx, JsonValue a, JsonValue b) {
        String bid = b.str("id"), aid = a.str("id");
        // edit and pin; pinned ideas come first
        ok("/api/ideas/" + bid, JsonValue.obj("title", "Snow leopard series", "text", "Three parts: hunt, cubs, winter.", "pinned", true));
        List<String> order = state().get("ideas").strs("id");
        check(order.indexOf(bid) >= 0 && order.indexOf(aid) >= 0 && order.indexOf(bid) < order.indexOf(aid));
        // turn into a script-only video
        check(Calls.post("/api/ideas/" + aid + "/to-video", JsonValue.obj()) == 400);   // no project chosen, none linked
        JsonValue r = ok("/api/ideas/" + bid + "/to-video", JsonValue.obj("prompts", JsonValue.arr("cub in the snow")));
        check(r.str("phase").equals("script") && r.str("project_id").equals("cinematic-nature") && r.str("title").equals("Snow leopard series"));
        check(r.str("script").equals("Scene 1\nVisual: cub in the snow\n\n# Notes\nThree parts: hunt, cubs, winter.") && r.get("clips").strs("prompt").equals(List.of("cub in the snow")));
        eq(state().get("ideas").byId(bid).get("videos"), JsonValue.arr(r.str("id")));
        Api.delete("/api/reels/" + r.str("id"));
        // delete removes the idea's file and pictures
        Path left = ctx.data.resolve(b.get("images").get(0).str("file"));
        Api.delete("/api/ideas/" + bid);
        check(!Files.exists(left) && !Files.exists(ctx.data.resolve("work/ideas/" + bid + ".json")));
        check(Calls.post("/api/ideas/" + bid, JsonValue.obj("title", "x")) == 404);
        Api.delete("/api/ideas/" + aid);
    }
}
