package pixelstudios.web.connections;

import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static pixelstudios.web.connections.LocalRun.post;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** local_models: a scene's voice made by the voice model (the volume and the final mix are in LocalMixTests). */
final class LocalVoiceTests {
    private LocalVoiceTests() {}

    /** Python's round(x, 1). */
    private static double round1(double x) { return new BigDecimal(x).setScale(1, RoundingMode.HALF_EVEN).doubleValue(); }

    private static JsonValue makeVoice(LocalRun run) { return ok(run.clip(run.c1) + "/voice", JsonValue.obj()).get("voice"); }

    /**
     * a scene's voice, made here by the voice model: plain (one go) when the project or video says so; expressive (new
     * projects) line by line with emotions and pauses; word timings from the timing model; made again = the old one to
     * Recently deleted
     */
    static void voices(LocalRun run) {
        String clip = run.clip(run.c1), video = "/api/reels/" + run.rr;
        eq(post(clip + "/voice", JsonValue.obj()), 400);   // no narration yet
        for (JsonValue bad : List.of(JsonValue.obj("intensity", 2), JsonValue.obj("speed", 3), JsonValue.obj("pause_after", -1), JsonValue.obj("emotion", 5), JsonValue.obj("lines", "x"),
                JsonValue.obj("lines", JsonValue.arr(JsonValue.obj("text", ""))), JsonValue.obj("lines", JsonValue.arr(JsonValue.obj("text", "a", "speed", 9)))))
            eq(post(clip, bad), 400, bad);
        ok(clip, JsonValue.obj("narration", "One. Two! Three [pause 0.5] four"));
        ok(video, JsonValue.obj("voice_style", "plain"));   // its new project speaks expressively; this video is set to plain
        JsonValue vo = makeVoice(run);
        String audio = vo.str("audio");
        check(vo.str("style").equals("plain") && vo.num("lines") == 1 && vo.str("model").equals(run.voice.str("id"))
                && 0.9 < vo.dbl("duration") && vo.dbl("duration") < 1.2, vo);
        JsonValue a1 = state().get("audio").byId(audio);
        eq(ok("/api/audio/" + audio, JsonValue.obj("tags", "Banana, voice")).get("tags"), List.of("banana", "voice"));
        eq(post("/api/audio/" + audio, JsonValue.obj("tags", JsonValue.arr("x".repeat(31)))), 400);
        check(a1.str("kind").equals("voice") && a1.str("reel").equals(run.rr) && a1.str("clip").equals(run.c1) && a1.str("name").endsWith("scene 1 voice"), a1);
        // the words are the script's, whisper only times them (it heard "Hello there": 2 words for 4, so spread over 0.1–0.9 s)
        JsonValue words = vo.get("words");
        check(words.strs("word").equals(List.of("One.", "Two!", "Three", "four")) && words.get(0).dbl("start") == 0.1 && words.get(-1).dbl("end") == 0.9, words);
        // (2026-12-11) lip sync: each word as sent also has its mouth shapes, A to H and X ("Two": teeth together, then puckered)
        check(words.all(w -> w.get("mouth").size() > 0 && w.get("mouth").all(m -> "ABCDEFGHX".contains(m.str("shape"))))
                && words.get(1).get("mouth").strs("shape").equals(List.of("B", "F")), words);
        remake(run, clip);
        LocalMixTests.builtVoice(run);
        expressive(run, clip, video, audio);
        LocalMixTests.mix(run);
    }

    /** (2026-12-01) Needs remake, a voice's own file, and a voice whose recording is gone. */
    private static void remake(LocalRun run, String clip) {
        ok(clip, JsonValue.obj("narration", "दिल धड़कता"));   // as many words as whisper heard: each takes its time
        // (2026-12-01) Needs remake: kept until the voice is made again (any way), then off; true or false only
        eq(post(clip, JsonValue.obj("voice_remake", "yes")), 400);
        ok(clip, JsonValue.obj("voice_remake", true));
        check(run.scene1().get("voice_remake").isTrue());
        JsonValue vw = makeVoice(run).get("words");
        check(!run.scene1().has("voice_remake"));
        // (2026-12-01) the new voice is in the scene's own file too (it used to be only in memory, and a restart brought the old one back)
        Path cf;
        try (Stream<Path> walk = Files.walk(run.ctx.data)) {
            cf = walk.filter(p -> p.endsWith(Path.of("clips", run.c1 + ".json")) && Files.isRegularFile(p) && !p.toString().replace('\\', '/').contains("/versions/"))
                    .findFirst().orElseThrow(() -> new AssertionError("no file of the scene"));
        } catch (IOException e) {
            throw new AssertionError(e.toString());
        }
        eq(Text.json(cf).get("voice").str("audio"), run.scene1().get("voice").str("audio"), cf);
        // a voice whose recording is gone is flagged (Compile makes it again; a build refuses until then)
        String va = run.scene1().get("voice").str("audio");
        check(!run.scene1().truthy("voice_missing"));
        Path shapes = run.ctx.data.resolve(state().get("audio").byId(va).str("file") + ".mouth.json");   // (lip sync) its saved mouth shapes
        check(Files.isRegularFile(shapes), shapes);
        eq(Http.call("DELETE", "/api/audio/" + va + "?force=1").status(), 200);
        check(!Files.exists(shapes), "the mouth shapes go into Recently deleted with their audio", shapes);
        check(run.scene1().opt("voice_missing").isTrue());
        ok(clip, JsonValue.obj("narration", "दिल धड़कता है"));   // its words changed: Needs remake turns on by itself
        check(run.scene1().opt("voice_remake").isTrue());
        ok(clip, JsonValue.obj("narration", "दिल धड़कता", "voice_remake", false));   // unless the edit says otherwise
        check(!run.scene1().has("voice_remake"));
        eq(JsonValue.of(vw.map(w -> w.without("mouth").without("mouth_len"))), JsonValue.arr(JsonValue.obj("word", "दिल", "start", 0.1, "end", 0.5), JsonValue.obj("word", "धड़कता", "start", 0.5, "end", 0.9)), vw);   // (lip sync's shapes aside)
        check(!Text.json(cf).get("voice").get("words").get(0).has("mouth") && !Text.json(cf).get("voice").get("words").get(0).has("mouth_len"), cf);   // (2026-12-11) the shapes are only sent, never kept in the scene
    }

