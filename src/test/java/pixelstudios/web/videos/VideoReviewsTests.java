package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: video_reviews. */
final class VideoReviewsTests {
    private VideoReviewsTests() {}

    private static J review(String path, Object body) { return ok(path, body).get("review"); }

    private static List<String> ids(String path) { return Api.get(path).get("reviews").strs("id"); }

    /**
     * Reviews (2026-12-09): notes pinned to a time on a video or one scene; the agent picks them (with a note in the thread),
     * the owner resolves them; the owner's new comment opens a thread for the agent again; resolving covers the thread.
     */
    static void videoReviews(Ctx ctx) {
        J r = ok("/api/reels", J.obj("project_id", "cinematic-nature", "title", "TEST reviews", "prompts", J.arr("a hill", "a bird")));
        String rid = r.str("id"), c0 = r.get("clips").get(0).str("id");
        String base = "/api/reels/" + rid + "/reviews";
        for (J bad : List.of(J.obj(), J.obj("text", ""), J.obj("text", "x".repeat(2001)), J.obj("text", "x", "clip", "c-nope"), J.obj("text", "x", "at", -1),
                J.obj("text", "x", "at", "soon"), J.obj("text", "x", "colour", 1))) {
            Http.Res d = Http.call("POST", base, bad);
            eq(d.status(), 400, bad, d);
        }
        eq(Http.call("GET", "/api/reels/r-nope/reviews").status(), 404);
        J a = review(base, J.obj("text", "Hand floats here", "clip", c0, "at", 12));
        J b = review(base, J.obj("text", "Title is too small"));
        check(a.get("status").is("open") && a.get("at").is(12) && a.get("clip").is(c0) && b.get("clip").is("") && b.get("at").isNull()
                && !a.get("picked").truthy() && !a.get("resolved").truthy(), a, b);
        eq(Api.state().get("reels").byId(rid).get("reviews").get(0).get("text"), "Hand floats here");   // the page has them
        // a name (at most 60) and a version (empty = the Final video, else a saved post-production video that exists)
        for (J bad : List.of(J.obj("text", "x", "name", "n".repeat(61)), J.obj("text", "x", "version", "ps-nope"))) {
            Http.Res d = Http.call("POST", base, bad);
            eq(d.status(), 400, bad, d);
        }
        String one = base + "/" + a.str("id");
        J rv = review(one, J.obj("name", "Hand", "version", ""));
        check(rv.get("name").is("Hand") && rv.get("version").is(""), rv);
        eq(Vid.post(one, J.obj("version", "ps-nope")), 400);
        // the agent picks one up: a comment in the thread (its own, already picked), then picked
        rv = review(one + "/comments", J.obj("text", "Moved the hand to the arm."));
        check(comment(rv, 0).get("by").is("agent") && comment(rv, 0).truthy("picked") && rv.get("status").is("open"), rv);
        rv = review(one, J.obj("picked", true));
        check(rv.get("status").is("picked") && rv.truthy("picked") && rv.truthy("picked_at"), rv);
        eq(ids(base + "?open=1"), List.of(b.str("id")), "only the open one is for the agent");
        // the owner's follow-up in the same thread opens it again (an owner's comment waits for the agent)
        rv = review(one + "/comments", J.obj("text", "Still floating at 0:12", "by", "owner"));
        check(rv.get("status").is("open") && comment(rv, 1).get("by").is("owner") && !comment(rv, 1).get("picked").truthy(), rv);
        rv = review(one, J.obj("picked", true));   // picking takes up the whole thread
        check(rv.get("status").is("picked") && rv.get("comments").all(c -> c.get("picked").truthy()), rv);
        // the owner resolves: the thread's comments too; the agent never sees it again; reopening sends it back
        rv = review(one, J.obj("resolved", true));
        check(rv.get("status").is("resolved") && rv.get("comments").all(c -> c.get("resolved").truthy()), rv);
        eq(ids(base + "?open=1"), List.of(b.str("id")));
        rv = review(one, J.obj("resolved", false));
        check(rv.get("status").is("open") && !rv.get("picked").truthy(), rv);
        // a comment can be picked and resolved by itself; a time and text can change; no time = null
        String cid = comment(rv, 1).str("id");
        rv = review(one + "/comments/" + cid, J.obj("picked", true, "resolved", true));
        check(comment(rv, 1).get("picked").truthy() && comment(rv, 1).get("resolved").truthy(), rv);
        rv = review(one, J.obj("text", "Hand floats here (right hand)", "at", 3.5));
        check(rv.get("at").is(3.5) && rv.str("text").contains("right hand"), rv);
        rv = review(one, J.obj("at", null));
        check(rv.get("at").isNull(), rv);
        rv = Api.delete(one + "/comments/" + cid).get("review");
        eq(rv.get("comments").size(), 1, rv);
        Api.delete(base + "/" + b.str("id"));
        eq(ids(base), List.of(a.str("id")));
        // a scene that goes away can't be pinned to any more
        eq(Vid.post(base, J.obj("text", "x", "clip", "c-gone")), 400);
        Api.delete("/api/reels/" + rid);
    }

    private static J comment(J review, int i) { return review.get("comments").get(i); }
}
