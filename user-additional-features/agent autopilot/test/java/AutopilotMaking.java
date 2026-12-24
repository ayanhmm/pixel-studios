package addontests.autopilot;

import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Part of the autopilot group: writing a video (the route tools are in AutopilotRouteToolsTests, building in AutopilotBuild). */
final class AutopilotMaking {
    private AutopilotMaking() {}

    static JsonValue write(String brief) { return AutopilotChats.use("write_video_document", JsonValue.obj("project_id", "cinematic-nature", "brief", brief)); }

    static void makingAVideo(java.nio.file.Path music) {
        // 4. write → create → build (Ask me → a page job, claimed once) → delete denied → revert
        JsonValue cv = JsonValue.obj("way", "layout", "size", JsonValue.obj("w", 1080, "h", 1920, "preset", "yt-shorts"), "title", "Sunrise", "layout", JsonValue.obj("bg", "frame", "dim", 30,
                "title", JsonValue.obj("x", 50, "y", 20, "w", 80, "size", 10, "color", "#ffffff", "outline", "#000000", "caps", true), "chars", JsonValue.arr()));
        JsonValue doc = JsonValue.obj("title", "Autopilot sunrise", "cover", cv, "covers", JsonValue.arr(cv.with("name", "Instagram post", "size", JsonValue.obj("w", 1080, "h", 1080, "preset", "ig-post"))),
                "scenes", JsonValue.arr(JsonValue.obj("prompt", "a sunrise over hills"), JsonValue.obj("prompt", "birds fly", "narration", "Birds fly over the hills.")));
        AutopilotChats.local(write("sunrise"), AutopilotChats.say("```json\n" + doc + "\n```"), AutopilotChats.say("Drafted."));
        JsonValue c = AutopilotChats.chat("Make a sunrise video");
        String cid = c.str("id");
        check(c.get("drafts").size() == 1 && c.get("log").find(x -> x.opt("tool").is("write_video_document")).str("detail").contains("2 scenes"), c.get("log"));
        weakDraft();
        projectInstructions(doc);
        studioSearch(doc);
        AutopilotRouteToolsTests.routeTools();
        AutopilotBuild.createAndBuild(c, cid, music);
    }

    /** (2026-12-24, found in a real run) A new draft far over a short's length goes back to the writing model once; one that comes back no better is kept, and the chat is told. */
    private static void weakDraft() {
        String line = "word ".repeat(45).strip();
        JsonValue wordy = JsonValue.obj("title", "Autopilot wordy", "scenes", JsonValue.arr(JsonValue.obj("prompt", "a sea", "narration", line), JsonValue.obj("prompt", "a sky", "narration", line)));
        JsonValue shorter = JsonValue.obj("title", "Autopilot shorter", "scenes", JsonValue.arr(JsonValue.obj("prompt", "a sea", "narration", "The sea wakes."), JsonValue.obj("prompt", "a sky", "narration", "The sky answers.")));
        for (JsonValue second : java.util.List.of(shorter, wordy)) {
            AutopilotChats.local(write("sea and sky"), AutopilotChats.say(wordy.toString()), AutopilotChats.say(second.toString()), AutopilotChats.say("Drafted."));
            JsonValue c = AutopilotChats.chat("Write a sea short");
            String told = AutopilotChats.lastOf(c, "write_video_document").str("detail");
            check(AutopilotChats.localLog().get(2).get("body").toString().contains("speak 90 words"), "the writing model is told what to shorten");
            check(second == shorter ? told.contains("Autopilot shorter") && told.contains("written again once") && !told.contains("STILL WEAK") : told.contains("STILL WEAK") && told.contains("90 words"), told);
            Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
        }
    }

    /**
     * 4a (2026-12-09, owner) the project's own instructions reach the writing model and open_project; the owner's guides go
     * as an index only, and the writing model gets a guide's text when it asks for it (need_guides).
     */
    private static void projectInstructions(JsonValue doc) {
        JsonValue gd = ok("/api/guides", JsonValue.obj("title", "AP story beats", "group", "Story writing", "when", "writing a short story video", "text", "ZZ-GUIDE-BODY: hook, turn, payoff."));
        JsonValue pin = ok("/api/instructions", JsonValue.obj("title", "AP nature rule", "text", "ZZ-PROJECT-RULE: always end on a sunset.", "project", "cinematic-nature"));
        String id = gd.str("id");
        AutopilotChats.local(AutopilotChats.use("open_project", JsonValue.obj("project_id", "cinematic-nature")), write("dusk"),
                AutopilotChats.say(JsonValue.obj("need_guides", JsonValue.arr(id, "gd-nope00")).toString()), AutopilotChats.say(doc.toString()), AutopilotChats.say("Drafted again."));
        JsonValue c2 = AutopilotChats.chat("Write a dusk short");
        java.util.List<String> g = AutopilotChats.localLog().stream().map(x -> x.get("body").toString()).toList();
        check(g.get(0).contains(id) && !g.get(0).contains("ZZ-GUIDE-BODY"), "the chat model gets the guides' index, not their text");
        check(g.get(1).contains("ZZ-PROJECT-RULE"), "open_project carries the project's own instructions");
        check(g.get(2).contains("ZZ-PROJECT-RULE") && g.get(2).contains(id) && !g.get(2).contains("ZZ-GUIDE-BODY"), "the writing model: the project's rules and the index");
        check(g.get(2).contains("Use the whole studio") && g.get(2).contains("story-card") && g.get(2).contains("templates.md"), "the writing model: the studio's resources and the format guides it may ask for");
        check(g.get(3).contains("ZZ-GUIDE-BODY"), "the writing model is given the guide it asked for");
        String w = c2.get("log").find(x -> x.opt("tool").is("write_video_document")).str("detail");
        check(w.contains(id) && w.contains("project's own instructions") && !w.contains("gd-nope00") && c2.get("drafts").size() == 1, w);
        Api.delete(AutopilotChats.CHATS + "/" + c2.str("id"));
        Api.delete("/api/guides/" + id);
        Api.delete("/api/instructions/" + pin.str("id"));
    }

