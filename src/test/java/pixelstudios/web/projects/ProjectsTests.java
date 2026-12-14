package pixelstudios.web.projects;

import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Media;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.built;
import static testsupport.helpers.Api.importAndWait;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.okRaw;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: projects, defaults, step_names. */
final class ProjectsTests {
    private ProjectsTests() {}

    static void projects(Ctx ctx) {
        eq(Http.call("POST", "/api/projects", J.obj("name", "X", "site", "nope")).status(), 400);
        eq(Http.call("POST", "/api/projects", J.obj("name", "X", "site", "kling", "format", "square")).status(), 400);
        eq(Http.call("POST", "/api/projects", J.obj("name", "X", "site", "kling", "yt_privacy", "secret")).status(), 400);
        J p = ok("/api/projects", J.obj("name", "Space Facts", "site", "vidu", "topic", "space", "prompt_prefix", "epic space scene,",
                "prompt_suffix", "vertical 9:16", "yt_tags", "space, ai video"));
        String pid = p.str("id");
        // a new project's crop starts by cutting away its site's watermark areas (Vidu: bottom-right), its trims from the site's marks
        check(pid.startsWith("space-facts-") && p.str("format").equals("vertical")
                && p.get("crop").is(J.obj("top", 0, "bottom", 7, "left", 0, "right", 0, "lock", false)), p.get("crop"));
        check(p.get("trim").is(J.obj("start", 0, "end", 0)), p.get("trim"));
        check(p.str("voice_style").equals("expressive"), p.opt("voice_style"));   // new projects speak expressively; the 3 older ones keep plain
        J p2 = ok("/api/projects", J.obj("id", pid, "topic", "the universe"));
        check(p2.str("topic").equals("the universe") && p2.str("name").equals("Space Facts") && p2.get("recropping").isFalse(), p2);
        check(state().get("projects").any(x -> x.str("id").equals(pid)));
        J r = newReel(pid, "Mars");
        eq(Http.call("DELETE", "/api/projects/" + pid).status(), 400);
        testsupport.helpers.Api.delete("/api/reels/" + r.str("id"));
        testsupport.helpers.Api.delete("/api/projects/" + pid);
        check(!Files.exists(ctx.data.resolve("work/projects/" + pid + ".json")));
    }

    private static J music(Ctx ctx, String name, int f) {
        Path file = ctx.tmp().resolve(name);
        Media.ffmpeg("-f", "lavfi", "-i", "sine=f=" + f + ":duration=2", file);
        return okRaw("/api/audio/upload?kind=music&name=" + name, file);
    }

