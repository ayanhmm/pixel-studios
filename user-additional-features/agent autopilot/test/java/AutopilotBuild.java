package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Part of the autopilot group: the drafted video made and built, a delete denied, then everything reverted. */
final class AutopilotBuild {
    private AutopilotBuild() {}

    static void createAndBuild(JsonValue c, String cid, java.nio.file.Path music) {
        String chat = AutopilotChats.CHATS + "/" + cid;
        AutopilotChats.local(AutopilotChats.use("create_video", JsonValue.obj("draft_id", c.get("drafts").get(0), "project_id", "cinematic-nature")), AutopilotChats.say("Made."));
        c = AutopilotChats.message(cid, "make it");
        String rid = c.get("made").find(m -> m.str("kind").equals("video")).str("id");
        eq(Api.get("/api/reels/" + rid).str("title"), "Autopilot sunrise");
        // (2026-12-22) the same draft a second time makes no copy: it points at the video it made
        AutopilotChats.local(AutopilotChats.use("create_video", JsonValue.obj("draft_id", c.get("drafts").get(0), "project_id", "cinematic-nature")), AutopilotChats.say("Again."));
        c = AutopilotChats.message(cid, "make it again");
        JsonValue again = AutopilotChats.lastOf(c, "create_video");
        check(!again.truthy("ok") && again.str("detail").contains("already made video " + rid), again);
        check(c.get("made").filter(m -> m.str("kind").equals("video") && m.str("action").equals("created")).size() == 1, c.get("made"));
        // (2026-12-21) sound_check: the video's whole sound and what's missing, changing nothing
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("sounds"))), AutopilotChats.use("sound_check", JsonValue.obj("video_id", rid)),
                AutopilotChats.use("sound_check", JsonValue.obj("video_id", "r-nope")), AutopilotChats.say("Checked."));
        c = AutopilotChats.message(cid, "check the sound");
        java.util.List<JsonValue> sc = AutopilotChats.ofTool(c, "sound_check");
        String snd = sc.get(sc.size() - 2).str("detail");
        check(snd.contains("Sound of video " + rid) && snd.contains("Background music: none") && snd.contains("Scenes: 2, 1 with a voice") && snd.contains("Scene(s) 2 have words but no sound effect") && snd.contains("Scene(s) 1 have no voice yet") && snd.contains("Levelling is off") && snd.contains("pick_best_match") && snd.contains("check_built_video"), snd);
        check(sc.get(sc.size() - 1).opt("ok").is(false) && sc.get(sc.size() - 1).str("detail").contains("No video r-nope"), sc.get(sc.size() - 1));
        // (2026-12-24) people speak and nothing plays under them: not built until it has music (or anyway); a review without a draft reads the video's warnings
        AutopilotChats.local(AutopilotChats.use("build_video", JsonValue.obj("video_id", rid)), AutopilotChats.use("check_video_document", JsonValue.obj("draft_id", rid)), AutopilotChats.say("No music."));
        c = AutopilotChats.message(cid, "build it");
        ok(chat + "/answer", JsonValue.obj("approval", AutopilotChats.open(c).get(0).str("id"), "how", "once"));
        c = AutopilotChats.await(cid);
        check(AutopilotChats.lastOf(c, "build_video").toString().contains("nothing plays under them") && Api.get("/api/autopilot/jobs").get("jobs").is(JsonValue.arr()), AutopilotChats.lastOf(c, "build_video"));
        check(AutopilotChats.lastOf(c, "check_video_document").str("detail").contains("is a video, not a draft"), AutopilotChats.lastOf(c, "check_video_document"));
        JsonValue bed = Api.okRaw("/api/audio/upload?kind=music&name=AP%20Bed", music);
        ok("/api/reels/" + rid, JsonValue.obj("background_music", JsonValue.obj("id", bed.str("id"), "volume", 12)));
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("query", bed.str("id") + " img-nothere")), AutopilotChats.say("Found."));
        String byId = AutopilotChats.lastOf(AutopilotChats.message(cid, "which sound is that"), "search_catalog").str("detail");
        check(byId.contains("AP Bed") && !byId.contains("Found by meaning"), "ids find exactly those items", byId);
        AutopilotChats.local(AutopilotChats.use("build_video", JsonValue.obj("video_id", rid)), AutopilotChats.say("Queued."));
        c = AutopilotChats.message(cid, "build it");
        check(c.str("state").equals("waiting") && AutopilotChats.open(c).get(0).str("tool").equals("build_video"), c);
        check(List.of(400, 404, 409).contains(Support.status("POST", chat + "/answer", JsonValue.obj("approval", "ap-nope", "how", "once"))));
        ok(chat + "/answer", JsonValue.obj("approval", AutopilotChats.open(c).get(0).str("id"), "how", "chat"));
        c = AutopilotChats.await(cid);
        JsonValue j = Api.get("/api/autopilot/jobs").get("jobs");
        check(j.size() == 1 && j.get(0).str("video").equals(rid), j);
        String jp = chat + "/jobs/" + j.get(0).str("id");
        ok(jp, JsonValue.obj("state", "taken"));
        check(Support.status("POST", jp, JsonValue.obj("state", "taken")) == 409, "a build is taken by one page only");
        check(Api.get("/api/autopilot/jobs").get("jobs").is(JsonValue.arr()));
        AutopilotChats.local(AutopilotChats.say("Built."));
        ok(jp, JsonValue.obj("state", "done", "report", JsonValue.obj("made", JsonValue.arr("c1", "c2"), "failed", JsonValue.arr(), "built", true)));
        c = AutopilotChats.await(cid);
        check(c.get("log").any(x -> x.str("text").contains("made 2 scene(s), compiled")), c.get("log"));
        // (review 2026-12-11) a page that reports the same build again (a retry after a lost answer) changes nothing
        AutopilotChats.local(AutopilotChats.say("Built again?"));
        int asked = AutopilotChats.localLog().size();
        ok(jp, JsonValue.obj("state", "done", "report", JsonValue.obj("made", JsonValue.arr("c1", "c2", "c3"), "failed", JsonValue.arr(), "built", true)));
        c = AutopilotChats.await(cid);
        check(c.get("log").filter(x -> x.str("text").contains("scene(s)")).size() == 1 && AutopilotChats.localLog().size() == asked, c.get("log"));
        // allowed for this chat: a second build doesn't ask
        AutopilotChats.local(AutopilotChats.use("build_video", JsonValue.obj("video_id", rid)), AutopilotChats.say("Queued again."));
        c = AutopilotChats.message(cid, "again");
        check(AutopilotChats.open(c).isEmpty() && c.str("state").equals("done"), c.str("state"));
        ok(chat + "/jobs/" + Api.get("/api/autopilot/jobs").get("jobs").get(0).str("id"), JsonValue.obj("state", "failed", "report", JsonValue.obj("failed", JsonValue.arr("stopped"))));
        AutopilotChats.local(AutopilotChats.use("delete_video", JsonValue.obj("video_id", rid)), AutopilotChats.say("Kept."));
        c = AutopilotChats.message(cid, "delete it");
        ok(chat + "/answer", JsonValue.obj("approval", AutopilotChats.open(c).get(0).str("id"), "how", "deny"));
        AutopilotChats.await(cid);
        check(Support.status("/api/reels/" + rid) == 200, "denied: the video stays");
        // Never: the tool isn't offered at all
        ok(AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("deleting", "never")));
        AutopilotChats.local(AutopilotChats.say("fine"));
        AutopilotChats.message(cid, "hi");
        JsonValue body = AutopilotChats.body(0);
        JsonValue tools = body.has("tools") ? body.get("tools") : JsonValue.arr();
        check(!tools.any(t -> t.has("functionDeclarations") && t.get("functionDeclarations").any(fd -> fd.str("name").equals("delete_video"))), "Never: not offered");
        ok(AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("deleting", "ask")));
        JsonValue r = ok(chat + "/revert", JsonValue.obj());
        check(r.get("report").any(x -> x.str().contains("Recently deleted")) && Support.status("/api/reels/" + rid) == 404, r);
    }
}
