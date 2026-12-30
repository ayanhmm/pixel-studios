package addontests.voicestudio;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TempDirs;
import testsupport.helpers.TestContext;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/**
 * Test group: backing_music (2026-12-30, owner: "Music that plays while you record, so you can sing or rap in time"). A take
 * recorded with backing music keeps its place on the beat when saved as one song: trimmed, sped up or with silence cutting on,
 * its first sound lands at the same time in the song; the song is kind music with the music's rhythm and its words timed; from a
 * scene the music is never mixed in; a plan with no backing is made as before.
 */
final class BackingMusicTests {
    private BackingMusicTests() {}

    static final String RENDER = "/api/voice-studio/render";

    /** When the first sound in a render starts (seconds), in its first channel. */
    static double onset(JsonValue render) {
        AudioChecks.Wav w = AudioChecks.wav(AudioChecks.served(render.str("url")));
        double peak = w.peak() * 32768;
        for (int i = 0; i < w.frames(); i++) if (Math.abs(w.samples()[i * w.channels()]) > 0.3 * peak) return (double) i / w.rate();
        return -1;
    }

    static JsonValue plan(String piece, JsonValue take, JsonValue backing) {
        return JsonValue.obj("pieces", JsonValue.arr(take.with("piece", piece)), "backing", backing);
    }

    static void backingMusic(TestContext ctx) {
        Path tmp = TempDirs.make("ps-bk-");
        // a take: silence, then a short beep at 0.5 s (2 s long)
        Http.Res tk = Support.raw("/api/voice-studio/piece", AudioChecks.toneBytes(tmp.resolve("take.wav"),
                "aevalsrc=if(between(t\\,0.5\\,0.52)\\,0.8*sin(2*PI*1000*t)\\,0):s=44100:d=2"), "take-1.wav");
        check(tk.status() == 200, tk);
        String piece = tk.json().str("id");
        // the backing music, with a rhythm
        Http.Res up = Support.raw("/api/audio/upload?kind=music&name=TEST%20bk%20song", AudioChecks.toneBytes(tmp.resolve("song.wav"), "sine=frequency=110:duration=8", "-ar", "44100"), "song.wav");
        check(up.status() == 200, up);
        String song = up.json().str("id");
        ok("/api/audio/" + song, JsonValue.obj("rhythm", JsonValue.obj("tempo", 120, "first", 0.2, "bar", 4)));
        JsonValue quiet = JsonValue.obj("audio", song, "from", 0.5, "save", true, "volume", 0);
        JsonValue take = JsonValue.obj("backing_at", 1.0);

        // the voice keeps its place: 1.0 + 0.5 - 0.5 = 1.0 s into the song, however the take is trimmed, sped up or cleaned
        JsonValue r0 = ok(RENDER, plan(piece, take, quiet));
        check(Math.abs(onset(r0) - 1.0) < 0.01, onset(r0));
        check(Math.abs(r0.dbl("duration") - 4.5) < 0.1, r0);   // song from 0.5 s, voice 2 s placed at 0.5 s, 2 s after it
        check(AudioChecks.wav(AudioChecks.served(r0.str("url"))).channels() == 2);
        JsonValue trimmed = ok(RENDER, plan(piece, take.with("from", 0.3), quiet));
        check(Math.abs(onset(trimmed) - 1.0) < 0.01, onset(trimmed));
        JsonValue moved = ok(RENDER, plan(piece, take.with("voice", JsonValue.obj("speed", 1.5)).with("clean", JsonValue.obj("trim_silence", true)), quiet));
        check(Math.abs(onset(moved) - 1.0) < 0.01, onset(moved));
        JsonValue nudged = ok(RENDER, plan(piece, take, quiet.with("nudge", 100)));
        check(Math.abs(onset(nudged) - 1.1) < 0.01, onset(nudged));
        JsonValue early = ok(RENDER, plan(piece, take, quiet.with("from", 1.5)));   // the song starts after the take did
        check(Math.abs(onset(early) - 0.0) < 0.01, onset(early));
        // the music is heard when it has a loudness
        JsonValue loud = ok(RENDER, plan(piece, take, quiet.with("volume", 70)));
        check(AudioChecks.wav(AudioChecks.served(loud.str("url"))).samples()[2 * 24000] != 0, loud);

        // without save, or with no backing: the voice alone, as before (mono, 2 s)
        JsonValue alone = ok(RENDER, plan(piece, take, quiet.with("save", false)));
        JsonValue none = ok(RENDER, JsonValue.obj("pieces", JsonValue.arr(JsonValue.obj("piece", piece))));
        check(Math.abs(alone.dbl("duration") - 2) < 0.05 && Math.abs(none.dbl("duration") - 2) < 0.05, alone, none);
        check(AudioChecks.wav(AudioChecks.served(none.str("url"))).channels() == 1);

        // wrong plans are refused in plain words
        for (JsonValue wrong : List.of(plan(piece, take, JsonValue.obj("audio", "")), plan(piece, take, quiet.with("color", "red")),
                plan(piece, take, quiet.with("nudge", 900)), plan(piece, JsonValue.obj(), quiet),
                JsonValue.obj("pieces", JsonValue.arr(take.with("piece", piece), take.with("piece", piece)), "backing", quiet)))
            check(Support.status("POST", RENDER, wrong) == 400, wrong);

        // saved: one song, kind music, the music's rhythm moved to where it starts, its words after the voice's start
        JsonValue sv = ok("/api/voice-studio/save", JsonValue.obj("plan", plan(piece, take, quiet.with("volume", 70)), "name", "TEST bk song", "tags", JsonValue.arr(), "lyrics", "hello there"));
        JsonValue a = sv.get("audio");
        check(a.str("kind").equals("music") && Math.abs(a.get("rhythm").dbl("tempo") - 120) < 0.01 && Math.abs(a.get("rhythm").dbl("first") - 0.2) < 0.002 && a.get("rhythm").get("bar").num() == 4, a);
        check(a.get("words").size() == 2 && a.get("words").get(0).dbl("start") >= 0.45, a);
        check(a.get("studio").get("backing").str("audio").equals(song), a);   // opened again with its music
        // from a scene the music is only to sing along to
        JsonValue pr = ok("/api/projects", JsonValue.obj("name", "TEST bk p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        JsonValue r = Api.newReel(pr.str("id"), "TEST bk v", List.of("Hello"));
        String rid = r.str("id"), cid = r.get("clips").get(0).str("id");
        check(Support.status("POST", "/api/voice-studio/save", JsonValue.obj("plan", plan(piece, take, quiet), "name", "TEST bk scene", "tags", JsonValue.arr(), "reel", rid, "clip", cid)) == 400);
        JsonValue guide = ok("/api/voice-studio/save", JsonValue.obj("plan", plan(piece, take, quiet.with("save", false)), "name", "TEST bk scene", "tags", JsonValue.arr(), "reel", rid, "clip", cid));
        check(Math.abs(guide.get("clip").get("voice").dbl("duration") - 2) < 0.1, guide);
    }
}