    /** A project's defaults: trims, sound (with tracks given out in turn), caption site and thumbnails, inherited by its videos. */
    static void defaults(Ctx ctx) {
        J a1 = music(ctx, "one.mp3", 300), a2 = music(ctx, "two.mp3", 500);
        Path pic = ctx.tmp().resolve("dp.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=640x360", "-frames:v", "1", pic);
        J im = okRaw("/api/images/upload?name=Red", pic);
        String cap = state().get("sites").find(x -> x.str("kind").equals("captions")).str("id");
        for (J bad : List.of(J.obj("audio", J.obj("mode", "loud")), J.obj("audio", J.obj("pool", J.arr("nope"))), J.obj("caption_site", "kling"),
                J.obj("thumb_mode", "x"), J.obj("trim", J.obj("start", 20)), J.obj("thumb_pool", J.arr("nope")))) {
            J body = J.obj("name", "D bad", "topic", "t", "site", "kling");
            for (String k : bad.keys()) body.put(k, bad.get(k));
            eq(Http.call("POST", "/api/projects", body).status(), 400, bad);
        }
        J p = ok("/api/projects", J.obj("name", "Defaults", "topic", "t", "site", "kling", "format", "vertical", "trim", J.obj("start", 0.5, "end", 1),
                "audio", J.obj("mode", "music", "pool", J.arr(a1.get("id"), a2.get("id")), "volume", 80, "fade_in", 0.5, "fade_out", 0.5, "loop", true),
                "caption_site", cap, "thumb_mode", "pool", "thumb_pool", J.arr(im.get("id"))));
        String pid = p.str("id");
        List<J> rs = List.of(newReel(pid, "D0", List.of("a")), newReel(pid, "D1", List.of("a")), newReel(pid, "D2", List.of("a")));
        List<J> picks = rs.stream().map(r -> reel(r.str("id")).opt("audio_pick")).toList();
        eq(picks, List.of(a1.str("id"), a2.str("id"), a1.str("id")), picks);   // round robin
        check(rs.stream().allMatch(r -> reel(r.str("id")).opt("thumb_pick").is(im.str("id"))));
        J eff = reel(rs.get(1).str("id")).get("audio_effective");
        check(eff.get("tracks").get(0).str("id").equals(a2.str("id")) && eff.get("tracks").get(0).num("volume") == 80 && eff.get("from_project").truthy(), eff);
        // a clip arriving: the project's trims, and muted because the project uses music instead
        J c = importAndWait(rs.get(0), 0, Media.makeVideo(ctx.tmp().resolve("d.mp4"), 540, 960, 4, true, 30));
        J edit = c.get("edit");
        check(edit.dbl("start") == 0.5 && Math.abs(edit.dbl("end") - (c.dbl("duration") - 1)) < 0.05 && edit.get("mute").isTrue(), edit);
        J b = built(rs.get(0));
        check(2.3 < b.dbl("final_duration") && b.dbl("final_duration") < 2.7, b.get("final_duration"));
        // a video's own sound wins; sounds have an end time and fades
        String r0 = rs.get(0).str("id");
        eq(Http.call("POST", "/api/reels/" + r0, J.obj("audio", J.obj("tracks", J.arr(J.obj("id", a1.get("id"), "start", 1, "end", 0.5))))).status(), 400);
        ok("/api/reels/" + r0, J.obj("audio", J.obj("clip_volume", 100, "tracks", J.arr(
                J.obj("id", a1.get("id"), "volume", 100, "start", 0.2, "end", 1.5, "fade_in", 0.3, "fade_out", 0.3),
                J.obj("id", a2.get("id"), "volume", 50, "start", 1, "loop", true)))));
        eq(reel(r0).get("audio_effective").get("tracks").get(0).get("end"), 1.5);
        b = built(rs.get(0));
        Media.checkSpec(ctx.data.resolve(b.str("final")), 1080, 1920);
        ok("/api/reels/" + r0, J.obj("audio", null));
        check(reel(r0).get("audio_effective").get("from_project").truthy());
        for (J r : rs) testsupport.helpers.Api.delete("/api/reels/" + r.str("id"));
        testsupport.helpers.Api.delete("/api/projects/" + pid);
        for (J x : List.of(a1, a2)) testsupport.helpers.Api.delete("/api/audio/" + x.str("id"));
        testsupport.helpers.Api.delete("/api/images/" + im.str("id"));
    }

    private static J nod(Object name) { return J.obj("name", name, "part", "head", "kind", "nod"); }

    /**
     * 2026-12-08 (owner, item 9): each step of a movement can be named ("wind up"); the name is kept and shown in the
     * Step dropdown. A blank name, a non-text name or one over 40 characters is refused; steps without a name play as before.
     */
    static void stepNames(Ctx ctx) {
        J m = ok("/api/movements", J.obj("name", "TEST step names", "steps", J.arr(nod("wind up"), J.obj("part", "head", "kind", "nod"))));
        String mid = m.str("id");
        try {
            check(m.get("steps").get(0).str("name").equals("wind up") && !m.get("steps").get(1).has("name"), m.get("steps"));
            J got = testsupport.helpers.Api.get("/api/movements").get("movements").byId(mid);
            check(got.get("steps").get(0).str("name").equals("wind up"), got);
            for (Object bad : new Object[] {"", "   ", "x".repeat(41), 7}) {
                Http.Res d = Http.call("POST", "/api/movements", J.obj("id", mid, "steps", J.arr(nod(bad))));
                check(d.status() == 400 && d.error().contains("name is 1 to 40"), bad, d);
            }
            ok("/api/movements", J.obj("id", mid, "steps", J.arr(nod("x".repeat(40)))));
        } finally {
            testsupport.helpers.Api.delete("/api/movements/" + mid);
        }
    }
}
