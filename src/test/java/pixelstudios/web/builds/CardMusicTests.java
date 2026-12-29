package pixelstudios.web.builds;

import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.Steps;
import testsupport.helpers.TestContext;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;

import static testsupport.helpers.Api.importAndWait;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: card_music. */
final class CardMusicTests {
    private CardMusicTests() {}

    /**
     * (2026-12-28, owner: "make them play") a scene's Audio card with a track is heard under that scene in the compiled video:
     * nowhere without a track, on through scenes in a row, quieter while a voice speaks, silent when the video has music of its own.
     */
    static void cardMusic(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Card music", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        JsonValue r = newReel(p.str("id"), "Card music", List.of("a", "b", "c"));
        String rid = r.str("id"), video = "/api/reels/" + rid, low = null, high = null;
        try {
            Path tmp = ctx.tmp(), silent = tmp.resolve("cm.mp4");
            Programs.must("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "testsrc=s=540x960:r=30:d=4", "-f", "lavfi", "-i", "anullsrc=r=48000:cl=stereo", "-t", "4", "-pix_fmt", "yuv420p", silent);
            for (int i = 0; i < 3; i++) importAndWait(r, i, silent);
            low = sound(tmp, "low", 400); high = sound(tmp, "high", 3000);
            JsonValue made = reel(rid).get("clips");
            List<String> clips = java.util.stream.IntStream.range(0, 3).mapToObj(i -> video + "/clips/" + made.get(i).str("id")).toList();
            ok(video + "/build?wait=1");
            check(!reel(rid).truthy("final_stale") && reel(rid).str("music_from").isEmpty(), "compiled, with no music of its own");
            check(level(ctx, rid, 400, 1, 2) < -60, "a card without a track plays nothing");

            JsonValue on = JsonValue.obj("template_settings", JsonValue.obj("sound", JsonValue.obj("track", low, "volume", 50, "fade", 0)));
            ok(clips.get(0), on);
            check(reel(rid).truthy("final_stale"), "a card's new track: compile again");
            ok(clips.get(0), JsonValue.obj("template_settings", JsonValue.obj()));
            check(!reel(rid).truthy("final_stale"), "taken back: the compiled video is right again");
            // the first two scenes share a card, the third has another track
            ok(clips.get(0), on); ok(clips.get(1), on);
            ok(clips.get(2), JsonValue.obj("overrides", JsonValue.obj("sound", "Epic"), "template_settings", JsonValue.obj("sound", JsonValue.obj("track", high, "volume", 50, "fade", 0))));
            eq(reel(rid).get("clips").get(2).str("sound_effective"), "epic");
            ok(video + "/build?wait=1");
            check(!reel(rid).truthy("final_stale"), "compiled with its cards");
            double plain = level(ctx, rid, 400, 1, 2);
            check(plain > -40 && Math.abs(level(ctx, rid, 400, 3.8, 4.2) - plain) < 1.5, "one piece over the cut", plain, level(ctx, rid, 400, 3.8, 4.2));
            check(level(ctx, rid, 3000, 9, 10) > -40 && level(ctx, rid, 400, 9, 10) < plain - 20 && level(ctx, rid, 3000, 1, 2) < plain - 20, "each track only in its scenes");

            // a voice in the second scene: the music goes down there and comes back
            Steps.upload(clips.get(1) + "/voice/upload", Steps.sine(tmp.resolve("cm-voice.wav"), "sine=f=9000:duration=2"), "v.wav");
            ok(video + "/build?wait=1");
            double under = level(ctx, rid, 400, 4.8, 5.8);
            check(under < plain - 5 && under > plain - 12 && Math.abs(level(ctx, rid, 400, 1, 2) - plain) < 1.5, "quieter under the voice", plain, under);
            JsonValue loud = JsonValue.obj("template_settings", JsonValue.obj("sound", JsonValue.obj("track", low, "volume", 50, "fade", 0, "duck", "no")));
            ok(clips.get(0), loud); ok(clips.get(1), loud);
            ok(video + "/build?wait=1");
            check(Math.abs(level(ctx, rid, 400, 4.8, 5.8) - plain) < 1.5, "a card that says no stays as loud");

            // trimmed: the cards follow the scenes as they are joined
            ok(clips.get(0), JsonValue.obj("edit", JsonValue.obj("start", 0, "end", 2)));
            ok(clips.get(1), JsonValue.obj("edit", JsonValue.obj("start", 0, "end", 2)));
            ok(video + "/build?wait=1");
            check(level(ctx, rid, 3000, 5, 6) > -40 && level(ctx, rid, 400, 5, 6) < plain - 20, "the third scene's track starts at 4 s now");

            // music of its own: only that plays
            ok(video, JsonValue.obj("background_music", JsonValue.obj("id", high, "volume", 50, "fade_in", 0, "fade_out", 0)));
            eq(reel(rid).str("music_from"), "background");
            ok(video + "/build?wait=1");
            check(level(ctx, rid, 400, 0.5, 1.5) < plain - 20 && level(ctx, rid, 3000, 0.5, 1.5) > -40, "never two musics at once");
            ok(video, JsonValue.obj("background_music", null));

            // the card the video picked plays in every scene that has no change of its own
            for (String c : clips) ok(c, JsonValue.obj("overrides", JsonValue.obj(), "template_settings", JsonValue.obj()));
            ok(video, JsonValue.obj("sound", "No music"));
            check(reel(rid).get("clips").all(c -> c.str("sound_effective").equals("no-music")), "the video's card");
            // (2026-12-29) its project's, when it picks none; the video's wins
            ok("/api/projects", JsonValue.obj("id", reel(rid).get("project_id"), "sound", "Epic"));
            check(reel(rid).get("clips").all(c -> c.str("sound_effective").equals("no-music")), "the video's wins over the project's");
            ok(video, JsonValue.obj("sound", null));
            check(reel(rid).get("clips").all(c -> c.str("sound_effective").equals("epic")), "the project's card");
            ok("/api/projects", JsonValue.obj("id", reel(rid).get("project_id"), "sound", null));
        } finally {
            Steps.drop(r, p);
            for (String a : new String[]{low, high}) if (a != null) Http.call("DELETE", "/api/audio/" + a);
        }
    }

    private static String sound(Path tmp, String name, int hz) {
        Path f = Steps.sine(tmp.resolve("cm-" + name + ".wav"), "sine=f=" + hz + ":duration=3");
        return Steps.under(Steps.send("/api/audio/upload?kind=music&name=TEST%20cm%20" + name, Text.bytes(f), "m.wav").json(), "audio").str("id");
    }

    /** How loud (dB, on average) one tone is in the compiled video between two moments. */
    private static double level(TestContext ctx, String rid, int hz, double from, double to) {
        String out = Programs.run("ffmpeg", "-hide_banner", "-ss", String.valueOf(from), "-t", String.valueOf(to - from), "-i", ctx.data.resolve(reel(rid).str("final")),
                "-af", "bandpass=f=" + hz + ":width_type=q:w=8,bandpass=f=" + hz + ":width_type=q:w=8,volumedetect", "-f", "null", "-").stderr();
        Matcher m = Text.search("mean_volume: (-?[0-9.]+|-inf) dB", out);
        check(m != null, out);
        return m.group(1).equals("-inf") ? -120 : Double.parseDouble(m.group(1));
    }
}
