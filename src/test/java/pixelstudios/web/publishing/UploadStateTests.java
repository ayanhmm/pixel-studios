package pixelstudios.web.publishing;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.List;
import java.nio.file.Path;
import java.nio.file.Files;
import testsupport.helpers.standins.Mock;
import testsupport.helpers.Steps;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** Uploading while scheduled or deleted, failed schedules and lost posts. Test groups: upload_while_scheduled, delete_while_uploading, failed_youtube_schedule, deleted_instagram_post. */
final class UploadStateTests {
    private UploadStateTests() {}

    private static JsonValue record(String rid, String platform, String account) { return reel(rid).get("publish").get(platform).get(account); }
    /**
     * Code review 2026-12-08 #28: Upload now is refused while the studio is to post the video at a set time (it would
     * post twice); after cancelling the schedule it uploads.
     */
    static void uploadWhileScheduled(TestContext ctx) {
        String acc = Steps.rvIg(ctx);
        Steps.Made made = Steps.publishVideo(ctx, "RV28 scheduled", List.of(acc), null);
        String rid = made.r().str("id"), pub = "/api/reels/" + rid + "/publish/instagram/" + acc;
        ok(pub + "/schedule", JsonValue.obj("at", Steps.at(600)));
        eq(record(rid, "instagram", acc).str("state"), "scheduled");
        Http.Res d = Http.call("POST", pub + "/upload");
        check(d.status() == 409 && d.error().contains("Cancel the schedule first"), d);
        eq(record(rid, "instagram", acc).str("state"), "scheduled");
        ok(pub + "/schedule", JsonValue.obj("cancel", true));
        ok(pub + "/upload");
        eq(Api.posted(rid, "instagram", acc).str("state"), "posted");
        Steps.drop(made.r(), made.p());
    }
    /**
     * Code review 2026-12-08 #29: a video deleted while it uploads: the upload's record goes with it into Recently
     * deleted (no new folder where it was), and restoring it brings the video back with how its upload ended.
     */
    static void deleteWhileUploading(TestContext ctx) {
        String acc = Steps.rvIg(ctx);
        Steps.Made made = Steps.publishVideo(ctx, "RV29 deleted while posting", List.of(acc), null);
        String rid = made.r().str("id");
        Path folder = ctx.data.resolve("work").resolve("reels").resolve(reel(rid).str("folder"));
        Mock.flag("ig_slow", true);
        try {
            ok("/api/reels/" + rid + "/publish/instagram/" + acc + "/upload");
            Api.sleep(1);
            Steps.deleteReel(made.r());
            check(!Files.exists(folder));
            Api.sleep(7);   // the stand-in Instagram answers after 4 s; the upload then finishes
        } finally {
            Mock.flag("ig_slow", false);
        }
        check(!Files.exists(folder), "the finished upload made a new folder where the deleted video was");
        JsonValue item = Api.get("/api/bin").get("items").find(x -> x.str("kind").equals("video") && x.get("meta").toString().contains(rid));
        Steps.restore(item.str("id"));
        JsonValue x = record(rid, "instagram", acc);   // its upload's end is on the record it came back with (here it failed: its file was in the bin)
        check(List.of("posted", "failed").contains(x.str("state")) && !x.opt("status").is("uploading"), x);
        Steps.drop(made.r(), made.p());
    }
    /**
     * Code review 2026-12-08 #30: "YouTube makes it public later" that failed: its time is cleared and the error says
     * so, so a retry posts now (or is scheduled again) instead of sending a time that may have passed.
     */
    static void failedYoutubeSchedule(TestContext ctx) {
        String yt = ctx.str("yt_main");
        if (yt == null) {
            Api.ytSignin();
            yt = state().get("accounts").get("youtube").find(c -> c.str("channel_title").equals("Test Channel")).str("id");
        }
        Steps.Made made = Steps.publishVideo(ctx, "RV30 public later", null, List.of(yt));
        String rid = made.r().str("id"), pub = "/api/reels/" + rid + "/publish/youtube/" + yt;
        JsonValue x;
        Mock.flag("yt_bad_start", true);
        try {
            ok(pub + "/schedule", JsonValue.obj("at", Steps.at(3600), "mode", "youtube"));
            x = Api.posted(rid, "youtube", yt);
        } finally {
            Mock.flag("yt_bad_start", false);
        }
        check(x.str("state").equals("failed") && !x.truthy("schedule") && x.str("error").contains("was cleared"), x);
        ok(pub + "/upload");
        JsonValue y = Api.posted(rid, "youtube", yt);
        check(y.str("state").equals("posted") && !Mock.yt.meta.get("status").has("publishAt"), y, Mock.yt.meta);
        Steps.drop(made.r(), made.p());
    }
    /**
     * Code review 2026-12-08 #31: one Instagram post deleted on Instagram doesn't stop the others' stats: that post
     * shows its problem.
     */
    static void deletedInstagramPost(TestContext ctx) {
        String acc = Steps.rvIg(ctx);
        Steps.Made made = Steps.publishVideo(ctx, "RV31 stats", List.of(acc), null);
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
        JsonValue stx = record(rid, "instagram", acc).get("stats");
        check(stx.has("problem") && stx.str("problem").contains("not found on Instagram"), stx);
        Steps.drop(made.r(), made.p());
    }
}
