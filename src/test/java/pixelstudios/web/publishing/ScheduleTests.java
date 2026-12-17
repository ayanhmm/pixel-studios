package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.standins.Mock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: schedule. */
final class ScheduleTests {
    private ScheduleTests() {}

    private static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    private static String at(int seconds) { return PublishingHelp.iso(OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(seconds)); }

    private static JsonValue style(Object... more) {
        JsonValue s = JsonValue.obj("color", "#ffcc00", "place", "top");
        for (int i = 0; i < more.length; i += 2) s.put((String) more[i], more[i + 1]);
        return s;
    }

    /** Scheduled posting (the studio posts at the time; YouTube's own publishAt), thumbnails, and the caption library. */
    static void schedule(TestContext ctx) {
        // the library
        eq(post("/api/library", JsonValue.obj("kind", "hashtags", "name", "", "text", "#a")), 400);
        JsonValue h = ok("/api/library", JsonValue.obj("kind", "hashtags", "name", "Nature tags", "text", "#nature #wildlife"));
        JsonValue c = ok("/api/library", JsonValue.obj("kind", "caption", "name", "Follow line", "text", "Follow for more!"));
        check(state().get("library").strs("id").containsAll(List.of(h.str("id"), c.str("id"))), state().get("library"));
        eq(ok("/api/library", JsonValue.obj("id", h.str("id"), "text", "#nature #wild")).get("text"), "#nature #wild");
        Api.delete("/api/library/" + c.str("id"));
        check(!state().get("library").strs("id").contains(c.str("id")));
        String acc = ctx.str("yt_main");
        if (acc == null) return;
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Sched", "topic", "t", "site", "kling", "format", "vertical"));
        String pid = p.str("id");
        Api.link(pid, null, List.of(acc));
        JsonValue r = Api.newReel(pid, "Scheduled one", List.of("a"));
        String rid = r.str("id");
        Api.importAndWait(r, 0, Media.makeVideo(ctx.tmp().resolve("s-tall.mp4"), 540, 960, 2, true, 30));
        Api.built(r);
        // thumbnails: a frame, a project template with the title written over it
        int st = post("/api/reels/" + rid + "/thumbnail", JsonValue.obj("frame", 0.5));
        JsonValue t1 = reel(rid).get("thumb");
        check(st == 200 && t1.get("kind").is("frame") && Files.exists(ctx.data.resolve(t1.str("file"))) && t1.str("file").startsWith("media/images/thumbs/"), st, t1);
        eq(post("/api/reels/" + rid + "/thumbnail", JsonValue.obj("project", true)), 400);   // no template yet
        Path tpl = ctx.tmp().resolve("tpl.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=navy:s=1600x900", "-frames:v", "1", tpl);
        Http.Res up = PublishingHelp.send("/api/projects/" + pid + "/thumbnail", tpl, "tpl.png");
        check(up.status() == 200 && up.json().get("yt_thumb").truthy("image") && up.json().get("yt_thumb").get("auto").isTrue(), up);
        ok("/api/projects", JsonValue.obj("id", pid, "yt_thumb_style", style()));
        eq(post("/api/reels/" + rid + "/thumbnail", JsonValue.obj("project", true)), 400);   // this video was made before the template: it keeps none
        JsonValue rNew = Api.newReel(pid, "Thumb later");
        ok("/api/reels/" + rNew.str("id") + "/thumbnail", JsonValue.obj("project", true));
        JsonValue t2 = reel(rNew.str("id")).get("thumb");
        check(t2.get("kind").is("project") && Media.imageSize(ctx.data.resolve(t2.str("file"))).equals(List.of(1280, 720)), t2);
        Api.delete("/api/reels/" + rNew.str("id"));
        // thumbnails: one setting decides (thumb_mode); the old "use it for every video" box (yt_thumb.auto) follows it.
        // An old client turning the box off while on the template means "none"; choosing the template again turns it back on.
        JsonValue pp = ok("/api/projects", JsonValue.obj("id", pid, "yt_thumb_style", style("auto", false)));
        check(pp.get("thumb_mode").is("none") && pp.get("yt_thumb").get("auto").isFalse(), pp);
        pp = ok("/api/projects", JsonValue.obj("id", pid, "thumb_mode", "template"));
        check(pp.get("thumb_mode").is("template") && pp.get("yt_thumb").get("auto").isTrue(), pp);
        pp = ok("/api/projects", JsonValue.obj("id", pid, "thumb_mode", "pool"));
        check(pp.get("thumb_mode").is("pool") && pp.get("yt_thumb").get("auto").isFalse(), pp);
        pp = ok("/api/projects", JsonValue.obj("id", pid, "yt_thumb_style", style()));   // Edit project now sends no box: the mode stays
        check(pp.get("thumb_mode").is("pool") && pp.get("yt_thumb").get("auto").isFalse(), pp);
        pp = ok("/api/projects", JsonValue.obj("id", pid, "thumb_mode", "template"));
        check(pp.get("thumb_mode").is("template") && pp.get("yt_thumb").get("auto").isTrue() && pp.get("yt_thumb").truthy("image"), pp);
        // schedule: bad times refused; the studio posts it when it's due
        String sched = "/api/reels/" + rid + "/publish/youtube/" + acc + "/schedule";
        for (JsonValue bad : List.of(JsonValue.obj("at", "tomorrow"), JsonValue.obj("at", at(-60)), JsonValue.obj("at", at(60), "mode", "youtube-ish")))
            eq(post(sched, bad), 400, bad);
        ok(sched, JsonValue.obj("at", at(30)));
        eq(PublishingHelp.record(rid, "youtube", acc).get("state"), "scheduled");
        ok(sched, JsonValue.obj("cancel", true));
        eq(PublishingHelp.record(rid, "youtube", acc).get("state"), "ready");
        ok(sched, JsonValue.obj("at", at(3)));
        JsonValue x = Api.posted(rid, "youtube", acc);
        check(x.get("state").is("posted") && !x.truthy("schedule"), x);
        String video = x.str("video_id");
        check(Mock.logged("yt thumb").stream().anyMatch(e -> video.equals(e.get(1)) && "image/jpeg".equals(e.get(2)) && ((Number) e.get(3)).longValue() > 1000), "thumbnail sent");
        // YouTube's own scheduling: uploaded now, private, public at that time
        JsonValue r2 = Api.newReel(pid, "On YouTube later", List.of("a"));
        Api.importAndWait(r2, 0, Media.makeVideo(ctx.tmp().resolve("s2.mp4"), 540, 960, 2, true, 30));
        Api.built(r2);
        String when = at(3600);
        String sched2 = "/api/reels/" + r2.str("id") + "/publish/youtube/" + acc + "/schedule";
        ok(sched2, JsonValue.obj("at", when, "mode", "youtube"));
        JsonValue y = Api.posted(r2.str("id"), "youtube", acc);
        JsonValue status = Mock.yt.meta.get("status");
        check(y.get("state").is("posted") && status.get("privacyStatus").is("private") && status.str("publishAt").startsWith(when.substring(0, 16)), Mock.yt.meta);
        Http.Res d = Http.call("POST", sched2, JsonValue.obj("cancel", true));
        check(d.status() == 400 && d.error().contains("YouTube Studio"), d);
        Api.delete("/api/projects/" + pid + "/thumbnail");
    }
}
