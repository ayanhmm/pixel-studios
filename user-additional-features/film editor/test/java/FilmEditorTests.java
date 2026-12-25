package addontests.filmeditor;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: film_editor (the edit and its export; what comes after is in FilmEditorLaterChecks). */
final class FilmEditorTests {
    private FilmEditorTests() {}

    /** Mean loudness (dB) of a stretch of the export's sound. */
    private static double vol(Path path, double a, double b) { return AudioChecks.loudness(path, "mean", a, b - a, -200.0); }

    /** One stream's frames (0 the picture, 1 the sound), each as its checksum line (not the file's dates). */
    private static List<String> frames(Path path, String stream) {
        String out = Programs.run("ffmpeg", "-v", "error", "-i", path, "-f", "framemd5", "-").stdout();
        return out.lines().filter(l -> l.startsWith(stream + ",")).toList();
    }

    /**
     * Two exports of the same edit show and sound the same: the sound exactly, the same number of frames, and every frame
     * at 60 dB PSNR or closer. (2026-12-15, CI on Linux: x264's threads there leave a few frames off by a rounding step,
     * about 70 to 110 dB, which no eye can see; on a Mac the two are identical.)
     */
    private static void sameExport(TestContext ctx, Path a, Path b) {
        eq(frames(b, "1"), frames(a, "1"), "two exports of the same edit sound different");
        eq(frames(b, "0").size(), frames(a, "0").size(), "two exports of the same edit have different frame counts");
        Path stats = ctx.tmp().resolve("fe-psnr.txt");
        Programs.must("ffmpeg", "-v", "error", "-i", a, "-i", b, "-lavfi", "[0:v][1:v]psnr=stats_file=" + pixelstudios.videos.Media.filterPath(stats.toString()), "-f", "null", "-");
        double worst = Double.POSITIVE_INFINITY;
        for (String l : Text.read(stats).lines().toList()) {
            String v = l.replaceAll(".*psnr_avg:(\\S+).*", "$1");
            if (!v.equals("inf")) worst = Math.min(worst, Double.parseDouble(v));
        }
        check(worst >= 60, "two exports of the same edit look different: a frame at " + worst + " dB");
    }

    /**
     * 2026-12-08 (owner: a film editor add-on, post production from the Final video): its edit list round trip, checks,
     * an export where a voice runs past a scene's cut (heard after the cut), two exports the same, the edited video as
     * the Final video and back, Compile again, a scene changed after the edit, and its own projects of any files.
     * Later 2026-12-08: Overlay above the scenes, a new scene pointed out once, captions following the Final video, the
     * edit's files in a backup and in Recently deleted with the video.
     */
    static void filmEditor(TestContext ctx) {
        Path tone = AudioChecks.tone(ctx.tmp().resolve("fe-voice.wav"), "sine=f=880:duration=2.5");
        Http.Res au = Support.raw("/api/audio/upload?kind=voice&name=FE%20voice", Text.bytes(tone), "fe-voice.wav");
        check(au.status() == 200, au);
        String aid = (au.json().truthy("audio") ? au.json().get("audio") : au.json()).str("id");
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST film editor", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = Api.newReel(p.str("id"), "TEST film editor v", List.of("a", "b"));
        String rid = r.str("id");
        try {
            editAndExport(ctx, p.str("id"), r, aid);
        } finally {
            Http.call("DELETE", "/api/reels/" + rid);
            Http.call("DELETE", "/api/projects/" + p.str("id"));
        }
        FilmEditorOwnChecks.ownProjects(ctx);
    }

