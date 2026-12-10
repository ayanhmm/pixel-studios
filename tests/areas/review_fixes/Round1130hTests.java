package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.J;
import helpers.Media;
import helpers.Proc;
import helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;

import static areas.review_fixes.Shared.ids;
import static areas.review_fixes.Shared.post;
import static areas.review_fixes.Shared.projectNow;
import static areas.review_fixes.Shared.times;
import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Api.state;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: round_1130h, round_1130i. */
final class Round1130hTests {
    private Round1130hTests() {}

    private static J picks(String c0, String first, String c1, String second) {
        return J.obj("scenes", J.arr(J.obj("id", c0, "voice_pick", first), J.obj("id", c1, "voice_pick", second)));
    }

    /**
     * 2026-11-30 (round 9): importing a scene with more than 3 characters and its layers; a project's creation style in
     * the project format (a style of yours by title, or a new one made from {title, text}).
     */
    static void round1130h(Ctx ctx) {
        J man = ok("/api/images/code", J.obj("name", "TEST imp man", "tags", "character",
                "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 20\"><rect width=\"10\" height=\"20\" fill=\"#a3242a\"/></svg>"));
        J p = Shared.project("TEST imp crowd");
        J r = Api.newReel(p.str("id"), "TEST imp crowd", List.of("a"));
        String imp = "/api/reels/" + r.str("id") + "/import";
        J doc = J.obj("scenes", J.arr(
                J.obj("narration", "Chalo", "images", J.obj("characters", times(man.str("name"), 6), "layers", J.obj("characters.5", J.obj("x", 20, "rotate", -8)))),
                J.obj("narration", "Bad", "images", J.obj("characters", J.arr(man.str("name")), "layers", J.obj("characters.0", J.obj("rotate", 999))))));
        J c = ok(imp, J.obj("doc", doc));
        List<String> by = ids(c.get("issues"));
        check(by.stream().noneMatch(k -> k.endsWith("images.characters.max")), by.stream().sorted().toList());   // 6 is fine now (up to 20)
        check(by.stream().anyMatch(k -> k.endsWith("images.layers")), by.stream().sorted().toList());   // the bad layers are noted
        ok(imp, J.obj("doc", doc, "apply", true));
        J cl = reel(r.str("id")).get("clips");
        check(cl.get(0).get("images").get("characters").size() == 6
                && cl.get(0).get("images").get("layers").is(J.obj("characters.5", J.obj("x", 20, "rotate", -8))), cl.get(0).opt("images"));
        check(!cl.get(1).opt("images").has("layers"), cl.get(1));
        // a scene's voice pick by the voice's name; a project's voices in the project format
        ok("/api/projects", J.obj("id", p.str("id"), "voices", J.arr(J.obj("name", "Narrator", "default", true), J.obj("name", "Dadaji", "speed", 0.9))));
        J dad = projectNow(p.str("id")).get("voices").find(v -> v.str("name").equals("Dadaji"));
        String c0 = cl.get(0).str("id"), c1 = cl.get(1).str("id");
        c = ok(imp, J.obj("doc", picks(c0, "dadaji", c1, "Nobody")));
        check(c.get("issues").any(x -> x.str("id").endsWith("voice_pick")), c.get("issues"));
        ok(imp, J.obj("doc", picks(c0, "dadaji", c1, "same"), "apply", true));
        cl = reel(r.str("id")).get("clips");
        check(cl.get(0).str("voice_pick").equals(dad.str("id")) && cl.get(1).str("voice_pick").equals("same"),
                cl.get(0).opt("voice_pick"), cl.get(1).opt("voice_pick"));
        Shared.drop(r, p);
        J pv = ok("/api/projects/import", J.obj("doc", J.obj("project", J.obj("name", "TEST imp voices", "site", "kling", "voices", J.arr(J.obj("name", "Narrator", "default", true))),
                "videos", J.arr(J.obj("title", "V", "scenes", J.arr(J.obj("narration", "Hi", "voice_pick", "Narrator"))))), "apply", true));
        J pr = projectNow(pv.get("project").str("id"));
        String video = pv.get("summary").get("video_ids").get(0).str();
        J v0 = reel(video).get("clips").get(0);
        check(pr.get("voices").get(0).str("name").equals("Narrator") && v0.str("voice_pick").equals(pr.get("voices").get(0).str("id")),
                pr.opt("voices"), v0.opt("voice_pick"));
        Api.delete("/api/reels/" + video);
        Shared.deleteProject(pr);
        // a project's creation style in the project format
        J mine = ok("/api/styles", J.obj("header", "Visual style", "title", "TEST imp flat", "text", "Flat colours."));
        J pdoc = J.obj("format", "pixel-studios-project", "project", J.obj("name", "TEST imp styled", "site", "kling", "styles", J.obj(
                "Visual style", "test imp flat", "Narration & tone", J.obj("title", "TEST imp warm", "text", "Warm and slow."), "Colour & light", "TEST nope")));
        c = ok("/api/projects/import", J.obj("doc", pdoc));
        by = ids(c.get("issues"));
        check(by.contains("project.styles.Colour & light") && by.contains("project.styles.Narration & tone.new") && c.get("summary").num("styles") == 2,
                by.stream().sorted().toList(), c.get("summary"));
        J a = ok("/api/projects/import", J.obj("doc", pdoc, "apply", true));
        pr = projectNow(a.get("project").str("id"));
        J warm = state().get("styles").find(x -> x.str("title").equals("TEST imp warm"));
        check(pr.get("styles").is(J.obj("Visual style", mine.str("id"), "Narration & tone", warm.str("id"))) && warm.str("by").equals("import"), pr.opt("styles"), warm);
        check(Api.get("/api/instructions?project=" + pr.str("id")).str("enabled_text").contains("TEST imp warm"));
        Shared.deleteProject(pr);
        for (J x : List.of(mine, warm)) Api.delete("/api/styles/" + x.str("id"));
        Api.delete("/api/images/" + man.str("id"));
    }

