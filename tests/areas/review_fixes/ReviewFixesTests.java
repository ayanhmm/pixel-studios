package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Env;
import helpers.Http;
import helpers.J;
import helpers.Media;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Api.state;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: review_fixes, review_fixes_2. */
final class ReviewFixesTests {
    private ReviewFixesTests() {}

    private static J oneThing(J settings) { return J.obj("count", 1, "items", J.arr(J.obj("settings", settings))); }

    /** The entry in Recently deleted of this kind and name, or NULL. */
    private static J binOf(String kind, String name) { return Shared.binItem(x -> x.str("kind").equals(kind) && x.str("name").equals(name)); }

    private static J clipOf(String rid, String cid) { return reel(rid).get("clips").byId(cid); }

    /**
     * Code review 2026-12-02, fixes 2, 4 and 8: a cast member's own settings are checked (a colour is #rrggbb); a
     * refused template save changes nothing; caption cards, video cards, local model entries and a clip's replaced video
     * go to Recently deleted (and come back).
     */
    static void reviewFixes(Ctx ctx) {
        J t = ok("/api/templates", J.obj("name", "TEST rv tpl", "from", "story-card"));
        String tid = t.str("id");
        // 2: a thing's backing colour with markup, a character's setting out of range: refused
        Http.Res d = Http.call("POST", "/api/templates", J.obj("id", tid, "cast",
                J.obj("things", oneThing(J.obj("backing", "card", "backing_colour", "red\"><img src=x onerror=alert(1)>")))));
        check(d.status() == 400 && d.error().contains("colour"), d);
        d = Http.call("POST", "/api/templates", J.obj("id", tid, "cast", J.obj("things", oneThing(J.obj("amount", -5)))));
        check(d.status() == 400 && d.error().contains("number"), d);
        d = Http.call("POST", "/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("settings", J.obj("bob", 999))))));
        check(d.status() == 400 && d.error().contains("number"), d);
        d = Http.call("POST", "/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("settings", J.obj("nonsense", 1))))));
        eq(d.status(), 400, d);
        J good = ok("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("settings", J.obj("bob", 3))),
                "things", oneThing(J.obj("backing", "card", "backing_colour", "#ffcc00", "amount", 5)))));
        eq(good.get("cast").get("things").get("items").get(0).get("settings").str("backing_colour"), "#ffcc00", good.get("cast"));
        // 4: a refused save leaves the template as it was (it used to be renamed anyway)
        d = Http.call("POST", "/api/templates", J.obj("id", tid, "name", "TEST rv renamed", "cast", J.obj("characters", J.arr(J.obj("x", 999)))));
        eq(d.status(), 400, d);
        J now = state().get("templates").get("templates").byId(tid);
        check(now.str("name").equals("TEST rv tpl") && now.get("cast").is(good.get("cast")), now);
        Api.delete("/api/templates/" + tid);
        // 8: a caption card goes to Recently deleted and comes back
        J cap = ok("/api/library", J.obj("kind", "caption", "name", "TEST rv caption", "text", "Follow for more"));
        String capId = cap.str("id");
        Api.delete("/api/library/" + capId);
        J it = binOf("library", "TEST rv caption");
        check(it.truthy() && !state().get("library").any(x -> x.str("id").equals(capId)), it);
        Shared.restore(it.str("id"));
        check(state().get("library").any(x -> x.str("id").equals(capId)));
        Api.delete("/api/library/" + capId);
        // 8: a local model entry
        Shared.mkdirs(ctx.data.resolve("models").resolve("rv-model"));
        J lm = ok("/api/local-models", J.obj("folder", "rv-model", "name", "TEST rv model", "role", "voice", "type", "service", "start", "true", "port", 8461,
                "health", "/health", "idle_minutes", 10, "start_timeout", 30, "languages", J.arr("en"), "voices", J.arr()));
        String lmId = lm.str("id");
        Api.delete("/api/local-models/" + lmId);
        it = binOf("local-model", "TEST rv model");
        check(it.truthy(), "local model entry not in Recently deleted");
        Shared.restore(it.str("id"));
        check(state().get("local_models").any(x -> x.str("id").equals(lmId)));
        Api.delete("/api/local-models/" + lmId);
        // 8: a video card: kept, and the scene showing it as its background stops naming it
        J pr = Shared.project("TEST rv p", "template", "story-card");
        J r = Api.newReel(pr.str("id"), "TEST rv v", List.of("a"));
        String rid = r.str("id"), cid = r.get("clips").get(0).str("id");
        J cat = state().get("videos").truthy() ? state().get("videos").get(0) : null;
        J card = J.obj("name", "TEST rv card");
        if (cat != null) card.put("video", cat.str("id"));
        J vc = ok("/api/reels/" + rid + "/videos", card);
        String vcId = vc.str("id");
        if (cat != null) ok("/api/reels/" + rid + "/clips/" + cid, J.obj("bg", J.obj("video", vcId, "start", 0.5)));
        Api.delete("/api/reels/" + rid + "/videos/" + vcId);
        it = binOf("video-card", "TEST rv card");
        check(it.truthy(), "video card not in Recently deleted");
        J c = clipOf(rid, cid);
        check(!c.opt("bg").opt("video").is(vcId), c.opt("bg"));
        if (cat != null) {
            eq(c.get("bg"), J.obj("start", 0.5), c.get("bg"));
            ok("/api/reels/" + rid + "/clips/" + cid, J.obj("bg", J.obj("start", 0.25)));   // its next BG save works (it used to be refused)
        }
        Shared.restore(it.str("id"));
        check(reel(rid).get("videos").any(x -> x.str("id").equals(vcId)));
        // 8: a clip's video replaced: the old one goes to Recently deleted, after the new one is in
        Path first = Media.makeVideo(ctx.tmp().resolve("rv-a.mp4"), 360, 640, 1, true, 30);
        Path second = Media.makeVideo(ctx.tmp().resolve("rv-b.mp4"), 360, 640, 2, true, 30);
        Api.importAndWait(r, 0, first);
        String old = clipOf(rid, cid).str("original");
        Api.importAndWait(r, 0, second);
        String fresh = clipOf(rid, cid).str("original");
        check(Files.exists(ctx.data.resolve(fresh)) && !Files.exists(ctx.data.resolve(old)) || old.equals(fresh), old, fresh);
        it = Shared.binItem(x -> x.str("kind").equals("file") && x.get("files").contains(old));
        check(it.truthy(), "the replaced video isn't in Recently deleted");
        Shared.drop(r, pr);
    }

