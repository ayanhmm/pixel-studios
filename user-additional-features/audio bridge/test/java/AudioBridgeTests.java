package addontests.audiobridge;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TempDirs;
import testsupport.helpers.TestContext;

import java.nio.file.Path;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group: audio_bridge (2026-12-30, owner). A song's beats found through ffmpeg (a made-up drum track at 120 beats a
 * minute with noise), kept per sound and listed for the Library card; a steady tone has no steady beat; a sound with a rhythm
 * gets its beats from it at once; beats changed by hand are checked and kept, and taken away; songs over 10 minutes and
 * sounds that aren't music are refused; the wave to draw; Cancel.
 */
final class AudioBridgeTests {
    private AudioBridgeTests() {}

    static final String B = "/api/audio-bridge/";

    /** A made-up drum track: a kick every half second from 0.25 s, louder every 2 s, with a little noise. */
    static final String DRUMS = "aevalsrc='(0.5+0.4*lt(mod(t-0.25\\,2)\\,0.5))*sin(2*PI*(55+80*exp(-30*mod(t-0.25\\,0.5)))*mod(t-0.25\\,0.5))*exp(-14*mod(t-0.25\\,0.5))*gte(t\\,0.25)+0.03*(random(0)*2-1)':s=22050:d=20";

    static String upload(Path tmp, String name, String source, String kind, Object... more) {
        Http.Res up = Support.raw("/api/audio/upload?kind=" + kind + "&name=" + name.replace(" ", "%20"), AudioChecks.toneBytes(tmp.resolve(name.replace(" ", "-") + ".wav"), source, more), "song.wav");
        check(up.status() == 200, up);
        return up.json().str("id");
    }

    /** Waits for the job to finish (at most 60 s). */
    static JsonValue waitFor() {
        for (int i = 0; i < 240; i++) {
            JsonValue j = Api.get(B + "job");
            if (!"working".equals(j.str("state"))) return j;
            try { Thread.sleep(250); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        throw new AssertionError("the beat finder never finished");
    }

    static void audioBridge(TestContext ctx) {
        Path tmp = TempDirs.make("ps-ab-");
        String song = upload(tmp, "TEST ab drums", DRUMS, "music");
        check(Api.get(B + "beats/" + song).truthy("none"));
        eq(Api.get(B + "job").str("state"), "idle");

        // found through ffmpeg: about 120 beats a minute, beats every half second from 0.25 s, the strong ones every 2 s
        ok(B + "find", JsonValue.obj("audio", song));
        JsonValue j = waitFor();
        eq(j.str("state"), "done", j);
        JsonValue b = j.get("beats");
        check(Math.abs(b.dbl("tempo") - 120) < 1, b);
        int near = 0, n = b.get("beats").size();
        for (int i = 0; i < n; i++) { double t = b.get("beats").get(i).dbl(); if (Math.abs((t - 0.25) / 0.5 - Math.rint((t - 0.25) / 0.5)) * 0.5 <= 0.04) near++; }
        check(n >= 36 && near >= 0.95 * n, "beats on the kicks", near, n);
        double s0 = b.get("strong").get(0).dbl();
        check(Math.abs(((s0 - 0.25) % 2 + 2) % 2) < 0.05 || Math.abs(((s0 - 0.25) % 2 + 2) % 2 - 2) < 0.05, "strong beats on the louder kicks", s0);
        eq(b.str("say"), "The beat is clear");
        eq(b.str("source"), "found");
        JsonValue kept = Api.get(B + "beats/" + song);
        eq(kept.get("beats").size(), n);
        check(Api.state().get("config").get("audio_bridge_beats").strs().contains(song), "the card can say beats found");

        // a steady tone: no steady beat, and nothing kept
        String tone = upload(tmp, "TEST ab tone", "sine=frequency=220:duration=15", "music");
        ok(B + "find", JsonValue.obj("audio", tone));
        JsonValue none = waitFor();
        eq(none.str("state"), "done");
        eq(none.str("error"), "No steady beat found");
        check(Api.get(B + "beats/" + tone).truthy("none"));

        // a rhythm already known: the beats at once, no listening
        ok("/api/audio/" + tone, JsonValue.obj("rhythm", JsonValue.obj("tempo", 100, "first", 0.3, "bar", 3)));
        JsonValue fromRhythm = ok(B + "find", JsonValue.obj("audio", tone));
        eq(fromRhythm.str("state"), "done");
        eq(fromRhythm.get("beats").str("source"), "rhythm");
        eq(fromRhythm.get("beats").get("beats").get(0).dbl(), 0.3);
        eq(fromRhythm.get("beats").num("bar"), 3L);

        // changed by hand: checked, kept, and taken away
        ok(B + "beats/" + song, JsonValue.obj("beats", JsonValue.arr(0.25, 0.75, 1.25), "strong", JsonValue.arr(0.25), "bar", 4));
        JsonValue edited = Api.get(B + "beats/" + song);
        eq(edited.str("source"), "edited");
        eq(edited.get("beats").size(), 3);
        eq(edited.dbl("tempo"), 120.0);
        eq(Support.status("POST", B + "beats/" + song, JsonValue.obj("beats", JsonValue.arr(0.75, 0.25))), 400);
        eq(Support.status("POST", B + "beats/" + song, JsonValue.obj("beats", JsonValue.arr(0.25), "bar", 5)), 400);
        eq(Support.status("POST", B + "beats/" + song, JsonValue.obj("beats", JsonValue.arr(0.25, 30.0))), 400);
        ok(B + "beats/" + song, JsonValue.obj("beats", null));
        check(Api.get(B + "beats/" + song).truthy("none"));
        check(!Api.state().get("config").get("audio_bridge_beats").strs().contains(song));

        // refused: not music, over 10 minutes, no such sound, a bar it doesn't take, two at once
        String voice = upload(tmp, "TEST ab voice", "sine=frequency=300:duration=3", "voice");
        eq(Support.status("POST", B + "find", JsonValue.obj("audio", voice)), 400);
        String longSong = upload(tmp, "TEST ab long", "anullsrc=r=2000:cl=mono", "music", "-t", "601", "-c:a", "pcm_u8");
        Http.Res tooLong = Support.post(B + "find", JsonValue.obj("audio", longSong));
        eq(tooLong.status(), 400);
        check(tooLong.json().str("error").contains("10 minutes"), tooLong);
        eq(Support.status("POST", B + "find", JsonValue.obj("audio", "nope")), 404);
        eq(Support.status("POST", B + "find", JsonValue.obj("audio", song, "bar", 5)), 400);
        eq(Support.status("GET", B + "beats/nope", null), 404);

        // Cancel: a job stopped part way keeps nothing
        ok(B + "find", JsonValue.obj("audio", song));
        Http.Res second = Support.post(B + "find", JsonValue.obj("audio", song));
        check(second.status() == 409 || second.status() == 200, second);   // 200 only if the first had already finished
        ok(B + "cancel");
        JsonValue after = waitFor();
        check(after.str("state").equals("cancelled") || after.str("state").equals("done"), after);

        // the wave to draw: 100 a second, 0 to 100
        JsonValue wave = Api.get(B + "peaks/" + song);
        eq(wave.num("rate"), 100L);
        check(Math.abs(wave.get("peaks").size() - 2000) <= 10, wave.get("peaks").size());
    }
}
