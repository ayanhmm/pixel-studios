package pixelstudios.web.imports;

import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.okRaw;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test groups: golden_f2. */
final class GoldenF2Tests {
    private GoldenF2Tests() {}

    /** The Catalog items, watermark and writing style golden_f2 works with. */
    record Made(JsonValue hero, JsonValue prop, JsonValue scape, JsonValue twin1, JsonValue twin2, JsonValue tune, JsonValue pop, JsonValue sky, JsonValue mark, JsonValue style) {}

    private static JsonValue picture(String name, String tag) {
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#c93\"/></svg>";
        return ok("/api/images/code", JsonValue.obj("name", name, "svg", sq, "tags", tag));
    }

    private static Made make(TestContext ctx, GoldenF2Answers g) {
        JsonValue hero = picture("Gf2 Hero", "character");
        JsonValue prop = picture("Gf2 Prop", "thing");
        JsonValue scape = picture("Gf2 Scape", "place");
        JsonValue twin1 = picture("Gf2 Twin", "thing");
        JsonValue twin2 = picture("Gf2 Twin", "thing");
        Path snd = ctx.tmp().resolve("ov.mp3");
        JsonValue tune = okRaw("/api/audio/upload?kind=music&name=Gf2%20Tune", snd);
        JsonValue pop = okRaw("/api/audio/upload?kind=effect&name=Gf2%20Pop", snd);
        JsonValue sky = okRaw("/api/videos/upload?name=Gf2%20Sky&quality=360", ctx.wide);
        JsonValue mark = ok("/api/watermarks", JsonValue.obj("name", "Gf2 Handle", "kind", "text", "text", "@gf2", "color", "#ff3366"));
        JsonValue style = ok("/api/styles", JsonValue.obj("header", "Gf2 Tone", "title", "Gf2 Calm", "text", "Speak calmly."));
        g.name(hero, "<hero>");
        g.name(prop, "<prop>");
        g.name(scape, "<scape>");
        g.name(twin1, "<twin1>");
        g.name(twin2, "<twin2>");
        g.name(tune, "<tune>");
        g.name(pop, "<pop>");
        g.name(sky, "<sky>");
        g.name(mark, "<mark>");
        g.name(style, "<style>");
        return new Made(hero, prop, scape, twin1, twin2, tune, pop, sky, mark, style);
    }

    /**
     * Golden answers, captured from the code before the F2 refactor: POST /api/projects (a rich new project, every
     * check's 400 message, an edit that freezes an existing video's settings) and the JSON imports (a video's, a new
     * video's and a new project's: summaries, every issue with its choices, and what an import makes). Any change is a
     * regression. Set PS_GOLDEN_CAPTURE=&lt;file&gt; to write the answers instead of checking them.
     */
    static void goldenF2(TestContext ctx) {
        GoldenF2Answers g = new GoldenF2Answers();
        Made m = make(ctx, g);
        String pid = GoldenProjects.run(g, m);
        GoldenVideos.Target target = GoldenVideos.check(g, m, pid);
        GoldenVideos.apply(g, m, target);
        GoldenVideos.newVideo(g, pid, target.doc());
        String ppid = GoldenNewProject.run(g, m);
        cleanUp(m, pid, ppid);

        String out = System.getenv("PS_GOLDEN_CAPTURE");
        if (out != null && !out.isEmpty()) {
            Text.write(Path.of(out), String.join("\n", g.got.keys().stream().map(k -> JsonValue.of(k) + ": " + g.got.get(k) + ",").toList()));
            return;
        }
        // what each import of golden_f2 must still give (data/golden_f2.json)
        JsonValue golden = Text.json(TestEnvironment.ROOT.resolve("src/test/resources/golden_f2.json"));
        check(List.copyOf(g.got.keys()).equals(List.copyOf(golden.keys())), g.got.keys(), golden.keys());
        List<String> bad = new ArrayList<>();
        for (String k : g.got.keys()) {
            String d = GoldenF2Answers.diff(g.got.get(k), golden.get(k), "$");
            if (d != null) bad.add(k + ": " + d);
        }
        check(bad.isEmpty(), "golden answers changed:\n" + String.join("\n", bad));
    }

    private static void cleanUp(Made m, String pid, String ppid) {
        JsonValue s = state();
        List<JsonValue> reels = new ArrayList<>(s.get("reels").filter(x -> x.str("project").equals(ppid)));
        reels.addAll(state().get("reels").filter(x -> x.str("project").equals(pid)));
        for (JsonValue x : reels) testsupport.helpers.Api.delete("/api/reels/" + x.str("id"));
        for (String p : List.of(pid, ppid)) testsupport.helpers.Api.delete("/api/projects/" + p);
        for (JsonValue st : testsupport.helpers.Api.get("/api/styles").get("styles"))
            if (st.str("header").startsWith("Gf2")) Http.call("DELETE", "/api/styles/" + st.str("id"));
        for (JsonValue im : List.of(m.hero(), m.prop(), m.scape(), m.twin1(), m.twin2())) Http.call("DELETE", "/api/images/" + im.str("id"));
        for (JsonValue au : List.of(m.tune(), m.pop())) Http.call("DELETE", "/api/audio/" + au.str("id"));
        Http.call("DELETE", "/api/videos/" + m.sky().str("id") + "?force=1");
        Http.call("DELETE", "/api/watermarks/" + m.mark().str("id"));
    }
}
