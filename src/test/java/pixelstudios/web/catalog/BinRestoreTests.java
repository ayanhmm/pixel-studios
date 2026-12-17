package pixelstudios.web.catalog;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.List;
import java.util.ArrayList;
import java.nio.file.Path;
import java.nio.file.Files;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.Media;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** What is removed goes to Recently deleted and comes back as it was. Test groups: bin_sites_and_voices, bin_thumbnail, bin_video_card, bin_replaced_files. */
final class BinRestoreTests {
    private BinRestoreTests() {}

    /**
     * Code review 2026-12-08 #7: removing your own website or open API, and one of the voice studio's own voices, moves
     * it to Recently deleted, from where it comes back as it was.
     */
    static void binSitesAndVoices(TestContext ctx) {
        JsonValue s = ok("/api/sites", JsonValue.obj("name", "TEST rv7 api", "url", "https://api.example.org/rv7", "kind", "images", "type", "api"));
        String sid = s.str("id");
        Api.delete("/api/sites/" + sid);
        check(!Steps.ids(state().get("sites")).contains(sid));
        JsonValue it = Steps.binItem(x -> x.str("kind").equals("site") && x.get("meta").opt("id").is(sid));
        check(it.truthy(), "the site isn't in Recently deleted");
        Steps.restore(it.str("id"));
        JsonValue back = state().get("sites").findOrNull(x -> x.str("id").equals(sid));
        check(back.truthy() && back.str("name").equals("TEST rv7 api") && back.str("url").equals("https://api.example.org/rv7"), back);
        Api.delete("/api/sites/" + sid);
        if (Api.addonThere("voice-studio")) {
            JsonValue v = ok("/api/voice-studio/voices", JsonValue.obj("name", "TEST rv7 voice", "voice", JsonValue.obj("pitch", -2))).get("voice");
            String vid = v.str("id");
            Api.delete("/api/voice-studio/voices/" + vid);
            JsonValue vit = Steps.binItem(x -> x.str("kind").equals("voice-preset") && x.get("meta").opt("voice").opt("id").is(vid));
            check(vit.truthy(), "the voice isn't in Recently deleted");
            Steps.restore(vit.str("id"));
            JsonValue vb = Api.get("/api/voice-studio/voices").get("voices").findOrNull(x -> x.str("id").equals(vid));
            check(vb.truthy() && vb.get("voice").is(JsonValue.obj("pitch", -2)), vb);
            Api.delete("/api/voice-studio/voices/" + vid);
        }
    }
    /**
     * Code review 2026-12-08 #8: a replaced thumbnail goes to Recently deleted (the answer names it: thumb_was), so ↶
     * brings the old one back instead of leaving the video with none.
     */
    static void binThumbnail(TestContext ctx) {
        JsonValue p = Steps.project("TEST rv8");
        JsonValue r = Api.newReel(p.str("id"), "TEST rv8 v");
        String rid = r.str("id");
        try {
            Path red = Steps.png(ctx.tmp().resolve("rv8a.png"), "red");
            Steps.upload("/api/reels/" + rid + "/thumbnail/upload", red, "a.png");
            String first = reel(rid).get("thumb").str("file");
            Path blue = Steps.png(ctx.tmp().resolve("rv8b.png"), "blue");
            JsonValue b = Steps.upload("/api/reels/" + rid + "/thumbnail/upload", blue, "b.png");
            check(b.truthy("thumb_was"), b);
            check(!reel(rid).get("thumb").str("file").equals(first));
            Steps.restore(b.str("thumb_was"));
            JsonValue t = reel(rid).get("thumb");
            check(t.str("file").equals(first) && Files.exists(ctx.data.resolve(first)), t);
        } finally {
            Steps.drop(r, p);
        }
    }
    /**
     * Code review 2026-12-08 #9: removing a video card answers its Recently deleted entry (bin), and restoring that
     * brings back the same card (same id), used again by the scenes that had it as their background.
     */
    static void binVideoCard(TestContext ctx) {
        JsonValue p = Steps.project("TEST rv9");
        JsonValue r = Api.newReel(p.str("id"), "TEST rv9 v", List.of("a", "b"));
        String rid = r.str("id");
        try {
            JsonValue vc = ok("/api/reels/" + rid + "/videos", JsonValue.obj("name", "Clouds"));
            String cid = r.get("clips").get(0).str("id");
            eq(ok("/api/reels/" + rid + "/clips/" + cid, JsonValue.obj("bg", JsonValue.obj("video", vc.str("id")))).get("bg"), JsonValue.obj("video", vc.str("id")));
            JsonValue d = Api.delete("/api/reels/" + rid + "/videos/" + vc.str("id"));
            check(d.truthy("bin"), d);
            Steps.restore(d.str("bin"));
            JsonValue rr = reel(rid);
            eq(rr.get("videos").filter(x -> x.str("name").equals("Clouds")).stream().map(x -> x.str("id")).toList(), List.of(vc.str("id")), rr.get("videos"));
            check(rr.get("clips").byId(cid).opt("bg").opt("video").is(vc.str("id")), rr.get("clips").get(0));
        } finally {
            Steps.drop(r, p);
        }
    }
    /** The entry in Recently deleted whose name has this in it, or NULL. */
    private static JsonValue binNamed(String part) { return Steps.binItem(x -> x.str("name").contains(part)); }
    private static List<String> firstBinNames() {
        return Api.get("/api/bin").get("items").strs("name").stream().limit(8).toList();
    }
    /**
     * Code review 2026-12-08: the fixes first checked only by reading. #7: a watermark's replaced picture, the film
     * editor's Start over and a remade 3D model go to Recently deleted and come back from there; #13: one export at a
     * time per video, and opening the editor meanwhile leaves the export's progress alone.
     */
    static void binReplacedFiles(TestContext ctx) {
        if (Api.addonThere("watermarks")) watermark(ctx);
        if (Api.addonThere("film-editor")) filmEditor(ctx);
        Path glb = Media.testGlb(ctx);
        if (glb != null && Api.addonThere("3d-player")) model(ctx, glb);
    }
    private static void watermark(TestContext ctx) {
        JsonValue wm = ok("/api/watermarks", JsonValue.obj("name", "RVM mark", "kind", "picture"));
        List<String> pics = new ArrayList<>();
        for (String c : List.of("red", "blue")) {
            Path pic = Steps.png(ctx.tmp().resolve("rvm-" + c + ".png"), c, "120x60");
            pics.add(Steps.upload("/api/watermarks/" + wm.str("id") + "/image", pic, "m.png").str("image"));
        }
        check(!Files.exists(ctx.data.resolve(pics.get(0))) && Files.exists(ctx.data.resolve(pics.get(1))));
        JsonValue it = binNamed("Earlier picture of the watermark “RVM mark”");
        check(it.truthy(), firstBinNames());
        Steps.restore(it.str("id"));
        check(Files.exists(ctx.data.resolve(pics.get(0))), pics.get(0));
        Api.delete("/api/watermarks/" + wm.str("id"));
    }
    private static void filmEditor(TestContext ctx) {
        Steps.Made made = Steps.feReel(ctx, "rvm", 2);
        String rid = made.r().str("id"), edit = "/api/film-editor/reel/" + rid;
        try {
            JsonValue doc = Api.get(edit).get("doc");
            doc.put("name", "RVM edit kept");
            ok(edit, JsonValue.obj("doc", doc));
            Api.delete(edit);   // ↺ Start over
            check(!Api.get(edit).get("doc").opt("name").is("RVM edit kept"));
            JsonValue it = binNamed("Post production edit of “TEST rvm v”");
            check(it.truthy(), firstBinNames());
            Steps.restore(it.str("id"));
            check(Api.get(edit).get("doc").opt("name").is("RVM edit kept"));
            // #13: a second export (or a save) while one runs is refused; opening the editor leaves its progress
            var first = new Steps.Background<>(() -> Http.call("POST", edit + "/export", JsonValue.obj()));
            String progress = "/api/film-editor/progress/" + Text.quote("reel:" + rid);
            Api.waitFor(() -> !exportState(progress).equals("idle") || !first.alive(), "export under way", 60);
            check(first.alive(), "the export ended before it could be checked");
            Http.Res second = Http.call("POST", edit + "/export", JsonValue.obj());
            Http.Res save = Http.call("POST", edit + "/save", JsonValue.obj("name", "RVM save"));
            Api.get(edit);
            String still = exportState(progress);
            first.join(180);
            check(second.status() == 409 && save.status() == 409, second, save);
            check(!still.equals("idle") || first.result().status() == 200, still);
            eq(first.result().status(), 200, first.result());
        } finally {
            Steps.drop(made.r(), made.p());
        }
    }
    /** What the editor's progress says; "idle" when it says nothing. */
    private static String exportState(String progress) {
        JsonValue p = Api.get(progress);
        return p.has("state") ? p.str("state") : "idle";
    }
    private static void model(TestContext ctx, Path glb) {
        JsonValue up = Api.okRaw("/api/3d-player/upload?name=RVM", glb);
        JsonValue im = ok("/api/3d-player/models", JsonValue.obj("name", "RVM model", "file", up.str("file"), "poster", Steps.POSTER));
        JsonValue up2 = Api.okRaw("/api/3d-player/upload?name=RVM2", glb);
        JsonValue im2 = ok("/api/3d-player/models", JsonValue.obj("id", im.str("id"), "name", "RVM model", "file", up2.str("file"), "poster", Steps.POSTER));
        check(im2.str("model").equals(up2.str("file")) && !Files.exists(ctx.data.resolve(up.str("file"))) && !Files.exists(ctx.data.resolve(im.str("url"))));
        JsonValue it = binNamed("Earlier 3D model of “RVM model”");
        check(it.truthy() && it.get("files").size() == 2, it);
        Api.delete("/api/images/" + im.str("id"));
    }
}
