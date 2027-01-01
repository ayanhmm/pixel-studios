package pixelstudios.web.connections;

import pixelstudios.web.catalog.SecondStudio;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;
import testsupport.helpers.standins.FakeGemini;

import java.util.List;
import java.util.function.Supplier;

import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group voice_queue (2027-01-01, the owner: "Make all voices" with voice jobs in the waiting lines and limits he can
 * edit). A studio of its own on the made-up clock ("Use a stand-in service and a made-up clock, never a real key and never
 * real waiting"), Google's voices played by the stand-in FakeGemini: the plan, the wait between lines, a refusal for the
 * minute, the daily limit and its reset (waited for, or stopped), a limit changed while lines wait, the Limits box (his
 * number is never changed for him), changed words, a deleted scene, Pause and Cancel, Compile while voices wait, and a
 * restart in the middle.
 */
public final class VoiceQueueTests {
    private VoiceQueueTests() {}

    private static final String CONN = "online-gemini-voices", LIMITS = "/api/limits/" + CONN;
    private static final String MINUTE = "Quota exceeded for metric generate_requests_per_minute. Please retry in 30s.";
    private static final String DAY = "Quota exceeded for metric generate_requests_per_day (GenerateRequestsPerDay). Please retry in 3600s.";

    static void voiceQueue(TestContext ctx) {
        SecondStudio s = new SecondStudio(ctx, "voice-queue", "voice queue studio");
        s.env.put("PIXEL_STUDIOS_FAKE_CLOCK", "1");
        String[] ids = new String[2];
        try {
            s.run(() -> {
                s.ok("POST", "/api/online-models", JsonValue.obj("from", "gemini-voices", "key", FakeGemini.KEY));
                JsonValue p = s.ok("POST", "/api/projects", JsonValue.obj("name", "Voice queue project", "topic", "t", "site", "kling", "format", "vertical"));
                s.ok("POST", "/api/projects", JsonValue.obj("id", p.str("id"), "voice_model", CONN, "voices", JsonValue.arr(JsonValue.obj("name", "Teller", "voice", "Charon", "default", true))));
                JsonValue r = s.ok("POST", "/api/reels", JsonValue.obj("project_id", p.str("id"), "title", "Voice queue video", "prompts", JsonValue.arr("a", "b", "c")));
                String rid = r.str("id");
                List<String> cs = r.get("clips").strs("id");
                for (int i = 0; i < cs.size(); i++) s.ok("POST", clip(rid, cs.get(i)), JsonValue.obj("narration", "Line number " + (i + 1) + "."));
                limitsBox(s);
                plan(s, rid);
                spacing(s, rid, cs);
                minute(s, rid, cs);
                daily(s, rid, cs);
                stopAtDaily(s, rid, cs);
                changedLimit(s, rid, cs);
                wordsPauseDeleteCancel(s, rid, cs);
                compileWaits(s, rid, cs, testsupport.helpers.Media.makeVideo(ctx.tmp().resolve("vq-clip.mp4"), 540, 960, 2, true, 30));
                // a restart in the middle: one made, one waiting for its turn when the studio stops
                remake(s, rid, cs.subList(0, 2));
                int before = FakeGemini.SEEN.size();
                s.ok("POST", voices(rid, "queue"), null);
                waitFor(() -> FakeGemini.SEEN.size() == before + 1 && progress(s, rid).num("left") == 1, "one made before the stop");
                ids[0] = rid;
            });
            s.run(() -> {   // the waiting one goes on by itself after the restart, and the line empties
                waitFor(() -> progress(s, ids[0]).num("left") == 0 && (line(s) == null || line(s).opt("jobs").isNull() || line(s).get("jobs").isEmpty()), "made after the restart", 60);
                check(reelOf(s, ids[0]).get("clips").all(c -> c.get("voice").truthy() && !c.truthy("voice_remake")), reelOf(s, ids[0]).get("clips"));
            });
        } finally {
            FakeGemini.limit = ""; FakeGemini.once = "";
        }
    }

    // ------------------------------------------------------------ the parts

    /** The Limits box: the config's numbers, his own kept and winning, refused nonsense, Back to default. */
    private static void limitsBox(SecondStudio s) {
        JsonValue v = s.ok("GET", LIMITS, null);
        check(v.get("default").num("per_minute") == 3 && v.get("default").get("resets").is("zone", "America/Los_Angeles") && v.get("default").get("resets").is("time", "00:00"), v);
        check(v.get("own").isEmpty() && v.get("effective").num("per_minute") == 3 && v.num("next_reset_ms") > 0 && v.str("limits_at").startsWith("https://"), v);
        for (JsonValue bad : List.of(JsonValue.obj("per_minute", 0), JsonValue.obj("per_minute", "lots"), JsonValue.obj("at_daily", "explode"),
                JsonValue.obj("resets", JsonValue.obj("time", "25:00", "zone", "UTC")), JsonValue.obj("resets", JsonValue.obj("time", "01:00", "zone", "Mars/Olympus")),
                JsonValue.obj("shared_with", JsonValue.arr("online-nope")))) {
            check(s.call("POST", LIMITS, bad).status() == 400, bad);
        }
        check(s.call("GET", "/api/limits/online-nope", null).status() == 404);
        JsonValue mine = s.ok("POST", LIMITS, JsonValue.obj("per_minute", 5, "at_daily", "stop"));
        check(mine.get("own").num("per_minute") == 5 && mine.get("effective").num("per_minute") == 5 && mine.get("effective").is("at_daily", "stop") && mine.get("default").num("per_minute") == 3, mine);
        JsonValue back = s.ok("DELETE", LIMITS, null);
        check(back.get("own").isEmpty() && back.get("effective").num("per_minute") == 3, back);
    }

    /** The plan before Start: only voices that are missing, where, lines, a rough time; nothing asked of the service. */
    private static void plan(SecondStudio s, String rid) {
        int before = FakeGemini.SEEN.size();
        JsonValue pl = s.ok("GET", voices(rid, "plan"), null);
        check(pl.get("scenes").size() == 3 && pl.num("lines") == 3 && pl.get("scenes").all(x -> x.is("why", "no voice yet") && x.is("connection", CONN)), pl);
        JsonValue c = pl.get("connections").get(0);
        check(c.is("id", CONN) && c.truthy("online") && c.num("per_minute") == 3 && c.num("seconds") == 60 && pl.num("seconds") == 60, pl);
        eq(FakeGemini.SEEN.size(), before);
        check(s.call("GET", voices("r-nope", "plan"), null).status() == 404);
    }

    /** Start: the lines go one at a time, 20 s apart on the made-up clock (3 a minute); the count shows what is done. */
    private static void spacing(SecondStudio s, String rid, List<String> cs) {
        int before = FakeGemini.SEEN.size();
        JsonValue q = s.ok("POST", voices(rid, "queue"), null);
        eq(q.get("queued").size(), 3, q);
        waitFor(() -> FakeGemini.SEEN.size() == before + 1, "the first line at once");
        JsonValue l = waitFor(() -> { JsonValue x = line(s); return x != null && x.truthy("next_at_ms") && x.num("done") == 1 ? x : null; }, "the line says when the next goes");
        check(l.num("next_at_ms") > now(s), l);
        quiet(() -> FakeGemini.SEEN.size() == before + 1, "no second line before its time");
        check(progress(s, rid).num("asked") == 3 && progress(s, rid).num("left") == 2, progress(s, rid));
        advance(s, 20_000);
        waitFor(() -> FakeGemini.SEEN.size() == before + 2, "the second after 20 s");
        advance(s, 20_000);
        waitFor(() -> progress(s, rid).num("left") == 0, "all three made");
        eq(FakeGemini.SEEN.size(), before + 3);
        JsonValue reel = reelOf(s, rid);
        check(reel.get("clips").all(c -> c.get("voice").truthy()), reel.get("clips"));
        check(s.ok("GET", voices(rid, "plan"), null).get("scenes").isEmpty(), "nothing left to make");
        advance(s, 20_000);
    }

    /** A refusal for the minute: it waits what the service said, then tries again; a lower number is suggested, his stays. */
    private static void minute(SecondStudio s, String rid, List<String> cs) {
        remake(s, rid, cs.subList(0, 1));
        int before = FakeGemini.SEEN.size();
        FakeGemini.once = MINUTE;
        s.ok("POST", voices(rid, "queue"), null);
        waitFor(() -> FakeGemini.SEEN.size() == before + 1, "refused once");
        quiet(() -> FakeGemini.SEEN.size() == before + 1, "waits before trying again");
        JsonValue v = s.ok("GET", LIMITS, null);
        check(v.get("refused").num("suggest") == 2 && v.get("own").isEmpty() && v.get("effective").num("per_minute") == 3, v);   // never changed for him
        advance(s, 30_000);
        waitFor(() -> progress(s, rid).num("left") == 0, "made after the wait");
        eq(FakeGemini.SEEN.size(), before + 2);
        advance(s, 20_000);
    }

    /** The daily limit: the line waits, its job first, until the reset (midnight in California); then it goes on. Only what
     *  the service answered counts: nothing is counted here. */
    private static void daily(SecondStudio s, String rid, List<String> cs) {
        remake(s, rid, cs.subList(0, 2));
        int before = FakeGemini.SEEN.size();
        FakeGemini.limit = DAY;
        s.ok("POST", voices(rid, "queue"), null);
        JsonValue l = waitFor(() -> line(s) != null && line(s).truthy("resume_ms") ? line(s) : null, "the line waits for the reset");
        long resume = l.num("resume_ms");
        check(resume > now(s) && resume - now(s) <= 24 * 3_600_000L && l.str("reason").contains("daily limit"), l);
        eq(FakeGemini.SEEN.size(), before + 1);
        JsonValue pr = progress(s, rid);
        check(pr.num("left") == 2 && pr.num("failed") == 0 && pr.get("queues").get(0).num("resume_ms") == resume, pr);
        advance(s, 60_000);
        quiet(() -> FakeGemini.SEEN.size() == before + 1, "nothing before the reset");
        FakeGemini.limit = "";
        advance(s, resume - now(s) + 1000);
        waitFor(() -> FakeGemini.SEEN.size() == before + 2, "the first after the reset");
        advance(s, 20_000);
        waitFor(() -> progress(s, rid).num("left") == 0, "both made after the reset");
        advance(s, 20_000);
    }

    /** "Stop and tell me" at the daily limit: the line is paused with why, until he resumes it. */
    private static void stopAtDaily(SecondStudio s, String rid, List<String> cs) {
        s.ok("POST", LIMITS, JsonValue.obj("at_daily", "stop"));
        remake(s, rid, cs.subList(0, 1));
        FakeGemini.limit = DAY;
        s.ok("POST", voices(rid, "queue"), null);
        JsonValue l = waitFor(() -> line(s) != null && line(s).truthy("paused") ? line(s) : null, "paused at the daily limit");
        check(l.str("reason").contains("daily limit") && !l.truthy("resume_ms"), l);
        FakeGemini.limit = "";
        s.ok("POST", "/api/queues/" + CONN + "/resume", null);
        advance(s, 20_000);   // its turn after the refused one
        waitFor(() -> progress(s, rid).num("left") == 0, "made once resumed");
        s.ok("DELETE", LIMITS, null);
        advance(s, 20_000);
    }

    /** His number changed while lines wait: it counts at once. */
    private static void changedLimit(SecondStudio s, String rid, List<String> cs) {
        remake(s, rid, cs.subList(0, 2));
        int before = FakeGemini.SEEN.size();
        s.ok("POST", voices(rid, "queue"), null);
        waitFor(() -> FakeGemini.SEEN.size() == before + 1, "the first");
        quiet(() -> FakeGemini.SEEN.size() == before + 1, "the second waits 20 s");
        s.ok("POST", LIMITS, JsonValue.obj("per_minute", 60));
        advance(s, 1000);
        waitFor(() -> progress(s, rid).num("left") == 0, "the second after 1 s");
        s.ok("DELETE", LIMITS, null);
        advance(s, 20_000);
    }

    /** Pause holds a video's voices; changed words are spoken as they are when its turn comes; a deleted scene drops its
     *  job; Cancel takes the rest out, keeping what is made. */
    private static void wordsPauseDeleteCancel(SecondStudio s, String rid, List<String> cs) {
        remake(s, rid, cs);
        int before = FakeGemini.SEEN.size();
        s.ok("POST", voices(rid, "queue"), null);
        waitFor(() -> FakeGemini.SEEN.size() == before + 1 && progress(s, rid).num("left") == 2, "the first made");
        s.ok("POST", voices(rid, "pause"), null);
        advance(s, 20_000);
        quiet(() -> progress(s, rid).num("held") == 2 && FakeGemini.SEEN.size() == before + 1, "held while paused");
        String second = cs.get(1);
        s.ok("POST", clip(rid, second), JsonValue.obj("narration", "New words for the second."));
        s.ok("POST", voices(rid, "resume"), null);
        waitFor(() -> FakeGemini.SEEN.size() == before + 2 && progress(s, rid).num("left") == 1, "resumed");
        check(FakeGemini.last().toString().contains("New words for the second."), FakeGemini.last());
        // a deleted scene: its job goes without a request
        s.ok("POST", voices(rid, "pause"), null);
        int mid = FakeGemini.SEEN.size();
        String third = cs.get(2);
        check(s.call("DELETE", clip(rid, third), null).status() == 200);
        s.ok("POST", voices(rid, "resume"), null);
        advance(s, 20_000);
        waitFor(() -> progress(s, rid).num("left") == 0, "the deleted scene's job dropped");
        eq(FakeGemini.SEEN.size(), mid);
        // Cancel: what waits leaves; voices made stay
        remake(s, rid, cs.subList(0, 2));
        s.ok("POST", voices(rid, "queue"), null);
        s.ok("POST", voices(rid, "pause"), null);
        JsonValue c = s.ok("POST", voices(rid, "cancel"), null);
        check(c.num("jobs") >= 1, c);
        waitFor(() -> progress(s, rid).num("left") == 0, "cancelled");
        check(reelOf(s, rid).get("clips").all(x -> x.get("voice").truthy()), "voices made are kept");
        advance(s, 20_000);
    }

    /** Compile while voices wait: the video says so and waits; the voices don't stop for it. */
    private static void compileWaits(SecondStudio s, String rid, List<String> cs, java.nio.file.Path video) {
        s.ok("POST", clip(rid, cs.get(0)) + "/import", JsonValue.obj("path", video.toString()));
        waitFor(() -> List.of("ready", "error").contains(reelOf(s, rid).get("clips").byId(cs.get(0)).str("status")), "its clip ready", 60);
        remake(s, rid, cs.subList(0, 2));
        int before = FakeGemini.SEEN.size();
        s.ok("POST", voices(rid, "queue"), null);
        waitFor(() -> FakeGemini.SEEN.size() == before + 1, "the first");
        // (2027-01-01) asked just as the first voice is being saved: the build waits for the studio's lock until it is, which on a busy
        // GitHub machine took longer than the usual 5 s wait (status 0, seen once on Linux)
        var b = s.call("POST", "/api/reels/" + rid + "/build", null, 30);
        check(b.status() == 200, b);
        {
            JsonValue pr = waitFor(() -> { JsonValue x = s.ok("GET", "/api/reels/" + rid + "/progress", null); return x.str("now").matches("Waiting for [12] voices? \\(other videos compile first\\)") ? x : null; }, "the build waits for the voices");
        quiet(() -> s.ok("GET", "/api/builds", null).str("building").isEmpty(), "not built while its voices wait");
            check(pr.is("state", "queued"), pr);
            s.call("DELETE", "/api/builds/" + rid, null);
        }
        advance(s, 20_000);
        waitFor(() -> progress(s, rid).num("left") == 0, "the voices went on");
        advance(s, 20_000);
    }

    // ------------------------------------------------------------ helpers

    private static String clip(String rid, String cid) { return "/api/reels/" + rid + "/clips/" + cid; }
    private static String voices(String rid, String what) { return "/api/reels/" + rid + "/voices/" + what; }
    private static JsonValue progress(SecondStudio s, String rid) { return s.ok("GET", voices(rid, "progress"), null); }
    private static long now(SecondStudio s) { return s.ok("GET", voices("r-none", "progress"), null).num("now_ms"); }
    private static void advance(SecondStudio s, long ms) { s.ok("POST", "/api/test/clock", JsonValue.obj("ms", ms)); }

    private static JsonValue reelOf(SecondStudio s, String rid) { return s.ok("GET", "/api/state", null).get("reels").byId(rid); }

    /** Gemini's voice line in the listing, or null when it's empty. */
    private static JsonValue line(SecondStudio s) { return s.ok("GET", "/api/queues", null).get("queues").findOrNull(q -> q.is("id", CONN)); }

    /** Marks scenes Needs remake. */
    private static void remake(SecondStudio s, String rid, List<String> cs) { for (String c : cs) s.ok("POST", clip(rid, c), JsonValue.obj("voice_remake", true)); }

    /** That stays so for a while (2 s of real time): what the made-up clock holds back doesn't happen on its own. */
    private static void quiet(Supplier<Boolean> fn, String what) {
        long end = System.currentTimeMillis() + 2000;
        while (System.currentTimeMillis() < end) {
            check(fn.get(), what);
            try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }
}
