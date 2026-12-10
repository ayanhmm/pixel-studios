package pixelstudios.web.scenes;

import static testsupport.helpers.Steps.times;
import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.regex.Matcher;
import java.util.List;
import java.nio.file.Path;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.Proc;
import testsupport.helpers.Media;
import testsupport.helpers.J;
import testsupport.helpers.Ctx;
import testsupport.helpers.Api;

/** Sound effects pinned to moments, and a scene's own cast. Test group: scene_sfx. */
final class SceneSfxTests {
    private SceneSfxTests() {}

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
    static void sceneSfx(Ctx ctx) {
        Path tone = Steps.sine(ctx.tmp().resolve("pop.mp3"), "sine=f=880:duration=0.3");
        J pop = Steps.upload("/api/audio/upload?kind=effect&name=TEST%20pop", tone, "pop.mp3");
        String pid = pop.str("id");
        J t = ok("/api/templates", J.obj("name", "TEST sfx", "from", "story-card"));
        for (Object bad : List.of(J.arr(J.obj("audio", "nope", "when", "start")), J.arr(J.obj("audio", pid, "when", "noon")),
                J.arr(J.obj("audio", pid, "when", "enter:characters.x")), J.arr(J.obj("audio", pid, "when", "start", "offset", 99)),
                J.arr(J.obj("audio", pid, "when", "start", "loud", 1)), J.of(times(J.obj("audio", pid, "when", "start"), 13)), "x"))
            eq(post("/api/templates", J.obj("id", t.str("id"), "sfx", bad)), 400, bad);
        J sfx = J.arr(J.obj("audio", pid, "when", "enter:things.0", "offset", 0.1), J.obj("audio", pid, "when", "word:last", "volume", 60),
                J.obj("audio", pid, "when", "exit:characters.1"));
        eq(ok("/api/templates", J.obj("id", t.str("id"), "sfx", sfx)).get("sfx"), sfx);
        J p = Steps.project("TEST sfx p");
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
        Steps.drop(r, p);
        Api.delete("/api/templates/" + t.str("id"));
    }
}
