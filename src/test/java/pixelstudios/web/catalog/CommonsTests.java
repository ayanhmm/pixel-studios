package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeCommons;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: commons, transparency. */
final class CommonsTests {
    private CommonsTests() {}

    private static Set<String> titles(JsonValue search) { return Set.copyOf(search.get("results").strs("title")); }

    /** The titles a search with these extra words in its address gives, sorted. */
    private static List<String> names(String q) {
        return get("/api/commons/search?q=x&type=any&" + q).get("results").strs("title").stream().sorted().toList();
    }

    /** Python's unquote_plus of the last address Commons was asked. */
    private static String lastSent() {
        return URLDecoder.decode(FakeCommons.SEEN.get(FakeCommons.SEEN.size() - 1), StandardCharsets.UTF_8);
    }

    private static JsonValue index(TestContext ctx) { return Text.json(ctx.data.resolve("media/image-index.json")); }

    /**
     * Wikimedia Commons: search by kind of file and shape, only free-to-use licences (share-alike only when asked),
     * save an SVG as its cleaned code and a picture as a picture, with licence and credit; the image index lists them.
     */
    static void commons(TestContext ctx) {
        check(Calls.getStatus("/api/commons/search?q=") == 400);
        JsonValue d = get("/api/commons/search?q=moon&type=svg");
        check(d.get("results").strs("title").equals(List.of("File:Moon drawing.svg")) && d.num("hidden") == 3 && d.get("next").is(40), d);   // BY-SA, GFDL and a trademarked logo left out
        List<String> seen = List.copyOf(FakeCommons.SEEN);
        check(seen.stream().anyMatch(u -> u.contains("filemime%3Aimage%2Fsvg%2Bxml") || Text.unquote(u).contains("filemime:image/svg+xml")), seen.get(seen.size() - 1));
        d = get("/api/commons/search?q=moon&type=svg&sa=1");
        check(titles(d).equals(Set.of("File:Moon drawing.svg", "File:Share tree.svg")) && d.get("results").find(x -> x.str("license").equals("by-sa")).get("safe").isFalse());
        FakeCommons.FILES.put("File:Old ROCKET logo.png", new FakeCommons.F("cc0", "CC0", "image/png", 300, 400, "rocket.png"));   // a logo Commons didn't mark
        check(!get("/api/commons/search?q=rocket&type=png").get("results").any(x -> x.str("title").contains("logo")));   // hidden unless asked
        JsonValue lg = get("/api/commons/search?q=rocket&type=png&sa=1").get("results").find(x -> x.str("title").contains("logo"));
        check(lg.get("safe").isFalse() && lg.str("warning").contains("logo"), lg);
        check(Calls.post("/api/commons/save", JsonValue.obj("title", "File:Old ROCKET logo.png")) == 400);   // asks first
        FakeCommons.FILES.remove("File:Old ROCKET logo.png");
        // the licence filter: no credit needed, one licence, or all with share-alike
        eq(names("license=nocredit"), List.of("File:Moon drawing.svg", "File:Wide sea.jpg"));
        check(names("license=by").equals(List.of("File:Red rocket.png")) && names("license=by-sa").equals(List.of("File:Share tree.svg")) && names("license=pd").equals(List.of("File:Wide sea.jpg")));
        check(names("license=all").contains("File:Share tree.svg") && !names("license=free").contains("File:Share tree.svg"));
        // the narrower filters go to Commons' own search as its words (quality, size, category, depicts, words left out)
        d = get("/api/commons/search?q=moon&type=svg&quality=quality&minh=1900&cat=Moon%20drawings&depicts=q146&plain=1&not=clipart");
        String sent = lastSent();
        for (String w : List.of("incategory:Quality_images", "fileh:>1899", "incategory:\"Moon_drawings\"", "haswbstatement:P180=Q146", "-diagram", "-logo", "-clipart"))
            check(sent.contains(w), w, sent);
        check(d.get("searched").contains("fileh:>1899") && d.str("note").equals(""));
        d = get("/api/commons/search?q=moon&type=svg&cat=Astronomy&deep=1");   // too big a tree: the category alone
        check(lastSent().contains("incategory:\"Astronomy\"") && d.str("note").contains("too many"), d.get("note"));
        for (String bad : List.of("minh=tall", "depicts=cat", "cat=" + Text.quote("a|b"), "not=" + Text.quote("two words")))
            check(Calls.getStatus("/api/commons/search?q=moon&" + bad) == 400, bad);
        eq(get("/api/commons/depicts?q=cat").get("results").get(0).get("id"), "Q146");
        check(d.get("results").get(0).has("categories") && d.get("results").get(0).has("description"));
        d = get("/api/commons/search?q=x&type=any&shape=wide");
        eq(d.get("results").strs("title"), List.of("File:Wide sea.jpg"), d);
        JsonValue m = get("/api/commons/search?q=moon&type=svg").get("results").get(0);
        check(m.str("license").equals("cc0") && m.str("creator").equals("Ana Painter") && m.str("credit").contains("via Wikimedia Commons"), m);
        saving(ctx);
    }

