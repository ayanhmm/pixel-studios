package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;
import testsupport.helpers.standins.Mock;

import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;

import static testsupport.helpers.Api.account;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: expiry. */
final class ExpiryTests {
    private ExpiryTests() {}

    /** Expired or revoked sign-ins are noticed per account, block uploads with a clear message, and clear on reconnecting. */
    static void expiry(TestContext ctx) {
        String vr = PublishingHelp.verticalReel(ctx);
        String ig = Api.igAccount("Expiry test", "777").str("id");
        Api.link("cinematic-nature", List.of(ig), null);
        JsonValue c = account("instagram", ig);
        check(c.get("problem").isNull() && c.truthy("token_saved") && c.get("token_age_days").is(0) && c.get("expires_soon").isFalse(), c);
        Mock.flag("ig_expired", true);
        JsonValue r = ok("/api/connections/check");
        eq(r.get("result").get(ig), "expired", r);
        JsonValue p = account("instagram", ig).get("problem");
        check(p.get("kind").is("expired") && p.str("message").contains("sign-in") && p.str("detail").contains("190"), p);
        Http.Res d = Http.call("POST", "/api/reels/" + vr + "/publish/instagram/" + ig + "/upload");
        check(d.status() == 409 && d.error().contains("needs reconnecting"), d);
        Mock.flag("ig_expired", false);
        ok("/api/accounts/instagram/" + ig, JsonValue.obj("access_token", "IGTOKEN"));   // pasting a token again clears it
        check(account("instagram", ig).get("problem").isNull());
        ok("/api/reels/" + vr + "/publish/instagram/" + ig + "/upload");
        Mock.flag("ig_expired", true);
        JsonValue x = Api.posted(vr, "instagram", ig, 30);
        Mock.flag("ig_expired", false);
        if (x.get("state").is("failed")) {
            check(x.str("error").contains("sign-in expired") && account("instagram", ig).truthy("problem"), x);
            ok("/api/accounts/instagram/" + ig + "/test");
            check(account("instagram", ig).get("problem").isNull());
        }
        Path f = ctx.data.resolve("accounts/instagram/" + ig + ".json");
        JsonValue data = Text.json(f);
        String old = PublishingHelp.iso(OffsetDateTime.now().minusDays(55));
        Text.write(f, data.with("token_saved", old).toString());
        c = account("instagram", ig);
        check(c.get("expires_soon").isTrue() && c.get("token_age_days").is(55), c);
        Api.delete("/api/accounts/instagram/" + ig);
        // YouTube: a revoked sign-in on one channel
        String yt = null;
        if (state().get("accounts").get("youtube").any(a -> a.truthy("connected")))
            yt = ctx.str("yt_main") != null ? ctx.str("yt_main") : state().get("accounts").get("youtube").find(a -> a.truthy("connected")).str("id");
        if (yt == null) {
            Api.ytSignin();
            yt = PublishingHelp.channel("Test Channel");
        }
        Api.link("cinematic-nature", null, List.of(yt));
        ok("/api/reels/" + vr + "/publish/youtube/" + yt + "/forget");
        Mock.flag("yt_revoked", true);
        f = ctx.data.resolve("accounts/youtube/" + yt + ".json");
        Text.write(f, Text.json(f).with("access_expires", 0).toString());   // make it ask Google for a new access token
        r = ok("/api/connections/check");
        eq(r.get("result").get(yt), "expired", r);
        p = account("youtube", yt).get("problem");
        check(p.truthy() && p.str("message").contains("sign-in") && p.str("message").contains("Testing"), p);
        d = Http.call("POST", "/api/reels/" + vr + "/publish/youtube/" + yt + "/upload");
        check(d.status() == 409 && d.error().contains("needs reconnecting"), d);
        Mock.flag("yt_revoked", false);
        Http.Res page = Api.ytSignin("GOODCODE", yt, "").page();   // sign that channel in again
        check(page.has("YouTube connected") && account("youtube", yt).get("problem").isNull(), page);
    }
}
