package pixelstudios.web.templates;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.List;
import java.nio.file.Path;
import java.nio.file.Files;
import testsupport.helpers.Steps;
import testsupport.helpers.Media;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** A refused save changes nothing. Test group: refused_saves. */
final class RefusedSaveTests {
    private RefusedSaveTests() {}

    private static JsonValue oneThing(JsonValue settings) { return JsonValue.obj("count", 1, "items", JsonValue.arr(JsonValue.obj("settings", settings))); }
    /** The entry in Recently deleted of this kind and name, or NULL. */
    private static JsonValue binOf(String kind, String name) { return Steps.binItem(x -> x.str("kind").equals(kind) && x.str("name").equals(name)); }
    private static JsonValue clipOf(String rid, String cid) { return reel(rid).get("clips").byId(cid); }
    /**
     * Code review 2026-12-02, fixes 2, 4 and 8: a cast member's own settings are checked (a colour is #rrggbb); a
     * refused template save changes nothing; caption cards, video cards, local model entries and a clip's replaced video
     * go to Recently deleted (and come back).
     */
    static void refusedSaves(TestContext ctx) {
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST rv tpl", "from", "story-card"));
        String tid = t.str("id");
        // 2: a thing's backing colour with markup, a character's setting out of range: refused
        Http.Res d = Http.call("POST", "/api/templates", JsonValue.obj("id", tid, "cast",
                JsonValue.obj("things", oneThing(JsonValue.obj("backing", "card", "backing_colour", "red\"><img src=x onerror=alert(1)>")))));
        check(d.status() == 400 && d.error().contains("colour"), d);
        d = Http.call("POST", "/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("things", oneThing(JsonValue.obj("amount", -5)))));
        check(d.status() == 400 && d.error().contains("number"), d);
        d = Http.call("POST", "/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("settings", JsonValue.obj("bob", 999))))));
        check(d.status() == 400 && d.error().contains("number"), d);
        d = Http.call("POST", "/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("settings", JsonValue.obj("nonsense", 1))))));
        eq(d.status(), 400, d);
        JsonValue good = ok("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("settings", JsonValue.obj("bob", 3))),
                "things", oneThing(JsonValue.obj("backing", "card", "backing_colour", "#ffcc00", "amount", 5)))));
        eq(good.get("cast").get("things").get("items").get(0).get("settings").str("backing_colour"), "#ffcc00", good.get("cast"));
        // 4: a refused save leaves the template as it was (it used to be renamed anyway)
        d = Http.call("POST", "/api/templates", JsonValue.obj("id", tid, "name", "TEST rv renamed", "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", 999)))));
        eq(d.status(), 400, d);
        JsonValue now = state().get("templates").get("templates").byId(tid);
        check(now.str("name").equals("TEST rv tpl") && now.get("cast").is(good.get("cast")), now);
        Api.delete("/api/templates/" + tid);
        // 8: a caption card goes to Recently deleted and comes back
        JsonValue cap = ok("/api/library", JsonValue.obj("kind", "caption", "name", "TEST rv caption", "text", "Follow for more"));
        String capId = cap.str("id");
        Api.delete("/api/library/" + capId);
        JsonValue it = binOf("library", "TEST rv caption");
        check(it.truthy() && !state().get("library").any(x -> x.str("id").equals(capId)), it);
        Steps.restore(it.str("id"));
        check(state().get("library").any(x -> x.str("id").equals(capId)));
        Api.delete("/api/library/" + capId);
        // 8: a local model entry
        Steps.mkdirs(ctx.data.resolve("models").resolve("rv-model"));
        JsonValue lm = ok("/api/local-models", JsonValue.obj("folder", "rv-model", "name", "TEST rv model", "role", "voice", "type", "service", "start", "true", "port", 8461,
                "health", "/health", "idle_minutes", 10, "start_timeout", 30, "languages", JsonValue.arr("en"), "voices", JsonValue.arr()));
        String lmId = lm.str("id");
        Api.delete("/api/local-models/" + lmId);
        it = binOf("local-model", "TEST rv model");
        check(it.truthy(), "local model entry not in Recently deleted");
        Steps.restore(it.str("id"));
        check(state().get("local_models").any(x -> x.str("id").equals(lmId)));
        Api.delete("/api/local-models/" + lmId);
        // 8: a video card: kept, and the scene showing it as its background stops naming it
        JsonValue pr = Steps.project("TEST rv p", "template", "story-card");
        JsonValue r = Api.newReel(pr.str("id"), "TEST rv v", List.of("a"));
        String rid = r.str("id"), cid = r.get("clips").get(0).str("id");
        JsonValue cat = state().get("videos").truthy() ? state().get("videos").get(0) : null;
        JsonValue card = JsonValue.obj("name", "TEST rv card");
        if (cat != null) card.put("video", cat.str("id"));
        JsonValue vc = ok("/api/reels/" + rid + "/videos", card);
        String vcId = vc.str("id");
        if (cat != null) ok("/api/reels/" + rid + "/clips/" + cid, JsonValue.obj("bg", JsonValue.obj("video", vcId, "start", 0.5)));
        Api.delete("/api/reels/" + rid + "/videos/" + vcId);
        it = binOf("video-card", "TEST rv card");
        check(it.truthy(), "video card not in Recently deleted");
        JsonValue c = clipOf(rid, cid);
        check(!c.opt("bg").opt("video").is(vcId), c.opt("bg"));
        if (cat != null) {
            eq(c.get("bg"), JsonValue.obj("start", 0.5), c.get("bg"));
            ok("/api/reels/" + rid + "/clips/" + cid, JsonValue.obj("bg", JsonValue.obj("start", 0.25)));   // its next BG save works (it used to be refused)
        }
        Steps.restore(it.str("id"));
        check(reel(rid).get("videos").any(x -> x.str("id").equals(vcId)));
        // 8: a clip's video replaced: the old one goes to Recently deleted, after the new one is in
        Path first = Media.makeVideo(ctx.tmp().resolve("rv-a.mp4"), 360, 640, 1, true, 30);
        Path second = Media.makeVideo(ctx.tmp().resolve("rv-b.mp4"), 360, 640, 2, true, 30);
        Api.importAndWait(r, 0, first);
        String old = clipOf(rid, cid).str("original");
        Api.importAndWait(r, 0, second);
        String fresh = clipOf(rid, cid).str("original");
        check(Files.exists(ctx.data.resolve(fresh)) && !Files.exists(ctx.data.resolve(old)) || old.equals(fresh), old, fresh);
        it = Steps.binItem(x -> x.str("kind").equals("file") && x.get("files").contains(old));
        check(it.truthy(), "the replaced video isn't in Recently deleted");
        Steps.drop(r, pr);
    }
}