    private static void saving(TestContext ctx) {
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("title", "Moon.svg"), JsonValue.obj("title", "File:Gfdl thing.svg"), JsonValue.obj("title", "File:Share tree.svg"),
                JsonValue.obj("title", "File:Moon drawing.svg", "tags", JsonValue.arr("x".repeat(31)))))
            check(Calls.post("/api/commons/save", bad) == 400, bad);
        JsonValue sv = ok("/api/commons/save", JsonValue.obj("title", "File:Moon drawing.svg", "tags", "thing, space")).get("image");
        String text = Text.read(ctx.data.resolve(sv.str("file")));
        check(sv.str("kind").equals("svg") && sv.get("tags").is(JsonValue.arr("thing", "space")) && sv.str("license").equals("cc0") && sv.str("source").equals("commons")
                && !text.contains("<script") && !text.contains("onclick"), sv, text);
        check(ok("/api/commons/save", JsonValue.obj("title", "File:Moon drawing.svg")).get("existing").isTrue());
        JsonValue pic = ok("/api/commons/save", JsonValue.obj("title", "File:Red rocket.png")).get("image");
        check(pic.str("kind").equals("picture") && pic.str("file").endsWith(".png") && pic.str("license").equals("by") && pic.str("credit").contains("Ana Painter"), pic);
        JsonValue sa = ok("/api/commons/save", JsonValue.obj("title", "File:Share tree.svg", "allow", true)).get("image");
        check(sa.str("license").equals("by-sa") && sa.truthy("license_warning"), sa);
        JsonValue idx = index(ctx);
        JsonValue all = idx.get("images");
        check(idx.num("count") == all.size() && all.strs("id").contains(sv.str("id")) && all.byId(sv.str("id")).str("kind").equals("svg")
                && all.byId(pic.str("id")).str("license").equals("by") && all.byId(sv.str("id")).str("url").startsWith("/user-data/"), idx);
        for (JsonValue x : List.of(sv, pic, sa)) Api.delete("/api/images/" + x.str("id"));
        check(!index(ctx).get("images").strs("id").contains(sv.str("id")));
    }

    /**
     * No background (for props): search results marked transparent true | false | null; transparent=1 checks them
     * and keeps only the background-less ones; checks are kept; saved pictures record it.
     */
    static void transparency(TestContext ctx) {
        JsonValue d = get("/api/commons/search?q=thing&type=any&logos=1");
        JsonValue by = transparentByTitle(d);
        check(by.get("File:Moon drawing.svg").isTrue() && by.get("File:Wide sea.jpg").isFalse() && by.get("File:Red rocket.png").isNull(), by);   // unknown until checked
        d = get("/api/commons/search?q=thing&type=any&logos=1&transparent=1");
        check(d.truthy("results") && d.get("results").all(x -> x.get("transparent").isTrue()) && !titles(d).contains("File:Red rocket.png"), d.get("results"));
        check(d.num("hidden") >= 2 && d.str("note").contains("with a background"), d);
        d = get("/api/commons/search?q=thing&type=any&logos=1");
        check(transparentByTitle(d).get("File:Red rocket.png").isFalse());   // the check was kept
        check(Text.json(ctx.data.resolve("media/transparency.json")).get("commons:File:Red rocket.png").isFalse());
        JsonValue o = get("/api/openverse/images/search?q=planet&transparent=1");
        check(o.get("results").is(JsonValue.arr()) && o.num("hidden") == 1, o);
        // saved pictures record it
        Path clear = ctx.tmp().resolve("clear.png"), solid = ctx.tmp().resolve("solid.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=black@0.0:s=100x100,format=rgba", "-vf", "drawbox=x=30:y=30:w=40:h=40:color=red@1:t=fill", "-frames:v", "1", clear);
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=100x100", "-frames:v", "1", solid);
        Path cwebp = ctx.tmp().resolve("clear.webp");   // a WebP without a background stays without one (kept as a PNG, not a JPEG)
        Media.ffmpeg("-i", clear, "-c:v", "libwebp", "-lossless", "1", cwebp);
        JsonValue w = Api.okRaw("/api/images/upload?name=Clear%20webp", cwebp);
        check(w.str("file").endsWith(".png") && w.get("transparent").isTrue(), w);
        Api.delete("/api/images/" + w.str("id"));
        JsonValue a = Api.okRaw("/api/images/upload?name=Clear%20prop", clear);
        JsonValue b = Api.okRaw("/api/images/upload?name=Solid%20pic", solid);
        JsonValue imgs = state().get("images");
        check(imgs.byId(a.str("id")).get("transparent").isTrue() && imgs.byId(b.str("id")).get("transparent").isFalse(), imgs.byId(a.str("id")), imgs.byId(b.str("id")));
        Api.waitFor(() -> index(ctx).get("images").strs("id").contains(a.str("id")), "the image index", 20);   // written a moment after a change
        check(index(ctx).get("images").byId(a.str("id")).get("transparent").isTrue());
        for (JsonValue x : List.of(a, b)) Api.delete("/api/images/" + x.str("id"));
    }

    /** {title: transparent} of a search's results. */
    private static JsonValue transparentByTitle(JsonValue search) {
        JsonValue out = JsonValue.obj();
        for (JsonValue x : search.get("results")) out.put(x.str("title"), x.get("transparent"));
        return out;
    }
}