    /** How loud a quarter second of a video is, from this time on (dB; silence is -200). */
    private static double loud(Path video, String from) {
        String err = Proc.run("ffmpeg", "-v", "info", "-ss", from, "-t", "0.25", "-i", video, "-af", "volumedetect", "-f", "null", "-").stderr();
        Matcher m = Text.search("max_volume: (-?[\\d.]+|-inf)", err);
        check(m != null, "no max_volume", err);
        return Double.parseDouble(m.group(1).replace("-inf", "-200"));
    }

    /**
     * 2026-11-30 (round 10): SFX (sound effects pinned to moments) on a template and a scene; a scene's own cast; the page's
     * sound times kept per scene and given in its spec.
     */
    static void round1130i(Ctx ctx) {
        Path tone = Shared.sine(ctx.tmp().resolve("pop.mp3"), "sine=f=880:duration=0.3");
        J pop = Shared.upload("/api/audio/upload?kind=effect&name=TEST%20pop", tone, "pop.mp3");
        String pid = pop.str("id");
        J t = ok("/api/templates", J.obj("name", "TEST sfx", "from", "story-card"));
        for (Object bad : List.of(J.arr(J.obj("audio", "nope", "when", "start")), J.arr(J.obj("audio", pid, "when", "noon")),
                J.arr(J.obj("audio", pid, "when", "enter:characters.x")), J.arr(J.obj("audio", pid, "when", "start", "offset", 99)),
                J.arr(J.obj("audio", pid, "when", "start", "loud", 1)), J.of(times(J.obj("audio", pid, "when", "start"), 13)), "x"))
            eq(post("/api/templates", J.obj("id", t.str("id"), "sfx", bad)), 400, bad);
        J sfx = J.arr(J.obj("audio", pid, "when", "enter:things.0", "offset", 0.1), J.obj("audio", pid, "when", "word:last", "volume", 60),
                J.obj("audio", pid, "when", "exit:characters.1"));
        eq(ok("/api/templates", J.obj("id", t.str("id"), "sfx", sfx)).get("sfx"), sfx);
        J p = Shared.project("TEST sfx p");
        J r = Api.newReel(p.str("id"), "TEST sfx v", List.of("a", "b"));
        String rid = r.str("id"), c0 = r.get("clips").get(0).str("id"), c1 = r.get("clips").get(1).str("id");
        String base = "/api/reels/" + rid + "/clips/" + c0;
        ok(base, J.obj("template", t.str("id"), "narration", "one two three"));
        J spec = Api.get(base + "/template-spec");
        eq(spec.get("sfx"), sfx, spec.opt("sfx"));
        // a scene's own cast and sounds (its template pop-up): checked, kept, and given in its spec instead of the template's
        for (J bad : List.of(J.obj("cast", J.obj("characters", J.arr(J.obj("rotate", 999)))), J.obj("sfx", J.arr(J.obj("audio", pid, "when", "never")))))
            eq(post(base, bad), 400, bad);
        J own = J.arr(J.obj("audio", pid, "when", "word:2"));
        J x = ok(base, J.obj("cast", J.obj("characters", J.arr(J.obj("x", 20), J.obj("x", 80))), "sfx", own));
        check(x.get("cast").get("characters").get(1).num("x") == 80 && x.get("sfx").is(own), x);
        spec = Api.get(base + "/template-spec");
        check(spec.get("sfx").is(own) && spec.get("cast").get("characters").get(0).num("x") == 20 && spec.get("needs").num("characters") == 2, spec);
        x = ok(base, J.obj("cast", null, "sfx", null));   // back to the template's
        check(!x.has("cast") && !x.has("sfx"), x);
        eq(ok(base, J.obj("sfx", J.arr())).get("sfx"), J.arr());   // none in this scene
        // the page's sound times: checked, kept per scene, cleared with an empty list
        String times = "/api/reels/" + rid + "/sfx-times";
        for (J bad : List.of(J.obj("clips", J.obj("nope", J.arr())), J.obj("clips", J.obj(c0, J.arr(J.obj("audio", "nope", "at", 1)))),
                J.obj("clips", J.obj(c0, J.arr(J.obj("audio", pid, "at", -1)))), J.obj("clips", J.obj(c0, "x"))))
            eq(post(times, bad), 400, bad);
        ok(times, J.obj("clips", J.obj(c0, J.arr(J.obj("audio", pid, "at", 1.25, "volume", 80)), c1, J.arr())));
        J cl = reel(rid).get("clips");
        check(cl.get(0).get("sfx_times").is(J.arr(J.obj("audio", pid, "at", 1.25, "volume", 80))) && !cl.get(1).has("sfx_times"), cl.get(0).opt("sfx_times"));
        eq(Api.get(base + "/template-spec").get("sfx_times").get(0).get("at"), 1.25);
        ok(times, J.obj("clips", J.obj(c0, J.arr())));
        check(!reel(rid).get("clips").get(0).has("sfx_times"));
        // a scene's own cast and sounds in a video document: sounds by name; export gives them back by name
        J doc = J.obj("scenes", J.arr(J.obj("id", c0, "cast", J.obj("characters", J.arr(J.obj("x", 30))),
                "sfx", J.arr(J.obj("audio", "TEST pop", "when", "start", "volume", 50), J.obj("audio", "No such sound", "when", "end")))));
        J c = ok("/api/reels/" + rid + "/import", J.obj("doc", doc));
        check(c.get("issues").any(i -> i.str("id").contains(".sfx[1].audio")), c.get("issues"));
        ok("/api/reels/" + rid + "/import", J.obj("doc", doc, "apply", true));
        J cl0 = reel(rid).get("clips").get(0);
        check(cl0.get("cast").get("characters").get(0).num("x") == 30 && cl0.get("sfx").is(J.arr(J.obj("audio", pid, "when", "start", "volume", 50))),
                cl0.opt("cast"), cl0.opt("sfx"));
        J ex = Api.get("/api/reels/" + rid + "/export");
        J scene = ex.get("scenes").get(0);
        check(scene.get("sfx").get(0).str("audio").equals("TEST pop") && scene.get("cast").get("characters").get(0).num("x") == 30, scene);
        // the build mixes each scene's sounds in at their times: a beep 0.5 s into the second scene is heard there, not elsewhere
        for (int k = 0; k < 2; k++)
            Api.importAndWait(r, k, Media.makeVideo(ctx.tmp().resolve("sfx" + k + ".mp4"), 1080, 1920, 3, false, 30));
        ok(times, J.obj("clips", J.obj(c1, J.arr(J.obj("audio", pid, "at", 0.5, "volume", 100)))));
        J b = Api.built(r);
        Path made = ctx.data.resolve(b.str("final"));
        double beep = loud(made, "3.55"), quiet = loud(made, "1.4");
        check(beep > -30 && quiet < -50, beep, quiet);
        Shared.drop(r, p);
        Api.delete("/api/templates/" + t.str("id"));
    }
}
