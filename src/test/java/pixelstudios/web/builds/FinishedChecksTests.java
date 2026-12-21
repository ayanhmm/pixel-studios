package pixelstudios.web.builds;

import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.Steps;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.importAndWait;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: finished_checks. */
final class FinishedChecksTests {
    private FinishedChecksTests() {}

    /**
     * (2026-12-14) the compiled video checked with no model: with the video's "video_checks" on, a Compile measures it,
     * and each finding names its scene (here the second scene: 2 s of black, then 5 s of one still colour, with no sound), and the voice against the background music.
     * Off by default; Check now (POST) measures it whatever the setting; refused before it's compiled.
     */
    static void finishedChecks(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Checks project", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = newReel(p.str("id"), "Checks video", List.of("a", "b"));
        String rid = r.str("id"), video = "/api/reels/" + rid, checks = video + "/final-checks", music = null;
        try {
            eq(reel(rid).get("setup").str("video_checks"), "off");   // off by default
            eq(Steps.post(video, JsonValue.obj("video_checks", "sometimes")), 400);
            eq(Steps.post(checks + "?wait=1", null), 409);   // nothing compiled yet
            eq(get(checks).str("state"), "none");
            ok("/api/projects", JsonValue.obj("id", p.str("id"), "video_checks", "on"));   // the project's default reaches its videos
            eq(reel(rid).get("setup").str("video_checks"), "on");
            Path tmp = ctx.tmp(), good = Media.makeVideo(tmp.resolve("fc-good.mp4"), 540, 960, 3, true, 30), bad = tmp.resolve("fc-bad.mp4");
            Programs.must("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=black:s=540x960:r=30:d=2", "-f", "lavfi", "-i", "color=c=red:s=540x960:r=30:d=5",
                    "-f", "lavfi", "-i", "anullsrc=r=48000:cl=stereo", "-filter_complex", "[0][1]concat=n=2:v=1:a=0[v]", "-map", "[v]", "-map", "2:a", "-t", "7",
                    "-pix_fmt", "yuv420p", bad);
            importAndWait(r, 0, good);
            importAndWait(r, 1, bad);
            ok(video + "/build?wait=1");
            JsonValue got = waitFor(() -> { JsonValue g = get(checks); return g.str("state").equals("done") ? g : null; }, "the checks after Compile", 90);
            String second = reel(rid).get("clips").get(1).str("id"), first = reel(rid).get("clips").get(0).str("id");
            JsonValue f = got.get("findings");
            for (String kind : List.of("Black picture", "Picture not moving", "Dead air"))
                check(f.any(x -> x.str("kind").equals(kind) && x.str("clip").equals(second)), kind, f);
            check(!f.any(x -> x.str("clip").equals(first) && !x.str("kind").equals("Loudness")), "nothing wrong in the first scene", f);
            JsonValue black = f.find(x -> x.str("kind").equals("Black picture"));
            check(Math.abs(black.dbl("from") - 3) < 0.3 && black.str("text").contains("into this scene"), black);
            // the last scene's stretch can run a few frames past its planned end: there's no next scene to run into (2026-12-21)
            check(f.all(x -> !x.str("text").contains("running into the next scene")), "no next scene after the last one", f);
            // pictures of the compiled video, side by side (what Auto-pilot shows a model that sees)
            JsonValue fr = get(video + "/final-frames?at=1,4,6.5&height=160");
            check(fr.str("mime").equals("image/jpeg") && fr.str("b64").length() > 1000 && fr.get("at").size() == 3, fr.get("at"));
            eq(testsupport.helpers.Http.call("GET", video + "/final-frames?at=x").status(), 400);
            eq(testsupport.helpers.Http.call("GET", video + "/final-frames?at=1,2,3,4,5,6,7").status(), 400);
            check(got.get("scenes").size() == 2 && Math.abs(got.get("scenes").get(1).dbl("start") - 3) < 0.3, got.get("scenes"));
            check(got.get("measured").has("lufs") && !got.truthy("stale") && got.truthy("on"), got);
            // off again: the findings stay with the compiled video; Check now measures it anyway
            ok("/api/projects", JsonValue.obj("id", p.str("id"), "video_checks", null));
            eq(get(checks).opt("on").isFalse(), true);
            JsonValue now = ok(checks + "?wait=1");
            check(now.str("state").equals("done") && now.get("findings").size() == f.size(), now);
            ok(video, JsonValue.obj("video_checks", "on"));   // the video's own setting
            eq(reel(rid).get("setup").str("video_checks"), "on");
            // the voice against the music, as the build mixed them: quiet music passes; music as loud as the voice is named, with its scene
            Steps.upload(video + "/clips/" + first + "/voice/upload", Steps.sine(tmp.resolve("fc-voice.wav"), "sine=f=300:duration=2.5"), "v.wav");
            JsonValue mu = Steps.under(Steps.send("/api/audio/upload?name=TEST%20fc%20music", testsupport.helpers.Text.bytes(Steps.sine(tmp.resolve("fc-music.wav"), "sine=f=800:duration=4")), "m.wav").json(), "audio");
            music = mu.str("id");
            ok(video, JsonValue.obj("background_music", JsonValue.obj("id", music, "volume", 12)));
            ok(video + "/build?wait=1");
            JsonValue quiet = ok(checks + "?wait=1");
            JsonValue under = quiet.get("measured").get("scenes_music_under");
            check(under.any(x -> x.str("id").equals(first) && x.dbl("music_under_db") > 8) && !quiet.get("findings").any(x -> x.str("kind").equals("Voice and music")), quiet);
            ok(video, JsonValue.obj("background_music", JsonValue.obj("id", music, "volume", 100)));
            ok(video + "/build?wait=1");
            JsonValue loud = ok(checks + "?wait=1");
            check(loud.get("findings").any(x -> x.str("kind").equals("Voice and music") && x.str("clip").equals(first)), loud);
        } finally {
            Steps.drop(r, p);
            if (music != null) testsupport.helpers.Http.call("DELETE", "/api/audio/" + music);
        }
    }
}
