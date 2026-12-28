package addontests.videostyles;

import pixelstudios.web.addons.SideStudio;
import pixelstudios.web.addons.Support;
import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TempDirs;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test group: video_styles. */
final class VideoStylesTests {
    private VideoStylesTests() {}

    static final List<String> STYLES = List.of("silent-film", "paper-cutout-puppet", "limited-animation", "pixel-art", "minimal-counter-story",
            "stick-figure-story", "sketch-note", "whiteboard-explainer", "colored-shadow-puppetry", "stop-motion-play", "woodcut-print",
            "dark-pixel-grunge",
            "low-poly-neon-3d", "papercraft", "cardboard-diorama", "hd-pixel-sprite-3d", "hand-puppet-theater");   // (2026-12-28: for 3D scenes)

    /**
     * 2026-12-27: the Video styles add-on (user-additional-features/video styles): the add-on and its styles load with
     * their page scripts served and each style's settings and card passed on; a project, a video and a scene keep a
     * style and its settings and refuse wrong ones; a project's new style reaches only new videos; the drawing itself
     * (same output as before when no style is picked, movement in steps, captions smooth, the same picture every time)
     * runs for real in node; and a studio with only one style, or without the add-on, keeps the saved style.
     */
    static void videoStyles(TestContext ctx) {
        JsonValue st = state();
        Map<String, JsonValue> by = Support.by(st.get("addons"), "id");
        check(by.containsKey("video-styles") && !by.get("video-styles").truthy("problem"), by.keySet());
        for (String id : STYLES) check(by.containsKey(id) && !by.get(id).truthy("problem"), id);
        JsonValue scripts = by.get("video-styles").get("scripts");
        check(scripts.strs().size() == 6 && scripts.strs().stream().allMatch(u -> u.startsWith("/addons/video-styles/")), scripts);
        for (String u : scripts.strs()) check(Support.status(u) == 200, u);
        for (String u : by.get("video-styles").get("styles").strs()) check(Support.status(u) == 200, u);
        for (String id : STYLES) {
            for (String u : by.get(id).get("scripts").strs()) check(Support.status(u) == 200, u);
            JsonValue vs = by.get(id).get("video_style");
            check(vs.has("settings") && vs.has("creation_style") && by.get(id).has("order"), id + " " + vs);
        }
        check(!by.get("video-styles").has("video_style"), "the add-on itself is no style");
        for (String id : STYLES.subList(12, STYLES.size())) check("3d".equals(by.get(id).get("video_style").str("works")), id + " is for 3D scenes");

        // a project, a video and a scene keep a style and its settings, and refuse wrong ones
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST video styles", "topic", "t", "site", "kling", "format", "vertical"));
        String pid = p.str("id");
        JsonValue old = ok("/api/reels", JsonValue.obj("project_id", pid, "title", "Before", "prompts", JsonValue.arr("a cat")));
        check(old.get("setup").str("video_style").isEmpty() && old.get("setup").get("video_style_settings").isNull(), old.get("setup"));   // starts as None
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("video_style", "Silent Film"), JsonValue.obj("video_style", 3), JsonValue.obj("video_style", "-x"),
                JsonValue.obj("video_style_settings", "grain"), JsonValue.obj("video_style_settings", JsonValue.obj("Grain", 3)),
                JsonValue.obj("video_style_settings", JsonValue.obj("grain", JsonValue.arr(1))), JsonValue.obj("video_style_settings", JsonValue.obj("tone", "x".repeat(201)))))
            check(Calls.post("/api/projects", bad.with("id", pid)) == 400, bad);
        ok("/api/projects", JsonValue.obj("id", pid, "video_style", "silent-film", "video_style_settings", JsonValue.obj("grain", 80, "scratches", false, "tone", "Old brown")));
        // the video made before keeps None; a new one follows the project
        check(reel(old.str("id")).get("setup").str("video_style").isEmpty(), reel(old.str("id")).get("setup"));
        JsonValue r = ok("/api/reels", JsonValue.obj("project_id", pid, "title", "After", "prompts", JsonValue.arr("a cat", "a dog")));
        String rid = r.str("id");
        check(r.get("setup").str("video_style").equals("silent-film") && r.get("setup").get("video_style_settings").num("grain") == 80, r.get("setup"));
        // a video's own style, then back to the project's
        JsonValue r2 = ok("/api/reels/" + rid, JsonValue.obj("video_style", "paper-cutout-puppet", "video_style_settings", JsonValue.obj("paper", "White card")));
        check(r2.get("setup").str("video_style").equals("paper-cutout-puppet"), r2.get("setup"));
        check(Calls.post("/api/reels/" + rid, JsonValue.obj("video_style", "Paper")) == 400);
        ok("/api/reels/" + rid, JsonValue.obj("video_style", null, "video_style_settings", null));
        check(reel(rid).get("setup").str("video_style").equals("silent-film"), reel(rid).get("setup"));
        // a scene's own, "none" (no style here) and a style that isn't installed (kept as it is)
        String clip = "/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id");
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("video_style", "A B"), JsonValue.obj("video_style_settings", JsonValue.arr())))
            check(Calls.post(clip, bad) == 400, bad);
        JsonValue c = ok(clip, JsonValue.obj("video_style", "none"));
        check(c.str("video_style").equals("none"), c);
        c = ok(clip, JsonValue.obj("video_style", "woodcut-print", "video_style_settings", JsonValue.obj("ink", 40)));
        check(c.str("video_style").equals("woodcut-print") && c.get("video_style_settings").num("ink") == 40, c);
        c = ok(clip, JsonValue.obj("video_style", null, "video_style_settings", null));
        check(!c.has("video_style") && !c.has("video_style_settings"), c);
        // (2026-12-27) a template keeps one too (the template editor under Camera → Video style), a copy keeps it, and empty takes it off
        JsonValue tp = ok("/api/templates", JsonValue.obj("from", "story-card", "name", "TEST styled", "video_style", "silent-film", "video_style_settings", JsonValue.obj("grain", 0)));
        String tid = tp.has("template") ? tp.get("template").str("id") : tp.str("id");
        JsonValue tpl = Support.by(state().get("templates").get("templates"), "id").get(tid);
        check(tpl != null && tpl.str("video_style").equals("silent-film") && tpl.get("video_style_settings").num("grain") == 0, tpl);
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("video_style", "Silent Film"), JsonValue.obj("video_style_settings", JsonValue.arr())))
            check(Calls.post("/api/templates", bad.with("id", tid)) == 400, bad);
        JsonValue cp = ok("/api/templates", JsonValue.obj("from", tid, "name", "TEST styled copy"));
        String cid = cp.has("template") ? cp.get("template").str("id") : cp.str("id");
        check(Support.by(state().get("templates").get("templates"), "id").get(cid).str("video_style").equals("silent-film"), "a copy keeps its style");
        ok("/api/templates", JsonValue.obj("id", tid, "video_style", null, "video_style_settings", null));
        check(!Support.by(state().get("templates").get("templates"), "id").get(tid).has("video_style"), "empty takes it off");
        for (String x : List.of(tid, cid)) Api.delete("/api/templates/" + x);
        for (String x : List.of(rid, old.str("id"))) Api.delete("/api/reels/" + x);
        Api.delete("/api/projects/" + pid);

        Support.nodeTest(TestEnvironment.ROOT.resolve("user-additional-features/video styles/test/frontend/video_styles.mjs"), 120,
                "the video styles' drawing, steps and settings (no node)");
        sideStudios(ctx);
    }

    /** The studio with the add-on and only its Silent Film folder, then with no add-on at all: the other style drops out
     *  cleanly, and a saved style (installed or not) is kept as it is. */
    static void sideStudios(TestContext ctx) {
        Path base = ctx.tmp().resolve("video-styles-side"), addons = base.resolve("addons"), app = base.resolve("app"), data = base.resolve("data");
        Path real = TestEnvironment.ROOT.resolve("user-additional-features").resolve("video styles"), mine = addons.resolve("video styles");
        Support.copyTree(real, mine, x -> x.getFileName().toString().equals("user-accessible-functionalities"));
        Support.copyTree(real.resolve("user-accessible-functionalities/silent film"), mine.resolve("user-accessible-functionalities/silent film"), x -> false);
        // (2026-12-28) and one 3D style, in a studio without the 3D player: it is still served (marked for 3D scenes, so the page leaves it out), and a saved one is kept
        Support.copyTree(real.resolve("user-accessible-functionalities/low poly neon 3d"), mine.resolve("user-accessible-functionalities/low poly neon 3d"), x -> false);
        Support.mkdirs(data);
        int port = SideStudio.quietPort();
        Map<String, String> env = SideStudio.env(ctx, data, port, addons);
        SideStudio.build(app, env);
        String rid, neon;
        try (SideStudio s = SideStudio.start(app.resolve("build/classes").toString(), env, base.resolve("server.log"), port, "video styles (silent film only) server start")) {
            Set<String> ids = Support.set(s.state().get("addons"), "id");
            check(ids.containsAll(List.of("video-styles", "silent-film", "low-poly-neon-3d")) && !ids.contains("paper-cutout-puppet") && !ids.contains("3d-player"), ids);
            check("3d".equals(Support.by(s.state().get("addons"), "id").get("low-poly-neon-3d").get("video_style").str("works")), "a 3D style says it is for 3D scenes");
            Api.Other p = s.call("POST", "/api/projects", JsonValue.obj("name", "Side", "topic", "t", "site", "kling", "format", "vertical", "video_style", "paper-cutout-puppet"));
            check(p.status() == 200, p.text());
            Api.Other r = s.call("POST", "/api/reels", JsonValue.obj("project_id", p.json().str("id"), "title", "Side", "prompts", JsonValue.arr("a cat")));
            check(r.status() == 200 && r.json().get("setup").str("video_style").equals("paper-cutout-puppet"), r.text());
            rid = r.json().str("id");
            Api.Other n = s.call("POST", "/api/reels", JsonValue.obj("project_id", p.json().str("id"), "title", "Neon", "prompts", JsonValue.arr("a cat"), "video_style", "low-poly-neon-3d", "video_style_settings", JsonValue.obj("glow", 40)));
            check(n.status() == 200 && n.json().get("setup").str("video_style").equals("low-poly-neon-3d") && n.json().get("setup").get("video_style_settings").num("glow") == 40, n.text());
            neon = n.json().str("id");
        }
        // the whole add-on gone: the saved style stays, and the studio still starts
        TempDirs.remove(mine);
        try (SideStudio s = SideStudio.start(app.resolve("build/classes").toString(), env, base.resolve("server2.log"), port, "video styles (no add-on) server start")) {
            JsonValue st = s.state();
            check(!Support.set(st.get("addons"), "id").contains("video-styles"), st.get("addons"));
            JsonValue v = st.get("reels").byId(rid);
            check(v.get("setup").str("video_style").equals("paper-cutout-puppet"), v);
            JsonValue w = st.get("reels").byId(neon);
            check(w.get("setup").str("video_style").equals("low-poly-neon-3d") && w.get("setup").get("video_style_settings").num("glow") == 40, w);   // kept, not applied
        }
        for (String log : List.of("server.log", "server2.log")) {
            String text = Support.lenient(base.resolve(log));
            check(!text.contains("Exception"), Support.tail(text, 1500));
        }
        TempDirs.remove(app);
    }
}
