package addontests.filmeditor;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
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
    static void filmEditorTracks(Ctx ctx) {
        J p = ok("/api/projects", J.obj("name", "TEST fe tracks", "topic", "t", "site", "kling", "format", "vertical"));
        J r = Api.newReel(p.str("id"), "TEST fe tracks v", List.of("a"));
        String rid = r.str("id");
        try {
            tracks(ctx, r);
        } finally {
            Http.call("DELETE", "/api/reels/" + rid);
            Http.call("DELETE", "/api/projects/" + p.str("id"));
        }
    }

    private static void tracks(Ctx ctx, J r) {
        String editor = "/api/film-editor/reel/" + r.str("id");
        Api.importAndWait(r, 0, ctx.tall);
        J doc = Api.get(editor).get("doc");
        Map<String, J> tr = Support.by(doc.get("tracks"), "id");
        for (J bad : List.of(J.obj("id", "a3", "volume", 250), J.obj("id", "a3", "opacity", 50), J.obj("id", "v2", "color", "beige"), J.obj("id", "v2", "size", "huge"), J.obj("id", "v2", "opacity", 120))) {
            J b = doc.copy();
            J t = b.get("tracks").byId(bad.str("id"));
            for (String k : bad.keys())
                if (!k.equals("id")) t.put(k, bad.get(k));
            Http.Res e = Support.post(editor, J.obj("doc", b));
            check(e.status() == 400, bad, e);
        }
        Path pic = AudioChecks.redPicture(ctx.tmp().resolve("fe-red2.png"));
        J im = Api.okRaw("/api/images/upload?name=FE%20red%20two", pic);
        String imid = (im.truthy("image") ? im.get("image") : im).str("id");
        Path tone = AudioChecks.tone(ctx.tmp().resolve("fe-tone2.wav"), "sine=f=600:duration=2");
        J a = Support.raw("/api/audio/upload?name=FE%20tone%20two", Text.bytes(tone), "fe-tone2.wav").json();
        String aid = (a.truthy("audio") ? a.get("audio") : a).str("id");
        for (J x : doc.get("items"))
            if (x.get("src").truthy("scene")) x.put("mute", true);
        tr.get("v1").put("hide", true);   // black under the picture
        tr.get("v2").put("opacity", 50).put("color", "blue").put("size", "big").put("sync", true);
        tr.get("a1").put("volume", 100);
        tr.get("a2").put("volume", 0);
        doc.get("items").add(J.obj("id", "it-red2", "track", "v2", "src", J.obj("image", imid), "name", "Red", "at", 0.2, "in", 0, "len", 2.0, "speed", 1, "volume", 100, "fade_in", 0, "fade_out", 0, "fit", "fill"));
        doc.get("items").add(J.obj("id", "it-tone2", "track", "a2", "src", J.obj("audio", aid), "name", "Tone", "at", 0.2, "in", 0, "len", 1.8, "speed", 1, "volume", 100, "fade_in", 0, "fade_out", 0));
        doc.put("items", doc.get("items").filter(x -> !x.str("track").equals("a1") || x.str("id").equals("it-tone2")));   // no voices
        doc.put("end_fade", 0);
        ok(editor, J.obj("doc", doc));
        Map<String, J> got = Support.by(Api.get(editor).get("doc").get("tracks"), "id");
        J v2 = got.get("v2");
        check(v2.opt("opacity").is(50) && v2.opt("color").is("blue") && v2.opt("size").is("big") && v2.opt("sync").isTrue(), v2);
        check(!got.get("a1").has("volume") && got.get("a2").opt("volume").is(0), got.get("a1"), got.get("a2"));
        J s1 = ok(editor + "/save", J.obj("name", "half")).get("save");
        Path out = ctx.data.resolve(s1.str("file"));
        int[] c = AudioChecks.pixel(out, 1.0, 0.5, 0.5);
        check(90 < c[0] && c[0] < 170 && c[1] < 40 && c[2] < 40, Arrays.toString(c));   // red at half over black
        double v = loudest(out, 0.4, 1.2);
        check(v < -60, v);   // the sound track at 0 %
        doc = Api.get(editor).get("doc");
        for (J t : doc.get("tracks")) t.remove("volume").remove("opacity");
        ok(editor, J.obj("doc", doc));
        J s2 = ok(editor + "/save", J.obj("name", "full")).get("save");
        Path out2 = ctx.data.resolve(s2.str("file"));
        int[] c2 = AudioChecks.pixel(out2, 1.0, 0.5, 0.5);
        check(c2[0] > 220 && c2[1] < 40, Arrays.toString(c2));   // the whole red
        v = loudest(out2, 0.4, 1.2);
        check(v > -40, v);   // heard (silence is below -60)
    }
}
