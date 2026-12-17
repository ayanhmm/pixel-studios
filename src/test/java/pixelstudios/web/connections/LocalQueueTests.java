package pixelstudios.web.connections;

import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static pixelstudios.web.connections.LocalRun.SCENE;
import static testsupport.helpers.Api.importAndWait;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** local_models: a scene made while a video builds waits in the build queue, and one being made can be stopped. */
final class LocalQueueTests {
    private LocalQueueTests() {}

    private static JsonValue jobs() { return testsupport.helpers.Api.get("/api/builds").get("jobs"); }

    private static String progress(String rid) { return testsupport.helpers.Api.get("/api/reels/" + rid + "/progress").str("state"); }

    private static Thread start(Runnable r) {
        Thread t = new Thread(r);
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static void join(Thread t, int seconds) {
        try {
            t.join(seconds * 1000L);
        } catch (InterruptedException e) {
            throw new AssertionError("interrupted");
        }
    }

    /**
     * (2026-12-03) a scene made while a video builds waits its turn in the build queue, shows there, and can be taken out
     * while it waits
     */
    static void queued(LocalRun run) {
        Path data = run.ctx.data;
        JsonValue qv = newReel("cinematic-nature", "TEST scene queue", List.of("a"));
        String qvid = qv.str("id");
        importAndWait(qv, 0, Media.makeVideo(run.ctx.tmp().resolve("sq-long.mp4"), 1080, 1920, 20, true, 30));
        ok("/api/reels/" + qvid + "/build");
        waitFor(() -> progress(qvid).equals("running"), "video building", 20);
        JsonValue qv2 = newReel("cinematic-nature", "TEST scene queue 2", List.of("a"));   // a video waiting: the scene goes ahead of it
        String qv2id = qv2.str("id");
        importAndWait(qv2, 0, Media.makeVideo(run.ctx.tmp().resolve("sq-short.mp4"), 540, 960, 2, true, 30));
        ok("/api/reels/" + qv2id + "/build");
        Map<String, Http.Res> got = new ConcurrentHashMap<>();
        Map<String, JsonValue> other = new ConcurrentHashMap<>();
        java.util.function.Function<String, Runnable> ask = tag -> () -> {
            got.put(tag, Http.call("POST", run.render(run.c1), JsonValue.obj("html", SCENE, "duration", 1)));
            other.put(tag, reel(qv2id).opt("final"));   // the waiting video isn't built yet when the scene is made
        };
        Thread th = start(ask.apply("first"));
        String key = run.rr + "--" + run.c1;
        waitFor(() -> jobs().any(j -> j.opt("kind").is("scene")), "scene in line", 10);
        JsonValue jobs = jobs();
        JsonValue sj = jobs.find(j -> j.opt("kind").is("scene"));
        check(sj.str("state").equals("queued") && sj.num("position") == 2 && sj.str("clip").equals(run.c1) && sj.str("scene").equals("“Clip 1”")
                && jobs.get(0).str("video").equals(qvid), jobs);
        check(jobs.strs("video").equals(List.of(qvid, run.rr, qv2id)) && jobs.get(2).num("position") == 3, jobs);   // ahead of the waiting video
        check(testsupport.helpers.Api.get("/api/reels/" + qv2id + "/progress").str("now").endsWith("3rd in line"));
        check(!reel(run.rr).get("clips").get(0).has("rendering"));   // not marked as being made while it only waits
        eq(progress(qvid), "running");   // the video's own progress is untouched
        Http.Res d = Http.call("POST", run.render(run.c1), JsonValue.obj("html", SCENE, "duration", 1));
        check(d.status() == 409 && d.error().contains("already"), d);   // in line once
        testsupport.helpers.Api.delete("/api/builds/" + key);   // taken out while it waits
        join(th, 20);
        check(got.containsKey("first") && got.get("first").status() == 409 && got.get("first").error().contains("Cancelled"), got);
        th = start(ask.apply("second"));   // asked again: made once the video has built
        waitFor(() -> progress(qvid).equals("done"), "video built", 120);
        join(th, 60);
        check(got.containsKey("second") && got.get("second").status() == 200 && got.get("second").json().get("rendered").dbl("duration") == 1, got.get("second"));
        check(other.containsKey("second") && !other.get("second").truthy(), "the waiting video was built before the scene");
        waitFor(() -> progress(qv2id).equals("done"), "second video built", 60);
        check(jobs().is(JsonValue.arr()) && noScenesLeft(data.resolve("work/builds")));
        testsupport.helpers.Api.delete("/api/reels/" + qvid);
        testsupport.helpers.Api.delete("/api/reels/" + qv2id);
        stopped(run, key);
    }

    private static boolean noScenesLeft(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.noneMatch(p -> p.getFileName().toString().matches(".*--.*\\.json"));
        } catch (IOException e) {
            throw new AssertionError(e.toString());
        }
    }

    /** (2026-12-08, owner: "cancel build" in a clip's details) a scene being made is stopped midway: nothing is saved */
    private static void stopped(LocalRun run, String key) {
        JsonValue before = run.scene1();
        Map<String, Http.Res> got = new ConcurrentHashMap<>();
        String slow = SCENE + "<i class=\"slow-render\"></i>";
        // (the queue videos above are gone: only the scene's own answer)
        Thread th = start(() -> got.put("stopped", Http.call("POST", run.render(run.c1), JsonValue.obj("html", slow, "duration", 1))));
        waitFor(() -> run.scene1().truthy("rendering"), "scene being made", 20);
        long t0 = System.currentTimeMillis();
        testsupport.helpers.Api.delete("/api/builds/" + key);
        join(th, 20);
        Http.Res s = got.get("stopped");
        check(s != null && s.status() == 409 && s.error().contains("Cancelled") && System.currentTimeMillis() - t0 < 5000, s);
        JsonValue after = run.scene1();
        check(!after.truthy("rendering") && after.opt("rendered").is(before.opt("rendered")) && after.opt("original").is(before.opt("original")), after);
        check(jobs().is(JsonValue.arr()));
        eq(ok(run.render(run.c1), JsonValue.obj("html", SCENE, "duration", 1)).get("rendered").dbl("duration"), 1);   // and it can be made again at once
    }
}
