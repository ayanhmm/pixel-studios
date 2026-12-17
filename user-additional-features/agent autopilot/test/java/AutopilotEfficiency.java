package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.J;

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
        J always = ok("/api/guides", J.obj("title", "AP always guide", "group", "Story writing", "when", "every video", "text", "ZZ-ALWAYS-GIVEN: three acts."));
        J read = ok("/api/guides", J.obj("title", "AP read guide", "group", "Story writing", "when", "dusk videos", "text", "ZZ-READ-BY-CHAT: end on the dusk."));
        String a = always.str("id"), r = read.str("id");
        check(Support.status("POST", Ap.SETTINGS, J.obj("writer_guides", J.arr("not a guide"))) == 400, "a writer guide must be a guide id");
        check(Support.status("POST", Ap.SETTINGS, J.obj("writer_guides", J.arr("gd-aaaa1", "gd-aaaa2", "gd-aaaa3", "gd-aaaa4", "gd-aaaa5", "gd-aaaa6"))) == 400, "at most 5 writer guides");
        ok(Ap.SETTINGS, J.obj("writer_guides", J.arr(a)));
        eq(Api.get("/api/autopilot").get("settings").get("writer_guides"), J.arr(a));
        J doc = J.obj("title", "AP guided dusk", "scenes", J.arr(J.obj("prompt", "the sun sets")));
        Ap.local(Ap.use("read_guide", J.obj("name", r)), AutopilotMaking.write("dusk"), Ap.say(doc.toString()), Ap.say("Drafted."));
        int before = Ap.localLog().size();
        J c = Ap.chat("Write a guided dusk short");
        List<String> sent = Ap.localLog().stream().skip(before).map(x -> x.get("body").toString()).toList();
        check(sent.size() >= 3, sent.size());
        String writer = sent.get(2);
        check(writer.contains("ZZ-ALWAYS-GIVEN") && writer.contains("ZZ-READ-BY-CHAT"), "the writer's first request carries the owner's always-given guide and the one the chat read");
        check(c.get("drafts").size() == 1, c.get("log"));
        ok(Ap.SETTINGS, J.obj("writer_guides", J.arr()));
        Api.delete(Ap.CHATS + "/" + c.str("id"));
        Api.delete("/api/guides/" + a);
        Api.delete("/api/guides/" + r);
    }

    /** start_video makes an empty video to build step by step. */
    private static String startVideo() {
        Ap.local(Ap.use("start_video", J.obj("project_id", PROJECT, "title", "AP step video")), Ap.say("Started."));
        J c = Ap.chat("Start a video I'll build step by step");
        J made = c.get("made").find(m -> m.str("kind").equals("video"));
        String rid = made.str("id");
        J reel = Api.get("/api/reels/" + rid);
        check(reel.str("title").equals("AP step video") && reel.get("clips").size() == 0, reel);
        Api.delete(Ap.CHATS + "/" + c.str("id"));
        return rid;
    }

    /** search_catalog gives the exact call; set_video_card with image_id makes the card from the picture; an empty card is refused with close matches. */
    private static void cardsInOneCall(String rid) {
        J pic = ok("/api/images/code", J.obj("name", "AP lantern", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#fc0\"/></svg>", "tags", "thing"));
        String iid = pic.str("id");
        Ap.local(Ap.use("search_catalog", J.obj("query", "AP lantern", "video_id", rid)),
                Ap.use("set_video_card", J.obj("video_id", rid, "fields", J.obj("kind", "thing", "name", "AP lantern"))),
                Ap.use("set_video_card", J.obj("video_id", rid, "image_id", iid)),
                Ap.say("Carded."));
        J c = Ap.chat("Give the video the lantern");
        List<J> st = c.get("log").filter(x -> x.opt("kind").is("step"));
        String hint = J.parse(st.get(0).str("detail")).get("images").get(0).str("card");
        check(hint.equals("not a card yet: " + iid + ", add it in one call: set_video_card {\"video_id\": \"" + rid + "\", \"image_id\": \"" + iid + "\"}"), "the search result carries the exact call", hint);
        check(!st.get(1).truthy("ok") && st.get(1).str("detail").contains("No card made") && st.get(1).str("detail").contains(iid), "an empty card is refused, with the close match", st.get(1));
        check(st.get(2).truthy("ok"), st.get(2));
        J cards = Api.get("/api/reels/" + rid).get("images");
        check(cards.size() == 1 && cards.get(0).str("name").equals("AP lantern") && cards.get(0).str("library").equals(iid), "one card, from the picture", cards);
        Api.delete(Ap.CHATS + "/" + c.str("id"));
    }

    /** Nothing building: build_status says so and what to do; the same answer twice says to stop. check_built_video waits for a compiled video. */
    private static void buildStatus(String rid) {
        Ap.local(Ap.use("build_status", J.obj("video_id", rid)), Ap.use("build_status", J.obj("video_id", rid)),
                Ap.use("check_built_video", J.obj("video_id", rid)), Ap.say("Not built."));
        J c = Ap.chat("Is it built?");
        List<J> st = Ap.ofTool(c, "build_status");
        check(st.get(0).str("detail").contains("never compiled") && st.get(0).str("detail").contains("build_video"), st.get(0));
        check(st.get(1).str("detail").startsWith("Same as before: stop checking"), st.get(1));
        J chk = Ap.lastOf(c, "check_built_video");
        check(!chk.truthy("ok") && chk.str("detail").contains("isn't compiled yet"), chk);
        Api.delete(Ap.CHATS + "/" + c.str("id"));
    }

    /** The step plan and each step's slice: small, with what the video has so far; the scenes step has the story so far. */
    private static void steps(String rid) {
        J list = Api.get("/api/docs/agents/steps");
        eq(J.of(list.get("stages").map(s -> s.str("id"))), J.arr("setup", "audio", "scenes", "check"), list);
        for (String stage : List.of("setup", "audio", "scenes", "check")) {
            J s = Api.get("/api/docs/agents/steps/" + stage + "?video=" + rid);
            check(s.str("stage").equals(stage) && s.str("text").length() > 200, s);
            check(s.toString().length() < 12_000, "a step's slice stays small: " + stage + " " + s.toString().length());
            check(s.get("state").toString().contains("AP lantern"), "each step says what the video has so far", s.get("state"));
            if (stage.equals("scenes")) check(s.get("state").has("story_so_far"), "the scenes step has the story so far", s);
        }
        check(Support.status("/api/docs/agents/steps/nope") == 404, "no such step");
        Ap.local(Ap.use("step_guide", J.obj("stage", "scenes", "video_id", rid)), Ap.say("Read."));
        J c = Ap.chat("How do I add scenes?");
        String d = Ap.lastOf(c, "step_guide").str("detail"), answer = Ap.body(-1).toString();   // (the log keeps the start; the model gets it whole)
        check(d.startsWith("# Step 3 of 4") && answer.contains("AP lantern") && answer.contains("The story so far"), "the step's rules, then the video so far and the story so far", d);
        Api.delete(Ap.CHATS + "/" + c.str("id"));
    }

    /** ↶ Undo puts back what one message did, and only that message; the model's undo_turn does the same for its own work. */
    private static void undo() {
        Ap.local(Ap.use("start_video", J.obj("project_id", PROJECT, "title", "AP undo one")), Ap.say("Made one."));
        J c = Ap.chat("Make the first video");
        String cid = c.str("id"), chat = Ap.CHATS + "/" + cid;
        String one = c.get("made").get(0).str("id");
        J pic = ok("/api/images/code", J.obj("name", "AP undo kite", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\"/></svg>"));
        Ap.local(Ap.use("set_video_card", J.obj("video_id", one, "image_id", pic.str("id"))),
                Ap.use("start_video", J.obj("project_id", PROJECT, "title", "AP undo two")), Ap.say("Carded and made two."));
        c = Ap.message(cid, "Add a kite and make a second one");
        String two = c.get("made").find(m -> m.str("name").equals("AP undo two")).str("id");
        J user2 = c.get("log").filter(x -> x.opt("kind").is("user")).get(1);
        check(user2.num("turn") == 2 && c.get("undoable").any(t -> t.num() == 2), "each message is a turn, and its work can be undone", c.get("undoable"));
        check(Api.get("/api/reels/" + one).get("images").size() == 1, "the card is there");
        J r = ok(chat + "/undo", J.obj("turn", 2));
        check(Support.status("/api/reels/" + two) == 404 && Api.get("/api/reels/" + one).get("images").size() == 0, "message 2's video went and its card change was put back", r);
        check(Support.status("/api/reels/" + one) == 200, "message 1's video stays");
        check(r.get("chat").get("undoable").all(t -> t.num() != 2), "undone once", r.get("chat").get("undoable"));
        check(Support.status("POST", chat + "/undo", J.obj("turn", 2)) == 400, "nothing left to undo for that message");
        // the model undoes its own work when it made things worse
        Ap.local(Ap.use("start_video", J.obj("project_id", PROJECT, "title", "AP undo three")), Ap.use("undo_turn", J.obj()), Ap.say("Undid it."));
        c = Ap.message(cid, "Make a third, then think again");
        String three = c.get("made").find(m -> m.str("name").equals("AP undo three")).str("id");
        J u = Ap.lastOf(c, "undo_turn");
        check(u.truthy("ok") && u.str("detail").startsWith("Undone") && Support.status("/api/reels/" + three) == 404, u);
        Api.delete("/api/reels/" + one);
        Api.delete("/api/images/" + pic.str("id"));
        Api.delete(chat);
    }
}
