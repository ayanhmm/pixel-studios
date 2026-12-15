package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.J;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/**
 * Part of the autopilot group (2026-12-12, second batch): searching the Catalog by tags, a new picture with a name
 * already in the Catalog, a picture's variants following its change, a video's warnings (and a build held back by them),
 * Stop during a slow model call, and Pause ending as stopped so Continue picks it up (also with a tool call waiting), Stop on a chat that is not working. Then (2026-12-12) the check before it says done, and a scene tool's answer carrying the video's warnings.
 */
final class AutopilotFixes {
    private AutopilotFixes() {}

    private static final String SQ = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><rect width='10' height='10' fill='%s'/></svg>";

    private static String svg(String colour) { return String.format(SQ, colour); }

    private static J picture(String name, J tags) {
        return ok("/api/images/code", J.obj("name", name, "svg", svg("#964"), "description", "A test picture for the autopilot's Catalog search.", "tags", tags));
    }

    static void fixes(String cid) {
        String horse = picture("AP Zed pony", J.arr("character", "horses", "brown")).str("id");
        String barn = picture("AP Zed barn", J.arr("place", "barn")).str("id");
        String lantern = picture("AP Zed lantern", J.arr("thing", "lantern")).str("id");
        tags(cid, horse, barn);
        similar(cid, lantern);
        variants(cid, horse);
        warnings(cid);
        finalCheck(cid);
        stop(cid);
        pause(cid);
        pausePending(cid);
        stopIdle(cid);
        for (String id : List.of(horse, barn, lantern)) Api.delete("/api/images/" + id);
    }

    /** Tags: whole tags, plurals matching, all of them needed; catalog_tags counts them. */
    private static void tags(String cid, String horse, String barn) {
        Ap.local(Ap.use("search_catalog", J.obj("tags", J.arr("horse"), "kind", "images")),
                Ap.use("search_catalog", J.obj("query", "zed", "tags", J.arr("character", "brown"), "match", "all")),
                Ap.use("search_catalog", J.obj("tags", J.arr("barn", "brown"))),
                Ap.use("catalog_tags", J.obj("kind", "images")), Ap.say("Found."));
        J c = Ap.message(cid, "find the pony");
        List<J> s = Ap.ofTool(c, "search_catalog");
        String byTag = s.get(s.size() - 3).str("detail"), both = s.get(s.size() - 2).str("detail"), none = s.get(s.size() - 1).str("detail");
        check(byTag.contains(horse) && !byTag.contains(barn), "a tag matches its plural: " + byTag);
        check(both.contains(horse) && !both.contains(barn), "words and tags together: " + both);
        check(none.startsWith("Nothing in the Catalog") && none.contains("catalog_tags"), "every tag must match: " + none);
        String counts = Ap.lastOf(c, "catalog_tags").str("detail");
        check(counts.contains("horses") && counts.contains("barn"), counts);
        // (review 2026-12-15 #13) a one-letter tag matches only that tag: it used to match every picture
        Ap.local(Ap.use("search_catalog", J.obj("tags", J.arr("x"), "kind", "images")), Ap.say("None."));
        String x = Ap.lastOf(Ap.message(cid, "anything tagged x?"), "search_catalog").str("detail");
        check(x.startsWith("Nothing in the Catalog"), "a one-letter tag: " + x);
    }

