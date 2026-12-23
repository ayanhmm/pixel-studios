package pixelstudios.web.projects;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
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

    static void projects(TestContext ctx) {
        eq(Http.call("POST", "/api/projects", JsonValue.obj("name", "X", "site", "nope")).status(), 400);
        eq(Http.call("POST", "/api/projects", JsonValue.obj("name", "X", "site", "kling", "format", "square")).status(), 400);
        eq(Http.call("POST", "/api/projects", JsonValue.obj("name", "X", "site", "kling", "yt_privacy", "secret")).status(), 400);
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Space Facts", "site", "vidu", "topic", "space", "prompt_prefix", "epic space scene,",
                "prompt_suffix", "vertical 9:16", "yt_tags", "space, ai video"));
        String pid = p.str("id");
        // (2026-12-21) a new project gets a 16-hex id, not one made from its name; its crop starts by cutting away its site's watermark areas (Vidu: bottom-right), its trims from the site's marks
        check(pid.matches("proj-[0-9a-f]{16}") && p.str("format").equals("vertical")
                && p.get("crop").is(JsonValue.obj("top", 0, "bottom", 7, "left", 0, "right", 0, "lock", false)), p.get("crop"));
        check(p.get("trim").is(JsonValue.obj("start", 0, "end", 0)), p.get("trim"));
        check(p.str("voice_style").equals("expressive"), p.opt("voice_style"));   // new projects speak expressively; the 3 older ones keep plain
        JsonValue p2 = ok("/api/projects", JsonValue.obj("id", pid, "topic", "the universe"));
        check(p2.str("topic").equals("the universe") && p2.str("name").equals("Space Facts") && p2.get("recropping").isFalse(), p2);
        check(state().get("projects").any(x -> x.str("id").equals(pid)));
        JsonValue r = newReel(pid, "Mars");
        eq(Http.call("DELETE", "/api/projects/" + pid).status(), 400);
        testsupport.helpers.Api.delete("/api/reels/" + r.str("id"));
        testsupport.helpers.Api.delete("/api/projects/" + pid);
        check(!Files.exists(ctx.data.resolve("work/projects/" + pid + ".json")));
    }

    private static JsonValue music(TestContext ctx, String name, int f) {
        Path file = ctx.tmp().resolve(name);
        Media.ffmpeg("-f", "lavfi", "-i", "sine=f=" + f + ":duration=2", file);
        return okRaw("/api/audio/upload?kind=music&name=" + name, file);
    }

    /** A project's defaults: trims, sound (with tracks given out in turn), caption site and thumbnails, inherited by its videos. */
    static void defaults(TestContext ctx) {
        JsonValue a1 = music(ctx, "one.mp3", 300), a2 = music(ctx, "two.mp3", 500);
        Path pic = ctx.tmp().resolve("dp.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=640x360", "-frames:v", "1", pic);
        JsonValue im = okRaw("/api/images/upload?name=Red", pic);
        String cap = state().get("sites").find(x -> x.str("kind").equals("captions")).str("id");
        for (JsonValue bad : List.of(JsonValue.obj("audio", JsonValue.obj("mode", "loud")), JsonValue.obj("audio", JsonValue.obj("pool", JsonValue.arr("nope"))), JsonValue.obj("caption_site", "kling"),
                JsonValue.obj("thumb_mode", "x"), JsonValue.obj("trim", JsonValue.obj("start", 20)), JsonValue.obj("thumb_pool", JsonValue.arr("nope")))) {
            JsonValue body = JsonValue.obj("name", "D bad", "topic", "t", "site", "kling");
            for (String k : bad.keys()) body.put(k, bad.get(k));
            eq(Http.call("POST", "/api/projects", body).status(), 400, bad);
        }
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Defaults", "topic", "t", "site", "kling", "format", "vertical", "trim", JsonValue.obj("start", 0.5, "end", 1),
                "audio", JsonValue.obj("mode", "music", "pool", JsonValue.arr(a1.get("id"), a2.get("id")), "volume", 80, "fade_in", 0.5, "fade_out", 0.5, "loop", true),
                "caption_site", cap, "thumb_mode", "pool", "thumb_pool", JsonValue.arr(im.get("id"))));
        String pid = p.str("id");
        List<JsonValue> rs = List.of(newReel(pid, "D0", List.of("a")), newReel(pid, "D1", List.of("a")), newReel(pid, "D2", List.of("a")));
        List<JsonValue> picks = rs.stream().map(r -> reel(r.str("id")).opt("audio_pick")).toList();
        eq(picks, List.of(a1.str("id"), a2.str("id"), a1.str("id")), picks);   // round robin
        check(rs.stream().allMatch(r -> reel(r.str("id")).opt("thumb_pick").is(im.str("id"))));
        JsonValue eff = reel(rs.get(1).str("id")).get("audio_effective");
        check(eff.get("tracks").get(0).str("id").equals(a2.str("id")) && eff.get("tracks").get(0).num("volume") == 80 && eff.get("from_project").truthy(), eff);
        // a clip arriving: the project's trims, and muted because the project uses music instead
        JsonValue c = importAndWait(rs.get(0), 0, Media.makeVideo(ctx.tmp().resolve("d.mp4"), 540, 960, 4, true, 30));
        JsonValue edit = c.get("edit");
        check(edit.dbl("start") == 0.5 && Math.abs(edit.dbl("end") - (c.dbl("duration") - 1)) < 0.05 && edit.get("mute").isTrue(), edit);
        JsonValue b = built(rs.get(0));
        check(2.3 < b.dbl("final_duration") && b.dbl("final_duration") < 2.7, b.get("final_duration"));
        // a video's own sound wins; sounds have an end time and fades
        String r0 = rs.get(0).str("id");
        eq(Http.call("POST", "/api/reels/" + r0, JsonValue.obj("audio", JsonValue.obj("tracks", JsonValue.arr(JsonValue.obj("id", a1.get("id"), "start", 1, "end", 0.5))))).status(), 400);
        ok("/api/reels/" + r0, JsonValue.obj("audio", JsonValue.obj("clip_volume", 100, "tracks", JsonValue.arr(
                JsonValue.obj("id", a1.get("id"), "volume", 100, "start", 0.2, "end", 1.5, "fade_in", 0.3, "fade_out", 0.3),
                JsonValue.obj("id", a2.get("id"), "volume", 50, "start", 1, "loop", true)))));
        eq(reel(r0).get("audio_effective").get("tracks").get(0).get("end"), 1.5);
        b = built(rs.get(0));
        Media.checkSpec(ctx.data.resolve(b.str("final")), 1080, 1920);
        ok("/api/reels/" + r0, JsonValue.obj("audio", null));
        check(reel(r0).get("audio_effective").get("from_project").truthy());
        for (JsonValue r : rs) testsupport.helpers.Api.delete("/api/reels/" + r.str("id"));
        testsupport.helpers.Api.delete("/api/projects/" + pid);
        for (JsonValue x : List.of(a1, a2)) testsupport.helpers.Api.delete("/api/audio/" + x.str("id"));
        testsupport.helpers.Api.delete("/api/images/" + im.str("id"));
    }

    private static JsonValue nod(Object name) { return JsonValue.obj("name", name, "part", "head", "kind", "nod"); }

    /**
     * 2026-12-08 (owner, item 9): each step of a movement can be named ("wind up"); the name is kept and shown in the
     * Step dropdown. A blank name, a non-text name or one over 40 characters is refused; steps without a name play as before.
     */
    static void stepNames(TestContext ctx) {
        JsonValue m = ok("/api/movements", JsonValue.obj("name", "TEST step names", "steps", JsonValue.arr(nod("wind up"), JsonValue.obj("part", "head", "kind", "nod"))));
        String mid = m.str("id");
        try {
            check(m.get("steps").get(0).str("name").equals("wind up") && !m.get("steps").get(1).has("name"), m.get("steps"));
            JsonValue got = testsupport.helpers.Api.get("/api/movements").get("movements").byId(mid);
            check(got.get("steps").get(0).str("name").equals("wind up"), got);
            for (Object bad : new Object[] {"", "   ", "x".repeat(41), 7}) {
                Http.Res d = Http.call("POST", "/api/movements", JsonValue.obj("id", mid, "steps", JsonValue.arr(nod(bad))));
                check(d.status() == 400 && d.error().contains("name is 1 to 40"), bad, d);
            }
            ok("/api/movements", JsonValue.obj("id", mid, "steps", JsonValue.arr(nod("x".repeat(40)))));
        } finally {
            testsupport.helpers.Api.delete("/api/movements/" + mid);
        }
    }
}