    private static J caption(String name) { return J.obj("kind", "caption", "name", name, "text", "x"); }

    private static Http.Res from(String origin, String name) {
        return Http.call("POST", "/api/library", caption(name), Map.of("Origin", origin));
    }

    /**
     * Code review 2026-12-02, fixes 9, 10, 12 and 16: only web links from Openverse; only the studio's own page (its
     * port too) and JSON sent as JSON; ids that name files are plain; a title cut at an emoji still makes files.
     */
    static void reviewFixes2(Ctx ctx) {
        // 9: links that aren't web addresses are dropped
        J res = Api.get("/api/openverse/images/search?q=jslink").get("results").get(0);
        check(res.str("landing").isEmpty() && res.str("license_url").isEmpty() && res.str("creator_url").isEmpty(), res);
        // 10: a page from another port on this Mac is not the studio; a body that isn't sent as JSON is refused
        eq(from("http://localhost:9999", "TEST rv2 a").status(), 403);
        eq(from("http://evil.example", "TEST rv2 b").status(), 403);
        Http.Res own = from("http://127.0.0.1:" + Env.PORT, "TEST rv2 c");
        eq(own.status(), 200, own);
        Api.delete("/api/library/" + own.json().str("id"));
        int st = Http.raw("POST", "/api/library", caption("TEST rv2 d").toString().getBytes(StandardCharsets.UTF_8),
                Map.of("Content-Type", "text/plain; x=json")).status();
        eq(st, 415, st);
        check(!state().get("library").any(x -> x.str("name").equals("TEST rv2 d")));
        // 12: ids that name files: letters, digits, - and _ only
        Http.Res d = Http.call("POST", "/api/sites", J.obj("id", "../../rv2-site", "name", "RV2", "url", "https://example.org/x"));
        eq(d.status(), 400, d);
        d = Http.call("POST", "/api/projects", J.obj("id", "../rv2", "name", "RV2", "topic", "t", "site", "kling", "format", "vertical"));
        eq(d.status(), 400, d);
        check(!Files.exists(ctx.data.resolve("rv2-site.json")) && Shared.rglob(ctx.data, "rv2.json").isEmpty());
        // 16: a title whose 60th character is half of an emoji: its clip's file is still made
        J pr = Shared.project("TEST rv2 p");
        String title = "a".repeat(59) + "🐆 part 2";
        J r = Api.newReel(pr.str("id"), title, List.of("a"));
        J c = Api.importAndWait(r, 0, ctx.tall);
        check(Files.exists(ctx.data.resolve(c.str("original"))), c.str("original"));
        Shared.drop(r, pr);
    }
}