    /** A new picture named like one in the Catalog isn't saved until the model looked (or says new_anyway). */
    private static void similar(String cid, String lantern) {
        J draw = J.obj("name", "Red lantern", "svg", svg("#c33"), "description", "A red paper lantern hanging from a string.", "tags", J.arr("thing", "lantern"));
        Ap.local(Ap.use("load_tools", J.obj("groups", J.arr("drawing"))), Ap.use("draw_picture", draw),
                Ap.use("draw_picture", draw.with("new_anyway", true)), Ap.say("Drawn."));
        J c = Ap.message(cid, "draw a red lantern");
        List<J> d = Ap.ofTool(c, "draw_picture");
        J first = d.get(d.size() - 2), second = d.get(d.size() - 1);
        check(!first.truthy("ok") && first.str("detail").contains(lantern) && first.str("detail").contains("new_anyway"), first);
        check(second.truthy("ok"), second);
        String made = Api.get("/api/state").get("images").find(x -> x.str("name").equals("Red lantern")).str("id");
        check(!Api.get("/api/state").get("images").find(x -> x.str("id").equals(made)).has("new_anyway"), "new_anyway isn't saved");
        Api.delete("/api/images/" + made);
        // (review 2026-12-15 #5) only the words that say what it is count: a brown lamp isn't held back by a brown pony or a lantern
        J lamp = J.obj("name", "Brown lamp", "svg", svg("#853"), "description", "A brown desk lamp with a round shade.", "tags", J.arr("thing", "brown"));
        Ap.local(Ap.use("draw_picture", lamp), Ap.say("Drawn."));
        J l = Ap.lastOf(Ap.message(cid, "draw a brown lamp"), "draw_picture");
        check(l.truthy("ok"), "a brown lamp is new: " + l);
        for (J i : Api.get("/api/state").get("images").filter(x -> x.str("name").equals("Brown lamp"))) Api.delete("/api/images/" + i.str("id"));
    }

    /** A changed drawing: the answer names its variants; the model ending without them gets one reminder. */
    private static void variants(String cid, String horse) {
        String side = ok("/api/images/" + horse + "/variants", J.obj("name", "Side view", "svg", svg("#753"))).get("variants").find(v -> v.str("name").equals("Side view")).str("id");
        Ap.local(Ap.use("load_tools", J.obj("groups", J.arr("drawing"))), Ap.use("change_drawing", J.obj("image_id", horse, "svg", svg("#a75"))),
                Ap.say("Changed."), Ap.say("Left the side view as it is on purpose."));
        J c = Ap.message(cid, "make the pony lighter");
        check(Ap.lastOf(c, "change_drawing").str("detail").contains("Side view"), Ap.lastOf(c, "change_drawing"));
        List<J> log = Ap.localLog();
        check(log.get(log.size() - 1).toString().contains("not its other variants") && log.get(log.size() - 1).toString().contains("Side view"), "the reminder reaches the model");
        check(c.str("state").equals("done"), "one reminder, then the chat ends: " + c.str("state"));
        Api.delete("/api/images/" + horse + "/variants/" + side);
    }

    /** video_warnings: a scene made here with an empty card; a scene made at a site not downloaded yet; build_video held back. */
    private static void warnings(String cid) {
        J r = Api.newReel("cinematic-nature", "AP warned", List.of("a ghost waves", "hills"));
        String rid = r.str("id"), clip = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        String ghost = ok("/api/reels/" + rid + "/images", J.obj("kind", "character", "name", "Ghost", "notes", "")).str("id");
        ok(clip, J.obj("maker", "custom", "template", "story-card", "images", J.obj("characters", J.arr(ghost))));
        ok(Ap.SETTINGS, J.obj("permissions", J.obj("building", "allowed")));
        Ap.local(Ap.use("video_warnings", J.obj("video_id", rid)), Ap.use("build_video", J.obj("video_id", rid)), Ap.say("Held back."));
        J c = Ap.message(cid, "build it");
        String w = Ap.lastOf(c, "video_warnings").str("detail");
        check(w.contains("Missing pictures") && w.contains("Ghost") && w.contains("Not downloaded yet"), w);
        J b = Ap.lastOf(c, "build_video");
        check(!b.truthy("ok") && b.str("detail").contains("anyway") && Api.get("/api/autopilot/jobs").get("jobs").filter(j -> j.str("video").equals(rid)).isEmpty(), b);
        Ap.local(Ap.use("build_video", J.obj("video_id", rid, "anyway", true)), Ap.say("Queued."));
        Ap.message(cid, "build it as it is");
        J job = Api.get("/api/autopilot/jobs").get("jobs").find(j -> j.str("video").equals(rid));
        ok(Ap.CHATS + "/" + job.str("chat") + "/jobs/" + job.str("id"), J.obj("state", "failed", "report", J.obj("failed", J.arr("no page in the test"))));
        Ap.await(cid);
        ok(Ap.SETTINGS, J.obj("permissions", J.obj("building", "ask")));
        Api.delete("/api/reels/" + rid);
    }

