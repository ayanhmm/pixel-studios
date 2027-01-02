package pixelstudios.web.connections;

import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Arrays;

import static pixelstudios.web.connections.LocalRun.SCENE;
import static pixelstudios.web.connections.LocalRun.post;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.okRaw;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.sleep;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** local_models: scenes made on this Mac by the local renderer (watermarks, background video, 3D models). */
final class LocalScenesTests {
    private LocalScenesTests() {}

    /** a scene made on this Mac: the page's HTML goes to the project's renderer, the MP4 becomes the clip's video */
    static void scenes(LocalRun run) {
        JsonValue rr = ok("/api/reels", JsonValue.obj("project_id", run.project.get("id"), "title", "Made here", "prompts", JsonValue.arr(JsonValue.obj("visual", "a sea"), JsonValue.obj("visual", "a hill", "maker", "site:kling"))));
        run.rr = rr.str("id");
        run.c1 = rr.get("clips").get(0).str("id");
        run.c2 = rr.get("clips").get(1).str("id");
        String render = run.render(run.c1);
        eq(post(render, JsonValue.obj("html", "", "duration", 2)), 400);
        eq(post(render, JsonValue.obj("html", SCENE, "duration", 0)), 400);
        Http.Res online = Http.call("POST", run.render(run.c2), JsonValue.obj("html", SCENE, "duration", 2));
        check(online.status() == 400 && online.error().contains("online site"), online);   // that scene is made on Kling
        JsonValue d = ok(render, JsonValue.obj("html", SCENE, "duration", 1.5, "sig", "abc123"));
        eq(d.get("rendered").str("sig"), "abc123");   // what it was drawn from: Compile makes it again when that changes
        watermarks(run);
        templateLayer();
        // a background video (Catalog → Videos) is cut to the scene's length and sent as a file, never inside the HTML
        JsonValue bv = okRaw("/api/videos/upload?name=Render%20bg&quality=360", run.ctx.wide);
        String vscene = "<div class=\"ps-scene\"><div class=\"bg\"><video data-start=\"0\" data-duration=\"1.5\" muted playsinline src=\"/" + Text.quote(bv.str("url")) + "#t=0.5\"></video></div></div>";
        d = ok(render, JsonValue.obj("html", vscene, "duration", 1.5));
        String ren = run.renderer.str("id");
        eq(d.get("rendered").str("renderer"), ren, d);
        testsupport.helpers.Api.delete("/api/videos/" + bv.str("id") + "?force=1");
        threeD(run);
        JsonValue rd = d.get("rendered");
        check(rd.str("renderer").equals(ren) && rd.num("width") == 1080 && rd.num("height") == 1920 && !d.truthy("rendering"), d);
        waitFor(() -> reel(run.rr).get("clips").get(0).str("status").equals("ready"), "rendered clip processed", 60);
        JsonValue cl = reel(run.rr).get("clips").get(0);
        check(cl.str("original").startsWith("downloads/" + ren + "/") && Math.abs(cl.dbl("duration") - 1.5) < 0.2 && cl.str("source_site").equals(ren), cl);
    }

    /** A scene made and built: what the render answered, and the pixels where the watermark goes. */
    private record Built(JsonValue clip, byte[] area) {}

    private static byte[] red(LocalRun run) {
        return Media.region(run.ctx.data.resolve("work/reels/" + reel(run.rr).str("folder") + "/final.mp4"), 160, 800, 760, 320);
    }

    private static Built made(LocalRun run, Object... extra) {
        JsonValue d = ok(run.render(run.c1), JsonValue.obj("html", SCENE, "duration", 1.5, "sig", "abc123").with(extra));
        ok(run.clip(run.c2), JsonValue.obj("edit", JsonValue.obj("skip", true)));
        Http.Res said = null;
        for (int i = 0; i < 60; i++) {   // (the new file is read first)
            said = Http.call("POST", "/api/reels/" + run.rr + "/build?wait=1");
            if (said.status() != 409) break;
            sleep(0.5);
        }
        eq(said.status(), 200, said);
        return new Built(d, red(run));
    }

    /** (2026-12-04) a template's watermark layer draws the watermarks into the scene: that file isn't stamped again at Build */
    private static void watermarks(LocalRun run) {
        String wm = ok("/api/watermarks", JsonValue.obj("name", "In scene", "kind", "text", "text", "@in", "color", "#ff0000", "place", JsonValue.obj("x", 50, "y", 50, "size", 20, "opacity", 100))).str("id");
        ok(run.clip(run.c1), JsonValue.obj("brand", JsonValue.obj("marks", JsonValue.arr(JsonValue.obj("mark", wm)))));
        Built stamped = made(run);
        check(!stamped.clip().get("rendered").has("marked_file"), stamped.clip().get("rendered"));
        Built drawn = made(run, "watermarks_drawn", true, "sig_plain", "plain1", "moves_sig", "steps1");
        JsonValue rd = drawn.clip().get("rendered");
        check(rd.str("sig_plain").equals("plain1") && rd.str("moves_sig").equals("steps1") && drawn.clip().str("original_file").endsWith(rd.str("marked_file")), rd);
        check(!Arrays.equals(stamped.area(), drawn.area()), "the watermark is stamped on a plain scene, and not a second time on one drawn with it");
        ok(run.clip(run.c1), JsonValue.obj("brand", null));
        ok(run.clip(run.c2), JsonValue.obj("edit", null));
        testsupport.helpers.Api.delete("/api/watermarks/" + wm);
    }

