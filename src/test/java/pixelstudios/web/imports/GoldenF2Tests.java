package pixelstudios.web.imports;

import testsupport.helpers.Ctx;
import testsupport.helpers.Env;
import testsupport.helpers.Http;
import testsupport.helpers.J;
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
    record Made(J hero, J prop, J scape, J twin1, J twin2, J tune, J pop, J sky, J mark, J style) {}

    private static J picture(String name, String tag) {
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#c93\"/></svg>";
        return ok("/api/images/code", J.obj("name", name, "svg", sq, "tags", tag));
    }

    private static Made make(Ctx ctx, Gf2 g) {
        J hero = picture("Gf2 Hero", "character");
        J prop = picture("Gf2 Prop", "thing");
        J scape = picture("Gf2 Scape", "place");
        J twin1 = picture("Gf2 Twin", "thing");
        J twin2 = picture("Gf2 Twin", "thing");
        Path snd = ctx.tmp().resolve("ov.mp3");
        J tune = okRaw("/api/audio/upload?kind=music&name=Gf2%20Tune", snd);
        J pop = okRaw("/api/audio/upload?kind=effect&name=Gf2%20Pop", snd);
        J sky = okRaw("/api/videos/upload?name=Gf2%20Sky&quality=360", ctx.wide);
        J mark = ok("/api/watermarks", J.obj("name", "Gf2 Handle", "kind", "text", "text", "@gf2", "color", "#ff3366"));
        J style = ok("/api/styles", J.obj("header", "Gf2 Tone", "title", "Gf2 Calm", "text", "Speak calmly."));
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
    static void goldenF2(Ctx ctx) {
        Gf2 g = new Gf2();
        Made m = make(ctx, g);
        String pid = GoldenProjects.run(g, m);
        GoldenVideos.Target target = GoldenVideos.check(g, m, pid);
        GoldenVideos.apply(g, m, target);
        GoldenVideos.newVideo(g, pid, target.doc());
        String ppid = GoldenNewProject.run(g, m);
        cleanUp(m, pid, ppid);

        String out = System.getenv("PS_GOLDEN_CAPTURE");
        if (out != null && !out.isEmpty()) {
            Text.write(Path.of(out), String.join("\n", g.got.keys().stream().map(k -> J.of(k) + ": " + g.got.get(k) + ",").toList()));
            return;
        }
        // what each import of golden_f2 must still give (data/golden_f2.json)
        J golden = Text.json(Env.ROOT.resolve("src/test/resources/golden_f2.json"));
        check(List.copyOf(g.got.keys()).equals(List.copyOf(golden.keys())), g.got.keys(), golden.keys());
        List<String> bad = new ArrayList<>();
        for (String k : g.got.keys()) {
            String d = Gf2.diff(g.got.get(k), golden.get(k), "$");
            if (d != null) bad.add(k + ": " + d);
        }
        check(bad.isEmpty(), "golden answers changed:\n" + String.join("\n", bad));
    }

    private static void cleanUp(Made m, String pid, String ppid) {
        J s = state();
        List<J> reels = new ArrayList<>(s.get("reels").filter(x -> x.str("project").equals(ppid)));
        reels.addAll(state().get("reels").filter(x -> x.str("project").equals(pid)));
        for (J x : reels) testsupport.helpers.Api.delete("/api/reels/" + x.str("id"));
        for (String p : List.of(pid, ppid)) testsupport.helpers.Api.delete("/api/projects/" + p);
        for (J st : testsupport.helpers.Api.get("/api/styles").get("styles"))
            if (st.str("header").startsWith("Gf2")) Http.call("DELETE", "/api/styles/" + st.str("id"));
        for (J im : List.of(m.hero(), m.prop(), m.scape(), m.twin1(), m.twin2())) Http.call("DELETE", "/api/images/" + im.str("id"));
        for (J au : List.of(m.tune(), m.pop())) Http.call("DELETE", "/api/audio/" + au.str("id"));
        Http.call("DELETE", "/api/videos/" + m.sky().str("id") + "?force=1");
        Http.call("DELETE", "/api/watermarks/" + m.mark().str("id"));
    }
}
