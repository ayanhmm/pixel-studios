package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Http;
import helpers.J;
import helpers.Text;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Check.check;

/** Test groups: rv25, rv26, rv27 (imports and template copies). */
final class Rv25Tests {
    private Rv25Tests() {}

    private static J track(String name) { return J.obj("doc", J.obj("audio", J.obj("tracks", J.arr(J.obj("track", name))))); }

    /**
     * Code review 2026-12-08 #25: a sound named in Hindi isn't taken for another with no Latin letters (every such name
     * came out empty, so they all matched).
     */
    static void rv25(Ctx ctx) {
        Path wav = Shared.sine(ctx.tmp().resolve("rv25.wav"), "sine=f=300:duration=0.5");
        J a = Shared.send("/api/audio/upload?kind=music&name=" + Text.quote("बारिश"), Text.bytes(wav), "rv25.wav").json();
        String aid = Shared.under(a, "audio").str("id");
        J pr = Shared.project("TEST rv25");
        J r = Api.newReel(pr.str("id"), "TEST rv25 v", List.of("a"));
        String imp = "/api/reels/" + r.str("id") + "/import";
        try {
            J chk = ok(imp, track("महल"));
            check(chk.get("issues").any(i -> (i.has("message") ? i.str("message") : i.toString()).contains("महल")), chk);
            J chk2 = ok(imp, track("बारिश"));
            check(chk2.get("issues").filter(i -> i.str("id").contains("tracks")).isEmpty(), chk2.get("issues"));
        } finally {
            Shared.drop(r, pr);
            Http.call("DELETE", "/api/audio/" + aid);
        }
    }

    /**
     * Code review 2026-12-08 #26: an import with more than 40 video cards keeps the first 40 (with a note) and the
     * rest of the video's settings; it used to lose them all.
     */
    static void rv26(Ctx ctx) {
        J pr = Shared.project("TEST rv26");
        J r = Api.newReel(pr.str("id"), "TEST rv26 v", List.of("a"));
        String imp = "/api/reels/" + r.str("id") + "/import";
        try {
            List<J> cards = new ArrayList<>();
            for (int i = 0; i < 41; i++) cards.add(J.obj("name", "Card " + i));
            J doc = J.obj("title", "TEST rv26 imported", "videos", cards);
            J chk = ok(imp, J.obj("doc", doc));
            check(chk.get("issues").any(i -> i.str("id").equals("videos.max")), chk.get("issues"));
            ok(imp, J.obj("doc", doc, "apply", true));
            J rr = reel(r.str("id"));
            check(rr.str("title").equals("TEST rv26 imported") && rr.get("videos").size() == 40, rr.str("title"), rr.get("videos").size());
        } finally {
            Shared.drop(r, pr);
        }
    }

    /**
     * Code review 2026-12-08 #27: copying a template through the API (POST /templates {from}) keeps the parts the body
     * leaves out (its instructions, motion on top, …), as ⧉ Duplicate does.
     */
    static void rv27(Ctx ctx) {
        J t = ok("/api/templates", J.obj("name", "TEST rv27 (delete me)", "from", "story-card", "instructions_own", "Slow and calm.", "bg_motion", J.arr("rain")));
        J c = null;
        try {
            c = ok("/api/templates", J.obj("name", "TEST rv27 copy (delete me)", "from", t.str("id")));
            check(c.opt("instructions_own").is("Slow and calm.") && c.opt("bg_motion").is(List.of("rain")), c);
            J c2 = ok("/api/templates", J.obj("name", "TEST rv27 copy 2 (delete me)", "from", t.str("id"), "bg_motion", J.arr()));
            check(!c2.truthy("bg_motion") && c2.opt("instructions_own").is("Slow and calm."), c2);   // what the body sends wins
            Api.delete("/api/templates/" + c2.str("id"));
        } finally {
            if (c != null) Api.delete("/api/templates/" + c.str("id"));
            Api.delete("/api/templates/" + t.str("id"));
        }
    }
}