    private static void templateLayer() {
        JsonValue tpl = ok("/api/templates", JsonValue.obj("name", "TEST marked tpl", "from", state().get("templates").get("templates").get(0).get("id")));
        String tid = tpl.str("id");
        JsonValue kept = ok("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("layers", JsonValue.obj("watermark", JsonValue.obj("x", 20, "y", 30, "size", 25, "opacity", 60, "z", 3)))));
        eq(kept.get("cast").get("layers").get("watermark").num("z"), 3, kept.opt("cast"));
        eq(post("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("layers", JsonValue.obj("watermark", JsonValue.obj("size", 200))))), 400);
        eq(post("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("layers", JsonValue.obj("watermark", JsonValue.obj("rotate", 1))))), 400);
        testsupport.helpers.Api.delete("/api/templates/" + tid);
    }

    /** (2026-12-03) a 3D character in a scene (the 3D player add-on): its model, the player and three.js go inside the page */
    private static void threeD(LocalRun run) {
        Path glb = Media.testGlb(run.ctx);
        if (glb == null) return;
        String render = run.render(run.c1);
        JsonValue up = okRaw("/api/3d-player/upload?name=Render%20model", glb);
        String file = up.str("file");
        String tscene = "<div class=\"ps-scene\"><div class=\"c\"><img src=\"/graphics/template-samples/character-a.svg\" data-ps3d=\"/user-data/" + file + "\" data-ps3d-moves=\"[]\"></div></div>";
        JsonValue d3 = ok(render, JsonValue.obj("html", tscene, "duration", 1.5));
        eq(d3.get("rendered").str("renderer"), run.renderer.str("id"), d3);
        String bad3 = tscene.replace(file, "media/images/models/../../../settings.txt");
        Http.Res r = Http.call("POST", render, JsonValue.obj("html", bad3, "duration", 1.5));
        check(r.status() == 502 && (r.error().contains("3D model was not put inside") || r.error().contains("pictures were not put inside")), r);   // a path outside the models folder is left alone, never read
        // (2026-12-26) a 3D scene behind it: its land's own scripts and its cast go inside; a land nobody makes is refused in words, not left as a still picture
        String land = "<div class=\"ps-scene\"><div class=\"ps3d-land\" data-ps3d-kit=\"blocky-world\" data-ps3d-glbs=\"[&quot;" + file + "&quot;]\" data-ps3d-land=\"{}\"></div></div>";
        if (testsupport.helpers.Api.addonThere("blocky-world")) ok(render, JsonValue.obj("html", land, "duration", 1.5));
        // (2026-12-28) a saved material's maps named among the land's pictures go inside too; a file outside the studio's pictures never does
        Path map = run.ctx.tmp().resolve("saved-material.jpg");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=gray:s=64x64", "-frames:v", "1", map);
        String colour = okRaw("/api/images/upload?name=Saved%20material", map).str("file");
        String withMaps = land.replace("data-ps3d-land=", "data-ps3d-pictures=\"[&quot;user-data/" + colour + "&quot;]\" data-ps3d-land=");
        if (testsupport.helpers.Api.addonThere("blocky-world")) {
            ok(render, JsonValue.obj("html", withMaps, "duration", 1.5));
            r = Http.call("POST", render, JsonValue.obj("html", withMaps.replace(colour, "media/images/../../settings.txt"), "duration", 1.5));
            check(r.status() == 502 && r.error().contains("3D scene was not put inside"), r);
        }
        r = Http.call("POST", render, JsonValue.obj("html", land.replace("blocky-world", "no-such-land"), "duration", 1.5));
        check(r.status() == 502 && r.error().contains("no-such-land"), r);
        // (code review 2026-12-08 #35) a model too big for the renderer: a warning when it's added, a clear refusal when rendered
        Path big = run.ctx.tmp().resolve("big-model.glb");
        byte[] bytes = new byte[4 + 16_000_000];   // (random bytes don't squeeze: about 21 MB packed)
        new SecureRandom().nextBytes(bytes);
        System.arraycopy("glTF".getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0, bytes, 0, 4);
        Text.write(big, bytes);
        JsonValue upb = okRaw("/api/3d-player/upload?name=Big%20model", big);
        try {
            Files.delete(big);
        } catch (java.io.IOException e) {
            throw new AssertionError("cannot delete " + big + ": " + e);
        }
        check(upb.has("warning") && upb.str("warning").contains("can't be made"), upb);
        r = Http.call("POST", render, JsonValue.obj("html", tscene.replace(file, upb.str("file")), "duration", 1.5));
        check(r.status() == 502 && r.error().contains("too big to render together"), r);
    }
}
