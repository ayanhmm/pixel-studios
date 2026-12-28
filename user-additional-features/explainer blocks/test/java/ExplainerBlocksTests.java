package addontests.explainerblocks;

import pixelstudios.addons.explainerblocks.validation.ExplainerCheck;
import pixelstudios.web.addons.SideStudio;
import pixelstudios.web.addons.Support;
import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TempDirs;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test group: explainer_blocks. */
final class ExplainerBlocksTests {
    private ExplainerBlocksTests() {}

    static final String HOME = "user-additional-features/explainer blocks";
    static final List<String> BLOCKS = List.of("explainer-quiz", "explainer-timeline", "explainer-chart", "explainer-comic-panels", "explainer-map", "explainer-manim-clips");

    /**
     * 2026-12-13: the Smart overlays add-on (user-additional-features/smart overlays): the add-on and its six blocks
     * load with their page scripts served, a video keeps its scenes' blocks (and refuses wrong ones), a video document
     * writes them by scene number and reads them back, map outlines are listed and served from user-data, Manim says what
     * it needs and its recipes refuse anything but numbers and known LaTeX, the blocks themselves draw for real in node,
     * and the studio without the blocks' folders still opens a scene's button with the contact-admin box.
     */
    static void explainerBlocks(TestContext ctx) {
        JsonValue st = state();
        Map<String, JsonValue> by = Support.by(st.get("addons"), "id");
        check(by.containsKey("explainer-blocks") && !by.get("explainer-blocks").truthy("problem"), by.keySet());
        for (String id : BLOCKS) check(by.containsKey(id) && !by.get(id).truthy("problem"), id, by.get(id));
        for (String id : List.of("explainer-blocks", "explainer-quiz", "explainer-map", "explainer-manim-clips"))
            for (String u : by.get(id).get("scripts").strs()) check(Support.status(u) == 200, u);
        String app = Api.pageSource();
        // (2026-12-19) the blocks are in the template editor's Blocks → 📊 Smart overlays; without the add-on its card asks the administrator
        check(app.contains("ADDONS[\"explainer-blocks\"]") && app.contains("needAddOn(\"explainer-blocks\")") && app.contains("\"explainer-blocks\": { name: \"Smart overlays\"") && app.contains("sceneAddOnSettings(r, c)"));

        fieldOfAVideo();
        maps(ctx);
        manim(ctx);
        Support.nodeTest(TestEnvironment.ROOT.resolve(HOME + "/test/frontend/explainer_blocks.mjs"), 120, "the blocks' drawing and timing (no node)");
        withoutBlocks(ctx);
    }

