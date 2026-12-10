package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Http;
import helpers.J;
import helpers.Text;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Api.state;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: rv21, rv22, rv24 (voices and imports). */
final class Rv21Tests {
    private Rv21Tests() {}

    /** Code review 2026-12-08 #21: scenes set to "same voice as the scene before" get Needs remake when that voice changes. */
    static void rv21(Ctx ctx) {
        J m = Shared.standIn(ctx, "rv21", "voice", J.obj("languages", J.arr("en"), "voices", J.arr("v1", "v2"))).m();
        J p = Shared.project("TEST rv21", "voice_model", m.str("id"));
        p = ok("/api/projects", J.obj("id", p.str("id"), "voices", J.arr(J.obj("name", "A", "voice", "v1", "default", true), J.obj("name", "B", "voice", "v2"))));
        J vs = Shared.projectNow(p.str("id")).get("voices");
        J r = Api.newReel(p.str("id"), "TEST rv21 v", List.of("a", "b", "c"));
        String rid = r.str("id");
        List<String> c = Shared.ids(r.get("clips"));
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
            Shared.drop(r, p);
            Api.delete("/api/local-models/" + m.str("id"));
        }
    }

    /**
     * Code review 2026-12-08 #22: a voice piece taken off leaves its time behind no more (it still played); a missing
     * piece is named in the build's refusal, which says to give that piece another audio.
     */
    static void rv22(Ctx ctx) {
        Path tmp = ctx.tmp();
        List<String> ids = new ArrayList<>();
        for (String[] piece : new String[][] {{"A", "500"}, {"B", "700"}}) {
            String n = piece[0];
            Path wav = Shared.sine(tmp.resolve("rv22" + n + ".wav"), "sine=f=" + piece[1] + ":duration=0.6");
            J a = Shared.send("/api/audio/upload?kind=voice&name=TEST%20rv22%20" + n, Text.bytes(wav), n + ".wav").json();
            ids.add(Shared.under(a, "audio").str("id"));
        }
        Shared.Made made = Shared.feReel(ctx, "rv22", 1);
        String rid = made.r().str("id"), cid = made.r().get("clips").get(0).str("id");
        String clip = "/api/reels/" + rid + "/clips/" + cid;
        try {
            Shared.upload(clip + "/voice/upload", tmp.resolve("rv22A.wav"), "v.wav");
            ok(clip, J.obj("voice_more", J.arr(J.obj("audio", ids.get(0), "start", "after", "offset", 0.2))));
            ok("/api/reels/" + rid + "/sfx-times", J.obj("clips", J.obj(), "voices", J.obj(cid, J.arr(J.obj("audio", ids.get(0), "at", 0.8)))));
            ok(clip, J.obj("voice_more", J.arr(J.obj("audio", ids.get(1), "start", "after", "offset", 0.2))));
            J times = reel(rid).get("clips").byId(cid).opt("voice_times");
            check(!times.truthy() || times.all(x -> !x.str("audio").equals(ids.get(0))), "the old piece's time is kept");
            J gone = state().get("audio").byId(ids.get(1));
            Shared.unlink(ctx.data.resolve(gone.str("file")));   // its file gone (a piece in use can't be deleted any more)
            Http.Res d = Http.call("POST", "/api/reels/" + rid + "/build", J.obj());
            String msg = d.json().toString();
            check(d.status() != 200 && msg.contains("voice 2 of scene 1"), d);
        } finally {
            Shared.drop(made.r(), made.p());
            for (String i : ids) Http.call("DELETE", "/api/audio/" + i);
        }
    }

    /**
     * Code review 2026-12-08 #24: an import's check sees the file's own video settings (here its Components →
     * Elements), as the import puts them on before the scenes: no "isn't one of this video's ready elements" for them.
     */
    static void rv24(Ctx ctx) {
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#39c\"/></svg>";
        J b = ok("/api/images/code", J.obj("name", "TEST rv24 leaf", "svg", sq, "tags", "thing"));
        J pr = Shared.project("TEST rv24", "template", "story-card");
        J r = Api.newReel(pr.str("id"), "TEST rv24 v", List.of("a"));
        String imp = "/api/reels/" + r.str("id") + "/import";
        try {
            J doc = J.obj("elements", J.arr(J.obj("name", "Leaves", "element", "el-drift", "image", b.str("id"))),
                    "scenes", J.arr(J.obj("id", r.get("clips").get(0).str("id"), "elements", J.arr(J.obj("element", "el-drift", "image", b.str("id"))))));
            J chk = ok(imp, J.obj("doc", doc));
            check(chk.get("issues").filter(i -> i.str("id").contains(".elements[")).isEmpty(), chk.get("issues"));
            ok(imp, J.obj("doc", doc, "apply", true));
            J els = reel(r.str("id")).get("clips").get(0).opt("elements");
            eq(els.truthy() ? els.map(e -> e.str("element")) : List.of(), List.of("el-drift"));
        } finally {
            Shared.drop(r, pr);
            Api.delete("/api/images/" + b.str("id"));
        }
    }
}
