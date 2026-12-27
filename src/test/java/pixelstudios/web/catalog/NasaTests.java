package pixelstudios.web.catalog;

import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.TestContext;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeNasa;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: nasa (NASA's Image and Video Library, an open API: pictures and videos). */
final class NasaTests {
    private NasaTests() {}

    private static boolean asked(String what) { return List.copyOf(FakeNasa.SEEN).stream().anyMatch(s -> s.contains(what)); }

    static void nasa(TestContext ctx) {
        pictures();
        videos(ctx);
        eq(state().get("config").str("nasa_site"), "https://images.nasa.gov");
    }

    /** Someone else's is left out unless asked for, and never called NASA's; the smallest copy that fills a screen is saved. */
    private static void pictures() {
        for (String bad : List.of("q=", "q=moon&from=69", "q=moon&to=soon")) check(Calls.getStatus("/api/nasa/pictures/search?" + bad) == 400, bad);
        JsonValue d = get("/api/nasa/pictures/search?q=nebula%20red&from=1999&page=2");
        eq(d.get("results").strs("id"), List.of(FakeNasa.NEBULA, FakeNasa.TIFF));   // "not copyrighted" and "courtesy of NASA" aren't marks
        check(d.num("hidden") == 1 && d.num("count") == 3 && asked("q=nebula%20red&media_type=image&page_size=30&page=2&year_start=1999"), d, FakeNasa.SEEN);
        JsonValue x = d.get("results").get(0);
        check(x.num("width") == 1920 && x.num("size") == 300_000 && x.str("url").endsWith("~large.jpg") && !x.str("url").contains("somewhere-else"), x);
        check(x.str("credit").contains("credit: NASA/JPL-Caltech, from the NASA Image and Video Library (https://images.nasa.gov/details/PIA14417)") && !x.str("description").contains("<"), x);
        check(d.get("results").get(1).str("url").endsWith("~medium.jpg") && d.get("results").get(1).str("credit").contains("credit: NASA/Ana Painter"), d);   // its original is a TIFF
        eq(get("/api/nasa/pictures/search?q=x&shape=tall").get("results").strs("id"), List.of(FakeNasa.TIFF));
        JsonValue all = get("/api/nasa/pictures/search?q=x&rights=all").get("results").byId(FakeNasa.COMET);
        check(all.get("safe").isFalse() && all.str("warning").contains("ESA/Rosetta") && !all.str("license").equals("nasa") && all.str("credit").contains("credit: its owner"), all);
        check(Calls.post("/api/nasa/pictures/save", JsonValue.obj("id", FakeNasa.COMET)) == 400);
        JsonValue comet = ok("/api/nasa/pictures/save", JsonValue.obj("id", FakeNasa.COMET, "allow", true)).get("image");
        check(comet.str("license_warning").contains("another owner"), comet);
        FakeNasa.SEEN.clear();
        JsonValue im = ok("/api/nasa/pictures/save", JsonValue.obj("id", FakeNasa.NEBULA, "tags", "place, space")).get("image");
        check(im.str("source").equals("nasa") && im.str("license").equals("nasa") && im.str("nasa_id").equals(FakeNasa.NEBULA) && im.get("tags").is(JsonValue.arr("place", "space")) && !im.truthy("license_warning"), im);
        check(asked("GET /image/PIA14417/PIA14417~large.jpg") && !asked("~orig"), FakeNasa.SEEN);
        check(ok("/api/nasa/pictures/save", JsonValue.obj("id", FakeNasa.NEBULA)).get("existing").isTrue());
        for (String bad : List.of("", "..", "gone")) check(Calls.post("/api/nasa/pictures/save", JsonValue.obj("id", bad)) == 400, bad);
        check(get("/api/nasa/pictures/search?q=zzz").get("results").size() == 0 && Calls.getStatus("/api/nasa/pictures/search?q=refused") == 502);
    }

    /** What a video weighs is told before it is saved; the smallest copy that will do is downloaded; it keeps no sound. */
    private static void videos(TestContext ctx) {
        JsonValue x = get("/api/nasa/videos/search?q=launch").get("results").get(0);
        check(x.str("id").equals(FakeNasa.LAUNCH) && x.get("safe").isTrue() && x.str("thumb").contains("/video/Launch%20Day%20%232/"), x);   // licensed music isn't kept, so it doesn't matter
        String id = Text.quote(FakeNasa.LAUNCH);
        JsonValue s = get("/api/nasa/videos/sizes?id=" + id);
        eq(s.get("sizes"), JsonValue.obj("original", 4_362_488_290L, "1080", 20_700_000, "720", 15_400_000, "480", 15_400_000, "360", 7_400_000));
        check(s.num("duration") == 30 && s.num("width") == 1920, s);
        check(Calls.getStatus("/api/nasa/videos/sizes?id=") == 400 && Calls.getStatus("/api/nasa/videos/sizes?id=gone") == 502);
        FakeNasa.SEEN.clear();
        JsonValue v = ok("/api/nasa/videos/save", JsonValue.obj("id", FakeNasa.LAUNCH, "quality", "360", "length", 2)).get("video");
        check(asked("GET /video/Launch%20Day%20%232/Launch%20Day%20%232~small.mp4") && !asked("~orig"), FakeNasa.SEEN);
        check(v.str("source").equals("nasa") && v.num("height") == 360 && Math.abs(v.dbl("duration") - 2) < 0.2 && v.str("credit").contains("credit: NASA,"), v);
        Path f = ctx.data.resolve(v.str("file"));
        check(Media.probe(f, "stream=codec_type").equals("video"), Media.probe(f, "stream=codec_type"));
        check(ok("/api/nasa/videos/save", JsonValue.obj("id", FakeNasa.LAUNCH, "quality", "360", "length", 2)).get("existing").isTrue());
        check(Calls.post("/api/nasa/videos/save", JsonValue.obj("id", FakeNasa.LAUNCH, "quality", "original")) == 400);   // 4 GB: refused by its size, not after downloading
        check(Calls.post("/api/nasa/videos/save", JsonValue.obj("id", FakeNasa.LAUNCH, "quality", "4k")) == 400);
    }
}
