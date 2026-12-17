package pixelstudios.web.voices;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.nio.file.Path;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** What follows when a voice or a voice piece changes. Test groups: voice_followers, voice_piece_removed. */
final class VoiceChangeTests {
    private VoiceChangeTests() {}

    /** Code review 2026-12-08 #21: scenes set to "same voice as the scene before" get Needs remake when that voice changes. */
    static void voiceFollowers(TestContext ctx) {
        JsonValue m = Steps.standIn(ctx, "rv21", "voice", JsonValue.obj("languages", JsonValue.arr("en"), "voices", JsonValue.arr("v1", "v2"))).m();
        JsonValue p = Steps.project("TEST rv21", "voice_model", m.str("id"));
        p = ok("/api/projects", JsonValue.obj("id", p.str("id"), "voices", JsonValue.arr(JsonValue.obj("name", "A", "voice", "v1", "default", true), JsonValue.obj("name", "B", "voice", "v2"))));
        JsonValue vs = Steps.projectNow(p.str("id")).get("voices");
        JsonValue r = Api.newReel(p.str("id"), "TEST rv21 v", List.of("a", "b", "c"));
        String rid = r.str("id");
        List<String> c = Steps.ids(r.get("clips"));
        String c0 = c.get(0), c1 = c.get(1), c2 = c.get(2), clips = "/api/reels/" + rid + "/clips/";
        try {
            ok(clips + c0, JsonValue.obj("narration", "One two.", "voice_pick", vs.get(0).str("id")));
            ok(clips + c1, JsonValue.obj("narration", "Three four.", "voice_pick", "same"));
            ok(clips + c2, JsonValue.obj("narration", "Five six.", "voice_pick", "same"));
            for (String one : c) ok(clips + one + "/voice", JsonValue.obj());
            check(!reel(rid).get("clips").any(x -> x.truthy("voice_remake")));
            ok(clips + c0, JsonValue.obj("voice_pick", vs.get(1).str("id")));
            Map<String, JsonValue> cs = new LinkedHashMap<>();
            for (JsonValue x : reel(rid).get("clips")) cs.put(x.str("id"), x);
            check(cs.get(c0).truthy("voice_remake") && cs.get(c1).truthy("voice_remake") && cs.get(c2).truthy("voice_remake"),
                    cs.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue().opt("voice_remake")).toList());
        } finally {
            Steps.drop(r, p);
            Api.delete("/api/local-models/" + m.str("id"));
        }
    }
    /**
     * Code review 2026-12-08 #22: a voice piece taken off leaves its time behind no more (it still played); a missing
     * piece is named in the build's refusal, which says to give that piece another audio.
     */
    static void voicePieceRemoved(TestContext ctx) {
        Path tmp = ctx.tmp();
        List<String> ids = new ArrayList<>();
        for (String[] piece : new String[][] {{"A", "500"}, {"B", "700"}}) {
            String n = piece[0];
            Path wav = Steps.sine(tmp.resolve("rv22" + n + ".wav"), "sine=f=" + piece[1] + ":duration=0.6");
            JsonValue a = Steps.send("/api/audio/upload?kind=voice&name=TEST%20rv22%20" + n, Text.bytes(wav), n + ".wav").json();
            ids.add(Steps.under(a, "audio").str("id"));
        }
        Steps.Made made = Steps.feReel(ctx, "rv22", 1);
        String rid = made.r().str("id"), cid = made.r().get("clips").get(0).str("id");
        String clip = "/api/reels/" + rid + "/clips/" + cid;
        try {
            Steps.upload(clip + "/voice/upload", tmp.resolve("rv22A.wav"), "v.wav");
            ok(clip, JsonValue.obj("voice_more", JsonValue.arr(JsonValue.obj("audio", ids.get(0), "start", "after", "offset", 0.2))));
            ok("/api/reels/" + rid + "/sfx-times", JsonValue.obj("clips", JsonValue.obj(), "voices", JsonValue.obj(cid, JsonValue.arr(JsonValue.obj("audio", ids.get(0), "at", 0.8)))));
            ok(clip, JsonValue.obj("voice_more", JsonValue.arr(JsonValue.obj("audio", ids.get(1), "start", "after", "offset", 0.2))));
            JsonValue times = reel(rid).get("clips").byId(cid).opt("voice_times");
            check(!times.truthy() || times.all(x -> !x.str("audio").equals(ids.get(0))), "the old piece's time is kept");
            JsonValue gone = state().get("audio").byId(ids.get(1));
            Steps.unlink(ctx.data.resolve(gone.str("file")));   // its file gone (a piece in use can't be deleted any more)
            Http.Res d = Http.call("POST", "/api/reels/" + rid + "/build", JsonValue.obj());
            String msg = d.json().toString();
            check(d.status() != 200 && msg.contains("voice 2 of scene 1"), d);
        } finally {
            Steps.drop(made.r(), made.p());
            for (String i : ids) Http.call("DELETE", "/api/audio/" + i);
        }
    }
}
