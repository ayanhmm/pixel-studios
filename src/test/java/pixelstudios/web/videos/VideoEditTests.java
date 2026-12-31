package pixelstudios.web.videos;

import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.List;
import java.util.ArrayList;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** A refused edit changes nothing; reading a clip again and a video's own thumbnail. Test groups: refused_video_edit, scenes_silent, reprocess_and_thumbnail. */
final class VideoEditTests {
    private VideoEditTests() {}

    /**
     * Code review 2026-12-08 #12: a refused video edit changes nothing (it used to change what passed its check and
     * save it with the next edit); a left-menu layout naming an unknown project moves nothing.
     */
    static void refusedVideoEdit(TestContext ctx) {
        JsonValue p = Steps.project("TEST rv12");
        JsonValue r = Api.newReel(p.str("id"), "TEST rv12 v");
        String rid = r.str("id");
        try {
            JsonValue before = reel(rid).opt("voice_volume");
            eq(post("/api/reels/" + rid, JsonValue.obj("voice_volume", 150, "captions", "auto")), 400);
            eq(post("/api/reels/" + rid, JsonValue.obj("voice_volume", 150, "posted", JsonValue.obj("where", "x".repeat(61)))), 400);
            ok("/api/reels/" + rid, JsonValue.obj("title", "TEST rv12 v2"));
            eq(reel(rid).opt("voice_volume"), before, reel(rid).opt("voice_volume"));
            eq(post("/api/projects/layout", JsonValue.obj("folders", JsonValue.arr(), "items", JsonValue.arr(JsonValue.obj("id", p.str("id"), "folder", "TEST rv12 folder"), JsonValue.obj("id", "nope", "folder", "")))), 400);
            JsonValue now = Steps.projectNow(p.str("id"));
            eq(now.has("folder") ? now.get("folder") : JsonValue.of(""), "");
        } finally {
            Steps.drop(r, p);
        }
    }
    /** 2026-12-31: a video whose scenes keep silent (one long voice speaks): saved, refused when not yes or no, exported and read back. */
    static void scenesSilent(TestContext ctx) {
        JsonValue p = Steps.project("TEST silent");
        JsonValue r = Api.newReel(p.str("id"), "TEST silent v", List.of("a"));
        String rid = r.str("id");
        try {
            eq(post("/api/reels/" + rid, JsonValue.obj("scenes_silent", "yes")), 400);
            check(!reel(rid).has("scenes_silent"), "a refused value changes nothing");
            ok("/api/reels/" + rid, JsonValue.obj("scenes_silent", true));
            eq(reel(rid).opt("scenes_silent"), JsonValue.of(true));
            JsonValue doc = Api.get("/api/reels/" + rid + "/export");
            check(doc.toString().contains("scenes_silent"), "the export says it");
            ok("/api/reels/" + rid, JsonValue.obj("scenes_silent", false));
            check(!reel(rid).has("scenes_silent"), "off again: no field left");
        } finally {
            Steps.drop(r, p);
        }
    }
    /**
     * Code review 2026-12-08 #50: routes that had no test: a clip's video read again (reprocess), a video's own
     * thumbnail uploaded and removed, and the film editor's progress while it exports.
     */
    static void reprocessAndThumbnail(TestContext ctx) {
        JsonValue p = Steps.project("TEST rv50");
        JsonValue r = Api.newReel(p.str("id"), "TEST rv50 v", List.of("a", "b"));
        String rid = r.str("id");
        try {
            // reprocess: refused with no video yet; with one, it's read again and comes back as it was
            String c0 = r.get("clips").get(0).str("id"), c1 = r.get("clips").get(1).str("id");
            Http.Res refused = Http.call("POST", "/api/reels/" + rid + "/clips/" + c1 + "/reprocess", JsonValue.obj());
            check(refused.status() == 400 && refused.error().contains("No video"), refused);
            JsonValue first = Api.importAndWait(r, 0, ctx.tall);
            JsonValue d = ok("/api/reels/" + rid + "/clips/" + c0 + "/reprocess", JsonValue.obj());
            eq(d.str("status"), "processing", d);
            Api.waitFor(() -> List.of("ready", "error").contains(Api.clip(rid, c0).str("status")), "clip read again");
            JsonValue again = Api.clip(rid, c0);
            check(again.str("status").equals("ready") && again.truthy("file") && again.get("width").is(first.get("width")) && again.get("height").is(first.get("height"))
                    && Math.abs(again.dbl("duration") - first.dbl("duration")) < 0.05, first, again);
            // thumbnail: a picture uploaded is the video's own (not a text file); removed, it has none
            Http.Res text = Steps.send("/api/reels/" + rid + "/thumbnail/upload", "not a picture".getBytes(StandardCharsets.UTF_8), "notes.txt");
            check(text.status() == 400 && text.error().contains("picture"), text);
            d = Api.okRaw("/api/reels/" + rid + "/thumbnail/upload", Steps.png(ctx.tmp().resolve("rv50-thumb.png"), "blue", "640x360"));
            JsonValue t = reel(rid).opt("thumb");
            check(t.truthy() && t.truthy("file") && Files.isRegularFile(ctx.data.resolve(t.str("file"))), d, t);
            Api.delete("/api/reels/" + rid + "/thumbnail");
            check(!reel(rid).truthy("thumb"), reel(rid).opt("thumb"));
            // the film editor's progress: idle, working (with how far) while it exports, idle again after
            if (Api.addonThere("film-editor")) {
                Api.importAndWait(r, 1, ctx.tall);
                String progress = "/api/film-editor/progress/" + Text.quote("reel:" + rid);
                eq(Api.get(progress), JsonValue.obj("state", "idle"));
                Api.get("/api/film-editor/reel/" + rid);
                var done = new Steps.Background<>(() -> Http.call("POST", "/api/film-editor/reel/" + rid + "/export", JsonValue.obj()));
                List<JsonValue> seen = new ArrayList<>();
                while (done.alive()) {
                    JsonValue pr = Api.get(progress);
                    if (!pr.str("state").equals("idle")) seen.add(pr);
                    Api.sleep(0.02);
                }
                done.join(120);
                eq(done.result().status(), 200, done.result());
                check(!seen.isEmpty() && seen.stream().allMatch(x -> x.str("state").equals("working") && 0 <= x.dbl("percent") && x.dbl("percent") <= 99),
                        seen.subList(0, Math.min(3, seen.size())));
                eq(Api.get(progress), JsonValue.obj("state", "idle"));
            }
        } finally {
            Steps.drop(r, p);
        }
    }
}
