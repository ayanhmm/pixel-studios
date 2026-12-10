package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.J;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Api.state;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Code review 2026-12-08, findings 7-9 (one group each, so each can be seen failing on the code before its fix). */
final class Rv7Tests {
    private Rv7Tests() {}

    /**
     * Code review 2026-12-08 #7: removing your own website or open API, and one of the voice studio's own voices, moves
     * it to Recently deleted, from where it comes back as it was.
     */
    static void rv7(Ctx ctx) {
        J s = ok("/api/sites", J.obj("name", "TEST rv7 api", "url", "https://api.example.org/rv7", "kind", "images", "type", "api"));
        String sid = s.str("id");
        Api.delete("/api/sites/" + sid);
        check(!Shared.ids(state().get("sites")).contains(sid));
        J it = Shared.binItem(x -> x.str("kind").equals("site") && x.get("meta").opt("id").is(sid));
        check(it.truthy(), "the site isn't in Recently deleted");
        Shared.restore(it.str("id"));
        J back = state().get("sites").findOrNull(x -> x.str("id").equals(sid));
        check(back.truthy() && back.str("name").equals("TEST rv7 api") && back.str("url").equals("https://api.example.org/rv7"), back);
        Api.delete("/api/sites/" + sid);
        if (Api.addonThere("voice-studio")) {
            J v = ok("/api/voice-studio/voices", J.obj("name", "TEST rv7 voice", "voice", J.obj("pitch", -2))).get("voice");
            String vid = v.str("id");
            Api.delete("/api/voice-studio/voices/" + vid);
            J vit = Shared.binItem(x -> x.str("kind").equals("voice-preset") && x.get("meta").opt("voice").opt("id").is(vid));
            check(vit.truthy(), "the voice isn't in Recently deleted");
            Shared.restore(vit.str("id"));
            J vb = Api.get("/api/voice-studio/voices").get("voices").findOrNull(x -> x.str("id").equals(vid));
            check(vb.truthy() && vb.get("voice").is(J.obj("pitch", -2)), vb);
            Api.delete("/api/voice-studio/voices/" + vid);
        }
    }

    /**
     * Code review 2026-12-08 #8: a replaced thumbnail goes to Recently deleted (the answer names it: thumb_was), so ↶
     * brings the old one back instead of leaving the video with none.
     */
    static void rv8(Ctx ctx) {
        J p = Shared.project("TEST rv8");
        J r = Api.newReel(p.str("id"), "TEST rv8 v");
        String rid = r.str("id");
        try {
            Path red = Shared.png(ctx.tmp().resolve("rv8a.png"), "red");
            Shared.upload("/api/reels/" + rid + "/thumbnail/upload", red, "a.png");
            String first = reel(rid).get("thumb").str("file");
            Path blue = Shared.png(ctx.tmp().resolve("rv8b.png"), "blue");
            J b = Shared.upload("/api/reels/" + rid + "/thumbnail/upload", blue, "b.png");
            check(b.truthy("thumb_was"), b);
            check(!reel(rid).get("thumb").str("file").equals(first));
            Shared.restore(b.str("thumb_was"));
            J t = reel(rid).get("thumb");
            check(t.str("file").equals(first) && Files.exists(ctx.data.resolve(first)), t);
        } finally {
            Shared.drop(r, p);
        }
    }

    /**
     * Code review 2026-12-08 #9: removing a video card answers its Recently deleted entry (bin), and restoring that
     * brings back the same card (same id), used again by the scenes that had it as their background.
     */
    static void rv9(Ctx ctx) {
        J p = Shared.project("TEST rv9");
        J r = Api.newReel(p.str("id"), "TEST rv9 v", List.of("a", "b"));
        String rid = r.str("id");
        try {
            J vc = ok("/api/reels/" + rid + "/videos", J.obj("name", "Clouds"));
            String cid = r.get("clips").get(0).str("id");
            eq(ok("/api/reels/" + rid + "/clips/" + cid, J.obj("bg", J.obj("video", vc.str("id")))).get("bg"), J.obj("video", vc.str("id")));
            J d = Api.delete("/api/reels/" + rid + "/videos/" + vc.str("id"));
            check(d.truthy("bin"), d);
            Shared.restore(d.str("bin"));
            J rr = reel(rid);
            eq(rr.get("videos").filter(x -> x.str("name").equals("Clouds")).stream().map(x -> x.str("id")).toList(), List.of(vc.str("id")), rr.get("videos"));
            check(rr.get("clips").byId(cid).opt("bg").opt("video").is(vc.str("id")), rr.get("clips").get(0));
        } finally {
            Shared.drop(r, p);
        }
    }
}
