package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeLottie;

import java.nio.file.Files;
import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: lottie. */
final class LottieTests {
    private LottieTests() {}

    /** The names a search with these extra words in its address gives. */
    private static List<String> names(String q) { return get("/api/lottie/search?q=x&" + q).get("results").strs("name"); }

    private static JsonValue lastAsked() { return FakeLottie.SEEN.get(FakeLottie.SEEN.size() - 1).get("variables"); }

    /**
     * LottieFiles: search leaves out user-interface animations, brands and big files unless asked; save keeps a still
     * picture plus the animation file (served only from images/lottie/), with licence and credit; refused when its pictures
     * are kept outside it; the image index lists it as an animation; deleting it takes both files to Recently deleted.
     */
    static void lottie(TestContext ctx) {
        check(Calls.getStatus("/api/lottie/search?q=") == 400);
        JsonValue d = get("/api/lottie/search?q=tiger");
        check(d.get("results").strs("name").equals(List.of("Cute tiger", "Outside pictures owl")) && d.num("hidden") == 3 && d.get("next").is("YXJyYXk6NA=="), d);
        JsonValue t = d.get("results").get(0);
        check(t.str("license").equals("lottie") && t.str("license_name").equals("Lottie Simple License") && t.str("credit").contains("by Ana Painter")
                && t.str("credit").contains("via LottieFiles") && t.truthy("safe"), t);
        eq(lastAsked().get("q"), "tiger");
        // worked out by the studio: the largest file, the smoothest, one animator's
        eq(names("maxkb=8"), List.of("Outside pictures owl"));   // 7 KB kept, the 9 KB tiger left out
        check(names("minfps=60").equals(List.of()) && names("minfps=24").equals(List.of("Cute tiger", "Outside pictures owl")));
        check(names("creator=ana").equals(List.of("Cute tiger", "Outside pictures owl")) && names("creator=bob").equals(List.of()));
        check(t.str("creator_username").equals("ana"), t);
        for (String bad : List.of("maxkb=big", "creator=" + Text.quote("a b")))
            check(Calls.getStatus("/api/lottie/search?q=x&" + bad) == 400, bad);
        check(names("ui=1").contains("Loading spinner") && !names("ui=1").contains("Mickey dance"));
        JsonValue mk = get("/api/lottie/search?q=x&brands=1").get("results").find(x -> x.str("name").equals("Mickey dance"));
        check(mk.get("safe").isFalse() && mk.str("warning").contains("brand"), mk);
        eq(names("sort=downloads&ui=1&brands=1"), List.of("Outside pictures owl", "Mickey dance", "Loading spinner", "Cute tiger"));   // the 5 MB one never
        get("/api/lottie/search?q=x&after=YXJyYXk6NA==");
        eq(lastAsked().get("after"), "YXJyYXk6NA==");
        for (JsonValue bad : JsonValue.arr(JsonValue.obj(), JsonValue.obj("id", 3), JsonValue.obj("id", 5), JsonValue.obj("id", 99), JsonValue.obj("id", 1, "tags", JsonValue.arr("x".repeat(31))))) {
            int st = Calls.post("/api/lottie/save", bad);
            check(st == 400 || st == 404, bad);
        }
        saving(ctx);
    }

    private static void saving(TestContext ctx) {
        JsonValue im = ok("/api/lottie/save", JsonValue.obj("id", 1, "tags", "thing, animal")).get("image");
        check(im.str("kind").equals("lottie") && im.get("tags").is(JsonValue.arr("thing", "animal", "animated")) && im.str("source").equals("lottiefiles") && im.str("file").endsWith(".png"), im);
        check(im.str("lottie").startsWith("media/images/lottie/") && im.str("lottie_url").equals("user-data/" + im.str("lottie"))
                && im.get("lottie_info").get("seconds").is(2.0) && im.str("license_name").equals("Lottie Simple License"), im);
        check(Files.isRegularFile(ctx.data.resolve(im.str("lottie"))) && Files.isRegularFile(ctx.data.resolve(im.str("file"))));
        check(ok("/api/lottie/save", JsonValue.obj("id", 1)).get("existing").isTrue());
        JsonValue br = ok("/api/lottie/save", JsonValue.obj("id", 3, "allow", true)).get("image");
        check(br.truthy("license_warning"), br);
        Http.Res file = Http.call("GET", "/" + Text.quote(im.str("lottie_url")));
        check(file.status() == 200 && file.json().get("fr").is(30), file);
        check(Calls.getStatus("/user-data/media/image-index.json") == 403);   // other JSON is never served
        JsonValue idx = Text.json(ctx.data.resolve("media/image-index.json")).get("images").byId(im.str("id"));
        check(idx.str("kind").equals("lottie") && idx.get("lottie").is(im.str("lottie")), idx);
        Api.delete("/api/images/" + im.str("id"));
        check(!Files.exists(ctx.data.resolve(im.str("lottie"))));
        JsonValue item = Calls.binItem(x -> x.get("meta").opt("id").is(im.str("id")));
        check(item.get("files").any(f -> f.str().endsWith(".json") && f.str().contains("lottie")), item);
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(item.str("id"))));
        check(Files.isRegularFile(ctx.data.resolve(im.str("lottie"))) && state().get("images").any(x -> x.str("id").equals(im.str("id")) && x.str("kind").equals("lottie")));
        for (JsonValue x : List.of(im, br)) Api.delete("/api/images/" + x.str("id"));
    }
}
