package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.J;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Part of the autopilot group: the drafted video made and built, a delete denied, then everything reverted. */
final class AutopilotBuild {
    private AutopilotBuild() {}

    static void createAndBuild(J c, String cid) {
        String chat = Ap.CHATS + "/" + cid;
        Ap.local(Ap.use("create_video", J.obj("draft_id", c.get("drafts").get(0), "project_id", "cinematic-nature")), Ap.say("Made."));
        c = Ap.message(cid, "make it");
        String rid = c.get("made").find(m -> m.str("kind").equals("video")).str("id");
        eq(Api.get("/api/reels/" + rid).str("title"), "Autopilot sunrise");
        Ap.local(Ap.use("build_video", J.obj("video_id", rid)), Ap.say("Queued."));
        c = Ap.message(cid, "build it");
        check(c.str("state").equals("waiting") && Ap.open(c).get(0).str("tool").equals("build_video"), c);
        check(List.of(400, 404, 409).contains(Support.status("POST", chat + "/answer", J.obj("approval", "ap-nope", "how", "once"))));
        ok(chat + "/answer", J.obj("approval", Ap.open(c).get(0).str("id"), "how", "chat"));
        c = Ap.await(cid);
        J j = Api.get("/api/autopilot/jobs").get("jobs");
        check(j.size() == 1 && j.get(0).str("video").equals(rid), j);
        String jp = chat + "/jobs/" + j.get(0).str("id");
        ok(jp, J.obj("state", "taken"));
        check(Support.status("POST", jp, J.obj("state", "taken")) == 409, "a build is taken by one page only");
        check(Api.get("/api/autopilot/jobs").get("jobs").is(J.arr()));
        Ap.local(Ap.say("Built."));
        ok(jp, J.obj("state", "done", "report", J.obj("made", J.arr("c1", "c2"), "failed", J.arr(), "built", true)));
        c = Ap.await(cid);
        check(c.get("log").any(x -> x.str("text").contains("made 2 scene(s), compiled")), c.get("log"));
        // (review 2026-12-11) a page that reports the same build again (a retry after a lost answer) changes nothing
        Ap.local(Ap.say("Built again?"));
        int asked = Ap.localLog().size();
        ok(jp, J.obj("state", "done", "report", J.obj("made", J.arr("c1", "c2", "c3"), "failed", J.arr(), "built", true)));
        c = Ap.await(cid);
        check(c.get("log").filter(x -> x.str("text").contains("scene(s)")).size() == 1 && Ap.localLog().size() == asked, c.get("log"));
        // allowed for this chat: a second build doesn't ask
        Ap.local(Ap.use("build_video", J.obj("video_id", rid)), Ap.say("Queued again."));
        c = Ap.message(cid, "again");
        check(Ap.open(c).isEmpty() && c.str("state").equals("done"), c.str("state"));
        ok(chat + "/jobs/" + Api.get("/api/autopilot/jobs").get("jobs").get(0).str("id"), J.obj("state", "failed", "report", J.obj("failed", J.arr("stopped"))));
        Ap.local(Ap.use("delete_video", J.obj("video_id", rid)), Ap.say("Kept."));
        c = Ap.message(cid, "delete it");
        ok(chat + "/answer", J.obj("approval", Ap.open(c).get(0).str("id"), "how", "deny"));
        Ap.await(cid);
        check(Support.status("/api/reels/" + rid) == 200, "denied: the video stays");
        // Never: the tool isn't offered at all
        ok(Ap.SETTINGS, J.obj("permissions", J.obj("deleting", "never")));
        Ap.local(Ap.say("fine"));
        Ap.message(cid, "hi");
        J body = Ap.body(0);
        J tools = body.has("tools") ? body.get("tools") : J.arr();
        check(!tools.any(t -> t.has("functionDeclarations") && t.get("functionDeclarations").any(fd -> fd.str("name").equals("delete_video"))), "Never: not offered");
        ok(Ap.SETTINGS, J.obj("permissions", J.obj("deleting", "ask")));
        J r = ok(chat + "/revert", J.obj());
        check(r.get("report").any(x -> x.str().contains("Recently deleted")) && Support.status("/api/reels/" + rid) == 404, r);
    }
}
