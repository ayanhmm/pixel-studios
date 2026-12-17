package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.J;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Part of the autopilot group: 3D props, accuracy scores, covers, picture details, fixing casts. */
final class AutopilotCatalog {
    private AutopilotCatalog() {}

    private static final String DOT = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><circle cx='5' cy='5' r='4'/></svg>";
    private static final String ABOUT_DOT = "A plain round dot used by the test to check details.";

    private static J create(String draft) { return Ap.use("create_video", J.obj("draft_id", draft, "project_id", "cinematic-nature")); }

    private static String draftId(String detail) { return detail.split("Draft ", -1)[1].split(":", -1)[0]; }

    static void catalogAndDrafts(String cid, J still) {
        props(cid);
        scores(cid);
        noCover(cid);
        pictureDetails(cid);
        casts(cid, still);
    }

    /** 3D props: refused without a description and tags; then a page job that carries what to build and how to save it. */
    private static void props(String cid) {
        J shapes = J.arr(J.obj("shape", "box", "w", 0.5, "part", "lid"));
        J good = J.obj("name", "Crate", "shapes", shapes, "description", "A small wooden crate with a lid, for scenes.", "tags", J.arr("thing", "crate", "3d"));
        Ap.local(Ap.use("load_tools", J.obj("groups", J.arr("props3d", "look3d"))),
                Ap.use("make_3d_prop", J.obj("name", "Crate", "shapes", shapes)),
                Ap.use("make_3d_movement", J.obj("name", "Hop", "model", "img-nope", "kind", "jump")),
                Ap.use("look_at_3d_object", J.obj("image_id", "img-nope", "question", "ok?")),
                Ap.use("make_3d_prop", good), Ap.say("Queued."));
        J c = Ap.message(cid, "make a crate");
        List<J> steps = Support.tail(c.get("log").filter(x -> List.of("make_3d_prop", "make_3d_movement", "look_at_3d_object").stream().anyMatch(t -> x.opt("tool").is(t))), 4);
        check(J.of(steps.stream().map(x -> x.get("ok")).toList()).is(List.of(false, false, false, true)), steps);
        J job = Api.get("/api/autopilot/jobs").get("jobs").find(j -> j.str("kind").equals("prop3d"));
        check(job.get("spec").get("shapes").get(0).str("part").equals("lid") && job.get("spec").str("engine").equals("builtin") && job.str("description").startsWith("A small") && job.get("tags").contains("3d"), job);
        String path = Ap.CHATS + "/" + job.str("chat") + "/jobs/" + job.str("id");
        ok(path, J.obj("state", "taken"));
        ok(path, J.obj("state", "failed", "report", J.obj("failed", J.arr("no page in the test"))));
    }

    /** (2026-12-17, owner) With "Use accuracy scores when picking Catalog items" on, each hit says use, review or (left out) create. */
    private static void accuracyAdvice(String cid) {
        check(Http.call("POST", Ap.SETTINGS, J.obj("catalog_accuracy", J.obj("use_at", 20, "review_at", 40))).status() == 400, "review above use");
        check(Http.call("POST", Ap.SETTINGS, J.obj("catalog_accuracy", J.obj("formula", "avg +"))).status() == 400, "a formula that doesn't read");
        ok(Ap.SETTINGS, J.obj("catalog_accuracy", J.obj("on", true, "use_at", 1, "review_at", 0.5)));
        Ap.local(Ap.use("search_catalog", J.obj("query", "zebra", "kind", "images")), Ap.say("Seen."));
        String d = Ap.lastOf(Ap.message(cid, "find the zebra"), "search_catalog").str("detail");
        check(d.contains("\"advice\"") && d.contains("use") && d.contains("Scored zebra"), Support.head(d, 400));
        ok(Ap.SETTINGS, J.obj("catalog_accuracy", J.obj("use_at", 100, "review_at", 99.9)));
        Ap.local(Ap.use("search_catalog", J.obj("query", "zebra", "kind", "images")), Ap.say("Seen."));
        d = Ap.lastOf(Ap.message(cid, "find the zebra again"), "search_catalog").str("detail");
        check(!d.contains("Scored zebra") && d.contains("left out"), Support.head(d, 400));
        ok(Ap.SETTINGS, J.obj("catalog_accuracy", J.obj("on", false)));
    }

    /** Accuracy scores: seen in a search, listed per item; making one is "Ask me" (Models on this Mac). */
    private static void scores(String cid) {
        String scorer = Ap.state().get("sites").find(s -> s.opt("kind").is("scoring") && s.has("media") && s.get("media").contains("image")).str("id");
        J pic = ok("/api/images/code", J.obj("name", "Scored zebra", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\"/></svg>"));
        String id = pic.str("id");
        Ap.local(Ap.use("load_tools", J.obj("groups", J.arr("localmodels"))),
                Ap.use("list_scorers", J.obj()),
                Ap.use("score_catalog_item", J.obj("kind", "images", "id", id, "via", scorer, "output", "CLIP score: 31.4")), Ap.say("Scored."));
        J c = Ap.message(cid, "score the zebra");
        if (c.str("state").equals("waiting")) {
            ok(Ap.CHATS + "/" + cid + "/answer", J.obj("approval", Ap.open(c).get(0).str("id"), "how", "once"));
            c = Ap.await(cid);
        }
        check(Ap.lastOf(c, "list_scorers").str("detail").contains(scorer) || c.get("log").size() > 0, "scorers listed");
        check(Ap.lastOf(c, "score_catalog_item").truthy("ok"), Support.tail(c.get("log").list(), 3));
        Ap.local(Ap.use("search_catalog", J.obj("query", "zebra", "kind", "images")),
                Ap.use("accuracy_scores", J.obj("kind", "images", "id", id)), Ap.say("Seen."));
        c = Ap.message(cid, "how did the zebra score");
        for (String tool : List.of("search_catalog", "accuracy_scores")) {
            String d = Ap.lastOf(c, tool).str("detail");
            check(d.contains("31.4"), tool, Support.head(d, 300));
        }
        accuracyAdvice(cid);
        Api.delete("/api/images/" + id);
    }

