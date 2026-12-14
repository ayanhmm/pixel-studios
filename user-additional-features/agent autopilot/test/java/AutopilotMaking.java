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
}
