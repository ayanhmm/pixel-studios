package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Env;
import testsupport.helpers.J;
import testsupport.helpers.Media;
import testsupport.helpers.Steps;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: autopilot_review. */
final class AutopilotReviewTests {
    private AutopilotReviewTests() {}

    /**
     * (2026-12-14) Auto-pilot watches a video it compiled (review_video): the studio's checks, the page's warnings sent with
     * the build (the server's own kinds left out, so they're said once) and three pictures of each scene shown to the
     * "pictures" model. Its reviews per owner message stop at Settings → Reviews after a Compile (0–3, off by default; one
     * when asked directly), and a compiled build's note tells it to review before saying it's done.
     */
    static void autopilotReview(Ctx ctx) {
        if (!Api.addonThere("agent-autopilot")) return;
        FakeLlm.start();
        eq(Api.get("/api/autopilot").get("settings").num("review_rounds"), 0.0);   // off by default
        check(Support.status("POST", Ap.SETTINGS, J.obj("review_rounds", 4)) == 400, "0–3 only");
        String local = "http://127.0.0.1:" + Env.AP_LOCAL;
        J prov = ok("/api/autopilot/providers", J.obj("name", "Reviewer", "style", "openai", "url", local + "/v1", "models", J.arr(J.obj("id", "fake-small", "vision", true)))).get("provider");
        String m = prov.str("id") + "/fake-small";
        ok(Ap.SETTINGS, J.obj("jobs", J.obj("talking", J.arr(m), "writing", J.arr(m), "pictures", J.arr(m)), "hidden_page", false,
                "permissions", J.obj("building", "allowed")));
        J p = ok("/api/projects", J.obj("name", "Review project", "topic", "t", "site", "kling", "format", "vertical"));
        J r = Api.newReel(p.str("id"), "Review video", List.of("a"));
        String rid = r.str("id");
        try {
            check(Support.status("/api/reels/" + rid + "/final-frames?at=1") == 409, "no pictures before Compile");
            Api.importAndWait(r, 0, Media.makeVideo(ctx.tmp().resolve("ap-review.mp4"), 540, 960, 3, true, 30));
            ok("/api/reels/" + rid + "/build?wait=1");
            // asked directly with reviews off: one review for this message, then it's told to stop
            Ap.local(Ap.use("review_video", J.obj("video_id", rid)), Ap.say("Scene 1: OK"), Ap.use("review_video", J.obj("video_id", rid)), Ap.say("Done."));
            J c = Ap.chat("watch what you made of " + rid);
            List<J> steps = Ap.ofTool(c, "review_video").stream().filter(x -> x.opt("kind").is("step")).toList();
            check(steps.size() == 2, c.get("log"));
            String d = steps.get(0).str("detail");
            check(steps.get(0).truthy("ok") && d.contains("Review 1 of 1") && d.contains("Scene 1: OK") && d.contains("Not known"), d);
            check(!steps.get(1).truthy("ok") && steps.get(1).str("detail").contains("already reviewed it 1 time"), steps.get(1));
            check(Ap.allSent().contains("image/jpeg"), "the scene's pictures went to the model that sees");
            // reviews on: a compiled build's note asks for a review, which reads the page's warnings
            ok(Ap.SETTINGS, J.obj("review_rounds", 1));
            // the build is handed to a page; while Auto-pilot waits for it, the page reports it compiled
            Ap.local(Ap.use("build_video", J.obj("video_id", rid)), Ap.use("wait_for_page_jobs", J.obj()), Ap.use("review_video", J.obj("video_id", rid)),
                    Ap.say("Scene 1: the words are small"), Ap.say("Reviewed."));
            String cid = c.str("id");
            ok(Ap.CHATS + "/" + cid + "/message", J.obj("text", "build it again"));
            J jobs = Api.waitFor(() -> { J js = Api.get("/api/autopilot/jobs").get("jobs"); return js.size() == 1 ? js : null; }, "the build handed to a page", 30);
            check(jobs.get(0).str("video").equals(rid), jobs);
            String jp = Ap.CHATS + "/" + cid + "/jobs/" + jobs.get(0).str("id");
            ok(jp, J.obj("state", "taken"));
            ok(jp, J.obj("state", "done", "report", J.obj("made", J.arr("c1"), "failed", J.arr(), "built", true,
                    "warnings", J.arr(J.obj("scene", "Scene 1", "kind", "Words too small", "text", "zz-small"), J.obj("scene", "Scene 1", "kind", "Dead air", "text", "zz-dup")))));
            c = Ap.await(cid);
            check(c.get("log").any(x -> x.str("text").contains("review_video before you tell the owner") && x.str("text").contains("2 warning(s)")), c.get("log"));
            J last = Support.last(Ap.ofTool(c, "review_video").stream().filter(x -> x.opt("kind").is("step")).toList());
            String d2 = last.str("detail");
            check(last.truthy("ok") && d2.contains("Review 1 of 1") && d2.contains("Words too small: zz-small") && !d2.contains("zz-dup") && d2.contains("last review"), d2);
            J f = ok("/api/reels/" + rid + "/final-checks?wait=1");
            check(f.get("scenes").size() == 1 && f.get("scenes").get(0).dbl("end") > 2, "each scene's time comes with the checks", f);
        } finally {
            ok(Ap.SETTINGS, J.obj("review_rounds", 0, "permissions", J.obj("building", "ask")));
            Steps.drop(r, p);
        }
    }
}
