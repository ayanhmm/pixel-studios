package pixelstudios.web.scenes;

import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.ok;
import java.util.regex.Matcher;
import java.util.List;
import java.nio.file.Path;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.Programs;
import testsupport.helpers.Media;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** (2026-12-28) A 3D scene's sounds in the video: one that loops for as long as its step lasts (fire, a long walk), one that stops with its step. Test group: lasting_sfx. */
final class LastingSfxTests {
    private LastingSfxTests() {}

    /** How loud a fifth of a second of a video is, from this time on (dB; silence is -200). */
    private static double loud(Path video, double from) {
        String err = Programs.run("ffmpeg", "-v", "info", "-ss", String.valueOf(from), "-t", "0.2", "-i", video, "-af", "volumedetect", "-f", "null", "-").stderr();
        Matcher m = Text.search("max_volume: (-?[\\d.]+|-inf)", err);
        check(m != null, "no max_volume", err);
        return Double.parseDouble(m.group(1).replace("-inf", "-200"));
    }

    static void lastingSfx(TestContext ctx) {
        JsonValue blip = Steps.upload("/api/audio/upload?kind=effect&name=TEST%20loop%20blip", Steps.sine(ctx.tmp().resolve("blip.mp3"), "sine=f=660:duration=0.4"), "blip.mp3");
        JsonValue hum = Steps.upload("/api/audio/upload?kind=effect&name=TEST%20long%20hum", Steps.sine(ctx.tmp().resolve("hum.mp3"), "sine=f=440:duration=2.5"), "hum.mp3");
        JsonValue p = Steps.project("TEST lasting sfx p");
        JsonValue r = Api.newReel(p.str("id"), "TEST lasting sfx v", List.of("a"));
        String rid = r.str("id"), c0 = r.get("clips").get(0).str("id"), times = "/api/reels/" + rid + "/sfx-times", b = blip.str("id"), h = hum.str("id");
        // checked: how long it plays, whether it loops, how far into a loop it already was
        for (JsonValue bad : List.of(JsonValue.obj("audio", b, "at", 1, "secs", 0), JsonValue.obj("audio", b, "at", 1, "secs", 500), JsonValue.obj("audio", b, "at", 1, "secs", "2"),
                JsonValue.obj("audio", b, "at", 1, "loop", "yes", "secs", 2), JsonValue.obj("audio", b, "at", 1, "loop", true), JsonValue.obj("audio", b, "at", 1, "secs", 2, "skip", -1)))
            eq(post(times, JsonValue.obj("clips", JsonValue.obj(c0, JsonValue.arr(bad)))), 400, bad);
        // a 0.4 s blip that loops from 0.5 s for 2 s (heard all through, past its own 0.4 s), and a 2.5 s hum from 3.5 s that stops with its 1 s step
        JsonValue kept = JsonValue.arr(JsonValue.obj("audio", b, "at", 0.5, "secs", 2, "loop", true), JsonValue.obj("audio", h, "at", 3.5, "secs", 1));
        ok(times, JsonValue.obj("clips", JsonValue.obj(c0, kept)));
        check(Api.reel(rid).get("clips").get(0).get("sfx_times").is(kept), Api.reel(rid).get("clips").get(0).opt("sfx_times"));
        Api.importAndWait(r, 0, Media.makeVideo(ctx.tmp().resolve("lasting.mp4"), 1080, 1920, 6, false, 30));
        Path made = ctx.data.resolve(Api.built(r).str("final"));
        double before = loud(made, 0.1), early = loud(made, 1.0), late = loud(made, 2.0), after = loud(made, 2.8), hum1 = loud(made, 3.8), cut = loud(made, 4.8);
        check(before < -50 && early > -30 && late > -30 && after < -50, "the loop", before, early, late, after);
        check(hum1 > -30 && cut < -50, "the hum stops with its step", hum1, cut);
        Steps.drop(r, p);
    }
}
