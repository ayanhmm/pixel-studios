package addontests.autopilot;

import testsupport.helpers.Api;
import testsupport.helpers.J;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Part of the autopilot group: writing a video (the route tools are in AutopilotRouteTools, building in AutopilotBuild). */
final class AutopilotMaking {
    private AutopilotMaking() {}

    static J write(String brief) { return Ap.use("write_video_document", J.obj("project_id", "cinematic-nature", "brief", brief)); }

    static void makingAVideo() {
        // 4. write → create → build (Ask me → a page job, claimed once) → delete denied → revert
        J cv = J.obj("way", "layout", "size", J.obj("w", 1080, "h", 1920, "preset", "yt-shorts"), "title", "Sunrise", "layout", J.obj("bg", "frame", "dim", 30,
                "title", J.obj("x", 50, "y", 20, "w", 80, "size", 10, "color", "#ffffff", "outline", "#000000", "caps", true), "chars", J.arr()));
        J doc = J.obj("title", "Autopilot sunrise", "cover", cv, "covers", J.arr(cv.with("name", "Instagram post", "size", J.obj("w", 1080, "h", 1080, "preset", "ig-post"))),
                "scenes", J.arr(J.obj("prompt", "a sunrise over hills"), J.obj("prompt", "birds fly")));
        Ap.local(write("sunrise"), Ap.say("```json\n" + doc + "\n```"), Ap.say("Drafted."));
        J c = Ap.chat("Make a sunrise video");
        String cid = c.str("id");
        check(c.get("drafts").size() == 1 && c.get("log").find(x -> x.opt("tool").is("write_video_document")).str("detail").contains("2 scenes"), c.get("log"));
        projectInstructions(doc);
        studioSearch(doc);
        AutopilotRouteTools.routeTools();
        AutopilotBuild.createAndBuild(c, cid);
    }

    /**
     * 4a (2026-12-09, owner) the project's own instructions reach the writing model and open_project; the owner's guides go
     * as an index only, and the writing model gets a guide's text when it asks for it (need_guides).
     */
    private static void projectInstructions(J doc) {
        J gd = ok("/api/guides", J.obj("title", "AP story beats", "group", "Story writing", "when", "writing a short story video", "text", "ZZ-GUIDE-BODY: hook, turn, payoff."));
        J pin = ok("/api/instructions", J.obj("title", "AP nature rule", "text", "ZZ-PROJECT-RULE: always end on a sunset.", "project", "cinematic-nature"));
        String id = gd.str("id");
        Ap.local(Ap.use("open_project", J.obj("project_id", "cinematic-nature")), write("dusk"),
                Ap.say(J.obj("need_guides", J.arr(id, "gd-nope00")).toString()), Ap.say(doc.toString()), Ap.say("Drafted again."));
        J c2 = Ap.chat("Write a dusk short");
        java.util.List<String> g = Ap.localLog().stream().map(x -> x.get("body").toString()).toList();
        check(g.get(0).contains(id) && !g.get(0).contains("ZZ-GUIDE-BODY"), "the chat model gets the guides' index, not their text");
        check(g.get(1).contains("ZZ-PROJECT-RULE"), "open_project carries the project's own instructions");
        check(g.get(2).contains("ZZ-PROJECT-RULE") && g.get(2).contains(id) && !g.get(2).contains("ZZ-GUIDE-BODY"), "the writing model: the project's rules and the index");
        check(g.get(2).contains("Use the whole studio") && g.get(2).contains("story-card") && g.get(2).contains("templates.md"), "the writing model: the studio's resources and the format guides it may ask for");
        check(g.get(3).contains("ZZ-GUIDE-BODY"), "the writing model is given the guide it asked for");
        String w = c2.get("log").find(x -> x.opt("tool").is("write_video_document")).str("detail");
        check(w.contains(id) && w.contains("project's own instructions") && !w.contains("gd-nope00") && c2.get("drafts").size() == 1, w);
        Api.delete(Ap.CHATS + "/" + c2.str("id"));
        Api.delete("/api/guides/" + id);
        Api.delete("/api/instructions/" + pin.str("id"));
    }

    /**
     * (2026-12-16, owner: "ask him to search the index rather than sending the entire index in the prompts") search_studio
     * finds anything in the studio by source, lists the sources and refuses one that isn't there; the writing model's
     * need_search gets the matches before it writes.
     */
    private static void studioSearch(J doc) {
        J rule = ok("/api/instructions", J.obj("title", "AP quokka rule", "text", "ZZ-QUOKKA-RULE: a smiling quokka waves in the last scene."));
        Ap.local(Ap.use("search_studio", J.obj("query", "quokka", "sources", J.arr("instructions"))), Ap.use("search_studio", J.obj("sources_list", true)),
                Ap.use("search_studio", J.obj("query", "x", "sources", J.arr("nope"))), Ap.say("Found."));
        J c = Ap.chat("Is there a rule about quokkas?");
        java.util.List<J> s = Ap.ofTool(c, "search_studio");
        String found = s.get(0).str("detail"), list = s.get(1).str("detail"), bad = s.get(2).str("detail");
        check(found.contains("[instructions] " + rule.str("id") + ": AP quokka rule") && found.contains("ZZ-QUOKKA-RULE"), found);
        check(list.contains("- guides") && list.contains("- readymades") && list.contains("by words"), list);
        check(bad.contains("No source nope") && bad.contains("sources_list"), bad);
        Api.delete(Ap.CHATS + "/" + c.str("id"));
        // the writing model asks for a search first, and is given the matches
        Ap.local(write("quokka"), Ap.say(J.obj("need_search", J.arr(J.obj("source", "instructions", "q", "quokka"))).toString()), Ap.say(doc.toString()), Ap.say("Drafted."));
        J c2 = Ap.chat("Write a quokka short");
        java.util.List<String> g = Ap.localLog().stream().map(x -> x.get("body").toString()).toList();
        check(g.get(1).contains("need_search") && g.get(1).contains("readymades"), "the writing model is told how to search, and the sources");
        check(g.get(2).contains("ZZ-QUOKKA-RULE") && g.get(2).contains("search instructions: quokka"), "the writing model is given the matches");
        check(c2.get("drafts").size() == 1, c2.get("log"));
        Api.delete(Ap.CHATS + "/" + c2.str("id"));
        Api.delete("/api/instructions/" + rule.str("id"));
    }
}