    private static void editAndExport(TestContext ctx, String project, JsonValue r, String aid) {
        String rid = r.str("id"), editor = "/api/film-editor/reel/" + rid;
        for (int i : new int[] {0, 1}) Api.importAndWait(r, i, ctx.tall);
        Api.built(r);
        String compiled = reel(rid).str("final");
        JsonValue d = Api.get(editor);
        check(!d.truthy("saved") && d.get("scenes").size() == 2, d);
        JsonValue doc = d.get("doc");
        List<JsonValue> scenes = doc.get("items").filter(x -> x.get("src").truthy("scene"));
        check(JsonValue.of(scenes.stream().map(x -> x.str("track")).toList()).is(List.of("v1", "v1")) && scenes.get(0).dbl("at") == 0
                && Math.abs(scenes.get(1).dbl("at") - scenes.get(0).dbl("len")) < 0.01, scenes);
        double cut = scenes.get(1).dbl("at");
        // the scenes' own sound off, and a voice from 1 s before the cut to 1 s after it
        for (JsonValue x : scenes) x.put("mute", true);
        doc.get("items").add(JsonValue.obj("id", "it-voice1", "track", "a1", "src", JsonValue.obj("audio", aid), "name", "Voice over the cut", "at", Support.round3(cut - 1),
                "in", 0, "len", 2.0, "speed", 1, "volume", 100, "fade_in", 0, "fade_out", 0));
        doc.put("end_fade", 0);
        // checks
        JsonValue bad = doc.copy();
        bad.get("items").get(-1).put("track", "v1");
        Http.Res e = Support.post(editor, JsonValue.obj("doc", bad));
        check(e.status() == 400 && e.error().contains("sound track"), e);
        bad = doc.copy();
        bad.get("items").get(-1).put("speed", 9);
        e = Support.post(editor, JsonValue.obj("doc", bad));
        check(e.status() == 400 && e.error().contains("speed"), e);
        bad = doc.copy();
        bad.get("items").get(-1).put("src", JsonValue.obj("media", "m-000000"));
        e = Support.post(editor, JsonValue.obj("doc", bad));
        check(e.status() == 400, e);
        // round trip
        ok(editor, JsonValue.obj("doc", doc));
        JsonValue d2 = Api.get(editor);
        check(d2.truthy("saved") && d2.get("doc").get("items").is(doc.get("items")) && d2.get("doc").get("tracks").is(doc.get("tracks")), d2.get("doc").get("items"), doc.get("items"));
        // export: it becomes the Final video, the compiled one kept
        ok(editor + "/export");
        JsonValue rr = reel(rid);
        check(rr.str("final").equals(rr.get("post").str("file")) && rr.get("post").truthy("use") && rr.get("final_compiled").str("file").equals(compiled), rr);
        Path out = ctx.data.resolve(rr.str("final"));
        check(Math.abs(rr.dbl("final_duration") - (scenes.get(1).dbl("at") + scenes.get(1).dbl("len"))) < 0.15, rr.get("final_duration"));
        Media.checkSpec(out, 1080, 1920);
        // the voice is heard before and after the cut, nothing before it starts or after it ends
        double v = vol(out, 0.2, cut - 1.3);
        check(v < -60, v);
        v = vol(out, cut - 0.8, cut - 0.2);
        check(v > -30, v);
        v = vol(out, cut + 0.2, cut + 0.8);
        check(v > -30, v);
        v = vol(out, cut + 1.3, cut + 2.4);
        check(v < -60, v);
        Path first = ctx.tmp().resolve("fe-first-export.mp4");
        try { Files.copy(out, first, StandardCopyOption.REPLACE_EXISTING); } catch (IOException x) { throw new UncheckedIOException(x); }
        ok(editor + "/export");
        sameExport(ctx, first, ctx.data.resolve(reel(rid).str("final")));
        // the Final video back to the compiled one, and to the edit again
        ok(editor + "/use", JsonValue.obj("edited", false));
        rr = reel(rid);
        check(rr.str("final").equals(compiled) && !rr.truthy("final_compiled") && rr.get("post").get("use").isFalse(), rr);
        ok(editor + "/use", JsonValue.obj("edited", true));
        check(reel(rid).str("final").equals(reel(rid).get("post").str("file")));
        FilmEditorLaterChecks.afterTheEdit(ctx, project, r, compiled, cut);
    }
}
