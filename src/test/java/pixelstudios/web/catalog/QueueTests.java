package pixelstudios.web.catalog;

import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.TestContext;
import testsupport.helpers.Text;

import java.util.List;

import static testsupport.helpers.Api.delete;
import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.sleep;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group: queues (2026-12-29). A picture card waits in the line of the connection its settings name: a painter on
 * this Mac (a stand-in) or an online library (the stand-in Commons). A line can be paused and resumed; a job moved to
 * the front, skipped, or tried again once it failed; one failure doesn't stop the rest; a card waits once at most; a
 * card deleted, or whose settings changed, while its picture was made gets nothing; what was made waits for an OK
 * ("Use it", "Paint again"); Compile's own /generate still puts the picture on straight away. A restart mid-job puts
 * that job first in its line again (a studio of its own).
 */
final class QueueTests {
    private QueueTests() {}

    static void queues(TestContext ctx) {
        JsonValue painter = ok("/api/local-models", StandInModels.base(ctx, "stand-in-queue").with("name", "Queue painter", "role", "image", "port", Programs.freePort()));
        String via = painter.str("id");
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Queue project", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = newReel(p.str("id"), "Queue video", List.of("a"));
        String rid = r.str("id"), imgs = "/api/reels/" + rid + "/images";
        String a = card(imgs, "Ann", "a fox", via), b = card(imgs, "Bo", "a bear", via);
        // paused first, so the order can be seen
        check(Http.call("POST", "/api/queues/" + via + "/pause").status() == 404);   // no line yet
        JsonValue q = ok(imgs + "/" + a + "/queue");
        check(q.get("already").isFalse() && q.str("state").equals("queued"), q);
        ok("/api/queues/" + via + "/pause");
        ok(imgs + "/" + b + "/queue");
        check(ok(imgs + "/" + a + "/queue").get("already").isTrue());   // the same card waits once
        JsonValue line = lineOf(via);
        check(line.truthy("paused") && line.str("where").equals("mac") && line.str("name").equals("Queue painter"), line);
        sleep(1.5);
        JsonValue jobs = lineOf(via).get("jobs");
        // the first may have started before the pause: it finishes, the second waits
        String bJob = "pic-r-" + rid + "-" + b;
        check(jobs.byId(bJob).str("state").equals("queued") && jobs.byId(bJob).str("link").equals("/" + p.str("id") + "/" + rid), jobs);
        ok("/api/queues/jobs/" + bJob + "/front");
        eq(lineOf(via).get("jobs").strs("id").get(0), bJob);
        ok("/api/queues/" + via + "/resume");
        waitFor(() -> pending(rid, a) && pending(rid, b), "both pictures made");
        JsonValue cardA = reel(rid).get("images").byId(a);
        check(!cardA.truthy("library") && !cardA.truthy("image"), cardA);   // made, not used yet
        waitFor(() -> lineOf(via) == null, "the line empty");
        eq(get("/api/queues").get("failed").size(), 0, get("/api/queues"));
        // Use it: the picture goes on the card as Compile would put it
        JsonValue used = ok(imgs + "/" + a + "/use-picture");
        cardA = reel(rid).get("images").byId(a);
        check(cardA.get("library").is(used.str("id")) && cardA.truthy("image") && !cardA.get("gen").truthy("pending"), cardA);
        eq(reel(rid).get("gen_due").strs("id"), List.of(b));
        check(Http.call("POST", imgs + "/" + a + "/use-picture").status() == 409);   // nothing waits any more
        // Paint again: the waiting one is let go and the card goes back in line
        ok("/api/queues/" + via + "/pause");   // (paused, so the card can be seen back in line before it's painted)
        ok(imgs + "/" + b + "/get-again");
        check(!reel(rid).get("images").byId(b).get("gen").truthy("pending") && "queued".equals(state(via, rid, b)));
        ok("/api/queues/" + via + "/resume");
        waitFor(() -> pending(rid, b), "painted again");
        // other settings: the waiting picture is dropped, and Use it can't put an old one on
        ok(imgs, JsonValue.obj("id", b, "gen", JsonValue.obj("prompt", "a brown bear", "via", via)));
        check(!reel(rid).get("images").byId(b).get("gen").truthy("pending"), reel(rid).get("images").byId(b));
        failuresAndSkips(rid, imgs, via);
        changedMeanwhile(rid, imgs, via);
        online(rid, imgs);
        missing(rid, imgs, via);
        // Compile's own: straight onto the card, as before
        String c = card(imgs, "Cy", "a cat", via);
        JsonValue d = ok(imgs + "/" + c + "/generate");
        check(reel(rid).get("images").byId(c).get("library").is(d.str("id")) && d.truthy("passed"), d);
        restart(ctx);
        StandInModels.stopAndRemove(painter);
    }

