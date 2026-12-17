package pixelstudios.web.voices;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.TempDirs;
import testsupport.helpers.Text;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: voice_more, video_doc_voices. */
final class VoicesTests {
    private VoicesTests() {}

    /** Python's round(x, 1). */
    private static double round1(double x) { return new BigDecimal(x).setScale(1, RoundingMode.HALF_EVEN).doubleValue(); }

    private static Http.Res send(String path, Path file, String name) { return Http.raw("POST", path, Text.bytes(file), Map.of("X-Filename", name)); }

    /**
     * 2026-12-08 (owner, item 10): a scene's voice pieces after its voice (voice_more): each one of your audios, starting
     * after the one before (a gap) or at a moment plus seconds, with what it says (its words timed once and kept while its
     * audio and text stay); the scene's automatic length grows to fit; the page's times for them (voice_times, beside the
     * SFX times) are checked; Duplicate copies the pieces (not their times); export names their audio and import finds it.
     */
    static void voiceMore(TestContext ctx) {
        Path tone = ctx.tmp().resolve("vm-tone.mp3");
        Media.ffmpeg("-f", "lavfi", "-i", "sine=f=300:duration=1.2", tone);
        Http.Res up = send("/api/audio/upload?kind=voice&name=TEST%20voice%20piece", tone, "piece.mp3");
        check(up.status() == 200 && up.json().get("kind").is("voice"), up);
        JsonValue a = up.json();
        JsonValue r = Api.newReel("cinematic-nature", "TEST voice more (delete me)", List.of("one"));
        String rid = r.str("id"), cid = r.get("clips").get(0).str("id");
        List<String> made = new ArrayList<>(List.of(rid));
        try {
            pieces(a.str("id"), rid, cid, made);
        } finally {
            for (String x : made) Http.call("DELETE", "/api/reels/" + x);
            Http.call("DELETE", "/api/audio/" + a.str("id"));
        }
    }

    private static JsonValue piece(String audio, String start, Object... more) {
        JsonValue p = JsonValue.obj("audio", audio, "start", start);
        for (int i = 0; i < more.length; i += 2) p.put((String) more[i], more[i + 1]);
        return p;
    }

    private static JsonValue pieces(JsonValue... list) { return JsonValue.obj("pieces", JsonValue.arr((Object[]) list)); }

    private static JsonValue at(String audio, double seconds) { return JsonValue.obj("audio", audio, "at", seconds); }

    private static void pieces(String audio, String rid, String cid, List<String> made) {
        String vm = "/api/reels/" + rid + "/clips/" + cid + "/voice-more";
        JsonValue d = ok(vm, pieces(piece(audio, "after", "offset", 0.3, "text", "hello there")));
        JsonValue p0 = d.get("voice_more").get(0);
        check(p0.get("audio").is(audio) && p0.get("start").is("after") && p0.get("offset").is(0.3) && 1.1 < p0.dbl("duration") && p0.dbl("duration") < 1.3, p0);
        double length = p0.dbl("duration");
        check(p0.get("words").strs("word").equals(List.of("hello", "there"))
                && p0.get("words").all(w -> 0 <= w.dbl("start") && w.dbl("start") <= w.dbl("end") && w.dbl("end") <= length + 0.01), p0.get("words"));
        check(d.truthy("length_auto") && Math.abs(d.dbl("length") - round1(0.3 + length + 0.65)) < 0.11, d.opt("length"), length);
        // the same audio and text keep their words; a second piece at a moment plus seconds
        d = ok(vm, pieces(piece(audio, "after", "offset", 0.5, "text", "hello there"), piece(audio, "word:first", "offset", -1)));
        JsonValue second = d.get("voice_more").get(1);
        check(d.get("voice_more").get(0).get("words").is(p0.get("words")) && second.get("start").is("word:first") && second.get("offset").is(-1) && !second.has("words"), d.get("voice_more"));
        for (JsonValue bad : List.of(piece("aud-nope", "after"), piece(audio, "middle"), piece(audio, "after", "offset", -1),
                piece(audio, "after", "offset", 31), piece(audio, "word:first", "offset", -6),
                piece(audio, "after", "text", "x".repeat(601)), piece(audio, "after", "words", JsonValue.arr()), piece(audio, "after", "loud", 1))) {
            Http.Res e = Http.call("POST", vm, pieces(bad));
            eq(e.status(), 400, bad, e);
        }
        eq(Http.call("POST", vm, JsonValue.obj("pieces", Collections.nCopies(6, piece(audio, "after")))).status(), 400);
        // the page's times for them, beside the SFX times
        String times = "/api/reels/" + rid + "/sfx-times";
        ok(times, JsonValue.obj("clips", JsonValue.obj(), "voices", JsonValue.obj(cid, JsonValue.arr(at(audio, 2.4), at(audio, 0.5)))));
        JsonValue clip = Api.clip(rid, cid);
        eq(clip.get("voice_times"), JsonValue.arr(at(audio, 2.4), at(audio, 0.5)), clip.opt("voice_times"));
        for (JsonValue bad : List.of(JsonValue.obj(cid, JsonValue.arr(at(audio, -1))), JsonValue.obj(cid, JsonValue.arr(at("aud-nope", 1))), JsonValue.obj("c-nope", JsonValue.arr()), JsonValue.obj(cid, Collections.nCopies(6, at(audio, 1)))))
            eq(Http.call("POST", times, JsonValue.obj("clips", JsonValue.obj(), "voices", bad)).status(), 400, bad);
        // Duplicate copies the pieces, not their times
        JsonValue dup = ok("/api/reels/" + rid + "/clips/" + cid + "/duplicate");
        check(dup.get("voice_more").is(Api.clip(rid, cid).get("voice_more")) && !dup.truthy("voice_times"), dup);
        // export names the audio; import into another video finds it again (words and all)
        JsonValue doc = Api.get("/api/reels/" + rid + "/export");
        JsonValue sc = doc.get("scenes").get(0);
        eq(sc.get("voice_more").strs("audio"), List.of("TEST voice piece", "TEST voice piece"), sc.opt("voice_more"));
        JsonValue r2 = Api.newReel("cinematic-nature", "TEST voice more import (delete me)", List.of("x"));
        made.add(r2.str("id"));
        JsonValue res = ok("/api/reels/" + r2.str("id") + "/import", JsonValue.obj("doc", doc, "apply", true));
        List<JsonValue> got = reel(r2.str("id")).get("clips").filter(c -> c.truthy("voice_more"));
        check(!got.isEmpty() && got.get(0).get("voice_more").get(0).get("audio").is(audio) && got.get(0).get("voice_more").get(0).get("words").is(p0.get("words")),
                res.opt("issues"), got);
        newFirstVoice(audio, rid, cid, vm);
        // an empty list takes them off, with their times
        d = ok(vm, JsonValue.obj("pieces", JsonValue.arr()));
        check(!d.has("voice_more") && !Api.clip(rid, cid).has("voice_times"), d);
    }