    /** The check before done: a drawing not looked at and a video left with warnings are named once, then the chat ends. */
    private static void finalCheck(String cid) {
        J r = Api.newReel("cinematic-nature", "AP checked", List.of("a ghost waves"));
        String rid = r.str("id"), clip = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        String ghost = ok("/api/reels/" + rid + "/images", J.obj("kind", "character", "name", "Ghost", "notes", "")).str("id");
        ok(clip, J.obj("maker", "custom", "template", "story-card", "images", J.obj("characters", J.arr(ghost))));
        String before = Api.get("/api/autopilot").get("settings").get("permissions").str("scenes");
        ok(Ap.SETTINGS, J.obj("permissions", J.obj("scenes", "allowed")));
        J kite = J.obj("name", "AP Zed kite", "svg", svg("#39c"), "description", "A blue diamond kite with a long tail.", "tags", J.arr("thing", "kite"), "new_anyway", true);
        Ap.local(Ap.use("load_tools", J.obj("groups", J.arr("drawing", "scenes"))), Ap.use("draw_picture", kite),
                Ap.use("add_scene", J.obj("video_id", rid, "prompt", "the ghost flies a kite")), Ap.say("All done."), Ap.say("The Ghost card still needs a picture: that's yours to give."));
        J c = Ap.message(cid, "draw a kite and add a scene");
        J add = Ap.lastOf(c, "add_scene");
        String sentAll = Ap.allSent();
        check(add.truthy("ok") && sentAll.contains("The video now has these warnings") && sentAll.contains("Ghost"), "a scene tool's answer has the warnings: " + add);
        long asked = Support.last(c.get("log").filter(x -> x.str("kind").equals("user"))).num("n");
        List<J> notes = c.get("log").filter(x -> x.num("n") > asked && x.str("text").startsWith("Before you finish"));
        check(notes.size() == 1 && notes.get(0).str("text").contains("AP Zed kite") && notes.get(0).str("text").contains(rid), "one check, naming the drawing and the video: " + notes);
        List<J> sent = Ap.localLog();
        check(sent.get(sent.size() - 1).toString().contains("Before you finish"), "the check reaches the model");
        check(c.str("state").equals("done") && c.get("log").any(x -> x.str("text").contains("yours to give")), "then the chat ends: " + c.str("state"));
        ok(Ap.SETTINGS, J.obj("permissions", J.obj("scenes", before.isBlank() ? "ask" : before)));
        for (J i : Api.get("/api/state").get("images").filter(x -> x.str("name").equals("AP Zed kite"))) Api.delete("/api/images/" + i.str("id"));
        Api.delete("/api/reels/" + rid);
    }

    /** Stop during a slow model call: seen at once ("Stopping…"), and the chat stops without waiting for the model. */
    private static void stop(String cid) {
        Ap.local(J.obj("text", "too late", "delay", 8000));
        ok(Ap.CHATS + "/" + cid + "/message", J.obj("text", "think about it"));
        Api.waitFor(() -> Api.get(Ap.CHATS + "/" + cid).truthy("running") ? true : null, "the chat working", 10);
        long t0 = System.currentTimeMillis();
        J now = ok(Ap.CHATS + "/" + cid + "/stop", J.obj());
        check(now.truthy("stopping") || now.str("state").equals("stopped") || String.valueOf(now).contains("Stopping"), now);
        J c = Ap.await(cid);
        long took = System.currentTimeMillis() - t0;
        check(c.str("state").equals("stopped") && took < 5000, "stopped in " + took + " ms: " + c.str("state"));
        check(!c.truthy("stopping") && !c.get("log").any(x -> x.str("text").contains("too late")), c.get("log"));
    }

