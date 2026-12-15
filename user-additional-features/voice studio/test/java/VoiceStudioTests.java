package addontests.voicestudio;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.TempDirs;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test group: voice_studio (takes, rendering and saving; autotune and the rest are in VoiceTuneChecks). */
final class VoiceStudioTests {
    private VoiceStudioTests() {}

    static final String RENDER = "/api/voice-studio/render", PIECE = "/api/voice-studio/piece";

    static byte[] tone(Path tmp, String name, int f, double d) {
        return AudioChecks.toneBytes(tmp.resolve(name), "sine=frequency=" + f + ":duration=" + d, "-ar", "44100");
    }

    private static int render(J body) { return Support.status("POST", RENDER, body); }

    private static J one(Object piece) { return J.obj("pieces", J.arr(J.obj("piece", piece))); }

    /**
     * 2026-12-02 (owner): a scene's voice uploaded or recorded in the voice studio: takes in, a plan rendered (trimmed,
     * joined, cleaned, pitched, echoed, an effect mixed in, faded), saved to Catalog → Audios tagged "user recording",
     * and as a scene's voice; a voice file uploaded for a scene ("uploaded voice"); text and captions moved in Layers.
     */
    static void voiceStudio(Ctx ctx) {
        Path tmp = TempDirs.make("ps-vs-");
        J pr = ok("/api/projects", J.obj("name", "TEST vs p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        J r = Api.newReel(pr.str("id"), "TEST vs v", List.of("Hello there friend", "two"));
        String c0 = r.get("clips").get(0).str("id");
        // two takes in (any audio file: a browser's take is WebM or M4A; here WAV and MP3)
        Http.Res first = Support.raw(PIECE, tone(tmp, "a.wav", 220, 2), "take-1.wav");
        J a = first.json();
        check(first.status() == 200 && Math.abs(a.dbl("duration") - 2) < 0.2 && a.str("id").startsWith("piece-"), first);
        Http.Res second = Support.raw(PIECE, tone(tmp, "b.mp3", 330, 1.5), "take-2.mp3");
        check(second.status() == 200, second);
        J b = second.json();
        Http.Res bad = Support.raw(PIECE, "not audio at all".getBytes(java.nio.charset.StandardCharsets.UTF_8), "x.webm");
        check(bad.status() == 400 || bad.status() == 502, bad);
        // an effect from Catalog → Audios
        Http.Res up = Support.raw("/api/audio/upload?kind=effect&name=TEST%20vs%20ding&tags=bell,test", tone(tmp, "fx.wav", 880, 0.4), "ding.wav");
        J fx = up.json();
        check(up.status() == 200 && fx.get("tags").is(List.of("bell", "test")), up);
        String ai = a.str("id");
        J plan = J.obj("pieces", J.arr(J.obj("piece", ai, "from", 0.2, "to", 1.6, "gap", 0.3), J.obj("piece", b.str("id"), "volume", 80)),
                "clean", J.obj("denoise", "light", "rumble", true, "deess", true, "compress", true, "normalize", true),
                "voice", J.obj("pitch", -3, "speed", 1.1, "echo", "room", "look", "radio", "bass", 2),
                "finish", J.obj("fade_in", 0.1, "fade_out", 0.3, "gain", -1), "sfx", J.arr(J.obj("audio", fx.str("id"), "at", 0.5, "volume", 60)));
        J rnd = ok(RENDER, plan);
        check(2.0 < rnd.dbl("duration") && rnd.dbl("duration") < 3.6, rnd);   // (1.4 + 0.3 + 1.5) s, a little faster
        check(Support.status("/" + rnd.str("url")) == 200);
        for (J wrong : List.of(J.obj("pieces", J.arr()), one("piece-000000000000"), one(ai).with("voice", J.obj("pitch", 30)),
                one(ai).with("clean", J.obj("denoise", "max")), one("../../x")))
            check(render(wrong) == 400, wrong);
        // saved to Catalog → Audios: a voiceover tagged "user recording"
        J sv = ok("/api/voice-studio/save", J.obj("plan", plan, "name", "TEST vs catalog", "tags", J.arr("hero")));
        J tags = sv.get("audio").get("tags");
        check(sv.get("audio").str("kind").equals("voice") && tags.get(0).str().equals("user recording") && tags.get(1).str().equals("hero"), sv);
        check(state().get("audio").byId(sv.get("audio").str("id")).opt("source").is("voice studio"));   // (2026-12-03) where it came from
        // saved as the scene's voice: each take with its own settings (one split in two), kept to open again
        J per = J.obj("pieces", J.arr(J.obj("piece", ai, "to", 1.0, "name", "Take 1 a", "clean", J.obj("normalize", true), "voice", J.obj("pitch", 2)),
                        J.obj("piece", ai, "from", 1.0, "name", "Take 1 b", "clean", J.obj("denoise", "strong"), "voice", J.obj("look", "robot"))),
                "finish", J.obj("fade_out", 0.2));
        double duration = ok(RENDER, per).dbl("duration");
        check(1.8 < duration && duration < 2.2);
        check(render(J.obj("pieces", J.arr(J.obj("piece", ai, "voice", J.obj("echo", "space"))))) == 400);
        J sc = ok("/api/voice-studio/save", J.obj("plan", per, "name", "TEST vs scene", "tags", J.arr(), "reel", r.str("id"), "clip", c0));
        J v = sc.get("clip").get("voice");
        String sceneAudio = sc.get("audio").str("id");
        check(v.str("source").equals("recording") && v.str("audio").equals(sceneAudio) && sc.get("audio").get("tags").contains("user recording"), sc);
        J kept = state().get("audio").byId(sceneAudio).get("studio");
        List<String> ks = kept.get("pieces").strs("piece");
        check(ks.get(0).equals(ks.get(1)) && ks.get(0).startsWith("kept-") && kept.get("pieces").get(1).get("voice").is(J.obj("look", "robot")), kept);   // one recording kept once
        check(Support.status("/" + kept.get("pieces").get(0).str("url")) == 200);
        duration = ok(RENDER, J.obj("pieces", kept.get("pieces"))).dbl("duration");
        check(1.8 < duration && duration < 2.2);   // it plays again from what was kept
        // a file uploaded for the scene: the recording before goes to Recently deleted
        String clip = "/api/reels/" + r.str("id") + "/clips/" + c0;
        Http.Res u = Support.raw(clip + "/voice/upload?name=TEST%20vs%20up", tone(tmp, "u.m4a", 260, 1.2), "mine.m4a");
        check(u.status() == 200 && u.json().get("clip").get("voice").str("source").equals("upload") && u.json().get("audio").get("tags").is(List.of("uploaded voice")), u);
        check(!state().get("audio").any(x -> x.str("id").equals(sceneAudio)));
        Http.Res d = Support.raw(clip + "/voice/upload", "x".getBytes(java.nio.charset.StandardCharsets.UTF_8), "notes.txt");
        check(d.status() == 400, d);
        VoiceTuneChecks.autotune(ctx, tmp, sv.get("audio").str("id"));
        // text and captions moved in Layers (their centre), nothing out of range
        ok(clip, J.obj("images", J.obj("layers", J.obj("text", J.obj("x", 30, "y", 70), "captions", J.obj("y", 20, "z", 3)))));
        check(Support.status("POST", clip, J.obj("images", J.obj("layers", J.obj("text", J.obj("x", 130))))) == 400);
        Api.delete("/api/audio/" + fx.str("id"));
        Api.delete("/api/audio/" + sv.get("audio").str("id"));
        Api.delete("/api/reels/" + r.str("id"));
        Api.delete("/api/projects/" + pr.str("id"));
        TempDirs.remove(tmp);
    }
}
