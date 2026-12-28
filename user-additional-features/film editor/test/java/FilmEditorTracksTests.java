package addontests.filmeditor;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Test group: film_editor_tracks. */
final class FilmEditorTracksTests {
    private FilmEditorTracksTests() {}

    private static double loudest(Path path, double from, double seconds) { return AudioChecks.loudness(path, "max", from, seconds, -999.0); }

    /**
     * 2026-12-08 (owner's track functions): a track's volume, opacity, colour, height and sync lock are checked and kept
     * (100 % left out, as before), and the export uses them: a video track at 50 % opacity draws its picture half
     * see-through, a sound track at 0 % is silent and at 100 % is heard.
     */
    static void filmEditorTracks(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST fe tracks", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = Api.newReel(p.str("id"), "TEST fe tracks v", List.of("a"));
        String rid = r.str("id");
        try {
            cardMusic(ctx, r);
            tracks(ctx, r);
        } finally {
            Http.call("DELETE", "/api/reels/" + rid);
            Http.call("DELETE", "/api/projects/" + p.str("id"));
        }
    }

    /** (2026-12-28) an Audio card's track comes in on the Music track, at its volume, lowered under the voice. */
    private static void cardMusic(TestContext ctx, JsonValue r) {
        String editor = "/api/film-editor/reel/" + r.str("id"), clip = "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(0).str("id");
        Api.importAndWait(r, 0, ctx.tall);
        JsonValue a = Support.raw("/api/audio/upload?kind=music&name=FE%20card", Text.bytes(AudioChecks.tone(ctx.tmp().resolve("fe-card.wav"), "sine=f=500:duration=1")), "fe-card.wav").json();
        String id = (a.truthy("audio") ? a.get("audio") : a).str("id");
        ok(clip, JsonValue.obj("template", "story-card", "template_settings", JsonValue.obj("sound", JsonValue.obj("track", id, "volume", 25))));
        JsonValue doc = Api.get(editor).get("doc");
        List<JsonValue> music = doc.get("items").filter(x -> x.str("track").equals("a3"));
        check(music.size() == 1 && music.get(0).get("src").str("audio").equals(id) && music.get(0).dbl("volume") == 25 && music.get(0).truthy("loop"), music);
        check(Support.by(doc.get("tracks"), "id").get("a3").truthy("duck"), doc.get("tracks"));
        ok(clip, JsonValue.obj("template_settings", JsonValue.obj()));
        Http.call("DELETE", "/api/audio/" + id);
    }

    private static void tracks(TestContext ctx, JsonValue r) {
        String editor = "/api/film-editor/reel/" + r.str("id");
        Api.importAndWait(r, 0, ctx.tall);
        JsonValue doc = Api.get(editor).get("doc");
        Map<String, JsonValue> tr = Support.by(doc.get("tracks"), "id");
        for (JsonValue bad : List.of(JsonValue.obj("id", "a3", "volume", 250), JsonValue.obj("id", "a3", "opacity", 50), JsonValue.obj("id", "v2", "color", "beige"), JsonValue.obj("id", "v2", "size", "huge"), JsonValue.obj("id", "v2", "opacity", 120))) {
            JsonValue b = doc.copy();
            JsonValue t = b.get("tracks").byId(bad.str("id"));
            for (String k : bad.keys())
                if (!k.equals("id")) t.put(k, bad.get(k));
            Http.Res e = Support.post(editor, JsonValue.obj("doc", b));
            check(e.status() == 400, bad, e);
        }
        Path pic = AudioChecks.redPicture(ctx.tmp().resolve("fe-red2.png"));
        JsonValue im = Api.okRaw("/api/images/upload?name=FE%20red%20two", pic);
        String imid = (im.truthy("image") ? im.get("image") : im).str("id");
        Path tone = AudioChecks.tone(ctx.tmp().resolve("fe-tone2.wav"), "sine=f=600:duration=2");
        JsonValue a = Support.raw("/api/audio/upload?name=FE%20tone%20two", Text.bytes(tone), "fe-tone2.wav").json();
        String aid = (a.truthy("audio") ? a.get("audio") : a).str("id");
        for (JsonValue x : doc.get("items"))
            if (x.get("src").truthy("scene")) x.put("mute", true);
        tr.get("v1").put("hide", true);   // black under the picture
        tr.get("v2").put("opacity", 50).put("color", "blue").put("size", "big").put("sync", true);
        tr.get("a1").put("volume", 100);
        tr.get("a2").put("volume", 0);
        doc.get("items").add(JsonValue.obj("id", "it-red2", "track", "v2", "src", JsonValue.obj("image", imid), "name", "Red", "at", 0.2, "in", 0, "len", 2.0, "speed", 1, "volume", 100, "fade_in", 0, "fade_out", 0, "fit", "fill"));
        doc.get("items").add(JsonValue.obj("id", "it-tone2", "track", "a2", "src", JsonValue.obj("audio", aid), "name", "Tone", "at", 0.2, "in", 0, "len", 1.8, "speed", 1, "volume", 100, "fade_in", 0, "fade_out", 0));
        doc.put("items", doc.get("items").filter(x -> !x.str("track").equals("a1") || x.str("id").equals("it-tone2")));   // no voices
        doc.put("end_fade", 0);
        ok(editor, JsonValue.obj("doc", doc));
        Map<String, JsonValue> got = Support.by(Api.get(editor).get("doc").get("tracks"), "id");
        JsonValue v2 = got.get("v2");
        check(v2.opt("opacity").is(50) && v2.opt("color").is("blue") && v2.opt("size").is("big") && v2.opt("sync").isTrue(), v2);
        check(!got.get("a1").has("volume") && got.get("a2").opt("volume").is(0), got.get("a1"), got.get("a2"));
        JsonValue s1 = ok(editor + "/save", JsonValue.obj("name", "half")).get("save");
        Path out = ctx.data.resolve(s1.str("file"));
        int[] c = AudioChecks.pixel(out, 1.0, 0.5, 0.5);
        check(90 < c[0] && c[0] < 170 && c[1] < 40 && c[2] < 40, Arrays.toString(c));   // red at half over black
        double v = loudest(out, 0.4, 1.2);
        check(v < -60, v);   // the sound track at 0 %
        doc = Api.get(editor).get("doc");
        for (JsonValue t : doc.get("tracks")) t.remove("volume").remove("opacity");
        ok(editor, JsonValue.obj("doc", doc));
        JsonValue s2 = ok(editor + "/save", JsonValue.obj("name", "full")).get("save");
        Path out2 = ctx.data.resolve(s2.str("file"));
        int[] c2 = AudioChecks.pixel(out2, 1.0, 0.5, 0.5);
        check(c2[0] > 220 && c2[1] < 40, Arrays.toString(c2));   // the whole red
        v = loudest(out2, 0.4, 1.2);
        check(v > -40, v);   // heard (silence is below -60)
    }
}
