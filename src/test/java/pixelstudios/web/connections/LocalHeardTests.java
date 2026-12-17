package pixelstudios.web.connections;

import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.TempDirs;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;

import static pixelstudios.web.connections.LocalRun.upload;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** local_models: the word-timing service, voiceovers timed by what it heard, and a voice card's effects. */
final class LocalHeardTests {
    private LocalHeardTests() {}

    private static List<Double> times(JsonValue words, String key) { return words.map(w -> w.dbl(key)); }

    /** the same host as a word-timing service */
    static void heard(LocalRun run) {
        int tp = Programs.freePort();
        JsonValue ti = ok("/api/local-models", run.entry("name", "Stand-in timing", "role", "timing", "port", tp, "languages", JsonValue.arr(), "voices", JsonValue.arr()));
        run.timing = ti;
        eq(ti.str("show_in"), "captions");
        JsonValue tt = ok("/api/local-models/" + ti.str("id") + "/test");
        check(tt.str("kind").equals("words") && tt.get("words").get(0).str("word").equals("Hello"), tt);
        // (2026-12-02) a voiceover's words timed by what was heard ("Hello" 0.1–0.5, "there" 0.5–0.9 from the stand-in)
        JsonValue vp = ok("/api/projects", JsonValue.obj("name", "TEST heard p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        String vpid = vp.str("id");
        JsonValue vr = newReel(vpid, "TEST heard v", List.of("a", "b"));
        String vrid = vr.str("id");
        String[] said = {"Hello there", "Completely different words said here today"};
        for (int i = 0; i < 2; i++) ok("/api/reels/" + vrid + "/clips/" + vr.get("clips").get(i).str("id"), JsonValue.obj("narration", said[i]));
        Path wav = TempDirs.make("ps-heard-").resolve("v.wav");
        LocalRun.sine("sine=frequency=200:duration=1.2", wav);
        String clip0 = "/api/reels/" + vrid + "/clips/" + vr.get("clips").get(0).str("id");
        String clip1 = "/api/reels/" + vrid + "/clips/" + vr.get("clips").get(1).str("id");
        Http.Res same = upload(clip0 + "/voice/upload", Text.bytes(wav), "v.wav");
        JsonValue sv = same.json().get("clip").get("voice");
        check(same.status() == 200 && times(sv.get("words"), "start").equals(List.of(0.1, 0.5)) && !sv.truthy("mismatch") && sv.str("heard").equals("Hello there"), sv);
        Http.Res other = upload(clip1 + "/voice/upload", Text.bytes(wav), "v.wav");
        JsonValue ov = other.json().get("clip").get("voice");
        JsonValue words = ov.get("words");
        check(ov.get("mismatch").isTrue() && 0.1 <= words.get(0).dbl("start") && words.get(0).dbl("start") < words.get(-1).dbl("end")
                && words.get(-1).dbl("end") <= 0.91, ov);   // follows the speech, not the whole file
        JsonValue used = ok(clip1 + "/voice/use-heard", JsonValue.obj("text", "Hello there"));
        check(used.str("narration").equals("Hello there") && !used.get("voice").truthy("mismatch") && times(used.get("voice").get("words"), "end").equals(List.of(0.5, 0.9)), used);
        gapped(vpid, wav.getParent().resolve("gapped.wav"));
        effects(run, vpid, vrid, clip0, clip1);
        testsupport.helpers.Api.delete("/api/reels/" + vrid);
        testsupport.helpers.Api.delete("/api/projects/" + vpid);
    }

    /**
     * (2026-12-02, the owner's clip) the model heard only the first second of a voice that speaks for 4.5 s: the words follow
     * the voice's own stretches of speech (from its silences), and it isn't called "other words"
     */
    private static void gapped(String vpid, Path gapped) {
        Media.ffmpeg("-f", "lavfi", "-i", "sine=frequency=200:duration=1", "-f", "lavfi", "-i", "anullsrc=r=44100:cl=mono:d=1",
                "-f", "lavfi", "-i", "sine=frequency=200:duration=1", "-f", "lavfi", "-i", "anullsrc=r=44100:cl=mono:d=0.5", "-f", "lavfi", "-i", "sine=frequency=200:duration=1",
                "-filter_complex", "[0:a]aresample=44100[a];[2:a]aresample=44100[b];[4:a]aresample=44100[c];[a][1:a][b][3:a][c]concat=n=5:v=0:a=1", gapped);
        JsonValue vr2 = newReel(vpid, "TEST gapped v", List.of("a"));
        String clip = "/api/reels/" + vr2.str("id") + "/clips/" + vr2.get("clips").get(0).str("id");
        ok(clip, JsonValue.obj("narration", "one two three four five six"));
        Http.Res gp = upload(clip + "/voice/upload", Text.bytes(gapped), "g.wav");
        JsonValue gv = gp.json().get("clip").get("voice");
        check(gp.status() == 200 && !gv.truthy("mismatch") && gv.truthy("heard_partial") && gv.get("speech").size() == 3, gv);
        JsonValue words = gv.get("words");
        check(words.get(0).dbl("start") < 0.1 && words.get(-1).dbl("end") > 4.3
                && !words.any(w -> (1.05 < w.dbl("start") && w.dbl("start") < 1.95) || (3.05 < w.dbl("start") && w.dbl("start") < 3.45)), words);   // none starts in a silence (1–2 s, 3–3.5 s)
        testsupport.helpers.Api.delete("/api/reels/" + vr2.str("id"));
    }

    /** (2026-12-02) a voice card's studio effects: checked, and put on each voice it makes */
    private static void effects(LocalRun run, String vpid, String vrid, String clip0, String clip1) {
        String model = run.voice.str("id");
        Http.Res d = Http.call("POST", "/api/projects", JsonValue.obj("id", vpid, "voices", JsonValue.arr(JsonValue.obj("name", "Deep", "model", model, "effects", JsonValue.obj("voice", JsonValue.obj("pitch", 40))))));
        check(d.status() == 400 && d.error().contains("pitch"), d);
        d = Http.call("POST", "/api/projects", JsonValue.obj("id", vpid, "voices", JsonValue.arr(JsonValue.obj("name", "Deep", "model", model, "effects", JsonValue.obj("voice", JsonValue.obj("wobble", 1))))));
        check(d.status() == 400 && d.error().contains("wobble"), d);
        ok("/api/projects", JsonValue.obj("id", vpid, "voices", JsonValue.arr(JsonValue.obj("name", "Deep", "model", model, "default", true,
                "effects", JsonValue.obj("clean", JsonValue.obj("normalize", true), "voice", JsonValue.obj("pitch", -3, "echo", "room"))))));
        JsonValue made = ok(clip1 + "/voice", JsonValue.obj()).get("voice");
        check(made.get("effects").is(JsonValue.obj("clean", JsonValue.obj("normalize", true), "voice", JsonValue.obj("pitch", -3, "echo", "room"))) && made.dbl("duration") > 0.5, made);
        ok("/api/projects", JsonValue.obj("id", vpid, "voices", JsonValue.arr()));
        // a recorded or uploaded voice isn't marked for a model to remake when the narration changes; ⟳ times it again
        JsonValue c0u = ok(clip0, JsonValue.obj("narration", "Hello there my friend"));
        check(!c0u.truthy("voice_remake") && c0u.get("voice_stale").isTrue(), c0u);
        JsonValue rt = ok(clip0 + "/voice/retime");
        JsonValue words = rt.get("voice").get("words");
        check(!rt.get("voice_stale").truthy() && words.strs("word").equals(List.of("Hello", "there", "my", "friend")) && words.get(-1).dbl("end") <= 0.91, rt.get("voice"));
    }
}
