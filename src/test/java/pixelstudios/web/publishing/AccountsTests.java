package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.nio.file.Files;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: youtube-add, accounts. */
final class AccountsTests {
    private AccountsTests() {}

    /** A YouTube channel is saved only after Google's sign-in works; failures and swaps save nothing. */
    static void youtubeAdd(TestContext ctx) {
        int n = state().get("accounts").get("youtube").size();
        Http.Res page = Api.ytSignin("BADCODE", null, "Never").page();
        check(page.has("Nothing was changed") || page.has("invalid_grant"), page);
        JsonValue d = ok("/api/accounts/youtube", JsonValue.obj("name", "Abandoned"));   // sign-in started, never finished
        check(d.has("auth_url") && state().get("accounts").get("youtube").size() == n);
        Api.ytSignin("GOODCODE", null, "First");
        JsonValue yts = state().get("accounts").get("youtube");
        JsonValue uc1 = yts.find(a -> a.get("channel_id").is("UC1"));
        int cnt = yts.size();
        // signing UC1's card in with another channel is refused, and nothing changes
        page = Api.ytSignin("GOODCODE2", uc1.str("id"), "").page();
        check(page.has("Nothing was changed"), page);
        JsonValue after = state().get("accounts").get("youtube");
        check(after.size() == cnt && after.byId(uc1.str("id")).get("channel_id").is("UC1"));
        // the same channel again updates it instead of adding a second one
        Api.ytSignin();
        eq(state().get("accounts").get("youtube").size(), cnt);
    }

    private static Http.Res addIg(JsonValue body) { return Http.call("POST", "/api/accounts/instagram", body); }

    private static JsonValue igBody(String name, String uid) { return JsonValue.obj("name", name, "ig_user_id", uid, "access_token", "IGTOKEN"); }

    /** Several Instagram accounts and YouTube channels; each project publishes only to the accounts linked to it. */
    static void accounts(TestContext ctx) {
        JsonValue a = Api.igAccount("Main page", "111");
        check(a.get("label").is("Main page") && a.truthy("connected") && a.get("username").is("test_account") && a.str("id").startsWith("ig-"), a);
        JsonValue b = Api.igAccount("Second page", "222");
        String aid = a.str("id"), bid = b.str("id");
        check(PublishingHelp.ownerOnly(ctx.data.resolve("accounts/instagram/" + aid + ".json")), "the account file is not 0600");
        Http.Res d = addIg(JsonValue.obj("ig_user_id", "111", "access_token", "IGTOKEN"));
        check(d.status() == 400 && d.error().contains("already here"), d);
        d = addIg(JsonValue.obj("ig_user_id", "333"));
        eq(d.status(), 400);
        // a new account is saved only when its ID and token work, so failed tries don't pile up
        int n = state().get("accounts").get("instagram").size();
        d = addIg(JsonValue.obj("name", "Broken", "ig_user_id", "444", "access_token", "WRONG"));
        check(d.status() == 400 && d.error().contains("190") && d.error().contains("Nothing was saved"), d);
        d = addIg(igBody("Page", "990001"));
        check(d.status() == 400 && d.error().contains("Facebook Page") && d.error().contains("instagram_business_account"), d);
        d = addIg(igBody("Me", "990002"));
        check(d.status() == 400 && d.error().contains("Facebook user"), d);
        // (2026-12-02 #31) an id is a number; an error that repeats the address never shows the token
        d = addIg(igBody("Odd", "12 34?x=1"));
        check(d.status() == 400 && d.error().contains("is a number"), d);
        d = addIg(igBody("Echo", "990003"));
        check(d.status() == 400 && d.error().contains("access_token=") && !d.error().contains("IGTOKEN"), d);
        eq(state().get("accounts").get("instagram").size(), n);
        eq(ok("/api/accounts/instagram/" + bid, JsonValue.obj("name", "Second")).get("account").get("label"), "Second");
        // a project linked to one account only
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Linked", "site", "kling", "accounts", JsonValue.obj("instagram", JsonValue.arr(bid), "youtube", JsonValue.arr())));
        String pid = p.str("id");
        eq(p.get("accounts"), JsonValue.obj("instagram", JsonValue.arr(bid), "youtube", JsonValue.arr()));
        Http.Res st = Http.call("POST", "/api/projects", JsonValue.obj("id", pid, "accounts", JsonValue.obj("instagram", JsonValue.arr("ig-000000"))));
        eq(st.status(), 400);
        JsonValue r = Api.newReel(pid, "Only second");
        String rid = r.str("id");
        Api.importAndWait(r, 0, ctx.tall);
        JsonValue rr = Api.built(r);
        check(JsonValue.of(rr.get("publish").get("instagram").keys()).is(List.of(bid)) && rr.get("publish").get("youtube").is(JsonValue.obj()), rr.get("publish"));
        d = Http.call("POST", "/api/reels/" + rid + "/publish/instagram/" + aid + "/upload");
        check(d.status() == 400 && d.error().contains("isn't linked"), d);
        ok("/api/reels/" + rid + "/publish/instagram/" + bid + "/upload");
        JsonValue x = Api.posted(rid, "instagram", bid);
        check(x.get("state").is("posted") && x.get("account").is(bid), x);
        check(!Api.reel(rid).get("publish").get("instagram").has(aid));
        // two YouTube channels; signing the same channel in again updates it instead of adding a copy
        Http.Res page = Api.ytSignin("GOODCODE", null, "Nature channel").page();
        check(page.has("Test Channel"), page);
        page = Api.ytSignin("GOODCODE2", null, "").page();
        check(page.has("Second Channel"), page);
        Api.ytSignin();
        JsonValue yts = state().get("accounts").get("youtube");
        eq(yts.filter(c -> c.truthy("connected")).stream().map(c -> c.str("channel_title")).sorted().toList(), List.of("Second Channel", "Test Channel"), yts);
        JsonValue c1 = yts.find(c -> c.get("channel_title").is("Test Channel"));
        JsonValue c2 = yts.find(c -> c.get("channel_title").is("Second Channel"));
        String c1id = c1.str("id"), c2id = c2.str("id");
        check(c1.get("label").is("Nature channel") && c2.get("label").is("Second Channel"), c1, c2);
        check(Files.exists(ctx.data.resolve("youtube-client.json")) && state().get("youtube_client").truthy("has_client"));
        Api.link(pid, null, List.of(c2id));
        eq(Api.reel(rid).get("publish").get("youtube").keys(), List.of(c2id));
        ok("/api/reels/" + rid + "/publish/youtube/" + c2id + "/upload");
        JsonValue y = Api.posted(rid, "youtube", c2id);
        check(y.get("state").is("posted"), y);
        d = Http.call("POST", "/api/reels/" + rid + "/publish/youtube/" + c1id + "/upload");
        check(d.status() == 400 && d.error().contains("isn't linked"), d);
        // stats per account
        eq(ok("/api/publish/youtube/" + c2id + "/stats").get("updated"), 1);
        // removing an account unlinks it; the video keeps its record (history)
        Api.delete("/api/accounts/instagram/" + bid);
        eq(Api.project(pid).get("accounts").get("instagram"), List.of());
        eq(PublishingHelp.record(rid, "instagram", bid).get("state"), "posted");
        Api.delete("/api/accounts/youtube/" + c2id);
        check(PublishingHelp.saw("revoke", "RT2"), "the removed channel's sign-in was not revoked");
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pid);
        ctx.kept.put("ig_main", aid);
        ctx.kept.put("yt_main", c1id);
    }
}