    /** Line by line with emotions and pauses, and the scene's length following its voice. */
    private static void expressive(LocalRun run, String clip, String video, String firstAudio) {
        ok(clip, JsonValue.obj("narration", "One. Two! Three [pause 0.5] four"));
        eq(post(video, JsonValue.obj("voice_style", "loud")), 400);
        ok(video, JsonValue.obj("voice_style", "expressive"));
        JsonValue vo2 = makeVoice(run);
        check(vo2.str("style").equals("expressive") && vo2.num("lines") == 4 && 4.8 < vo2.dbl("duration") && vo2.dbl("duration") < 5.3, vo2);   // 4 pieces of 1 s, pauses 0.25 + 0.25 + 0.5
        check(!state().get("audio").strs("id").contains(firstAudio) && testsupport.helpers.Api.get("/api/bin").get("items").any(x -> x.get("meta").opt("id").is(firstAudio)));
        ok(clip, JsonValue.obj("lines", JsonValue.arr(JsonValue.obj("text", "Hi", "emotion", "sad", "pause_after", 1), JsonValue.obj("text", "there", "emotion", "excited", "intensity", 0.5)), "pause_after", 0.5));
        // a delivery heard before it's used (2026-12-29): spoken by the voice model, nothing kept
        int kept = state().get("audio").strs("id").size();
        check(ok("/api/deliveries/sample", JsonValue.obj("name", "sad", "values", JsonValue.obj("pitch", -2))).str("audio").startsWith("data:audio/wav;base64,UklGR") && state().get("audio").strs("id").size() == kept);
        JsonValue vo3 = makeVoice(run);
        check(vo3.num("lines") == 2 && 3.3 < vo3.dbl("duration") && vo3.dbl("duration") < 3.8, vo3);   // sad is slower, so a little longer; 1 s pause between, 0.5 s after
        // the scene lasts as long as its voice (+0.8 s) until its length is set by hand
        JsonValue cl = reel(run.rr).get("clips").get(0);
        check(cl.dbl("length") == round1(vo3.dbl("duration") + 0.8) && cl.opt("length_auto").isTrue(), cl.opt("length"));
        ok(clip, JsonValue.obj("length", cl.get("length")));   // sent again unchanged: still follows the voice
        check(reel(run.rr).get("clips").get(0).opt("length_auto").isTrue());
        // (code review 2026-12-08 #3) made again by the voice model with a voice piece after it: the piece stays in the
        // scene's automatic length (it used to drop to the new voice alone + 0.8 s, cutting the piece off)
        Path ptone = run.ctx.tmp().resolve("lm-piece.wav");
        LocalRun.sine("sine=f=350:duration=1.5", ptone);
        Http.Res pa = LocalRun.upload("/api/audio/upload?kind=voice&name=TEST%20lm%20piece", Text.bytes(ptone), "piece.wav");
        eq(pa.status(), 200, pa);
        JsonValue pc = ok(clip + "/voice-more", JsonValue.obj("pieces", JsonValue.arr(JsonValue.obj("audio", pa.json().get("id"), "start", "after", "offset", 0.2)))).get("voice_more").get(0);
        JsonValue vo4 = makeVoice(run);
        cl = reel(run.rr).get("clips").get(0);
        double want = round1(vo4.dbl("duration") + 0.15 + 0.2 + pc.dbl("duration") + 0.65);
        check(cl.opt("length_auto").isTrue() && Math.abs(cl.dbl("length") - want) < 0.11 && cl.dbl("length") > round1(vo4.dbl("duration") + 0.8) + 1,
                cl.get("length"), want, vo4.get("duration"));
        ok(clip + "/voice-more", JsonValue.obj("pieces", JsonValue.arr()));
        ok(clip, JsonValue.obj("length", 9));
        ok(clip + "/voice", JsonValue.obj());
        cl = reel(run.rr).get("clips").get(0);
        check(cl.dbl("length") == 9 && !cl.truthy("length_auto"), cl.opt("length"));
    }
}
