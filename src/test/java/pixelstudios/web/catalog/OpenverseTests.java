package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeOpenverse;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: openverse. */
final class OpenverseTests {
    private OpenverseTests() {}

    private static final String FLUTE = "aaaaaaaa-1111-2222-3333-444444444444";

    private static String last() { return FakeOpenverse.SEEN.get(FakeOpenverse.SEEN.size() - 1); }

    /**
     * Openverse: searching (safe licences by default), saving into Connections → Audio with licence and credit, once;
     * a licence with limits only when allowed; and audio and pictures as template settings.
     */
    static void openverse(TestContext ctx) {
        searching();
        pictures();
        audio(ctx);
    }

    private static void searching() {
        check(Calls.getStatus("/api/openverse/search?q=") == 400);
        JsonValue d = get("/api/openverse/search?q=flute&category=music");
        check(d.get("results").strs("title").equals(List.of("Calm Flute")) && d.get("results").get(0).truthy("safe") && d.get("results").get(0).get("duration").is(2.0), d);
        List<String> seen = List.copyOf(FakeOpenverse.SEEN);
        check(seen.stream().anyMatch(u -> u.contains("license=cc0,pdm,by") && u.contains("category=music")), seen);
        get("/api/openverse/search?q=flute&source=jamendo,ccmixter&extension=mp3&license_type=commercial,modification");
        check(last().contains("source=jamendo%2Cccmixter") && last().contains("extension=mp3") && last().contains("license_type=commercial,modification"), last());
        check(last().contains("extension=mp3,mp32"));   // Jamendo's MP3s are "mp32" on Openverse
        get("/api/openverse/search?q=whoosh&category=sound_effect&source=freesound");
        check(!last().contains("category=") && last().contains("source=freesound"), last());   // Freesound has no categories there
        for (String[] pair : new String[][] {{"short", "length=shortest"}, {"medium", "length=short"}, {"long", "length=medium,long"}}) {   // Openverse's own groups (2026-12-01)
            String ours = pair[0], theirs = pair[1];
            get("/api/openverse/search?q=rain&source=freesound&length=" + ours);
            check(last().contains(theirs) && (!ours.equals("short") || !(last() + "&").contains("length=short&")), ours, last());
        }
        for (String bad : List.of("source=" + Text.quote("a b"), "license_type=free", "extension=" + Text.quote("m p3")))
            check(Calls.getStatus("/api/openverse/search?q=flute&" + bad) == 400, bad);
    }

    /** Pictures: searched with their own filters, saved into your images with licence, credit and tags. */
    private static void pictures() {
        JsonValue d = get("/api/openverse/images/search?q=planet&category=illustration&aspect_ratio=tall&size=large&extension=png");
        String u = last();
        check(u.startsWith("/v1/images/?") && List.of("category=illustration", "aspect_ratio=tall", "size=large", "license=cc0,pdm,by", "mature=false").stream().allMatch(u::contains), u);
        JsonValue pic = d.get("results").get(0);
        check(pic.get("width").is(1080) && pic.get("height").is(1920) && pic.get("tags").contains(JsonValue.obj("name", "blue", "accuracy", 0.91)) && pic.truthy("safe"), pic);
        JsonValue im = ok("/api/openverse/images/save", JsonValue.obj("id", pic.str("id"), "tags", "planet, place"));
        JsonValue i = im.get("image");
        check(!im.truthy("existing") && i.str("license").equals("by") && i.str("source").equals("openverse") && !i.get("tags").contains("openverse")
                && i.get("tags").contains("planet") && i.str("credit").contains("Pic Maker"), im);
        check(ok("/api/openverse/images/save", JsonValue.obj("id", pic.str("id"))).truthy("existing"));
        check(Calls.post("/api/openverse/images/save", JsonValue.obj("id", "../x")) == 400);
        eq(get("/api/openverse/related?kind=images&id=" + pic.str("id")).get("results").get(0).get("id"), pic.str("id"));
        eq(get("/api/openverse/related?kind=audio&id=" + FLUTE).get("results").get(0).get("title"), "Calm Flute");
        Api.delete("/api/images/" + i.str("id"));
    }