    /**
     * (code review 2026-12-08 #3) a new first voice (uploaded here; made or recorded the same way) keeps the pieces after
     * it in the scene's automatic length, instead of the voice alone + 0.8 s that cut them off.
     */
    private static void newFirstVoice(String audio, String rid, String cid, String vm) {
        JsonValue d = ok(vm, pieces(piece(audio, "after", "offset", 0.3, "text", "hello there")));
        Path fv = TempDirs.make("ps-vm3-").resolve("v.wav");
        Media.ffmpeg("-f", "lavfi", "-i", "sine=frequency=250:duration=2", fv);
        Http.Res up = send("/api/reels/" + rid + "/clips/" + cid + "/voice/upload", fv, "v.wav");
        eq(up.status(), 200, up);
        JsonValue clip = up.json().get("clip");
        double own = clip.get("voice").dbl("duration");
        double want = round1(own + 0.15 + 0.3 + d.get("voice_more").get(0).dbl("duration") + 0.65);
        check(clip.truthy("length_auto") && Math.abs(clip.dbl("length") - want) < 0.11 && clip.dbl("length") > round1(own + 0.8) + 1, clip.opt("length"), want, own);
    }

    /**
     * 2026-12-02: a video document's top-level voices (its own cards, with studio effects): checked, applied, exported;
     * a scene's voice_pick may name one of them.
     */
    static void videoDocVoices(TestContext ctx) {
        JsonValue pr = ok("/api/projects", JsonValue.obj("name", "TEST docv p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        JsonValue r = Api.newReel(pr.str("id"), "TEST docv v", List.of("a"));
        String base = "/api/reels/" + r.str("id");
        JsonValue doc = JsonValue.obj("voices", JsonValue.arr(JsonValue.obj("name", "Hero", "default", true, "effects", JsonValue.obj("voice", JsonValue.obj("pitch", -2, "autotune", "soft", "key", "auto", "scale", "auto")))),
                "scenes", JsonValue.arr(JsonValue.obj("id", r.get("clips").get(0).get("id"), "narration", "hello", "voice_pick", "Hero")));
        JsonValue chk = ok(base + "/import", JsonValue.obj("doc", doc));
        check(chk.get("issues").filter(i -> i.get("id").contains("voice")).isEmpty(), chk.get("issues"));
        ok(base + "/import", JsonValue.obj("doc", doc, "apply", true));
        JsonValue rr = reel(r.str("id"));
        JsonValue hero = rr.get("voices").get(0);
        check(hero.get("name").is("Hero") && hero.get("effects").get("voice").get("pitch").is(-2) && rr.get("clips").get(0).get("voice_pick").is(hero.get("id")), rr.get("voices"));
        JsonValue exp = Api.get(base + "/export");
        eq(exp.get("voices").get(0).get("effects").get("voice").get("autotune"), "soft", exp.opt("voices"));
        JsonValue bad = ok(base + "/import", JsonValue.obj("doc", JsonValue.obj("voices", JsonValue.arr(JsonValue.obj("name", "X", "effects", JsonValue.obj("voice", JsonValue.obj("echo", "space")))))));
        check(bad.get("issues").any(i -> i.get("id").is("voices")), bad.get("issues"));
        Api.delete(base);
        Api.delete("/api/projects/" + pr.str("id"));
    }
}
