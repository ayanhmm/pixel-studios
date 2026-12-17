package pixelstudios.web.builds;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.importAndWait;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: failed_builds, queue. */
final class BuildsTests {
    private BuildsTests() {}

    private static JsonValue builds() { return testsupport.helpers.Api.get("/api/builds"); }

    private static String progress(String rid) { return testsupport.helpers.Api.get("/api/reels/" + rid + "/progress").str("state"); }

    /** The Compiling page's Failed part: a compile that stopped says where (its step) and why; ✕ forgets it. */
    static void failedBuilds(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Fail project", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = newReel(p.str("id"), "Fail video", List.of("a"));
        String rid = r.str("id");
        JsonValue steps = JsonValue.arr(JsonValue.obj("label", "Generate “Moon”", "state", "done"), JsonValue.obj("label", "Generate “Sea”", "state", "now"), JsonValue.obj("label", "Join the scenes", "state", "waiting"));
        ok("/api/reels/" + rid + "/progress", JsonValue.obj("state", "failed", "error", "No try passed for “Sea”", "steps", steps));
        JsonValue f = builds().get("failed").find(x -> x.str("video").equals(rid));
        check(f.str("step").equals("Generate “Sea”") && f.str("error").contains("No try passed") && f.str("title").equals("Fail video"), f);
        testsupport.helpers.Api.delete("/api/builds/failed/" + rid);
        check(!builds().get("failed").strs("video").contains(rid));
    }

    private static boolean noneIn(Path dir, String ending) {
        String[] n = dir.toFile().list((d, name) -> name.endsWith(ending));
        return n == null || n.length == 0;
    }

    /**
     * The build queue: Compile puts a video in line and answers at once; one builder builds them in order, outside the
     * studio's lock (the studio answers meanwhile); a waiting one and a running one can be cancelled (the old video
     * stays); a video edited while it built is marked out of date.
     */
    static void queue(TestContext ctx) {
        Path big = Media.makeVideo(ctx.tmp().resolve("q-long.mp4"), 1080, 1920, 20, true, 30);
        JsonValue a = newReel("cinematic-nature", "Queue A", List.of("a"));
        JsonValue b = newReel("cinematic-nature", "Queue B", List.of("b"));
        String aid = a.str("id"), bid = b.str("id");
        importAndWait(a, 0, big);
        importAndWait(b, 0, Media.makeVideo(ctx.tmp().resolve("q-short.mp4"), 540, 960, 2, true, 30));
        JsonValue pa = ok("/api/reels/" + aid + "/build");
        JsonValue pb = ok("/api/reels/" + bid + "/build");
        check(pa.get("queued").truthy() && pb.get("queued").truthy() && pb.num("position") == 2, pa, pb);
        check(ok("/api/reels/" + bid + "/build").get("already").isTrue());                 // in line once
        JsonValue jobs = builds().get("jobs");
        check(jobs.strs("video").equals(List.of(aid, bid)) && jobs.get(1).str("state").equals("queued"), jobs);
        check(Files.exists(ctx.data.resolve("work/builds/queued/" + bid + ".json")));
        eq(progress(bid), "queued");
        // the studio answers while A builds, and an edit made meanwhile marks A's build out of date
        waitFor(() -> progress(aid).equals("running"), "A building", 20);
        check(Files.exists(ctx.data.resolve("work/builds/building/" + aid + ".json")));   // moved, not deleted, while it builds
        long t0 = System.currentTimeMillis();
        ok("/api/reels/" + aid + "/clips/" + a.get("clips").get(0).str("id"), JsonValue.obj("edit", JsonValue.obj("start", 0.5)));
        check(System.currentTimeMillis() - t0 < 2000, "the studio waited for the build");
        testsupport.helpers.Api.delete("/api/builds/" + bid);                                // cancel the waiting one
        check(progress(bid).equals("cancelled") && !Files.exists(ctx.data.resolve("work/builds/queued/" + bid + ".json")));
        waitFor(() -> progress(aid).equals("done"), "A built", 120);
        JsonValue ra = reel(aid);
        check(ra.get("final").truthy() && ra.get("final_stale").isTrue() && ra.get("build").str("state").equals("done"), ra.opt("build"));   // edited while it built
        check(!reel(bid).get("final").truthy() && noneIn(ctx.data.resolve("work/builds/building"), ".json"));
        // cancel a running build: the video stays as it was
        JsonValue was = ra.get("final_built");
        ok("/api/reels/" + aid + "/build");
        waitFor(() -> progress(aid).equals("running"), "A building again", 20);
        testsupport.helpers.Api.delete("/api/builds/" + aid);
        waitFor(() -> progress(aid).equals("cancelled"), "A cancelled", 30);
        check(reel(aid).get("final_built").is(was) && noneIn(ctx.data.resolve(reel(aid).str("final")).getParent(), ".building.mp4"));
        eq(Http.call("DELETE", "/api/builds/" + aid).status(), 404);
        // ?wait=1 waits for the build, as Build did before
        JsonValue d = ok("/api/reels/" + bid + "/build?wait=1");
        check(d.get("final").truthy() && d.get("final_stale").isFalse() && builds().get("jobs").is(JsonValue.arr()), d);
        for (String x : List.of(aid, bid)) testsupport.helpers.Api.delete("/api/reels/" + x);
    }
}