    /**
     * (2026-12-16, owner: "ask him to search the index rather than sending the entire index in the prompts") search_studio
     * finds anything in the studio by source, lists the sources and refuses one that isn't there; the writing model's
     * need_search gets the matches before it writes. (2026-12-21) pick_best_match and need_search's qs search one thing several
     * ways and put the items together.
     */
    private static void studioSearch(JsonValue doc) {
        JsonValue rule = ok("/api/instructions", JsonValue.obj("title", "AP quokka rule", "text", "ZZ-QUOKKA-RULE: a smiling quokka waves in the last scene."));
        AutopilotChats.local(AutopilotChats.use("search_studio", JsonValue.obj("query", "quokka", "sources", JsonValue.arr("instructions"))), AutopilotChats.use("search_studio", JsonValue.obj("sources_list", true)),
                AutopilotChats.use("search_studio", JsonValue.obj("query", "x", "sources", JsonValue.arr("nope"))),
                AutopilotChats.use("pick_best_match", JsonValue.obj("descriptions", JsonValue.arr("quokka", "smiling quokka waves"), "source", "instructions")),
                AutopilotChats.use("pick_best_match", JsonValue.obj("descriptions", JsonValue.arr(), "source", "instructions")), AutopilotChats.say("Found."));
        JsonValue c = AutopilotChats.chat("Is there a rule about quokkas?");
        java.util.List<JsonValue> s = AutopilotChats.ofTool(c, "search_studio");
        String found = s.get(0).str("detail"), list = s.get(1).str("detail"), bad = s.get(2).str("detail");
        check(found.contains("[instructions] " + rule.str("id") + ": AP quokka rule") && found.contains("ZZ-QUOKKA-RULE"), found);
        check(list.contains("- guides") && list.contains("- readymades") && list.contains("by words"), list);
        check(bad.contains("No source nope") && bad.contains("sources_list"), bad);
        // (2026-12-21) pick_best_match: several descriptions of one thing, put together, the one found by both first
        java.util.List<JsonValue> pb = AutopilotChats.ofTool(c, "pick_best_match");
        String best = pb.get(0).str("detail");
        check(best.contains("1. " + rule.str("id") + ": AP quokka rule") && best.contains("found by 2 of 2") && best.contains("Pick one"), best);
        check(pb.get(1).opt("ok").is(false) && pb.get(1).str("detail").contains("Give descriptions"), pb.get(1));
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
        // the writing model asks for a search first, and is given the matches
        AutopilotChats.local(write("quokka"), AutopilotChats.say(JsonValue.obj("need_search", JsonValue.arr(JsonValue.obj("source", "instructions", "q", "quokka"),
                JsonValue.obj("source", "instructions", "for", "the quokka", "qs", JsonValue.arr("quokka", "smiling quokka waves")))).toString()), AutopilotChats.say(doc.toString()), AutopilotChats.say("Drafted."));
        JsonValue c2 = AutopilotChats.chat("Write a quokka short");
        java.util.List<String> g = AutopilotChats.localLog().stream().map(x -> x.get("body").toString()).toList();
        check(g.get(1).contains("need_search") && g.get(1).contains("readymades"), "the writing model is told how to search, and the sources");
        check(g.get(2).contains("ZZ-QUOKKA-RULE") && g.get(2).contains("search instructions: quokka"), "the writing model is given the matches");
        check(g.get(1).contains("\\\"qs\\\"") && g.get(2).contains("best instructions for the quokka") && g.get(2).contains("found by 2 of 2"), "several descriptions of one card, put together");
        check(c2.get("drafts").size() == 1, c2.get("log"));
        Api.delete(AutopilotChats.CHATS + "/" + c2.str("id"));
        Api.delete("/api/instructions/" + rule.str("id"));
    }
}
