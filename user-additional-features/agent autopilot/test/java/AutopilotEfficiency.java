package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Part of `autopilot` (2026-12-17, owner: "improve auto-pilot efficiency"): guides reach the writing model, a found picture
 * becomes a card in one call and an empty card is refused, build_status says when nothing is building and when to stop
 * asking, check_built_video waits for a compiled video, the step-by-step guide and its route, start_video, and undoing a
 * whole message's work (the owner's ↶ Undo and the model's own undo_turn).
 */
final class AutopilotEfficiency {
    private AutopilotEfficiency() {}

    private static final String PROJECT = "cinematic-nature";

    static void efficiency() {
        writerGuides();
        String rid = startVideo();
        cardsInOneCall(rid);
        buildStatus(rid);
        steps(rid);
        undo();
        Api.delete("/api/reels/" + rid);
    }

    /** The always-give setting (checked: ids, at most 5) and a guide the chat read both reach the writer's first request. */
    private static void writerGuides() {
        JsonValue always = ok("/api/guides", JsonValue.obj("title", "AP always guide", "group", "Story writing", "when", "every video", "text", "ZZ-ALWAYS-GIVEN: three acts."));
        JsonValue read = ok("/api/guides", JsonValue.obj("title", "AP read guide", "group", "Story writing", "when", "dusk videos", "text", "ZZ-READ-BY-CHAT: end on the dusk."));
        String a = always.str("id"), r = read.str("id");
        check(Support.status("POST", AutopilotChats.SETTINGS, JsonValue.obj("writer_guides", JsonValue.arr("not a guide"))) == 400, "a writer guide must be a guide id");
        check(Support.status("POST", AutopilotChats.SETTINGS, JsonValue.obj("writer_guides", JsonValue.arr("gd-aaaa1", "gd-aaaa2", "gd-aaaa3", "gd-aaaa4", "gd-aaaa5", "gd-aaaa6"))) == 400, "at most 5 writer guides");
        ok(AutopilotChats.SETTINGS, JsonValue.obj("writer_guides", JsonValue.arr(a)));
        eq(Api.get("/api/autopilot").get("settings").get("writer_guides"), JsonValue.arr(a));
        JsonValue doc = JsonValue.obj("title", "AP guided dusk", "scenes", JsonValue.arr(JsonValue.obj("prompt", "the sun sets")));
        AutopilotChats.local(AutopilotChats.use("read_guide", JsonValue.obj("name", r)), AutopilotMaking.write("dusk"), AutopilotChats.say(doc.toString()), AutopilotChats.say("Drafted."));
        int before = AutopilotChats.localLog().size();
        JsonValue c = AutopilotChats.chat("Write a guided dusk short");
        List<String> sent = AutopilotChats.localLog().stream().skip(before).map(x -> x.get("body").toString()).toList();
        check(sent.size() >= 3, sent.size());
        String writer = sent.get(2);
        check(writer.contains("ZZ-ALWAYS-GIVEN") && writer.contains("ZZ-READ-BY-CHAT"), "the writer's first request carries the owner's always-given guide and the one the chat read");
        check(c.get("drafts").size() == 1, c.get("log"));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("writer_guides", JsonValue.arr()));
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
        Api.delete("/api/guides/" + a);
        Api.delete("/api/guides/" + r);
    }

    /** start_video makes an empty video to build step by step. */
    private static String startVideo() {
        AutopilotChats.local(AutopilotChats.use("start_video", JsonValue.obj("project_id", PROJECT, "title", "AP step video")), AutopilotChats.say("Started."));
        JsonValue c = AutopilotChats.chat("Start a video I'll build step by step");
        JsonValue made = c.get("made").find(m -> m.str("kind").equals("video"));
        String rid = made.str("id");
        JsonValue reel = Api.get("/api/reels/" + rid);
        check(reel.str("title").equals("AP step video") && reel.get("clips").size() == 0, reel);
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
        return rid;
    }

    /** search_catalog gives the exact call; set_video_card with image_id makes the card from the picture; an empty card is refused with close matches. */
    private static void cardsInOneCall(String rid) {
        JsonValue pic = ok("/api/images/code", JsonValue.obj("name", "AP lantern", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#fc0\"/></svg>", "tags", "thing"));
        String iid = pic.str("id");
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("query", "AP lantern", "video_id", rid)),
                AutopilotChats.use("set_video_card", JsonValue.obj("video_id", rid, "fields", JsonValue.obj("kind", "thing", "name", "AP lantern"))),
                AutopilotChats.use("set_video_card", JsonValue.obj("video_id", rid, "image_id", iid)),
                AutopilotChats.say("Carded."));
        JsonValue c = AutopilotChats.chat("Give the video the lantern");
        List<JsonValue> st = c.get("log").filter(x -> x.opt("kind").is("step"));
        String hint = JsonValue.parse(st.get(0).str("detail")).get("images").get(0).str("card");
        check(hint.equals("not a card yet: " + iid + ", add it in one call: set_video_card {\"video_id\": \"" + rid + "\", \"image_id\": \"" + iid + "\"}"), "the search result carries the exact call", hint);
        check(!st.get(1).truthy("ok") && st.get(1).str("detail").contains("No card made") && st.get(1).str("detail").contains(iid), "an empty card is refused, with the close match", st.get(1));
        check(st.get(2).truthy("ok"), st.get(2));
        JsonValue cards = Api.get("/api/reels/" + rid).get("images");
        check(cards.size() == 1 && cards.get(0).str("name").equals("AP lantern") && cards.get(0).str("library").equals(iid), "one card, from the picture", cards);
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
    }

    /** Nothing building: build_status says so and what to do; the same answer twice says to stop. check_built_video waits for a compiled video. */
    private static void buildStatus(String rid) {
        AutopilotChats.local(AutopilotChats.use("build_status", JsonValue.obj("video_id", rid)), AutopilotChats.use("build_status", JsonValue.obj("video_id", rid)),
                AutopilotChats.use("check_built_video", JsonValue.obj("video_id", rid)), AutopilotChats.say("Not built."));
        JsonValue c = AutopilotChats.chat("Is it built?");
        List<JsonValue> st = AutopilotChats.ofTool(c, "build_status");
        check(st.get(0).str("detail").contains("never compiled") && st.get(0).str("detail").contains("build_video"), st.get(0));
        check(st.get(1).str("detail").startsWith("Same as before: stop checking"), st.get(1));
        JsonValue chk = AutopilotChats.lastOf(c, "check_built_video");
        check(!chk.truthy("ok") && chk.str("detail").contains("isn't compiled yet"), chk);
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
    }

    /** The step plan and each step's slice: small, with what the video has so far; the scenes step has the story so far. */
    private static void steps(String rid) {
        JsonValue list = Api.get("/api/docs/agents/steps");
        eq(JsonValue.of(list.get("stages").map(s -> s.str("id"))), JsonValue.arr("setup", "audio", "scenes", "check"), list);
        for (String stage : List.of("setup", "audio", "scenes", "check")) {
            JsonValue s = Api.get("/api/docs/agents/steps/" + stage + "?video=" + rid);
            check(s.str("stage").equals(stage) && s.str("text").length() > 200, s);
            check(s.toString().length() < 12_000, "a step's slice stays small: " + stage + " " + s.toString().length());
            check(s.get("state").toString().contains("AP lantern"), "each step says what the video has so far", s.get("state"));
            if (stage.equals("scenes")) check(s.get("state").has("story_so_far"), "the scenes step has the story so far", s);
        }
        check(Support.status("/api/docs/agents/steps/nope") == 404, "no such step");
        AutopilotChats.local(AutopilotChats.use("step_guide", JsonValue.obj("stage", "scenes", "video_id", rid)), AutopilotChats.say("Read."));
        JsonValue c = AutopilotChats.chat("How do I add scenes?");
        String d = AutopilotChats.lastOf(c, "step_guide").str("detail"), answer = AutopilotChats.body(-1).toString();   // (the log keeps the start; the model gets it whole)
        check(d.startsWith("# Step 3 of 4") && answer.contains("AP lantern") && answer.contains("The story so far"), "the step's rules, then the video so far and the story so far", d);
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
    }

    /** ↶ Undo puts back what one message did, and only that message; the model's undo_turn does the same for its own work. */
    private static void undo() {
        AutopilotChats.local(AutopilotChats.use("start_video", JsonValue.obj("project_id", PROJECT, "title", "AP undo one")), AutopilotChats.say("Made one."));
        JsonValue c = AutopilotChats.chat("Make the first video");
        String cid = c.str("id"), chat = AutopilotChats.CHATS + "/" + cid;
        String one = c.get("made").get(0).str("id");
        JsonValue pic = ok("/api/images/code", JsonValue.obj("name", "AP undo kite", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\"/></svg>"));
        AutopilotChats.local(AutopilotChats.use("set_video_card", JsonValue.obj("video_id", one, "image_id", pic.str("id"))),
                AutopilotChats.use("start_video", JsonValue.obj("project_id", PROJECT, "title", "AP undo two")), AutopilotChats.say("Carded and made two."));
        c = AutopilotChats.message(cid, "Add a kite and make a second one");
        String two = c.get("made").find(m -> m.str("name").equals("AP undo two")).str("id");
        JsonValue user2 = c.get("log").filter(x -> x.opt("kind").is("user")).get(1);
        check(user2.num("turn") == 2 && c.get("undoable").any(t -> t.num() == 2), "each message is a turn, and its work can be undone", c.get("undoable"));
        check(Api.get("/api/reels/" + one).get("images").size() == 1, "the card is there");
        JsonValue r = ok(chat + "/undo", JsonValue.obj("turn", 2));
        check(Support.status("/api/reels/" + two) == 404 && Api.get("/api/reels/" + one).get("images").size() == 0, "message 2's video went and its card change was put back", r);
        check(Support.status("/api/reels/" + one) == 200, "message 1's video stays");
        check(r.get("chat").get("undoable").all(t -> t.num() != 2), "undone once", r.get("chat").get("undoable"));
        check(Support.status("POST", chat + "/undo", JsonValue.obj("turn", 2)) == 400, "nothing left to undo for that message");
        // the model undoes its own work when it made things worse
        AutopilotChats.local(AutopilotChats.use("start_video", JsonValue.obj("project_id", PROJECT, "title", "AP undo three")), AutopilotChats.use("undo_turn", JsonValue.obj()), AutopilotChats.say("Undid it."));
        c = AutopilotChats.message(cid, "Make a third, then think again");
        String three = c.get("made").find(m -> m.str("name").equals("AP undo three")).str("id");
        JsonValue u = AutopilotChats.lastOf(c, "undo_turn");
        check(u.truthy("ok") && u.str("detail").startsWith("Undone") && Support.status("/api/reels/" + three) == 404, u);
        Api.delete("/api/reels/" + one);
        Api.delete("/api/images/" + pic.str("id"));
        Api.delete(chat);
    }
}