    private static String card(String imgs, String name, String prompt, String via) {
        return ok(imgs, JsonValue.obj("kind", "character", "name", name, "gen", JsonValue.obj("prompt", prompt, "via", via))).str("id");
    }

    private static boolean pending(String rid, String card) {
        JsonValue c = one(reel(rid).get("images"), card);
        return c.truthy() && c.opt("gen").truthy("pending");
    }

    private static JsonValue one(JsonValue list, String id) { return list.findOrNull(x -> x.opt("id").is(id)); }

    /** The line, as the Compiling page gets it, or null when nothing waits in it. */
    private static JsonValue lineOf(String id) {
        for (JsonValue l : get("/api/queues").get("queues").list()) if (l.str("id").equals(id)) return l;
        return null;
    }

    /** One that fails is kept with why; the line goes on; Try again puts it back; Skip takes one out. */
    private static void failuresAndSkips(String rid, String imgs, String via) {
        String bad = card(imgs, "Dee", "fail now", via), good = card(imgs, "Eve", "an owl", via);
        ok("/api/queues/" + via + "/pause");
        ok(imgs + "/" + bad + "/queue");
        ok(imgs + "/" + good + "/queue");
        String skip = card(imgs, "Fay", "a frog", via);
        ok(imgs + "/" + skip + "/queue");
        ok("/api/queues/jobs/pic-r-" + rid + "-" + skip + "/skip");
        check(!lineOf(via).get("jobs").strs("id").contains("pic-r-" + rid + "-" + skip));
        check(Http.call("POST", "/api/queues/jobs/pic-r-" + rid + "-" + good + "/retry").status() == 409);   // only a failed one
        ok("/api/queues/" + via + "/resume");
        waitFor(() -> pending(rid, good), "the next one made after a failure");
        waitFor(() -> lineOf(via) == null, "the line empty after a failure");
        JsonValue failed = waitFor(() -> one(get("/api/queues").get("failed"), "pic-r-" + rid + "-" + bad), "the failure kept");
        check(failed.str("reason").contains("ran out of memory") && failed.str("name").equals("Dee"), failed);
        check(!pending(rid, skip), "a skipped card got a picture");
        ok(imgs, JsonValue.obj("id", bad, "gen", JsonValue.obj("prompt", "a deer", "via", via)));
        ok("/api/queues/jobs/pic-r-" + rid + "-" + bad + "/retry");
        // (Try again runs with the card's settings as they are now)
        waitFor(() -> pending(rid, bad), "tried again");
        waitFor(() -> lineOf(via) == null, "the line empty after trying again");
        eq(get("/api/queues").get("failed").size(), 0);
    }

    /** A card deleted, or given other settings, while its picture is being made: nothing is written for it. */
    private static void changedMeanwhile(String rid, String imgs, String via) {
        String gone = card(imgs, "Gus", "slow goose", via), moved = card(imgs, "Hal", "slow hen", via);
        ok(imgs + "/" + gone + "/queue");
        ok(imgs + "/" + moved + "/queue");
        waitFor(() -> "running".equals(state(via, rid, gone)), "the first started");
        delete(imgs + "/" + gone);
        waitFor(() -> "running".equals(state(via, rid, moved)), "the second started");
        ok(imgs, JsonValue.obj("id", moved, "gen", JsonValue.obj("prompt", "slow hen, red", "via", via)));
        waitFor(() -> lineOf(via) == null, "both finished", 60);
        check(!one(reel(rid).get("images"), gone).truthy());
        check(!pending(rid, moved), reel(rid).get("images").byId(moved));
        eq(get("/api/queues").get("failed").size(), 0);
    }

