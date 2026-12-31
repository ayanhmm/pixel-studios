package addontests.audiobridge;

import pixelstudios.web.addons.Support;
import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TempDirs;
import testsupport.helpers.TestContext;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group: audio_bridge_cuts (2026-12-30, owner). A video of 20 scenes cut to a made-up drum song: every cut lands within
 * a frame of a beat (counted from the video's start); the song becomes the video's music from the part's start; each scene
 * gets the song's beats as moments from its own start; other music is only replaced when asked (409 first); one Undo puts
 * everything back; Suggest cuts saves nothing until applied; turning it off keeps the cuts; the video's export keeps the
 * setting and the marks; bad settings and unknown videos are refused.
 */
final class AudioBridgeCutsTests {
    private AudioBridgeCutsTests() {}

    static final String B = "/api/audio-bridge/", FRAME_OK = "within a frame";

    static void cuts(TestContext ctx) {
        Path tmp = TempDirs.make("ps-abc-");
        String song = AudioBridgeTests.upload(tmp, "TEST abc drums", AudioBridgeTests.DRUMS.replace(":d=20", ":d=60"), "music");
        String other = AudioBridgeTests.upload(tmp, "TEST abc other", "sine=frequency=330:duration=8", "music");
        ok(B + "find", JsonValue.obj("audio", song));
        eq(AudioBridgeTests.waitFor().str("state"), "done");
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST abc", "topic", "t", "site", "kling", "format", "vertical"));
        List<Object> prompts = new ArrayList<>();
        String[] words = {"one two", "one two three four five six", "one two three", "one two three four five six seven eight nine"};
        for (int i = 0; i < 20; i++) prompts.add(JsonValue.obj("visual", "drum " + i, "narration", words[i % 4]));
        String rid = ok("/api/reels", JsonValue.obj("project_id", p.str("id"), "title", "Cuts", "prompts", JsonValue.arr(prompts.toArray()))).str("id");
        String v = B + "videos/" + rid;

        JsonValue st = Api.get(v);
        check(!st.has("audio_bridge") || st.get("audio_bridge").str() == null, "not cut to a song yet");
        eq(st.get("scenes").size(), 20);

        // other music: asked about first, replaced only when asked
        ok("/api/reels/" + rid, JsonValue.obj("background_music", JsonValue.obj("id", other)));
        eq(Calls.post(v + "/cut", JsonValue.obj("audio", song, "from", 0.25)), 409);
        check(reel(rid).has("background_music"), "nothing changed before the yes");
        JsonValue cut = ok(v + "/cut", JsonValue.obj("audio", song, "from", 0.25, "replace", true));
        JsonValue r = reel(rid);
        JsonValue music = r.get("background_music");   // (2026-12-31) the song is the video's Video music
        eq(music.str("id"), song);
        eq(music.dbl("from"), 0.25);
        check(!music.truthy("loop") && !r.has("audio"), "once, and no track of its own");
        eq(r.get("audio_bridge").str("audio"), song);

        // every cut is within a frame of a beat: the song's beats from 0.25 s are every half second from 0 in the video
        double at = 0;
        for (int i = 0; i < 20; i++) {
            JsonValue c = r.get("clips").get(i);
            double len = c.dbl("length");
            check(Math.abs(len * 30 - Math.rint(len * 30)) < 0.01, "a whole number of frames", len);
            if (i > 0 && at < 59.5) check(Math.abs(at / 0.5 - Math.rint(at / 0.5)) * 0.5 <= 1.0 / 30 + 1e-6, FRAME_OK, i, at);
            if (at < 59) check(c.get("time_marks").get("beats").get("times").size() > 0, "the scene's beats", i);
            if (at < 59) eq(c.get("time_marks").get("beats").str("label"), "The song's beats");
            if (i > 0 && at < 59.5) check(c.get("time_marks").get("beats").get("times").get(0).dbl() <= 1.0 / 30, "its first beat is where it starts", i);
            at += len;
        }
        for (int i = 0; i < 20; i++) check(!Api.get(v).get("scenes").get(i).truthy("off_beat"), "none off the beat", i);

        // one Undo puts back the lengths, the background music and no setting
        ok(v + "/restore", JsonValue.obj("before", cut.get("before")));
        r = reel(rid);
        eq(r.get("background_music").str("id"), other);
        check(!r.has("audio_bridge"), "no setting");
        check(!r.get("clips").get(0).has("time_marks"), "the marks are gone again");
        check(!r.get("clips").get(0).has("length"), "its length is the voice's own again");

        // Suggest cuts: nothing saved until applied
        ok(v + "/cut", JsonValue.obj("audio", song, "from", 0.25, "replace", true));
        JsonValue lengthsBefore = reel(rid).get("clips");
        JsonValue sg = ok(v + "/suggest", JsonValue.obj("every", 4, "shortest", 1.5, "keep", JsonValue.arr(lengthsBefore.get(2).str("id"))));
        eq(reel(rid).get("clips").get(1).dbl("length"), lengthsBefore.get(1).dbl("length"));
        eq(sg.get("lengths").dbl(lengthsBefore.get(2).str("id")), lengthsBefore.get(2).dbl("length"));
        ok(v + "/cut", JsonValue.obj("audio", song, "from", 0.25, "lengths", sg.get("lengths"), "replace", true));
        at = 0;
        for (int i = 0; i < 19; i++) { at += reel(rid).get("clips").get(i).dbl("length"); if (at < 59.5) check(Math.abs(at / 0.5 - Math.rint(at / 0.5)) * 0.5 <= 1.0 / 30 + 1e-6, "suggested " + FRAME_OK, i, at); }
        check(Calls.post(v + "/suggest", JsonValue.obj("every", 3)) == 400);

        // the video's export keeps the setting and the marks
        JsonValue doc = Api.get("/api/reels/" + rid + "/export");
        eq(doc.get("audio_bridge").str("audio"), "TEST abc drums");   // (2026-12-30) by its name (videoFieldOut)
        check(doc.get("scenes").get(0).get("time_marks").has("beats"), doc.get("scenes").get(0));

        // a reorder: the marks follow where each scene now starts
        ok("/api/reels/" + rid + "/order", JsonValue.obj("clip_ids", JsonValue.arr(reverse(reel(rid).get("clips").strs("id")).toArray())));
        check(ok(v + "/marks").truthy("changed"), "written again");
        check(!ok(v + "/marks").truthy("changed"), "only when something changed");
        check(Api.get(v).get("scenes").get(1).get("start").dbl() > 0);

        // turning it off keeps the cuts and the music
        double kept = reel(rid).get("clips").get(0).dbl("length");
        ok(v + "/off");
        r = reel(rid);
        check(!r.has("audio_bridge"), "off");
        eq(r.get("clips").get(0).dbl("length"), kept);
        eq(r.get("background_music").str("id"), song);

        // (2026-12-31) a video cut before the song was its Video music has it as a track: it moves, with its volume, at the next cut
        ok("/api/reels/" + rid, JsonValue.obj("background_music", null, "audio", JsonValue.obj("clip_volume", 80, "tracks", JsonValue.arr(JsonValue.obj("id", song, "volume", 45, "offset", 0.25, "fade_out", 1)))));
        ok(v + "/cut", JsonValue.obj("audio", song, "from", 0.25, "to", 40));
        r = reel(rid);
        eq(r.get("background_music").dbl("volume"), 45.0);
        eq(r.get("background_music").dbl("to"), 40.0);
        eq(r.get("audio").get("tracks").size(), 0);
        eq(r.get("audio").dbl("clip_volume"), 80.0);
        ok("/api/reels/" + rid, JsonValue.obj("background_music", JsonValue.obj("id", song, "volume", 30, "from", 0.25)));
        ok(v + "/cut", JsonValue.obj("audio", song, "from", 0.25));
        eq(reel(rid).get("background_music").dbl("volume"), 30.0);   // chosen in the card: kept
        for (JsonValue wrong : List.of(JsonValue.obj("id", song, "from", -1), JsonValue.obj("id", song, "from", 5, "to", 5.2), JsonValue.obj("id", song, "loop", "yes")))
            eq(Calls.post("/api/reels/" + rid, JsonValue.obj("background_music", wrong)), 400);
        ok(v + "/off");

        // (2026-12-31) a song not used yet can be looked at first, and turning it off can put the lengths back
        String c0 = reel(rid).get("clips").get(0).str("id");
        ok("/api/reels/" + rid + "/clips/" + c0, JsonValue.obj("length", 3.3));
        double own1 = Api.get(v).get("scenes").get(1).dbl("length");
        JsonValue look = ok(v + "/suggest", JsonValue.obj("audio", song, "from", 0.25, "every", 0));
        check(look.get("beats").size() > 100 && look.get("strong").size() > 20, "the song's beats, to draw");
        check(!reel(rid).has("audio_bridge"), "nothing saved");
        eq(Calls.post(v + "/suggest", JsonValue.obj("audio", song, "from", -2, "every", 0)), 400);
        ok(v + "/cut", JsonValue.obj("audio", song, "from", 0.25, "lengths", look.get("lengths"), "replace", true));
        eq(reel(rid).get("audio_bridge").get("was").dbl(c0), 3.3);
        ok(v + "/cut", JsonValue.obj("audio", song, "from", 1, "replace", true));
        eq(reel(rid).get("audio_bridge").get("was").dbl(c0), 3.3);   // still from before the first cut
        check(!Api.get("/api/reels/" + rid + "/export").get("audio_bridge").has("was"), "scene ids stay here");
        JsonValue back = ok(v + "/off", JsonValue.obj("put_back", true));
        eq(reel(rid).get("clips").get(0).dbl("length"), 3.3);
        eq(Api.get(v).get("scenes").get(1).dbl("length"), own1);
        ok(v + "/restore", JsonValue.obj("before", back.get("before")));
        check(reel(rid).has("audio_bridge"), "Undo brings it back");
        ok(v + "/off");

        // refused
        eq(Calls.post("/api/reels/" + rid, JsonValue.obj("audio_bridge", JsonValue.obj("audio", song, "from", -1))), 400);
        eq(Calls.post("/api/reels/" + rid, JsonValue.obj("audio_bridge", JsonValue.obj("audio", song, "snap", "sideways"))), 400);
        eq(Calls.post(v + "/cut", JsonValue.obj("audio", "nope", "from", 0)), 404);
        eq(Calls.post(B + "videos/r-nope/cut", JsonValue.obj("audio", song, "from", 0)), 404);
        eq(Calls.post(v + "/cut", JsonValue.obj("audio", song, "from", 0, "lengths", JsonValue.obj("x", 0.1))), 400);
        eq(Calls.post(v + "/restore", JsonValue.obj("before", "x")), 400);
        eq(Support.status("GET", B + "videos/r-nope", null), 404);

        // (2026-12-30) a video document names the song, so a copy in another studio finds its own; an unknown song leaves the cut out
        ok(v + "/cut", JsonValue.obj("audio", song, "from", 0.25, "replace", true));
        JsonValue exp = Api.get("/api/reels/" + rid + "/export");
        eq(exp.get("audio_bridge").str("audio"), "TEST abc drums");
        String copy = ok("/api/reels", JsonValue.obj("project_id", p.str("id"), "title", "Cuts copy", "prompts", JsonValue.arr(JsonValue.obj("visual", "a", "narration", "one")))).str("id");
        ok("/api/reels/" + copy + "/import", JsonValue.obj("doc", JsonValue.obj("audio_bridge", exp.get("audio_bridge")), "apply", true));
        eq(reel(copy).get("audio_bridge").str("audio"), song);
        JsonValue lost = ok("/api/reels/" + copy + "/import", JsonValue.obj("doc", JsonValue.obj("audio_bridge", JsonValue.obj("audio", "TEST no such song", "from", 0))));
        check(lost.get("issues").any(i -> i.str("problem").contains("TEST no such song")), lost.get("issues"));
        Api.delete("/api/reels/" + copy);
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + p.str("id"));
    }

    static List<String> reverse(List<String> l) { List<String> o = new ArrayList<>(l); java.util.Collections.reverse(o); return o; }
}
