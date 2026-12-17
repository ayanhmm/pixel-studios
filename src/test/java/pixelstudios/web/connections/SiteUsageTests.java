package pixelstudios.web.connections;

import static testsupport.helpers.Steps.post;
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
            eq(Http.call("GET", "/guide/" + f + ".svg").status(), 200, f);
        for (String f : List.of("catalog", "concepts"))
            eq(Http.call("GET", "/icons/" + f + ".svg").status(), 200, f);
    }
}
