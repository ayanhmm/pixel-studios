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
import testsupport.helpers.J;
import testsupport.helpers.Http;
import testsupport.helpers.Ctx;
import testsupport.helpers.Api;

/** What follows when a voice or a voice piece changes. Test groups: voice_followers, voice_piece_removed. */
final class VoiceChangeTests {
    private VoiceChangeTests() {}

    /** Code review 2026-12-08 #21: scenes set to "same voice as the scene before" get Needs remake when that voice changes. */
    static void voiceFollowers(Ctx ctx) {
        J m = Steps.standIn(ctx, "rv21", "voice", J.obj("languages", J.arr("en"), "voices", J.arr("v1", "v2"))).m();
        J p = Steps.project("TEST rv21", "voice_model", m.str("id"));
        p = ok("/api/projects", J.obj("id", p.str("id"), "voices", J.arr(J.obj("name", "A", "voice", "v1", "default", true), J.obj("name", "B", "voice", "v2"))));
        J vs = Steps.projectNow(p.str("id")).get("voices");
        J r = Api.newReel(p.str("id"), "TEST rv21 v", List.of("a", "b", "c"));
        String rid = r.str("id");
        List<String> c = Steps.ids(r.get("clips"));
        String c0 = c.get(0), c1 = c.get(1), c2 = c.get(2), clips = "/api/reels/" + rid + "/clips/";
        try {
            ok(clips + c0, J.obj("narration", "One two.", "voice_pick", vs.get(0).str("id")));
            ok(clips + c1, J.obj("narration", "Three four.", "voice_pick", "same"));
            ok(clips + c2, J.obj("narration", "Five six.", "voice_pick", "same"));
            for (String one : c) ok(clips + one + "/voice", J.obj());
            check(!reel(rid).get("clips").any(x -> x.truthy("voice_remake")));
            ok(clips + c0, J.obj("voice_pick", vs.get(1).str("id")));
            Map<String, J> cs = new LinkedHashMap<>();
            for (J x : reel(rid).get("clips")) cs.put(x.str("id"), x);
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
    static void voicePieceRemoved(Ctx ctx) {
        Path tmp = ctx.tmp();
        List<String> ids = new ArrayList<>();
        for (String[] piece : new String[][] {{"A", "500"}, {"B", "700"}}) {
            String n = piece[0];
            Path wav = Steps.sine(tmp.resolve("rv22" + n + ".wav"), "sine=f=" + piece[1] + ":duration=0.6");
            J a = Steps.send("/api/audio/upload?kind=voice&name=TEST%20rv22%20" + n, Text.bytes(wav), n + ".wav").json();
            ids.add(Steps.under(a, "audio").str("id"));
        }
        Steps.Made made = Steps.feReel(ctx, "rv22", 1);
        String rid = made.r().str("id"), cid = made.r().get("clips").get(0).str("id");
        String clip = "/api/reels/" + rid + "/clips/" + cid;
        try {
            Steps.upload(clip + "/voice/upload", tmp.resolve("rv22A.wav"), "v.wav");
            ok(clip, J.obj("voice_more", J.arr(J.obj("audio", ids.get(0), "start", "after", "offset", 0.2))));
            ok("/api/reels/" + rid + "/sfx-times", J.obj("clips", J.obj(), "voices", J.obj(cid, J.arr(J.obj("audio", ids.get(0), "at", 0.8)))));
            ok(clip, J.obj("voice_more", J.arr(J.obj("audio", ids.get(1), "start", "after", "offset", 0.2))));
            J times = reel(rid).get("clips").byId(cid).opt("voice_times");
            check(!times.truthy() || times.all(x -> !x.str("audio").equals(ids.get(0))), "the old piece's time is kept");
            J gone = state().get("audio").byId(ids.get(1));
            Steps.unlink(ctx.data.resolve(gone.str("file")));   // its file gone (a piece in use can't be deleted any more)
            Http.Res d = Http.call("POST", "/api/reels/" + rid + "/build", J.obj());
            String msg = d.json().toString();
            check(d.status() != 200 && msg.contains("voice 2 of scene 1"), d);
        } finally {
            Steps.drop(made.r(), made.p());
            for (String i : ids) Http.call("DELETE", "/api/audio/" + i);
        }
    }
}