    /** Pause: the chat ends as stopped (so the page offers Continue), and Continue goes on once Pause is off. */
    private static void pause(String cid) {
        ok(Ap.SETTINGS, J.obj("paused", true));
        Ap.local(Ap.say("Done after the pause."));
        J c = Ap.message(cid, "go on");
        check(c.str("state").equals("stopped") && c.str("status").startsWith("Paused"), c.str("state") + " " + c.str("status"));
        ok(Ap.SETTINGS, J.obj("paused", false));
        ok(Ap.CHATS + "/" + cid + "/continue", J.obj());
        c = Ap.await(cid);
        check(c.str("state").equals("done") && c.get("log").any(x -> x.str("text").contains("Done after the pause")), c.str("state"));
    }

    /** (review 2026-12-15 #6) Pause with an approved tool call waiting: it stops before the call; Continue runs it. */
    private static void pausePending(String cid) {
        J r = Api.newReel("cinematic-nature", "AP paused", List.of("hills"));
        String rid = r.str("id");
        String before = Api.get("/api/autopilot").get("settings").get("permissions").str("scenes");
        ok(Ap.SETTINGS, J.obj("permissions", J.obj("scenes", "ask")));
        try {
            Ap.local(Ap.use("load_tools", J.obj("groups", J.arr("scenes"))), Ap.use("add_scene", J.obj("video_id", rid, "prompt", "a kite over the hills")), Ap.say("Added."));
            J c = Ap.message(cid, "add a kite scene");
            check(c.str("state").equals("waiting") && !Ap.open(c).isEmpty(), "the scene waits for a yes: " + c.str("state"));
            long ran = Ap.ofTool(c, "add_scene").stream().filter(x -> x.truthy("ok")).count();
            ok(Ap.SETTINGS, J.obj("paused", true));
            ok(Ap.CHATS + "/" + cid + "/answer", J.obj("approval", Ap.open(c).get(0).str("id"), "how", "once"));
            c = Ap.await(cid);
            check(c.str("state").equals("stopped") && c.str("status").startsWith("Paused"), "paused before the call: " + c.str("state") + " " + c.str("status"));
            check(Ap.ofTool(c, "add_scene").stream().filter(x -> x.truthy("ok")).count() == ran, "the call didn't run while paused");
            ok(Ap.SETTINGS, J.obj("paused", false));
            ok(Ap.CHATS + "/" + cid + "/continue", J.obj());
            c = Ap.await(cid);
            check(c.str("state").equals("done") && Ap.ofTool(c, "add_scene").stream().filter(x -> x.truthy("ok")).count() == ran + 1, "Continue runs it: " + c.str("state"));
        } finally {
            ok(Ap.SETTINGS, J.obj("paused", false, "permissions", J.obj("scenes", before.isBlank() ? "ask" : before)));
            Api.delete("/api/reels/" + rid);
        }
    }

    /** (review 2026-12-15 #4) Stop on a chat that isn't working ends it at once: never left at "Stopping…". */
    private static void stopIdle(String cid) {
        J now = ok(Ap.CHATS + "/" + cid + "/stop", J.obj());
        J c = Api.get(Ap.CHATS + "/" + cid);
        check(c.str("state").equals("stopped") && !c.truthy("stopping") && !c.str("status").startsWith("Stopping"), "an idle chat stops at once: " + now + " " + c.str("status"));
        Ap.local(Ap.say("Back."));
        c = Ap.message(cid, "hello again");
        check(c.str("state").equals("done") && !c.truthy("stopping"), "and the next message runs: " + c.str("state"));
    }
}
