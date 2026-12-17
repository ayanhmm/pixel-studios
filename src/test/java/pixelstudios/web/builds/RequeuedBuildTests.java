package pixelstudios.web.builds;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.List;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;
import testsupport.helpers.Steps;
import testsupport.helpers.Media;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** Cancelling a build that is queued again. Test group: cancel_requeued_build. */
final class RequeuedBuildTests {
    private RequeuedBuildTests() {}

    private static String progress(String rid) { return Api.get("/api/reels/" + rid + "/progress").str("state"); }
    /**
     * Code review 2026-12-08 #48: Cancel on a video that is building and queued again stops both; a project import's
     * left-out video entry shifts no later video's place; a 3D model saved from a builder's preview gets its own copy,
     * and an add refused because its model or variant is gone leaves no uploaded .glb behind.
     */
    static void cancelRequeuedBuild(TestContext ctx) throws IOException {
        Path big = Media.makeVideo(ctx.tmp().resolve("rv48-long.mp4"), 1080, 1920, 20, true, 30);
        JsonValue a = Api.newReel("cinematic-nature", "RV48 build", List.of("a"));
        String rid = a.str("id");
        Api.importAndWait(a, 0, big);
        try {
            ok("/api/reels/" + rid + "/build");
            Api.waitFor(() -> progress(rid).equals("running"), "building", 20);
            check(ok("/api/reels/" + rid + "/build").get("already").isFalse());   // in line again while it builds
            Api.delete("/api/builds/" + rid);
            Api.waitFor(() -> List.of("cancelled", "done", "failed").contains(progress(rid)), "stopped", 120);
            check(progress(rid).equals("cancelled") && !reel(rid).get("final").truthy(), reel(rid).opt("build"));
            check(Api.get("/api/builds").get("jobs").all(j -> !j.get("video").is(rid)));
        } finally {
            Steps.deleteReel(a);
        }
        // a project import: video 2 of the document stays video 2 when video 1 is left out
        JsonValue doc = JsonValue.obj("format", "pixel-studios-project", "version", 1, "project", JsonValue.obj("name", "RV48 import", "site", "kling"),
                "videos", JsonValue.arr("not a video", JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("narration", "Do")))));
        JsonValue c = ok("/api/projects/import", JsonValue.obj("doc", doc));
        check(Steps.ids(c.get("issues")).contains("videos[0]"), c.get("issues"));
        JsonValue pa = ok("/api/projects/import", JsonValue.obj("doc", doc, "apply", true));
        String pid = pa.get("project").str("id");
        List<JsonValue> made = state().get("reels").filter(r -> r.str("project").equals(pid));
        List<String> titles = made.stream().map(r -> r.str("title")).toList();
        eq(titles, List.of("Video 2"), titles);
        for (JsonValue r : made) Steps.deleteReel(r);
        Api.delete("/api/projects/" + pid);
        // 3D: a preview's copy, and nothing left by a refused add
        Path glb = Media.testGlb(ctx);
        if (glb == null) return;
        Path pv = ctx.data.resolve("media").resolve("images").resolve("models").resolve("previews");
        Files.createDirectories(pv);
        Files.copy(glb, pv.resolve("rv48preview.glb"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        JsonValue im = ok("/api/3d-player/models", JsonValue.obj("name", "RV48 from preview", "file", "media/images/models/previews/rv48preview.glb", "poster", Steps.POSTER));
        check(!im.str("model").startsWith("media/images/models/previews/") && Files.isRegularFile(ctx.data.resolve(im.str("model"))), im.str("model"));
        Api.delete("/api/images/" + im.str("id"));
        // a model or variant that's gone: its upload can't be used, so it goes; a fixable refusal (no name, a bad poster)
        // keeps it, so the same upload can be sent again
        JsonValue up = Api.okRaw("/api/3d-player/upload?name=RV48", glb);
        Http.Res d = Http.call("POST", "/api/3d-player/models", JsonValue.obj("name", "RV48 none", "poster", Steps.POSTER, "id", "no-such-image", "file", up.str("file")));
        check(d.status() == 404 && !Files.exists(ctx.data.resolve(up.str("file"))), d);
        up = Api.okRaw("/api/3d-player/upload?name=RV48", glb);
        check(Steps.post("/api/3d-player/models", JsonValue.obj("name", "", "poster", Steps.POSTER, "file", up.str("file"))) == 400 && Files.exists(ctx.data.resolve(up.str("file"))));
        im = ok("/api/3d-player/models", JsonValue.obj("name", "RV48 again", "poster", Steps.POSTER, "file", up.str("file")));
        JsonValue up2 = Api.okRaw("/api/3d-player/upload?name=RV48", glb);
        d = Http.call("POST", "/api/3d-player/models", JsonValue.obj("id", im.str("id"), "variant", "v-nope", "name", "X", "poster", Steps.POSTER, "file", up2.str("file")));
        check(d.status() == 404 && !Files.exists(ctx.data.resolve(up2.str("file"))) && Files.exists(ctx.data.resolve(im.str("model"))), d);
    }
}
