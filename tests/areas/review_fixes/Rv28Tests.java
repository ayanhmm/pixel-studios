package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Http;
import helpers.J;
import helpers.standins.Mock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Api.state;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: rv28, rv29, rv30, rv31 (publishing). */
final class Rv28Tests {
    private Rv28Tests() {}

    private static J record(String rid, String platform, String account) { return reel(rid).get("publish").get(platform).get(account); }

    /**
     * Code review 2026-12-08 #28: Upload now is refused while the studio is to post the video at a set time (it would
     * post twice); after cancelling the schedule it uploads.
     */
    static void rv28(Ctx ctx) {
        String acc = Shared.rvIg(ctx);
        Shared.Made made = Shared.publishVideo(ctx, "RV28 scheduled", List.of(acc), null);
        String rid = made.r().str("id"), pub = "/api/reels/" + rid + "/publish/instagram/" + acc;
        ok(pub + "/schedule", J.obj("at", Shared.at(600)));
        eq(record(rid, "instagram", acc).str("state"), "scheduled");
        Http.Res d = Http.call("POST", pub + "/upload");
        check(d.status() == 409 && d.error().contains("Cancel the schedule first"), d);
        eq(record(rid, "instagram", acc).str("state"), "scheduled");
        ok(pub + "/schedule", J.obj("cancel", true));
        ok(pub + "/upload");
        eq(Api.posted(rid, "instagram", acc).str("state"), "posted");
        Shared.drop(made.r(), made.p());
    }

    /**
     * Code review 2026-12-08 #29: a video deleted while it uploads: the upload's record goes with it into Recently
     * deleted (no new folder where it was), and restoring it brings the video back with how its upload ended.
     */
    static void rv29(Ctx ctx) {
        String acc = Shared.rvIg(ctx);
        Shared.Made made = Shared.publishVideo(ctx, "RV29 deleted while posting", List.of(acc), null);
        String rid = made.r().str("id");
        Path folder = ctx.data.resolve("work").resolve("reels").resolve(reel(rid).str("folder"));
        Mock.flag("ig_slow", true);
        try {
            ok("/api/reels/" + rid + "/publish/instagram/" + acc + "/upload");
            Api.sleep(1);
            Shared.deleteReel(made.r());
            check(!Files.exists(folder));
            Api.sleep(7);   // the stand-in Instagram answers after 4 s; the upload then finishes
        } finally {
            Mock.flag("ig_slow", false);
        }
        check(!Files.exists(folder), "the finished upload made a new folder where the deleted video was");
        J item = Api.get("/api/bin").get("items").find(x -> x.str("kind").equals("video") && x.get("meta").toString().contains(rid));
        Shared.restore(item.str("id"));
        J x = record(rid, "instagram", acc);   // its upload's end is on the record it came back with (here it failed: its file was in the bin)
        check(List.of("posted", "failed").contains(x.str("state")) && !x.opt("status").is("uploading"), x);
        Shared.drop(made.r(), made.p());
    }

    /**
     * Code review 2026-12-08 #30: "YouTube makes it public later" that failed: its time is cleared and the error says
     * so, so a retry posts now (or is scheduled again) instead of sending a time that may have passed.
     */
    static void rv30(Ctx ctx) {
        String yt = ctx.str("yt_main");
        if (yt == null) {
            Api.ytSignin();
            yt = state().get("accounts").get("youtube").find(c -> c.str("channel_title").equals("Test Channel")).str("id");
        }
        Shared.Made made = Shared.publishVideo(ctx, "RV30 public later", null, List.of(yt));
        String rid = made.r().str("id"), pub = "/api/reels/" + rid + "/publish/youtube/" + yt;
        J x;
        Mock.flag("yt_bad_start", true);
        try {
            ok(pub + "/schedule", J.obj("at", Shared.at(3600), "mode", "youtube"));
            x = Api.posted(rid, "youtube", yt);
        } finally {
            Mock.flag("yt_bad_start", false);
        }
        check(x.str("state").equals("failed") && !x.truthy("schedule") && x.str("error").contains("was cleared"), x);
        ok(pub + "/upload");
        J y = Api.posted(rid, "youtube", yt);
        check(y.str("state").equals("posted") && !Mock.yt.meta.get("status").has("publishAt"), y, Mock.yt.meta);
        Shared.drop(made.r(), made.p());
    }

    /**
     * Code review 2026-12-08 #31: one Instagram post deleted on Instagram doesn't stop the others' stats: that post
     * shows its problem.
     */
    static void rv31(Ctx ctx) {
        String acc = Shared.rvIg(ctx);
        Shared.Made made = Shared.publishVideo(ctx, "RV31 stats", List.of(acc), null);
        String rid = made.r().str("id");
        ok("/api/reels/" + rid + "/publish/instagram/" + acc + "/upload");
        eq(Api.posted(rid, "instagram", acc).str("state"), "posted");
        Http.Res d;
        Mock.flag("ig_gone", true);
        try {
            d = Http.call("POST", "/api/publish/instagram/" + acc + "/stats");
        } finally {
            Mock.flag("ig_gone", false);
        }
        eq(d.status(), 200, d);
        J stx = record(rid, "instagram", acc).get("stats");
        check(stx.has("problem") && stx.str("problem").contains("not found on Instagram"), stx);
        Shared.drop(made.r(), made.p());
    }
}