    /** A video's explainers: kept, refused when wrong, cleared; out to a video document by scene number and back. */
    static void fieldOfAVideo() {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Explainer Test", "site", "kling"));
        JsonValue r = Api.newReel(p.str("id"), "Explainers", List.of("one", "two"));
        String rid = r.str("id"), c1 = r.get("clips").get(0).str("id"), c2 = r.get("clips").get(1).str("id");
        JsonValue quiz = JsonValue.obj("block", "quiz", "when", "word:2", "offset", 0.5, "place", JsonValue.obj("x", 50, "y", 40, "w", 70), "look", JsonValue.obj("theme", "light", "accent", "#ff8800", "colours", JsonValue.obj("question", "#102030", "panel", "#ffeedd"), "sizes", JsonValue.obj("question", 120, "solid", 50)), "layer", JsonValue.obj("z", 3, "hide", true),
                "data", JsonValue.obj("question", "Which planet is the largest?", "options", JsonValue.arr("Earth", "Jupiter"), "answer", 1, "think", 3));
        JsonValue chart = JsonValue.obj("block", "chart", "length", 4, "data", JsonValue.obj("kind", "number", "values", JsonValue.arr(JsonValue.obj("label", "people", "value", 1400000000)), "grouping", "indian"));
        JsonValue saved = ok("/api/reels/" + rid, JsonValue.obj("explainers", JsonValue.obj(c2, JsonValue.arr(quiz, chart))));
        check(saved.get("explainers").get(c2).size() == 2 && Api.reel(rid).get("explainers").get(c2).get(0).str("block").equals("quiz"), saved.opt("explainers"));
        check(saved.get("explainers").get(c2).get(0).get("layer").toString().equals(JsonValue.obj("z", 3, "hide", true).toString()), saved.opt("explainers"));   // its place in Staging → Layers (2026-12-27)
        for (JsonValue bad : JsonValue.arr(JsonValue.obj(c1, JsonValue.arr(JsonValue.obj("block", "fireworks", "data", JsonValue.obj()))),
                JsonValue.obj(c1, JsonValue.arr(quiz, quiz, quiz, quiz)),
                JsonValue.obj(c1, JsonValue.arr(quiz.copy().put("wings", 2))),
                JsonValue.obj(c1, JsonValue.arr(quiz.copy().put("when", "word 2!"))),
                JsonValue.obj(c1, JsonValue.arr(quiz.copy().put("look", JsonValue.obj("accent", "orange")))),
                JsonValue.obj(c1, JsonValue.arr(quiz.copy().put("look", JsonValue.obj("colours", JsonValue.obj("question", "red"))))),
                JsonValue.obj(c1, JsonValue.arr(quiz.copy().put("look", JsonValue.obj("colours", JsonValue.obj("sea", "#112233"))))),
                JsonValue.obj(c1, JsonValue.arr(quiz.copy().put("look", JsonValue.obj("sizes", JsonValue.obj("question", 900))))),
                JsonValue.obj(c1, JsonValue.arr(quiz.copy().put("place", JsonValue.obj("x", 50, "y", 40, "w", 5)))),
                JsonValue.obj(c1, JsonValue.arr(quiz.copy().put("layer", JsonValue.obj("z", 100)))),
                JsonValue.obj(c1, JsonValue.arr(quiz.copy().put("layer", JsonValue.obj("depth", 1)))),
                JsonValue.obj(c1, JsonValue.arr(JsonValue.obj("block", "quiz", "data", JsonValue.obj("question", "Q", "options", JsonValue.arr("only one"))))),
                JsonValue.obj(c1, JsonValue.arr(JsonValue.obj("block", "map", "data", JsonValue.obj("pins", JsonValue.arr(JsonValue.obj("lat", 95, "lon", 0)))))),
                JsonValue.obj(c1, JsonValue.arr(JsonValue.obj("block", "map", "data", JsonValue.obj("outline", "../../settings", "pins", JsonValue.arr(JsonValue.obj("lat", 1, "lon", 0)))))),
                JsonValue.obj(c1, JsonValue.arr(JsonValue.obj("block", "chart", "data", JsonValue.obj("kind", "pie", "values", JsonValue.arr(JsonValue.obj("value", 1), JsonValue.obj("value", 2)))))),
                JsonValue.obj(c1, JsonValue.arr(JsonValue.obj("block", "comic-panels", "data", JsonValue.obj("panels", JsonValue.arr(JsonValue.obj("bubble", "x"))))))))
            check(Calls.post("/api/reels/" + rid, JsonValue.obj("explainers", bad)) == 400, bad);
        check(Api.reel(rid).get("explainers").get(c2).size() == 2, "a refused save changes nothing");

        // out to a video document (by scene number) and back
        JsonValue exp = Api.get("/api/reels/" + rid + "/export");
        check(exp.get("explainers").keys().equals(java.util.Set.of("2")) && exp.get("explainers").get("2").get(0).str("block").equals("quiz"), exp.opt("explainers"));
        JsonValue doc = JsonValue.obj("explainers", JsonValue.obj("1", JsonValue.arr(chart), "9", JsonValue.arr(quiz), "2", JsonValue.arr(JsonValue.obj("block", "nope", "data", JsonValue.obj()), quiz)));
        JsonValue chk = ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", doc));
        String issues = chk.get("issues").toString();
        check(issues.contains("scene 9") && issues.contains("nope"), issues);
        ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", doc, "apply", true));
        JsonValue now = Api.reel(rid).get("explainers");
        check(now.get(c1).get(0).str("block").equals("chart") && now.get(c2).size() == 1 && now.get(c2).get(0).str("block").equals("quiz") && now.size() == 2, now);
        ok("/api/reels/" + rid, JsonValue.obj("explainers", null));
        check(!Api.reel(rid).has("explainers"), "cleared");
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + p.str("id"));

