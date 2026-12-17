package pixelstudios.web.builds;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.sleep;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: compile_stall, compile_stuck. */
final class CompileTests {
    private CompileTests() {}

    private static JsonValue progress(String prog) { return testsupport.helpers.Api.get(prog); }

    private static JsonValue beat(String prog, String run) { return ok(prog, JsonValue.obj("state", "beat", "run", run)); }

    /** The video's job in the build queue, or NULL. */
    private static JsonValue job(String rid) {
        return testsupport.helpers.Api.get("/api/builds").get("jobs").findOrNull(j -> j.str("video").equals(rid));
    }

    private static JsonValue preparing(String prog, String now, int percent, String run) {
        return ok(prog, JsonValue.obj("state", "preparing", "now", now, "percent", percent, "steps", JsonValue.arr(), "run", run));
    }

    /**
     * 2026-12-01: a video getting ready for Compile (made in a page): its run's heartbeat; stalled when its page goes
     * quiet (shown in the queue and the video); cancelled from anywhere (the run can't come back; its page is told);
     * resumed by a new run.
     */
    static void compileStall(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST stall p", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = newReel(p.str("id"), "TEST stall v", List.of("a"));
        String rid = r.str("id");
        String prog = "/api/reels/" + rid + "/progress";
        JsonValue x = ok(prog, JsonValue.obj("state", "preparing", "now", "Making the voice of Scene 1 (1 of 1)…", "percent", 10,
                "steps", JsonValue.arr(JsonValue.obj("label", "Scene 1: voice", "state", "now")), "run", "runA"));
        check(x.str("state").equals("preparing") && x.has("run") && !x.has("beat_ms"), x);
        eq(job(rid).get("state"), "preparing");
        eq(beat(prog, "runA").str("state"), "preparing");
        sleep(2.2);   // quiet longer than the stall time (1.5 s in tests, a minute for real)
        JsonValue st = progress(prog);
        check(st.str("state").equals("stalled") && st.str("now").contains("Making the voice of Scene 1") && st.str("now").contains("closed or reloaded"), st);
        check(job(rid).str("state").equals("stalled") && !job(rid).has("position"));
        eq(reel(rid).get("build").str("state"), "stalled", reel(rid).opt("build"));
        eq(beat(prog, "runA").str("state"), "preparing");   // its page was only slow: back
        // cancelled from anywhere: the run is told at its next word, and can't start again
        testsupport.helpers.Api.delete("/api/builds/" + rid);
        eq(beat(prog, "runA").str("state"), "cancelled");
        eq(preparing(prog, "x", 20, "runA").str("state"), "cancelled");
        check(job(rid).isNull());
        Http.Res e = Http.call("POST", "/api/reels/" + rid + "/build", JsonValue.obj("run", "runA"));   // its page can't put it in line after
        check(e.status() == 409 && e.json().has("error") && e.error().contains("Cancelled"), e);
        // a new run (Compile again, or Resume here) starts it again
        eq(preparing(prog, "Resuming", 0, "runB").str("state"), "preparing");
        sleep(2.2);
        eq(progress(prog).str("state"), "stalled");
        eq(preparing(prog, "Resumed", 5, "runC").str("state"), "preparing");   // taken over
        eq(ok(prog, JsonValue.obj("state", "cancelled", "run", "runC")).str("state"), "cancelled");
        eq(Http.call("DELETE", "/api/builds/" + rid).status(), 404);   // nothing to cancel now
        eq(Http.call("POST", prog, JsonValue.obj("state", "nap")).status(), 400);
        testsupport.helpers.Api.delete("/api/reels/" + rid);
        testsupport.helpers.Api.delete("/api/projects/" + p.str("id"));
    }

    private static JsonValue say(String prog, String run, String now, int percent) {
        return ok(prog, JsonValue.obj("state", "preparing", "now", now, "percent", percent, "steps", JsonValue.arr(JsonValue.obj("label", "Scene 1", "state", "now")), "run", run));
    }

    /**
     * 2026-12-01: a compile that's stuck fails by itself, saying why: getting ready with its page there but nothing
     * moving (5 s in tests, 15 min for real), or stalled and not resumed (7 s in tests, 15 min for real). Its run can't come
     * back; the Compiling page's Failed list marks it stuck; Compile again (a new run) starts afresh.
     */
    static void compileStuck(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST stuck p", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = newReel(p.str("id"), "TEST stuck v", List.of("a"));
        String rid = r.str("id");
        String prog = "/api/reels/" + rid + "/progress";
        // moving along: never stuck, however long it takes
        say(prog, "runA", "Making Scene 1…", 10);
        for (int k = 0; k < 6; k++) {
            sleep(1);
            say(prog, "runA", "Making Scene 1…", 11 + k);
        }
        eq(progress(prog).str("state"), "preparing");
        // its page is there (beats, and says the same thing again) but nothing moves: failed as stuck
        JsonValue x = JsonValue.NULL;
        for (int i = 0; i < 9; i++) {
            sleep(1);
            x = i % 2 != 0 ? beat(prog, "runA") : say(prog, "runA", "Making Scene 1…", 16);
            if (x.str("state").equals("failed")) break;
        }
        check(x.str("state").equals("failed") && x.truthy("stuck") && x.str("error").contains("no progress for") && x.str("error").contains("Making Scene 1"), x);
        eq(say(prog, "runA", "Making Scene 2…", 40).str("state"), "failed");   // that run can't come back
        eq(Http.call("POST", "/api/reels/" + rid + "/build", JsonValue.obj("run", "runA")).status(), 409);
        ok(prog, JsonValue.obj("state", "failed", "error", "whatever the page says after", "steps", JsonValue.arr(), "run", "runA"));
        JsonValue f = testsupport.helpers.Api.get("/api/builds").get("failed").find(y -> y.str("video").equals(rid));
        check(f.get("stuck").truthy() && f.str("error").contains("no progress for"), f);
        // Compile again: a new run; its page goes away and nobody resumes it: stalled, then failed as stuck
        eq(say(prog, "runB", "Making the voice…", 5).str("state"), "preparing");
        check(!testsupport.helpers.Api.get("/api/builds").get("failed").any(y -> y.str("video").equals(rid)));
        sleep(2.5);
        eq(progress(prog).str("state"), "stalled");
        for (int i = 0; i < 12; i++) {
            sleep(1);
            if (progress(prog).str("state").equals("failed")) break;
        }
        x = progress(prog);
        check(x.str("state").equals("failed") && x.truthy("stuck") && x.str("error").contains("closed or reloaded") && x.str("error").contains("nobody resumed it"), x);
        eq(beat(prog, "runB").str("state"), "failed");
        testsupport.helpers.Api.delete("/api/builds/failed/" + rid);
        testsupport.helpers.Api.delete("/api/reels/" + rid);
        testsupport.helpers.Api.delete("/api/projects/" + p.str("id"));
    }
}
