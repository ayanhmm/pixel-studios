package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;
import testsupport.helpers.standins.Mock;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: instagram, youtube. */
final class PlatformTests {
    private PlatformTests() {}

    static void instagram(TestContext ctx) {
        String vr = PublishingHelp.verticalReel(ctx);
        String acc = ctx.str("ig_main") != null ? ctx.str("ig_main") : Api.igAccount("Main page", "111").str("id");
        Api.link("cinematic-nature", List.of(acc), null);
        String base = "/api/reels/" + vr + "/publish/instagram/" + acc;
        JsonValue r = ok(base, JsonValue.obj("caption", "Custom caption #test"));
        eq(r.get("publish").get("instagram").get(acc).get("details").get("caption"), "Custom caption #test");
        r = ok(base + "/upload");
        eq(r.get("publish").get("instagram").get(acc).get("state"), "uploading");
        Http.Res d = Http.call("POST", base + "/upload");
        eq(d.status(), 400);
        JsonValue x = Api.posted(vr, "instagram", acc);
        check(x.get("state").is("posted") && x.get("media_id").is("MEDIA42") && x.str("permalink").endsWith("/FAKE/"), x);
        check(PublishingHelp.saw("ig media", "REELS", "resumable", "Custom caption #test")
                && Mock.logged("ig upload").stream().anyMatch(e -> Boolean.TRUE.equals(e.get(2))), Mock.logged("ig media"), Mock.logged("ig upload"));
        d = Http.call("POST", base + "/upload");
        check(d.status() == 400 && d.error().contains("Already"), d);
        String wide = ctx.str("landscape_reel");
        if (wide != null) {
            String lp = reel(wide).str("project_id");
            Api.link(lp, List.of(acc), null);
            d = Http.call("POST", "/api/reels/" + wide + "/publish/instagram/" + acc + "/upload");
            check(d.status() == 400 && d.error().contains("Landscape"), d);
        }
        ok("/api/publish/instagram/stats");
        JsonValue stx = PublishingHelp.record(vr, "instagram", acc).get("stats");
        check(stx.get("likes").is(88) && stx.get("views").is(1234) && stx.get("reach").is(900) && stx.truthy("fetched"), stx);
        ok(base + "/stats");
        JsonValue pj = Text.json(ctx.data.resolve("work/reels/" + reel(vr).str("folder") + "/publish/instagram/" + acc + ".json"));
        check(pj.get("status").is("posted") && pj.get("sent").get("caption").is("Custom caption #test"), pj);
        JsonValue f = ok(base + "/forget");
        JsonValue fx = f.get("publish").get("instagram").get(acc);
        check(fx.get("state").is("ready") && fx.get("details").get("caption").is("Custom caption #test"), fx);
        r = ok(base, JsonValue.obj("reset", true));
        check(r.get("publish").get("instagram").get(acc).get("details").str("caption").startsWith(reel(vr).str("title")), r.get("publish"));
        eq(ok("/api/accounts/instagram/" + acc + "/test").get("account").get("username"), "test_account");
    }

    static void youtube(TestContext ctx) {
        String vr = PublishingHelp.verticalReel(ctx);
        Http.Res st = Http.call("POST", "/api/youtube/client", JsonValue.obj("client_id", "nope", "client_secret", "x"));
        eq(st.status(), 400);
        Api.SignIn signIn = Api.ytSignin();
        Http.Res page = signIn.page();
        Map<String, String> q = signIn.asked();
        check(("http://127.0.0.1:" + TestEnvironment.PORT).equals(q.get("redirect_uri")) && "code".equals(q.get("response_type")) && "S256".equals(q.get("code_challenge_method")), q);
        check("offline".equals(q.get("access_type")) && q.get("prompt").contains("consent") && q.get("scope").contains("youtube.upload") && q.get("code_challenge").length() == 43, q);
        check(page.has("YouTube connected") && page.has("Test Channel"), page);
        page = Http.call("GET", "/?state=" + Text.quote(q.get("state")) + "&code=GOODCODE");
        check(page.has("failed"), "a sign-in link must work only once");
        page = Http.call("GET", "/?state=WRONG&code=GOODCODE");
        check(page.has("failed"), page);
        page = Http.call("GET", "/?state=X&error=access_denied");
        check(page.has("access_denied"), page);
        String acc = PublishingHelp.channel("Test Channel");
        check(PublishingHelp.ownerOnly(ctx.data.resolve("accounts/youtube/" + acc + ".json")), "the account file is not 0600");
        Api.link("cinematic-nature", null, List.of(acc));
        JsonValue yd = PublishingHelp.record(vr, "youtube", acc).get("details");
        check(yd.get("title").is("Leopard dawn") && yd.get("category").is("15") && yd.get("privacy").is("public") && yd.get("synthetic").isTrue(), yd);
        String base = "/api/reels/" + vr + "/publish/youtube/" + acc;
        st = Http.call("POST", base, JsonValue.obj("privacy", "secret"));
        eq(st.status(), 400);
        JsonValue r = ok(base, JsonValue.obj("privacy", "unlisted", "tags", "leopard, big cats, ai video", "title", "x".repeat(150)));
        JsonValue details = r.get("publish").get("youtube").get(acc).get("details");
        check(details.get("privacy").is("unlisted") && details.str("title").length() == 100, details);
        ok(base, JsonValue.obj("title", "Leopard <b>dawn</b>"));
        eq(r.get("publish").get("youtube").get(acc).get("kind"), "short");
        ok(base + "/upload");
        JsonValue x = Api.posted(vr, "youtube", acc);
        check(x.get("state").is("posted") && x.str("video_id").startsWith("VID") && x.str("url").endsWith("/shorts/" + x.str("video_id")) && x.get("kind").is("short"), x);
        JsonValue snippet = Mock.yt.meta.get("snippet");
        check(snippet.get("title").is("Leopard bdawn/b") && snippet.get("tags").is(List.of("leopard", "big cats", "ai video")), snippet);
        eq(Mock.yt.meta.get("status"), JsonValue.obj("privacyStatus", "unlisted", "selfDeclaredMadeForKids", false, "containsSyntheticMedia", true));
        check(!Mock.logged("yt 503").isEmpty() && !Mock.logged("yt status query").isEmpty(), "the upload was not interrupted and resumed");
        long size;
        try {
            size = Files.size(ctx.data.resolve(reel(vr).str("final")));
        } catch (IOException e) {
            throw new AssertionError("no final video: " + e);
        }
        check(Mock.yt.got == Mock.yt.total && Mock.yt.total == size, Mock.yt.got, Mock.yt.total, size);
        String lr = ctx.str("landscape_reel");
        if (lr != null) {
            Api.link(reel(lr).str("project_id"), null, List.of(acc));
            ok("/api/reels/" + lr + "/publish/youtube/" + acc + "/upload");
            JsonValue y = Api.posted(lr, "youtube", acc);
            check(y.get("state").is("posted") && y.get("kind").is("video") && y.str("url").contains("watch?v="), y);
        }
        ok("/api/publish/youtube/stats");
        JsonValue s = PublishingHelp.record(vr, "youtube", acc).get("stats");
        check(s.get("views").is(5000) && s.get("likes").is(300) && s.get("comments").is(12) && s.get("privacy").is("public"), s);
        eq(ok("/api/accounts/youtube/" + acc + "/test").get("result").get("channel_title"), "Test Channel");
        ctx.kept.put("yt_main", acc);
    }
}