    private static void audio(TestContext ctx) {
        JsonValue d = get("/api/openverse/search?q=flute&all=1");
        JsonValue nc = d.get("results").find(x -> x.str("license").equals("by-nc"));
        check(!nc.truthy("safe") && nc.str("warning").contains("Non-commercial"));
        check(Calls.post("/api/openverse/save", JsonValue.obj("id", "../../etc")) == 400);
        check(Calls.post("/api/openverse/save", JsonValue.obj("id", nc.str("id"))) == 400);   // limits: only when allowed
        JsonValue a = ok("/api/openverse/save", JsonValue.obj("id", FLUTE));
        JsonValue au = a.get("audio");
        check(au.opt("tags").is(JsonValue.arr()) && au.str("source").equals("openverse"), au);   // where it came from is its source, not a tag
        check(!a.truthy("existing") && au.str("license").equals("by") && au.str("source").equals("openverse") && au.str("credit").contains("Test Artist") && au.dbl("duration") > 1.5, au);
        check(Calls.getStatus("/" + Text.quote(au.str("url"))) == 200);
        check(ok("/api/openverse/save", JsonValue.obj("id", FLUTE)).truthy("existing"));   // once only
        JsonValue b = ok("/api/openverse/save", JsonValue.obj("id", nc.str("id"), "allow", true, "kind", "effect")).get("audio");
        check(b.str("kind").equals("effect") && b.str("license_warning").contains("Non-commercial"));
        check(au.str("file").endsWith(".mp3"));   // Openverse called it "mp32"
        JsonValue c = ok("/api/openverse/save", JsonValue.obj("id", "cccccccc-1111-2222-3333-444444444444")).get("audio");   // an AIFF: made into an MP3
        check(c.str("file").endsWith(".mp3") && c.dbl("duration") > 1.5 && c.str("license").equals("cc0"), c);
        Api.delete("/api/audio/" + c.str("id"));
        check(state().get("audio").filter(x -> x.truthy("openverse_id")).size() == 2);
        inTemplates(ctx, au, b);
    }

    /** A template's Sound block plays one of your tracks; a background shows one of your pictures. */
    private static void inTemplates(TestContext ctx, JsonValue au, JsonValue b) {
        Path pic = ctx.tmp().resolve("bgpic.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=purple:s=90x160", "-frames:v", "1", pic);
        Http.Res up = Calls.upload("/api/images/upload?name=Backdrop", Text.bytes(pic), "bgpic.png");
        check(up.status() == 200, up);
        JsonValue im = up.json();
        check(Calls.post("/api/templates", JsonValue.obj("from", "story-card", "name", "Bad track", "settings", JsonValue.obj("sound", JsonValue.obj("track", "aud-nope")))) == 400);
        check(Calls.post("/api/templates", JsonValue.obj("from", "story-card", "name", "Bad pic", "settings", JsonValue.obj("background", JsonValue.obj("picture", "img-nope")))) == 400);
        JsonValue t = ok("/api/templates", JsonValue.obj("from", "story-card", "name", "With my media", "settings",
                JsonValue.obj("sound", JsonValue.obj("track", au.str("id")), "background", JsonValue.obj("picture", im.str("id")))));
        check(t.get("settings").get("sound").str("track").equals(au.str("id")) && t.get("settings").get("background").str("picture").equals(im.str("id")));
        Api.delete("/api/templates/" + t.str("id"));
        for (JsonValue x : List.of(au, b)) Api.delete("/api/audio/" + x.str("id"));
        Api.delete("/api/images/" + im.str("id"));
        check(state().get("sites").any(s -> s.str("id").equals("openverse") && s.str("kind").equals("audio") && !s.opt("limit").opt("count").truthy()));
    }
}
