package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: media_details (background removal, scores and the rest is in MediaSitesChecks). */
final class MediaDetailsTests {
    private MediaDetailsTests() {}

    /**
     * Catalog details for pictures, sounds and videos: description, source, aliases (a search saved from adds one; old
     * source tags taken off); Remove background (a local model at once, a website waited for or added by hand) kept as a
     * hidden picture; Accuracy score (a local scorer, or a website's pasted answer); sample instructions; the agents guide.
     */
    static void mediaDetails(TestContext ctx) {
        Path pic = ctx.tmp().resolve("md.jpg");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=green:s=200x150", "-frames:v", "1", pic);
        JsonValue im = Api.okRaw("/api/images/upload?name=Green%20field", pic);
        String iid = im.str("id"), one = "/api/images/" + iid;
        scriptsSendDetails(pic, iid);
        // (2026-12-12) several tags picked in the filter go with an upload as the page sends them ("a, b"); 13 are refused
        JsonValue tagged = Api.okRaw("/api/images/upload?name=Two%20tags&tags=" + java.net.URLEncoder.encode("night, Old Town", java.nio.charset.StandardCharsets.UTF_8), pic);
        check(tagged.get("tags").is(JsonValue.arr("night", "old town")), tagged);
        check(Calls.upload("/api/images/upload?name=Many&tags=" + String.join(",", IntStream.range(0, 13).mapToObj(i -> "t" + i).toList()), Text.bytes(pic), "m.jpg").status() == 400);
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("description", "x".repeat(2001)), JsonValue.obj("aliases", JsonValue.arr("y".repeat(101))),
                JsonValue.obj("aliases", IntStream.range(0, 31).mapToObj(i -> "a" + i).toList()), JsonValue.obj("source", "z".repeat(121))))
            check(Calls.post(one, bad) == 400, bad);
        JsonValue d = ok(one, JsonValue.obj("description", "A plain green field", "source", "my camera", "aliases", "meadow, grass\nMeadow"));
        check(d.str("description").equals("A plain green field") && d.str("source").equals("my camera") && d.get("aliases").is(JsonValue.arr("meadow", "grass")), d);
        Path beep = ctx.tmp().resolve("ov.mp3");
        JsonValue au = Files.exists(beep) ? Api.okRaw("/api/audio/upload?name=Beep", beep) : null;
        if (au != null)
            eq(ok("/api/audio/" + au.str("id"), JsonValue.obj("description", "a beep", "aliases", JsonValue.arr("tone"))).get("aliases"), JsonValue.arr("tone"));
        JsonValue vid = Api.okRaw("/api/videos/upload?name=Clip&quality=360", ctx.wide);
        eq(ok("/api/videos/" + vid.str("id"), JsonValue.obj("description", "test bars", "aliases", JsonValue.arr("bars"))).get("description"), "test bars");
        // a search it was saved from becomes an alias; the source is a field, not a tag
        JsonValue sv = ok("/api/commons/save", JsonValue.obj("title", "File:Moon drawing.svg", "q", "full moon")).get("image");
        check(sv.get("aliases").is(JsonValue.arr("full moon")) && sv.str("source").equals("commons") && !sv.get("tags").contains("wikimedia commons"), sv);
        JsonValue idx = Text.json(ctx.data.resolve("media/image-index.json"));
        eq(idx.get("images").byId(sv.str("id")).get("aliases"), JsonValue.arr("full moon"));
        JsonValue base = StandInModels.base(ctx, "stand-in-md");
        JsonValue[] models = MediaModelChecks.removeAndScore(ctx, base, im, vid);
        StandInModels.stopAndRemove(models);
        MediaModelChecks.whatTheyWorkOn(base, iid);
        // hidden: pictures, sounds and videos alike
        List<String[]> items = new ArrayList<>(List.of(new String[] {"images", iid}, new String[] {"videos", vid.str("id")}));
        if (au != null) items.add(new String[] {"audio", au.str("id")});
        for (String[] item : items) {
            String path = "/api/" + item[0] + "/" + item[1];
            check(ok(path, JsonValue.obj("hidden", true)).get("hidden").isTrue());
            check(!ok(path, JsonValue.obj("hidden", false)).has("hidden"));
        }
        samplesAndGuide();
    }

    /** Sample instructions and the agents guide (the agents/ folder, main.md first). */
    private static void samplesAndGuide() {
        JsonValue smp = get("/api/instructions/samples").get("samples");
        check(smp.size() >= 20 && smp.all(x -> x.truthy("title") && x.truthy("text") && x.truthy("group")), smp.list().subList(0, Math.min(2, smp.size())));
        JsonValue first = smp.get(0);
        ok("/api/instructions", JsonValue.obj("title", first.str("title"), "text", first.str("text"), "group", first.str("group"), "by", "sample"));
        check(get("/api/instructions/samples").get("samples").find(x -> x.str("title").equals(first.str("title"))).get("have").isTrue());
        JsonValue g = get("/api/docs/agents");
        List<String> files = g.get("files").strs();
        check(files.subList(0, Math.min(3, files.size())).equals(List.of("main.md", "user-instructions.md", "rules.md"))
                && g.str("text").startsWith("# Pixel Studios: guide for AI agents (start here)"), g.get("files"));
        check(files.contains("sample-user-instructions.md") && g.str("text").contains("## Rules"));
    }

    /** (2026-12-28) A script or an agent (no Origin, unlike the page) can't add to the Catalog without details; what it sends is kept. */
    private static void scriptsSendDetails(Path pic, String iid) {
        java.util.Map<String, String> script = java.util.Map.of("Origin", "", "X-Filename", "lift_dl.jpg");
        byte[] file = Text.bytes(pic);
        for (String path : List.of("/api/images/upload?name=lift_dl", "/api/audio/upload?name=Ding&tags=sfx", "/api/videos/upload?name=Clip", "/api/images/" + iid + "/variants/upload?name=Dark")) {
            testsupport.helpers.Http.Res r = testsupport.helpers.Http.raw("POST", path, file, script);
            check(r.status() == 400 && r.error().startsWith("Not added: ") && r.error().contains("finds the item"), path, r);
        }
        check(testsupport.helpers.Http.call("POST", "/api/images/code", JsonValue.obj("name", "Dot", "svg", "<svg/>"), java.util.Map.of("Origin", "")).status() == 400, "code too");
        String details = "name=" + enc("Plain green wall") + "&description=" + enc("A flat green wall, full frame, to put words or people in front of.") + "&tags=" + enc("place,background,green,plain") + "&aliases=" + enc("green screen");
        JsonValue kept = testsupport.helpers.Http.raw("POST", "/api/images/upload?" + details, file, script).json();
        check(kept.str("description").startsWith("A flat green wall") && kept.get("aliases").is(JsonValue.arr("green screen")), kept);
        testsupport.helpers.Http.Res again = testsupport.helpers.Http.raw("POST", "/api/images/upload?" + details, file, script);
        check(again.status() == 400 && again.error().contains("already has this very description"), "the same text on two items", again);
    }

    private static String enc(String s) { return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8); }
}
