package pixelstudios.web.connections;

import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.ok;
import java.util.List;
import testsupport.helpers.J;
import testsupport.helpers.Http;
import testsupport.helpers.Ctx;

/** How much of a site's limit is used. Test group: site_usage. */
final class SiteUsageTests {
    private SiteUsageTests() {}

    /** Setting how much of a site's limit is used (uses the studio didn't see). */
    static void siteUsage(Ctx ctx) {
        for (J bad : List.of(J.obj("set", -1), J.obj("set", 1.5), J.obj("set", "3"), J.obj("add", 2)))
            eq(post("/api/sites/pika/usage", bad), 400, bad);
        eq(ok("/api/sites/pika/usage", J.obj("set", 4)).get("used"), 4);
        eq(state().get("sites").byId("pika").get("used"), 4);
        eq(ok("/api/sites/pika/usage", J.obj("set", 1)).get("used"), 1);
        eq(ok("/api/sites/pika/usage", J.obj("add", 1)).get("used"), 2);
        eq(ok("/api/sites/pika/usage", J.obj("set", 0)).get("used"), 0);
        // the guide pictures are served with the app
        for (String f : List.of("how-a-video-is-made", "left-menu", "video-editor", "crop-box", "ai-scripts"))
            eq(Http.call("GET", "/guide/" + f + ".svg").status(), 200, f);
        for (String f : List.of("catalog", "concepts"))
            eq(Http.call("GET", "/icons/" + f + ".svg").status(), 200, f);
    }
}
