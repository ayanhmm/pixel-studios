package pixelstudios.web.basics;

import testsupport.helpers.Api;
import testsupport.helpers.Check;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Api.callOn;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: disk_reads (starts a second studio of its own, with only the examples and three videos in it). */
final class DiskReadsTests {
    private DiskReadsTests() {}

    /**
     * The studio keeps its data in memory, so the requests the page makes all the time read next to nothing from disk.
     * src/test/resources/read-counts.json says how many files each of them reads; none may read more.
     */
    static void diskReads(TestContext ctx) {
        int port = Programs.freePort();
        if (callOn(port, "GET", "/api/state", null).status() != 0) Check.fail("port " + port + " is busy");
        Path data = ctx.tmp().resolve("reads-data");
        Map<String, String> env = ExamplesKeptTests.env(ctx, data, port);
        env.put("PIXEL_STUDIOS_COUNT_READS", "1");
        JsonValue allowed = Text.json(TestEnvironment.ROOT.resolve("src/test/resources/read-counts.json"));
        ExamplesKeptTests.withServer(ctx.tmp().resolve("reads-server.log"), env, port, "a studio that counts its reads", () -> {
            String project = callOn(port, "GET", "/api/state", null).json().get("projects").strs("id").get(0);
            String video = "";
            for (int i = 1; i <= 3; i++) {
                Api.Other made = callOn(port, "POST", "/api/reels", JsonValue.obj("project_id", project, "title", "Reads " + i));
                eq(made.status(), 200, made.text());
                video = made.json().str("id");
            }
            List<String> grown = new ArrayList<>(), found = new ArrayList<>();
            for (String path : List.of("/api/state", "/api/outline", "/api/reels/VIDEO", "/api/ideas?q=a", "/api/movements", "/api/poses",
                    "/api/styles", "/api/guides", "/api/bin")) {
                String asked = path.replace("VIDEO", video);
                eq(callOn(port, "GET", asked, null).status(), 200, asked);
                eq(callOn(port, "GET", asked, null).status(), 200, asked);   // the second time: nothing is being filled in
                long reads = callOn(port, "GET", "/api/test/reads", null).json().num("reads");
                found.add(path + " " + reads);
                if (!allowed.has(path) || reads > allowed.num(path)) grown.add(path + " read " + reads + " files, allowed " + (allowed.has(path) ? allowed.num(path) : "none listed"));
            }
            check(grown.isEmpty(), "requests read more files than before: " + grown + "\nall: " + found);
        }, "./run.sh");
    }
}
