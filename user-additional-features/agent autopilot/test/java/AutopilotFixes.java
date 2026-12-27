package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;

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

    private static JsonValue picture(String name, JsonValue tags) {
        return ok("/api/images/code", JsonValue.obj("name", name, "svg", svg("#964"), "description", "A test picture for the autopilot's Catalog search.", "tags", tags));
    }

    static void fixes(String cid) {
        String horse = picture("AP Zed pony", JsonValue.arr("character", "horses", "brown")).str("id");
        String barn = picture("AP Zed barn", JsonValue.arr("place", "barn")).str("id");
        String lantern = picture("AP Zed lantern", JsonValue.arr("thing", "lantern")).str("id");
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
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("tags", JsonValue.arr("horse"), "kind", "images")),
                AutopilotChats.use("search_catalog", JsonValue.obj("query", "zed", "tags", JsonValue.arr("character", "brown"), "match", "all")),
                AutopilotChats.use("search_catalog", JsonValue.obj("tags", JsonValue.arr("barn", "brown"))),
                AutopilotChats.use("catalog_tags", JsonValue.obj("kind", "images")), AutopilotChats.say("Found."));
        JsonValue c = AutopilotChats.message(cid, "find the pony");
        List<JsonValue> s = AutopilotChats.ofTool(c, "search_catalog");
        String byTag = s.get(s.size() - 3).str("detail"), both = s.get(s.size() - 2).str("detail"), none = s.get(s.size() - 1).str("detail");
        check(byTag.contains(horse) && !byTag.contains(barn), "a tag matches its plural: " + byTag);
        check(both.contains(horse) && !both.contains(barn), "words and tags together: " + both);
        check(none.startsWith("Nothing in the Catalog") && none.contains("catalog_tags"), "every tag must match: " + none);
        String counts = AutopilotChats.lastOf(c, "catalog_tags").str("detail");
        check(counts.contains("horses") && counts.contains("barn"), counts);
        // (2026-12-27, owner) a 3D scene is kept as a picture and shown with the videos: found among them, plain pictures aren't
        JsonValue cam = JsonValue.obj("pos", JsonValue.arr(20, 12, 34), "look", JsonValue.arr(20, 8, 16), "fov", 50);
        String stage = picture("AP Zed market talk", JsonValue.arr("place", "zedscene")).str("id");
        ok("/api/3d-player/stage", JsonValue.obj("id", stage, "scene", JsonValue.obj("world", JsonValue.obj("kit", "blocky-world", "seed", 7), "cast", JsonValue.arr(), "shots", JsonValue.arr(JsonValue.obj("secs", 2, "from", cam)))));
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("query", "zed", "kind", "videos")), AutopilotChats.use("catalog_tags", JsonValue.obj("kind", "videos")), AutopilotChats.say("One."));
        JsonValue among = AutopilotChats.message(cid, "any 3D scenes?");
        String scenes = AutopilotChats.lastOf(among, "search_catalog").str("detail");
        check(scenes.contains(stage) && scenes.contains("3d_scene") && !scenes.contains(barn) && AutopilotChats.lastOf(among, "catalog_tags").str("detail").contains("zedscene"), scenes);
        Api.delete("/api/images/" + stage);
        // (review 2026-12-15 #13) a one-letter tag matches only that tag: it used to match every picture
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("tags", JsonValue.arr("x"), "kind", "images")), AutopilotChats.say("None."));
        String x = AutopilotChats.lastOf(AutopilotChats.message(cid, "anything tagged x?"), "search_catalog").str("detail");
        check(x.startsWith("Nothing in the Catalog"), "a one-letter tag: " + x);
    }

    /** A new picture named like one in the Catalog isn't saved until the model looked (or says new_anyway). */
    private static void similar(String cid, String lantern) {
        JsonValue draw = JsonValue.obj("name", "Red lantern", "svg", svg("#c33"), "description", "A red paper lantern hanging from a string.", "tags", JsonValue.arr("thing", "lantern"));
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("drawing"))), AutopilotChats.use("draw_picture", draw),
                AutopilotChats.use("draw_picture", draw.with("new_anyway", true)), AutopilotChats.say("Drawn."));
        JsonValue c = AutopilotChats.message(cid, "draw a red lantern");
        List<JsonValue> d = AutopilotChats.ofTool(c, "draw_picture");
        JsonValue first = d.get(d.size() - 2), second = d.get(d.size() - 1);
        check(!first.truthy("ok") && first.str("detail").contains(lantern) && first.str("detail").contains("new_anyway"), first);
        check(second.truthy("ok"), second);
        String made = Api.get("/api/state").get("images").find(x -> x.str("name").equals("Red lantern")).str("id");
        check(!Api.get("/api/state").get("images").find(x -> x.str("id").equals(made)).has("new_anyway"), "new_anyway isn't saved");
        Api.delete("/api/images/" + made);
        // (review 2026-12-15 #5) only the words that say what it is count: a brown lamp isn't held back by a brown pony or a lantern
        JsonValue lamp = JsonValue.obj("name", "Brown lamp", "svg", svg("#853"), "description", "A brown desk lamp with a round shade.", "tags", JsonValue.arr("thing", "brown"));
        AutopilotChats.local(AutopilotChats.use("draw_picture", lamp), AutopilotChats.say("Drawn."));
        JsonValue l = AutopilotChats.lastOf(AutopilotChats.message(cid, "draw a brown lamp"), "draw_picture");
        check(l.truthy("ok"), "a brown lamp is new: " + l);
        for (JsonValue i : Api.get("/api/state").get("images").filter(x -> x.str("name").equals("Brown lamp"))) Api.delete("/api/images/" + i.str("id"));
    }

    /** A changed drawing: the answer names its variants; the model ending without them gets one reminder. */
    private static void variants(String cid, String horse) {
        String side = ok("/api/images/" + horse + "/variants", JsonValue.obj("name", "Side view", "svg", svg("#753"))).get("variants").find(v -> v.str("name").equals("Side view")).str("id");
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("drawing"))), AutopilotChats.use("change_drawing", JsonValue.obj("image_id", horse, "svg", svg("#a75"))),
                AutopilotChats.say("Changed."), AutopilotChats.say("Left the side view as it is on purpose."));
        JsonValue c = AutopilotChats.message(cid, "make the pony lighter");
        check(AutopilotChats.lastOf(c, "change_drawing").str("detail").contains("Side view"), AutopilotChats.lastOf(c, "change_drawing"));
        List<JsonValue> log = AutopilotChats.localLog();
        check(log.get(log.size() - 1).toString().contains("not its other variants") && log.get(log.size() - 1).toString().contains("Side view"), "the reminder reaches the model");
        check(c.str("state").equals("done"), "one reminder, then the chat ends: " + c.str("state"));
        Api.delete("/api/images/" + horse + "/variants/" + side);
    }

    /** build_video is held back by a MUST FIX warning (a card with no picture), and goes on with anyway. */
    private static void warnings(String cid) {
        JsonValue r = Api.newReel("cinematic-nature", "AP warned", List.of("a ghost waves", "hills"));
        String rid = r.str("id"), clip = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        String ghost = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "Ghost", "notes", "")).str("id");
        ok(clip, JsonValue.obj("maker", "custom", "template", "story-card", "images", JsonValue.obj("characters", JsonValue.arr(ghost))));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("building", "allowed")));
        AutopilotChats.local(AutopilotChats.use("build_video", JsonValue.obj("video_id", rid)), AutopilotChats.say("Held back."));
        JsonValue c = AutopilotChats.message(cid, "build it");
        JsonValue b = AutopilotChats.lastOf(c, "build_video");
        check(!b.truthy("ok") && b.str("detail").contains("MUST FIX") && b.str("detail").contains("Ghost") && b.str("detail").contains("anyway")
                && Api.get("/api/autopilot/jobs").get("jobs").filter(j -> j.str("video").equals(rid)).isEmpty(), b);
        AutopilotChats.local(AutopilotChats.use("build_video", JsonValue.obj("video_id", rid, "anyway", true)), AutopilotChats.say("Queued."));
        AutopilotChats.message(cid, "build it as it is");
        JsonValue job = Api.get("/api/autopilot/jobs").get("jobs").find(j -> j.str("video").equals(rid));
        ok(AutopilotChats.CHATS + "/" + job.str("chat") + "/jobs/" + job.str("id"), JsonValue.obj("state", "failed", "report", JsonValue.obj("failed", JsonValue.arr("no page in the test"))));
        AutopilotChats.await(cid);
        ok(AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("building", "ask")));
        Api.delete("/api/reels/" + rid);
    }

    /** The check before done: a drawing not looked at and a video left with warnings are named once, then the chat ends. */
    private static void finalCheck(String cid) {
        JsonValue r = Api.newReel("cinematic-nature", "AP checked", List.of("a ghost waves"));
        String rid = r.str("id"), clip = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        String ghost = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "Ghost", "notes", "")).str("id");
        ok(clip, JsonValue.obj("maker", "custom", "template", "story-card", "images", JsonValue.obj("characters", JsonValue.arr(ghost))));
        String before = Api.get("/api/autopilot").get("settings").get("permissions").str("scenes");
        ok(AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("scenes", "allowed")));
        JsonValue kite = JsonValue.obj("name", "AP Zed kite", "svg", svg("#39c"), "description", "A blue diamond kite with a long tail.", "tags", JsonValue.arr("thing", "kite"), "new_anyway", true);
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("drawing", "scenes"))), AutopilotChats.use("draw_picture", kite),
                AutopilotChats.use("add_scene", JsonValue.obj("video_id", rid, "prompt", "the ghost flies a kite")), AutopilotChats.say("All done."), AutopilotChats.say("The Ghost card still needs a picture: that's yours to give."));
        JsonValue c = AutopilotChats.message(cid, "draw a kite and add a scene");
        JsonValue add = AutopilotChats.lastOf(c, "add_scene");
        String sentAll = AutopilotChats.allSent();
        check(add.truthy("ok") && sentAll.contains("Warnings for this video") && sentAll.contains("Ghost"), "a scene tool's answer has the warnings: " + add);
        long asked = Support.last(c.get("log").filter(x -> x.str("kind").equals("user"))).num("n");
        List<JsonValue> notes = c.get("log").filter(x -> x.num("n") > asked && x.str("text").startsWith("Before you finish"));
        check(notes.size() == 1 && notes.get(0).str("text").contains("AP Zed kite") && notes.get(0).str("text").contains(rid), "one check, naming the drawing and the video: " + notes);
        List<JsonValue> sent = AutopilotChats.localLog();
        check(sent.get(sent.size() - 1).toString().contains("Before you finish"), "the check reaches the model");
        check(c.str("state").equals("done") && c.get("log").any(x -> x.str("text").contains("yours to give")), "then the chat ends: " + c.str("state"));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("scenes", before.isBlank() ? "ask" : before)));
        for (JsonValue i : Api.get("/api/state").get("images").filter(x -> x.str("name").equals("AP Zed kite"))) Api.delete("/api/images/" + i.str("id"));
        Api.delete("/api/reels/" + rid);
    }

    /** Stop during a slow model call: seen at once ("Stopping…"), and the chat stops without waiting for the model. */
    private static void stop(String cid) {
        AutopilotChats.local(JsonValue.obj("text", "too late", "delay", 8000));
        ok(AutopilotChats.CHATS + "/" + cid + "/message", JsonValue.obj("text", "think about it"));
        Api.waitFor(() -> Api.get(AutopilotChats.CHATS + "/" + cid).truthy("running") ? true : null, "the chat working", 10);
        long t0 = System.currentTimeMillis();
        JsonValue now = ok(AutopilotChats.CHATS + "/" + cid + "/stop", JsonValue.obj());
        check(now.truthy("stopping") || now.str("state").equals("stopped") || String.valueOf(now).contains("Stopping"), now);
        JsonValue c = AutopilotChats.await(cid);
        long took = System.currentTimeMillis() - t0;
        check(c.str("state").equals("stopped") && took < 5000, "stopped in " + took + " ms: " + c.str("state"));
        check(!c.truthy("stopping") && !c.get("log").any(x -> x.str("text").contains("too late")), c.get("log"));
    }

    /** Pause: the chat ends as stopped (so the page offers Continue), and Continue goes on once Pause is off. */
    private static void pause(String cid) {
        ok(AutopilotChats.SETTINGS, JsonValue.obj("paused", true));
        AutopilotChats.local(AutopilotChats.say("Done after the pause."));
        JsonValue c = AutopilotChats.message(cid, "go on");
        check(c.str("state").equals("stopped") && c.str("status").startsWith("Paused"), c.str("state") + " " + c.str("status"));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("paused", false));
        ok(AutopilotChats.CHATS + "/" + cid + "/continue", JsonValue.obj());
        c = AutopilotChats.await(cid);
        check(c.str("state").equals("done") && c.get("log").any(x -> x.str("text").contains("Done after the pause")), c.str("state"));
    }

    /** (review 2026-12-15 #6) Pause with an approved tool call waiting: it stops before the call; Continue runs it. */
    private static void pausePending(String cid) {
        JsonValue r = Api.newReel("cinematic-nature", "AP paused", List.of("hills"));
        String rid = r.str("id");
        String before = Api.get("/api/autopilot").get("settings").get("permissions").str("scenes");
        ok(AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("scenes", "ask")));
        try {
            AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("scenes"))), AutopilotChats.use("add_scene", JsonValue.obj("video_id", rid, "prompt", "a kite over the hills")), AutopilotChats.say("Added."));
            JsonValue c = AutopilotChats.message(cid, "add a kite scene");
            check(c.str("state").equals("waiting") && !AutopilotChats.open(c).isEmpty(), "the scene waits for a yes: " + c.str("state"));
            long ran = AutopilotChats.ofTool(c, "add_scene").stream().filter(x -> x.truthy("ok")).count();
            ok(AutopilotChats.SETTINGS, JsonValue.obj("paused", true));
            ok(AutopilotChats.CHATS + "/" + cid + "/answer", JsonValue.obj("approval", AutopilotChats.open(c).get(0).str("id"), "how", "once"));
            c = AutopilotChats.await(cid);
            check(c.str("state").equals("stopped") && c.str("status").startsWith("Paused"), "paused before the call: " + c.str("state") + " " + c.str("status"));
            check(AutopilotChats.ofTool(c, "add_scene").stream().filter(x -> x.truthy("ok")).count() == ran, "the call didn't run while paused");
            ok(AutopilotChats.SETTINGS, JsonValue.obj("paused", false));
            ok(AutopilotChats.CHATS + "/" + cid + "/continue", JsonValue.obj());
            c = AutopilotChats.await(cid);
            check(c.str("state").equals("done") && AutopilotChats.ofTool(c, "add_scene").stream().filter(x -> x.truthy("ok")).count() == ran + 1, "Continue runs it: " + c.str("state"));
        } finally {
            ok(AutopilotChats.SETTINGS, JsonValue.obj("paused", false, "permissions", JsonValue.obj("scenes", before.isBlank() ? "ask" : before)));
            Api.delete("/api/reels/" + rid);
        }
    }

    /** (review 2026-12-15 #4) Stop on a chat that isn't working ends it at once: never left at "Stopping…". */
    private static void stopIdle(String cid) {
        JsonValue now = ok(AutopilotChats.CHATS + "/" + cid + "/stop", JsonValue.obj());
        JsonValue c = Api.get(AutopilotChats.CHATS + "/" + cid);
        check(c.str("state").equals("stopped") && !c.truthy("stopping") && !c.str("status").startsWith("Stopping"), "an idle chat stops at once: " + now + " " + c.str("status"));
        AutopilotChats.local(AutopilotChats.say("Back."));
        c = AutopilotChats.message(cid, "hello again");
        check(c.str("state").equals("done") && !c.truthy("stopping"), "and the next message runs: " + c.str("state"));
    }
}
