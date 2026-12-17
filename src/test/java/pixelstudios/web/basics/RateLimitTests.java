package pixelstudios.web.basics;

import testsupport.helpers.Api;
import testsupport.helpers.Check;
import testsupport.helpers.TestContext;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.Map;

import static testsupport.helpers.Api.callOn;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: rate_limit (starts a second studio of its own, with low limits). */
final class RateLimitTests {
    private RateLimitTests() {}

    /** Heavy work has the lower limit; past either limit the answer is 429 and says to wait. */
    static void rateLimit(TestContext ctx) {
        int port = Programs.freePort();
        if (callOn(port, "GET", "/api/state", null).status() != 0) Check.fail("port " + port + " is busy");
        Path data = ctx.tmp().resolve("limits-data");
        try {
            Files.createDirectories(data.resolve("configs/server"));
        } catch (IOException e) {
            throw new AssertionError(e.toString());
        }
        Text.write(data.resolve("configs/server/server.json"),
                "{\"host\": \"pixelstudios.localhost\", \"port\": 8765, \"requestsPerMinute\": 60, \"heavyRequestsPerMinute\": 2}\n");
        Map<String, String> env = ExamplesKeptTests.env(ctx, data, port);
        ExamplesKeptTests.withServer(ctx.tmp().resolve("limits-server.log"), env, port, "a studio with low limits", () -> {
            for (int i = 1; i <= 2; i++) eq(callOn(port, "POST", "/api/reels/none/build", null).status(), 404, "build " + i);
            Api.Other refused = callOn(port, "POST", "/api/reels/none/build", null);
            eq(refused.status(), 429, refused.text());
            check(refused.text().contains("limit is 2"), refused.text());
            eq(callOn(port, "GET", "/api/state", null).status(), 200, "other requests still answer");
            int status = 200;
            for (int i = 0; i < 70 && status == 200; i++) status = callOn(port, "GET", "/api/state", null).status();
            eq(status, 429, "past 60 requests in a minute");
        }, "./run.sh");
    }
}