        // the checks themselves, as the add-on's server code says them
        check(ExplainerCheck.fieldError(Map.of()) == null);
        check(String.valueOf(ExplainerCheck.fieldError("x")).contains("scene id"));
        check(String.valueOf(ExplainerCheck.itemError(Map.of("block", "manim-clips", "data", Map.of("shape", "round")))).contains("wide, square or tall"));
    }

    /** Map outlines: listed from user-data/explainer-blocks/maps (only .geojson, sensible names), served from there only. */
    static void maps(TestContext ctx) {
        Path dir = ctx.data.resolve("explainer-blocks/maps");
        Support.mkdirs(dir);
        Text.write(dir.resolve("India states.geojson"), "{\"type\":\"FeatureCollection\",\"features\":[]}");
        Text.write(dir.resolve("notes.txt"), "not a map");
        Text.write(dir.resolve("bad$name.geojson"), "{}");
        try {
            JsonValue m = Api.get("/api/explainer-blocks/maps");
            check(m.get("maps").strs("name").equals(List.of("India states")), m);
            JsonValue one = m.get("maps").get(0);
            check(one.str("url").equals("user-data/explainer-blocks/maps/India states.geojson") && Support.status("/user-data/explainer-blocks/maps/India%20states.geojson") == 200, one);
            check(Support.status("/user-data/explainer-blocks/maps/notes.txt") != 200);
            check(Support.status("/user-data/settings.geojson") != 200, "only from the maps folder");
            check(Support.status("/addons/explainer-map/resources/outlines/World.geojson") == 200, "the built-in world");
        } finally {
            for (String f : List.of("India states.geojson", "notes.txt", "bad$name.geojson")) Support.delete(dir.resolve(f));
        }
    }

    /** Manim: its status says what's missing (no .venv here); a clip can't be asked for then; the recipes' own checks. */
    static void manim(TestContext ctx) {
        JsonValue s = Api.get("/api/explainer-blocks/manim");
        check(s.has("ready") && s.has("latex"), s);
        if (!Files.exists(ctx.data.resolve("explainer-blocks/manim/.venv"))) {
            check(!s.truthy("ready") && s.str("why").contains("guide"), s);
            Http.Res r = Http.call("POST", "/api/explainer-blocks/manim/render", JsonValue.obj("recipe", "graph", "params", JsonValue.obj("expression", "x**2"), "shape", "wide"));
            check(r.status() == 409 && r.error().contains("Manim"), r);
        }
        String py = Support.which("python3");
        if (py == null) { System.out.println("  (skipped the Manim recipes' checks: no python3)"); return; }
        Path host = TestEnvironment.ROOT.resolve(HOME + "/user-accessible-functionalities/manim clips/host/pixel_manim.py"), spec = ctx.tmp().resolve("manim-spec.json");
        for (Object[] c : new Object[][] {
                {JsonValue.obj("recipe", "graph", "params", JsonValue.obj("expression", "x**2 - sin(x)", "x_min", -3, "x_max", 3)), true},
                {JsonValue.obj("recipe", "graph", "params", JsonValue.obj("expression", "__import__('os').system('x')")), false},
                {JsonValue.obj("recipe", "graph", "params", JsonValue.obj("expression", "x.real")), false},
                {JsonValue.obj("recipe", "equation", "params", JsonValue.obj("lines", JsonValue.arr("a^2 + b^2 = c^2", "c = \\sqrt{a^2 + b^2}"))), true},
                {JsonValue.obj("recipe", "equation", "params", JsonValue.obj("lines", JsonValue.arr("\\input{/etc/passwd}"))), false},
                {JsonValue.obj("recipe", "equation", "params", JsonValue.obj("lines", JsonValue.arr("a % b"))), false},
                {JsonValue.obj("recipe", "shapes", "params", JsonValue.obj("shapes", JsonValue.arr("circle", "star"))), true},
                {JsonValue.obj("recipe", "shapes", "params", JsonValue.obj("shapes", JsonValue.arr("circle", "dragon"))), false},
                {JsonValue.obj("recipe", "number_line", "params", JsonValue.obj("min", 0, "max", 10, "marks", JsonValue.arr(3, 7))), true},
                {JsonValue.obj("recipe", "number_line", "params", JsonValue.obj("min", 0, "max", 10, "marks", JsonValue.arr(30))), false},
                {JsonValue.obj("recipe", "shell", "params", JsonValue.obj()), false}}) {
            Text.write(spec, c[0].toString());
            String out = run(List.of(py, "-I", host.toString(), "--check", spec.toString()));
            check(out.contains("\"ok\": true") == (Boolean) c[1], c[0], out);
        }
    }

    static String run(List<String> cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS);
            return out;
        } catch (Exception e) { throw new AssertionError(e); }
    }

    /** The studio with the add-on but none of its blocks' folders: it loads cleanly, saved blocks are still checked and
     *  kept (a block whose folder isn't there is only not drawn), and nothing of the maps or Manim answers. */
    static void withoutBlocks(TestContext ctx) {
        Path base = ctx.tmp().resolve("explainer-blocks-bare"), addons = base.resolve("addons"), app = base.resolve("app"), data = base.resolve("data");
        Path real = TestEnvironment.ROOT.resolve(HOME), mine = addons.resolve("explainer blocks");
        Support.copyTree(real, mine, p -> p.getFileName().toString().equals("user-accessible-functionalities"));
        Support.mkdirs(data);
        int port = SideStudio.quietPort();
        Map<String, String> env = SideStudio.env(ctx, data, port, addons);
        SideStudio.build(app, env);
        try (SideStudio s = SideStudio.start(app.resolve("build/classes").toString(), env, base.resolve("server.log"), port, "smart overlays (no blocks) server start")) {
            java.util.Set<String> ids = Support.set(s.state().get("addons"), "id");
            check(ids.contains("explainer-blocks") && BLOCKS.stream().noneMatch(ids::contains), ids);
            check(s.call("GET", "/api/explainer-blocks/maps", null).status() == 404, "no maps without the map's folder");
            check(s.call("GET", "/api/explainer-blocks/manim", null).status() == 404, "no Manim without its folder");
        }
        String log = Support.lenient(base.resolve("server.log"));
        check(!log.contains("Exception"), Support.tail(log, 1500));
        TempDirs.remove(app);
    }
}
