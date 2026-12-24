package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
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
    static void autopilotReview(TestContext ctx) {
        if (!Api.addonThere("agent-autopilot")) return;
        FakeLlm.start();
        eq(Api.get("/api/autopilot").get("settings").num("review_rounds"), 0.0);   // off by default
        check(Support.status("POST", AutopilotChats.SETTINGS, JsonValue.obj("review_rounds", 4)) == 400, "0–3 only");
        String local = "http://127.0.0.1:" + TestEnvironment.AP_LOCAL;
        JsonValue prov = ok("/api/autopilot/providers", JsonValue.obj("name", "Reviewer", "style", "openai", "url", local + "/v1", "models", JsonValue.arr(JsonValue.obj("id", "fake-small", "vision", true)))).get("provider");
        String m = prov.str("id") + "/fake-small";
        ok(AutopilotChats.SETTINGS, JsonValue.obj("jobs", JsonValue.obj("talking", JsonValue.arr(m), "writing", JsonValue.arr(m), "pictures", JsonValue.arr(m)), "hidden_page", false,
                "permissions", JsonValue.obj("building", "allowed")));
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Review project", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = Api.newReel(p.str("id"), "Review video", List.of("a"));
        String rid = r.str("id");
        try {
            check(Support.status("/api/reels/" + rid + "/final-frames?at=1") == 409, "no pictures before Compile");
            ok("/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id"), JsonValue.obj("template", "two-characters", "on_screen_text", "zz-hidden-text"));
            Api.importAndWait(r, 0, Media.makeVideo(ctx.tmp().resolve("ap-review.mp4"), 540, 960, 3, true, 30));
            ok("/api/reels/" + rid + "/build?wait=1");
            // asked directly with reviews off: one review for this message, then it's told to stop
            AutopilotChats.local(AutopilotChats.use("review_video", JsonValue.obj("video_id", rid)), AutopilotChats.say("Scene 1: OK"), AutopilotChats.use("review_video", JsonValue.obj("video_id", rid)), AutopilotChats.say("Done."));
            JsonValue c = AutopilotChats.chat("watch what you made of " + rid);
            List<JsonValue> steps = AutopilotChats.ofTool(c, "review_video").stream().filter(x -> x.opt("kind").is("step")).toList();
            check(steps.size() == 2, c.get("log"));
            String d = steps.get(0).str("detail");
            check(steps.get(0).truthy("ok") && d.contains("Review 1 of 1") && d.contains("Scene 1: OK") && d.contains("Not known"), d);
            check(!steps.get(1).truthy("ok") && steps.get(1).str("detail").contains("already reviewed it 1 time"), steps.get(1));
            check(AutopilotChats.allSent().contains("image/jpeg"), "the scene's pictures went to the model that sees");
            check(AutopilotChats.allSent().contains("a badly drawn character"), "it is asked about badly drawn characters");
            check(!AutopilotChats.allSent().contains("zz-hidden-text") && AutopilotChats.allSent().contains("shows no title text"), "a text the scene's layout never shows isn't looked for");
            drawingVerdict(c.str("id"));
            // reviews on: a compiled build's note asks for a review, which reads the page's warnings
            ok(AutopilotChats.SETTINGS, JsonValue.obj("review_rounds", 1));
            // the build is handed to a page; while Auto-pilot waits for it, the page reports it compiled
            AutopilotChats.local(AutopilotChats.use("build_video", JsonValue.obj("video_id", rid)), AutopilotChats.use("wait_for_page_jobs", JsonValue.obj()), AutopilotChats.use("review_video", JsonValue.obj("video_id", rid)),
                    AutopilotChats.say("Scene 1: the words are small"), AutopilotChats.say("Reviewed."));
            String cid = c.str("id");
            ok(AutopilotChats.CHATS + "/" + cid + "/message", JsonValue.obj("text", "build it again"));
            JsonValue jobs = Api.waitFor(() -> { JsonValue js = Api.get("/api/autopilot/jobs").get("jobs"); return js.size() == 1 ? js : null; }, "the build handed to a page", 30);
            check(jobs.get(0).str("video").equals(rid), jobs);
            String jp = AutopilotChats.CHATS + "/" + cid + "/jobs/" + jobs.get(0).str("id");
            ok(jp, JsonValue.obj("state", "taken"));
            ok(jp, JsonValue.obj("state", "done", "report", JsonValue.obj("made", JsonValue.arr("c1"), "failed", JsonValue.arr(), "built", true,
                    "warnings", JsonValue.arr(JsonValue.obj("scene", "Scene 1", "kind", "Words too small", "text", "zz-small"), JsonValue.obj("scene", "Scene 1", "kind", "Dead air", "text", "zz-dup")))));
            c = AutopilotChats.await(cid);
            check(c.get("log").any(x -> x.str("text").contains("review_video before you tell the owner") && x.str("text").contains("2 warning(s)")), c.get("log"));
            JsonValue last = Support.last(AutopilotChats.ofTool(c, "review_video").stream().filter(x -> x.opt("kind").is("step")).toList());
            String d2 = last.str("detail");
            check(last.truthy("ok") && d2.contains("Review 1 of 1") && d2.contains("Words too small: zz-small") && !d2.contains("zz-dup") && d2.contains("last review"), d2);
            JsonValue f = ok("/api/reels/" + rid + "/final-checks?wait=1");
            check(f.get("scenes").size() == 1 && f.get("scenes").get(0).dbl("end") > 2, "each scene's time comes with the checks", f);
        } finally {
            ok(AutopilotChats.SETTINGS, JsonValue.obj("review_rounds", 0, "permissions", JsonValue.obj("building", "ask")));
            Steps.drop(r, p);
        }
    }

    /** (2026-12-24, found in a real run: a hero with no mouth or neck was "looks great") A drawing's look ends in a verdict; a bad one is said first, with what to do. */
    private static void drawingVerdict(String cid) {
        JsonValue dot = ok("/api/images/code", JsonValue.obj("name", "AP verdict figure", "tags", "thing", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\"/></svg>"));
        String id = (dot.has("id") ? dot : dot.get("image")).str("id");
        for (String verdict : List.of("VERDICT: FIX no mouth", "**VERDICT: GOOD**")) {
            AutopilotChats.local(AutopilotChats.use("look_at_picture", JsonValue.obj("image_id", id, "question", "ok?")), AutopilotChats.say("A friendly figure.\n\n" + verdict), AutopilotChats.say("Done."));
            String said = Support.last(AutopilotChats.ofTool(AutopilotChats.message(cid, "look at the drawing"), "look_at_picture")).str("detail");
            check(AutopilotChats.allSent().contains("strict art director"), "the model that sees is asked for a verdict", said);
            check(said.startsWith("NOT GOOD ENOUGH TO USE YET: no mouth") == verdict.contains("FIX") && said.contains("A friendly figure."), said);
        }
        Api.delete("/api/images/" + id);
    }
}
