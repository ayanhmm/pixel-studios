package pixelstudios.web.connections;

import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.ok;
import java.util.List;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;

/** How much of a site's limit is used. Test group: site_usage. */
final class SiteUsageTests {
    private SiteUsageTests() {}

    /** Setting how much of a site's limit is used (uses the studio didn't see). */
    static void siteUsage(TestContext ctx) {
        for (JsonValue bad : List.of(JsonValue.obj("set", -1), JsonValue.obj("set", 1.5), JsonValue.obj("set", "3"), JsonValue.obj("add", 2)))
            eq(post("/api/sites/pika/usage", bad), 400, bad);
        eq(ok("/api/sites/pika/usage", JsonValue.obj("set", 4)).get("used"), 4);
        eq(state().get("sites").byId("pika").get("used"), 4);
        eq(ok("/api/sites/pika/usage", JsonValue.obj("set", 1)).get("used"), 1);
        eq(ok("/api/sites/pika/usage", JsonValue.obj("add", 1)).get("used"), 2);
        eq(ok("/api/sites/pika/usage", JsonValue.obj("set", 0)).get("used"), 0);
        // the guide pictures are served with the app
        for (String f : List.of("how-a-video-is-made", "left-menu", "video-editor", "crop-box", "ai-scripts"))
            eq(Http.call("GET", "/graphics/guide/" + f + ".svg").status(), 200, f);
        for (String f : List.of("catalog", "concepts"))
            eq(Http.call("GET", "/graphics/app-icons/" + f + ".svg").status(), 200, f);
        // (2027-01-02) the old addresses still give the same picture (the server sends them on), a removed copy its kept one
        String[][] moved = {{"/logo.svg", "/graphics/brand/logo.svg"}, {"/icons/catalog.svg", "/graphics/app-icons/catalog.svg"}, {"/guide/home.jpg", "/graphics/guide/home.jpg"},
                {"/template-samples/place.svg", "/graphics/template-samples/place.svg"}, {"/site-logos/kling.png", "/graphics/site-logos/kling.png"},
                {"/site-logos/capcut-captions.png", "/graphics/site-logos/capcut.png"}, {"/site-logos/rembg.png", "/graphics/company-logos/hugging-face.png"}};
        for (String[] m : moved) {
            Http.Res was = Http.call("GET", m[0]), now = Http.call("GET", m[1]);
            check(was.status() == 200 && now.status() == 200 && java.util.Arrays.equals(was.bytes(), now.bytes()), m[0], was.status());
        }
        eq(Http.call("GET", "/site-logos/no-such-logo.png").status(), 404);
        eq(state().get("sites").byId("capcut-captions").get("icon").str(), "/graphics/site-logos/capcut.png");
        eq(state().get("sites").byId("rembg").get("icon").str(), "/graphics/company-logos/hugging-face.png");
    }
}
