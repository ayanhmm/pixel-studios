package pixelstudios.web.catalog;

import static testsupport.helpers.Steps.refused;
import static testsupport.helpers.Steps.projectNow;
import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Steps.ids;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.ok;
import java.util.Set;
import java.util.List;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.J;
import testsupport.helpers.Http;
import testsupport.helpers.Ctx;
import testsupport.helpers.Api;

/** Rigged drawings and the movements catalog. Test groups: rigged_pictures, movements_catalog. */
final class RiggedPicturesTests {
    private RiggedPicturesTests() {}

    /**
     * 2026-11-30: rigged drawings tagged "rigged" by themselves; a rigged picture's Movements; Catalog → Images tabs;
     * a template's What it needs set by the owner; a project's own user instructions (its own file); posted by hand.
     */
    static void riggedPictures(Ctx ctx) {
        String rig = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><g id=\"ps-head\"><circle cx=\"5\" cy=\"3\" r=\"2\"/></g><g id=\"ps-tail\"><rect width=\"1\" height=\"3\"/></g></svg>";
        J im = ok("/api/images/code", J.obj("name", "TEST rigged fox", "svg", rig, "tags", "fox"));
        check(im.get("rig").is(List.of("head", "tail")) && im.get("tags").is(List.of("fox", "rigged")), im);
        String iid = im.str("id");
        im = ok("/api/images/" + iid, J.obj("tags", "fox, animal"));   // the tag is given when it's added; taking it off is the owner's choice
        eq(im.get("tags"), List.of("fox", "animal"), im);
        J plain = ok("/api/images/code", J.obj("name", "TEST plain", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 2 2\"><rect width=\"2\" height=\"2\"/></svg>"));
        check(!plain.get("tags").contains("rigged") && !plain.has("rig"));
        Http.Res d = Http.call("POST", "/api/images/" + plain.str("id"), J.obj("tags", "rigged"));   // marked rigged by hand: its drawing is checked
        check(d.status() == 400 && d.error().contains("no named parts"), d);
        check(ok("/api/images/" + iid, J.obj("tags", "fox, rigged")).get("tags").contains("rigged"));   // one with parts can have it back
        // Movements
        J mv = J.obj("moves", J.obj("wave", J.obj("speed", 2, "note", "big wave"), "blink", J.obj("on", false)),
                "custom", J.arr(J.obj("name", "Tail wag", "part", "tail", "kind", "swing", "when", "always", "amount", 1.5)));
        for (J bad : List.of(J.obj("moves", J.obj("dance", J.obj())), J.obj("moves", J.obj("wave", J.obj("speed", 9))),
                J.obj("custom", J.arr(J.obj("name", "x", "part", "tail", "kind", "fly"))), J.obj("custom", J.arr(J.obj("name", "", "part", "tail", "kind", "swing"))),
                J.obj("other", 1)))
            eq(post("/api/images/" + iid, J.obj("moves", bad)), 400, bad);
        im = ok("/api/images/" + iid, J.obj("moves", mv));
        check(im.get("moves").get("custom").get(0).str("kind").equals("swing") && im.get("moves").get("moves").get("blink").get("on").isFalse(), im);
        J idx = Text.json(ctx.data.resolve("media").resolve("image-index.json"));
        eq(idx.get("images").byId(iid).get("moves").get("moves").get("wave").get("speed"), 2);   // agents read it there
        check(!ok("/api/images/" + iid, J.obj("moves", null)).has("moves"));
        // Catalog → Images tabs
        eq(post("/api/images/tabs", J.obj("tabs", J.arr(J.obj("name", "")))), 400);
        eq(post("/api/images/tabs", J.obj("tabs", J.arr(J.obj("name", "x", "kind", "gif")))), 400);
        J tabs = ok("/api/images/tabs", J.obj("tabs", J.arr(J.obj("name", "Rigged", "tags", J.arr("Rigged")),
                J.obj("name", "Space", "tags", J.arr("space", "planet"), "any", true, "q", "moon", "kind", "svg")))).get("tabs");
        check(tabs.get(0).str("id").startsWith("it-") && tabs.get(0).get("tags").is(List.of("rigged")) && tabs.get(1).get("any").isTrue()
                && state().get("image_tabs").is(tabs), tabs);
        ok("/api/images/tabs", J.obj("tabs", J.arr()));
        // a template's What it needs
        J t = ok("/api/templates", J.obj("name", "TEST needs", "from", "story-card"));
        String tid = t.str("id");
        eq(post("/api/templates", J.obj("id", tid, "needs_own", J.obj("characters", 21))), 400);
        eq(post("/api/templates", J.obj("id", tid, "needs_own", J.obj("place", "maybe"))), 400);
        J t2 = ok("/api/templates", J.obj("id", tid, "needs_own", J.obj("characters", 2, "text", "required")));
        check(t2.get("needs").num("characters") == 2 && t2.get("needs").str("text").equals("required")
                && t2.get("needs_own").is(J.obj("characters", 2, "text", "required")), t2);
        check(!ok("/api/templates", J.obj("id", tid, "needs_own", J.obj())).has("needs_own")
                && ok("/api/templates", J.obj("id", tid)).get("needs").is(t.get("needs")));
        Api.delete("/api/templates/" + tid);
        // a project's own user instructions
        J p = Steps.project("TEST instr project");
        String pid = p.str("id");
        eq(post("/api/instructions", J.obj("title", "x", "text", "y", "project", "nope")), 400);
        J u = ok("/api/instructions", J.obj("title", "English here", "text", "Narration in English only.", "project", pid));
        J g = Api.get("/api/instructions?project=" + pid);
        check(g.str("file").equals("work/project-instructions/" + pid + ".md") && ids(g.get("instructions")).equals(List.of(u.str("id")))
                && g.str("enabled_text").contains("English here"), g);
        check(Text.read(ctx.data.resolve(g.str("file"))).contains("English here") && !Api.get("/api/instructions").str("enabled_text").contains("English here"));
        check(Text.read(ctx.data.resolve("work").resolve("user-instructions.md")).contains("project-instructions"));   // the owner's file points agents there
        Api.delete("/api/instructions/" + u.str("id"));
        check(!java.nio.file.Files.exists(ctx.data.resolve(g.str("file"))));   // no cards left: its file goes
        // posted by hand: the video itself, and on one account
        J r = Api.newReel(pid, "TEST posted", List.of("a"));
        String rid = r.str("id");
        eq(post("/api/reels/" + rid, J.obj("posted", J.obj("url", "ftp://x"))), 400);
        J x = ok("/api/reels/" + rid, J.obj("posted", J.obj("where", "TikTok", "url", "https://example.com/v/1")));
        check(x.get("posted").str("where").equals("TikTok") && x.get("posted").truthy("at"), x);
        check(!ok("/api/reels/" + rid, J.obj("posted", null)).has("posted"));
        J acc = Api.igAccount("TEST hand", "555001");
        String aid = acc.str("id");
        ok("/api/projects", J.obj("id", pid, "accounts", J.obj("instagram", J.arr(aid), "youtube", J.arr())));
        String base = "/api/reels/" + rid + "/publish/instagram/" + aid + "/mark";
        eq(post(base, J.obj("posted", "yes")), 400);
        J done = ok(base, J.obj("posted", true, "url", "https://www.instagram.com/reel/X/"));
        J rec = done.get("publish").get("instagram").get(aid);
        check(rec.str("state").equals("posted") && rec.get("manual").isTrue() && rec.str("permalink").endsWith("/X/"), rec);
        done = ok(base, J.obj("posted", false));
        check(!done.get("publish").get("instagram").get(aid).str("state").equals("posted"));
        Api.delete("/api/accounts/instagram/" + aid);
        Steps.deleteReel(r);
        for (J one : List.of(im, plain)) Api.delete("/api/images/" + one.str("id"));
    }
    private static J step(String part, String kind) { return J.obj("part", part, "kind", kind); }
    /**
     * 2026-11-30 (later): the Movements catalog (built-in, yours, complex ones of several steps) and pictures using it;
     * Audios and Videos tabs; a project's audio (Components → Audio); a scene keeping the scene before's background;
     * a block of your own with a movement of its own.
     */
    static void movementsCatalog(Ctx ctx) {
        J st = state();
        List<String> have = ids(st.get("movements"));
        check(have.containsAll(Set.of("talk", "blink", "nod", "wave", "walk", "idle", "m-tail-wag", "m-excited")), have);
        eq(st.get("movements").byId("m-excited").get("steps").size(), 4);
        J head = J.arr(step("head", "bob"));
        refused("/api/movements", List.of(J.obj("name", "", "steps", head), J.obj("name", "X", "steps", J.arr()), J.obj("name", "X", "steps", J.arr(step("Head!", "bob"))),
                J.obj("name", "X", "steps", J.arr(step("head", "fly"))), J.obj("name", "X", "steps", J.arr(step("head", "bob").with("amount", 9))), J.obj("name", "Talk", "steps", head),
                J.obj("name", "X", "steps", head, "when", "sometimes"), J.obj("from", "talk")));
        J m = ok("/api/movements", J.obj("name", "TEST hop", "description", "Head bobs and pulses, arms swing", "tags", "happy, test", "when", "talking",
                "steps", J.arr(step("head", "bob"), step("head", "pulse").with("amount", 0.5), step("arm-l", "swing"), step("arm-r", "swing").with("mirror", true))));
        String mid = m.str("id");
        check(mid.startsWith("mv-") && m.get("steps").size() == 4 && m.get("tags").is(List.of("happy", "test")) && m.get("builtin").isFalse(), m);
        eq(post("/api/movements", J.obj("name", "TEST hop", "steps", head)), 400);   // names are unique
        J cp = ok("/api/movements", J.obj("from", "m-tail-wag"));
        check(cp.str("name").equals("Tail wag (mine)") && cp.get("steps").get(0).str("part").equals("tail"), cp);
        eq(post("/api/movements", J.obj("id", "m-tail-wag", "name", "x")), 400);   // built-in ones don't change
        m = ok("/api/movements", J.obj("id", mid, "description", "changed"));
        check(m.str("description").equals("changed") && m.get("steps").size() == 4);
        // a picture picks movements from the catalog
        String rig = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><g id=\"ps-head\"><circle cx=\"5\" cy=\"3\" r=\"2\"/></g><g id=\"ps-arm-l\"><rect width=\"1\" height=\"3\"/></g></svg>";
        J im = ok("/api/images/code", J.obj("name", "TEST hopper", "svg", rig));
        String iid = im.str("id");
        eq(post("/api/images/" + iid, J.obj("moves", J.obj("custom", J.arr(J.obj("movement", "mv-nope"))))), 400);
        eq(post("/api/images/" + iid, J.obj("moves", J.obj("custom", J.arr(J.obj("movement", "talk"))))), 400);   // built-in actions are set in moves
        im = ok("/api/images/" + iid, J.obj("moves", J.obj("moves", J.obj("talk", J.obj("speed", 1.5)),
                "custom", J.arr(J.obj("movement", m.str("id"), "speed", 2, "when", "always", "note", "big"), J.obj("movement", "m-head-bob", "on", false)))));
        eq(im.get("moves").get("custom").strs("movement"), List.of(m.str("id"), "m-head-bob"), im);
        eq(Http.call("DELETE", "/api/movements/" + m.str("id")).status(), 400);   // in use
        eq(Http.call("DELETE", "/api/movements/talk").status(), 400);
        ok("/api/images/" + iid, J.obj("moves", null));
        Api.delete("/api/movements/" + m.str("id"));
        Api.delete("/api/movements/" + cp.str("id"));
        check(!ids(state().get("movements")).contains(m.str("id")));
        Api.delete("/api/images/" + iid);
        // Audios and Videos tabs
        eq(post("/api/audio/tabs", J.obj("tabs", J.arr(J.obj("name", "x", "kind", "svg")))), 400);
        eq(post("/api/videos/tabs", J.obj("tabs", J.arr(J.obj("name", "x", "kind", "music")))), 400);
        J at = ok("/api/audio/tabs", J.obj("tabs", J.arr(J.obj("name", "Calm", "kind", "music", "tags", J.arr("Calm"))))).get("tabs");
        J vt = ok("/api/videos/tabs", J.obj("tabs", J.arr(J.obj("name", "Sky", "q", "cloud")))).get("tabs");
        check(state().get("audio_tabs").is(at) && state().get("video_tabs").is(vt) && at.get(0).get("tags").is(List.of("calm")), at, vt);
        ok("/api/audio/tabs", J.obj("tabs", J.arr()));
        ok("/api/videos/tabs", J.obj("tabs", J.arr()));
        // a project's audio (Components → Audio)
        J p = Steps.project("TEST comp project");
        String pid = p.str("id");
        eq(post("/api/projects", J.obj("id", pid, "audios", J.arr("aud-nope"))), 400);
        String audio = state().get("audio").truthy() ? state().get("audio").get(0).str("id") : null;
        if (audio != null) {
            J p2 = ok("/api/projects", J.obj("id", pid, "audios", J.arr(audio, audio)));
            eq(projectNow(pid).get("audios"), List.of(audio), p2);
        }
        // a scene keeping the scene before's background
        J r = Api.newReel(pid, "TEST same bg", List.of("a", "b"));
        String clip = "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(1).str("id");
        eq(post(clip, J.obj("bg", J.obj("same", "yes"))), 400);
        J x = ok(clip, J.obj("bg", J.obj("same", true, "motion", J.arr("snow"))));
        eq(x.get("bg"), J.obj("same", true), x);   // only that: the rest comes from the scene before
        J bg = ok(clip, J.obj("bg", J.obj())).opt("bg");
        check(bg.isNull() || bg.is(J.obj()));
        Steps.deleteReel(r);
        // a block of your own with a movement of its own
        J base = state().get("templates").get("blocks").find(b -> b.str("kind").equals("things") && b.truthy("builtin"));
        String frames = "from{opacity:0}to{opacity:1}";
        for (J bad : List.of(J.obj("keyframes", frames), J.obj("keyframes", "from{color:red}", "duration", 1), J.obj("keyframes", "from{opacity:0", "duration", 1),
                J.obj("keyframes", "<script>", "duration", 1), J.obj("keyframes", frames, "duration", 1, "easing", "bouncy")))
            eq(post("/api/templates/blocks", J.obj("from", base.str("id"), "name", "TEST bad", "custom", bad)), 400, bad);
        eq(post("/api/templates/blocks", J.obj("from", state().get("templates").get("blocks").find(b -> b.str("kind").equals("layout")).str("id"),
                "name", "TEST layout", "custom", J.obj("keyframes", frames, "duration", 1))), 400);
        J b = ok("/api/templates/blocks", J.obj("from", base.str("id"), "name", "TEST swing things",
                "custom", J.obj("keyframes", "0%,100%{rotate:-4deg}50%{rotate:4deg}", "duration", 1.2, "loop", true)));
        check(b.get("custom").get("loop").isTrue() && b.str("instruction").contains("its own movement on the things"), b);
        J b2 = ok("/api/templates/blocks", J.obj("from", b.str("id"), "name", "TEST swing copy"));
        eq(b2.get("custom").str("keyframes"), b.get("custom").str("keyframes"));   // a copy keeps it
        check(!ok("/api/templates/blocks", J.obj("id", b2.str("id"), "custom", null)).has("custom"));
        for (J one : List.of(b, b2)) Api.delete("/api/templates/blocks/" + one.str("id"));
    }
}