    private static String state(String via, String rid, String card) {
        JsonValue l = lineOf(via);
        JsonValue j = l == null ? JsonValue.NULL : one(l.get("jobs"), "pic-r-" + rid + "-" + card);
        return j.truthy() ? j.str("state") : null;
    }

    /** An online library has a line of its own, working beside this Mac's. */
    private static void online(String rid, String imgs) {
        String c = ok(imgs, JsonValue.obj("kind", "place", "name", "Moon", "gen", JsonValue.obj("prompt", "moon", "via", "wikimedia-commons"))).str("id");
        ok(imgs + "/" + c + "/queue");
        JsonValue l = lineOf("wikimedia-commons");
        check(l == null || l.str("where").equals("online"), l);
        waitFor(() -> pending(rid, c), "found online");
        check(reel(rid).get("images").byId(c).get("gen").get("pending").truthy("file"));
        ok(imgs + "/" + c + "/get-again");   // "Search again"
        waitFor(() -> pending(rid, c), "searched again");
    }

    /** Get missing pictures: each card that's due and has nothing waiting goes in its line. */
    private static void missing(String rid, String imgs, String via) {
        String due = card(imgs, "Ivy", "an ivy leaf", via);
        JsonValue m = ok("/api/reels/" + rid + "/queue-missing");
        check(m.get("queued").strs("id").contains(due) && !m.get("queued").strs("id").contains(reel(rid).get("images").list().get(0).str("id")), m);
        waitFor(() -> pending(rid, due), "a missing one made");
        check(Http.call("POST", "/api/reels/r-nope/queue-missing").status() == 404);
        check(Http.call("POST", imgs + "/s-nope/queue").status() == 404);
    }

    /** A restart while a picture is being made: that job goes first in its line again, and is made. */
    private static void restart(TestContext ctx) {
        SecondStudio s = new SecondStudio(ctx, "queues", "queue studio");
        String[] ids = new String[3];
        s.run(() -> {
            Text.write(s.data.resolve("models").resolve("stand-in-queue").resolve("serve.py"), Fixtures.standInHost());   // the second studio's own models folder
            JsonValue m = s.ok("POST", "/api/local-models", StandInModels.base(ctx, "stand-in-queue").with("name", "Queue painter", "role", "image", "port", Programs.freePort()));
            JsonValue p = s.ok("POST", "/api/projects", JsonValue.obj("name", "Restart project", "topic", "t", "site", "kling", "format", "vertical"));
            JsonValue r = s.ok("POST", "/api/reels", JsonValue.obj("project_id", p.str("id"), "title", "Restart video", "prompts", JsonValue.arr("a")));
            String imgs = "/api/reels/" + r.str("id") + "/images";
            String c = s.ok("POST", imgs, JsonValue.obj("kind", "character", "name", "Jo", "gen", JsonValue.obj("prompt", "slow jay", "via", m.str("id")))).str("id");
            s.ok("POST", imgs + "/" + c + "/queue", null);
            waitFor(() -> s.ok("GET", "/api/queues", null).get("queues").list().stream().anyMatch(l -> l.get("jobs").list().stream().anyMatch(j -> j.str("state").equals("running"))), "running before the stop");
            ids[0] = r.str("id"); ids[1] = c; ids[2] = m.str("id");
        });
        s.run(() -> {
            waitFor(() -> one(s.ok("GET", "/api/state", null).get("reels").byId(ids[0]).get("images"), ids[1]).opt("gen").truthy("pending"), "made after the restart", 60);
            // the picture is saved a moment before its job leaves the line (CardPictures, then the line's worker)
            waitFor(() -> s.ok("GET", "/api/queues", null).get("queues").size() == 0, "the line empty after it was made");
            s.ok("POST", "/api/local-models/" + ids[2] + "/stop", null);
        });
    }
}