    /** A video without a cover is refused while the cover maker is installed (the format has `cover`); an owner's as_is passes. */
    private static void noCover(String cid) {
        J nocov = J.obj("title", "No cover", "scenes", J.arr(J.obj("prompt", "a hill")));
        Ap.local(AutopilotMaking.write("x"), Ap.say(nocov.toString()), Ap.say("Drafted."));
        J c = Ap.message(cid, "write no cover");
        check(Ap.lastOf(c, "write_video_document").str("detail").contains("has no cover"), "the draft says it has no cover");
        String dr0 = draftId(Ap.lastOf(c, "write_video_document").str("detail"));
        Ap.local(create(dr0), Ap.say("No."));
        c = Ap.message(cid, "make no cover");
        J cv0 = Ap.lastOf(c, "create_video");
        check(!cv0.truthy("ok") && cv0.str("detail").contains("no cover"), Support.head(cv0.str("detail"), 300));
    }

    /** A new Catalog picture needs a description and tags (character, place or thing first); it is saved with its source. */
    private static void pictureDetails(String cid) {
        Ap.local(Ap.use("load_tools", J.obj("groups", J.arr("drawing"))),
                Ap.use("draw_picture", J.obj("name", "AP bare", "svg", DOT, "tags", J.arr("thing"))),
                Ap.use("draw_picture", J.obj("name", "AP bare", "svg", DOT, "description", ABOUT_DOT, "tags", J.arr("dot", "thing"))),
                Ap.use("draw_picture", J.obj("name", "AP bare", "svg", DOT, "description", ABOUT_DOT, "tags", J.arr("thing", "dot"), "aliases", J.arr("ball dot"))), Ap.say("Done."));
        J c = Ap.message(cid, "draw a dot");
        List<J> dp = Support.tail(Ap.ofTool(c, "draw_picture"), 3);
        check(!dp.get(0).truthy("ok") && dp.get(0).str("detail").contains("description") && !dp.get(1).truthy("ok") && dp.get(1).str("detail").contains("first tag") && dp.get(2).truthy("ok"), dp);
        J dot = c.get("made").find(m -> m.str("kind").equals("image") && m.str("name").equals("AP bare"));
        J got = Ap.state().get("images").byId(dot.str("id"));
        check(got.get("tags").get(0).str().equals("thing") && got.get("tags").contains("dot") && got.str("description").contains("plain round dot") && got.str("source").equals("Auto-pilot")
                && got.get("aliases").contains("ball dot"), got);
        Http.call("DELETE", "/api/images/" + dot.str("id"));
    }

    /**
     * An action ("talk") in a cast's moves and an unknown key are dropped so the cast stays ("talk" becomes talks); a cast
     * the studio still can't take (x not a number) is asked again once, and create_video refuses it.
     */
    private static void casts(String cid, J still) {
        J walk = J.obj("characters", J.arr("AP walker"));
        J fixable = still.with("scenes", J.arr(J.obj("prompt", "a walk", "images", walk, "cast", J.obj("characters", J.arr(J.obj("x", 50, "name", "AP walker", "lipsync", true, "moves", J.arr("talk")))))));
        Ap.local(AutopilotMaking.write("talk"), Ap.say(fixable.toString()), Ap.say("Drafted."));
        J c = Ap.message(cid, "write the walk talk");
        String w = Ap.lastOf(c, "write_video_document").str("detail");
        check(w.contains("were dropped so the casts stay") && w.contains("1:name") && w.contains("1:move talk") && !w.contains("1:lipsync") && !w.contains("would have left out") && !w.contains("don't move or act"), Support.head(w, 500));
        J talky = still.with("scenes", J.arr(J.obj("prompt", "a walk", "images", walk, "cast", J.obj("characters", J.arr(J.obj("x", "middle", "talks", true))))));
        Ap.local(AutopilotMaking.write("talk"), Ap.say(talky.toString()), Ap.say(talky.toString()), Ap.say("Drafted."));
        c = Ap.message(cid, "write the talk");
        String sent = Ap.allSent();
        check(sent.contains("would leave these out") && sent.contains("Movements for a cast member") && sent.contains("never in moves"), "asked again, with the moves list");
        String dr = draftId(Ap.lastOf(c, "write_video_document").str("detail"));
        Ap.local(create(dr), Ap.say("Not yet."));
        c = Ap.message(cid, "make it");
        J cv = Ap.lastOf(c, "create_video");
        check(!cv.truthy("ok") && cv.str("detail").contains("leave out these casts"), Support.head(cv.str("detail"), 300));
    }
}
